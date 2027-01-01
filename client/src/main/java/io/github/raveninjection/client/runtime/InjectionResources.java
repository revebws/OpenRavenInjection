package io.github.raveninjection.client.runtime;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.raveninjection.client.platform.ReflectionAccess;
import java.awt.image.BufferedImage;
import java.io.BufferedReader;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.Map.Entry;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import javax.imageio.ImageIO;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.ISoundEventAccessor;
import net.minecraft.client.audio.SoundCategory;
import net.minecraft.client.audio.SoundEventAccessorComposite;
import net.minecraft.client.audio.SoundHandler;
import net.minecraft.client.audio.SoundPoolEntry;
import net.minecraft.client.audio.SoundRegistry;
import net.minecraft.client.renderer.block.model.ModelBlock;
import net.minecraft.client.renderer.block.model.ModelBlockDefinition;
import net.minecraft.client.renderer.texture.ITextureObject;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.client.renderer.texture.TextureUtil;
import net.minecraft.client.resources.IResourcePack;
import net.minecraft.client.resources.LanguageManager;
import net.minecraft.client.resources.Locale;
import net.minecraft.client.resources.SimpleReloadableResourceManager;
import net.minecraft.client.resources.data.IMetadataSection;
import net.minecraft.client.resources.data.IMetadataSerializer;
import net.minecraft.util.ResourceLocation;

public final class InjectionResources implements IResourcePack {
   private static InjectionResources installed;
   private final ClassLoader source = InjectionResources.class.getClassLoader();
   private final String origin = "jar:" + InjectionResources.class.getProtectionDomain().getCodeSource().getLocation().toExternalForm() + "!/";

   private InjectionResources() {
   }

   public static boolean install() throws Exception {
      Minecraft mc = Minecraft.getMinecraft();
      InjectionResources pack = new InjectionResources();
      Field field = ReflectionAccess.findField(Minecraft.class, "defaultResourcePacks");
      if (field == null) {
         throw new IllegalStateException("Minecraft resource packs are unavailable");
      }

      field.setAccessible(true);
      List<IResourcePack> packs = (List<IResourcePack>)field.get(mc);
      boolean replaced = packs.removeIf(existing -> existing.getPackName().equals(pack.getPackName()));
      packs.add(pack);
      installed = pack;
      if (replaced) {
         mc.refreshResources();
         return true;
      }

      if (mc.getResourceManager() instanceof SimpleReloadableResourceManager) {
         ((SimpleReloadableResourceManager)mc.getResourceManager()).reloadResourcePack(pack);
         return false;
      }

      if (OrnitheResources.add(mc.getResourceManager(), pack)) {
         return false;
      }

      mc.refreshResources();
      return true;
   }

   public static void registerLanguage(Minecraft minecraft) throws Exception {
      InjectionResources injectionResources = installed;
      if (injectionResources != null) {
         Map map = (Map)ReflectionAccess.findField(Locale.class, "properties")
            .get(ReflectionAccess.findField(LanguageManager.class, "currentLocale").get(null));
         ArrayList<String> arrayList = new ArrayList<>();
         arrayList.add("en_US");
         String language2 = minecraft.gameSettings.language;
         if (language2 != null && !language2.equals("en_US")) {
            arrayList.add(language2);
         }

         Pattern pattern = Pattern.compile("%(\\d+\\$)?[\\d\\.]*[df]");
         LinkedHashMap linkedHashMap = new LinkedHashMap();

         for (String text : arrayList) {
            for (String text2 : new TreeSet<>(injectionResources.getResourceDomains())) {
               try (InputStream inputStreamIfExists = injectionResources.getInputStreamIfExists(new ResourceLocation(text2, "lang/" + text + ".lang"))) {
                  if (inputStreamIfExists != null) {
                     BufferedReader bufferedReader = new BufferedReader(new InputStreamReader(inputStreamIfExists, StandardCharsets.UTF_8));

                     String text3;
                     while ((text3 = bufferedReader.readLine()) != null) {
                        if (!text3.isEmpty() && text3.charAt(0) != '#') {
                           int index = text3.indexOf(61);
                           if (index >= 0) {
                              linkedHashMap.put(text3.substring(0, index), pattern.matcher(text3.substring(index + 1)).replaceAll("%$1s"));
                           }
                        }
                     }
                  }
               }
            }
         }

         synchronized (ReflectionAccess.findField(LanguageManager.class, "currentLocale").get(null)) {
            map.putAll(linkedHashMap);
         }
      }
   }

