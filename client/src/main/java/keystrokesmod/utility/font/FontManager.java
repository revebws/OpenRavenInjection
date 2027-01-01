package keystrokesmod.utility.font;

import io.github.raveninjection.client.render.AtlasText;
import io.github.raveninjection.client.runtime.ClientPaths;
import java.awt.Desktop;
import java.awt.Font;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map.Entry;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import keystrokesmod.module.impl.client.Rise;
import keystrokesmod.module.setting.impl.SliderSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;

public final class FontManager {
   public static final String INTER = "Inter";
   public static final String INTER_SEMIBOLD = "Inter SemiBold";
   public static final String PRODUCT_SANS = "Product Sans";
   private static final String MINECRAFT = "Minecraft";
   private static final String RESOURCE_ROOT = "/assets/raveninjection/fonts/";
   private static final long MAX_CUSTOM_FONT_BYTES = 33554432L;
   private static final int MAX_CACHED_RENDERERS = 512;
   private static final float DEFAULT_HUD_FONT_SIZE = 10.0F;
   private static final float DEFAULT_CLICK_GUI_HEADER_HEIGHT = 10.5F;
   private static final float DEFAULT_CLICK_GUI_SETTING_HEIGHT = 9.0F;
   private static final float DEFAULT_NAMETAG_FONT_SIZE = 9.0F;
   private static final Map<String, FontManager.FontDefinition> INTERFACE_FONTS = Map.of(
      "Inter SemiBold",
      FontManager.FontDefinition.bundled("Inter SemiBold", "Inter-SemiBold.ttf"),
      "Product Sans",
      FontManager.FontDefinition.bundled("Product Sans", "ProductSans.ttf")
   );
   private static final File FONT_DIRECTORY = new File(ClientPaths.directory(), "fonts");
   private static final List<SliderSetting> FONT_SETTINGS = Collections.synchronizedList(new ArrayList<>());
   private static final Map<String, Font> BASE_FONT_CACHE = new ConcurrentHashMap<>();
   private static final Map<String, RavenFontRenderer> FONT_CACHE = new LinkedHashMap<>(16, 0.75F, true);
   private static final Map<String, AtlasText> BREEZE_RENDERERS = new LinkedHashMap<String, AtlasText>(24, 0.75F, true) {
      @Override
      protected boolean removeEldestEntry(Entry<String, AtlasText> eldest) {
         if (this.size() > 24) {
            if (eldest.getValue() != null) {
               eldest.getValue().destroy();
            }

            return true;
         } else {
            return false;
         }
      }
   };
   private static final LinkedHashSet<String> RISE_FONT_KEYS = new LinkedHashSet<>();
   private static volatile Map<String, FontManager.FontDefinition> fontDefinitions = Collections.emptyMap();
   private static volatile String[] hudFontOptions = new String[]{"Minecraft"};
   private static volatile long generation;

   private FontManager() {
   }

   public static String getDefaultFontName() {
      return "Minecraft";
   }

   public static long getGeneration() {
      return generation;
   }

   public static File getFontDirectory() {
      ensureFontDirectory();
      return FONT_DIRECTORY;
   }

   public static boolean openFontDirectory() {
      ensureFontDirectory();

      try {
         if (!Desktop.isDesktopSupported()) {
            return false;
         }

         Desktop.getDesktop().open(FONT_DIRECTORY);
         return true;
      } catch (Throwable ignored) {
         return false;
      }
   }

   public static SliderSetting createFontSetting(String settingName) {
      SliderSetting setting = new SliderSetting(settingName, 0, getHudFontOptions());
      FONT_SETTINGS.add(setting);
      return setting;
   }

   public static String[] getHudFontOptions() {
      return (String[])hudFontOptions.clone();
   }

