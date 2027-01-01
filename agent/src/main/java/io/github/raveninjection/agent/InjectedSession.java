package io.github.raveninjection.agent;

import io.github.raveninjection.asm.tree.ClassNode;
import java.io.IOException;
import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.Instrumentation;
import java.lang.instrument.UnmodifiableClassException;
import java.lang.reflect.InvocationTargetException;
import java.nio.file.Path;
import java.security.ProtectionDomain;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

final class InjectedSession {
   private final Instrumentation instrumentation;
   private final Class<?> minecraft;
   private boolean detached;
   final WeavePlan plan;
   final MethodLinks links;
   final Map<Class<?>, byte[]> patches = new LinkedHashMap<>();
   final List<SchemaExternalizer> schemas = new ArrayList<>();
   final ClassFileTransformer transformer;
   boolean installed;

   private InjectedSession(Instrumentation instrumentation, Class<?> type, Path path, Path path2, Map<String, Object> map, boolean flag, Path path3) throws Exception {
      this.instrumentation = instrumentation;
      this.minecraft = type;
      this.plan = new WeavePlan(instrumentation, type, path, false, flag);
      map.putAll(this.plan.timings);
      if (!this.plan.failures.isEmpty()) {
         if (path3 != null) {
            try {
               this.plan.writeFailures(path3);
            } catch (IOException exception) {
               map.put("sourceHookDiagnosticsError", exception.toString());
            }
         }

         this.plan.close();
         throw new IllegalStateException("Source hook adaptation is incomplete: " + this.plan.failures);
      } else {
         long time = System.nanoTime();
         RuntimeLibraries.install(instrumentation, type, path2);
         this.plan.payload.configureAliases();
         this.links = new MethodLinks(instrumentation, type, path2, this.plan.payload);
         time = StartupTimings.mark(map, "RuntimeLinks", time);
         this.transformer = new ClassFileTransformer() {
            @Override
            public byte[] transform(ClassLoader classLoader, String text, Class<?> typex, ProtectionDomain protectionDomain, byte[] bytes) {
               return InjectedSession.this.patches.get(typex);
            }
         };

         try {
            int index = 0;
            ClassDefiner classDefiner = new ClassDefiner(instrumentation, type);

            for (Entry entry : this.plan.generated.entrySet()) {
               classDefiner.define(((String)entry.getKey()).replace('/', '.'), (byte[])entry.getValue());
            }

            for (Entry entry2 : this.plan.transformed.entrySet()) {
               SchemaExternalizer schemaExternalizer = new SchemaExternalizer(
                  this.plan.originals.get(entry2.getKey()),
                  (ClassNode)entry2.getValue(),
                  this.links,
                  this.plan.sourceInitializers.get(((ClassNode)entry2.getValue()).name),
                  this.plan.streamSpoof
               );
               if (!FrameProbe.schema(this.plan.originals.get(entry2.getKey())).equals(FrameProbe.schema(schemaExternalizer.host))) {
                  throw new IllegalStateException("Host class schema changed: " + ((Class)entry2.getKey()).getName());
               }

               if (schemaExternalizer.stateBytes != null) {
                  this.plan.payload.addGenerated(schemaExternalizer.stateName, schemaExternalizer.stateBytes);
               }

               this.plan.payload.addGenerated(schemaExternalizer.companionName, schemaExternalizer.companion);
               new ClassDefiner(instrumentation, (Class<?>)entry2.getKey()).define(schemaExternalizer.gameCompanionName.replace('/', '.'), schemaExternalizer.gameCompanion);
               this.schemas.add(schemaExternalizer);
               this.patches.put((Class<?>)entry2.getKey(), schemaExternalizer.host);
               index++;
               StartupProgress.update(0.54 + 0.16 * index / this.plan.transformed.size(), "Preparing client", false);
            }

            time = StartupTimings.mark(map, "SchemaPreparation", time);
            AccessorLinks accessorLinks = new AccessorLinks(this.plan, this.links);
            this.plan.payload.accessors(accessorLinks);
            ScriptSupport.configure(this.plan.payload, this.plan.names, accessorLinks, path);

            for (SchemaExternalizer schemaExternalizer2 : this.schemas) {
               Class.forName(schemaExternalizer2.companionName.replace('/', '.'), false, this.plan.payload).getDeclaredMethods();
            }

            this.links.verifyLinks();
            StartupTimings.mark(map, "LinkVerification", time);
            StartupProgress.update(0.73, "Waiting for the game", true);
         } catch (Throwable exception2) {
            this.links.close();
            this.plan.close();
            throw exception2;
         }
      }
   }

