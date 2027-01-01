package keystrokesmod.script;

import io.github.raveninjection.client.platform.NativeRuntime;
import io.github.raveninjection.client.platform.NativeSymbols;
import io.github.raveninjection.client.runtime.ClientPaths;
import java.io.File;
import java.io.IOException;
import java.lang.invoke.MethodHandle;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import javax.tools.JavaFileManager;
import javax.tools.StandardJavaFileManager;
import keystrokesmod.Raven;
import keystrokesmod.script.ScriptCompilationCache.Entry;
import keystrokesmod.script.ScriptDefaults.modules;
import keystrokesmod.utility.Utils;

public class Script {
   public String name;
   public Class clazz;
   private volatile Script.CallbackIndex callbackIndex = new Script.CallbackIndex(null, null, Collections.emptyMap(), new ConcurrentHashMap<>());
   private long lastReportedError;
   private static final Method[] NO_CALLBACKS = new Method[0];
   public Object instance;
   public String scriptName;
   public String codeStr;
   public boolean error = false;
   public String compileError = "";
   public boolean usesLoadString = false;
   public long compilationNanos;
   public long loadingNanos;
   public boolean compilationCacheHit;
   public int STARTING_LINE;
   public ScriptEvents event;
   public File file;

   public Script(String name) {
      this.name = name;
      this.scriptName = "sc_" + name.replace(" ", "").replace(")", "_").replace("(", "_") + "_" + Utils.generateRandomString(5);
   }

