package io.github.raveninjection.client.stream;

import io.github.raveninjection.client.platform.ReflectionAccess;
import java.lang.reflect.Field;
import keystrokesmod.Raven;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiChat;
import net.minecraft.client.gui.GuiTextField;

final class ChatInputState implements AutoCloseable {
   private final Minecraft mc;
   private final Field input = ReflectionAccess.findField(GuiChat.class, "inputField");
   private final Field text = ReflectionAccess.findField(GuiTextField.class, "text");
   private final Field cursor = ReflectionAccess.findField(GuiTextField.class, "cursorPosition");
   private final Field selection = ReflectionAccess.findField(GuiTextField.class, "selectionEnd");
   private final Field offset = ReflectionAccess.findField(GuiTextField.class, "lineScrollOffset");
   private GuiTextField widget;
   private RenderSnapshot state;
   private boolean scoped;

   ChatInputState(Minecraft mc) {
      this.mc = mc;
   }

   boolean begin(GuiChat screen) throws Exception {
      if (screen == this.mc.currentScreen && Raven.commandManager != null) {
         GuiTextField value = (GuiTextField)this.input.get(screen);
         if (value == null || !Raven.commandManager.isCommand(value.getText())) {
            return false;
         }

         if (this.scoped) {
            throw new IllegalStateException("Nested chat input replay");
         }

         if (this.widget != value) {
            this.widget = value;
            this.state = new RenderSnapshot(value, value.getClass());
         }

         this.state.save();
         this.scoped = true;

         try {
            this.text.set(this.widget, "");
            this.cursor.setInt(this.widget, 0);
            this.selection.setInt(this.widget, 0);
            this.offset.setInt(this.widget, 0);
            return true;
         } catch (Throwable failure) {
            this.restore();
            throw failure;
         }
      } else {
         return false;
      }
   }

   void restore() throws Exception {
      if (this.scoped) {
         try {
            this.state.restore();
         } finally {
            this.scoped = false;
         }
      }
   }

   @Override
   public void close() {
      try {
         this.restore();
      } catch (Exception failure) {
         throw new IllegalStateException("Cannot restore private chat input", failure);
      } finally {
         this.widget = null;
         this.state = null;
      }
   }
}
