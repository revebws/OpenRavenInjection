package keystrokesmod.module.impl.render;

import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.TickEvent;
import java.awt.Color;
import keystrokesmod.module.Module;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.impl.world.AntiBot;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.RenderUtils;
import keystrokesmod.utility.Utils;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.entity.player.EntityPlayer;
import org.lwjgl.opengl.GL11;

public class Radar extends Module {
   private static final float BASE_SIZE = 100.0F;
   private static final float DEFAULT_POS_X = 5.0F;
   private static final float DEFAULT_POS_Y = 70.0F;
   private static final float CORNER_RADIUS = 8.0F;
   private static final int BACKGROUND_COLOR = new Color(0, 0, 0, 125).getRGB();
   private static final int OUTLINE_COLOR = Color.WHITE.getRGB();
   private final SliderSetting range;
   private final SliderSetting radarScale;
   private final ButtonSetting tracerLines;
   private float posX = Float.NaN;
   private float posY = Float.NaN;
   private float relativePosX = Float.NaN;
   private float relativePosY = Float.NaN;

   public Radar() {
      super("Radar", category.render);
      this.registerSetting(this.range = new SliderSetting("Range", " block", 20.0, 8.0, 256.0, 1.0));
      this.registerSetting(this.radarScale = new SliderSetting("Scale", 1.0, 0.5, 2.0, 0.1));
      this.registerSetting(this.tracerLines = new ButtonSetting("Show tracer lines", false));
      this.registerSetting(new ButtonSetting("Edit position", () -> mc.displayGuiScreen(new Radar.EditScreen())));
   }

   @SubscribeEvent
   public void onRenderTick(TickEvent.RenderTickEvent event) {
      if (event.phase == TickEvent.Phase.END && Utils.nullCheck()) {
         if (!Utils.hudScreenOpen() && !mc.gameSettings.showDebugInfo) {
            this.renderRadar(false);
         }
      }
   }

   public float getPosX() {
      this.syncPositionToResolution();
      return this.posX;
   }

   public float getPosY() {
      this.syncPositionToResolution();
      return this.posY;
   }

   public float getRelativePosX() {
      this.syncPositionToResolution();
      return this.relativePosX;
   }

   public float getRelativePosY() {
      this.syncPositionToResolution();
      return this.relativePosY;
   }

   public void setRelativePosition(float normalizedX, float normalizedY) {
      this.relativePosX = normalizedX;
      this.relativePosY = normalizedY;
      this.syncPositionToResolution();
   }

   public void setAbsolutePosition(float absoluteX, float absoluteY) {
      this.setAbsolutePosition(absoluteX, absoluteY, new ScaledResolution(mc));
   }

   public void resetPosition() {
      this.setAbsolutePosition(5.0F, 70.0F);
   }

   private void renderRadar(boolean editing) {
      ScaledResolution resolution = new ScaledResolution(mc);
      this.syncPositionToResolution(resolution);
      float size = this.getRadarSize();
      float centerX = this.posX + size / 2.0F;
      float centerY = this.posY + size / 2.0F;
      float visualScale = this.getRadarScale();
      RenderUtils.drawRoundedGradientOutlinedRectangle(
         this.posX, this.posY, this.posX + size, this.posY + size, 8.0F * visualScale, BACKGROUND_COLOR, OUTLINE_COLOR, OUTLINE_COLOR
      );
      RenderUtils.drawPolygon(centerX, centerY + 2.0F * visualScale, 5.0F * visualScale, 3, Color.WHITE.getRGB());
      double selectedRange = this.range.getInput();
      double selectedRangeSquared = selectedRange * selectedRange;
      double usableRadius = Math.max(1.0, size / 2.0F - 5.0F * visualScale);
      double rotation = Math.toRadians(mc.thePlayer.rotationYaw);
      double sinYaw = Math.sin(rotation);
      double cosYaw = Math.cos(rotation);
      double markerScale = usableRadius / selectedRange;

      for (EntityPlayer player : mc.theWorld.playerEntities) {
         if (player != mc.thePlayer && player.deathTime == 0 && !AntiBot.isBot(player)) {
            double deltaX = player.posX - mc.thePlayer.posX;
            double deltaZ = player.posZ - mc.thePlayer.posZ;
            double horizontalDistanceSquared = deltaX * deltaX + deltaZ * deltaZ;
            if (!(horizontalDistanceSquared > selectedRangeSquared)) {
               double xOffset = (deltaX * cosYaw + deltaZ * sinYaw) * markerScale;
               double yOffset = (deltaZ * cosYaw - deltaX * sinYaw) * markerScale;
               double markerX = centerX - xOffset;
               double markerY = centerY - yOffset;
               if (this.tracerLines.isToggled()) {
                  this.drawTracer(centerX, centerY, markerX, markerY);
               }

               RenderUtils.drawPolygon(markerX, markerY, 3.0F * visualScale, 4, Color.RED.getRGB());
            }
         }
      }
   }

   private void drawTracer(double startX, double startY, double endX, double endY) {
      GL11.glPushMatrix();
      GL11.glPushAttrib(1048575);
      GL11.glEnable(3042);
      GL11.glEnable(2848);
      GL11.glDisable(2929);
      GL11.glDisable(3553);
      GL11.glBlendFunc(770, 771);
      GL11.glLineWidth(0.5F);
      GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
      GL11.glBegin(1);
      GL11.glVertex2d(startX, startY);
      GL11.glVertex2d(endX, endY);
      GL11.glEnd();
      GL11.glPopAttrib();
      GL11.glPopMatrix();
   }