   static InjectedSession install(Instrumentation instrumentation, Class<?> type, Path path, Path path2, Map<String, Object> map, boolean flag) throws Exception {
      return install(instrumentation, type, path, path2, map, flag, null);
   }

   static InjectedSession install(
      final Instrumentation instrumentation, Class<?> type, Path path, Path path2, final Map<String, Object> map, boolean flag, Path path3
   ) throws Exception {
      long time = System.nanoTime();
      long time2 = time;
      final InjectedSession injectedSession = new InjectedSession(instrumentation, type, path, path2, map, flag, path3);
      time2 = StartupTimings.mark(map, "SessionPreparation", time2);
      final CountDownLatch countDownLatch = new CountDownLatch(1);
      final AutoCloseable[] autoCloseables = new AutoCloseable[1];

      try {
         map.putAll(
            GameTasks.run(
               type,
               injectedSession.plan.names,
               new Consumer<Object>() {
                  @Override
                  public void accept(Object object) {
                     ClassLoader contextClassLoader = Thread.currentThread().getContextClassLoader();

                     try {
                        Thread.currentThread().setContextClassLoader(injectedSession.plan.payload);
                        StartupProgress.update(0.76, "Initializing client", true);
                        long time3 = System.nanoTime();

                        for (SchemaExternalizer schemaExternalizer : injectedSession.schemas) {
                           if (schemaExternalizer.staticInitializer != null) {
                              Class.forName(schemaExternalizer.companionName.replace('/', '.'), false, injectedSession.plan.payload).getMethod(schemaExternalizer.staticInitializer).invoke(null);
                           }
                        }

                        Class type2 = Class.forName("io.github.raveninjection.client.runtime.InjectionRuntime", true, injectedSession.plan.payload);
                        if (injectedSession.plan.streamSpoof) {
                           Class type3 = Class.forName("io.github.raveninjection.client.stream.StreamRenderer", true, injectedSession.plan.payload);
                           Class.forName("io.github.raveninjection.client.runtime.ViewRuntime", true, injectedSession.plan.payload)
                              .getMethod("prepareWith", Runnable.class)
                              .invoke(null, (Runnable)() -> {
                                 try {
                                    type3.getMethod("prepare").invoke(null);
                                 } catch (ReflectiveOperationException exception) {
                                    throw new IllegalStateException("Could not preserve the original camera", exception);
                                 }
                              });
                        }

                        time3 = StartupTimings.mark(map, "StateInitializers", time3);
                        type2.getMethod("initialize").invoke(null);
                        if (injectedSession.plan.streamSpoof) {
                           Class.forName("io.github.raveninjection.client.stream.StreamRenderer", true, injectedSession.plan.payload)
                              .getMethod("initialize")
                              .invoke(null);
                        }

                        map.putAll((Map)type2.getMethod("startupTimings").invoke(null));
                        time3 = StartupTimings.mark(map, "ClientInitialization", time3);
                        StartupProgress.update(0.9, "Activating client", false);
                        instrumentation.addTransformer(injectedSession.transformer, true);
                        injectedSession.installed = true;
                        injectedSession.retransform(map);
                        injectedSession.links.refreshUnlinked();
                        StartupTimings.mark(map, "HookInstallation", time3);
                        StartupProgress.update(0.97, "Verifying game rendering", true);
                        map.put("registeredModules", type2.getMethod("moduleCount").invoke(null));
                        map.put("sourceMixins", injectedSession.plan.sourceMixins);
                        map.put("hookClasses", injectedSession.patches.size());
                        map.put("classSchemaPreserved", true);
                        if (injectedSession.plan.streamSpoof) {
                           int index = 0;

                           for (SchemaExternalizer schemaExternalizer2 : injectedSession.schemas) {
                              index += schemaExternalizer2.cleanMethods;
                           }

                           map.put("streamSpoof", true);
                           map.put("originalRenderMethods", index);
                        }

                        autoCloseables[0] = (AutoCloseable)type2.getMethod("verifyFrames", int.class, Runnable.class).invoke(null, 8, (Runnable)countDownLatch::countDown);
                     } catch (Throwable exception2) {
                        Throwable throwable = exception2;

                        while (throwable instanceof InvocationTargetException && throwable.getCause() != null) {
                           throwable = throwable.getCause();
                        }

                        throw new IllegalStateException("Raven game-thread initialization failed", throwable);
                     } finally {
                        Thread.currentThread().setContextClassLoader(contextClassLoader);
                     }
                  }
               }
            )
         );
         time2 = StartupTimings.mark(map, "GameThreadTask", time2);
         if (!countDownLatch.await(15L, TimeUnit.SECONDS)) {
            throw new IllegalStateException("The installed client did not complete eight render frames");
         }

         if (injectedSession.plan.streamSpoof) {
            Class type4 = Class.forName("io.github.raveninjection.client.stream.StreamRenderer", false, injectedSession.plan.payload);
            long time4 = System.nanoTime() + TimeUnit.SECONDS.toNanos(10L);

            while (!(Boolean)type4.getMethod("ready").invoke(null)) {
               if (System.nanoTime() >= time4) {
                  throw new IllegalStateException("The protected game presenter did not become ready");
               }

               Thread.sleep(10L);
            }

            boolean type3 = (Boolean)type4.getMethod("active").invoke(null);
            map.put("streamSpoofEnabled", type3);
            map.put("privateGameFramesVerified", type3);
         }

         map.put("observedFrames", 8);
         map.put("installedFrameHookVerified", true);
         StartupProgress.update(0.99, "Finishing up", false);
         StartupTimings.mark(map, "FrameVerification", time2);
         StartupTimings.mark(map, "SessionTotal", time);
         map.remove("originalCodeRestored");
         map.put("temporaryTaskHookRemoved", true);
         map.put("hostCodeInstalled", true);
         return injectedSession;
      } catch (Throwable exception3) {
         try {
            injectedSession.detach();
         } catch (Throwable exception4) {
            exception3.addSuppressed(exception4);
         }

         throw exception3;
      } finally {
         if (autoCloseables[0] != null) {
            autoCloseables[0].close();
         }
      }
   }

