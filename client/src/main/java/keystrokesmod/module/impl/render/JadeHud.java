package keystrokesmod.module.impl.render;

import io.github.raveninjection.client.render.GuiBatch;
import java.awt.Color;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import keystrokesmod.module.Module;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.impl.combat.Velocity;
import keystrokesmod.module.setting.Setting;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.GroupSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.RenderUtils;
import keystrokesmod.utility.Theme;
import keystrokesmod.utility.font.FontManager;
import keystrokesmod.utility.font.RavenFontRenderer;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import org.lwjgl.input.Keyboard;

final class JadeHud {
   private static final String[] WAVE_AXES = new String[]{"Vertical", "Horizontal"};
   private static final String[] VERTICAL_DIRECTIONS = new String[]{"Down", "Up"};
   private static final String[] HORIZONTAL_DIRECTIONS = new String[]{"Left", "Right"};
   private static final String[] FONTS = new String[]{"Modern", "Bold", "Minecraft", "Inter"};
   private static final String[] FONT_FAMILIES = new String[]{"Product Sans", "Inter SemiBold", "Minecraft", "Inter"};
   private static final String[] OUTLINE_MODES = new String[]{"None", "Bar", "Dash", "Full"};
   private static final String[] SORT_MODES = new String[]{"Length", "Alphabetical"};
   private static final int BAR = 1;
   private static final int DASH = 2;
   private static final int FULL = 3;
   private static final float ROW_SPACING = 12.0F;
   private static final float VISIBLE_PROGRESS = 0.015F;
   private static final long WAVE_PERIOD_MS = 7500L;
   private static final double WAVE_PHASE_SCALE = 0.12;
   private static final double HORIZONTAL_WAVE_SCALE = 0.35;
   private static final String EXAMPLE = "Example HUD";
   private final List<Setting> owned = new ArrayList<>();
   private final GroupSetting group;
   private final SliderSetting waveAxis;
   private final SliderSetting verticalDirection;
   private final SliderSetting horizontalDirection;
   private final SliderSetting waveSpeed;
   private final SliderSetting waveLength;
   private final SliderSetting font;
   private final SliderSetting scale;
   private final SliderSetting animationSpeed;
   private final SliderSetting outline;
   private final SliderSetting sort;
   private final SliderSetting rounding;
   private final SliderSetting paddingX;
   private final SliderSetting paddingY;
   private final SliderSetting opacity;
   private final SliderSetting shadowRadius;
   private final SliderSetting shadowOpacity;
   private final ButtonSetting background;
   private final ButtonSetting roundAlignedSide;
   private final ButtonSetting shadow;
   private final ButtonSetting textShadow;
   private final ButtonSetting lowercase;
   private final ButtonSetting showInfo;
   private final ButtonSetting bind;
   private final ButtonSetting onlyBound;
   private final Map<Module, JadeHud.Entry> entries = new IdentityHashMap<>();
   private final GuiBatch shadowBatch = new GuiBatch();
   private long lastFrameNanos;
   private int[] colors = new int[0];

