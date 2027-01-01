#pragma once
#include <filesystem>
#include <functional>
#include <string>

namespace raven {

struct Update {
    bool enabled = false;
    bool available = false; // a release newer than this build exists
    std::string latest;     // its version
    std::string download_url;
    std::string checksum_url;
};

// Asks GitHub for the latest release of RAVEN_REPOSITORY. Does nothing when updates are disabled.
Update check_update();

// Downloads the release and returns the verified injector exe, whose payload is then injected.
std::filesystem::path download_update(const Update& update, const std::function<void(double)>& progress);

// check + download; empty when this build must be used.
std::filesystem::path prepare_package(const std::function<void(double, const std::wstring&)>& progress);

std::string update_json(const Update& update);

} // namespace raven
