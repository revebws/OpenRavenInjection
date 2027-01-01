package io.github.raveninjection.client.gui;

import io.github.raveninjection.client.render.GuiBatch;
import java.util.ArrayList;
import java.util.List;
import keystrokesmod.utility.font.RavenFontRenderer;
import net.minecraft.client.gui.GuiScreen;

public final class AltTextArea {
   private String text = "";
   private int maxLength = 50000;
   private int cursorPosition;
   private int scrollLine;
   private int cursorCounter;
   private boolean focused;
   private boolean selectedAll;
   private float x;
   private float y;
   private float width;
   private float height;

   public void bounds(float x, float y, float width, float height) {
      this.x = x;
      this.y = y;
      this.width = width;
      this.height = height;
   }

   public boolean hit(int mouseX, int mouseY) {
      return mouseX >= this.x && mouseX < this.x + this.width && mouseY >= this.y && mouseY < this.y + this.height;
   }

   public void setMaxLength(int maxLength) {
      this.maxLength = Math.max(1, maxLength);
      if (this.text.length() > this.maxLength) {
         this.text = this.text.substring(0, this.maxLength);
         this.cursorPosition = Math.min(this.cursorPosition, this.text.length());
      }
   }

   public String getText() {
      return this.text;
   }

   public void setText(String value) {
      String safe = value == null ? "" : value;
      this.text = safe.length() > this.maxLength ? safe.substring(0, this.maxLength) : safe;
      this.cursorPosition = this.text.length();
      this.scrollLine = 0;
      this.selectedAll = false;
   }

   public boolean isFocused() {
      return this.focused;
   }

   public void setFocused(boolean focused) {
      this.focused = focused;
      if (focused) {
         this.cursorCounter = 0;
      } else {
         this.selectedAll = false;
      }
   }

   public void updateCursorCounter() {
      this.cursorCounter++;
   }

   public void mouseClicked(int mouseX, int mouseY, int button) {
      if (button == 0) {
         boolean clicked = this.hit(mouseX, mouseY);
         this.setFocused(clicked);
         if (clicked) {
            this.cursorPosition = this.text.length();
            this.selectedAll = false;
         }
      }
   }

   public void scroll(int wheelDelta, RavenFontRenderer font) {
      if (wheelDelta != 0) {
         List<AltTextArea.DisplayLine> lines = this.wrapLines(font);
         int maxVisible = this.maxVisibleLines(font);
         int maxScroll = Math.max(0, lines.size() - maxVisible);
         this.scrollLine = Math.max(0, Math.min(maxScroll, this.scrollLine - (wheelDelta > 0 ? 1 : -1)));
      }
   }

