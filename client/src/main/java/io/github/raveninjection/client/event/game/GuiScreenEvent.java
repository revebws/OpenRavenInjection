package io.github.raveninjection.client.event.game;

import io.github.raveninjection.client.event.Cancelable;
import io.github.raveninjection.client.event.Event;
import java.util.List;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;

public class GuiScreenEvent extends Event {
   public final GuiScreen gui;

   protected GuiScreenEvent(GuiScreen gui) {
      this.gui = gui;
   }

   public static class DrawScreenEvent extends GuiScreenEvent {
      public final int mouseX;
      public final int mouseY;
      public final float renderPartialTicks;

      protected DrawScreenEvent(GuiScreen gui, int x, int y, float partial) {
         super(gui);
         this.mouseX = x;
         this.mouseY = y;
         this.renderPartialTicks = partial;
      }

      public static final class Post extends GuiScreenEvent.DrawScreenEvent {
         public Post(GuiScreen gui, int x, int y, float partial) {
            super(gui, x, y, partial);
         }
      }

      @Cancelable
      public static final class Pre extends GuiScreenEvent.DrawScreenEvent {
         public Pre(GuiScreen gui, int x, int y, float partial) {
            super(gui, x, y, partial);
         }
      }
   }

   public static class InitGuiEvent extends GuiScreenEvent {
      public final List<GuiButton> buttonList;

      protected InitGuiEvent(GuiScreen gui, List<GuiButton> buttons) {
         super(gui);
         this.buttonList = buttons;
      }

      public static final class Post extends GuiScreenEvent.InitGuiEvent {
         public Post(GuiScreen gui, List<GuiButton> buttons) {
            super(gui, buttons);
         }
      }

      @Cancelable
      public static final class Pre extends GuiScreenEvent.InitGuiEvent {
         public Pre(GuiScreen gui, List<GuiButton> buttons) {
            super(gui, buttons);
         }
      }
   }

   public static class KeyboardInputEvent extends GuiScreenEvent {
      protected KeyboardInputEvent(GuiScreen gui) {
         super(gui);
      }

      public static final class Post extends GuiScreenEvent.KeyboardInputEvent {
         public Post(GuiScreen gui) {
            super(gui);
         }
      }

      @Cancelable
      public static final class Pre extends GuiScreenEvent.KeyboardInputEvent {
         public Pre(GuiScreen gui) {
            super(gui);
         }
      }
   }

   public static class MouseInputEvent extends GuiScreenEvent {
      protected MouseInputEvent(GuiScreen gui) {
         super(gui);
      }

      public static final class Post extends GuiScreenEvent.MouseInputEvent {
         public Post(GuiScreen gui) {
            super(gui);
         }
      }

      @Cancelable
      public static final class Pre extends GuiScreenEvent.MouseInputEvent {
         public Pre(GuiScreen gui) {
            super(gui);
         }
      }
   }
}
