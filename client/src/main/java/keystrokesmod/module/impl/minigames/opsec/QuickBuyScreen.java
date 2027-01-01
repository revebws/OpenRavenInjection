package keystrokesmod.module.impl.minigames.opsec;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import keystrokesmod.module.impl.minigames.Opsec;
import keystrokesmod.module.impl.minigames.opsec.OpsecStore.Account;
import keystrokesmod.utility.RenderUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.item.ItemStack;
import org.lwjgl.input.Keyboard;

public final class QuickBuyScreen extends GuiScreen {
   private static final long LOOKUP_TIMEOUT_MS = 25000L;
   private static final int PANEL_WIDTH = 336;
   private static final int SLOT_SIZE = 28;
   private static final int SLOT_STEP = 32;
   private static final int PANEL_COLOR = -15066598;
   private static final int OUTLINE_COLOR = 1711276032;
   private static final int BUTTON_COLOR = -14803418;
   private static final int BUTTON_HOVER_COLOR = -14408660;
   private static final int PRIMARY_COLOR = -15576513;
   private static final int PRIMARY_HOVER_COLOR = -15177134;
   private static final int DISABLED_COLOR = -15395045;
   private static final int SLOT_COLOR = -15460836;
   private static final int TITLE_COLOR = -986896;
   private static final int TEXT_COLOR = -6645094;
   private static final int DISABLED_TEXT_COLOR = -10197916;
   private static final int ERROR_COLOR = -34953;
   private final GuiScreen parent;
   private final Opsec opsec;
   private final String initialName;
   private GuiTextField nameField;
   private QuickBuyScreen.State state = QuickBuyScreen.State.IDLE;
   private List<String> layout = Collections.emptyList();
   private List<ItemStack> stacks = Collections.emptyList();
   private boolean useLiveLayout;
   private String status = "";
   private boolean statusError;
   private String loadedName = "";
   private CompletableFuture<QuickBuyStats.Result> lookup;
   private long lookupDeadline;
   private long openedAt;
   private int left;
   private int top;
   private int panelHeight;
   private int[] fetchBounds = new int[4];
   private int[] backBounds = new int[4];
   private int[] applyBounds = new int[4];
   private int[] larpBounds = new int[4];

   public QuickBuyScreen(GuiScreen guiScreen, Opsec opsec, String text, List<String> list, String text2) {
      this.parent = guiScreen;
      this.opsec = opsec;
      this.initialName = text != null && !text.trim().isEmpty() ? text.trim() : this.ownName();
      if (list != null && QuickBuyLayout.isValid(list)) {
         this.setLayout(list);
         this.loadedName = this.initialName;
         this.status = text2 != null && !text2.isEmpty() ? text2 : "Review the updated layout.";
         this.state = QuickBuyScreen.State.DONE;
      }
   }

   @Override
   public void initGui() {
      Keyboard.enableRepeatEvents(true);
      String text = this.nameField == null ? this.initialName : this.nameField.getText();
      this.nameField = new GuiTextField(0, this.fontRendererObj, 0, 0, Math.min(336, this.width - 24) - 32, 16);
      this.nameField.setMaxStringLength(16);
      this.nameField.setText(text);
      this.nameField.setFocused(false);
      this.openedAt = System.currentTimeMillis();
   }

   @Override
   public void onGuiClosed() {
      Keyboard.enableRepeatEvents(false);
   }

   @Override
   public void updateScreen() {
      this.nameField.updateCursorCounter();
      if (this.state == QuickBuyScreen.State.LOOKUP) {
         if (this.lookup != null && this.lookup.isDone()) {
            QuickBuyStats.Result now = this.lookup.getNow(null);
            this.lookup = null;
            this.finishLookup(now);
         } else if (System.currentTimeMillis() > this.lookupDeadline) {
            this.lookup = null;
            this.error("Player lookup timed out.");
         }
      }
   }

