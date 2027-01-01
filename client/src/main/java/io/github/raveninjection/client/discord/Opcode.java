package io.github.raveninjection.client.discord;

public enum Opcode {
   Handshake,
   Frame,
   Close,
   Ping,
   Pong;

   private static final Opcode[] VALUES = values();

   public static Opcode valueOf(int index) {
      if (index >= 0 && index < VALUES.length) {
         return VALUES[index];
      } else {
         throw new IllegalArgumentException("Unknown Discord IPC opcode");
      }
   }
}
