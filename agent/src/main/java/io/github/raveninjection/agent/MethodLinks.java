package io.github.raveninjection.agent;

import io.github.raveninjection.asm.Type;
import java.lang.instrument.Instrumentation;
import java.lang.instrument.UnmodifiableClassException;
import java.lang.invoke.CallSite;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.invoke.MutableCallSite;
import java.lang.invoke.MethodHandles.Lookup;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;
import java.util.jar.JarFile;

final class MethodLinks implements Function<Object[], CallSite> {
   private final Map<Integer, MethodLinks.Binding> bindings = new ConcurrentHashMap<>();
   private final Map<String, Integer> members = new HashMap<>();
   private final Map<String, Boolean> externalAccess = new HashMap<>();
   private final Map<String, MethodLinks.StateBinding> states = new HashMap<>();
   private final Set<Integer> linked = Collections.newSetFromMap(new ConcurrentHashMap<>());
   private final Map<Integer, List<MethodLinks.LinkedSite>> sites = new ConcurrentHashMap<>();
   private final Map<String, Integer> sourceMethods = new HashMap<>();
   private final Method next;
   final Class<?> bridge;
   final ClassLoader game;
   final PayloadLoader payload;

   MethodLinks(Instrumentation instrumentation, Class<?> type, Path path, PayloadLoader payloadLoader) throws Exception {
      this.payload = payloadLoader;
      this.game = type.getClassLoader();
      String text = "io.github.raveninjection.hook.LinkBridge";
      JarFile jarFile = new JarFile(path.toFile());

      byte[] byteValues;
      try {
         byteValues = WeavePlan.read(jarFile, text.replace('.', '/') + ".class");
      } catch (Throwable exception) {
         try {
            jarFile.close();
         } catch (Throwable exception2) {
            exception.addSuppressed(exception2);
         }

         throw exception;
      }

      jarFile.close();
      this.bridge = new ClassDefiner(instrumentation, type).define(text, byteValues);
      this.next = this.bridge.getMethod("nextId");
      if (this.bridge.getField("linker").get(null) != null) {
         throw new IllegalStateException("A Raven runtime is already linked in this instance");
      }

      this.bridge.getField("linker").set(null, this);
   }

   int bind(final MethodLinks.Binding binding) throws Exception {
      int index = (Integer)this.next.invoke(null);
      this.bindings.put(index, new MethodLinks.Binding() {
         private MethodHandle cached;

         @Override
         public synchronized MethodHandle resolve() throws Throwable {
            if (this.cached == null) {
               this.cached = binding.resolve();
            }

            return this.cached;
         }

         @Override
         public void validate() throws Throwable {
            binding.resolve();
         }

         @Override
         public synchronized void invalidate() {
            this.cached = null;
         }

         @Override
         public Class<?> declaring() {
            return binding.declaring();
         }
      });
      return index;
   }

   int companion(final String text, final String text2, final String text3) throws Exception {
      return this.bind(new MethodLinks.Binding() {
         @Override
         public MethodHandle resolve() throws Throwable {
            Class type = Class.forName(text.replace('/', '.'), false, MethodLinks.this.payload);
            return MethodHandles.publicLookup().findStatic(type, text2, MethodType.fromMethodDescriptorString(text3, MethodLinks.this.payload));
         }
      });
   }

   void sourceMethod(String text, String text2, String text3, int index) {
      this.sourceMethods.put(text + ";" + text2 + text3, index);
   }

   int sourceMethod(String text, String text2, String text3, boolean flag) throws Exception {
      Integer integer = this.sourceMethods.get(text + ";" + text2 + text3);
      return integer == null ? this.member(flag ? 184 : 182, text, text2, text3, text) : integer;
   }

   void state(String text, String text2, String text3, String text4) {
      this.states.put(text, new MethodLinks.StateBinding(text2, text3, text4));
   }

