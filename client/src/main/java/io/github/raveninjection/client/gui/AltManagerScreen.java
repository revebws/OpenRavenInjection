package io.github.raveninjection.client.gui;

import io.github.raveninjection.client.alt.AccountLogin;
import io.github.raveninjection.client.alt.AccountType;
import io.github.raveninjection.client.alt.AltAccount;
import io.github.raveninjection.client.alt.AltAccounts;
import io.github.raveninjection.client.alt.BanHelper;
import io.github.raveninjection.client.alt.CookieAuth;
import io.github.raveninjection.client.alt.CookieStore;
import io.github.raveninjection.client.alt.CrackedAuth;
import io.github.raveninjection.client.alt.ModernFileChooser;
import io.github.raveninjection.client.alt.RefreshTokenAuth;
import io.github.raveninjection.client.alt.SessionManager;
import io.github.raveninjection.client.alt.TokenAuth;
import io.github.raveninjection.client.alt.UsernameGenerator;
import io.github.raveninjection.client.alt.MicrosoftAuth.AuthException;
import io.github.raveninjection.client.alt.MicrosoftAuth.BrowserLogin;
import io.github.raveninjection.client.alt.MicrosoftAuth.Result;
import io.github.raveninjection.client.render.GuiBatch;
import java.awt.Desktop;
import java.awt.Desktop.Action;
import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import keystrokesmod.module.impl.client.Gui;
import keystrokesmod.utility.PlayerSkinCache;
import keystrokesmod.utility.Theme;
import keystrokesmod.utility.font.FontManager;
import keystrokesmod.utility.font.RavenFontRenderer;
import keystrokesmod.utility.shader.RoundedUtils;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Session;
import org.lwjgl.Sys;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

public final class AltManagerScreen extends GuiScreen {
   private static final int ERROR_COLOR = -38037;
   private static final int WARN_COLOR = -18324;
   private static final int CLEAN_COLOR = -9839748;
   private static final float HEADER = 54.0F;
   private static final float ROW = 40.0F;
   private static final float GAP = 6.0F;
   private static final float FACE = 26.0F;
   private static final float BTN = 22.0F;
   private static final float SINGLE_FIELD = 22.0F;
   private static final float MULTI_FIELD = 56.0F;
   private final GuiScreen parent;
   private final GuiBatch shapes = new GuiBatch();
   private final AltTextArea multiInput = new AltTextArea();
   private RavenFontRenderer font;
   private RavenFontRenderer small;
   private RavenFontRenderer title;
   private GuiInputFont inputFont;
   private GuiTextField input;
   private GuiTheme palette;
   private int accent;
   private int accentEnd;
   private int card;
   private int hoverCard;
   private int activeCard;
   private int selectedCard;
   private int edge;
   private int raised;
   private int density = 1;
   private float left;
   private float top;
   private float panelW;
   private float panelH;
   private float footerH;
   private float listTop;
   private float listH;
   private float scroll;
   private float open;
   private float lastRise;
   private long openedAt;
   private AltManagerScreen.Mode mode = AltManagerScreen.Mode.NONE;
   private volatile boolean busy;
   private volatile String status = "";
   private volatile boolean statusError;
   private volatile BrowserLogin login;
   private volatile String loginUrl;
   private List<AltAccount> accounts = new ArrayList<>();
   private int selectedIndex = -1;
   private int lastClickedIndex = -1;
   private long lastClickTime;
   private ExecutorService executor;
   private CompletableFuture<?> activeTask;

   public AltManagerScreen(GuiScreen parent) {
      this.parent = parent;
   }

   @Override
   public void initGui() {
      Keyboard.enableRepeatEvents(true);
      SessionManager.captureLaunchSession();
      if (this.openedAt == 0L) {
         this.openedAt = System.nanoTime();
      }

      String family = Gui.getSelectedFontName();
      this.font = FontManager.getInterfaceRenderer(family, 1.05F);
      this.small = FontManager.getInterfaceRenderer(family, 0.88F);
      this.title = FontManager.getInterfaceRenderer(family, 1.5F);
      if (this.inputFont == null) {
         this.inputFont = new GuiInputFont(this.mc, this.font);
      } else {
         this.inputFont.setRenderer(this.font);
      }

      String singleText = this.input == null ? "" : this.input.getText();
      boolean singleFocused = this.input != null && this.input.isFocused();
      this.multiInput.setMaxLength(50000);
      this.geometry();
      this.input = new GuiTextField(
         0, this.inputFont, Math.round(this.left + 24.0F), 0, Math.max(10, Math.round(this.panelW - 48.0F)), this.font.getFontHeight()
      );
      this.input.setMaxStringLength(16);
      this.input.setEnableBackgroundDrawing(false);
      this.input.setText(singleText);
      this.input.setFocused(singleFocused);
      this.refresh();
   }

   private void geometry() {
      this.density = new ScaledResolution(this.mc).getScaleFactor();
      this.panelW = Math.min(460, this.width - 24);
      this.panelH = Math.min(350, this.height - 24);
      this.left = Math.round((this.width - this.panelW) / 2.0F);
      this.top = Math.round((this.height - this.panelH) / 2.0F);
      this.footerH = this.footerHeight();
      this.listTop = this.top + 54.0F;
      this.listH = Math.max(60.0F, this.panelH - 54.0F - this.footerH);
      this.multiInput.bounds(this.left + 16.0F, this.fieldY(), this.panelW - 32.0F, 56.0F);
   }

   private float footerHeight() {
      return switch (this.mode) {
         case COOKIE, TOKEN, REFRESH -> 114.0F;
         case OFFLINE -> 84.0F;
         default -> 58.0F;
      };
   }

   private void refresh() {
      this.accounts = AltAccounts.list();
      if (this.accounts.isEmpty()) {
         this.selectedIndex = -1;
      } else if (this.selectedIndex >= this.accounts.size()) {
         this.selectedIndex = this.accounts.size() - 1;
      }

      this.scroll = MathHelper.clamp_float(this.scroll, 0.0F, this.maxScroll());
   }

   private float maxScroll() {
      return this.accounts.isEmpty() ? 0.0F : Math.max(0.0F, this.accounts.size() * 46.0F - 6.0F - this.listH);
   }

   @Override
   public void onGuiClosed() {
      Keyboard.enableRepeatEvents(false);
      if (this.activeTask != null && !this.activeTask.isDone()) {
         this.activeTask.cancel(true);
      }

      BrowserLogin current = this.login;
      if (current != null) {
         current.close();
      }

      if (this.executor != null && !this.executor.isShutdown()) {
         this.executor.shutdownNow();
         this.executor = null;
      }
   }

