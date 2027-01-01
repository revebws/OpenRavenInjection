package keystrokesmod.utility.shader.effects;

import java.util.ArrayList;
import java.util.List;
import keystrokesmod.utility.RenderUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.shader.Framebuffer;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;

public class Blur {
   private static final Minecraft mc = Minecraft.getMinecraft();
   private static Blur instance;
   public Framebuffer first = new Framebuffer(1, 1, false);
   public List<Framebuffer> buffers = new ArrayList<>();
   public Shader up = new Shader(
      "#version 120\n\nuniform sampler2D inTexture, textureToCheck;\nuniform vec2 halfpixel, offset, iResolution;\nuniform int check;\n\nvoid main() {\n    vec2 uv = gl_FragCoord.xy / iResolution;\n    vec4 sum = texture2D(inTexture, uv + vec2(-halfpixel.x * 2.0, 0.0) * offset);\n    sum += texture2D(inTexture, uv + vec2(-halfpixel.x, halfpixel.y) * offset) * 2.0;\n    sum += texture2D(inTexture, uv + vec2(0.0, halfpixel.y * 2.0) * offset);\n    sum += texture2D(inTexture, uv + vec2(halfpixel.x, halfpixel.y) * offset) * 2.0;\n    sum += texture2D(inTexture, uv + vec2(halfpixel.x * 2.0, 0.0) * offset);\n    sum += texture2D(inTexture, uv + vec2(halfpixel.x, -halfpixel.y) * offset) * 2.0;\n    sum += texture2D(inTexture, uv + vec2(0.0, -halfpixel.y * 2.0) * offset);\n    sum += texture2D(inTexture, uv + vec2(-halfpixel.x, -halfpixel.y) * offset) * 2.0;\n    vec4 average = sum / 12.0;\n    gl_FragColor = vec4(average.rgb, mix(1.0, texture2D(textureToCheck, gl_TexCoord[0].st).a, check));\n}"
   );
   public Shader down = new Shader(
      "#version 120\n\nuniform sampler2D inTexture;\nuniform vec2 offset, halfpixel, iResolution;\n\nvoid main() {\n    vec2 uv = gl_FragCoord.xy / iResolution;\n    vec4 sum = texture2D(inTexture, uv) * 4.0;\n    sum += texture2D(inTexture, uv - halfpixel.xy * offset);\n    sum += texture2D(inTexture, uv + halfpixel.xy * offset);\n    sum += texture2D(inTexture, uv + vec2(halfpixel.x, -halfpixel.y) * offset);\n    sum += texture2D(inTexture, uv - vec2(halfpixel.x, -halfpixel.y) * offset);\n    gl_FragColor = vec4(sum.rgb * 0.125, 1.0);\n}"
   );
   public Framebuffer stencil = new Framebuffer(1, 1, true);
   public int iterations;
   private boolean stencilActive;

   public boolean isValid() {
      return this.up.isValid() && this.down.isValid();
   }

   public static Blur get() {
      if (instance == null) {
         instance = new Blur();
      }

      return instance;
   }

   public void setup(float n) {
      for (Framebuffer fb : this.buffers) {
         fb.deleteFramebuffer();
      }

      this.buffers.clear();
      this.first = this.resize(null, false);
      this.buffers.add(this.first);

      for (int i = 1; i <= n; i++) {
         int index = Math.max(1, (int)(mc.displayWidth / Math.pow(2.0, i)));
         int index2 = Math.max(1, (int)(mc.displayHeight / Math.pow(2.0, i)));
         Framebuffer fb = new Framebuffer(index, index2, false);
         fb.setFramebufferFilter(9729);
         GlStateManager.bindTexture(fb.framebufferTexture);
         GL11.glTexParameteri(3553, 10242, 33648);
         GL11.glTexParameteri(3553, 10243, 33648);
         GlStateManager.bindTexture(0);
         this.buffers.add(fb);
      }
   }

   public Framebuffer resize(Framebuffer fb, boolean depth) {
      int index = Math.max(1, mc.displayWidth);
      int index2 = Math.max(1, mc.displayHeight);
      if (fb != null && fb.framebufferWidth == index && fb.framebufferHeight == index2) {
         return fb;
      }

      if (fb != null) {
         fb.deleteFramebuffer();
      }

      return new Framebuffer(index, index2, depth);
   }

   public void pass(Framebuffer fb, int texture, Shader shader, float offset) {
      fb.framebufferClear();
      fb.bindFramebuffer(false);
      shader.use();
      GL11.glBindTexture(3553, texture);
      shader.uniformf("offset", offset, offset);
      shader.uniformi("inTexture", 0);
      shader.uniformi("check", 0);
      shader.uniformf("halfpixel", 1.0F / fb.framebufferWidth, 1.0F / fb.framebufferHeight);
      shader.uniformf("iResolution", fb.framebufferWidth, fb.framebufferHeight);
      RenderUtils.screenQuad();
      shader.stop();
   }

   public void startStencil() {
      if (this.isValid()) {
         this.stencil = this.resize(this.stencil, false);
      }

      this.stencil.framebufferClear();
      this.stencil.bindFramebuffer(false);
      this.stencilActive = true;
   }

   public void render(int n, float offset) {
      if (this.stencilActive) {
         this.stencil.unbindFramebuffer();
         this.stencilActive = false;
      }

      if (this.isValid() && n > 0 && !(offset <= 0.0F) && mc.displayWidth > 0 && mc.displayHeight > 0) {
         if (this.iterations != n || this.first.framebufferWidth != mc.displayWidth || this.first.framebufferHeight != mc.displayHeight) {
            this.setup(n);
            this.iterations = n;
         }

         this.pass(this.buffers.get(1), mc.getFramebuffer().framebufferTexture, this.down, offset);

         for (int i = 1; i < n; i++) {
            this.pass(this.buffers.get(i + 1), this.buffers.get(i).framebufferTexture, this.down, offset);
         }

         for (int j = n; j > 1; j--) {
            this.pass(this.buffers.get(j - 1), this.buffers.get(j).framebufferTexture, this.up, offset);
         }

         Framebuffer out = this.buffers.get(0);
         out.framebufferClear();
         out.bindFramebuffer(false);
         this.up.use();
         this.up.uniformf("offset", offset, offset);
         this.up.uniformi("inTexture", 0);
         this.up.uniformi("check", 1);
         this.up.uniformi("textureToCheck", 16);
         this.up.uniformf("halfpixel", 1.0F / out.framebufferWidth, 1.0F / out.framebufferHeight);
         this.up.uniformf("iResolution", out.framebufferWidth, out.framebufferHeight);
         GL13.glActiveTexture(34000);
         GL11.glBindTexture(3553, this.stencil.framebufferTexture);
         GL13.glActiveTexture(33984);
         GL11.glBindTexture(3553, this.buffers.get(1).framebufferTexture);
         RenderUtils.screenQuad();
         this.up.stop();
         mc.getFramebuffer().bindFramebuffer(true);
         GL11.glBindTexture(3553, this.buffers.get(0).framebufferTexture);
         GlStateManager.enableAlpha();
         GlStateManager.alphaFunc(516, 0.0F);
         GlStateManager.enableBlend();
         GlStateManager.blendFunc(770, 771);
         RenderUtils.screenQuad();
         GlStateManager.bindTexture(0);
         GlStateManager.disableBlend();
      } else {
         mc.getFramebuffer().bindFramebuffer(true);
      }
   }
}
