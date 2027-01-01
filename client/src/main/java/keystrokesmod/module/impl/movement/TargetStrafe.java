package keystrokesmod.module.impl.movement;

import io.github.raveninjection.client.event.EventPriority;
import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.RenderWorldLastEvent;
import io.github.raveninjection.client.runtime.ViewRuntime;
import io.github.raveninjection.client.runtime.ViewRuntime.Observer;
import keystrokesmod.event.JumpEvent;
import keystrokesmod.event.PostPlayerInputEvent;
import keystrokesmod.event.PreUpdateEvent;
import keystrokesmod.event.StrafeEvent;
import keystrokesmod.helper.RotationHelper;
import keystrokesmod.module.Module;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.impl.combat.KillAura;
import keystrokesmod.module.impl.player.Scaffold;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.Theme;
import keystrokesmod.utility.Utils;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.MathHelper;
import org.lwjgl.opengl.GL11;

public class TargetStrafe extends Module {
   private final SliderSetting range;
   private final ButtonSetting holdJump;
   private final ButtonSetting speedOrFlyOnly;
   private final ButtonSetting thirdPerson;
   private final ButtonSetting behind;
   private final ButtonSetting circle;
   private final SliderSetting dots;
   private final SliderSetting thickness;
   private EntityLivingBase target;
   private float yaw;
   private boolean left;
   private float rawForward;
   private float rawStrafe;
   private int savedView = -1;

   public TargetStrafe() {
      super("Target Strafe", category.movement);
      this.registerSetting(this.range = new SliderSetting("Range", 1.0, 0.2, 6.0, 0.1));
      this.registerSetting(this.holdJump = new ButtonSetting("Hold jump", true));
      this.registerSetting(this.speedOrFlyOnly = new ButtonSetting("Speed or fly only", true));
      this.registerSetting(this.thirdPerson = new ButtonSetting("Auto third person", false));
      this.registerSetting(this.behind = new ButtonSetting("Behind", false));
      this.registerSetting(this.circle = new ButtonSetting("Circle", true));
      this.registerSetting(this.dots = new SliderSetting("Dots", 1.0, 1.0, 20.0, 1.0));
      this.registerSetting(this.thickness = new SliderSetting("Thickness", 1.5, 1.0, 10.0, 0.5));
   }

   @Override
   public void guiUpdate() {
      this.speedOrFlyOnly.setVisible(this.holdJump.isToggled(), this);
      this.dots.setVisible(this.circle.isToggled(), this);
      this.thickness.setVisible(this.circle.isToggled(), this);
   }

   @Override
   public void onEnable() {
      this.target = null;
      this.savedView = -1;
   }

   @Override
   public void onDisable() {
      this.target = null;
      this.restoreView();
   }

   public static float direction(float fallback) {
      TargetStrafe module = ModuleManager.targetStrafe;
      return module != null && module.isEnabled() && module.target != null
         ? Utils.getCustomDirection(module.yaw, module.rawForward, module.rawStrafe)
         : fallback;
   }

   @SubscribeEvent(priority = EventPriority.LOW)
   public void onPreUpdate(PreUpdateEvent event) {
      this.target = this.findTarget();
      if (this.target == null) {
         this.restoreView();
      } else {
         if (this.thirdPerson.isToggled() && this.savedView < 0) {
            this.savedView = mc.gameSettings.thirdPersonView;
            this.applyPrivateView(1);
         }

         boolean leftDown = mc.gameSettings.keyBindLeft.isKeyDown();
         boolean rightDown = mc.gameSettings.keyBindRight.isKeyDown();
         if (leftDown && !rightDown) {
            this.left = true;
         } else if (rightDown && !leftDown) {
            this.left = false;
         }

         float angle = this.behind.isToggled() ? this.target.rotationYaw + 180.0F : this.yawTo(this.target.posX, this.target.posZ) + (this.left ? -135 : 135);
         double radius = this.range.getInput() + Math.random() / 100.0;
         float radians = (float)Math.toRadians(angle);
         this.yaw = this.yawTo(this.target.posX - MathHelper.sin(radians) * radius, this.target.posZ + MathHelper.cos(radians) * radius);
      }
   }

   @SubscribeEvent(priority = EventPriority.LOW)
   public void onPostInput(PostPlayerInputEvent event) {
      this.rawForward = mc.thePlayer.movementInput.moveForward;
      this.rawStrafe = mc.thePlayer.movementInput.moveStrafe;
   }

