package io.github.raveninjection.client.discord;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.net.UnixDomainSocketAddress;
import java.nio.Buffer;
import java.nio.ByteBuffer;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;

final class UnixConnection extends Connection {
   private final SocketChannel channel;
   private final Consumer<Packet> callback;

   UnixConnection(String text, Consumer<Packet> consumer) throws IOException {
      this.channel = SocketChannel.open(UnixDomainSocketAddress.of(text));
      this.callback = consumer;
      Thread thread = new Thread(this::readLoop, "Discord IPC Read");
      thread.setDaemon(true);
      thread.start();
   }

   private void readLoop() {
      ByteBuffer byteBuffer = ByteBuffer.allocate(4);
      ByteBuffer byteBuffer2 = null;
      Opcode opcode = null;

      try {
         while (this.channel.isOpen()) {
            if (byteBuffer2 == null && opcode == null) {
               this.readFully(byteBuffer);
               opcode = Opcode.valueOf(Integer.reverseBytes(byteBuffer.getInt(0)));
               ByteBuffer byteBuffer3 = (ByteBuffer)((Buffer)byteBuffer).clear();
            } else if (byteBuffer2 == null) {
               this.readFully(byteBuffer);
               int int2 = Integer.reverseBytes(byteBuffer.getInt(0));
               if (int2 < 0 || int2 > 1048576) {
                  break;
               }

               ByteBuffer byteBuffer4 = (ByteBuffer)((Buffer)byteBuffer).clear();
               byteBuffer2 = ByteBuffer.allocate(int2);
            } else {
               this.readFully(byteBuffer2);
               String text = StandardCharsets.UTF_8.decode((ByteBuffer)((Buffer)byteBuffer2).flip()).toString();
               this.callback.accept(new Packet(opcode, new JsonParser().parse(text).getAsJsonObject()));
               opcode = null;
               byteBuffer2 = null;
            }
         }
      } catch (Exception exception) {
         if (this.channel.isOpen()) {
            DiscordIPC.connectionClosed();
         }
      } finally {
         this.close();
      }
   }

   private void readFully(ByteBuffer byteBuffer) throws IOException {
      while (byteBuffer.hasRemaining()) {
         int index = this.channel.read(byteBuffer);
         if (index < 0) {
            throw new IOException("Discord IPC closed");
         }
      }
   }

   @Override
   protected void write(ByteBuffer byteBuffer) {
      try {
         while (byteBuffer.hasRemaining()) {
            this.channel.write(byteBuffer);
         }
      } catch (IOException exception) {
      }
   }

   @Override
   public void close() {
      try {
         this.channel.close();
      } catch (IOException exception) {
      }
   }
}
