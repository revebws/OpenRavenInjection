package keystrokesmod.script;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.regex.Pattern;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.StandardLocation;
import javax.tools.JavaFileObject.Kind;

public final class ScriptDependencyIndex implements AutoCloseable {
   public static final String REQUIRED = "keystrokesmod.script.ScriptDefaults";
   private final StandardJavaFileManager files;
   private final Function<byte[], String> abi;
   private final Map<String, String> hashes = new HashMap<>();

   private ScriptDependencyIndex(StandardJavaFileManager standardJavaFileManager, Function<byte[], String> function) {
      this.files = standardJavaFileManager;
      this.abi = function;
   }

   public static ScriptDependencyIndex open(JavaCompiler javaCompiler, String text, Function<byte[], String> function) {
      if (javaCompiler != null && text != null && function != null) {
         StandardJavaFileManager standardJavaFileManager = null;

         try {
            standardJavaFileManager = javaCompiler.getStandardFileManager(null, null, StandardCharsets.UTF_8);
            ArrayList arrayList = new ArrayList();

            for (String text2 : text.split(Pattern.quote(File.pathSeparator))) {
               if (!text2.isEmpty()) {
                  arrayList.add(new File(text2));
               }
            }

            standardJavaFileManager.setLocation(StandardLocation.CLASS_PATH, arrayList);
            return new ScriptDependencyIndex(standardJavaFileManager, function);
         } catch (IOException | RuntimeException exception) {
            if (standardJavaFileManager != null) {
               try {
                  standardJavaFileManager.close();
               } catch (IOException exception2) {
               }
            }

            return null;
         }
      } else {
         return null;
      }
   }

   public synchronized String abi(String text) {
      String text2 = this.hashes.get(text);
      if (text2 == null) {
         text2 = this.compute(text);
         this.hashes.put(text, text2);
      }

      return text2;
   }

   public Map<String, String> dependencies(Set<String> set) {
      if (set != null && set.contains("keystrokesmod.script.ScriptDefaults")) {
         TreeMap treeMap = new TreeMap();

         for (String text : set) {
            String text2 = this.abi(text);
            if (text2.isEmpty()) {
               return null;
            }

            treeMap.put(text, text2);
         }

         return treeMap;
      } else {
         return null;
      }
   }

   private String compute(String text) {
      try {
         JavaFileObject javaFileForInput = this.files.getJavaFileForInput(StandardLocation.CLASS_PATH, text, Kind.CLASS);
         if (javaFileForInput == null) {
            return "";
         }

         ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();

         try (InputStream inputStream = javaFileForInput.openInputStream()) {
            byte[] byteValues = new byte[8192];

            int index;
            while ((index = inputStream.read(byteValues)) >= 0) {
               byteArrayOutputStream.write(byteValues, 0, index);
            }
         }

         String text2 = this.abi.apply(byteArrayOutputStream.toByteArray());
         return text2 == null ? "" : text2;
      } catch (IOException | RuntimeException exception) {
         return "";
      }
   }

   @Override
   public synchronized void close() {
      try {
         this.files.close();
      } catch (IOException exception) {
      }
   }
}
