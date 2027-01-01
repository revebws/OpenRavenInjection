#include "updates.h"

#include <windows.h>
#include <winhttp.h>

#include <array>
#include <charconv>
#include <optional>

#include "config.h"
#include "payload.h"
#include "resource_ids.h"
#include "util.h"

namespace fs = std::filesystem;

namespace raven {
namespace {

constexpr bool kEnabled = RAVEN_AUTO_UPDATE && sizeof(RAVEN_REPOSITORY) > 1;
constexpr std::size_t kMaxDownload = 256u * 1024 * 1024;

struct InternetCloser {
    using pointer = HINTERNET;
    void operator()(HINTERNET handle) const { WinHttpCloseHandle(handle); }
};
using Internet = std::unique_ptr<HINTERNET, InternetCloser>;

struct Response {
    DWORD status = 0;
    std::string body;
};

bool trusted_host(const std::wstring& host) {
    return host == L"api.github.com" || host == L"github.com" || host.ends_with(L".githubusercontent.com");
}

// WinHTTP follows redirects itself; the final host is checked before anything is read.
Response get(const std::string& address, const wchar_t* accept, const std::function<void(double)>& progress = {}) {
    const std::wstring url = to_wide(address);
    URL_COMPONENTS parts{};
    parts.dwStructSize = sizeof(parts);
    parts.dwHostNameLength = parts.dwUrlPathLength = parts.dwExtraInfoLength = static_cast<DWORD>(-1);
    if (!WinHttpCrackUrl(url.c_str(), 0, 0, &parts)) throw std::runtime_error("The update URL is invalid");
    const std::wstring host = lower({parts.lpszHostName, parts.dwHostNameLength});
    if (parts.nScheme != INTERNET_SCHEME_HTTPS || !trusted_host(host)) throw std::runtime_error("The update URL is outside GitHub HTTPS");
    const std::wstring path(parts.lpszUrlPath, parts.dwUrlPathLength + parts.dwExtraInfoLength);

    const Internet session(WinHttpOpen(L"RavenInjection/" RAVEN_VERSION, WINHTTP_ACCESS_TYPE_AUTOMATIC_PROXY, nullptr, nullptr, 0));
    if (!session) throw windows_error("The update connection could not be opened");
    WinHttpSetTimeouts(session.get(), 5000, 5000, 10000, 15000);
    const Internet connection(WinHttpConnect(session.get(), host.c_str(), INTERNET_DEFAULT_HTTPS_PORT, 0));
    const Internet request(connection ? WinHttpOpenRequest(connection.get(), L"GET", path.c_str(), nullptr, nullptr, nullptr, WINHTTP_FLAG_SECURE) : nullptr);
    if (!request) throw windows_error("The update connection could not be opened");
    if (!WinHttpSendRequest(request.get(), accept, static_cast<DWORD>(-1), nullptr, 0, 0, 0) || !WinHttpReceiveResponse(request.get(), nullptr)) {
        throw std::runtime_error("The update server could not be reached");
    }

    wchar_t final_url[4096]{};
    DWORD size = sizeof(final_url);
    URL_COMPONENTS final_parts{};
    final_parts.dwStructSize = sizeof(final_parts);
    final_parts.dwHostNameLength = static_cast<DWORD>(-1);
    if (!WinHttpQueryOption(request.get(), WINHTTP_OPTION_URL, final_url, &size) || !WinHttpCrackUrl(final_url, 0, 0, &final_parts) ||
        final_parts.nScheme != INTERNET_SCHEME_HTTPS || !trusted_host(lower({final_parts.lpszHostName, final_parts.dwHostNameLength}))) {
        throw std::runtime_error("The update URL is outside GitHub HTTPS");
    }

    Response response;
    size = sizeof(response.status);
    WinHttpQueryHeaders(request.get(), WINHTTP_QUERY_STATUS_CODE | WINHTTP_QUERY_FLAG_NUMBER, nullptr, &response.status, &size, nullptr);
    DWORD total = 0;
    size = sizeof(total);
    WinHttpQueryHeaders(request.get(), WINHTTP_QUERY_CONTENT_LENGTH | WINHTTP_QUERY_FLAG_NUMBER, nullptr, &total, &size, nullptr);
    std::array<char, 65536> buffer;
    for (;;) {
        DWORD read = 0;
        if (!WinHttpReadData(request.get(), buffer.data(), static_cast<DWORD>(buffer.size()), &read)) {
            throw std::runtime_error("The update download was interrupted");
        }
        if (read == 0) break;
        if (response.body.size() + read > kMaxDownload) throw std::runtime_error("The update response exceeds its size limit");
        response.body.append(buffer.data(), read);
        if (progress && total) progress(static_cast<double>(response.body.size()) / total);
    }
    return response;
}

// First string value of "key" at or after start. Enough for GitHub's machine-generated JSON.
std::string json_value(const std::string& json, std::string_view key, std::size_t start = 0) {
    std::size_t at = json.find("\"" + std::string(key) + "\"", start);
    if (at == std::string::npos) return {};
    at = json.find_first_not_of(" \t\r\n:", at + key.size() + 2);
    if (at == std::string::npos || json[at] != '"') return {};
    const std::size_t end = json.find('"', at + 1);
    return end == std::string::npos ? std::string() : json.substr(at + 1, end - at - 1);
}

using Version = std::array<int, 3>;

std::optional<Version> parse_version(std::string_view text) {
    if (text.starts_with('v')) text.remove_prefix(1);
    Version version{};
    for (std::size_t i = 0; i < version.size(); ++i) {
        const auto [next, error] = std::from_chars(text.data(), text.data() + text.size(), version[i]);
        if (error != std::errc()) return std::nullopt;
        text.remove_prefix(static_cast<std::size_t>(next - text.data()));
        if (i < 2) {
            if (!text.starts_with('.')) return std::nullopt;
            text.remove_prefix(1);
        }
    }
    return text.empty() ? std::optional(version) : std::nullopt;
}

} // namespace

Update check_update() {
    Update update;
    update.enabled = kEnabled;
    if (!kEnabled) return update;

    const Response response = get("https://api.github.com/repos/" RAVEN_REPOSITORY "/releases/latest",
        L"Accept: application/vnd.github+json\r\nX-GitHub-Api-Version: 2022-11-28");
    if (response.status == 404) throw std::runtime_error("No published release is available");
    if (response.status != 200) throw std::runtime_error("Update check returned HTTP " + std::to_string(response.status));
    const std::string tag = json_value(response.body, "tag_name");
    const auto latest = parse_version(tag);
    const auto current = parse_version(RAVEN_VERSION);
    if (!latest || !current) throw std::runtime_error("Release tags must use vMAJOR.MINOR.PATCH");
    update.latest = tag.substr(tag.starts_with('v') ? 1 : 0);
    if (*latest <= *current) return update;

    update.download_url = "https://github.com/" RAVEN_REPOSITORY "/releases/download/" + tag + "/RavenInjection.exe";
    update.checksum_url = update.download_url + ".sha256";
    if (response.body.find("\"" + update.download_url + "\"") == std::string::npos) {
        throw std::runtime_error("The latest release has no RavenInjection.exe asset");
    }
    if (response.body.find("\"" + update.checksum_url + "\"") == std::string::npos) {
        throw std::runtime_error("The release has no SHA-256 checksum");
    }
    update.available = true;
    return update;
}

fs::path download_update(const Update& update, const std::function<void(double)>& progress) {
    const Response checksum = get(update.checksum_url, L"Accept: application/octet-stream");
    std::string digest = checksum.body.substr(0, 64);
    for (char& c : digest) c = static_cast<char>(c >= 'A' && c <= 'F' ? c + 32 : c);
    if (checksum.status != 200 || digest.size() != 64 || digest.find_first_not_of("0123456789abcdef") != std::string::npos) {
        throw std::runtime_error("The update checksum is missing or invalid");
    }

    const fs::path directory = data_directory() / L"updates" / L"payloads" / to_wide(digest);
    const fs::path target = directory / L"RavenInjection.exe";
    const auto valid = [&](const std::string& data) { return !data.empty() && sha256(std::as_bytes(std::span(data))) == digest; };
    if (!valid(read_file(target))) {
        const Response file = get(update.download_url, L"Accept: application/octet-stream", progress);
        if (file.status != 200) throw std::runtime_error("The update download is incomplete");
        if (!valid(file.body)) throw std::runtime_error("The update checksum does not match");
        fs::create_directories(directory);
        const fs::path pending = directory / to_wide("RavenInjection.pending-" + random_hex(8));
        write_file(pending, file.body);
        if (!MoveFileExW(pending.c_str(), target.c_str(), MOVEFILE_REPLACE_EXISTING | MOVEFILE_WRITE_THROUGH)) {
            throw windows_error("Could not save the downloaded release");
        }
    }

    const HMODULE module = LoadLibraryExW(target.c_str(), nullptr, LOAD_LIBRARY_AS_IMAGE_RESOURCE | LOAD_LIBRARY_AS_DATAFILE_EXCLUSIVE);
    if (!module) throw std::runtime_error("Could not inspect the update build");
    std::string info;
    try {
        info = resource_text(RID_BUILD_INFO, module);
        for (const int id : {RID_BRIDGE, RID_AGENT, RID_HOOKS, RID_CLIENT}) resource(id, module);
    } catch (...) {
        FreeLibrary(module);
        throw;
    }
    FreeLibrary(module);
    if (json_value(info, "version") != update.latest) throw std::runtime_error("The update version does not match its release tag");
    if (info.find("\"bridgeProtocol\":1") == std::string::npos) throw std::runtime_error("The downloaded file is not a release injector");
    return target;
}

fs::path prepare_package(const std::function<void(double, const std::wstring&)>& progress) {
    if (!kEnabled) return {};
    progress(0, L"Checking for updates");
    const Update update = check_update();
    if (!update.available) return {};
    return download_update(update, [&](double part) { progress(part, L"Downloading update"); });
}

std::string update_json(const Update& update) {
    return std::string("{\"enabled\":") + (update.enabled ? "true" : "false") + ",\"version\":\"" RAVEN_VERSION "\",\"updateAvailable\":" +
        (update.available ? "true" : "false") + ",\"latestVersion\":" + (update.latest.empty() ? "null" : json_string(update.latest)) +
        ",\"repository\":\"" RAVEN_REPOSITORY "\"}";
}

} // namespace raven
