package keystrokesmod.slinky.client.render;

import java.awt.Desktop;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import keystrokesmod.Raven;
import keystrokesmod.slinky.client.KeyNames;
import keystrokesmod.slinky.module.ModuleManager;
import keystrokesmod.utility.profile.Profile;

public final class ProfileServices {
   private ProfileServices() {
   }

   public static final class Failure extends IOException {
      public final int code;

      public Failure(int code, String message) {
         super(message);
         this.code = code;
      }
   }

   public interface Host {
      List<ProfileServices.Record> records() throws IOException;

      List<ProfileServices.Record> snapshot();

      void load(String text) throws IOException;

      void save(String text, boolean flag) throws IOException;

      void delete(String text) throws IOException;

      void explore() throws IOException;

      void saveConfiguration() throws IOException;

      void bind(String text, int index);

      String current();

      boolean pending();
   }

   public static final class RavenHost implements ProfileServices.Host {
      private final ModuleManager manager;
      private List<ProfileServices.Record> snapshot = Collections.emptyList();

      public RavenHost(ModuleManager manager) {
         this.manager = manager;
      }

      private void ready() throws IOException {
         if (Raven.profileManager == null) {
            throw new ProfileServices.Failure(1, "Profiles are not ready.");
         }
      }

      @Override
      public List<ProfileServices.Record> records() throws IOException {
         this.ready();
         List<ProfileServices.Record> rows = new ArrayList<>();

         for (Profile profile : new ArrayList<>(Raven.profileManager.profiles)) {
            Path file = Raven.profileManager.directory.toPath().resolve(profile.getName() + ".json");
            long age = Files.exists(file) ? Math.max(0L, (System.currentTimeMillis() - Files.getLastModifiedTime(file).toMillis()) / 1000L) : -1L;
            rows.add(new ProfileServices.Record(profile.getName(), age, KeyNames.toNative(profile.getModule().getKeycode())));
         }

         rows.sort((a, b) -> ProfileMath.compareNames(a.name, b.name));
         return this.snapshot = Collections.unmodifiableList(rows);
      }

      @Override
      public List<ProfileServices.Record> snapshot() {
         return this.snapshot;
      }

      @Override
      public void load(String name) throws IOException {
         this.ready();
         Profile profile = Raven.profileManager.getProfile(name);
         if (profile == null) {
            throw new ProfileServices.Failure(1, "Profile not found.");
         }

         Raven.profileManager.loadProfile(name);
         Raven.currentProfile = profile;
         profile.getModule().saved = true;
      }

      @Override
      public void save(String name, boolean overwrite) throws IOException {
         this.ready();
         Profile profile = Raven.profileManager.getProfile(name);
         if (profile != null && !overwrite) {
            throw new ProfileServices.Failure(1, "A profile with this name already exists.");
         }

         if (profile == null) {
            profile = Raven.profileManager.createProfile(name, 0);
            if (profile == null) {
               throw new ProfileServices.Failure(1, "Invalid profile name.");
            }
         } else {
            Raven.profileManager.saveProfile(profile);
         }

         profile.getModule().saved = true;
      }

      @Override
      public void delete(String name) throws IOException {
         this.ready();
         if (!Raven.profileManager.deleteProfile(name)) {
            throw new ProfileServices.Failure(1, "Unable to delete profile.");
         }
      }

      @Override
      public void explore() throws IOException {
         this.ready();
         if (!Desktop.isDesktopSupported()) {
            throw new ProfileServices.Failure(1, "Opening folders is not supported.");
         }

         Desktop.getDesktop().open(Raven.profileManager.directory);
      }

      @Override
      public void saveConfiguration() throws IOException {
         if (Raven.profileManager != null && Raven.currentProfile != null) {
            Raven.profileManager.saveProfile(Raven.currentProfile);
            Raven.currentProfile.getModule().saved = true;
         }
      }

      @Override
      public void bind(String name, int key) {
         if (Raven.profileManager != null) {
            Profile profile = Raven.profileManager.getProfile(name);
            if (profile != null) {
               profile.getModule().setBind(KeyNames.toGame(key));
               Raven.profileManager.saveProfile(profile);
            }
         }
      }

      @Override
      public String current() {
         return Raven.currentProfile == null ? "" : Raven.currentProfile.getName();
      }

      @Override
      public boolean pending() {
         return Raven.currentProfile != null && !Raven.currentProfile.getModule().saved;
      }
   }

   public static final class Record {
      public final String name;
      public final String date;
      public final long ageSeconds;
      public int binding;

      public Record(String name, long ageSeconds, int binding) {
         this.name = name;
         this.ageSeconds = ageSeconds;
         this.date = ProfileMath.date(ageSeconds);
         this.binding = binding;
      }
   }
}
