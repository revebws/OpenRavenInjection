package keystrokesmod.script.model;

import io.github.raveninjection.client.platform.NativeHooks;
import io.github.raveninjection.client.platform.NativeSymbols;
import net.minecraft.tileentity.TileEntitySkull;

public class TileEntity {
   private net.minecraft.tileentity.TileEntity tileEntity;
   private Vec3 position;
   public String type;
   public String name;

   public TileEntity(net.minecraft.tileentity.TileEntity tileEntity) {
      this.tileEntity = tileEntity;
      this.position = new Vec3(tileEntity.getPos().getX(), tileEntity.getPos().getY(), tileEntity.getPos().getZ());
      this.type = NativeSymbols.simpleName(tileEntity.getBlockType().getClass());
      this.name = NativeHooks.registryName(tileEntity.getBlockType()).replace("minecraft:", "");
   }

   public Vec3 getPosition() {
      return this.position;
   }

   public Object[] getSkullData() {
      if (this.tileEntity instanceof TileEntitySkull skull) {
         Object[] skullData = new Object[]{skull.getSkullType(), skull.getSkullRotation(), null, null, null};
         if (skull.getPlayerProfile() == null) {
            skullData[2] = skullData[3] = null;
         } else {
            skullData[2] = skull.getPlayerProfile().getName();
            skullData[3] = skull.getPlayerProfile().getId();
         }

         return skullData;
      } else {
         return null;
      }
   }
}