   JadeHud(HUD hud) {
      this.group = this.add(hud, new GroupSetting("Arraylist"));
      this.waveAxis = this.add(hud, new SliderSetting(this.group, "Wave axis", 0, WAVE_AXES));
      this.verticalDirection = this.add(hud, new SliderSetting(this.group, "Wave direction", 0, VERTICAL_DIRECTIONS));
      this.horizontalDirection = this.add(hud, new SliderSetting(this.group, "Horizontal wave direction", 0, HORIZONTAL_DIRECTIONS));
      this.waveSpeed = this.add(hud, new SliderSetting(this.group, "Wave speed", 1.0, 0.1, 5.0, 0.1));
      this.waveLength = this.add(hud, new SliderSetting(this.group, "Wave length", 1.0, 0.5, 5.0, 0.1));
      this.font = this.add(hud, new SliderSetting(this.group, "Font", 0, FONTS));
      this.scale = this.add(hud, new SliderSetting(this.group, "Scale", 1.0, 0.5, 2.0, 0.1));
      this.animationSpeed = this.add(hud, new SliderSetting(this.group, "Animation speed", 14.0, 4.0, 30.0, 0.5));
      this.outline = this.add(hud, new SliderSetting(this.group, "Outline", 0, OUTLINE_MODES));
      this.sort = this.add(hud, new SliderSetting(this.group, "Sort", 0, SORT_MODES));
      this.background = this.add(hud, new ButtonSetting(this.group, "Draw background", false));
      this.rounding = this.add(hud, new SliderSetting(this.group, "Background rounding", 3.0, 0.0, 10.0, 0.5));
      this.roundAlignedSide = this.add(hud, new ButtonSetting(this.group, "Round aligned side", false));
      this.paddingX = this.add(hud, new SliderSetting(this.group, "Background padding X", 2.0, 0.0, 10.0, 0.5));
      this.paddingY = this.add(hud, new SliderSetting(this.group, "Background padding Y", 2.0, 0.0, 10.0, 0.5));
      this.opacity = this.add(hud, new SliderSetting(this.group, "Background opacity", 0.45, 0.0, 1.0, 0.05));
      this.shadow = this.add(hud, new ButtonSetting(this.group, "Shadow", false));
      this.shadowRadius = this.add(hud, new SliderSetting(this.group, "Shadow radius", 3.5, 1.0, 10.0, 0.5));
      this.shadowOpacity = this.add(hud, new SliderSetting(this.group, "Shadow opacity", 1.0, 0.0, 1.0, 0.05));
      this.textShadow = this.add(hud, new ButtonSetting(this.group, "Text shadow", true));
      this.lowercase = this.add(hud, new ButtonSetting(this.group, "Lowercase", false));
      this.showInfo = this.add(hud, new ButtonSetting(this.group, "Show module info", true));
      this.bind = this.add(hud, new ButtonSetting(this.group, "Bind", false));
      this.onlyBound = this.add(hud, new ButtonSetting(this.group, "Only Bound Visible", false));
   }

   private <T extends Setting> T add(HUD hud, T setting) {
      setting.visible = false;
      hud.registerSetting(setting);
      this.owned.add(setting);
      return (T)setting;
   }

   boolean owns(Setting setting) {
      return this.owned.contains(setting);
   }

   void guiUpdate(HUD hud, boolean flag) {
      if (!flag) {
         for (Setting setting : this.owned) {
            setting.setVisible(false, hud);
         }
      } else {
         for (Setting setting2 : this.owned) {
            setting2.setVisible(true, hud);
         }

         boolean flag2 = palette().length > 1;
         boolean flag3 = this.isVertical();
         this.waveAxis.setVisible(flag2, hud);
         this.verticalDirection.setVisible(flag2 && flag3, hud);
         this.horizontalDirection.setVisible(flag2 && !flag3, hud);
         this.waveSpeed.setVisible(flag2, hud);
         this.waveLength.setVisible(flag2, hud);
         boolean flag4 = this.background.isToggled();
         this.rounding.setVisible(flag4, hud);
         this.roundAlignedSide.setVisible(flag4, hud);
         this.paddingX.setVisible(flag4, hud);
         this.paddingY.setVisible(flag4, hud);
         this.opacity.setVisible(flag4, hud);
         this.shadow.setVisible(flag4, hud);
         this.shadowRadius.setVisible(flag4 && this.shadow.isToggled(), hud);
         this.shadowOpacity.setVisible(flag4 && this.shadow.isToggled(), hud);
         this.bind.setVisible(this.showInfo.isToggled(), hud);
      }
   }

   void reset() {
      this.entries.clear();
      this.lastFrameNanos = 0L;
   }

