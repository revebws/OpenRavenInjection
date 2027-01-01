#pragma once
#include <filesystem>

namespace raven {

// %APPDATA%\.minecraft\mods
std::filesystem::path default_mods_directory();

// Writes the standalone Forge mod into a mods folder and returns its path.
// Older RavenInjection-*-forge.jar files in that folder are replaced.
std::filesystem::path install_forge_mod(const std::filesystem::path& mods);

} // namespace raven
