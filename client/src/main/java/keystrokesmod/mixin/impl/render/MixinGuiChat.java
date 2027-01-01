package keystrokesmod.mixin.impl.render;

import keystrokesmod.Raven;
import keystrokesmod.clickgui.animation.ScrollOffsetAnimation;
import keystrokesmod.lazify.LazifyClient;
import keystrokesmod.module.impl.client.Gui;
import keystrokesmod.utility.RenderUtils;
import net.minecraft.client.gui.GuiChat;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import org.lwjgl.input.Mouse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GuiChat.class)
public abstract class MixinGuiChat extends GuiScreen {
   private static final int MAX_PREVIEW_ROWS = 6;
   private static final long PREVIEW_SCROLL_DURATION_MS = 200L;
   @Unique
   private String[] raven$commandCompletions = new String[0];
   @Unique
   private int raven$commandCompletionIndex = -1;
   @Unique
   private final ScrollOffsetAnimation raven$previewScrollAnim = new ScrollOffsetAnimation(200L);
   @Unique
   private String raven$previewScrollInput = "";
   @Shadow
   protected GuiTextField inputField;
   @Shadow
   private boolean waitingOnAutocomplete;

   @Shadow
   public abstract void onAutocompleteResponse(String[] texts);

   @Inject(method = "keyTyped", at = @At("RETURN"))
   private void updateLength(CallbackInfo callbackInfo) {
      if (Raven.commandManager != null && Raven.commandManager.isCommand(this.inputField.getText())) {
         this.inputField.setMaxStringLength(256);
      } else {
         this.inputField.setMaxStringLength(100);
      }
   }

   @Inject(method = "keyTyped", at = @At("HEAD"))
   private void clearCommandCompletionState(char typedChar, int keyCode, CallbackInfo callbackInfo) {
      if (keyCode != 15) {
         this.raven$resetCommandCompletions();
      }
   }

   @Inject(method = "handleMouseInput", at = @At("HEAD"), cancellable = true)
   private void handleSuggestionScroll(CallbackInfo callbackInfo) {
      if (Raven.commandManager != null) {
         int wheelInput = Mouse.getEventDWheel();
         if (wheelInput != 0) {
            String input = this.inputField.getText();
            if (!Raven.commandManager.isCommand(input)) {
               this.raven$resetPreviewScroll();
            } else {
               String[] suggestions = Raven.commandManager.getPreviewSuggestions(input);
               int visibleRows = Math.min(6, suggestions.length);
               if (visibleRows != 0 && suggestions.length > visibleRows) {
                  int mouseX = Mouse.getEventX() * this.width / this.mc.displayWidth;
                  int mouseY = this.height - Mouse.getEventY() * this.height / this.mc.displayHeight - 1;
                  if (this.raven$isMouseOverPreviewPanel(mouseX, mouseY, suggestions, visibleRows)) {
                     this.raven$syncPreviewScrollState(input, suggestions.length, visibleRows);
                     float scrollSpeed = Gui.scrollSpeed != null ? (float)Gui.scrollSpeed.getInput() : 20.0F;
                     float delta = scrollSpeed * (wheelInput / 120.0F);
                     if (delta != 0.0F) {
                        this.raven$previewScrollAnim.extend(-delta);
                        this.raven$clampPreviewScroll(suggestions.length, visibleRows);
                     }

                     callbackInfo.cancel();
                  }
               } else {
                  this.raven$syncPreviewScrollState(input, suggestions.length, visibleRows);
               }
            }
         }
      }
   }

   @Inject(method = "drawScreen", at = @At("RETURN"))
   private void drawLiveCommandSuggestions(int mouseX, int mouseY, float partialTicks, CallbackInfo callbackInfo) {
      if (Raven.commandManager == null) {
         this.raven$resetPreviewScroll();
      } else {
         String input = this.inputField.getText();
         if (!Raven.commandManager.isCommand(input)) {
            this.raven$resetPreviewScroll();
         } else {
            String[] suggestions = Raven.commandManager.getPreviewSuggestions(input);
            if (suggestions.length == 0) {
               this.raven$resetPreviewScroll();
            } else {
               int rows = Math.min(6, suggestions.length);
               this.raven$syncPreviewScrollState(input, suggestions.length, rows);
               int fontHeight = this.mc.fontRendererObj.FONT_HEIGHT;
               int rowHeight = fontHeight + 2;
               int widest = this.mc.fontRendererObj.getStringWidth("Suggestions");

               for (String suggestion : suggestions) {
                  widest = Math.max(widest, this.mc.fontRendererObj.getStringWidth(suggestion));
               }

               int panelLeft = 4;
               int panelRight = Math.min(this.width - 4, panelLeft + widest + 10);
               int panelBottom = this.height - 16;
               int panelTop = panelBottom - 6 - fontHeight - rows * (fontHeight + 2);
               int contentTop = panelTop + 5 + fontHeight;
               int contentHeight = rows * rowHeight;
               net.minecraft.client.gui.Gui.drawRect(panelLeft, panelTop, panelRight, panelBottom, -1072689130);
               net.minecraft.client.gui.Gui.drawRect(panelLeft, panelTop, panelRight, panelTop + 1, -3381505);
               net.minecraft.client.gui.Gui.drawRect(panelLeft, panelBottom - 1, panelRight, panelBottom, -2145378262);
               this.mc.fontRendererObj.drawStringWithShadow("Suggestions", panelLeft + 4, panelTop + 3, -1517313);
               RenderUtils.scissorPushGui(panelLeft, contentTop, panelRight - panelLeft, contentHeight);
               float scrollOffset = this.raven$previewScrollAnim.getValue();
               int activeIndex = this.raven$getActiveSuggestionIndex(input, suggestions);

               for (int i = 0; i < suggestions.length; i++) {
                  int textY = Math.round(contentTop - scrollOffset + i * rowHeight);
                  if (textY + fontHeight >= contentTop && textY <= contentTop + contentHeight) {
                     int color = i == activeIndex ? -1 : -4209450;
                     this.mc.fontRendererObj.drawStringWithShadow(suggestions[i], panelLeft + 4, textY, color);
                  }
               }

               RenderUtils.scissorPop();
            }
         }
      }
   }