   public static synchronized FontManager.ReloadResult reloadCustomFonts() {
      ensureFontDirectory();
      LinkedHashMap<String, FontManager.FontDefinition> rebuiltDefinitions = new LinkedHashMap<>();
      LinkedHashMap<String, Font> validatedCustomFonts = new LinkedHashMap<>();
      rebuiltDefinitions.put("Inter", FontManager.FontDefinition.bundled("Inter", "Inter_18pt-Regular.ttf"));
      int loaded = 0;
      int failed = 0;
      File[] files = FONT_DIRECTORY.listFiles(file -> file.isFile() && isSupportedFontFile(file.getName()));
      if (files != null) {
         Arrays.sort(files, Comparator.comparing(File::getName, String.CASE_INSENSITIVE_ORDER));

         for (File file : files) {
            if (file.length() > 0L && file.length() <= 33554432L) {
               Font baseFont = loadCustomFont(file);
               if (baseFont == null) {
                  failed++;
               } else {
                  String displayName = makeCustomDisplayName(file, rebuiltDefinitions);
                  FontManager.FontDefinition definition = FontManager.FontDefinition.custom(displayName, file);
                  rebuiltDefinitions.put(displayName, definition);
                  validatedCustomFonts.put(definition.cacheKey, baseFont);
                  loaded++;
               }
            } else {
               failed++;
            }
         }
      }

      clearRendererCache();
      BASE_FONT_CACHE.clear();
      BASE_FONT_CACHE.putAll(validatedCustomFonts);
      fontDefinitions = Collections.unmodifiableMap(rebuiltDefinitions);
      String[] options = new String[rebuiltDefinitions.size() + 1];
      options[0] = "Minecraft";
      int optionIndex = 1;

      for (String displayName : rebuiltDefinitions.keySet()) {
         options[optionIndex++] = displayName;
      }

      hudFontOptions = options;
      synchronized (FONT_SETTINGS) {
         for (SliderSetting setting : FONT_SETTINGS) {
            setting.setOptions(options);
         }
      }

      generation++;
      return new FontManager.ReloadResult(loaded, failed);
   }

   public static RavenFontRenderer getHudRenderer(String family, float scale) {
      family = effectiveFamily(family);
      float safeScale = Math.max(0.5F, Math.min(2.0F, scale));
      return getRenderer(definition(family, false), 10.0F * safeScale);
   }

   public static RavenFontRenderer getInterfaceRenderer(String family, float scale) {
      family = effectiveFamily(family);
      return getRenderer(definition(family, true), 10.0F * scale);
   }

   public static RavenFontRenderer getClickGuiHeaderRenderer(String family) {
      family = effectiveFamily(family);
      return getRendererForPixelHeight(definition(family, true), 10.5F);
   }

   public static RavenFontRenderer getClickGuiSettingRenderer(String family) {
      family = effectiveFamily(family);
      return getRendererForPixelHeight(definition(family, true), 9.0F);
   }

   public static RavenFontRenderer getHudPreviewRenderer(String family) {
      family = effectiveFamily(family);
      return getRendererForPixelHeight(definition(family, false), 9.0F);
   }

   public static RavenFontRenderer getNametagRenderer(String family) {
      family = effectiveFamily(family);
      return getRenderer(definition(family, false), 9.0F);
   }

   public static synchronized RavenFontRenderer getRiseRenderer(float scale) {
      float size = 10.0F * Math.max(0.5F, Math.min(2.0F, scale));
      int density = new ScaledResolution(Minecraft.getMinecraft()).getScaleFactor();
      FontManager.FontDefinition definition = INTERFACE_FONTS.get("Product Sans");
      String key = definition.cacheKey + "#rise#" + size + "#" + density;
      RavenFontRenderer renderer = getCachedRenderer(key, () -> new AtlasText(getBaseFont(definition).deriveFont(size), true, true));
      RISE_FONT_KEYS.remove(key);
      RISE_FONT_KEYS.add(key);

      while (RISE_FONT_KEYS.size() > 2) {
         String oldest = RISE_FONT_KEYS.iterator().next();
         RISE_FONT_KEYS.remove(oldest);
         RavenFontRenderer expired = FONT_CACHE.remove(oldest);
         if (expired != null) {
            expired.destroy();
         }
      }

      return renderer;
   }

   public static AtlasText getTargetHudRenderer(float designSize) {
      return getTargetHudRenderer("Inter SemiBold", designSize);
   }

   public static AtlasText getTargetHudRenderer(String family, float designSize) {
      float density = new ScaledResolution(Minecraft.getMinecraft()).getScaleFactor();
      return getBreezeRenderer(family, designSize, density);
   }

   public static synchronized AtlasText getBreezeRenderer(String family, float designSize, float effectiveDensity) {
      float safeSize = Math.max(4.0F, designSize);
      float safeDensity = Math.max(1.0F, effectiveDensity);
      FontManager.FontDefinition definition = resolveVectorDefinition(family);
      String key = definition.cacheKey + "#breeze#" + quantizeForCacheKey(safeSize) + "#" + quantizeForCacheKey(safeDensity);
      AtlasText cached = BREEZE_RENDERERS.get(key);
      if (cached != null) {
         return cached;
      }

      Font baseFont = getBaseFont(definition);
      if (baseFont == null) {
         definition = INTERFACE_FONTS.get("Inter SemiBold");
         baseFont = getBaseFont(definition);
      }

      AtlasText created = new AtlasText(baseFont.deriveFont(safeSize), safeDensity);
      BREEZE_RENDERERS.put(key, created);
      return created;
   }

