package io.github.raveninjection.agent;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.lang.instrument.Instrumentation;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map.Entry;
import java.util.concurrent.Callable;
import java.util.jar.JarFile;

public final class RavenAgent {
   private static final Object LOCK = new Object();
   private static volatile Instrumentation instrumentation;
   private static volatile boolean resident;
   private static InjectedSession session;
   private static Runnable release;
   private static Path activeStatus;
   private static boolean streamAttempt;

   private RavenAgent() {
   }

   public static void premain(String text, Instrumentation instrumentation) {
      agentmain(text, instrumentation);
   }

   public static void agentmain(String text, Instrumentation instrumentation) {
      synchronized (LOCK) {
         Path path = null;
         streamAttempt = false;

         try {
            Map request = readRequest(Paths.get(text));
            path = Paths.get(required(request, "status"));
            boolean flag = "inject".equals(request.get("mode"));

            try (StartupProgress startupProgress = flag ? StartupProgress.start(path) : null) {
               RavenAgent.instrumentation = instrumentation;
               Map map = inspect(instrumentation, (String)request.get("clientHint"));
               if (!Boolean.TRUE.equals(map.get("minecraftDetected"))) {
                  throw new IllegalStateException("Minecraft 1.8.9 was not found in the selected instance");
               }

               map.put("clientLoaded", false);
               if ("detach".equals(request.get("mode"))) {
                  Class type = null;

                  for (Class type2 : instrumentation.getAllLoadedClasses()) {
                     if (type2.getName().equals("net.minecraft.client.Minecraft") || type2.getName().equals("ave")) {
                        type = type2;
                     }
                  }

                  ClassLoader classLoader = RuntimeStateProbe.payload(type);
                  if (classLoader == null) {
                     map.put("alreadyDetached", true);
                     map.put("detached", true);
                     map.put("stage", "detached");
                     map.put("message", "Not injected");
                  } else {
                     Class type3 = Class.forName("io.github.raveninjection.client.runtime.InjectionRuntime", false, classLoader);

                     try {
                        map.putAll((Map)type3.getMethod("detach").invoke(null));
                     } catch (NoSuchMethodException exception) {
                        throw new IllegalStateException("This injected build predates Detach. Restart Minecraft and inject the updated build.");
                     }
                  }

                  writeReport(path, map);
                  return;
               }

               if ("prepare-benchmark".equals(request.get("mode"))) {
                  Class type4 = null;

                  for (Class type5 : instrumentation.getAllLoadedClasses()) {
                     if (type5.getName().equals("net.minecraft.client.Minecraft") || type5.getName().equals("ave")) {
                        type4 = type5;
                     }
                  }

                  map.putAll(
                     BenchmarkProbe.prepare(
                        instrumentation,
                        type4,
                        Paths.get(required(request, "hooks")),
                        Paths.get(required(request, "core")),
                        Paths.get(required(request, "qaArchive"))
                     )
                  );
                  map.put("stage", "frame-probed");
                  map.put("message", "Benchmark fixture inspected");
                  writeReport(path, map);
                  return;
               }

               if (!"benchmark".equals(request.get("mode")) && !"frame-stalls".equals(request.get("mode"))) {
                  if (!"qa-start".equals(request.get("mode")) && !"qa-stop".equals(request.get("mode"))) {
                     if ("script-probe".equals(request.get("mode"))) {
                        Class type6 = null;

                        for (Class type7 : instrumentation.getAllLoadedClasses()) {
                           if (type7.getName().equals("net.minecraft.client.Minecraft") || type7.getName().equals("ave")) {
                              type6 = type7;
                           }
                        }

                        map.putAll(ScriptProbe.run(instrumentation, type6, Paths.get(required(request, "hooks"))));
                        map.put("clientLoaded", true);
                        map.put("stage", "state-probed");
                        map.put("message", "Runtime scripts verified");
                        writeReport(path, map);
                        return;
                     }

                     if (!"key-trace-start".equals(request.get("mode")) && !"key-trace-stop".equals(request.get("mode"))) {
                        if ("state-probe".equals(request.get("mode"))) {
                           Class type8 = null;

                           for (Class type9 : instrumentation.getAllLoadedClasses()) {
                              if (type9.getName().equals("net.minecraft.client.Minecraft") || type9.getName().equals("ave")) {
                                 type8 = type9;
                              }
                           }

                           map.putAll(RuntimeStateProbe.run(instrumentation, type8, Paths.get(required(request, "hooks"))));
                           map.put("clientLoaded", Boolean.TRUE.equals(map.get("ready")));
                           map.put("stage", "state-probed");
                           map.put("message", "Injected runtime state inspected");
                           writeReport(path, map);
                           return;
                        }

                        if ("probe".equals(request.get("mode"))) {
                           map.put("stage", "runtime-probed");
                           map.put("message", "Minecraft runtime verified");
                           writeReport(path, map);
                           return;
                        }

                        if ("frame-probe".equals(request.get("mode"))) {
                           Class type10 = null;

                           for (Class type11 : instrumentation.getAllLoadedClasses()) {
                              if (type11.getName().equals("net.minecraft.client.Minecraft") || type11.getName().equals("ave")) {
                                 type10 = type11;
                              }
                           }

                           map.putAll(FrameProbe.run(instrumentation, type10, Paths.get(required(request, "hooks"))));
                           map.put("stage", "frame-probed");
                           map.put("message", "Game thread and OpenGL verified");
                           writeReport(path, map);
                           return;
                        }

                        if ("mapping-probe".equals(request.get("mode"))) {
                           Class type12 = null;

                           for (Class type13 : instrumentation.getAllLoadedClasses()) {
                              if (type13.getName().equals("net.minecraft.client.Minecraft") || type13.getName().equals("ave")) {
                                 type12 = type13;
                              }
                           }

                           map.putAll(new RuntimeNamespace(type12).verify(type12));
                           map.put("stage", "mapping-probed");
                           map.put("message", "Minecraft runtime mappings verified");
                           writeReport(path, map);
                           return;
                        }

                        String text2 = (String)request.get("core");
                        if (text2 != null && Files.isRegularFile(Paths.get(text2))) {
                           if ("payload-probe".equals(request.get("mode"))) {
                              Class type14 = null;

                              for (Class type15 : instrumentation.getAllLoadedClasses()) {
                                 if (type15.getName().equals("net.minecraft.client.Minecraft") || type15.getName().equals("ave")) {
                                    type14 = type15;
                                 }
                              }

                              RuntimeNamespace runtimeNamespace = new RuntimeNamespace(type14);

                              try (PayloadLoader payloadLoader = new PayloadLoader(Paths.get(text2), type14.getClassLoader(), runtimeNamespace)) {
                                 map.putAll(payloadLoader.verify());
                              }

                              map.put("stage", "payload-probed");
                              map.put("message", "Portable client classes and UI resources linked");
                              writeReport(path, map);
                              return;
                           }

                           if (!"schema-probe".equals(request.get("mode")) && !"schema-all-probe".equals(request.get("mode"))) {
                              if (!"weave-all-probe".equals(request.get("mode"))) {
                                 if ("weave-probe".equals(request.get("mode"))) {
                                    Class type16 = null;

                                    for (Class type17 : instrumentation.getAllLoadedClasses()) {
                                       if (type17.getName().equals("net.minecraft.client.Minecraft") || type17.getName().equals("ave")) {
                                          type16 = type17;
                                       }
                                    }

                                    map.putAll(WeaveProbe.run(instrumentation, type16, Paths.get(text2), path.getParent()));
                                    map.put("stage", "weave-probed");
                                    map.put("message", "Source mixin transformation verified");
                                    writeReport(path, map);
                                    return;
                                 }

                                 Class type18 = null;

                                 for (Class type19 : instrumentation.getAllLoadedClasses()) {
                                    if (type19.getName().equals("net.minecraft.client.Minecraft") || type19.getName().equals("ave")) {
                                       type18 = type19;
                                    }
                                 }

                                 ClassLoader classLoader2 = RuntimeStateProbe.payload(type18);
                                 if (classLoader2 != null) {
                                    boolean flag2;
                                    try {
                                       Class type20 = Class.forName("io.github.raveninjection.client.runtime.Lifecycle", false, classLoader2);
                                       flag2 = Boolean.TRUE.equals(type20.getMethod("initialized").invoke(null));
                                    } catch (LinkageError | ReflectiveOperationException exception2) {
                                       throw new IllegalStateException(
                                          "A previous Raven injection did not unload cleanly; restart this Minecraft instance", exception2
                                       );
                                    }

                                    if (!flag2) {
                                       throw new IllegalStateException("A previous Raven injection has not finished; restart this Minecraft instance");
                                    }

                                    Class type21 = Class.forName("io.github.raveninjection.client.runtime.InjectionRuntime", false, classLoader2);
                                    map.put("registeredModules", type21.getMethod("moduleCount").invoke(null));
                                    map.put("clientLoaded", true);
                                    map.put("alreadyInjected", true);
                                    map.put("stage", "ready");
                                    map.put("message", "Already injected");
                                    writeReport(path, map);
                                    return;
                                 }

                                 boolean flag3 = !"off".equals(request.get("streamSpoof"));
                                 if (flag3) {
                                    try (JarFile jarFile = new JarFile(text2)) {
                                       streamAttempt = jarFile.getJarEntry("raveninjection-stream.mixins.json") != null;
                                    }
                                 }

                                 session = InjectedSession.install(
                                    instrumentation, type18, Paths.get(text2), Paths.get(required(request, "hooks")), map, flag3, path.getParent()
                                 );
                                 streamAttempt = false;
                                 resident = true;
                                 activeStatus = path;
                                 Class.forName("io.github.raveninjection.client.runtime.InjectionRuntime", false, session.plan.payload)
                                    .getMethod("configureDetach", Callable.class)
                                    .invoke(null, (Callable<?>)RavenAgent::detachResident);
                                 map.put("clientLoaded", true);
                                 map.put("stage", "ready");
                                 map.put("message", "Injected");
                                 writeReport(path, map);
                                 return;
                              }

                              Class type22 = null;

                              for (Class type23 : instrumentation.getAllLoadedClasses()) {
                                 if (type23.getName().equals("net.minecraft.client.Minecraft") || type23.getName().equals("ave")) {
                                    type22 = type23;
                                 }
                              }

                              try (WeavePlan weavePlan = new WeavePlan(instrumentation, type22, Paths.get(text2), false)) {
                                 map.putAll(weavePlan.report());
                                 weavePlan.writeFailures(path.getParent());
                                 if (!weavePlan.failures.isEmpty()) {
                                    weavePlan.snapshot(instrumentation, path.resolveSibling("bytecode"));
                                 }

                                 map.put("stage", weavePlan.failures.isEmpty() ? "weave-probed" : "error");
                                 map.put("message", weavePlan.failures.isEmpty() ? "All source mixins transformed" : "Source hooks need runtime adaptation");
                              }

                              writeReport(path, map);
                              return;
                           }

                           Class type24 = null;

                           for (Class type25 : instrumentation.getAllLoadedClasses()) {
                              if (type25.getName().equals("net.minecraft.client.Minecraft") || type25.getName().equals("ave")) {
                                 type24 = type25;
                              }
                           }

                           boolean flag4 = "schema-all-probe".equals(request.get("mode"));
                           map.putAll(FrameSchemaProbe.run(instrumentation, type24, Paths.get(text2), Paths.get(required(request, "hooks")), flag4));
                           map.put("stage", "schema-probed");
                           map.put("message", flag4 ? "Source hook schemas and links verified" : "Source frame hooks executed and restored");
                           writeReport(path, map);
                           return;
                        }

                        throw new IllegalStateException("The injectable client payload is missing from this development build");
                     }

                     Class type26 = null;

                     for (Class type27 : instrumentation.getAllLoadedClasses()) {
                        if (type27.getName().equals("net.minecraft.client.Minecraft") || type27.getName().equals("ave")) {
                           type26 = type27;
                        }
                     }

                     map.putAll(KeyInputProbe.run(instrumentation, type26, Paths.get(required(request, "hooks")), "key-trace-start".equals(request.get("mode"))));
                     map.put("clientLoaded", true);
                     map.put("stage", "state-probed");
                     map.put("message", "Input probe updated");
                     writeReport(path, map);
                     return;
                  }

                  Class type28 = null;

                  for (Class type29 : instrumentation.getAllLoadedClasses()) {
                     if (type29.getName().equals("net.minecraft.client.Minecraft") || type29.getName().equals("ave")) {
                        type28 = type29;
                     }
                  }

                  boolean flag5 = "qa-start".equals(request.get("mode"));
                  map.putAll(
                     QaProbe.run(instrumentation, type28, Paths.get(required(request, "hooks")), flag5 ? Paths.get(required(request, "qaArchive")) : null, flag5)
                  );
                  map.put("clientLoaded", true);
                  map.put("stage", "state-probed");
                  map.put("message", flag5 ? "Isolated QA harness started" : "QA harness stopped");
                  writeReport(path, map);
                  return;
               }

               Class type30 = null;

               for (Class type31 : instrumentation.getAllLoadedClasses()) {
                  if (type31.getName().equals("net.minecraft.client.Minecraft") || type31.getName().equals("ave")) {
                     type30 = type31;
                  }
               }

               map.putAll(BenchmarkProbe.run(instrumentation, type30, Paths.get(required(request, "hooks")), "frame-stalls".equals(request.get("mode"))));
               map.put("stage", "frame-probed");
               map.put("message", "Game-loop sample measured");
               writeReport(path, map);
               return;
            }
         } catch (Throwable exception3) {
            Throwable throwable = exception3;
            if (path != null) {
               try {
                  LinkedHashMap linkedHashMap = new LinkedHashMap();
                  linkedHashMap.put("stage", "error");
                  linkedHashMap.put("clientLoaded", false);
                  linkedHashMap.put("message", throwable.getMessage() == null ? throwable.getClass().getSimpleName() : throwable.getMessage());
                  linkedHashMap.put("error", throwable.getClass().getName());
                  if (Files.isRegularFile(path.resolveSibling("hook-mappings.txt"))) {
                     linkedHashMap.put("sourceHookDiagnostics", Arrays.asList("weave-failures.txt", "weave-members.txt", "hook-mappings.txt"));
                  }

                  if (streamAttempt && throwable.getSuppressed().length == 0) {
                     linkedHashMap.put("streamSpoofFallback", true);
                  }

                  writeReport(path, linkedHashMap);
                  StringWriter stringWriter = new StringWriter();
                  throwable.printStackTrace(new PrintWriter(stringWriter));
                  Files.write(path.resolveSibling("failure.txt"), stringWriter.toString().getBytes(StandardCharsets.UTF_8));
               } catch (IOException exception4) {
               }
            }
         }
      }
   }

