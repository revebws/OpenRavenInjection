package io.github.raveninjection.client.stream.mixin;

import java.util.List;
import java.util.Map;
import net.minecraft.client.shader.ShaderManager;
import net.minecraft.client.shader.ShaderUniform;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ShaderManager.class)
public interface StreamShaderManagerAccess {
   @Accessor("shaderUniforms")
   List<ShaderUniform> ravenstream$getUniforms();

   @Accessor("shaderSamplers")
   Map<String, Object> ravenstream$getSamplers();
}
