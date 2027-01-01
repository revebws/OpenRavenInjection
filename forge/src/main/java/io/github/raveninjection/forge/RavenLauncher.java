package io.github.raveninjection.forge;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.UUID;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Does from inside the game what RavenInjection.exe does from outside: unpacks the payload,
 * writes a session request and starts the agent.
 */
final class RavenLauncher {
    private static final Logger LOGGER = LogManager.getLogger("RavenInjection");

    private RavenLauncher() {
    }

    /** The agent waits for the render thread, so this must not run on it. */
    static void start() {
        Thread thread = new Thread(() -> {
            try {
                launch();
            } catch (Throwable error) {
                LOGGER.error("Raven could not be started", error);
            }
        }, "Raven loader");
        thread.setDaemon(true);
        thread.start();
    }

    private static void launch() throws Exception {
        if (!System.getProperty("os.name").startsWith("Windows") || !"64".equals(System.getProperty("sun.arch.data.model"))) {
            throw new IllegalStateException("64-bit Java on Windows is required");
        }

        Path root = Paths.get(System.getenv("LOCALAPPDATA"), "RavenInjection");
        Path bridge = extract(root, "RavenBridge.dll");
        Path agent = extract(root, "raven-agent.jar");
        Path hooks = extract(root, "raven-hooks.jar");
        Path core = extract(root, "raven-core.jar");
        Path session = Files.createDirectories(root.resolve("sessions").resolve(UUID.randomUUID().toString().replace("-", "")));
        Path request = session.resolve("request.txt");
        Path status = session.resolve("status.json");
        String text = "mode=inject\ncore=" + core + "\nhooks=" + hooks + "\nagent=" + agent + "\nstatus=" + status + "\nclientHint=Forge\n";

        NativeBridge.load(bridge);
        String report = attach(agent, request, text, status);
        if (!isReady(report) && report.contains("\"streamSpoofFallback\":true")) {
            LOGGER.warn("StreamProof is unavailable on this computer, starting without it");
            Files.move(status, session.resolve("streamspoof-status.json"), StandardCopyOption.REPLACE_EXISTING);
            report = attach(agent, request, text + "streamSpoof=off\n", status);
        }

        if (isReady(report)) {
            LOGGER.info("Raven is ready");
        } else {
            LOGGER.error("Raven did not finish loading, see {}", session);
        }
    }

    private static String attach(Path agent, Path request, String text, Path status) throws IOException {
        Files.write(request, text.getBytes(StandardCharsets.UTF_8));
        int code = NativeBridge.attach(agent.toString(), request.toString());
        if (code != 0) {
            throw new IOException("The agent could not be attached (" + code + "), see " + request.getParent());
        }
        return Files.exists(status) ? new String(Files.readAllBytes(status), StandardCharsets.UTF_8) : "";
    }

    private static boolean isReady(String report) {
        return report.contains("\"stage\":\"ready\"");
    }

    /** Same payloads\<sha256>\<name> layout as the injector, so both share the files. */
    private static Path extract(Path root, String name) throws Exception {
        byte[] data;
        try (InputStream in = RavenLauncher.class.getResourceAsStream("/raven/" + name)) {
            if (in == null) {
                throw new IOException(name + " is missing: install the mod with RavenInjection.exe");
            }
            data = readFully(in);
        }

        String digest = sha256(data);
        Path directory = Files.createDirectories(root.resolve("payloads").resolve(digest));
        Path target = directory.resolve(name);
        if (!Files.exists(target) || !digest.equals(sha256(Files.readAllBytes(target)))) {
            Path pending = Files.createTempFile(directory, name, ".pending");
            Files.write(pending, data);
            Files.move(pending, target, StandardCopyOption.REPLACE_EXISTING);
        }
        return target;
    }

    private static byte[] readFully(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[65536];
        for (int read; (read = in.read(buffer)) != -1;) {
            out.write(buffer, 0, read);
        }
        return out.toByteArray();
    }

    private static String sha256(byte[] data) throws Exception {
        StringBuilder text = new StringBuilder();
        for (byte value : MessageDigest.getInstance("SHA-256").digest(data)) {
            text.append(String.format("%02x", value));
        }
        return text.toString();
    }
}