   public static Instrumentation instrumentation() {
      return instrumentation;
   }

   public static boolean resident() {
      return resident;
   }

   public static void configureRelease(Runnable runnable) {
      release = runnable;
   }

   private static Map<String, Object> detachResident() throws Exception {
      synchronized (LOCK) {
         if (session == null) {
            throw new IllegalStateException("There is no active injection session");
         }

         Map map = session.detach();
         session = null;
         resident = false;
         if (activeStatus != null) {
            try {
               writeReport(activeStatus, map);
            } catch (IOException exception) {
               map.put("statusWriteWarning", exception.toString());
            }
         }

         activeStatus = null;
         Runnable runnable = release;
         release = null;
         if (runnable != null) {
            runnable.run();
         }

         return map;
      }
   }

   private static Map<String, Object> inspect(Instrumentation instrumentation, String text) {
      LinkedHashMap linkedHashMap = new LinkedHashMap();
      ArrayList arrayList = new ArrayList();
      Class type = null;
      boolean flag = false;
      boolean flag2 = false;
      boolean flag3 = false;
      boolean flag4 = false;
      boolean flag5 = false;
      boolean flag6 = false;
      boolean flag7 = false;

      for (Class type2 : instrumentation.getAllLoadedClasses()) {
         String name2 = type2.getName();
         if (name2.equals("net.minecraft.client.Minecraft") || name2.equals("ave")) {
            if (type == null || name2.equals("net.minecraft.client.Minecraft")) {
               type = type2;
            }

            arrayList.add(name2);
         }

         flag |= name2.startsWith("com.moonsworth.lunar.") || name2.startsWith("lunar.");
         flag2 |= name2.startsWith("net.badlion.") || name2.startsWith("com.badlion.");
         flag3 |= name2.startsWith("net.minecraftforge.fml.");
         flag4 |= name2.startsWith("net.fabricmc.loader.");
         flag5 |= name2.startsWith("net.oneclient.") || name2.startsWith("com.oneclient.") || name2.startsWith("org.polyfrost.oneclient.");
         flag6 |= name2.startsWith("io.github.arcadium.runtime.") || name2.startsWith("io.github.arcadiumclient.") || name2.startsWith("dev.arcadium.");
         flag7 |= name2.startsWith("dev.aetheris.");
      }

      String property = System.getProperty("sun.java.command", "").toLowerCase(Locale.ROOT);
      String property2 = System.getProperty("java.class.path", "").toLowerCase(Locale.ROOT);
      flag5 |= property.contains("oneclient") || property2.contains("oneclient") || "OneClient".equals(text);
      flag6 |= flag4 && "Arcadium".equals(text);
      String text2 = flag2 ? "Badlion" : (flag ? "Lunar" : (flag7 ? "Aetheris" : (flag6 ? "Arcadium" : (flag5 ? "OneClient" : (flag3 ? "Forge" : "Vanilla")))));
      linkedHashMap.put("client", text2);
      linkedHashMap.put("javaVersion", System.getProperty("java.version", "unknown"));
      linkedHashMap.put("vm", System.getProperty("java.vm.name", "unknown"));
      linkedHashMap.put("architecture", System.getProperty("os.arch", "unknown"));
      linkedHashMap.put("pid", ManagementFactory.getRuntimeMXBean().getName().split("@", 2)[0]);
      linkedHashMap.put("minecraftDetected", type != null);
      linkedHashMap.put("minecraftCandidates", arrayList);
      linkedHashMap.put("namespace", type == null ? "unknown" : (type.getName().equals("ave") ? "notch" : "named-or-srg"));
      linkedHashMap.put("classLoader", type != null && type.getClassLoader() != null ? type.getClassLoader().getClass().getName() : "bootstrap");
      linkedHashMap.put("retransformSupported", instrumentation.isRetransformClassesSupported());
      linkedHashMap.put("redefineSupported", instrumentation.isRedefineClassesSupported());
      linkedHashMap.put("minecraftModifiable", type != null && instrumentation.isModifiableClass(type));
      return linkedHashMap;
   }

