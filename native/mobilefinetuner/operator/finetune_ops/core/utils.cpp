/**
 * @file utils.cpp
 * @brief Implementation of utility functions for the operators framework
 * 
 * This file contains the implementsation of utility functions including
 * random number generation, memory management, tensor operations,
 * and debugging utilities.
 */

#include "utils.h"
#include <cstdint>
#include <fstream>
#include <limits>
#include <thread>
#include <sstream>
#include <iomanip>
#include <cstring>
#include <sys/resource.h>
#include <iostream>
#include <future>
#include <queue>

namespace ops {
namespace utils {

// Thread-local random number generator instances
thread_local std::mt19937 Random::generator_;
thread_local uint64_t Random::seed_ = std::random_device()();

void Random::manual_seed(uint64_t seed) {
    seed_ = seed;
    generator_.seed(seed);
}

uint64_t Random::get_seed() {
    return seed_;
}

std::mt19937& Random::generator() {
    return generator_;
}

std::vector<int> broadcast_shape(const std::vector<int>& shape1,
                               const std::vector<int>& shape2) {
    size_t max_dims = std::max(shape1.size(), shape2.size());
    std::vector<int> result(max_dims);

    for (size_t i = 0; i < max_dims; ++i) {
        size_t idx1 = shape1.size() > i ? shape1.size() - 1 - i : 0;
        size_t idx2 = shape2.size() > i ? shape2.size() - 1 - i : 0;

        int dim1 = shape1.size() > i ? shape1[idx1] : 1;
        int dim2 = shape2.size() > i ? shape2[idx2] : 1;

        if (dim1 == dim2) {
            result[max_dims - 1 - i] = dim1;
        } else if (dim1 == 1) {
            result[max_dims - 1 - i] = dim2;
        } else if (dim2 == 1) {
            result[max_dims - 1 - i] = dim1;
        } else {
            throw std::runtime_error("Incompatible shapes for broadcasting");
        }
    }

    return result;
}

bool can_broadcast(const std::vector<int>& shape1,
                  const std::vector<int>& shape2) {
    try {
        broadcast_shape(shape1, shape2);
        return true;
    } catch (const std::runtime_error&) {
        return false;
    }
}

std::vector<int> expand_dims(const std::vector<int>& shape, int axis) {
    if (axis < 0) {
        axis += shape.size() + 1;
    }
    if (axis < 0 || axis > static_cast<int>(shape.size())) {
        throw std::runtime_error("Invalid axis for expand_dims");
    }

    std::vector<int> result;
    result.reserve(shape.size() + 1);

    for (int i = 0; i < axis; ++i) {
        result.push_back(shape[i]);
    }
    result.push_back(1);
    for (size_t i = axis; i < shape.size(); ++i) {
        result.push_back(shape[i]);
    }

    return result;
}

size_t get_memory_usage() {
    struct rusage usage;
    if (getrusage(RUSAGE_SELF, &usage) == 0) {
        return static_cast<size_t>(usage.ru_maxrss) * 1024;
    }
    return 0;
}

void save_tensor_binary(const Tensor& tensor, const std::string& path) {
    constexpr size_t kMaxTensorDims = 16;

    std::ofstream file(path, std::ios::binary);
    if (!file) {
        throw std::runtime_error("Failed to open file for writing: " + path);
    }

    const auto& shape = tensor.shape();
    if (shape.size() > kMaxTensorDims) {
        throw std::runtime_error("save_tensor_binary: tensor rank exceeds maximum supported dimensions");
    }
    for (int64_t dim : shape) {
        if (dim < 0) {
            throw std::runtime_error("save_tensor_binary: negative dimension in tensor shape");
        }
    }

    const int32_t num_dims = static_cast<int32_t>(shape.size());
    file.write(reinterpret_cast<const char*>(&num_dims), sizeof(num_dims));
    if (!file.good()) {
        throw std::runtime_error("save_tensor_binary: failed to write tensor rank");
    }

    if (num_dims > 0) {
        std::vector<int64_t> shape64(shape.begin(), shape.end());
        file.write(reinterpret_cast<const char*>(shape64.data()),
                   static_cast<std::streamsize>(shape64.size() * sizeof(int64_t)));
        if (!file.good()) {
            throw std::runtime_error("save_tensor_binary: failed to write tensor shape");
        }
    }

    const DType tensor_dtype = tensor.dtype();
    const size_t elem_size = DTypeUtils::size_of(tensor_dtype);
    if (elem_size == 0) {
        throw std::runtime_error("save_tensor_binary: unsupported tensor dtype");
    }
    const int32_t dtype_raw = static_cast<int32_t>(tensor_dtype);
    file.write(reinterpret_cast<const char*>(&dtype_raw), sizeof(dtype_raw));
    if (!file.good()) {
        throw std::runtime_error("save_tensor_binary: failed to write tensor dtype");
    }

    const int64_t numel = tensor.numel();
    if (numel < 0) {
        throw std::runtime_error("save_tensor_binary: negative tensor element count");
    }
    const uint64_t u_numel = static_cast<uint64_t>(numel);
    if (u_numel > std::numeric_limits<size_t>::max() / elem_size) {
        throw std::runtime_error("save_tensor_binary: tensor byte size overflow");
    }
    const size_t byte_count = static_cast<size_t>(u_numel) * elem_size;
    if (byte_count > static_cast<size_t>(std::numeric_limits<std::streamsize>::max())) {
        throw std::runtime_error("save_tensor_binary: tensor byte size exceeds stream limit");
    }

    if (byte_count > 0) {
        const void* raw_ptr = tensor.data_ptr();
        if (!raw_ptr) {
            throw std::runtime_error("save_tensor_binary: null tensor data buffer");
        }
        std::vector<uint8_t> raw_bytes(byte_count);
        std::memcpy(raw_bytes.data(), raw_ptr, byte_count);
        file.write(reinterpret_cast<const char*>(raw_bytes.data()),
                   static_cast<std::streamsize>(byte_count));
        if (!file.good()) {
            throw std::runtime_error("save_tensor_binary: failed to write tensor payload");
        }
    }

    file.flush();
    if (!file.good()) {
        throw std::runtime_error("save_tensor_binary: failed to flush tensor file: " + path);
    }
}

TensorPtr load_tensor_binary(const std::string& path) {
    constexpr int32_t kMaxTensorDims = 16;

    std::ifstream file(path, std::ios::binary);
    if (!file) {
        throw std::runtime_error("Failed to open file for reading: " + path);
    }

    int32_t num_dims = 0;
    file.read(reinterpret_cast<char*>(&num_dims), sizeof(num_dims));
    if (!file.good()) {
        throw std::runtime_error("load_tensor_binary: failed to read tensor rank");
    }
    if (num_dims < 0 || num_dims > kMaxTensorDims) {
        throw std::runtime_error("load_tensor_binary: invalid tensor rank " + std::to_string(num_dims));
    }

    std::vector<int64_t> shape(static_cast<size_t>(num_dims));
    if (num_dims > 0) {
        file.read(reinterpret_cast<char*>(shape.data()),
                  static_cast<std::streamsize>(shape.size() * sizeof(int64_t)));
        if (!file.good()) {
            throw std::runtime_error("load_tensor_binary: failed to read tensor shape");
        }
    }

    bool has_zero_dim = false;
    for (int64_t dim : shape) {
        if (dim < 0) {
            throw std::runtime_error("load_tensor_binary: negative dimension in shape");
        }
        if (dim == 0) {
            has_zero_dim = true;
        }
    }

    int64_t numel = 0;
    if (!shape.empty() && !has_zero_dim) {
        numel = 1;
        for (int64_t dim : shape) {
            if (numel > std::numeric_limits<int64_t>::max() / dim) {
                throw std::runtime_error("load_tensor_binary: tensor element count overflow");
            }
            numel *= dim;
        }
    }

    int32_t dtype_raw = 0;
    file.read(reinterpret_cast<char*>(&dtype_raw), sizeof(dtype_raw));
    if (!file.good()) {
        throw std::runtime_error("load_tensor_binary: failed to read tensor dtype");
    }
    if (dtype_raw < static_cast<int32_t>(DType::kFloat32) ||
        dtype_raw > static_cast<int32_t>(DType::kUInt8)) {
        throw std::runtime_error("load_tensor_binary: invalid DType value " + std::to_string(dtype_raw));
    }
    const DType dtype = static_cast<DType>(dtype_raw);
    const size_t elem_size = DTypeUtils::size_of(dtype);
    if (elem_size == 0) {
        throw std::runtime_error("load_tensor_binary: unsupported DType with zero size");
    }

    const uint64_t u_numel = static_cast<uint64_t>(numel);
    if (u_numel > std::numeric_limits<size_t>::max() / elem_size) {
        throw std::runtime_error("load_tensor_binary: tensor byte size overflow");
    }
    const size_t byte_count = static_cast<size_t>(u_numel) * elem_size;
    if (byte_count > static_cast<size_t>(std::numeric_limits<std::streamsize>::max())) {
        throw std::runtime_error("load_tensor_binary: tensor byte size exceeds stream limit");
    }

    const std::streampos payload_pos = file.tellg();
    file.seekg(0, std::ios::end);
    const std::streampos end_pos = file.tellg();
    if (!file.good() || payload_pos < 0 || end_pos < payload_pos) {
        throw std::runtime_error("load_tensor_binary: failed to query remaining file size");
    }
    const uint64_t remaining = static_cast<uint64_t>(end_pos - payload_pos);
    if (byte_count > remaining) {
        throw std::runtime_error("load_tensor_binary: truncated tensor payload");
    }
    file.seekg(payload_pos);
    if (!file.good()) {
        throw std::runtime_error("load_tensor_binary: failed to seek to tensor payload");
    }

    std::vector<uint8_t> raw_bytes(byte_count);
    if (byte_count > 0) {
        file.read(reinterpret_cast<char*>(raw_bytes.data()),
                  static_cast<std::streamsize>(byte_count));
        if (!file.good()) {
            throw std::runtime_error("load_tensor_binary: failed to read tensor payload");
        }
    }

    return std::make_shared<Tensor>(
        shape,
        byte_count > 0 ? static_cast<const void*>(raw_bytes.data()) : nullptr,
        dtype);
}

std::string shape_to_string(const std::vector<int64_t>& shape) {
    std::ostringstream oss;
    oss << "[";
    for (size_t i = 0; i < shape.size(); ++i) {
        if (i > 0) oss << ", ";
        oss << shape[i];
    }
    oss << "]";
    return oss.str();
}

std::string tensor_to_string(const Tensor& tensor,
                           const std::string& indent) {
    std::ostringstream oss;
    oss << indent << "Tensor(shape=" << shape_to_string(tensor.shape());

    oss << ", dtype=";
    switch (tensor.dtype()) {
        case kFloat32: oss << "float32"; break;
        case kInt32: oss << "int32"; break;
        case kInt8: oss << "int8"; break;
        case kFloat16: oss << "float16"; break;
        case kBFloat16: oss << "bfloat16"; break;
        case kInt64: oss << "int64"; break;
        case kBool: oss << "bool"; break;
        case kUInt8: oss << "uint8"; break;
    }

    if (tensor.numel() == 0) {
        oss << ", data=[])";
        return oss.str();
    }

    oss << ", data=\n" << indent << "  [";
    size_t max_elements = 10;
    for (size_t i = 0; i < std::min(static_cast<size_t>(tensor.numel()), max_elements); ++i) {
        if (i > 0) oss << ", ";
        if (tensor.dtype() == kFloat32) {
            oss << std::fixed << std::setprecision(4) << tensor.data<float>()[i];
        } else if (tensor.dtype() == kFloat16) {
            oss << std::fixed << std::setprecision(4) << fp16_bits_to_float32(tensor.data<uint16_t>()[i]);
        } else if (tensor.dtype() == kBFloat16) {
            oss << std::fixed << std::setprecision(4) << bf16_bits_to_float32(tensor.data<uint16_t>()[i]);
        } else if (tensor.dtype() == kInt32) {
            oss << tensor.data<int32_t>()[i];
        } else {
            oss << "?";
        }
    }
    if (static_cast<size_t>(tensor.numel()) > max_elements) {
        oss << ", ...";
    }
    oss << "])";

    return oss.str();
}

void print_memory_stats() {
    size_t memory_usage = get_memory_usage();
    std::cout << "Memory usage: "
              << std::fixed << std::setprecision(2)
              << (memory_usage / 1024.0 / 1024.0) << " MB\n";
}

Timer::Timer() : running_(false) {}

Timer::~Timer() {
    if (running_) {
        stop();
    }
}

void Timer::start() {
    start_time_ = std::chrono::high_resolution_clock::now();
    running_ = true;
}

void Timer::stop() {
    end_time_ = std::chrono::high_resolution_clock::now();
    running_ = false;
}

double Timer::elapsed_ms() const {
    auto end = running_ ?
        std::chrono::high_resolution_clock::now() : end_time_;
    auto duration = std::chrono::duration_cast<std::chrono::microseconds>(
        end - start_time_);
    return duration.count() / 1000.0;
}

void Timer::reset() {
    running_ = false;
}

Error::Error(const std::string& message)
    : std::runtime_error(message) {}

Error::Error(const char* message)
    : std::runtime_error(message) {}

ShapeError::ShapeError(const std::string& message)
    : Error(message) {}

ShapeError::ShapeError(const char* message)
    : Error(message) {}

namespace {
bool debug_mode_ = false;
}

void set_debug_mode(bool enabled) {
    debug_mode_ = enabled;
}

bool is_debug_mode() {
    return debug_mode_;
}

void debug_print(const std::string& message) {
    if (debug_mode_) {
        std::cout << "[DEBUG] " << message << std::endl;
    }
}

void debug_tensor(const std::string& name, const Tensor& tensor) {
    if (debug_mode_) {
        std::cout << "[DEBUG] " << name << ":\n"
                  << tensor_to_string(tensor, "  ") << std::endl;
    }
}

namespace {
bool simd_enabled_ = true;
}

bool is_simd_enabled() {
    return simd_enabled_;
}

void set_simd_enabled(bool enabled) {
    simd_enabled_ = enabled;
}

int get_simd_alignment() {
    return 32;
}

class ThreadPool::Impl {
public:
    explicit Impl(size_t num_threads)
        : active_tasks_(0), stop_(false) {
        if (num_threads == 0) {
            num_threads = std::max<size_t>(1, std::thread::hardware_concurrency());
        }

        workers_.reserve(num_threads);
        for (size_t i = 0; i < num_threads; ++i) {
            workers_.emplace_back([this] {
                while (true) {
                    std::function<void()> task;
                    {
                        std::unique_lock<std::mutex> lock(queue_mutex_);
                        condition_.wait(lock, [this] {
                            return stop_ || !tasks_.empty();
                        });
                        if (stop_ && tasks_.empty()) {
                            return;
                        }
                        task = std::move(tasks_.front());
                        tasks_.pop();
                        ++active_tasks_;
                    }
                    struct ActiveTaskGuard {
                        Impl* self;
                        ~ActiveTaskGuard() {
                            std::unique_lock<std::mutex> lock(self->queue_mutex_);
                            --self->active_tasks_;
                            if (self->tasks_.empty() && self->active_tasks_ == 0) {
                                self->done_condition_.notify_all();
                            }
                        }
                    } guard{this};
                    task();
                }
            });
        }
    }

