package io.github.raveninjection.client.stream.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.github.raveninjection.client.stream.StreamRenderer;
import net.minecraft.client.renderer.EntityRenderer;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(EntityRenderer.class)
public abstract class StreamViewShaderMixin {
   @WrapMethod(method = "loadEntityShader")
   private void ravenstream$entity(Entity entity, Operation<Void> original) {
      StreamRenderer.shaderEntity((EntityRenderer)(Object)this, entity, original);
   }

   @WrapMethod(method = "activateNextShader")
   private void ravenstream$next(Operation<Void> original) {
      StreamRenderer.shaderNext((EntityRenderer)(Object)this, original);
   }

   @WrapMethod(method = "stopUseShader")
   private void ravenstream$stop(Operation<Void> original) {
      StreamRenderer.shaderStop((EntityRenderer)(Object)this, original);
   }

   @WrapMethod(method = "switchUseShader")
   private void ravenstream$toggle(Operation<Void> original) {
      StreamRenderer.shaderToggle((EntityRenderer)(Object)this, original);
   }

   @WrapMethod(method = "loadShader")
   private void ravenstream$load(ResourceLocation resource, Operation<Void> original) {
      StreamRenderer.shaderLoad((EntityRenderer)(Object)this, resource, original);
   }

   @WrapMethod(method = "onResourceManagerReload")
   private void ravenstream$reload(IResourceManager resources, Operation<Void> original) {
      StreamRenderer.shaderReload((EntityRenderer)(Object)this, resources, original);
   }

   @WrapMethod(method = "updateShaderGroupSize")
   private void ravenstream$resize(int width, int height, Operation<Void> original) {
      StreamRenderer.shaderResize((EntityRenderer)(Object)this, width, height, original);
   }
}
