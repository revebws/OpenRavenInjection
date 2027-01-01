package keystrokesmod.utility;

import java.nio.Buffer;
import java.nio.FloatBuffer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.RenderManager;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

public final class CameraFrustum {
   private static final FloatBuffer PROJECTION = BufferUtils.createFloatBuffer(16);
   private static final FloatBuffer MODELVIEW = BufferUtils.createFloatBuffer(16);
   private static final float[] projection = new float[16];
   private static final float[] modelview = new float[16];
   private static final CameraFrustum current = new CameraFrustum();
   private static boolean capturedProjection;
   private static boolean capturedModelview;
   private final float[][] planes = new float[6][4];
   private final float[] clip = new float[16];
   private double cameraX;
   private double cameraY;
   private double cameraZ;
   private boolean ready;

   public static void captureFromGl() {
      RenderManager renderManager = Minecraft.getMinecraft().getRenderManager();
      if (renderManager != null) {
         boolean flag = capturedProjection && capturedModelview;
         capturedModelview = false;
         capturedProjection = false;
         if (!flag) {
            FloatBuffer floatBuffer = (FloatBuffer)((Buffer)PROJECTION).clear();
            floatBuffer = (FloatBuffer)((Buffer)MODELVIEW).clear();
            GL11.glGetFloat(2983, PROJECTION);
            GL11.glGetFloat(2982, MODELVIEW);
            PROJECTION.get(projection);
            MODELVIEW.get(modelview);
         }

         current.update(projection, modelview, renderManager.viewerPosX, renderManager.viewerPosY, renderManager.viewerPosZ);
      }
   }

   public static void captureMatrix(int index, FloatBuffer floatBuffer) {
      if (floatBuffer != null && floatBuffer.limit() >= 16) {
         if (index == 2983) {
            for (int i = 0; i < 16; i++) {
               projection[i] = floatBuffer.get(i);
            }

            capturedProjection = true;
         } else if (index == 2982) {
            for (int j = 0; j < 16; j++) {
               modelview[j] = floatBuffer.get(j);
            }

            capturedModelview = true;
         }
      }
   }

   public static boolean isVisible(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
      return current.contains(minX, minY, minZ, maxX, maxY, maxZ);
   }

   public void update(float[] projection, float[] modelview, double cameraX, double cameraY, double cameraZ) {
      float[] clip = this.clip;

      for (int row = 0; row < 4; row++) {
         for (int column = 0; column < 4; column++) {
            float sum = 0.0F;

            for (int k = 0; k < 4; k++) {
               sum += modelview[row * 4 + k] * projection[k * 4 + column];
            }

            clip[row * 4 + column] = sum;
         }
      }

      for (int axis = 0; axis < 3; axis++) {
         plane(this.planes[axis * 2], clip, axis, -1);
         plane(this.planes[axis * 2 + 1], clip, axis, 1);
      }

      boolean valid = true;

      for (float[] plane : this.planes) {
         float length = (float)Math.sqrt(plane[0] * plane[0] + plane[1] * plane[1] + plane[2] * plane[2]);
         if (!(length > 0.0F) || Float.isInfinite(length)) {
            valid = false;
            break;
         }

         for (int i = 0; i < 4; i++) {
            plane[i] /= length;
         }
      }

      this.cameraX = cameraX;
      this.cameraY = cameraY;
      this.cameraZ = cameraZ;
      this.ready = valid;
   }

   public boolean contains(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
      if (!this.ready) {
         return true;
      }

      double x0 = minX - this.cameraX;
      double y0 = minY - this.cameraY;
      double z0 = minZ - this.cameraZ;
      double x1 = maxX - this.cameraX;
      double y1 = maxY - this.cameraY;
      double z1 = maxZ - this.cameraZ;

      for (float[] plane : this.planes) {
         double x = plane[0] >= 0.0F ? x1 : x0;
         double y = plane[1] >= 0.0F ? y1 : y0;
         double z = plane[2] >= 0.0F ? z1 : z0;
         if (plane[0] * x + plane[1] * y + plane[2] * z + plane[3] < 0.0) {
            return false;
         }
      }

      return true;
   }

   private static void plane(float[] out, float[] clip, int axis, int sign) {
      for (int i = 0; i < 4; i++) {
         out[i] = clip[i * 4 + 3] + sign * clip[i * 4 + axis];
      }
   }
}
