package io.github.raveninjection.client.runtime;

import io.github.raveninjection.client.gui.UiMotion;

public final class HudSlide {
   private float value;

   public float update(boolean visible, float seconds, boolean animated) {
      float target = visible ? 1.0F : 0.0F;
      this.value = animated ? UiMotion.approach(this.value, target, seconds, 18.0F) : target;
      return this.value;
   }

   public float value() {
      return this.value;
   }
}
