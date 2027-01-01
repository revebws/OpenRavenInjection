package io.github.raveninjection.client.render;

import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import net.minecraft.client.renderer.texture.TextureUtil;

public final class UiTexture {
   private UiTexture() {
   }

   public static int create() {
      return TextureUtil.glGenTextures();
   }

   public static void upload(int index, BufferedImage bufferedImage) {
      RenderBackend.flushTextureDraws();
      TextureUtil.uploadTextureImageAllocate(index, bufferedImage, true, true);
   }

   public static void uploadAlpha(int index, int index2, int index3, byte[] bytes) {
      if (index2 > 0 && index3 > 0 && (long)index2 * index3 == bytes.length) {
         BufferedImage bufferedImage = new BufferedImage(index2, index3, 2);
         int[] data = ((DataBufferInt)bufferedImage.getRaster().getDataBuffer()).getData();

         for (int i = 0; i < data.length; i++) {
            data[i] = (bytes[i] & 255) << 24 | 16777215;
         }

         upload(index, bufferedImage);
      } else {
         throw new IllegalArgumentException("Invalid font atlas dimensions");
      }
   }

   public static void delete(int index) {
      RenderBackend.flushTextureDraws();
      TextureUtil.deleteTexture(index);
   }
}
