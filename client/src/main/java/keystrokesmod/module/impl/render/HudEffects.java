package keystrokesmod.module.impl.render;

import java.nio.Buffer;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.List;
import keystrokesmod.module.impl.render.HUD.Row;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.GroupSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.font.RavenFontRenderer;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.shader.Framebuffer;
import org.apache.logging.log4j.LogManager;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GLContext;

final class HudEffects {
   private static final int SHADOW = 1;
   private static final int GLOW = 2;
   private static final int DOWNSAMPLE = 2;
   private static final int MAX_TAPS = 16;
   private static final String FILTER_VERTEX = "#version 120\nvoid main() {\n    gl_TexCoord[0] = gl_MultiTexCoord0;\n    gl_Position = gl_Vertex;\n}\n";
   private static final String FILTER_FRAGMENT = "#version 120\nuniform sampler2D source, mask;\nuniform vec4 sourceRect;\nuniform vec2 stepSize, sourceInset, sourceLimit, maskScale;\nuniform int taps, effect;\nuniform float weights[16], intensity;\n\nvec4 sampleSource(vec2 uv) {\n    return texture2D(source, clamp(uv, sourceInset, sourceLimit));\n}\n\nvoid main() {\n    vec2 uv = gl_TexCoord[0].xy;\n    vec2 center = mix(sourceRect.xy, sourceRect.zw, uv);\n    vec4 sum = sampleSource(center) * weights[0];\n    for (int i = 1; i < 16; i++) {\n        if (i >= taps) break;\n        vec2 offset = stepSize * float(i);\n        sum += (sampleSource(center - offset) + sampleSource(center + offset)) * weights[i];\n    }\n    if (effect != 0) {\n        float outside = 1.0 - texture2D(mask, uv * maskScale).a;\n        vec3 color = effect == 2 ? sum.rgb / max(sum.a, 0.001) : vec3(0.0);\n        gl_FragColor = vec4(color, outside * (1.0 - exp(-sum.a * intensity)));\n    } else {\n        gl_FragColor = sum;\n    }\n}\n";
   private static final String PLATE_VERTEX = "#version 120\nvarying vec4 shape;\nvoid main() {\n    gl_TexCoord[0] = gl_MultiTexCoord0;\n    gl_FrontColor = gl_Color;\n    shape = gl_MultiTexCoord1;\n    gl_Position = ftransform();\n}\n";
   private static final String PLATE_FRAGMENT = "#version 120\nuniform sampler2D source;\nuniform vec4 crop;\nuniform int useBackdrop;\nvarying vec4 shape;\n\nvoid main() {\n    vec2 local = gl_TexCoord[0].xy;\n    bool joined = local.y < 0.0 ? mod(shape.w, 2.0) > 0.5 : shape.w >= 2.0;\n    vec2 offset = abs(local) - shape.xy + shape.z;\n    float distance = joined ? abs(local.x) - shape.x\n            : length(max(offset, 0.0)) + min(max(offset.x, offset.y), 0.0) - shape.z;\n    float aa = max(0.001, 0.5 * fwidth(distance));\n    float coverage = 1.0 - smoothstep(-aa, aa, distance);\n    if (useBackdrop != 0) {\n        vec3 blurred = texture2D(source, (gl_FragCoord.xy - crop.xy) * crop.zw).rgb;\n        gl_FragColor = vec4(mix(blurred, gl_Color.rgb, gl_Color.a), coverage);\n    } else {\n        gl_FragColor = vec4(gl_Color.rgb, gl_Color.a * coverage);\n    }\n}\n";
   private final ButtonSetting shaders;
   private final ButtonSetting blur;
   private final SliderSetting blurRadius;
   private final SliderSetting blurCompression;
   private final SliderSetting shaderEffect;
   private final SliderSetting bloomRadius;
   private final SliderSetting bloomCompression;
   private final SliderSetting bloomIntensity;
   private final HudEffects.Surface scratch = new HudEffects.Surface();
   private final HudEffects.Surface layer = new HudEffects.Surface();
   private final HudEffects.Kernel sceneKernel = new HudEffects.Kernel();
   private final HudEffects.Kernel bloomKernel = new HudEffects.Kernel();
   private final IntBuffer viewport = BufferUtils.createIntBuffer(16);
   private final IntBuffer scissorBox = BufferUtils.createIntBuffer(16);
   private final HudEffects.GlyphState glyphState = new HudEffects.GlyphState();
   private HudEffects.Filter filter;
   private HudEffects.Plate plate;
   private boolean failed;
   private int cropX;
   private int cropY;
   private int cropWidth;
   private int cropHeight;
   private int width;
   private int height;