   private Method[] callbacks(String name) {
      Class<?> owner = this.clazz;
      Object receiver = this.instance;
      if (owner != null && name != null) {
         Script.CallbackIndex index = this.callbackIndex;
         if (index.owner != owner || index.receiver != receiver) {
            synchronized (this) {
               index = this.callbackIndex;
               if (index.owner != owner || index.receiver != receiver) {
                  Map<String, List<Method>> grouped = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);

                  for (Method method : owner.getDeclaredMethods()) {
                     grouped.computeIfAbsent(method.getName(), ignored -> new ArrayList<>()).add(method);
                  }

                  Map<String, Method[]> compiled = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
                  grouped.forEach((key, methods) -> compiled.put(key, methods.toArray(Method[]::new)));
                  index = new Script.CallbackIndex(owner, receiver, compiled, new ConcurrentHashMap<>());
                  this.callbackIndex = index;
               }
            }
         }

         return index.methods.getOrDefault(name, NO_CALLBACKS);
      } else {
         return NO_CALLBACKS;
      }
   }

   public boolean run() {
      return this.compile(null) && this.load();
   }

   public boolean compile(ScriptDependencyIndex scriptDependencyIndex) {
      this.error = false;
      this.compileError = "";
      this.compilationNanos = this.loadingNanos = 0L;
      this.compilationCacheHit = false;

      try {
         if (this.scriptName != null && this.codeStr != null) {
            File file = new File(Raven.scriptManager.COMPILED_DIR);
            if (!file.exists() || !file.isDirectory()) {
               file.mkdirs();
            }

            if (Raven.scriptManager.compiler == null) {
               this.error = true;
               this.compileError = "No script compiler is available";
               return false;
            }

            ScriptDiagnosticListener scriptDiagnosticListener = new ScriptDiagnosticListener(this.STARTING_LINE);
            long time = System.nanoTime();
            Path path = ClientPaths.root().resolve("compiler-cache");
            String text = scriptDependencyIndex == null ? null : NativeRuntime.scriptDependencyContext();
            Entry entry2 = text == null
               ? null
               : ScriptCompilationCache.dependencyEntry(
                  path, text, this.scriptName, this.codeStr, NativeRuntime::renameCachedScript, scriptDependencyIndex::abi
               );
            Entry entry3 = ScriptCompilationCache.entry(
               path, NativeRuntime.scriptCacheContext(), this.scriptName, this.codeStr, NativeRuntime::renameCachedScript
            );
            boolean flag = entry2 != null && entry2.restore(file.toPath()) || entry3 != null && entry3.restore(file.toPath());
            this.compilationCacheHit = flag;
            if (!flag) {
               Path path2 = NativeRuntime.injected() ? new File(file, this.scriptName + ".java").toPath() : null;
               boolean flag2 = false;

               try (StandardJavaFileManager standardFileManager = Raven.scriptManager.compiler.getStandardFileManager(scriptDiagnosticListener, null, StandardCharsets.UTF_8)) {
                  ScriptDependencyRecorder scriptDependencyRecorder = entry2 == null ? null : new ScriptDependencyRecorder(standardFileManager);
                  JavaFileManager javaFileManager = scriptDependencyRecorder == null ? standardFileManager : scriptDependencyRecorder;
                  ArrayList arrayList = new ArrayList();
                  arrayList.add("-d");
                  arrayList.add(Raven.scriptManager.COMPILED_DIR);
                  arrayList.add("-encoding");
                  arrayList.add("UTF-8");
                  arrayList.addAll(NativeRuntime.compilerOptions());
                  arrayList.add("-classpath");
                  arrayList.add(NativeRuntime.compilerClasspath());
                  JavaSourceFromString javaSourceFromString;
                  if (path2 == null) {
                     javaSourceFromString = new JavaSourceFromString(this.scriptName, this.codeStr, this.STARTING_LINE);
                  } else {
                     Files.write(path2, this.codeStr.getBytes(StandardCharsets.UTF_8));
                     javaSourceFromString = new JavaSourceFromString(this.scriptName, this.codeStr, this.STARTING_LINE, path2.toUri());
                  }

                  flag = Raven.scriptManager.compiler.getTask(null, javaFileManager, scriptDiagnosticListener, arrayList, null, Arrays.asList(javaSourceFromString)).call();
                  if (flag && scriptDependencyRecorder != null) {
                     Map map = scriptDependencyIndex.dependencies(scriptDependencyRecorder.dependencies());
                     if (map != null) {
                        entry2.store(file.toPath(), NativeRuntime.scriptDependencyContext(), map);
                        flag2 = true;
                     }
                  }
               } finally {
                  if (path2 != null) {
                     Files.deleteIfExists(path2);
                  }
               }

               if (flag && !flag2 && entry3 != null) {
                  entry3.store(file.toPath(), NativeRuntime.scriptCacheContext());
               }
            }

            this.compilationNanos = System.nanoTime() - time;
            if (!flag) {
               this.error = true;
               this.compileError = scriptDiagnosticListener.errors();
               return false;
            } else {
               return true;
            }
         } else {
            this.error = true;
            this.compileError = "Script source is missing";
            return false;
         }
      } catch (Exception | LinkageError exception) {
         exception.printStackTrace();
         this.error = true;
         this.compileError = exception.toString();
         return false;
      }
   }

   public boolean load() {
      try {
         File file = new File(Raven.scriptManager.COMPILED_DIR);
         long time = System.nanoTime();
         this.registerGeneratedHierarchy(file);

         try (SecureClassLoader secureClassLoader = new SecureClassLoader(new URL[]{file.toURI().toURL()}, NativeRuntime.classLoader())) {
            this.clazz = secureClassLoader.loadClass(this.scriptName);
            this.loadGeneratedNestedClasses(secureClassLoader, file);
            this.instance = this.clazz.newInstance();
         } catch (Exception | LinkageError exception) {
            exception.printStackTrace();
            this.compileError = exception.toString();
            Utils.sendMessage("&7Script &b" + Utils.extractFileName(this.name) + " &ccould not be loaded&7. See the game log.");
            this.error = true;
            return false;
         } finally {
            this.loadingNanos = System.nanoTime() - time;
         }

         return true;
      } catch (Exception | LinkageError exception2) {
         exception2.printStackTrace();
         this.error = true;
         this.compileError = exception2.toString();
         return false;
      }
   }

   private Method callback(String name, Class<?> returnType, int arguments, boolean exactName) {
      for (Method method : this.callbacks(name)) {
         if ((!exactName || method.getName().equals(name)) && method.getParameterCount() == arguments && method.getReturnType() == returnType) {
            return method;
         }
      }

      return null;
   }

   private Object invokeCached(Method method, Object[] arguments) throws Throwable {
      Script.CallbackIndex index = this.callbackIndex;
      MethodHandle handle = index.invokers.get(method);
      if (handle == null) {
         handle = ScriptCallbacks.bind(method, index.receiver);
         MethodHandle existing = index.invokers.putIfAbsent(method, handle);
         if (existing != null) {
            handle = existing;
         }
      }

      return (Object)handle.invokeExact(arguments);
   }

   private void reportFailure(Throwable failure) {
      if (failure instanceof VirtualMachineError fatal) {
         throw fatal;
      } else if (failure instanceof ThreadDeath stopped) {
         throw stopped;
      } else {
         if (failure instanceof InvocationTargetException && failure.getCause() != null) {
            failure = failure.getCause();
         }

         long now = System.nanoTime();
         if (this.lastReportedError == 0L || now - this.lastReportedError >= 2000000000L) {
            this.lastReportedError = now;
            failure.printStackTrace();
            Utils.sendMessage("&7Runtime error during script &b" + this.name);
            Utils.sendMessage(" &7err: &c" + NativeSymbols.simpleName(failure.getClass()));
            StackTraceElement[] stack = failure.getStackTrace();
            if (stack.length != 0) {
               StackTraceElement location = stack[0];

               for (StackTraceElement element : stack) {
                  if (element.getClassName().equals(this.scriptName)) {
                     location = element;
                     break;
                  }
               }

               Utils.sendMessage(" &7line: &c" + (location.getLineNumber() - this.STARTING_LINE));
               Utils.sendMessage(" &7src: &c" + location.getMethodName());
            }
         }
      }
   }

   public int getBoolean(String name, Object... arguments) {
      if (this.clazz != null && this.instance != null) {
         try {
            Method method = this.callback(name, boolean.class, arguments.length, false);
            if (method != null) {
               return (Boolean)this.invokeCached(method, arguments) ? 1 : 0;
            }
         } catch (Throwable failure) {
            this.reportFailure(failure);
         }

         return -1;
      } else {
         return -1;
      }
   }

   public String getString(String name, Object... arguments) {
      if (this.clazz != null && this.instance != null) {
         try {
            Method method = this.callback(name, String.class, arguments.length, false);
            if (method != null) {
               return (String)this.invokeCached(method, arguments);
            }
         } catch (Throwable failure) {
            this.reportFailure(failure);
         }

         return null;
      } else {
         return null;
      }
   }

   public Float[] getFloatArray(String name, Object... arguments) {
      if (this.clazz != null && this.instance != null) {
         try {
            Method method = this.callback(name, Float[].class, arguments.length, true);
            if (method != null) {
               return (Float[])this.invokeCached(method, arguments);
            }
         } catch (Throwable failure) {
            this.reportFailure(failure);
         }

         return null;
      } else {
         return null;
      }
   }

   public void delete() {
      this.clazz = null;
      this.instance = null;
      this.callbackIndex = new Script.CallbackIndex(null, null, Collections.emptyMap(), new ConcurrentHashMap<>());
      File file = new File(Raven.scriptManager.COMPILED_DIR + File.separator + this.scriptName + ".class");
      if (file.exists()) {
         file.delete();
      }
   }

   public void setCode(String code) {
      this.STARTING_LINE = 0;
      StringBuilder fileCodeContents = new StringBuilder();
      Iterator<String> iterator = Raven.scriptManager.imports.iterator();

      while (iterator.hasNext()) {
         this.STARTING_LINE++;
         fileCodeContents.append("import ").append(iterator.next()).append(";\n");
      }

      fileCodeContents.append("import keystrokesmod.script.model.*;\n");
      fileCodeContents.append("import keystrokesmod.script.packet.clientbound.*;\n");
      fileCodeContents.append("import keystrokesmod.script.packet.serverbound.*;\n");
      String name = Utils.extractFileName(this.name);
      String text = EncryptedScripts.decode(code);
      String transformedCode = ScriptSourceTransformer.supportNestedTypes(text == null ? code : text);
      this.codeStr = fileCodeContents
         + "@SuppressWarnings(\"unchecked\")public class "
         + this.scriptName
         + " extends "
         + ScriptDefaults.class.getName()
         + " {public static final "
         + modules.class.getName().replace("$", ".")
         + " modules = new "
         + modules.class.getName().replace("$", ".")
         + "(\""
         + name
         + "\");public static final String scriptName = \""
         + name
         + "\";\n"
         + transformedCode
         + "\n}";
      this.STARTING_LINE += 4;
   }

   private void registerGeneratedHierarchy(File outputDirectory) throws IOException {
      if (NativeRuntime.injected()) {
         File[] classes = outputDirectory.listFiles(
            (folder, name) -> name.equals(this.scriptName + ".class") || name.startsWith(this.scriptName + "$") && name.endsWith(".class")
         );
         if (classes != null) {
            for (File type : classes) {
               NativeRuntime.registerScriptHierarchy(Files.readAllBytes(type.toPath()));
            }
         }
      }
   }

   private void loadGeneratedNestedClasses(SecureClassLoader classLoader, File outputDirectory) throws ClassNotFoundException {
      File[] nestedClassFiles = outputDirectory.listFiles((directory, fileNamex) -> fileNamex.startsWith(this.scriptName + "$") && fileNamex.endsWith(".class"));
      if (nestedClassFiles != null && nestedClassFiles.length != 0) {
         Arrays.sort(nestedClassFiles, Comparator.<File>comparingInt(classFile -> this.nestedClassDepth(classFile.getName())).thenComparing(File::getName));

         for (File nestedClassFile : nestedClassFiles) {
            String fileName = nestedClassFile.getName();
            classLoader.loadClass(fileName.substring(0, fileName.length() - ".class".length()));
         }
      }
   }

   private int nestedClassDepth(String fileName) {
      int depth = 0;

      for (int i = 0; i < fileName.length(); i++) {
         if (fileName.charAt(i) == '$') {
            depth++;
         }
      }

      return depth;
   }

   public boolean invoke(String name, Object... arguments) {
      if (this.clazz != null && this.instance != null) {
         try {
            Method method = this.callback(name, void.class, arguments.length, false);
            if (method != null) {
               Object ignored = this.invokeCached(method, arguments);
               return true;
            }
         } catch (Throwable failure) {
            this.reportFailure(failure);
         }

         return false;
      } else {
         return false;
      }
   }

   private record CallbackIndex(Class<?> owner, Object receiver, Map<String, Method[]> methods, ConcurrentMap<Method, MethodHandle> invokers) {
   }
}
