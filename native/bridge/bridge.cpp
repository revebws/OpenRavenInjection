// RavenBridge.dll: loads the Java agent into the JVM of the current process.
//
// Two ways in:
//   - RavenAttach, started by the injector with CreateRemoteThread;
//   - NativeBridge.attach, called by the Forge mod from inside the game.
#include <windows.h>

#include <jni.h>

#include <cwchar>
#include <string>

#include "../common/bridge_protocol.h"

using raven::BridgeParameters;
using raven::BridgeResult;

namespace {

using GetCreatedJavaVMs = jint(JNICALL*)(JavaVM**, jsize, jsize*);
using AgentOnAttach = jint(JNICALL*)(JavaVM*, char*, void*);

std::string utf8(const wchar_t* text) {
    const int size = WideCharToMultiByte(CP_UTF8, 0, text, -1, nullptr, 0, nullptr, nullptr);
    if (size <= 1) return {};
    std::string result(static_cast<std::size_t>(size), '\0');
    WideCharToMultiByte(CP_UTF8, 0, text, -1, result.data(), size, nullptr, nullptr);
    result.pop_back();
    return result;
}

bool terminated(const wchar_t* text) {
    return std::wmemchr(text, L'\0', raven::kBridgePathLength) != nullptr;
}

// <java home>\bin\server\jvm.dll -> <java home>\bin\instrument.dll
std::wstring instrument_library(HMODULE jvm) {
    std::wstring path(32768, L'\0');
    const DWORD length = GetModuleFileNameW(jvm, path.data(), static_cast<DWORD>(path.size()));
    if (length == 0 || length >= path.size()) return {};
    path.resize(length);
    for (int i = 0; i < 2; ++i) {
        const auto slash = path.find_last_of(L"\\/");
        if (slash == std::wstring::npos) return {};
        path.resize(slash);
    }
    return path + L"\\instrument.dll";
}

BridgeResult load_agent(JavaVM* vm, JNIEnv* env, HMODULE jvm, const wchar_t* agent, const wchar_t* request) {
    const std::wstring library = instrument_library(jvm);
    const HMODULE instrument = library.empty() ? nullptr : LoadLibraryW(library.c_str());
    if (!instrument) return BridgeResult::NoInstrumentLibrary;

    const auto attach = reinterpret_cast<AgentOnAttach>(GetProcAddress(instrument, "Agent_OnAttach"));
    if (!attach) return BridgeResult::NoAgentEntry;

    std::string options = utf8(agent) + "=" + utf8(request);
    const jint status = attach(vm, options.data(), nullptr);
    if (env->ExceptionCheck()) {
        env->ExceptionClear();
        return BridgeResult::AgentException;
    }
    return status == 0 ? BridgeResult::Ok : BridgeResult::AgentFailed;
}

BridgeResult attach_from_remote_thread(const BridgeParameters* parameters) {
    if (!parameters) return BridgeResult::NoParameters;
    if (parameters->magic != raven::kBridgeMagic || parameters->protocol != raven::kBridgeProtocol) {
        return BridgeResult::BadProtocol;
    }
    if (!terminated(parameters->agent) || !terminated(parameters->request)) return BridgeResult::BadPath;

    const HMODULE jvm = GetModuleHandleW(L"jvm.dll");
    if (!jvm) return BridgeResult::NoJvm;

    const auto created = reinterpret_cast<GetCreatedJavaVMs>(GetProcAddress(jvm, "JNI_GetCreatedJavaVMs"));
    JavaVM* vm = nullptr;
    jsize count = 0;
    if (!created || created(&vm, 1, &count) != JNI_OK || count != 1 || !vm) return BridgeResult::NoJavaVm;

    JNIEnv* env = nullptr;
    char name[] = "Raven Injection bootstrap";
    JavaVMAttachArgs arguments{JNI_VERSION_1_8, name, nullptr};
    if (vm->AttachCurrentThread(reinterpret_cast<void**>(&env), &arguments) != JNI_OK) {
        return BridgeResult::ThreadAttachFailed;
    }
    const BridgeResult result = load_agent(vm, env, jvm, parameters->agent, parameters->request);
    vm->DetachCurrentThread();
    return result;
}

std::wstring to_wide(JNIEnv* env, jstring text) {
    const jchar* chars = env->GetStringChars(text, nullptr);
    if (!chars) return {};
    std::wstring result(reinterpret_cast<const wchar_t*>(chars), static_cast<std::size_t>(env->GetStringLength(text)));
    env->ReleaseStringChars(text, chars);
    return result;
}

} // namespace

extern "C" __declspec(dllexport) DWORD WINAPI RavenAttach(LPVOID parameters) {
    return static_cast<DWORD>(attach_from_remote_thread(static_cast<const BridgeParameters*>(parameters)));
}

extern "C" JNIEXPORT jint JNICALL Java_io_github_raveninjection_forge_NativeBridge_attach(
    JNIEnv* env, jclass, jstring agent, jstring request) {
    const HMODULE jvm = GetModuleHandleW(L"jvm.dll");
    if (!jvm) return static_cast<jint>(BridgeResult::NoJvm);
    JavaVM* vm = nullptr;
    if (env->GetJavaVM(&vm) != JNI_OK) return static_cast<jint>(BridgeResult::NoJavaVm);
    const std::wstring agent_path = to_wide(env, agent);
    const std::wstring request_path = to_wide(env, request);
    return static_cast<jint>(load_agent(vm, env, jvm, agent_path.c_str(), request_path.c_str()));
}
