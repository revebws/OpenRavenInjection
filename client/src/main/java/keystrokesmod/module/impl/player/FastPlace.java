package keystrokesmod.module.impl.player;

import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.TickEvent;
import keystrokesmod.event.RightClickDelayTickEvent;
import keystrokesmod.event.SendPacketEvent;
import keystrokesmod.mixin.impl.accessor.IAccessorKeyBinding;
import keystrokesmod.mixin.impl.accessor.IAccessorMinecraft;
import keystrokesmod.module.Module;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.setting.impl.BlockListSetting;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.ItemListSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.RenderUtils;
import keystrokesmod.utility.SmoothRandom;
import keystrokesmod.utility.Timer;
import keystrokesmod.utility.Utils;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.network.play.client.C08PacketPlayerBlockPlacement;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.BlockPos;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.MovingObjectPosition.MovingObjectType;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

public class FastPlace extends Module {
   private static final String[] MODES = new String[]{"Raven", "Slinky"};
   private static final int LADDER_ID = 65;
   public SliderSetting mode;
   public SliderSetting tickDelay;
   public SliderSetting activationTime;
   public ButtonSetting blocksOnly;
   public ButtonSetting pitchCheck;
   public ButtonSetting showBlockCount;
   public ButtonSetting editPosition;
   public ButtonSetting ignoredHeldItemsToggle;
   public ItemListSetting ignoredHeldItems;
   public ButtonSetting blockBlacklistToggle;
   public BlockListSetting blockBlacklist;
   public SliderSetting maxCps;
   public SliderSetting activateDelay;
   private final SmoothRandom gate = new SmoothRandom();
   private float slinkyTimer;
   private boolean previouslyPressed;
   private int activationCountdown;
   private WorldClient lastWorld;
   private float posX = Float.NaN;
   private float posY = Float.NaN;
   private float relativePosX = Float.NaN;
   private float relativePosY = Float.NaN;
   private long rightClickStartTime;
   private Timer fadeTimer;
   private Timer fadeInTimer;
   private float previousAlpha;
   private float fadeStart;

   public FastPlace() {
      super("Fast Place", category.player);
      this.liteModule = true;
      this.registerSetting(this.mode = new SliderSetting("Mode", 0, MODES));
      this.registerSetting(this.tickDelay = new SliderSetting("Delay", " tick", 1.0, 0.0, 3.0, 1.0));
      this.registerSetting(this.activationTime = new SliderSetting("Minimum hold time", "ms", 0.0, 0.0, 100.0, 5.0));
      this.registerSetting(this.blocksOnly = new ButtonSetting("Blocks only", true));
      this.registerSetting(this.pitchCheck = new ButtonSetting("Pitch check", false));
      this.registerSetting(this.showBlockCount = new ButtonSetting("Show block count", false));
      this.registerSetting(this.editPosition = new ButtonSetting("Edit position", () -> mc.displayGuiScreen(new FastPlace.EditScreen())));
      this.registerSetting(
         this.ignoredHeldItemsToggle = new ButtonSetting("Held item blacklist", false, "Ignore held items", "Restrict held items", "Allow while holding")
      );
      this.registerSetting(this.ignoredHeldItems = new ItemListSetting("Held items", new String[]{"Items"}));
      this.registerSetting(this.blockBlacklistToggle = new ButtonSetting("Block blacklist", false, "Blocks.Block blacklist"));
      this.registerSetting(
         this.blockBlacklist = new BlockListSetting("Blacklisted blocks", "Block blacklist", "Blocks.Block blacklist", "Blocks.Blacklisted blocks")
      );
      this.registerSetting(this.maxCps = new SliderSetting("Maximum CPS", " CPS", 20.0, 10.0, 50.0, 0.1));
      this.registerSetting(this.activateDelay = new SliderSetting("Activate delay", 0.0, 0.0, 10.0, 1.0));
      this.closetModule = true;
   }

   @Override
   public String getInfo() {
      return MODES[(int)this.mode.getInput()];
   }

   @Override
   public void onDisable() {
      this.rightClickStartTime = 0L;
      this.clearSlinky();
   }

