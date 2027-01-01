package io.github.raveninjection.client.stream.mixin;

import java.util.Random;
import net.minecraft.client.renderer.EntityRenderer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(EntityRenderer.class)
public interface StreamRendererAccess {
   @Accessor("random")
   Random ravenstream$getRandom();

   @Accessor("random")
   void ravenstream$setRandom(Random random);

   @Accessor("rainSoundCounter")
   int ravenstream$getRainSoundCounter();

   @Accessor("rainSoundCounter")
   void ravenstream$setRainSoundCounter(int index);

   @Accessor("rendererUpdateCount")
   int ravenstream$getUpdateCount();

   @Invoker("addRainParticles")
   void ravenstream$addRainParticles();

   @Accessor("frameCount")
   int ravenstream$getFrameCount();

   @Accessor("frameCount")
   void ravenstream$setFrameCount(int index);

   @Accessor("lightmapTexture")
   DynamicTexture ravenstream$getLightmap();

   @Accessor("lightmapUpdateNeeded")
   void ravenstream$setLightmapDirty(boolean flag);

   @Accessor("renderHand")
   boolean ravenstream$getRenderHand();

   @Invoker("renderHand")
   void ravenstream$renderHand(float value, int index);

   @Invoker("renderWorldDirections")
   void ravenstream$renderDirections(float value);
}
