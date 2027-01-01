#include "attach.h"

#include <algorithm>
#include <cstdlib>
#include <fstream>
#include <sstream>

#include "../common/bridge_protocol.h"
#include "config.h"
#include "payload.h"
#include "resource_ids.h"
#include "util.h"

namespace fs = std::filesystem;

namespace raven {
namespace {

struct LibraryCloser {
    using pointer = HMODULE;
    void operator()(HMODULE module) const { FreeLibrary(module); }
};
using Library = std::unique_ptr<HMODULE, LibraryCloser>;

class Session {
public:
    explicit Session(const ProgressCallback& callback) : callback_(callback) {
        directory_ = data_directory() / L"sessions" / to_wide(random_hex(16));
        fs::create_directories(directory_);
        SYSTEMTIME now{};
        GetSystemTime(&now);
        char date[64];
        std::snprintf(date, sizeof(date), "UTC %04u-%02u-%02u %02u:%02u:%02u", now.wYear, now.wMonth, now.wDay, now.wHour, now.wMinute, now.wSecond);
        write_file(file(L"injector.log"), std::string("Raven Injection " RAVEN_VERSION "\n") + date + "\n");
    }

    fs::path file(const wchar_t* name) const { return directory_ / name; }
    const fs::path& directory() const { return directory_; }

    void log(const std::string& line) const {
        std::ofstream stream(file(L"injector.log"), std::ios::binary | std::ios::app);
        stream << GetTickCount64() << ' ' << line << '\n';
    }

    void stage(const std::string& name) {
        stage_ = name;
        log(name);
    }
    const std::string& stage() const { return stage_; }

    void progress(double value, const std::wstring& text, bool indeterminate = false, bool slow = false) {
        value = (std::max)(last_.value, std::clamp(value, 0.0, 1.0));
        if (value == last_.value && text == last_.text && indeterminate == last_.indeterminate && slow == last_.slow) return;
        if (text != last_.text) log("progress=" + std::to_string(value) + " " + to_utf8(text));
        last_ = {value, indeterminate, slow, text};
        if (callback_) callback_(last_);
    }

