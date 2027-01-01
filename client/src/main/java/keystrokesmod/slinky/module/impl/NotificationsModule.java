package keystrokesmod.slinky.module.impl;

import java.util.Locale;
import keystrokesmod.slinky.client.ClientContext;
import keystrokesmod.slinky.client.SemanticEvent;
import keystrokesmod.slinky.client.render.CanvasFonts;
import keystrokesmod.slinky.client.render.DrawPlan;
import keystrokesmod.slinky.client.render.NotificationQueue;
import keystrokesmod.slinky.client.render.RenderAccess;
import keystrokesmod.slinky.client.render.RenderConstants;
import keystrokesmod.slinky.client.render.RenderEventPayload;
import keystrokesmod.slinky.client.render.RenderModuleAccess;
import keystrokesmod.slinky.client.render.CanvasFonts.GuiFaceScope;
import keystrokesmod.slinky.client.render.NotificationQueue.Message;
import keystrokesmod.slinky.module.EvidenceModule;
import keystrokesmod.slinky.module.Module;
import keystrokesmod.slinky.module.ModuleCategory;
import keystrokesmod.slinky.module.ModuleManager;
import keystrokesmod.slinky.setting.ColorSetting;
import keystrokesmod.slinky.setting.ColorSetting.Value;

public final class NotificationsModule extends EvidenceModule {
   private final ModuleManager manager;
   private final NotificationQueue queue = new NotificationQueue();
   private boolean handshake;

   public NotificationsModule(ModuleManager manager) {
      super("notifications", "Notifications", ModuleCategory.RENDER);
      this.manager = manager;
   }

   @Override
   public int descriptorFlags() {
      return super.descriptorFlags() & -3;
   }

   @Override
   public boolean listens(int t) {
      return t == 5 || t == 9 || t == 10 || t == 11 || t == 12 || t == 19;
   }

   public NotificationQueue queue() {
      return this.queue;
   }

   public boolean clearHandshake() {
      boolean old = this.handshake;
      this.handshake = false;
      return old;
   }

   private boolean category(Module module) {
      switch (RenderModuleAccess.category(module)) {
         case 0:
            return this.flag("show_combat");
         case 1:
            return this.flag("show_move");
         case 2:
            return this.flag("show_visual");
         case 3:
            return this.flag("show_block");
         case 4:
            return this.flag("show_utility");
         default:
            return true;
      }
   }

   public void stateChanged(Module module, boolean enabled) {
      if (module == this) {
         if (!enabled) {
            this.queue.clearMessages();
         } else if (!this.handshake) {
            this.handshake = true;
            Module gui = this.manager.find("gui");
            String binding = gui == null ? "" : RenderModuleAccess.keyName(gui.getBinding());
            this.queue.append(1, String.format(Locale.ROOT, RenderConstants.text(1384194), binding));
         }
      } else if ((RenderModuleAccess.observedFlags(module) & 16) == 0
         && ((RenderModuleAccess.observedFlags(module) & 2) == 0 || !this.flag("hide_bind_only"))
         && (!module.isHoldBinding() || !this.flag("hide_hold_notifs"))
         && this.category(module)) {
         this.queue.state(module.getName(), enabled);
      }
   }

   public int advance(ClientContext c, float elapsed, int flags) {
      Module gui = this.manager.find("gui");
      return this.queue.advance(elapsed, flags, this.flag("hide_ingame") && (gui == null || !gui.isEnabled()));
   }

   public void configAction(int kind, String label) {
      if (kind != 2) {
         String action = RenderConstants.pointerText(1384336 + 8 * kind);
         this.queue.append(0, action + " " + (label == null ? RenderConstants.text(1384368) : label));
      }
   }

   public void message(int code, String message) {
      this.queue.append(2, message == null ? RenderConstants.text(1384424).replace("%d", Integer.toString(code)) : message);
   }

   public void friendChanged(boolean added) {
      this.queue.append(1, added ? "Friend added" : "Friend removed");
   }

   @Override
   public void onEvent(ClientContext c, SemanticEvent e) {
      RenderEventPayload payload = RenderEventPayload.get(e);
      if (e.type == 11 && payload != null) {
         this.configAction(payload.action, payload.profileName);
      } else if (e.type == 12 && payload != null) {
         this.message(payload.errorCode, payload.message);
      } else if (e.type == 19 && payload != null) {
         this.friendChanged(payload.friendAdded);
      } else if (e.type == 5 && e.module != null) {
         this.stateChanged(e.module, e.enabled);
      } else if (e.type == 9 && payload != null) {
         payload.redrawFlags = this.advance(c, (float)e.elapsedSeconds, payload.redrawFlags);
      } else if (e.type == 10) {
         Module gui = this.manager.find("gui");
         if (!this.flag("hide_ingame") || gui != null && gui.isEnabled()) {
            RenderAccess.submit(e, this.plan(c));
         }
      }
   }

   public DrawPlan plan(ClientContext c) {
      try (GuiFaceScope fonts = CanvasFonts.guiFace()) {
         return this.buildPlan();
      }
   }

   private DrawPlan buildPlan() {
      DrawPlan p = new DrawPlan().canvas();
      float y = RenderConstants.f(1384036);
      float initial = y;
      float one = RenderConstants.f(1384048);
      float white = RenderConstants.f(1384076);
      float dark = RenderConstants.f(1384100);
      float padding = RenderConstants.f(1384108);
      float shrink = RenderConstants.f(1384112);
      float font = RenderConstants.f(1384032);

      for (Message m : this.queue.messages()) {
         float amount = NotificationQueue.opacity(m.age);
         float x = (one - amount) * RenderConstants.f(1384072) + initial;
         Value color;
         if (m.kind == 0) {
            color = new Value(RenderConstants.f(1384084), RenderConstants.f(1384088), RenderConstants.f(1384092));
         } else if (m.kind == 1) {
            Module gui = this.manager.find("gui");
            color = gui == null ? new Value(white, white, white) : ((ColorSetting)gui.findSetting("accent_color")).get();
         } else if (m.kind == 2) {
            color = new Value(white, RenderConstants.f(1384080), RenderConstants.f(1384080));
         } else {
            color = new Value(white, white, white);
         }

         float width = CanvasFonts.width(m.text, 0, font) + RenderConstants.f(1384096);
         p.color(dark, dark, dark, amount).rect(x, y, width, 42.0F, RenderConstants.f(1384104));
         float sx = x + padding;
         float sy = y + padding;
         float sw = RenderConstants.f(1384116);
         float sh = 42.0F + shrink;
         p.color(color, RenderConstants.f(1384120) * amount).rect(sx, sy, sw, sh, RenderConstants.f(1384124));
         String prefix = RenderConstants.text(1384328);
         float prefixWidth = CanvasFonts.width(prefix, 0, font);
         p.canvasText(prefix, (float)(sw * 0.5 + sx), sy + sh * 0.5F, argb(color, amount), font, 18);
         p.canvasText(m.text, sx + sw + padding, y + 21.0F, argb(new Value(white, white, white), amount), font, 17);
         y += amount * RenderConstants.f(1384128);
      }

      return p;
   }

   private static int argb(Value c, float alpha) {
      return (int)(alpha * 255.0F) << 24 | c.argb() & 16777215;
   }

   @Override
   protected void onDisable(ClientContext c) {
      this.queue.clearAll();
      this.handshake = false;
   }

   @Override
   public void onWorldUnload(ClientContext c) {
      this.queue.clearAll();
   }
}
