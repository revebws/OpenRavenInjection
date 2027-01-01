package keystrokesmod.mixin.impl.accessor;

import net.minecraft.client.renderer.EntityRenderer;
import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(EntityRenderer.class)
public interface IAccessorEntityRenderer {
   @Invoker("setupCameraTransform")
   void callSetupCameraTransform(float value, int index);

   @Invoker("loadShader")
   void callLoadShader(ResourceLocation resourceLocation);

   @Accessor("useShader")
   boolean getUseShader();

   @Accessor("useShader")
   void setUseShader(boolean flag);

   @Accessor("shaderIndex")
   int getShaderIndex();

   @Accessor("shaderIndex")
   void setShaderIndex(int index);

   @Accessor("thirdPersonDistance")
   void setThirdPersonDistance(float value);

   @Accessor("pointedEntity")
   Entity getPointedEntity();

   @Accessor("pointedEntity")
   void setPointedEntity(Entity entity);
}
