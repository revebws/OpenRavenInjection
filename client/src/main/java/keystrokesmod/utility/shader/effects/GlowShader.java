package keystrokesmod.utility.shader.effects;

import java.util.ArrayList;
import java.util.List;
import keystrokesmod.utility.RenderUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.shader.Framebuffer;
import org.lwjgl.opengl.GL11;

public class GlowShader {
   private static final Minecraft mc = Minecraft.getMinecraft();
   private static GlowShader instance;
   private int iterations;
   private final Shader down;
   private final Shader up;
   private Framebuffer capture = new Framebuffer(1, 1, false);
   private Framebuffer first = new Framebuffer(1, 1, true);
   private final List<Framebuffer> buffers = new ArrayList<>();
   private boolean captureActive;

   public boolean isValid() {
      return this.up.isValid() && this.down.isValid();
   }

   public static GlowShader get() {
      if (instance == null) {
         instance = new GlowShader();
      }

      return instance;
   }

   public GlowShader() {
      this.up = new Shader(
         "#version 120\n\nuniform sampler2D inTexture, textureToCheck;\nuniform vec2 halfpixel, offset, iResolution;\nuniform int check;\n\nvoid main() {\n    vec2 uv = gl_FragCoord.xy / iResolution;\n\n    vec2 offset1 = vec2(-halfpixel.x, 0.0) * offset;\n    vec2 offset2 = vec2(-halfpixel.x, halfpixel.y) * offset;\n    vec2 offset3 = vec2(0.0, halfpixel.y * 2.0) * offset;\n    vec2 offset4 = vec2(halfpixel.x, halfpixel.y) * offset;\n    vec2 offset5 = vec2(halfpixel.x * 2.0, 0.0) * offset;\n    vec2 offset6 = vec2(halfpixel.x, -halfpixel.y) * offset;\n    vec2 offset7 = vec2(0.0, -halfpixel.y * 2.0) * offset;\n    vec2 offset8 = vec2(-halfpixel.x, -halfpixel.y) * offset;\n\n    vec4 sum = texture2D(inTexture, uv + offset1);\n    sum.rgb *= sum.a;\n    vec4 smpl1 = texture2D(inTexture, uv + offset2);\n    smpl1.rgb *= smpl1.a;\n    sum += smpl1 * 2.0;\n    vec4 smp2 = texture2D(inTexture, uv + offset3);\n    smp2.rgb *= smp2.a;\n    sum += smp2;\n    vec4 smp3 = texture2D(inTexture, uv + offset4);\n    smp3.rgb *= smp3.a;\n    sum += smp3 * 2.0;\n    vec4 smp4 = texture2D(inTexture, uv + offset5);\n    smp4.rgb *= smp4.a;\n    sum += smp4;\n    vec4 smp5 = texture2D(inTexture, uv + offset6);\n    smp5.rgb *= smp5.a;\n    sum += smp5 * 2.0;\n    vec4 smp6 = texture2D(inTexture, uv + offset7);\n    smp6.rgb *= smp6.a;\n    sum += smp6;\n    vec4 smp7 = texture2D(inTexture, uv + offset8);\n    smp7.rgb *= smp7.a;\n    sum += smp7 * 2.0;\n\n    vec4 result = sum / 12.0;\n    float checkAlpha = texture2D(textureToCheck, gl_TexCoord[0].st).a;\n    gl_FragColor = vec4(result.rgb / result.a, mix(result.a, result.a * (1.0 - checkAlpha), float(check)));\n}\n"
      );
      this.down = new Shader(
         "#version 120\n\nuniform sampler2D inTexture;\nuniform vec2 offset, halfpixel, iResolution;\n\nvoid main() {\n    vec2 uv = gl_FragCoord.xy / iResolution;\n\n    vec4 sum = texture2D(inTexture, uv);\n    sum.rgb *= sum.a;\n    sum *= 4.0;\n    \n    vec4 smp1 = texture2D(inTexture, uv - halfpixel.xy * offset);\n    smp1.rgb *= smp1.a;\n    sum += smp1;\n    \n    vec4 smp2 = texture2D(inTexture, uv + halfpixel.xy * offset);\n    smp2.rgb *= smp2.a;\n    sum += smp2;\n    \n    vec4 smp3 = texture2D(inTexture, uv + vec2(halfpixel.x, -halfpixel.y) * offset);\n    smp3.rgb *= smp3.a;\n    sum += smp3;\n    \n    vec4 smp4 = texture2D(inTexture, uv - vec2(halfpixel.x, -halfpixel.y) * offset);\n    smp4.rgb *= smp4.a;\n    sum += smp4;\n    \n    vec4 result = sum / 8.0;\n    gl_FragColor = vec4(result.rgb / result.a, result.a);\n}\n"
      );
   }

