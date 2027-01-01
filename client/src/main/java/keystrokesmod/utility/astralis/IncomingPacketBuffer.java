package keystrokesmod.utility.astralis;

import java.util.ArrayDeque;
import java.util.Objects;
import java.util.Queue;
import java.util.function.Predicate;

public final class IncomingPacketBuffer<T> {
   private final Queue<IncomingPacketBuffer.Entry<T>> pending = new ArrayDeque<>();
   private final Predicate<T> bypass;
   private Object owner;
   private int priority;
   private Predicate<T> predicate;
   private boolean draining;

   public IncomingPacketBuffer() {
      this(packet -> false);
   }

   public IncomingPacketBuffer(Predicate<T> bypass) {
      this.bypass = Objects.requireNonNull(bypass);
   }

   public boolean request(Object requester, int requestedPriority, Predicate<T> filter) {
      Objects.requireNonNull(requester);
      Objects.requireNonNull(filter);
      if (this.owner != null && this.owner != requester && this.priority <= requestedPriority) {
         return false;
      }

      this.owner = requester;
      this.priority = requestedPriority;
      this.predicate = filter;
      this.drain();
      return true;
   }

   public boolean ownedBy(Object requester) {
      return this.owner == requester;
   }

   public boolean offer(T packet, Runnable apply) {
      if (this.bypass.test(packet)) {
         return false;
      } else {
         this.drain();
         if (this.owner != null && this.predicate.test(packet)) {
            this.pending.add(new IncomingPacketBuffer.Entry<>(packet, apply));
            return true;
         } else {
            return false;
         }
      }
   }

   public void release(Object requester) {
      if (this.owner == requester) {
         this.owner = null;
         this.predicate = null;
      }

      this.drain();
   }

   public void releaseAll() {
      this.owner = null;
      this.predicate = null;
      this.drain();
   }

   public void discard() {
      this.owner = null;
      this.predicate = null;
      this.pending.clear();
   }

   public void discard(Object requester) {
      if (this.owner == requester) {
         this.discard();
      }
   }

   private void drain() {
      if (!this.draining) {
         this.draining = true;

         IncomingPacketBuffer.Entry<T> head;
         try {
            while ((head = this.pending.peek()) != null && (this.owner == null || !this.predicate.test(head.packet()))) {
               this.pending.remove().apply().run();
            }
         } finally {
            this.draining = false;
         }
      }
   }

   private record Entry<T>(T packet, Runnable apply) {
   }
}
