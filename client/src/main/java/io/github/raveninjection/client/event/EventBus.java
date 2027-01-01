package io.github.raveninjection.client.event;

import io.github.raveninjection.client.profiling.ClientProfiler;
import io.github.raveninjection.client.profiling.ClientProfiler.Site;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

public final class EventBus {
   private static final EventBus.Listener[] EMPTY = new EventBus.Listener[0];
   private final Map<Object, List<EventBus.Listener>> owners = new IdentityHashMap<>();
   private volatile Map<Class<?>, EventBus.Listener[]> routes = new ConcurrentHashMap<>();
   private long registrationOrder;

   public synchronized void register(Object owner) {
      if (!this.owners.containsKey(owner)) {
         List<EventBus.Listener> listeners = new ArrayList<>();

         for (Method method : owner.getClass().getMethods()) {
            SubscribeEvent annotation = method.getAnnotation(SubscribeEvent.class);
            if (annotation != null) {
               if (method.getParameterCount() != 1 || !Event.class.isAssignableFrom(method.getParameterTypes()[0])) {
                  throw new IllegalArgumentException("Invalid event listener: " + method);
               }

               try {
                  method.setAccessible(true);
                  MethodHandle invoke = MethodHandles.lookup().unreflect(method);
                  if (!Modifier.isStatic(method.getModifiers())) {
                     invoke = invoke.bindTo(owner);
                  }

                  invoke = invoke.asType(MethodType.methodType(void.class, Event.class));
                  Site site2 = ClientProfiler.site(owner.getClass(), method.getName(), method.getParameterTypes()[0]);
                  listeners.add(
                     new EventBus.Listener(
                        method.getParameterTypes()[0], invoke, annotation.priority(), annotation.receiveCanceled(), this.registrationOrder++, owner, site2
                     )
                  );
               } catch (IllegalAccessException failure) {
                  throw new IllegalArgumentException("Cannot bind event listener: " + method, failure);
               }
            }
         }

         if (!listeners.isEmpty()) {
            this.owners.put(owner, List.copyOf(listeners));
            this.routes = new ConcurrentHashMap<>();
         }
      }
   }

   public synchronized void unregister(Object owner) {
      if (this.owners.remove(owner) != null) {
         this.routes = new ConcurrentHashMap<>();
      }
   }

   public synchronized void clear() {
      this.owners.clear();
      this.routes = new ConcurrentHashMap<>();
   }

   private synchronized EventBus.Listener[] compile(Class<?> type) {
      ArrayList<EventBus.Listener> result = new ArrayList<>();

      for (List<EventBus.Listener> listeners : this.owners.values()) {
         for (EventBus.Listener listener : listeners) {
            if (listener.type.isAssignableFrom(type)) {
               result.add(listener);
            }
         }
      }

      result.sort(Comparator.comparing(EventBus.Listener::priority).thenComparingLong(EventBus.Listener::order));
      return result.isEmpty() ? EMPTY : result.toArray(EventBus.Listener[]::new);
   }

   private EventBus.Listener[] route(Class<?> type) {
      Map<Class<?>, EventBus.Listener[]> snapshot = this.routes;
      EventBus.Listener[] listeners = snapshot.get(type);
      if (listeners == null) {
         listeners = snapshot.computeIfAbsent(type, this::compile);
      }

      return listeners;
   }

   public boolean listening(Class<? extends Event> type) {
      return this.route(type).length != 0;
   }

   public boolean listening(Class<? extends Event> type, Predicate<Object> includes) {
      for (EventBus.Listener listener : this.route(type)) {
         if (includes.test(listener.owner)) {
            return true;
         }
      }

      return false;
   }

   public boolean post(Event event) {
      EventBus.Listener[] listeners = this.route(event.getClass());
      if (ClientProfiler.active) {
         return this.postProfiled(event, listeners);
      }

      for (EventBus.Listener listener : listeners) {
         if (!event.isCanceled() || listener.canceled) {
            try {
               listener.invoke.invokeExact((Event)event);
            } catch (Throwable failure) {
               if (failure instanceof Error error) {
                  throw error;
               }

               throw new IllegalStateException("Event listener failed for " + event.getClass().getName(), failure);
            }
         }
      }

      return event.isCanceled();
   }

   private boolean postProfiled(Event event, EventBus.Listener[] listeners) {
      for (EventBus.Listener listener2 : listeners) {
         if (!event.isCanceled() || listener2.canceled) {
            boolean flag = ClientProfiler.enter();
            long time = ClientProfiler.allocated();
            long time2 = System.nanoTime();

            try {
               listener2.invoke.invokeExact((Event)event);
            } catch (Throwable exception) {
               if (exception instanceof Error error) {
                  throw error;
               }

               throw new IllegalStateException("Event listener failed for " + event.getClass().getName(), exception);
            } finally {
               long time3 = System.nanoTime() - time2;
               ClientProfiler.record(listener2.site, time3, ClientProfiler.allocated() - time, flag);
            }
         }
      }

      return event.isCanceled();
   }

   private record Listener(Class<?> type, MethodHandle invoke, EventPriority priority, boolean canceled, long order, Object owner, Site site) {
   }
}
