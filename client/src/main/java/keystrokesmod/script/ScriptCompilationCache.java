package keystrokesmod.script;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

public final class ScriptCompilationCache {
   private static final int MAX_BYTES = 33554432;

   private ScriptCompilationCache() {
   }

   public static ScriptCompilationCache.Entry entry(Path root, String context, String name, String code, BiFunction<byte[], String[], byte[]> renamer) {
      return entry(root, context, name, code, renamer, null);
   }

   public static ScriptCompilationCache.Entry dependencyEntry(
      Path path, String text, String text2, String text3, BiFunction<byte[], String[], byte[]> biFunction, Function<String, String> function
   ) {
      return function == null ? null : entry(path, text, text2, text3, biFunction, function);
   }

   private static ScriptCompilationCache.Entry entry(
      Path path, String text, String text2, String text3, BiFunction<byte[], String[], byte[]> biFunction, Function<String, String> function
   ) {
      if (text != null && biFunction != null && validName(text2)) {
         String text4 = "public class " + text2 + " extends keystrokesmod.script.ScriptDefaults";
         int index = text3.indexOf(text4);
         if (index < 0) {
            return null;
         }

         int index2 = index + "public class ".length();
         if (text3.indexOf(text2) == index2 && text3.indexOf(text2, index2 + text2.length()) < 0) {
            try {
               String text5 = text3.substring(0, index2) + "sc_CachedScript" + text3.substring(index2 + text2.length());
               String text6 = function == null ? "raven-script-cache-1\n" : "raven-script-cache-2\n";
               byte[] byteValues = MessageDigest.getInstance("SHA-256").digest((text6 + text + "\n" + text5).getBytes(StandardCharsets.UTF_8));
               StringBuilder stringBuilder = new StringBuilder();

               for (byte byteValue : byteValues) {
                  stringBuilder.append(Character.forDigit(byteValue >>> 4 & 15, 16));
                  stringBuilder.append(Character.forDigit(byteValue & 15, 16));
               }

               return new ScriptCompilationCache.Entry(path.resolve(stringBuilder.toString() + ".zip"), stringBuilder.toString(), text, text2, biFunction, function);
            } catch (NoSuchAlgorithmException exception) {
               throw new IllegalStateException(exception);
            }
         } else {
            return null;
         }
      } else {
         return null;
      }
   }

   private static boolean validDependency(String text, String text2) {
      return !text.isEmpty()
         && !text2.isEmpty()
         && text.length() <= 1024
         && text2.length() <= 256
         && text.indexOf(9) < 0
         && text.indexOf(10) < 0
         && text2.indexOf(9) < 0
         && text2.indexOf(10) < 0;
   }

   private static boolean validName(String name) {
      if (name != null && name.startsWith("sc_") && name.length() <= 220) {
         for (int i = 0; i < name.length(); i++) {
            if (!Character.isJavaIdentifierPart(name.charAt(i))) {
               return false;
            }
         }

         return true;
      } else {
         return false;
      }
   }

   private static byte[] readEntry(ZipFile zip, ZipEntry entry, int maximum) throws IOException {
      byte[] bytes = read(zip.getInputStream(entry), maximum);
      CRC32 crc = new CRC32();
      crc.update(bytes);
      if (entry.getCrc() != crc.getValue()) {
         throw new IOException("Script cache checksum mismatch");
      } else {
         return bytes;
      }
   }

   private static byte[] read(InputStream input, int maximum) throws IOException {
      try (
         InputStream stream = input;
         ByteArrayOutputStream bytes = new ByteArrayOutputStream();
      ) {
         byte[] buffer = new byte[8192];

         int length;
         while ((length = stream.read(buffer)) >= 0) {
            if (bytes.size() + length > maximum) {
               throw new IOException("Script cache entry is too large");
            }

            bytes.write(buffer, 0, length);
         }

         return bytes.toByteArray();
      }
   }

   public static final class Entry {
      private final Path archive;
      private final String key;
      private final String context;
      private final String name;
      private final BiFunction<byte[], String[], byte[]> renamer;
      private final Function<String, String> abi;
      private final String version;

      Entry(Path path, String text, String text2, String text3, BiFunction<byte[], String[], byte[]> biFunction, Function<String, String> function) {
         this.archive = path;
         this.key = text;
         this.context = text2;
         this.name = text3;
         this.renamer = biFunction;
         this.abi = function;
         this.version = function == null ? "1" : "2";
      }

      private boolean dependenciesMatch(String text) {
         String[] texts = text.split("\n", -1);
         int index = 0;

         for (String text4 : texts) {
            if (!text4.isEmpty()) {
               int index2 = text4.indexOf(9);
               if (index2 <= 0 || ++index > 65536) {
                  return false;
               }

               String text5 = text4.substring(0, index2);
               String text6 = text4.substring(index2 + 1);
               if (!ScriptCompilationCache.validDependency(text5, text6) || !text6.equals(this.abi.apply(text5))) {
                  return false;
               }
            }
         }

         return index > 0;
      }