   @Override
   public void guiUpdate() {
      boolean raven = !this.slinkyMode();
      this.tickDelay.setVisible(raven, this);
      this.activationTime.setVisible(raven, this);
      this.blocksOnly.setVisible(raven, this);
      this.pitchCheck.setVisible(raven, this);
      this.showBlockCount.setVisible(raven, this);
      this.editPosition.setVisible(raven && this.showBlockCount.isToggled(), this);
      this.ignoredHeldItemsToggle.setVisible(raven, this);
      this.ignoredHeldItems.setVisible(raven && this.ignoredHeldItemsToggle.isToggled(), this);
      this.blockBlacklistToggle.setVisible(raven, this);
      this.blockBlacklist.setVisible(raven && this.blockBlacklistToggle.isToggled(), this);
      this.maxCps.setVisible(!raven, this);
      this.activateDelay.setVisible(!raven, this);
   }

   private boolean slinkyMode() {
      return this.mode.getInput() == 1.0;
   }

   public void onMouseOver() {
      if (mc.theWorld != this.lastWorld || !this.slinkyMode()) {
         this.lastWorld = mc.theWorld;
         this.clearSlinky();
         if (!this.slinkyMode()) {
            return;
         }
      }

      if (Utils.nullCheck()) {
         if (!Float.isNaN(this.slinkyTimer) && this.slinkyTimer > 0.0F) {
            this.slinkyTimer--;
            if (!Float.isNaN(this.slinkyTimer) && this.slinkyTimer > 0.0F) {
               return;
            }
         }

         if (mc.inGameHasFocus && mc.currentScreen == null) {
            KeyBinding use = mc.gameSettings.keyBindUseItem;
            boolean pressed = physical(use);
            boolean previous = this.previouslyPressed;
            this.previouslyPressed = pressed;
            if (!pressed) {
               this.activationCountdown = (int)this.activateDelay.getInput();
            } else if (this.activationCountdown >= 1) {
               this.activationCountdown--;
            } else {
               IAccessorKeyBinding access = (IAccessorKeyBinding)use;
               if (access.getPressTime() <= 0 && !Float.isNaN(this.slinkyTimer) && !(this.slinkyTimer > 0.0F)) {
                  double cps = this.maxCps.getInput();
                  double now = SmoothRandom.now();
                  boolean first = !previous;

                  do {
                     this.slinkyTimer = (float)(this.slinkyTimer + 20.0 / cps);
                     if (!first && this.holdingBlock()) {
                        MovingObjectPosition hit = mc.objectMouseOver;
                        boolean useGate = hit == null || hit.typeOfHit != MovingObjectType.BLOCK;
                        if (!useGate && this.heldItemId() != 65) {
                           BlockPos adjacent = hit.getBlockPos().offset(hit.sideHit);
                           AxisAlignedBB placed = new AxisAlignedBB(
                              adjacent.getX(), adjacent.getY(), adjacent.getZ(), adjacent.getX() + 1.0, adjacent.getY() + 1.0, adjacent.getZ() + 1.0
                           );
                           useGate = placed.intersectsWith(mc.thePlayer.getEntityBoundingBox());
                        }

                        if (!useGate || this.gate.gate(0.02F, 0.08F, 20.0, now)) {
                           access.setPressTime(access.getPressTime() + 1);
                        }
                     }

                     first = false;
                  } while (!Float.isNaN(this.slinkyTimer) && this.slinkyTimer <= 0.0F);
               }
            }
         }
      }
   }

   private void clearSlinky() {
      this.slinkyTimer = 0.0F;
      this.previouslyPressed = false;
      this.activationCountdown = 0;
   }

   private boolean holdingBlock() {
      ItemStack stack = mc.thePlayer.getHeldItem();
      if (stack != null && stack.getItem() != null) {
         Block block = Block.getBlockFromItem(stack.getItem());
         return block != null && Block.getIdFromBlock(block) != 0;
      } else {
         return false;
      }
   }

   private int heldItemId() {
      ItemStack stack = mc.thePlayer.getHeldItem();
      return stack != null && stack.getItem() != null ? Item.getIdFromItem(stack.getItem()) : 0;
   }