   void render(ScaledResolution scaledResolution, float value, float value2) {
      long time = System.nanoTime();
      float value3 = this.lastFrameNanos == 0L ? 0.0F : Math.min(0.05F, Math.max(0.0F, (float)(time - this.lastFrameNanos) / 1.0E9F));
      this.lastFrameNanos = time;
      this.colors = palette();
      JadeHud.Layout layout2 = this.layout(scaledResolution, value);
      List<Module> list = this.visibleModules(true);
      Set set = Collections.newSetFromMap(new IdentityHashMap());
      set.addAll(list);

      for (Module module : list) {
         JadeHud.Entry ifAbsent = this.entries.computeIfAbsent(module, value4 -> new JadeHud.Entry());
         ifAbsent.text = this.text(module);
         ifAbsent.width = layout2.font.getStringWidth(ifAbsent.text);
      }

      ArrayList<Module> arrayList = new ArrayList<>(list);
      arrayList.sort(this.comparator(layout2.font));
      ArrayList<Module> arrayList2 = new ArrayList<>();

      for (Map.Entry entry : this.entries.entrySet()) {
         if (!set.contains(entry.getKey()) && ((JadeHud.Entry)entry.getValue()).progress > 0.015F) {
            arrayList2.add((Module)entry.getKey());
         }
      }

      arrayList2.sort(Comparator.comparingDouble(value5 -> this.entries.get(value5).y));

      for (Module module2 : arrayList2) {
         int index = Math.max(0, Math.round((this.entries.get(module2).y - value2) / Math.max(1.0F, layout2.rowHeight)));
         arrayList.add(Math.min(index, arrayList.size()), module2);
      }

      float input = (float)this.animationSpeed.getInput();
      float value6 = value2;

      for (Module module3 : (Iterable<Module>) arrayList) {
         JadeHud.Entry entry2 = this.entries.get(module3);
         entry2.progress = smooth(entry2.progress, set.contains(module3) ? 1.0F : 0.0F, value3, input);
         entry2.y = value6;
         value6 += layout2.rowHeight * fade(entry2.progress);
      }

      Iterator iterator2 = this.entries.entrySet().iterator();

      while (iterator2.hasNext()) {
         Map.Entry entry3 = (Map.Entry)iterator2.next();
         if (((JadeHud.Entry)entry3.getValue()).progress <= 0.015F && !set.contains(entry3.getKey())) {
            iterator2.remove();
         }
      }

      ArrayList arrayList3 = new ArrayList(arrayList.size());
      double amount = 0.0;

      for (Module module4 : arrayList) {
         JadeHud.Entry entry4 = this.entries.get(module4);
         float value7 = fade(entry4.progress);
         if (!(value7 <= 0.015F)) {
            arrayList3.add(this.row(layout2, entry4.text, entry4.width, value, entry4.y, value7, amount));
            if (this.isVertical()) {
               amount += this.waveStep();
            }
         }
      }

      this.draw(layout2, arrayList3, true);
   }

   float[] preview(ScaledResolution scaledResolution, float value, float value2) {
      this.colors = palette();
      JadeHud.Layout layout2 = this.layout(scaledResolution, value);
      List<Module> list = this.visibleModules(false);
      list.sort(this.comparator(layout2.font));
      ArrayList<String> arrayList = new ArrayList<>(list.size());

      for (Module module : list) {
         arrayList.add(this.text(module));
      }

      if (arrayList.isEmpty()) {
         arrayList.add("Example HUD");
      }

      ArrayList<JadeHud.Row> arrayList2 = new ArrayList<>(arrayList.size());
      double amount = 0.0;
      float value3 = value2;

      for (String text2 : arrayList) {
         arrayList2.add(this.row(layout2, text2, layout2.font.getStringWidth(text2), value, value3, 1.0F, amount));
         if (this.isVertical()) {
            amount += this.waveStep();
         }

         value3 += layout2.rowHeight;
      }

      this.draw(layout2, arrayList2, false);
      float value4 = value;
      float value5 = value;

      for (JadeHud.Row row2 : arrayList2) {
         value4 = Math.min(value4, row2.outerLeft);
         value5 = Math.max(value5, row2.outerRight);
      }

      return new float[]{value4, value2, value5, value3};
   }

