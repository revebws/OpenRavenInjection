package io.github.raveninjection.client.stream;

public final class ReplayFramePolicy {
   private static final int RECORDED = 536870912;
   private static final int HIDDEN = 1073741824;

   private ReplayFramePolicy() {
   }

   public static int record(int index, boolean flag) {
      return index & -1610612737 | 536870912 | (flag ? 1073741824 : 0);
   }

   public static boolean hidden(int index) {
      return (index & 1610612736) == 1610612736;
   }
}
