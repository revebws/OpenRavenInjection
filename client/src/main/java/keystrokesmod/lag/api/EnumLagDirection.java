package keystrokesmod.lag.api;

import io.github.raveninjection.client.platform.NativeSymbols;
import java.util.EnumSet;
import java.util.Set;
import java.util.function.Consumer;
import keystrokesmod.utility.IMinecraftInstance;
import keystrokesmod.utility.Utils;
import net.minecraft.client.network.NetHandlerPlayClient;
import net.minecraft.network.Packet;
import net.minecraft.network.ThreadQuickExitException;
import org.jetbrains.annotations.NotNull;

public enum EnumLagDirection implements IMinecraftInstance {
   INBOUND(packet -> {
      try {
         ((Packet<NetHandlerPlayClient>)packet).processPacket(mc.getNetHandler());
      } catch (ThreadQuickExitException exception) {
      } catch (Exception e) {
         Utils.sendDebugMessage("error while handling packet: " + NativeSymbols.simpleName(packet.getClass()));
      }
   }),
   OUTBOUND(packet -> mc.getNetHandler().addToSendQueue(packet));

   @NotNull
   public static final Set<EnumLagDirection> ONLY_INBOUND = EnumSet.of(INBOUND);
   @NotNull
   public static final Set<EnumLagDirection> ONLY_OUTBOUND = EnumSet.of(OUTBOUND);
   @NotNull
   public static final Set<EnumLagDirection> BIDIRECTIONAL = EnumSet.allOf(EnumLagDirection.class);
   @NotNull
   private final Consumer<Packet<?>> channel;

   EnumLagDirection(@NotNull final Consumer<Packet<?>> channel) {
      this.channel = channel;
   }

   public void passThroughChannel(@NotNull Packet<?> packet) {
      this.channel.accept(packet);
   }
}