   @Inject(method = "sendAutocompleteRequest", at = @At("HEAD"), cancellable = true)
   private void handleClientCommandCompletion(String full, String ignored, CallbackInfo callbackInfo) {
      if (LazifyClient.isCommand(full)) {
         callbackInfo.cancel();
      } else if (Raven.commandManager != null && Raven.commandManager.isCommand(full)) {
         String[] suggestions = Raven.commandManager.getAutoComplete(full);
         if (suggestions.length != 0) {
            if (suggestions.length != 1 || !full.equalsIgnoreCase(suggestions[0])) {
               this.waitingOnAutocomplete = true;
               this.onAutocompleteResponse(suggestions);
               callbackInfo.cancel();
            }
         }
      }
   }

   @Inject(method = "autocompletePlayerNames", at = @At("HEAD"), cancellable = true)
   private void handleCommandAutocomplete(CallbackInfo callbackInfo) {
      if (Raven.commandManager != null) {
         String input = this.inputField.getText();
         if (!Raven.commandManager.isCommand(input)) {
            this.raven$resetCommandCompletions();
         } else {
            String[] suggestions;
            if (this.raven$canCycleCurrentCompletion(input)) {
               suggestions = this.raven$commandCompletions;
               this.raven$commandCompletionIndex = (this.raven$commandCompletionIndex + 1) % suggestions.length;
            } else {
               suggestions = Raven.commandManager.getAutoComplete(input);
               if (suggestions.length == 0) {
                  this.raven$resetCommandCompletions();
                  callbackInfo.cancel();
                  return;
               }

               this.raven$commandCompletions = suggestions;
               this.raven$commandCompletionIndex = 0;
            }

            this.inputField.setText(suggestions[this.raven$commandCompletionIndex]);
            this.inputField.setCursorPositionEnd();
            callbackInfo.cancel();
         }
      }
   }

   @Unique
   private boolean raven$canCycleCurrentCompletion(String input) {
      if (this.raven$commandCompletions.length != 0 && this.raven$commandCompletionIndex >= 0) {
         for (String suggestion : this.raven$commandCompletions) {
            if (suggestion.equals(input)) {
               return true;
            }
         }

         return false;
      } else {
         return false;
      }
   }

   @Unique
   private void raven$resetCommandCompletions() {
      this.raven$commandCompletions = new String[0];
      this.raven$commandCompletionIndex = -1;
   }

   @Unique
   private void raven$syncPreviewScrollState(String input, int suggestionCount, int visibleRows) {
      if (!input.equals(this.raven$previewScrollInput)) {
         this.raven$previewScrollInput = input;
         this.raven$previewScrollAnim.reset(0.0F);
      }

      this.raven$clampPreviewScroll(suggestionCount, visibleRows);
   }

   @Unique
   private void raven$clampPreviewScroll(int suggestionCount, int visibleRows) {
      int rowHeight = this.mc.fontRendererObj.FONT_HEIGHT + 2;
      float maxScroll = Math.max(0.0F, (suggestionCount - visibleRows) * rowHeight);
      this.raven$previewScrollAnim.clampTarget(0.0F, maxScroll);
   }

   @Unique
   private boolean raven$isMouseOverPreviewPanel(int mouseX, int mouseY, String[] suggestions, int visibleRows) {
      int fontHeight = this.mc.fontRendererObj.FONT_HEIGHT;
      int widest = this.mc.fontRendererObj.getStringWidth("Suggestions");

      for (String suggestion : suggestions) {
         widest = Math.max(widest, this.mc.fontRendererObj.getStringWidth(suggestion));
      }

      int panelLeft = 4;
      int panelRight = Math.min(this.width - 4, panelLeft + widest + 10);
      int panelBottom = this.height - 16;
      int panelTop = panelBottom - 6 - fontHeight - visibleRows * (fontHeight + 2);
      return mouseX >= panelLeft && mouseX <= panelRight && mouseY >= panelTop && mouseY <= panelBottom;
   }

   @Unique
   private int raven$getActiveSuggestionIndex(String input, String[] suggestions) {
      String loweredInput = input == null ? "" : input.toLowerCase();

      for (int i = 0; i < suggestions.length; i++) {
         if (loweredInput.endsWith(suggestions[i].toLowerCase())) {
            return i;
         }
      }

      return 0;
   }

   @Unique
   private void raven$resetPreviewScroll() {
      this.raven$previewScrollInput = "";
      this.raven$previewScrollAnim.reset(0.0F);
   }
}
