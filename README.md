# OpenRavenInjection

Raven client for Minecraft **1.8.9**, either injected into a running game or installed as a Forge mod.
The build produces a single file: `dist/RavenInjection.exe`.

These sources were reconstructed from `RavenInjection.exe` **0.3.348**. They are not the original
sources: comments and some local variable names are lost.

## Building

```
build.bat
```

(or `gradlew dist`). Requirements:

- a JDK 17 (`JAVA_HOME`);
- Visual Studio 2022 or its Build Tools, with "Desktop development with C++";
- CMake (included with Visual Studio);
- Internet access the first time, for the libraries. Minecraft 1.8.9 is taken from `.minecraft` when
  it is installed there, and downloaded otherwise.

The version is set in `gradle.properties` (`ravenVersion`, as `X.Y.Z`).

## Usage

- **Injection**: start Minecraft 1.8.9 (64-bit Java), open the exe and click *Inject*.
- **Forge mod**: click *Install Forge mod* and choose the `mods` folder. The client then loads by
  itself when the game starts. Do not inject on top of it.

Command line: `--list`, `--inject PID`, `--unload PID`, `--probe PID`, `--install-forge [MODS_DIR]`,
`--check-update`, `--build-info`.

Logs are in `%LOCALAPPDATA%\RavenInjection\sessions`.

## Layout

| Folder | Content |
|---|---|
| `client/` | the client: modules, interface, scripts, mixins (Java 17, downgraded to Java 8 by JvmDowngrader) |
| `agent/` | the Java agent: detects the game client, translates names and weaves the mixins into the running game (Java 8) |
| `hooks/` | small classes placed in the game's class loader (Java 8) |
| `forge/` | Forge loader, which starts the same agent from inside the game |
| `native/bridge/` | `RavenBridge.dll`: attaches the agent to the JVM |
| `native/injector/` | the exe: interface, detection, injection, mod installation, updates |
| `libs/` | relocated third-party libraries, kept compiled (ASM, Mixin, ViaVersion...) |
| `buildSrc/` | Gradle tasks: renamed Minecraft jar, relocation |

The Forge mod jar is not stored in the exe. The exe assembles it on installation from the content it
already embeds, which avoids doubling its size.

## Good to know

- **Still binary**: `RavenStreamBridge.dll` and `RavenStreamPresenter.exe`
  (`client/src/main/resources/META-INF/raven-stream/`), which hide the client from screen captures
  (StreamProof), and the libraries in `libs/`.
- **Automatic updates are disabled**: they pointed to the original author's GitHub repository and would
  have replaced this build. To use them, publish `vX.Y.Z` releases containing `RavenInjection.exe` and
  `RavenInjection.exe.sha256`, then set `updateRepository` and `autoUpdate=true` in `gradle.properties`.
- **Random**: in the client, use `ThreadLocalRandom.current().nextInt(min, max)`.
  `new Random().nextInt(min, max)` compiles but does not exist in Java 8.

## License and credits

Raven bS is copyright (c) 2026 Strangerrrs, under the MIT License. See
[LICENSE](client/src/main/resources/LICENSE) and [NOTICE.md](client/src/main/resources/NOTICE.md) for the
other projects and their licenses; the AutoPlace module is under GPL-3.0-only. The injector and agent are
based on the work of aurorq3.