   private float getRadarScale() {
      return (float)this.radarScale.getInput();
   }

   private float getRadarSize() {
      return 100.0F * this.getRadarScale();
   }

   private void syncPositionToResolution() {
      this.syncPositionToResolution(new ScaledResolution(mc));
   }

   private void syncPositionToResolution(ScaledResolution resolution) {
      int scaledWidth = Math.max(1, resolution.getScaledWidth());
      int scaledHeight = Math.max(1, resolution.getScaledHeight());
      if (Float.isNaN(this.relativePosX) || Float.isNaN(this.relativePosY)) {
         if (!Float.isNaN(this.posX) && !Float.isNaN(this.posY)) {
            this.relativePosX = this.posX / scaledWidth;
            this.relativePosY = this.posY / scaledHeight;
         } else {
            this.relativePosX = 5.0F / scaledWidth;
            this.relativePosY = 70.0F / scaledHeight;
         }
      }

      this.posX = this.relativePosX * scaledWidth;
      this.posY = this.relativePosY * scaledHeight;
      this.clampPosition(resolution);
   }

   private void setAbsolutePosition(float absoluteX, float absoluteY, ScaledResolution resolution) {
      this.posX = absoluteX;
      this.posY = absoluteY;
      this.clampPosition(resolution);
      this.updateRelativePosition(resolution);
   }

   private void clampPosition(ScaledResolution resolution) {
      float maxX = Math.max(0.0F, resolution.getScaledWidth() - this.getRadarSize());
      float maxY = Math.max(0.0F, resolution.getScaledHeight() - this.getRadarSize());
      this.posX = Math.max(0.0F, Math.min(maxX, this.posX));
      this.posY = Math.max(0.0F, Math.min(maxY, this.posY));
   }

   private void updateRelativePosition(ScaledResolution resolution) {
      this.relativePosX = this.posX / Math.max(1, resolution.getScaledWidth());
      this.relativePosY = this.posY / Math.max(1, resolution.getScaledHeight());
   }

   private class EditScreen extends GuiScreen {
      private GuiButton resetPosition;
      private boolean dragging;
      private float actualX;
      private float actualY;
      private float lastActualX;
      private float lastActualY;
      private int lastMouseX;
      private int lastMouseY;

      EditScreen() {
      }

      @Override
      public void initGui() {
         super.initGui();
         this.buttonList.add(this.resetPosition = new GuiButton(1, this.width - 90, this.height - 25, 85, 20, "Reset position"));
         Radar.this.syncPositionToResolution(new ScaledResolution(this.mc));
         this.actualX = Radar.this.posX;
         this.actualY = Radar.this.posY;
      }

      @Override
      public void drawScreen(int mouseX, int mouseY, float partialTicks) {
         ScaledResolution resolution = new ScaledResolution(this.mc);
         if (!this.dragging) {
            Radar.this.syncPositionToResolution(resolution);
            this.actualX = Radar.this.posX;
            this.actualY = Radar.this.posY;
         }

         drawRect(0, 0, this.width, this.height, -1308622848);
         Radar.this.setAbsolutePosition(this.actualX, this.actualY, resolution);
         Radar.this.renderRadar(true);
         this.actualX = Radar.this.posX;
         this.actualY = Radar.this.posY;
         String message = "Drag the radar to reposition it.";
         int textX = resolution.getScaledWidth() / 2 - this.fontRendererObj.getStringWidth(message) / 2;
         int textY = resolution.getScaledHeight() / 2 - 10;
         RenderUtils.drawColoredString(message, '-', textX, textY, 2L, 0L, true, this.mc.fontRendererObj);
         super.drawScreen(mouseX, mouseY, partialTicks);
      }

      @Override
      protected void mouseClickMove(int mouseX, int mouseY, int button, long timeSinceLastClick) {
         super.mouseClickMove(mouseX, mouseY, button, timeSinceLastClick);
         if (button == 0) {
            if (this.dragging) {
               this.actualX = this.lastActualX + (mouseX - this.lastMouseX);
               this.actualY = this.lastActualY + (mouseY - this.lastMouseY);
            } else {
               float size = Radar.this.getRadarSize();
               if (mouseX >= Radar.this.posX && mouseX <= Radar.this.posX + size && mouseY >= Radar.this.posY && mouseY <= Radar.this.posY + size) {
                  this.dragging = true;
                  this.lastMouseX = mouseX;
                  this.lastMouseY = mouseY;
                  this.lastActualX = this.actualX;
                  this.lastActualY = this.actualY;
               }
            }
         }
      }

      @Override
      protected void mouseReleased(int mouseX, int mouseY, int state) {
         super.mouseReleased(mouseX, mouseY, state);
         if (state == 0) {
            this.dragging = false;
         }
      }

      @Override
      public void actionPerformed(GuiButton button) {
         if (button == this.resetPosition) {
            Radar.this.resetPosition();
            this.actualX = Radar.this.posX;
            this.actualY = Radar.this.posY;
         }
      }

      @Override
      public boolean doesGuiPauseGame() {
         return false;
      }
   }
}
