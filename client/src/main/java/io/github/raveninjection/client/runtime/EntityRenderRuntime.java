package io.github.raveninjection.client.runtime;

import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;

public final class EntityRenderRuntime {
   private static volatile EntityRenderRuntime.Observer observer;

   private EntityRenderRuntime() {
   }

   public static void observe(EntityRenderRuntime.Observer value) {
      observer = value;
   }

   public static boolean renderStatic(RenderManager renderer, Entity entity, float partial, boolean outlines) {
      EntityRenderRuntime.Observer value = observer;
      if (value == null) {
         return renderer.renderEntityStatic(entity, partial, outlines);
      }

      value.beginPrivate();

      try {
         return renderer.renderEntityStatic(entity, partial, outlines);
      } finally {
         value.endPrivate();
      }
   }

   public static boolean renderWithPosition(RenderManager renderer, Entity entity, double x, double y, double z, float yaw, float partial) {
      EntityRenderRuntime.Observer value = observer;
      if (value == null) {
         return renderer.renderEntityWithPosYaw(entity, x, y, z, yaw, partial);
      }

      value.beginPrivate();

      try {
         return renderer.renderEntityWithPosYaw(entity, x, y, z, yaw, partial);
      } finally {
         value.endPrivate();
      }
   }

   public static void preview(int x, int y, int scale, float mouseX, float mouseY, EntityLivingBase entity) {
      EntityRenderRuntime.Observer value = observer;
      if (value == null) {
         GuiInventory.drawEntityOnScreen(x, y, scale, mouseX, mouseY, entity);
      } else {
         value.beginPrivate();

         try {
            GuiInventory.drawEntityOnScreen(x, y, scale, mouseX, mouseY, entity);
         } finally {
            value.endPrivate();
         }
      }
   }

   public interface Observer {
      void beginPrivate();

      void endPrivate();
   }
}
