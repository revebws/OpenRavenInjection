package keystrokesmod.module.impl.render;

import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.RenderPlayerEvent.Post;
import io.github.raveninjection.client.event.game.RenderPlayerEvent.Pre;
import io.github.raveninjection.client.runtime.AetherisEntityCapture;
import java.util.HashSet;
import keystrokesmod.module.Module;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.impl.world.AntiBot;
import keystrokesmod.module.setting.impl.ButtonSetting;
import net.minecraft.entity.Entity;
import org.lwjgl.opengl.GL11;

public class Chams extends Module {
   private ButtonSetting ignoreBots;
   private ButtonSetting renderSelf;
   private ButtonSetting hidePlayers;
   private HashSet<Entity> bots = new HashSet<>();
   private Entity active;

   public Chams() {
      super("Chams", category.render, 0);
      this.liteModule = true;
      this.registerSetting(this.ignoreBots = new ButtonSetting("Ignore bots", false));
      this.registerSetting(this.hidePlayers = new ButtonSetting("Hide players", false));
      this.registerSetting(this.renderSelf = new ButtonSetting("Render self", false));
   }

   @SubscribeEvent
   public void onPreRender(Pre e) {
      Entity entity = e.entity;
      if (entity != mc.thePlayer || this.renderSelf.isToggled() && mc.currentScreen == null) {
         if (!this.hidePlayers.isToggled() || entity == mc.thePlayer && this.renderSelf.isToggled()) {
            if (this.ignoreBots.isToggled()) {
               if (AntiBot.isBot(entity)) {
                  return;
               }

               this.bots.add(entity);
            }

            if (this.active != null) {
               this.restore();
            }

            AetherisEntityCapture.abort("Raven Chams");
            GL11.glEnable(32823);
            GL11.glPolygonOffset(1.0F, -4000000.0F);
            this.active = entity;
         } else {
            e.setCanceled(true);
         }
      }
   }

   @SubscribeEvent
   public void onPostRender(Post e) {
      Entity entity = e.entity;
      if (entity != mc.thePlayer || this.renderSelf.isToggled() && mc.currentScreen == null) {
         if (!this.hidePlayers.isToggled() || entity == mc.thePlayer && this.renderSelf.isToggled()) {
            if (this.ignoreBots.isToggled()) {
               if (!this.bots.contains(entity)) {
                  return;
               }

               this.bots.remove(entity);
            }

            if (this.active == entity) {
               this.restore();
            }
         }
      }
   }

   private void restore() {
      GL11.glDisable(32823);
      GL11.glPolygonOffset(1.0F, 4000000.0F);
      this.active = null;
   }

   @Override
   public void onDisable() {
      if (this.active != null) {
         this.restore();
      }

      this.bots.clear();
   }
}
