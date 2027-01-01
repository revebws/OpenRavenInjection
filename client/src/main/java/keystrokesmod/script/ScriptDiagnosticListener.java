package keystrokesmod.script;

import java.io.IOException;
import java.util.Locale;
import javax.tools.Diagnostic;
import javax.tools.DiagnosticListener;
import javax.tools.JavaFileObject;
import javax.tools.Diagnostic.Kind;
import keystrokesmod.utility.Utils;

public class ScriptDiagnosticListener implements DiagnosticListener<JavaFileObject> {
   private final int extraLines;
   private final StringBuilder errors = new StringBuilder();

   public ScriptDiagnosticListener() {
      this(0);
   }

   public ScriptDiagnosticListener(int extraLines) {
      this.extraLines = extraLines;
   }

   public String errors() {
      return this.errors.toString();
   }

   @Override
   public void report(Diagnostic<? extends JavaFileObject> diagnostic) {
      String message = diagnostic.getMessage(Locale.getDefault());
      if (!message.contains("SpongePowered") && diagnostic.getKind() == Kind.ERROR) {
         JavaFileObject source = diagnostic.getSource();
         int offset = source instanceof JavaSourceFromString ? ((JavaSourceFromString)source).extraLines : this.extraLines;
         long line = diagnostic.getLineNumber() > 0L ? diagnostic.getLineNumber() - offset : -1L;
         if (this.errors.length() != 0) {
            this.errors.append('\n');
         }

         if (line > 0L) {
            this.errors.append("Line ").append(line).append(": ");
         }

         this.errors.append(message);
         if (source != null) {
            String name = source instanceof JavaSourceFromString ? ((JavaSourceFromString)source).name : source.getName();
            Utils.sendDebugMessage("§cError loading script §b" + Utils.extractFileName(name));
         }

         int newline = message.indexOf(10);
         Utils.sendDebugMessage(" §7err: §c" + (newline < 0 ? message : message.substring(0, newline)));
         if (line > 0L) {
            Utils.sendDebugMessage(" §7line: §c" + line);
         }

         if (source != null && diagnostic.getStartPosition() >= 0L) {
            try {
               String content = source.getCharContent(true).toString();
               int start = (int)Math.min(diagnostic.getStartPosition(), content.length());
               int end = content.indexOf(10, start);
               if (end < 0) {
                  end = content.length();
               }

               if (end > start) {
                  Utils.sendDebugMessage(" §7src: §c" + content.substring(start, end));
               }
            } catch (IOException | RuntimeException exception) {
            }
         }
      }
   }
}
