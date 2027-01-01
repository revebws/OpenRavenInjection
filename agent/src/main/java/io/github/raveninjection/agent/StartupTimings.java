package io.github.raveninjection.agent;

import java.util.Map;

final class StartupTimings {
   private StartupTimings() {
   }

   static long mark(Map<String, Object> map, String text, long time) {
      long time2 = System.nanoTime();
      map.put("startup" + text + "Ms", (time2 - time) / 1000000.0);
      return time2;
   }
}
