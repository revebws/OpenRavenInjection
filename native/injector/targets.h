#pragma once
#include <windows.h>

#include <string>
#include <vector>

namespace raven {

// A running Minecraft 1.8.9 window.
struct Target {
    DWORD pid = 0;
    HWND window = nullptr;
    FILETIME created{}; // guards against PID reuse
    std::wstring title;
    std::wstring client;
    bool x64 = false;
};

std::vector<Target> find_targets();
bool alive(const Target& target);

// Base address of a module loaded in another process, null when absent.
// name is compared with the file name, or with the full path when it contains a backslash.
BYTE* remote_module(DWORD pid, const std::wstring& name);

} // namespace raven