   @Override
   public void updateScreen() {
      if (this.mode == AltManagerScreen.Mode.OFFLINE) {
         this.input.updateCursorCounter();
      } else if (this.isMultiLineMode()) {
         this.multiInput.updateCursorCounter();
      }
   }

   private ExecutorService ensureExecutor() {
      if (this.executor == null || this.executor.isShutdown()) {
         this.executor = Executors.newFixedThreadPool(4, r -> {
            Thread thread = new Thread(r, "Raven Alt Worker");
            thread.setDaemon(true);
            return thread;
         });
      }

      return this.executor;
   }

   private void theme() {
      Theme theme = Theme.selected();
      this.palette = theme.palette();
      this.accent = theme.firstColor();
      this.accentEnd = theme.secondColor();
      this.raised = this.palette.raised;
      this.card = GuiBatch.mix(this.palette.panel, this.palette.raised, 0.5F);
      this.hoverCard = GuiBatch.mix(this.card, this.palette.border, 0.4F);
      this.activeCard = GuiBatch.mix(this.card, this.accent, 0.2F);
      this.selectedCard = GuiBatch.mix(this.card, this.accent, 0.12F);
      this.edge = GuiBatch.mix(this.palette.background, this.palette.border, 0.42F);
   }

   private int fade(int color) {
      return Math.max(0, Math.min(255, Math.round((color >>> 24) * this.open))) << 24 | color & 16777215;
   }

   private float closeBox() {
      return this.left + this.panelW - 16.0F - 14.0F;
   }

   private float footerTop() {
      return this.top + this.panelH - this.footerH;
   }

   private float statusY() {
      return this.footerTop() + 6.0F;
   }

   private float fieldY() {
      return this.footerTop() + 20.0F;
   }

   private float buttonY() {
      return this.top + this.panelH - 12.0F - 22.0F;
   }

   private float removeX() {
      return this.left + this.panelW - 16.0F - 20.0F;
   }

   private float rowLoginX() {
      return this.removeX() - 46.0F;
   }

   private boolean isMultiLineMode() {
      return this.mode == AltManagerScreen.Mode.COOKIE || this.mode == AltManagerScreen.Mode.TOKEN || this.mode == AltManagerScreen.Mode.REFRESH;
   }

   private boolean isAdding() {
      return this.mode != AltManagerScreen.Mode.NONE;
   }

   @Override
   public void drawScreen(int mouseX, int mouseY, float partialTicks) {
      this.drawDefaultBackground();
      this.theme();
      this.geometry();
      float t = Math.min(1.0F, (float)(System.nanoTime() - this.openedAt) / 1.7E8F);
      this.open = 1.0F - (1.0F - t) * (1.0F - t);
      float rise = (1.0F - this.open) * 10.0F;
      this.lastRise = rise;
      int my = Math.round(mouseY - rise);
      GlStateManager.pushMatrix();
      GlStateManager.translate(0.0F, rise, 0.0F);
      Map<String, float[]> buttons = this.layout();
      AltManagerScreen.Chip chip = this.chip();
      float[] restoreBtn = this.restoreRect(chip);
      this.shapes.begin();
      this.shapes.opacity(this.open);
      this.shapes.shadow(this.left, this.top + 5.0F, this.panelW, this.panelH, 14.0F, 13.0F, 1711276032);
      this.shapes.frame(this.left, this.top, this.panelW, this.panelH, 14.0F, 1.0F, this.edge, this.palette.background);
      this.shapes
         .gradientBox(this.left + 18.0F, this.top + 38.0F, 30.0F, 2.0F, 1.0F, this.accent, GuiBatch.mix(this.accent, this.accentEnd, 0.5F), this.accentEnd);
      if (chip != null) {
         this.shapes.box(chip.x, chip.y, chip.w, chip.h, chip.h / 2.0F, this.raised);
      }

      if (restoreBtn != null) {
         boolean canRestore = this.canRestoreLaunch();
         boolean hoverRestore = canRestore && hit(mouseX, my, restoreBtn[0], restoreBtn[1], restoreBtn[2], restoreBtn[3]);
         this.shapes
            .frame(
               restoreBtn[0],
               restoreBtn[1],
               restoreBtn[2],
               restoreBtn[3],
               7.0F,
               1.0F,
               canRestore && hoverRestore ? this.accent : this.edge,
               hoverRestore ? GuiBatch.mix(this.raised, this.palette.border, 0.55F) : this.raised
            );
      }

      this.shapes.box(this.closeBox(), this.top + 16.0F, 14.0F, 14.0F, 4.0F, hit(mouseX, my, this.closeBox(), this.top + 16.0F, 14.0F, 14.0F) ? 822083583 : 0);
      this.shapes.solid(this.left + 16.0F, this.listTop - 1.0F, this.panelW - 32.0F, 1.0F, GuiBatch.mix(this.palette.background, this.palette.border, 0.3F));
      this.shapes.solid(this.left + 16.0F, this.footerTop(), this.panelW - 32.0F, 1.0F, GuiBatch.mix(this.palette.background, this.palette.border, 0.3F));
      if (this.mode == AltManagerScreen.Mode.OFFLINE) {
         this.shapes
            .frame(this.left + 16.0F, this.fieldY(), this.panelW - 32.0F, 22.0F, 7.0F, 1.0F, this.input.isFocused() ? this.accent : this.edge, this.card);
      } else if (this.isMultiLineMode()) {
         this.shapes
            .frame(this.left + 16.0F, this.fieldY(), this.panelW - 32.0F, 56.0F, 7.0F, 1.0F, this.multiInput.isFocused() ? this.accent : this.edge, this.card);
         this.multiInput.drawOverlay(this.shapes, this.font, GuiBatch.mix(this.card, this.accent, 0.35F), this.accent, this.open);
      }

      for (Entry<String, float[]> entry : buttons.entrySet()) {
         float[] b = entry.getValue();
         boolean hover = this.clickable(entry.getKey()) && hit(mouseX, my, b[0], b[1], b[2], b[3]);
         if (this.primary(entry.getKey())) {
            this.shapes
               .box(
                  b[0],
                  b[1],
                  b[2],
                  b[3],
                  7.0F,
                  hover ? GuiBatch.mix(this.accent, -1, 0.14F) : this.accent,
                  hover ? GuiBatch.mix(this.accentEnd, -1, 0.14F) : this.accentEnd
               );
         } else {
            this.shapes.box(b[0], b[1], b[2], b[3], 7.0F, hover ? GuiBatch.mix(this.raised, this.palette.border, 0.7F) : this.raised);
         }
      }

      this.shapes.end();
      this.beginListScissor(rise);
      this.drawListShapes(mouseX, my);
      this.drawListFaces();
      this.drawListText(mouseX, my);
      this.endListScissor();
      this.drawHeaderChipFace(chip);
      this.drawHeaderAndFooterText(buttons, chip, restoreBtn);
      GlStateManager.popMatrix();
   }

