package keystrokesmod.lazify.bridge;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class LazifyCommandTree {
   private LazifyCommandTree() {
   }

   public abstract static class ArgumentBuilder<S, B extends LazifyCommandTree.ArgumentBuilder<S, B>> {
      final String name;
      final List<LazifyCommandTree.ArgumentBuilder<S, ?>> children = new ArrayList<>();
      LazifyCommandTree.Command<S> command;

      ArgumentBuilder(String name) {
         this.name = name;
      }

      public B executes(LazifyCommandTree.Command<S> action) {
         this.command = action;
         return (B)this;
      }

      public B then(LazifyCommandTree.ArgumentBuilder<S, ?> child) {
         this.children.add(child);
         return (B)this;
      }
   }

   public interface ArgumentType<T> {
      boolean greedy();
   }

   public interface Command<S> {
      int run(LazifyCommandTree.CommandContext<S> commandContext);
   }

   public static final class CommandContext<S> {
      private final S source;
      private final Map<String, String> arguments;

      CommandContext(S source, Map<String, String> arguments) {
         this.source = source;
         this.arguments = arguments;
      }

      public S getSource() {
         return this.source;
      }
   }

   public static final class CommandDispatcher<S> {
      private final Map<String, LazifyCommandTree.LiteralArgumentBuilder<S>> roots = new LinkedHashMap<>();

      public void register(LazifyCommandTree.LiteralArgumentBuilder<S> root) {
         this.roots.put(root.name, root);
      }

      public int execute(String input, S source) {
         String[] values = input.trim().split("\\s+");
         LazifyCommandTree.ArgumentBuilder<S, ?> root = (LazifyCommandTree.ArgumentBuilder<S, ?>)this.roots.get(values[0].toLowerCase(Locale.ROOT));
         if (root == null) {
            throw new IllegalArgumentException("Unknown Overlay command");
         } else {
            return this.execute(root, values, 1, source, new HashMap<>());
         }
      }

      private int execute(LazifyCommandTree.ArgumentBuilder<S, ?> node, String[] values, int offset, S source, Map<String, String> arguments) {
         if (offset == values.length && node.command != null) {
            return node.command.run(new LazifyCommandTree.CommandContext<>(source, arguments));
         }

         if (offset < values.length) {
            for (LazifyCommandTree.ArgumentBuilder<S, ?> child : node.children) {
               if (child instanceof LazifyCommandTree.LiteralArgumentBuilder && child.name.equalsIgnoreCase(values[offset])) {
                  return this.execute(child, values, offset + 1, source, arguments);
               }
            }

            for (LazifyCommandTree.ArgumentBuilder<S, ?> child : node.children) {
               if (child instanceof LazifyCommandTree.RequiredArgumentBuilder) {
                  boolean greedy = ((LazifyCommandTree.RequiredArgumentBuilder)child).type.greedy();
                  arguments.put(child.name, greedy ? String.join(" ", Arrays.copyOfRange(values, offset, values.length)) : values[offset]);
                  return this.execute(child, values, greedy ? values.length : offset + 1, source, arguments);
               }
            }
         }

         throw new IllegalArgumentException("Use /ov help for Overlay commands");
      }
   }

   public static final class CommandSource {
      public void sendFeedback(LazifyPlatform.Component message) {
         LazifyPlatform.Minecraft client = LazifyPlatform.Minecraft.getInstance();
         if (client.player != null) {
            client.player.sendSystemMessage(message);
         }
      }
   }

   public static final class LiteralArgumentBuilder<S> extends LazifyCommandTree.ArgumentBuilder<S, LazifyCommandTree.LiteralArgumentBuilder<S>> {
      private LiteralArgumentBuilder(String name) {
         super(name);
      }

      public static <S> LazifyCommandTree.LiteralArgumentBuilder<S> literal(String name) {
         return new LazifyCommandTree.LiteralArgumentBuilder<>(name);
      }
   }

   public static final class RequiredArgumentBuilder<S, T> extends LazifyCommandTree.ArgumentBuilder<S, LazifyCommandTree.RequiredArgumentBuilder<S, T>> {
      private final LazifyCommandTree.ArgumentType<T> type;

      private RequiredArgumentBuilder(String name, LazifyCommandTree.ArgumentType<T> type) {
         super(name);
         this.type = type;
      }

      public static <S, T> LazifyCommandTree.RequiredArgumentBuilder<S, T> argument(String name, LazifyCommandTree.ArgumentType<T> type) {
         return new LazifyCommandTree.RequiredArgumentBuilder<>(name, type);
      }
   }

   public static final class StringArgumentType implements LazifyCommandTree.ArgumentType<String> {
      private final boolean greedy;

      private StringArgumentType(boolean greedy) {
         this.greedy = greedy;
      }

      @Override
      public boolean greedy() {
         return this.greedy;
      }

      public static LazifyCommandTree.StringArgumentType word() {
         return new LazifyCommandTree.StringArgumentType(false);
      }

      public static LazifyCommandTree.StringArgumentType greedyString() {
         return new LazifyCommandTree.StringArgumentType(true);
      }

      public static <S> String getString(LazifyCommandTree.CommandContext<S> context, String name) {
         return context.arguments.get(name);
      }
   }
}
