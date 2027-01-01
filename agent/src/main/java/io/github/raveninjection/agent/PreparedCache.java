package io.github.raveninjection.agent;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileTime;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.Map.Entry;
import java.util.zip.CRC32;
import java.util.zip.CheckedInputStream;
import java.util.zip.CheckedOutputStream;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.InflaterInputStream;

final class PreparedCache {
   private static final int MAGIC = 1380991793;
   private static final int KEEP = 4;
   private static volatile String agentDigest;

   private PreparedCache() {
   }

   static Path root() throws Exception {
      if (Boolean.getBoolean("raven.injection.noPreparedCache")) {
         return null;
      }

      Path location = Paths.get(PreparedCache.class.getProtectionDomain().getCodeSource().getLocation().toURI());
      return location.getParent() == null ? null : location.getParent().resolve("prepared-cache");
   }

   static String agentDigest() throws Exception {
      String text = agentDigest;
      if (text == null) {
         Path location = Paths.get(PreparedCache.class.getProtectionDomain().getCodeSource().getLocation().toURI());
         agentDigest = text = Files.isRegularFile(location) ? digest(location) : "unpackaged:" + UUID.randomUUID();
      }

      return text;
   }

   static String digest(Path path) throws Exception {
      MessageDigest messageDigest = MessageDigest.getInstance("SHA-256");

      try (InputStream inputStream = Files.newInputStream(path)) {
         byte[] byteValues = new byte[65536];

         int index;
         while ((index = inputStream.read(byteValues)) >= 0) {
            messageDigest.update(byteValues, 0, index);
         }
      }

      return hex(messageDigest.digest());
   }

   static String digest(byte[] bytes) {
      if (bytes == null) {
         return "-";
      }

      try {
         return hex(MessageDigest.getInstance("SHA-256").digest(bytes));
      } catch (NoSuchAlgorithmException exception) {
         throw new IllegalStateException(exception);
      }
   }

   static String key(String... texts) {
      try {
         MessageDigest messageDigest = MessageDigest.getInstance("SHA-256");

         for (String text : texts) {
            byte[] bytes = String.valueOf(text).getBytes(StandardCharsets.UTF_8);
            messageDigest.update(new byte[]{(byte)(bytes.length >>> 24), (byte)(bytes.length >>> 16), (byte)(bytes.length >>> 8), (byte)bytes.length});
            messageDigest.update(bytes);
         }

         return hex(messageDigest.digest());
      } catch (NoSuchAlgorithmException exception) {
         throw new IllegalStateException(exception);
      }
   }

   private static String hex(byte[] bytes) {
      StringBuilder stringBuilder = new StringBuilder(bytes.length * 2);

      for (byte byteValue : bytes) {
         stringBuilder.append(Character.forDigit(byteValue >>> 4 & 15, 16));
         stringBuilder.append(Character.forDigit(byteValue & 15, 16));
      }

      return stringBuilder.toString();
   }

   static boolean read(Path path, String text, PreparedCache.Reader reader) {
      if (path != null && Files.isRegularFile(path)) {
         try (InputStream inputStream = Files.newInputStream(path)) {
            CheckedInputStream checkedInputStream = new CheckedInputStream(new BufferedInputStream(new InflaterInputStream(inputStream), 65536), new CRC32());
            DataInputStream dataInputStream = new DataInputStream(checkedInputStream);
            if (dataInputStream.readInt() != 1380991793 || !dataInputStream.readUTF().equals(text)) {
               return false;
            }

            if (!reader.read(dataInputStream)) {
               return false;
            }

            long value = checkedInputStream.getChecksum().getValue();
            if (dataInputStream.readLong() != value) {
               return false;
            }

            try {
               Files.setLastModifiedTime(path, FileTime.fromMillis(System.currentTimeMillis()));
            } catch (IOException exception) {
            }

            return true;
         } catch (Exception | OutOfMemoryError exception2) {
            return false;
         }
      } else {
         return false;
      }
   }