   private List<Module> visibleModules(boolean flag) {
      boolean flag2 = ModuleManager.antiKnockback != null && ModuleManager.antiKnockback.isEnabled();
      ArrayList arrayList = new ArrayList();
      synchronized (ModuleManager.organizedModules) {
         for (Module module : ModuleManager.organizedModules) {
            if (module.isEnabled()
               && !(module instanceof HUD)
               && !module.isHidden()
               && module != ModuleManager.commandLine
               && (!flag2 || !(module instanceof Velocity))
               && (!this.onlyBound.isToggled() || module.getKeycode() != 0)) {
               if (flag) {
                  module.getInfoUpdate();
               }

               arrayList.add(module);
            }
         }

         return arrayList;
      }
   }

   private Comparator<Module> comparator(RavenFontRenderer ravenFontRenderer) {
      return (int)this.sort.getInput() == 1
         ? Comparator.comparing(Module::getNameInHud)
         : Comparator.<Module>comparingInt(value -> ravenFontRenderer.getStringWidth(this.text(value))).reversed();
   }

   private String text(Module module) {
      boolean flag = this.showInfo.isToggled();
      String nameInHud = module.hudLabel(module.getNameInHud(), flag ? module.getInfo() : "", this.lowercase.isToggled(), false);
      if (flag && this.bind.isToggled() && module.getKeycode() != 0) {
         String keycode = module.getKeycode() >= 1000 ? "M" + (module.getKeycode() - 1000) : Keyboard.getKeyName(module.getKeycode());
         String text2 = " §7(" + (keycode == null ? "?" : keycode) + ")";
         return nameInHud + (this.lowercase.isToggled() ? text2.toLowerCase(Locale.getDefault()) : text2);
      } else {
         return nameInHud;
      }
   }

   private RavenFontRenderer fontRenderer() {
      int index = Math.max(0, Math.min(FONT_FAMILIES.length - 1, (int)this.font.getInput()));
      return FontManager.getHudRenderer(FONT_FAMILIES[index], (float)this.scale.getInput());
   }

   private JadeHud.Layout layout(ScaledResolution scaledResolution, float value) {
      JadeHud.Layout layout2 = new JadeHud.Layout();
      layout2.font = this.fontRenderer();
      layout2.scale = (float)this.scale.getInput();
      layout2.textTop = layout2.font.getTextTopOffset();
      layout2.paddingX = Math.max(0, Math.round((float)this.paddingX.getInput() * layout2.scale));
      int index = Math.max(0, Math.round((float)this.paddingY.getInput() * layout2.scale));
      layout2.paddingTop = (index + 1) / 2;
      layout2.thickness = Math.max(1, Math.round(layout2.scale));
      layout2.rowHeight = Math.max(1, Math.max(1, layout2.font.getTextBottomOffset() - layout2.textTop) + index);
      layout2.right = value >= scaledResolution.getScaledWidth() * 0.5F;
      return layout2;
   }

   private JadeHud.Row row(JadeHud.Layout layout, String text, int index, float value, float value2, float value3, double amount) {
      JadeHud.Row row2 = new JadeHud.Row();
      row2.text = text;
      row2.width = index;
      row2.fade = value3;
      float value4 = (1.0F - value3) * 12.0F;
      float value5 = layout.right ? value + value4 - index : value - value4;
      row2.textX = value5;
      row2.textY = value2 + layout.paddingTop - layout.textTop;
      row2.left = value5 - layout.paddingX;
      row2.right = value5 + index + layout.paddingX;
      row2.top = value2;
      row2.bottom = value2 + layout.rowHeight;
      row2.outerLeft = row2.left - layout.thickness;
      row2.outerRight = row2.right + layout.thickness;
      row2.color = withAlpha(this.color(this.wave(amount, (row2.left + row2.right) * 0.5)), value3);
      return row2;
   }

