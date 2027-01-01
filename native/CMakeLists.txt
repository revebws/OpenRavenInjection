cmake_minimum_required(VERSION 3.20)
project(RavenInjection LANGUAGES CXX RC)

set(CMAKE_CXX_STANDARD 20)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_EXTENSIONS OFF)
set(CMAKE_MSVC_RUNTIME_LIBRARY "MultiThreaded$<$<CONFIG:Debug>:Debug>") # no VC++ redistributable needed

# Filled in by Gradle (see the root build.gradle).
set(RAVEN_VERSION "0.0.0" CACHE STRING "Version, MAJOR.MINOR.PATCH")
set(RAVEN_REPOSITORY "" CACHE STRING "GitHub owner/repo used by the updater")
set(RAVEN_AUTO_UPDATE "false" CACHE STRING "true to download newer releases before injecting")
set(RAVEN_PAYLOAD "" CACHE PATH "Directory with agent.jar, hooks.jar, client.jar and forge-loader.jar")
set(RAVEN_JDK "" CACHE PATH "JDK providing jni.h")

add_compile_options(/W4 /permissive- /utf-8 /EHsc)
add_compile_definitions(UNICODE _UNICODE NOMINMAX WIN32_LEAN_AND_MEAN _WIN32_WINNT=0x0A00)

add_library(RavenBridge SHARED bridge/bridge.cpp)
target_include_directories(RavenBridge PRIVATE "${RAVEN_JDK}/include" "${RAVEN_JDK}/include/win32")
# Fixed place for resources.rc, whatever the configuration.
set_target_properties(RavenBridge PROPERTIES RUNTIME_OUTPUT_DIRECTORY "${CMAKE_CURRENT_BINARY_DIR}/$<0:>")

string(REPLACE "." ";" VERSION_PARTS "${RAVEN_VERSION}")
list(GET VERSION_PARTS 0 RAVEN_MAJOR)
list(GET VERSION_PARTS 1 RAVEN_MINOR)
list(GET VERSION_PARTS 2 RAVEN_PATCH)
file(TO_CMAKE_PATH "${RAVEN_PAYLOAD}" RAVEN_PAYLOAD)
configure_file(injector/build_info.json.in build_info.json @ONLY)
configure_file(injector/config.h.in config.h @ONLY)
configure_file(injector/resources.rc.in resources.rc @ONLY)

add_executable(RavenInjection WIN32
    injector/main.cpp injector/attach.cpp injector/forge_mod.cpp injector/payload.cpp
    injector/targets.cpp injector/updates.cpp injector/util.cpp injector/window.cpp
    "${CMAKE_CURRENT_BINARY_DIR}/resources.rc")
target_include_directories(RavenInjection PRIVATE "${CMAKE_CURRENT_BINARY_DIR}")
target_link_libraries(RavenInjection PRIVATE bcrypt d2d1 dwrite dwmapi ole32 shell32 user32 gdi32 winhttp uuid)
target_link_options(RavenInjection PRIVATE /MANIFEST:NO)
add_dependencies(RavenInjection RavenBridge)
set_property(SOURCE "${CMAKE_CURRENT_BINARY_DIR}/resources.rc" PROPERTY OBJECT_DEPENDS
    "${CMAKE_CURRENT_BINARY_DIR}/RavenBridge.dll;${RAVEN_PAYLOAD}/agent.jar;${RAVEN_PAYLOAD}/hooks.jar;${RAVEN_PAYLOAD}/client.jar;${RAVEN_PAYLOAD}/forge-loader.jar")
