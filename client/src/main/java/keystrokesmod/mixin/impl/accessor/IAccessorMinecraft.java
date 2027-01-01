package keystrokesmod.mixin.impl.accessor;

import java.util.Queue;
import java.util.concurrent.FutureTask;
import net.minecraft.client.Minecraft;
import net.minecraft.network.NetworkManager;
import net.minecraft.util.Timer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Minecraft.class)
public interface IAccessorMinecraft {
   @Accessor("scheduledTasks")
   Queue<FutureTask<?>> getScheduledTasks();

   @Accessor("timer")
   Timer getTimer();

   @Accessor("myNetworkManager")
   NetworkManager getMyNetworkManager();

   @Accessor("rightClickDelayTimer")
   int getRightClickDelayTimer();

   @Accessor("rightClickDelayTimer")
   void setRightClickDelayTimer(int index);

   @Accessor("leftClickCounter")
   int getLeftClickCounter();

   @Accessor("leftClickCounter")
   void setLeftClickCounter(int index);

   @Invoker("rightClickMouse")
   void callRightClickMouse();

   @Invoker("clickMouse")
   void callClickMouse();

   @Invoker("dispatchKeypresses")
   void invokeDispatchKeypresses();
}
