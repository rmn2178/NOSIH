#ifndef OPERATORS_LOGGER_H
#define OPERATORS_LOGGER_H

#include <iostream>
#include <filesystem>
#include <fstream>
#include <string>
#include <sstream>
#include <chrono>
#include <cstdio>
#include <ctime>
#include <iomanip>
#include <memory>
#include <mutex>

namespace ops {

inline std::tm thread_safe_localtime(std::time_t t) {
    std::tm tm_buf{};
#if defined(_WIN32)
    localtime_s(&tm_buf, &t);
#else
    localtime_r(&t, &tm_buf);
#endif
    return tm_buf;
}

enum class LogLevel {
    DEBUG = 0,
    INFO = 1,
    WARNING = 2,
    ERROR = 3
};

class Logger {
private:
    std::ofstream log_file_;
    LogLevel min_level_;
    bool console_output_;
    std::string log_dir_;
    mutable std::mutex mutex_;

    std::string get_timestamp() const {
        auto now = std::chrono::system_clock::now();
        std::time_t now_time = std::chrono::system_clock::to_time_t(now);
        std::tm local_tm = thread_safe_localtime(now_time);
        auto ms = std::chrono::duration_cast<std::chrono::milliseconds>(
            now.time_since_epoch()) % 1000;

        std::stringstream ss;
        ss << std::put_time(&local_tm, "%Y-%m-%d %H:%M:%S");
        ss << '.' << std::setfill('0') << std::setw(3) << ms.count();
        return ss.str();
    }

    std::string level_to_string(LogLevel level) const {
        switch (level) {
            case LogLevel::DEBUG: return "DEBUG";
            case LogLevel::INFO: return "INFO";
            case LogLevel::WARNING: return "WARN";
            case LogLevel::ERROR: return "ERROR";
            default: return "UNKNOWN";
        }
    }

public:
    Logger(const std::string& log_dir = "logs", 
           const std::string& filename = "training.log",
           LogLevel min_level = LogLevel::INFO,
           bool console_output = true) 
        : min_level_(min_level), console_output_(console_output), log_dir_(log_dir) {
        
        // Create log directory
        std::error_code ec;
        std::filesystem::create_directories(log_dir, ec);
        
        // Open log file
        std::string full_path = log_dir + "/" + filename;
        log_file_.open(full_path, std::ios::app);
        
        if (!log_file_.is_open()) {
            std::cerr << "Warning: Cannot open log file " << full_path << std::endl;
        }
    }

    ~Logger() {
        std::lock_guard<std::mutex> lock(mutex_);
        if (log_file_.is_open()) {
            log_file_.close();
        }
    }

    void log(LogLevel level, const std::string& message) {
        std::lock_guard<std::mutex> lock(mutex_);
        if (level < min_level_) return;

        std::string timestamp = get_timestamp();
        std::string level_str = level_to_string(level);
        std::string formatted_msg = "[" + timestamp + "] [" + level_str + "] " + message;

        // Output to console
        if (console_output_) {
            if (level >= LogLevel::ERROR) {
                std::cerr << formatted_msg << std::endl;
            } else {
                std::cout << formatted_msg << std::endl;
            }
        }

        // Write to log file
        if (log_file_.is_open()) {
            log_file_ << formatted_msg << std::endl;
            log_file_.flush();
        }
    }

    void debug(const std::string& message) { log(LogLevel::DEBUG, message); }
    void info(const std::string& message) { log(LogLevel::INFO, message); }
    void warning(const std::string& message) { log(LogLevel::WARNING, message); }
    void error(const std::string& message) { log(LogLevel::ERROR, message); }

    // Formatted logging
    template<typename... Args>
    void info_f(const std::string& format, Args... args) {
        char buffer[1024];
        std::snprintf(buffer, sizeof(buffer), format.c_str(), args...);
        info(std::string(buffer));
    }

    template<typename... Args>
    void error_f(const std::string& format, Args... args) {
        char buffer[1024];
        std::snprintf(buffer, sizeof(buffer), format.c_str(), args...);
        error(std::string(buffer));
    }

    template<typename... Args>
    void debug_f(const std::string& format, Args... args) {
        char buffer[1024];
        std::snprintf(buffer, sizeof(buffer), format.c_str(), args...);
        debug(std::string(buffer));
    }

