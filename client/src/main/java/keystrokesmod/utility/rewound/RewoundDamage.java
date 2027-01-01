package keystrokesmod.utility.rewound;

import java.util.function.Consumer;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.network.Packet;
import net.minecraft.network.play.client.C03PacketPlayer;
import net.minecraft.network.play.client.C03PacketPlayer.C04PacketPlayerPosition;
import net.minecraft.potion.Potion;

public final class RewoundDamage {
   private RewoundDamage() {
   }

   public static boolean prepare(EntityPlayerSP entityPlayerSP, Consumer<Packet<?>> consumer) {
      float value = 3.0F;
      if (entityPlayerSP.isPotionActive(Potion.jump)) {
         value += entityPlayerSP.getActivePotionEffect(Potion.jump).getAmplifier() + 1;
      }

      float value2 = 0.42F;
      int index = (int)Math.ceil(value / value2);
      if (index >= 1 && index <= 64) {
         double posX2 = entityPlayerSP.posX;
         double posY2 = entityPlayerSP.posY;
         double posZ2 = entityPlayerSP.posZ;

         for (int i = 0; i < index; i++) {
            consumer.accept(new C04PacketPlayerPosition(posX2, posY2 + value2, posZ2, false));
            consumer.accept(new C04PacketPlayerPosition(posX2, posY2, posZ2, false));
         }

         consumer.accept(new C03PacketPlayer(true));
         entityPlayerSP.motionY = 1.0;
         return true;
      } else {
         return false;
      }
   }
}