   private void beginListScissor(float rise) {
      int sx = Math.max(0, Math.round((this.left + 12.0F) * this.density));
      int sy = Math.max(0, this.mc.displayHeight - Math.round((this.listTop + this.listH + rise) * this.density));
      int sw = Math.max(1, Math.round((this.panelW - 24.0F) * this.density));
      int sh = Math.max(1, Math.round(this.listH * this.density));
      GL11.glEnable(3089);
      GL11.glScissor(sx, sy, sw, sh);
   }

   private void endListScissor() {
      GL11.glDisable(3089);
   }

   private void drawListShapes(int mouseX, int mouseY) {
      this.shapes.begin();
      this.shapes.opacity(this.open);
      float y = this.listTop - this.scroll;

      for (int i = 0; i < this.accounts.size(); i++) {
         AltAccount account = this.accounts.get(i);
         if (y + 40.0F >= this.listTop && y <= this.listTop + this.listH) {
            boolean hover = this.inList(mouseX, mouseY) && hit(mouseX, mouseY, this.left + 14.0F, y, this.panelW - 28.0F, 40.0F);
            boolean active = AltAccounts.active(account);
            boolean selected = i == this.selectedIndex;
            int fill = active ? this.activeCard : (hover ? this.hoverCard : (selected ? this.selectedCard : this.card));
            int border = selected ? this.accent : this.edge;
            if (selected) {
               this.shapes.frame(this.left + 14.0F, y, this.panelW - 28.0F, 40.0F, 9.0F, 1.0F, border, fill);
            } else {
               this.shapes.box(this.left + 14.0F, y, this.panelW - 28.0F, 40.0F, 9.0F, fill);
            }

            if (active) {
               this.shapes.box(this.left + 14.0F + 5.0F, y + 20.0F - 2.0F, 4.0F, 4.0F, 2.0F, this.accent, this.accentEnd);
            }

            if ((hover || selected) && !this.busy) {
               float lx = this.rowLoginX();
               float ly = y + 10.0F;
               boolean hoverLogin = hit(mouseX, mouseY, lx, ly, 40.0F, 20.0F);
               this.shapes.box(lx, ly, 40.0F, 20.0F, 6.0F, hoverLogin ? this.accent : 620756991, hoverLogin ? this.accentEnd : 620756991);
               float rx = this.removeX();
               float ry = y + 10.0F;
               this.shapes.box(rx, ry, 20.0F, 20.0F, 6.0F, hit(mouseX, mouseY, rx, ry, 20.0F, 20.0F) ? 1728015211 : 620756991);
            }
         }

         y += 46.0F;
      }

      float max = this.maxScroll();
      if (max > 0.0F) {
         float thumb = Math.max(28.0F, this.listH * this.listH / (this.listH + max));
         this.shapes
            .box(this.left + this.panelW - 10.0F, this.listTop, 3.0F, this.listH, 1.5F, GuiBatch.mix(this.palette.background, this.palette.border, 0.45F));
         this.shapes.box(this.left + this.panelW - 10.0F, this.listTop + (this.listH - thumb) * (this.scroll / max), 3.0F, thumb, 1.5F, this.accent);
      }

      this.shapes.end();
   }

   private void drawListFaces() {
      float x = this.left + 22.0F;
      float y = this.listTop - this.scroll;

      for (AltAccount account : this.accounts) {
         if (y + 40.0F >= this.listTop && y <= this.listTop + this.listH) {
            this.head(account.name, x, y + 7.0F, 26.0F, 7.0F);
         }

         y += 46.0F;
      }

      GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
   }

   private void drawListText(int mouseX, int mouseY) {
      GlStateManager.enableBlend();
      if (this.accounts.isEmpty()) {
         this.drawCenter(
            this.small, "No accounts yet - add one below.", this.left + this.panelW / 2.0F, this.listTop, this.listH, this.fade(this.palette.muted), false
         );
      } else {
         float y = this.listTop - this.scroll;

         for (int i = 0; i < this.accounts.size(); i++) {
            AltAccount account = this.accounts.get(i);
            if (y + 40.0F >= this.listTop && y <= this.listTop + this.listH) {
               boolean hover = this.inList(mouseX, mouseY) && hit(mouseX, mouseY, this.left + 14.0F, y, this.panelW - 28.0F, 40.0F);
               boolean selected = i == this.selectedIndex;
               boolean active = AltAccounts.active(account);
               float textX = this.left + 22.0F + 26.0F + 10.0F;
               float block = this.font.getFontHeight() + 3 + this.small.getFontHeight();
               float bt = y + (40.0F - block) / 2.0F;
               int nameColor = active ? this.accent : this.palette.text;
               String displayName = account.name != null && !account.name.isEmpty() ? account.name : "???";
               this.drawLeft(this.font, displayName, textX, bt, this.font.getFontHeight(), this.fade(nameColor), false);
               this.drawLeft(
                  this.small, account.label(), textX, bt + this.font.getFontHeight() + 3.0F, this.small.getFontHeight(), this.fade(this.palette.muted), false
               );
               String banLabel = BanHelper.formatShortStatus(account.unban);
               int banColor = BanHelper.isPermanent(account.unban) ? -38037 : (BanHelper.isBanned(account.unban) ? -18324 : -9839748);
               boolean showActions = (hover || selected) && !this.busy;
               float banRight = showActions ? this.rowLoginX() - 8.0F : this.left + this.panelW - 24.0F;
               float banX = banRight - this.small.getStringWidth(banLabel);
               this.drawLeft(this.small, banLabel, banX, y, 40.0F, this.fade(banColor), false);
               if (showActions) {
                  float lx = this.rowLoginX();
                  float ly = y + 10.0F;
                  boolean hoverLogin = hit(mouseX, mouseY, lx, ly, 40.0F, 20.0F);
                  this.drawCenter(this.small, "Login", lx + 20.0F, ly, 20.0F, this.fade(hoverLogin ? -1 : this.palette.text), hoverLogin);
                  this.drawCenter(this.small, "×", this.removeX() + 10.0F, y + 10.0F, 20.0F, this.fade(this.palette.text), false);
               }
            }

            y += 46.0F;
         }
      }
   }

   private void drawHeaderChipFace(AltManagerScreen.Chip chip) {
      if (chip != null) {
         this.head(chip.name, chip.x + 7.0F, chip.y + (chip.h - 18.0F) / 2.0F, 18.0F, 5.0F);
      }

      GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
   }