   static void write(Path path, String text, PreparedCache.Writer writer) {
      if (path != null) {
         Path path2 = null;

         try {
            Files.createDirectories(path.getParent());
            path2 = Files.createTempFile(path.getParent(), path.getFileName().toString(), ".tmp");

            try (OutputStream outputStream = Files.newOutputStream(path2)) {
               DeflaterOutputStream deflaterOutputStream = new DeflaterOutputStream(outputStream, new Deflater(1), 65536);
               CheckedOutputStream checkedOutputStream = new CheckedOutputStream(new BufferedOutputStream(deflaterOutputStream, 65536), new CRC32());
               DataOutputStream dataOutputStream = new DataOutputStream(checkedOutputStream);
               dataOutputStream.writeInt(1380991793);
               dataOutputStream.writeUTF(text);
               writer.write(dataOutputStream);
               dataOutputStream.writeLong(checkedOutputStream.getChecksum().getValue());
               dataOutputStream.flush();
               deflaterOutputStream.finish();
            }

            try {
               Files.move(path2, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException exception) {
               Files.move(path2, path, StandardCopyOption.REPLACE_EXISTING);
            }

            path2 = null;
            prune(path.getParent(), path.getFileName().toString().substring(0, path.getFileName().toString().indexOf(45) + 1));
         } catch (Exception | OutOfMemoryError exception2) {
         } finally {
            if (path2 != null) {
               try {
                  Files.deleteIfExists(path2);
               } catch (IOException exception3) {
               }
            }
         }
      }
   }

   static void writeLater(String text, Path path, String text2, PreparedCache.Writer writer) {
      if (path != null) {
         Thread thread = new Thread(() -> write(path, text2, writer), text);
         thread.setDaemon(true);
         thread.setPriority(1);
         thread.start();
      }
   }

   private static void prune(Path path, String text) throws IOException {
      ArrayList<Path> arrayList = new ArrayList<>();

      try (DirectoryStream directoryStream = Files.newDirectoryStream(path, text + "*.bin")) {
         for (Path path2 : (Iterable<Path>) directoryStream) {
            arrayList.add(path2);
         }
      }

      if (arrayList.size() > 4) {
         HashMap hashMap = new HashMap();

         for (Path path3 : arrayList) {
            hashMap.put(path3, Files.getLastModifiedTime(path3).toMillis());
         }

         Collections.sort(arrayList, (value, value2) -> Long.compare((Long)hashMap.get(value2), (Long)hashMap.get(value)));

         for (Path path4 : (Iterable<Path>) arrayList.subList(4, arrayList.size())) {
            try {
               Files.deleteIfExists(path4);
            } catch (IOException exception) {
            }
         }
      }
   }

   static void writeBytes(DataOutputStream dataOutputStream, byte[] bytes) throws IOException {
      dataOutputStream.writeInt(bytes.length);
      dataOutputStream.write(bytes);
   }

   static byte[] readBytes(DataInputStream dataInputStream) throws IOException {
      int int2 = dataInputStream.readInt();
      if (int2 >= 0 && int2 <= 67108864) {
         byte[] byteValues = new byte[int2];
         dataInputStream.readFully(byteValues);
         return byteValues;
      } else {
         throw new IOException("Invalid prepared cache entry");
      }
   }

   static void writeWitness(DataOutputStream dataOutputStream, Map<String, String> map) throws IOException {
      TreeMap treeMap = new TreeMap(map);
      dataOutputStream.writeInt(treeMap.size());

      for (Entry entry : ((java.util.Map<?, ?>) treeMap).entrySet()) {
         writeString(dataOutputStream, (String)entry.getKey());
         writeString(dataOutputStream, (String)entry.getValue());
      }
   }

   static Map<String, String> readWitness(DataInputStream dataInputStream) throws IOException {
      int int2 = dataInputStream.readInt();
      if (int2 >= 0 && int2 <= 4000000) {
         LinkedHashMap linkedHashMap = new LinkedHashMap(int2 * 2);

         for (int i = 0; i < int2; i++) {
            linkedHashMap.put(readString(dataInputStream), readString(dataInputStream));
         }

         return linkedHashMap;
      } else {
         throw new IOException("Invalid prepared cache witness");
      }
   }

   static void writeString(DataOutputStream dataOutputStream, String text) throws IOException {
      writeBytes(dataOutputStream, text.getBytes(StandardCharsets.UTF_8));
   }

   static String readString(DataInputStream dataInputStream) throws IOException {
      return new String(readBytes(dataInputStream), StandardCharsets.UTF_8);
   }

   interface Reader {
      boolean read(DataInputStream dataInputStream) throws IOException;
   }

   interface Writer {
      void write(DataOutputStream dataOutputStream) throws IOException;
   }
}