   private void startLookup() {
      String text = this.nameField.getText().trim();
      if (!text.matches("[A-Za-z0-9_]{1,16}")) {
         this.statusError = true;
         this.status = "Invalid IGN.";
      } else {
         this.state = QuickBuyScreen.State.LOOKUP;
         this.setLayout(Collections.emptyList());
         this.useLiveLayout = false;
         this.statusError = false;
         this.status = "Loading Quick Buy...";
         this.lookupDeadline = System.currentTimeMillis() + 25000L;
         this.lookup = QuickBuyStats.lookup(text, this.mc.thePlayer == null ? null : this.mc.thePlayer.getUniqueID());
      }
   }

   private void finishLookup(QuickBuyStats.Result result) {
      if (result == null) {
         this.error("Player lookup failed.");
      } else if (!result.source.isEmpty() || !result.fallback.isEmpty() || result.failure.isEmpty()) {
         List list = QuickBuyLayout.build(result.source, result.fallback, null);
         if (!QuickBuyLayout.isValid(list)) {
            this.error("Couldn't build 21 slots.");
         } else {
            this.nameField.setText(result.name);
            this.loadedName = result.name;
            this.setLayout(list);
            this.useLiveLayout = false;
            this.state = QuickBuyScreen.State.DONE;
            this.statusError = false;
            this.status = QuickBuyLayout.isValid(result.source) ? "Ready." : "Ready with fallbacks.";
         }
      } else if (result.failure.equals("IGN not found.")) {
         this.error(result.failure);
      } else {
         this.nameField.setText(result.name);
         this.loadedName = result.name;
         this.setLayout(Collections.emptyList());
         this.useLiveLayout = true;
         this.state = QuickBuyScreen.State.DONE;
         this.statusError = false;
         this.status = "Stats unavailable. Your in-game Quick Buy will be read on Apply.";
      }
   }

   private void error(String text) {
      this.state = QuickBuyScreen.State.ERROR;
      this.statusError = true;
      this.status = text == null ? "Something went wrong." : text;
   }

   private void setLayout(List<String> list) {
      this.layout = QuickBuyLayout.copy(list);
      ArrayList arrayList = new ArrayList(this.layout.size());

      for (String text : this.layout) {
         arrayList.add(QuickBuyItems.createStack(text));
      }

      this.stacks = Collections.unmodifiableList(arrayList);
   }

   private void nameEdited() {
      String text = this.nameField.getText().trim();
      if (!this.loadedName.isEmpty() && !text.equalsIgnoreCase(this.loadedName)) {
         this.setLayout(Collections.emptyList());
         this.useLiveLayout = false;
         this.state = QuickBuyScreen.State.IDLE;
         this.status = "";
         this.statusError = false;
         this.loadedName = "";
      }
   }

   @Override
   protected void keyTyped(char character, int index) {
      if (index == 1) {
         this.mc.displayGuiScreen(this.parent);
      } else if (index == 28 && this.nameField.isFocused()) {
         if (this.state != QuickBuyScreen.State.LOOKUP) {
            this.startLookup();
         }
      } else {
         if (this.nameField.isFocused() && this.nameField.textboxKeyTyped(character, index)) {
            this.nameEdited();
         }
      }
   }

   @Override
   protected void mouseClicked(int index, int index2, int index3) {
      if (index3 == 0) {
         this.nameField.mouseClicked(index, index2, index3);
         if (this.inside(this.fetchBounds, index, index2) && this.state != QuickBuyScreen.State.LOOKUP) {
            this.startLookup();
         } else if (this.inside(this.backBounds, index, index2)) {
            this.mc.displayGuiScreen(this.parent);
         } else if (this.hasPreview() && this.inside(this.applyBounds, index, index2) && this.canApply()) {
            this.start(false);
         } else if (this.hasPreview() && this.inside(this.larpBounds, index, index2) && this.canLarp()) {
            this.start(true);
         }
      }
   }

   private void start(boolean flag) {
      if (!this.opsec.startSetup(this.parent, this.nameField.getText().trim(), this.layout, flag)) {
         this.statusError = true;
         this.status = "Setup couldn't start.";
      }
   }