   private void drawHeaderAndFooterText(Map<String, float[]> buttons, AltManagerScreen.Chip chip, float[] restoreBtn) {
      GlStateManager.enableBlend();
      String headerTitle = "Alt Manager";
      this.drawLeft(this.title, headerTitle, this.left + 18.0F, this.top + 12.0F, 30.0F, this.fade(this.palette.text), false);
      this.drawLeft(
         this.small,
         "(" + this.accounts.size() + ")",
         this.left + 22.0F + this.title.getStringWidth(headerTitle),
         this.top + 16.0F,
         26.0F,
         this.fade(this.palette.muted),
         false
      );
      this.drawCenter(this.small, "×", this.closeBox() + 7.0F, this.top + 16.0F, 14.0F, this.fade(this.palette.muted), false);
      if (chip != null) {
         this.drawLeft(this.small, chip.name, chip.x + 7.0F + 18.0F + 7.0F, chip.y, chip.h, this.fade(this.palette.text), false);
      }

      if (restoreBtn != null) {
         boolean canRestore = this.canRestoreLaunch();
         this.drawCenter(
            this.small,
            "Restore",
            restoreBtn[0] + restoreBtn[2] / 2.0F,
            restoreBtn[1],
            restoreBtn[3],
            this.fade(canRestore ? this.palette.text : this.palette.muted),
            false
         );
      }

      String displayStatus = this.status;
      if (this.login != null && this.busy && !this.statusError && !displayStatus.isEmpty()) {
         int dots = (int)(System.currentTimeMillis() / 300L % 4L);
         displayStatus = displayStatus + ".".repeat(dots);
      }

      if (!displayStatus.isEmpty()) {
         String line = this.small.getStringWidth(displayStatus) > this.panelW - 36.0F ? this.trim(displayStatus, this.panelW - 36.0F) : displayStatus;
         this.drawLeft(
            this.small, line, this.left + 18.0F, this.statusY(), this.small.getFontHeight(), this.fade(this.statusError ? -38037 : this.palette.muted), false
         );
      } else if (this.isAdding()) {
         this.drawLeft(this.small, this.modeTitle(), this.left + 18.0F, this.statusY(), this.small.getFontHeight(), this.fade(this.palette.muted), false);
      }

      for (Entry<String, float[]> entry : buttons.entrySet()) {
         float[] b = entry.getValue();
         boolean on = this.clickable(entry.getKey());
         int color = !on ? this.palette.muted : (this.primary(entry.getKey()) ? -1 : this.palette.text);
         this.drawCenter(this.font, labelFor(entry.getKey()), b[0] + b[2] / 2.0F, b[1], b[3], this.fade(color), on && this.primary(entry.getKey()));
      }

      if (this.mode == AltManagerScreen.Mode.OFFLINE) {
         this.input.xPosition = Math.round(this.left + 24.0F);
         this.input.yPosition = Math.round(this.fieldY() + (22.0F - this.font.getFontHeight()) / 2.0F);
         if (this.input.getText().isEmpty() && !this.input.isFocused()) {
            this.drawLeft(this.small, "Username (3-16 characters)", this.left + 24.0F, this.fieldY(), 22.0F, this.fade(this.palette.muted), false);
         } else {
            this.input.drawTextBox();
         }
      } else if (this.isMultiLineMode()) {
         this.multiInput.drawText(this.font, this.small, this.placeholder(), this.fade(this.palette.text), this.fade(this.palette.muted));
      }
   }

   private AltManagerScreen.Chip chip() {
      Session session = SessionManager.get();
      if (session == null) {
         return null;
      }

      String name = session.getUsername();
      float h = 22.0F;
      float headW = 18.0F;
      float maxW = this.panelW * 0.34F;
      float w = Math.min(maxW, 7.0F + headW + 7.0F + this.small.getStringWidth(name) + 10.0F);
      float x = this.closeBox() - 8.0F - w;
      float yy = this.top + 12.0F;
      return new AltManagerScreen.Chip(x, yy, w, h, name);
   }

   private float[] restoreRect(AltManagerScreen.Chip chip) {
      if (SessionManager.getLaunchSession() == null) {
         return null;
      }

      float w = Math.max(52, this.small.getStringWidth("Restore") + 14);
      float anchor = chip == null ? this.closeBox() - 8.0F : chip.x - 6.0F;
      return new float[]{anchor - w, this.top + 12.0F, w, 22.0F};
   }

   private boolean canRestoreLaunch() {
      return !this.busy && SessionManager.getLaunchSession() != null && !SessionManager.isUsingLaunchSession();
   }

   private void head(String name, float x, float y, float size, float radius) {
      ResourceLocation skin = PlayerSkinCache.getSkin(name, null);
      if (skin != null) {
         GlStateManager.enableBlend();
         GlStateManager.color(1.0F, 1.0F, 1.0F, this.open);
         this.mc.getTextureManager().bindTexture(skin);
         RoundedUtils.drawRoundTexturedUV(x, y, size, size, radius, this.density, 0.125F, 0.125F, 0.25F, 0.25F, 1.0F, 1.0F, 1.0F, this.open);
         this.mc.getTextureManager().bindTexture(skin);
         RoundedUtils.drawRoundTexturedUV(x, y, size, size, radius, this.density, 0.625F, 0.125F, 0.75F, 0.25F, 1.0F, 1.0F, 1.0F, this.open);
      }
   }

   private void drawLeft(RavenFontRenderer f, String s, float x, float boxTop, float boxH, int color, boolean shadow) {
      float ty = boxTop + (boxH - f.getFontHeight()) * 0.5F;
      if (shadow) {
         f.drawStringWithShadow(s, x, ty, color);
      } else {
         f.drawString(s, x, ty, color);
      }
   }

   private void drawCenter(RavenFontRenderer f, String s, float cx, float boxTop, float boxH, int color, boolean shadow) {
      this.drawLeft(f, s, cx - f.getStringWidth(s) / 2.0F, boxTop, boxH, color, shadow);
   }

   private boolean clickable(String id) {
      return !this.busy || id.equals("cancel") || id.equals("copy") || id.equals("open_link");
   }