   int stateField(final int index, String text, final String text2) throws Exception {
      final MethodLinks.StateBinding stateBinding = this.states.get(text);
      if (stateBinding == null) {
         throw new IllegalStateException("State carrier was not registered: " + text);
      } else {
         return this.bind(
            new MethodLinks.Binding() {
               @Override
               public MethodHandle resolve() throws Throwable {
                  Class type = Class.forName(stateBinding.carrier.replace('/', '.'), false, MethodLinks.this.payload);
                  Field field = type.getField(text2);
                  MethodHandle methodHandle = index != 180 && index != 178
                     ? MethodHandles.publicLookup().unreflectSetter(field)
                     : MethodHandles.publicLookup().unreflectGetter(field);
                  if (index != 178 && index != 179) {
                     MethodHandle methodHandle2 = MethodHandles.lookup()
                        .findVirtual(StateSlots.class, "get", MethodType.methodType(Object.class, Object.class))
                        .bindTo(stateBinding.table());
                     return MethodHandles.filterArguments(methodHandle, 0, methodHandle2.asType(MethodType.methodType(type, Object.class)));
                  } else {
                     return methodHandle;
                  }
               }
            }
         );
      }
   }

   boolean needsAccess(String text, String text2, String text3, int index) throws Exception {
      if (index == 183) {
         return true;
      }

      String text4 = text + ";" + text2 + text3 + ";" + index;
      Boolean boolean2 = this.externalAccess.get(text4);
      if (boolean2 != null) {
         return boolean2;
      }

      boolean access = this.computeAccess(text, text2, text3, index);
      this.externalAccess.put(text4, access);
      return access;
   }

   private boolean computeAccess(String text, String text2, String text3, int index) throws Exception {
      Class type;
      try {
         type = Class.forName(text.replace('/', '.'), false, this.game);
      } catch (ClassNotFoundException exception) {
         return false;
      }

      if (!Modifier.isPublic(type.getModifiers())) {
         return true;
      }

      for (Class type2 = type; type2 != null; type2 = type2.getSuperclass()) {
         if (index >= 178 && index <= 181) {
            try {
               int modifiers = type2.getDeclaredField(text2).getModifiers();
               return !Modifier.isPublic(modifiers) || (index == 181 || index == 179) && Modifier.isFinal(modifiers);
            } catch (NoSuchFieldException exception2) {
            }
         } else {
            for (Method method : type2.getDeclaredMethods()) {
               if (method.getName().equals(text2) && Type.getMethodDescriptor(method).equals(text3)) {
                  return !Modifier.isPublic(method.getModifiers());
               }
            }
         }
      }

      return false;
   }

   synchronized int member(final int index, final String text, final String text2, final String text3, final String text4) throws Exception {
      String text5 = index + "|" + text + "|" + text2 + "|" + text3 + "|" + text4;
      Integer integer = this.members.get(text5);
      if (integer != null) {
         return integer;
      }

      int index2 = this.bind(new MethodLinks.Binding() {
         private volatile Class<?> declared;

         @Override
         public MethodHandle resolve() throws Throwable {
            Class type = Class.forName(text.replace('/', '.'), false, MethodLinks.this.game);
            Class type2 = Class.forName(text4.replace('/', '.'), false, MethodLinks.this.game);
            Lookup lookup2 = MethodLinks.lookup(type2);
            if (index != 180 && index != 181 && index != 178 && index != 179) {
               MethodType methodType = MethodType.fromMethodDescriptorString(text3, MethodLinks.this.game);
               if (text2.equals("<init>")) {
                  Constructor declaredConstructor = type.getDeclaredConstructor(methodType.parameterArray());
                  declaredConstructor.setAccessible(true);
                  this.declared = type;
                  return lookup2.unreflectConstructor(declaredConstructor);
               }

               Method method2 = MethodLinks.method(type, text2, methodType.parameterArray());
               this.declared = method2.getDeclaringClass();
               if (index == 183) {
                  return lookup2.findSpecial(type, text2, methodType, type2);
               }

               method2.setAccessible(true);
               return lookup2.unreflect(method2);
            } else {
               Field field2 = MethodLinks.field(type, text2);
               field2.setAccessible(true);
               this.declared = field2.getDeclaringClass();
               return index != 180 && index != 178 ? lookup2.unreflectSetter(field2) : lookup2.unreflectGetter(field2);
            }
         }

         @Override
         public Class<?> declaring() {
            return this.declared;
         }
      });
      this.members.put(text5, index2);
      return index2;
   }

