package io.github.raveninjection.client.stream;

import io.github.raveninjection.client.stream.mixin.StreamRendererAccess;
import net.minecraft.client.renderer.EntityRenderer;
import net.minecraft.client.renderer.texture.DynamicTexture;

final class CleanLightmap implements AutoCloseable {
   private DynamicTexture source;
   private DynamicTexture image;
   private RenderTextureScope scope;
   private RenderContext context;

   void begin(EntityRenderer renderer) throws IllegalAccessException {
      StreamRendererAccess access = (StreamRendererAccess)renderer;
      DynamicTexture texture = access.ravenstream$getLightmap();
      if (this.image == null) {
         this.context = new RenderContext();
         this.image = new DynamicTexture(16, 16);
      }

      this.context.requireCurrent();
      if (this.source != texture) {
         int[] pixels = texture.getTextureData();
         if (pixels.length != this.image.getTextureData().length) {
            throw new IllegalStateException("The private lightmap requires a matching clean texture layout");
         }

         texture.getGlTextureId();
         this.image.getGlTextureId();
         this.scope = new RenderTextureScope(texture, this.image, DynamicTexture.class, pixels);
         this.source = texture;
      }

      this.scope.enter();
      access.ravenstream$setLightmapDirty(true);
   }

   void restore() throws IllegalAccessException {
      if (this.scope != null) {
         this.scope.restore();
      }
   }

   @Override
   public void close() {
      try {
         this.restore();
      } catch (IllegalAccessException failure) {
         throw new IllegalStateException(failure);
      } finally {
         try {
            if (this.image != null && this.context.current()) {
               this.image.deleteGlTexture();
            }
         } finally {
            this.image = null;
            this.source = null;
            this.scope = null;
            this.context = null;
         }
      }
   }
}
