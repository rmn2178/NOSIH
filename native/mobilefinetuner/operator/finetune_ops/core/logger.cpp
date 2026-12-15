#include "logger.h"

namespace ops {

// Static member definitions
std::mutex LogManager::mutex_;
std::shared_ptr<Logger> LogManager::instance_ = nullptr;

} // namespace ops
