package keystrokesmod.slinky.client.render;

import io.github.raveninjection.client.render.RenderBackend;
import io.github.raveninjection.client.render.UiTexture;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import keystrokesmod.slinky.client.render.CanvasPath.Path;
import keystrokesmod.slinky.client.render.GuiCanvasState.Backend;
import keystrokesmod.slinky.client.render.GuiCanvasState.Paint;
import net.minecraft.client.renderer.GlStateManager;
import org.lwjgl.opengl.GL11;

public final class GlCanvasBackend implements Backend {
   private static int coverageTexture;
   private static final GlCanvasBackend.Driver OPENGL = new GlCanvasBackend.Driver() {
      @Override
      public void blend(int[] composite) {
         GlStateManager.tryBlendFuncSeparate(composite[0], composite[1], composite[2], composite[3]);
      }

      @Override
      public void draw(int mode, List<float[]> vertices) {
         GlStateManager.disableTexture2D();
         GlStateManager.disableAlpha();
         GlStateManager.shadeModel(7425);
         GL11.glBegin(mode);

         try {
            for (float[] vertex : vertices) {
               GlStateManager.color(vertex[2], vertex[3], vertex[4], vertex[5]);
               GL11.glVertex2f(vertex[0], vertex[1]);
            }
         } finally {
            GL11.glEnd();
         }
      }
   };
   private final GlCanvasBackend.Driver driver;

   public GlCanvasBackend() {
      this(OPENGL);
   }

   public GlCanvasBackend(GlCanvasBackend.Driver driver) {
      this.driver = Objects.requireNonNull(driver);
   }

   @Override
   public void fill(Paint paint, int[] composite, float[] scissor, float[] extent, float fringe, List<Path> paths, float[] bounds) {
      this.driver.blend(composite);

      for (Path path : paths) {
         this.draw(6, path.fill, paint, 1.0F, false);
         if (!path.stroke.isEmpty()) {
            this.draw(5, path.stroke, paint, 1.0F, true);
         }
      }
   }

   @Override
   public void stroke(Paint paint, int[] composite, float[] scissor, float[] extent, float fringe, float width, List<Path> paths) {
      this.driver.blend(composite);
      float multiplier = fringe == 0.0F ? 1.0F : (width * 0.5F + fringe * 0.5F) / fringe;

      for (Path path : paths) {
         this.draw(5, path.stroke, paint, multiplier, true);
      }
   }

   private void draw(int mode, List<float[]> vertices, Paint paint, float multiplier, boolean fringe) {
      if (!vertices.isEmpty()) {
         if (this.driver == OPENGL && fringe && RenderBackend.usesCompatibilityRenderer()) {
            drawCoverage(mode, vertices, paint, multiplier);
         } else if (this.driver == OPENGL && CanvasShader.available()) {
            GlStateManager.disableTexture2D();
            GlStateManager.disableAlpha();
            CanvasShader.draw(mode, vertices, paint, multiplier, fringe);
         } else {
            List<float[]> emitted = fringe ? coverageTriangles(mode, vertices, multiplier) : vertices;
            List<float[]> rgba = new ArrayList<>();

            for (float[] vertex : emitted) {
               float coverage = fringe ? vertex[4] : 1.0F;
               float[] color = paint(paint, vertex[0], vertex[1]);
               rgba.add(new float[]{vertex[0], vertex[1], color[0], color[1], color[2], color[3] * coverage});
            }

            this.driver.draw(fringe ? 4 : mode, rgba);
         }
      }
   }

   private static void drawCoverage(int index, List<float[]> list, Paint paint, float value) {
      List<float[]> list2 = coveragePatches(index, list, value);
      if (!list2.isEmpty()) {
         if (coverageTexture == 0) {
            coverageTexture = UiTexture.create();
            UiTexture.uploadAlpha(coverageTexture, 2, 1, new byte[]{0, -1});
         }

         GlStateManager.enableTexture2D();
         GlStateManager.bindTexture(coverageTexture);
         GlStateManager.disableAlpha();
         GlStateManager.shadeModel(7425);
         GL11.glTexEnvi(8960, 8704, 8448);
         GL11.glBegin(4);

         try {
            for (float[] values : list2) {
               float[] values2 = paint(paint, values[0], values[1]);
               GlStateManager.color(values2[0], values2[1], values2[2], values2[3] * values[3]);
               GL11.glTexCoord2f(0.25F + 0.5F * values[2], 0.5F);
               GL11.glVertex2f(values[0], values[1]);
            }
         } finally {
            GL11.glEnd();
            GlStateManager.disableTexture2D();
         }
      }
   }

