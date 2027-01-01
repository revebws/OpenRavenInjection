#include <windows.h>
#include <shellapi.h>

#include <algorithm>
#include <cwchar>
#include <string>
#include <vector>

#include "attach.h"
#include "config.h"
#include "forge_mod.h"
#include "payload.h"
#include "resource_ids.h"
#include "targets.h"
#include "updates.h"
#include "util.h"
#include "window.h"

using namespace raven;

namespace {

constexpr char kUsage[] =
    "Usage: RavenInjection.exe [--list | --probe PID | --frame-probe PID | --inject PID | --inject-local PID | "
    "--unload PID | --detach PID | --install-forge [MODS_DIR] | --check-update | --build-info]\n";

void print(const std::string& text) {
    const HANDLE output = GetStdHandle(STD_OUTPUT_HANDLE);
    DWORD written = 0;
    if (output && output != INVALID_HANDLE_VALUE) WriteFile(output, text.data(), static_cast<DWORD>(text.size()), &written, nullptr);
}

int fail(const std::string& message) {
    print("{\"error\":" + json_string(message) + "}\n");
    return 1;
}

int list() {
    std::string json = "[";
    for (const Target& target : find_targets()) {
        if (json.size() > 1) json += ",";
        json += "{\"pid\":" + std::to_string(target.pid) + ",\"client\":" + json_string(to_utf8(target.client)) +
            ",\"title\":" + json_string(to_utf8(target.title)) + ",\"x64\":" + (target.x64 ? "true" : "false") + "}";
    }
    print(json + "]\n");
    return 0;
}

int operate(const std::wstring& option, const wchar_t* pid_text, const std::wstring& argument) {
    wchar_t* end = nullptr;
    const unsigned long pid = std::wcstoul(pid_text, &end, 10);
    const auto targets = find_targets();
    const auto target = std::ranges::find_if(targets, [&](const Target& item) { return item.pid == pid; });
    if (*end != L'\0' || target == targets.end()) return fail("Select a detected Minecraft instance");

    std::string mode = to_utf8(option.substr(2));
    std::filesystem::path package;
    if (mode == "inject") package = prepare_package([](double, const std::wstring&) {});
    if (mode == "inject-local") mode = "inject"; // never looks for a newer release
    if (mode == "unload") mode = "detach";
    std::string extra;
    if (!argument.empty()) extra = "qaArchive=" + to_utf8(std::filesystem::weakly_canonical(argument).wstring()) + "\n";
    const Result result = attach(*target, mode, extra, package, {});
    print(to_json(result) + "\n");
    return result.ready || result.probed || result.detached ? 0 : 1;
}

int command_line(const std::vector<std::wstring>& arguments) {
    // Agent modes taking a PID. The two last ones also take a development jar.
    static constexpr const wchar_t* modes[] = {
        L"--probe", L"--frame-probe", L"--mapping-probe", L"--payload-probe", L"--weave-probe", L"--weave-all-probe", L"--schema-probe",
        L"--schema-all-probe", L"--state-probe", L"--key-trace-start", L"--key-trace-stop", L"--script-probe", L"--qa-stop", L"--benchmark",
        L"--frame-stalls", L"--inject", L"--inject-local", L"--unload", L"--detach", L"--qa-start", L"--prepare-benchmark"};

    const std::wstring& option = arguments[0];
    const std::size_t count = arguments.size();
    if (option == L"--list" && count == 1) return list();
    if (option == L"--build-info" && count == 1) {
        print(resource_text(RID_BUILD_INFO));
        return 0;
    }
    if (option == L"--check-update" && count == 1) {
        print(update_json(check_update()) + "\n");
        return 0;
    }
    if (option == L"--install-forge" && count <= 2) {
        const auto path = install_forge_mod(count == 2 ? std::filesystem::path(arguments[1]) : default_mods_directory());
        print("{\"installed\":" + json_string(to_utf8(path.wstring())) + "}\n");
        return 0;
    }
    const bool with_jar = option == L"--qa-start" || option == L"--prepare-benchmark";
    if (std::ranges::find(modes, option) != std::end(modes) && count == (with_jar ? 3u : 2u)) {
        return operate(option, arguments[1].c_str(), with_jar ? arguments[2] : L"");
    }
    print(kUsage);
    return 2;
}

} // namespace

int WINAPI wWinMain(HINSTANCE instance, HINSTANCE, PWSTR, int) {
    int count = 0;
    wchar_t** values = CommandLineToArgvW(GetCommandLineW(), &count);
    const std::vector<std::wstring> arguments(values + (count ? 1 : 0), values + count);
    LocalFree(values);

    if (!arguments.empty()) {
        try {
            return command_line(arguments);
        } catch (const std::exception& error) {
            return fail(error.what());
        }
    }

    // One window at a time: show the existing one instead.
    const Handle mutex(CreateMutexW(nullptr, TRUE, L"Local\\RavenInjectionUI"));
    if (GetLastError() == ERROR_ALREADY_EXISTS) {
        if (const HWND window = FindWindowW(kWindowClass, nullptr)) {
            ShowWindow(window, SW_RESTORE);
            SetForegroundWindow(window);
        }
        return 0;
    }
    return run_window(instance);
}