   private static FontManager.FontDefinition resolveVectorDefinition(String family) {
      if (family != null && !isMinecraftFont(family)) {
         FontManager.FontDefinition bundled = INTERFACE_FONTS.get(family);
         if (bundled != null) {
            return bundled;
         }

         FontManager.FontDefinition custom = fontDefinitions.get(family);
         if (custom != null) {
            return custom;
         }
      }

      return INTERFACE_FONTS.get("Inter SemiBold");
   }

   private static String effectiveFamily(String family) {
      return Rise.isActive() ? "Product Sans" : family;
   }

   private static FontManager.FontDefinition definition(String family, boolean interfaceFont) {
      if (isMinecraftFont(family)) {
         return null;
      }

      FontManager.FontDefinition bundled = INTERFACE_FONTS.get(family);
      return bundled != null ? bundled : fontDefinitions.get(family);
   }

   private static RavenFontRenderer getRenderer(final FontManager.FontDefinition fontDefinition, float fontSize) {
      final float safeFontSize = Math.max(1.0F, fontSize);
      if (fontDefinition == null) {
         return getMinecraftRenderer(safeFontSize);
      }

      String key = fontDefinition.cacheKey + "#" + quantizeForCacheKey(safeFontSize);
      return getCachedRenderer(key, new Supplier<RavenFontRenderer>() {
         public RavenFontRenderer get() {
            Font baseFont = FontManager.getBaseFont(fontDefinition);
            return baseFont == null ? FontManager.getMinecraftRenderer(safeFontSize) : new GlyphFontRenderer(baseFont.deriveFont(safeFontSize), true);
         }
      });
   }

   private static RavenFontRenderer getRendererForPixelHeight(final FontManager.FontDefinition fontDefinition, float targetHeight) {
      final float safeTargetHeight = Math.max(1.0F, targetHeight);
      if (fontDefinition == null) {
         return getMinecraftRenderer(safeTargetHeight);
      }

      String key = fontDefinition.cacheKey + "#height#" + quantizeForCacheKey(safeTargetHeight);
      return getCachedRenderer(key, new Supplier<RavenFontRenderer>() {
         public RavenFontRenderer get() {
            Font baseFont = FontManager.getBaseFont(fontDefinition);
            return baseFont == null ? FontManager.getMinecraftRenderer(safeTargetHeight) : FontManager.createHeightMatchedRenderer(baseFont, safeTargetHeight);
         }
      });
   }

   private static RavenFontRenderer createHeightMatchedRenderer(Font baseFont, float targetHeight) {
      float derivedSize = targetHeight;
      GlyphFontRenderer renderer = new GlyphFontRenderer(baseFont.deriveFont(derivedSize), true);

      for (int i = 0; i < 2; i++) {
         float measuredHeight = Math.max(1.0F, renderer.getFontHeight());
         float difference = Math.abs(measuredHeight - targetHeight);
         if (difference <= 0.5F) {
            break;
         }

         GlyphFontRenderer previousRenderer = renderer;
         derivedSize = Math.max(1.0F, derivedSize * (targetHeight / measuredHeight));
         renderer = new GlyphFontRenderer(baseFont.deriveFont(derivedSize), true);
         previousRenderer.destroy();
      }

      return renderer;
   }

   private static RavenFontRenderer getMinecraftRenderer(float fontSize) {
      float vanillaHeight = Math.max(1.0F, Minecraft.getMinecraft().fontRendererObj.FONT_HEIGHT);
      final float scale = Math.max(0.5F, Math.min(2.0F, fontSize / vanillaHeight));
      String key = "Minecraft#" + quantizeForCacheKey(scale);
      return getCachedRenderer(key, new Supplier<RavenFontRenderer>() {
         public RavenFontRenderer get() {
            return new MinecraftFontAdapter(Minecraft.getMinecraft().fontRendererObj, scale);
         }
      });
   }

   public static boolean isMinecraftFont(String family) {
      return family == null || "Minecraft".equalsIgnoreCase(family);
   }

   private static Font getBaseFont(FontManager.FontDefinition definition) {
      Font cached = BASE_FONT_CACHE.get(definition.cacheKey);
      if (cached != null) {
         return cached;
      } else {
         Font loaded = definition.customFile == null ? loadBundledFont(definition.bundledFileName) : loadCustomFont(definition.customFile);
         if (loaded != null) {
            Font existing = BASE_FONT_CACHE.putIfAbsent(definition.cacheKey, loaded);
            return existing == null ? loaded : existing;
         } else {
            return null;
         }
      }
   }

