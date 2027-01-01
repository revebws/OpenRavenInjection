package io.github.raveninjection.client.stream;

import io.github.raveninjection.client.platform.ReflectionAccess;
import io.github.raveninjection.client.runtime.ChatMessageRuntime.Observer;
import io.github.raveninjection.client.stream.mixin.StreamChatAccess;
import io.github.raveninjection.hook.StreamBridge;
import java.lang.ref.ReferenceQueue;
import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiNewChat;
import net.minecraft.util.IChatComponent;

final class ChatVisualState implements Observer, AutoCloseable {
   static final int LINE = 1;
   static final int CLEAR = 2;
   static final int REFRESH = 3;
   static final int DELETE = 4;
   static final int SCROLL = 5;
   static final int RESET = 6;
   private final Minecraft mc;
   private final Field lines = ReflectionAccess.findField(GuiNewChat.class, "chatLines");
   private final Field drawn = ReflectionAccess.findField(GuiNewChat.class, "drawnChatLines");
   private final Field scroll = ReflectionAccess.findField(GuiNewChat.class, "scrollPos");
   private final Field scrolled = ReflectionAccess.findField(GuiNewChat.class, "isScrolled");
   private final ThreadLocal<int[]> depth = new ThreadLocal<int[]>() {
      protected int[] initialValue() {
         return new int[3];
      }
   };
   private final ReferenceQueue<IChatComponent> retired = new ReferenceQueue<>();
   private final Map<ChatVisualState.Key, Boolean> privateMessages = new HashMap<>();
   private volatile GuiNewChat owner;
   private volatile GuiNewChat natural;
   private volatile boolean closed;

   ChatVisualState(Minecraft mc) throws Exception {
      this.mc = mc;
      this.prepare();
   }

   private synchronized void tag(IChatComponent message) {
      ChatVisualState.Key key;
      while ((key = (ChatVisualState.Key)this.retired.poll()) != null) {
         this.privateMessages.remove(key);
      }

      this.privateMessages.put(new ChatVisualState.Key(message, this.retired), Boolean.TRUE);
   }

   private synchronized boolean tagged(IChatComponent message) {
      return this.privateMessages.containsKey(new ChatVisualState.Key(message, null));
   }

   private GuiNewChat current() {
      return this.mc.ingameGUI == null ? null : this.mc.ingameGUI.getChatGUI();
   }

   private static List<Object> list(Field field, GuiNewChat chat) throws Exception {
      return (List<Object>)field.get(chat);
   }

   private void copy(GuiNewChat from, GuiNewChat to) throws Exception {
      List<Object> next = list(this.lines, to);
      next.clear();
      next.addAll(list(this.lines, from));
      next = list(this.drawn, to);
      next.clear();
      next.addAll(list(this.drawn, from));
      this.scroll.setInt(to, this.scroll.getInt(from));
      this.scrolled.setBoolean(to, this.scrolled.getBoolean(from));
   }

   synchronized void prepare() throws Exception {
      if (!this.closed) {
         GuiNewChat next = this.current();
         if (this.owner != next) {
            GuiNewChat mirror = next == null ? null : new GuiNewChat(this.mc);
            if (mirror != null) {
               this.copy(next, mirror);
            }

            this.natural = mirror;
            this.owner = next;
         }
      }
   }

   @Override
   public void beginPrivate(IChatComponent message) {
      this.depth.get()[0]++;
      if (!this.closed) {
         this.tag(message);

         try {
            this.prepare();
         } catch (Throwable failure) {
            StreamRenderer.viewFailed(failure);
         }
      }
   }

   @Override
   public void endPrivate() {
      int[] scope = this.depth.get();
      if (scope[0] <= 0) {
         throw new IllegalStateException("Unbalanced private chat message");
      }

      scope[0]--;
   }

   int begin(GuiNewChat source, IChatComponent message) throws Exception {
      if (source != this.current()) {
         return 0;
      }

      this.prepare();
      int[] scope = this.depth.get();
      boolean outer = scope[1]++ == 0 && scope[0] == 0 && scope[2] == 0 && (message == null || !this.tagged(message));
      return outer ? 1 : 2;
   }

   void end(GuiNewChat source, int cookie, int operation, IChatComponent message, int first, int second, boolean refresh) {
      if (cookie != 0) {
         int[] scope = this.depth.get();
         if (--scope[1] < 0) {
            throw new IllegalStateException("Unbalanced chat operation");
         }

         if (cookie == 1 && (operation != 1 || !refresh)) {
            this.apply(source, operation, message, first, second);
         }
      }
   }

   private void apply(GuiNewChat source, int operation, IChatComponent message, int first, int second) {
      if (!this.mc.isCallingFromMinecraftThread()) {
         this.mc.addScheduledTask(() -> this.apply(source, operation, message, first, second));
      } else if (source == this.owner && this.natural != null) {
         StreamBridge.beginClean();

         try {
            switch (operation) {
               case 1:
                  ((StreamChatAccess)this.natural).ravenstream$setChatLine(message.createCopy(), first, second, false);
                  break;
               case 2:
                  this.natural.clearChatMessages();
                  break;
               case 3:
                  this.natural.refreshChat();
                  break;
               case 4:
                  this.natural.deleteChatLine(first);
                  break;
               case 5:
                  this.natural.scroll(first);
                  break;
               case 6:
                  this.natural.resetScroll();
                  break;
               default:
                  throw new IllegalArgumentException("Unknown chat operation");
            }
         } finally {
            StreamBridge.endClean();
         }
      }
   }

   void beforeServer(IChatComponent message, int counter) throws Exception {
      this.prepare();
      if (message != null && this.owner != null) {
         this.apply(this.owner, 1, message, 0, counter);
      }

      this.depth.get()[2]++;
   }

   void beginServerAction() throws Exception {
      this.prepare();
      this.depth.get()[2]++;
   }

   void afterServer() {
      int[] scope = this.depth.get();
      if (scope[2] <= 0) {
         throw new IllegalStateException("Unbalanced server chat message");
      }

      scope[2]--;
   }

   boolean server() {
      return this.depth.get()[2] != 0;
   }

   GuiNewChat drawing(GuiNewChat source) throws Exception {
      if (source != this.current()) {
         return null;
      }

      this.prepare();
      return this.natural;
   }

   @Override
   public synchronized void close() {
      this.closed = true;

      try {
         if (this.owner != null && this.owner == this.current() && this.natural != null) {
            this.copy(this.natural, this.owner);
         }
      } catch (Exception failure) {
         throw new IllegalStateException("Cannot release natural chat history", failure);
      } finally {
         this.owner = this.natural = null;
         this.privateMessages.clear();

         while (this.retired.poll() != null) {
         }

         this.depth.remove();
      }
   }

   private static final class Key extends WeakReference<IChatComponent> {
      private final int hash;

      Key(IChatComponent value, ReferenceQueue<IChatComponent> queue) {
         super(value, queue);
         this.hash = System.identityHashCode(value);
      }

      @Override
      public int hashCode() {
         return this.hash;
      }

      @Override
      public boolean equals(Object other) {
         return this == other || other instanceof ChatVisualState.Key && this.get() != null && this.get() == ((ChatVisualState.Key)other).get();
      }
   }
}
