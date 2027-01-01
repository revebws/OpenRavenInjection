package keystrokesmod.clickgui.components;

public interface FocusableTextComponent {
   boolean isTextInputFocused();

   void unfocusTextInput();

   boolean containsClick(int index, int index2);
}
