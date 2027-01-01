package keystrokesmod.utility.profile;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.io.IOException;
import java.io.Writer;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

final class ProfileCodec {
   private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

   private ProfileCodec() {
   }

   static JsonObject read(File file) throws IOException {
      byte[] bytes = Files.readAllBytes(file.toPath());
      IOException failure = null;

      for (Charset charset : charsets()) {
         try {
            String text = decode(bytes, charset);
            if (!text.isEmpty() && text.charAt(0) == '\ufeff') {
               text = text.substring(1);
            }

            return new JsonParser().parse(text).getAsJsonObject();
         } catch (CharacterCodingException | RuntimeException invalid) {
            if (failure == null) {
               failure = new IOException("Profile is not valid JSON in a supported encoding", invalid);
            }
         }
      }

      throw failure == null ? new IOException("Profile is empty") : failure;
   }

   static void write(File file, JsonObject profile) throws IOException {
      Path target = file.toPath();
      Path parent = target.toAbsolutePath().getParent();
      if (parent == null) {
         throw new IOException("Profile path has no parent");
      }

      Files.createDirectories(parent);
      Path pending = Files.createTempFile(parent, file.getName() + ".", ".pending");

      try {
         try (Writer writer = Files.newBufferedWriter(pending, StandardCharsets.UTF_8)) {
            GSON.toJson(profile, writer);
         }

         try {
            Files.move(pending, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
         } catch (AtomicMoveNotSupportedException fallback) {
            Files.move(pending, target, StandardCopyOption.REPLACE_EXISTING);
         }
      } finally {
         Files.deleteIfExists(pending);
      }
   }

   private static String decode(byte[] bytes, Charset charset) throws CharacterCodingException {
      return charset.newDecoder()
         .onMalformedInput(CodingErrorAction.REPORT)
         .onUnmappableCharacter(CodingErrorAction.REPORT)
         .decode(ByteBuffer.wrap(bytes))
         .toString();
   }

   private static Iterable<Charset> charsets() {
      Map<String, Charset> result = new LinkedHashMap<>();
      add(result, StandardCharsets.UTF_8);
      add(result, Charset.defaultCharset());
      add(result, System.getProperty("sun.jnu.encoding"));
      add(result, "windows-31j");
      add(result, "windows-1252");
      add(result, StandardCharsets.ISO_8859_1);
      return result.values();
   }

   private static void add(Map<String, Charset> charsets, String name) {
      if (name != null && !name.isEmpty()) {
         try {
            add(charsets, Charset.forName(name));
         } catch (RuntimeException exception) {
         }
      }
   }

   private static void add(Map<String, Charset> charsets, Charset charset) {
      charsets.putIfAbsent(charset.name().toLowerCase(Locale.ROOT), charset);
   }
}
