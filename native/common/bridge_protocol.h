#pragma once
#include <cstdint>

// Shared between the injector and RavenBridge.dll. The injector copies one BridgeParameters
// into the game and starts RavenAttach on it.
namespace raven {

constexpr std::uint32_t kBridgeMagic = 0x31564952; // "RIV1" in memory
constexpr std::uint32_t kBridgeProtocol = 1;
constexpr std::size_t kBridgePathLength = 2048;

struct BridgeParameters {
    std::uint32_t magic;
    std::uint32_t protocol;
    wchar_t agent[kBridgePathLength];   // java agent jar
    wchar_t request[kBridgePathLength]; // request.txt of the session
};
static_assert(sizeof(BridgeParameters) == 0x2008);

// Exit code of the RavenAttach thread.
enum class BridgeResult : unsigned {
    Ok = 0,
    NoParameters = 10,
    BadProtocol = 11,
    BadPath = 12,
    NoJvm = 13,
    NoJavaVm = 14,
    ThreadAttachFailed = 15,
    NoInstrumentLibrary = 16,
    NoAgentEntry = 17,
    AgentFailed = 18,
    AgentException = 19,
};

} // namespace raven