   HudEffects(HUD hud) {
      GroupSetting group = new GroupSetting("Effects");
      hud.registerSetting(group);
      hud.registerSetting(this.shaders = new ButtonSetting(group, "Shaders", false));
      hud.registerSetting(this.blur = new ButtonSetting(group, "Blur", true));
      hud.registerSetting(this.blurRadius = new SliderSetting(group, "Blur radius", 12.0, 1.0, 30.0, 1.0));
      hud.registerSetting(this.blurCompression = new SliderSetting(group, "Blur compression", 3.0, 1.0, 10.0, 0.1));
      hud.registerSetting(this.shaderEffect = new SliderSetting(group, "Shader effect", 1, new String[]{"Off", "Shadow", "Glow"}));
      hud.registerSetting(this.bloomRadius = new SliderSetting(group, "Bloom radius", 14.0, 1.0, 30.0, 1.0));
      hud.registerSetting(this.bloomCompression = new SliderSetting(group, "Bloom compression", 2.0, 1.0, 10.0, 0.1));
      hud.registerSetting(this.bloomIntensity = new SliderSetting(group, "Bloom intensity", 1.0, 0.1, 2.0, 0.05));
   }

   void guiUpdate(HUD hud) {
      boolean enabled = this.shaders.isToggled();
      this.blur.setVisible(enabled, hud);
      this.blurRadius.setVisible(enabled && this.blur.isToggled(), hud);
      this.blurCompression.setVisible(enabled && this.blur.isToggled(), hud);
      this.shaderEffect.setVisible(enabled, hud);
      boolean bloom = enabled && this.shaderEffect.getInput() != 0.0;
      this.bloomRadius.setVisible(bloom, hud);
      this.bloomCompression.setVisible(bloom, hud);
      this.bloomIntensity.setVisible(bloom, hud);
   }

   boolean blurEnabled() {
      return this.shaders.isToggled() && this.blur.isToggled();
   }

