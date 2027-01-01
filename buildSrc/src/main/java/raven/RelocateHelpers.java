package raven;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.jar.JarOutputStream;
import org.gradle.api.DefaultTask;
import org.gradle.api.GradleException;
import org.gradle.api.file.ConfigurableFileCollection;
import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.provider.Property;
import org.gradle.api.tasks.CacheableTask;
import org.gradle.api.tasks.Classpath;
import org.gradle.api.tasks.Input;
import org.gradle.api.tasks.OutputFile;
import org.gradle.api.tasks.TaskAction;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.Remapper;

/**
 * JvmDowngrader 2.0.1 leaves some references between its own shaded helper classes unrelocated,
 * which only fails once the client runs. Finish the relocation, and stop the build when a helper
 * is neither in the jar nor in the bundled libraries.
 */
@CacheableTask
public abstract class RelocateHelpers extends DefaultTask {
    private static final String ORIGINAL = "xyz/wagyourtail/jvmdg/";

    @Classpath
    public abstract RegularFileProperty getInput();

    /** Jars merged with the client later on. */
    @Classpath
    public abstract ConfigurableFileCollection getLibraries();

    @Input
    public abstract Property<String> getPrefix();

    @OutputFile
    public abstract RegularFileProperty getOutput();

    @TaskAction
    public void run() throws IOException {
        String prefix = getPrefix().get();
        Set<String> present = new TreeSet<>();
        Map<String, String> used = new TreeMap<>();
        for (File library : getLibraries()) {
            names(library, present);
        }
        names(getInput().get().getAsFile(), present);

        try (JarFile in = new JarFile(getInput().get().getAsFile());
            JarOutputStream out = new JarOutputStream(Files.newOutputStream(getOutput().get().getAsFile().toPath()))) {
            for (JarEntry entry : Collections.list(in.entries())) {
                if (entry.isDirectory()) {
                    continue;
                }
                byte[] data = in.getInputStream(entry).readAllBytes();
                if (entry.getName().endsWith(".class")) {
                    ClassReader reader = new ClassReader(data);
                    ClassWriter writer = new ClassWriter(0);
                    // Annotations are never resolved by the JVM, so only code references are checked.
                    reader.accept(new ClassRemapper(writer, new Remapper() {
                        @Override
                        public String map(String name) {
                            return name.startsWith(ORIGINAL) ? prefix + name : name;
                        }
                    }), 0);
                    data = writer.toByteArray();
                    references(data, prefix + ORIGINAL, used);
                }
                JarEntry copy = new JarEntry(entry.getName());
                copy.setTime(315532800000L);
                out.putNextEntry(copy);
                out.write(data);
                out.closeEntry();
            }
        }

        used.keySet().removeAll(present);
        if (!used.isEmpty()) {
            throw new GradleException("Missing JvmDowngrader helpers (class = used by): " + used);
        }
    }

    private static void names(File jar, Set<String> names) throws IOException {
        try (JarFile file = new JarFile(jar)) {
            for (JarEntry entry : Collections.list(file.entries())) {
                if (entry.getName().endsWith(".class")) {
                    names.add(entry.getName().substring(0, entry.getName().length() - 6));
                }
            }
        }
    }

    /** Class constants of the constant pool: everything the code can load, but no annotation type. */
    private static void references(byte[] data, String prefix, Map<String, String> used) {
        ClassReader reader = new ClassReader(data);
        char[] buffer = new char[reader.getMaxStringLength()];
        for (int i = 1; i < reader.getItemCount(); i++) {
            int offset = reader.getItem(i);
            if (offset > 0 && data[offset - 1] == 7) {
                String name = reader.readUTF8(offset, buffer);
                name = name.startsWith("[") ? name.replaceAll("^\\[+L?|;$", "") : name;
                if (name.startsWith(prefix)) {
                    used.putIfAbsent(name, reader.getClassName());
                }
            }
        }
    }
}
