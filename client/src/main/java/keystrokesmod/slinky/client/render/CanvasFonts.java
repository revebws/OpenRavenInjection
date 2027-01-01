package keystrokesmod.slinky.client.render;

import io.github.raveninjection.client.render.UiTexture;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import keystrokesmod.slinky.client.hook.GlStateScope;
import keystrokesmod.slinky.client.hook.RenderHooks;
import keystrokesmod.slinky.client.render.FontGlyphCache.Font;
import keystrokesmod.slinky.client.render.FontGlyphCache.Source;
import keystrokesmod.slinky.client.render.FontGlyphCache.Stash;
import keystrokesmod.slinky.client.render.FontServices.Atlas;
import keystrokesmod.slinky.client.render.FontServices.Iterator;
import keystrokesmod.slinky.client.render.FontServices.TextBackend;
import keystrokesmod.slinky.client.render.FontServices.TextStats;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.resources.IReloadableResourceManager;
import org.lwjgl.LWJGLException;
import org.lwjgl.opengl.Display;
import org.lwjgl.opengl.GL11;

public final class CanvasFonts {
   private static final float[] IDENTITY = new float[]{1.0F, 0.0F, 0.0F, 1.0F, 0.0F, 0.0F};
   private static CanvasFonts.Engine engine;
   private static CanvasFonts.Engine secondary;
   private static boolean listener;
   private static final Map<Integer, Integer> textures = new HashMap<>();
   private static boolean guiFace;
   private static CanvasFonts.Engine guiEngine;
   private static CanvasFonts.Engine guiSecondary;
   private static final Map<Integer, Integer> uploadedVersions = new HashMap<>();

   static int allocateTextureIdentity() {
      return CanvasFonts.Engine.textureSequence++;
   }

   private static CanvasFonts.Engine current() {
      return current(0);
   }

   public static CanvasFonts.GuiFaceScope guiFace() {
      return new CanvasFonts.GuiFaceScope();
   }

   private static CanvasFonts.Engine current(int style) {
      if (guiFace) {
         CanvasFonts.Engine selected = style == 1 ? guiSecondary : guiEngine;
         if (selected == null) {
            selected = BundledGuiFonts.load(style);
            if (style == 1) {
               guiSecondary = selected;
            } else {
               guiEngine = selected;
            }
         }

         return selected;
      } else {
         CanvasFonts.Engine selected = style == 1 ? secondary : engine;
         if (selected != null && selected.resourceSource != null && !selected.resourceSource.isCurrent()) {
            release();
            selected = null;
         }

         if (selected == null) {
            Minecraft game = Minecraft.getMinecraft();
            if (!listener && game.getResourceManager() instanceof IReloadableResourceManager) {
               listener = true;
               ((IReloadableResourceManager)game.getResourceManager()).registerReloadListener(resources -> release());
            }

            try {
               GameFontProvider source = new GameFontProvider(game, style == 1);
               int[] heads = new int[256];
               Arrays.fill(heads, -1);
               Font font = new Font(null, heads, 0.8888889F, -0.11111111F, 1.0F);
               selected = new CanvasFonts.Engine(font, source, 512, 256);
               if (style == 1) {
                  secondary = selected;
               } else {
                  engine = selected;
               }
            } catch (IOException exception) {
               throw new IllegalStateException("Cannot load game font resources", exception);
            }
         }

         return selected;
      }
   }

   public static CanvasFonts.Engine bindEngine(CanvasFonts.Engine next) {
      CanvasFonts.Engine previous = engine;
      engine = Objects.requireNonNull(next);
      secondary = next;
      return previous;
   }

   public static void restoreEngine(CanvasFonts.Engine previous) {
      engine = previous;
      secondary = null;
   }

   public static void bindGuiEngine(CanvasFonts.Engine next) {
      guiSecondary = next;
      guiEngine = next;
   }

   public static float bounds(String text, float x, float y, float size, int alignment, float[] output) {
      return current().bounds(text, x, y, size, alignment, output);
   }

   public static CanvasFonts.Text text(String text, float x, float y, float size, int alignment, float[] transform) {
      return current().text(text, x, y, size, alignment, transform);
   }

   public static CanvasFonts.Text text(String text, float x, float y, float size, int alignment, float[] transform, int style) {
      return current(style).text(text, x, y, size, alignment, transform);
   }

   public static float width(String text, int style, float size) {
      return current(style).bounds(text, 0.0F, 0.0F, size, 9, null);
   }

   public static void render(CanvasFonts.Text text, int color, float alpha) {
      if (GlStateScope.active()) {
         draw(text, color, alpha);
      } else {
         try (GlStateScope attributes = GlStateScope.open()) {
            draw(text, color, alpha);
         }
      }
   }