    void set_level(LogLevel level) {
        std::lock_guard<std::mutex> lock(mutex_);
        min_level_ = level;
    }
    void enable_console(bool enable) {
        std::lock_guard<std::mutex> lock(mutex_);
        console_output_ = enable;
    }
};

// Training metrics logger
class MetricsLogger {
private:
    std::ofstream metrics_file_;
    std::string metrics_dir_;
    mutable std::mutex mutex_;

public:
    MetricsLogger(const std::string& log_dir = "logs", const std::string& filename = "metrics.csv") 
        : metrics_dir_(log_dir) {
        
        std::error_code ec;
        std::filesystem::create_directories(log_dir, ec);
        
        std::string full_path = log_dir + "/" + filename;
        metrics_file_.open(full_path, std::ios::app);
        
        if (metrics_file_.is_open()) {
            // Write CSV header
            metrics_file_ << "timestamp,epoch,step,loss,avg_loss,learning_rate,step_time_ms" << std::endl;
        }
    }

    ~MetricsLogger() {
        std::lock_guard<std::mutex> lock(mutex_);
        if (metrics_file_.is_open()) {
            metrics_file_.close();
        }
    }

    void log_training_step(int epoch, int step, float loss, float avg_loss, 
                          float learning_rate, int step_time_ms) {
        std::lock_guard<std::mutex> lock(mutex_);
        if (!metrics_file_.is_open()) return;

        auto now = std::chrono::system_clock::now();
        std::time_t now_time = std::chrono::system_clock::to_time_t(now);
        std::tm local_tm = thread_safe_localtime(now_time);

        metrics_file_ << std::put_time(&local_tm, "%Y-%m-%d %H:%M:%S")
                      << "," << epoch 
                      << "," << step 
                      << "," << std::fixed << std::setprecision(6) << loss
                      << "," << std::fixed << std::setprecision(6) << avg_loss
                      << "," << std::scientific << learning_rate
                      << "," << step_time_ms << std::endl;
        metrics_file_.flush();
    }

    void log_epoch_summary(int epoch, float avg_loss, int total_steps [[maybe_unused]], int epoch_time_sec) {
        std::lock_guard<std::mutex> lock(mutex_);
        if (!metrics_file_.is_open()) return;

        auto now = std::chrono::system_clock::now();
        std::time_t now_time = std::chrono::system_clock::to_time_t(now);
        std::tm local_tm = thread_safe_localtime(now_time);

        metrics_file_ << std::put_time(&local_tm, "%Y-%m-%d %H:%M:%S")
                      << "," << epoch 
                      << "," << "EPOCH_END"
                      << "," << std::fixed << std::setprecision(6) << avg_loss
                      << "," << std::fixed << std::setprecision(6) << avg_loss
                      << "," << "0"
                      << "," << (epoch_time_sec * 1000) << std::endl;
        metrics_file_.flush();
    }
};

// Global log manager
class LogManager {
private:
    static std::mutex mutex_;
    static std::shared_ptr<Logger> instance_;

public:
    static Logger* get_logger() {
        std::lock_guard<std::mutex> lock(mutex_);
        return instance_.get();
    }

    static std::shared_ptr<Logger> get_logger_shared() {
        std::lock_guard<std::mutex> lock(mutex_);
        return instance_;
    }

    static void init_logger(const std::string& log_dir = "logs",
                           const std::string& filename = "training.log",
                           LogLevel min_level = LogLevel::INFO,
                           bool console_output = true) {
        auto logger = std::make_shared<Logger>(log_dir, filename, min_level, console_output);
        std::lock_guard<std::mutex> lock(mutex_);
        instance_ = std::move(logger);
    }

    static void shutdown() {
        std::shared_ptr<Logger> old_instance;
        {
            std::lock_guard<std::mutex> lock(mutex_);
            old_instance = std::move(instance_);
        }
    }
};

} // namespace ops

// Convenience macros
#define OPS_LOG_DEBUG(msg)     do { if (auto _ops_logger = ops::LogManager::get_logger_shared()) _ops_logger->debug(msg); } while (0)
#define OPS_LOG_INFO(msg)     do { if (auto _ops_logger = ops::LogManager::get_logger_shared()) _ops_logger->info(msg); } while (0)
#define OPS_LOG_WARNING(msg)     do { if (auto _ops_logger = ops::LogManager::get_logger_shared()) _ops_logger->warning(msg); } while (0)
#define OPS_LOG_ERROR(msg)     do { if (auto _ops_logger = ops::LogManager::get_logger_shared()) _ops_logger->error(msg); } while (0)

#define OPS_LOG_DEBUG_F(fmt, ...)     do { if (auto _ops_logger = ops::LogManager::get_logger_shared()) _ops_logger->debug_f(fmt, __VA_ARGS__); } while (0)
#define OPS_LOG_INFO_F(fmt, ...)     do { if (auto _ops_logger = ops::LogManager::get_logger_shared()) _ops_logger->info_f(fmt, __VA_ARGS__); } while (0)
#define OPS_LOG_ERROR_F(fmt, ...)     do { if (auto _ops_logger = ops::LogManager::get_logger_shared()) _ops_logger->error_f(fmt, __VA_ARGS__); } while (0)

#endif // OPERATORS_LOGGER_H
