package io.github.raveninjection.client.alt;

import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.GuiOpenEvent;
import io.github.raveninjection.client.event.game.GuiScreenEvent.DrawScreenEvent.Post;
import io.github.raveninjection.client.event.game.GuiScreenEvent.MouseInputEvent.Pre;
import io.github.raveninjection.client.event.game.TickEvent.ClientTickEvent;
import io.github.raveninjection.client.event.game.TickEvent.Phase;
import io.github.raveninjection.client.event.game.WorldEvent.Load;
import io.github.raveninjection.client.gui.AltManagerScreen;
import io.github.raveninjection.client.gui.GuiTheme;
import io.github.raveninjection.client.render.GuiBatch;
import io.github.raveninjection.client.runtime.GuiKeyBinding;
import java.lang.reflect.Field;
import java.util.Locale;
import keystrokesmod.module.impl.client.Gui;
import keystrokesmod.utility.Theme;
import keystrokesmod.utility.font.FontManager;
import keystrokesmod.utility.font.RavenFontRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiDisconnected;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.gui.GuiMultiplayer;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiSelectWorld;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.IChatComponent;
import net.minecraft.util.Session;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

public final class AltMenuButton {
   private static final float X = 6.0F;
   private static final float Y = 6.0F;
   private static final float H = 20.0F;
   private final Minecraft mc = Minecraft.getMinecraft();
   private final GuiBatch shapes = new GuiBatch();
   private float width;
   private float hover;
   private long lastFrame;

   public static boolean title(GuiScreen gui) {
      return gui != null && Minecraft.getMinecraft().theWorld == null && !(gui instanceof AltManagerScreen)
         ? gui instanceof GuiMainMenu || gui.getClass().getName().startsWith("com.moonsworth.")
         : false;
   }

   public static boolean buttonScreen(GuiScreen gui) {
      return gui != null && Minecraft.getMinecraft().theWorld == null && !(gui instanceof AltManagerScreen)
         ? title(gui) || gui instanceof GuiMultiplayer || gui instanceof GuiSelectWorld
         : false;
   }

   private String label() {
      Session session = SessionManager.get();
      return session == null ? "Alts" : session.getUsername();
   }

   private boolean inside(float x, float y) {
      return x >= 6.0F && x < 6.0F + this.width && y >= 6.0F && y < 26.0F;
   }

   @SubscribeEvent
   public void onTick(ClientTickEvent event) {
      if (event.phase == Phase.START) {
         SessionManager.captureLaunchSession();
      }
   }

   @SubscribeEvent
   public void onGuiOpen(GuiOpenEvent event) {
      if (event.gui instanceof GuiDisconnected) {
         IChatComponent message = extractDisconnectComponent((GuiDisconnected)event.gui);
         if (message != null) {
            Long unban = BanHelper.parseDisconnectMessage(message.getFormattedText());
            if (unban == null) {
               unban = BanHelper.parseDisconnectMessage(message.getUnformattedText());
            }

            if (unban != null) {
               Session session = SessionManager.get();
               if (session != null && session.getUsername() != null) {
                  AltAccounts.updateBanForUsername(session.getUsername(), unban);
               }
            }
         }
      }
   }

   @SubscribeEvent
   public void onWorldLoad(Load event) {
      ServerData serverData = this.mc.getCurrentServerData();
      if (serverData != null && serverData.serverIP != null) {
         String ip = serverData.serverIP.toLowerCase(Locale.ROOT);
         if (ip.contains("hypixel.net") || ip.contains("hypixel.io")) {
            Session session = SessionManager.get();
            if (session != null && session.getUsername() != null) {
               AltAccounts.clearBanForUsername(session.getUsername());
            }
         }
      }
   }

   private static IChatComponent extractDisconnectComponent(GuiDisconnected screen) {
      for (Field field : GuiDisconnected.class.getDeclaredFields()) {
         if (IChatComponent.class.isAssignableFrom(field.getType())) {
            try {
               field.setAccessible(true);
               Object value = field.get(screen);
               if (value instanceof IChatComponent) {
                  return (IChatComponent)value;
               }
            } catch (Exception exception) {
            }
         }
      }

      return null;
   }

