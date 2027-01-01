package com.tires.vulkan;

import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.Map;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.shaderc.Shaderc;

public final class ShaderCompiler {
   private static final Map<String, byte[]> CACHE = new HashMap<>();

   private ShaderCompiler() {
   }

   public static byte[] compileToSpirV(String text, boolean flag) {
      String text2 = (flag ? "V:" : "F:") + text;
      synchronized (CACHE) {
         byte[] byteValues = CACHE.get(text2);
         if (byteValues != null) {
            return (byte[])byteValues.clone();
         }
      }

      byte[] byteValues2 = compileUncached(text, flag);
      synchronized (CACHE) {
         CACHE.put(text2, (byte[])byteValues2.clone());
         return byteValues2;
      }
   }

   private static byte[] compileUncached(String text, boolean flag) {
      long time = Shaderc.shaderc_compiler_initialize();
      if (time == 0L) {
         throw new IllegalStateException("Failed to initialize shader compiler");
      }

      long time2 = Shaderc.shaderc_compile_options_initialize();
      if (time2 == 0L) {
         Shaderc.shaderc_compiler_release(time);
         throw new IllegalStateException("Failed to initialize shader compiler options");
      }

      long time3 = 0L;

      try (MemoryStack memoryStack = MemoryStack.stackPush()) {
         int index = flag ? 0 : 1;
         time3 = Shaderc.shaderc_compile_into_spv(time, text, index, "main", "tires", time2);
         if (time3 == 0L) {
            throw new IllegalStateException("Shader compilation returned no result");
         }

         int index2 = Shaderc.shaderc_result_get_compilation_status(time3);
         if (index2 != 0) {
            throw new IllegalStateException("Shader compilation failed: " + Shaderc.shaderc_result_get_error_message(time3));
         }

         ByteBuffer byteBuffer = Shaderc.shaderc_result_get_bytes(time3);
         byte[] byteValues = new byte[byteBuffer.remaining()];
         byteBuffer.get(byteValues);
         return byteValues;
      } finally {
         if (time3 != 0L) {
            Shaderc.shaderc_result_release(time3);
         }

         Shaderc.shaderc_compile_options_release(time2);
         Shaderc.shaderc_compiler_release(time);
      }
   }
}