   @Override
   public void drawScreen(int index, int index2, float value) {
      drawRect(0, 0, this.width, this.height, -1206841071);
      float value2 = Math.min(1.0F, (float)(System.currentTimeMillis() - this.openedAt) / 230.0F);
      float value3 = 1.0F - (1.0F - value2) * (1.0F - value2) * (1.0F - value2);
      float value4 = 0.94F + value3 * 0.06F;
      int index3 = Math.min(336, this.width - 24);
      this.panelHeight = this.hasPreview() ? 206 : (this.state != QuickBuyScreen.State.LOOKUP && this.statusText().isEmpty() ? 74 : 96);
      this.left = (this.width - index3) / 2;
      this.top = (this.height - this.panelHeight) / 2;
      int index4 = this.top + this.panelHeight - 32;
      this.backBounds = new int[]{this.left + 12, index4, 60, 20};
      this.fetchBounds = new int[]{this.hasPreview() ? this.left + 80 : this.left + index3 - 72, index4, 60, 20};
      this.applyBounds = new int[]{this.left + index3 - 72, index4, 60, 20};
      this.larpBounds = new int[]{this.left + index3 - 140, index4, 60, 20};
      GlStateManager.pushMatrix();
      GlStateManager.translate(this.width / 2.0F, this.height / 2.0F, 0.0F);
      GlStateManager.scale(value4, value4, 1.0F);
      GlStateManager.translate(-this.width / 2.0F, -this.height / 2.0F, 0.0F);
      RenderUtils.drawRoundedRectangle(this.left - 1, this.top - 1, this.left + index3 + 1, this.top + this.panelHeight + 1, 10.0F, 1711276032);
      RenderUtils.drawRoundedRectangle(this.left, this.top, this.left + index3, this.top + this.panelHeight, 9.0F, -15066598);
      this.nameField.xPosition = this.left + 16;
      this.nameField.yPosition = this.top + 16;
      this.nameField.drawTextBox();
      if (this.nameField.getText().isEmpty() && !this.nameField.isFocused()) {
         this.fontRendererObj.drawString("Copy IGN", this.left + 20, this.top + 20, -10197916);
      }

      String text = "";
      if (this.hasPreview() && !this.layout.isEmpty()) {
         text = this.drawGrid(this.left, this.top + 45, index3, index, index2);
      }

      this.drawStatus(index3);
      this.drawButton("Back", this.backBounds, index, index2, true, false);
      this.drawButton(
         this.state == QuickBuyScreen.State.LOOKUP ? "..." : "Fetch", this.fetchBounds, index, index2, this.state != QuickBuyScreen.State.LOOKUP, true
      );
      if (this.hasPreview()) {
         this.drawButton("Larp", this.larpBounds, index, index2, this.canLarp(), false);
         this.drawButton("Apply", this.applyBounds, index, index2, this.canApply(), false);
      }

      GlStateManager.popMatrix();
      if (!text.isEmpty()) {
         this.drawHoveringText(Collections.singletonList(text), index, index2);
      }
   }

   private String drawGrid(int index, int index2, int index3, int index4, int index5) {
      int index6 = index + (index3 - 220) / 2;
      String text = "";

      for (int i = 0; i < 21 && i < this.stacks.size(); i++) {
         int index7 = index6 + i % 7 * 32;
         int index8 = index2 + i / 7 * 32;
         boolean flag = index4 >= index7 && index4 < index7 + 28 && index5 >= index8 && index5 < index8 + 28;
         RenderUtils.drawRoundedRectangle(index7, index8, index7 + 28, index8 + 28, 4.0F, flag ? -14408660 : -15460836);
         this.drawItem(this.stacks.get(i), index7 + 6, index8 + 6);
         if (flag) {
            text = QuickBuyItems.displayName(this.layout.get(i));
         }
      }

      return text;
   }

