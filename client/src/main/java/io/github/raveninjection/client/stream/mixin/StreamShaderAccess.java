package io.github.raveninjection.client.stream.mixin;

import java.util.List;
import net.minecraft.client.shader.Shader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Shader.class)
public interface StreamShaderAccess {
   @Accessor("listAuxFramebuffers")
   List<Object> ravenstream$getAuxiliary();
}
