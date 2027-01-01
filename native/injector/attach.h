#pragma once
#include <filesystem>
#include <functional>
#include <string>

#include "targets.h"

namespace raven {

struct Progress {
    double value = 0;           // 0..1
    bool indeterminate = false; // no measurable progress in this step
    bool slow = false;          // the game has not answered for 45 seconds
    std::wstring text;
};
using ProgressCallback = std::function<void(const Progress&)>;

struct Result {
    bool ready = false;    // the client is running
    bool probed = false;   // a diagnostic mode succeeded
    bool detached = false; // the client was unloaded
    std::wstring message;
    std::filesystem::path session; // logs directory
    std::string report;            // status.json written by the agent
};

// Runs one agent mode ("inject", "detach", "probe"...) in the target. extra is appended to
// request.txt. package is a downloaded injector whose payload is used, or empty for this one.
// Never throws: failures are described by Result::message.
Result attach(const Target& target, const std::string& mode, const std::string& extra,
    const std::filesystem::path& package, const ProgressCallback& progress);

std::string to_json(const Result& result);

} // namespace raven
