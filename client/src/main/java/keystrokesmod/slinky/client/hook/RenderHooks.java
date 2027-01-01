package keystrokesmod.slinky.client.hook;

public final class RenderHooks {
   public static double canvasScale() {
      return 1.0;
   }

   private RenderHooks() {
   }

   public interface GuiFrame {
      void drawRecoveredFrame(float value);
   }
}
