#pragma once
#include <windows.h>

namespace raven {

inline constexpr wchar_t kWindowClass[] = L"RavenInjectionWindow";

// Runs the graphical interface and returns the process exit code.
int run_window(HINSTANCE instance);

} // namespace raven