    // Reads the progress the agent writes from inside the game: value, indeterminate flag, text.
    void poll(bool slow) {
        std::istringstream lines(read_file(file(L"progress.txt")));
        std::string value, indeterminate, text;
        if (std::getline(lines, value) && std::getline(lines, indeterminate) && std::getline(lines, text) && !text.empty()) {
            progress(std::strtod(value.c_str(), nullptr), to_wide(text), indeterminate == "1", slow);
        } else if (slow) {
            progress(last_.value, last_.text, last_.indeterminate, true);
        }
    }

private:
    const ProgressCallback& callback_;
    fs::path directory_;
    std::string stage_ = "session";
    Progress last_;
};

// Copies data into the process, runs function(data) on a new thread there and waits for it.
DWORD call_remote(HANDLE process, void* function, const void* data, std::size_t size, Session& session) {
    constexpr ULONGLONG slow_after = 45'000;
    void* memory = VirtualAllocEx(process, nullptr, size, MEM_COMMIT | MEM_RESERVE, PAGE_READWRITE);
    if (!memory) throw windows_error("Could not allocate bootstrap parameters");

    SIZE_T written = 0;
    if (!WriteProcessMemory(process, memory, data, size, &written) || written != size) {
        const DWORD code = GetLastError();
        VirtualFreeEx(process, memory, 0, MEM_RELEASE);
        throw windows_error("Could not write bootstrap parameters", code);
    }
    const Handle thread(CreateRemoteThread(process, nullptr, 0, reinterpret_cast<LPTHREAD_START_ROUTINE>(function), memory, 0, nullptr));
    if (!thread) {
        const DWORD code = GetLastError();
        VirtualFreeEx(process, memory, 0, MEM_RELEASE);
        throw windows_error("Could not start the bootstrap thread", code);
    }

    const ULONGLONG started = GetTickCount64();
    const HANDLE handles[] = {thread.get(), process};
    for (;;) {
        switch (WaitForMultipleObjects(2, handles, FALSE, 100)) {
        case WAIT_OBJECT_0: {
            DWORD exit_code = 0;
            GetExitCodeThread(thread.get(), &exit_code);
            VirtualFreeEx(process, memory, 0, MEM_RELEASE);
            session.poll(false);
            return exit_code;
        }
        case WAIT_OBJECT_0 + 1: throw std::runtime_error("The selected Minecraft instance has closed");
        case WAIT_TIMEOUT: session.poll(GetTickCount64() - started >= slow_after); break;
        default: throw std::runtime_error("Could not wait for the bootstrap thread"); // memory may still be in use
        }
    }
}

// Address of RavenAttach in the target, loading the bridge there first when needed.
void* load_bridge(HANDLE process, DWORD pid, const fs::path& bridge, Session& session) {
    BYTE* remote = remote_module(pid, bridge.wstring());
    if (!remote) {
        // kernel32 may forward LoadLibraryW, so translate it from the module that really contains it.
        const auto load = reinterpret_cast<BYTE*>(GetProcAddress(GetModuleHandleW(L"kernel32.dll"), "LoadLibraryW"));
        HMODULE owner = nullptr;
        GetModuleHandleExW(GET_MODULE_HANDLE_EX_FLAG_FROM_ADDRESS | GET_MODULE_HANDLE_EX_FLAG_UNCHANGED_REFCOUNT,
            reinterpret_cast<LPCWSTR>(load), &owner);
        wchar_t owner_path[32768]{};
        GetModuleFileNameW(owner, owner_path, static_cast<DWORD>(std::size(owner_path)));
        BYTE* remote_owner = remote_module(pid, owner_path);
        if (!remote_owner) throw std::runtime_error("The game loader module is unavailable");

        const std::wstring path = bridge.wstring();
        call_remote(process, remote_owner + (load - reinterpret_cast<BYTE*>(owner)), path.c_str(), (path.size() + 1) * sizeof(wchar_t), session);
        remote = remote_module(pid, path);
        if (!remote) throw std::runtime_error("The game could not load the Raven bootstrap library");
    }

    const Library local(LoadLibraryExW(bridge.c_str(), nullptr, DONT_RESOLVE_DLL_REFERENCES));
    if (!local) throw std::runtime_error("Could not read the embedded bootstrap entry point");
    const auto entry = reinterpret_cast<BYTE*>(GetProcAddress(local.get(), "RavenAttach"));
    if (!entry) throw std::runtime_error("Bootstrap entry point is missing");
    return remote + (entry - reinterpret_cast<BYTE*>(local.get()));
}

void copy_path(wchar_t (&target)[kBridgePathLength], const fs::path& path) {
    const std::wstring text = path.wstring();
    if (text.size() >= kBridgePathLength) throw std::runtime_error("Injection path is too long");
    std::ranges::copy(text, target);
}

bool has_stage(const std::string& report, std::string_view stage) {
    return report.find("\"stage\":\"" + std::string(stage) + "\"") != std::string::npos;
}

void run(const Target& target, const std::string& mode, const std::string& extra, const fs::path& package, Session& session, Result& result) {
    session.progress(0.02, L"Checking Minecraft");
    session.log("target=" + std::to_string(target.pid) + ", client=" + to_utf8(target.client) + ", x64=" + (target.x64 ? "true" : "false"));
    session.stage("target-validation");
    if (!target.x64) throw std::runtime_error("Select a 64-bit Minecraft instance");
    const Handle process(OpenProcess(SYNCHRONIZE | PROCESS_QUERY_INFORMATION | PROCESS_CREATE_THREAD | PROCESS_VM_OPERATION |
        PROCESS_VM_READ | PROCESS_VM_WRITE, FALSE, target.pid));
    if (!process) throw windows_error("Could not access this Minecraft instance");
    if (!alive(target)) throw std::runtime_error("The selected Minecraft instance has closed");

    session.stage("payload-preparation");
    Library downloaded;
    if (!package.empty()) {
        downloaded.reset(LoadLibraryExW(package.c_str(), nullptr, LOAD_LIBRARY_AS_IMAGE_RESOURCE | LOAD_LIBRARY_AS_DATAFILE_EXCLUSIVE));
        if (!downloaded) throw std::runtime_error("Could not open the downloaded client payload");
    }
    const HMODULE source = downloaded.get();
    session.log("payload-source=" + (package.empty() ? std::string("embedded") : to_utf8(package.wstring())));
    session.log("payload-build-info=" + resource_text(RID_BUILD_INFO, source));
    session.progress(0.04, L"Preparing client");
    const fs::path bridge = extract(RID_BRIDGE, L"RavenBridge.dll", source);
    const fs::path agent = extract(RID_AGENT, L"raven-agent.jar", source);
    session.progress(0.08, L"Preparing client");
    const fs::path hooks = extract(RID_HOOKS, L"raven-hooks.jar", source);
    const fs::path core = extract(RID_CLIENT, L"raven-core.jar", source);
    session.progress(0.12, L"Connecting to Minecraft", true);
    session.log("agent-sha256=" + to_utf8(agent.parent_path().filename().wstring()));
    session.log("core-sha256=" + to_utf8(core.parent_path().filename().wstring()));

    const fs::path request = session.file(L"request.txt");
    const fs::path status = session.file(L"status.json");
    const std::string request_text = "mode=" + mode + "\ncore=" + to_utf8(core.wstring()) + "\nhooks=" + to_utf8(hooks.wstring()) +
        "\nagent=" + to_utf8(agent.wstring()) + "\nstatus=" + to_utf8(status.wstring()) + "\nclientHint=" + to_utf8(target.client) + "\n" + extra;
    write_file(request, request_text);
    session.log("operation=" + mode);

    session.stage("bootstrap-loading");
    void* entry = load_bridge(process.get(), target.pid, bridge, session);
    auto parameters = std::make_unique<BridgeParameters>();
    parameters->magic = kBridgeMagic;
    parameters->protocol = kBridgeProtocol;
    copy_path(parameters->agent, agent);
    copy_path(parameters->request, request);

    const auto run_agent = [&] {
        session.stage("agent-attachment");
        session.progress(0.14, mode == "detach" ? L"Unloading client" : L"Connecting to Minecraft", true);
        const DWORD code = call_remote(process.get(), entry, parameters.get(), sizeof(BridgeParameters), session);
        session.log("bootstrap-exit=" + std::to_string(code));
        session.stage("agent-report");
        result.report = read_file(status);
        return code;
    };
    DWORD code = run_agent();

    // Screen-capture hiding depends on the graphics driver: retry without it when only that part failed.
    bool without_stream_proof = false;
    if (mode == "inject" && code == 0 && !has_stage(result.report, "ready") &&
        result.report.find("\"streamSpoofFallback\":true") != std::string::npos) {
        without_stream_proof = true;
        std::error_code ignored;
        fs::rename(session.file(L"failure.txt"), session.file(L"streamspoof-failure.txt"), ignored);
        fs::rename(status, session.file(L"streamspoof-status.json"), ignored);
        session.log("streamspoof-fallback " + read_file(session.file(L"message.txt")));
        write_file(request, request_text + "streamSpoof=off\n");
        code = run_agent();
    }

    if (code != 0) {
        result.message = L"Could not connect to Minecraft (" + std::to_wstring(code) + L")";
        return;
    }
    result.ready = has_stage(result.report, "ready");
    result.detached = has_stage(result.report, "detached");
    for (const auto stage : {"runtime-probed", "frame-probed", "mapping-probed", "payload-probed", "weave-probed", "schema-probed", "state-probed"}) {
        result.probed = result.probed || has_stage(result.report, stage);
    }
    result.message = result.ready ? L"Injected" : result.detached ? L"Unloaded" : result.probed ? L"Minecraft runtime verified"
        : L"Operation did not finish. Report saved.";
    if (const std::string message = read_file(session.file(L"message.txt")); !message.empty()) result.message = to_wide(message);
    if (result.ready && without_stream_proof) result.message = L"Injected without StreamProof";
    if (result.ready) session.progress(1, L"Injected");
    if (result.detached) session.progress(1, L"Unloaded");
}

} // namespace

Result attach(const Target& target, const std::string& mode, const std::string& extra, const fs::path& package, const ProgressCallback& progress) {
    Result result;
    std::unique_ptr<Session> session;
    try {
        session = std::make_unique<Session>(progress);
        result.session = session->directory();
        run(target, mode, extra, package, *session, result);
    } catch (const std::exception& error) {
        result.ready = result.probed = result.detached = false;
        result.message = to_wide(error.what());
    }
    if (session) {
        try {
            session->log("result: " + to_utf8(result.message));
            write_file(session->file(L"result.json"), to_json(result));
        } catch (const std::exception&) {
            // The result is still returned to the caller.
        }
    }
    return result;
}

std::string to_json(const Result& result) {
    const auto flag = [](bool value) { return value ? "true" : "false"; };
    return std::string("{\"ready\":") + flag(result.ready) + ",\"probed\":" + flag(result.probed) + ",\"detached\":" + flag(result.detached) +
        ",\"message\":" + json_string(to_utf8(result.message)) + ",\"session\":" + json_string(to_utf8(result.session.wstring())) +
        ",\"report\":" + (result.report.empty() ? "null" : result.report) + "}";
}

} // namespace raven
