package io.github.raveninjection.forge;

import java.nio.file.Path;

/** Entry point of RavenBridge.dll, which hands an agent jar to the JVM it runs in. */
final class NativeBridge {
    private NativeBridge() {
    }

    static void load(Path library) {
        System.load(library.toAbsolutePath().toString());
    }

    /** Returns 0 on success, or a BridgeResult code (native/common/bridge_protocol.h). */
    static native int attach(String agent, String request);
}
