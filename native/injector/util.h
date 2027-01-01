#pragma once
#include <windows.h>

#include <filesystem>
#include <memory>
#include <span>
#include <stdexcept>
#include <string>
#include <string_view>

namespace raven {

struct HandleCloser {
    using pointer = HANDLE;
    void operator()(HANDLE handle) const {
        if (handle && handle != INVALID_HANDLE_VALUE) CloseHandle(handle);
    }
};
using Handle = std::unique_ptr<HANDLE, HandleCloser>;

std::string to_utf8(std::wstring_view text);
std::wstring to_wide(std::string_view text);
std::wstring lower(std::wstring text);

std::runtime_error windows_error(std::string_view what, DWORD code = GetLastError());

std::string json_string(std::string_view text); // quoted and escaped

std::string sha256(std::span<const std::byte> data); // lowercase hex
std::string random_hex(std::size_t bytes);

// %LOCALAPPDATA%\RavenInjection, created when missing.
std::filesystem::path data_directory();

std::string read_file(const std::filesystem::path& path); // empty when unreadable
void write_file(const std::filesystem::path& path, std::string_view data);

} // namespace raven
