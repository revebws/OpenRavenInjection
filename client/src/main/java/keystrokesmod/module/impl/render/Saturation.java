package keystrokesmod.module.impl.render;

import java.io.IOException;
import java.util.List;
import keystrokesmod.mixin.impl.accessor.IAccessorShaderGroup;
import keystrokesmod.mixin.interfaces.ISaturationRenderer;
import keystrokesmod.module.Module;
import keystrokesmod.module.setting.impl.SliderSetting;
import net.minecraft.client.shader.Shader;
import net.minecraft.client.shader.ShaderGroup;
import net.minecraft.client.shader.ShaderUniform;
import net.minecraft.util.ResourceLocation;

public class Saturation extends Module {
   private static final ResourceLocation SHADER_LOCATION = new ResourceLocation("minecraft:shaders/post/color_convolve.json");
   private SliderSetting saturationSlider;
   private float lastSaturation = 1.0F;

   public Saturation() {
      super("Saturation", Module.category.render);
      this.registerSetting(this.saturationSlider = new SliderSetting("Saturation", 1.0, -1.0, 5.0, 0.05));
   }

   @Override
   public void onEnable() {
      this.loadShader();
   }

   @Override
   public void onDisable() {
      this.removeShader();
   }

   @Override
   public void onUpdate() {
      float current = (float)this.saturationSlider.getInput();
      if (!this.isShaderActive()) {
         this.loadShader();
      }

      if (current != this.lastSaturation) {
         this.lastSaturation = current;
         this.applySaturation();
      }
   }

   private void loadShader() {
      if (mc.theWorld != null) {
         if (!this.isShaderActive()) {
            try {
               ShaderGroup shader = new ShaderGroup(mc.getTextureManager(), mc.getResourceManager(), mc.getFramebuffer(), SHADER_LOCATION);
               shader.createBindFramebuffers(mc.displayWidth, mc.displayHeight);
               ISaturationRenderer ren = this.getSaturationRenderer();
               if (ren != null) {
                  ren.raven$setSaturationShader(shader);
               }

               this.lastSaturation = (float)this.saturationSlider.getInput();
               this.applySaturation();
            } catch (IOException e) {
               e.printStackTrace();
            }
         }
      }
   }

   private void removeShader() {
      ISaturationRenderer renderer = this.getSaturationRenderer();
      if (renderer != null) {
         ShaderGroup shader = renderer.raven$getSaturationShader();
         if (shader != null) {
            shader.deleteShaderGroup();
         }

         renderer.raven$setSaturationShader(null);
      }
   }

   private void applySaturation() {
      ISaturationRenderer renderer = this.getSaturationRenderer();
      if (renderer != null) {
         ShaderGroup shader = renderer.raven$getSaturationShader();
         if (shader != null) {
            List<Shader> shaders = ((IAccessorShaderGroup)shader).getListShaders();
            if (shaders != null) {
               for (Shader s : shaders) {
                  ShaderUniform su = s.getShaderManager().getShaderUniform("Saturation");
                  if (su != null) {
                     su.set(this.lastSaturation);
                  }
               }
            }
         }
      }
   }

   private boolean isShaderActive() {
      ISaturationRenderer renderer = this.getSaturationRenderer();
      return renderer != null && renderer.raven$getSaturationShader() != null;
   }

   private ISaturationRenderer getSaturationRenderer() {
      return mc.entityRenderer == null ? null : (ISaturationRenderer)mc.entityRenderer;
   }
}