   public static void registerSounds(Minecraft minecraft) throws Exception {
      InjectionResources injectionResources = installed;
      if (injectionResources != null) {
         SoundRegistry soundRegistry = (SoundRegistry)ReflectionAccess.findField(SoundHandler.class, "sndRegistry").get(minecraft.getSoundHandler());

         for (String text : new TreeSet<>(injectionResources.getResourceDomains())) {
            JsonObject jsonObject;
            try (InputStream inputStreamIfExists = injectionResources.getInputStreamIfExists(new ResourceLocation(text, "sounds.json"))) {
               if (inputStreamIfExists == null) {
                  continue;
               }

               jsonObject = new JsonParser().parse(new InputStreamReader(inputStreamIfExists, StandardCharsets.UTF_8)).getAsJsonObject();
            }

            for (Entry entry : jsonObject.entrySet()) {
               JsonObject asJsonObject = ((JsonElement)entry.getValue()).getAsJsonObject();
               SoundCategory soundCategory = asJsonObject.has("category") ? SoundCategory.getCategory(asJsonObject.get("category").getAsString()) : null;
               SoundEventAccessorComposite soundEventAccessorComposite = new SoundEventAccessorComposite(
                  new ResourceLocation(text, (String)entry.getKey()), 1.0, 1.0, soundCategory == null ? SoundCategory.MASTER : soundCategory
               );
               if (asJsonObject.has("sounds")) {
                  for (JsonElement jsonElement : asJsonObject.getAsJsonArray("sounds")) {
                     JsonObject jsonObject2 = jsonElement.isJsonObject() ? jsonElement.getAsJsonObject() : null;
                     String text2 = jsonObject2 == null ? jsonElement.getAsString() : jsonObject2.get("name").getAsString();
                     if (jsonObject2 == null || !jsonObject2.has("type") || jsonObject2.get("type").getAsString().equals("file")) {
                        ResourceLocation resourceLocation = new ResourceLocation(text2);
                        String text3 = text2.contains(":") ? resourceLocation.getResourceDomain() : text;
                        SoundPoolEntry soundPoolEntry = new SoundPoolEntry(
                           new ResourceLocation(text3, "sounds/" + resourceLocation.getResourcePath() + ".ogg"),
                           jsonObject2 != null && jsonObject2.has("pitch") ? jsonObject2.get("pitch").getAsDouble() : 1.0,
                           jsonObject2 != null && jsonObject2.has("volume") ? jsonObject2.get("volume").getAsDouble() : 1.0,
                           jsonObject2 != null && jsonObject2.has("stream") && jsonObject2.get("stream").getAsBoolean()
                        );
                        int index = jsonObject2 != null && jsonObject2.has("weight") ? jsonObject2.get("weight").getAsInt() : 1;
                        soundEventAccessorComposite.addSoundToEventPool(new InjectionResources.InjectedSound(soundPoolEntry, index));
                     }
                  }
               }

               soundRegistry.registerSound(soundEventAccessorComposite);
            }
         }
      }
   }

   public static void uninstall() throws Exception {
      if (installed != null) {
         Minecraft mc = Minecraft.getMinecraft();
         Field field = ReflectionAccess.findField(Minecraft.class, "defaultResourcePacks");
         if (field == null) {
            throw new IllegalStateException("Minecraft resource packs are unavailable");
         }

         field.setAccessible(true);
         if (((List)field.get(mc)).contains(installed)) {
            evictTextures(mc.getTextureManager(), TextureUtil.missingTexture, installed::resourceExists);
            ((List)field.get(mc)).remove(installed);
            mc.refreshResources();
         }

         installed = null;
      }
   }

   static void evictTextures(TextureManager manager, ITextureObject missing, Predicate<ResourceLocation> owned) throws Exception {
      Map<ResourceLocation, ITextureObject> textures = (Map<ResourceLocation, ITextureObject>)ReflectionAccess.findField(
            TextureManager.class, "mapTextureObjects"
         )
         .get(manager);
      List<ResourceLocation> selected = new ArrayList<>();

      for (ResourceLocation location : textures.keySet()) {
         if (owned.test(location)) {
            selected.add(location);
         }
      }

      for (ResourceLocation location : selected) {
         if (textures.get(location) != missing) {
            manager.deleteTexture(location);
         }

         textures.remove(location);
      }
   }

   private String path(ResourceLocation location) {
      String domain = location.getResourceDomain();
      if (domain.equals("arcadiumutils")) {
         domain = "raveninjection";
      }

      return "assets/" + domain + "/" + location.getResourcePath();
   }

   private URL resource(ResourceLocation location) {
      URL resource = this.source.getResource(this.path(location));
      return resource != null && resource.toExternalForm().startsWith(this.origin) ? resource : null;
   }

   @Override
   public InputStream getInputStream(ResourceLocation location) throws IOException {
      URL resource = this.resource(location);
      if (resource == null) {
         throw new FileNotFoundException(location.toString());
      } else {
         return resource.openStream();
      }
   }

   public InputStream getInputStreamIfExists(ResourceLocation location) throws IOException {
      URL resource = this.resource(location);
      return resource == null ? null : resource.openStream();
   }

   public BufferedImage imageIfExists(ResourceLocation location) throws IOException {
      try (InputStream input = this.getInputStreamIfExists(location)) {
         return input == null ? null : ImageIO.read(input);
      }
   }

   public ModelBlockDefinition getBlockDefinitionIfExists(ResourceLocation location) {
      return null;
   }

   public ModelBlock getModelBlockIfExists(ResourceLocation location) {
      return null;
   }

   @Override
   public boolean resourceExists(ResourceLocation location) {
      return this.resource(location) != null;
   }

   @Override
   public Set<String> getResourceDomains() {
      return Set.of("raveninjection", "arcadiumutils", "keystrokesmod", "minecraft");
   }

   @Override
   public <T extends IMetadataSection> T getPackMetadata(IMetadataSerializer serializer, String section) {
      return null;
   }

   @Override
   public BufferedImage getPackImage() {
      return new BufferedImage(1, 1, 2);
   }

   @Override
   public String getPackName() {
      return "RavenInjection";
   }

   private static final class InjectedSound implements ISoundEventAccessor<SoundPoolEntry> {
      private final SoundPoolEntry entry;
      private final int weight;

      InjectedSound(SoundPoolEntry soundPoolEntry, int index) {
         this.entry = soundPoolEntry;
         this.weight = index;
      }

      @Override
      public int getWeight() {
         return this.weight;
      }

      public SoundPoolEntry cloneEntry() {
         return new SoundPoolEntry(this.entry);
      }
   }
}
