package io.github.raveninjection.client.stream.mixin;

import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import net.minecraft.client.shader.ShaderUniform;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ShaderUniform.class)
public interface StreamShaderUniformAccess {
   @Accessor("uniformFloatBuffer")
   FloatBuffer ravenstream$getFloats();

   @Accessor("uniformIntBuffer")
   IntBuffer ravenstream$getInts();

   @Accessor("dirty")
   void ravenstream$setDirty(boolean flag);
}