   public CallSite apply(Object[] objects) {
      if (objects.length == 1 && objects[0] instanceof Class[]) {
         this.relink((Class<?>[])objects[0]);
         return null;
      }

      int index = (Integer)objects[2];

      try {
         MethodLinks.Binding binding = this.bindings.get(index);
         if (binding == null) {
            throw new IllegalStateException("Unknown Raven link: " + index);
         }

         MethodType methodType = (MethodType)objects[1];
         MutableCallSite mutableCallSite = new MutableCallSite(binding.resolve().asType(methodType));
         List list = this.sites.get(index);
         if (list == null) {
            CopyOnWriteArrayList copyOnWriteArrayList = new CopyOnWriteArrayList();
            list = this.sites.putIfAbsent(index, copyOnWriteArrayList);
            if (list == null) {
               list = copyOnWriteArrayList;
            }
         }

         list.add(new MethodLinks.LinkedSite(mutableCallSite, methodType));
         this.linked.add(index);
         return mutableCallSite;
      } catch (Throwable exception) {
         throw new IllegalStateException("Could not link Raven call " + index, exception);
      }
   }

   synchronized void relink(Class<?>[] types) {
      HashSet hashSet = new HashSet<>(Arrays.asList(types));
      ArrayList arrayList = new ArrayList();

      for (Entry entry : this.sites.entrySet()) {
         MethodLinks.Binding key = this.bindings.get(entry.getKey());
         if (key != null && hashSet.contains(key.declaring())) {
            try {
               key.invalidate();
               MethodHandle methodHandle = key.resolve();

               for (MethodLinks.LinkedSite linkedSite : (Iterable<MethodLinks.LinkedSite>) (List)entry.getValue()) {
                  linkedSite.site.setTarget(methodHandle.asType(linkedSite.type));
                  arrayList.add(linkedSite.site);
               }
            } catch (Throwable exception) {
               throw new IllegalStateException("Could not relink Raven call " + entry.getKey(), exception);
            }
         }
      }

      if (!arrayList.isEmpty()) {
         MutableCallSite.syncAll((MutableCallSite[])arrayList.toArray(new MutableCallSite[0]));
      }
   }

   static void retransform(Instrumentation instrumentation, Class<?>... types) throws UnmodifiableClassException {
      instrumentation.retransformClasses(types);
      redefined(types);
   }

   static void redefined(Class<?>... types) {
      LinkedHashMap linkedHashMap = new LinkedHashMap();

      for (Class type : types) {
         List classLoader = (List)linkedHashMap.get(type.getClassLoader());
         if (classLoader == null) {
            linkedHashMap.put(type.getClassLoader(), classLoader = new ArrayList());
         }

         classLoader.add(type);
      }

      for (Entry entry : ((java.util.Map<?, ?>) linkedHashMap).entrySet()) {
         Object object;
         try {
            object = Class.forName("io.github.raveninjection.hook.LinkBridge", false, (ClassLoader)entry.getKey()).getField("linker").get(null);
         } catch (ReflectiveOperationException | LinkageError exception) {
            continue;
         }

         if (object instanceof Function) {
            ((Function)object).apply(new Object[]{((List)entry.getValue()).toArray(new Class[0])});
         }
      }
   }

   int linkedCount() {
      return this.linked.size();
   }