   public void render(int n, float f) {
      if (this.captureActive) {
         this.capture.unbindFramebuffer();
         this.captureActive = false;
      }

      if (this.isValid() && n > 0 && !(f <= 0.0F) && mc.displayWidth > 0 && mc.displayHeight > 0) {
         if (this.iterations != n || this.first.framebufferWidth != mc.displayWidth || this.first.framebufferHeight != mc.displayHeight) {
            this.setup(n);
            this.iterations = n;
         }

         GlStateManager.enableAlpha();
         GlStateManager.alphaFunc(516, 0.0F);
         GlStateManager.enableBlend();
         GlStateManager.blendFunc(1, 1);
         GL11.glClearColor(0.0F, 0.0F, 0.0F, 0.0F);
         this.pass(this.buffers.get(1), this.capture.framebufferTexture, this.down, f);

         for (int i = 1; i < n; i++) {
            this.pass(this.buffers.get(i + 1), this.buffers.get(i).framebufferTexture, this.down, f);
         }

         for (int j = n; j > 1; j--) {
            this.pass(this.buffers.get(j - 1), this.buffers.get(j).framebufferTexture, this.up, f);
         }

         Framebuffer fb = this.buffers.get(0);
         fb.framebufferClear();
         fb.bindFramebuffer(false);
         this.up.use();
         this.up.uniformf("offset", f, f);
         this.up.uniformi("inTexture", 0);
         this.up.uniformi("check", 1);
         this.up.uniformi("textureToCheck", 16);
         this.up.uniformf("halfpixel", 1.0F / fb.framebufferWidth, 1.0F / fb.framebufferHeight);
         this.up.uniformf("iResolution", fb.framebufferWidth, fb.framebufferHeight);
         GlStateManager.setActiveTexture(34000);
         GL11.glBindTexture(3553, this.capture.framebufferTexture);
         GlStateManager.setActiveTexture(33984);
         GL11.glBindTexture(3553, this.buffers.get(1).framebufferTexture);
         RenderUtils.screenQuad();
         this.up.stop();
         GlStateManager.clearColor(0.0F, 0.0F, 0.0F, 0.0F);
         mc.getFramebuffer().bindFramebuffer(false);
         GL11.glBindTexture(3553, this.buffers.get(0).framebufferTexture);
         GlStateManager.enableAlpha();
         GlStateManager.alphaFunc(516, 0.0F);
         GlStateManager.enableBlend();
         GlStateManager.blendFunc(770, 771);
         RenderUtils.screenQuad();
         GlStateManager.bindTexture(0);
         GlStateManager.enableAlpha();
         GlStateManager.alphaFunc(516, 0.0F);
         GlStateManager.enableBlend();
         GlStateManager.blendFunc(770, 771);
      } else {
         mc.getFramebuffer().bindFramebuffer(true);
      }
   }

   private Framebuffer resize(Framebuffer fb, boolean depth) {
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

   private void setup(float f) {
      for (Framebuffer fb : this.buffers) {
         fb.deleteFramebuffer();
      }

      this.buffers.clear();
      this.first = this.resize(null, true);
      this.buffers.add(this.first);

      for (int n = 1; n <= f; n++) {
         int index = Math.max(1, (int)(mc.displayWidth / Math.pow(2.0, n)));
         int index2 = Math.max(1, (int)(mc.displayHeight / Math.pow(2.0, n)));
         Framebuffer fb = new Framebuffer(index, index2, true);
         fb.setFramebufferFilter(9729);
         GlStateManager.bindTexture(fb.framebufferTexture);
         GL11.glTexParameteri(3553, 10242, 33648);
         GL11.glTexParameteri(3553, 10243, 33648);
         GlStateManager.bindTexture(0);
         this.buffers.add(fb);
      }
   }

   private void pass(Framebuffer fb, int texture, Shader shader, float f) {
      fb.framebufferClear();
      fb.bindFramebuffer(false);
      shader.use();
      GL11.glBindTexture(3553, texture);
      shader.uniformf("offset", f, f);
      shader.uniformi("inTexture", 0);
      shader.uniformi("check", 0);
      shader.uniformf("halfpixel", 1.0F / fb.framebufferWidth, 1.0F / fb.framebufferHeight);
      shader.uniformf("iResolution", fb.framebufferWidth, fb.framebufferHeight);
      RenderUtils.screenQuad();
      shader.stop();
   }

   public void startCapture() {
      if (this.isValid()) {
         this.capture = this.resize(this.capture, false);
      }

      this.capture.framebufferClear();
      this.capture.bindFramebuffer(false);
      this.captureActive = true;
   }

   public void render(Framebuffer fb, int n, float f) {
      Framebuffer saved = this.capture;
      this.capture = fb;

      try {
         this.render(n, f);
      } finally {
         this.capture = saved;
      }
   }
}
