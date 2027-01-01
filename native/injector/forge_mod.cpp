#include "forge_mod.h"

#include <shlobj.h>

#include <array>
#include <cstring>
#include <string>
#include <vector>

#include "config.h"
#include "payload.h"
#include "resource_ids.h"
#include "util.h"

namespace fs = std::filesystem;

// The Forge mod is a small loader jar plus the same payload as the injector. To avoid carrying
// that payload twice, the exe only embeds the loader and adds the payload here, uncompressed.
namespace raven {
namespace {

std::uint32_t crc32(std::span<const std::byte> data) {
    static const auto table = [] {
        std::array<std::uint32_t, 256> values{};
        for (std::uint32_t i = 0; i < 256; ++i) {
            std::uint32_t value = i;
            for (int bit = 0; bit < 8; ++bit) value = value & 1 ? 0xEDB88320u ^ (value >> 1) : value >> 1;
            values[i] = value;
        }
        return values;
    }();
    std::uint32_t crc = ~0u;
    for (const std::byte byte : data) crc = table[(crc ^ static_cast<std::uint32_t>(byte)) & 0xFF] ^ (crc >> 8);
    return ~crc;
}

template <typename T>
void put(std::string& out, T value) {
    out.append(reinterpret_cast<const char*>(&value), sizeof(value));
}

template <typename T>
T get(const std::string& data, std::size_t offset) {
    T value;
    if (offset + sizeof(T) > data.size()) throw std::runtime_error("The embedded Forge loader is damaged");
    std::memcpy(&value, data.data() + offset, sizeof(T));
    return value;
}

// Appends stored entries to an existing zip.
class ZipAppender {
public:
    explicit ZipAppender(std::string archive) : data_(std::move(archive)) {
        const std::size_t end = data_.rfind("PK\x05\x06");
        if (end == std::string::npos) throw std::runtime_error("The embedded Forge loader is damaged");
        count_ = get<std::uint16_t>(data_, end + 10);
        const auto size = get<std::uint32_t>(data_, end + 12);
        const auto offset = get<std::uint32_t>(data_, end + 16);
        if (offset > data_.size() || size > data_.size() - offset) throw std::runtime_error("The embedded Forge loader is damaged");
        directory_ = data_.substr(offset, size);
        data_.resize(offset);
    }

    void add(const std::string& name, std::span<const std::byte> content) {
        std::string common;
        put<std::uint16_t>(common, 10);     // version needed
        put<std::uint16_t>(common, 0);      // flags
        put<std::uint16_t>(common, 0);      // stored
        put<std::uint16_t>(common, 0);      // time
        put<std::uint16_t>(common, 0x0021); // 1980-01-01
        put<std::uint32_t>(common, crc32(content));
        put<std::uint32_t>(common, static_cast<std::uint32_t>(content.size()));
        put<std::uint32_t>(common, static_cast<std::uint32_t>(content.size()));
        put<std::uint16_t>(common, static_cast<std::uint16_t>(name.size()));
        put<std::uint16_t>(common, 0); // extra field

        const auto offset = static_cast<std::uint32_t>(data_.size());
        data_ += "PK\x03\x04" + common + name;
        data_.append(reinterpret_cast<const char*>(content.data()), content.size());

        directory_ += "PK\x01\x02";
        put<std::uint16_t>(directory_, 10); // version made by
        directory_ += common;
        put<std::uint16_t>(directory_, 0); // comment
        put<std::uint16_t>(directory_, 0); // disk
        put<std::uint16_t>(directory_, 0); // internal attributes
        put<std::uint32_t>(directory_, 0); // external attributes
        put<std::uint32_t>(directory_, offset);
        directory_ += name;
        ++count_;
    }

    std::string finish() {
        const auto offset = static_cast<std::uint32_t>(data_.size());
        data_ += directory_;
        data_ += "PK\x05\x06";
        put<std::uint32_t>(data_, 0); // disks
        put<std::uint16_t>(data_, count_);
        put<std::uint16_t>(data_, count_);
        put<std::uint32_t>(data_, static_cast<std::uint32_t>(directory_.size()));
        put<std::uint32_t>(data_, offset);
        put<std::uint16_t>(data_, 0); // comment
        return std::move(data_);
    }

private:
    std::string data_;
    std::string directory_;
    std::uint16_t count_ = 0;
};

bool is_our_mod(const std::wstring& name) {
    return name.starts_with(L"RavenInjection-") && name.ends_with(L"-forge.jar");
}

} // namespace

fs::path default_mods_directory() {
    wchar_t* folder = nullptr;
    const HRESULT result = SHGetKnownFolderPath(FOLDERID_RoamingAppData, 0, nullptr, &folder);
    const fs::path base = SUCCEEDED(result) ? folder : L"";
    CoTaskMemFree(folder);
    return base.empty() ? base : base / L".minecraft" / L"mods";
}

fs::path install_forge_mod(const fs::path& mods) {
    if (mods.empty()) throw std::runtime_error("Select a mods folder");
    fs::create_directories(mods);

    ZipAppender jar(resource_text(RID_FORGE_LOADER));
    jar.add("raven/RavenBridge.dll", resource(RID_BRIDGE));
    jar.add("raven/raven-agent.jar", resource(RID_AGENT));
    jar.add("raven/raven-hooks.jar", resource(RID_HOOKS));
    jar.add("raven/raven-core.jar", resource(RID_CLIENT));

    const fs::path target = mods / L"RavenInjection-" RAVEN_VERSION L"-forge.jar";
    const fs::path pending = mods / L"RavenInjection.pending";
    write_file(pending, jar.finish());
    if (!MoveFileExW(pending.c_str(), target.c_str(), MOVEFILE_REPLACE_EXISTING)) {
        const DWORD code = GetLastError();
        std::error_code ignored;
        fs::remove(pending, ignored);
        throw windows_error("Could not install the mod. Close Minecraft and retry", code);
    }
    // Forge would load two versions side by side.
    for (const auto& entry : fs::directory_iterator(mods)) {
        std::error_code ignored;
        if (entry.path() != target && is_our_mod(entry.path().filename().wstring())) fs::remove(entry.path(), ignored);
    }
    return target;
}

} // namespace raven
