package keystrokesmod.utility.shader;

import java.util.HashMap;
import java.util.Map;
import org.lwjgl.opengl.GL20;

public abstract class OutlineESPShader {
   private static final String VERT = "#version 120\nvoid main() {\n  gl_TexCoord[0] = gl_MultiTexCoord0;\n  gl_Position = gl_ModelViewProjectionMatrix * gl_Vertex;\n}";
   protected int programId = -1;
   private final Map<String, Integer> uniforms = new HashMap<>();

   public OutlineESPShader(String fragSrc) {
      this(fragSrc, "#version 120\nvoid main() {\n  gl_TexCoord[0] = gl_MultiTexCoord0;\n  gl_Position = gl_ModelViewProjectionMatrix * gl_Vertex;\n}");
   }

   protected OutlineESPShader(String fragSrc, String vertSrc) {
      int v = 0;
      int f = 0;
      int index = 0;
      boolean flag = false;

      try {
         v = this.compile(vertSrc, 35633);
         f = this.compile(fragSrc, 35632);
         if (v > 0 && f > 0) {
            index = GL20.glCreateProgram();
            if (index > 0) {
               GL20.glAttachShader(index, v);
               GL20.glAttachShader(index, f);
               GL20.glLinkProgram(index);
               flag = GL20.glGetProgrami(index, 35714) != 0;
            }
         }
      } finally {
         if (v > 0) {
            GL20.glDeleteShader(v);
         }

         if (f > 0) {
            GL20.glDeleteShader(f);
         }

         if (!flag && index > 0) {
            GL20.glDeleteProgram(index);
         }
      }

      this.programId = flag ? index : -1;
      if (flag) {
         this.onLink();
      }
   }

   private int compile(String src, int type) {
      int id = GL20.glCreateShader(type);
      if (id <= 0) {
         return -1;
      } else {
         GL20.glShaderSource(id, src);
         GL20.glCompileShader(id);
         if (GL20.glGetShaderi(id, 35713) == 0) {
            GL20.glDeleteShader(id);
            return -1;
         } else {
            return id;
         }
      }
   }

   protected void cacheUniform(String name) {
      if (this.programId > 0) {
         this.uniforms.put(name, GL20.glGetUniformLocation(this.programId, name));
      }
   }

   protected int uniform(String name) {
      return this.uniforms.getOrDefault(name, -1);
   }

   public abstract void onLink();

   public abstract void onUse();

   public void use() {
      if (this.programId > 0) {
         this.onUse();
      }
   }

   public void stop() {
      GL20.glUseProgram(0);
   }

   public boolean isValid() {
      return this.programId > 0;
   }
}