   private void draw(JadeHud.Layout layout, List<JadeHud.Row> list, boolean flag) {
      if (!list.isEmpty()) {
         int index = list.size();
         float[] values = new float[index];
         float[] values2 = new float[index];
         values[0] = ((JadeHud.Row)list.get(0)).top;

         for (int i = 1; i < index; i++) {
            float value = (((JadeHud.Row)list.get(i - 1)).bottom + ((JadeHud.Row)list.get(i)).top) * 0.5F;
            values2[i - 1] = value;
            values[i] = value;
         }

         values2[index - 1] = ((JadeHud.Row)list.get(index - 1)).bottom;
         int input = (int)this.outline.getInput();
         boolean flag2 = this.background.isToggled();

         try {
            if (flag2 && this.shadow.isToggled()) {
               this.drawShadows(layout, list, values, values2);
            }

            for (int j = 0; j < index; j++) {
               JadeHud.Row row = (JadeHud.Row)list.get(j);
               if (flag2) {
                  int index2 = Math.max(0, Math.min(255, (int)Math.round(this.opacity.getInput() * 255.0)));
                  int index3 = flag ? Math.round(index2 * row.fade) : index2;
                  this.drawBackground(
                     layout,
                     row,
                     j > 0 ? (JadeHud.Row)list.get(j - 1) : null,
                     j + 1 < index ? (JadeHud.Row)list.get(j + 1) : null,
                     index3 << 24,
                     values[j],
                     values2[j]
                  );
               }

               if (input == 1) {
                  sideBar(layout, row, values[j], values2[j]);
               } else if (input == 2) {
                  float value2 = (values[j] + values2[j]) * 0.5F;
                  float value3 = Math.max(2.0F, layout.thickness * 2.5F);
                  float value4 = Math.max(value2 - value3, values[j]);
                  float value5 = Math.min(value2 + value3, values2[j]);
                  if (value5 > value4) {
                     sideBar(layout, row, value4, value5);
                  }
               }
            }

            if (input == 3) {
               this.drawFullOutline(layout, list, values, values2);
            }

            for (JadeHud.Row row2 : list) {
               this.drawText(layout.font, row2);
            }
         } finally {
            GlStateManager.enableTexture2D();
            GlStateManager.disableBlend();
            GlStateManager.enableAlpha();
            GlStateManager.alphaFunc(516, 0.1F);
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
         }
      }
   }

   private static void sideBar(JadeHud.Layout layout, JadeHud.Row row, float value, float value2) {
      if (layout.right) {
         RenderUtils.drawRect(row.right, value, row.outerRight, value2, row.color);
      } else {
         RenderUtils.drawRect(row.outerLeft, value, row.left, value2, row.color);
      }
   }

   private void drawText(RavenFontRenderer ravenFontRenderer, JadeHud.Row row) {
      boolean flag = this.textShadow.isToggled();
      if (this.colors.length > 1 && !this.isVertical()) {
         float textX2 = row.textX;
         ravenFontRenderer.drawGlyphString(
            row.text, textX2, row.textY, (value, value2, value3, value4) -> value4 != null ? value4 : this.color(this.wave(0.0, textX2 + value2 + value3 * 0.5F)), flag
         );
      } else {
         ravenFontRenderer.drawString(row.text, row.textX, row.textY, row.color, flag);
      }
   }

   private void drawShadows(JadeHud.Layout layout, List<JadeHud.Row> list, float[] values, float[] values2) {
      float input = (float)this.shadowRadius.getInput() * 2.0F;
      float value = this.cornerRadius(layout);
      this.shadowBatch.begin();
      GlStateManager.disableAlpha();

      try {
         for (int i = 0; i < list.size(); i++) {
            JadeHud.Row row = (JadeHud.Row)list.get(i);
            int index = Math.max(0, Math.min(255, Math.round((float)this.shadowOpacity.getInput() * row.fade * 255.0F)));
            float value2 = this.backgroundLeft(layout, row);
            float value3 = this.backgroundRight(layout, row);
            this.shadowBatch.shadow(value2, values[i], value3 - value2, values2[i] - values[i], value, input, index << 24);
         }
      } finally {
         this.shadowBatch.end();
         GlStateManager.enableAlpha();
      }
   }