   boolean draw(
      Framebuffer scene,
      ScaledResolution resolution,
      List<Row> rows,
      RavenFontRenderer font,
      boolean background,
      int alpha,
      float rounding,
      int outlineMode,
      int outlineWidth,
      boolean right
   ) {
      if (this.shaders.isToggled() && !this.failed && OpenGlHelper.isFramebufferEnabled() && GLContext.getCapabilities().OpenGL20) {
         boolean useBlur = this.blur.isToggled();
         int effect = (int)this.shaderEffect.getInput();
         if (!useBlur && effect == 0) {
            return false;
         }

         int target = GL11.glGetInteger(36006);
         useBlur &= target == scene.framebufferObject && scene.framebufferTexture > 0;
         if (!useBlur && effect == 0) {
            return false;
         }

         IntBuffer intBuffer = (IntBuffer)((Buffer)this.viewport).clear();
         GL11.glGetInteger(2978, this.viewport);
         int screenWidth = this.viewport.get(2);
         int screenHeight = this.viewport.get(3);
         if (this.viewport.get(0) == 0 && this.viewport.get(1) == 0 && screenWidth == scene.framebufferWidth && screenHeight == scene.framebufferHeight) {
            float blurSpread = useBlur ? spread(this.blurRadius, this.blurCompression) : 0.0F;
            float bloomSpread = effect != 0 ? spread(this.bloomRadius, this.bloomCompression) : 0.0F;
            int scale = resolution.getScaleFactor();
            int margin = (int)Math.ceil(Math.max(blurSpread, bloomSpread)) + (outlineWidth + 2) * scale + 4;
            if (!this.crop(rows, screenWidth, screenHeight, scale, margin)) {
               return false;
            }

            int program = GL11.glGetInteger(35725);
            boolean scissor = GL11.glIsEnabled(3089);
            if (scissor) {
               intBuffer = (IntBuffer)((Buffer)this.scissorBox).clear();
               GL11.glGetInteger(3088, this.scissorBox);
            }

            if (effect != 0 && !background) {
               this.glyphState.save();
            }

            GL11.glPushAttrib(817153);
            boolean drewBackdrop = false;

            try {
               GL13.glActiveTexture(33984);
               GL11.glDisable(2929);
               GL11.glDisable(2960);
               GL11.glDisable(3089);
               GL11.glDisable(2884);
               GL11.glDisable(3008);
               GL11.glColorMask(true, true, true, true);
               GL14.glBlendEquation(32774);
               if (this.filter == null) {
                  this.filter = new HudEffects.Filter();
               }

               if (this.plate == null) {
                  this.plate = new HudEffects.Plate();
               }

               this.scratch.ensure(this.width, this.height);
               this.layer.ensure(this.width, this.height);
               if (useBlur) {
                  this.sceneKernel.update((int)this.blurRadius.getInput(), blurSpread);
                  this.filter.use(this.sceneKernel);
                  this.scratch.bind(this.width, this.height);
                  GL11.glDisable(3042);
                  this.filter
                     .source(
                        scene.framebufferTexture,
                        scene.framebufferTextureWidth,
                        scene.framebufferTextureHeight,
                        this.cropX,
                        this.cropY,
                        this.cropX + this.cropWidth,
                        this.cropY + this.cropHeight,
                        scene.framebufferWidth,
                        scene.framebufferHeight
                     );
                  this.filter.direction(this.sceneKernel.step / scene.framebufferTextureWidth, 0.0F);
                  quad(-1.0F, -1.0F, 1.0F, 1.0F);
                  this.layer.bind(this.width, this.height);
                  this.filter.source(this.scratch, this.width, this.height);
                  this.filter.direction(0.0F, this.sceneKernel.step * this.height / this.cropHeight / this.scratch.height);
                  quad(-1.0F, -1.0F, 1.0F, 1.0F);
                  this.bindTarget(target, screenWidth, screenHeight, scissor);
                  GL11.glEnable(3042);
                  GL14.glBlendFuncSeparate(770, 771, 1, 771);
                  this.plate.backdrop(this.layer, this.cropX, this.cropY, (float)this.width / this.cropWidth, (float)this.height / this.cropHeight);
                  drawPlates(rows, rounding, (background ? alpha : 0) << 24, false, 1.0F / scale);
                  drewBackdrop = true;
               }

               if (effect != 0) {
                  this.layer.bind(this.width, this.height);
                  GL11.glDisable(3089);
                  GL11.glDisable(3042);
                  GL11.glClearColor(0.0F, 0.0F, 0.0F, 0.0F);
                  GL11.glClear(16384);
                  this.captureMask(rows, font, background, rounding, outlineMode, outlineWidth, right, scale, screenHeight);
                  this.bloomKernel.update((int)this.bloomRadius.getInput(), bloomSpread);
                  this.filter.use(this.bloomKernel);
                  this.scratch.bind(this.width, this.height);
                  GL11.glDisable(3008);
                  GL11.glDisable(3042);
                  this.filter.source(this.layer, this.width, this.height);
                  this.filter.direction(this.bloomKernel.step * this.width / this.cropWidth / this.layer.width, 0.0F);
                  quad(-1.0F, -1.0F, 1.0F, 1.0F);
                  this.bindTarget(target, screenWidth, screenHeight, scissor);
                  GL11.glEnable(3042);
                  GL14.glBlendFuncSeparate(770, 771, 1, 771);
                  this.filter.source(this.scratch, this.width, this.height);
                  this.filter.direction(0.0F, this.bloomKernel.step * this.height / this.cropHeight / this.scratch.height);
                  this.filter.bloom(this.layer, this.width, this.height, effect, (float)this.bloomIntensity.getInput());
                  quad(
                     2.0F * this.cropX / screenWidth - 1.0F,
                     2.0F * this.cropY / screenHeight - 1.0F,
                     2.0F * (this.cropX + this.cropWidth) / screenWidth - 1.0F,
                     2.0F * (this.cropY + this.cropHeight) / screenHeight - 1.0F
                  );
               }
            } catch (RuntimeException ex) {
               this.failed = true;
               this.release();
               LogManager.getLogger("RavenInjection").warn("HUD shaders could not be rendered", ex);
            } finally {
               OpenGlHelper.glBindFramebuffer(OpenGlHelper.GL_FRAMEBUFFER, target);
               GL20.glUseProgram(program);
               GL11.glPopAttrib();
            }

            return drewBackdrop;
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   private boolean crop(List<Row> rows, int screenWidth, int screenHeight, int scale, int margin) {
      float left = Float.POSITIVE_INFINITY;
      float top = Float.POSITIVE_INFINITY;
      float right = Float.NEGATIVE_INFINITY;
      float bottom = Float.NEGATIVE_INFINITY;

      for (Row row : rows) {
         if (!(row.progress <= 0.0F) && !(row.clippedLeft >= row.clippedRight)) {
            left = Math.min(left, row.clippedLeft);
            top = Math.min(top, row.top);
            right = Math.max(right, row.clippedRight);
            bottom = Math.max(bottom, row.bottom);
         }
      }

      if (!(left >= right) && !(top >= bottom)) {
         this.cropX = Math.max(0, (int)Math.floor(left * scale) - margin);
         int rightPx = Math.min(screenWidth, (int)Math.ceil(right * scale) + margin);
         this.cropY = Math.max(0, screenHeight - (int)Math.ceil(bottom * scale) - margin);
         int topPx = Math.min(screenHeight, screenHeight - (int)Math.floor(top * scale) + margin);
         this.cropWidth = rightPx - this.cropX;
         this.cropHeight = topPx - this.cropY;
         if (this.cropWidth > 0 && this.cropHeight > 0) {
            this.width = (this.cropWidth + 2 - 1) / 2;
            this.height = (this.cropHeight + 2 - 1) / 2;
            return true;
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   private void captureMask(
      List<Row> rows, RavenFontRenderer font, boolean background, float rounding, int outlineMode, int outlineWidth, boolean right, int scale, int screenHeight
   ) {
      GL11.glMatrixMode(5889);
      GL11.glPushMatrix();
      GL11.glLoadIdentity();
      GL11.glOrtho(
         (double)this.cropX / scale,
         (double)(this.cropX + this.cropWidth) / scale,
         (double)(screenHeight - this.cropY) / scale,
         (double)(screenHeight - this.cropY - this.cropHeight) / scale,
         -1.0,
         1.0
      );
      GL11.glMatrixMode(5888);
      GL11.glPushMatrix();
      GL11.glLoadIdentity();

      try {
         if (background || outlineMode != 0) {
            this.plate.solid();
            GL11.glEnable(3042);
            GL14.glBlendFuncSeparate(770, 771, 1, 771);
            if (background) {
               drawPlates(rows, rounding, 0, true, 2.0F / scale);
            }

            if (outlineMode != 0) {
               this.drawSides(rows, outlineMode == 1, right, outlineWidth);
            }
         }

         if (!background) {
            this.drawGlyphs(rows, font, scale, screenHeight);
         }
      } finally {
         GL11.glPopMatrix();
         GL11.glMatrixMode(5889);
         GL11.glPopMatrix();
         GL11.glMatrixMode(5888);
      }
   }

   private void drawGlyphs(List<Row> rows, RavenFontRenderer font, int scale, int screenHeight) {
      GL20.glUseProgram(0);

      try {
         GL13.glActiveTexture(33985);
         GL11.glDisable(3553);
         GL13.glActiveTexture(33984);
         GL11.glBindTexture(3553, this.glyphState.texture);
         GlStateManager.setActiveTexture(33984);
         GlStateManager.enableTexture2D();
         GlStateManager.enableAlpha();
         GlStateManager.enableBlend();
         GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
         GL11.glEnable(3553);
         GL11.glEnable(3008);
         GL11.glEnable(3042);
         GL14.glBlendFuncSeparate(770, 771, 1, 0);
         GlStateManager.resetColor();
         float horizontal = (float)this.width / this.cropWidth;
         float vertical = (float)this.height / this.cropHeight;

         for (Row row : rows) {
            if (!(row.progress <= 0.0F) && !(row.clippedLeft >= row.clippedRight)) {
               if (row.progress < 1.0F) {
                  int left = (int)Math.floor((row.clippedLeft * scale - this.cropX) * horizontal);
                  int right = (int)Math.ceil((row.clippedRight * scale - this.cropX) * horizontal);
                  int bottom = (int)Math.floor((screenHeight - row.bottom * scale - this.cropY) * vertical);
                  int top = (int)Math.ceil((screenHeight - row.top * scale - this.cropY) * vertical);
                  GL11.glScissor(left, bottom, Math.max(0, right - left), Math.max(0, top - bottom));
                  GL11.glEnable(3089);
               }

               font.drawString(row.text, row.x, row.textY, row.color | 0xFF000000, false);
               if (row.progress < 1.0F) {
                  GL11.glDisable(3089);
               }
            }
         }
      } finally {
         this.glyphState.restore();
         GL13.glActiveTexture(33984);
         GL11.glDisable(3089);
      }
   }

   private void drawSides(List<Row> rows, boolean both, boolean right, int thickness) {
      GL11.glBegin(7);

      for (Row row : rows) {
         if (!(row.progress <= 0.0F)) {
            if (both || !right) {
               side(row, row.left - thickness, row.left);
            }

            if (both || right) {
               side(row, row.right, row.right + thickness);
            }
         }
      }

      GL11.glEnd();
   }

   private static void side(Row row, float left, float right) {
      float from = Math.max(left, row.clipLeft);
      float to = Math.min(right, row.clipRight);
      if (from < to) {
         shape(left, row.top, right, row.bottom, from, to, 0.0F, 0.0F, row.color | 0xFF000000, row.joinTop, row.joinBottom);
      }
   }

   private static void drawPlates(List<Row> rows, float radius, int color, boolean emitter, float pixel) {
      GL11.glBegin(7);

      for (Row row : rows) {
         if (!(row.progress <= 0.0F) && !(row.clippedLeft >= row.clippedRight)) {
            shape(
               row.left,
               row.top,
               row.right,
               row.bottom,
               Math.max(row.left - pixel, row.clipLeft),
               Math.min(row.right + pixel, row.clipRight),
               radius,
               pixel,
               emitter ? row.color | 0xFF000000 : color,
               row.joinTop,
               row.joinBottom
            );
         }
      }

      GL11.glEnd();
   }

   private static void shape(
      float left, float top, float right, float bottom, float from, float to, float rounding, float padding, int color, boolean joinTop, boolean joinBottom
   ) {
      float halfWidth = (right - left) * 0.5F;
      float halfHeight = (bottom - top) * 0.5F;
      float centerX = left + halfWidth;
      float centerY = top + halfHeight;
      float radius = Math.min(rounding, Math.min(halfWidth, halfHeight));
      GL11.glColor4ub((byte)(color >> 16), (byte)(color >> 8), (byte)color, (byte)(color >>> 24));
      GL13.glMultiTexCoord4f(33985, halfWidth, halfHeight, radius, (joinTop ? 1 : 0) + (joinBottom ? 2 : 0));
      float y0 = joinTop ? top : top - padding;
      float y1 = joinBottom ? bottom : bottom + padding;
      shapeVertex(from, y1, centerX, centerY);
      shapeVertex(to, y1, centerX, centerY);
      shapeVertex(to, y0, centerX, centerY);
      shapeVertex(from, y0, centerX, centerY);
   }

   private static void shapeVertex(float x, float y, float centerX, float centerY) {
      GL11.glTexCoord2f(x - centerX, y - centerY);
      GL11.glVertex2f(x, y);
   }

   private static void quad(float left, float bottom, float right, float top) {
      GL11.glBegin(7);
      GL11.glTexCoord2f(0.0F, 0.0F);
      GL11.glVertex2f(left, bottom);
      GL11.glTexCoord2f(1.0F, 0.0F);
      GL11.glVertex2f(right, bottom);
      GL11.glTexCoord2f(1.0F, 1.0F);
      GL11.glVertex2f(right, top);
      GL11.glTexCoord2f(0.0F, 1.0F);
      GL11.glVertex2f(left, top);
      GL11.glEnd();
   }

   private static float spread(SliderSetting radius, SliderSetting compression) {
      return ((float)radius.getInput() - 1.0F) * (float)compression.getInput();
   }

   private void bindTarget(int target, int width, int height, boolean scissor) {
      OpenGlHelper.glBindFramebuffer(OpenGlHelper.GL_FRAMEBUFFER, target);
      GL11.glViewport(0, 0, width, height);
      if (scissor) {
         GL11.glScissor(this.scissorBox.get(0), this.scissorBox.get(1), this.scissorBox.get(2), this.scissorBox.get(3));
         GL11.glEnable(3089);
      }
   }

   void release() {
      this.scratch.delete();
      this.layer.delete();
   }

   private static int link(String vertexSource, String fragmentSource) {
      int vertex = compile(35633, vertexSource);
      int fragment = 0;
      int program = 0;

      try {
         fragment = compile(35632, fragmentSource);
         program = GL20.glCreateProgram();
         GL20.glAttachShader(program, vertex);
         GL20.glAttachShader(program, fragment);
         GL20.glLinkProgram(program);
         if (GL20.glGetProgrami(program, 35714) == 0) {
            throw new IllegalStateException(GL20.glGetProgramInfoLog(program, 2048));
         } else {
            return program;
         }
      } catch (RuntimeException ex) {
         if (program != 0) {
            GL20.glDeleteProgram(program);
         }

         throw ex;
      } finally {
         GL20.glDeleteShader(vertex);
         if (fragment != 0) {
            GL20.glDeleteShader(fragment);
         }
      }
   }

   private static int compile(int type, String source) {
      int shader = GL20.glCreateShader(type);
      GL20.glShaderSource(shader, source);
      GL20.glCompileShader(shader);
      if (GL20.glGetShaderi(shader, 35713) == 0) {
         String message = GL20.glGetShaderInfoLog(shader, 2048);
         GL20.glDeleteShader(shader);
         throw new IllegalStateException(message);
      } else {
         return shader;
      }
   }

   private static final class Filter {
      final int program = HudEffects.link(
         "#version 120\nvoid main() {\n    gl_TexCoord[0] = gl_MultiTexCoord0;\n    gl_Position = gl_Vertex;\n}\n",
         "#version 120\nuniform sampler2D source, mask;\nuniform vec4 sourceRect;\nuniform vec2 stepSize, sourceInset, sourceLimit, maskScale;\nuniform int taps, effect;\nuniform float weights[16], intensity;\n\nvec4 sampleSource(vec2 uv) {\n    return texture2D(source, clamp(uv, sourceInset, sourceLimit));\n}\n\nvoid main() {\n    vec2 uv = gl_TexCoord[0].xy;\n    vec2 center = mix(sourceRect.xy, sourceRect.zw, uv);\n    vec4 sum = sampleSource(center) * weights[0];\n    for (int i = 1; i < 16; i++) {\n        if (i >= taps) break;\n        vec2 offset = stepSize * float(i);\n        sum += (sampleSource(center - offset) + sampleSource(center + offset)) * weights[i];\n    }\n    if (effect != 0) {\n        float outside = 1.0 - texture2D(mask, uv * maskScale).a;\n        vec3 color = effect == 2 ? sum.rgb / max(sum.a, 0.001) : vec3(0.0);\n        gl_FragColor = vec4(color, outside * (1.0 - exp(-sum.a * intensity)));\n    } else {\n        gl_FragColor = sum;\n    }\n}\n"
      );
      final int source = this.uniform("source");
      final int mask = this.uniform("mask");
      final int rect = this.uniform("sourceRect");
      final int inset = this.uniform("sourceInset");
      final int direction = this.uniform("stepSize");
      final int taps = this.uniform("taps");
      final int weights = this.uniform("weights[0]");
      final int effect = this.uniform("effect");
      final int intensity = this.uniform("intensity");
      final int maskScale = this.uniform("maskScale");
      final int sourceLimit = this.uniform("sourceLimit");

      Filter() {
      }

      int uniform(String name) {
         return GL20.glGetUniformLocation(this.program, name);
      }

      void use(HudEffects.Kernel kernel) {
         GL13.glActiveTexture(33985);
         GL11.glBindTexture(3553, 0);
         GL13.glActiveTexture(33984);
         GL20.glUseProgram(this.program);
         GL20.glUniform1i(this.source, 0);
         GL20.glUniform1i(this.mask, 1);
         GL20.glUniform1i(this.taps, kernel.taps);
         GL20.glUniform1(this.weights, kernel.weights);
         GL20.glUniform1i(this.effect, 0);
      }

      void source(HudEffects.Surface texture, int width, int height) {
         this.source(texture.texture, texture.width, texture.height, 0, 0, width, height, width, height);
      }

      void source(int texture, int width, int height, int left, int bottom, int right, int top, int validWidth, int validHeight) {
         GL11.glBindTexture(3553, texture);
         GL20.glUniform4f(this.rect, (float)left / width, (float)bottom / height, (float)right / width, (float)top / height);
         GL20.glUniform2f(this.inset, 0.5F / width, 0.5F / height);
         GL20.glUniform2f(this.sourceLimit, (validWidth - 0.5F) / width, (validHeight - 0.5F) / height);
      }

      void direction(float x, float y) {
         GL20.glUniform2f(this.direction, x, y);
      }

      void bloom(HudEffects.Surface texture, int width, int height, int mode, float strength) {
         GL13.glActiveTexture(33985);
         GL11.glBindTexture(3553, texture.texture);
         GL13.glActiveTexture(33984);
         GL20.glUniform2f(this.maskScale, (float)width / texture.width, (float)height / texture.height);
         GL20.glUniform1i(this.effect, mode);
         GL20.glUniform1f(this.intensity, strength * (mode == 1 ? 3.4F : 2.4F));
      }
   }

   private static final class GlyphState {
      private int unit;
      private int texture;
      private int source;
      private int destination;
      private int sourceAlpha;
      private int destinationAlpha;
      private boolean alphaTest;
      private boolean blend;
      private boolean textureEnabled;

      GlyphState() {
      }

      void save() {
         this.unit = GL11.glGetInteger(34016);
         GL13.glActiveTexture(33984);
         this.texture = GL11.glGetInteger(32873);
         this.textureEnabled = GL11.glIsEnabled(3553);
         GL13.glActiveTexture(this.unit);
         this.source = GL11.glGetInteger(32969);
         this.destination = GL11.glGetInteger(32968);
         this.sourceAlpha = GL11.glGetInteger(32971);
         this.destinationAlpha = GL11.glGetInteger(32970);
         this.alphaTest = GL11.glIsEnabled(3008);
         this.blend = GL11.glIsEnabled(3042);
      }

      void restore() {
         GlStateManager.bindTexture(this.texture);
         if (this.textureEnabled) {
            GlStateManager.enableTexture2D();
         } else {
            GlStateManager.disableTexture2D();
         }

         if (this.alphaTest) {
            GlStateManager.enableAlpha();
         } else {
            GlStateManager.disableAlpha();
         }

         if (this.blend) {
            GlStateManager.enableBlend();
         } else {
            GlStateManager.disableBlend();
         }

         GlStateManager.tryBlendFuncSeparate(this.source, this.destination, this.sourceAlpha, this.destinationAlpha);
         GlStateManager.setActiveTexture(this.unit);
         GlStateManager.resetColor();
      }
   }

   private static final class Kernel {
      final FloatBuffer weights = BufferUtils.createFloatBuffer(16);
      int radius;
      int taps;
      float step;

      Kernel() {
      }

      void update(int radius, float spread) {
         if (this.radius != radius) {
            this.radius = radius;
            this.taps = Math.min(radius, 16);
            FloatBuffer floatBuffer = (FloatBuffer)((Buffer)this.weights).clear();
            float total = 0.0F;

            for (int i = 0; i < this.taps; i++) {
               float offset = i * (radius - 1.0F) / Math.max(1, this.taps - 1);
               float z = offset / (radius * 0.5F);
               float weight = (float)Math.exp(-0.5 * z * z);
               this.weights.put(i, weight);
               total += i == 0 ? weight : 2.0F * weight;
            }

            for (int i = 0; i < this.taps; i++) {
               this.weights.put(i, this.weights.get(i) / total);
            }

            floatBuffer = (FloatBuffer)((Buffer)this.weights).limit(this.taps);
         }

         this.step = spread / Math.max(1, this.taps - 1);
      }
   }

   private static final class Plate {
      final int program = HudEffects.link(
         "#version 120\nvarying vec4 shape;\nvoid main() {\n    gl_TexCoord[0] = gl_MultiTexCoord0;\n    gl_FrontColor = gl_Color;\n    shape = gl_MultiTexCoord1;\n    gl_Position = ftransform();\n}\n",
         "#version 120\nuniform sampler2D source;\nuniform vec4 crop;\nuniform int useBackdrop;\nvarying vec4 shape;\n\nvoid main() {\n    vec2 local = gl_TexCoord[0].xy;\n    bool joined = local.y < 0.0 ? mod(shape.w, 2.0) > 0.5 : shape.w >= 2.0;\n    vec2 offset = abs(local) - shape.xy + shape.z;\n    float distance = joined ? abs(local.x) - shape.x\n            : length(max(offset, 0.0)) + min(max(offset.x, offset.y), 0.0) - shape.z;\n    float aa = max(0.001, 0.5 * fwidth(distance));\n    float coverage = 1.0 - smoothstep(-aa, aa, distance);\n    if (useBackdrop != 0) {\n        vec3 blurred = texture2D(source, (gl_FragCoord.xy - crop.xy) * crop.zw).rgb;\n        gl_FragColor = vec4(mix(blurred, gl_Color.rgb, gl_Color.a), coverage);\n    } else {\n        gl_FragColor = vec4(gl_Color.rgb, gl_Color.a * coverage);\n    }\n}\n"
      );
      final int source = GL20.glGetUniformLocation(this.program, "source");
      final int crop = GL20.glGetUniformLocation(this.program, "crop");
      final int useBackdrop = GL20.glGetUniformLocation(this.program, "useBackdrop");

      Plate() {
      }

      void solid() {
         GL20.glUseProgram(this.program);
         GL11.glBindTexture(3553, 0);
         GL20.glUniform1i(this.useBackdrop, 0);
      }

      void backdrop(HudEffects.Surface surface, int x, int y, float scaleX, float scaleY) {
         GL20.glUseProgram(this.program);
         GL11.glBindTexture(3553, surface.texture);
         GL20.glUniform1i(this.source, 0);
         GL20.glUniform1i(this.useBackdrop, 1);
         GL20.glUniform4f(this.crop, x, y, scaleX / surface.width, scaleY / surface.height);
      }
   }

   private static final class Surface {
      int width;
      int height;
      int texture;
      int framebuffer;

      Surface() {
      }

      void ensure(int requiredWidth, int requiredHeight) {
         if (this.texture == 0 || this.width < requiredWidth || this.height < requiredHeight) {
            int newWidth = Math.max(this.width, requiredWidth + 31 & -32);
            int newHeight = Math.max(this.height, requiredHeight + 31 & -32);
            this.delete();
            this.width = newWidth;
            this.height = newHeight;
            this.texture = GL11.glGenTextures();
            GL11.glBindTexture(3553, this.texture);
            GL11.glTexParameteri(3553, 10241, 9729);
            GL11.glTexParameteri(3553, 10240, 9729);
            GL11.glTexParameteri(3553, 10242, 33071);
            GL11.glTexParameteri(3553, 10243, 33071);
            GL11.glTexImage2D(3553, 0, 32856, this.width, this.height, 0, 6408, 5121, (ByteBuffer)null);
            this.framebuffer = OpenGlHelper.glGenFramebuffers();
            this.bind(requiredWidth, requiredHeight);
            OpenGlHelper.glFramebufferTexture2D(OpenGlHelper.GL_FRAMEBUFFER, OpenGlHelper.GL_COLOR_ATTACHMENT0, 3553, this.texture, 0);
            if (OpenGlHelper.glCheckFramebufferStatus(OpenGlHelper.GL_FRAMEBUFFER) != OpenGlHelper.GL_FRAMEBUFFER_COMPLETE) {
               throw new IllegalStateException("Incomplete HUD framebuffer");
            }
         }
      }

      void bind(int width, int height) {
         OpenGlHelper.glBindFramebuffer(OpenGlHelper.GL_FRAMEBUFFER, this.framebuffer);
         GL11.glViewport(0, 0, width, height);
      }

      void delete() {
         if (this.texture != 0) {
            GL11.glDeleteTextures(this.texture);
         }

         if (this.framebuffer != 0) {
            OpenGlHelper.glDeleteFramebuffers(this.framebuffer);
         }

         this.texture = this.framebuffer = this.width = this.height = 0;
      }
   }
}