   private void retransform(Map<String, Object> map) throws UnmodifiableClassException {
      Class[] types = this.patches.keySet().toArray(new Class[0]);

      try {
         this.instrumentation.retransformClasses(types);
      } catch (VerifyError exception) {
         ArrayList arrayList = new ArrayList();
         ArrayList arrayList2 = new ArrayList();

         for (Class type : types) {
            try {
               this.instrumentation.retransformClasses(type);
            } catch (VerifyError exception2) {
               try {
                  this.patches.put(type, SchemaExternalizer.rebuildFrames(this.patches.get(type), type.getClassLoader()));
                  this.instrumentation.retransformClasses(type);
                  arrayList.add(type.getName());
               } catch (LinkageError | RuntimeException exception3) {
                  byte[] byteValues = this.plan.originals.get(type);
                  arrayList2.add(type.getName() + (byteValues == null ? "" : " (class file " + ((byteValues[6] & 255) << 8 | byteValues[7] & 0xFF) + ")") + ": " + exception3);
               }
            }
         }

         map.put("frameRebuiltClasses", arrayList);
         if (!arrayList2.isEmpty()) {
            VerifyError verifyError = new VerifyError("Hooked classes failed verification: " + arrayList2);
            verifyError.initCause(exception);
            throw verifyError;
         }
      }
   }

   private static Throwable merge(Throwable throwable, Throwable throwable2) {
      if (throwable == null) {
         return throwable2;
      }

      throwable.addSuppressed(throwable2);
      return throwable;
   }