   public boolean keyTyped(char typedChar, int keyCode, RavenFontRenderer font) {
      if (!this.focused) {
         return false;
      }

      if (GuiScreen.isKeyComboCtrlA(keyCode)) {
         this.selectedAll = !this.text.isEmpty();
         this.cursorPosition = this.text.length();
         return true;
      }

      if (GuiScreen.isKeyComboCtrlC(keyCode)) {
         GuiScreen.setClipboardString(this.text);
         return true;
      }

      if (GuiScreen.isKeyComboCtrlX(keyCode)) {
         GuiScreen.setClipboardString(this.text);
         this.text = "";
         this.cursorPosition = 0;
         this.scrollLine = 0;
         this.selectedAll = false;
         return true;
      }

      if (GuiScreen.isKeyComboCtrlV(keyCode)) {
         this.writeText(GuiScreen.getClipboardString());
         this.ensureCursorVisible(font);
         return true;
      }

      int lineHeight = this.lineHeight(font);
      int maxVisible = Math.max(1, (int)((this.height - 8.0F) / lineHeight));
      switch (keyCode) {
         case 14:
            if (this.selectedAll) {
               this.text = "";
               this.cursorPosition = 0;
               this.selectedAll = false;
            } else if (this.cursorPosition > 0 && !this.text.isEmpty()) {
               this.text = this.text.substring(0, this.cursorPosition - 1) + this.text.substring(this.cursorPosition);
               this.cursorPosition--;
            }

            this.ensureCursorVisible(font);
            return true;
         case 28:
         case 156:
            this.writeText("\n");
            this.ensureCursorVisible(font);
            return true;
         case 199:
            this.selectedAll = false;
            this.cursorPosition = 0;
            this.ensureCursorVisible(font);
            return true;
         case 200:
            this.selectedAll = false;
            if (this.scrollLine > 0) {
               this.scrollLine--;
            }

            return true;
         case 203:
            this.selectedAll = false;
            if (this.cursorPosition > 0) {
               this.cursorPosition--;
            }

            this.ensureCursorVisible(font);
            return true;
         case 205:
            this.selectedAll = false;
            if (this.cursorPosition < this.text.length()) {
               this.cursorPosition++;
            }

            this.ensureCursorVisible(font);
            return true;
         case 207:
            this.selectedAll = false;
            this.cursorPosition = this.text.length();
            this.ensureCursorVisible(font);
            return true;
         case 208:
            this.selectedAll = false;
            List<AltTextArea.DisplayLine> lines = this.wrapLines(font);
            if (this.scrollLine < Math.max(0, lines.size() - maxVisible)) {
               this.scrollLine++;
            }

            return true;
         case 211:
            if (this.selectedAll) {
               this.text = "";
               this.cursorPosition = 0;
               this.selectedAll = false;
            } else if (this.cursorPosition < this.text.length()) {
               this.text = this.text.substring(0, this.cursorPosition) + this.text.substring(this.cursorPosition + 1);
            }

            this.ensureCursorVisible(font);
            return true;
         default:
            if (isAllowedChar(typedChar)) {
               this.writeText(Character.toString(typedChar));
               this.ensureCursorVisible(font);
               return true;
            } else {
               return false;
            }
      }
   }

   private void writeText(String incoming) {
      if (incoming != null && !incoming.isEmpty()) {
         StringBuilder filtered = new StringBuilder(incoming.length());

         for (int i = 0; i < incoming.length(); i++) {
            char c = incoming.charAt(i);
            if (c == '\n' || c == '\t' || isAllowedChar(c)) {
               filtered.append(c);
            }
         }

         String insert = filtered.toString();
         if (!insert.isEmpty()) {
            if (this.selectedAll) {
               this.text = "";
               this.cursorPosition = 0;
               this.selectedAll = false;
            }

            int remaining = this.maxLength - this.text.length();
            if (remaining > 0) {
               if (insert.length() > remaining) {
                  insert = insert.substring(0, remaining);
               }

               this.text = this.text.substring(0, this.cursorPosition) + insert + this.text.substring(this.cursorPosition);
               this.cursorPosition = this.cursorPosition + insert.length();
            }
         }
      }
   }

   private void ensureCursorVisible(RavenFontRenderer font) {
      if (font != null) {
         List<AltTextArea.DisplayLine> lines = this.wrapLines(font);
         int maxVisible = this.maxVisibleLines(font);
         int cursorLine = this.findCursorLine(lines);
         if (cursorLine < this.scrollLine) {
            this.scrollLine = cursorLine;
         } else if (cursorLine >= this.scrollLine + maxVisible) {
            this.scrollLine = cursorLine - maxVisible + 1;
         }

         this.scrollLine = Math.max(0, Math.min(Math.max(0, lines.size() - maxVisible), this.scrollLine));
      }
   }

