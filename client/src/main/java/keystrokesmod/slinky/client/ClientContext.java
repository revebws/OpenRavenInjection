package keystrokesmod.slinky.client;

import net.minecraft.client.Minecraft;

public final class ClientContext {
   public Minecraft minecraft() {
      return Minecraft.getMinecraft();
   }

   public boolean ready() {
      Minecraft game = this.minecraft();
      return game != null && game.thePlayer != null && game.theWorld != null;
   }
}