   synchronized Map<String, Object> detach() throws Exception {
      final LinkedHashMap linkedHashMap = new LinkedHashMap();
      if (!this.detached) {
         Throwable throwable = null;

         try {
            linkedHashMap.putAll(
               GameTasks.run(
                  this.minecraft,
                  this.plan.names,
                  new Consumer<Object>() {
                     @Override
                     public void accept(Object object) {
                        ClassLoader contextClassLoader = Thread.currentThread().getContextClassLoader();

                        try {
                           Thread.currentThread().setContextClassLoader(InjectedSession.this.plan.payload);
                           Class type = Class.forName("io.github.raveninjection.client.runtime.InjectionRuntime", false, InjectedSession.this.plan.payload);
                           if (InjectedSession.this.plan.streamSpoof) {
                              Class.forName("io.github.raveninjection.client.stream.StreamRenderer", false, InjectedSession.this.plan.payload)
                                 .getMethod("shutdown")
                                 .invoke(null);
                           }

                           try {
                              linkedHashMap.put("cleanupWarnings", type.getMethod("shutdown").invoke(null));
                           } finally {
                              if (InjectedSession.this.plan.streamSpoof) {
                                 Class.forName("io.github.raveninjection.client.stream.StreamRenderer", false, InjectedSession.this.plan.payload)
                                    .getMethod("finishShutdownViews")
                                    .invoke(null);
                              }
                           }
                        } catch (ReflectiveOperationException exception) {
                           throw new IllegalStateException("Could not stop the injected client", exception);
                        } finally {
                           Thread.currentThread().setContextClassLoader(contextClassLoader);
                        }
                     }
                  }
               )
            );
         } catch (Throwable exception2) {
            throwable = exception2;
         }

         try {
            if (this.installed) {
               HookRestorer.restore(this.instrumentation, this.transformer, this.patches.keySet().toArray(new Class[0]));
               this.installed = false;
            }
         } catch (Throwable exception3) {
            throwable = merge(throwable, exception3);
         }

         if (!this.installed) {
            boolean type = false;

            try {
               HashSet hashSet = new HashSet();

               for (SchemaExternalizer schemaExternalizer : this.schemas) {
                  hashSet.add(schemaExternalizer.companionName.replace('/', '.'));
                  hashSet.add(schemaExternalizer.gameCompanionName.replace('/', '.'));
               }

               long exception = System.nanoTime();
               GameCallDrain.await(hashSet, 5000L);
               linkedHashMap.put("activeGameCallsDrained", true);
               linkedHashMap.put("gameCallDrainMs", (System.nanoTime() - exception) / 1000000.0);
               type = true;
            } catch (Throwable exception4) {
               throwable = merge(throwable, exception4);
            }

            if (type) {
               try {
                  Class.forName("io.github.raveninjection.client.runtime.InjectionRuntime", false, this.plan.payload)
                     .getMethod("configureDetach", Callable.class)
                     .invoke(null, (Object)null);
               } catch (Throwable exception5) {
                  throwable = merge(throwable, exception5);
               }

               try {
                  this.links.close();
               } catch (Throwable exception6) {
                  throwable = merge(throwable, exception6);
               }

               try {
                  this.plan.close();
               } catch (Throwable exception7) {
                  throwable = merge(throwable, exception7);
               }

               this.detached = true;
            }
         }

         if (throwable instanceof Exception) {
            throw (Exception)throwable;
         }

         if (throwable != null) {
            throw (Error)throwable;
         }
      } else {
         linkedHashMap.put("alreadyDetached", true);
      }

      linkedHashMap.put("restoredHookClasses", this.patches.size());
      linkedHashMap.put("hostCodeInstalled", false);
      linkedHashMap.put("originalCodeRestored", true);
      linkedHashMap.put("clientLoaded", false);
      linkedHashMap.put("detached", true);
      linkedHashMap.put("stage", "detached");
      linkedHashMap.put("message", "Unloaded");
      return linkedHashMap;
   }
}
