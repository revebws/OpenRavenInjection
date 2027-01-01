package keystrokesmod.script;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import javax.tools.FileObject;
import javax.tools.ForwardingJavaFileManager;
import javax.tools.ForwardingJavaFileObject;
import javax.tools.JavaFileManager;
import javax.tools.JavaFileObject;
import javax.tools.StandardLocation;
import javax.tools.JavaFileManager.Location;
import javax.tools.JavaFileObject.Kind;

public final class ScriptDependencyRecorder extends ForwardingJavaFileManager<JavaFileManager> {
   private final Set<String> read = ConcurrentHashMap.newKeySet();

   public ScriptDependencyRecorder(JavaFileManager javaFileManager) {
      super(javaFileManager);
   }

   public Set<String> dependencies() {
      return this.read;
   }

   @Override
   public Iterable<JavaFileObject> list(Location location, String text, Set<Kind> set, boolean flag) throws IOException {
      Iterable<JavaFileObject> iterable = super.list(location, text, set, flag);
      if (location != StandardLocation.CLASS_PATH) {
         return iterable;
      }

      ArrayList arrayList = new ArrayList();

      for (JavaFileObject javaFileObject : iterable) {
         String kind = javaFileObject.getKind() == Kind.CLASS ? super.inferBinaryName(location, javaFileObject) : null;
         arrayList.add(kind == null ? javaFileObject : new ScriptDependencyRecorder.Tracked(javaFileObject, kind));
      }

      return arrayList;
   }

   @Override
   public String inferBinaryName(Location location, JavaFileObject javaFileObject) {
      return javaFileObject instanceof ScriptDependencyRecorder.Tracked
         ? ((ScriptDependencyRecorder.Tracked)javaFileObject).binaryName
         : super.inferBinaryName(location, javaFileObject);
   }

   @Override
   public boolean isSameFile(FileObject fileObject, FileObject fileObject2) {
      return super.isSameFile(unwrap(fileObject), unwrap(fileObject2));
   }

   @Override
   public JavaFileObject getJavaFileForInput(Location location, String text, Kind kind) throws IOException {
      JavaFileObject javaFileForInput = super.getJavaFileForInput(location, text, kind);
      return javaFileForInput != null && location == StandardLocation.CLASS_PATH && kind == Kind.CLASS ? new ScriptDependencyRecorder.Tracked(javaFileForInput, text) : javaFileForInput;
   }

   @Override
   public JavaFileObject getJavaFileForOutput(Location location, String text, Kind kind, FileObject fileObject) throws IOException {
      return super.getJavaFileForOutput(location, text, kind, unwrap(fileObject));
   }

   @Override
   public FileObject getFileForOutput(Location location, String text, String text2, FileObject fileObject) throws IOException {
      return super.getFileForOutput(location, text, text2, unwrap(fileObject));
   }

   private static FileObject unwrap(FileObject fileObject) {
      return fileObject instanceof ScriptDependencyRecorder.Tracked ? ((ScriptDependencyRecorder.Tracked)fileObject).original() : fileObject;
   }

   private final class Tracked extends ForwardingJavaFileObject<JavaFileObject> {
      private final String binaryName;

      Tracked(JavaFileObject nullx, String nullxx) {
         super(nullx);
         this.binaryName = nullxx;
      }

      private JavaFileObject original() {
         return this.fileObject;
      }

      @Override
      public InputStream openInputStream() throws IOException {
         ScriptDependencyRecorder.this.read.add(this.binaryName.replace('/', '.'));
         return super.openInputStream();
      }

      @Override
      public CharSequence getCharContent(boolean flag) throws IOException {
         ScriptDependencyRecorder.this.read.add(this.binaryName.replace('/', '.'));
         return super.getCharContent(flag);
      }
   }
}
