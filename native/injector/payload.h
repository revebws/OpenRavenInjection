#pragma once
#include <windows.h>

#include <filesystem>
#include <span>
#include <string>

namespace raven {

// Bytes of an RCDATA resource. module is the running exe when null.
std::span<const std::byte> resource(int id, HMODULE module = nullptr);
std::string resource_text(int id, HMODULE module = nullptr);

// Writes a resource to payloads\<sha256>\<name> once, and returns that path.
std::filesystem::path extract(int id, const wchar_t* name, HMODULE module = nullptr);

} // namespace raven