   public static void releaseResources() {
      if (coverageTexture != 0) {
         int index = coverageTexture;
         coverageTexture = 0;
         UiTexture.delete(index);
      }
   }

   public static List<float[]> coveragePatches(int index, List<float[]> list, float value) {
      ArrayList arrayList = new ArrayList();
      float[] values = value > 1.0F ? new float[]{0.0F, 0.5F / value, 1.0F - 0.5F / value, 1.0F} : new float[]{0.0F, 0.5F, 1.0F};

      for (int i = 2; i < list.size(); i++) {
         float[] values2 = index == 6 ? (float[])list.get(0) : (float[])list.get(i - 2);
         float[] values3 = (float[])list.get(i - 1);
         float[] values4 = (float[])list.get(i);
         if (index != 5 && index != 6) {
            throw new IllegalArgumentException("Unsupported canvas fringe primitive");
         }

         if (index == 5 && (i & 1) != 0) {
            float[] values5 = values2;
            values2 = values3;
            values3 = values5;
         }

         for (int j = 1; j < values.length; j++) {
            List<float[]> list2 = clip(Arrays.asList(values2, values3, values4), values[j - 1], true);
            list2 = clip(list2, values[j], false);
            coveragePatch(arrayList, clip(list2, 1.0F, false, 3), value);
            boolean flag = false;

            for (float[] values6 : list2) {
               flag |= values6[3] > 1.0F;
            }

            if (flag) {
               coveragePatch(arrayList, clip(list2, 1.0F, true, 3), value);
            }
         }
      }

      return arrayList;
   }

   private static void coveragePatch(List<float[]> list, List<float[]> list2, float value) {
      for (int i = 2; i < list2.size(); i++) {
         float[] values = (float[])list2.get(0);
         float[] values2 = (float[])list2.get(i - 1);
         float[] values3 = (float[])list2.get(i);
         if ((values2[0] - values[0]) * (values3[1] - values[1]) != (values2[1] - values[1]) * (values3[0] - values[0])) {
            for (float[] values4 : new float[][]{values, values2, values3}) {
               list.add(new float[]{values4[0], values4[1], coverage(values4[2], 1.0F, value), Math.min(1.0F, values4[3])});
            }
         }
      }
   }

   public static List<float[]> coverageTriangles(int mode, List<float[]> vertices, float multiplier) {
      List<float[]> result = new ArrayList<>();
      float[] bands = multiplier > 1.0F ? new float[]{0.0F, 0.5F / multiplier, 1.0F - 0.5F / multiplier, 1.0F} : new float[]{0.0F, 0.5F, 1.0F};

      for (int index = 2; index < vertices.size(); index++) {
         float[] b = vertices.get(index - 1);
         float[] c = vertices.get(index);
         float[] a;
         if (mode == 6) {
            a = vertices.get(0);
         } else {
            if (mode != 5) {
               throw new IllegalArgumentException("Unsupported canvas fringe primitive");
            }

            a = vertices.get(index - 2);
            if ((index & 1) != 0) {
               float[] swap = a;
               a = b;
               b = swap;
            }
         }

         float low = Math.min(a[2], Math.min(b[2], c[2]));
         float high = Math.max(a[2], Math.max(b[2], c[2]));
         if (low == high) {
            triangle(result, a, b, c, multiplier, 0);
         } else {
            for (int band = 1; band < bands.length; band++) {
               List<float[]> polygon = clip(Arrays.asList(a, b, c), bands[band - 1], true);
               polygon = clip(polygon, bands[band], false);

               for (int point = 2; point < polygon.size(); point++) {
                  triangle(result, polygon.get(0), polygon.get(point - 1), polygon.get(point), multiplier, 0);
               }
            }
         }
      }

      return result;
   }

   private static List<float[]> clip(List<float[]> input, float boundary, boolean above) {
      return clip(input, boundary, above, 2);
   }