   private static boolean physical(KeyBinding key) {
      int code = key.getKeyCode();
      return code < 0 ? Mouse.isButtonDown(code + 100) : code > 0 && code < 256 && Keyboard.isKeyDown(code);
   }

   @SubscribeEvent
   public void onRightClickDelayTick(RightClickDelayTickEvent e) {
      if (!Utils.nullCheck() || !mc.inGameHasFocus || this.slinkyMode()) {
         this.rightClickStartTime = 0L;
      } else if (!this.isRightClickActive()) {
         this.rightClickStartTime = 0L;
      } else {
         long now = System.currentTimeMillis();
         if (this.rightClickStartTime == 0L) {
            this.rightClickStartTime = now;
         }

         if (this.canFastPlace(now, true)) {
            int delay = (int)this.tickDelay.getInput();
            if (delay == 0) {
               ((IAccessorMinecraft)mc).setRightClickDelayTimer(0);
            } else {
               if (delay == 4) {
                  return;
               }

               if (((IAccessorMinecraft)mc).getRightClickDelayTimer() > delay) {
                  ((IAccessorMinecraft)mc).setRightClickDelayTimer(delay);
               }
            }
         }
      }
   }

   @SubscribeEvent
   public void onSendPacket(SendPacketEvent e) {
      if (Utils.nullCheck() && !this.slinkyMode() && e.getPacket() instanceof C08PacketPlayerBlockPlacement) {
         C08PacketPlayerBlockPlacement packet = (C08PacketPlayerBlockPlacement)e.getPacket();
         if (packet.getPlacedBlockDirection() == 255) {
            ItemStack packetStack = packet.getStack();
            if (packetStack != null && packetStack.getItem() instanceof ItemBlock) {
               if (this.canFastPlace(System.currentTimeMillis(), true)) {
                  if (Math.random() < 0.7) {
                     e.setCanceled(true);
                  }
               }
            }
         }
      }
   }

   @SubscribeEvent
   public void onRenderTick(TickEvent.RenderTickEvent ev) {
      if (ev.phase == TickEvent.Phase.END) {
         if (Utils.nullCheck()) {
            if (mc.currentScreen != null) {
               this.fadeTimer = null;
               this.fadeInTimer = null;
               this.previousAlpha = 0.0F;
            } else {
               boolean fastPlaceEnabled = ModuleManager.fastPlace != null && ModuleManager.fastPlace.isEnabled();
               boolean showBlockCountToggled = fastPlaceEnabled && !this.slinkyMode() && ModuleManager.fastPlace.showBlockCount.isToggled();
               ItemStack heldItem = mc.thePlayer.getHeldItem();
               boolean holdingPlaceableBlock = heldItem != null && heldItem.getItem() instanceof ItemBlock && Utils.canBePlaced((ItemBlock)heldItem.getItem());
               boolean shouldShow = showBlockCountToggled
                  && mc.currentScreen == null
                  && holdingPlaceableBlock
                  && this.canFastPlace(System.currentTimeMillis(), false);
               if (shouldShow) {
                  if (this.fadeTimer != null || this.fadeInTimer == null && this.previousAlpha < 255.0F) {
                     this.fadeTimer = null;
                     this.fadeStart = Math.max(10.0F, this.previousAlpha);
                     (this.fadeInTimer = new Timer(150.0F)).start();
                  }

                  float alpha;
                  if (this.fadeInTimer != null) {
                     alpha = this.fadeInTimer.getValueFloat(this.fadeStart, 255.0F, 1);
                     if (alpha >= 255.0F) {
                        alpha = 255.0F;
                        this.fadeInTimer = null;
                     }
                  } else {
                     alpha = 255.0F;
                  }

                  this.previousAlpha = alpha;
                  this.renderBlockCount((int)alpha);
               } else {
                  if (this.previousAlpha <= 10.0F) {
                     this.fadeTimer = null;
                     this.fadeInTimer = null;
                     this.previousAlpha = 0.0F;
                     return;
                  }

                  if (this.fadeTimer == null) {
                     this.fadeStart = this.previousAlpha;
                     (this.fadeTimer = new Timer(150.0F)).start();
                     this.fadeInTimer = null;
                  }

                  float alpha = this.fadeTimer.getValueFloat(this.fadeStart, 0.0F, 1);
                  this.previousAlpha = alpha;
                  if (alpha > 10.0F) {
                     this.renderBlockCount((int)alpha);
                  }
               }
            }
         }
      }
   }

