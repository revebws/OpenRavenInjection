package io.github.raveninjection.agent;

import io.github.raveninjection.asm.ClassReader;
import io.github.raveninjection.asm.ClassWriter;
import io.github.raveninjection.asm.commons.ClassRemapper;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;
import javax.tools.JavaCompiler;
import javax.tools.ToolProvider;

final class ScriptSupport {
   private ScriptSupport() {
   }

   static JavaCompiler compiler() {
      JavaCompiler systemJavaCompiler = ToolProvider.getSystemJavaCompiler();
      return systemJavaCompiler != null
         ? systemJavaCompiler
         : (JavaCompiler)Proxy.newProxyInstance(
            ScriptSupport.class.getClassLoader(),
            new Class[]{JavaCompiler.class},
            new InvocationHandler() {
               private JavaCompiler delegate;

               @Override
               public synchronized Object invoke(Object object, Method method, Object[] objects) throws Throwable {
                  if (this.delegate == null) {
                     this.delegate = (JavaCompiler)Class.forName(
                           "org.eclipse.jdt.internal.compiler.tool.EclipseCompiler", true, ScriptSupport.class.getClassLoader()
                        )
                        .newInstance();
                  }

                  try {
                     return method.invoke(this.delegate, objects);
                  } catch (InvocationTargetException exception) {
                     throw exception.getCause();
                  }
               }
            }
         );
   }

   static void configure(PayloadLoader payloadLoader, final RuntimeNamespace runtimeNamespace, final AccessorLinks accessorLinks, Path path) throws Exception {
      byte[] byteValues;
      try (InputStream resourceAsStream = ScriptSupport.class.getClassLoader().getResourceAsStream("runtime/script-api.jar")) {
         if (resourceAsStream == null) {
            throw new IllegalStateException("The script API archive is missing");
         }

         ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
         byte[] byteValues2 = new byte[8192];

         int index;
         while ((index = resourceAsStream.read(byteValues2)) >= 0) {
            byteArrayOutputStream.write(byteValues2, 0, index);
         }

         byteValues = byteArrayOutputStream.toByteArray();
      }

      Path location = Paths.get(ScriptSupport.class.getProtectionDomain().getCodeSource().getLocation().toURI());
      Path parent = location.getParent().resolve("raven-script-api.jar");
      if (!Files.exists(parent)) {
         try {
            Files.write(parent, byteValues, StandardOpenOption.CREATE_NEW);
         } catch (FileAlreadyExistsException exception) {
         }
      }

      if (!Arrays.equals(byteValues, Files.readAllBytes(parent))) {
         throw new IOException("Cached script API archive differs from the embedded archive");
      }

      JavaCompiler systemJavaCompiler = ToolProvider.getSystemJavaCompiler();
      JavaCompiler javaCompiler = compiler();
      List list = systemJavaCompiler != null ? Collections.singletonList("-proc:none") : Arrays.asList("-source", "1.8", "-target", "1.8", "-proc:none");
      String text = path.toAbsolutePath() + File.pathSeparator + parent + File.pathSeparator + System.getProperty("java.class.path");
      UnaryOperator unaryOperator = new UnaryOperator<byte[]>() {
         public byte[] apply(byte[] bytes) {
            runtimeNamespace.addScriptHierarchy(bytes);
            ClassWriter classWriter = new ClassWriter(0);
            new ClassReader(bytes).accept(new ClassRemapper(classWriter, runtimeNamespace), 0);
            return accessorLinks.adapt(classWriter.toByteArray());
         }
      };
      payloadLoader.loadClass("io.github.raveninjection.client.platform.NativeRuntime")
         .getMethod("configureScriptSupport", JavaCompiler.class, String.class, UnaryOperator.class, List.class)
         .invoke(null, javaCompiler, text, unaryOperator, list);
      payloadLoader.loadClass("io.github.raveninjection.client.platform.NativeRuntime")
         .getMethod("configureScriptHierarchy", Consumer.class)
         .invoke(null, (Consumer<byte[]>)runtimeNamespace::addScriptHierarchy);
      ScriptCacheSupport.configure(payloadLoader, path, byteValues, text, list, systemJavaCompiler != null);
   }
}
