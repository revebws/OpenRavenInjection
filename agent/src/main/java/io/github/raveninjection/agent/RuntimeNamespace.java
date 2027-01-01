package io.github.raveninjection.agent;

import io.github.raveninjection.asm.ClassReader;
import io.github.raveninjection.asm.commons.Remapper;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.invoke.MethodType;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.zip.GZIPInputStream;

final class RuntimeNamespace extends Remapper {
   final String namespace;
   private final Map<String, String> namedToOfficial = new HashMap<>();
   private final Map<String, String> namedToIntermediary = new HashMap<>();
   private final Map<String, String> officialToNamed = new HashMap<>();
   private final Map<String, String> officialToIntermediary = new HashMap<>();
   private final Map<String, String> intermediaryToNamed = new HashMap<>();
   private final Map<String, String> srgFields = new HashMap<>();
   private final Map<String, String> srgMethods = new HashMap<>();
   private final Map<String, RuntimeNamespace.Member> fields = new HashMap<>();
   private final Map<String, RuntimeNamespace.Member> methods = new HashMap<>();
   private final Map<String, List<String>> methodDescriptors = new HashMap<>();
   private final Map<String, String> classNames = new ConcurrentHashMap<>();
   private volatile Map<String, String> fieldNames = new ConcurrentHashMap<>();
   private volatile Map<String, String> methodNames = new ConcurrentHashMap<>();
   private final Map<String, List<String>> parents = new ConcurrentHashMap<>();
   private final ClassLoader gameLoader;
   private Object fabric;
   private Method fabricClass;
   private Method fabricField;
   private Method fabricMethod;
   private boolean directIntermediary;