   private static Font loadBundledFont(String fileName) {
      try (InputStream inputStream = FontManager.class.getResourceAsStream("/assets/raveninjection/fonts/" + fileName)) {
         return createFont(readFontData(inputStream));
      } catch (IOException ignored) {
         return null;
      }
   }

   private static Font loadCustomFont(File file) {
      try (InputStream inputStream = new FileInputStream(file)) {
         return createFont(readFontData(inputStream));
      } catch (IOException ignored) {
         return null;
      }
   }

   private static Font createFont(byte[] fontData) {
      if (fontData == null) {
         return null;
      }

      try {
         return Font.createFont(0, new ByteArrayInputStream(fontData));
      } catch (Exception ignored) {
         try {
            return Font.createFont(1, new ByteArrayInputStream(fontData));
         } catch (Exception ignoredAgain) {
            return null;
         }
      }
   }

   private static byte[] readFontData(InputStream inputStream) throws IOException {
      if (inputStream == null) {
         return null;
      }

      ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
      byte[] buffer = new byte[4096];

      int read;
      while ((read = inputStream.read(buffer)) != -1) {
         outputStream.write(buffer, 0, read);
      }

      return outputStream.toByteArray();
   }

   private static String makeCustomDisplayName(File file, Map<String, FontManager.FontDefinition> definitions) {
      String fileName = file.getName();
      int extensionIndex = fileName.lastIndexOf(46);
      String baseName = extensionIndex > 0 ? fileName.substring(0, extensionIndex) : fileName;
      String displayName = baseName;
      if (!definitions.containsKey(displayName)) {
         return displayName;
      }

      displayName = fileName;
      int suffix = 2;

      while (definitions.containsKey(displayName)) {
         displayName = fileName + " (" + suffix++ + ")";
      }

      return displayName;
   }

   private static boolean isSupportedFontFile(String name) {
      String lowerName = name.toLowerCase(Locale.ROOT);
      return lowerName.endsWith(".ttf") || lowerName.endsWith(".otf");
   }

   private static void ensureFontDirectory() {
      if (!FONT_DIRECTORY.exists()) {
         FONT_DIRECTORY.mkdirs();
      }
   }

   private static float quantizeForCacheKey(float value) {
      return Math.round(value * 100.0F) / 100.0F;
   }

   private static synchronized RavenFontRenderer getCachedRenderer(String key, Supplier<RavenFontRenderer> rendererSupplier) {
      RavenFontRenderer renderer = FONT_CACHE.get(key);
      if (renderer != null) {
         return renderer;
      }

      renderer = rendererSupplier.get();
      FONT_CACHE.put(key, renderer);
      trimFontCache();
      return renderer;
   }

   private static synchronized void clearRendererCache() {
      for (RavenFontRenderer renderer : FONT_CACHE.values()) {
         if (renderer != null) {
            renderer.destroy();
         }
      }

      FONT_CACHE.clear();
      RISE_FONT_KEYS.clear();

      for (AtlasText renderer : BREEZE_RENDERERS.values()) {
         if (renderer != null) {
            renderer.destroy();
         }
      }

      BREEZE_RENDERERS.clear();
   }

   private static void trimFontCache() {
      while (FONT_CACHE.size() > 512) {
         Iterator<Entry<String, RavenFontRenderer>> iterator = FONT_CACHE.entrySet().iterator();
         if (!iterator.hasNext()) {
            return;
         }

         Entry<String, RavenFontRenderer> eldestEntry = iterator.next();
         iterator.remove();
         if (eldestEntry.getValue() != null) {
            eldestEntry.getValue().destroy();
         }
      }
   }

   static {
      reloadCustomFonts();
   }

   private static final class FontDefinition {
      private final String displayName;
      private final String bundledFileName;
      private final File customFile;
      private final String cacheKey;

      private FontDefinition(String displayName, String bundledFileName, File customFile, String cacheKey) {
         this.displayName = displayName;
         this.bundledFileName = bundledFileName;
         this.customFile = customFile;
         this.cacheKey = cacheKey;
      }

      private static FontManager.FontDefinition bundled(String displayName, String fileName) {
         return new FontManager.FontDefinition(displayName, fileName, null, "bundled:" + fileName);
      }

      private static FontManager.FontDefinition custom(String displayName, File file) {
         return new FontManager.FontDefinition(displayName, null, file, "custom:" + file.getAbsolutePath());
      }
   }

   public static final class ReloadResult {
      private final int loaded;
      private final int failed;

      ReloadResult(int loaded, int failed) {
         this.loaded = loaded;
         this.failed = failed;
      }

      public int getLoaded() {
         return this.loaded;
      }

      public int getFailed() {
         return this.failed;
      }
   }
}
