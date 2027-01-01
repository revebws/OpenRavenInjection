#include "targets.h"

#include <tlhelp32.h>

#include <algorithm>

#include "util.h"

namespace raven {

static bool contains(const std::wstring& text, const wchar_t* part) {
    return text.find(part) != std::wstring::npos;
}

static std::wstring client_name(const std::wstring& title) {
    static constexpr std::pair<const wchar_t*, const wchar_t*> clients[] = {
        {L"aetheris", L"Aetheris"}, {L"arcadium", L"Arcadium"}, {L"lunar", L"Lunar"}, {L"badlion", L"Badlion"},
        {L"oneclient", L"OneClient"}, {L"one client", L"OneClient"}, {L"forge", L"Forge"},
    };
    for (const auto& [part, name] : clients) {
        if (contains(title, part)) return name;
    }
    return L"Minecraft";
}

BYTE* remote_module(DWORD pid, const std::wstring& name) {
    const Handle snapshot(CreateToolhelp32Snapshot(TH32CS_SNAPMODULE | TH32CS_SNAPMODULE32, pid));
    if (snapshot.get() == INVALID_HANDLE_VALUE) return nullptr;
    const std::wstring wanted = lower(name);
    const bool full_path = wanted.find(L'\\') != std::wstring::npos;
    MODULEENTRY32W entry{};
    entry.dwSize = sizeof(entry);
    for (BOOL more = Module32FirstW(snapshot.get(), &entry); more; more = Module32NextW(snapshot.get(), &entry)) {
        if (lower(full_path ? entry.szExePath : entry.szModule) == wanted) return entry.modBaseAddr;
    }
    return nullptr;
}

static FILETIME creation_time(HANDLE process) {
    FILETIME created{}, exited{}, kernel{}, user{};
    GetProcessTimes(process, &created, &exited, &kernel, &user);
    return created;
}

static BOOL CALLBACK visit(HWND window, LPARAM parameter) {
    auto& targets = *reinterpret_cast<std::vector<Target>*>(parameter);
    DWORD pid = 0;
    if (!IsWindowVisible(window) || !GetWindowThreadProcessId(window, &pid) || pid == GetCurrentProcessId()) return TRUE;
    if (std::ranges::any_of(targets, [&](const Target& known) { return known.pid == pid; })) return TRUE;

    wchar_t title[1024]{};
    wchar_t type[128]{};
    GetWindowTextW(window, title, static_cast<int>(std::size(title)));
    GetClassNameW(window, type, static_cast<int>(std::size(type)));
    const std::wstring title_key = lower(title);
    const std::wstring type_key = lower(type);
    const bool known_title = std::ranges::any_of(
        std::initializer_list<const wchar_t*>{L"minecraft", L"aetheris", L"arcadium", L"lunar", L"badlion", L"oneclient"},
        [&](const wchar_t* part) { return contains(title_key, part); });
    const bool known_type = contains(type_key, L"lwjgl") || contains(type_key, L"glfw");
    if ((!known_title && !known_type) || !remote_module(pid, L"jvm.dll")) return TRUE;

    const Handle process(OpenProcess(PROCESS_QUERY_LIMITED_INFORMATION, FALSE, pid));
    if (!process) return TRUE;
    USHORT emulated = 0, native = 0;
    if (!IsWow64Process2(process.get(), &emulated, &native)) return TRUE;

    Target target;
    target.pid = pid;
    target.window = window;
    target.created = creation_time(process.get());
    target.title = title;
    target.client = client_name(title_key);
    target.x64 = emulated == IMAGE_FILE_MACHINE_UNKNOWN && native == IMAGE_FILE_MACHINE_AMD64;
    targets.push_back(std::move(target));
    return TRUE;
}

std::vector<Target> find_targets() {
    std::vector<Target> targets;
    EnumWindows(visit, reinterpret_cast<LPARAM>(&targets));
    return targets;
}

bool alive(const Target& target) {
    const Handle process(OpenProcess(PROCESS_QUERY_LIMITED_INFORMATION | SYNCHRONIZE, FALSE, target.pid));
    if (!process || WaitForSingleObject(process.get(), 0) == WAIT_OBJECT_0) return false;
    const FILETIME created = creation_time(process.get());
    return CompareFileTime(&created, &target.created) == 0;
}

} // namespace raven