   RuntimeNamespace(Class<?> type) throws Exception {
      super(589824);
      this.gameLoader = type.getClassLoader();
      this.namespace = detect(type);
      List<String> list = read("runtime/mcp-gen2.tiny.gz");

      for (String text : (Iterable<String>) list) {
         String[] texts = text.split("\t", -1);
         if (texts.length >= 4 && texts[0].equals("c")) {
            this.namedToOfficial.put(texts[3], texts[1]);
            this.namedToIntermediary.put(texts[3], texts[2]);
            this.officialToNamed.put(texts[1], texts[3]);
            this.officialToIntermediary.put(texts[1], texts[2]);
            this.intermediaryToNamed.put(texts[2], texts[3]);
         }
      }

      String text2 = null;

      for (String text3 : list) {
         String[] texts2 = text3.split("\t", -1);
         if (texts2.length >= 4 && texts2[0].equals("c")) {
            text2 = texts2[3];
         } else if (text2 != null && texts2.length >= 6 && texts2[0].isEmpty()) {
            RuntimeNamespace.Member member = new RuntimeNamespace.Member(text2, texts2[3], texts2[4], remapDescriptor(texts2[2], this.officialToIntermediary));
            if (texts2[1].equals("f")) {
               this.fields.put(text2 + "/" + texts2[5], member);
            } else if (texts2[1].equals("m")) {
               this.methods.put(text2 + "/" + texts2[5] + remapDescriptor(texts2[2], this.officialToNamed), member);
            }
         }
      }

      for (String text4 : this.methods.keySet()) {
         int index = text4.indexOf(40);
         if (index >= 0) {
            this.methodDescriptors.computeIfAbsent(text4.substring(0, index), value -> new ArrayList<>()).add(text4.substring(index));
         }
      }

      for (String text5 : read("runtime/hierarchy.tsv.gz")) {
         String[] texts3 = text5.split("\t", -1);
         if (texts3.length > 1) {
            this.parents.put(texts3[0], Arrays.asList(Arrays.copyOfRange(texts3, 1, texts3.length)));
         }
      }

      if (this.namespace.equals("srg")) {
         for (String text6 : read("runtime/mcp-srg.srg.gz")) {
            String[] texts4 = text6.split(" ");
            if (texts4.length >= 3 && texts4[0].equals("FD:")) {
               this.srgFields.put(texts4[1], texts4[2].substring(texts4[2].lastIndexOf(47) + 1));
            } else if (texts4.length >= 5 && texts4[0].equals("MD:")) {
               this.srgMethods.put(texts4[1] + texts4[2], texts4[3].substring(texts4[3].lastIndexOf(47) + 1));
            }
         }
      }

      if (this.namespace.equals("fabric")) {
         try {
            Class type2 = Class.forName("net.fabricmc.loader.api.FabricLoader", false, this.gameLoader);
            Object object = type2.getMethod("getInstance").invoke(null);
            this.fabric = type2.getMethod("getMappingResolver").invoke(object);
            if (this.fabric == null) {
               throw new IllegalStateException("The Fabric mapping resolver is unavailable");
            }

            Class type3 = Class.forName("net.fabricmc.loader.api.MappingResolver", false, this.gameLoader);
            this.fabricClass = type3.getMethod("mapClassName", String.class, String.class);
            this.fabricField = type3.getMethod("mapFieldName", String.class, String.class, String.class, String.class);
            this.fabricMethod = type3.getMethod("mapMethodName", String.class, String.class, String.class, String.class);
         } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
            if (!this.matchesIntermediary(type)) {
               throw exception;
            }

            this.fabric = null;
            this.directIntermediary = true;
         }
      }
   }

   private boolean matchesIntermediary(Class<?> type) {
      try {
         String text = "net/minecraft/client/gui/GuiIngame";
         Class type2 = Class.forName(this.namedToIntermediary.get(text).replace('/', '.'), false, this.gameLoader);

         for (String text2 : new String[]{"playerHealth", "lastPlayerHealth", "lastSystemTime"}) {
            RuntimeNamespace.Member member = this.fields.get(text + "/" + text2);
            if (member == null || type2.getDeclaredField(member.intermediary).getType() != (text2.equals("lastSystemTime") ? long.class : int.class)) {
               return false;
            }
         }

         String text3 = "net/minecraft/client/gui/ScaledResolution";
         RuntimeNamespace.Member member2 = this.methods.get(text + "/renderPlayerStats(L" + text3 + ";)V");
         if (member2 != null
            && type2.getDeclaredMethod(member2.intermediary, Class.forName(this.namedToIntermediary.get(text3).replace('/', '.'), false, this.gameLoader))
                  .getReturnType()
               == void.class) {
            RuntimeNamespace.Member member3 = this.fields.get("net/minecraft/client/Minecraft/thePlayer");
            return member3 != null
               && type.getDeclaredField(member3.intermediary)
                  .getType()
                  .getName()
                  .equals(this.namedToIntermediary.get("net/minecraft/client/entity/EntityPlayerSP").replace('/', '.'));
         } else {
            return false;
         }
      } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
         return false;
      }
   }

   private static String detect(Class<?> type) {
      if (type.getName().equals("ave")) {
         return "notch";
      }

      for (Method method : type.getDeclaredMethods()) {
         if (method.getName().equals("m_97212553")) {
            return "fabric";
         }

         if (method.getName().equals("func_71411_J")) {
            return "srg";
         }
      }

      return "named";
   }

   @Override
   public String map(String text) {
      if (this.namespace.equals("notch")) {
         String text2 = this.namedToOfficial.get(text);
         return text2 == null ? text : text2;
      }

      if (this.directIntermediary) {
         String text3 = this.namedToIntermediary.get(text);
         return text3 == null ? text : text3;
      }

      if (this.fabric != null && this.namedToIntermediary.containsKey(text)) {
         String text4 = this.classNames.get(text);
         if (text4 != null) {
            return text4;
         }

         try {
            String text5 = ((String)this.fabricClass.invoke(this.fabric, "intermediary", this.namedToIntermediary.get(text).replace('/', '.')))
               .replace('.', '/');
            this.classNames.put(text, text5);
            return text5;
         } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("Could not map Minecraft class " + text, exception);
         }
      } else {
         return text;
      }
   }

   @Override
   public String mapFieldName(String text, String text2, String text3) {
      if (this.namespace.equals("named")) {
         return text2;
      }

      Map fieldNames2 = this.fieldNames;
      String text4 = text + "/" + text2;
      String text5 = (String)fieldNames2.get(text4);
      if (text5 != null) {
         return text5;
      }

      String text6 = this.declaring(this.fields, text, text2);
      RuntimeNamespace.Member member = text6 == null ? null : this.fields.get(text6 + "/" + text2);
      String text7 = text2;
      if (member != null) {
         if (this.namespace.equals("notch")) {
            text7 = member.official;
         } else if (this.directIntermediary) {
            text7 = member.intermediary;
         } else if (this.namespace.equals("srg")) {
            String text8 = this.srgFields.get(text6 + "/" + text2);
            if (text8 != null) {
               text7 = text8;
            }
         } else {
            try {
               text7 = (String)this.fabricField
                  .invoke(this.fabric, "intermediary", this.namedToIntermediary.get(member.owner).replace('/', '.'), member.intermediary, member.descriptor);
            } catch (ReflectiveOperationException exception) {
               throw new IllegalStateException("Could not map Minecraft field " + text + "/" + text2, exception);
            }
         }
      }

      fieldNames2.put(text4, text7);
      return text7;
   }

   @Override
   public String mapMethodName(String text, String text2, String text3) {
      if (text2.startsWith("<")) {
         return text2;
      }

      if (this.namespace.equals("named")) {
         return text2;
      }

      Map methodNames2 = this.methodNames;
      String text4 = text + "/" + text2 + text3;
      String text5 = (String)methodNames2.get(text4);
      if (text5 != null) {
         return text5;
      }

      String text6 = this.declaring(this.methods, text, text2 + text3);
      RuntimeNamespace.Member member = text6 == null ? null : this.methods.get(text6 + "/" + text2 + text3);
      String text7 = text2;
      if (member != null) {
         if (this.namespace.equals("notch")) {
            text7 = member.official;
         } else if (this.directIntermediary) {
            text7 = member.intermediary;
         } else if (this.namespace.equals("srg")) {
            String text8 = this.srgMethods.get(text6 + "/" + text2 + text3);
            if (text8 != null) {
               text7 = text8;
            }
         } else {
            try {
               text7 = (String)this.fabricMethod
                  .invoke(this.fabric, "intermediary", this.namedToIntermediary.get(member.owner).replace('/', '.'), member.intermediary, member.descriptor);
            } catch (ReflectiveOperationException exception) {
               throw new IllegalStateException("Could not map Minecraft method " + text + "/" + text2, exception);
            }
         }
      }

      methodNames2.put(text4, text7);
      return text7;
   }

   private String declaring(Map<String, ?> map, String text, String text2) {
      ArrayDeque arrayDeque = new ArrayDeque();
      HashSet hashSet = new HashSet();
      arrayDeque.add(text);

      while (!arrayDeque.isEmpty()) {
         String text3 = (String)arrayDeque.removeFirst();
         if (hashSet.add(text3)) {
            if (map.containsKey(text3 + "/" + text2)) {
               return text3;
            }

            List<String> list = this.parents.get(text3);
            if (list != null) {
               for (String text4 : list) {
                  if (!text4.isEmpty()) {
                     arrayDeque.addLast(text4);
                  }
               }
            }
         }
      }

      return null;
   }

   void addPayloadHierarchy(JarFile jarFile) throws IOException {
      Enumeration enumeration = jarFile.entries();

      while (enumeration.hasMoreElements()) {
         JarEntry jarEntry = (JarEntry)enumeration.nextElement();
         if (jarEntry.getName().endsWith(".class")) {
            try (InputStream inputStream = jarFile.getInputStream(jarEntry)) {
               ClassReader classReader = new ClassReader(inputStream);
               ArrayList arrayList = new ArrayList();
               if (classReader.getSuperName() != null) {
                  arrayList.add(classReader.getSuperName());
               }

               arrayList.addAll(Arrays.asList(classReader.getInterfaces()));
               this.parents.put(classReader.getClassName(), arrayList);
            }
         }
      }

      this.clearMemberNames();
   }

   void addScriptHierarchy(byte[] bytes) {
      ClassReader classReader = new ClassReader(bytes);
      ArrayList arrayList = new ArrayList();
      if (classReader.getSuperName() != null) {
         arrayList.add(classReader.getSuperName());
      }

      arrayList.addAll(Arrays.asList(classReader.getInterfaces()));
      this.parents.put(classReader.getClassName(), arrayList);
      this.clearMemberNames();
   }

   private void clearMemberNames() {
      this.fieldNames = new ConcurrentHashMap<>();
      this.methodNames = new ConcurrentHashMap<>();
   }

   String methodSelector(String text, String text2) {
      int index = text2.indexOf(40);
      if (index >= 0) {
         return this.mapMethodName(text, text2.substring(0, index), text2.substring(index)) + this.mapMethodDesc(text2.substring(index));
      }

      HashSet hashSet = new HashSet();
      List<String> list = this.methodDescriptors.get(text + "/" + text2);
      if (list != null) {
         for (String text3 : list) {
            hashSet.add(this.mapMethodName(text, text2, text3));
         }
      }

      if (hashSet.isEmpty()) {
         return text2;
      } else if (hashSet.size() != 1) {
         throw new IllegalStateException("Ambiguous method mapping: " + text + "/" + text2);
      } else {
         return (String)hashSet.iterator().next();
      }
   }

   List<String> methodSelectors(String text, String text2) {
      if (text2.indexOf(40) >= 0) {
         return Collections.singletonList(this.methodSelector(text, text2));
      }

      ArrayList arrayList = new ArrayList();
      HashSet hashSet = new HashSet();
      HashSet hashSet2 = new HashSet();
      ArrayDeque arrayDeque = new ArrayDeque();
      arrayDeque.add(text);

      while (!arrayDeque.isEmpty()) {
         String text3 = (String)arrayDeque.removeFirst();
         if (hashSet.add(text3)) {
            List<String> list = this.methodDescriptors.get(text3 + "/" + text2);
            if (list != null) {
               for (String text4 : list) {
                  if (hashSet2.add(text4)) {
                     arrayList.add(this.mapMethodName(text, text2, text4) + this.mapMethodDesc(text4));
                  }
               }
            }

            List<String> list2 = this.parents.get(text3);
            if (list2 != null) {
               for (String text5 : list2) {
                  if (!text5.isEmpty()) {
                     arrayDeque.addLast(text5);
                  }
               }
            }
         }
      }

      return arrayList.isEmpty() ? Collections.singletonList(text2) : arrayList;
   }

   String memberSelector(String text) {
      if (!text.startsWith("L")) {
         return text;
      } else {
         int index = text.indexOf(59);
         if (index < 0) {
            return text;
         } else {
            String text2 = text.substring(1, index);
            String text3 = text.substring(index + 1);
            int index2 = text3.indexOf(40);
            int index3 = text3.indexOf(58);
            if (index2 >= 0) {
               return "L"
                  + this.map(text2)
                  + ";"
                  + this.mapMethodName(text2, text3.substring(0, index2), text3.substring(index2))
                  + this.mapMethodDesc(text3.substring(index2));
            } else {
               return index3 >= 0
                  ? "L"
                     + this.map(text2)
                     + ";"
                     + this.mapFieldName(text2, text3.substring(0, index3), text3.substring(index3 + 1))
                     + ":"
                     + this.mapDesc(text3.substring(index3 + 1))
                  : "L" + this.map(text2) + ";" + text3;
            }
         }
      }
   }

   Map<String, String> classAliases() {
      HashMap hashMap = new HashMap();

      for (String text : this.namedToOfficial.keySet()) {
         hashMap.put(this.map(text).replace('/', '.'), text.replace('/', '.'));
      }

      return hashMap;
   }

   boolean equivalentField(String text, String text2, String text3, String text4) {
      if (text4.startsWith("L") && text4.indexOf(59) >= 0 && text4.indexOf(58) >= 0) {
         int index = text4.indexOf(59);
         int index2 = text4.indexOf(58);
         if (!text3.equals(text4.substring(index2 + 1))) {
            return false;
         }

         try {
            return this.field(text, text2).equals(this.field(text4.substring(1, index), text4.substring(index + 1, index2)));
         } catch (ReflectiveOperationException exception) {
            return false;
         }
      } else {
         return false;
      }
   }

   private Field field(String text, String text2) throws ReflectiveOperationException {
      for (Class type = Class.forName(text.replace('/', '.'), false, this.gameLoader); type != null; type = type.getSuperclass()) {
         try {
            return type.getDeclaredField(text2);
         } catch (NoSuchFieldException exception) {
         }
      }

      throw new NoSuchFieldException(text + "/" + text2);
   }

   boolean assignable(String text, String text2) {
      try {
         return Class.forName(text2.replace('/', '.'), false, this.gameLoader).isAssignableFrom(Class.forName(text.replace('/', '.'), false, this.gameLoader));
      } catch (ReflectiveOperationException | LinkageError exception) {
         return false;
      }
   }

   boolean equivalentMethod(String text, String text2, String text3, String text4) {
      if (text4.startsWith("L") && text4.indexOf(59) >= 0 && text4.indexOf(40) >= 0) {
         int index = text4.indexOf(59);
         int index2 = text4.indexOf(40);
         if (!text3.equals(text4.substring(index2))) {
            return false;
         }

         try {
            return this.method(text, text2, text3).equals(this.method(text4.substring(1, index), text4.substring(index + 1, index2), text3));
         } catch (ReflectiveOperationException exception) {
            return false;
         }
      } else {
         return false;
      }
   }

   private Method method(String text, String text2, String text3) throws ReflectiveOperationException {
      Class[] types = MethodType.fromMethodDescriptorString(text3, this.gameLoader).parameterArray();

      for (Class type = Class.forName(text.replace('/', '.'), false, this.gameLoader); type != null; type = type.getSuperclass()) {
         try {
            return type.getDeclaredMethod(text2, types);
         } catch (NoSuchMethodException exception) {
         }
      }

      throw new NoSuchMethodException(text + "/" + text2);
   }

   Map<String, Map<String, String>> fieldAliases(JarFile jarFile) throws IOException {
      HashMap hashMap = new HashMap();

      String text;
      try (
         InputStream jarEntry = jarFile.getInputStream(jarFile.getJarEntry("META-INF/raveninjection/fields.tsv.gz"));
         BufferedReader bufferedReader = new BufferedReader(new InputStreamReader(new GZIPInputStream(jarEntry), StandardCharsets.UTF_8));
      ) {
         while ((text = bufferedReader.readLine()) != null) {
            String[] texts = text.split("\t");
            String text2 = this.intermediaryToNamed.get(texts[0]);
            if (text2 != null) {
               String text3 = this.mapFieldName(text2, texts[3], remapDescriptor(texts[2], this.intermediaryToNamed));
               String text4 = this.map(text2).replace('/', '.');
               Map map2 = (Map)hashMap.get(text4);
               if (map2 == null) {
                  map2 = new HashMap();
                  hashMap.put(text4, map2);
               }

               map2.put(texts[3], text3);
               map2.put(texts[4], text3);
            }
         }
      }

      return hashMap;
   }

   Map<String, Object> verify(Class<?> type) throws Exception {
      String text = "net/minecraft/client/Minecraft";
      if (!this.map(text).replace('/', '.').equals(type.getName())) {
         throw new IllegalStateException("Minecraft class mapping mismatch");
      }

      String text2 = this.mapMethodName(text, "getMinecraft", "()Lnet/minecraft/client/Minecraft;");
      Method declaredMethod = type.getDeclaredMethod(text2);
      declaredMethod.setAccessible(true);
      Object object = declaredMethod.invoke(null);
      if (!type.isInstance(object)) {
         throw new IllegalStateException("Minecraft singleton mapping mismatch");
      }

      for (String text3 : new String[]{"gameSettings", "fontRendererObj", "currentScreen", "timer", "mcDataDir"}) {
         String text4 = this.mapFieldName(text, text3, "");
         type.getDeclaredField(text4);
      }

      String text5 = this.mapFieldName("net/minecraft/client/entity/EntityPlayerSP", "rotationYaw", "F");
      Class type2 = Class.forName(this.map("net/minecraft/client/entity/EntityPlayerSP").replace('/', '.'), false, this.gameLoader);
      boolean flag = false;

      for (Class type3 = type2; type3 != null; type3 = type3.getSuperclass()) {
         try {
            type3.getDeclaredField(text5);
            flag = true;
            break;
         } catch (NoSuchFieldException exception) {
         }
      }

      if (!flag) {
         throw new IllegalStateException("Inherited player field mapping mismatch");
      }

      LinkedHashMap linkedHashMap = new LinkedHashMap();
      linkedHashMap.put("verifiedNamespace", this.namespace);
      linkedHashMap.put("singletonMapped", true);
      linkedHashMap.put("privateAndInheritedFieldsMapped", true);
      linkedHashMap.put("classMappingCount", this.namedToOfficial.size());
      return linkedHashMap;
   }

   private static List<String> read(String text) throws IOException {
      InputStream resourceAsStream = RuntimeNamespace.class.getClassLoader().getResourceAsStream(text);
      if (resourceAsStream == null) {
         throw new IOException("Runtime mapping metadata is missing: " + text);
      }

      ArrayList arrayList = new ArrayList();

      String text2;
      try (BufferedReader bufferedReader = new BufferedReader(new InputStreamReader(new GZIPInputStream(resourceAsStream), StandardCharsets.UTF_8))) {
         while ((text2 = bufferedReader.readLine()) != null) {
            arrayList.add(text2);
         }
      }

      return arrayList;
   }

   private static String remapDescriptor(String text, Map<String, String> map) {
      StringBuilder stringBuilder = new StringBuilder();

      for (int i = 0; i < text.length(); i++) {
         char character = text.charAt(i);
         stringBuilder.append(character);
         if (character == 'L') {
            int index = text.indexOf(59, i);
            String text2 = text.substring(i + 1, index);
            String text3 = (String)map.get(text2);
            stringBuilder.append(text3 == null ? text2 : text3).append(';');
            i = index;
         }
      }

      return stringBuilder.toString();
   }

   private static final class Member {
      final String owner;
      final String official;
      final String intermediary;
      final String descriptor;

      Member(String text, String text2, String text3, String text4) {
         this.owner = text;
         this.official = text2;
         this.intermediary = text3;
         this.descriptor = text4;
      }
   }
}