   private Map<String, float[]> layout() {
      Map<String, float[]> buttons = new LinkedHashMap<>();
      float y = this.buttonY();
      float right = this.left + this.panelW - 16.0F;
      if (this.login != null) {
         float w = (this.panelW - 32.0F - 16.0F) / 3.0F;
         buttons.put("open_link", new float[]{this.left + 16.0F, y, w, 22.0F});
         buttons.put("copy", new float[]{this.left + 24.0F + w, y, w, 22.0F});
         buttons.put("cancel", new float[]{this.left + 32.0F + w * 2.0F, y, w, 22.0F});
         return buttons;
      }

      switch (this.mode) {
         case COOKIE:
            buttons.put("browse", new float[]{this.left + 16.0F, y, 86.0F, 22.0F});
            buttons.put("cancel", new float[]{right - 64.0F, y, 64.0F, 22.0F});
            buttons.put("add", new float[]{right - 64.0F - 8.0F - 64.0F, y, 64.0F, 22.0F});
            break;
         case TOKEN:
         case REFRESH:
            buttons.put("cancel", new float[]{right - 64.0F, y, 64.0F, 22.0F});
            buttons.put("add", new float[]{right - 64.0F - 8.0F - 78.0F, y, 78.0F, 22.0F});
            break;
         case OFFLINE:
            buttons.put("random", new float[]{this.left + 16.0F, y, 76.0F, 22.0F});
            buttons.put("cancel", new float[]{right - 64.0F, y, 64.0F, 22.0F});
            buttons.put("add", new float[]{right - 64.0F - 8.0F - 64.0F, y, 64.0F, 22.0F});
            break;
         default:
            float gap = 6.0F;
            float w = (this.panelW - 32.0F - 4.0F * gap) / 5.0F;
            buttons.put("ms", new float[]{this.left + 16.0F, y, w, 22.0F});
            buttons.put("cookie", new float[]{this.left + 16.0F + (w + gap), y, w, 22.0F});
            buttons.put("token", new float[]{this.left + 16.0F + (w + gap) * 2.0F, y, w, 22.0F});
            buttons.put("refresh", new float[]{this.left + 16.0F + (w + gap) * 3.0F, y, w, 22.0F});
            buttons.put("offline", new float[]{this.left + 16.0F + (w + gap) * 4.0F, y, w, 22.0F});
      }

      return buttons;
   }

   private static String labelFor(String id) {
      return switch (id) {
         case "ms" -> "Microsoft";
         case "cookie" -> "Cookie";
         case "token" -> "Token";
         case "refresh" -> "Refresh";
         case "offline" -> "Offline";
         case "random" -> "Random";
         case "browse" -> "Browse File";
         case "add" -> "Add";
         case "cancel" -> "Cancel";
         case "open_link" -> "Open Link";
         case "copy" -> "Copy Link";
         default -> id;
      };
   }

   private boolean primary(String id) {
      return id.equals("ms") || id.equals("add") || id.equals("open_link");
   }

   private String modeTitle() {
      return switch (this.mode) {
         case COOKIE -> "Cookie Import (file path or pasted JSON / Netscape cookies)";
         case TOKEN -> "Access Token(s) (Ctrl+Enter to submit)";
         case REFRESH -> "Microsoft Refresh Token(s) (Ctrl+Enter to submit)";
         case OFFLINE -> "Offline / Cracked Account";
         default -> "";
      };
   }

   private String placeholder() {
      return switch (this.mode) {
         case COOKIE -> "Paste cookies or path, or click Browse File";
         case TOKEN -> "Paste MC access token(s) or token|name|uuid";
         case REFRESH -> "Paste Microsoft refresh token(s) (M.C...)";
         default -> "";
      };
   }

   private String trim(String text, float widthLimit) {
      String result = text;

      while (result.length() > 1 && this.small.getStringWidth(result + "...") > widthLimit) {
         result = result.substring(0, result.length() - 1);
      }

      return result + "...";
   }

   private boolean inList(int x, int y) {
      return hit(x, y, this.left + 14.0F, this.listTop, this.panelW - 28.0F, this.listH);
   }

   private static boolean hit(int x, int y, float bx, float by, float bw, float bh) {
      return x >= bx && x < bx + bw && y >= by && y < by + bh;
   }

   private void openMode(AltManagerScreen.Mode next) {
      this.mode = next;
      this.input.setText("");
      this.input.setFocused(next == AltManagerScreen.Mode.OFFLINE);
      this.multiInput.setText("");
      this.multiInput.setFocused(next == AltManagerScreen.Mode.COOKIE || next == AltManagerScreen.Mode.TOKEN || next == AltManagerScreen.Mode.REFRESH);
      this.status = "";
      this.statusError = false;
      this.geometry();
   }

   @Override
   protected void mouseClicked(int mouseX, int mouseY, int button) {
      if (button == 0) {
         int my = Math.round(mouseY - this.lastRise);
         if (hit(mouseX, my, this.closeBox(), this.top + 16.0F, 14.0F, 14.0F)) {
            this.mc.displayGuiScreen(this.parent);
         } else {
            AltManagerScreen.Chip chip = this.chip();
            float[] restoreBtn = this.restoreRect(chip);
            if (restoreBtn != null && hit(mouseX, my, restoreBtn[0], restoreBtn[1], restoreBtn[2], restoreBtn[3])) {
               if (this.canRestoreLaunch() && this.ensureMenu() && SessionManager.restoreLaunchSession()) {
                  Session current = SessionManager.get();
                  this.show("Restored launch session (" + (current != null ? current.getUsername() : "") + ").", false);
                  this.refresh();
               }
            } else {
               if (this.mode == AltManagerScreen.Mode.OFFLINE) {
                  this.input.mouseClicked(mouseX, my, button);
               } else if (this.isMultiLineMode()) {
                  this.multiInput.mouseClicked(mouseX, my, button);
               }

               Map<String, float[]> buttons = this.layout();

               for (Entry<String, float[]> entry : buttons.entrySet()) {
                  float[] b = entry.getValue();
                  if (hit(mouseX, my, b[0], b[1], b[2], b[3]) && this.clickable(entry.getKey())) {
                     this.onButton(entry.getKey());
                     return;
                  }
               }

               if (!this.busy && this.inList(mouseX, my)) {
                  float y = this.listTop - this.scroll;

                  for (int i = 0; i < this.accounts.size(); i++) {
                     AltAccount account = this.accounts.get(i);
                     if (hit(mouseX, my, this.left + 14.0F, y, this.panelW - 28.0F, 40.0F)) {
                        float rx = this.removeX();
                        float ry = y + 10.0F;
                        if (hit(mouseX, my, rx, ry, 20.0F, 20.0F)) {
                           AltAccounts.remove(account);
                           this.refresh();
                           this.show("Removed " + account.name + ".", false);
                           return;
                        }

                        float lx = this.rowLoginX();
                        float ly = y + 10.0F;
                        if (hit(mouseX, my, lx, ly, 40.0F, 20.0F)) {
                           this.selectedIndex = i;
                           this.loginAccount(account);
                           return;
                        }

                        long now = System.currentTimeMillis();
                        boolean doubleClick = i == this.lastClickedIndex && now - this.lastClickTime <= 350L;
                        this.selectedIndex = i;
                        this.lastClickedIndex = i;
                        this.lastClickTime = now;
                        if (doubleClick) {
                           this.loginAccount(account);
                        }

                        return;
                     }

                     y += 46.0F;
                  }
               }
            }
         }
      }
   }