   @SubscribeEvent(priority = EventPriority.LOW)
   public void onStrafe(StrafeEvent event) {
      if (this.target != null) {
         if (!RotationHelper.get().fixMovement()) {
            event.setYaw(this.yaw);
         } else {
            float scale = Math.max(Math.abs(event.getForward()), Math.abs(event.getStrafe()));
            if (scale != 0.0F && (this.rawForward != 0.0F || this.rawStrafe != 0.0F)) {
               double desired = Math.toDegrees(RotationHelper.getDirection(this.yaw, this.rawForward, this.rawStrafe));
               float bestForward = 0.0F;
               float bestStrafe = 0.0F;
               double bestDifference = Double.MAX_VALUE;

               for (int forward = -1; forward <= 1; forward++) {
                  for (int strafe = -1; strafe <= 1; strafe++) {
                     if (forward != 0 || strafe != 0) {
                        double difference = Math.abs(
                           MathHelper.wrapAngleTo180_double(desired - Math.toDegrees(RotationHelper.getDirection(event.getYaw(), forward, strafe)))
                        );
                        if (difference < bestDifference) {
                           bestDifference = difference;
                           bestForward = forward;
                           bestStrafe = strafe;
                        }
                     }
                  }
               }

               event.setForward(bestForward * scale);
               event.setStrafe(bestStrafe * scale);
            }
         }
      }
   }

   @SubscribeEvent(priority = EventPriority.LOW)
   public void onJump(JumpEvent event) {
      if (this.target != null && event.entity == mc.thePlayer && !RotationHelper.get().fixMovement()) {
         event.setYaw(this.yaw);
      }
   }

   @SubscribeEvent
   public void onRenderWorldLast(RenderWorldLastEvent event) {
      EntityLivingBase entity = this.target;
      if (this.circle.isToggled() && entity != null) {
         float partial = event.partialTicks;
         double x = entity.lastTickPosX + (entity.posX - entity.lastTickPosX) * partial - mc.getRenderManager().viewerPosX;
         double y = entity.lastTickPosY + (entity.posY - entity.lastTickPosY) * partial - mc.getRenderManager().viewerPosY;
         double z = entity.lastTickPosZ + (entity.posZ - entity.lastTickPosZ) * partial - mc.getRenderManager().viewerPosZ;
         double radius = this.range.getInput();
         int step = Math.max(1, (int)this.dots.getInput());
         GlStateManager.pushMatrix();
         GlStateManager.disableTexture2D();
         GlStateManager.disableLighting();
         GlStateManager.enableBlend();
         GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
         GlStateManager.disableCull();
         GL11.glPointSize((float)this.thickness.getInput());
         GL11.glEnable(2832);
         GL11.glHint(3153, 4354);
         GL11.glBegin(0);

         for (int degree = 0; degree < 360; degree += step) {
            int color = Theme.getGradient(Theme.DEFAULT_THEME_INDEX, degree);
            GL11.glColor4f((color >> 16 & 0xFF) / 255.0F, (color >> 8 & 0xFF) / 255.0F, (color & 0xFF) / 255.0F, 1.0F);
            double radians = Math.toRadians(degree);
            GL11.glVertex3d(x + Math.sin(radians) * radius, y, z + Math.cos(radians) * radius);
         }

         GL11.glEnd();
         GL11.glDisable(2832);
         GL11.glPointSize(1.0F);
         GlStateManager.enableCull();
         GlStateManager.disableBlend();
         GlStateManager.enableTexture2D();
         GlStateManager.popMatrix();
      }
   }

   private EntityLivingBase findTarget() {
      if (mc.thePlayer != null && mc.theWorld != null && ModuleManager.killAura != null && ModuleManager.killAura.isEnabled()) {
         Module scaffold = ModuleManager.getModule(Scaffold.class);
         if (scaffold != null && scaffold.isEnabled()) {
            return null;
         } else {
            boolean boosted = enabled(ModuleManager.getModule(Speed.class)) || enabled(ModuleManager.bHop) || enabled(ModuleManager.fly);
            if (this.holdJump.isToggled() ? mc.gameSettings.keyBindJump.isKeyDown() && (!this.speedOrFlyOnly.isToggled() || boosted) : boosted) {
               EntityLivingBase entity = KillAura.target;
               return entity != null
                     && !entity.isDead
                     && !(entity.getHealth() <= 0.0F)
                     && !(mc.thePlayer.getDistanceToEntity(entity) > this.range.getInput() + 6.0)
                  ? entity
                  : null;
            } else {
               return null;
            }
         }
      } else {
         return null;
      }
   }

   private static boolean enabled(Module module) {
      return module != null && module.isEnabled();
   }

   private float yawTo(double x, double z) {
      return (float)Math.toDegrees(Math.atan2(z - mc.thePlayer.posZ, x - mc.thePlayer.posX)) - 90.0F;
   }

   private void restoreView() {
      if (this.savedView >= 0) {
         if (mc.gameSettings.thirdPersonView == 1) {
            this.applyPrivateView(this.savedView);
         }

         this.savedView = -1;
      }
   }

   private void applyPrivateView(int view) {
      Observer observer = ViewRuntime.begin(this, view, false);

      try {
         mc.gameSettings.thirdPersonView = view;
      } finally {
         ViewRuntime.end(observer, this);
      }
   }
}
