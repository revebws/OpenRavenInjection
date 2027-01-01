package io.github.raveninjection.agent;

import io.github.raveninjection.asm.ClassReader;
import io.github.raveninjection.asm.ClassVisitor;
import io.github.raveninjection.asm.ClassWriter;
import io.github.raveninjection.asm.FieldVisitor;
import io.github.raveninjection.asm.MethodVisitor;
import io.github.raveninjection.asm.RecordComponentVisitor;
import io.github.raveninjection.asm.commons.ClassRemapper;
import io.github.raveninjection.asm.commons.Remapper;
import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.UUID;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

final class ScriptCacheSupport {
   private ScriptCacheSupport() {
   }

   static void configure(PayloadLoader payloadLoader, Path path, byte[] bytes, String text, List<String> list, boolean flag) throws Exception {
      Supplier supplier = context(path, bytes, text, list);
      BiFunction<byte[], String[], ?> biFunction = ScriptCacheSupport::rename;
      Class type = payloadLoader.loadClass("io.github.raveninjection.client.platform.NativeRuntime");
      type.getMethod("configureScriptCache", Supplier.class, BiFunction.class).invoke(null, supplier, biFunction);
      Supplier property = dependencyContext(System.getProperty("java.class.path"), list, compilerIdentity(flag));
      Function<byte[], ?> function = ScriptCacheSupport::abi;
      type.getMethod("configureScriptDependencies", Supplier.class, Function.class).invoke(null, property, function);
   }

   static Supplier<String> context(Path path, byte[] bytes, String text, List<String> list) throws Exception {
      MessageDigest messageDigest = MessageDigest.getInstance("SHA-256");

      try (InputStream inputStream = Files.newInputStream(path)) {
         byte[] byteValues = new byte[65536];

         int index;
         while ((index = inputStream.read(byteValues)) >= 0) {
            messageDigest.update(byteValues, 0, index);
         }
      }

      messageDigest.update(bytes);
      messageDigest.update((System.getProperty("java.version") + ":" + System.getProperty("java.vendor") + ":" + list).getBytes(StandardCharsets.UTF_8));
      return fingerprint(messageDigest.digest(), text);
   }

   static Supplier<String> dependencyContext(String text, List<String> list, String text2) throws Exception {
      MessageDigest messageDigest = MessageDigest.getInstance("SHA-256");
      messageDigest.update(
         ("raven-script-dependencies-1:" + System.getProperty("java.version") + ":" + System.getProperty("java.vendor") + ":" + list + ":" + text2)
            .getBytes(StandardCharsets.UTF_8)
      );
      return fingerprint(messageDigest.digest(), text);
   }

   static String compilerIdentity(boolean flag) {
      if (flag) {
         return "javac";
      }

      try {
         Path location = Paths.get(ScriptCacheSupport.class.getProtectionDomain().getCodeSource().getLocation().toURI());
         ArrayList<String> arrayList = new ArrayList<>();

         try (ZipFile zipFile = new ZipFile(location.toFile())) {
            Enumeration enumeration = zipFile.entries();

            while (enumeration.hasMoreElements()) {
               ZipEntry zipEntry = (ZipEntry)enumeration.nextElement();
               if (zipEntry.getName().startsWith("org/eclipse/jdt/") && !zipEntry.isDirectory()) {
                  arrayList.add(zipEntry.getName() + ":" + zipEntry.getCrc() + ":" + zipEntry.getSize());
               }
            }
         }

         Collections.sort(arrayList);
         MessageDigest messageDigest = MessageDigest.getInstance("SHA-256");

         for (String text : arrayList) {
            messageDigest.update(text.getBytes(StandardCharsets.UTF_8));
            messageDigest.update((byte)0);
         }

         return "ecj:" + Base64.getEncoder().encodeToString(messageDigest.digest());
      } catch (Exception exception) {
         return "ecj:" + UUID.randomUUID();
      }
   }

