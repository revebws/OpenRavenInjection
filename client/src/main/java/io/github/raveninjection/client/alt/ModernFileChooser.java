package io.github.raveninjection.client.alt;

import java.awt.FileDialog;
import java.awt.Frame;
import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;

public final class ModernFileChooser {
   private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(r -> {
      Thread thread = new Thread(r, "Raven File Chooser");
      thread.setDaemon(true);
      return thread;
   });

   private ModernFileChooser() {
   }

   public static void showOpenDialog(
      String title, File startDirectory, String filterDescription, String[] extensions, Consumer<File> onSelected, Runnable onCanceled
   ) {
      File directory = resolveDirectory(startDirectory);
      EXECUTOR.execute(() -> {
         File selected = isWindows() ? pickWindowsDialog(title, directory, filterDescription, extensions) : pickAwtDialog(title, directory);
         Runnable callback = () -> {
            if (selected != null && selected.exists()) {
               if (onSelected != null) {
                  onSelected.accept(selected);
               }
            } else if (onCanceled != null) {
               onCanceled.run();
            }
         };
         Minecraft mc = Minecraft.getMinecraft();
         if (mc != null) {
            mc.addScheduledTask(callback);
         } else {
            callback.run();
         }
      });
   }

   private static File pickWindowsDialog(String title, File directory, String filterDescription, String[] extensions) {
      String filter = buildPowerShellFilter(filterDescription, extensions);
      String directoryPath = escapePowerShell(directory.getAbsolutePath());
      String script = "Add-Type -AssemblyName System.Windows.Forms | Out-Null; $dialog = New-Object System.Windows.Forms.OpenFileDialog; $dialog.Title = '"
         + escapePowerShell(title)
         + "'; $dialog.InitialDirectory = '"
         + directoryPath
         + "'; $dialog.Filter = '"
         + filter
         + "'; $dialog.FilterIndex = 1; if ($dialog.ShowDialog() -eq [System.Windows.Forms.DialogResult]::OK) {   [Console]::Out.Write($dialog.FileName) }";

      try {
         Process process = new ProcessBuilder("powershell.exe", "-NoProfile", "-STA", "-Command", script).redirectErrorStream(true).start();
         StringBuilder output = new StringBuilder();
         BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8));

         String line;
         try {
            while ((line = reader.readLine()) != null) {
               output.append(line);
            }
         } catch (Throwable exception) {
            try {
               reader.close();
            } catch (Throwable exception2) {
               exception.addSuppressed(exception2);
            }

            throw exception;
         }

         reader.close();
         int index = process.waitFor();
         line = output.toString().trim();
         if (index == 0 && !line.isEmpty()) {
            return new File(line);
         }
      } catch (Exception exception3) {
      }

      return pickAwtDialog(title, directory);
   }

   private static File pickAwtDialog(String title, File directory) {
      try {
         FileDialog dialog = new FileDialog((Frame)null, title, 0);
         dialog.setDirectory(directory.getAbsolutePath());
         dialog.setVisible(true);
         String file = dialog.getFile();
         String dir = dialog.getDirectory();
         return file != null && dir != null ? new File(dir, file) : null;
      } catch (Exception ignored) {
         return null;
      }
   }

   private static String buildPowerShellFilter(String description, String[] extensions) {
      if (extensions != null && extensions.length != 0) {
         StringBuilder pattern = new StringBuilder();

         for (int i = 0; i < extensions.length; i++) {
            if (i > 0) {
               pattern.append(';');
            }

            pattern.append("*.").append(extensions[i]);
         }

         String label = description != null && !description.isEmpty() ? description : "Supported files";
         return label + "|" + pattern + "|All files (*.*)|*.*";
      } else {
         return "All files (*.*)|*.*";
      }
   }

   private static File resolveDirectory(File startDirectory) {
      if (startDirectory != null && startDirectory.isDirectory()) {
         return startDirectory;
      }

      File downloads = new File(System.getProperty("user.home"), "Downloads");
      return downloads.isDirectory() ? downloads : new File(System.getProperty("user.home"));
   }

   private static boolean isWindows() {
      return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
   }

   private static String escapePowerShell(String value) {
      return value.replace("'", "''");
   }
}
