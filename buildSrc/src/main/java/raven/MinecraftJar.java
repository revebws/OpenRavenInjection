package raven;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.jar.JarOutputStream;
import java.util.zip.GZIPInputStream;
import net.fabricmc.tinyremapper.OutputConsumerPath;
import net.fabricmc.tinyremapper.TinyRemapper;
import net.fabricmc.tinyremapper.TinyUtils;
import org.gradle.api.DefaultTask;
import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.tasks.CacheableTask;
import org.gradle.api.tasks.InputFile;
import org.gradle.api.tasks.OutputFile;
import org.gradle.api.tasks.PathSensitive;
import org.gradle.api.tasks.PathSensitivity;
import org.gradle.api.tasks.TaskAction;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;

/** Downloads the vanilla 1.8.9 client, renames it to MCP names and applies the access widener. */
@CacheableTask
public abstract class MinecraftJar extends DefaultTask {
    private static final String URL = "https://launcher.mojang.com/v1/objects/3870888a6c3d349d3771a3e9d16c9bf5e076b908/client.jar";
    private static final String SHA1 = "3870888a6c3d349d3771a3e9d16c9bf5e076b908";

    @InputFile
    @PathSensitive(PathSensitivity.NONE)
    public abstract RegularFileProperty getMappings();

    @InputFile
    @PathSensitive(PathSensitivity.NONE)
    public abstract RegularFileProperty getAccessWidener();

    @OutputFile
    public abstract RegularFileProperty getOutput();

    @TaskAction
    public void run() throws Exception {
        Path vanilla = vanilla();
        Path mappings = getTemporaryDir().toPath().resolve("mappings.tiny");
        try (InputStream in = new GZIPInputStream(Files.newInputStream(getMappings().get().getAsFile().toPath()))) {
            Files.copy(in, mappings, StandardCopyOption.REPLACE_EXISTING);
        }

        Path named = getTemporaryDir().toPath().resolve("named.jar");
        Files.deleteIfExists(named);
        TinyRemapper remapper = TinyRemapper.newRemapper()
            .withMappings(TinyUtils.createTinyMappingProvider(mappings, "official", "named"))
            .build();
        try (OutputConsumerPath out = new OutputConsumerPath.Builder(named).build()) {
            remapper.readInputs(vanilla);
            remapper.apply(out);
        } finally {
            remapper.finish();
        }

        widen(named, getOutput().get().getAsFile());
    }

    private Path vanilla() throws Exception {
        String appData = System.getenv("APPDATA");
        if (appData != null) {
            Path installed = Path.of(appData, ".minecraft", "versions", "1.8.9", "1.8.9.jar");
            if (Files.isRegularFile(installed) && SHA1.equals(sha1(installed))) {
                return installed;
            }
        }

        Path target = getTemporaryDir().toPath().resolve("client.jar");
        if (!Files.isRegularFile(target) || !SHA1.equals(sha1(target))) {
            getLogger().lifecycle("Downloading the Minecraft 1.8.9 client");
            try (InputStream in = URI.create(URL).toURL().openStream()) {
                Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
            }
            if (!SHA1.equals(sha1(target))) {
                throw new IOException("The downloaded Minecraft client does not match its checksum");
            }
        }
        return target;
    }

    private void widen(Path input, File output) throws IOException {
        Set<String> fields = new HashSet<>();
        try (BufferedReader reader = new BufferedReader(
            new InputStreamReader(Files.newInputStream(getAccessWidener().get().getAsFile().toPath()), StandardCharsets.UTF_8))) {
            for (String line; (line = reader.readLine()) != null;) {
                String[] parts = line.trim().split("\\s+");
                if (parts.length >= 5 && parts[1].equals("field")) {
                    fields.add(parts[2] + "." + parts[3]);
                }
            }
        }

        try (JarFile in = new JarFile(input.toFile()); JarOutputStream out = new JarOutputStream(Files.newOutputStream(output.toPath()))) {
            for (JarEntry entry : Collections.list(in.entries())) {
                if (entry.isDirectory() || entry.getName().startsWith("META-INF/")) {
                    continue;
                }
                byte[] data = in.getInputStream(entry).readAllBytes();
                if (entry.getName().endsWith(".class")) {
                    ClassNode node = new ClassNode();
                    new ClassReader(data).accept(node, 0);
                    boolean changed = false;
                    for (FieldNode field : node.fields) {
                        if (fields.contains(node.name + "." + field.name)) {
                            field.access = field.access & ~(Opcodes.ACC_PRIVATE | Opcodes.ACC_PROTECTED) | Opcodes.ACC_PUBLIC;
                            changed = true;
                        }
                    }
                    if (changed) {
                        ClassWriter writer = new ClassWriter(0);
                        node.accept(writer);
                        data = writer.toByteArray();
                    }
                }
                JarEntry copy = new JarEntry(entry.getName());
                copy.setTime(315532800000L);
                out.putNextEntry(copy);
                out.write(data);
                out.closeEntry();
            }
        }
    }

    private static String sha1(Path path) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-1");
        StringBuilder text = new StringBuilder();
        for (byte value : digest.digest(Files.readAllBytes(path))) {
            text.append(String.format("%02x", value));
        }
        return text.toString();
    }
}