   private void onButton(String id) {
      switch (id) {
         case "ms":
            this.startMicrosoftLogin();
            break;
         case "cookie":
            this.openMode(AltManagerScreen.Mode.COOKIE);
            break;
         case "token":
            this.openMode(AltManagerScreen.Mode.TOKEN);
            break;
         case "refresh":
            this.openMode(AltManagerScreen.Mode.REFRESH);
            break;
         case "offline":
            this.openMode(AltManagerScreen.Mode.OFFLINE);
            break;
         case "random":
            this.generateRandomUsername();
            break;
         case "browse":
            this.browseCookieFile();
            break;
         case "add":
            this.submit();
            break;
         case "open_link":
            if (this.loginUrl != null) {
               browse(this.loginUrl);
               this.show("Complete the login in your browser", false);
            }
            break;
         case "copy":
            if (this.loginUrl != null) {
               GuiScreen.setClipboardString(this.loginUrl);
               this.show("Sign-in link copied. Paste it into your browser.", false);
            }
            break;
         case "cancel":
            this.cancel();
      }
   }

   private void cancel() {
      BrowserLogin current = this.login;
      if (current != null) {
         current.close();
         this.login = null;
         this.loginUrl = null;
         this.busy = false;
         this.show("Sign-in cancelled.", false);
      } else {
         this.openMode(AltManagerScreen.Mode.NONE);
         this.input.setFocused(false);
         this.multiInput.setFocused(false);
      }
   }

   private void submit() {
      switch (this.mode) {
         case COOKIE:
            this.addCookie();
            break;
         case TOKEN:
            this.addTokens();
            break;
         case REFRESH:
            this.addRefreshTokens();
            break;
         case OFFLINE:
            this.addOffline();
      }
   }

   @Override
   public void handleMouseInput() {
      super.handleMouseInput();
      int wheel = Mouse.getEventDWheel();
      if (wheel != 0) {
         ScaledResolution resolution = new ScaledResolution(this.mc);
         int mx = Mouse.getEventX() * resolution.getScaledWidth() / Math.max(1, this.mc.displayWidth);
         int my = resolution.getScaledHeight() - Mouse.getEventY() * resolution.getScaledHeight() / Math.max(1, this.mc.displayHeight) - 1;
         if (this.isMultiLineMode() && this.multiInput.hit(mx, Math.round(my - this.lastRise))) {
            this.multiInput.scroll(wheel, this.font);
         } else {
            this.scroll = MathHelper.clamp_float(this.scroll - Math.signum(wheel) * 46.0F, 0.0F, this.maxScroll());
         }
      }
   }

   @Override
   protected void keyTyped(char character, int key) {
      if (key == 1) {
         if (!this.isAdding() && this.login == null) {
            this.mc.displayGuiScreen(this.parent);
         } else {
            this.cancel();
         }
      } else {
         if (this.isAdding()) {
            if (this.busy) {
               return;
            }

            if (this.mode == AltManagerScreen.Mode.OFFLINE) {
               if (key != 28 && key != 156) {
                  this.input.textboxKeyTyped(character, key);
                  return;
               }

               this.submit();
               return;
            }

            if (this.isMultiLineMode()) {
               if ((key == 28 || key == 156) && GuiScreen.isCtrlKeyDown()) {
                  this.submit();
                  return;
               }

               this.multiInput.keyTyped(character, key, this.font);
               return;
            }
         }

         if (!this.busy) {
            switch (key) {
               case 28:
               case 156:
                  if (this.selectedIndex >= 0 && this.selectedIndex < this.accounts.size()) {
                     this.loginAccount(this.accounts.get(this.selectedIndex));
                  }
                  break;
               case 200:
                  if (this.selectedIndex > 0) {
                     if (GuiScreen.isCtrlKeyDown() && AltAccounts.swap(this.selectedIndex, this.selectedIndex - 1)) {
                        this.refresh();
                     }

                     this.selectedIndex--;
                     this.ensureSelectedVisible();
                  }
                  break;
               case 208:
                  if (this.selectedIndex < this.accounts.size() - 1) {
                     if (this.selectedIndex >= 0 && GuiScreen.isCtrlKeyDown() && AltAccounts.swap(this.selectedIndex, this.selectedIndex + 1)) {
                        this.refresh();
                     }

                     this.selectedIndex++;
                     this.ensureSelectedVisible();
                  }
                  break;
               case 211:
                  if (this.selectedIndex >= 0 && this.selectedIndex < this.accounts.size()) {
                     String removed = this.accounts.get(this.selectedIndex).name;
                     AltAccounts.removeAt(this.selectedIndex);
                     this.refresh();
                     this.show("Removed " + removed + ".", false);
                  }
                  break;
               default:
                  if (GuiScreen.isKeyComboCtrlC(key) && this.selectedIndex >= 0 && this.selectedIndex < this.accounts.size()) {
                     String username = this.accounts.get(this.selectedIndex).name;
                     GuiScreen.setClipboardString(username);
                     this.show("Copied " + username + " to clipboard.", false);
                  }
            }
         }
      }
   }

   private void ensureSelectedVisible() {
      if (this.selectedIndex >= 0) {
         float rowTop = this.selectedIndex * 46.0F;
         float rowBottom = rowTop + 40.0F;
         if (rowTop < this.scroll) {
            this.scroll = rowTop;
         } else if (rowBottom > this.scroll + this.listH) {
            this.scroll = Math.max(0.0F, rowBottom - this.listH);
         }

         this.scroll = MathHelper.clamp_float(this.scroll, 0.0F, this.maxScroll());
      }
   }

   private boolean ensureMenu() {
      if (this.mc.theWorld == null) {
         return true;
      }

      this.show("Leave the world before switching accounts.", true);
      return false;
   }

   private void generateRandomUsername() {
      CompletableFuture.supplyAsync(UsernameGenerator::generate, this.ensureExecutor()).thenAccept(generated -> this.mc.addScheduledTask(() -> {
         if (this.mode == AltManagerScreen.Mode.OFFLINE && generated != null) {
            this.input.setText(generated);
            this.input.setFocused(true);
         }
      }));
   }