    ~Impl() {
        {
            std::unique_lock<std::mutex> lock(queue_mutex_);
            stop_ = true;
        }
        condition_.notify_all();
        for (std::thread& worker : workers_) {
            worker.join();
        }
    }

    void enqueue(std::function<void()> task) {
        {
            std::unique_lock<std::mutex> lock(queue_mutex_);
            if (stop_) {
                throw std::runtime_error("Cannot enqueue task on stopped ThreadPool");
            }
            tasks_.emplace(std::move(task));
        }
        condition_.notify_one();
    }

    void wait_all() {
        std::unique_lock<std::mutex> lock(queue_mutex_);
        done_condition_.wait(lock, [this] {
            return tasks_.empty() && active_tasks_ == 0;
        });
    }

    size_t get_num_threads() const {
        return workers_.size();
    }

private:
    std::vector<std::thread> workers_;
    std::queue<std::function<void()>> tasks_;
    std::mutex queue_mutex_;
    std::condition_variable condition_;
    std::condition_variable done_condition_;
    size_t active_tasks_;
    bool stop_;
};

ThreadPool::ThreadPool(size_t num_threads)
    : impl_(std::make_unique<Impl>(num_threads)) {}

ThreadPool::~ThreadPool() = default;

void ThreadPool::enqueue(std::function<void()> task) {
    impl_->enqueue(std::move(task));
}

void ThreadPool::wait_all() {
    impl_->wait_all();
}

size_t ThreadPool::get_num_threads() const {
    return impl_->get_num_threads();
}

}
}
