package io.github.raveninjection.client.discord;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.Buffer;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;

final class WinConnection extends Connection {
   private final RandomAccessFile pipe;
   private final Consumer<Packet> callback;

   WinConnection(String text, Consumer<Packet> consumer) throws IOException {
      this.pipe = new RandomAccessFile(text, "rw");
      this.callback = consumer;
      Thread thread = new Thread(this::readLoop, "Discord IPC Read");
      thread.setDaemon(true);
      thread.start();
   }

   @Override
   protected void write(ByteBuffer byteBuffer) {
      try {
         this.pipe.write(byteBuffer.array());
      } catch (IOException exception) {
      }
   }

   private void readLoop() {
      ByteBuffer byteBuffer = ByteBuffer.allocate(4);

      try {
         while (true) {
            this.readFully(byteBuffer);
            Opcode int2 = Opcode.valueOf(Integer.reverseBytes(byteBuffer.getInt(0)));
            this.readFully(byteBuffer);
            int int3 = Integer.reverseBytes(byteBuffer.getInt(0));
            if (int3 < 0 || int3 > 1048576) {
               break;
            }

            ByteBuffer byteBuffer2 = ByteBuffer.allocate(int3);
            this.readFully(byteBuffer2);
            String text = StandardCharsets.UTF_8.decode((ByteBuffer)((Buffer)byteBuffer2).flip()).toString();
            this.callback.accept(new Packet(int2, new JsonParser().parse(text).getAsJsonObject()));
         }
      } catch (Exception exception) {
         if (this.pipe.getChannel().isOpen()) {
            DiscordIPC.connectionClosed();
         }
      } finally {
         this.close();
      }
   }

   private void readFully(ByteBuffer byteBuffer) throws IOException {
      ByteBuffer byteBuffer2 = (ByteBuffer)((Buffer)byteBuffer).clear();

      while (this.pipe.length() < byteBuffer.remaining()) {
         try {
            Thread.sleep(25L);
         } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IOException("Discord IPC read interrupted", exception);
         }
      }

      while (byteBuffer.hasRemaining()) {
         this.pipe.getChannel().read(byteBuffer);
      }
   }

   @Override
   public void close() {
      try {
         this.pipe.close();
      } catch (IOException exception) {
      }
   }
}
