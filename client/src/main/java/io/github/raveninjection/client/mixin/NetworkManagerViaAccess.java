package io.github.raveninjection.client.mixin;

import io.netty.channel.Channel;
import net.minecraft.network.EnumPacketDirection;
import net.minecraft.network.NetworkManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(NetworkManager.class)
public interface NetworkManagerViaAccess {
   @Accessor("channel")
   Channel raveninjection$viaChannel();

   @Accessor("direction")
   EnumPacketDirection raveninjection$viaDirection();
}