   private void drawItem(ItemStack itemStack, int index, int index2) {
      if (itemStack != null) {
         GlStateManager.enableDepth();
         RenderHelper.enableGUIStandardItemLighting();
         this.itemRender.renderItemAndEffectIntoGUI(itemStack, index, index2);
         this.itemRender.renderItemOverlayIntoGUI(this.fontRendererObj, itemStack, index, index2, null);
         RenderHelper.disableStandardItemLighting();
         GlStateManager.disableLighting();
         GlStateManager.disableDepth();
      }
   }

   private void drawStatus(int index) {
      String text = this.statusText();
      if (!text.isEmpty()) {
         text = this.fit(text, index - 28);
         int index2 = !this.statusError && this.opsec.canStartSetup() ? -6645094 : -34953;
         int index3 = this.hasPreview() ? (this.layout.isEmpty() ? this.top + 60 : this.top + 145) : this.top + 43;
         this.fontRendererObj.drawString(text, this.left + (index - this.fontRendererObj.getStringWidth(text)) / 2, index3, index2);
      }
   }

   private String statusText() {
      if (!this.opsec.canStartSetup()) {
         return "Please go to a Bed Wars lobby!";
      } else {
         Account account2 = this.opsec.account();
         if (account2 != null && account2.dirty()) {
            return "Restore required.";
         } else {
            return this.status == null ? "" : this.status;
         }
      }
   }

   private void drawButton(String text, int[] indexs, int index, int index2, boolean flag, boolean flag2) {
      boolean flag3 = flag && this.inside(indexs, index, index2);
      int index3 = !flag ? -15395045 : (flag2 ? (flag3 ? -15177134 : -15576513) : (flag3 ? -14408660 : -14803418));
      RenderUtils.drawRoundedRectangle(indexs[0], indexs[1], indexs[0] + indexs[2], indexs[1] + indexs[3], 7.0F, index3);
      int index4 = !flag ? -10197916 : (flag3 ? -986896 : -6645094);
      this.fontRendererObj
         .drawString(
            text,
            indexs[0] + (indexs[2] - this.fontRendererObj.getStringWidth(text)) / 2,
            indexs[1] + (indexs[3] - this.fontRendererObj.FONT_HEIGHT) / 2 + 1,
            index4
         );
   }

   private boolean hasPreview() {
      return this.state == QuickBuyScreen.State.DONE
         && !this.nameField.getText().trim().isEmpty()
         && (this.useLiveLayout || QuickBuyLayout.isValid(this.layout));
   }

   private boolean canApply() {
      return this.hasPreview() && this.opsec.canStartSetup();
   }

   private boolean canLarp() {
      return this.canApply() && !this.useLiveLayout && QuickBuyLayout.isValid(this.layout);
   }

   private boolean inside(int[] indexs, int index, int index2) {
      float value = 0.94F + 0.06F * Math.min(1.0F, (float)(System.currentTimeMillis() - this.openedAt) / 230.0F);
      float value2 = this.width / 2.0F + (index - this.width / 2.0F) / value;
      float value3 = this.height / 2.0F + (index2 - this.height / 2.0F) / value;
      return value2 >= indexs[0] && value2 < indexs[0] + indexs[2] && value3 >= indexs[1] && value3 < indexs[1] + indexs[3];
   }

   private String fit(String text, int index) {
      if (this.fontRendererObj.getStringWidth(text) <= index) {
         return text;
      }

      String text2 = text;

      while (!text2.isEmpty() && this.fontRendererObj.getStringWidth(text2 + "...") > index) {
         text2 = text2.substring(0, text2.length() - 1);
      }

      return text2 + "...";
   }

   private String ownName() {
      Minecraft minecraft = Minecraft.getMinecraft();
      return minecraft.getSession() != null && minecraft.getSession().getUsername() != null ? minecraft.getSession().getUsername() : "";
   }

   @Override
   public boolean doesGuiPauseGame() {
      return false;
   }

   private enum State {
      IDLE,
      LOOKUP,
      DONE,
      ERROR;
   }
}
