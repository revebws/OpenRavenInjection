#include "payload.h"

#include "util.h"

namespace fs = std::filesystem;

namespace raven {

std::span<const std::byte> resource(int id, HMODULE module) {
    if (!module) module = GetModuleHandleW(nullptr);
    const HRSRC entry = FindResourceW(module, MAKEINTRESOURCEW(id), RT_RCDATA);
    const HGLOBAL loaded = entry ? LoadResource(module, entry) : nullptr;
    const void* data = loaded ? LockResource(loaded) : nullptr;
    if (!data) throw std::runtime_error("Embedded payload is missing");
    const DWORD size = SizeofResource(module, entry);
    if (size == 0) throw std::runtime_error("Embedded payload is empty");
    return {static_cast<const std::byte*>(data), size};
}

std::string resource_text(int id, HMODULE module) {
    const auto bytes = resource(id, module);
    return {reinterpret_cast<const char*>(bytes.data()), bytes.size()};
}

static bool matches(const fs::path& path, const std::string& digest) {
    std::error_code error;
    if (!fs::is_regular_file(path, error)) return false;
    const std::string data = read_file(path);
    return sha256(std::as_bytes(std::span(data))) == digest;
}

fs::path extract(int id, const wchar_t* name, HMODULE module) {
    const auto bytes = resource(id, module);
    const std::string digest = sha256(bytes);
    const fs::path directory = data_directory() / L"payloads" / to_wide(digest);
    const fs::path target = directory / name;
    fs::create_directories(directory);
    if (matches(target, digest)) return target;

    // Another injector may be writing the same payload: write aside, then rename.
    const fs::path pending = directory / (std::wstring(name) + L".pending." + std::to_wstring(GetCurrentProcessId()) +
        L"." + std::to_wstring(GetCurrentThreadId()));
    write_file(pending, {reinterpret_cast<const char*>(bytes.data()), bytes.size()});
    if (!MoveFileExW(pending.c_str(), target.c_str(), MOVEFILE_REPLACE_EXISTING | MOVEFILE_WRITE_THROUGH)) {
        const DWORD code = GetLastError();
        std::error_code ignored;
        fs::remove(pending, ignored);
        if (!matches(target, digest)) throw windows_error("Could not prepare the embedded payload", code);
    }
    return target;
}

} // namespace raven