   void verifyLinks() throws Exception {
      for (Entry entry : this.bindings.entrySet()) {
         try {
            ((MethodLinks.Binding)entry.getValue()).validate();
         } catch (Throwable exception) {
            throw new IllegalStateException("Raven link verification failed: " + entry.getKey(), exception);
         }
      }
   }

   void refreshUnlinked() throws Exception {
      for (Entry entry : this.bindings.entrySet()) {
         if (!this.linked.contains(entry.getKey())) {
            ((MethodLinks.Binding)entry.getValue()).invalidate();
         }
      }

      this.verifyLinks();
   }

   void close() throws Exception {
      if (this.bridge.getField("linker").get(null) == this) {
         this.bridge.getField("linker").set(null, null);
      }

      this.bindings.clear();
      this.sites.clear();
   }

   static Lookup lookup(Class<?> type) throws Exception {
      try {
         return (Lookup)MethodHandles.class.getMethod("privateLookupIn", Class.class, Lookup.class).invoke(null, type, MethodHandles.lookup());
      } catch (NoSuchMethodException exception) {
         Constructor declaredConstructor = Lookup.class.getDeclaredConstructor(Class.class, int.class);
         declaredConstructor.setAccessible(true);
         return (Lookup)declaredConstructor.newInstance(type, 15);
      }
   }

   private static Field field(Class<?> type, String text) throws NoSuchFieldException {
      for (Class type2 = type; type2 != null; type2 = type2.getSuperclass()) {
         try {
            return type2.getDeclaredField(text);
         } catch (NoSuchFieldException exception) {
         }
      }

      throw new NoSuchFieldException(type.getName() + "." + text);
   }

   private static Method method(Class<?> type, String text, Class<?>[] types) throws NoSuchMethodException {
      for (Class type2 = type; type2 != null; type2 = type2.getSuperclass()) {
         try {
            return type2.getDeclaredMethod(text, types);
         } catch (NoSuchMethodException exception) {
         }
      }

      for (Class type3 : type.getInterfaces()) {
         try {
            return method(type3, text, types);
         } catch (NoSuchMethodException exception2) {
         }
      }

      throw new NoSuchMethodException(type.getName() + "." + text);
   }

   interface Binding {
      MethodHandle resolve() throws Throwable;

      default void validate() throws Throwable {
         this.resolve();
      }

      default void invalidate() {
      }

      default Class<?> declaring() {
         return null;
      }
   }

   private static final class LinkedSite {
      final MutableCallSite site;
      final MethodType type;

      LinkedSite(MutableCallSite mutableCallSite, MethodType methodType) {
         this.site = mutableCallSite;
         this.type = methodType;
      }
   }

   final class StateBinding {
      final String carrier;
      final String initializerOwner;
      final String initializer;
      private StateSlots table;

      StateBinding(String nullx, String nullxx, String nullxxx) {
         this.carrier = nullx;
         this.initializerOwner = nullxx;
         this.initializer = nullxxx;
      }

      synchronized StateSlots table() throws Throwable {
         if (this.table == null) {
            Class type = Class.forName(this.carrier.replace('/', '.'), true, MethodLinks.this.payload);
            MethodHandle methodHandle = MethodHandles.publicLookup()
               .findConstructor(type, MethodType.methodType(void.class))
               .asType(MethodType.methodType(Object.class));
            MethodHandle methodHandle2 = null;
            if (this.initializer != null) {
               Class type2 = Class.forName(this.initializerOwner.replace('/', '.'), false, MethodLinks.this.payload);

               for (Method method : type2.getDeclaredMethods()) {
                  if (method.getName().equals(this.initializer)) {
                     methodHandle2 = MethodHandles.publicLookup().unreflect(method).asType(MethodType.methodType(void.class, Object.class));
                     break;
                  }
               }

               if (methodHandle2 == null) {
                  throw new NoSuchMethodException(this.initializer);
               }
            }

            this.table = new StateSlots(methodHandle, methodHandle2);
         }

         return this.table;
      }
   }
}