   private static Map<String, String> readRequest(Path path) throws IOException {
      LinkedHashMap linkedHashMap = new LinkedHashMap();

      for (String text : Files.readAllLines(path, StandardCharsets.UTF_8)) {
         int index = text.indexOf(61);
         if (index > 0) {
            linkedHashMap.put(text.substring(0, index), text.substring(index + 1));
         }
      }

      return linkedHashMap;
   }

   private static String required(Map<String, String> map, String text) {
      String text2 = (String)map.get(text);
      if (text2 != null && !text2.isEmpty()) {
         return text2;
      } else {
         throw new IllegalArgumentException("Missing bootstrap field: " + text);
      }
   }

   private static void writeReport(Path path, Map<String, Object> map) throws IOException {
      StringBuilder stringBuilder = new StringBuilder("{");

      for (Entry entry : map.entrySet()) {
         if (stringBuilder.length() > 1) {
            stringBuilder.append(',');
         }

         stringBuilder.append(quote((String)entry.getKey())).append(':');
         Object value = entry.getValue();
         if (value instanceof Boolean || value instanceof Number) {
            stringBuilder.append(value);
         } else if (value instanceof List) {
            stringBuilder.append('[');

            for (Object object : (List)value) {
               if (stringBuilder.charAt(stringBuilder.length() - 1) != '[') {
                  stringBuilder.append(',');
               }

               stringBuilder.append(quote(String.valueOf(object)));
            }

            stringBuilder.append(']');
         } else {
            stringBuilder.append(quote(String.valueOf(value)));
         }
      }

      stringBuilder.append('}');
      Path sibling = path.resolveSibling("status.pending");
      Files.write(sibling, stringBuilder.toString().getBytes(StandardCharsets.UTF_8));

      try {
         Files.move(sibling, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
      } catch (AtomicMoveNotSupportedException exception) {
         Files.move(sibling, path, StandardCopyOption.REPLACE_EXISTING);
      }

      Files.write(path.resolveSibling("message.txt"), String.valueOf(map.get("message")).getBytes(StandardCharsets.UTF_8));
   }

   private static String quote(String text) {
      StringBuilder stringBuilder = new StringBuilder("\"");

      for (int i = 0; i < text.length(); i++) {
         char character = text.charAt(i);
         if (character == '"' || character == '\\') {
            stringBuilder.append('\\').append(character);
         } else if (character == '\n') {
            stringBuilder.append("\\n");
         } else if (character == '\r') {
            stringBuilder.append("\\r");
         } else if (character == '\t') {
            stringBuilder.append("\\t");
         } else if (character < ' ') {
            stringBuilder.append(String.format(Locale.ROOT, "\\u%04x", Integer.valueOf(character)));
         } else {
            stringBuilder.append(character);
         }
      }

      return stringBuilder.append('"').toString();
   }
}