   private static void draw(CanvasFonts.Text text, int color, float alpha) {
      GlStateManager.enableTexture2D();
      GlStateManager.disableAlpha();
      GL11.glShadeModel(7425);
      GL11.glTexEnvi(8960, 8704, 8448);
      GlStateManager.color((color >>> 16 & 0xFF) / 255.0F, (color >>> 8 & 0xFF) / 255.0F, (color & 0xFF) / 255.0F, (color >>> 24) / 255.0F * alpha);

      for (CanvasFonts.Batch batch : text.batches) {
         Integer texture = textures.get(batch.texture);
         if (texture == null) {
            texture = UiTexture.create();
            textures.put(batch.texture, texture);
         }

         Integer uploaded = uploadedVersions.get(batch.texture);
         if (uploaded == null || uploaded != batch.version[0]) {
            UiTexture.uploadAlpha(texture, batch.width, batch.height, batch.pixels);
            uploadedVersions.put(batch.texture, batch.version[0]);
         }

         GlStateManager.bindTexture(texture);
         GL11.glBegin(4);

         try {
            for (float[] vertex : batch.vertices) {
               GL11.glTexCoord2f(vertex[2], vertex[3]);
               GL11.glVertex2f(vertex[0], vertex[1]);
            }
         } finally {
            GL11.glEnd();
         }
      }

      GlStateManager.disableTexture2D();
   }

   public static void release() {
      if (!textures.isEmpty() && Display.isCreated()) {
         try {
            if (Display.isCurrent()) {
               for (int texture : textures.values()) {
                  UiTexture.delete(texture);
               }
            }
         } catch (LWJGLException exception) {
            throw new IllegalStateException("Cannot release font textures", exception);
         } finally {
            textures.clear();
            uploadedVersions.clear();
            guiSecondary = null;
            guiEngine = null;
            secondary = null;
            engine = null;
         }
      } else {
         textures.clear();
         uploadedVersions.clear();
         guiSecondary = null;
         guiEngine = null;
         secondary = null;
         engine = null;
      }
   }

   private CanvasFonts() {
   }

   public static final class Batch {
      public final int texture;
      public final int width;
      public final int height;
      public final byte[] pixels;
      public final List<float[]> vertices;
      final int[] version;

      Batch(int texture, int width, int height, byte[] pixels, List<float[]> vertices) {
         this(texture, width, height, pixels, new int[1], vertices);
      }

      Batch(int texture, int width, int height, byte[] pixels, int[] version, List<float[]> vertices) {
         this(texture, width, height, pixels, version, vertices, true);
      }

      Batch(int index, int index2, int index3, byte[] bytes, int[] indexs, List<float[]> list, boolean flag) {
         this.texture = index;
         this.width = index2;
         this.height = index3;
         this.pixels = bytes;
         this.version = indexs;
         if (flag) {
            this.vertices = new ArrayList<>(list.size());

            for (float[] values : list) {
               this.vertices.add((float[])values.clone());
            }
         } else {
            this.vertices = new ArrayList<>(list);
         }
      }
   }

   public static final class Engine {
      private final FontGlyphCache face;
      private final FontAtlasService.Canvas atlas;
      private final GameFontProvider resourceSource;
      private final Map<Integer, int[]> dimensions = new HashMap<>();
      private final Map<Integer, byte[]> images = new HashMap<>();
      private final Map<Integer, int[]> versions = new HashMap<>();
      private static int textureSequence = 1;

      public Engine(Font font, Source source, int width, int height) {
         this.resourceSource = source instanceof GameFontProvider ? (GameFontProvider)source : null;
         Stash cache = new Stash(new Atlas(width, height), new byte[width * height], width, width, height, 0, 0, null);
         FontAtlasService.Stash stash = new FontAtlasService.Stash(cache, width, height, Arrays.asList(font), (previous, count) -> new byte[(int)count]);
         FontAtlasService.Driver driver = new FontAtlasService.Driver() {
            @Override
            public void upload(int texture, int x, int y, int w, int h, byte[] pixels) {
               int stride = Engine.this.dimensions.get(texture)[0];
               byte[] target = Engine.this.images.get(texture);

               for (int row = 0; row < h; row++) {
                  System.arraycopy(pixels, (y + row) * stride + x, target, (y + row) * stride + x, w);
               }

               Engine.this.versions.get(texture)[0]++;
            }

            @Override
            public void dimensions(int texture, int[] output) {
               int[] found = Engine.this.dimensions.get(texture);
               if (found == null) {
                  throw new IllegalStateException("Unknown caller atlas");
               }

               output[0] = found[0];
               output[1] = found[1];
            }

            @Override
            public int create(int type, int w, int h, int flags, byte[] pixels) {
               int id = CanvasFonts.Engine.textureSequence++;
               Engine.this.dimensions.put(id, new int[]{w, h});
               Engine.this.images.put(id, pixels == null ? new byte[w * h] : (byte[])pixels.clone());
               Engine.this.versions.put(id, new int[1]);
               return id;
            }
         };
         int texture = driver.create(1, width, height, 0, null);
         this.atlas = new FontAtlasService.Canvas(stash, 0, new int[]{texture, 0, 0, 0}, driver, width, height, 0, 0);
         FontAtlasService.reset(stash, width, height, 0, 0);
         this.face = new FontGlyphCache(cache, font, source);
      }