   public float getPosX() {
      this.syncPosition();
      return this.posX;
   }

   public float getPosY() {
      this.syncPosition();
      return this.posY;
   }

   public float getRelativePosX() {
      this.syncPosition();
      return this.relativePosX;
   }

   public float getRelativePosY() {
      this.syncPosition();
      return this.relativePosY;
   }

   public void setRelativePosition(float normalizedX, float normalizedY) {
      this.relativePosX = normalizedX;
      this.relativePosY = normalizedY;
      this.syncPosition();
   }

   public void setAbsolutePosition(float absoluteX, float absoluteY) {
      this.setAbsolutePosition(absoluteX, absoluteY, new ScaledResolution(mc));
   }

   public void setAbsolutePosition(float absoluteX, float absoluteY, ScaledResolution resolution) {
      this.posX = absoluteX;
      this.posY = absoluteY;
      int w = Math.max(1, resolution.getScaledWidth());
      int h = Math.max(1, resolution.getScaledHeight());
      this.relativePosX = absoluteX / w;
      this.relativePosY = absoluteY / h;
   }

   public void resetPosition() {
      this.relativePosX = Float.NaN;
      this.relativePosY = Float.NaN;
      this.posX = Float.NaN;
      this.posY = Float.NaN;
      this.syncPosition();
   }

   private void syncPosition() {
      this.syncPosition(new ScaledResolution(mc));
   }

   private void syncPosition(ScaledResolution resolution) {
      int w = Math.max(1, resolution.getScaledWidth());
      int h = Math.max(1, resolution.getScaledHeight());
      if (Float.isNaN(this.relativePosX) || Float.isNaN(this.relativePosY)) {
         if (Float.isNaN(this.posX) || Float.isNaN(this.posY)) {
            this.posX = w / 2.0F + 9.0F;
            this.posY = h / 2.0F - mc.fontRendererObj.FONT_HEIGHT / 2.0F + 1.0F;
         }

         this.relativePosX = this.posX / w;
         this.relativePosY = this.posY / h;
      }

      this.posX = this.relativePosX * w;
      this.posY = this.relativePosY * h;
   }

   private void renderBlockCount(int alpha) {
      this.renderBlockCount(alpha, false);
   }

   private void renderBlockCount(int alpha, boolean editing) {
      int blocks = this.getTotalBlocks();
      if (editing && blocks == 0) {
         blocks = 64;
      }

      String color = "§";
      if (blocks <= 5) {
         color = color + "c";
      } else if (blocks <= 15) {
         color = color + "6";
      } else if (blocks <= 25) {
         color = color + "e";
      } else {
         color = "";
      }

      int colorAlpha = Utils.mergeAlpha(-1, alpha);
      ScaledResolution scaledResolution = new ScaledResolution(mc);
      this.syncPosition(scaledResolution);
      GlStateManager.pushMatrix();
      GlStateManager.enableBlend();
      GlStateManager.blendFunc(770, 771);
      mc.fontRendererObj.drawStringWithShadow(color + blocks + " §rblock" + (blocks == 1 ? "" : "s"), Math.round(this.posX), Math.round(this.posY), colorAlpha);
      GlStateManager.disableBlend();
      GlStateManager.popMatrix();
   }

   private boolean isBlockedHoverBlock() {
      if (this.blockBlacklistToggle.isToggled() && mc.objectMouseOver != null && mc.objectMouseOver.typeOfHit == MovingObjectType.BLOCK) {
         BlockPos hoveredPos = mc.objectMouseOver.getBlockPos();
         if (hoveredPos == null) {
            return false;
         } else {
            IBlockState state = mc.theWorld.getBlockState(hoveredPos);
            Block hoveredBlock = state.getBlock();
            if (hoveredBlock != null && Block.blockRegistry.getNameForObject(hoveredBlock) != null) {
               String registryId = Block.blockRegistry.getNameForObject(hoveredBlock).toString();
               int meta = hoveredBlock.getMetaFromState(state);
               String storageId = meta != 0 ? registryId + ":" + meta : registryId;
               return this.blockBlacklist.contains(storageId) || this.blockBlacklist.contains(registryId);
            } else {
               return false;
            }
         }
      } else {
         return false;
      }
   }