   private float cornerRadius(JadeHud.Layout layout) {
      return Math.max(0.0F, (float)this.rounding.getInput() * layout.scale);
   }

   private float backgroundLeft(JadeHud.Layout layout, JadeHud.Row row) {
      int input = (int)this.outline.getInput();
      return (input == 1 || input == 2) && !layout.right ? row.outerLeft : row.left;
   }

   private float backgroundRight(JadeHud.Layout layout, JadeHud.Row row) {
      int input = (int)this.outline.getInput();
      return (input == 1 || input == 2) && layout.right ? row.outerRight : row.right;
   }

   private void drawBackground(JadeHud.Layout layout, JadeHud.Row row, JadeHud.Row row2, JadeHud.Row row3, int index, float value, float value2) {
      float value3 = this.backgroundLeft(layout, row);
      float value4 = this.backgroundRight(layout, row);
      boolean flag = this.roundAlignedSide.isToggled();
      boolean flag2 = wider(row, row2);
      boolean flag3 = wider(row, row3);
      boolean flag4 = row2 == null && value <= Math.max(1.0F, layout.scale);
      if (flag4) {
         flag2 = false;
      }

      boolean flag5 = flag && row2 == null && !flag4;
      boolean flag6 = flag && row3 == null;
      boolean flag7 = layout.right ? flag2 : flag5;
      boolean flag8 = layout.right ? flag3 : flag6;
      boolean flag9 = layout.right ? flag5 : flag2;
      boolean flag10 = layout.right ? flag6 : flag3;
      float value5 = Math.max(0.0F, Math.min(this.cornerRadius(layout), Math.min(value4 - value3, value2 - value) * 0.5F));
      if (value5 <= 0.0F) {
         RenderUtils.drawRect(value3, value, value4, value2, index);
      } else {
         float value6 = neighbourRadius(layout, row, row2, value5);
         float value7 = neighbourRadius(layout, row, row3, value5);
         float value8 = flag7 ? (layout.right ? value6 : value5) : 0.0F;
         float value9 = flag8 ? (layout.right ? value7 : value5) : 0.0F;
         float value10 = flag9 ? (layout.right ? value5 : value6) : 0.0F;
         float value11 = flag10 ? (layout.right ? value5 : value7) : 0.0F;
         roundedRect(value3, value, value4, value2, index, value8, value10, value11, value9);
      }
   }

   private static boolean wider(JadeHud.Row row, JadeHud.Row row2) {
      return row2 == null || row.width >= row2.width + 0.5;
   }

   private static float neighbourRadius(JadeHud.Layout layout, JadeHud.Row row, JadeHud.Row row2, float value) {
      if (row2 == null) {
         return value;
      }

      float value2 = Math.abs(row.width - row2.width);
      float value3 = Math.max(1.0F, 2.0F * layout.scale);
      return value2 >= value3 ? value : value * (0.75F + 0.25F * Math.max(0.0F, value2 / value3));
   }