      public float bounds(String text, float x, float y, float size, int alignment, float[] output) {
         byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
         return FontServices.canvasBounds(
            this.face,
            0,
            x,
            y,
            bytes,
            bytes.length,
            size,
            0.0F,
            0.0F,
            alignment,
            true,
            this.atlas.stash.inverseWidth,
            this.atlas.stash.inverseHeight,
            CanvasFonts.IDENTITY,
            (float)RenderHooks.canvasScale(),
            output
         );
      }

      public CanvasFonts.Text text(String text, float x, float y, float size, int alignment, float[] transform) {
         float scale = FontServices.transformScale(
            transform, RenderConstants.f(2840336), RenderConstants.f(2840340), RenderConstants.f(2840344), (float)RenderHooks.canvasScale()
         );
         final Iterator iterator = new Iterator(
            this.face,
            x * scale,
            y * scale,
            text.getBytes(StandardCharsets.UTF_8),
            size * scale,
            0.0F,
            0.0F,
            alignment,
            2,
            true,
            this.atlas.stash.inverseWidth,
            this.atlas.stash.inverseHeight
         );
         final List<CanvasFonts.Batch> batches = new ArrayList<>();
         float end = FontServices.drawText(
            iterator,
            x,
            scale,
            CanvasFonts.IDENTITY,
            new TextBackend() {
               @Override
               public boolean reserve(int count) {
                  int index2 = count * 4;
                  if (index2 < 0) {
                     throw new NegativeArraySizeException(Integer.toString(index2));
                  } else {
                     return true;
                  }
               }

               @Override
               public boolean allocateTextAtlas() {
                  boolean result = FontAtlasService.allocate(Engine.this.atlas);
                  if (result) {
                     iterator.inverseWidth = Engine.this.atlas.stash.inverseWidth;
                     iterator.inverseHeight = Engine.this.atlas.stash.inverseHeight;
                  }

                  return result;
               }

               @Override
               public void draw(List<float[]> vertices) {
                  if (!vertices.isEmpty()) {
                     this.uploadDirtyTexture();
                     int texture = Engine.this.atlas.textures[Engine.this.atlas.index];
                     batches.add(
                        new CanvasFonts.Batch(
                           texture,
                           Engine.this.atlas.stash.width,
                           Engine.this.atlas.stash.height,
                           Engine.this.images.get(texture),
                           Engine.this.versions.get(texture),
                           vertices,
                           false
                        )
                     );
                  }
               }

               @Override
               public void uploadDirtyTexture() {
                  Stash cache = Engine.this.atlas.stash.cache;
                  if (Engine.this.atlas.stash.dirty()) {
                     Engine.this.atlas
                        .driver
                        .upload(
                           Engine.this.atlas.textures[Engine.this.atlas.index],
                           cache.dirtyX,
                           cache.dirtyY,
                           cache.dirtyRight - cache.dirtyX,
                           cache.dirtyBottom - cache.dirtyY,
                           cache.pixels
                        );
                  }

                  Engine.this.atlas.stash.clean();
               }
            },
            new TextStats()
         );
         return new CanvasFonts.Text(text, batches, end);
      }
   }

   public static final class GuiFaceScope implements AutoCloseable {
      private final boolean previous = CanvasFonts.guiFace;

      GuiFaceScope() {
         CanvasFonts.guiFace = true;
      }

      @Override
      public void close() {
         CanvasFonts.guiFace = this.previous;
      }
   }

   public static final class Text {
      public final String text;
      public final List<CanvasFonts.Batch> batches;
      public final float end;

      Text(String text, List<CanvasFonts.Batch> batches, float end) {
         this.text = text;
         this.batches = batches;
         this.end = end;
      }
   }
}