   private boolean isRightClickActive() {
      return Utils.isBindDown(mc.gameSettings.keyBindUseItem) || mc.thePlayer.isUsingItem();
   }

   private boolean canFastPlace(long now, boolean requireActivationDelay) {
      if (this.blocksOnly.isToggled()) {
         ItemStack item = mc.thePlayer.getHeldItem();
         if (item == null || !(item.getItem() instanceof ItemBlock)) {
            return false;
         }
      }

      if (this.pitchCheck.isToggled() && mc.thePlayer.rotationPitch < 70.0F) {
         return false;
      } else if (this.ignoredHeldItemsToggle.isToggled() && this.ignoredHeldItems.matches(mc.thePlayer.getHeldItem())) {
         return false;
      } else {
         return this.isBlockedHoverBlock() ? false : !requireActivationDelay || now - this.rightClickStartTime >= (long)this.activationTime.getInput();
      }
   }

   public int getTotalBlocks() {
      int totalBlocks = 0;
      if (mc.thePlayer != null && mc.thePlayer.inventory != null) {
         for (int i = 0; i < 9; i++) {
            ItemStack stack = mc.thePlayer.inventory.mainInventory[i];
            if (stack != null && stack.getItem() instanceof ItemBlock && Utils.canBePlaced((ItemBlock)stack.getItem()) && stack.stackSize > 0) {
               totalBlocks += stack.stackSize;
            }
         }

         return totalBlocks;
      } else {
         return 0;
      }
   }

   private class EditScreen extends GuiScreen {
      private GuiButton resetBtn;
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
         this.buttonList.add(this.resetBtn = new GuiButton(1, this.width - 90, this.height - 25, 85, 20, "Reset position"));
         FastPlace.this.syncPosition(new ScaledResolution(this.mc));
         this.actualX = FastPlace.this.posX;
         this.actualY = FastPlace.this.posY;
      }

      @Override
      public void drawScreen(int mouseX, int mouseY, float partialTicks) {
         ScaledResolution resolution = new ScaledResolution(this.mc);
         if (!this.dragging) {
            FastPlace.this.syncPosition(resolution);
            this.actualX = FastPlace.this.posX;
            this.actualY = FastPlace.this.posY;
         }

         drawRect(0, 0, this.width, this.height, -1308622848);
         FastPlace.this.setAbsolutePosition(this.actualX, this.actualY, resolution);
         FastPlace.this.renderBlockCount(255, true);
         this.actualX = FastPlace.this.posX;
         this.actualY = FastPlace.this.posY;
         String message = "Edit the position by dragging.";
         int textX = resolution.getScaledWidth() / 2 - this.fontRendererObj.getStringWidth(message) / 2;
         int textY = resolution.getScaledHeight() / 2 - 20;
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
               int blocks = FastPlace.this.getTotalBlocks();
               if (blocks == 0) {
                  blocks = 64;
               }

               String text = blocks + " block" + (blocks == 1 ? "" : "s");
               int textWidth = this.fontRendererObj.getStringWidth(text);
               int textHeight = this.fontRendererObj.FONT_HEIGHT;
               float minX = FastPlace.this.posX - 2.0F;
               float minY = FastPlace.this.posY - 2.0F;
               float maxX = FastPlace.this.posX + textWidth + 2.0F;
               float maxY = FastPlace.this.posY + textHeight + 2.0F;
               if (mouseX >= minX && mouseX <= maxX && mouseY >= minY && mouseY <= maxY) {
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
         if (button == this.resetBtn) {
            FastPlace.this.resetPosition();
            this.actualX = FastPlace.this.posX;
            this.actualY = FastPlace.this.posY;
         }
      }

      @Override
      public boolean doesGuiPauseGame() {
         return false;
      }
   }
}