   private void addOffline() {
      String name = this.input.getText().trim();
      if (!AltAccounts.validOfflineName(name)) {
         this.show("Use 3-16 letters, numbers or underscores.", true);
      } else if (this.ensureMenu()) {
         AltAccount added = CrackedAuth.login(name);
         if (added == null) {
            this.show("Failed to set offline account.", true);
         } else {
            this.openMode(AltManagerScreen.Mode.NONE);
            this.refresh();
            this.selectedIndex = this.accounts.indexOf(added);
            this.show("Signed in as " + added.name + " (offline).", false);
         }
      }
   }

   private void browseCookieFile() {
      this.show("Opening file picker...", false);
      ModernFileChooser.showOpenDialog(
         "Select Cookie File",
         new File(System.getProperty("user.home"), "Downloads"),
         "Cookie / text files (*.txt, *.json, *.cookies)",
         new String[]{"txt", "json", "cookies"},
         selectedFile -> {
            if (this.mode != AltManagerScreen.Mode.COOKIE) {
               this.openMode(AltManagerScreen.Mode.COOKIE);
            }

            this.multiInput.setText(selectedFile.getAbsolutePath());
            this.show("Reading cookie file...", false);
            this.addCookie();
         },
         () -> this.show("File selection canceled.", false)
      );
   }

   private void addCookie() {
      String raw = this.multiInput.getText().trim();
      if (raw.isEmpty()) {
         this.show("Choose a cookie file or paste cookies first.", true);
      } else if (this.ensureMenu()) {
         this.busy = true;
         this.show("Reading cookies...", false);
         this.activeTask = CompletableFuture.runAsync(() -> {
            try {
               CookieStore store = resolveCookieInput(raw);
               AltAccount result = CookieAuth.authenticate(store, msgx -> this.mc.addScheduledTask(() -> this.show(msgx, false)));
               this.mc.addScheduledTask(() -> {
                  this.busy = false;
                  if (this.mc.theWorld != null) {
                     this.show("Leave the world before switching accounts.", true);
                  } else {
                     SessionManager.set(new Session(result.name, result.uuid, result.accessToken, "mojang"));
                     AltAccount saved = AltAccounts.upsert(AccountType.COOKIE, result.name, result.uuid, result.accessToken, result.refreshToken, null);
                     this.openMode(AltManagerScreen.Mode.NONE);
                     this.refresh();
                     this.selectedIndex = this.accounts.indexOf(saved);
                     this.show("Signed in as " + saved.name + " (Cookie).", false);
                  }
               });
            } catch (Exception failure) {
               String msg = failure.getMessage() == null ? failure.getClass().getSimpleName() : failure.getMessage();
               this.mc.addScheduledTask(() -> {
                  this.busy = false;
                  this.show(msg, true);
               });
            }
         }, this.ensureExecutor());
      }
   }

   private static CookieStore resolveCookieInput(String raw) throws Exception {
      String trimmed = raw.trim();
      if (trimmed.startsWith("\"") && trimmed.endsWith("\"") || trimmed.startsWith("'") && trimmed.endsWith("'")) {
         trimmed = trimmed.substring(1, trimmed.length() - 1).trim();
      }

      if (!trimmed.contains("\n") && !trimmed.contains("\r")) {
         try {
            Path candidate = Paths.get(trimmed);
            if (Files.isRegularFile(candidate)) {
               return CookieAuth.parseFile(candidate);
            }
         } catch (Exception exception) {
         }
      }

      CookieStore parsed = CookieAuth.parseText(trimmed);
      if (parsed.isEmpty()) {
         throw new AuthException("No valid Microsoft cookies found.");
      } else {
         return parsed;
      }
   }

   private void addTokens() {
      String raw = this.multiInput.getText().trim();
      if (raw.isEmpty()) {
         this.show("Paste at least one Minecraft access token.", true);
      } else {
         List<io.github.raveninjection.client.alt.TokenAuth.Entry> entries = TokenAuth.extractEntries(raw);
         if (entries.isEmpty()) {
            this.show("No valid access tokens found.", true);
         } else if (entries.size() != 1 || this.ensureMenu()) {
            this.busy = true;
            this.show("Verifying " + entries.size() + " token(s)...", false);
            ExecutorService pool = this.ensureExecutor();
            AtomicInteger succeeded = new AtomicInteger();
            AtomicInteger failed = new AtomicInteger();
            List<AltAccount> created = new ArrayList<>();
            List<String> lastError = new ArrayList<>();
            List<CompletableFuture<Void>> futures = new ArrayList<>();

            for (io.github.raveninjection.client.alt.TokenAuth.Entry entry : entries) {
               CompletableFuture<Void> job = CompletableFuture.runAsync(() -> {
                  try {
                     AltAccount account = TokenAuth.authenticate(entry, null);
                     synchronized (created) {
                        AltAccount saved = AltAccounts.upsert(AccountType.TOKEN, account.name, account.uuid, account.accessToken, null, null);
                        created.add(saved);
                     }

                     succeeded.incrementAndGet();
                  } catch (Exception exception) {
                     Exception failure = exception;
                     failed.incrementAndGet();
                     synchronized (lastError) {
                        if (lastError.isEmpty()) {
                           lastError.add(failure.getMessage());
                        }
                     }
                  }
               }, pool);
               futures.add(job);
            }

            this.activeTask = CompletableFuture.allOf(futures.toArray(new CompletableFuture[0])).thenRun(() -> this.mc.addScheduledTask(() -> {
               this.busy = false;
               this.refresh();
               if (succeeded.get() == 1 && created.size() == 1 && this.mc.theWorld == null) {
                  AltAccount single = created.get(0);
                  SessionManager.set(new Session(single.name, single.uuid, single.accessToken, "mojang"));
                  this.selectedIndex = this.accounts.indexOf(single);
                  this.openMode(AltManagerScreen.Mode.NONE);
                  this.show("Signed in as " + single.name + " (Token).", false);
               } else {
                  if (succeeded.get() > 0) {
                     this.openMode(AltManagerScreen.Mode.NONE);
                  }

                  if (succeeded.get() > 0 && failed.get() == 0) {
                     this.show("Added " + succeeded.get() + " token account(s).", false);
                  } else if (succeeded.get() == 0) {
                     String reason = lastError.isEmpty() ? "Failed to verify token(s)." : lastError.get(0);
                     this.show(reason, true);
                  } else {
                     this.show("Added " + succeeded.get() + ", failed " + failed.get() + " token(s).", true);
                  }
               }
            }));
         }
      }
   }