   @SubscribeEvent
   public void draw(Post event) {
      if (buttonScreen(event.gui)) {
         RavenFontRenderer font = FontManager.getInterfaceRenderer(Gui.getSelectedFontName(), 1.05F);
         RavenFontRenderer tag = FontManager.getInterfaceRenderer(Gui.getSelectedFontName(), 0.85F);
         Theme theme = Theme.selected();
         GuiTheme palette = theme.palette();
         String name = this.label();
         String caption = "ALTS";
         float tagW = tag.getStringWidth(caption) + 10;
         this.width = 8.0F + tagW + 6.0F + font.getStringWidth(name) + 10.0F;
         long now = System.nanoTime();
         float step = this.lastFrame == 0L ? 1.0F : Math.min(1.0F, (float)(now - this.lastFrame) / 1.0E9F * 12.0F);
         this.lastFrame = now;
         ScaledResolution resolution = new ScaledResolution(this.mc);
         float mouseX = event.mouseX;
         float mouseY = event.mouseY;
         if (event.gui.width != resolution.getScaledWidth()) {
            mouseX = (float)(Mouse.getX() * resolution.getScaledWidth()) / this.mc.displayWidth;
            mouseY = resolution.getScaledHeight() - (float)(Mouse.getY() * resolution.getScaledHeight()) / this.mc.displayHeight - 1.0F;
         }

         this.hover = this.hover + ((this.inside(mouseX, mouseY) ? 1 : 0) - this.hover) * step;
         int fill = GuiBatch.mix(palette.background, palette.raised, 0.35F * this.hover);
         int edge = GuiBatch.mix(GuiBatch.mix(palette.background, palette.border, 0.42F), theme.firstColor(), 0.55F * this.hover);
         GlStateManager.pushMatrix();
         GlStateManager.disableDepth();
         this.shapes.begin();
         this.shapes.opacity(1.0F);
         this.shapes.shadow(6.0F, 8.0F, this.width, 20.0F, 7.0F, 5.0F, 1342177280);
         this.shapes.frame(6.0F, 6.0F, this.width, 20.0F, 7.0F, 1.0F, edge, fill);
         this.shapes.box(11.0F, 10.0F, tagW, 12.0F, 4.0F, theme.firstColor(), theme.secondColor());
         this.shapes.end();
         GlStateManager.enableBlend();
         tag.drawString(caption, 11.0F + (tagW - tag.getStringWidth(caption)) / 2.0F, 16.0F - tag.getFontHeight() / 2.0F, -15724528);
         font.drawString(name, 11.0F + tagW + 6.0F, 16.0F - font.getFontHeight() / 2.0F, palette.text);
         GlStateManager.enableDepth();
         GlStateManager.popMatrix();
      }
   }

   @SubscribeEvent
   public void mouse(Pre event) {
      if (buttonScreen(event.gui) && Mouse.getEventButtonState()) {
         int button = Mouse.getEventButton();
         if (title(event.gui) && GuiKeyBinding.mouse(button)) {
            this.open(event.gui);
            event.setCanceled(true);
         } else if (button == 0 && !(this.width <= 0.0F)) {
            ScaledResolution resolution = new ScaledResolution(this.mc);
            float x = (float)(Mouse.getEventX() * resolution.getScaledWidth()) / this.mc.displayWidth;
            float y = resolution.getScaledHeight() - (float)(Mouse.getEventY() * resolution.getScaledHeight()) / this.mc.displayHeight - 1.0F;
            if (this.inside(x, y)) {
               event.setCanceled(true);
               this.open(event.gui);
            }
         }
      }
   }

   @SubscribeEvent
   public void key(io.github.raveninjection.client.event.game.GuiScreenEvent.KeyboardInputEvent.Pre event) {
      if (title(event.gui) && Keyboard.getEventKeyState()) {
         int key = Keyboard.getEventKey();
         if (key != 0 && GuiKeyBinding.keyboard(key)) {
            event.setCanceled(true);
            this.open(event.gui);
         }
      }
   }

   private void open(GuiScreen gui) {
      this.mc.displayGuiScreen(new AltManagerScreen(gui));
   }
}
