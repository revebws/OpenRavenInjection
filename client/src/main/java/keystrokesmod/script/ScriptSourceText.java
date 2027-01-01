package keystrokesmod.script;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public final class ScriptSourceText {
   private ScriptSourceText() {
   }

   public static String read(Path path) throws IOException {
      byte[] bytes = Files.readAllBytes(path);

      String text;
      try {
         text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
      } catch (CharacterCodingException legacy) {
         Charset charset = Charset.defaultCharset();
         if (charset.equals(StandardCharsets.UTF_8)) {
            throw legacy;
         }

         text = charset.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
      }

      return !text.isEmpty() && text.charAt(0) == '\ufeff' ? text.substring(1) : text;
   }
}
