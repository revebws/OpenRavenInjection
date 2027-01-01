package io.github.raveninjection.client.discord;

import com.google.gson.JsonObject;
import java.io.IOException;
import java.nio.Buffer;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.function.Consumer;

public abstract class Connection {
   private static final String[] UNIX_TEMP_PATHS = new String[]{"XDG_RUNTIME_DIR", "TMPDIR", "TMP", "TEMP"};

   public static Connection open(Consumer<Packet> consumer) {
      String property = System.getProperty("os.name", "").toLowerCase();
      if (property.contains("win")) {
         for (int i = 0; i < 10; i++) {
            try {
               return new WinConnection("\\\\.\\pipe\\discord-ipc-" + i, consumer);
            } catch (IOException exception) {
            }
         }

         return null;
      } else {
         String text = null;

         for (String text2 : UNIX_TEMP_PATHS) {
            text = System.getenv(text2);
            if (text != null && !text.isEmpty()) {
               break;
            }
         }

         if (text == null || text.isEmpty()) {
            text = "/tmp";
         }

         for (int j = 0; j < 10; j++) {
            try {
               return new UnixConnection(text + "/discord-ipc-" + j, consumer);
            } catch (IOException exception2) {
            }
         }

         return null;
      }
   }

   public void write(Opcode opcode, JsonObject jsonObject) {
      jsonObject.addProperty("nonce", UUID.randomUUID().toString());
      byte[] bytes = jsonObject.toString().getBytes(StandardCharsets.UTF_8);
      ByteBuffer byteBuffer = ByteBuffer.allocate(bytes.length + 8);
      byteBuffer.putInt(Integer.reverseBytes(opcode.ordinal()));
      byteBuffer.putInt(Integer.reverseBytes(bytes.length));
      byteBuffer.put(bytes);
      ByteBuffer byteBuffer2 = (ByteBuffer)((Buffer)byteBuffer).flip();
      this.write(byteBuffer);
   }

   protected abstract void write(ByteBuffer byteBuffer);

   public abstract void close();
}