   private void drawFullOutline(JadeHud.Layout layout, List<JadeHud.Row> list, float[] values, float[] values2) {
      float value = 0.0F;

      for (JadeHud.Row row : list) {
         value += row.fade;
      }

      value = Math.max(0.0F, Math.min(1.0F, value / list.size()));
      float value2 = Math.max(1.0F, layout.thickness);
      GlStateManager.enableBlend();
      GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
      GlStateManager.disableTexture2D();
      GlStateManager.shadeModel(7425);
      Tessellator tessellator = Tessellator.getInstance();
      WorldRenderer worldRenderer = tessellator.getWorldRenderer();
      worldRenderer.begin(7, DefaultVertexFormats.POSITION_COLOR);

      for (int i = 0; i < list.size(); i++) {
         JadeHud.Row row2 = (JadeHud.Row)list.get(i);
         float value3 = values[i];
         float value4 = values2[i];
         this.outlineQuad(worldRenderer, row2.left - value2, value3, row2.left, value4, value);
         this.outlineQuad(worldRenderer, row2.right, value3, row2.right + value2, value4, value);
         if (i == 0) {
            this.outlineQuad(worldRenderer, row2.left - value2, value3 - value2, row2.right + value2, value3, value);
         }

         if (i == list.size() - 1) {
            this.outlineQuad(worldRenderer, row2.left - value2, value4, row2.right + value2, value4 + value2, value);
         }

         if (i + 1 < list.size()) {
            JadeHud.Row row3 = (JadeHud.Row)list.get(i + 1);
            if (row3.left < row2.left) {
               this.outlineQuad(worldRenderer, row3.left - value2, value4, row2.left, value4 + value2, value);
            } else if (row3.left > row2.left) {
               this.outlineQuad(worldRenderer, row2.left - value2, value4 - value2, row3.left, value4, value);
            }

            if (row3.right > row2.right) {
               this.outlineQuad(worldRenderer, row2.right, value4, row3.right + value2, value4 + value2, value);
            } else if (row3.right < row2.right) {
               this.outlineQuad(worldRenderer, row3.right, value4 - value2, row2.right + value2, value4, value);
            }
         }
      }

      tessellator.draw();
      GlStateManager.shadeModel(7424);
      GlStateManager.enableTexture2D();
      GlStateManager.disableBlend();
   }

   private void outlineQuad(WorldRenderer worldRenderer, float value, float value2, float value3, float value4, float value5) {
      if (!(value3 <= value) && !(value4 <= value2)) {
         this.outlineVertex(worldRenderer, value, value4, value5);
         this.outlineVertex(worldRenderer, value3, value4, value5);
         this.outlineVertex(worldRenderer, value3, value2, value5);
         this.outlineVertex(worldRenderer, value, value2, value5);
      }
   }

   private void outlineVertex(WorldRenderer worldRenderer, float value, float value2, float value3) {
      double amount = this.isVertical() ? value2 * this.waveStep() / 12.0 : this.wave(0.0, value);
      int index = withAlpha(this.color(amount), value3);
      worldRenderer.pos(value, value2, 0.0).color(index >> 16 & 0xFF, index >> 8 & 0xFF, index & 0xFF, index >>> 24).endVertex();
   }

   private static void roundedRect(float value, float value2, float value3, float value4, int index, float value5, float value6, float value7, float value8) {
      if (!(value3 <= value) && !(value4 <= value2)) {
         if (Math.max(Math.max(value5, value6), Math.max(value7, value8)) <= 0.0F) {
            RenderUtils.drawRect(value, value2, value3, value4, index);
         } else {
            int index2 = index >>> 24;
            int index3 = index >> 16 & 0xFF;
            int index4 = index >> 8 & 0xFF;
            int index5 = index & 0xFF;
            GlStateManager.enableBlend();
            GlStateManager.disableTexture2D();
            GlStateManager.disableAlpha();
            GlStateManager.disableCull();
            GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
            Tessellator tessellator = Tessellator.getInstance();
            WorldRenderer worldRenderer = tessellator.getWorldRenderer();
            worldRenderer.begin(6, DefaultVertexFormats.POSITION_COLOR);
            worldRenderer.pos((value + value3) * 0.5, (value2 + value4) * 0.5, 0.0).color(index3, index4, index5, index2).endVertex();
            corner(worldRenderer, value3 - value6, value2 + value6, value6, -90.0, 0.0, index3, index4, index5, index2);
            corner(worldRenderer, value3 - value7, value4 - value7, value7, 0.0, 90.0, index3, index4, index5, index2);
            corner(worldRenderer, value + value8, value4 - value8, value8, 90.0, 180.0, index3, index4, index5, index2);
            corner(worldRenderer, value + value5, value2 + value5, value5, 180.0, 270.0, index3, index4, index5, index2);
            worldRenderer.pos(value3 - value6, value2, 0.0).color(index3, index4, index5, index2).endVertex();
            tessellator.draw();
            GlStateManager.enableCull();
            GlStateManager.enableAlpha();
            GlStateManager.enableTexture2D();
            GlStateManager.disableBlend();
         }
      }
   }

