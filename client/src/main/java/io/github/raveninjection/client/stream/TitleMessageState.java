package io.github.raveninjection.client.stream;

final class TitleMessageState {
   String title;
   String subtitle;
   int ticks;
   int fadeIn;
   int duration;
   int fadeOut;

   void display(String nextTitle, String nextSubtitle, int nextFadeIn, int nextDuration, int nextFadeOut) {
      if (nextTitle == null && nextSubtitle == null && nextFadeIn < 0 && nextDuration < 0 && nextFadeOut < 0) {
         this.title = this.subtitle = "";
         this.ticks = 0;
      } else if (nextTitle != null) {
         this.title = nextTitle;
         this.ticks = this.fadeIn + this.duration + this.fadeOut;
      } else if (nextSubtitle != null) {
         this.subtitle = nextSubtitle;
      } else {
         if (nextFadeIn >= 0) {
            this.fadeIn = nextFadeIn;
         }

         if (nextDuration >= 0) {
            this.duration = nextDuration;
         }

         if (nextFadeOut >= 0) {
            this.fadeOut = nextFadeOut;
         }

         if (this.ticks > 0) {
            this.ticks = this.fadeIn + this.duration + this.fadeOut;
         }
      }
   }

   void tick() {
      if (this.ticks > 0 && --this.ticks <= 0) {
         this.title = this.subtitle = "";
      }
   }
}
