package keystrokesmod.module.impl.other;

import io.github.raveninjection.client.runtime.ChatMessageRuntime;
import keystrokesmod.module.Module;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.setting.impl.DescriptionSetting;
import keystrokesmod.utility.Utils;
import net.minecraft.util.ChatComponentText;

public class FakeChat extends Module {
   public static String msg = "&eThis is a fake chat message.";
   public static final String command = "fakechat";
   public static final String c4 = "&cInvalid message.";

   public FakeChat() {
      super("Fake Chat", category.other, 0);
      this.registerSetting(new DescriptionSetting("Command: '§efakechat [msg]§r'"));
   }

   @Override
   public void onEnable() {
      if (msg.contains("\\n")) {
         String[] split = msg.split("\\\\n");

         for (String s : split) {
            this.sm(s);
         }
      } else {
         this.sm(msg);
      }

      this.disable();
   }

   private void sm(String txt) {
      ChatMessageRuntime.message(mc.thePlayer, new ChatComponentText(Utils.formatColor(txt)));
   }
}