   private void addRefreshTokens() {
      String raw = this.multiInput.getText().trim();
      if (raw.isEmpty()) {
         this.show("Paste at least one Microsoft refresh token.", true);
      } else {
         List<String> tokens = RefreshTokenAuth.extractRefreshTokens(raw);
         if (tokens.isEmpty()) {
            this.show("No valid Microsoft refresh tokens found.", true);
         } else if (tokens.size() != 1 || this.ensureMenu()) {
            this.busy = true;
            this.show("Refreshing " + tokens.size() + " account(s)...", false);
            ExecutorService pool = this.ensureExecutor();
            AtomicInteger succeeded = new AtomicInteger();
            AtomicInteger failed = new AtomicInteger();
            List<AltAccount> created = new ArrayList<>();
            List<String> lastError = new ArrayList<>();
            List<CompletableFuture<Void>> futures = new ArrayList<>();

            for (String refreshToken : tokens) {
               CompletableFuture<Void> job = CompletableFuture.runAsync(
                  () -> {
                     try {
                        AltAccount account = RefreshTokenAuth.authenticate(refreshToken, null);
                        synchronized (created) {
                           AltAccount saved = AltAccounts.upsert(
                              AccountType.REFRESH, account.name, account.uuid, account.accessToken, account.refreshToken, account.oauthClientId
                           );
                           created.add(saved);
                        }

                        succeeded.incrementAndGet();
                     } catch (Exception exception) {
                        Exception failure = exception;
                        failed.incrementAndGet();
                        synchronized (lastError) {
                           if (lastError.isEmpty()) {
                              lastError.add(failure.getMessage());
                           }
                        }
                     }
                  },
                  pool
               );
               futures.add(job);
            }

            this.activeTask = CompletableFuture.allOf(futures.toArray(new CompletableFuture[0])).thenRun(() -> this.mc.addScheduledTask(() -> {
               this.busy = false;
               this.refresh();
               if (succeeded.get() == 1 && created.size() == 1 && this.mc.theWorld == null) {
                  AltAccount single = created.get(0);
                  SessionManager.set(new Session(single.name, single.uuid, single.accessToken, "mojang"));
                  this.selectedIndex = this.accounts.indexOf(single);
                  this.openMode(AltManagerScreen.Mode.NONE);
                  this.show("Signed in as " + single.name + " (Refresh).", false);
               } else {
                  if (succeeded.get() > 0) {
                     this.openMode(AltManagerScreen.Mode.NONE);
                  }

                  if (succeeded.get() > 0 && failed.get() == 0) {
                     this.show("Added " + succeeded.get() + " refresh account(s).", false);
                  } else if (succeeded.get() == 0) {
                     String reason = lastError.isEmpty() ? "Failed to log in with refresh token(s)." : lastError.get(0);
                     this.show(reason, true);
                  } else {
                     this.show("Added " + succeeded.get() + ", failed " + failed.get() + " account(s).", true);
                  }
               }
            }));
         }
      }
   }

   private void loginAccount(AltAccount account) {
      if (!this.busy && account != null && this.ensureMenu()) {
         if (account.isOffline()) {
            try {
               AltAccount updated = AccountLogin.login(account, null);
               this.refresh();
               this.selectedIndex = this.accounts.indexOf(updated);
               this.show("Signed in as " + updated.name + " (offline).", false);
            } catch (Exception failure) {
               this.show(failure.getMessage(), true);
            }
         } else {
            this.busy = true;
            this.show("Signing in as " + account.name + "...", false);
            this.activeTask = CompletableFuture.runAsync(() -> {
               try {
                  AltAccount updated = AccountLogin.login(account, msgx -> this.mc.addScheduledTask(() -> this.show(msgx, false)));
                  this.mc.addScheduledTask(() -> {
                     this.busy = false;
                     this.refresh();
                     this.selectedIndex = this.accounts.indexOf(updated);
                     this.show("Signed in as " + updated.name + ".", false);
                  });
               } catch (Exception failure) {
                  String msg = failure.getMessage() == null ? failure.getClass().getSimpleName() : failure.getMessage();
                  this.mc.addScheduledTask(() -> {
                     this.busy = false;
                     this.show(msg, true);
                  });
               }
            }, this.ensureExecutor());
         }
      }
   }

   private void startMicrosoftLogin() {
      if (this.ensureMenu()) {
         BrowserLogin started;
         try {
            started = new BrowserLogin();
         } catch (IOException failure) {
            this.show("Could not start Microsoft sign-in: " + failure.getMessage(), true);
            return;
         }

         this.openMode(AltManagerScreen.Mode.NONE);
         this.login = started;
         this.loginUrl = started.url;
         this.busy = true;
         this.show(browse(started.url) ? "Finish signing in to Microsoft in your browser" : "Copy the sign-in link and open it in your browser", false);
         this.activeTask = CompletableFuture.runAsync(
            () -> {
               try {
                  Result result = started.await(msgx -> this.mc.addScheduledTask(() -> this.show(msgx, false)));
                  this.mc
                     .addScheduledTask(
                        () -> {
                           this.busy = false;
                           this.login = null;
                           this.loginUrl = null;
                           if (this.mc.theWorld != null) {
                              this.show("Leave the world before switching accounts.", true);
                           } else {
                              SessionManager.set(new Session(result.name(), result.uuid(), result.accessToken(), "mojang"));
                              AltAccount saved = AltAccounts.upsert(
                                 AccountType.MICROSOFT, result.name(), result.uuid(), result.accessToken(), result.refreshToken(), result.oauthClientId()
                              );
                              this.refresh();
                              this.selectedIndex = this.accounts.indexOf(saved);
                              this.show("Signed in as " + saved.name + ".", false);
                           }
                        }
                     );
               } catch (Exception failure) {
                  String msg = failure.getMessage() == null ? failure.getClass().getSimpleName() : failure.getMessage();
                  this.mc.addScheduledTask(() -> {
                     this.busy = false;
                     if (this.login == started) {
                        this.login = null;
                        this.loginUrl = null;
                     }

                     this.show(msg, true);
                  });
               } finally {
                  started.close();
               }
            },
            this.ensureExecutor()
         );
      }
   }

   private void show(String message, boolean error) {
      this.status = message == null ? "" : message;
      this.statusError = error;
   }

   private static boolean browse(String url) {
      try {
         if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Action.BROWSE)) {
            Desktop.getDesktop().browse(new URI(url));
            return true;
         }
      } catch (Exception exception) {
      }

      try {
         Sys.openURL(url);
         return true;
      } catch (Throwable exception2) {
         return false;
      }
   }

   @Override
   public boolean doesGuiPauseGame() {
      return false;
   }

   private record Chip(float x, float y, float w, float h, String name) {
   }

   private enum Mode {
      NONE,
      COOKIE,
      TOKEN,
      REFRESH,
      OFFLINE;
   }
}
