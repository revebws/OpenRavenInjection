package keystrokesmod.mixin.interfaces;

public interface IMixinItemRenderer {
   void setCancelUpdate(boolean flag);

   void setCancelReset(boolean flag);

   boolean isRenderItemInUse();

   void setRenderItemInUse(boolean flag);
}