   static String abi(byte[] bytes) {
      final ArrayList<String> arrayList = new ArrayList<>();
      final String[] texts2 = new String[2];
      new ClassReader(bytes).accept(new ClassVisitor(589824) {
         @Override
         public void visit(int index, int index2, String text, String text2, String text3, String[] texts) {
            texts2[0] = text;
            texts2[1] = (index & 65535) + " " + index2 + " " + text + " " + text2 + " " + text3 + " " + (texts == null ? "" : String.join(",", texts));
         }

         @Override
         public void visitInnerClass(String text, String text2, String text3, int index) {
            if (text3 != null && (text.equals(texts2[0]) || texts2[0].equals(text2))) {
               arrayList.add("I " + text + " " + text2 + " " + text3 + " " + index);
            }
         }

         @Override
         public void visitPermittedSubclass(String text) {
            arrayList.add("P " + text);
         }

         @Override
         public RecordComponentVisitor visitRecordComponent(String text, String text2, String text3) {
            arrayList.add("R " + text + " " + text2 + " " + text3);
            return null;
         }

         @Override
         public FieldVisitor visitField(int index, String text, String text2, String text3, Object object) {
            if ((index & 2) == 0) {
               arrayList.add("F " + index + " " + text + " " + text2 + " " + text3 + " " + (object == null ? "" : object.getClass().getName() + "=" + object));
            }

            return null;
         }

         @Override
         public MethodVisitor visitMethod(int index, String text, String text2, String text3, String[] texts) {
            if ((index & 2) == 0) {
               arrayList.add("M " + index + " " + text + " " + text2 + " " + text3 + " " + (texts == null ? "" : String.join(",", texts)));
            }

            return null;
         }
      }, 7);
      Collections.sort(arrayList);
      arrayList.add(0, texts2[1]);

      try {
         MessageDigest messageDigest = MessageDigest.getInstance("SHA-256");

         for (String text4 : arrayList) {
            byte[] bytes2 = text4.getBytes(StandardCharsets.UTF_8);
            messageDigest.update(new byte[]{(byte)(bytes2.length >>> 24), (byte)(bytes2.length >>> 16), (byte)(bytes2.length >>> 8), (byte)bytes2.length});
            messageDigest.update(bytes2);
         }

         return Base64.getEncoder().encodeToString(messageDigest.digest());
      } catch (NoSuchAlgorithmException exception) {
         throw new IllegalStateException(exception);
      }
   }

   private static Supplier<String> fingerprint(byte[] bytes, String text) {
      ArrayList<Path> arrayList = new ArrayList<>();

      for (String text2 : text.split(Pattern.quote(File.pathSeparator))) {
         if (text2.indexOf(42) >= 0) {
            return () -> null;
         }

         try {
            arrayList.add(Paths.get(text2).toAbsolutePath().normalize());
         } catch (InvalidPathException exception) {
            return () -> null;
         }
      }

      return () -> {
         try {
            MessageDigest messageDigest = MessageDigest.getInstance("SHA-256");
            messageDigest.update(bytes);

            for (Path path : arrayList) {
               messageDigest.update(path.toString().getBytes(StandardCharsets.UTF_8));
               if (!Files.exists(path)) {
                  messageDigest.update((byte)0);
               } else {
                  BasicFileAttributes attributes = Files.readAttributes(path, BasicFileAttributes.class);
                  if (!attributes.isRegularFile()) {
                     return null;
                  }

                  messageDigest.update((attributes.size() + ":" + attributes.lastModifiedTime() + ":" + attributes.fileKey()).getBytes(StandardCharsets.UTF_8));
               }
            }

            return Base64.getEncoder().encodeToString(messageDigest.digest());
         } catch (Exception exception2) {
            return null;
         }
      };
   }

   static byte[] rename(byte[] bytes, final String[] texts) {
      if (texts.length != 3) {
         throw new IllegalArgumentException("Invalid script cache mapping");
      } else {
         ClassReader classReader = new ClassReader(bytes);
         if (classReader.getClassName().equals(texts[2]) && (texts[2].equals(texts[0]) || texts[2].startsWith(texts[0] + "$"))) {
            ClassWriter classWriter = new ClassWriter(0);
            ClassVisitor classVisitor = new ClassVisitor(589824, classWriter) {
               @Override
               public void visitSource(String text, String text2) {
                  super.visitSource((texts[0] + ".java").equals(text) ? texts[1] + ".java" : text, text2);
               }
            };
            classReader.accept(new ClassRemapper(classVisitor, new Remapper(589824) {
               @Override
               public String map(String text) {
                  return !text.equals(texts[0]) && !text.startsWith(texts[0] + "$") ? text : texts[1] + text.substring(texts[0].length());
               }
            }), 0);
            return classWriter.toByteArray();
         } else {
            throw new IllegalArgumentException("Unexpected cached script class");
         }
      }
   }
}