      public boolean restore(Path output) {
         List<Path> written = new ArrayList<>();

         try {
            if (!Files.isRegularFile(this.archive)) {
               return false;
            }

            Map<String, byte[]> classes = new LinkedHashMap<>();
            try (ZipFile zip = new ZipFile(this.archive.toFile())) {
               ZipEntry meta = zip.getEntry("cache.meta");
               if (meta == null) {
                  return false;
               }

               String[] fields = new String(ScriptCompilationCache.readEntry(zip, meta, 4096), StandardCharsets.UTF_8).split("\n", -1);
               if (fields.length != 4
                  || !fields[0].equals(this.version)
                  || !fields[1].equals(this.key)
                  || !ScriptCompilationCache.validName(fields[2])) {
                  return false;
               }

               if (this.abi != null) {
                  ZipEntry dependencies = zip.getEntry("cache.deps");
                  if (dependencies == null
                     || !this.dependenciesMatch(new String(ScriptCompilationCache.readEntry(zip, dependencies, 4194304), StandardCharsets.UTF_8))) {
                     return false;
                  }
               }

               String previous = fields[2];
               int total = 0;
               int renamedTotal = 0;
               int count = 0;
               Enumeration<? extends ZipEntry> entries = zip.entries();

               while (entries.hasMoreElements()) {
                  ZipEntry entry = entries.nextElement();
                  String path = entry.getName();
                  if (path.equals("cache.meta") || this.abi != null && path.equals("cache.deps")) {
                     continue;
                  }

                  if (++count > 4096 || !path.endsWith(".class")) {
                     return false;
                  }

                  String type = path.substring(0, path.length() - 6);
                  if (!ScriptCompilationCache.validName(type) || !type.equals(previous) && !type.startsWith(previous + "$")) {
                     return false;
                  }

                  byte[] bytes = ScriptCompilationCache.readEntry(zip, entry, 33554432 - total);
                  total += bytes.length;
                  byte[] renamed = this.renamer.apply(bytes, new String[]{previous, this.name, type});
                  if (renamed == null || renamed.length < 8 || renamed.length > 33554432 - renamedTotal) {
                     return false;
                  }

                  renamedTotal += renamed.length;
                  if (classes.put(this.name + type.substring(previous.length()) + ".class", renamed) != null) {
                     return false;
                  }
               }
            }

            if (!classes.containsKey(this.name + ".class")) {
               return false;
            }

            Files.createDirectories(output);

            for (Map.Entry<String, byte[]> entry : classes.entrySet()) {
               Path target = output.resolve(entry.getKey());
               written.add(target);
               Files.write(target, entry.getValue());
            }

            return true;
         } catch (IOException | RuntimeException | LinkageError miss) {
            for (Path path : written) {
               try {
                  Files.deleteIfExists(path);
               } catch (IOException exception5) {
               }
            }

            return false;
         }
      }

      public void store(Path output, String currentContext) {
         this.store(output, currentContext, null);
      }

      public void store(Path path, String text, Map<String, String> map) {
         if (this.context.equals(text) && this.abi != null == (map != null)) {
            StringBuilder stringBuilder = new StringBuilder();
            if (map != null) {
               if (map.isEmpty() || map.size() > 65536) {
                  return;
               }

               for (Map.Entry entry2 : ((java.util.Map<?, ?>) new TreeMap(map)).entrySet()) {
                  if (entry2.getKey() == null
                     || entry2.getValue() == null
                     || !ScriptCompilationCache.validDependency((String)entry2.getKey(), (String)entry2.getValue())) {
                     return;
                  }

                  stringBuilder.append((String)entry2.getKey()).append('\t').append((String)entry2.getValue()).append('\n');
               }
            }

            Path path2 = null;

            try {
               ArrayList<Path> arrayList = new ArrayList<>();
               long text4 = 0L;

               try (DirectoryStream text5 = Files.newDirectoryStream(path)) {
                  for (Path path3 : (Iterable<Path>) text5) {
                     String fileName = path3.getFileName().toString();
                     if (fileName.equals(this.name + ".class") || fileName.startsWith(this.name + "$")) {
                        if (!fileName.endsWith(".class")
                           || !Files.isRegularFile(path3)
                           || !ScriptCompilationCache.validName(fileName.substring(0, fileName.length() - 6))) {
                           return;
                        }

                        text4 += Files.size(path3);
                        arrayList.add(path3);
                        if (text4 > 33554432L || arrayList.size() > 4096) {
                           return;
                        }
                     }
                  }
               }

               if (!Files.isRegularFile(path.resolve(this.name + ".class"))) {
                  return;
               }

               Files.createDirectories(this.archive.getParent());
               path2 = Files.createTempFile(this.archive.getParent(), this.key + "-", ".tmp");

               try (ZipOutputStream zipOutputStream = new ZipOutputStream(Files.newOutputStream(path2))) {
                  zipOutputStream.putNextEntry(new ZipEntry("cache.meta"));
                  zipOutputStream.write((this.version + "\n" + this.key + "\n" + this.name + "\n").getBytes(StandardCharsets.UTF_8));
                  zipOutputStream.closeEntry();
                  if (map != null) {
                     zipOutputStream.putNextEntry(new ZipEntry("cache.deps"));
                     zipOutputStream.write(stringBuilder.toString().getBytes(StandardCharsets.UTF_8));
                     zipOutputStream.closeEntry();
                  }

                  for (Path path4 : arrayList) {
                     zipOutputStream.putNextEntry(new ZipEntry(path4.getFileName().toString()));
                     Files.copy(path4, zipOutputStream);
                     zipOutputStream.closeEntry();
                  }
               }

               try {
                  Files.move(path2, this.archive, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
               } catch (AtomicMoveNotSupportedException exception) {
                  Files.move(path2, this.archive, StandardCopyOption.REPLACE_EXISTING);
               }
            } catch (IOException | RuntimeException exception2) {
               return;
            } finally {
               if (path2 != null) {
                  try {
                     Files.deleteIfExists(path2);
                  } catch (IOException exception6) {
                  }
               }
            }
         }
      }

      public Path path() {
         return this.archive;
      }
   }
}