   private static List<float[]> clip(List<float[]> list, float value, boolean flag, int index) {
      ArrayList arrayList = new ArrayList();
      if (list.isEmpty()) {
         return arrayList;
      }

      float[] values = (float[])list.get(list.size() - 1);
      boolean flag2 = flag ? values[index] >= value : values[index] <= value;

      for (float[] values2 : list) {
         boolean flag3 = flag ? values2[index] >= value : values2[index] <= value;
         if (flag2 != flag3) {
            float value2 = (value - values[index]) / (values2[index] - values[index]);
            float[] values3 = interpolate(values, values2, value2);
            values3[index] = value;
            arrayList.add(values3);
         }

         if (flag3) {
            arrayList.add(values2);
         }

         values = values2;
         flag2 = flag3;
      }

      return arrayList;
   }

   private static float[] interpolate(float[] a, float[] b, float fraction) {
      float[] result = new float[4];

      for (int index = 0; index < 4; index++) {
         result[index] = a[index] + (b[index] - a[index]) * fraction;
      }

      return result;
   }

   public static float coverage(float u, float v, float multiplier) {
      return Math.min(1.0F, Math.max(0.0F, (1.0F - Math.abs(u * 2.0F - 1.0F)) * multiplier)) * Math.min(1.0F, v);
   }

   private static void triangle(List<float[]> output, float[] a, float[] b, float[] c, float multiplier, int depth) {
      float area = (b[0] - a[0]) * (c[1] - a[1]) - (b[1] - a[1]) * (c[0] - a[0]);
      if (area != 0.0F) {
         float ac = coverage(a[2], a[3], multiplier);
         float bc = coverage(b[2], b[3], multiplier);
         float cc = coverage(c[2], c[3], multiplier);
         float[] ab = interpolate(a, b, 0.5F);
         float[] ca = interpolate(c, a, 0.5F);
         float[] cb = interpolate(c, b, 0.5F);
         float error = Math.max(
            Math.abs(coverage(ab[2], ab[3], multiplier) - (ac + bc) * 0.5F),
            Math.max(Math.abs(coverage(ca[2], ca[3], multiplier) - (cc + ac) * 0.5F), Math.abs(coverage(cb[2], cb[3], multiplier) - (cc + bc) * 0.5F))
         );
         if (error > 9.765625E-4F && depth < 6) {
            triangle(output, a, ab, ca, multiplier, depth + 1);
            triangle(output, ab, b, cb, multiplier, depth + 1);
            triangle(output, ca, cb, c, multiplier, depth + 1);
            triangle(output, ab, cb, ca, multiplier, depth + 1);
         } else {
            output.add(new float[]{a[0], a[1], a[2], a[3], ac});
            output.add(new float[]{b[0], b[1], b[2], b[3], bc});
            output.add(new float[]{c[0], c[1], c[2], c[3], cc});
         }
      }
   }

   public static float[] paint(Paint paint, float x, float y) {
      float[] m = paint.transform;
      float determinant = m[0] * m[3] - m[1] * m[2];
      float amount = 0.0F;
      if (determinant != 0.0F && paint.feather != 0.0F) {
         float px = ((x - m[4]) * m[3] - (y - m[5]) * m[2]) / determinant;
         float py = ((y - m[5]) * m[0] - (x - m[4]) * m[1]) / determinant;
         float dx = Math.abs(px) - paint.extent[0] + paint.radius;
         float dy = Math.abs(py) - paint.extent[1] + paint.radius;
         float distance = Math.min(Math.max(dx, dy), 0.0F)
            + (float)StrictMath.sqrt(Math.max(dx, 0.0F) * Math.max(dx, 0.0F) + Math.max(dy, 0.0F) * Math.max(dy, 0.0F))
            - paint.radius;
         amount = Math.max(0.0F, Math.min(1.0F, (distance + paint.feather * 0.5F) / paint.feather));
      }

      float[] result = new float[4];

      for (int i = 0; i < 4; i++) {
         result[i] = paint.inner[i] + (paint.outer[i] - paint.inner[i]) * amount;
      }

      return result;
   }

   public interface Driver {
      void blend(int[] indexs);

      void draw(int index, List<float[]> list);
   }
}
