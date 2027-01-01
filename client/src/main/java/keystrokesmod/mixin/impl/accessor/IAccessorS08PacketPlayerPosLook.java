package keystrokesmod.mixin.impl.accessor;

import net.minecraft.network.play.server.S08PacketPlayerPosLook;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(S08PacketPlayerPosLook.class)
public interface IAccessorS08PacketPlayerPosLook {
   @Accessor("yaw")
   void setYaw(float value);

   @Accessor("pitch")
   void setPitch(float value);
}
