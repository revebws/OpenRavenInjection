package keystrokesmod.mixin.impl.accessor;

import net.minecraft.client.entity.EntityPlayerSP;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(EntityPlayerSP.class)
public interface IAccessorEntityPlayerSP {
   @Accessor("serverSprintState")
   boolean getServerSprintState();

   @Accessor("serverSneakState")
   boolean getServerSneakState();

   @Accessor("lastReportedPosX")
   double getLastReportedPosX();

   @Accessor("lastReportedPosY")
   double getLastReportedPosY();

   @Accessor("lastReportedPosZ")
   double getLastReportedPosZ();

   @Accessor("lastReportedYaw")
   float getLastReportedYaw();

   @Accessor("lastReportedPitch")
   float getLastReportedPitch();
}