   private static void corner(
      WorldRenderer worldRenderer, float value, float value2, float value3, double amount, double amount2, int index, int index2, int index3, int index4
   ) {
      if (value3 <= 0.0F) {
         worldRenderer.pos(value, value2, 0.0).color(index, index2, index3, index4).endVertex();
      } else {
         int index5 = Math.max(4, Math.round(value3 * 2.0F));

         for (int i = 0; i <= index5; i++) {
            double amount3 = Math.toRadians(amount + (amount2 - amount) * i / index5);
            worldRenderer.pos(value + Math.cos(amount3) * value3, value2 + Math.sin(amount3) * value3, 0.0).color(index, index2, index3, index4).endVertex();
         }
      }
   }

   private boolean isVertical() {
      return (int)this.waveAxis.getInput() == 0;
   }

   private double waveStep() {
      return 12.0 / Math.max(0.5, this.waveLength.getInput()) * ((int)this.verticalDirection.getInput() != 0 ? 1 : -1);
   }

   private double wave(double amount, double amount2) {
      return this.isVertical()
         ? amount
         : amount2 * (0.35 / Math.max(0.5, this.waveLength.getInput())) * ((int)this.horizontalDirection.getInput() != 0 ? 1 : -1);
   }

   private int color(double amount) {
      int[] colors2 = this.colors;
      if (colors2.length == 0) {
         return -1;
      }

      if (colors2.length == 1) {
         return colors2[0];
      }

      int index = colors2.length - 1;
      double amount2 = (double)System.currentTimeMillis() / (7500L * index) * Math.max(0.1, this.waveSpeed.getInput()) + amount * 0.12 / ((Math.PI * 2) * index);
      amount2 -= Math.floor(amount2);
      double amount3 = amount2 * index * 2.0;
      double amount4 = amount3 <= index ? amount3 : index * 2 - amount3;
      int index2 = Math.min(index - 1, (int)Math.floor(amount4));
      double amount5 = amount4 - index2;
      return Theme.blendRgb(colors2[index2 + 1], colors2[index2], amount5);
   }

   private static int[] palette() {
      Theme theme = Theme.selected();
      if (theme != Theme.Rainbow) {
         int index = 0xFF000000 | theme.firstColor();
         int index2 = 0xFF000000 | theme.secondColor();
         return index == index2 ? new int[]{index} : new int[]{index, index2};
      }

      int[] indexs = new int[7];

      for (int i = 0; i < indexs.length; i++) {
         indexs[i] = Color.HSBtoRGB(i / 6.0F, 1.0F, 1.0F);
      }

      return indexs;
   }

   private static float smooth(float value, float value2, float value3, float value4) {
      return Math.abs(value2 - value) < 1.0E-4F ? value2 : value + (value2 - value) * (1.0F - (float)Math.pow(2.0, -value4 * value3));
   }

   private static float fade(float value) {
      float value2 = Math.max(0.0F, Math.min(1.0F, value));
      float value3 = 1.0F - value2;
      float value4 = 1.0F - value3 * value3 * value3;
      return value4 <= 0.35F ? 0.0F : Math.max(0.0F, Math.min(1.0F, (value4 - 0.35F) / 0.65F));
   }

   private static int withAlpha(int index, float value) {
      return Math.max(0, Math.min(255, Math.round(255.0F * value))) << 24 | index & 16777215;
   }

   private static final class Entry {
      float progress;
      float y;
      String text = "";
      int width;

      Entry() {
      }
   }

   private static final class Layout {
      RavenFontRenderer font;
      int textTop;
      int paddingX;
      int paddingTop;
      int thickness;
      int rowHeight;
      float scale;
      boolean right;

      Layout() {
      }
   }

   private static final class Row {
      String text;
      int width;
      int color;
      float textX;
      float textY;
      float fade;
      float left;
      float top;
      float right;
      float bottom;
      float outerLeft;
      float outerRight;

      Row() {
      }
   }
}