   public void drawOverlay(GuiBatch shapes, RavenFontRenderer font, int selectionColor, int cursorColor, float opacity) {
      if (font != null) {
         int lineHeight = this.lineHeight(font);
         int maxVisible = this.maxVisibleLines(font);
         List<AltTextArea.DisplayLine> lines = this.wrapLines(font);
         this.scrollLine = Math.max(0, Math.min(Math.max(0, lines.size() - maxVisible), this.scrollLine));
         shapes.opacity(opacity);
         if (this.selectedAll && !this.text.isEmpty()) {
            int end = Math.min(lines.size(), this.scrollLine + maxVisible);

            for (int i = this.scrollLine; i < end; i++) {
               float w = Math.max(4, font.getStringWidth(lines.get(i).text));
               float ly = this.y + 5.0F + (i - this.scrollLine) * lineHeight;
               shapes.box(this.x + 8.0F, ly - 1.0F, Math.min(this.width - 16.0F, w), lineHeight, 2.0F, selectionColor);
            }
         }

         if (this.focused && this.cursorCounter / 10 % 2 == 0) {
            int cursorLine = this.findCursorLine(lines);
            if (cursorLine >= this.scrollLine && cursorLine < this.scrollLine + maxVisible) {
               AltTextArea.DisplayLine current = lines.get(cursorLine);
               int rel = Math.max(0, Math.min(current.text.length(), this.cursorPosition - current.startOffset));
               float cx = this.x + 8.0F + font.getStringWidth(current.text.substring(0, rel));
               float cy = this.y + 5.0F + (cursorLine - this.scrollLine) * lineHeight;
               shapes.solid(Math.min(this.x + this.width - 6.0F, cx), cy, 1.0F, font.getFontHeight(), cursorColor);
            }
         }
      }
   }

   public void drawText(RavenFontRenderer font, RavenFontRenderer small, String placeholder, int textColor, int mutedColor) {
      if (this.text.isEmpty() && !this.focused) {
         small.drawString(placeholder, this.x + 8.0F, this.y + (this.height - small.getFontHeight()) * 0.5F, mutedColor);
      } else if (!this.text.isEmpty()) {
         int lineHeight = this.lineHeight(font);
         int maxVisible = this.maxVisibleLines(font);
         List<AltTextArea.DisplayLine> lines = this.wrapLines(font);
         this.scrollLine = Math.max(0, Math.min(Math.max(0, lines.size() - maxVisible), this.scrollLine));
         int end = Math.min(lines.size(), this.scrollLine + maxVisible);

         for (int i = this.scrollLine; i < end; i++) {
            float ly = this.y + 5.0F + (i - this.scrollLine) * lineHeight;
            float value = this.x + 8.0F;
            font.drawString(lines.get(i).text, value, ly, textColor);
         }
      }
   }

   private int lineHeight(RavenFontRenderer font) {
      return font.getFontHeight() + 3;
   }

   private int maxVisibleLines(RavenFontRenderer font) {
      return Math.max(1, (int)((this.height - 8.0F) / this.lineHeight(font)));
   }

   private int findCursorLine(List<AltTextArea.DisplayLine> lines) {
      for (int i = lines.size() - 1; i >= 0; i--) {
         AltTextArea.DisplayLine line = lines.get(i);
         if (this.cursorPosition >= line.startOffset && this.cursorPosition <= line.endOffset) {
            return i;
         }
      }

      return Math.max(0, lines.size() - 1);
   }

   private List<AltTextArea.DisplayLine> wrapLines(RavenFontRenderer font) {
      List<AltTextArea.DisplayLine> out = new ArrayList<>();
      float avail = Math.max(24.0F, this.width - 16.0F);
      int idx = 0;
      int len = this.text.length();
      if (len == 0) {
         out.add(new AltTextArea.DisplayLine("", 0, 0));
         return out;
      }

      while (idx <= len) {
         int nl = this.text.indexOf(10, idx);
         int rawEnd = nl < 0 ? len : nl;
         if (idx == rawEnd) {
            out.add(new AltTextArea.DisplayLine("", idx, idx));
         } else {
            int pos = idx;

            while (pos < rawEnd) {
               int end = pos;

               while (end < rawEnd) {
                  int next = end + 1;
                  if (font.getStringWidth(this.text.substring(pos, next)) > avail && end > pos) {
                     break;
                  }

                  end = next;
               }

               out.add(new AltTextArea.DisplayLine(this.text.substring(pos, end), pos, end));
               pos = end;
            }
         }

         if (nl < 0) {
            break;
         }

         idx = nl + 1;
      }

      return out;
   }

   private static boolean isAllowedChar(char c) {
      return c >= ' ' && c != 127;
   }

   private static final class DisplayLine {
      final String text;
      final int startOffset;
      final int endOffset;

      DisplayLine(String text, int startOffset, int endOffset) {
         this.text = text;
         this.startOffset = startOffset;
         this.endOffset = endOffset;
      }
   }
}
