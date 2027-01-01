package keystrokesmod.module.impl.client;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import keystrokesmod.Raven;
import keystrokesmod.module.Module;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.setting.Setting;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.ColorSetting;
import keystrokesmod.module.setting.impl.DescriptionSetting;
import keystrokesmod.module.setting.impl.GroupSetting;
import keystrokesmod.module.setting.impl.KeySetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.module.setting.impl.TextSetting;
import keystrokesmod.script.ScriptDefaults;
import keystrokesmod.script.ScriptDefaults.client;
import keystrokesmod.script.ScriptDefaults.gl;
import keystrokesmod.script.ScriptDefaults.keybinds;
import keystrokesmod.script.ScriptDefaults.modules;
import keystrokesmod.script.ScriptDefaults.render;
import keystrokesmod.script.ScriptDefaults.util;
import keystrokesmod.script.ScriptDefaults.world;
import keystrokesmod.script.ScriptDefaults.render.bloom;
import keystrokesmod.script.ScriptDefaults.render.blur;
import keystrokesmod.script.model.Entity;
import keystrokesmod.script.model.Image;
import keystrokesmod.script.model.ItemStack;
import keystrokesmod.script.model.NetworkPlayer;
import keystrokesmod.script.model.Vec3;
import keystrokesmod.utility.RenderUtils;
import keystrokesmod.utility.profile.Profile;
import keystrokesmod.utility.shader.RoundedUtils;

final class RisePresentation extends ScriptDefaults {
   static Rise owner;
   static final String scriptName = "Rise";
   static final modules modules = new modules("Rise");
   static final String CLIENT_NAME = "Rise";
   static final String CLIENT_VERSION = "6.9.7";
   static RisePresentation.RiseClickGuiModule clickGuiModule;
   static RisePresentation.RiseInterfaceModule interfaceModule;
   static RisePresentation.RiseTargetInfoModule targetInfoModule;
   static RisePresentation.RiseFpsCounterModule fpsCounterModule;
   static RisePresentation.RiseBpsCounterModule bpsCounterModule;
   static RisePresentation.ModernGui modernGui;
   static RisePresentation.DropdownGui dropdownGui;
   static RisePresentation.RiseTheme activeTheme = RisePresentation.RiseTheme.BLEND;
   static RisePresentation.RiseLang activeLang = RisePresentation.RiseLang.EN_US;
   static boolean guiScreenOpen = false;
   static String activeGuiMode = "Modern";
   static boolean prevMouse0 = false;
   static boolean prevMouse1 = false;
   static boolean prevMouse2 = false;
   static boolean prevMouse3 = false;
   static boolean prevMouse4 = false;
   static int lastGuiMouseX = 0;
   static int lastGuiMouseY = 0;
   static RisePresentation.ModCard bindingTargetCard = null;
   static int currentGuiBind = 0;
   static boolean prevGuiBindDown = false;
   static final RisePresentation.StopWatch keyToggleCooldown = new RisePresentation.StopWatch();
   static final Map<Module, Boolean> lastModuleStates = new HashMap<>();
   static boolean moduleStatesInitialized = false;
   static Entity lastAttackedTarget = null;
   static long lastAttackTimeMs = 0L;

   static void initialize(Rise parent, ModuleManager manager) {
      owner = parent;
      currentGuiBind = owner.guiKey.getKey();
      loadPersistedState();
      ensureModulesCreated();
      manager.addModule(interfaceModule);
      manager.addModule(targetInfoModule);
      manager.addModule(fpsCounterModule);
      manager.addModule(bpsCounterModule);
      interfaceModule.hidden = true;
      targetInfoModule.hidden = true;
      fpsCounterModule.hidden = true;
      bpsCounterModule.hidden = true;
   }

   void onEnable() {
      keyToggleCooldown.millis = 0L;
      loadPersistedState();
      KeySetting scriptKs = findSelfScriptKeySetting();
      if (scriptKs != null) {
         currentGuiBind = Math.max(0, scriptKs.getKey());
      }

      ensureModulesCreated();
      applyGuiBindEverywhere(currentGuiBind, true);
      prevGuiBindDown = isGuiBindPressedRaw();
      registerRenderModules();
      syncModuleStatesSnapshot();
   }

   void onDisable() {
      syncClickGuiKeybind();
      prevGuiBindDown = false;
      if (guiScreenOpen) {
         guiScreenOpen = false;
         bindingTargetCard = null;
         if ("RiseScreen".equals(client.getScreen())) {
            client.closeScreen();
         }
      }

      if (clickGuiModule != null && clickGuiModule.isEnabled()) {
         clickGuiModule.setEnabled(false);
      }

      unregisterRenderModules();
      savePersistedState();
   }

   void onPreUpdate() {
      pollGuiKeybindInGame();
      if (interfaceModule != null) {
         interfaceModule.guiUpdate();
      }

      if (clickGuiModule != null) {
         clickGuiModule.guiUpdate();
      }

      if (targetInfoModule != null) {
         targetInfoModule.guiUpdate();
      }

      int bgAlpha = interfaceModule != null && interfaceModule.shaders.isToggled() ? (int)Math.round(interfaceModule.backgroundAlpha.getInput()) : 150;
      RisePresentation.RiseTheme.setBackgroundShade(new Color(0, 0, 0, clampInt(bgAlpha, 0, 255)));
      checkModuleToggleNotifications();
      RisePresentation.ToggleToastManager.onTick();
      if (lastAttackedTarget != null) {
         if (client.time() - lastAttackTimeMs > 3000L) {
            lastAttackedTarget = null;
         } else if (lastAttackedTarget.isDead() || lastAttackedTarget.getHealth() <= 0.0F) {
            if (interfaceModule != null
               && interfaceModule.isEnabled()
               && interfaceModule.getModeName().equals("Modern")
               && interfaceModule.modernParticlesOnKill.isToggled()) {
               int[] disp = client.getDisplaySize();
               float cx = disp[0] / 2.0F;
               float cy = disp[1] / 2.0F;

               for (int i = 0; i <= 10; i++) {
                  float vx = (float)((Math.random() - 0.5) * 4.0);
                  float vy = (float)((Math.random() - 0.5) * 4.0);
                  RisePresentation.KillParticleManager.spawn(
                     new RisePresentation.KillParticle(new RisePresentation.Vec2f(cx, cy), new RisePresentation.Vec2f(vx, vy))
                  );
               }
            }

            lastAttackedTarget = null;
         }
      }

      if (interfaceModule != null && interfaceModule.isEnabled()) {
         RisePresentation.InterfaceEngine.onTick(interfaceModule);
      }

      if (bpsCounterModule != null && bpsCounterModule.isEnabled()) {
         bpsCounterModule.onTickUpdate();
      }

      if (targetInfoModule != null && targetInfoModule.isEnabled()) {
         RisePresentation.TargetInfoEngine.onTick(targetInfoModule);
      }
   }

   boolean onAttackEntity(Entity target, Entity attacker) {
      if (target != null && attacker != null && attacker.isUser) {
         lastAttackedTarget = target;
         lastAttackTimeMs = client.time();
         if (target.isLiving) {
            RisePresentation.TargetInfoEngine.onAttack(target);
         }
      }

      return true;
   }

   void onRenderWorld(float partialTicks) {
      if (targetInfoModule != null && targetInfoModule.isEnabled() && targetInfoModule.followPlayer.isToggled()) {
         RisePresentation.TargetInfoEngine.captureProjectedBounds(partialTicks);
      }
   }

   void onRenderTick(float partialTicks) {
      pollGuiKeybindInGame();
      RisePresentation.ShaderPipeline.clearAll();
      boolean shadersOn = interfaceModule != null && interfaceModule.shaders.isToggled();
      if (interfaceModule != null && interfaceModule.isEnabled()) {
         RisePresentation.InterfaceEngine.onRender2D(interfaceModule, partialTicks);
      }

      if (fpsCounterModule != null && fpsCounterModule.isEnabled()) {
         fpsCounterModule.onRender2D();
      }

      if (bpsCounterModule != null && bpsCounterModule.isEnabled()) {
         bpsCounterModule.onRender2D();
      }

      if (targetInfoModule != null && targetInfoModule.isEnabled()) {
         RisePresentation.TargetInfoEngine.onRender2D(targetInfoModule, partialTicks);
      }

      RisePresentation.KillParticleManager.renderAndUpdate();
      RisePresentation.ToggleToastManager.onRender2D();
      RisePresentation.HudDragManager.onRender2D();
      if (!guiScreenOpen && modernGui != null && modernGui.closingRenderActive) {
         modernGui.renderClosingOverlay(lastGuiMouseX, lastGuiMouseY, partialTicks);
      }

      RisePresentation.ShaderPipeline.executeAll(shadersOn, getBlurPasses(), getBlurOffset(), getBloomPasses(), getBloomOffset());
      RisePresentation.DrawUtil.resetGlState();
   }

   void onScreenRender(String screenName, int mouseX, int mouseY, float partialTicks) {
      syncClickGuiKeybind();
      if (!guiScreenOpen) {
         if (isChatScreenName(screenName)) {
            RisePresentation.HudDragManager.handleChatMouse(mouseX, mouseY);
         } else {
            RisePresentation.HudDragManager.releaseDrag();
         }
      } else {
         RisePresentation.HudDragManager.releaseDrag();
         if (!"RiseScreen".equals(screenName)) {
            guiScreenOpen = false;
            bindingTargetCard = null;
            prevMouse0 = false;
            prevMouse1 = false;
            prevMouse2 = false;
            prevMouse3 = false;
            prevMouse4 = false;
            if (clickGuiModule != null && clickGuiModule.isEnabled()) {
               clickGuiModule.setEnabled(false);
            }
         } else {
            lastGuiMouseX = mouseX;
            lastGuiMouseY = mouseY;
            String selectedMode = clickGuiModule != null ? clickGuiModule.getModeName() : "Modern";
            if (!selectedMode.equals(activeGuiMode)) {
               activeGuiMode = selectedMode;
               if ("Modern".equals(activeGuiMode)) {
                  ensureGuisCreated();
                  modernGui.initGui();
               } else {
                  ensureGuisCreated();
                  dropdownGui.initGui();
               }
            }

            boolean m0 = keybinds.isMouseDown(0);
            boolean m1 = keybinds.isMouseDown(1);
            boolean m2 = keybinds.isMouseDown(2);
            boolean m3 = keybinds.isMouseDown(3);
            boolean m4 = keybinds.isMouseDown(4);
            int wheel = keybinds.getScroll();
            ensureGuisCreated();
            int pressedExtraMouse = -1;
            if (m2 && !prevMouse2) {
               pressedExtraMouse = 2;
            } else if (m3 && !prevMouse3) {
               pressedExtraMouse = 3;
            } else if (m4 && !prevMouse4) {
               pressedExtraMouse = 4;
            }

            if (pressedExtraMouse >= 2 && bindingTargetCard != null) {
               bindingTargetCard.mod.setBind(1000 + pressedExtraMouse);
               bindingTargetCard = null;
               keyToggleCooldown.reset();
               syncClickGuiKeybind();
               prevMouse0 = m0;
               prevMouse1 = m1;
               prevMouse2 = m2;
               prevMouse3 = m3;
               prevMouse4 = m4;
            } else if (pressedExtraMouse >= 2 && currentGuiBind == 1000 + pressedExtraMouse && keyToggleCooldown.finished(80L) && !isAnyGuiTextFocused()) {
               prevMouse0 = m0;
               prevMouse1 = m1;
               prevMouse2 = m2;
               prevMouse3 = m3;
               prevMouse4 = m4;
               closeRiseClickGui();
            } else {
               if ("Modern".equals(activeGuiMode)) {
                  if (m0 && !prevMouse0) {
                     modernGui.mouseClicked(mouseX, mouseY, 0);
                  }

                  if (m1 && !prevMouse1) {
                     modernGui.mouseClicked(mouseX, mouseY, 1);
                  }

                  if (m2 && !prevMouse2) {
                     modernGui.mouseClicked(mouseX, mouseY, 2);
                  }

                  if (m3 && !prevMouse3) {
                     modernGui.mouseClicked(mouseX, mouseY, 3);
                  }

                  if (m4 && !prevMouse4) {
                     modernGui.mouseClicked(mouseX, mouseY, 4);
                  }

                  if (!m0 && prevMouse0) {
                     modernGui.mouseReleased(mouseX, mouseY, 0);
                  }

                  if (!m1 && prevMouse1) {
                     modernGui.mouseReleased(mouseX, mouseY, 1);
                  }

                  if (!m2 && prevMouse2) {
                     modernGui.mouseReleased(mouseX, mouseY, 2);
                  }
               } else {
                  if (m0 && !prevMouse0) {
                     dropdownGui.mouseClicked(mouseX, mouseY, 0);
                  }

                  if (m1 && !prevMouse1) {
                     dropdownGui.mouseClicked(mouseX, mouseY, 1);
                  }

                  if (m2 && !prevMouse2) {
                     dropdownGui.mouseClicked(mouseX, mouseY, 2);
                  }

                  if (m3 && !prevMouse3) {
                     dropdownGui.mouseClicked(mouseX, mouseY, 3);
                  }

                  if (m4 && !prevMouse4) {
                     dropdownGui.mouseClicked(mouseX, mouseY, 4);
                  }

                  if (!m0 && prevMouse0) {
                     dropdownGui.mouseReleased(mouseX, mouseY, 0);
                  }

                  if (!m1 && prevMouse1) {
                     dropdownGui.mouseReleased(mouseX, mouseY, 1);
                  }

                  if (!m2 && prevMouse2) {
                     dropdownGui.mouseReleased(mouseX, mouseY, 2);
                  }
               }

               prevMouse0 = m0;
               prevMouse1 = m1;
               prevMouse2 = m2;
               prevMouse3 = m3;
               prevMouse4 = m4;
               syncClickGuiKeybind();
               RisePresentation.ShaderPipeline.clearAll();
               boolean shadersOn = interfaceModule != null && interfaceModule.shaders.isToggled();
               if ("Modern".equals(activeGuiMode)) {
                  modernGui.drawGui(mouseX, mouseY, partialTicks, wheel, shadersOn);
               } else {
                  dropdownGui.drawGui(mouseX, mouseY, partialTicks, wheel, shadersOn);
               }

               RisePresentation.ShaderPipeline.executeAll(shadersOn, getBlurPasses(), getBlurOffset(), getBloomPasses(), getBloomOffset());
               RisePresentation.DrawUtil.resetGlState();
            }
         }
      }
   }

   boolean onKeyPress(char typedChar, int keyCode) {
      if (guiScreenOpen && "RiseScreen".equals(client.getScreen())) {
         boolean pressed = keyCode == 0 ? typedChar >= ' ' : keybinds.isKeyDown(keyCode);
         if (!pressed) {
            return true;
         }

         if (bindingTargetCard == null) {
            ensureGuisCreated();
            syncClickGuiKeybind();
            if (currentGuiBind > 0 && currentGuiBind < 1000 && keyCode == currentGuiBind && keyToggleCooldown.finished(50L) && !isAnyGuiTextFocused()) {
               closeRiseClickGui();
               return false;
            }

            if (keyCode == 1) {
               if ("Modern".equals(activeGuiMode) && modernGui.unfocusAnyText()) {
                  syncClickGuiKeybind();
                  return false;
               } else if ("Dropdown".equals(activeGuiMode) && dropdownGui.unfocusAnyText()) {
                  syncClickGuiKeybind();
                  return false;
               } else {
                  closeRiseClickGui();
                  return false;
               }
            } else {
               if ("Modern".equals(activeGuiMode)) {
                  modernGui.keyTyped(typedChar, keyCode);
               } else {
                  dropdownGui.keyTyped(typedChar, keyCode);
               }

               syncClickGuiKeybind();
               return false;
            }
         } else {
            if (keyCode == 1 || keyCode == 14 || keyCode == 211) {
               bindingTargetCard.mod.setBind(0);
            } else if (keyCode > 0) {
               bindingTargetCard.mod.setBind(keyCode);
            }

            bindingTargetCard = null;
            keyToggleCooldown.reset();
            syncClickGuiKeybind();
            return false;
         }
      } else {
         return true;
      }
   }

   void onKey(String keyName, int keyCode, boolean state, boolean inGui) {
      syncClickGuiKeybind();
      if (state && !inGui && clickGuiModule != null) {
         int bind = currentGuiBind;
         if (bind > 0 && bind < 1000 && keyCode == bind && client.getScreen().isEmpty() && keyToggleCooldown.finished(100L)) {
            keyToggleCooldown.reset();
            if (!clickGuiModule.isEnabled()) {
               openRiseClickGui();
            } else {
               openRiseClickGui();
            }
         }
      }
   }

   boolean onMouse(int button, boolean state, int x, int y) {
      syncClickGuiKeybind();
      if (clickGuiModule != null && !guiScreenOpen && client.getScreen().isEmpty()) {
         int bind = currentGuiBind;
         if (bind < 1000) {
            return true;
         }

         boolean matched = false;
         if (button == -1) {
            if (bind == 1069 && state) {
               matched = true;
            } else if (bind == 1070 && !state) {
               matched = true;
            }
         } else if (state && button >= 0 && bind == 1000 + button) {
            matched = true;
         }

         if (matched && keyToggleCooldown.finished(100L)) {
            keyToggleCooldown.reset();
            if (!clickGuiModule.isEnabled()) {
               openRiseClickGui();
            } else {
               openRiseClickGui();
            }

            return false;
         } else {
            return true;
         }
      } else {
         return true;
      }
   }

   void onGuiUpdate(String guiName, boolean opened) {
      if (!opened && isChatScreenName(guiName)) {
         RisePresentation.HudDragManager.releaseDrag();
      }

      if (!opened && "RiseScreen".equals(guiName) && guiScreenOpen) {
         guiScreenOpen = false;
         bindingTargetCard = null;
         prevMouse0 = false;
         prevMouse1 = false;
         prevMouse2 = false;
         prevMouse3 = false;
         prevMouse4 = false;
         if ("Modern".equals(activeGuiMode) && modernGui != null) {
            modernGui.onGuiClosed();
         } else if (dropdownGui != null) {
            dropdownGui.onGuiClosed();
            if (clickGuiModule != null && clickGuiModule.isEnabled()) {
               clickGuiModule.setEnabled(false);
            }
         }

         savePersistedState();
      }
   }

   static void ensureModulesCreated() {
      if (interfaceModule == null) {
         interfaceModule = new RisePresentation.RiseInterfaceModule();
         String savedEnabled = RisePresentation.config.get("rise_interface_enabled");
         if (savedEnabled == null || "true".equalsIgnoreCase(savedEnabled.trim())) {
            interfaceModule.setEnabled(true);
         }

         interfaceModule.guiUpdate();
      }

      if (clickGuiModule == null) {
         clickGuiModule = new RisePresentation.RiseClickGuiModule();
      }

      if (targetInfoModule == null) {
         targetInfoModule = new RisePresentation.RiseTargetInfoModule();
         targetInfoModule.loadConfig();
         targetInfoModule.guiUpdate();
      }

      if (fpsCounterModule == null) {
         fpsCounterModule = new RisePresentation.RiseFpsCounterModule();
         fpsCounterModule.loadConfig();
      }

      if (bpsCounterModule == null) {
         bpsCounterModule = new RisePresentation.RiseBpsCounterModule();
         bpsCounterModule.loadConfig();
      }
   }

   static void ensureGuisCreated() {
      if (modernGui == null) {
         modernGui = new RisePresentation.ModernGui();
      }

      if (dropdownGui == null) {
         dropdownGui = new RisePresentation.DropdownGui();
      }
   }

   static void registerRenderModules() {
      RisePresentation.InterfaceEngine.rebuildEntries();
      if (modernGui != null) {
         modernGui.rebuildModuleComponents();
      }

      if (dropdownGui != null) {
         dropdownGui.markDirty();
      }
   }

   static void unregisterRenderModules() {
      RisePresentation.ShaderPipeline.clearAll();
      RisePresentation.HudDragManager.releaseDrag();
      RisePresentation.ToggleToastManager.queue.clear();
      RisePresentation.ToggleToastManager.current = null;
      RisePresentation.KillParticleManager.particles.clear();
      RisePresentation.TargetInfoEngine.currentTarget = null;
      RisePresentation.TargetInfoEngine.hasProjectedBounds = false;
      if (modernGui != null) {
         modernGui.closingRenderActive = false;
      }

      lastAttackedTarget = null;
      lastModuleStates.clear();
      moduleStatesInitialized = false;
   }

   static void openRiseClickGui() {
      ensureGuisCreated();
      activeGuiMode = clickGuiModule != null ? clickGuiModule.getModeName() : "Modern";
      prevMouse0 = keybinds.isMouseDown(0);
      prevMouse1 = keybinds.isMouseDown(1);
      prevMouse2 = keybinds.isMouseDown(2);
      prevMouse3 = keybinds.isMouseDown(3);
      prevMouse4 = keybinds.isMouseDown(4);
      prevGuiBindDown = true;
      bindingTargetCard = null;
      keyToggleCooldown.reset();
      guiScreenOpen = true;
      int[] disp = client.getDisplaySize();
      int[] rawMouse = keybinds.getMousePosition();
      if (disp[2] > 0) {
         lastGuiMouseX = rawMouse[0] / disp[2];
         lastGuiMouseY = disp[1] - rawMouse[1] / disp[2] - 1;
      }

      if ("Modern".equals(activeGuiMode)) {
         modernGui.initGui();
      } else {
         dropdownGui.initGui();
      }

      owner.showScreen();
   }

   static void closeRiseClickGui() {
      guiScreenOpen = false;
      bindingTargetCard = null;
      prevGuiBindDown = true;
      keyToggleCooldown.reset();
      savePersistedState();
      if ("Modern".equals(activeGuiMode) && modernGui != null) {
         modernGui.onGuiClosed();
         modernGui.closingRenderActive = true;
      } else if (dropdownGui != null) {
         dropdownGui.onGuiClosed();
         if (clickGuiModule != null && clickGuiModule.isEnabled()) {
            clickGuiModule.setEnabled(false);
         }
      }

      if ("RiseScreen".equals(client.getScreen())) {
         client.closeScreen();
      }
   }

   static boolean isAnyGuiTextFocused() {
      if ("Modern".equals(activeGuiMode) && modernGui != null) {
         return modernGui.hasActiveTextInput();
      } else {
         return "Dropdown".equals(activeGuiMode) && dropdownGui != null ? dropdownGui.hasActiveTextInput() : false;
      }
   }

   static void syncModuleStatesSnapshot() {
      lastModuleStates.clear();

      for (Module m : getAllClientModules()) {
         lastModuleStates.put(m, m.isEnabled());
      }

      moduleStatesInitialized = true;
   }

   static void checkModuleToggleNotifications() {
      List<Module> all = getAllClientModules();
      if (!moduleStatesInitialized) {
         for (Module m : all) {
            lastModuleStates.put(m, m.isEnabled());
         }

         moduleStatesInitialized = true;
      } else {
         boolean notify = interfaceModule != null && interfaceModule.isEnabled() && interfaceModule.toggleNotifications.isToggled();

         for (Module m : all) {
            if (m != clickGuiModule) {
               boolean cur = m.isEnabled();
               Boolean prev = lastModuleStates.get(m);
               if (prev != null && prev != cur && notify) {
                  RisePresentation.ToggleToastManager.push("Toggled", "Toggled " + m.getName() + " " + (cur ? "on" : "off"), 900);
               }

               lastModuleStates.put(m, cur);
            }
         }
      }
   }

   static List<Module> getAllClientModules() {
      List<Module> result = new ArrayList<>();
      if (Raven.getModuleManager() != null) {
         for (Module m : Raven.getModuleManager().getModules()) {
            if (m != null && m.moduleCategory() != category.profiles) {
               result.add(m);
            }
         }
      }

      if (Raven.scriptManager != null && Raven.scriptManager.scripts != null) {
         for (Module sm : Raven.scriptManager.scripts.values()) {
            if (sm != null && !result.contains(sm)) {
               result.add(sm);
            }
         }
      }

      return result;
   }

   static int getBlurPasses() {
      return interfaceModule == null ? 2 : clampInt((int)Math.round(interfaceModule.blurCompression.getInput()), 1, 3);
   }

   static float getBlurOffset() {
      return interfaceModule == null ? 2.0F : Math.max(0.5F, (float)(interfaceModule.blurRadius.getInput() / 6.0));
   }

   static int getBloomPasses() {
      return interfaceModule == null ? 3 : clampInt((int)Math.round(interfaceModule.bloomCompression.getInput()) + 1, 2, 4);
   }

   static float getBloomOffset() {
      return interfaceModule == null ? 2.0F : Math.max(0.5F, (float)(interfaceModule.bloomRadius.getInput() / 7.0));
   }

   static int readSavedBindFromConfig() {
      try {
         String savedBind = RisePresentation.config.get("rise_clickgui_bind");
         if (savedBind != null && !savedBind.trim().isEmpty()) {
            return Math.max(0, Integer.parseInt(savedBind.trim()));
         }
      } catch (Exception exception) {
      }

      return 0;
   }

   static boolean isGuiBindPressedRaw() {
      if (currentGuiBind <= 0) {
         return false;
      }

      try {
         if (modules.getKeyPressed("Rise", "GUI Keybind")) {
            return true;
         }
      } catch (Exception exception) {
      }

      if (currentGuiBind < 1000) {
         return keybinds.isKeyDown(currentGuiBind);
      } else {
         return currentGuiBind >= 1000 && currentGuiBind < 1069 ? keybinds.isMouseDown(currentGuiBind - 1000) : false;
      }
   }

   static void pollGuiKeybindInGame() {
      syncClickGuiKeybind();
      if (clickGuiModule == null) {
         prevGuiBindDown = false;
      } else {
         String screen = client.getScreen();
         if (!guiScreenOpen && (screen == null || screen.isEmpty())) {
            boolean down = isGuiBindPressedRaw();
            if (down && !prevGuiBindDown && keyToggleCooldown.finished(100L)) {
               prevGuiBindDown = true;
               keyToggleCooldown.reset();
               if (!clickGuiModule.isEnabled()) {
                  openRiseClickGui();
               } else {
                  openRiseClickGui();
               }
            } else {
               prevGuiBindDown = down;
            }
         } else {
            prevGuiBindDown = isGuiBindPressedRaw();
         }
      }
   }

   static KeySetting findSelfScriptKeySetting() {
      return owner.guiKey;
   }

   static void applyGuiBindEverywhere(int nextBind, boolean persist) {
      int safe = Math.max(0, nextBind);
      currentGuiBind = safe;
      KeySetting scriptKs = findSelfScriptKeySetting();
      if (scriptKs != null && scriptKs.getKey() != safe) {
         scriptKs.setKey(safe);
      }

      if (clickGuiModule != null) {
         if (clickGuiModule.keybindSetting.getKey() != safe) {
            clickGuiModule.keybindSetting.setKey(safe);
         }

         if (clickGuiModule.getKeycode() != safe) {
            clickGuiModule.setBind(safe);
         }
      }

      if (persist) {
         try {
            RisePresentation.config.set("rise_clickgui_bind", String.valueOf(safe));
         } catch (Exception exception) {
         }
      }
   }

   static void syncClickGuiKeybind() {
      KeySetting scriptKs = findSelfScriptKeySetting();
      if (scriptKs != null && scriptKs.getKey() != currentGuiBind) {
         applyGuiBindEverywhere(scriptKs.getKey(), true);
      } else {
         if (clickGuiModule != null) {
            if (clickGuiModule.keybindSetting.getKey() != currentGuiBind) {
               applyGuiBindEverywhere(clickGuiModule.keybindSetting.getKey(), true);
               return;
            }

            if (clickGuiModule.getKeycode() != currentGuiBind) {
               applyGuiBindEverywhere(clickGuiModule.getKeycode(), true);
            }
         }
      }
   }

   static void loadPersistedState() {
      try {
         String savedTheme = RisePresentation.config.get("rise_theme");
         if (savedTheme != null && !savedTheme.trim().isEmpty()) {
            RisePresentation.RiseTheme found = RisePresentation.RiseTheme.byName(savedTheme.trim());
            if (found != null) {
               activeTheme = found;
            }
         }

         String savedLang = RisePresentation.config.get("rise_lang");
         if (savedLang != null && !savedLang.trim().isEmpty()) {
            RisePresentation.RiseLang lang = RisePresentation.RiseLang.byCode(savedLang.trim());
            if (lang != null) {
               activeLang = lang;
            }
         }
      } catch (Exception exception) {
      }
   }

   static void savePersistedState() {
      try {
         if (activeTheme != null) {
            RisePresentation.config.set("rise_theme", activeTheme.themeName);
         }

         if (activeLang != null) {
            RisePresentation.config.set("rise_lang", activeLang.code);
         }

         if (interfaceModule != null) {
            RisePresentation.config.set("rise_interface_enabled", String.valueOf(interfaceModule.isEnabled()));
         }

         if (targetInfoModule != null) {
            targetInfoModule.saveConfig();
         }

         if (fpsCounterModule != null) {
            fpsCounterModule.saveConfig();
         }

         if (bpsCounterModule != null) {
            bpsCounterModule.saveConfig();
         }

         RisePresentation.config.set("rise_clickgui_bind", String.valueOf(currentGuiBind));
         if (modernGui != null && modernGui.position.x >= 0.0F && modernGui.position.y >= 0.0F) {
            RisePresentation.config.set("rise_gui_x", String.valueOf((int)modernGui.position.x));
            RisePresentation.config.set("rise_gui_y", String.valueOf((int)modernGui.position.y));
         }
      } catch (Exception exception) {
      }
   }

   static boolean isChatScreenName(String scr) {
      if (scr != null && !scr.isEmpty()) {
         String lower = scr.toLowerCase();
         return lower.contains("chat") || "guisleepmp".equals(lower);
      } else {
         return false;
      }
   }

   static boolean isChatScreenOpen() {
      return isChatScreenName(client.getScreen());
   }

   static double getInterfaceRounding() {
      return interfaceModule != null ? interfaceModule.roundingRadius.getInput() : 5.0;
   }

   static double readConfigDouble(String key, double defVal) {
      try {
         String s = RisePresentation.config.get(key);
         if (s != null && !s.trim().isEmpty()) {
            return Double.parseDouble(s.trim());
         }
      } catch (Exception exception) {
      }

      return defVal;
   }

   static boolean readConfigBool(String key, boolean defVal) {
      try {
         String s = RisePresentation.config.get(key);
         if (s != null && !s.trim().isEmpty()) {
            return "true".equalsIgnoreCase(s.trim());
         }
      } catch (Exception exception) {
      }

      return defVal;
   }

   static String applyFontPrefix(String text) {
      return text == null ? "" : text;
   }

   static int clampInt(int val, int min, int max) {
      return Math.max(min, Math.min(max, val));
   }

   static float clampFloat(float val, float min, float max) {
      return Math.max(min, Math.min(max, val));
   }

   static double clampDouble(double val, double min, double max) {
      return Math.max(min, Math.min(max, val));
   }

   static double lerpDouble(double start, double end, double factor) {
      return start + factor * (end - start);
   }

   static double snapStep(double val, double step) {
      if (step <= 0.0) {
         return val;
      }

      double snapped = Math.round(val / step) * step;
      return Math.round(snapped * 1000.0) / 1000.0;
   }

   static final class Animation {
      RisePresentation.Easing easing;
      long duration;
      long startTime;
      double startValue;
      double destinationValue;
      double value;
      boolean finished;

      Animation(RisePresentation.Easing easing, long duration) {
         this.easing = easing;
         this.duration = Math.max(1L, duration);
         this.startTime = client.time();
      }

      void run(double destination) {
         long now = client.time();
         if (this.destinationValue != destination) {
            this.destinationValue = destination;
            this.reset();
         } else {
            this.finished = now - this.duration > this.startTime;
            if (this.finished) {
               this.value = destination;
               return;
            }
         }

         double progress = (double)(now - this.startTime) / Math.max(1L, this.duration);
         double result = this.easing.apply(progress);
         if (this.value > destination) {
            this.value = this.startValue - (this.startValue - destination) * result;
         } else {
            this.value = this.startValue + (destination - this.startValue) * result;
         }
      }

      void reset() {
         this.startTime = client.time();
         this.startValue = this.value;
         this.finished = false;
      }

      void setValue(double v) {
         this.value = v;
         this.startValue = v;
         this.destinationValue = v;
      }

      void setDuration(long d) {
         this.duration = Math.max(1L, d);
      }

      void setEasing(RisePresentation.Easing e) {
         this.easing = e;
      }
   }

   static final class ArrayEntry {
      final Module mod;
      RisePresentation.Vec2d pos = new RisePresentation.Vec2d(5000.0, 0.0);
      RisePresentation.Vec2d target = new RisePresentation.Vec2d(5000.0, 0.0);
      float anim = 0.0F;
      String rawName = "";
      String tag = "";
      String displayName = "";
      String displayTag = "";
      float nameWidth = 0.0F;
      float tagWidth = 0.0F;
      boolean showTag = false;
      Color color = Color.WHITE;

      ArrayEntry(Module mod) {
         this.mod = mod;
         this.rawName = mod.getName();
      }

      boolean shouldShow(RisePresentation.RiseInterfaceModule hud) {
         if (this.mod != RisePresentation.clickGuiModule && (!"Gui".equals(this.mod.getName()) || this.mod.moduleCategory() != category.client)) {
            if (this.mod.canBeEnabled() && !this.mod.isHidden()) {
               String filter = hud.getOption(hud.modulesToShow, RisePresentation.RiseInterfaceModule.MODULES_TO_SHOW);
               if ("Exclude render".equals(filter)) {
                  return this.mod.moduleCategory() != category.render;
               } else {
                  return "Only bound".equals(filter) ? this.mod.getKeycode() != 0 : true;
               }
            } else {
               return false;
            }
         } else {
            return false;
         }
      }
   }

   static final class BoolComp extends RisePresentation.ValueComp {
      private final ButtonSetting buttonSetting;
      private final RisePresentation.StopWatch animWatch = new RisePresentation.StopWatch();
      private double dotSize = 0.0;

      BoolComp(Module mod, ButtonSetting bs, GroupSetting group, boolean conditional) {
         super(mod, bs, group, conditional);
         this.buttonSetting = bs;
         this.dotSize = !bs.isMethodButton && bs.isToggled() ? 5.0 : 0.0;
      }

      @Override
      void render(RisePresentation.Vec2d pos, int mouseX, int mouseY, float partialTicks) {
         this.position = pos;
         String label = this.buttonSetting.getName();
         RisePresentation.RiseFont.F16.draw(label, pos.x, pos.y, RisePresentation.Palette.rgbWithAlpha(RisePresentation.Palette.TEXT_SUB, this.alpha));
         if (this.buttonSetting.isMethodButton) {
            double bx = pos.x + RisePresentation.RiseFont.F16.width(label) + 6.0;
            RisePresentation.DrawUtil.roundedRect(
               bx, pos.y - 1.0, 26.0, 9.0, 3.0, RisePresentation.Palette.withAlpha(RisePresentation.Palette.BACK_MAIN, this.alpha)
            );
            RisePresentation.RiseFont.F12
               .drawCentered("Run", bx + 13.0, pos.y + 0.5, RisePresentation.Palette.rgbWithAlpha(RisePresentation.activeTheme.firstColor(), this.alpha));
            this.animWatch.reset();
         } else {
            double d2 = pos.x + RisePresentation.RiseFont.F16.width(label) + 3.0;
            double step = this.animWatch.elapsed() / 20.0;
            this.dotSize = this.buttonSetting.isToggled() ? Math.min(5.0, this.dotSize + step) : Math.max(0.0, this.dotSize - step);
            RisePresentation.DrawUtil.roundedRect(
               d2 + 2.5, pos.y, 5.0, 5.0, 2.5, RisePresentation.Palette.withAlpha(RisePresentation.Palette.BACK_MAIN, this.alpha)
            );
            if (this.dotSize > 0.01) {
               RisePresentation.DrawUtil.roundedRect(
                  d2 - this.dotSize / 2.0 + 5.0,
                  pos.y - this.dotSize / 2.0 + 2.5,
                  this.dotSize,
                  this.dotSize,
                  this.dotSize / 2.0,
                  RisePresentation.Palette.withAlpha(RisePresentation.activeTheme.firstColor(), this.alpha)
               );
            }

            this.animWatch.reset();
         }
      }

      @Override
      boolean mouseClicked(int mouseX, int mouseY, int button) {
         if (this.position != null && button == 0) {
            if (RisePresentation.DrawUtil.hovered(this.position.x, this.position.y - 3.5, 265.0, this.height, mouseX, mouseY)) {
               if (this.buttonSetting.isMethodButton) {
                  this.buttonSetting.runMethod();
               } else {
                  this.buttonSetting.toggle();
               }

               this.ownerModule.guiUpdate();
               return true;
            } else {
               return false;
            }
         } else {
            return false;
         }
      }

      @Override
      void renderBloom() {
         if (this.position != null && !this.buttonSetting.isMethodButton && !(this.dotSize <= 0.05)) {
            String label = this.buttonSetting.getName();
            double d2 = this.position.x + RisePresentation.RiseFont.F16.width(label) + 2.0;
            RisePresentation.DrawUtil.roundedRect(
               d2 - this.dotSize / 2.0 + 4.0,
               this.position.y - this.dotSize / 2.0 + 2.5,
               this.dotSize,
               this.dotSize,
               this.dotSize / 2.0,
               RisePresentation.Palette.withAlpha(RisePresentation.activeTheme.firstColor(), this.alpha)
            );
         }
      }
   }

   static final class CategoryPage extends RisePresentation.GuiPage {
      final RisePresentation.SidebarCategory category;
      final RisePresentation.ScrollHandler scroll = new RisePresentation.ScrollHandler();
      final List<RisePresentation.ModCard> cards = new ArrayList<>();

      CategoryPage(RisePresentation.SidebarCategory category) {
         this.category = category;
      }

      @Override
      void onOpen() {
         this.cards.clear();
         if (RisePresentation.modernGui != null) {
            for (int i = 0; i < RisePresentation.modernGui.allCards.size(); i++) {
               RisePresentation.ModCard c = RisePresentation.modernGui.allCards.get(i);
               if (this.category.matchesModule(c.mod)) {
                  this.cards.add(c);
               }
            }
         }
      }

      @Override
      void render(int mouseX, int mouseY, float partialTicks, int wheel) {
         if (RisePresentation.modernGui != null) {
            this.scroll.update(wheel, true);
            double y = RisePresentation.modernGui.position.y + 7.0 + this.scroll.scroll;
            double contentH = 0.0;
            double cardX = RisePresentation.modernGui.position.x + 100.0 + 8.0;

            for (int i = 0; i < this.cards.size(); i++) {
               RisePresentation.ModCard card = this.cards.get(i);
               card.render(new RisePresentation.Vec2d(cardX, y), mouseX, mouseY, partialTicks, false);
               y += card.size.y + 7.0;
               contentH += card.size.y + 7.0;
            }

            double pad = 7.0;
            double sbX = RisePresentation.modernGui.position.x + RisePresentation.modernGui.size.x - 4.0;
            double sbY = RisePresentation.modernGui.position.y + pad;
            this.scroll.renderScrollBar(sbX, sbY, RisePresentation.modernGui.size.y - pad * 2.0);
            this.scroll.setMaxScrollRange(-contentH + RisePresentation.modernGui.size.y - 7.0);
         }
      }

      @Override
      void keyTyped(char typedChar, int keyCode) {
         for (int i = 0; i < this.cards.size(); i++) {
            this.cards.get(i).keyTyped(typedChar, keyCode);
         }
      }

      @Override
      void mouseClicked(int mouseX, int mouseY, int button) {
         for (int i = 0; i < this.cards.size(); i++) {
            this.cards.get(i).mouseClicked(mouseX, mouseY, button);
         }
      }

      @Override
      void mouseReleased() {
         for (int i = 0; i < this.cards.size(); i++) {
            this.cards.get(i).mouseReleased();
         }
      }

      @Override
      void renderBloom() {
         for (int i = 0; i < this.cards.size(); i++) {
            this.cards.get(i).renderBloom();
         }
      }

      @Override
      boolean hasFocusedText() {
         for (int i = 0; i < this.cards.size(); i++) {
            if (this.cards.get(i).hasFocusedText()) {
               return true;
            }
         }

         return false;
      }

      @Override
      boolean unfocusText() {
         boolean u = false;

         for (int i = 0; i < this.cards.size(); i++) {
            if (this.cards.get(i).unfocusText()) {
               u = true;
            }
         }

         return u;
      }
   }

   static final class ColorComp extends RisePresentation.ValueComp {
      private final ColorSetting colorSetting;
      private boolean expanded = false;
      private boolean draggingSV = false;
      private boolean draggingHue = false;
      private float hueCursorX = 0.0F;
      private final RisePresentation.Vec2f svCursor = new RisePresentation.Vec2f(104.0F, 0.0F);
      private Color pureHueColor = Color.RED;
      private boolean initializedHsb = false;

      ColorComp(Module mod, ColorSetting cs, GroupSetting group, boolean conditional) {
         super(mod, cs, group, conditional);
         this.colorSetting = cs;
      }

      private void ensureHsbSynced(double pickerW, double svHeight, double hueBarWidth) {
         if (!this.initializedHsb) {
            float[] hsb = Color.RGBtoHSB(this.colorSetting.getRed(), this.colorSetting.getGreen(), this.colorSetting.getBlue(), null);
            this.hueCursorX = (float)(hsb[0] * hueBarWidth);
            this.pureHueColor = Color.getHSBColor(hsb[0], 1.0F, 1.0F);
            this.svCursor.x = (float)(hsb[1] * pickerW);
            this.svCursor.y = (float)((1.0F - hsb[2]) * svHeight);
            this.initializedHsb = true;
         }
      }

      @Override
      void render(RisePresentation.Vec2d pos, int mouseX, int mouseY, float partialTicks) {
         this.position = pos;
         double pickerW = 105.0;
         double pickerH = 120.0;
         double svHeight = pickerH * 0.55;
         double margin = 8.5;
         double hueBarWidth = pickerW - margin * 2.0;
         this.ensureHsbSynced(pickerW, svHeight, hueBarWidth);
         String name = this.colorSetting.getName();
         float labelOffset = RisePresentation.RiseFont.F16.width(name) + 4.0F;
         RisePresentation.RiseFont.F16.draw(name, pos.x, pos.y, RisePresentation.Palette.rgbWithAlpha(RisePresentation.Palette.TEXT_SUB, this.alpha));
         Color currentCol = new Color(this.colorSetting.getRed(), this.colorSetting.getGreen(), this.colorSetting.getBlue(), 255);
         RisePresentation.DrawUtil.roundedRect(pos.x + labelOffset, pos.y, 15.0, 7.0, 2.5, RisePresentation.Palette.withAlpha(currentCol, this.alpha));
         this.height = this.expanded ? 110.0 : 15.0;
         if (this.expanded) {
            int guiRound = 12;
            double px = pos.x + 18.5 + labelOffset;
            double py = pos.y + 0.5;
            RisePresentation.DrawUtil.dropShadow(10, px, py, pickerW, pickerH - 15.0, 40.0, guiRound * 2.0);
            RisePresentation.DrawUtil.roundedRect(px - 0.5, pos.y, pickerW, pickerH - 15.0, guiRound - 3.0, RisePresentation.Palette.BACK_SIDEBAR);
            RisePresentation.DrawUtil.roundedRect(px, py, pickerW - 1.0, pickerH - 16.0, guiRound - 3.0, RisePresentation.Palette.BACK_MAIN);
            RisePresentation.DrawUtil.roundedGradientH(px, py, pickerW - 1.0, svHeight, 7.0, Color.WHITE, this.pureHueColor);
            RisePresentation.DrawUtil.roundedGradientV(px - 0.5, py, pickerW, svHeight + 0.5, 0.5, new Color(0, 0, 0, 0), Color.BLACK);
            double hueX = px + margin;
            double hueY = py + margin + svHeight - 5.0;
            RisePresentation.DrawUtil.rainbowRectangle(hueX, hueY + 2.5, hueBarWidth, guiRound - 5.0);
            double previewY = py + svHeight + margin + margin + guiRound - 11.0;
            RisePresentation.DrawUtil.dropShadow(16, px + margin, previewY, 15.0, 15.5, 40.0, guiRound / 2.0);
            if (this.draggingSV) {
               this.svCursor.x = RisePresentation.clampFloat((float)(mouseX - px), 0.0F, (float)pickerW);
               this.svCursor.y = RisePresentation.clampFloat((float)(mouseY - py), 0.0F, (float)svHeight);
               float sat = RisePresentation.clampFloat((float)(this.svCursor.x / pickerW), 0.0F, 1.0F);
               float bri = RisePresentation.clampFloat(1.0F - (float)(this.svCursor.y / svHeight), 0.0F, 1.0F);
               float hueDeg = RisePresentation.clampFloat((float)(this.hueCursorX / hueBarWidth * 360.0), 0.0F, 360.0F);
               this.colorSetting.setFromHSB(hueDeg, sat, bri);
               currentCol = new Color(this.colorSetting.getRed(), this.colorSetting.getGreen(), this.colorSetting.getBlue(), 255);
            } else if (this.draggingHue) {
               this.hueCursorX = RisePresentation.clampFloat((float)(mouseX - hueX), 0.0F, (float)hueBarWidth);
               float hueNorm = RisePresentation.clampFloat((float)(this.hueCursorX / hueBarWidth), 0.0F, 1.0F);
               this.pureHueColor = Color.getHSBColor(hueNorm, 1.0F, 1.0F);
               float sat = RisePresentation.clampFloat((float)(this.svCursor.x / pickerW), 0.0F, 1.0F);
               float bri = RisePresentation.clampFloat(1.0F - (float)(this.svCursor.y / svHeight), 0.0F, 1.0F);
               this.colorSetting.setFromHSB(hueNorm * 360.0F, sat, bri);
               currentCol = new Color(this.colorSetting.getRed(), this.colorSetting.getGreen(), this.colorSetting.getBlue(), 255);
            }

            RisePresentation.DrawUtil.roundedRect(px + margin, previewY, 15.0, 15.5, 3.5, currentCol);
            double hkSize = guiRound - 1.0;
            double hkX = hueX + this.hueCursorX - guiRound / 2.0 + 0.5;
            double hkY = hueY + 0.5;
            RisePresentation.DrawUtil.roundedRect(hkX, hkY, hkSize, hkSize, guiRound / 3.0 + 1.0, this.pureHueColor);
            RisePresentation.DrawUtil.roundedOutline(hkX, hkY, hkSize, hkSize, guiRound / 5.0 + 1.0, 1.0, Color.BLACK);
            RisePresentation.DrawUtil.roundedRect(px - 1.0 + this.svCursor.x - 2.5, py - 1.0 + this.svCursor.y - 2.5, 7.0, 7.0, 3.5, Color.WHITE);
            RisePresentation.DrawUtil.roundedRect(px - 0.5 + this.svCursor.x - 2.5, py - 0.5 + this.svCursor.y - 2.5, 6.0, 6.0, 3.0, Color.BLACK);
            RisePresentation.DrawUtil.roundedRect(px + this.svCursor.x - 2.5, py + this.svCursor.y - 2.5, 5.0, 5.0, 2.5, currentCol);
            double textBaseX = px + margin * 2.0 + 15.0;
            RisePresentation.RiseFont.F17
               .drawCentered(String.valueOf(currentCol.getRed()), textBaseX + margin, previewY, RisePresentation.Palette.TEXT_SUB.getRGB());
            RisePresentation.RiseFont.F17
               .drawCentered(String.valueOf(currentCol.getGreen()), textBaseX + 30.0, previewY, RisePresentation.Palette.TEXT_SUB.getRGB());
            RisePresentation.RiseFont.F17
               .drawCentered(String.valueOf(currentCol.getBlue()), textBaseX + margin * 6.0, previewY, RisePresentation.Palette.TEXT_SUB.getRGB());
            String hex = toHexColor(currentCol.getRed(), currentCol.getGreen(), currentCol.getBlue());
            RisePresentation.RiseFont.F13.draw(hex, textBaseX, previewY + 13.0, new Color(55, 59, 61).getRGB());
         }
      }

      private static String toHexColor(int r, int g, int b) {
         return "#" + byteHex(r) + byteHex(g) + byteHex(b);
      }

      private static String byteHex(int v) {
         String h = Integer.toHexString(RisePresentation.clampInt(v, 0, 255)).toUpperCase();
         return h.length() == 1 ? "0" + h : h;
      }

      @Override
      boolean mouseClicked(int mouseX, int mouseY, int button) {
         if (this.position != null && button == 0) {
            float labelOffset = RisePresentation.RiseFont.F16.width(this.colorSetting.getName()) + 4.0F;
            double px = this.position.x + 18.5 + labelOffset;
            double pickerW = 105.0;
            double pickerH = 120.0;
            double svHeight = pickerH * 0.55;
            if (this.expanded) {
               if (RisePresentation.DrawUtil.hovered(px, this.position.y, pickerW, svHeight, mouseX, mouseY)) {
                  this.draggingSV = true;
                  return true;
               }

               if (RisePresentation.DrawUtil.hovered(px, this.position.y + svHeight, pickerW, 20.0, mouseX, mouseY)) {
                  this.draggingHue = true;
                  return true;
               }

               if (RisePresentation.DrawUtil.hovered(px, this.position.y, pickerW, pickerH - 15.0, mouseX, mouseY)) {
                  return true;
               }
            }

            if (RisePresentation.DrawUtil.hovered(this.position.x, this.position.y - 3.5, 220.0, 15.0, mouseX, mouseY)) {
               this.expanded = !this.expanded;
               return true;
            } else {
               return false;
            }
         } else {
            return false;
         }
      }

      @Override
      void mouseReleased() {
         this.draggingSV = false;
         this.draggingHue = false;
      }
   }

   static final class ColorFilterSelector {
      final RisePresentation.KeyColor keyColor;
      double lastX;
      double lastY;
      double lastW;
      final RisePresentation.Animation activeDimAnim = new RisePresentation.Animation(RisePresentation.Easing.EASE_OUT_QUINT, 500L);
      final RisePresentation.Animation bloomAnim = new RisePresentation.Animation(RisePresentation.Easing.EASE_OUT_QUINT, 500L);

      ColorFilterSelector(RisePresentation.KeyColor keyColor) {
         this.keyColor = keyColor;
         this.activeDimAnim.setValue(1.0);
         this.bloomAnim.setValue(0.0);
      }

      void render(double x, double y, double width) {
         RisePresentation.DrawUtil.roundedRect(x, y, width, 17.0, 5.0, new Color(18, 21, 30));
         RisePresentation.DrawUtil.roundedRect(x + 0.5, y + 0.5, width - 1.0, 16.0, 4.0, this.keyColor.color);
         int dimAlpha = RisePresentation.clampInt((int)((1.0 - this.activeDimAnim.value) * 128.0), 0, 255);
         if (dimAlpha > 0) {
            RisePresentation.DrawUtil.roundedRect(x, y, width, 17.0, 5.0, new Color(25, 25, 25, dimAlpha));
         }

         this.lastX = x;
         this.lastY = y;
         this.lastW = width;
      }

      void renderBloom() {
         int bAlpha = RisePresentation.clampInt((int)(this.bloomAnim.value * 255.0), 0, 255);
         if (bAlpha > 4) {
            RisePresentation.DrawUtil.roundedRect(this.lastX, this.lastY, this.lastW, 17.0, 5.0, new Color(18, 21, 30, bAlpha));
            RisePresentation.DrawUtil.roundedRect(
               this.lastX + 0.5, this.lastY + 0.5, this.lastW - 1.0, 16.0, 4.0, RisePresentation.Palette.withAlpha(this.keyColor.color, bAlpha)
            );
         }
      }
   }

   static final class ConfigTile {
      final String profileName;
      final String actionText;
      final RisePresentation.Vec2f size = new RisePresentation.Vec2f(86.45F, 86.45F);
      final RisePresentation.Animation hoverAnim = new RisePresentation.Animation(RisePresentation.Easing.LINEAR, 200L);
      RisePresentation.Vec2f lastPos;

      ConfigTile(String profileName, String actionText) {
         this.profileName = profileName;
         this.actionText = actionText;
      }

      void render(float x, float y, int mouseX, int mouseY) {
         this.lastPos = new RisePresentation.Vec2f(x, y);
         if (RisePresentation.modernGui != null) {
            if (!(x + this.size.x < RisePresentation.modernGui.position.x + 100.0)
               && !(x > RisePresentation.modernGui.position.x + RisePresentation.modernGui.size.x)) {
               boolean hov = RisePresentation.DrawUtil.hovered(x, y, this.size.x, this.size.y, mouseX, mouseY);
               this.hoverAnim.run(hov ? 75.0 : 0.0);
               RisePresentation.DrawUtil.roundedRect(x, y, this.size.x, this.size.y, 8.0, RisePresentation.Palette.CARD_BG);
               int extraAlpha = RisePresentation.clampInt((int)this.hoverAnim.value, 0, 255);
               if (extraAlpha > 0) {
                  RisePresentation.DrawUtil.roundedRect(x, y, this.size.x, this.size.y, 8.0, new Color(0, 0, 0, extraAlpha));
               }

               boolean activeProf = Raven.currentProfile != null && this.profileName.equalsIgnoreCase(Raven.currentProfile.getName());
               String trimmedTitle = trimTextToWidth(RisePresentation.RiseFont.F20, capitalizeFirst(this.profileName), this.size.x - 16.0F);
               float titleY = y + this.size.y / 2.0F - RisePresentation.RiseFont.F20.height() / 2.0F - 1.5F;
               int titleCol = activeProf ? RisePresentation.activeTheme.firstColor().getRGB() : RisePresentation.Palette.TEXT_SUB.getRGB();
               RisePresentation.RiseFont.F20.drawCentered(trimmedTitle, x + this.size.x / 2.0F, titleY, titleCol);
               RisePresentation.RiseFont.F15
                  .drawCentered(
                     activeProf ? "Active Profile" : this.actionText,
                     x + this.size.x / 2.0F,
                     titleY + RisePresentation.RiseFont.F20.height() + 5.0F,
                     RisePresentation.Palette.TEXT_MUTED.getRGB()
                  );
            }
         }
      }

      boolean mouseClicked(int mouseX, int mouseY, int button) {
         if (button == 0 && this.lastPos != null) {
            if (RisePresentation.DrawUtil.hovered(this.lastPos.x, this.lastPos.y, this.size.x, this.size.y, mouseX, mouseY)) {
               if (Raven.profileManager != null) {
                  Raven.profileManager.loadProfile(this.profileName);
                  RisePresentation.ToggleToastManager.push("Profile", "Loaded profile " + this.profileName, 1200);
               }

               return true;
            } else {
               return false;
            }
         } else {
            return false;
         }
      }

      private static String capitalizeFirst(String s) {
         return s != null && !s.isEmpty() ? Character.toUpperCase(s.charAt(0)) + s.substring(1) : "";
      }

      private static String trimTextToWidth(RisePresentation.RiseFont f, String text, float maxW) {
         if (f.width(text) <= maxW) {
            return text;
         }

         String cur = text;

         while (!cur.isEmpty() && f.width(cur + "..") > maxW) {
            cur = cur.substring(0, cur.length() - 1);
         }

         return cur + "..";
      }
   }

   static final class ConfigsPage extends RisePresentation.GuiPage {
      private static final int GAP = 10;
      private final RisePresentation.ScrollHandler pageScroll = new RisePresentation.ScrollHandler();
      private final List<RisePresentation.ConfigTile> configTiles = new ArrayList<>();

      @Override
      void onOpen() {
         this.configTiles.clear();
         if (Raven.profileManager != null && Raven.profileManager.profiles != null) {
            for (Profile p : Raven.profileManager.profiles) {
               if (p != null && p.getName() != null) {
                  this.configTiles.add(new RisePresentation.ConfigTile(p.getName(), "Click to load"));
               }
            }
         }
      }

      @Override
      void render(int mouseX, int mouseY, float partialTicks, int wheel) {
         if (RisePresentation.modernGui != null) {
            double contentLeft = RisePresentation.modernGui.position.x + 100.0;
            double contentWidth = RisePresentation.modernGui.size.x - 100.0;
            this.pageScroll.update(wheel, true);
            float curX = (float)(contentLeft + 10.0);
            float curY = (float)(RisePresentation.modernGui.position.y + this.pageScroll.scroll + 10.0);
            float bannerW = (float)(contentWidth - 20.0);
            float bannerH = 90.0F;
            RisePresentation.DrawUtil.roundedRect(curX, curY, bannerW, bannerH, 10.0, new Color(0, 0, 0, 100));
            RisePresentation.DrawUtil.roundedGradientH(
               curX,
               curY,
               bannerW,
               bannerH,
               10.0,
               RisePresentation.Palette.withAlpha(RisePresentation.activeTheme.firstColor(), 38),
               RisePresentation.Palette.withAlpha(RisePresentation.activeTheme.secondColor(), 38)
            );
            RisePresentation.RiseFont.F24.draw(RisePresentation.Loc.tr("category.config"), curX + 12.0, curY + 18.0, Color.WHITE.getRGB());
            RisePresentation.RiseFont.F15
               .draw("Load and manage your Raven bS profiles seamlessly.", curX + 12.0, curY + 40.0, RisePresentation.Palette.TEXT_SUB.getRGB());
            curY += bannerH + 20.0F;
            RisePresentation.RiseFont.F18.draw("Your Configs", curX, curY, Color.WHITE.getRGB());
            RisePresentation.RiseFont.F18
               .draw(
                  String.valueOf(this.configTiles.size()),
                  curX + RisePresentation.RiseFont.F18.width("Your Configs") + 5.0F,
                  curY,
                  RisePresentation.activeTheme.firstColor().getRGB()
               );
            curY += 10.0F + RisePresentation.RiseFont.F18.height();
            if (this.configTiles.isEmpty()) {
               RisePresentation.RiseFont.F15.draw("No configs found.", curX, curY, RisePresentation.Palette.TEXT_MUTED.getRGB());
               curY += RisePresentation.RiseFont.F15.height() + 10.0F;
            } else {
               float tileSize = 86.45F;
               float step = tileSize + 10.0F;
               int cols = Math.max(1, (int)Math.floor((bannerW + 10.0F) / step));

               for (int i = 0; i < this.configTiles.size(); i++) {
                  int col = i % cols;
                  int row = i / cols;
                  this.configTiles.get(i).render(curX + col * step, curY + row * step, mouseX, mouseY);
               }

               int rows = (this.configTiles.size() + cols - 1) / cols;
               curY += rows * step;
            }

            double totalHeight = curY - this.pageScroll.scroll - RisePresentation.modernGui.position.y;
            double pad = 7.0;
            double sbX = RisePresentation.modernGui.position.x + RisePresentation.modernGui.size.x - 4.0;
            double sbY = RisePresentation.modernGui.position.y + pad;
            this.pageScroll.renderScrollBar(sbX, sbY, RisePresentation.modernGui.size.y - pad * 2.0);
            this.pageScroll.setMaxScrollRange(-totalHeight + RisePresentation.modernGui.size.y - 7.0);
         }
      }

      @Override
      void mouseClicked(int mouseX, int mouseY, int button) {
         for (int i = 0; i < this.configTiles.size(); i++) {
            if (this.configTiles.get(i).mouseClicked(mouseX, mouseY, button)) {
               return;
            }
         }
      }
   }

   static final class DrawUtil {
      private static final int[] POTION_ICON_INDEX = new int[]{-1, 0, 1, 2, 3, 4, -1, -1, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21, 22, -1};
      private static final Map<String, Image> skinImageByUuid = new HashMap<>();
      private static final Map<String, Long> skinRetryTimeByUuid = new HashMap<>();

      static boolean hovered(double x, double y, double width, double height, double mouseX, double mouseY) {
         return mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + height;
      }

      static Color mixColors(Color c1, Color c2, double factor) {
         double f = RisePresentation.clampDouble(factor, 0.0, 1.0);
         double inv = 1.0 - f;
         int r = RisePresentation.clampInt((int)(c1.getRed() * f + c2.getRed() * inv), 0, 255);
         int g = RisePresentation.clampInt((int)(c1.getGreen() * f + c2.getGreen() * inv), 0, 255);
         int b = RisePresentation.clampInt((int)(c1.getBlue() * f + c2.getBlue() * inv), 0, 255);
         return new Color(r, g, b);
      }

      static Color mixColorsWithAlpha(Color c1, Color c2, double factor) {
         double f = RisePresentation.clampDouble(factor, 0.0, 1.0);
         double inv = 1.0 - f;
         int r = RisePresentation.clampInt((int)(c1.getRed() * f + c2.getRed() * inv), 0, 255);
         int g = RisePresentation.clampInt((int)(c1.getGreen() * f + c2.getGreen() * inv), 0, 255);
         int b = RisePresentation.clampInt((int)(c1.getBlue() * f + c2.getBlue() * inv), 0, 255);
         int a = RisePresentation.clampInt((int)(c1.getAlpha() * f + c2.getAlpha() * inv), 0, 255);
         return new Color(r, g, b, a);
      }

      static Color rainbowColor(int offset) {
         double hue = Math.ceil((client.time() + offset) / 10.0);
         hue %= 360.0;
         return Color.getHSBColor((float)(hue / 360.0), 0.6F, 1.0F);
      }

      static void rect(double x, double y, double width, double height, Color color) {
         if (color != null && !(width <= 0.0) && !(height <= 0.0) && color.getAlpha() > 0) {
            RenderUtils.drawRect(x, y, x + width, y + height, color.getRGB());
         }
      }

      static void roundedRect(double x, double y, double width, double height, double radius, Color color) {
         roundedRectEdges(x, y, width, height, radius, color, true, true, true, true);
      }

      static void roundedRectEdges(
         double x,
         double y,
         double width,
         double height,
         double radius,
         Color color,
         boolean leftTop,
         boolean rightTop,
         boolean rightBottom,
         boolean leftBottom
      ) {
         if (color != null && !(width <= 0.0) && !(height <= 0.0) && color.getAlpha() > 0) {
            float r = (float)Math.max(0.0, Math.min(radius, Math.min(width, height) / 2.0));
            RoundedUtils.drawRoundedRectRise((float)x, (float)y, (float)width, (float)height, r, color.getRGB(), leftTop, rightTop, rightBottom, leftBottom);
            gl.resetColor();
         }
      }

      static void roundedOutline(double x, double y, double width, double height, double radius, double thickness, Color outlineColor) {
         if (outlineColor != null && !(width <= 0.0) && !(height <= 0.0) && outlineColor.getAlpha() > 0) {
            RoundedUtils.drawRoundOutline((float)x, (float)y, (float)width, (float)height, (float)radius, (float)thickness, new Color(0, 0, 0, 0), outlineColor);
            gl.resetColor();
         }
      }

      static void roundedGradientH(double x, double y, double width, double height, double radius, Color left, Color right) {
         if (left != null && right != null && !(width <= 0.0) && !(height <= 0.0)) {
            if (left.getAlpha() > 0 || right.getAlpha() > 0) {
               RoundedUtils.drawGradientHorizontal((float)x, (float)y, (float)width, (float)height, (float)radius, left, right);
               gl.resetColor();
            }
         }
      }

      static void roundedGradientV(double x, double y, double width, double height, double radius, Color top, Color bottom) {
         if (top != null && bottom != null && !(width <= 0.0) && !(height <= 0.0)) {
            if (top.getAlpha() > 0 || bottom.getAlpha() > 0) {
               RoundedUtils.drawGradientVertical((float)x, (float)y, (float)width, (float)height, (float)radius, top, bottom);
               gl.resetColor();
            }
         }
      }

      static void gradientRectH(double x, double y, double width, double height, Color left, Color right) {
         if (left != null && right != null && !(width <= 0.0) && !(height <= 0.0)) {
            if (left.getAlpha() > 0 || right.getAlpha() > 0) {
               RenderUtils.drawHorizontalGradientRect((float)x, (float)y, (float)(x + width), (float)(y + height), left.getRGB(), right.getRGB());
               gl.resetColor();
            }
         }
      }

      static void gradientRectV(double x, double y, double width, double height, Color top, Color bottom) {
         if (top != null && bottom != null && !(width <= 0.0) && !(height <= 0.0)) {
            if (top.getAlpha() > 0 || bottom.getAlpha() > 0) {
               RenderUtils.drawVerticalGradientRect((float)x, (float)y, (float)(x + width), (float)(y + height), top.getRGB(), bottom.getRGB());
               gl.resetColor();
            }
         }
      }

      static void circle(double centerX, double centerY, double radius, Color color) {
         if (color != null && !(radius <= 0.0) && color.getAlpha() > 0) {
            roundedRect(centerX - radius, centerY - radius, radius * 2.0, radius * 2.0, radius, color);
         }
      }

      static void dropShadow(int loops, double x, double y, double width, double height, double opacity, double radius) {
         RenderUtils.setAlphaLimit(0.0F);

         for (float f = 0.0F; f <= loops / 2.0F; f += 0.5F) {
            int a = RisePresentation.clampInt((int)Math.max(1.0, (opacity - f * 1.2) / 5.5), 0, 255);
            roundedRect(x - f / 2.0, y - f / 2.0, width + f, height + f, radius, new Color(0, 0, 0, a));
         }
      }

      static void rainbowRectangle(double x, double y, double width, double height) {
         if (!(width <= 0.0) && !(height <= 0.0)) {
            gl.push();
            gl.blend(true);
            gl.texture2d(false);
            gl.begin(7);

            for (double px = x; px < x + width; px += 0.5) {
               double next = Math.min(x + width, px + 0.5);
               Color c = Color.getHSBColor((float)((px - x) / width), 1.0F, 1.0F);
               gl.color(c.getRed() / 255.0F, c.getGreen() / 255.0F, c.getBlue() / 255.0F, 1.0F);
               gl.vertex2((float)px, (float)y);
               gl.vertex2((float)px, (float)(y + height));
               gl.vertex2((float)next, (float)(y + height));
               gl.vertex2((float)next, (float)y);
            }

            gl.end();
            gl.texture2d(true);
            gl.blend(false);
            gl.resetColor();
            gl.pop();
         }
      }

      static void drawThemeGradientText(RisePresentation.RiseFont font, String text, double x, double y, boolean shadow) {
         if (text != null && !text.isEmpty()) {
            float offset = 0.0F;
            Color first = RisePresentation.activeTheme.firstColor();
            Color second = RisePresentation.activeTheme.secondColor();

            for (int i = 0; i < text.length(); i++) {
               String ch = String.valueOf(text.charAt(i));
               Color c = mixColors(first, second, Math.sin(i * 0.095) * 0.5 + 0.5);
               if (shadow) {
                  font.drawShadow(ch, x + offset, y, c.getRGB());
               } else {
                  font.draw(ch, x + offset, y, c.getRGB());
               }

               offset += font.width(ch) + 0.5F;
            }
         }
      }

      static void enableScissor(double x, double y, double width, double height) {
         int[] disp = client.getDisplaySize();
         int sw = disp[0];
         int sh = disp[1];
         int scale = Math.max(1, disp[2]);
         double clampedW = Math.max(0.0, width);
         double clampedH = Math.max(0.0, height);
         int sx = (int)Math.floor(x * scale);
         int sy = (int)Math.floor((sh - (y + clampedH)) * scale);
         int sWidth = Math.max(0, (int)Math.ceil(clampedW * scale));
         int sHeight = Math.max(0, (int)Math.ceil(clampedH * scale));
         gl.scissor(true);
         gl.scissor(sx, sy, sWidth, sHeight);
      }

      static void disableScissor() {
         gl.scissor(false);
      }

      static void drawPotionIcon(int potionId, float x, float y, float size) {
         if (potionId >= 0 && potionId < POTION_ICON_INDEX.length) {
            int idx = POTION_ICON_INDEX[potionId];
            if (idx >= 0) {
               int u = idx % 8 * 18;
               int v = 198 + idx / 8 * 18;
               float u1 = u / 256.0F;
               float v1 = v / 256.0F;
               float u2 = (u + 18) / 256.0F;
               float v2 = (v + 18) / 256.0F;
               gl.push();
               gl.texture2d(true);
               gl.blend(true);
               gl.alpha(true);
               gl.resetColor();
               gl.bindTexture("textures/gui/container/inventory.png");
               gl.begin(7);
               gl.texCoord2(u1, v1);
               gl.vertex2(x, y);
               gl.texCoord2(u1, v2);
               gl.vertex2(x, y + size);
               gl.texCoord2(u2, v2);
               gl.vertex2(x + size, y + size);
               gl.texCoord2(u2, v1);
               gl.vertex2(x + size, y);
               gl.end();
               gl.pop();
            }
         }
      }

      static void drawCategoryIcon(RisePresentation.SidebarCategory cat, float x, float y, int color) {
         if (cat == RisePresentation.SidebarCategory.GUI) {
            RiseDrawing.guiIcon(x, y, color);
         } else {
            int a = color >>> 24 & 0xFF;
            if (a > 4) {
               float r = (color >>> 16 & 0xFF) / 255.0F;
               float g = (color >>> 8 & 0xFF) / 255.0F;
               float b = (color & 0xFF) / 255.0F;
               float af = a / 255.0F;
               Color col = new Color(color >>> 16 & 0xFF, color >>> 8 & 0xFF, color & 0xFF, a);
               switch (cat) {
                  case SEARCH:
                     RiseDrawing.circleOutline(x + 3.2F, y + 3.0F, 2.5F, 18, 1.3F, r, g, b, af);
                     RiseDrawing.line(x + 5.0, y + 4.8, x + 7.2, y + 7.0, 1.4F, color);
                     break;
                  case COMBAT:
                     RiseDrawing.line(x + 1.2, y + 6.8, x + 6.8, y + 1.2, 1.5F, color);
                     RiseDrawing.line(x + 1.6, y + 4.8, x + 3.6, y + 6.8, 1.3F, color);
                     RiseDrawing.line(x + 1.0, y + 7.2, x + 2.2, y + 6.0, 1.5F, color);
                     break;
                  case MOVEMENT:
                     RiseDrawing.line(x + 1.2, y + 1.8, x + 4.0, y + 4.2, 1.4F, color);
                     RiseDrawing.line(x + 4.0, y + 4.2, x + 1.2, y + 6.6, 1.4F, color);
                     RiseDrawing.line(x + 4.2, y + 1.8, x + 7.0, y + 4.2, 1.4F, color);
                     RiseDrawing.line(x + 7.0, y + 4.2, x + 4.2, y + 6.6, 1.4F, color);
                     break;
                  case PLAYER:
                     circle(x + 4.0, y + 2.4, 1.6, col);
                     roundedRectEdges(x + 1.4, y + 4.6, 5.2, 2.8, 1.8, col, true, true, false, false);
                     break;
                  case RENDER:
                     RiseDrawing.circleOutline(x + 4.0F, y + 4.2F, 2.8F, 18, 1.2F, r, g, b, af);
                     circle(x + 4.0, y + 4.2, 1.1, col);
                     break;
                  case EXPLOIT:
                     RiseDrawing.line(x + 4.8, y + 0.8, x + 2.0, y + 4.3, 1.4F, color);
                     RiseDrawing.line(x + 2.0, y + 4.3, x + 5.6, y + 4.3, 1.3F, color);
                     RiseDrawing.line(x + 5.6, y + 4.3, x + 3.0, y + 7.6, 1.4F, color);
                     break;
                  case GHOST:
                     RiseDrawing.circleOutline(x + 4.0F, y + 4.2F, 2.7F, 18, 1.2F, r, g, b, af);
                     RiseDrawing.line(x + 4.0, y + 0.8, x + 4.0, y + 2.2, 1.2F, color);
                     RiseDrawing.line(x + 4.0, y + 6.2, x + 4.0, y + 7.6, 1.2F, color);
                     RiseDrawing.line(x + 0.6, y + 4.2, x + 2.0, y + 4.2, 1.2F, color);
                     RiseDrawing.line(x + 6.0, y + 4.2, x + 7.4, y + 4.2, 1.2F, color);
                     break;
                  case CONFIGS:
                     RiseDrawing.line(x + 0.8, y + 1.8, x + 7.2, y + 1.8, 1.1F, color);
                     RiseDrawing.line(x + 0.8, y + 4.2, x + 7.2, y + 4.2, 1.1F, color);
                     RiseDrawing.line(x + 0.8, y + 6.6, x + 7.2, y + 6.6, 1.1F, color);
                     circle(x + 2.6, y + 1.8, 1.2, col);
                     circle(x + 5.4, y + 4.2, 1.2, col);
                     circle(x + 3.4, y + 6.6, 1.2, col);
                     break;
                  case SCRIPTS:
                     RiseDrawing.line(x + 2.8, y + 2.0, x + 0.8, y + 4.2, 1.3F, color);
                     RiseDrawing.line(x + 0.8, y + 4.2, x + 2.8, y + 6.4, 1.3F, color);
                     RiseDrawing.line(x + 5.2, y + 2.0, x + 7.2, y + 4.2, 1.3F, color);
                     RiseDrawing.line(x + 7.2, y + 4.2, x + 5.2, y + 6.4, 1.3F, color);
                     break;
                  case THEMES:
                     circle(x + 2.5, y + 2.7, 1.3, col);
                     circle(x + 5.5, y + 2.7, 1.3, col);
                     circle(x + 4.0, y + 5.6, 1.3, col);
                     break;
                  case LANGUAGE:
                     RiseDrawing.circleOutline(x + 4.0F, y + 4.2F, 3.0F, 18, 1.2F, r, g, b, af);
                     RiseDrawing.line(x + 1.1, y + 4.2, x + 6.9, y + 4.2, 1.0F, color);
                     RiseDrawing.line(x + 4.0, y + 1.3, x + 4.0, y + 7.1, 1.0F, color);
               }

               gl.resetColor();
            }
         }
      }

      private static String extractSkinUrlFromJson(String json) {
         if (json != null && !json.isEmpty()) {
            int skinIdx = json.indexOf("\"SKIN\"");
            int searchFrom = skinIdx >= 0 ? skinIdx : 0;
            int urlKey = json.indexOf("\"url\"", searchFrom);
            if (urlKey < 0) {
               return null;
            }

            int colon = json.indexOf(58, urlKey + 5);
            if (colon < 0) {
               return null;
            }

            int q1 = json.indexOf(34, colon + 1);
            if (q1 < 0) {
               return null;
            }

            int q2 = json.indexOf(34, q1 + 1);
            if (q2 <= q1) {
               return null;
            }

            String url = json.substring(q1 + 1, q2).trim();
            return !url.startsWith("http://") && !url.startsWith("https://") ? null : url;
         } else {
            return null;
         }
      }

      private static float bindEntitySkinAndGetVScale(Entity target, boolean inWorld, float hp) {
         if (target == null || !inWorld || hp <= 0.0F) {
            gl.bindTexture("textures/entity/skeleton/skeleton.png");
            return 32.0F;
         }

         if (target.isPlayer) {
            String uuid = null;

            try {
               uuid = target.getUUID();
            } catch (Exception exception) {
            }

            if (uuid != null && !uuid.isEmpty()) {
               Image img = skinImageByUuid.get(uuid);
               if (img == null) {
                  Long retryAt = skinRetryTimeByUuid.get(uuid);
                  long now = client.time();
                  if (retryAt == null || now >= retryAt) {
                     if (skinImageByUuid.size() > 128) {
                        skinImageByUuid.clear();
                        skinRetryTimeByUuid.clear();
                     }

                     skinRetryTimeByUuid.put(uuid, now + 3000L);

                     try {
                        NetworkPlayer np = target.getNetworkPlayer();
                        if (np != null) {
                           String skinJson = np.getSkinData();
                           String url = extractSkinUrlFromJson(skinJson);
                           if (url != null) {
                              img = new Image(url, true);
                              skinImageByUuid.put(uuid, img);
                           }
                        }
                     } catch (Exception exception2) {
                     }
                  }
               }

               if (img != null && img.isLoaded()) {
                  if (img.textureId == -1) {
                     render.image(img, -10000.0F, -10000.0F, 0.0F, 0.0F);
                  }

                  if (img.textureId != -1) {
                     gl.bindTextureId(img.textureId);
                     if (img.height > 0 && img.width == img.height * 2) {
                        return 32.0F;
                     }

                     return 64.0F;
                  }
               }

               boolean slim = (uuid.hashCode() & 1) != 0;
               gl.bindTexture(slim ? "textures/entity/alex.png" : "textures/entity/steve.png");
               return 64.0F;
            } else {
               gl.bindTexture("textures/entity/steve.png");
               return 64.0F;
            }
         } else {
            String t = target.type == null ? "" : target.type.toLowerCase();
            if (t.contains("zombie") && !t.contains("pig")) {
               gl.bindTexture("textures/entity/zombie/zombie.png");
               return 64.0F;
            } else if (t.contains("skeleton")) {
               gl.bindTexture("textures/entity/skeleton/skeleton.png");
               return 32.0F;
            } else if (t.contains("creeper")) {
               gl.bindTexture("textures/entity/creeper/creeper.png");
               return 32.0F;
            } else if (t.contains("spider")) {
               gl.bindTexture("textures/entity/spider/spider.png");
               return 32.0F;
            } else if (t.contains("enderman")) {
               gl.bindTexture("textures/entity/enderman/enderman.png");
               return 32.0F;
            } else {
               gl.bindTexture("textures/entity/steve.png");
               return 64.0F;
            }
         }
      }

      private static void drawRoundedUvFan(double x, double y, double w, double h, double radius, float u1, float v1, float u2, float v2) {
         if (!(w <= 0.0) && !(h <= 0.0)) {
            double r = Math.max(0.0, Math.min(radius, Math.min(w, h) / 2.0));
            double cx = x + w * 0.5;
            double cy = y + h * 0.5;
            float uSpan = u2 - u1;
            float vSpan = v2 - v1;
            gl.begin(6);
            gl.texCoord2(u1 + 0.5F * uSpan, v1 + 0.5F * vSpan);
            gl.vertex2((float)cx, (float)cy);
            if (r <= 0.25) {
               gl.texCoord2(u1, v1);
               gl.vertex2((float)x, (float)y);
               gl.texCoord2(u1, v2);
               gl.vertex2((float)x, (float)(y + h));
               gl.texCoord2(u2, v2);
               gl.vertex2((float)(x + w), (float)(y + h));
               gl.texCoord2(u2, v1);
               gl.vertex2((float)(x + w), (float)y);
               gl.texCoord2(u1, v1);
               gl.vertex2((float)x, (float)y);
               gl.end();
            } else {
               double[] cornerX = new double[]{x + r, x + r, x + w - r, x + w - r};
               double[] cornerY = new double[]{y + r, y + h - r, y + h - r, y + r};
               double[] startDeg = new double[]{90.0, 180.0, 270.0, 0.0};
               int segs = 10;
               double firstVx = 0.0;
               double firstVy = 0.0;
               boolean firstSet = false;

               for (int c = 0; c < 4; c++) {
                  for (int i = 0; i <= segs; i++) {
                     double ang = Math.toRadians(startDeg[c] + 90.0 * i / segs);
                     double vx = cornerX[c] + Math.cos(ang) * r;
                     double vy = cornerY[c] - Math.sin(ang) * r;
                     if (!firstSet) {
                        firstVx = vx;
                        firstVy = vy;
                        firstSet = true;
                     }

                     float tu = (float)(u1 + (vx - x) / w * uSpan);
                     float tv = (float)(v1 + (vy - y) / h * vSpan);
                     gl.texCoord2(tu, tv);
                     gl.vertex2((float)vx, (float)vy);
                  }
               }

               if (firstSet) {
                  float tu = (float)(u1 + (firstVx - x) / w * uSpan);
                  float tv = (float)(v1 + (firstVy - y) / h * vSpan);
                  gl.texCoord2(tu, tv);
                  gl.vertex2((float)firstVx, (float)firstVy);
               }

               gl.end();
            }
         }
      }

      static void drawRoundedSkinHead(
         Entity target, boolean inWorld, float hp, double x, double y, double size, double radius, Color tintColor, boolean drawBorder, double borderRadius
      ) {
         if (!(size <= 0.5)) {
            RenderUtils.setAlphaLimit(0.0F);
            gl.push();
            gl.texture2d(true);
            gl.blend(true);
            gl.alpha(true);
            float vScale = bindEntitySkinAndGetVScale(target, inWorld, hp);
            float cr = tintColor != null ? tintColor.getRed() / 255.0F : 1.0F;
            float cg = tintColor != null ? tintColor.getGreen() / 255.0F : 1.0F;
            float cb = tintColor != null ? tintColor.getBlue() / 255.0F : 1.0F;
            float ca = tintColor != null ? tintColor.getAlpha() / 255.0F : 1.0F;
            gl.color(cr, cg, cb, ca);
            drawRoundedUvFan(x, y, size, size, radius, 0.125F, 8.0F / vScale, 0.25F, 16.0F / vScale);
            if (target != null && target.isPlayer && inWorld && hp > 0.0F) {
               gl.color(cr, cg, cb, ca);
               drawRoundedUvFan(x, y, size, size, radius, 0.625F, 8.0F / vScale, 0.75F, 16.0F / vScale);
            }

            gl.resetColor();
            gl.pop();
            if (drawBorder) {
               roundedOutline(x - 0.5, y - 0.5, size + 1.0, size + 1.0, borderRadius, 0.5, new Color(0, 0, 0, 40));
            }
         }
      }

      static void drawFlatSkinHead(Entity target, boolean inWorld, float hp, double x, double y, double size) {
         if (!(size <= 0.5)) {
            RenderUtils.setAlphaLimit(0.0F);
            gl.push();
            gl.texture2d(true);
            gl.blend(true);
            gl.alpha(true);
            float vScale = bindEntitySkinAndGetVScale(target, inWorld, hp);
            gl.color(1.0F, 1.0F, 1.0F, 1.0F);
            float u1 = 0.125F;
            float v1 = 8.0F / vScale;
            float u2 = 0.25F;
            float v2 = 16.0F / vScale;
            gl.begin(7);
            gl.texCoord2(u1, v1);
            gl.vertex2((float)x, (float)y);
            gl.texCoord2(u1, v2);
            gl.vertex2((float)x, (float)(y + size));
            gl.texCoord2(u2, v2);
            gl.vertex2((float)(x + size), (float)(y + size));
            gl.texCoord2(u2, v1);
            gl.vertex2((float)(x + size), (float)y);
            gl.end();
            if (target != null && target.isPlayer && inWorld && hp > 0.0F) {
               float hu1 = 0.625F;
               float hu2 = 0.75F;
               gl.begin(7);
               gl.texCoord2(hu1, v1);
               gl.vertex2((float)x, (float)y);
               gl.texCoord2(hu1, v2);
               gl.vertex2((float)x, (float)(y + size));
               gl.texCoord2(hu2, v2);
               gl.vertex2((float)(x + size), (float)(y + size));
               gl.texCoord2(hu2, v1);
               gl.vertex2((float)(x + size), (float)y);
               gl.end();
            }

            gl.resetColor();
            gl.pop();
         }
      }

      static void roundedGradientOutline(double x, double y, double w, double h, double radius, double thickness, Color leftCol, Color rightCol) {
         if (leftCol != null && rightCol != null && !(w <= 0.0) && !(h <= 0.0) && !(thickness <= 0.0)) {
            double r = Math.max(0.5, Math.min(radius, Math.min(w, h) / 2.0));
            double halfT = Math.max(0.35, thickness * 0.5);
            double[] cornerX = new double[]{x + r, x + r, x + w - r, x + w - r};
            double[] cornerY = new double[]{y + r, y + h - r, y + h - r, y + r};
            double[] startDeg = new double[]{90.0, 180.0, 270.0, 0.0};
            int segs = 10;
            RenderUtils.setAlphaLimit(0.0F);
            gl.push();
            gl.blend(true);
            gl.texture2d(false);
            gl.lineSmooth(true);
            gl.begin(8);
            double firstInX = 0.0;
            double firstInY = 0.0;
            double firstOutX = 0.0;
            double firstOutY = 0.0;
            Color firstCol = leftCol;
            boolean firstSet = false;

            for (int c = 0; c < 4; c++) {
               for (int i = 0; i <= segs; i++) {
                  double ang = Math.toRadians(startDeg[c] + 90.0 * i / segs);
                  double nx = Math.cos(ang);
                  double ny = -Math.sin(ang);
                  double inX = cornerX[c] + nx * Math.max(0.0, r - halfT);
                  double inY = cornerY[c] + ny * Math.max(0.0, r - halfT);
                  double outX = cornerX[c] + nx * (r + halfT);
                  double outY = cornerY[c] + ny * (r + halfT);
                  double t = RisePresentation.clampDouble((cornerX[c] + nx * r - x) / Math.max(1.0, w), 0.0, 1.0);
                  Color mc = mixColorsWithAlpha(rightCol, leftCol, t);
                  if (!firstSet) {
                     firstInX = inX;
                     firstInY = inY;
                     firstOutX = outX;
                     firstOutY = outY;
                     firstCol = mc;
                     firstSet = true;
                  }

                  gl.color(mc.getRed() / 255.0F, mc.getGreen() / 255.0F, mc.getBlue() / 255.0F, mc.getAlpha() / 255.0F);
                  gl.vertex2((float)outX, (float)outY);
                  gl.vertex2((float)inX, (float)inY);
               }
            }

            if (firstSet) {
               gl.color(firstCol.getRed() / 255.0F, firstCol.getGreen() / 255.0F, firstCol.getBlue() / 255.0F, firstCol.getAlpha() / 255.0F);
               gl.vertex2((float)firstOutX, (float)firstOutY);
               gl.vertex2((float)firstInX, (float)firstInY);
            }

            gl.end();
            gl.lineSmooth(false);
            gl.texture2d(true);
            gl.blend(false);
            gl.resetColor();
            gl.pop();
         }
      }

      static double scaledBoxX(double centerX, double x, double scale) {
         return centerX + (x - centerX) * scale;
      }

      static double scaledBoxY(double centerY, double y, double scale) {
         return centerY + (y - centerY) * scale;
      }

      static void resetGlState() {
         gl.scissor(false);
         gl.texture2d(true);
         gl.blend(false);
         gl.resetColor();
      }
   }

   static final class DropdownGui {
      private final Map<RisePresentation.SidebarCategory, RisePresentation.DropdownPanel> panels = new HashMap<>();
      private final List<RisePresentation.SidebarCategory> panelOrder = new ArrayList<>();
      private double scrollOffset = 0.0;
      private double targetScroll = 0.0;
      private final RisePresentation.Animation scrollAnim = new RisePresentation.Animation(RisePresentation.Easing.EASE_OUT_EXPO, 300L);
      private RisePresentation.DropdownPanel draggingPanel = null;
      private double dragOffsetX = 0.0;
      private double dragOffsetY = 0.0;
      private double scale = 0.8;
      private boolean initialized = false;

      void markDirty() {
         this.panels.clear();
         this.panelOrder.clear();
         this.initialized = false;
      }

      private double panelWidth() {
         return 129.0 * this.scale;
      }

      private double panelGap() {
         return 10.0 * this.scale;
      }

      void initGui() {
         if (!this.initialized) {
            this.buildPanels();
            this.initialized = true;
            this.layoutPanelsGrid();
         }

         this.scrollOffset = 0.0;
         this.targetScroll = 0.0;
         this.scrollAnim.setValue(0.0);
      }

      void onGuiClosed() {
         this.draggingPanel = null;
         this.scrollOffset = 0.0;
         this.targetScroll = 0.0;
         this.scrollAnim.setValue(0.0);

         for (RisePresentation.DropdownPanel p : this.panels.values()) {
            p.mouseReleased();
         }
      }

      private void buildPanels() {
         this.panelOrder.clear();
         this.panelOrder.add(RisePresentation.SidebarCategory.COMBAT);
         this.panelOrder.add(RisePresentation.SidebarCategory.GHOST);
         this.panelOrder.add(RisePresentation.SidebarCategory.MOVEMENT);
         this.panelOrder.add(RisePresentation.SidebarCategory.RENDER);
         this.panelOrder.add(RisePresentation.SidebarCategory.PLAYER);
         this.panelOrder.add(RisePresentation.SidebarCategory.EXPLOIT);
         this.panelOrder.add(RisePresentation.SidebarCategory.GUI);
         List<Module> allMods = RisePresentation.getAllClientModules();

         for (int i = 0; i < this.panelOrder.size(); i++) {
            RisePresentation.SidebarCategory cat = this.panelOrder.get(i);
            List<RisePresentation.ModCard> catCards = new ArrayList<>();

            for (int m = 0; m < allMods.size(); m++) {
               Module mod = allMods.get(m);
               if (cat.matchesModule(mod)) {
                  catCards.add(new RisePresentation.ModCard(mod));
               }
            }

            Collections.sort(catCards, new Comparator<RisePresentation.ModCard>() {
               public int compare(RisePresentation.ModCard a, RisePresentation.ModCard b) {
                  return a.mod.getName().compareToIgnoreCase(b.mod.getName());
               }
            });
            this.panels.put(cat, new RisePresentation.DropdownPanel(cat, catCards));
         }
      }

      private void layoutPanelsGrid() {
         double startX = 20.0;
         double startY = 20.0;
         int col = 0;
         int row = 0;

         for (int i = 0; i < this.panelOrder.size(); i++) {
            RisePresentation.DropdownPanel p = this.panels.get(this.panelOrder.get(i));
            if (p != null) {
               double px = startX + col * (this.panelWidth() + this.panelGap());
               double py = startY + row * 28.0;
               p.setPosition(px, py);
               if (++col >= 3) {
                  col = 0;
                  row++;
               }
            }
         }
      }

      private void setZoom(double nextScale) {
         this.scale = RisePresentation.clampDouble(nextScale, 0.5, 1.5);
         this.layoutPanelsGrid();
      }

      void drawGui(final int mouseX, final int mouseY, final float partialTicks, int wheel, boolean shadersOn) {
         int[] disp = client.getDisplaySize();
         int screenW = disp[0];
         final int screenH = disp[1];
         RisePresentation.DrawUtil.rect(0.0, 0.0, screenW, screenH, new Color(0, 0, 0, 100));
         boolean anyOpened = false;

         for (RisePresentation.DropdownPanel p : this.panels.values()) {
            if (p.opened) {
               anyOpened = true;
               break;
            }
         }

         if (anyOpened) {
            if (wheel != 0) {
               double delta = (wheel > 0 ? -1.0 : 1.0) * 15.0;
               this.targetScroll += delta;
               double maxScroll = this.computeMaxScroll(screenH);
               this.targetScroll = maxScroll <= 0.0 ? 0.0 : RisePresentation.clampDouble(this.targetScroll, 0.0, maxScroll);
            }
         } else {
            this.targetScroll = 0.0;
            this.scrollOffset = 0.0;
            this.scrollAnim.setValue(0.0);
         }

         this.scrollAnim.run(this.targetScroll);
         this.scrollOffset = this.scrollAnim.value;
         if (this.draggingPanel != null) {
            this.draggingPanel.setPosition(mouseX + this.dragOffsetX, mouseY + this.dragOffsetY + this.scrollOffset);
         }

         final double pw = this.panelWidth();
         final double sc = this.scale;
         final double curScroll = this.scrollOffset;
         if (shadersOn) {
            RisePresentation.ShaderPipeline.addBlur(
               new Runnable() {
                  @Override
                  public void run() {
                     for (int i = 0; i < DropdownGui.this.panelOrder.size(); i++) {
                        RisePresentation.DropdownPanel p = DropdownGui.this.panels.get(DropdownGui.this.panelOrder.get(i));
                        if (p != null) {
                           double dx = p.x;
                           double dy = p.y - curScroll;
                           if (!(dy + p.totalHeight() < 0.0) && !(dy > screenH)) {
                              RisePresentation.DrawUtil.roundedRectEdges(
                                 dx, dy, pw, 22.0 * sc, 6.0 * sc, RisePresentation.Palette.BACK_SIDEBAR, true, true, !p.opened, !p.opened
                              );
                              if (p.opened && p.expandAnim.value > 1.0) {
                                 RisePresentation.DrawUtil.roundedRectEdges(
                                    dx, dy + 22.0 * sc, pw, p.expandAnim.value, 6.0 * sc, RisePresentation.Palette.BACK_MAIN, false, false, true, true
                                 );
                              }
                           }
                        }
                     }
                  }
               }
            );
            RisePresentation.ShaderPipeline.addBloom(new Runnable() {
               @Override
               public void run() {
                  for (int i = 0; i < DropdownGui.this.panelOrder.size(); i++) {
                     RisePresentation.DropdownPanel p = DropdownGui.this.panels.get(DropdownGui.this.panelOrder.get(i));
                     if (p != null) {
                        double dx = p.x;
                        double dy = p.y - curScroll;
                        if (!(dy + p.totalHeight() < 0.0) && !(dy > screenH)) {
                           p.renderBloom(dx, dy, sc);
                        }
                     }
                  }
               }
            });
         }

         RisePresentation.ShaderPipeline.addNormal(1, new Runnable() {
            @Override
            public void run() {
               for (int i = 0; i < DropdownGui.this.panelOrder.size(); i++) {
                  RisePresentation.DropdownPanel p = DropdownGui.this.panels.get(DropdownGui.this.panelOrder.get(i));
                  if (p != null) {
                     double dx = p.x;
                     double dy = p.y - curScroll;
                     if (!(dy + p.totalHeight() < 0.0) && !(dy > screenH)) {
                        p.render(dx, dy, pw, mouseX, mouseY, partialTicks, sc);
                     }
                  }
               }
            }
         });
      }

      private double computeMaxScroll(int screenH) {
         double maxY = 0.0;
         double minY = Double.MAX_VALUE;

         for (RisePresentation.DropdownPanel p : this.panels.values()) {
            if (p.y < minY) {
               minY = p.y;
            }

            double bottom = p.y + p.totalHeight();
            if (bottom > maxY) {
               maxY = bottom;
            }
         }

         double span = maxY - minY + 40.0;
         return Math.max(0.0, span - screenH);
      }

      void mouseClicked(int mouseX, int mouseY, int button) {
         double pw = this.panelWidth();

         for (int i = 0; i < this.panelOrder.size(); i++) {
            RisePresentation.DropdownPanel p = this.panels.get(this.panelOrder.get(i));
            if (p != null) {
               double dx = p.x;
               double dy = p.y - this.scrollOffset;
               if (RisePresentation.DrawUtil.hovered(dx, dy, pw, 22.0 * this.scale, mouseX, mouseY)
                  && RisePresentation.KeyNameUtil.isShiftDown()
                  && button == 0) {
                  this.draggingPanel = p;
                  this.dragOffsetX = dx - mouseX;
                  this.dragOffsetY = dy - mouseY;
                  return;
               }

               if (RisePresentation.DrawUtil.hovered(dx, dy, pw, p.totalHeight(), mouseX, mouseY)) {
                  p.mouseClicked(dx, dy, mouseX, mouseY, button);
                  return;
               }
            }
         }

         this.unfocusAnyText();
      }

      void mouseReleased(int mouseX, int mouseY, int button) {
         this.draggingPanel = null;

         for (RisePresentation.DropdownPanel p : this.panels.values()) {
            p.mouseReleased();
         }
      }

      void keyTyped(char typedChar, int keyCode) {
         if (RisePresentation.KeyNameUtil.isCtrlDown() && !this.hasActiveTextInput()) {
            if (keyCode == 13 || keyCode == 78) {
               this.setZoom(this.scale + 0.1);
               return;
            }

            if (keyCode == 12 || keyCode == 74) {
               this.setZoom(this.scale - 0.1);
               return;
            }

            if (keyCode == 11) {
               this.setZoom(0.8);
               return;
            }
         }

         for (RisePresentation.DropdownPanel p : this.panels.values()) {
            p.keyTyped(typedChar, keyCode);
         }
      }

      boolean hasActiveTextInput() {
         for (RisePresentation.DropdownPanel p : this.panels.values()) {
            if (p.hasActiveInput()) {
               return true;
            }
         }

         return false;
      }

      boolean unfocusAnyText() {
         boolean u = false;

         for (RisePresentation.DropdownPanel p : this.panels.values()) {
            if (p.unfocusInput()) {
               u = true;
            }
         }

         return u;
      }
   }

   static final class DropdownPanel {
      final RisePresentation.SidebarCategory category;
      final List<RisePresentation.ModCard> cards;
      boolean opened = false;
      final RisePresentation.Animation expandAnim = new RisePresentation.Animation(RisePresentation.Easing.EASE_OUT_QUINT, 300L);
      final RisePresentation.Animation headerHoverAnim = new RisePresentation.Animation(RisePresentation.Easing.LINEAR, 100L);
      double x = 0.0;
      double y = 0.0;
      private double lastWidth = 103.2;
      private double lastScale = 0.8;
      private final Map<Setting, Boolean> modeAccordionOpen = new HashMap<>();
      private SliderSetting draggingSlider = null;
      private Module draggingSliderOwner = null;
      private double dragStartMouseX = 0.0;
      private double dragStartVal = 0.0;
      private TextSetting focusedTextSetting = null;
      private KeySetting listeningKeySetting = null;
      private Module listeningModuleBind = null;

      DropdownPanel(RisePresentation.SidebarCategory category, List<RisePresentation.ModCard> cards) {
         this.category = category;
         this.cards = cards;
      }

      void setPosition(double x, double y) {
         this.x = x;
         this.y = y;
      }

      double totalHeight() {
         return 22.0 * this.lastScale + this.expandAnim.value;
      }

      private boolean isSettingShown(Setting s) {
         if (s != null && s.visible && !(s instanceof DescriptionSetting)) {
            GroupSetting grp = extractGroup(s);
            return grp == null || grp.visible && grp.isOpened();
         } else {
            return false;
         }
      }

      private static GroupSetting extractGroup(Setting s) {
         if (s instanceof ButtonSetting) {
            return ((ButtonSetting)s).group;
         } else if (s instanceof SliderSetting) {
            return ((SliderSetting)s).groupSetting;
         } else if (s instanceof ColorSetting) {
            return ((ColorSetting)s).groupSetting;
         } else if (s instanceof TextSetting) {
            return ((TextSetting)s).group;
         } else {
            return s instanceof KeySetting ? ((KeySetting)s).group : null;
         }
      }

      void render(double drawX, double drawY, double panelW, int mouseX, int mouseY, float partialTicks, double scale) {
         this.lastWidth = panelW;
         this.lastScale = scale;
         if (this.draggingSlider != null) {
            if (keybinds.isMouseDown(0)) {
               double dx = mouseX - this.dragStartMouseX;
               double span = this.draggingSlider.getMax() - this.draggingSlider.getMin();
               double unitPerPx = span / Math.max(1.0, panelW * 0.8);
               double next = RisePresentation.clampDouble(this.dragStartVal + dx * unitPerPx, this.draggingSlider.getMin(), this.draggingSlider.getMax());
               this.draggingSlider.setValueWithEvent(next);
               if (this.draggingSliderOwner != null) {
                  this.draggingSliderOwner.guiUpdate();
               }
            } else {
               this.draggingSlider = null;
               this.draggingSliderOwner = null;
            }
         }

         double targetBodyH = 0.0;
         if (this.opened) {
            for (int i = 0; i < this.cards.size(); i++) {
               RisePresentation.ModCard mc = this.cards.get(i);
               targetBodyH += 34.0 * scale + 1.0 * scale;
               if (mc.expanded) {
                  mc.mod.guiUpdate();

                  for (Setting s : mc.mod.getSettings()) {
                     if (this.isSettingShown(s)) {
                        targetBodyH += 18.0 * scale;
                        if (s instanceof SliderSetting ss && ss.isString && Boolean.TRUE.equals(this.modeAccordionOpen.get(s))) {
                           String[] opts = ss.getOptions();
                           if (opts != null) {
                              targetBodyH += opts.length * 18.0 * scale;
                           }
                        }
                     }
                  }

                  if (!(mc.mod instanceof RisePresentation.RiseClickGuiModule)) {
                     targetBodyH += 18.0 * scale;
                  }

                  targetBodyH += 2.0 * scale;
               }
            }

            targetBodyH += 4.0 * scale;
         }

         this.expandAnim.run(this.opened ? targetBodyH : 0.0);
         double bodyH = this.expandAnim.value;
         double headerH = 22.0 * scale;
         boolean headerHov = RisePresentation.DrawUtil.hovered(drawX, drawY, panelW, headerH, mouseX, mouseY);
         this.headerHoverAnim.run(headerHov ? 30.0 : 0.0);
         Color first = RisePresentation.activeTheme.firstColor();
         Color bodyBg = new Color(
            Math.min(255, RisePresentation.Palette.BACK_MAIN.getRed() + first.getRed() / 26),
            Math.min(255, RisePresentation.Palette.BACK_MAIN.getGreen() + first.getGreen() / 26),
            Math.min(255, RisePresentation.Palette.BACK_MAIN.getBlue() + first.getBlue() / 26),
            245
         );
         RisePresentation.DrawUtil.roundedRectEdges(
            drawX,
            drawY,
            panelW,
            headerH,
            6.0 * scale,
            RisePresentation.Palette.withAlpha(RisePresentation.Palette.BACK_SIDEBAR, 180),
            true,
            true,
            !this.opened,
            !this.opened
         );
         int hhAlpha = RisePresentation.clampInt((int)this.headerHoverAnim.value, 0, 255);
         if (hhAlpha > 0) {
            RisePresentation.DrawUtil.roundedRectEdges(
               drawX, drawY, panelW, headerH, 6.0 * scale, new Color(255, 255, 255, hhAlpha), true, true, !this.opened, !this.opened
            );
         }

         Color accent = RisePresentation.activeTheme.accentColor();
         String catTitle = this.category.displayName();
         RisePresentation.RiseFont.of((int)Math.round(16.0 * scale)).draw(catTitle, drawX + 8.0 * scale, drawY + 7.0 * scale, accent.getRGB());
         String arrow = this.opened ? "▲" : "▼";
         RisePresentation.RiseFont.of((int)Math.round(12.0 * scale))
            .draw(arrow, drawX + panelW - 16.0 * scale, drawY + 7.0 * scale, RisePresentation.Palette.TEXT_MUTED.getRGB());
         String countText = "(" + this.cards.size() + ")";
         RisePresentation.RiseFont.of((int)Math.round(12.0 * scale))
            .drawRight(countText, drawX + panelW - 22.0 * scale, drawY + 8.0 * scale, RisePresentation.Palette.TEXT_MUTED.getRGB());
         if (!(bodyH <= 1.0)) {
            if (this.opened) {
               RisePresentation.DrawUtil.rect(
                  drawX, drawY + headerH - 4.0 * scale, panelW, 4.0 * scale, RisePresentation.Palette.withAlpha(RisePresentation.Palette.BACK_SIDEBAR, 180)
               );
            }

            RisePresentation.DrawUtil.roundedRectEdges(drawX, drawY + headerH, panelW, bodyH, 6.0 * scale, bodyBg, false, false, true, true);
            RisePresentation.DrawUtil.enableScissor(drawX, drawY + headerH, panelW, bodyH);
            double curY = drawY + headerH + 3.0 * scale;
            RisePresentation.RiseFont fMod = RisePresentation.RiseFont.of((int)Math.round(13.0 * scale));
            RisePresentation.RiseFont fDesc = RisePresentation.RiseFont.of((int)Math.round(9.0 * scale));
            RisePresentation.RiseFont fVal = RisePresentation.RiseFont.of((int)Math.round(12.0 * scale));
            RisePresentation.RiseFont fValSmall = RisePresentation.RiseFont.of((int)Math.round(11.0 * scale));

            for (int i = 0; i < this.cards.size(); i++) {
               RisePresentation.ModCard mc = this.cards.get(i);
               double rowH = 34.0 * scale;
               boolean rowHov = RisePresentation.DrawUtil.hovered(drawX + 6.0 * scale, curY, panelW - 12.0 * scale, rowH - 2.0 * scale, mouseX, mouseY);
               if (rowHov) {
                  RisePresentation.DrawUtil.roundedRect(
                     drawX + 6.0 * scale, curY, panelW - 12.0 * scale, rowH - 2.0 * scale, 4.0 * scale, new Color(255, 255, 255, 15)
                  );
               }

               if (mc.mod.isEnabled()) {
                  RisePresentation.DrawUtil.roundedRect(drawX + 6.0 * scale, curY, 2.0 * scale, rowH - 2.0 * scale, 1.0 * scale, accent);
               }

               double textX = drawX + 12.0 * scale;
               double textY = curY + 4.0 * scale;
               fMod.draw(mc.mod.getName(), textX, textY, mc.mod.isEnabled() ? accent.getRGB() : RisePresentation.Palette.TEXT_BRIGHT.getRGB());
               if (!mc.expanded) {
                  String catSub = "(" + RisePresentation.SidebarCategory.fromModule(mc.mod).displayName() + ")";
                  RisePresentation.RiseFont.of((int)Math.round(10.0 * scale))
                     .draw(catSub, textX + fMod.width(mc.mod.getName()) + 4.0 * scale, textY + 1.0 * scale, RisePresentation.Palette.TEXT_MUTED.getRGB());
                  String desc = RisePresentation.Loc.moduleDescription(mc.mod);
                  float maxLineW = (float)(panelW - 24.0 * scale);
                  String[] words = desc.split(" ");
                  StringBuilder line1 = new StringBuilder();
                  StringBuilder line2 = new StringBuilder();
                  float wAcc = 0.0F;
                  boolean onSecond = false;

                  for (int w = 0; w < words.length; w++) {
                     String word = words[w];
                     float ww = fDesc.width(word + " ");
                     if (!onSecond && wAcc + ww > maxLineW && line1.length() > 0) {
                        onSecond = true;
                        wAcc = 0.0F;
                     }

                     if (!onSecond) {
                        line1.append(word).append(" ");
                        wAcc += ww;
                     } else {
                        if (!(wAcc + ww <= maxLineW)) {
                           break;
                        }

                        line2.append(word).append(" ");
                        wAcc += ww;
                     }
                  }

                  fDesc.draw(line1.toString().trim(), textX, textY + 11.0 * scale, RisePresentation.Palette.TEXT_MUTED.getRGB());
                  if (line2.length() > 0) {
                     fDesc.draw(line2.toString().trim(), textX, textY + 19.0 * scale, RisePresentation.Palette.TEXT_MUTED.getRGB());
                  }
               }

               curY += rowH + 1.0 * scale;
               if (mc.expanded) {
                  for (Setting s : mc.mod.getSettings()) {
                     if (this.isSettingShown(s)) {
                        double valRowH = 18.0 * scale;
                        boolean vHov = RisePresentation.DrawUtil.hovered(drawX + 10.0 * scale, curY, panelW - 20.0 * scale, valRowH, mouseX, mouseY);
                        if (vHov) {
                           RisePresentation.DrawUtil.roundedRect(
                              drawX + 10.0 * scale, curY, panelW - 20.0 * scale, valRowH - 2.0 * scale, 3.0 * scale, new Color(255, 255, 255, 10)
                           );
                        }

                        double vx = drawX + 14.0 * scale;
                        double vy = curY + 4.0 * scale;
                        if (s instanceof ButtonSetting bs) {
                           fVal.draw(bs.getName(), vx, vy, RisePresentation.Palette.TEXT_BRIGHT.getRGB());
                           double boxX = drawX + panelW - 28.0 * scale;
                           double boxY = curY + 3.0 * scale;
                           RisePresentation.DrawUtil.roundedRect(
                              boxX,
                              boxY,
                              12.0 * scale,
                              12.0 * scale,
                              3.0 * scale,
                              RisePresentation.Palette.withAlpha(RisePresentation.Palette.BACK_SIDEBAR, 150)
                           );
                           if (!bs.isMethodButton && bs.isToggled()) {
                              RisePresentation.DrawUtil.roundedRect(boxX + 2.0 * scale, boxY + 2.0 * scale, 8.0 * scale, 8.0 * scale, 2.0 * scale, accent);
                           }
                        } else if (s instanceof SliderSetting ss) {
                           if (!ss.isString) {
                              fVal.draw(ss.getName(), vx, vy - 1.0 * scale, RisePresentation.Palette.TEXT_BRIGHT.getRGB());
                              double barX = drawX + 12.0 * scale;
                              double barY = curY + valRowH - 5.5 * scale;
                              double barW = panelW - 24.0 * scale;
                              double barH = 2.0 * scale;
                              RisePresentation.DrawUtil.roundedRect(
                                 barX, barY, barW, barH, 1.5 * scale, RisePresentation.Palette.withAlpha(RisePresentation.Palette.BACK_SIDEBAR, 100)
                              );
                              double ratio = ss.getMax() <= ss.getMin()
                                 ? 0.0
                                 : RisePresentation.clampDouble((ss.getInput() - ss.getMin()) / (ss.getMax() - ss.getMin()), 0.0, 1.0);
                              if (ratio > 0.0) {
                                 RisePresentation.DrawUtil.roundedRect(barX, barY, barW * ratio, barH, 1.5 * scale, accent);
                              }

                              String numTxt = String.valueOf(Math.round(ss.getInput() * 100.0) / 100.0);
                              if (numTxt.endsWith(".0")) {
                                 numTxt = numTxt.substring(0, numTxt.length() - 2);
                              }

                              fValSmall.drawRight(numTxt, drawX + panelW - 14.0 * scale, vy - 1.5 * scale, RisePresentation.Palette.TEXT_MUTED.getRGB());
                           } else {
                              fVal.draw(ss.getName(), vx, vy, RisePresentation.Palette.TEXT_BRIGHT.getRGB());
                              String[] opts = ss.getOptions();
                              String selOpt = opts != null && opts.length > 0
                                 ? opts[RisePresentation.clampInt((int)Math.round(ss.getInput()), 0, opts.length - 1)]
                                 : "";
                              fValSmall.drawRight(selOpt, drawX + panelW - 20.0 * scale, vy, accent.getRGB());
                              boolean accOpen = Boolean.TRUE.equals(this.modeAccordionOpen.get(s));
                              RisePresentation.RiseFont.of((int)Math.round(10.0 * scale))
                                 .draw(accOpen ? "▲" : "▼", drawX + panelW - 16.0 * scale, vy, RisePresentation.Palette.TEXT_MUTED.getRGB());
                           }
                        } else if (s instanceof TextSetting ts) {
                           boolean foc = this.focusedTextSetting == ts;
                           fVal.draw(ts.getName() + ":", vx, vy, RisePresentation.Palette.TEXT_BRIGHT.getRGB());
                           String valDisp = ts.getText() + (foc && client.time() / 400L % 2L == 0L ? "|" : "");
                           fValSmall.drawRight(
                              valDisp.isEmpty() ? "..." : valDisp,
                              drawX + panelW - 14.0 * scale,
                              vy,
                              foc ? accent.getRGB() : RisePresentation.Palette.TEXT_SUB.getRGB()
                           );
                        } else if (s instanceof ColorSetting cs) {
                           fVal.draw(cs.getName(), vx, vy, RisePresentation.Palette.TEXT_BRIGHT.getRGB());
                           Color c = new Color(cs.getRed(), cs.getGreen(), cs.getBlue(), 255);
                           RisePresentation.DrawUtil.roundedRect(drawX + panelW - 28.0 * scale, curY + 4.0 * scale, 14.0 * scale, 9.0 * scale, 2.5 * scale, c);
                        } else if (s instanceof GroupSetting gs) {
                           fVal.draw(gs.getName() + (gs.isOpened() ? " ▾" : " ▸"), vx, vy, accent.getRGB());
                        } else if (s instanceof KeySetting ks) {
                           fVal.draw(ks.getName(), vx, vy, RisePresentation.Palette.TEXT_BRIGHT.getRGB());
                           String kStr = this.listeningKeySetting == ks ? "[...]" : RisePresentation.KeyNameUtil.nameOf(ks.getKey());
                           fValSmall.drawRight(kStr, drawX + panelW - 14.0 * scale, vy, accent.getRGB());
                        }

                        curY += valRowH;
                        if (s instanceof SliderSetting ss && ss.isString && Boolean.TRUE.equals(this.modeAccordionOpen.get(s))) {
                           String[] opts = ss.getOptions();
                           if (opts != null) {
                              int selIdx = RisePresentation.clampInt((int)Math.round(ss.getInput()), 0, opts.length - 1);

                              for (int oi = 0; oi < opts.length; oi++) {
                                 boolean optHov = RisePresentation.DrawUtil.hovered(drawX + 16.0 * scale, curY, panelW - 32.0 * scale, valRowH, mouseX, mouseY);
                                 if (optHov) {
                                    RisePresentation.DrawUtil.roundedRect(
                                       drawX + 16.0 * scale, curY, panelW - 32.0 * scale, valRowH - 2.0 * scale, 3.0 * scale, new Color(255, 255, 255, 12)
                                    );
                                 }

                                 boolean isSel = oi == selIdx;
                                 if (isSel) {
                                    RisePresentation.DrawUtil.roundedRect(drawX + 16.0 * scale, curY, 2.0 * scale, valRowH - 2.0 * scale, 1.0 * scale, accent);
                                 }

                                 fValSmall.draw(
                                    opts[oi], drawX + 22.0 * scale, curY + 5.0 * scale, isSel ? accent.getRGB() : RisePresentation.Palette.TEXT_BRIGHT.getRGB()
                                 );
                                 curY += valRowH;
                              }
                           }
                        }
                     }
                  }

                  if (!(mc.mod instanceof RisePresentation.RiseClickGuiModule)) {
                     double valRowH = 18.0 * scale;
                     boolean bHov = RisePresentation.DrawUtil.hovered(drawX + 10.0 * scale, curY, panelW - 20.0 * scale, valRowH, mouseX, mouseY);
                     if (bHov) {
                        RisePresentation.DrawUtil.roundedRect(
                           drawX + 10.0 * scale, curY, panelW - 20.0 * scale, valRowH - 2.0 * scale, 3.0 * scale, new Color(255, 255, 255, 10)
                        );
                     }

                     fVal.draw("Keybind", drawX + 14.0 * scale, curY + 4.0 * scale, RisePresentation.Palette.TEXT_BRIGHT.getRGB());
                     String mbStr = this.listeningModuleBind == mc.mod ? "[...]" : RisePresentation.KeyNameUtil.nameOf(mc.mod.getKeycode());
                     fValSmall.drawRight(mbStr, drawX + panelW - 14.0 * scale, curY + 4.0 * scale, accent.getRGB());
                     curY += valRowH;
                  }

                  curY += 2.0 * scale;
               }
            }

            RisePresentation.DrawUtil.disableScissor();
         }
      }

      void renderBloom(double drawX, double drawY, double scale) {
         Color first = RisePresentation.activeTheme.firstColor();
         RisePresentation.RiseFont.of((int)Math.round(16.0 * scale))
            .draw(this.category.displayName(), drawX + 8.0 * scale, drawY + 7.0 * scale, RisePresentation.Palette.rgbWithAlpha(first, 200));
         if (this.opened && !(this.expandAnim.value <= 1.0)) {
            double curY = drawY + 22.0 * scale + 3.0 * scale;
            RisePresentation.RiseFont fMod = RisePresentation.RiseFont.of((int)Math.round(13.0 * scale));

            for (int i = 0; i < this.cards.size(); i++) {
               RisePresentation.ModCard mc = this.cards.get(i);
               if (mc.mod.isEnabled()) {
                  RisePresentation.DrawUtil.roundedRect(
                     drawX + 6.0 * scale, curY, 2.0 * scale, 32.0 * scale, 1.0 * scale, RisePresentation.Palette.withAlpha(first, 150)
                  );
                  fMod.draw(mc.mod.getName(), drawX + 12.0 * scale, curY + 4.0 * scale, RisePresentation.Palette.rgbWithAlpha(first, 120));
               }

               curY += 35.0 * scale;
               if (mc.expanded) {
                  for (Setting s : mc.mod.getSettings()) {
                     if (this.isSettingShown(s)) {
                        curY += 18.0 * scale;
                        if (s instanceof SliderSetting ss && ss.isString && Boolean.TRUE.equals(this.modeAccordionOpen.get(s)) && ss.getOptions() != null) {
                           curY += ss.getOptions().length * 18.0 * scale;
                        }
                     }
                  }

                  if (!(mc.mod instanceof RisePresentation.RiseClickGuiModule)) {
                     curY += 18.0 * scale;
                  }

                  curY += 2.0 * scale;
               }
            }
         }
      }

      void mouseClicked(double drawX, double drawY, int mouseX, int mouseY, int button) {
         double scale = this.lastScale;
         double headerH = 22.0 * scale;
         double rowH = 34.0 * scale;
         double valRowH = 18.0 * scale;
         if (this.listeningKeySetting != null && button >= 2) {
            this.listeningKeySetting.setKey(1000 + button);
            this.listeningKeySetting = null;
            RisePresentation.keyToggleCooldown.reset();
            RisePresentation.syncClickGuiKeybind();
         } else if (this.listeningModuleBind != null && button >= 2) {
            this.listeningModuleBind.setBind(1000 + button);
            this.listeningModuleBind = null;
            RisePresentation.keyToggleCooldown.reset();
         } else {
            this.focusedTextSetting = null;
            this.listeningKeySetting = null;
            this.listeningModuleBind = null;
            if (RisePresentation.DrawUtil.hovered(drawX, drawY, this.lastWidth, headerH, mouseX, mouseY)) {
               if (button == 1) {
                  this.opened = !this.opened;
               }
            } else if (this.opened && !(this.expandAnim.value <= 1.0)) {
               double curY = drawY + headerH + 3.0 * scale;

               for (int i = 0; i < this.cards.size(); i++) {
                  RisePresentation.ModCard mc = this.cards.get(i);
                  if (RisePresentation.DrawUtil.hovered(drawX + 6.0 * scale, curY, this.lastWidth - 12.0 * scale, rowH, mouseX, mouseY)) {
                     if (button == 0) {
                        mc.mod.toggle();
                     } else if (button == 1) {
                        mc.mod.guiUpdate();
                        mc.expanded = !mc.expanded;
                     } else if (button == 2) {
                        RisePresentation.bindingTargetCard = RisePresentation.bindingTargetCard == mc ? null : mc;
                     }

                     return;
                  }

                  curY += rowH + 1.0 * scale;
                  if (mc.expanded) {
                     for (Setting s : mc.mod.getSettings()) {
                        if (this.isSettingShown(s)) {
                           if (RisePresentation.DrawUtil.hovered(drawX + 10.0 * scale, curY, this.lastWidth - 20.0 * scale, valRowH, mouseX, mouseY)) {
                              this.handleSettingClick(mc.mod, s, mouseX, button);
                              return;
                           }

                           curY += valRowH;
                           if (s instanceof SliderSetting ss && ss.isString && Boolean.TRUE.equals(this.modeAccordionOpen.get(s)) && ss.getOptions() != null) {
                              String[] opts = ss.getOptions();

                              for (int oi = 0; oi < opts.length; oi++) {
                                 if (RisePresentation.DrawUtil.hovered(drawX + 16.0 * scale, curY, this.lastWidth - 32.0 * scale, valRowH, mouseX, mouseY)) {
                                    if (button == 0) {
                                       ss.setValueWithEvent(oi);
                                       mc.mod.guiUpdate();
                                    }

                                    return;
                                 }

                                 curY += valRowH;
                              }
                           }
                        }
                     }

                     if (!(mc.mod instanceof RisePresentation.RiseClickGuiModule)) {
                        if (RisePresentation.DrawUtil.hovered(drawX + 10.0 * scale, curY, this.lastWidth - 20.0 * scale, valRowH, mouseX, mouseY)) {
                           if (button == 0) {
                              this.listeningModuleBind = mc.mod;
                           } else if (button == 1) {
                              mc.mod.setBind(0);
                           }

                           return;
                        }

                        curY += valRowH;
                     }

                     curY += 2.0 * scale;
                  }
               }
            }
         }
      }

      private void handleSettingClick(Module owner, Setting s, int mouseX, int button) {
         if (s instanceof ButtonSetting && button == 0) {
            ButtonSetting bs = (ButtonSetting)s;
            if (bs.isMethodButton) {
               bs.runMethod();
            } else {
               bs.toggle();
            }

            owner.guiUpdate();
         } else if (s instanceof SliderSetting ss) {
            if (ss.isString) {
               boolean cur = Boolean.TRUE.equals(this.modeAccordionOpen.get(s));
               this.modeAccordionOpen.put(s, !cur);
            } else if (button == 0) {
               this.draggingSlider = ss;
               this.draggingSliderOwner = owner;
               this.dragStartMouseX = mouseX;
               this.dragStartVal = ss.getInput();
            }
         } else if (s instanceof TextSetting && button == 0) {
            this.focusedTextSetting = (TextSetting)s;
         } else if (s instanceof ColorSetting && button == 0) {
            ColorSetting cs = (ColorSetting)s;
            float nextHue = (cs.getHue() + 30.0F) % 360.0F;
            cs.setFromHSB(nextHue, Math.max(0.6F, cs.getSaturation()), Math.max(0.8F, cs.getBrightness()));
         } else if (s instanceof GroupSetting gs) {
            gs.setOpened(!gs.isOpened());
         } else if (s instanceof KeySetting && button == 0) {
            this.listeningKeySetting = (KeySetting)s;
         }
      }

      void mouseReleased() {
         this.draggingSlider = null;
         this.draggingSliderOwner = null;
      }

      void keyTyped(char typedChar, int keyCode) {
         if (this.listeningKeySetting != null) {
            if (keyCode == 1 || keyCode == 14 || keyCode == 211) {
               this.listeningKeySetting.setKey(0);
            } else if (keyCode > 0) {
               this.listeningKeySetting.setKey(keyCode);
            }

            this.listeningKeySetting = null;
            RisePresentation.keyToggleCooldown.reset();
            RisePresentation.syncClickGuiKeybind();
         } else if (this.listeningModuleBind == null) {
            if (this.focusedTextSetting != null) {
               if (keyCode == 28) {
                  this.focusedTextSetting.submit();
                  this.focusedTextSetting = null;
                  return;
               }

               String cur = this.focusedTextSetting.getText() == null ? "" : this.focusedTextSetting.getText();
               if (keyCode == 14) {
                  if (!cur.isEmpty()) {
                     this.focusedTextSetting.setText(cur.substring(0, cur.length() - 1));
                  }
               } else if (typedChar >= ' ' && typedChar != 127) {
                  this.focusedTextSetting.setText(cur + typedChar);
               }
            }
         } else {
            if (keyCode == 1 || keyCode == 14 || keyCode == 211) {
               this.listeningModuleBind.setBind(0);
            } else if (keyCode > 0) {
               this.listeningModuleBind.setBind(keyCode);
            }

            this.listeningModuleBind = null;
            RisePresentation.keyToggleCooldown.reset();
         }
      }

      boolean hasActiveInput() {
         return this.focusedTextSetting != null || this.listeningKeySetting != null || this.listeningModuleBind != null;
      }

      boolean unfocusInput() {
         boolean changed = false;
         if (this.focusedTextSetting != null) {
            this.focusedTextSetting = null;
            changed = true;
         }

         if (this.listeningKeySetting != null) {
            this.listeningKeySetting.setKey(0);
            this.listeningKeySetting = null;
            RisePresentation.syncClickGuiKeybind();
            changed = true;
         }

         if (this.listeningModuleBind != null) {
            this.listeningModuleBind.setBind(0);
            this.listeningModuleBind = null;
            changed = true;
         }

         return changed;
      }
   }

   enum Easing {
      LINEAR,
      EASE_IN_QUAD,
      EASE_OUT_QUAD,
      EASE_IN_OUT_QUAD,
      EASE_OUT_CUBIC,
      EASE_IN_OUT_CUBIC,
      EASE_OUT_QUART,
      EASE_OUT_QUINT,
      EASE_IN_SINE,
      EASE_OUT_SINE,
      EASE_IN_EXPO,
      EASE_OUT_EXPO,
      EASE_IN_OUT_EXPO,
      EASE_OUT_CIRC,
      EASE_OUT_ELASTIC,
      EASE_IN_BACK;

      double apply(double x) {
         x = RisePresentation.clampDouble(x, 0.0, 1.0);
         switch (this) {
            case LINEAR:
               return x;
            case EASE_IN_QUAD:
               return x * x;
            case EASE_OUT_QUAD:
               return x * (2.0 - x);
            case EASE_IN_OUT_QUAD:
               return x < 0.5 ? 2.0 * x * x : -1.0 + (4.0 - 2.0 * x) * x;
            case EASE_OUT_CUBIC: {
               double t = x - 1.0;
               return t * t * t + 1.0;
            }
            case EASE_IN_OUT_CUBIC: {
               if (x < 0.5) {
                  return 4.0 * x * x * x;
               }

               double t = 2.0 * x - 2.0;
               return (x - 1.0) * t * t + 1.0;
            }
            case EASE_OUT_QUART: {
               double t = x - 1.0;
               return 1.0 - t * t * t * t;
            }
            case EASE_OUT_QUINT: {
               double t = x - 1.0;
               return 1.0 + t * t * t * t * t;
            }
            case EASE_IN_SINE:
               return 1.0 - Math.cos(x * Math.PI / 2.0);
            case EASE_OUT_SINE:
               return Math.sin(x * Math.PI / 2.0);
            case EASE_IN_EXPO:
               return x == 0.0 ? 0.0 : Math.pow(2.0, 10.0 * x - 10.0);
            case EASE_OUT_EXPO:
               return x == 1.0 ? 1.0 : 1.0 - Math.pow(2.0, -10.0 * x);
            case EASE_IN_OUT_EXPO:
               return x == 0.0 ? 0.0 : (x == 1.0 ? 1.0 : (x < 0.5 ? Math.pow(2.0, 20.0 * x - 10.0) / 2.0 : (2.0 - Math.pow(2.0, -20.0 * x + 10.0)) / 2.0));
            case EASE_OUT_CIRC: {
               double t = x - 1.0;
               return Math.sqrt(Math.max(0.0, 1.0 - t * t));
            }
            case EASE_OUT_ELASTIC:
               return x == 0.0 ? 0.0 : (x == 1.0 ? 1.0 : Math.pow(2.0, -10.0 * x) * Math.sin((x * 10.0 - 0.75) * (Math.PI * 2.0 / 3.0)) * 0.5 + 1.0);
            case EASE_IN_BACK:
               return 2.70158 * x * x * x - 1.70158 * x * x;
            default:
               return x;
         }
      }
   }

   static final class GroupComp extends RisePresentation.ValueComp {
      private final GroupSetting groupSetting;

      GroupComp(Module mod, GroupSetting gs) {
         super(mod, gs, null, false);
         this.groupSetting = gs;
      }

      @Override
      void render(RisePresentation.Vec2d pos, int mouseX, int mouseY, float partialTicks) {
         this.position = pos;
         String label = this.groupSetting.getName();
         String arrow = this.groupSetting.isOpened() ? "▾" : "▸";
         Color textCol = this.groupSetting.isOpened() ? RisePresentation.activeTheme.firstColor() : RisePresentation.Palette.TEXT_SUB;
         RisePresentation.RiseFont.F16.draw(label + " " + arrow, pos.x, pos.y, RisePresentation.Palette.rgbWithAlpha(textCol, this.alpha));
      }

      @Override
      boolean mouseClicked(int mouseX, int mouseY, int button) {
         if (this.position != null && (button == 0 || button == 1)) {
            if (RisePresentation.DrawUtil.hovered(this.position.x, this.position.y - 3.5, 265.0, this.height, mouseX, mouseY)) {
               this.groupSetting.setOpened(!this.groupSetting.isOpened());
               return true;
            } else {
               return false;
            }
         } else {
            return false;
         }
      }
   }

   abstract static class GuiPage {
      abstract void render(int index, int index2, float value, int index3);

      void keyTyped(char typedChar, int keyCode) {
      }

      void mouseClicked(int mouseX, int mouseY, int button) {
      }

      void mouseReleased() {
      }

      void renderBloom() {
      }

      void onOpen() {
      }

      boolean allowQuickSearchRedirect() {
         return true;
      }

      boolean collapsibleSidebar() {
         return false;
      }

      boolean hasFocusedText() {
         return false;
      }

      boolean unfocusText() {
         return false;
      }
   }

   static final class HudDragBox {
      final String configKeyPrefix;
      double x;
      double y;
      double targetX;
      double targetY;
      double w;
      double h;
      double prevW = -1.0;
      double prevH = -1.0;

      HudDragBox(String configKeyPrefix, double defaultX, double defaultY, double initW, double initH) {
         this.configKeyPrefix = configKeyPrefix;
         this.x = defaultX;
         this.y = defaultY;
         this.targetX = defaultX;
         this.targetY = defaultY;
         this.w = initW;
         this.h = initH;
      }

      void loadFromConfig() {
         this.targetX = RisePresentation.readConfigDouble(this.configKeyPrefix + "_x", this.targetX);
         this.targetY = RisePresentation.readConfigDouble(this.configKeyPrefix + "_y", this.targetY);
         this.x = this.targetX;
         this.y = this.targetY;
      }

      void saveToConfig() {
         RisePresentation.config.set(this.configKeyPrefix + "_x", String.valueOf(Math.round(this.x * 10.0) / 10.0));
         RisePresentation.config.set(this.configKeyPrefix + "_y", String.valueOf(Math.round(this.y * 10.0) / 10.0));
      }

      void updateSize(double newW, double newH) {
         int[] disp = client.getDisplaySize();
         double sw = Math.max(100.0, disp[0]);
         double sh = Math.max(100.0, disp[1]);
         this.w = newW;
         this.h = newH;
         if (this.prevW < 0.0 && this.prevH < 0.0) {
            this.prevW = newW;
            this.prevH = newH;
         }

         if (this.x > sw * 0.5 && Math.abs(this.prevW - newW) > 0.01) {
            this.targetX = this.targetX + (this.prevW - newW);
         }

         if (this.y > sh * 0.5 && Math.abs(this.prevH - newH) > 0.01) {
            this.targetY = this.targetY + (this.prevH - newH);
         }

         this.prevW = newW;
         this.prevH = newH;
         double edge = 3.0;
         this.targetX = RisePresentation.clampDouble(this.targetX, edge, Math.max(edge, sw - newW - edge));
         this.targetY = RisePresentation.clampDouble(this.targetY, edge, Math.max(edge, sh - newH - edge));
         this.x = this.targetX;
         this.y = this.targetY;
      }
   }

   static final class HudDragManager {
      private static RisePresentation.HudDragBox activeDrag = null;
      private static double dragOffsetX = 0.0;
      private static double dragOffsetY = 0.0;
      private static boolean prevMouseDown = false;
      private static int lastChatMouseX = -1000;
      private static int lastChatMouseY = -1000;
      private static double snapLineX = -1.0;
      private static double snapLineY = -1.0;

      private static List<RisePresentation.HudDragBox> collectActiveBoxes() {
         List<RisePresentation.HudDragBox> list = new ArrayList<>();
         if (RisePresentation.fpsCounterModule != null && RisePresentation.fpsCounterModule.isEnabled()) {
            list.add(RisePresentation.fpsCounterModule.dragBox);
         }

         if (RisePresentation.bpsCounterModule != null && RisePresentation.bpsCounterModule.isEnabled()) {
            list.add(RisePresentation.bpsCounterModule.dragBox);
         }

         if (RisePresentation.targetInfoModule != null
            && RisePresentation.targetInfoModule.isEnabled()
            && !RisePresentation.targetInfoModule.followPlayer.isToggled()) {
            list.add(RisePresentation.targetInfoModule.dragBox);
         }

         return list;
      }

      static void handleChatMouse(int mouseX, int mouseY) {
         lastChatMouseX = mouseX;
         lastChatMouseY = mouseY;
         boolean down = keybinds.isMouseDown(0);
         List<RisePresentation.HudDragBox> boxes = collectActiveBoxes();
         if (down && !prevMouseDown) {
            for (int i = boxes.size() - 1; i >= 0; i--) {
               RisePresentation.HudDragBox box = boxes.get(i);
               if (RisePresentation.DrawUtil.hovered(box.x, box.y, box.w, box.h, mouseX, mouseY)) {
                  activeDrag = box;
                  dragOffsetX = box.x - mouseX;
                  dragOffsetY = box.y - mouseY;
                  break;
               }
            }
         } else if (!down && prevMouseDown) {
            releaseDrag();
         }

         if (down && activeDrag != null) {
            int[] disp = client.getDisplaySize();
            double sw = Math.max(100.0, disp[0]);
            double sh = Math.max(100.0, disp[1]);
            double edge = 5.0;
            double nx = mouseX + dragOffsetX;
            double ny = mouseY + dragOffsetY;
            snapLineX = -1.0;
            snapLineY = -1.0;
            double snapDist = 5.0;
            double[] vGuides = new double[]{sw * 0.5, edge, sw - edge};
            double bestDx = snapDist;

            for (int g = 0; g < vGuides.length; g++) {
               double gx = vGuides[g];
               boolean allowCenter = g == 0;
               boolean allowLeft = g == 0 || g == 1;
               boolean allowRight = g == 0 || g == 2;
               if (allowLeft && Math.abs(nx - gx) < bestDx) {
                  bestDx = Math.abs(nx - gx);
                  nx = gx;
                  snapLineX = gx;
               }

               if (allowCenter && Math.abs(nx + activeDrag.w * 0.5 - gx) < bestDx) {
                  bestDx = Math.abs(nx + activeDrag.w * 0.5 - gx);
                  nx = gx - activeDrag.w * 0.5;
                  snapLineX = gx;
               }

               if (allowRight && Math.abs(nx + activeDrag.w - gx) < bestDx) {
                  bestDx = Math.abs(nx + activeDrag.w - gx);
                  nx = gx - activeDrag.w;
                  snapLineX = gx;
               }
            }

            for (int i = 0; i < boxes.size(); i++) {
               RisePresentation.HudDragBox other = boxes.get(i);
               if (other != activeDrag) {
                  if (Math.abs(nx - other.x) < bestDx) {
                     bestDx = Math.abs(nx - other.x);
                     nx = other.x;
                     snapLineX = other.x;
                  }

                  if (Math.abs(nx + activeDrag.w - (other.x + other.w)) < bestDx) {
                     bestDx = Math.abs(nx + activeDrag.w - (other.x + other.w));
                     nx = other.x + other.w - activeDrag.w;
                     snapLineX = other.x + other.w;
                  }
               }
            }

            double[] hGuides = new double[]{sh * 0.5, edge, sh - edge};
            double bestDy = snapDist;

            for (int g = 0; g < hGuides.length; g++) {
               double gy = hGuides[g];
               boolean allowCenter = g == 0;
               boolean allowTop = g == 0 || g == 1;
               boolean allowBottom = g == 0 || g == 2;
               if (allowTop && Math.abs(ny - gy) < bestDy) {
                  bestDy = Math.abs(ny - gy);
                  ny = gy;
                  snapLineY = gy;
               }

               if (allowCenter && Math.abs(ny + activeDrag.h * 0.5 - gy) < bestDy) {
                  bestDy = Math.abs(ny + activeDrag.h * 0.5 - gy);
                  ny = gy - activeDrag.h * 0.5;
                  snapLineY = gy;
               }

               if (allowBottom && Math.abs(ny + activeDrag.h - gy) < bestDy) {
                  bestDy = Math.abs(ny + activeDrag.h - gy);
                  ny = gy - activeDrag.h;
                  snapLineY = gy;
               }
            }

            for (int i = 0; i < boxes.size(); i++) {
               RisePresentation.HudDragBox other = boxes.get(i);
               if (other != activeDrag) {
                  if (Math.abs(ny - (other.y + other.h + 4.0)) < bestDy) {
                     bestDy = Math.abs(ny - (other.y + other.h + 4.0));
                     ny = other.y + other.h + 4.0;
                     snapLineY = ny;
                  }

                  if (Math.abs(ny + activeDrag.h + 4.0 - other.y) < bestDy) {
                     bestDy = Math.abs(ny + activeDrag.h + 4.0 - other.y);
                     ny = other.y - activeDrag.h - 4.0;
                     snapLineY = other.y;
                  }
               }
            }

            activeDrag.targetX = RisePresentation.clampDouble(nx, 3.0, Math.max(3.0, sw - activeDrag.w - 3.0));
            activeDrag.targetY = RisePresentation.clampDouble(ny, 3.0, Math.max(3.0, sh - activeDrag.h - 3.0));
            activeDrag.x = activeDrag.targetX;
            activeDrag.y = activeDrag.targetY;
         }

         prevMouseDown = down;
      }

      static void releaseDrag() {
         if (activeDrag != null) {
            activeDrag = null;
            snapLineX = -1.0;
            snapLineY = -1.0;
            RisePresentation.savePersistedState();
         }

         prevMouseDown = false;
      }

      static void onRender2D() {
         if (!RisePresentation.isChatScreenOpen()) {
            if (activeDrag != null) {
               releaseDrag();
            }
         } else {
            final List<RisePresentation.HudDragBox> boxes = collectActiveBoxes();
            if (!boxes.isEmpty()) {
               int[] disp = client.getDisplaySize();
               final double sw = disp[0];
               final double sh = disp[1];
               final double gx = snapLineX;
               final double gy = snapLineY;
               final RisePresentation.HudDragBox dragging = activeDrag;
               final int mx = lastChatMouseX;
               final int my = lastChatMouseY;
               RisePresentation.ShaderPipeline.addNormal(
                  2,
                  new Runnable() {
                     @Override
                     public void run() {
                        Color guideCol = new Color(255, 255, 255, 65);
                        if (dragging != null) {
                           if (gx >= 0.0) {
                              RisePresentation.DrawUtil.rect(gx, 0.0, 0.5, sh, guideCol);
                           }

                           if (gy >= 0.0) {
                              RisePresentation.DrawUtil.rect(0.0, gy, sw, 0.5, guideCol);
                           }
                        }

                        for (int i = 0; i < boxes.size(); i++) {
                           RisePresentation.HudDragBox b = boxes.get(i);
                           boolean isAct = b == dragging;
                           boolean isHov = RisePresentation.DrawUtil.hovered(b.x, b.y, b.w, b.h, mx, my);
                           if (isAct || isHov) {
                              RisePresentation.DrawUtil.roundedOutline(
                                 b.x - 1.0,
                                 b.y - 1.0,
                                 b.w + 2.0,
                                 b.h + 2.0,
                                 Math.min(8.0, RisePresentation.getInterfaceRounding() + 1.0),
                                 0.7,
                                 new Color(255, 255, 255, isAct ? 150 : 85)
                              );
                           }
                        }
                     }
                  }
               );
            }
         }
      }
   }

   static final class InterfaceEngine {
      private static final List<RisePresentation.ArrayEntry> allEntries = new ArrayList<>();
      private static final List<RisePresentation.ArrayEntry> sortedEntries = new ArrayList<>();
      private static final RisePresentation.StopWatch animTimer = new RisePresentation.StopWatch();
      private static final RisePresentation.StopWatch refreshTimer = new RisePresentation.StopWatch();
      private static float moduleSpacing = 12.0F;
      private static float edgeOffset = 10.0F;
      private static int lastKnownModuleCount = -1;

      static void rebuildEntries() {
         Map<Module, RisePresentation.ArrayEntry> prevMap = new HashMap<>();

         for (int i = 0; i < allEntries.size(); i++) {
            RisePresentation.ArrayEntry e = allEntries.get(i);
            prevMap.put(e.mod, e);
         }

         allEntries.clear();
         List<Module> mods = RisePresentation.getAllClientModules();
         lastKnownModuleCount = mods.size();

         for (int i = 0; i < mods.size(); i++) {
            Module m = mods.get(i);
            RisePresentation.ArrayEntry existing = prevMap.get(m);
            if (existing != null) {
               existing.rawName = m.getName();
               allEntries.add(existing);
            } else {
               allEntries.add(new RisePresentation.ArrayEntry(m));
            }
         }

         resortEntries(RisePresentation.interfaceModule);
      }

      private static void resortEntries(RisePresentation.RiseInterfaceModule hud) {
         sortedEntries.clear();
         if (hud != null) {
            for (int i = 0; i < allEntries.size(); i++) {
               RisePresentation.ArrayEntry e = allEntries.get(i);
               if (e.shouldShow(hud)) {
                  sortedEntries.add(e);
               }
            }

            Collections.sort(sortedEntries, new Comparator<RisePresentation.ArrayEntry>() {
               public int compare(RisePresentation.ArrayEntry a, RisePresentation.ArrayEntry b) {
                  return Double.compare(-(b.nameWidth + b.tagWidth), -(a.nameWidth + a.tagWidth));
               }
            });
            Collections.reverse(sortedEntries);
         }
      }

      private static String resolveModuleTag(Module m, boolean riseInfoType) {
         if (riseInfoType) {
            for (Setting s : m.getSettings()) {
               if (s instanceof SliderSetting ss && ss.isString && ss.getOptions() != null && ss.getOptions().length > 0) {
                  int idx = RisePresentation.clampInt((int)Math.round(ss.getInput()), 0, ss.getOptions().length - 1);
                  String opt = ss.getOptions()[idx];
                  if ("Bloxd".equalsIgnoreCase(opt)) {
                     return "Blocks";
                  }

                  return opt;
               }
            }

            String fallback = m.getInfo();
            return fallback == null ? "" : fallback;
         } else {
            String info = m.getInfo();
            if (info != null && !info.isEmpty()) {
               return info;
            }

            for (Setting s : m.getSettings()) {
               if (s instanceof SliderSetting ss && ss.isString && ss.getOptions() != null && ss.getOptions().length > 0) {
                  int idx = RisePresentation.clampInt((int)Math.round(ss.getInput()), 0, ss.getOptions().length - 1);
                  return ss.getOptions()[idx];
               }
            }

            return "";
         }
      }

      static void onTick(RisePresentation.RiseInterfaceModule hud) {
         List<Module> currentMods = RisePresentation.getAllClientModules();
         if (allEntries.isEmpty() || currentMods.size() != lastKnownModuleCount || refreshTimer.finished(15000L)) {
            rebuildEntries();
            refreshTimer.reset();
         }

         String mode = hud.getModeName();
         boolean riseInfo = "Rise".equals(hud.getOption(hud.informationType, RisePresentation.RiseInterfaceModule.INFO_TYPES));
         boolean lower = hud.lowercase.isToggled();
         boolean noSpaces = hud.removeSpaces.isToggled();
         boolean suffixOn = hud.suffix.isToggled();
         RisePresentation.RiseFont activeListFont = getArrayListFont(hud, mode);

         for (int i = 0; i < allEntries.size(); i++) {
            RisePresentation.ArrayEntry e = allEntries.get(i);
            e.rawName = e.mod.getName();
            if ("Wurst".equals(mode)) {
               e.tag = "";
               e.showTag = false;
               e.displayName = e.rawName;
               e.displayTag = "";
               e.nameWidth = activeListFont.width(e.displayName);
               e.tagWidth = 0.0F;
            } else {
               e.tag = resolveModuleTag(e.mod, riseInfo);
               e.showTag = !e.tag.isEmpty() && suffixOn;
               String n = lower ? e.rawName.toLowerCase() : e.rawName;
               String t = lower ? e.tag.toLowerCase() : e.tag;
               if (noSpaces) {
                  n = n.replace(" ", "");
                  t = t.replace(" ", "");
               }

               e.displayName = n;
               e.displayTag = t;
               e.nameWidth = activeListFont.width(n);
               if ("Creida".equals(mode)) {
                  e.tagWidth = e.showTag ? activeListFont.width(t) + 4.0F : 1.0F;
               } else {
                  e.tagWidth = e.showTag ? activeListFont.width(t) + 3.0F : 0.0F;
               }

               if ("Modern".equals(mode)) {
                  String cm = hud.getOption(hud.modernColorMode, RisePresentation.RiseInterfaceModule.MODERN_COLOR_MODES);
                  Color col = RisePresentation.activeTheme.firstColor();
                  if ("Breathe".equals(cm)) {
                     double bf = RisePresentation.activeTheme.blendFactor(0.0, 0.0);
                     col = RisePresentation.DrawUtil.mixColors(col, RisePresentation.activeTheme.secondColor(), bf);
                  } else if ("Fade".equals(cm)) {
                     col = RisePresentation.activeTheme.accentAt(0.0, e.pos.y);
                  }

                  e.color = col;
               }
            }
         }

         resortEntries(hud);
      }

      private static RisePresentation.RiseFont getArrayListFont(RisePresentation.RiseInterfaceModule hud, String mode) {
         if ("Modern".equals(mode)) {
            String f = hud.getOption(hud.modernFont, RisePresentation.RiseInterfaceModule.MODERN_FONTS);
            return "Minecraft".equals(f) ? RisePresentation.RiseFont.VANILLA : RisePresentation.RiseFont.F18;
         } else if ("Creida".equals(mode)) {
            return hud.creidaFont.isToggled() ? RisePresentation.RiseFont.F24 : RisePresentation.RiseFont.VANILLA;
         } else {
            return RisePresentation.activeLang == RisePresentation.RiseLang.ZH_ZH ? RisePresentation.RiseFont.F18 : RisePresentation.RiseFont.VANILLA;
         }
      }

      static void onRender2D(RisePresentation.RiseInterfaceModule hud, float partialTicks) {
         if (client.getPlayer() != null) {
            if (allEntries.isEmpty()) {
               rebuildEntries();
               onTick(hud);
            }

            int[] disp = client.getDisplaySize();
            float sw = disp[0];
            float sh = disp[1];
            String mode = hud.getModeName();
            RisePresentation.RiseFont listFont = getArrayListFont(hud, mode);
            if ("Modern".equals(mode)) {
               boolean isMc = listFont == RisePresentation.RiseFont.VANILLA;
               moduleSpacing = listFont.height() + (isMc ? 2.0F : 3.0F);
               edgeOffset = 10.0F;
            } else if ("Wurst".equals(mode)) {
               moduleSpacing = listFont.height() + 1.0F;
               edgeOffset = 4.0F;
            } else if ("Classic".equals(mode)) {
               moduleSpacing = listFont.height() + 2.0F;
               edgeOffset = 3.0F;
            } else if ("Creida".equals(mode)) {
               moduleSpacing = RisePresentation.RiseFont.VANILLA.height() + 3.0F;
               edgeOffset = 3.0F;
            }

            long dt = Math.min(animTimer.elapsed(), 100L);
            animTimer.reset();
            float speedDiv = "Classic".equals(mode) ? 10.0F : 100.0F;

            for (int i = 0; i < allEntries.size(); i++) {
               RisePresentation.ArrayEntry e = allEntries.get(i);
               if (e.mod.isEnabled()) {
                  e.anim = Math.min(e.anim + (float)dt / speedDiv, 10.0F);
               } else {
                  e.anim = Math.max(e.anim - (float)dt / speedDiv, 0.0F);
               }
            }

            float currentY = 0.0F;
            double lerpStep = 1.0 - Math.pow(0.985, Math.max(1L, dt));

            for (int i = 0; i < sortedEntries.size(); i++) {
               RisePresentation.ArrayEntry e = sortedEntries.get(i);
               if (e.anim != 0.0F) {
                  if (!e.mod.isEnabled() && e.anim < 10.0F) {
                     e.target = new RisePresentation.Vec2d(sw + e.nameWidth + e.tagWidth - edgeOffset, currentY + edgeOffset);
                  } else {
                     e.target = new RisePresentation.Vec2d(sw - e.nameWidth - e.tagWidth - edgeOffset, currentY + edgeOffset);
                     currentY += moduleSpacing;
                  }

                  if (e.pos.x > sw + 500.0) {
                     e.pos.x = sw + e.nameWidth + e.tagWidth + 10.0;
                     e.pos.y = e.target.y;
                  }

                  if (!(Math.abs(e.pos.x - e.target.x) > 0.5) && !(Math.abs(e.pos.y - e.target.y) > 0.5) && (e.anim == 0.0F || e.anim == 10.0F)) {
                     e.pos.x = e.target.x;
                     e.pos.y = e.target.y;
                  } else {
                     e.pos.x = RisePresentation.lerpDouble(e.pos.x, e.target.x, lerpStep);
                     e.pos.y = RisePresentation.lerpDouble(e.pos.y, e.target.y, lerpStep);
                  }
               }
            }

            if ("Modern".equals(mode)) {
               renderModernHud(hud, sw, sh, listFont);
            } else if ("Wurst".equals(mode)) {
               renderWurstHud(hud, sw, sh, listFont);
            } else if ("Classic".equals(mode)) {
               renderClassicHud(hud, sw, sh, listFont);
            } else if ("Creida".equals(mode)) {
               renderCreidaHud(hud, sw, sh);
            }
         }
      }

      private static void renderModernHud(final RisePresentation.RiseInterfaceModule hud, final float sw, float sh, final RisePresentation.RiseFont listFont) {
         final boolean isMc = listFont == RisePresentation.RiseFont.VANILLA;
         final double padX = isMc ? 3.5 : 2.0;
         String shaderEffect = hud.getOption(hud.modernShaderEffect, RisePresentation.RiseInterfaceModule.MODERN_SHADER_EFFECTS);
         final boolean isGlow = "Glow".equals(shaderEffect);
         boolean isShadow = "Shadow".equals(shaderEffect);
         final boolean drawBg = "Normal".equals(hud.getOption(hud.modernBackground, RisePresentation.RiseInterfaceModule.MODERN_BACKGROUNDS));
         final boolean drawSidebar = hud.modernSidebar.isToggled();
         final boolean dropShadow = hud.modernDropShadow.isToggled();
         Entity player = client.getPlayer();
         Vec3 pPos = player != null ? player.getPosition() : new Vec3(0.0, 0.0, 0.0);
         final String coordsText = (int)Math.floor(pPos.x) + ", " + (int)Math.floor(pPos.y) + ", " + (int)Math.floor(pPos.z);
         final float bottomY = sh - listFont.height() - 2.0F;
         final List<Object[]> activePotions = new ArrayList<>();
         if (player != null && hud.appearance.potions.isToggled()) {
            List<Object[]> rawPots = player.getPotionEffects();

            for (int i = 0; i < rawPots.size(); i++) {
               Object[] pd = rawPots.get(i);
               int id = (Integer)pd[0];
               String rawKey = String.valueOf(pd[1]);
               int amp = (Integer)pd[2];
               int dur = (Integer)pd[3];
               if (dur <= 24000) {
                  String pName = formatPotionName(id, rawKey) + " " + toRoman(amp + 1);
                  String pDur = formatDurationTicks(dur);
                  activePotions.add(new Object[]{id, pName, pDur});
               }
            }

            Collections.sort(activePotions, new Comparator<Object[]>() {
               public int compare(Object[] a, Object[] b) {
                  float wa = RisePresentation.RiseFont.F16.width((String)a[1]) + RisePresentation.RiseFont.F16.width(" " + (String)a[2]);
                  float wb = RisePresentation.RiseFont.F16.width((String)b[1]) + RisePresentation.RiseFont.F16.width(" " + (String)b[2]);
                  return Float.compare(wb, wa);
               }
            });
         }

         String cm = hud.getOption(hud.modernColorMode, RisePresentation.RiseInterfaceModule.MODERN_COLOR_MODES);

         for (int i = 0; hud.appearance.arrayList.isToggled() && i < sortedEntries.size(); i++) {
            RisePresentation.ArrayEntry e = sortedEntries.get(i);
            if (e.anim != 0.0F) {
               if ("Fade".equals(cm)) {
                  e.color = RisePresentation.activeTheme.accentAt(0.0, e.pos.y);
               } else if ("Breathe".equals(cm)) {
                  e.color = RisePresentation.DrawUtil.mixColors(
                     RisePresentation.activeTheme.firstColor(), RisePresentation.activeTheme.secondColor(), RisePresentation.activeTheme.blendFactor(0.0, 0.0)
                  );
               } else {
                  e.color = RisePresentation.activeTheme.firstColor();
               }
            }
         }

         if (drawBg && hud.appearance.arrayList.isToggled()) {
            RisePresentation.ShaderPipeline.addBlur(
               new Runnable() {
                  @Override
                  public void run() {
                     for (int i = 0; hud.appearance.arrayList.isToggled() && i < RisePresentation.InterfaceEngine.sortedEntries.size(); i++) {
                        RisePresentation.ArrayEntry e = RisePresentation.InterfaceEngine.sortedEntries.get(i);
                        if (e.anim != 0.0F) {
                           double bx = e.pos.x - padX + (isMc ? 0.5 : 0.0);
                           RisePresentation.DrawUtil.rect(
                              bx, e.pos.y - 3.0, e.nameWidth + e.tagWidth + 3.0F + padX, RisePresentation.InterfaceEngine.moduleSpacing, Color.BLACK
                           );
                        }
                     }
                  }
               }
            );
         }

         if (isGlow || isShadow) {
            RisePresentation.ShaderPipeline.addBloom(
               new Runnable() {
                  @Override
                  public void run() {
                     for (int i = 0; hud.appearance.arrayList.isToggled() && i < RisePresentation.InterfaceEngine.sortedEntries.size(); i++) {
                        RisePresentation.ArrayEntry e = RisePresentation.InterfaceEngine.sortedEntries.get(i);
                        if (e.anim != 0.0F) {
                           double x = e.pos.x;
                           double y = e.pos.y;
                           Color c = e.color;
                           if (drawBg) {
                              double bx = x - padX + (isMc ? 0.5 : 0.0);
                              RisePresentation.DrawUtil.rect(
                                 bx,
                                 y - 3.0,
                                 e.nameWidth + e.tagWidth + 3.0F + padX,
                                 RisePresentation.InterfaceEngine.moduleSpacing,
                                 isGlow ? RisePresentation.Palette.withAlpha(c, 255) : RisePresentation.activeTheme.dropShadowColor()
                              );
                           } else if (isGlow) {
                              RisePresentation.InterfaceEngine.drawModernEntryText(listFont, e, x + 0.5, y, c.getRGB(), dropShadow);
                           } else {
                              listFont.draw(e.displayName, x, y, Color.BLACK.getRGB());
                              if (e.showTag) {
                                 listFont.draw(e.displayTag, x + e.nameWidth + 3.0, y, Color.BLACK.getRGB());
                              }
                           }

                           if (drawSidebar) {
                              RisePresentation.DrawUtil.roundedRect(x + e.nameWidth + e.tagWidth + 2.0, y - 1.5, 2.0, 9.0, 1.0, c);
                           }
                        }
                     }

                     hud.appearance.drawModernWatermark(isMc);
                  }
               }
            );
         }

         RisePresentation.ShaderPipeline.addNormal(
            1,
            new Runnable() {
               @Override
               public void run() {
                  for (int i = 0; hud.appearance.arrayList.isToggled() && i < RisePresentation.InterfaceEngine.sortedEntries.size(); i++) {
                     RisePresentation.ArrayEntry e = RisePresentation.InterfaceEngine.sortedEntries.get(i);
                     if (e.anim != 0.0F) {
                        double x = e.pos.x;
                        double y = e.pos.y;
                        if (drawBg) {
                           double bx = x - padX + (isMc ? 0.5 : 0.0);
                           RisePresentation.DrawUtil.rect(
                              bx,
                              y - 3.0,
                              e.nameWidth + e.tagWidth + 3.0F + padX,
                              RisePresentation.InterfaceEngine.moduleSpacing,
                              RisePresentation.RiseTheme.backgroundShade
                           );
                        }

                        RisePresentation.InterfaceEngine.drawModernEntryText(listFont, e, x, y - 0.5, e.color.getRGB(), dropShadow);
                        if (drawSidebar) {
                           RisePresentation.DrawUtil.roundedRect(x + e.nameWidth + e.tagWidth + 2.0, y - 1.5, 2.0, 9.0, 1.0, e.color);
                        }
                     }
                  }

                  hud.appearance.drawModernWatermark(isMc);
                  int infoCol = -3355444;
                  hud.appearance.drawBottomInfo(sw, bottomY, coordsText, infoCol);

                  for (int i = 0; i < activePotions.size(); i++) {
                     Object[] pd = activePotions.get(i);
                     int pid = (Integer)pd[0];
                     String pName = (String)pd[1];
                     String pDur = (String)pd[2];
                     float rowX = sw - RisePresentation.RiseFont.F16.width(pName) - RisePresentation.RiseFont.F16.width(" " + pDur) - 19.0F - 5.0F;
                     float rowY = bottomY - (RisePresentation.RiseFont.F18.height() + 5.0F) * (i + 1);
                     RisePresentation.DrawUtil.drawPotionIcon(pid, rowX + 4.0F, rowY - 3.7F, 13.0F);
                     RisePresentation.RiseFont.F16.drawShadow(pName, rowX + 19.0F, rowY, infoCol);
                     RisePresentation.RiseFont.F16.drawShadow(" " + pDur, rowX + 19.0F + RisePresentation.RiseFont.F16.width(pName), rowY, infoCol);
                  }
               }
            }
         );
      }

      private static void drawModernEntryText(RisePresentation.RiseFont font, RisePresentation.ArrayEntry e, double x, double y, int color, boolean shadow) {
         if (shadow) {
            font.drawShadow(e.displayName, x, y, color);
            if (e.showTag) {
               font.drawShadow(e.displayTag, x + e.nameWidth + 3.0, y, -3355444);
            }
         } else {
            font.draw(e.displayName, x, y, color);
            if (e.showTag) {
               font.draw(e.displayTag, x + e.nameWidth + 3.0, y, -3355444);
            }
         }
      }

      private static void renderWurstHud(final RisePresentation.RiseInterfaceModule hud, float sw, float sh, final RisePresentation.RiseFont listFont) {
         RisePresentation.ShaderPipeline.addNormal(1, new Runnable() {
            @Override
            public void run() {
               for (int i = 0; hud.appearance.arrayList.isToggled() && i < RisePresentation.InterfaceEngine.sortedEntries.size(); i++) {
                  RisePresentation.ArrayEntry e = RisePresentation.InterfaceEngine.sortedEntries.get(i);
                  if (e.anim != 0.0F) {
                     listFont.drawShadow(e.rawName, e.pos.x, e.pos.y, Color.WHITE.getRGB());
                  }
               }

               if (hud.appearance.watermark.isToggled() || hud.appearance.version.isToggled()) {
                  RisePresentation.DrawUtil.rect(0.0, 10.0, 185.0, 12.0, RisePresentation.Palette.withAlpha(Color.WHITE, 100));
               }

               if (hud.appearance.watermark.isToggled()) {
                  RisePresentation.RiseFont.F32.drawShadow(hud.appearance.title("§6§lWURST"), 4.0, 7.5, new Color(235, 130, 20).getRGB());
               }

               if (hud.appearance.version.isToggled()) {
                  listFont.draw(hud.appearance.version("v6 MC 1.8.9"), 95.0, 12.5, Color.BLACK.getRGB());
               }
            }
         });
      }

      private static void renderClassicHud(final RisePresentation.RiseInterfaceModule hud, float sw, final float sh, final RisePresentation.RiseFont listFont) {
         final String colorMode = hud.getOption(hud.classicColorMode, RisePresentation.RiseInterfaceModule.CLASSIC_COLOR_MODES);
         final boolean alignLeft = "Left".equals(hud.getOption(hud.classicAlignment, RisePresentation.RiseInterfaceModule.CLASSIC_ALIGNMENTS));
         final boolean sideBar = hud.classicSidebar.isToggled();
         final boolean drawBg = hud.classicBackground.isToggled();
         final boolean showCoords = hud.appearance.coordinates.isToggled();
         Entity p = client.getPlayer();
         Vec3 pos = p != null ? p.getPosition() : new Vec3(0.0, 0.0, 0.0);
         final String sx = String.valueOf(Math.round(pos.x));
         final String sy = String.valueOf(Math.round(pos.y));
         final String sz = String.valueOf(Math.round(pos.z));
         final String watermark = buildClassicWatermark(hud);
         RisePresentation.ShaderPipeline.addNormal(
            1,
            new Runnable() {
               @Override
               public void run() {
                  int idx = 0;

                  for (int i = 0; hud.appearance.arrayList.isToggled() && i < RisePresentation.InterfaceEngine.sortedEntries.size(); i++) {
                     RisePresentation.ArrayEntry e = RisePresentation.InterfaceEngine.sortedEntries.get(i);
                     if (e.anim != 0.0F) {
                        double x = e.pos.x;
                        double y = e.pos.y;
                        if (alignLeft) {
                           y = e.pos.y + listFont.height() + 2.0;
                           x = sideBar ? 3.0F + e.anim - 8.0F : 3.0F + e.anim - 10.0F;
                        }

                        Color col = RisePresentation.activeTheme.firstColor();
                        if ("Fade".equals(colorMode)) {
                           col = RisePresentation.activeTheme.accentAt(0.0, e.pos.y);
                        } else if ("Rainbow".equals(colorMode)) {
                           col = RisePresentation.DrawUtil.rainbowColor(500 * idx / 6);
                        }

                        e.color = col;
                        if (drawBg) {
                           RisePresentation.DrawUtil.rect(
                              x - 2.0,
                              y - 2.0,
                              e.nameWidth + e.tagWidth + 4.0F,
                              RisePresentation.InterfaceEngine.moduleSpacing,
                              RisePresentation.RiseTheme.backgroundShade
                           );
                        }

                        if (sideBar) {
                           if (alignLeft) {
                              RisePresentation.DrawUtil.rect(x - (drawBg ? 2.0 : 3.0), y - 2.0, 1.0, RisePresentation.InterfaceEngine.moduleSpacing, col);
                           } else {
                              RisePresentation.DrawUtil.rect(
                                 x + e.nameWidth + e.tagWidth + 2.0, y - 2.0, 1.0, RisePresentation.InterfaceEngine.moduleSpacing, col
                              );
                           }
                        }

                        listFont.drawShadow(e.displayName, x, y, col.getRGB());
                        if (e.showTag) {
                           listFont.drawShadow(e.displayTag, x + e.nameWidth + 3.0, y, -3355444);
                        }

                        idx++;
                     }
                  }

                  int mainCol = "Rainbow".equals(colorMode)
                     ? RisePresentation.DrawUtil.rainbowColor(1000).getRGB()
                     : RisePresentation.activeTheme.firstColor().getRGB();
                  if (watermark != null && hud.appearance.watermark.isToggled()) {
                     listFont.drawShadow(watermark, 3.0, 3.0, mainCol);
                  }

                  if (showCoords && !RisePresentation.isChatScreenOpen()) {
                     double baseY = sh - 10.0;
                     float fh = RisePresentation.RiseFont.VANILLA.height();
                     listFont.drawShadow("X:§7 " + sx, 3.0, baseY - fh * 2.0, mainCol);
                     listFont.drawShadow("Y:§7 " + sy, 3.0, baseY - fh, mainCol);
                     listFont.drawShadow("Z:§7 " + sz, 3.0, baseY, mainCol);
                  }
               }
            }
         );
      }

      private static String buildClassicWatermark(RisePresentation.RiseInterfaceModule hud) {
         String raw = hud.appearance.title("Rise");
         if (raw == null || raw.isEmpty()) {
            hud.classicClientName.setText("Rise");
            raw = "Rise";
         }

         String text = raw.charAt(0) + "§7" + raw.substring(1);
         if (hud.classicShowTime.isToggled()) {
            text = text + " [§f" + formatTime12Hour() + "§7]";
         }

         if (hud.classicShowFps.isToggled()) {
            text = text + " [§f" + client.getFPS() + " FPS§7]";
         }

         if (hud.classicShowPing.isToggled()) {
            text = text + " [§f" + getPlayerPingSafe() + "ms§7]";
         }

         return text;
      }

      private static void renderCreidaHud(final RisePresentation.RiseInterfaceModule hud, float sw, float sh) {
         final boolean customFont = hud.creidaFont.isToggled();
         final RisePresentation.RiseFont font = customFont ? RisePresentation.RiseFont.F24 : RisePresentation.RiseFont.VANILLA;
         final double rowH = RisePresentation.RiseFont.VANILLA.height() + 3.0;
         String pName = client.getUser() != null ? client.getUser() : "Player";
         final String wmText = hud.appearance.creidaText(formatTime24Hour());
         final double wmWidth = (customFont ? 8.0 : 8.0) + font.width(wmText) + 4.0;
         RisePresentation.ShaderPipeline.addBlur(new Runnable() {
            @Override
            public void run() {
               for (int i = 0; hud.appearance.arrayList.isToggled() && i < RisePresentation.InterfaceEngine.sortedEntries.size(); i++) {
                  RisePresentation.ArrayEntry e = RisePresentation.InterfaceEngine.sortedEntries.get(i);
                  if (e.anim != 0.0F) {
                     double dx = e.pos.x - 3.0;
                     double dy = e.pos.y + 1.0;
                     double dw = e.nameWidth + e.tagWidth + 5.0;
                     RisePresentation.DrawUtil.rect(dx - 1.0, dy - 2.0, dw, rowH, Color.BLACK);
                  }
               }

               if (!wmText.isEmpty()) {
                  RisePresentation.DrawUtil.roundedRect(2.0, 3.0, wmWidth, 15.0, 4.0, Color.BLACK);
               }
            }
         });
         RisePresentation.ShaderPipeline.addBloom(new Runnable() {
            @Override
            public void run() {
               for (int i = 0; hud.appearance.arrayList.isToggled() && i < RisePresentation.InterfaceEngine.sortedEntries.size(); i++) {
                  RisePresentation.ArrayEntry e = RisePresentation.InterfaceEngine.sortedEntries.get(i);
                  if (e.anim != 0.0F) {
                     double dx = e.pos.x - 3.0;
                     double dy = e.pos.y + 1.0;
                     double dw = e.nameWidth + e.tagWidth + 5.0;
                     RisePresentation.DrawUtil.rect(dx - 1.0, dy - 2.0, dw, rowH, Color.BLACK);
                  }
               }

               if (!wmText.isEmpty()) {
                  RisePresentation.DrawUtil.roundedRect(2.0, 3.0, wmWidth - 1.0, 15.0, 5.0, Color.BLACK);
               }
            }
         });
         RisePresentation.ShaderPipeline.addNormal(1, new Runnable() {
            @Override
            public void run() {
               for (int i = 0; hud.appearance.arrayList.isToggled() && i < RisePresentation.InterfaceEngine.sortedEntries.size(); i++) {
                  RisePresentation.ArrayEntry e = RisePresentation.InterfaceEngine.sortedEntries.get(i);
                  if (e.anim != 0.0F) {
                     double dx = e.pos.x - 3.0;
                     double dy = e.pos.y + 1.0;
                     double dw = e.nameWidth + e.tagWidth + 5.0;
                     Color ac = RisePresentation.activeTheme.accentAt(e.pos.x, e.pos.y / 1.5);
                     RisePresentation.DrawUtil.rect(dx - 1.0, dy - 2.0, dw, rowH, new Color(0, 0, 0, 110));
                     RisePresentation.DrawUtil.rect(dx + e.nameWidth + e.tagWidth + 4.0, dy - 2.0, 1.0, rowH, ac);
                     font.drawShadow(e.displayName, dx + 1.0, dy - (customFont ? 1.5 : 0.0), ac.getRGB());
                     if (e.showTag) {
                        font.drawShadow(e.displayTag, dx + 1.0 + e.nameWidth + 4.0, dy - (customFont ? 1.5 : 0.0), -3355444);
                     }
                  }
               }

               if (!wmText.isEmpty()) {
                  RisePresentation.DrawUtil.roundedRect(2.0, 3.0, wmWidth, 15.0, 4.0, new Color(0, 0, 0, 100));
               }

               float xOff = 0.0F;
               double textY = customFont ? 5.5 : 6.5;

               for (int i = 0; i < wmText.length(); i++) {
                  String ch = String.valueOf(wmText.charAt(i));
                  font.drawShadow(ch, 6.0 + xOff, textY, RisePresentation.activeTheme.accentAt(i, i).getRGB());
                  xOff += font.width(ch);
               }
            }
         });
      }

      private static String toRoman(int num) {
         if (num < 1) {
            return String.valueOf(num);
         }

         if (num > 255) {
            num = 255;
         }

         StringBuilder sb = new StringBuilder();
         int[] vals = new int[]{100, 90, 50, 40, 10, 9, 5, 4, 1};
         String[] syms = new String[]{"C", "XC", "L", "XL", "X", "IX", "V", "IV", "I"};

         for (int i = 0; i < vals.length; i++) {
            while (num >= vals[i]) {
               sb.append(syms[i]);
               num -= vals[i];
            }
         }

         return sb.toString();
      }

      private static String formatDurationTicks(int ticks) {
         int totalSec = Math.max(0, ticks / 20);
         int mins = totalSec / 60;
         int secs = totalSec % 60;
         return mins + ":" + (secs < 10 ? "0" + secs : String.valueOf(secs));
      }

      private static String formatPotionName(int id, String rawKey) {
         switch (id) {
            case 1:
               return "Speed";
            case 2:
               return "Slowness";
            case 3:
               return "Haste";
            case 4:
               return "Mining Fatigue";
            case 5:
               return "Strength";
            case 6:
               return "Instant Health";
            case 7:
               return "Instant Damage";
            case 8:
               return "Jump Boost";
            case 9:
               return "Nausea";
            case 10:
               return "Regeneration";
            case 11:
               return "Resistance";
            case 12:
               return "Fire Resistance";
            case 13:
               return "Water Breathing";
            case 14:
               return "Invisibility";
            case 15:
               return "Blindness";
            case 16:
               return "Night Vision";
            case 17:
               return "Hunger";
            case 18:
               return "Weakness";
            case 19:
               return "Poison";
            case 20:
               return "Wither";
            case 21:
               return "Health Boost";
            case 22:
               return "Absorption";
            case 23:
               return "Saturation";
            default:
               if (rawKey != null && rawKey.startsWith("potion.")) {
                  String s = rawKey.substring(7);
                  return s.isEmpty() ? "Effect" : Character.toUpperCase(s.charAt(0)) + s.substring(1);
               } else {
                  return rawKey == null ? "Effect" : rawKey;
               }
         }
      }

      private static String formatTime12Hour() {
         Calendar cal = Calendar.getInstance();
         cal.setTimeInMillis(client.time());
         int h = cal.get(10);
         if (h == 0) {
            h = 12;
         }

         int m = cal.get(12);
         String ampm = cal.get(9) == 0 ? "AM" : "PM";
         return h + ":" + (m < 10 ? "0" + m : String.valueOf(m)) + " " + ampm;
      }

      private static String formatTime24Hour() {
         Calendar cal = Calendar.getInstance();
         cal.setTimeInMillis(client.time());
         int h = cal.get(11);
         int m = cal.get(12);
         int s = cal.get(13);
         return (h < 10 ? "0" + h : String.valueOf(h)) + ":" + (m < 10 ? "0" + m : String.valueOf(m)) + ":" + (s < 10 ? "0" + s : String.valueOf(s));
      }

      private static int getPlayerPingSafe() {
         try {
            Entity p = client.getPlayer();
            if (p != null) {
               NetworkPlayer np = p.getNetworkPlayer();
               if (np != null) {
                  return np.getPing();
               }
            }
         } catch (Exception exception) {
         }

         return 0;
      }
   }

   enum KeyColor {
      RED(new Color(255, 50, 50)),
      ORANGE(new Color(255, 128, 50)),
      YELLOW(new Color(255, 255, 50)),
      LIME(new Color(128, 255, 50)),
      DARK_GREEN(new Color(50, 128, 50)),
      AQUA(new Color(50, 200, 255)),
      DARK_BLUE(new Color(50, 100, 200)),
      PURPLE(new Color(128, 50, 255)),
      PINK(new Color(255, 128, 255)),
      GRAY(new Color(100, 100, 110));

      final Color color;

      KeyColor(Color color) {
         this.color = color;
      }
   }

   static final class KeyComp extends RisePresentation.ValueComp {
      private final KeySetting keySetting;
      boolean listening = false;

      KeyComp(Module mod, KeySetting ks, GroupSetting group, boolean conditional) {
         super(mod, ks, group, conditional);
         this.keySetting = ks;
      }

      @Override
      void render(RisePresentation.Vec2d pos, int mouseX, int mouseY, float partialTicks) {
         this.position = pos;
         String prefix = this.keySetting.getName() + ":";
         int col = RisePresentation.Palette.rgbWithAlpha(RisePresentation.Palette.TEXT_SUB, Math.min(this.alpha, RisePresentation.Palette.TEXT_SUB.getAlpha()));
         RisePresentation.RiseFont.F16.draw(prefix, pos.x, pos.y, col);
         String keyStr = this.listening ? "[Press a key...]" : RisePresentation.KeyNameUtil.nameOf(this.keySetting.getKey());
         int valCol = this.listening ? RisePresentation.Palette.rgbWithAlpha(RisePresentation.activeTheme.firstColor(), this.alpha) : col;
         RisePresentation.RiseFont.F16.draw(keyStr, pos.x + RisePresentation.RiseFont.F16.width(prefix) + 3.0, pos.y, valCol);
      }

      @Override
      boolean mouseClicked(int mouseX, int mouseY, int button) {
         if (this.position == null) {
            return false;
         }

         if (this.listening) {
            if (button >= 2) {
               this.keySetting.setKey(1000 + button);
               this.listening = false;
               RisePresentation.keyToggleCooldown.reset();
               RisePresentation.syncClickGuiKeybind();
               return true;
            }

            if (button == 1) {
               this.keySetting.setKey(0);
               this.listening = false;
               RisePresentation.syncClickGuiKeybind();
               return true;
            }
         }

         if (button == 0 && RisePresentation.DrawUtil.hovered(this.position.x, this.position.y - 3.5, 265.0, this.height, mouseX, mouseY)) {
            this.listening = !this.listening;
            return true;
         } else {
            return false;
         }
      }

      @Override
      void keyTyped(char typedChar, int keyCode) {
         if (this.listening) {
            if (keyCode == 1 || keyCode == 14 || keyCode == 211) {
               this.keySetting.setKey(0);
            } else if (keyCode > 0) {
               this.keySetting.setKey(keyCode);
            }

            this.listening = false;
            RisePresentation.keyToggleCooldown.reset();
            RisePresentation.syncClickGuiKeybind();
         }
      }

      @Override
      boolean hasFocusedText() {
         return this.listening;
      }

      @Override
      boolean unfocusText() {
         if (this.listening) {
            this.keySetting.setKey(0);
            this.listening = false;
            RisePresentation.syncClickGuiKeybind();
            return true;
         } else {
            return false;
         }
      }
   }

   static final class KeyNameUtil {
      static boolean isCtrlDown() {
         return keybinds.isKeyDown(29) || keybinds.isKeyDown(157) || keybinds.isKeyDown(219) || keybinds.isKeyDown(220);
      }

      static boolean isShiftDown() {
         return keybinds.isKeyDown(42) || keybinds.isKeyDown(54);
      }

      static String nameOf(int keyCode) {
         if (keyCode <= 0) {
            return "NONE";
         }

         if (keyCode >= 1000) {
            if (keyCode == 1069) {
               return "MWHEELUP";
            } else {
               return keyCode == 1070 ? "MWHEELDOWN" : "MOUSE" + (keyCode - 1000);
            }
         } else {
            switch (keyCode) {
               case 1:
                  return "ESC";
               case 2:
                  return "1";
               case 3:
                  return "2";
               case 4:
                  return "3";
               case 5:
                  return "4";
               case 6:
                  return "5";
               case 7:
                  return "6";
               case 8:
                  return "7";
               case 9:
                  return "8";
               case 10:
                  return "9";
               case 11:
                  return "0";
               case 12:
                  return "-";
               case 13:
                  return "=";
               case 14:
                  return "BACK";
               case 15:
                  return "TAB";
               case 16:
                  return "Q";
               case 17:
                  return "W";
               case 18:
                  return "E";
               case 19:
                  return "R";
               case 20:
                  return "T";
               case 21:
                  return "Y";
               case 22:
                  return "U";
               case 23:
                  return "I";
               case 24:
                  return "O";
               case 25:
                  return "P";
               case 26:
                  return "[";
               case 27:
                  return "]";
               case 28:
                  return "ENTER";
               case 29:
                  return "LCTRL";
               case 30:
                  return "A";
               case 31:
                  return "S";
               case 32:
                  return "D";
               case 33:
                  return "F";
               case 34:
                  return "G";
               case 35:
                  return "H";
               case 36:
                  return "J";
               case 37:
                  return "K";
               case 38:
                  return "L";
               case 39:
                  return ";";
               case 40:
                  return "'";
               case 41:
                  return "`";
               case 42:
                  return "LSHIFT";
               case 43:
                  return "\\";
               case 44:
                  return "Z";
               case 45:
                  return "X";
               case 46:
                  return "C";
               case 47:
                  return "V";
               case 48:
                  return "B";
               case 49:
                  return "N";
               case 50:
                  return "M";
               case 51:
                  return ",";
               case 52:
                  return ".";
               case 53:
                  return "/";
               case 54:
                  return "RSHIFT";
               case 55:
                  return "MULTIPLY";
               case 56:
                  return "LALT";
               case 57:
                  return "SPACE";
               case 58:
                  return "CAPS";
               case 59:
                  return "F1";
               case 60:
                  return "F2";
               case 61:
                  return "F3";
               case 62:
                  return "F4";
               case 63:
                  return "F5";
               case 64:
                  return "F6";
               case 65:
                  return "F7";
               case 66:
                  return "F8";
               case 67:
                  return "F9";
               case 68:
                  return "F10";
               case 69:
               case 70:
               case 71:
               case 72:
               case 73:
               case 74:
               case 75:
               case 76:
               case 77:
               case 78:
               case 79:
               case 80:
               case 81:
               case 82:
               case 83:
               case 84:
               case 85:
               case 86:
               case 89:
               case 90:
               case 91:
               case 92:
               case 93:
               case 94:
               case 95:
               case 96:
               case 97:
               case 98:
               case 99:
               case 100:
               case 101:
               case 102:
               case 103:
               case 104:
               case 105:
               case 106:
               case 107:
               case 108:
               case 109:
               case 110:
               case 111:
               case 112:
               case 113:
               case 114:
               case 115:
               case 116:
               case 117:
               case 118:
               case 119:
               case 120:
               case 121:
               case 122:
               case 123:
               case 124:
               case 125:
               case 126:
               case 127:
               case 128:
               case 129:
               case 130:
               case 131:
               case 132:
               case 133:
               case 134:
               case 135:
               case 136:
               case 137:
               case 138:
               case 139:
               case 140:
               case 141:
               case 142:
               case 143:
               case 144:
               case 145:
               case 146:
               case 147:
               case 148:
               case 149:
               case 150:
               case 151:
               case 152:
               case 153:
               case 154:
               case 155:
               case 156:
               case 158:
               case 159:
               case 160:
               case 161:
               case 162:
               case 163:
               case 164:
               case 165:
               case 166:
               case 167:
               case 168:
               case 169:
               case 170:
               case 171:
               case 172:
               case 173:
               case 174:
               case 175:
               case 176:
               case 177:
               case 178:
               case 179:
               case 180:
               case 181:
               case 182:
               case 183:
               case 185:
               case 186:
               case 187:
               case 188:
               case 189:
               case 190:
               case 191:
               case 192:
               case 193:
               case 194:
               case 195:
               case 196:
               case 197:
               case 198:
               case 202:
               case 204:
               case 206:
               default:
                  return "KEY_" + keyCode;
               case 87:
                  return "F11";
               case 88:
                  return "F12";
               case 157:
                  return "RCTRL";
               case 184:
                  return "RALT";
               case 199:
                  return "HOME";
               case 200:
                  return "UP";
               case 201:
                  return "PGUP";
               case 203:
                  return "LEFT";
               case 205:
                  return "RIGHT";
               case 207:
                  return "END";
               case 208:
                  return "DOWN";
               case 209:
                  return "PGDN";
               case 210:
                  return "INSERT";
               case 211:
                  return "DELETE";
            }
         }
      }
   }

   static final class KillParticle {
      final RisePresentation.Vec2f pos;
      final RisePresentation.Vec2f vel;
      final float size;
      final Color baseColor;
      Color renderColor;
      Color bloomColor;
      final RisePresentation.StopWatch stepTimer = new RisePresentation.StopWatch();
      final RisePresentation.StopWatch lifeTimer = new RisePresentation.StopWatch();
      float alpha;

      KillParticle(RisePresentation.Vec2f pos, RisePresentation.Vec2f vel) {
         this.pos = pos;
         this.vel = vel;
         this.baseColor = RisePresentation.Palette.withAlpha(
            RisePresentation.DrawUtil.mixColors(RisePresentation.activeTheme.firstColor(), RisePresentation.activeTheme.secondColor(), Math.random()),
            (int)(Math.random() * 255.0)
         );
         this.size = (float)(2.0 + Math.random() * 3.0);
         this.alpha = this.baseColor.getAlpha();
      }

      void update() {
         long dt = Math.min(this.stepTimer.elapsed(), 100L);

         for (long i = 0L; i <= dt; i++) {
            this.pos.x = this.pos.x + this.vel.x / 10.0F;
            this.pos.y = this.pos.y + this.vel.y / 10.0F;
            this.vel.x *= 0.999F;
            this.vel.y *= 0.999F;
         }

         this.bloomColor = RisePresentation.Palette.withAlpha(this.baseColor, RisePresentation.clampInt((int)(this.alpha * 3.0F), 0, 255));
         this.renderColor = RisePresentation.Palette.withAlpha(this.baseColor, RisePresentation.clampInt((int)this.alpha, 0, 255));
         this.alpha = Math.max(this.alpha - (float)dt / 18.0F, 0.0F);
         this.stepTimer.reset();
      }

      void drawNormal() {
         if (this.renderColor != null) {
            RisePresentation.DrawUtil.roundedRect(this.pos.x, this.pos.y, this.size, this.size, this.size / 2.0F, this.renderColor);
         }
      }

      void drawBloom() {
         if (this.bloomColor != null) {
            RisePresentation.DrawUtil.roundedRect(this.pos.x, this.pos.y, this.size, this.size, this.size / 2.0F, this.bloomColor);
         }
      }
   }

   static final class KillParticleManager {
      private static final List<RisePresentation.KillParticle> particles = new ArrayList<>();

      static void spawn(RisePresentation.KillParticle p) {
         if (particles.size() < 64) {
            particles.add(p);
         }
      }

      static void renderAndUpdate() {
         if (!particles.isEmpty()) {
            Iterator<RisePresentation.KillParticle> it = particles.iterator();

            while (it.hasNext()) {
               RisePresentation.KillParticle p = it.next();
               p.update();
               if (p.lifeTimer.finished(3000L) || p.alpha <= 1.0F) {
                  it.remove();
               }
            }

            if (!particles.isEmpty()) {
               RisePresentation.ShaderPipeline.addNormal(1, new Runnable() {
                  @Override
                  public void run() {
                     for (int i = 0; i < RisePresentation.KillParticleManager.particles.size(); i++) {
                        RisePresentation.KillParticleManager.particles.get(i).drawNormal();
                     }
                  }
               });
               RisePresentation.ShaderPipeline.addBloom(new Runnable() {
                  @Override
                  public void run() {
                     for (int i = 0; i < RisePresentation.KillParticleManager.particles.size(); i++) {
                        RisePresentation.KillParticleManager.particles.get(i).drawBloom();
                     }
                  }
               });
            }
         }
      }
   }

   static final class LanguageCard {
      final RisePresentation.RiseLang lang;
      double lastOffsetY = 0.0;

      LanguageCard(RisePresentation.RiseLang lang) {
         this.lang = lang;
      }

      void render(double yOffset) {
         if (RisePresentation.modernGui != null) {
            this.lastOffsetY = yOffset;
            double x = RisePresentation.modernGui.position.x + 100.0 + 8.0;
            double y = RisePresentation.modernGui.position.y + yOffset;
            RisePresentation.DrawUtil.roundedRect(x, y, 285.0, 38.0, 6.0, RisePresentation.Palette.CARD_BG);
            boolean selected = RisePresentation.activeLang == this.lang;
            int nameCol = selected
               ? RisePresentation.activeTheme.accentAt(0.0, RisePresentation.modernGui.position.y / 5.0).getRGB()
               : RisePresentation.Palette.TEXT_BRIGHT.getRGB();
            RisePresentation.RiseFont.F20.draw(this.lang.englishName, x + 10.0, y + 9.0, nameCol);
            RisePresentation.RiseFont.F17
               .draw(this.lang.localName, x + 10.0, y + 24.0, RisePresentation.Palette.rgbWithAlpha(RisePresentation.Palette.TEXT_BRIGHT, 100));
            double fx = x + 17.0 + RisePresentation.RiseFont.F20.width(this.lang.englishName);
            double fy = y + 7.5;
            RisePresentation.DrawUtil.roundedRect(fx - 0.5, fy - 0.5, 16.0, 12.0, 2.5, new Color(0, 0, 0, 120));
            if (this.lang == RisePresentation.RiseLang.TR_TR) {
               RisePresentation.DrawUtil.rect(fx + 0.5, fy + 0.5, 14.0, 10.0, this.lang.flag1);
               RisePresentation.RiseFont.F16.drawCentered("☪", fx + 7.5, fy + 1.0, this.lang.flag2.getRGB());
            } else {
               RisePresentation.DrawUtil.rect(fx + 0.5, fy + 0.5, 4.6, 10.0, this.lang.flag1);
               RisePresentation.DrawUtil.rect(fx + 5.1, fy + 0.5, 4.8, 10.0, this.lang.flag2);
               RisePresentation.DrawUtil.rect(fx + 9.9, fy + 0.5, 4.6, 10.0, this.lang.flag3);
            }
         }
      }

      boolean mouseClicked(double mouseX, double mouseY) {
         if (RisePresentation.modernGui == null) {
            return false;
         } else {
            double x = RisePresentation.modernGui.position.x + 100.0 + 8.0;
            double y = RisePresentation.modernGui.position.y + this.lastOffsetY;
            if (RisePresentation.DrawUtil.hovered(x, y, 285.0, 38.0, mouseX, mouseY)) {
               RisePresentation.activeLang = this.lang;
               RisePresentation.savePersistedState();
               return true;
            } else {
               return false;
            }
         }
      }
   }

   static final class LanguagePage extends RisePresentation.GuiPage {
      private final List<RisePresentation.LanguageCard> items = new ArrayList<>();
      private final RisePresentation.ScrollHandler scroll = new RisePresentation.ScrollHandler();

      LanguagePage() {
         for (RisePresentation.RiseLang l : RisePresentation.RiseLang.values()) {
            this.items.add(new RisePresentation.LanguageCard(l));
         }
      }

      @Override
      void onOpen() {
         this.scroll.reset();
      }

      @Override
      void render(int mouseX, int mouseY, float partialTicks, int wheel) {
         if (RisePresentation.modernGui != null) {
            this.scroll.update(wheel, true);
            double sideW = 100.0;

            for (int i = 0; i < this.items.size(); i++) {
               this.items.get(i).render((i + 1) * 46.0 + this.scroll.scroll);
            }

            RisePresentation.DrawUtil.roundedRectEdges(
               RisePresentation.modernGui.position.x + sideW,
               RisePresentation.modernGui.position.y,
               RisePresentation.modernGui.size.x - sideW,
               40.0,
               RisePresentation.modernGui.rounding,
               RisePresentation.Palette.BACK_MAIN,
               true,
               true,
               false,
               false
            );
            RisePresentation.RiseFont.F16
               .drawRight(
                  RisePresentation.Loc.tr("ui.language.text"),
                  RisePresentation.modernGui.position.x + RisePresentation.modernGui.size.x - 20.0,
                  RisePresentation.modernGui.position.y + 20.0,
                  new Color(255, 255, 255, 128).getRGB()
               );
            double totalH = (this.items.size() + 1) * 46.0;
            this.scroll.setMaxScrollRange(-totalH + RisePresentation.modernGui.size.y - 10.0);
            double pad = 7.0;
            this.scroll
               .renderScrollBar(
                  RisePresentation.modernGui.position.x + RisePresentation.modernGui.size.x - 4.0,
                  RisePresentation.modernGui.position.y + 42.0,
                  RisePresentation.modernGui.size.y - 42.0 - pad
               );
         }
      }

      @Override
      void mouseClicked(int mouseX, int mouseY, int button) {
         if (button == 0 && RisePresentation.modernGui != null) {
            if (!(mouseY < RisePresentation.modernGui.position.y + 40.0)) {
               for (int i = 0; i < this.items.size(); i++) {
                  if (this.items.get(i).mouseClicked(mouseX, mouseY)) {
                     return;
                  }
               }
            }
         }
      }
   }

   static final class Loc {
      private static final Map<String, String> MODULE_DESCRIPTIONS = new HashMap<>();

      static String tr(String key) {
         if (key == null) {
            return "";
         }

         switch (RisePresentation.activeLang) {
            case ES_ES:
               if ("category.search".equals(key)) {
                  return "Buscar";
               }

               if ("category.combat".equals(key)) {
                  return "Combate";
               }

               if ("category.movement".equals(key)) {
                  return "Movimiento";
               }

               if ("category.player".equals(key)) {
                  return "Jugador";
               }

               if ("category.render".equals(key)) {
                  return "Visual";
               }

               if ("category.exploit".equals(key)) {
                  return "Exploit";
               }

               if ("category.ghost".equals(key)) {
                  return "Fantasma";
               }

               if ("category.script".equals(key)) {
                  return "Scripts";
               }

               if ("category.themes".equals(key)) {
                  return "Temas";
               }

               if ("category.language".equals(key)) {
                  return "Idioma";
               }

               if ("ui.search.text".equals(key)) {
                  return "Escribe para buscar...";
               }

               if ("ui.themes.text".equals(key)) {
                  return "Filtrar temas por color";
               }

               if ("ui.language.text".equals(key)) {
                  return "Seleccionar idioma";
               }
               break;
            case SV_SE:
               if ("category.search".equals(key)) {
                  return "Sök";
               }

               if ("category.combat".equals(key)) {
                  return "Strid";
               }

               if ("category.movement".equals(key)) {
                  return "Rörelse";
               }

               if ("category.player".equals(key)) {
                  return "Spelare";
               }

               if ("category.render".equals(key)) {
                  return "Visuellt";
               }

               if ("category.exploit".equals(key)) {
                  return "Exploit";
               }

               if ("category.ghost".equals(key)) {
                  return "Ghost";
               }

               if ("category.script".equals(key)) {
                  return "Skript";
               }

               if ("category.themes".equals(key)) {
                  return "Teman";
               }

               if ("category.language".equals(key)) {
                  return "Språk";
               }
               break;
            case PL_PL:
               if ("category.search".equals(key)) {
                  return "Szukaj";
               }

               if ("category.combat".equals(key)) {
                  return "Walka";
               }

               if ("category.movement".equals(key)) {
                  return "Ruch";
               }

               if ("category.player".equals(key)) {
                  return "Gracz";
               }

               if ("category.render".equals(key)) {
                  return "Wygląd";
               }

               if ("category.exploit".equals(key)) {
                  return "Exploit";
               }

               if ("category.ghost".equals(key)) {
                  return "Duch";
               }

               if ("category.script".equals(key)) {
                  return "Skrypty";
               }

               if ("category.themes".equals(key)) {
                  return "Motywy";
               }

               if ("category.language".equals(key)) {
                  return "Język";
               }
               break;
            case TR_TR:
               if ("category.search".equals(key)) {
                  return "Arama";
               }

               if ("category.combat".equals(key)) {
                  return "Dövüş";
               }

               if ("category.movement".equals(key)) {
                  return "Hareket";
               }

               if ("category.player".equals(key)) {
                  return "Oyuncu";
               }

               if ("category.render".equals(key)) {
                  return "Görünüm";
               }

               if ("category.exploit".equals(key)) {
                  return "Açıklar";
               }

               if ("category.ghost".equals(key)) {
                  return "Hayalet";
               }

               if ("category.config".equals(key)) {
                  return "Profiller";
               }

               if ("category.script".equals(key)) {
                  return "Betikler";
               }

               if ("category.themes".equals(key)) {
                  return "Temalar";
               }

               if ("category.language".equals(key)) {
                  return "Dil";
               }

               if ("category.gui".equals(key)) {
                  return "Arayüz";
               }

               if ("ui.search.text".equals(key)) {
                  return "Aramak için yazın...";
               }

               if ("ui.themes.text".equals(key)) {
                  return "Temaları süzmek için bir renge tıklayın";
               }

               if ("ui.language.text".equals(key)) {
                  return "Bir dil seçin";
               }

               if ("ui.targethud.name".equals(key)) {
                  return "Ad:";
               }
               break;
            case RU_RU:
               if ("category.search".equals(key)) {
                  return "Search";
               }

               if ("category.combat".equals(key)) {
                  return "Combat";
               }

               if ("category.movement".equals(key)) {
                  return "Movement";
               }

               if ("category.player".equals(key)) {
                  return "Player";
               }

               if ("category.render".equals(key)) {
                  return "Render";
               }

               if ("category.exploit".equals(key)) {
                  return "Exploit";
               }

               if ("category.ghost".equals(key)) {
                  return "Ghost";
               }

               if ("category.script".equals(key)) {
                  return "Scripts";
               }

               if ("category.themes".equals(key)) {
                  return "Themes";
               }

               if ("category.language".equals(key)) {
                  return "Language";
               }
               break;
            case ZH_ZH:
               if ("category.search".equals(key)) {
                  return "Search";
               }

               if ("category.combat".equals(key)) {
                  return "Combat";
               }

               if ("category.movement".equals(key)) {
                  return "Movement";
               }

               if ("category.player".equals(key)) {
                  return "Player";
               }

               if ("category.render".equals(key)) {
                  return "Render";
               }

               if ("category.exploit".equals(key)) {
                  return "Exploit";
               }

               if ("category.ghost".equals(key)) {
                  return "Ghost";
               }

               if ("category.script".equals(key)) {
                  return "Scripts";
               }

               if ("category.themes".equals(key)) {
                  return "Themes";
               }

               if ("category.language".equals(key)) {
                  return "Language";
               }
         }

         if ("category.search".equals(key)) {
            return "Search";
         } else if ("category.combat".equals(key)) {
            return "Combat";
         } else if ("category.movement".equals(key)) {
            return "Movement";
         } else if ("category.player".equals(key)) {
            return "Player";
         } else if ("category.render".equals(key)) {
            return "Render";
         } else if ("category.exploit".equals(key)) {
            return "Exploit";
         } else if ("category.ghost".equals(key)) {
            return "Ghost";
         } else if ("category.config".equals(key)) {
            return "CaS";
         } else if ("category.gui".equals(key)) {
            return "GUI";
         } else if ("category.script".equals(key)) {
            return "Scripts";
         } else if ("category.themes".equals(key)) {
            return "Themes";
         } else if ("category.language".equals(key)) {
            return "Language";
         } else if ("ui.search.text".equals(key)) {
            return "Type to search...";
         } else if ("ui.themes.text".equals(key)) {
            return "Click a color to filter themes";
         } else if ("ui.language.text".equals(key)) {
            return "Select a language";
         } else {
            return "ui.targethud.name".equals(key) ? "Name:" : key;
         }
      }

      static String moduleDescription(Module mod) {
         if (mod == null) {
            return "";
         }

         String exact = MODULE_DESCRIPTIONS.get(mod.getName());
         if (exact != null) {
            return exact;
         }

         if (mod.moduleCategory() == category.scripts) {
            return "Custom Raven script module";
         }

         for (Setting s : mod.getSettings()) {
            if (s instanceof DescriptionSetting) {
               String d = s.getName();
               if (d != null && !d.trim().isEmpty()) {
                  return d;
               }
            }
         }

         return "Enhances " + mod.moduleCategory().name() + " capabilities";
      }

      static {
         MODULE_DESCRIPTIONS.put("ClickGUI", "Allows you to toggle modules and change their settings");
         MODULE_DESCRIPTIONS.put("Interface", "Displays information about the client");
         MODULE_DESCRIPTIONS.put("Target Info", "Displays information about your current target");
         MODULE_DESCRIPTIONS.put("FPS Counter", "Displays your frames per second");
         MODULE_DESCRIPTIONS.put("BPS Counter", "Displays your blocks per second");
         MODULE_DESCRIPTIONS.put("AimAssist", "Smoothly assists your aim towards nearby targets");
         MODULE_DESCRIPTIONS.put("AntiKnockback", "Modifies or cancels incoming knockback velocity");
         MODULE_DESCRIPTIONS.put("Velocity", "Reduces or modifies velocity taken from attacks");
         MODULE_DESCRIPTIONS.put("AutoClicker", "Automatically clicks when holding the mouse button");
         MODULE_DESCRIPTIONS.put("AutoWeapon", "Automatically switches to the strongest weapon");
         MODULE_DESCRIPTIONS.put("Autoblock", "Automatically blocks with your sword during combat");
         MODULE_DESCRIPTIONS.put("ClickAssist", "Adds extra clicks to increase your CPS");
         MODULE_DESCRIPTIONS.put("HitBox", "Expands entity hitboxes for easier hits");
         MODULE_DESCRIPTIONS.put("HitSelect", "Times attacks for optimal combo trades");
         MODULE_DESCRIPTIONS.put("JumpReset", "Jumps upon taking damage to reduce knockback");
         MODULE_DESCRIPTIONS.put("KBDisplacement", "Adjusts knockback displacement vectors");
         MODULE_DESCRIPTIONS.put("KillAura", "Automatically attacks nearby entities");
         MODULE_DESCRIPTIONS.put("KnockbackDelay", "Delays incoming velocity packets");
         MODULE_DESCRIPTIONS.put("Piercing", "Allows attacks through certain obstacles");
         MODULE_DESCRIPTIONS.put("RawInput", "Uses raw mouse input bypassing OS acceleration");
         MODULE_DESCRIPTIONS.put("Reach", "Increases your attack reach distance");
         MODULE_DESCRIPTIONS.put("Reduce", "Reduces sprint slowdown when attacking");
         MODULE_DESCRIPTIONS.put("RodAimbot", "Automatically aims fishing rod throws at targets");
         MODULE_DESCRIPTIONS.put("TPAura", "Teleports to attack distant targets");
         MODULE_DESCRIPTIONS.put("WTap", "Automatically resets sprint to deal more knockback");
         MODULE_DESCRIPTIONS.put("BHop", "Increases movement speed by bunny hopping");
         MODULE_DESCRIPTIONS.put("Boost", "Temporarily boosts your movement speed");
         MODULE_DESCRIPTIONS.put("Dolphin", "Propels you faster while swimming in water");
         MODULE_DESCRIPTIONS.put("Fly", "Grants the ability to fly in survival mode");
         MODULE_DESCRIPTIONS.put("InstantStop", "Stops horizontal momentum instantly");
         MODULE_DESCRIPTIONS.put("InvMove", "Allows movement while inventory screens are open");
         MODULE_DESCRIPTIONS.put("KeepSprint", "Prevents losing sprint when hitting players");
         MODULE_DESCRIPTIONS.put("LongJump", "Allows you to jump much further than normal");
         MODULE_DESCRIPTIONS.put("MovementFix", "Corrects movement direction to match server rotations");
         MODULE_DESCRIPTIONS.put("NoSlow", "Prevents slowdown when using items or blocking");
         MODULE_DESCRIPTIONS.put("NullMove", "Cancels opposing movement key inputs");
         MODULE_DESCRIPTIONS.put("Speed", "Increases your ground and air movement speed");
         MODULE_DESCRIPTIONS.put("Sprint", "Automatically sprints when moving forward");
         MODULE_DESCRIPTIONS.put("Stasis", "Freezes your player position in mid-air");
         MODULE_DESCRIPTIONS.put("StopMotion", "Halts player motion when toggled");
         MODULE_DESCRIPTIONS.put("Teleport", "Teleports you to targeted block positions");
         MODULE_DESCRIPTIONS.put("Timer", "Changes the client game tick speed");
         MODULE_DESCRIPTIONS.put("VClip", "Clips vertically through blocks");
         MODULE_DESCRIPTIONS.put("AntiAFK", "Prevents getting kicked for inactivity");
         MODULE_DESCRIPTIONS.put("AntiFireball", "Automatically deflects incoming fireballs");
         MODULE_DESCRIPTIONS.put("AutoJump", "Automatically jumps at block edges");
         MODULE_DESCRIPTIONS.put("AutoShop", "Quickly purchases items in BedWars shops");
         MODULE_DESCRIPTIONS.put("AutoSwap", "Automatically swaps hotbar items");
         MODULE_DESCRIPTIONS.put("AutoTool", "Selects the best tool when mining blocks");
         MODULE_DESCRIPTIONS.put("BedAura", "Automatically breaks nearby enemy beds");
         MODULE_DESCRIPTIONS.put("BedDefender", "Automatically places defense blocks around your bed");
         MODULE_DESCRIPTIONS.put("BlockIn", "Automatically surrounds yourself with blocks");
         MODULE_DESCRIPTIONS.put("BlockLadder", "Places ladders or blocks to clutch");
         MODULE_DESCRIPTIONS.put("BridgeAssist", "Assists with speedbridging at block edges");
         MODULE_DESCRIPTIONS.put("Clutch", "Automatically places blocks beneath you when falling");
         MODULE_DESCRIPTIONS.put("DelayRemover", "Removes the 1.8 left-click miss penalty delay");
         MODULE_DESCRIPTIONS.put("FastMine", "Speeds up block breaking");
         MODULE_DESCRIPTIONS.put("FastPlace", "Reduces right-click block placement delay");
         MODULE_DESCRIPTIONS.put("Freecam", "Detaches the camera to fly freely around");
         MODULE_DESCRIPTIONS.put("GhostHand", "Interacts with containers through walls");
         MODULE_DESCRIPTIONS.put("HideWindow", "Hides or repositions container windows");
         MODULE_DESCRIPTIONS.put("Inventory", "Manages, sorts and cleans your inventory");
         MODULE_DESCRIPTIONS.put("NoFall", "Prevents or reduces fall damage");
         MODULE_DESCRIPTIONS.put("NoRotate", "Prevents server packets from forcing head rotations");
         MODULE_DESCRIPTIONS.put("SafeWalk", "Prevents walking off the edges of blocks");
         MODULE_DESCRIPTIONS.put("Scaffold", "Automatically places blocks beneath your feet");
         MODULE_DESCRIPTIONS.put("WaterBucket", "Automatically MLGs with a water bucket");
         MODULE_DESCRIPTIONS.put("AntiBot", "Filters out anticheat bots from combat modules");
         MODULE_DESCRIPTIONS.put("Weather", "Customizes world time and weather conditions");
         MODULE_DESCRIPTIONS.put("Backtrack", "Allows hitting opponents at their previous positions");
         MODULE_DESCRIPTIONS.put("Blink", "Chokes outgoing packets to simulate lag");
         MODULE_DESCRIPTIONS.put("FakeLag", "Periodically delays packets to confuse opponents");
         MODULE_DESCRIPTIONS.put("LagRange", "Holds packets to gain a range advantage");
         MODULE_DESCRIPTIONS.put("HUD", "Renders the default Raven module list");
         MODULE_DESCRIPTIONS.put("Notifications", "Displays module toggle notifications");
         MODULE_DESCRIPTIONS.put("PotionHUD", "Displays active potion effects on screen");
         MODULE_DESCRIPTIONS.put("TargetHUD", "Displays combat target health and information");
         MODULE_DESCRIPTIONS.put("Nametags", "Renders enhanced nametags above players");
         MODULE_DESCRIPTIONS.put("PlayerESP", "Highlights players through walls");
         MODULE_DESCRIPTIONS.put("ChestESP", "Highlights storage containers through walls");
         MODULE_DESCRIPTIONS.put("BedESP", "Highlights beds through walls");
         MODULE_DESCRIPTIONS.put("BlockESP", "Highlights selected blocks through walls");
         MODULE_DESCRIPTIONS.put("ItemESP", "Highlights dropped items on the ground");
         MODULE_DESCRIPTIONS.put("MobESP", "Highlights mobs and creatures");
         MODULE_DESCRIPTIONS.put("Chams", "Renders entities through walls with flat shading");
         MODULE_DESCRIPTIONS.put("Tracers", "Draws lines towards nearby players");
         MODULE_DESCRIPTIONS.put("Trajectories", "Predicts projectile flight paths");
         MODULE_DESCRIPTIONS.put("Xray", "Makes non-ore blocks transparent");
         MODULE_DESCRIPTIONS.put("Freelook", "Allows 360-degree camera rotation without turning");
         MODULE_DESCRIPTIONS.put("Gui", "Opens the standard Raven ClickGUI");
         MODULE_DESCRIPTIONS.put("Settings", "Global client configuration options");
      }
   }

   static final class ModBindComp extends RisePresentation.ValueComp {
      boolean listening = false;

      ModBindComp(Module mod) {
         super(mod, null, null, false);
      }

      @Override
      boolean isVisibleNow() {
         return this.ownerModule != null && !(this.ownerModule instanceof RisePresentation.RiseClickGuiModule);
      }

      @Override
      void render(RisePresentation.Vec2d pos, int mouseX, int mouseY, float partialTicks) {
         this.position = pos;
         String prefix = "Keybind:";
         int col = RisePresentation.Palette.rgbWithAlpha(RisePresentation.Palette.TEXT_SUB, Math.min(this.alpha, RisePresentation.Palette.TEXT_SUB.getAlpha()));
         RisePresentation.RiseFont.F16.draw(prefix, pos.x, pos.y, col);
         String keyStr = this.listening ? "[Press a key...]" : RisePresentation.KeyNameUtil.nameOf(this.ownerModule.getKeycode());
         int valCol = this.listening ? RisePresentation.Palette.rgbWithAlpha(RisePresentation.activeTheme.firstColor(), this.alpha) : col;
         RisePresentation.RiseFont.F16.draw(keyStr, pos.x + RisePresentation.RiseFont.F16.width(prefix) + 3.0, pos.y, valCol);
      }

      @Override
      boolean mouseClicked(int mouseX, int mouseY, int button) {
         if (this.position == null) {
            return false;
         }

         if (this.listening) {
            if (button >= 2) {
               this.ownerModule.setBind(1000 + button);
               this.listening = false;
               RisePresentation.keyToggleCooldown.reset();
               return true;
            }

            if (button == 1) {
               this.ownerModule.setBind(0);
               this.listening = false;
               return true;
            }
         }

         if (button == 0 && RisePresentation.DrawUtil.hovered(this.position.x, this.position.y - 3.5, 265.0, this.height, mouseX, mouseY)) {
            this.listening = !this.listening;
            return true;
         } else {
            return false;
         }
      }

      @Override
      void keyTyped(char typedChar, int keyCode) {
         if (this.listening) {
            if (keyCode == 1 || keyCode == 14 || keyCode == 211) {
               this.ownerModule.setBind(0);
            } else if (keyCode > 0) {
               this.ownerModule.setBind(keyCode);
            }

            this.listening = false;
            RisePresentation.keyToggleCooldown.reset();
         }
      }

      @Override
      boolean hasFocusedText() {
         return this.listening;
      }

      @Override
      boolean unfocusText() {
         if (this.listening) {
            this.ownerModule.setBind(0);
            this.listening = false;
            return true;
         } else {
            return false;
         }
      }
   }

   static final class ModCard {
      final Module mod;
      final RisePresentation.Vec2f size = new RisePresentation.Vec2f(283.0F, 38.0F);
      boolean expanded = false;
      final List<RisePresentation.ValueComp> valueComps = new ArrayList<>();
      RisePresentation.Vec2d pos;
      final RisePresentation.Animation hoverAnim = new RisePresentation.Animation(RisePresentation.Easing.LINEAR, 50L);
      final RisePresentation.Animation expandAnim = new RisePresentation.Animation(RisePresentation.Easing.LINEAR, 200L);
      final RisePresentation.Animation valueAlphaAnim = new RisePresentation.Animation(RisePresentation.Easing.LINEAR, 5000L);
      boolean holdingPress = false;

      ModCard(Module mod) {
         this.mod = mod;
         this.expandAnim.setValue(38.0);
         this.valueAlphaAnim.setValue(0.0);
         this.rebuildValueComps();
      }

      void rebuildValueComps() {
         this.valueComps.clear();
         if (this.mod != null && this.mod.getSettings() != null) {
            for (Setting s : this.mod.getSettings()) {
               if (s != null && !(s instanceof DescriptionSetting)) {
                  boolean cond = isConditionalRiseSetting(this.mod, s);
                  if (s instanceof GroupSetting) {
                     this.valueComps.add(new RisePresentation.GroupComp(this.mod, (GroupSetting)s));
                  } else if (s instanceof ButtonSetting bs) {
                     this.valueComps.add(new RisePresentation.BoolComp(this.mod, bs, bs.group, cond));
                  } else if (s instanceof SliderSetting ss) {
                     if (ss.isString) {
                        this.valueComps.add(new RisePresentation.ModeComp(this.mod, ss, ss.groupSetting, cond));
                     } else {
                        this.valueComps.add(new RisePresentation.SliderComp(this.mod, ss, ss.groupSetting, cond));
                     }
                  } else if (s instanceof ColorSetting cs) {
                     this.valueComps.add(new RisePresentation.ColorComp(this.mod, cs, cs.groupSetting, cond));
                  } else if (s instanceof TextSetting ts) {
                     this.valueComps.add(new RisePresentation.TextComp(this.mod, ts, ts.group, cond));
                  } else if (s instanceof KeySetting ks) {
                     this.valueComps.add(new RisePresentation.KeyComp(this.mod, ks, ks.group, cond));
                  }
               }
            }

            if (!(this.mod instanceof RisePresentation.RiseClickGuiModule)) {
               this.valueComps.add(new RisePresentation.ModBindComp(this.mod));
            }
         }
      }

      private static boolean isConditionalRiseSetting(Module m, Setting s) {
         return !(m instanceof RisePresentation.RiseInterfaceModule im)
            ? false
            : s == im.modernColorMode
               || s == im.modernFont
               || s == im.modernCustomFont
               || s == im.modernShaderEffect
               || s == im.modernDropShadow
               || s == im.modernSidebar
               || s == im.modernParticlesOnKill
               || s == im.modernBackground
               || s == im.modernClientName
               || s == im.classicColorMode
               || s == im.classicAlignment
               || s == im.classicSidebar
               || s == im.classicBackground
               || s == im.classicShowFps
               || s == im.classicShowTime
               || s == im.classicShowPing
               || s == im.classicShowCoords
               || s == im.classicClientName
               || s == im.creidaFont
               || s == im.blurRadius
               || s == im.blurCompression
               || s == im.bloomRadius
               || s == im.bloomCompression
               || s == im.backgroundAlpha;
      }

      void syncSliders() {
         for (int i = 0; i < this.valueComps.size(); i++) {
            RisePresentation.ValueComp vc = this.valueComps.get(i);
            if (vc instanceof RisePresentation.SliderComp) {
               ((RisePresentation.SliderComp)vc).syncFromSetting();
            }
         }
      }

      void render(RisePresentation.Vec2d cardPos, int mouseX, int mouseY, float partialTicks, boolean showCategorySuffix) {
         this.pos = cardPos;
         float totalH = 38.0F;
         boolean onScreen = cardPos != null
            && RisePresentation.modernGui != null
            && !(cardPos.y + this.size.y < RisePresentation.modernGui.position.y)
            && !(cardPos.y > RisePresentation.modernGui.position.y + RisePresentation.modernGui.size.y);
         if (this.expanded || !this.expandAnim.finished) {
            this.mod.guiUpdate();
         }

         if (onScreen) {
            RisePresentation.DrawUtil.roundedRect(cardPos.x, cardPos.y, this.size.x, this.size.y, 6.0, RisePresentation.Palette.CARD_BG);
            Color baseText = RisePresentation.Palette.withAlpha(RisePresentation.Palette.TEXT_BRIGHT, this.mod.isEnabled() ? 255 : 200);
            boolean hov = RisePresentation.DrawUtil.hovered(cardPos.x, cardPos.y, this.size.x, this.size.y, mouseX, mouseY);
            this.hoverAnim.run(hov ? (this.holdingPress ? 35.0 : 20.0) : 0.0);
            int hovAlpha = RisePresentation.clampInt((int)this.hoverAnim.value, 0, 255);
            if (hovAlpha > 0) {
               RisePresentation.DrawUtil.roundedRect(cardPos.x, cardPos.y, this.size.x, this.size.y, 6.0, new Color(0, 0, 0, hovAlpha));
            }

            String modName = this.mod.getName();
            if (showCategorySuffix) {
               String catLabel = "(" + RisePresentation.SidebarCategory.fromModule(this.mod).displayName() + ")";
               RisePresentation.RiseFont.F15
                  .draw(
                     catLabel,
                     cardPos.x + RisePresentation.RiseFont.F20.width(modName) + 10.0,
                     cardPos.y + 10.0,
                     RisePresentation.Palette.rgbWithAlpha(baseText, 64)
                  );
            }

            if (RisePresentation.bindingTargetCard == this) {
               RisePresentation.RiseFont.F13
                  .drawRight("[Press key...]", cardPos.x + this.size.x - 7.0, cardPos.y + 10.0, RisePresentation.activeTheme.firstColor().getRGB());
            } else if (this.mod.getKeycode() > 0) {
               String bindLabel = "[" + RisePresentation.KeyNameUtil.nameOf(this.mod.getKeycode()) + "]";
               RisePresentation.RiseFont.F13
                  .drawRight(bindLabel, cardPos.x + this.size.x - 7.0, cardPos.y + 10.0, RisePresentation.Palette.rgbWithAlpha(baseText, 55));
            }

            int titleCol = this.mod.isEnabled() ? RisePresentation.activeTheme.accentAt(0.0, cardPos.y / 5.0).getRGB() : baseText.getRGB();
            RisePresentation.RiseFont.F20.draw(modName, cardPos.x + 6.0, cardPos.y + 8.0, titleCol);
            RisePresentation.RiseFont.F15
               .draw(RisePresentation.Loc.moduleDescription(this.mod), cardPos.x + 6.0, cardPos.y + 25.0, RisePresentation.Palette.rgbWithAlpha(baseText, 70));
            this.size.x = 283.0F;
         }

         if (!this.expandAnim.finished || this.expanded) {
            for (int i = 0; i < this.valueComps.size(); i++) {
               RisePresentation.ValueComp vc = this.valueComps.get(i);
               if (vc.isVisibleNow()) {
                  int baseAlpha = vc.position == null ? 0 : (vc.position.y < cardPos.y + this.expandAnim.value + 15.0 ? (int)this.valueAlphaAnim.value : 0);
                  vc.alpha = vc.isIndented() ? Math.max(baseAlpha - 40, 0) : RisePresentation.clampInt(baseAlpha, 0, 255);
                  if (onScreen) {
                     double indent = vc.isIndented() ? 10.0 : 0.0;
                     vc.render(new RisePresentation.Vec2d(cardPos.x + 6.0 + indent, cardPos.y + totalH + 1.0), mouseX, mouseY, partialTicks);
                  }

                  totalH += (float)vc.height;
               }
            }

            totalH--;
         }

         this.expandAnim.setDuration(Math.max(1L, Math.min((long)totalH * 3L, 450L)));
         this.expandAnim.setEasing(RisePresentation.Easing.EASE_OUT_EXPO);
         this.expandAnim.run(this.expanded ? totalH : 38.0);
         this.size.y = (float)this.expandAnim.value;
         this.valueAlphaAnim.setDuration(Math.max(1L, this.expanded ? this.expandAnim.duration / 2L : this.expandAnim.duration / 3L));
         this.valueAlphaAnim.run(this.expanded ? 255.0 : 0.0);
      }

      void mouseClicked(int mouseX, int mouseY, int button) {
         if (this.pos != null && RisePresentation.modernGui != null) {
            if (!(this.pos.y + this.size.y < RisePresentation.modernGui.position.y)
               && !(this.pos.y > RisePresentation.modernGui.position.y + RisePresentation.modernGui.size.y)) {
               boolean inGui = RisePresentation.DrawUtil.hovered(
                  RisePresentation.modernGui.position.x,
                  RisePresentation.modernGui.position.y,
                  RisePresentation.modernGui.size.x,
                  RisePresentation.modernGui.size.y,
                  mouseX,
                  mouseY
               );
               boolean inHeader = RisePresentation.DrawUtil.hovered(this.pos.x, this.pos.y, this.size.x, 35.0, mouseX, mouseY);
               if (inHeader) {
                  this.holdingPress = true;
                  if (button == 0 && inGui) {
                     this.mod.toggle();
                     return;
                  }

                  if (button == 1) {
                     this.mod.guiUpdate();
                     boolean hasAnyVisible = false;

                     for (int i = 0; i < this.valueComps.size(); i++) {
                        if (this.valueComps.get(i).isVisibleNow()) {
                           hasAnyVisible = true;
                           break;
                        }
                     }

                     if (hasAnyVisible) {
                        this.expanded = !this.expanded;

                        for (int i = 0; i < this.valueComps.size(); i++) {
                           RisePresentation.ValueComp vc = this.valueComps.get(i);
                           if (vc instanceof RisePresentation.SliderComp) {
                              ((RisePresentation.SliderComp)vc).dragging = false;
                           }
                        }
                     }

                     return;
                  }

                  if (button == 2 && inGui) {
                     RisePresentation.bindingTargetCard = RisePresentation.bindingTargetCard == this ? null : this;
                     return;
                  }
               }

               if (this.expanded) {
                  for (int i = 0; i < this.valueComps.size(); i++) {
                     RisePresentation.ValueComp vc = this.valueComps.get(i);
                     if (vc.isVisibleNow() && vc.mouseClicked(mouseX, mouseY, button)) {
                        break;
                     }
                  }
               }
            }
         }
      }

      void mouseReleased() {
         this.holdingPress = false;
         if (this.expanded) {
            for (int i = 0; i < this.valueComps.size(); i++) {
               this.valueComps.get(i).mouseReleased();
            }
         }
      }

      void renderBloom() {
         if (this.pos != null && RisePresentation.modernGui != null) {
            if (!(this.pos.y + this.size.y < RisePresentation.modernGui.position.y)
               && !(this.pos.y > RisePresentation.modernGui.position.y + RisePresentation.modernGui.size.y)) {
               if (!this.expandAnim.finished || this.expanded) {
                  for (int i = 0; i < this.valueComps.size(); i++) {
                     RisePresentation.ValueComp vc = this.valueComps.get(i);
                     if (vc.isVisibleNow()) {
                        vc.renderBloom();
                     }
                  }
               }
            }
         }
      }

      void keyTyped(char typedChar, int keyCode) {
         if (this.pos != null && RisePresentation.modernGui != null) {
            if (this.expanded) {
               for (int i = 0; i < this.valueComps.size(); i++) {
                  RisePresentation.ValueComp vc = this.valueComps.get(i);
                  if (vc.isVisibleNow()) {
                     vc.keyTyped(typedChar, keyCode);
                  }
               }
            }
         }
      }

      boolean hasFocusedText() {
         if (!this.expanded) {
            return false;
         }

         for (int i = 0; i < this.valueComps.size(); i++) {
            RisePresentation.ValueComp vc = this.valueComps.get(i);
            if (vc.isVisibleNow() && vc.hasFocusedText()) {
               return true;
            }
         }

         return false;
      }

      boolean unfocusText() {
         boolean any = false;

         for (int i = 0; i < this.valueComps.size(); i++) {
            if (this.valueComps.get(i).unfocusText()) {
               any = true;
            }
         }

         return any;
      }
   }

   static final class ModeComp extends RisePresentation.ValueComp {
      private final SliderSetting modeSetting;

      ModeComp(Module mod, SliderSetting ss, GroupSetting group, boolean conditional) {
         super(mod, ss, group, conditional);
         this.modeSetting = ss;
      }

      @Override
      void render(RisePresentation.Vec2d pos, int mouseX, int mouseY, float partialTicks) {
         this.position = pos;
         String prefix = this.modeSetting.getName() + ":";
         int textAlpha = Math.min(this.alpha, RisePresentation.Palette.TEXT_SUB.getAlpha());
         int col = RisePresentation.Palette.rgbWithAlpha(RisePresentation.Palette.TEXT_SUB, textAlpha);
         RisePresentation.RiseFont.F16.draw(prefix, pos.x, pos.y, col);
         String[] opts = this.modeSetting.getOptions();
         String current = "";
         if (opts != null && opts.length > 0) {
            int idx = RisePresentation.clampInt((int)Math.round(this.modeSetting.getInput()), 0, opts.length - 1);
            current = opts[idx];
         }

         RisePresentation.RiseFont.F16.draw(current, pos.x + RisePresentation.RiseFont.F16.width(prefix) + 2.0, pos.y, col);
      }

      @Override
      boolean mouseClicked(int mouseX, int mouseY, int button) {
         if (this.position != null && (button == 0 || button == 1)) {
            String[] opts = this.modeSetting.getOptions();
            if (opts != null && opts.length != 0) {
               if (RisePresentation.DrawUtil.hovered(this.position.x, this.position.y - 3.5, 265.0, this.height, mouseX, mouseY)) {
                  int cur = RisePresentation.clampInt((int)Math.round(this.modeSetting.getInput()), 0, opts.length - 1);
                  int next;
                  if (button == 0) {
                     next = cur + 1 >= opts.length ? 0 : cur + 1;
                  } else {
                     next = cur - 1 < 0 ? opts.length - 1 : cur - 1;
                  }

                  this.modeSetting.setValueWithEvent(next);
                  this.ownerModule.guiUpdate();
                  return true;
               } else {
                  return false;
               }
            } else {
               return false;
            }
         } else {
            return false;
         }
      }
   }

   static final class ModernGui {
      final RisePresentation.Vec2f position = new RisePresentation.Vec2f(-1.0F, -1.0F);
      final RisePresentation.Vec2f size = new RisePresentation.Vec2f(400.0F, 300.0F);
      final RisePresentation.Sidebar sidebar = new RisePresentation.Sidebar();
      final Map<RisePresentation.SidebarCategory, RisePresentation.GuiPage> pages = new HashMap<>();
      final List<RisePresentation.ModCard> allCards = new ArrayList<>();
      RisePresentation.SidebarCategory currentCategory = RisePresentation.SidebarCategory.SEARCH;
      RisePresentation.GuiPage currentPage;
      RisePresentation.GuiPage previousPage;
      RisePresentation.GuiPage renderedPage;
      float dragOffsetX = 0.0F;
      float dragOffsetY = 0.0F;
      boolean dragging = false;
      double scaleValue = 0.0;
      double opacityValue = 0.0;
      int rounding = 12;
      RisePresentation.Vec2d scaleOffset = new RisePresentation.Vec2d(0.0, 0.0);
      boolean closingRenderActive = false;
      final RisePresentation.Animation scaleAnim = new RisePresentation.Animation(RisePresentation.Easing.EASE_IN_EXPO, 300L);
      final RisePresentation.Animation opacityAnim = new RisePresentation.Animation(RisePresentation.Easing.EASE_IN_EXPO, 300L);
      long pageSwitchTimeMs = 0L;

      ModernGui() {
         RisePresentation.SearchPage sp = new RisePresentation.SearchPage();
         this.pages.put(RisePresentation.SidebarCategory.SEARCH, sp);
         this.pages.put(RisePresentation.SidebarCategory.COMBAT, new RisePresentation.CategoryPage(RisePresentation.SidebarCategory.COMBAT));
         this.pages.put(RisePresentation.SidebarCategory.MOVEMENT, new RisePresentation.CategoryPage(RisePresentation.SidebarCategory.MOVEMENT));
         this.pages.put(RisePresentation.SidebarCategory.PLAYER, new RisePresentation.CategoryPage(RisePresentation.SidebarCategory.PLAYER));
         this.pages.put(RisePresentation.SidebarCategory.RENDER, new RisePresentation.CategoryPage(RisePresentation.SidebarCategory.RENDER));
         this.pages.put(RisePresentation.SidebarCategory.EXPLOIT, new RisePresentation.CategoryPage(RisePresentation.SidebarCategory.EXPLOIT));
         this.pages.put(RisePresentation.SidebarCategory.GHOST, new RisePresentation.CategoryPage(RisePresentation.SidebarCategory.GHOST));
         this.pages.put(RisePresentation.SidebarCategory.CONFIGS, new RisePresentation.ConfigsPage());
         this.pages.put(RisePresentation.SidebarCategory.SCRIPTS, new RisePresentation.ScriptsPage());
         this.pages.put(RisePresentation.SidebarCategory.THEMES, new RisePresentation.ThemesPage());
         this.pages.put(RisePresentation.SidebarCategory.LANGUAGE, new RisePresentation.LanguagePage());
         this.pages.put(RisePresentation.SidebarCategory.GUI, new RisePresentation.CategoryPage(RisePresentation.SidebarCategory.GUI));
         this.currentPage = sp;
         this.previousPage = sp;
         this.renderedPage = sp;
      }

      void rebuildModuleComponents() {
         this.allCards.clear();
         List<Module> mods = RisePresentation.getAllClientModules();
         Collections.sort(mods, new Comparator<Module>() {
            public int compare(Module a, Module b) {
               return a.getName().compareToIgnoreCase(b.getName());
            }
         });

         for (int i = 0; i < mods.size(); i++) {
            this.allCards.add(new RisePresentation.ModCard(mods.get(i)));
         }

         if (this.currentPage != null) {
            this.currentPage.onOpen();
         }
      }

      void initGui() {
         if (this.allCards.isEmpty()) {
            this.rebuildModuleComponents();
         }

         this.rounding = 12;
         this.closingRenderActive = false;
         this.scaleAnim.reset();
         this.scaleAnim.setValue(0.0);
         this.opacityAnim.reset();
         this.opacityAnim.setValue(0.0);
         int[] disp = client.getDisplaySize();
         float sw = disp[0];
         float sh = disp[1];
         if (this.position.x < 0.0F && this.position.y < 0.0F) {
            try {
               String sx = RisePresentation.config.get("rise_gui_x");
               String sy = RisePresentation.config.get("rise_gui_y");
               if (sx != null && sy != null) {
                  this.position.x = Float.parseFloat(sx.trim());
                  this.position.y = Float.parseFloat(sy.trim());
               }
            } catch (Exception exception) {
            }
         }

         if (this.position.x < 0.0F || this.position.y < 0.0F || this.position.x + this.size.x > sw || this.position.y + this.size.y > sh) {
            this.position.x = sw / 2.0F - this.size.x / 2.0F;
            this.position.y = sh / 2.0F - this.size.y / 2.0F;
         }

         this.previousPage = this.currentPage;
         this.pageSwitchTimeMs = client.time() - 1000L;
         this.currentPage.onOpen();

         for (int i = 0; i < this.allCards.size(); i++) {
            this.allCards.get(i).syncSliders();
         }
      }

      void onGuiClosed() {
         this.dragging = false;

         for (int i = 0; i < this.allCards.size(); i++) {
            this.allCards.get(i).mouseReleased();
         }
      }

      void switchCategory(RisePresentation.SidebarCategory nextCat) {
         RisePresentation.GuiPage target = this.pages.get(nextCat);
         if (target != null && target != this.currentPage) {
            this.unfocusAnyText();
            this.previousPage = this.currentPage;
            this.currentCategory = nextCat;
            this.currentPage = target;
            this.currentPage.onOpen();
            this.pageSwitchTimeMs = client.time();
         }
      }

      void drawGui(int mouseX, int mouseY, float partialTicks, int wheel, boolean shadersOn) {
         this.renderInternal(mouseX, mouseY, partialTicks, wheel, true, shadersOn);
      }

      void renderClosingOverlay(int mouseX, int mouseY, float partialTicks) {
         boolean shadersOn = RisePresentation.interfaceModule != null && RisePresentation.interfaceModule.shaders.isToggled();
         this.renderInternal(mouseX, mouseY, partialTicks, 0, false, shadersOn);
      }

      private void renderInternal(final int mouseX, final int mouseY, final float partialTicks, final int wheel, final boolean openingOrOpen, boolean shadersOn) {
         this.size.set(400.0F, 300.0F);
         if (this.dragging && openingOrOpen) {
            if (this.currentPage instanceof RisePresentation.ThemesPage) {
               ((RisePresentation.ThemesPage)this.currentPage).snapPositionsImmediately();
            }

            this.position.x = mouseX + this.dragOffsetX;
            this.position.y = mouseY + this.dragOffsetY;
         }

         this.opacityAnim.setEasing(openingOrOpen ? RisePresentation.Easing.EASE_OUT_EXPO : RisePresentation.Easing.LINEAR);
         this.opacityAnim.setDuration(openingOrOpen ? 300L : 100L);
         this.opacityAnim.run(openingOrOpen ? 1.0 : 0.0);
         this.opacityValue = this.opacityAnim.value;
         this.scaleAnim.setEasing(openingOrOpen ? RisePresentation.Easing.EASE_OUT_EXPO : RisePresentation.Easing.LINEAR);
         this.scaleAnim.setDuration(openingOrOpen ? 300L : 100L);
         this.scaleAnim.run(openingOrOpen ? 1.0 : 0.0);
         this.scaleValue = this.scaleAnim.value;
         if (openingOrOpen && this.scaleValue == 0.0) {
            this.scaleValue = 0.01;
         }

         if (!openingOrOpen && this.scaleValue <= 0.005) {
            this.closingRenderActive = false;
            if (RisePresentation.clickGuiModule != null && RisePresentation.clickGuiModule.isEnabled()) {
               RisePresentation.clickGuiModule.setEnabled(false);
            }
         } else {
            this.scaleOffset = new RisePresentation.Vec2d(
               (this.position.x + this.size.x / 2.0F) * (1.0 - this.scaleValue), (this.position.y + this.size.y / 2.0F) * (1.0 - this.scaleValue)
            );
            long switchDuration = 200L;
            final long switchElapsed = Math.max(0L, client.time() - this.pageSwitchTimeMs);
            this.renderedPage = switchElapsed >= 200L ? this.currentPage : this.previousPage;
            if (shadersOn) {
               RisePresentation.ShaderPipeline.addBlur(new Runnable() {
                  @Override
                  public void run() {
                     double bx = ModernGui.this.position.x * ModernGui.this.scaleValue + ModernGui.this.scaleOffset.x;
                     double by = ModernGui.this.position.y * ModernGui.this.scaleValue + ModernGui.this.scaleOffset.y;
                     double bw = ModernGui.this.size.x * ModernGui.this.scaleValue;
                     double bh = ModernGui.this.size.y * ModernGui.this.scaleValue;
                     RisePresentation.DrawUtil.roundedRect(bx, by, bw, bh, ModernGui.this.rounding * ModernGui.this.scaleValue, Color.WHITE);
                  }
               });
               RisePresentation.ShaderPipeline.addBloom(new Runnable() {
                  @Override
                  public void run() {
                     gl.push();
                     if (ModernGui.this.scaleValue != 1.0) {
                        gl.translate(ModernGui.this.scaleOffset.x, ModernGui.this.scaleOffset.y, 0.0);
                        gl.scale((float)ModernGui.this.scaleValue, (float)ModernGui.this.scaleValue, 1.0F);
                     }

                     double sx = ModernGui.this.position.x * ModernGui.this.scaleValue + ModernGui.this.scaleOffset.x;
                     double sy = ModernGui.this.position.y * ModernGui.this.scaleValue + ModernGui.this.scaleOffset.y;
                     double sw = ModernGui.this.size.x * ModernGui.this.scaleValue;
                     double sh = (ModernGui.this.size.y - 4.0F) * ModernGui.this.scaleValue;
                     RisePresentation.DrawUtil.enableScissor(sx, sy, sw, sh);
                     if (ModernGui.this.renderedPage != null) {
                        ModernGui.this.renderedPage.renderBloom();
                     }

                     ModernGui.this.sidebar.renderBloom();
                     RisePresentation.DrawUtil.disableScissor();
                     gl.pop();
                  }
               });
            }

            RisePresentation.ShaderPipeline.addNormal(
               1,
               new Runnable() {
                  @Override
                  public void run() {
                     gl.push();
                     if (ModernGui.this.scaleValue != 1.0) {
                        gl.translate(ModernGui.this.scaleOffset.x, ModernGui.this.scaleOffset.y, 0.0);
                        gl.scale((float)ModernGui.this.scaleValue, (float)ModernGui.this.scaleValue, 1.0F);
                     }

                     if (ModernGui.this.scaleValue > 0.993) {
                        RisePresentation.DrawUtil.dropShadow(
                           18,
                           ModernGui.this.position.x,
                           ModernGui.this.position.y,
                           ModernGui.this.size.x,
                           ModernGui.this.size.y,
                           30.0,
                           ModernGui.this.rounding * 1.3
                        );
                     }

                     RisePresentation.DrawUtil.roundedRect(
                        ModernGui.this.position.x,
                        ModernGui.this.position.y,
                        ModernGui.this.size.x,
                        ModernGui.this.size.y,
                        ModernGui.this.rounding,
                        RisePresentation.Palette.BACK_MAIN
                     );
                     ModernGui.this.reapplyGuiScissor();
                     if (ModernGui.this.renderedPage != null) {
                        ModernGui.this.renderedPage.render(mouseX, mouseY, partialTicks, openingOrOpen ? wheel : 0);
                     }

                     if (switchElapsed <= 400L) {
                        float fadeProgress = switchElapsed < 200L ? 255.0F - (float)switchElapsed * 1.275F : (float)(switchElapsed - 200L) * 1.275F;
                        int overlayAlpha = 255 - RisePresentation.clampInt((int)fadeProgress, 0, 255);
                        if (overlayAlpha > 0) {
                           RisePresentation.DrawUtil.roundedRect(
                              ModernGui.this.position.x,
                              ModernGui.this.position.y,
                              ModernGui.this.size.x,
                              ModernGui.this.size.y,
                              ModernGui.this.rounding,
                              RisePresentation.Palette.withAlpha(RisePresentation.Palette.BACK_MAIN, overlayAlpha)
                           );
                        }
                     }

                     boolean collapsible = ModernGui.this.currentPage != null && ModernGui.this.currentPage.collapsibleSidebar();
                     ModernGui.this.sidebar.renderBackground(ModernGui.this.currentCategory, collapsible);
                     Color ambient = RisePresentation.Palette.withAlpha(RisePresentation.activeTheme.firstColor(), 1);

                     for (int i = 1; i <= 8; i++) {
                        double diameter = i * 50.0;
                        RisePresentation.DrawUtil.circle(
                           ModernGui.this.position.x + 100.0, ModernGui.this.position.y + ModernGui.this.size.y / 2.0F, diameter / 2.0, ambient
                        );
                     }

                     ModernGui.this.sidebar.renderItems(mouseX, mouseY, ModernGui.this.currentCategory, collapsible);
                     RisePresentation.DrawUtil.disableScissor();
                     gl.pop();
                  }
               }
            );
         }
      }

      void reapplyGuiScissor() {
         double sx = this.position.x * this.scaleValue + this.scaleOffset.x + 1.0;
         double sy = this.position.y * this.scaleValue + this.scaleOffset.y + 1.0;
         double sw = this.size.x * this.scaleValue - 2.0;
         double sh = this.size.y * this.scaleValue - 2.0;
         RisePresentation.DrawUtil.enableScissor(sx, sy, sw, sh);
      }

      void mouseClicked(int mouseX, int mouseY, int button) {
         if (button == 0 && RisePresentation.DrawUtil.hovered(this.position.x, this.position.y, this.size.x, 15.0, mouseX, mouseY)) {
            this.dragOffsetX = this.position.x - mouseX;
            this.dragOffsetY = this.position.y - mouseY;
            this.dragging = true;
         } else {
            if (RisePresentation.DrawUtil.hovered(this.position.x, this.position.y, this.size.x, this.size.y, mouseX, mouseY)) {
               this.sidebar.mouseClicked(mouseX, mouseY, button);
               if (this.currentPage != null) {
                  this.currentPage.mouseClicked(mouseX, mouseY, button);
               }
            } else {
               this.unfocusAnyText();
            }
         }
      }

      void mouseReleased(int mouseX, int mouseY, int button) {
         this.dragging = false;
         if (this.currentPage != null) {
            this.currentPage.mouseReleased();
         }
      }

      void keyTyped(char typedChar, int keyCode) {
         if ((Character.isLetterOrDigit(typedChar) || typedChar == ' ')
            && this.currentPage != null
            && this.currentPage.allowQuickSearchRedirect()
            && !this.hasActiveTextInput()
            && this.currentCategory != RisePresentation.SidebarCategory.SEARCH) {
            this.switchCategory(RisePresentation.SidebarCategory.SEARCH);
         }

         if (this.currentPage != null) {
            this.currentPage.keyTyped(typedChar, keyCode);
         }
      }

      boolean hasActiveTextInput() {
         return this.currentPage != null && this.currentPage.hasFocusedText();
      }

      boolean unfocusAnyText() {
         return this.currentPage != null && this.currentPage.unfocusText();
      }
   }

   static final class Palette {
      static final Color BACK_MAIN = new Color(23, 26, 33, 254);
      static final Color BACK_SIDEBAR = new Color(18, 20, 25, 255);
      static final Color TEXT_BRIGHT = new Color(255, 255, 255, 255);
      static final Color TEXT_SUB = new Color(255, 255, 255, 220);
      static final Color TEXT_MUTED = new Color(255, 255, 255, 130);
      static final Color CARD_BG = new Color(0, 0, 0, 50);

      static Color withAlpha(Color c, int alpha) {
         int a = RisePresentation.clampInt(alpha, 0, 255);
         return c.getAlpha() == a ? c : new Color(c.getRed(), c.getGreen(), c.getBlue(), a);
      }

      static int rgbWithAlpha(Color c, int alpha) {
         return withAlpha(c, alpha).getRGB();
      }
   }

   static final class RiseBpsCounterModule extends Module {
      final ButtonSetting showTitle;
      final RisePresentation.HudDragBox dragBox = new RisePresentation.HudDragBox("rise_pos_bps", 20.0, 88.0, 56.0, 21.0);
      private String bpsText = "0.0";

      RiseBpsCounterModule() {
         super("BPS Counter", category.render, 0);
         this.alwaysOn = true;
         this.registerSetting(this.showTitle = new ButtonSetting("Title", true));
      }

      void loadConfig() {
         this.dragBox.loadFromConfig();
         this.showTitle.setEnabled(RisePresentation.readConfigBool("rise_bps_title", true));
         if (RisePresentation.readConfigBool("rise_bps_enabled", false)) {
            this.setEnabled(true);
         }
      }

      void saveConfig() {
         this.dragBox.saveToConfig();
         RisePresentation.config.set("rise_bps_title", String.valueOf(this.showTitle.isToggled()));
         RisePresentation.config.set("rise_bps_enabled", String.valueOf(this.isEnabled()));
      }

      @Override
      public void onEnable() {
         RisePresentation.savePersistedState();
      }

      @Override
      public void onDisable() {
         RisePresentation.savePersistedState();
      }

      void onTickUpdate() {
         Entity p = client.getPlayer();
         double bps = p != null ? p.getBPS() : 0.0;
         this.bpsText = String.valueOf(util.round(bps, 2));
      }

      void onRender2D() {
         final String titleStr = this.showTitle.isToggled() ? "BPS " : "";
         final String valStr = this.bpsText;
         final float titleW = RisePresentation.RiseFont.F20.width(titleStr);
         float contentW = titleW + RisePresentation.RiseFont.F20.width(valStr);
         double baseH = 22.0;
         final double boxW = contentW + 6.0;
         double boxH = 21.0;
         this.dragBox.updateSize(boxW, 21.0);
         final double x = this.dragBox.x;
         final double y = this.dragBox.y;
         final double round = RisePresentation.getInterfaceRounding();
         RisePresentation.ShaderPipeline.addBlur(new Runnable() {
            @Override
            public void run() {
               RisePresentation.DrawUtil.roundedRect(x, y, boxW, 21.0, round, Color.BLACK);
            }
         });
         RisePresentation.ShaderPipeline.addBloom(new Runnable() {
            @Override
            public void run() {
               RisePresentation.DrawUtil.roundedRect(x + 0.5, y + 0.5, boxW - 1.0, 20.0, round + 1.0, RisePresentation.activeTheme.dropShadowColor());
            }
         });
         RisePresentation.ShaderPipeline.addNormal(1, new Runnable() {
            @Override
            public void run() {
               RisePresentation.DrawUtil.roundedRect(x, y, boxW, 21.0, round, RisePresentation.RiseTheme.backgroundShade);
               double tx = x + 3.0;
               double ty = y + 10.731707317073171 - RisePresentation.RiseFont.F20.height() / 2.0;
               if (!titleStr.isEmpty()) {
                  RisePresentation.RiseFont.F20.drawShadow(titleStr, tx, ty, RisePresentation.activeTheme.firstColor().getRGB());
               }

               RisePresentation.RiseFont.F20.drawShadow(valStr, tx + titleW, ty, Color.WHITE.getRGB());
            }
         });
      }
   }

   static final class RiseClickGuiModule extends Module {
      static final String[] MODES = new String[]{"Modern", "Dropdown"};
      final SliderSetting modeSetting;
      final KeySetting keybindSetting;

      RiseClickGuiModule() {
         super("ClickGUI", category.render, RisePresentation.currentGuiBind);
         this.alwaysOn = true;
         this.registerSetting(this.modeSetting = RisePresentation.owner.guiMode);
         this.registerSetting(this.keybindSetting = new KeySetting("Keybind", RisePresentation.currentGuiBind));
      }

      @Override
      public void onKeyBind() {
      }

      @Override
      public void syncKeyBindState() {
      }

      String getModeName() {
         int idx = RisePresentation.clampInt((int)Math.round(this.modeSetting.getInput()), 0, MODES.length - 1);
         return MODES[idx];
      }

      @Override
      public String getInfo() {
         return this.getModeName();
      }

      @Override
      public void onEnable() {
         if (!RisePresentation.guiScreenOpen) {
            RisePresentation.openRiseClickGui();
         }
      }

      @Override
      public void onDisable() {
         if (RisePresentation.guiScreenOpen) {
            RisePresentation.closeRiseClickGui();
         }
      }
   }

   static final class RiseFont {
      static final RisePresentation.RiseFont VANILLA = new RisePresentation.RiseFont(18, true);
      static final RisePresentation.RiseFont F10 = new RisePresentation.RiseFont(10, false);
      static final RisePresentation.RiseFont F11 = new RisePresentation.RiseFont(11, false);
      static final RisePresentation.RiseFont F12 = new RisePresentation.RiseFont(12, false);
      static final RisePresentation.RiseFont F13 = new RisePresentation.RiseFont(13, false);
      static final RisePresentation.RiseFont F15 = new RisePresentation.RiseFont(15, false);
      static final RisePresentation.RiseFont F16 = new RisePresentation.RiseFont(16, false);
      static final RisePresentation.RiseFont F17 = new RisePresentation.RiseFont(17, false);
      static final RisePresentation.RiseFont F18 = new RisePresentation.RiseFont(18, false);
      static final RisePresentation.RiseFont F20 = new RisePresentation.RiseFont(20, false);
      static final RisePresentation.RiseFont F22 = new RisePresentation.RiseFont(22, false);
      static final RisePresentation.RiseFont F24 = new RisePresentation.RiseFont(24, false);
      static final RisePresentation.RiseFont F32 = new RisePresentation.RiseFont(32, false);
      static final RisePresentation.RiseFont F36 = new RisePresentation.RiseFont(36, false);
      static final RisePresentation.RiseFont F42 = new RisePresentation.RiseFont(42, false);
      private static final Map<Integer, RisePresentation.RiseFont> dynamicCache = new HashMap<>();
      final int ptSize;
      final float scale;
      final boolean vanillaRef;

      RiseFont(int ptSize, boolean vanillaRef) {
         this.ptSize = Math.max(6, ptSize);
         this.scale = vanillaRef ? 1.0F : this.ptSize / 18.0F;
         this.vanillaRef = vanillaRef;
      }

      static RisePresentation.RiseFont of(int ptSize) {
         int clamped = RisePresentation.clampInt(ptSize, 6, 64);
         switch (clamped) {
            case 10:
               return F10;
            case 11:
               return F11;
            case 12:
               return F12;
            case 13:
               return F13;
            case 14:
            case 19:
            case 21:
            case 23:
            case 25:
            case 26:
            case 27:
            case 28:
            case 29:
            case 30:
            case 31:
            case 33:
            case 34:
            case 35:
            case 37:
            case 38:
            case 39:
            case 40:
            case 41:
            default:
               RisePresentation.RiseFont f = dynamicCache.get(clamped);
               if (f == null) {
                  f = new RisePresentation.RiseFont(clamped, false);
                  dynamicCache.put(clamped, f);
               }

               return f;
            case 15:
               return F15;
            case 16:
               return F16;
            case 17:
               return F17;
            case 18:
               return F18;
            case 20:
               return F20;
            case 22:
               return F22;
            case 24:
               return F24;
            case 32:
               return F32;
            case 36:
               return F36;
            case 42:
               return F42;
         }
      }

      float width(String text) {
         if (text != null && !text.isEmpty()) {
            String formatted = RisePresentation.applyFontPrefix(text);
            return RiseText.width(formatted, this.scale);
         } else {
            return 0.0F;
         }
      }

      float height() {
         return RiseText.height(this.scale);
      }

      void draw(String text, double x, double y, int color) {
         this.drawInternal(text, x, y, color, false);
      }

      void drawShadow(String text, double x, double y, int color) {
         this.drawInternal(text, x, y, color, true);
      }

      void drawCentered(String text, double x, double y, int color) {
         this.drawInternal(text, x - this.width(text) / 2.0, y, color, false);
      }

      void drawCenteredShadow(String text, double x, double y, int color) {
         this.drawInternal(text, x - this.width(text) / 2.0, y, color, true);
      }

      void drawRight(String text, double x, double y, int color) {
         this.drawInternal(text, x - this.width(text), y, color, false);
      }

      private void drawInternal(String text, double x, double y, int color, boolean shadow) {
         if (text != null && !text.isEmpty()) {
            int alpha = color >>> 24 & 0xFF;
            if (alpha > 4) {
               String formatted = RisePresentation.applyFontPrefix(text);
               RenderUtils.setAlphaLimit(0.0F);
               RiseText.draw(formatted, (float)x, (float)y, this.scale, color, shadow);
               gl.resetColor();
            }
         }
      }
   }

   static final class RiseFpsCounterModule extends Module {
      final ButtonSetting showTitle;
      final RisePresentation.HudDragBox dragBox = new RisePresentation.HudDragBox("rise_pos_fps", 20.0, 60.0, 48.0, 21.0);
      private int lastFps = -1;
      private float cachedTextW = 24.0F;

      RiseFpsCounterModule() {
         super("FPS Counter", category.render, 0);
         this.alwaysOn = true;
         this.registerSetting(this.showTitle = new ButtonSetting("Title", false));
      }

      void loadConfig() {
         this.dragBox.loadFromConfig();
         this.showTitle.setEnabled(RisePresentation.readConfigBool("rise_fps_title", false));
         if (RisePresentation.readConfigBool("rise_fps_enabled", false)) {
            this.setEnabled(true);
         }
      }

      void saveConfig() {
         this.dragBox.saveToConfig();
         RisePresentation.config.set("rise_fps_title", String.valueOf(this.showTitle.isToggled()));
         RisePresentation.config.set("rise_fps_enabled", String.valueOf(this.isEnabled()));
      }

      @Override
      public void onEnable() {
         RisePresentation.savePersistedState();
      }

      @Override
      public void onDisable() {
         RisePresentation.savePersistedState();
      }

      void onRender2D() {
         final String titleStr = this.showTitle.isToggled() ? "FPS " : "";
         int fps = client.getFPS();
         final String valStr = String.valueOf(fps);
         final float titleW = RisePresentation.RiseFont.F20.width(titleStr);
         if (fps == this.lastFps && !(this.cachedTextW <= 0.0F)) {
            this.cachedTextW = titleW + RisePresentation.RiseFont.F20.width(valStr);
         } else {
            this.cachedTextW = titleW + RisePresentation.RiseFont.F20.width(valStr);
            this.lastFps = fps;
         }

         double baseH = 22.0;
         final double boxW = this.cachedTextW + 6.0;
         double boxH = 21.0;
         this.dragBox.updateSize(boxW, 21.0);
         final double x = this.dragBox.x;
         final double y = this.dragBox.y;
         final double round = RisePresentation.getInterfaceRounding();
         RisePresentation.ShaderPipeline.addBlur(new Runnable() {
            @Override
            public void run() {
               RisePresentation.DrawUtil.roundedRect(x, y, boxW, 21.0, round + 1.0, Color.BLACK);
            }
         });
         RisePresentation.ShaderPipeline.addBloom(new Runnable() {
            @Override
            public void run() {
               RisePresentation.DrawUtil.roundedRect(x + 0.5, y + 0.5, boxW - 1.0, 20.0, round + 1.0, RisePresentation.activeTheme.dropShadowColor());
            }
         });
         RisePresentation.ShaderPipeline.addNormal(1, new Runnable() {
            @Override
            public void run() {
               RisePresentation.DrawUtil.roundedRect(x, y, boxW, 21.0, round, RisePresentation.RiseTheme.backgroundShade);
               double tx = x + 3.0;
               double ty = y + 10.731707317073171 - RisePresentation.RiseFont.F20.height() / 2.0;
               if (!titleStr.isEmpty()) {
                  RisePresentation.RiseFont.F20.drawShadow(titleStr, tx, ty, RisePresentation.activeTheme.firstColor().getRGB());
               }

               RisePresentation.RiseFont.F20.drawShadow(valStr, tx + titleW, ty, Color.WHITE.getRGB());
            }
         });
      }
   }

   static final class RiseInterfaceModule extends Module {
      static final String[] MODES = new String[]{"Modern", "Wurst", "Classic", "Creida"};
      static final String[] MODULES_TO_SHOW = new String[]{"All", "Exclude render", "Only bound"};
      static final String[] INFO_TYPES = new String[]{"Rise", "Traditional"};
      static final String[] MODERN_COLOR_MODES = new String[]{"Static", "Fade", "Breathe"};
      static final String[] MODERN_FONTS = new String[]{"Product Sans"};
      static final String[] MODERN_SHADER_EFFECTS = new String[]{"Glow", "Shadow"};
      static final String[] MODERN_BACKGROUNDS = new String[]{"Off", "Normal"};
      static final String[] CLASSIC_COLOR_MODES = new String[]{"Static", "Rainbow", "Fade"};
      static final String[] CLASSIC_ALIGNMENTS = new String[]{"Right", "Left"};
      final SliderSetting mode;
      final SliderSetting modernColorMode;
      final SliderSetting modernFont;
      final TextSetting modernCustomFont;
      final SliderSetting modernShaderEffect;
      final ButtonSetting modernDropShadow;
      final ButtonSetting modernSidebar;
      final ButtonSetting modernParticlesOnKill;
      final SliderSetting modernBackground;
      final TextSetting modernClientName;
      final SliderSetting classicColorMode;
      final SliderSetting classicAlignment;
      final ButtonSetting classicSidebar;
      final ButtonSetting classicBackground;
      final ButtonSetting classicShowFps;
      final ButtonSetting classicShowTime;
      final ButtonSetting classicShowPing;
      final ButtonSetting classicShowCoords;
      final TextSetting classicClientName;
      final ButtonSetting creidaFont;
      final SliderSetting modulesToShow;
      final ButtonSetting suffix;
      final ButtonSetting lowercase;
      final ButtonSetting removeSpaces;
      final ButtonSetting shaders;
      final ButtonSetting toggleNotifications;
      final SliderSetting blurRadius;
      final SliderSetting blurCompression;
      final SliderSetting bloomRadius;
      final SliderSetting bloomCompression;
      final SliderSetting backgroundAlpha;
      final SliderSetting roundingRadius;
      final SliderSetting informationType;
      final RiseOverlaySettings appearance;

      RiseInterfaceModule() {
         super("Interface", category.render, 0);
         this.alwaysOn = true;
         this.registerSetting(this.mode = new SliderSetting("Mode", 0, MODES));
         this.appearance = new RiseOverlaySettings(this);
         this.registerSetting(this.modernColorMode = new SliderSetting("ArrayList Color Mode", 1, MODERN_COLOR_MODES));
         this.registerSetting(this.modernFont = new SliderSetting("ArrayList Font", 0, MODERN_FONTS));
         this.registerSetting(this.modernCustomFont = new TextSetting("Custom Installed Font", "Arial", "Font name...", 48));
         this.registerSetting(this.modernShaderEffect = new SliderSetting("Shader Effect", 1, MODERN_SHADER_EFFECTS));
         this.registerSetting(this.modernDropShadow = new ButtonSetting("Drop Shadow", true));
         this.registerSetting(this.modernSidebar = new ButtonSetting("Sidebar", true));
         this.registerSetting(this.modernParticlesOnKill = new ButtonSetting("Particles on Kill", true));
         this.registerSetting(this.modernBackground = new SliderSetting("BackGround", 1, MODERN_BACKGROUNDS));
         this.registerSetting(this.modernClientName = new TextSetting("Custom Client Name", "", "Custom tag...", 48));
         this.registerSetting(this.classicColorMode = new SliderSetting("ArrayList Color Mode", 1, CLASSIC_COLOR_MODES));
         this.registerSetting(this.classicAlignment = new SliderSetting("ArrayList Alignment", 0, CLASSIC_ALIGNMENTS));
         this.registerSetting(this.classicSidebar = new ButtonSetting("Arraylist Side Bar", false));
         this.registerSetting(this.classicBackground = new ButtonSetting("Arraylist Background", false));
         this.registerSetting(this.classicShowFps = new ButtonSetting("Show Fps", false));
         this.registerSetting(this.classicShowTime = new ButtonSetting("Show Time", false));
         this.registerSetting(this.classicShowPing = new ButtonSetting("Show Ping", false));
         this.registerSetting(this.classicShowCoords = new ButtonSetting("Show Coordinates", true));
         this.registerSetting(this.classicClientName = new TextSetting("Custom Client Name", "Rise", "Client name...", 48));
         this.registerSetting(this.creidaFont = new ButtonSetting("Font", true));
         this.registerSetting(this.modulesToShow = new SliderSetting("Modules to Show", 1, MODULES_TO_SHOW));
         this.registerSetting(this.suffix = new ButtonSetting("Suffix", true));
         this.registerSetting(this.lowercase = new ButtonSetting("Lowercase", false));
         this.registerSetting(this.removeSpaces = new ButtonSetting("Remove Spaces", false));
         this.registerSetting(this.shaders = new ButtonSetting("Shaders", false));
         this.registerSetting(this.toggleNotifications = new ButtonSetting("Toggle Notifications", false));
         this.registerSetting(this.blurRadius = new SliderSetting("Blur Radius", 12.0, 1.0, 30.0, 1.0));
         this.registerSetting(this.blurCompression = new SliderSetting("Blur Compression", 3.0, 1.0, 10.0, 0.1));
         this.registerSetting(this.bloomRadius = new SliderSetting("Bloom Radius", 14.0, 1.0, 30.0, 1.0));
         this.registerSetting(this.bloomCompression = new SliderSetting("Bloom Compression", 2.0, 1.0, 10.0, 0.1));
         this.registerSetting(this.backgroundAlpha = new SliderSetting("Background Alpha", 110.0, 0.0, 255.0, 1.0));
         this.registerSetting(this.roundingRadius = new SliderSetting("Rounding Radius", 5.0, 0.0, 20.0, 0.5));
         this.registerSetting(this.informationType = new SliderSetting("Information Type", 0, INFO_TYPES));
      }

      String getOption(SliderSetting s, String[] arr) {
         int idx = RisePresentation.clampInt((int)Math.round(s.getInput()), 0, arr.length - 1);
         return arr[idx];
      }

      String getModeName() {
         return this.getOption(this.mode, MODES);
      }

      @Override
      public String getInfo() {
         return this.getModeName();
      }

      @Override
      public void onEnable() {
         this.guiUpdate();
         RisePresentation.InterfaceEngine.rebuildEntries();
         RisePresentation.savePersistedState();
      }

      @Override
      public void onDisable() {
         RisePresentation.savePersistedState();
      }

      @Override
      public void guiUpdate() {
         String m = this.getModeName();
         boolean isModern = "Modern".equals(m);
         boolean isClassic = "Classic".equals(m);
         boolean isCreida = "Creida".equals(m);
         boolean isCustomFont = isModern && "Custom".equals(this.getOption(this.modernFont, MODERN_FONTS));
         this.modernColorMode.setVisible(isModern, this);
         this.modernFont.setVisible(isModern, this);
         this.modernCustomFont.setVisible(isCustomFont, this);
         this.modernShaderEffect.setVisible(isModern, this);
         this.modernDropShadow.setVisible(isModern, this);
         this.modernSidebar.setVisible(isModern, this);
         this.modernParticlesOnKill.setVisible(isModern, this);
         this.modernBackground.setVisible(isModern, this);
         this.modernClientName.setVisible(isModern, this);
         this.classicColorMode.setVisible(isClassic, this);
         this.classicAlignment.setVisible(isClassic, this);
         this.classicSidebar.setVisible(isClassic, this);
         this.classicBackground.setVisible(isClassic, this);
         this.classicShowFps.setVisible(isClassic, this);
         this.classicShowTime.setVisible(isClassic, this);
         this.classicShowPing.setVisible(isClassic, this);
         this.classicShowCoords.setVisible(isClassic, this);
         this.classicClientName.setVisible(isClassic, this);
         this.creidaFont.setVisible(isCreida, this);
         this.modernClientName.setVisible(false, this);
         this.classicClientName.setVisible(false, this);
         this.classicShowCoords.setVisible(false, this);
         this.appearance.updateVisibility(isModern, isClassic, isCreida);
      }
   }

   enum RiseLang {
      EN_US("en_US", "English", "English", new Color(35, 75, 165), Color.WHITE, new Color(200, 40, 50)),
      ES_ES("es_ES", "Spanish", "Español", new Color(198, 11, 30), new Color(255, 196, 0), new Color(198, 11, 30)),
      SV_SE("sv_SE", "Swedish", "Svenska", new Color(0, 106, 167), new Color(254, 204, 2), new Color(0, 106, 167)),
      PL_PL("pl_PL", "Polish", "Polski", Color.WHITE, new Color(220, 20, 60), new Color(220, 20, 60)),
      TR_TR("tr_TR", "Turkish", "Türkçe", new Color(227, 10, 23), Color.WHITE, new Color(227, 10, 23)),
      RU_RU("ru_RU", "Russian", "Русский", Color.WHITE, new Color(0, 57, 166), new Color(213, 43, 30)),
      ZH_ZH("zh_ZH", "Chinese", "中文", new Color(222, 41, 16), new Color(255, 222, 0), new Color(222, 41, 16));

      final String code;
      final String englishName;
      final String localName;
      final Color flag1;
      final Color flag2;
      final Color flag3;

      RiseLang(String code, String englishName, String localName, Color f1, Color f2, Color f3) {
         this.code = code;
         this.englishName = englishName;
         this.localName = localName;
         this.flag1 = f1;
         this.flag2 = f2;
         this.flag3 = f3;
      }

      static RisePresentation.RiseLang byCode(String code) {
         for (RisePresentation.RiseLang l : values()) {
            if (l.code.equalsIgnoreCase(code)) {
               return l;
            }
         }

         return EN_US;
      }
   }

   static final class RiseTargetInfoModule extends Module {
      static final String[] MODES = new String[]{"BMS", "Compact", "Modern", "Novoline", "Godly", "Creida Modern", "Exhibition", "Wurst"};
      static final String[] BG_MODES = new String[]{"Glass", "Tint", "Solid"};
      final SliderSetting mode;
      final ButtonSetting particles;
      final SliderSetting backgroundMode;
      final ButtonSetting followPlayer;
      final RisePresentation.HudDragBox dragBox = new RisePresentation.HudDragBox("rise_pos_targetinfo", 200.0, 200.0, 140.0, 48.0);

      RiseTargetInfoModule() {
         super("Target Info", category.render, 0);
         this.alwaysOn = true;
         this.registerSetting(this.mode = new SliderSetting("Mode", 2, MODES));
         this.registerSetting(this.particles = new ButtonSetting("Particles", true));
         this.registerSetting(this.backgroundMode = new SliderSetting("Background Mode", 0, BG_MODES));
         this.registerSetting(this.followPlayer = new ButtonSetting("Follow Player", false));
      }

      String getModeName() {
         int idx = RisePresentation.clampInt((int)Math.round(this.mode.getInput()), 0, MODES.length - 1);
         return MODES[idx];
      }

      String getBgModeName() {
         int idx = RisePresentation.clampInt((int)Math.round(this.backgroundMode.getInput()), 0, BG_MODES.length - 1);
         return BG_MODES[idx];
      }

      void loadConfig() {
         this.dragBox.loadFromConfig();
         double savedMode = RisePresentation.readConfigDouble("rise_targetinfo_mode", 2.0);
         this.mode.setValue(RisePresentation.clampInt((int)Math.round(savedMode), 0, MODES.length - 1));
         this.particles.setEnabled(RisePresentation.readConfigBool("rise_targetinfo_particles", true));
         double savedBg = RisePresentation.readConfigDouble("rise_targetinfo_bg", 0.0);
         this.backgroundMode.setValue(RisePresentation.clampInt((int)Math.round(savedBg), 0, BG_MODES.length - 1));
         this.followPlayer.setEnabled(RisePresentation.readConfigBool("rise_targetinfo_follow", false));
         if (RisePresentation.readConfigBool("rise_targetinfo_enabled", false)) {
            this.setEnabled(true);
         }
      }

      void saveConfig() {
         this.dragBox.saveToConfig();
         RisePresentation.config.set("rise_targetinfo_mode", String.valueOf((int)Math.round(this.mode.getInput())));
         RisePresentation.config.set("rise_targetinfo_particles", String.valueOf(this.particles.isToggled()));
         RisePresentation.config.set("rise_targetinfo_bg", String.valueOf((int)Math.round(this.backgroundMode.getInput())));
         RisePresentation.config.set("rise_targetinfo_follow", String.valueOf(this.followPlayer.isToggled()));
         RisePresentation.config.set("rise_targetinfo_enabled", String.valueOf(this.isEnabled()));
      }

      @Override
      public String getInfo() {
         return this.getModeName();
      }

      @Override
      public void onEnable() {
         this.guiUpdate();
         RisePresentation.savePersistedState();
      }

      @Override
      public void onDisable() {
         RisePresentation.savePersistedState();
      }

      @Override
      public void guiUpdate() {
         String m = this.getModeName();
         boolean hasModernOpts = "Modern".equals(m) || "Creida Modern".equals(m);
         this.particles.setVisible(hasModernOpts, this);
         this.backgroundMode.setVisible(hasModernOpts, this);
      }
   }

   static final class RiseTextBox {
      static final int ALIGN_LEFT = 0;
      static final int ALIGN_CENTER = 1;
      String text = "";
      boolean focused = false;
      int cursor = 0;
      RisePresentation.Vec2d pos;
      float width;
      RisePresentation.RiseFont font;
      Color color;
      int align;
      String placeholder;
      boolean passwordMask;
      int maxLength = 256;
      String allowedChars = null;
      private int scrollIndex = 0;
      private double renderPosX = 0.0;
      private double caretSmoothX = 0.0;
      private long lastRenderMs = 0L;

      RiseTextBox(RisePresentation.Vec2d pos, RisePresentation.RiseFont font, Color color, int align, String placeholder, float width) {
         this(pos, font, color, align, placeholder, width, null, false);
      }

      RiseTextBox(RisePresentation.Vec2d pos, RisePresentation.RiseFont font, Color color, int align, String placeholder, float width, String allowedChars) {
         this(pos, font, color, align, placeholder, width, allowedChars, false);
      }

      RiseTextBox(
         RisePresentation.Vec2d pos,
         RisePresentation.RiseFont font,
         Color color,
         int align,
         String placeholder,
         float width,
         String allowedChars,
         boolean passwordMask
      ) {
         this.pos = pos;
         this.font = font;
         this.color = color;
         this.align = align;
         this.placeholder = placeholder == null ? "" : placeholder;
         this.width = width;
         this.allowedChars = allowedChars;
         this.passwordMask = passwordMask;
         this.renderPosX = pos != null ? pos.x : 0.0;
      }

      void setPos(double x, double y) {
         if (this.pos == null) {
            this.pos = new RisePresentation.Vec2d(x, y);
            this.renderPosX = x;
         } else {
            this.pos.x = x;
            this.pos.y = y;
         }
      }

      void setText(String t) {
         String safe = t == null ? "" : t;
         if (safe.length() > this.maxLength) {
            safe = safe.substring(0, this.maxLength);
         }

         this.text = safe;
         this.cursor = RisePresentation.clampInt(this.cursor, 0, this.text.length());
      }

      boolean isEmpty() {
         return this.text == null || this.text.isEmpty();
      }

      void draw() {
         if (this.pos != null) {
            this.cursor = RisePresentation.clampInt(this.cursor, 0, this.text.length());
            boolean empty = this.isEmpty();
            String rawDisplay;
            if (empty) {
               rawDisplay = this.placeholder;
            } else if (this.passwordMask) {
               StringBuilder sb = new StringBuilder(this.text.length());

               for (int i = 0; i < this.text.length(); i++) {
                  sb.append('*');
               }

               rawDisplay = sb.toString();
            } else {
               rawDisplay = this.text;
            }

            String visible;
            if (empty) {
               this.scrollIndex = 0;
               visible = rawDisplay;
            } else {
               this.scrollIndex = this.computeScrollOffset(rawDisplay);
               visible = rawDisplay.substring(this.scrollIndex);

               while (this.font.width(visible) > this.width && !visible.isEmpty()) {
                  visible = visible.substring(0, visible.length() - 1);
               }
            }

            float visibleWidth = this.font.width(visible);
            long now = client.time();
            long dt = this.lastRenderMs == 0L ? 16L : Math.min(Math.abs(now - this.lastRenderMs), 500L);
            this.lastRenderMs = now;
            if (this.align == 1) {
               double targetX = this.pos.x - visibleWidth / 2.0;
               if (Math.abs(this.renderPosX - targetX) > 200.0) {
                  this.renderPosX = targetX;
               } else {
                  for (long i = 0L; i < dt; i++) {
                     this.renderPosX = (this.renderPosX * 19.0 + targetX) / 20.0;
                  }
               }
            } else {
               this.renderPosX = this.pos.x;
            }

            if (empty) {
               int phAlpha = RisePresentation.clampInt((int)(this.color.getAlpha() * (this.focused ? 0.3F : 0.2F)), 0, 255);
               Color phCol = new Color(this.color.getRed(), this.color.getGreen(), this.color.getBlue(), phAlpha);
               this.font.draw(visible, this.renderPosX, this.pos.y, phCol.getRGB());
            } else {
               this.font.draw(visible, this.renderPosX, this.pos.y, this.color.getRGB());
            }

            if (this.focused) {
               String beforeCursor = this.safeSub(empty ? "" : rawDisplay, this.scrollIndex, this.cursor);
               float subW = this.font.width(beforeCursor);

               for (long i = 0L; i < dt; i++) {
                  this.caretSmoothX = (this.caretSmoothX * 19.0 + (subW - 2.0)) / 20.0;
               }

               int caretAlpha = this.color.getAlpha() == 0
                  ? 0
                  : RisePresentation.clampInt((int)((Math.sin(now / 150.0) + 1.0) / 2.0 * this.color.getAlpha()), 0, 255);
               Color caretCol = new Color(this.color.getRed(), this.color.getGreen(), this.color.getBlue(), caretAlpha);
               this.font.draw("|", this.renderPosX + this.caretSmoothX + 1.0, this.pos.y - 1.0, caretCol.getRGB());
            }
         }
      }

      private int computeScrollOffset(String s) {
         if (this.font.width(s) <= this.width) {
            return 0;
         }

         int idx = this.cursor;

         while (idx > 0 && this.font.width(s.substring(idx - 1, this.cursor)) < this.width) {
            idx--;
         }

         return idx;
      }

      private String safeSub(String s, int from, int to) {
         int a = RisePresentation.clampInt(from, 0, s.length());
         int b = RisePresentation.clampInt(to, a, s.length());
         return s.substring(a, b);
      }

      void mouseClicked(int mouseX, int mouseY, int button) {
         if (this.pos != null) {
            double hitX = this.pos.x + (this.align == 1 ? -this.width / 2.0 : 0.0);
            boolean hit = RisePresentation.DrawUtil.hovered(hitX, this.pos.y - 2.0, this.width, this.font.height() + 4.0, mouseX, mouseY);
            this.focused = button == 0 && hit;
            if (this.focused) {
               this.cursor = this.text.length();
            }
         }
      }

      void keyTyped(char typedChar, int keyCode) {
         if (this.focused && keyCode != 28) {
            this.cursor = RisePresentation.clampInt(this.cursor, 0, this.text.length());
            boolean ctrl = RisePresentation.KeyNameUtil.isCtrlDown();
            if (keyCode != 200 && keyCode != 208) {
               if (ctrl && keyCode == 30) {
                  this.cursor = this.text.length();
               } else if (keyCode == 199) {
                  this.cursor = 0;
               } else if (keyCode == 207) {
                  this.cursor = this.text.length();
               } else if (keyCode == 211 && !this.text.isEmpty()) {
                  if (this.cursor < this.text.length()) {
                     this.text = this.text.substring(0, this.cursor) + this.text.substring(this.cursor + 1);
                  }
               } else if (keyCode == 14 && !this.text.isEmpty()) {
                  if (ctrl) {
                     this.text = this.text.substring(this.cursor);
                     this.cursor = 0;
                  } else if (this.cursor > 0) {
                     this.text = this.text.substring(0, this.cursor - 1) + this.text.substring(this.cursor);
                     this.cursor--;
                  }
               } else if (keyCode == 205) {
                  this.cursor = ctrl ? this.text.length() : Math.min(this.text.length(), this.cursor + 1);
               } else if (keyCode == 203) {
                  this.cursor = ctrl ? 0 : Math.max(0, this.cursor - 1);
               } else {
                  if (this.isCharAllowed(typedChar) && this.text.length() < this.maxLength) {
                     this.text = this.text.substring(0, this.cursor) + typedChar + this.text.substring(this.cursor);
                     this.cursor++;
                  }

                  this.cursor = RisePresentation.clampInt(this.cursor, 0, this.text.length());
               }
            }
         }
      }

      private boolean isCharAllowed(char c) {
         if (c < ' ' || c == 127) {
            return false;
         } else {
            return this.allowedChars != null && !this.allowedChars.isEmpty()
               ? this.allowedChars.indexOf(c) >= 0 || this.allowedChars.indexOf(Character.toLowerCase(c)) >= 0
               : true;
         }
      }
   }

   enum RiseTheme {
      AUBERGINE("Aubergine", new Color(170, 7, 107), new Color(97, 4, 95), null, false, RisePresentation.KeyColor.PURPLE, RisePresentation.KeyColor.RED),
      AQUA("Aqua", new Color(185, 250, 255), new Color(79, 199, 200), null, false, RisePresentation.KeyColor.AQUA),
      BANANA("Banana", new Color(253, 236, 177), new Color(255, 255, 255), null, false, RisePresentation.KeyColor.YELLOW),
      BLEND("Blend", new Color(71, 148, 253), new Color(71, 253, 160), null, false, RisePresentation.KeyColor.AQUA, RisePresentation.KeyColor.LIME),
      BLOSSOM("Blossom", new Color(226, 208, 249), new Color(49, 119, 115), null, false, RisePresentation.KeyColor.PINK, RisePresentation.KeyColor.GRAY),
      BUBBLEGUM("Bubblegum", new Color(243, 145, 216), new Color(152, 165, 243), null, false, RisePresentation.KeyColor.PINK, RisePresentation.KeyColor.PURPLE),
      CANDY_CANE("Candy Cane", new Color(255, 0, 0), new Color(255, 255, 255), null, false, RisePresentation.KeyColor.RED),
      CHERRY(
         "Cherry",
         new Color(187, 55, 125),
         new Color(251, 211, 233),
         null,
         false,
         RisePresentation.KeyColor.RED,
         RisePresentation.KeyColor.PURPLE,
         RisePresentation.KeyColor.PINK
      ),
      CHRISTMAS(
         "Christmas",
         new Color(255, 64, 64),
         new Color(255, 255, 255),
         new Color(64, 255, 64),
         false,
         RisePresentation.KeyColor.RED,
         RisePresentation.KeyColor.LIME
      ),
      CORAL(
         "Coral",
         new Color(244, 168, 150),
         new Color(52, 133, 151),
         null,
         false,
         RisePresentation.KeyColor.PINK,
         RisePresentation.KeyColor.ORANGE,
         RisePresentation.KeyColor.DARK_BLUE
      ),
      DIGITAL_HORIZON(
         "Digital Horizon",
         new Color(95, 195, 228),
         new Color(229, 93, 135),
         null,
         false,
         RisePresentation.KeyColor.AQUA,
         RisePresentation.KeyColor.RED,
         RisePresentation.KeyColor.PINK
      ),
      EXPRESS("Express", new Color(173, 83, 137), new Color(60, 16, 83), null, false, RisePresentation.KeyColor.PURPLE, RisePresentation.KeyColor.PINK),
      LIME_WATER("Lime Water", new Color(18, 255, 247), new Color(179, 255, 171), null, false, RisePresentation.KeyColor.AQUA, RisePresentation.KeyColor.LIME),
      LUSH("Lush", new Color(168, 224, 99), new Color(86, 171, 47), null, false, RisePresentation.KeyColor.LIME, RisePresentation.KeyColor.DARK_GREEN),
      HALOGEN("Halogen", new Color(255, 65, 108), new Color(255, 75, 43), null, false, RisePresentation.KeyColor.RED, RisePresentation.KeyColor.ORANGE),
      HYPER(
         "Hyper",
         new Color(236, 110, 173),
         new Color(52, 148, 230),
         null,
         false,
         RisePresentation.KeyColor.PINK,
         RisePresentation.KeyColor.DARK_BLUE,
         RisePresentation.KeyColor.AQUA
      ),
      MAGIC("Magic", new Color(74, 0, 224), new Color(142, 45, 226), null, false, RisePresentation.KeyColor.DARK_BLUE, RisePresentation.KeyColor.PURPLE),
      MAY("May", new Color(238, 79, 238), new Color(253, 219, 245), null, false, RisePresentation.KeyColor.PINK, RisePresentation.KeyColor.PURPLE),
      ORANGE_JUICE(
         "Orange Juice", new Color(252, 74, 26), new Color(247, 183, 51), null, false, RisePresentation.KeyColor.ORANGE, RisePresentation.KeyColor.YELLOW
      ),
      PASTEL("Pastel", new Color(243, 155, 178), new Color(207, 196, 243), null, false, RisePresentation.KeyColor.PINK),
      PUMPKIN("Pumpkin", new Color(241, 166, 98), new Color(255, 216, 169), new Color(227, 139, 42), false, RisePresentation.KeyColor.ORANGE),
      SATIN("Satin", new Color(215, 60, 67), new Color(140, 23, 39), null, false, RisePresentation.KeyColor.RED),
      SNOWY_SKY(
         "Snowy Sky",
         new Color(1, 171, 179),
         new Color(234, 234, 234),
         new Color(18, 232, 232),
         false,
         RisePresentation.KeyColor.AQUA,
         RisePresentation.KeyColor.GRAY
      ),
      STEEL_FADE("Steel Fade", new Color(66, 134, 244), new Color(55, 59, 68), null, false, RisePresentation.KeyColor.DARK_BLUE, RisePresentation.KeyColor.GRAY),
      SUNDAE(
         "Sundae",
         new Color(206, 74, 126),
         new Color(122, 44, 77),
         null,
         false,
         RisePresentation.KeyColor.PINK,
         RisePresentation.KeyColor.PURPLE,
         RisePresentation.KeyColor.RED
      ),
      SUNKIST("Sunkist", new Color(242, 201, 76), new Color(242, 153, 74), null, false, RisePresentation.KeyColor.YELLOW, RisePresentation.KeyColor.ORANGE),
      WATER("Water", new Color(12, 232, 199), new Color(12, 163, 232), null, false, RisePresentation.KeyColor.AQUA, RisePresentation.KeyColor.DARK_BLUE),
      LEGACY("Legacy", new Color(7393023), new Color(7393023), null, false, RisePresentation.KeyColor.AQUA, RisePresentation.KeyColor.DARK_BLUE),
      WINTER("Winter", Color.WHITE, Color.WHITE, null, false, RisePresentation.KeyColor.GRAY),
      PEONY("Peony", new Color(226, 208, 249), new Color(207, 171, 255), null, false, RisePresentation.KeyColor.PINK, RisePresentation.KeyColor.GRAY),
      SHADOW("Shadow", new Color(97, 131, 255), new Color(206, 212, 255), null, false, RisePresentation.KeyColor.AQUA),
      WOOD("Wood", new Color(79, 109, 81), new Color(170, 139, 87), new Color(240, 235, 206), false, RisePresentation.KeyColor.DARK_GREEN),
      CREIDA("Creida", new Color(-11644304).brighter().brighter(), new Color(-11644304).darker(), null, false, RisePresentation.KeyColor.GRAY),
      CREIDA_TWO("Creida Two", new Color(-6632725), new Color(-8406042).darker(), null, false, RisePresentation.KeyColor.GRAY),
      GOTHIC("Gothic", new Color(31, 30, 30), new Color(196, 190, 190), null, false, RisePresentation.KeyColor.GRAY),
      RUE("Rue", new Color(234, 118, 176), new Color(31, 30, 30), null, false, RisePresentation.KeyColor.PINK),
      PURPLE_THEME("Purple", new Color(5391249), new Color(5391249).brighter(), null, false),
      RAINBOW("Rainbow", null, null, null, true),
      NORD(
         "Nord",
         new Color(143, 188, 187),
         new Color(163, 190, 140),
         new Color(236, 239, 244),
         false,
         RisePresentation.KeyColor.AQUA,
         RisePresentation.KeyColor.GRAY
      );

      static Color backgroundShade = new Color(0, 0, 0, 110);
      final String themeName;
      final Color c1;
      final Color c2;
      final Color c3;
      final boolean triColor;
      final boolean rainbow;
      final List<RisePresentation.KeyColor> keyColors;

      RiseTheme(String name, Color c1, Color c2, Color c3, boolean rainbow, RisePresentation.KeyColor... keys) {
         this.themeName = name;
         this.c1 = c1;
         this.c2 = c2;
         this.c3 = c3 != null ? c3 : c1;
         this.triColor = c3 != null || rainbow;
         this.rainbow = rainbow;
         this.keyColors = new ArrayList<>(Arrays.asList(keys));
      }

      Color firstColor() {
         return this.rainbow ? this.accentAt(0.0, 0.0) : this.c1;
      }

      Color secondColor() {
         return this.rainbow ? this.accentAt(0.0, 50.0) : this.c2;
      }

      Color thirdColor() {
         return this.rainbow ? this.accentAt(0.0, 100.0) : this.c3;
      }

      Color accentColor() {
         return this.accentAt(0.0, 0.0);
      }

      Color dropShadowColor() {
         return new Color(0, 0, 0, 190);
      }

      double blendFactor(double x, double y) {
         return Math.sin(client.time() / 600.0 + x * 0.005 + y * 0.06) * 0.5 + 0.5;
      }

      Color accentAt(double x, double y) {
         if (this.rainbow) {
            return RisePresentation.DrawUtil.rainbowColor((int)((x + y) * 10.0));
         } else if (this.triColor) {
            double f = this.blendFactor(x, y);
            return f <= 0.5
               ? RisePresentation.DrawUtil.mixColors(this.secondColor(), this.firstColor(), f * 2.0)
               : RisePresentation.DrawUtil.mixColors(this.thirdColor(), this.secondColor(), (f - 0.5) * 2.0);
         } else {
            return RisePresentation.DrawUtil.mixColors(this.firstColor(), this.secondColor(), this.blendFactor(x, y));
         }
      }

      static void setBackgroundShade(Color c) {
         backgroundShade = c;
      }

      static RisePresentation.RiseTheme byName(String name) {
         for (RisePresentation.RiseTheme t : values()) {
            if (t.themeName.equalsIgnoreCase(name)) {
               return t;
            }
         }

         return null;
      }
   }

   static final class ScriptsPage extends RisePresentation.GuiPage {
      private static final int GAP = 10;
      private final RisePresentation.ScrollHandler pageScroll = new RisePresentation.ScrollHandler();
      private final List<RisePresentation.ModCard> scriptCards = new ArrayList<>();

      private static boolean isPinnedManager(Module mod) {
         return mod != null && mod.getName() != null ? "Manager".equalsIgnoreCase(mod.getName().trim()) : false;
      }

      @Override
      void onOpen() {
         this.scriptCards.clear();
         if (RisePresentation.modernGui != null) {
            RisePresentation.ModCard pinned = null;

            for (int i = 0; i < RisePresentation.modernGui.allCards.size(); i++) {
               RisePresentation.ModCard c = RisePresentation.modernGui.allCards.get(i);
               if (RisePresentation.SidebarCategory.SCRIPTS.matchesModule(c.mod)) {
                  if (pinned == null && isPinnedManager(c.mod)) {
                     pinned = c;
                  } else {
                     this.scriptCards.add(c);
                  }
               }
            }

            if (pinned != null) {
               this.scriptCards.add(0, pinned);
            }
         }
      }

      @Override
      void render(int mouseX, int mouseY, float partialTicks, int wheel) {
         if (RisePresentation.modernGui != null) {
            double contentLeft = RisePresentation.modernGui.position.x + 100.0;
            double contentWidth = RisePresentation.modernGui.size.x - 100.0;
            this.pageScroll.update(wheel, true);
            float curX = (float)(contentLeft + 10.0);
            float curY = (float)(RisePresentation.modernGui.position.y + this.pageScroll.scroll + 10.0);
            float bannerW = (float)(contentWidth - 20.0);
            float bannerH = 90.0F;
            RisePresentation.DrawUtil.roundedRect(curX, curY, bannerW, bannerH, 10.0, new Color(0, 0, 0, 100));
            RisePresentation.DrawUtil.roundedGradientH(
               curX,
               curY,
               bannerW,
               bannerH,
               10.0,
               RisePresentation.Palette.withAlpha(RisePresentation.activeTheme.firstColor(), 38),
               RisePresentation.Palette.withAlpha(RisePresentation.activeTheme.secondColor(), 38)
            );
            RisePresentation.RiseFont.F24.draw("Local Hub", curX + 12.0, curY + 18.0, Color.WHITE.getRGB());
            RisePresentation.RiseFont.F15.draw("Manage your custom scripts seamlessly.", curX + 12.0, curY + 40.0, RisePresentation.Palette.TEXT_SUB.getRGB());
            String fpStatus = "Font: Product Sans";
            RisePresentation.RiseFont.F15.draw(fpStatus, curX + 12.0, curY + 60.0, RisePresentation.activeTheme.firstColor().getRGB());
            curY += bannerH + 20.0F;
            RisePresentation.RiseFont.F18.draw("Your Scripts", curX, curY, Color.WHITE.getRGB());
            RisePresentation.RiseFont.F18
               .draw(
                  String.valueOf(this.scriptCards.size()),
                  curX + RisePresentation.RiseFont.F18.width("Your Scripts") + 5.0F,
                  curY,
                  RisePresentation.activeTheme.firstColor().getRGB()
               );
            curY += 10.0F + RisePresentation.RiseFont.F18.height();
            double cardX = contentLeft + 8.0;

            for (int i = 0; i < this.scriptCards.size(); i++) {
               RisePresentation.ModCard sc = this.scriptCards.get(i);
               sc.render(new RisePresentation.Vec2d(cardX, curY), mouseX, mouseY, partialTicks, false);
               curY += sc.size.y + 7.0F;
            }

            double totalHeight = curY - this.pageScroll.scroll - RisePresentation.modernGui.position.y;
            double pad = 7.0;
            double sbX = RisePresentation.modernGui.position.x + RisePresentation.modernGui.size.x - 4.0;
            double sbY = RisePresentation.modernGui.position.y + pad;
            this.pageScroll.renderScrollBar(sbX, sbY, RisePresentation.modernGui.size.y - pad * 2.0);
            this.pageScroll.setMaxScrollRange(-totalHeight + RisePresentation.modernGui.size.y - 7.0);
         }
      }

      @Override
      void keyTyped(char typedChar, int keyCode) {
         for (int i = 0; i < this.scriptCards.size(); i++) {
            this.scriptCards.get(i).keyTyped(typedChar, keyCode);
         }
      }

      @Override
      void mouseClicked(int mouseX, int mouseY, int button) {
         for (int i = 0; i < this.scriptCards.size(); i++) {
            this.scriptCards.get(i).mouseClicked(mouseX, mouseY, button);
         }
      }

      @Override
      void mouseReleased() {
         for (int i = 0; i < this.scriptCards.size(); i++) {
            this.scriptCards.get(i).mouseReleased();
         }
      }

      @Override
      void renderBloom() {
         for (int i = 0; i < this.scriptCards.size(); i++) {
            this.scriptCards.get(i).renderBloom();
         }
      }

      @Override
      boolean hasFocusedText() {
         for (int i = 0; i < this.scriptCards.size(); i++) {
            if (this.scriptCards.get(i).hasFocusedText()) {
               return true;
            }
         }

         return false;
      }

      @Override
      boolean unfocusText() {
         boolean u = false;

         for (int i = 0; i < this.scriptCards.size(); i++) {
            if (this.scriptCards.get(i).unfocusText()) {
               u = true;
            }
         }

         return u;
      }
   }

   static final class ScrollHandler {
      double target = 0.0;
      double scroll = 0.0;
      double minScroll = 0.0;
      final RisePresentation.StopWatch lerpTimer = new RisePresentation.StopWatch();
      final RisePresentation.StopWatch wheelTimer = new RisePresentation.StopWatch();
      boolean scrollbarVisible = false;
      boolean wheelActive = false;
      boolean scrolling = false;
      boolean reverse = false;

      void update(int wheelDelta, boolean active) {
         double clampedMin = Math.min(0.0, this.minScroll);
         if (active && wheelDelta != 0 && this.wheelTimer.finished(20L)) {
            float f = wheelDelta * (this.reverse ? -1 : 1);
            double bounce = 30.0;
            this.wheelActive = true;
            this.target = Math.min(Math.max(this.target + f / 2.0F, clampedMin - bounce), bounce);
            this.wheelTimer.reset();
         } else if (this.wheelTimer.finished(50L)) {
            this.wheelActive = false;
            this.target = Math.min(Math.max(this.target, clampedMin), 0.0);
            this.wheelTimer.reset();
         }

         long elapsed = Math.min(this.lerpTimer.elapsed(), 200L);

         for (long i = 0L; i < elapsed; i++) {
            this.scroll = RisePresentation.lerpDouble(this.scroll, this.target, 0.01);
         }

         this.scrolling = Math.abs(this.scroll - this.target) > 0.5;
         this.lerpTimer.reset();
      }

      void renderScrollBar(double x, double y, double maxScrollbarHeight) {
         if (!(maxScrollbarHeight <= 4.0) && !(this.minScroll >= -0.5)) {
            double ratio = (this.reverse ? this.minScroll - this.scroll : this.scroll) / this.minScroll;
            ratio = RisePresentation.clampDouble(ratio, 0.0, 1.0);
            double barHeight = maxScrollbarHeight - this.minScroll / (this.minScroll - maxScrollbarHeight) * maxScrollbarHeight;
            this.scrollbarVisible = barHeight < maxScrollbarHeight && barHeight > 2.0;
            if (this.scrollbarVisible) {
               double barY = y + maxScrollbarHeight * ratio - barHeight * ratio;
               RisePresentation.DrawUtil.roundedRect(x, barY, 1.0, barHeight, 0.5, new Color(255, 255, 255, 60));
            }
         } else {
            this.scrollbarVisible = false;
         }
      }

      void setMaxScrollRange(double minScrollVal) {
         this.minScroll = Math.min(0.0, minScrollVal);
         if (!this.wheelActive) {
            this.target = Math.min(Math.max(this.target, this.minScroll), 0.0);
         }
      }

      void reset() {
         this.scroll = 0.0;
         this.target = 0.0;
         this.lerpTimer.reset();
      }
   }

   static final class SearchPage extends RisePresentation.GuiPage {
      final RisePresentation.RiseTextBox searchBar = new RisePresentation.RiseTextBox(
         new RisePresentation.Vec2d(200.0, 200.0), RisePresentation.RiseFont.F20, Color.WHITE, 1, "Type to search...", 150.0F
      );
      private final RisePresentation.StopWatch fadeWatch = new RisePresentation.StopWatch();
      final RisePresentation.ScrollHandler scroll = new RisePresentation.ScrollHandler();
      List<RisePresentation.ModCard> filteredCards = new ArrayList<>();
      private double headerAlpha = 255.0;
      private boolean typedSinceOpen = false;

      @Override
      void onOpen() {
         this.searchBar.placeholder = RisePresentation.Loc.tr("ui.search.text");
         this.filteredCards = this.filterModules(this.searchBar.text);
         this.typedSinceOpen = false;
         this.fadeWatch.reset();
      }

      @Override
      void render(int mouseX, int mouseY, float partialTicks, int wheel) {
         if (RisePresentation.modernGui != null) {
            this.searchBar.placeholder = RisePresentation.Loc.tr("ui.search.text");
            long elapsed = Math.min(this.fadeWatch.elapsed(), 100L);
            if (this.scroll.target < 0.0) {
               this.headerAlpha -= elapsed * 4.0;
            } else {
               this.headerAlpha += elapsed * 4.0;
            }

            this.headerAlpha = RisePresentation.clampDouble(this.headerAlpha, 0.0, 255.0);
            this.fadeWatch.reset();
            this.searchBar.color = RisePresentation.Palette.withAlpha(RisePresentation.Palette.TEXT_BRIGHT, (int)this.headerAlpha);
            double centerContentX = RisePresentation.modernGui.position.x + 100.0 + (RisePresentation.modernGui.size.x - 100.0) / 2.0;
            this.searchBar.setPos(centerContentX, RisePresentation.modernGui.position.y + 17.0 + this.scroll.scroll);
            this.searchBar.draw();
            this.scroll.update(wheel, true);
            double y = RisePresentation.modernGui.position.y + 35.0 + this.scroll.scroll;
            double contentH = 0.0;
            double cardX = RisePresentation.modernGui.position.x + 100.0 + 8.0;

            for (int i = 0; i < this.filteredCards.size(); i++) {
               RisePresentation.ModCard card = this.filteredCards.get(i);
               card.render(new RisePresentation.Vec2d(cardX, y), mouseX, mouseY, partialTicks, true);
               y += card.size.y + 7.0;
               contentH += card.size.y + 7.0;
            }

            this.scroll.setMaxScrollRange(-contentH + RisePresentation.modernGui.size.y - 37.0);
            double sbX = RisePresentation.modernGui.position.x + RisePresentation.modernGui.size.x - 4.0;
            double sbY = RisePresentation.modernGui.position.y + 35.0;
            this.scroll.renderScrollBar(sbX, sbY, RisePresentation.modernGui.size.y - 42.0);
         }
      }

      @Override
      void keyTyped(char typedChar, int keyCode) {
         if (keyCode != 200 && keyCode != 208) {
            boolean valueEditing = this.hasFocusedValueText();
            if (!this.typedSinceOpen && !valueEditing && typedChar >= ' ' && typedChar != 127) {
               this.typedSinceOpen = true;
               this.searchBar.setText("");
            }

            if (!valueEditing) {
               this.searchBar.focused = true;
               this.searchBar.keyTyped(typedChar, keyCode);
               this.scroll.target = 0.0;
               this.filteredCards = this.filterModules(this.searchBar.text);
            }

            for (int i = 0; i < this.filteredCards.size(); i++) {
               this.filteredCards.get(i).keyTyped(typedChar, keyCode);
            }
         }
      }

      @Override
      void mouseClicked(int mouseX, int mouseY, int button) {
         for (int i = 0; i < this.filteredCards.size(); i++) {
            this.filteredCards.get(i).mouseClicked(mouseX, mouseY, button);
         }

         this.searchBar.mouseClicked(mouseX, mouseY, button);
      }

      @Override
      void mouseReleased() {
         for (int i = 0; i < this.filteredCards.size(); i++) {
            this.filteredCards.get(i).mouseReleased();
         }
      }

      @Override
      void renderBloom() {
         for (int i = 0; i < this.filteredCards.size(); i++) {
            this.filteredCards.get(i).renderBloom();
         }
      }

      private boolean hasFocusedValueText() {
         for (int i = 0; i < this.filteredCards.size(); i++) {
            if (this.filteredCards.get(i).hasFocusedText()) {
               return true;
            }
         }

         return false;
      }

      @Override
      boolean hasFocusedText() {
         return this.searchBar.focused || this.hasFocusedValueText();
      }

      @Override
      boolean unfocusText() {
         boolean u = false;
         if (this.searchBar.focused) {
            this.searchBar.focused = false;
            u = true;
         }

         for (int i = 0; i < this.filteredCards.size(); i++) {
            if (this.filteredCards.get(i).unfocusText()) {
               u = true;
            }
         }

         return u;
      }

      private List<RisePresentation.ModCard> filterModules(String rawQuery) {
         List<RisePresentation.ModCard> out = new ArrayList<>();
         if (RisePresentation.modernGui == null) {
            return out;
         }

         String q = rawQuery == null ? "" : rawQuery.trim();
         if (q.isEmpty()) {
            out.addAll(RisePresentation.modernGui.allCards);
            return out;
         }

         String[] parts = q.split(" ");
         List<String> tokens = new ArrayList<>(Arrays.asList(parts));
         String compact = q.replace(" ", "");
         if (!tokens.contains(compact)) {
            tokens.add(compact);
         }

         for (int t = 0; t < tokens.size(); t++) {
            String tok = tokens.get(t);
            if (!tok.isEmpty()) {
               for (int i = 0; i < RisePresentation.modernGui.allCards.size(); i++) {
                  RisePresentation.ModCard c = RisePresentation.modernGui.allCards.get(i);
                  String nameNorm = c.mod.getName().replace(" ", "");
                  if (containsIgnoreCase(nameNorm, tok) && !out.contains(c)) {
                     out.add(c);
                  }
               }
            }
         }

         return out;
      }

      private static boolean containsIgnoreCase(String name, String token) {
         for (int i = 0; i <= name.length() - token.length(); i++) {
            if (name.regionMatches(true, i, token, 0, token.length())) {
               return true;
            }
         }

         return false;
      }
   }

   static final class ShaderPipeline {
      private static final List<Runnable> blurTasks = new ArrayList<>();
      private static final List<Runnable> bloomTasks = new ArrayList<>();
      private static final List<Runnable> normalLayer0 = new ArrayList<>();
      private static final List<Runnable> normalLayer1 = new ArrayList<>();
      private static final List<Runnable> normalLayer2 = new ArrayList<>();

      static void clearAll() {
         blurTasks.clear();
         bloomTasks.clear();
         normalLayer0.clear();
         normalLayer1.clear();
         normalLayer2.clear();
      }

      static void addBlur(Runnable r) {
         if (r != null) {
            blurTasks.add(r);
         }
      }

      static void addBloom(Runnable r) {
         if (r != null) {
            bloomTasks.add(r);
         }
      }

      static void addNormal(int priority, Runnable r) {
         if (r != null) {
            if (priority <= 0) {
               normalLayer0.add(r);
            } else if (priority == 1) {
               normalLayer1.add(r);
            } else {
               normalLayer2.add(r);
            }
         }
      }

      static void executeAll(boolean shadersEnabled, int blurPasses, float blurOffset, int bloomPasses, float bloomOffset) {
         if (shadersEnabled && !blurTasks.isEmpty()) {
            gl.scissor(false);
            blur.prepare();

            for (int i = 0; i < blurTasks.size(); i++) {
               try {
                  blurTasks.get(i).run();
               } catch (Exception exception) {
               }
            }

            gl.scissor(false);
            blur.apply(blurPasses, blurOffset);
         }

         if (shadersEnabled && !bloomTasks.isEmpty()) {
            gl.scissor(false);
            bloom.prepare();

            for (int i = 0; i < bloomTasks.size(); i++) {
               try {
                  bloomTasks.get(i).run();
               } catch (Exception exception2) {
               }
            }

            gl.scissor(false);
            bloom.apply(bloomPasses, bloomOffset);
         }

         runList(normalLayer0);
         runList(normalLayer1);
         runList(normalLayer2);
         clearAll();
      }

      private static void runList(List<Runnable> tasks) {
         for (int i = 0; i < tasks.size(); i++) {
            try {
               tasks.get(i).run();
            } catch (Exception exception3) {
            }
         }
      }
   }

   static final class Sidebar {
      final List<RisePresentation.SidebarItem> items = new ArrayList<>();
      final double width = 100.0;
      private double alpha = 255.0;
      private boolean expanded = true;
      private long lastUpdateMs = 0L;
      private final RisePresentation.Animation slideAnim = new RisePresentation.Animation(RisePresentation.Easing.EASE_OUT_EXPO, 300L);
      private final RisePresentation.Animation shadowAnim = new RisePresentation.Animation(RisePresentation.Easing.LINEAR, 300L);

      Sidebar() {
         for (RisePresentation.SidebarCategory sc : RisePresentation.SidebarCategory.values()) {
            this.items.add(new RisePresentation.SidebarItem(sc));
         }
      }

      void renderBackground(RisePresentation.SidebarCategory activeCat, boolean pageCollapsible) {
         if (RisePresentation.modernGui != null) {
            Color bgCol = RisePresentation.Palette.withAlpha(RisePresentation.Palette.BACK_SIDEBAR, RisePresentation.clampInt((int)this.alpha, 0, 255));
            this.slideAnim.setDuration(this.expanded ? 700L : 2000L);
            this.slideAnim.run(this.expanded ? 0.0 : -100.0 / 1.5);
            double curWidth = 100.0 + this.slideAnim.value;
            RisePresentation.DrawUtil.roundedRectEdges(
               RisePresentation.modernGui.position.x,
               RisePresentation.modernGui.position.y,
               curWidth,
               RisePresentation.modernGui.size.y,
               RisePresentation.modernGui.rounding,
               bgCol,
               true,
               false,
               false,
               true
            );
            this.shadowAnim.setDuration(1000L);
            this.shadowAnim.run(pageCollapsible ? 255.0 : 0.0);
            int shAlpha = RisePresentation.clampInt((int)Math.min(this.shadowAnim.value, this.alpha / 7.0), 0, 255);
            if (shAlpha > 0) {
               RisePresentation.DrawUtil.gradientRectH(
                  RisePresentation.modernGui.position.x + curWidth,
                  RisePresentation.modernGui.position.y,
                  30.0,
                  RisePresentation.modernGui.size.y,
                  new Color(0, 0, 0, shAlpha),
                  new Color(0, 0, 0, 0)
               );
            }
         }
      }

      void renderItems(int mouseX, int mouseY, RisePresentation.SidebarCategory activeCat, boolean pageCollapsible) {
         if (RisePresentation.modernGui != null) {
            long now = client.time();
            if (this.lastUpdateMs == 0L) {
               this.lastUpdateMs = now;
            }

            long dt = Math.min(Math.max(0L, now - this.lastUpdateMs), 100L);
            this.lastUpdateMs = now;
            this.expanded = (!keybinds.isMouseDown(0) || this.expanded)
                  && RisePresentation.DrawUtil.hovered(
                     RisePresentation.modernGui.position.x - 200.0F,
                     RisePresentation.modernGui.position.y,
                     this.expanded ? 310.0 : 210.0,
                     RisePresentation.modernGui.size.y,
                     mouseX,
                     mouseY
                  )
               || !pageCollapsible;
            if (this.expanded) {
               this.alpha = Math.min(255.0, this.alpha + dt * 2.0);
            } else {
               this.alpha = Math.max(0.0, this.alpha - dt * 1.5);
            }

            double curWidth = 100.0 + this.slideAnim.value;
            double yOff = 10.0;

            for (int i = 0; i < this.items.size(); i++) {
               yOff += 19.5;
               this.items.get(i).render(yOff, curWidth, (int)this.alpha, activeCat);
            }

            float logoX = (float)(RisePresentation.modernGui.position.x + 9.0 + this.slideAnim.value);
            float logoY = RisePresentation.modernGui.position.y + (24.75F - RisePresentation.RiseFont.F42.height() / 2.0F);
            int mainAlpha = RisePresentation.clampInt((int)this.alpha, 0, 255);
            int verAlpha = RisePresentation.clampInt((int)Math.min(this.alpha, 200.0), 0, 255);
            RisePresentation.RiseFont.F32.draw("Rise", logoX + 5.0F, logoY + 2.0F, new Color(255, 255, 255, mainAlpha).getRGB());
            RisePresentation.RiseFont.F16
               .draw(
                  "6.9.7",
                  logoX + 5.0F + RisePresentation.RiseFont.F32.width("Rise") + 1.0F,
                  logoY,
                  RisePresentation.Palette.rgbWithAlpha(RisePresentation.activeTheme.firstColor(), verAlpha)
               );
         }
      }

      void renderBloom() {
         for (int i = 0; i < this.items.size(); i++) {
            this.items.get(i).renderBloom(this.alpha);
         }
      }

      void mouseClicked(float mouseX, float mouseY, int button) {
         if (!(this.alpha <= 0.0)) {
            for (int i = 0; i < this.items.size(); i++) {
               this.items.get(i).mouseClicked(mouseX, mouseY, button);
            }
         }
      }
   }

   enum SidebarCategory {
      SEARCH("category.search", false),
      COMBAT("category.combat", true),
      MOVEMENT("category.movement", true),
      PLAYER("category.player", true),
      RENDER("category.render", true),
      EXPLOIT("category.exploit", true),
      GHOST("category.ghost", true),
      CONFIGS("category.config", false),
      SCRIPTS("category.script", false),
      THEMES("category.themes", false),
      LANGUAGE("category.language", false),
      GUI("category.gui", true);

      final String trKey;
      final boolean moduleCategory;

      SidebarCategory(String trKey, boolean moduleCategory) {
         this.trKey = trKey;
         this.moduleCategory = moduleCategory;
      }

      String displayName() {
         return RisePresentation.Loc.tr(this.trKey);
      }

      boolean matchesModule(Module mod) {
         if (mod == null) {
            return false;
         }

         category c = mod.moduleCategory();
         if (c == null) {
            return false;
         }

         if (c == category.client) {
            return this == GUI;
         }

         String cn = c.name().toLowerCase();
         switch (this) {
            case COMBAT:
               return "combat".equals(cn);
            case MOVEMENT:
               return "movement".equals(cn);
            case PLAYER:
               return "player".equals(cn) || "world".equals(cn);
            case RENDER:
               return "render".equals(cn);
            case EXPLOIT:
               return "exploit".equals(cn) || "network".equals(cn) || "minigames".equals(cn);
            case GHOST:
               return !"combat".equals(cn)
                  && !"movement".equals(cn)
                  && !"player".equals(cn)
                  && !"world".equals(cn)
                  && !"render".equals(cn)
                  && !"exploit".equals(cn)
                  && !"network".equals(cn)
                  && !"minigames".equals(cn)
                  && !"scripts".equals(cn)
                  && !"profiles".equals(cn);
            case CONFIGS:
            default:
               return false;
            case SCRIPTS:
               return "scripts".equals(cn);
         }
      }

      static RisePresentation.SidebarCategory fromModule(Module mod) {
         if (mod == null) {
            return GHOST;
         }

         for (RisePresentation.SidebarCategory sc : values()) {
            if (sc != SEARCH && sc.matchesModule(mod)) {
               return sc;
            }
         }

         return GHOST;
      }
   }

   static final class SidebarItem {
      final RisePresentation.SidebarCategory category;
      private final RisePresentation.Animation selectAnim = new RisePresentation.Animation(RisePresentation.Easing.LINEAR, 200L);
      private float drawX = 0.0F;
      private float drawY = 0.0F;
      private static final double PILL_HEIGHT = 15.0;
      private static final double PILL_PAD = 6.0;
      private static final double ICON_SIZE = 8.0;
      private static final double ICON_GAP = 5.0;

      SidebarItem(RisePresentation.SidebarCategory category) {
         this.category = category;
      }

      private double pillWidth() {
         return 25.0 + RisePresentation.RiseFont.F16.width(this.category.displayName());
      }

      private double centerY() {
         return this.drawY + render.getFontHeight() * RisePresentation.RiseFont.F16.scale * 7.0 / 18.0;
      }

      void render(double yOffset, double sidebarAnimatedWidth, int sidebarAlpha, RisePresentation.SidebarCategory activeCat) {
         if (RisePresentation.modernGui != null) {
            this.drawX = (float)(RisePresentation.modernGui.position.x - (69.0 - sidebarAnimatedWidth) - 21.0);
            this.drawY = (float)(RisePresentation.modernGui.position.y + yOffset) + 16.0F;
            boolean selected = activeCat == this.category;
            this.selectAnim.setDuration(200L);
            this.selectAnim.run(selected ? 255.0 : 0.0);
            String catName = this.category.displayName();
            double cy = this.centerY();
            int pillAlpha = RisePresentation.clampInt((int)Math.min(this.selectAnim.value, sidebarAlpha), 0, 255);
            if (pillAlpha > 0) {
               Color accentDark = RisePresentation.activeTheme.accentAt(0.0, this.drawY / 5.0).darker();
               RisePresentation.DrawUtil.roundedRect(
                  this.drawX, cy - 7.5, this.pillWidth(), 15.0, 5.0, RisePresentation.Palette.withAlpha(accentDark, pillAlpha)
               );
            }

            int contentAlpha = RisePresentation.clampInt(Math.min(selected ? 255 : 200, sidebarAlpha), 0, 255);
            int textColor = new Color(255, 255, 255, contentAlpha).getRGB();
            float iconX = (float)(this.drawX + 6.0);
            RisePresentation.DrawUtil.drawCategoryIcon(this.category, iconX, (float)(cy - 4.0), textColor);
            RisePresentation.RiseFont.F16.draw(catName, iconX + 8.0 + 5.0, this.drawY, textColor);
         }
      }

      void renderBloom(double sidebarAlpha) {
         int pillAlpha = RisePresentation.clampInt((int)Math.min(this.selectAnim.value, sidebarAlpha), 0, 255);
         if (pillAlpha > 4) {
            Color accentDark = RisePresentation.activeTheme.accentAt(0.0, this.drawY / 5.0).darker();
            RisePresentation.DrawUtil.roundedRect(
               this.drawX, this.centerY() - 7.5, this.pillWidth(), 15.0, 5.0, RisePresentation.Palette.withAlpha(accentDark, pillAlpha)
            );
         }
      }

      void mouseClicked(float mouseX, float mouseY, int button) {
         if (button == 0 && RisePresentation.modernGui != null) {
            double cy = this.centerY();
            if (RisePresentation.DrawUtil.hovered(this.drawX - 4.0F, cy - 9.5, Math.max(82.0, this.pillWidth() + 8.0), 19.0, mouseX, mouseY)) {
               RisePresentation.modernGui.switchCategory(this.category);
            }
         }
      }
   }

   static final class SliderComp extends RisePresentation.ValueComp {
      private final SliderSetting sliderSetting;
      private final RisePresentation.StopWatch smoothWatch = new RisePresentation.StopWatch();
      private final RisePresentation.RiseTextBox valueBox;
      boolean dragging = false;
      private double targetPercent = 0.0;
      private double smoothPercent = 0.0;
      private double barStartX = 0.0;
      private boolean trackHovered = false;

      SliderComp(Module mod, SliderSetting ss, GroupSetting group, boolean conditional) {
         super(mod, ss, group, conditional);
         this.sliderSetting = ss;
         String initStr = formatSliderValue(ss.getInput());
         this.valueBox = new RisePresentation.RiseTextBox(
            new RisePresentation.Vec2d(0.0, 0.0), RisePresentation.RiseFont.F16, RisePresentation.Palette.TEXT_SUB, 0, initStr, 32.0F, "-1234567890."
         );
         this.syncFromSetting();
         this.smoothPercent = this.targetPercent;
      }

      void syncFromSetting() {
         double min = this.sliderSetting.getMin();
         double max = this.sliderSetting.getMax();
         if (max <= min) {
            this.targetPercent = 0.0;
         } else {
            this.targetPercent = RisePresentation.clampDouble((this.sliderSetting.getInput() - min) / (max - min), 0.0, 1.0);
         }
      }

      private static String formatSliderValue(double v) {
         String s = String.valueOf(Math.round(v * 1000.0) / 1000.0);
         if (s.endsWith(".0")) {
            s = s.substring(0, s.length() - 2);
         }

         return s;
      }

      @Override
      void render(RisePresentation.Vec2d pos, int mouseX, int mouseY, float partialTicks) {
         this.position = pos;
         String name = this.sliderSetting.getName();
         String valStr = formatSliderValue(this.sliderSetting.getInput());
         float labelOffset = RisePresentation.RiseFont.F16.width(name) + 7.0F;
         this.trackHovered = RisePresentation.DrawUtil.hovered(pos.x + labelOffset - 5.0, pos.y - 3.5, 110.0, this.height, mouseX, mouseY);
         RisePresentation.RiseFont.F16.draw(name, pos.x, pos.y, RisePresentation.Palette.rgbWithAlpha(RisePresentation.Palette.TEXT_SUB, this.alpha));
         this.valueBox.setPos(pos.x + labelOffset + 105.0, pos.y);
         if (!this.valueBox.focused) {
            this.valueBox.setText(valStr);
            this.syncFromSetting();
         }

         this.valueBox.width = 34.0F;
         this.valueBox.color = RisePresentation.Palette.withAlpha(RisePresentation.Palette.TEXT_SUB, this.alpha);
         this.valueBox.draw();
         this.barStartX = pos.x + labelOffset;
         RisePresentation.DrawUtil.roundedRect(
            this.barStartX, pos.y + 1.5, 100.0, 2.0, 1.0, RisePresentation.Palette.withAlpha(RisePresentation.Palette.BACK_MAIN, this.alpha)
         );
         if (RisePresentation.modernGui != null && RisePresentation.modernGui.scaleValue < 0.8) {
            this.dragging = false;
         }

         if (this.dragging) {
            this.targetPercent = RisePresentation.clampDouble((mouseX - this.barStartX) / 100.0, 0.0, 1.0);
            double min = this.sliderSetting.getMin();
            double max = this.sliderSetting.getMax();
            double nextVal = min + (max - min) * this.targetPercent;
            this.sliderSetting.setValueWithEvent(nextVal);
            this.ownerModule.guiUpdate();
         }

         long elapsed = Math.min(this.smoothWatch.elapsed(), 200L);

         for (long i = 0L; i <= elapsed; i++) {
            this.smoothPercent = (this.smoothPercent * 29.0 + this.targetPercent) / 30.0;
         }

         double knobX = this.barStartX + this.smoothPercent * 100.0;
         RisePresentation.DrawUtil.roundedRect(
            knobX - 2.5, pos.y, 5.0, 5.0, 2.5, RisePresentation.Palette.withAlpha(RisePresentation.activeTheme.firstColor(), this.alpha)
         );
         this.smoothWatch.reset();
      }

      @Override
      boolean mouseClicked(int mouseX, int mouseY, int button) {
         if (this.position == null) {
            return false;
         } else if (button == 0 && this.trackHovered) {
            this.dragging = true;
            this.valueBox.focused = false;
            return true;
         } else {
            this.valueBox.mouseClicked(mouseX, mouseY, button);
            return this.valueBox.focused;
         }
      }

      @Override
      void mouseReleased() {
         this.dragging = false;
      }

      @Override
      void renderBloom() {
         if (this.position != null) {
            double knobX = this.barStartX + this.smoothPercent * 100.0;
            RisePresentation.DrawUtil.roundedRect(
               knobX - 2.5, this.position.y, 5.0, 5.0, 2.5, RisePresentation.Palette.withAlpha(RisePresentation.activeTheme.firstColor(), this.alpha)
            );
         }
      }

      @Override
      void keyTyped(char typedChar, int keyCode) {
         if (this.valueBox.focused) {
            if (keyCode == 28) {
               if (!this.valueBox.text.trim().isEmpty()) {
                  try {
                     double parsed = Double.parseDouble(this.valueBox.text.trim());
                     this.sliderSetting.setValueWithEvent(parsed);
                     this.ownerModule.guiUpdate();
                  } catch (Exception exception) {
                  }
               }

               this.valueBox.focused = false;
               this.syncFromSetting();
            } else {
               this.valueBox.keyTyped(typedChar, keyCode);
            }
         }
      }

      @Override
      boolean hasFocusedText() {
         return this.valueBox.focused;
      }

      @Override
      boolean unfocusText() {
         if (this.valueBox.focused) {
            this.valueBox.focused = false;
            return true;
         } else {
            return false;
         }
      }
   }

   static final class StopWatch {
      long millis = client.time();

      boolean finished(long delay) {
         return client.time() - this.millis >= delay;
      }

      void reset() {
         this.millis = client.time();
      }

      long elapsed() {
         return Math.max(0L, client.time() - this.millis);
      }

      void setTime(long time) {
         this.millis = time;
      }
   }

   static final class TargetInfoEngine {
      private static Entity currentTarget = null;
      private static boolean targetInWorld = false;
      private static final RisePresentation.StopWatch targetTimer = new RisePresentation.StopWatch();
      private static final RisePresentation.Animation openAnim = new RisePresentation.Animation(RisePresentation.Easing.EASE_OUT_ELASTIC, 500L);
      private static final RisePresentation.Animation healthAnim = new RisePresentation.Animation(RisePresentation.Easing.EASE_OUT_QUINT, 250L);
      private static final RisePresentation.Animation creidaHurtAnim = new RisePresentation.Animation(RisePresentation.Easing.EASE_IN_OUT_CUBIC, 300L);
      private static final RisePresentation.Animation novoLagAnim = new RisePresentation.Animation(RisePresentation.Easing.EASE_OUT_SINE, 500L);
      private static final RisePresentation.Animation novoWidthAnim = new RisePresentation.Animation(RisePresentation.Easing.EASE_IN_SINE, 300L);
      private static int lastNovoEntityId = -1;
      private static double lastNovoWidth = 0.0;
      private static String lastRenderedMode = "";
      private static long lastWinCalcMs = 0L;
      private static float cachedWinAdvantage = 0.0F;
      private static boolean hasProjectedBounds = false;
      private static double projMaxX = 0.0;
      private static double projCenterY = 0.0;
      private static long lastProjFrameMs = 0L;
      private static double lastRenderPosX = 200.0;
      private static double lastRenderPosY = 200.0;

      static void onAttack(Entity attacked) {
         if (attacked != null && attacked.isLiving) {
            currentTarget = attacked;
            targetInWorld = true;
            targetTimer.reset();
         }
      }

      static void onTick(RisePresentation.RiseTargetInfoModule mod) {
         if (RisePresentation.isChatScreenOpen()) {
            Entity me = client.getPlayer();
            if (me != null) {
               currentTarget = me;
               targetInWorld = true;
               targetTimer.reset();
            }
         } else {
            Entity kaTarget = RisePresentation.modules.getKillAuraTarget();
            if (kaTarget != null && kaTarget.isLiving) {
               currentTarget = kaTarget;
               targetInWorld = true;
               targetTimer.reset();
            }
         }

         if (currentTarget == null) {
            targetInWorld = false;
         } else {
            if (currentTarget.isUser) {
               Entity me = client.getPlayer();
               currentTarget = me;
               targetInWorld = me != null && !me.isDead();
            } else {
               Entity resolved = world.getEntityById(currentTarget.entityId);
               if (resolved != null && !resolved.isDead()) {
                  currentTarget = resolved;
                  targetInWorld = true;
               } else {
                  targetInWorld = false;
               }
            }

            String mode = mod.getModeName();
            boolean spawnParticles = ("Modern".equals(mode) || "Creida Modern".equals(mode)) && mod.particles.isToggled();
            if (spawnParticles && openAnim.value > 0.02 && currentTarget != null) {
               int ht = Math.max(0, currentTarget.getHurtTime());
               double hurtVal = ht * 0.5;
               if (hurtVal > 0.0) {
                  for (int count = 0; count < hurtVal * Math.random() / 2.0 && count < 6; count++) {
                     float vx = (float)((Math.random() - 0.5) * 1.7);
                     float vy = (float)((Math.random() - 0.5) * 1.7);
                     RisePresentation.KillParticleManager.spawn(
                        new RisePresentation.KillParticle(
                           new RisePresentation.Vec2f((float)(lastRenderPosX + 20.0), (float)(lastRenderPosY + 20.0)), new RisePresentation.Vec2f(vx, vy)
                        )
                     );
                  }
               }
            }
         }
      }

      static void captureProjectedBounds(float partialTicks) {
         hasProjectedBounds = false;
         Entity t = currentTarget;
         if (t != null && !t.isUser && targetInWorld) {
            Vec3 pos = t.getPosition();
            Vec3 prev = t.getLastPosition();
            if (pos != null && prev != null) {
               int[] disp = client.getDisplaySize();
               int scaleFactor = Math.max(1, disp[2]);
               double ix = prev.x + (pos.x - prev.x) * partialTicks;
               double iy = prev.y + (pos.y - prev.y) * partialTicks;
               double iz = prev.z + (pos.z - prev.z) * partialTicks;
               double hw = Math.max(0.2, t.getWidth() * 0.5) + 0.1;
               double hh = Math.max(0.5, t.getHeight()) + 0.2;
               double minX = Double.MAX_VALUE;
               double minY = Double.MAX_VALUE;
               double maxX = -Double.MAX_VALUE;
               double maxY = -Double.MAX_VALUE;
               boolean anyValid = false;

               for (int xi = 0; xi < 2; xi++) {
                  double vx = ix + (xi == 0 ? -hw : hw);

                  for (int yi = 0; yi < 2; yi++) {
                     double vy = iy + (yi == 0 ? -0.05 : hh);

                     for (int zi = 0; zi < 2; zi++) {
                        double vz = iz + (zi == 0 ? -hw : hw);
                        Vec3 p = render.worldToScreen(vx, vy, vz, scaleFactor, partialTicks);
                        if (p != null && p.z >= 0.0 && p.z < 1.0) {
                           minX = Math.min(minX, p.x);
                           minY = Math.min(minY, p.y);
                           maxX = Math.max(maxX, p.x);
                           maxY = Math.max(maxY, p.y);
                           anyValid = true;
                        }
                     }
                  }
               }

               if (anyValid) {
                  hasProjectedBounds = true;
                  projMaxX = maxX;
                  projCenterY = maxY - (maxY - minY) * 0.5;
                  lastProjFrameMs = client.time();
               }
            }
         }
      }

      private static boolean resolveTargetPosition(RisePresentation.RiseTargetInfoModule mod, double boxH, RisePresentation.Vec2d outPos, float partialTicks) {
         Entity t = currentTarget;
         if (mod.followPlayer.isToggled() && t != null && !t.isUser) {
            if (client.time() - lastProjFrameMs > 50L) {
               captureProjectedBounds(partialTicks);
            }

            if (!hasProjectedBounds) {
               return false;
            }

            outPos.x = projMaxX;
            outPos.y = projCenterY - boxH * 0.5;
         } else {
            outPos.x = mod.dragBox.x;
            outPos.y = mod.dragBox.y;
         }

         lastRenderPosX = outPos.x;
         lastRenderPosY = outPos.y;
         return true;
      }

      static void onRender2D(RisePresentation.RiseTargetInfoModule mod, float partialTicks) {
         if (RisePresentation.isChatScreenOpen() && currentTarget == null) {
            Entity me = client.getPlayer();
            if (me != null) {
               currentTarget = me;
               targetInWorld = true;
               targetTimer.reset();
            }
         }

         Entity target = currentTarget;
         if (target != null) {
            String mode = mod.getModeName();
            if (!mode.equals(lastRenderedMode)) {
               lastRenderedMode = mode;
               healthAnim.setValue(0.0);
            }

            boolean expired = !targetInWorld || targetTimer.finished(1000L);
            float rawHp = Math.max(0.0F, target.getHealth());
            float maxHp = Math.max(1.0F, target.getMaxHealth());
            double displayHp = Math.min(!targetInWorld ? 0.0 : util.round(rawHp, 1), maxHp);
            int hurtTicks = Math.max(0, target.getHurtTime());
            double hurtOffset = hurtTicks == 0 ? 0.0 : RisePresentation.clampDouble((hurtTicks - partialTicks) * 0.5, 0.0, 9.0);
            Color hurtTint = RisePresentation.DrawUtil.mixColors(Color.RED, Color.WHITE, RisePresentation.clampDouble(hurtOffset / 9.0, 0.0, 1.0));
            String name = target.getName();
            if (name == null || name.isEmpty()) {
               name = "Target";
            }

            if ("BMS".equals(mode)) {
               renderBms(mod, target, name, rawHp, maxHp, displayHp, expired, partialTicks);
            } else if ("Compact".equals(mode)) {
               renderCompact(mod, target, name, rawHp, maxHp, displayHp, hurtOffset, hurtTint, expired, partialTicks);
            } else if ("Modern".equals(mode)) {
               renderModern(mod, target, name, rawHp, maxHp, displayHp, hurtOffset, hurtTint, expired, partialTicks);
            } else if ("Novoline".equals(mode)) {
               renderNovoline(mod, target, name, rawHp, maxHp, displayHp, expired, partialTicks);
            } else if ("Godly".equals(mode)) {
               renderGodly(mod, target, name, rawHp, maxHp, displayHp, hurtOffset, hurtTint, expired, partialTicks);
            } else if ("Creida Modern".equals(mode)) {
               renderCreidaModern(mod, target, name, rawHp, maxHp, displayHp, hurtOffset, hurtTint, expired, partialTicks);
            } else if ("Exhibition".equals(mode)) {
               renderExhibition(mod, target, name, rawHp, maxHp, displayHp, expired, partialTicks);
            } else if ("Wurst".equals(mode)) {
               renderWurst(mod, target, name, maxHp, displayHp, expired, partialTicks);
            }
         }
      }

      private static void renderBms(
         RisePresentation.RiseTargetInfoModule mod,
         final Entity target,
         final String name,
         final float rawHp,
         float maxHp,
         double displayHp,
         boolean expired,
         float partialTicks
      ) {
         openAnim.setDuration(expired ? 400L : 850L);
         openAnim.setEasing(expired ? RisePresentation.Easing.EASE_IN_BACK : RisePresentation.Easing.EASE_OUT_ELASTIC);
         openAnim.run(expired ? 0.0 : 1.0);
         final double scale = openAnim.value;
         if (!(scale <= 0.005)) {
            double barMaxW = 100.0;
            healthAnim.setEasing(RisePresentation.Easing.EASE_OUT_QUINT);
            healthAnim.setDuration(250L);
            healthAnim.run(displayHp / maxHp * 100.0);
            final double barCurW = RisePresentation.clampDouble(healthAnim.value, 0.0, 100.0);
            double boxW = 148.0;
            double boxH = 40.0;
            mod.dragBox.updateSize(148.0, 40.0);
            RisePresentation.Vec2d pos = new RisePresentation.Vec2d(0.0, 0.0);
            if (resolveTargetPosition(mod, 40.0, pos, partialTicks)) {
               final double x = pos.x;
               final double y = pos.y;
               final double cx = x + 74.0;
               final double cy = y + 20.0;
               final boolean inWorld = targetInWorld;
               final long pctRound = Math.round(displayHp / maxHp * 100.0);
               RisePresentation.ShaderPipeline.addBlur(
                  new Runnable() {
                     @Override
                     public void run() {
                        RisePresentation.DrawUtil.roundedRect(
                           RisePresentation.DrawUtil.scaledBoxX(cx, x, scale),
                           RisePresentation.DrawUtil.scaledBoxY(cy, y, scale),
                           143.5 * scale,
                           40.0 * scale,
                           6.0 * scale,
                           Color.BLACK
                        );
                     }
                  }
               );
               RisePresentation.ShaderPipeline.addBloom(
                  new Runnable() {
                     @Override
                     public void run() {
                        RisePresentation.DrawUtil.roundedRect(
                           RisePresentation.DrawUtil.scaledBoxX(cx, x + 0.5, scale),
                           RisePresentation.DrawUtil.scaledBoxY(cy, y, scale),
                           143.5 * scale,
                           40.0 * scale,
                           7.0 * scale,
                           RisePresentation.activeTheme.dropShadowColor()
                        );
                     }
                  }
               );
               RisePresentation.ShaderPipeline.addNormal(
                  1,
                  new Runnable() {
                     @Override
                     public void run() {
                        Color bg = RisePresentation.RiseTheme.backgroundShade;
                        Color c1 = RisePresentation.activeTheme.firstColor();
                        RisePresentation.DrawUtil.roundedGradientV(
                           RisePresentation.DrawUtil.scaledBoxX(cx, x, scale),
                           RisePresentation.DrawUtil.scaledBoxY(cy, y, scale),
                           144.0 * scale,
                           40.0 * scale,
                           6.0 * scale,
                           bg,
                           bg
                        );
                        gl.push();
                        gl.translate(cx * (1.0 - scale), cy * (1.0 - scale), 0.0);
                        gl.scale((float)scale, (float)scale, 1.0F);
                        RisePresentation.RiseFont.F22.drawShadow(name, x + 40.0, y + 8.0, Color.WHITE.getRGB());
                        RisePresentation.DrawUtil.dropShadow(3, x + 4.0, y + 4.0, 32.0, 32.0, 20.0, 5.0);
                        RisePresentation.DrawUtil.drawRoundedSkinHead(target, inWorld, rawHp, x + 4.0, y + 4.0, 32.0, 3.0, Color.WHITE, false, 3.0);
                        RisePresentation.DrawUtil.roundedRect(x + 40.0, y + 22.0, 100.0, 12.0, 2.0, Color.darkGray.darker());
                        gl.pop();
                        Color barCol = RisePresentation.Palette.withAlpha(c1, 100);
                        RisePresentation.DrawUtil.roundedGradientH(
                           RisePresentation.DrawUtil.scaledBoxX(cx, x + 40.0, scale),
                           RisePresentation.DrawUtil.scaledBoxY(cy, y + 22.0, scale),
                           barCurW * scale,
                           12.0 * scale,
                           2.0 * scale,
                           barCol,
                           barCol
                        );
                        gl.push();
                        gl.translate(cx * (1.0 - scale), cy * (1.0 - scale), 0.0);
                        gl.scale((float)scale, (float)scale, 1.0F);
                        RisePresentation.RiseFont.F22.drawCenteredShadow(pctRound + "%", x + 94.0, y + 24.0, Color.WHITE.getRGB());
                        gl.pop();
                     }
                  }
               );
            }
         }
      }

      private static void renderCompact(
         RisePresentation.RiseTargetInfoModule mod,
         final Entity target,
         final String name,
         final float rawHp,
         float maxHp,
         double displayHp,
         final double hurtOffset,
         final Color hurtTint,
         boolean expired,
         float partialTicks
      ) {
         openAnim.setDuration(expired ? 400L : 850L);
         openAnim.setEasing(expired ? RisePresentation.Easing.EASE_IN_BACK : RisePresentation.Easing.EASE_OUT_ELASTIC);
         openAnim.run(expired ? 0.0 : 1.0);
         final double scale = openAnim.value;
         if (!(scale <= 0.005)) {
            double nameW = RisePresentation.RiseFont.F18.width(name);
            final double barMaxW = Math.max(nameW + 15.0, 70.0);
            healthAnim.setEasing(RisePresentation.Easing.EASE_OUT_QUINT);
            healthAnim.setDuration(250L);
            healthAnim.run(displayHp / maxHp * barMaxW);
            final double barCurW = RisePresentation.clampDouble(healthAnim.value, 0.0, barMaxW);
            double boxW = 47.0 + barMaxW + 4.0 + 6.0;
            double boxH = 47.0;
            final double drawW = boxW - 3.5;
            double drawH = 42.0;
            mod.dragBox.updateSize(drawW, 42.0);
            RisePresentation.Vec2d pos = new RisePresentation.Vec2d(0.0, 0.0);
            if (resolveTargetPosition(mod, 42.0, pos, partialTicks)) {
               final double x = pos.x;
               final double y = pos.y;
               final double cx = x + boxW * 0.5;
               final double cy = y + 23.5;
               final boolean inWorld = targetInWorld;
               final boolean shadersOn = RisePresentation.interfaceModule != null && RisePresentation.interfaceModule.shaders.isToggled();
               RisePresentation.ShaderPipeline.addBlur(
                  new Runnable() {
                     @Override
                     public void run() {
                        RisePresentation.DrawUtil.roundedRect(
                           RisePresentation.DrawUtil.scaledBoxX(cx, x, scale),
                           RisePresentation.DrawUtil.scaledBoxY(cy, y, scale),
                           drawW * scale,
                           42.0 * scale,
                           8.0 * scale,
                           Color.BLACK
                        );
                     }
                  }
               );
               RisePresentation.ShaderPipeline.addBloom(
                  new Runnable() {
                     @Override
                     public void run() {
                        RisePresentation.DrawUtil.roundedGradientOutline(
                           RisePresentation.DrawUtil.scaledBoxX(cx, x, scale),
                           RisePresentation.DrawUtil.scaledBoxY(cy, y, scale),
                           drawW * scale,
                           42.0 * scale,
                           7.0 * scale,
                           3.0 * scale,
                           RisePresentation.activeTheme.firstColor(),
                           RisePresentation.activeTheme.secondColor()
                        );
                     }
                  }
               );
               RisePresentation.ShaderPipeline.addNormal(
                  0,
                  new Runnable() {
                     @Override
                     public void run() {
                        Color bg = RisePresentation.RiseTheme.backgroundShade;
                        Color c1 = RisePresentation.activeTheme.firstColor();
                        Color c2 = RisePresentation.activeTheme.secondColor();
                        double sx = RisePresentation.DrawUtil.scaledBoxX(cx, x, scale);
                        double sy = RisePresentation.DrawUtil.scaledBoxY(cy, y, scale);
                        if (!shadersOn) {
                           RisePresentation.DrawUtil.roundedRect(sx, sy, drawW * scale, 42.0 * scale, 8.0 * scale, bg);
                        }

                        RisePresentation.DrawUtil.roundedGradientOutline(
                           sx,
                           sy,
                           drawW * scale,
                           42.0 * scale,
                           8.0 * scale,
                           0.75 * scale,
                           RisePresentation.Palette.withAlpha(c1, 200),
                           RisePresentation.Palette.withAlpha(c2, 200)
                        );
                        double barX = x + 45.5;
                        double barY = y + 27.0;
                        Color barBgTop = RisePresentation.Palette.withAlpha(bg, (int)(bg.getAlpha() / 1.7F));
                        RisePresentation.DrawUtil.roundedGradientV(
                           RisePresentation.DrawUtil.scaledBoxX(cx, barX, scale),
                           RisePresentation.DrawUtil.scaledBoxY(cy, barY, scale),
                           barMaxW * scale,
                           6.0 * scale,
                           3.0 * scale,
                           barBgTop,
                           bg
                        );
                        RisePresentation.DrawUtil.roundedGradientH(
                           RisePresentation.DrawUtil.scaledBoxX(cx, barX, scale),
                           RisePresentation.DrawUtil.scaledBoxY(cy, barY, scale),
                           barCurW * scale,
                           6.0 * scale,
                           3.0 * scale,
                           c2,
                           c1
                        );
                        gl.push();
                        gl.translate(cx * (1.0 - scale), cy * (1.0 - scale), 0.0);
                        gl.scale((float)scale, (float)scale, 1.0F);
                        RisePresentation.RiseFont.F18.drawShadow(name, barX, y + 11.0, Color.WHITE.getRGB());
                        RisePresentation.RiseFont.F18.drawCenteredShadow(String.valueOf(Math.round(rawHp)), x + 35.0 + barMaxW + 4.5, y + 11.0, c2.getRGB());
                        gl.pop();
                     }
                  }
               );
               RisePresentation.ShaderPipeline.addNormal(1, new Runnable() {
                  @Override
                  public void run() {
                     gl.push();
                     gl.translate(cx * (1.0 - scale), cy * (1.0 - scale), 0.0);
                     gl.scale((float)scale, (float)scale, 1.0F);
                     double hx = x + 3.5 + hurtOffset * 0.5;
                     double hy = y + 3.5 + hurtOffset * 0.5;
                     double hs = 35.0 - hurtOffset;
                     double r2 = RisePresentation.getInterfaceRounding() * 2.0;
                     RisePresentation.DrawUtil.dropShadow(3, hx, hy, hs, hs, 20.0, r2);
                     RisePresentation.DrawUtil.drawRoundedSkinHead(target, inWorld, rawHp, hx, hy, hs, r2, hurtTint, true, r2);
                     gl.pop();
                  }
               });
            }
         }
      }

      private static void renderModern(
         RisePresentation.RiseTargetInfoModule mod,
         final Entity target,
         final String name,
         final float rawHp,
         float maxHp,
         double displayHp,
         final double hurtOffset,
         final Color hurtTint,
         boolean expired,
         float partialTicks
      ) {
         openAnim.setDuration(expired ? 400L : 850L);
         openAnim.setEasing(expired ? RisePresentation.Easing.EASE_IN_BACK : RisePresentation.Easing.EASE_OUT_ELASTIC);
         openAnim.run(expired ? 0.0 : 1.0);
         final double scale = openAnim.value;
         if (!(scale <= 0.005)) {
            float winScore = getWinAdvantage(target);
            final String statusStr = winScore > 0.0F ? "Winning:" : "Losing:";
            final double statusW = RisePresentation.RiseFont.F22.width(statusStr);
            double nameW = RisePresentation.RiseFont.F22.width(name);
            final String hpStr = String.valueOf(displayHp);
            double hpW = RisePresentation.RiseFont.F22.width(hpStr);
            final double barMaxW = Math.max(statusW + nameW + 35.0 - hpW, 65.0);
            healthAnim.setEasing(RisePresentation.Easing.EASE_OUT_QUINT);
            healthAnim.setDuration(250L);
            healthAnim.run(displayHp / maxHp * barMaxW);
            final double barCurW = RisePresentation.clampDouble(healthAnim.value, 0.0, barMaxW);
            final double boxW = 48.0 + barMaxW + 4.0 + hpW + 8.0;
            double boxH = 48.0;
            mod.dragBox.updateSize(boxW, 48.0);
            RisePresentation.Vec2d pos = new RisePresentation.Vec2d(0.0, 0.0);
            if (resolveTargetPosition(mod, 48.0, pos, partialTicks)) {
               final double x = pos.x;
               final double y = pos.y;
               final double cx = x + boxW * 0.5;
               final double cy = y + 24.0;
               final boolean inWorld = targetInWorld;
               final String bgMode = mod.getBgModeName();
               RisePresentation.ShaderPipeline.addBlur(
                  new Runnable() {
                     @Override
                     public void run() {
                        RisePresentation.DrawUtil.roundedRect(
                           RisePresentation.DrawUtil.scaledBoxX(cx, x, scale),
                           RisePresentation.DrawUtil.scaledBoxY(cy, y, scale),
                           (boxW - 1.0) * scale,
                           48.0 * scale,
                           16.0 * scale,
                           Color.BLACK
                        );
                     }
                  }
               );
               RisePresentation.ShaderPipeline.addBloom(
                  new Runnable() {
                     @Override
                     public void run() {
                        RisePresentation.DrawUtil.roundedRect(
                           RisePresentation.DrawUtil.scaledBoxX(cx, x + 0.5, scale),
                           RisePresentation.DrawUtil.scaledBoxY(cy, y + 0.5, scale),
                           (boxW - 2.0) * scale,
                           47.0 * scale,
                           17.0 * scale,
                           RisePresentation.activeTheme.dropShadowColor()
                        );
                     }
                  }
               );
               RisePresentation.ShaderPipeline.addNormal(
                  0,
                  new Runnable() {
                     @Override
                     public void run() {
                        Color bg1 = RisePresentation.RiseTheme.backgroundShade;
                        Color bg2 = RisePresentation.RiseTheme.backgroundShade;
                        Color c1 = RisePresentation.activeTheme.firstColor();
                        Color c2 = RisePresentation.activeTheme.secondColor();
                        if ("Tint".equals(bgMode)) {
                           Color t1 = RisePresentation.activeTheme.accentAt(x, y);
                           Color t2 = RisePresentation.activeTheme.accentAt(x, y + 48.0);
                           bg1 = new Color(t1.getRed() / 5, t1.getGreen() / 5, t1.getBlue() / 5, 128);
                           bg2 = new Color(t2.getRed() / 5, t2.getGreen() / 5, t2.getBlue() / 5, 128);
                        } else if ("Solid".equals(bgMode)) {
                           Color f1 = RisePresentation.activeTheme.firstColor();
                           Color f2 = RisePresentation.activeTheme.secondColor();
                           bg1 = new Color(f1.getRed(), f1.getGreen(), f1.getBlue(), 128);
                           bg2 = new Color(f2.getRed(), f2.getGreen(), f2.getBlue(), 128);
                           c1 = new Color(255, 255, 255);
                           c2 = new Color(164, 164, 164);
                        }

                        RisePresentation.DrawUtil.roundedGradientV(
                           RisePresentation.DrawUtil.scaledBoxX(cx, x, scale),
                           RisePresentation.DrawUtil.scaledBoxY(cy, y, scale),
                           (boxW - 1.0) * scale,
                           48.0 * scale,
                           16.0 * scale,
                           bg1,
                           bg2
                        );
                        double barX = x + 47.0;
                        double barY = y + 29.0;
                        Color barBgTop = RisePresentation.Palette.withAlpha(
                           RisePresentation.RiseTheme.backgroundShade, (int)(RisePresentation.RiseTheme.backgroundShade.getAlpha() / 1.7F)
                        );
                        RisePresentation.DrawUtil.roundedGradientV(
                           RisePresentation.DrawUtil.scaledBoxX(cx, barX, scale),
                           RisePresentation.DrawUtil.scaledBoxY(cy, barY, scale),
                           barMaxW * scale,
                           6.0 * scale,
                           3.0 * scale,
                           barBgTop,
                           RisePresentation.RiseTheme.backgroundShade
                        );
                        RisePresentation.DrawUtil.roundedGradientV(
                           RisePresentation.DrawUtil.scaledBoxX(cx, barX, scale),
                           RisePresentation.DrawUtil.scaledBoxY(cy, barY, scale),
                           barCurW * scale,
                           6.0 * scale,
                           3.0 * scale,
                           c2,
                           c1
                        );
                        gl.push();
                        gl.translate(cx * (1.0 - scale), cy * (1.0 - scale), 0.0);
                        gl.scale((float)scale, (float)scale, 1.0F);
                        RisePresentation.RiseFont.F22.drawShadow(statusStr, barX, y + 14.0, Color.WHITE.getRGB());
                        RisePresentation.RiseFont.F22.drawShadow(name, barX + statusW + 3.0, y + 14.5, c1.getRGB());
                        RisePresentation.RiseFont.F22.drawShadow(hpStr, barX + barMaxW + 4.0, y + 28.0, c1.getRGB());
                        gl.pop();
                     }
                  }
               );
               RisePresentation.ShaderPipeline.addNormal(1, new Runnable() {
                  @Override
                  public void run() {
                     gl.push();
                     gl.translate(cx * (1.0 - scale), cy * (1.0 - scale), 0.0);
                     gl.scale((float)scale, (float)scale, 1.0F);
                     double hx = x + 8.0 + hurtOffset * 0.5;
                     double hy = y + 8.0 + hurtOffset * 0.5;
                     double hs = 32.0 - hurtOffset;
                     double r2 = RisePresentation.getInterfaceRounding() * 2.0;
                     RisePresentation.DrawUtil.dropShadow(3, hx, hy, hs, hs, 20.0, r2);
                     RisePresentation.DrawUtil.drawRoundedSkinHead(target, inWorld, rawHp, hx, hy, hs, r2, hurtTint, true, r2);
                     gl.pop();
                  }
               });
            }
         }
      }

      private static void renderNovoline(
         RisePresentation.RiseTargetInfoModule mod,
         final Entity target,
         final String name,
         final float rawHp,
         float maxHp,
         double displayHp,
         boolean expired,
         float partialTicks
      ) {
         if (expired) {
            novoLagAnim.reset();
            novoWidthAnim.reset();
            lastNovoEntityId = -1;
         } else {
            double nameW = RisePresentation.RiseFont.VANILLA.width(name);
            double targetW = 74.0 + nameW;
            if (lastNovoEntityId != target.entityId) {
               novoWidthAnim.setValue(lastNovoWidth <= 1.0 ? targetW : lastNovoWidth);
               novoWidthAnim.reset();
               novoWidthAnim.run(targetW);
               lastNovoEntityId = target.entityId;
            } else {
               novoWidthAnim.run(targetW);
            }

            final double curW = novoWidthAnim.value <= 1.0 ? targetW : novoWidthAnim.value;
            lastNovoWidth = curW;
            double boxH = 42.0;
            mod.dragBox.updateSize(targetW, 42.0);
            RisePresentation.Vec2d pos = new RisePresentation.Vec2d(0.0, 0.0);
            if (resolveTargetPosition(mod, 42.0, pos, partialTicks)) {
               final double x = pos.x;
               final double y = pos.y;
               final double barMaxW = 26.0 + nameW;
               final double barCurW = RisePresentation.clampDouble(barMaxW * (displayHp / maxHp), 0.0, barMaxW);
               novoLagAnim.setEasing(RisePresentation.Easing.EASE_OUT_SINE);
               novoLagAnim.setDuration(500L);
               novoLagAnim.run(barCurW);
               final double lagW = RisePresentation.clampDouble(novoLagAnim.value, 0.0, barMaxW);
               double pct = RisePresentation.clampDouble(displayHp / maxHp * 100.0, 0.0, 100.0);
               long tenths = Math.round(pct * 10.0);
               final String pctStr = tenths / 10L + "." + Math.abs(tenths % 10L) + "%";
               final double pctW = RisePresentation.RiseFont.VANILLA.width(pctStr);
               final boolean inWorld = targetInWorld;
               RisePresentation.ShaderPipeline.addBloom(new Runnable() {
                  @Override
                  public void run() {
                     Color lagCol = RisePresentation.DrawUtil.mixColors(RisePresentation.activeTheme.secondColor(), Color.BLACK, 0.5);
                     RisePresentation.DrawUtil.rect(x + 44.0, y + 22.0, barCurW, 11.0, RisePresentation.activeTheme.firstColor());
                     RisePresentation.DrawUtil.rect(x + 44.0, y + 22.0, lagW, 11.0, lagCol);
                  }
               });
               RisePresentation.ShaderPipeline.addNormal(1, new Runnable() {
                  @Override
                  public void run() {
                     Color lagCol = RisePresentation.DrawUtil.mixColors(RisePresentation.activeTheme.secondColor(), Color.BLACK, 0.5);
                     RisePresentation.DrawUtil.rect(x, y, curW, 42.0, new Color(40, 40, 40, 255));
                     RisePresentation.RiseFont.VANILLA.drawShadow(name, x + 44.0, y + 10.0, Color.WHITE.getRGB());
                     RisePresentation.DrawUtil.rect(x + 44.0, y + 22.0, barMaxW, 11.0, new Color(21, 21, 21, 150));
                     RisePresentation.DrawUtil.rect(x + 44.0, y + 22.0, lagW, 11.0, lagCol);
                     RisePresentation.DrawUtil.rect(x + 44.0, y + 22.0, barCurW, 11.0, RisePresentation.activeTheme.firstColor());
                     RisePresentation.RiseFont.VANILLA.drawShadow(pctStr, x + 44.0 + barMaxW * 0.5 - pctW * 0.5, y + 24.5, Color.WHITE.getRGB());
                     RisePresentation.DrawUtil.drawFlatSkinHead(target, inWorld, rawHp, (int)(x + 1.0), (int)(y + 1.0), 40.0);
                  }
               });
            }
         }
      }

      private static void renderGodly(
         RisePresentation.RiseTargetInfoModule mod,
         final Entity target,
         final String name,
         final float rawHp,
         float maxHp,
         double displayHp,
         final double hurtOffset,
         final Color hurtTint,
         boolean expired,
         float partialTicks
      ) {
         openAnim.setDuration(expired ? 400L : 850L);
         openAnim.setEasing(expired ? RisePresentation.Easing.EASE_IN_BACK : RisePresentation.Easing.EASE_OUT_ELASTIC);
         openAnim.run(expired ? 0.0 : 1.0);
         final double scale = openAnim.value;
         if (!(scale <= 0.005)) {
            double nameW = RisePresentation.RiseFont.F18.width(name);
            final double barMaxW = Math.max(nameW + 15.0, 70.0);
            healthAnim.setEasing(RisePresentation.Easing.EASE_OUT_QUINT);
            healthAnim.setDuration(250L);
            healthAnim.run(displayHp / maxHp * barMaxW);
            final double barCurW = RisePresentation.clampDouble(healthAnim.value, 0.0, barMaxW);
            double boxW = 44.0 + barMaxW + 4.0 + 6.0;
            double boxH = 44.0;
            final double drawW = boxW - 3.5;
            double drawH = 40.0;
            mod.dragBox.updateSize(drawW, 40.0);
            RisePresentation.Vec2d pos = new RisePresentation.Vec2d(0.0, 0.0);
            if (resolveTargetPosition(mod, 40.0, pos, partialTicks)) {
               final double x = pos.x;
               final double y = pos.y;
               final double cx = x + boxW * 0.5;
               final double cy = y + 22.0;
               final boolean inWorld = targetInWorld;
               RisePresentation.ShaderPipeline.addBlur(
                  new Runnable() {
                     @Override
                     public void run() {
                        RisePresentation.DrawUtil.roundedRect(
                           RisePresentation.DrawUtil.scaledBoxX(cx, x, scale),
                           RisePresentation.DrawUtil.scaledBoxY(cy, y, scale),
                           drawW * scale,
                           40.0 * scale,
                           8.0 * scale,
                           Color.BLACK
                        );
                     }
                  }
               );
               RisePresentation.ShaderPipeline.addNormal(
                  0,
                  new Runnable() {
                     @Override
                     public void run() {
                        Color bg = RisePresentation.RiseTheme.backgroundShade;
                        Color c1 = RisePresentation.activeTheme.firstColor();
                        Color c2 = RisePresentation.activeTheme.secondColor();
                        RisePresentation.DrawUtil.roundedRect(
                           RisePresentation.DrawUtil.scaledBoxX(cx, x, scale),
                           RisePresentation.DrawUtil.scaledBoxY(cy, y, scale),
                           drawW * scale,
                           40.0 * scale,
                           8.0 * scale,
                           bg
                        );
                        double barX = x + 42.5;
                        double barY = y + 28.0;
                        Color barBgTop = RisePresentation.Palette.withAlpha(bg, (int)(bg.getAlpha() / 1.7F));
                        RisePresentation.DrawUtil.roundedGradientV(
                           RisePresentation.DrawUtil.scaledBoxX(cx, barX, scale),
                           RisePresentation.DrawUtil.scaledBoxY(cy, barY, scale),
                           barMaxW * scale,
                           6.0 * scale,
                           3.0 * scale,
                           barBgTop,
                           bg
                        );
                        RisePresentation.DrawUtil.roundedGradientH(
                           RisePresentation.DrawUtil.scaledBoxX(cx, barX, scale),
                           RisePresentation.DrawUtil.scaledBoxY(cy, barY, scale),
                           barCurW * scale,
                           6.0 * scale,
                           3.0 * scale,
                           c2,
                           c1
                        );
                        gl.push();
                        gl.translate(cx * (1.0 - scale), cy * (1.0 - scale), 0.0);
                        gl.scale((float)scale, (float)scale, 1.0F);
                        RisePresentation.RiseFont.F18.drawShadow(name, barX, y + 8.0, c1.getRGB());
                        RisePresentation.RiseFont.VANILLA.drawShadow("§4❤", x + 43.0, y + 17.5, -1);
                        double heartW = RisePresentation.RiseFont.VANILLA.width("❤");
                        RisePresentation.RiseFont.F18.drawShadow(String.valueOf(Math.round(rawHp)), x + 43.0 + heartW + 3.0, y + 18.0, -1);
                        gl.pop();
                     }
                  }
               );
               RisePresentation.ShaderPipeline.addNormal(1, new Runnable() {
                  @Override
                  public void run() {
                     gl.push();
                     gl.translate(cx * (1.0 - scale), cy * (1.0 - scale), 0.0);
                     gl.scale((float)scale, (float)scale, 1.0F);
                     double hx = x + 4.0 + hurtOffset * 0.5;
                     double hy = y + 4.0 + hurtOffset * 0.5;
                     double hs = 32.0 - hurtOffset;
                     double r2 = RisePresentation.getInterfaceRounding() * 2.0;
                     RisePresentation.DrawUtil.dropShadow(3, hx, hy, hs, hs, 20.0, r2);
                     RisePresentation.DrawUtil.drawRoundedSkinHead(target, inWorld, rawHp, hx, hy, hs, r2, hurtTint, true, r2);
                     gl.pop();
                  }
               });
            }
         }
      }

      private static void renderCreidaModern(
         RisePresentation.RiseTargetInfoModule mod,
         final Entity target,
         final String name,
         final float rawHp,
         float maxHp,
         double displayHp,
         final double hurtOffset,
         final Color hurtTint,
         boolean expired,
         float partialTicks
      ) {
         openAnim.setDuration(expired ? 400L : 850L);
         openAnim.setEasing(expired ? RisePresentation.Easing.EASE_IN_BACK : RisePresentation.Easing.EASE_OUT_ELASTIC);
         openAnim.run(expired ? 0.0 : 1.0);
         final double scale = openAnim.value;
         if (!(scale <= 0.005)) {
            final String hpStr = String.valueOf(displayHp);
            double nameW = RisePresentation.RiseFont.F22.width(name);
            double hpW = RisePresentation.RiseFont.F22.width(hpStr);
            final double barMaxW = Math.max(nameW + 35.0 - hpW, 75.0);
            healthAnim.setEasing(RisePresentation.Easing.EASE_OUT_QUINT);
            healthAnim.setDuration(250L);
            healthAnim.run(displayHp / maxHp * barMaxW);
            final double barCurW = RisePresentation.clampDouble(healthAnim.value, 0.0, barMaxW);
            creidaHurtAnim.setEasing(RisePresentation.Easing.EASE_IN_OUT_CUBIC);
            creidaHurtAnim.setDuration(300L);
            creidaHurtAnim.run(hurtOffset * 0.5);
            final double hAnim = creidaHurtAnim.value;
            final double boxW = 52.0 + barMaxW + 4.0 + hpW + 10.0;
            double boxH = 42.0;
            mod.dragBox.updateSize(boxW + 2.0, 47.0);
            RisePresentation.Vec2d pos = new RisePresentation.Vec2d(0.0, 0.0);
            if (resolveTargetPosition(mod, 47.0, pos, partialTicks)) {
               final double x = pos.x;
               final double y = pos.y;
               final double cx = x + boxW * 0.5;
               final double cy = y + 21.0;
               final boolean inWorld = targetInWorld;
               final String bgMode = mod.getBgModeName();
               final String label = RisePresentation.Loc.tr("ui.targethud.name");
               RisePresentation.ShaderPipeline.addBlur(
                  new Runnable() {
                     @Override
                     public void run() {
                        RisePresentation.DrawUtil.roundedRect(
                           RisePresentation.DrawUtil.scaledBoxX(cx, x + 3.0, scale),
                           RisePresentation.DrawUtil.scaledBoxY(cy, y + 5.0, scale),
                           (boxW - 1.0) * scale,
                           42.0 * scale,
                           11.0 * scale,
                           Color.BLACK
                        );
                     }
                  }
               );
               RisePresentation.ShaderPipeline.addBloom(
                  new Runnable() {
                     @Override
                     public void run() {
                        RisePresentation.DrawUtil.roundedRect(
                           RisePresentation.DrawUtil.scaledBoxX(cx, x + 3.5, scale),
                           RisePresentation.DrawUtil.scaledBoxY(cy, y + 5.5, scale),
                           (boxW - 2.0) * scale,
                           41.0 * scale,
                           12.0 * scale,
                           RisePresentation.activeTheme.dropShadowColor()
                        );
                        RisePresentation.DrawUtil.roundedGradientH(
                           RisePresentation.DrawUtil.scaledBoxX(cx, x + 48.0, scale),
                           RisePresentation.DrawUtil.scaledBoxY(cy, y + 31.0, scale),
                           barCurW * scale,
                           6.0 * scale,
                           3.0 * scale,
                           RisePresentation.Palette.withAlpha(RisePresentation.activeTheme.secondColor(), 255),
                           RisePresentation.Palette.withAlpha(RisePresentation.activeTheme.firstColor(), 255)
                        );
                     }
                  }
               );
               RisePresentation.ShaderPipeline.addNormal(
                  0,
                  new Runnable() {
                     @Override
                     public void run() {
                        Color bg1 = RisePresentation.RiseTheme.backgroundShade;
                        Color bg2 = RisePresentation.RiseTheme.backgroundShade;
                        Color c1 = RisePresentation.activeTheme.firstColor();
                        Color c2 = RisePresentation.activeTheme.secondColor();
                        if ("Tint".equals(bgMode)) {
                           Color t1 = RisePresentation.activeTheme.accentAt(x, y);
                           Color t2 = RisePresentation.activeTheme.accentAt(x, y + 42.0);
                           bg1 = new Color(t1.getRed() / 5, t1.getGreen() / 5, t1.getBlue() / 5, 128);
                           bg2 = new Color(t2.getRed() / 5, t2.getGreen() / 5, t2.getBlue() / 5, 128);
                        } else if ("Solid".equals(bgMode)) {
                           Color f1 = RisePresentation.activeTheme.firstColor();
                           Color f2 = RisePresentation.activeTheme.secondColor();
                           bg1 = new Color(f1.getRed(), f1.getGreen(), f1.getBlue(), 128);
                           bg2 = new Color(f2.getRed(), f2.getGreen(), f2.getBlue(), 128);
                           c1 = new Color(255, 255, 255);
                           c2 = new Color(164, 164, 164);
                        }

                        RisePresentation.DrawUtil.roundedGradientV(
                           RisePresentation.DrawUtil.scaledBoxX(cx, x + 3.0, scale),
                           RisePresentation.DrawUtil.scaledBoxY(cy, y + 5.0, scale),
                           (boxW - 1.0) * scale,
                           42.0 * scale,
                           11.0 * scale,
                           bg1,
                           bg2
                        );
                        double barX = x + 48.0;
                        double barY = y + 31.0;
                        Color barBgTop = RisePresentation.Palette.withAlpha(
                           RisePresentation.RiseTheme.backgroundShade, (int)(RisePresentation.RiseTheme.backgroundShade.getAlpha() / 1.7F)
                        );
                        RisePresentation.DrawUtil.roundedGradientV(
                           RisePresentation.DrawUtil.scaledBoxX(cx, barX, scale),
                           RisePresentation.DrawUtil.scaledBoxY(cy, barY, scale),
                           barMaxW * scale,
                           6.5 * scale,
                           3.5 * scale,
                           barBgTop,
                           RisePresentation.RiseTheme.backgroundShade
                        );
                        RisePresentation.DrawUtil.roundedGradientH(
                           RisePresentation.DrawUtil.scaledBoxX(cx, barX, scale),
                           RisePresentation.DrawUtil.scaledBoxY(cy, barY, scale),
                           barCurW * scale,
                           6.5 * scale,
                           3.5 * scale,
                           c2,
                           c1
                        );
                        gl.push();
                        gl.translate(cx * (1.0 - scale), cy * (1.0 - scale), 0.0);
                        gl.scale((float)scale, (float)scale, 1.0F);
                        RisePresentation.RiseFont.F22.drawShadow(label, barX, y + 16.0, Color.WHITE.getRGB());
                        RisePresentation.RiseFont.F22.drawShadow(name, barX + RisePresentation.RiseFont.F22.width(label) + 3.0, y + 16.5, c1.getRGB());
                        RisePresentation.RiseFont.F22.drawShadow(hpStr, barX + barMaxW + 4.0, y + 30.0, c1.getRGB());
                        gl.pop();
                     }
                  }
               );
               RisePresentation.ShaderPipeline.addNormal(
                  1,
                  new Runnable() {
                     @Override
                     public void run() {
                        gl.push();
                        gl.translate(cx * (1.0 - scale), cy * (1.0 - scale), 0.0);
                        gl.scale((float)scale, (float)scale, 1.0F);
                        double r2 = RisePresentation.getInterfaceRounding() * 2.0;
                        RisePresentation.DrawUtil.dropShadow(3, x + 10.0 + hAnim, y + 10.0 + hAnim, 32.0 - hurtOffset, 32.0 - hurtOffset, 20.0, r2);
                        double hOff = hAnim == 0.0 ? 1.0 : hAnim;
                        RisePresentation.DrawUtil.drawRoundedSkinHead(
                           target, inWorld, rawHp, x + 10.0 + hOff * 0.5, y + 10.0 + hOff * 0.5, 32.0 - hOff * 0.5, 7.0, hurtTint, true, r2
                        );
                        gl.pop();
                     }
                  }
               );
            }
         }
      }

      private static Color getExhibitionHealthColor(float hp, float maxHp) {
         Color c = new Color(0, 165, 0);
         if (hp < maxHp / 1.5F) {
            c = new Color(200, 200, 0);
         }

         if (hp < maxHp / 2.5F) {
            c = new Color(200, 155, 0);
         }

         if (hp < maxHp / 4.0F) {
            c = new Color(120, 0, 0);
         }

         return c;
      }

      private static void renderExhibition(
         RisePresentation.RiseTargetInfoModule mod,
         final Entity target,
         final String name,
         final float rawHp,
         final float maxHp,
         final double displayHp,
         boolean expired,
         float partialTicks
      ) {
         if (!expired) {
            double boxW = 140.0;
            double boxH = 50.0;
            mod.dragBox.updateSize(140.0, 50.0);
            RisePresentation.Vec2d pos = new RisePresentation.Vec2d(0.0, 0.0);
            if (resolveTargetPosition(mod, 50.0, pos, partialTicks)) {
               final double x = pos.x;
               final double y = pos.y;
               Entity me = client.getPlayer();
               long distVal = 0L;
               if (me != null && me.getPosition() != null) {
                  distVal = Math.round(target.distanceTo(me.getPosition()));
               }

               final String subLine = RisePresentation.applyFontPrefix("HP: " + Math.round(rawHp) + " | Dist: " + distVal);
               RisePresentation.ShaderPipeline.addNormal(
                  1,
                  new Runnable() {
                     @Override
                     public void run() {
                        RisePresentation.DrawUtil.rect(x, y, 140.0, 50.0, new Color(0, 0, 0));
                        RisePresentation.DrawUtil.rect(x + 0.5, y + 0.5, 139.0, 49.0, new Color(60, 60, 60));
                        RisePresentation.DrawUtil.rect(x + 1.5, y + 1.5, 137.0, 47.0, new Color(0, 0, 0));
                        RisePresentation.DrawUtil.rect(x + 2.0, y + 2.0, 136.0, 46.0, new Color(25, 25, 24));
                        RisePresentation.RiseFont.VANILLA.draw(name, x + 40.0, y + 6.0, Color.WHITE.getRGB());
                        RenderUtils.setAlphaLimit(0.0F);
                        RiseText.draw(subLine, (float)(x + 40.0), (float)(y + 17.0), 0.7F, Color.WHITE.getRGB(), false);
                        Color barCol = RisePresentation.TargetInfoEngine.getExhibitionHealthColor(rawHp, maxHp);
                        double bx = x + 40.0;
                        RisePresentation.DrawUtil.rect(bx, y + 25.0, 91.0, 5.0, RisePresentation.Palette.withAlpha(barCol, 50));
                        RisePresentation.DrawUtil.rect(bx, y + 25.0, 91.0 * RisePresentation.clampDouble(displayHp / maxHp, 0.0, 1.0), 6.0, barCol);
                        RisePresentation.DrawUtil.rect(bx, y + 25.0, 91.0, 1.0, Color.BLACK);
                        RisePresentation.DrawUtil.rect(bx, y + 30.0, 91.0, 1.0, Color.BLACK);

                        for (int i = 0; i < 10; i++) {
                           RisePresentation.DrawUtil.rect(bx + 10.0 * i, y + 25.0, 1.0, 6.0, Color.BLACK);
                        }

                        ItemStack held = target.getHeldItem();
                        if (held != null) {
                           render.item(held, (float)bx, (float)(y + 31.0), 1.0F);
                        }

                        for (int slot = 0; slot < 4; slot++) {
                           ItemStack arm = target.getArmorInSlot(3 - slot);
                           if (arm != null) {
                              render.item(arm, (float)(bx + 15.0 * (slot + 1)), (float)(y + 31.0), 1.0F);
                           }
                        }

                        gl.resetColor();
                        render.entityGui(
                           target,
                           (int)Math.round(x + 20.0),
                           (int)Math.round(y + 44.0),
                           -25.0F,
                           -RisePresentation.clampFloat(target.getPitch() * 0.5F, -30.0F, 30.0F),
                           20
                        );
                        RisePresentation.DrawUtil.resetGlState();
                     }
                  }
               );
            }
         }
      }

      private static void renderWurst(
         RisePresentation.RiseTargetInfoModule mod,
         Entity target,
         final String name,
         final float maxHp,
         final double displayHp,
         boolean expired,
         float partialTicks
      ) {
         if (!expired) {
            double boxW = 185.0;
            double boxH = 34.0;
            mod.dragBox.updateSize(185.0, 34.0);
            RisePresentation.Vec2d pos = new RisePresentation.Vec2d(0.0, 0.0);
            if (resolveTargetPosition(mod, 34.0, pos, partialTicks)) {
               final double x = pos.x;
               final double y = pos.y;
               RisePresentation.ShaderPipeline.addNormal(1, new Runnable() {
                  @Override
                  public void run() {
                     RisePresentation.DrawUtil.rect(x, y, 185.0, 34.0, new Color(255, 255, 255, 100));
                     RisePresentation.RiseFont.VANILLA.draw(RisePresentation.Loc.tr("ui.targethud.name") + " " + name, x + 4.0, y + 4.0, Color.BLACK.getRGB());
                     RisePresentation.DrawUtil.rect(x + 4.0, y + 16.0, 177.0 * RisePresentation.clampDouble(displayHp / maxHp, 0.0, 1.0), 10.0, Color.ORANGE);
                  }
               });
            }
         }
      }

      private static float getWinAdvantage(Entity target) {
         long now = client.time();
         if (now - lastWinCalcMs > 200L) {
            cachedWinAdvantage = simulateCombatAdvantage(target);
            lastWinCalcMs = now;
         }

         return cachedWinAdvantage;
      }

      private static float simulateCombatAdvantage(Entity target) {
         Entity me = client.getPlayer();
         if (me != null && target != null && target.isLiving) {
            float myHp = Math.max(0.1F, me.getHealth());
            float theirHp = Math.max(0.1F, target.getHealth());
            float myDmg = estimateHitDamage(me, target);
            float theirDmg = estimateHitDamage(target, me);
            if (myDmg <= 0.01F && theirDmg <= 0.01F) {
               return 0.0F;
            }

            int steps;
            for (steps = 0; myHp > 0.0F && theirHp > 0.0F && steps < 256; steps++) {
               theirHp -= myDmg;
               myHp -= theirDmg;
            }

            return steps >= 256 ? myDmg - theirDmg : myHp - theirHp;
         } else {
            return 0.0F;
         }
      }

      private static float estimateHitDamage(Entity attacker, Entity defender) {
         float dmg = 1.0F;
         ItemStack held = attacker.getHeldItem();
         if (held != null && held.name != null) {
            dmg = baseWeaponDamage(held.name);
            int sharp = getEnchantLevel(held, "sharpness");
            if (sharp > 0) {
               dmg += sharp * 1.25F;
            }
         }

         int strengthAmp = getPotionAmplifierPlusOne(attacker, 5);
         if (strengthAmp > 0) {
            dmg += strengthAmp * 3.0F;
         }

         if (defender.isPlayer) {
            float armorPoints = estimateArmorPoints(defender);
            float armorRed = Math.min(armorPoints * 0.04F, 0.8F);
            dmg *= 1.0F - armorRed;
            int epfTotal = estimateProtectionEpf(defender);
            int cappedEpf = Math.min(20, (int)Math.ceil(Math.min(25, epfTotal) * 0.75F));
            if (cappedEpf > 0) {
               dmg *= 1.0F - cappedEpf * 0.04F;
            }
         }

         int resistAmp = getPotionAmplifierPlusOne(defender, 11);
         if (resistAmp > 0) {
            dmg *= 1.0F - Math.min(resistAmp * 0.2F, 0.8F);
         }

         if (Float.isNaN(dmg) || Float.isInfinite(dmg)) {
            dmg = 1.0F;
         }

         return Math.max(0.01F, dmg);
      }

      private static float baseWeaponDamage(String itemName) {
         String n = itemName.toLowerCase();
         if (n.endsWith("_sword")) {
            if (n.startsWith("diamond")) {
               return 8.0F;
            } else if (n.startsWith("iron")) {
               return 7.0F;
            } else {
               return n.startsWith("stone") ? 6.0F : 5.0F;
            }
         } else if (n.endsWith("_axe")) {
            if (n.startsWith("diamond")) {
               return 7.0F;
            } else if (n.startsWith("iron")) {
               return 6.0F;
            } else {
               return n.startsWith("stone") ? 5.0F : 4.0F;
            }
         } else if (n.endsWith("_pickaxe")) {
            if (n.startsWith("diamond")) {
               return 6.0F;
            } else if (n.startsWith("iron")) {
               return 5.0F;
            } else {
               return n.startsWith("stone") ? 4.0F : 3.0F;
            }
         } else if (n.endsWith("_shovel")) {
            if (n.startsWith("diamond")) {
               return 5.5F;
            } else if (n.startsWith("iron")) {
               return 4.5F;
            } else {
               return n.startsWith("stone") ? 3.5F : 2.5F;
            }
         } else {
            return 1.0F;
         }
      }

      private static float estimateArmorPoints(Entity player) {
         float pts = 0.0F;

         for (int slot = 0; slot < 4; slot++) {
            ItemStack arm = player.getArmorInSlot(slot);
            if (arm != null && arm.name != null) {
               String n = arm.name.toLowerCase();
               if (n.startsWith("diamond_")) {
                  pts += slot == 3 ? 3 : (slot == 2 ? 8 : (slot == 1 ? 6 : 3));
               } else if (n.startsWith("iron_")) {
                  pts += slot == 3 ? 2 : (slot == 2 ? 6 : (slot == 1 ? 5 : 2));
               } else if (n.startsWith("chainmail_")) {
                  pts += slot == 3 ? 2 : (slot == 2 ? 5 : (slot == 1 ? 4 : 1));
               } else if (n.startsWith("golden_")) {
                  pts += slot == 3 ? 2 : (slot == 2 ? 5 : (slot == 1 ? 3 : 1));
               } else if (n.startsWith("leather_")) {
                  pts += slot == 3 ? 1 : (slot == 2 ? 3 : (slot == 1 ? 2 : 1));
               }
            }
         }

         return pts;
      }

      private static int estimateProtectionEpf(Entity player) {
         int epf = 0;

         for (int slot = 0; slot < 4; slot++) {
            ItemStack arm = player.getArmorInSlot(slot);
            if (arm != null) {
               int prot = getEnchantLevel(arm, "protection");
               if (prot > 0) {
                  epf += (int)Math.floor((6 + prot * prot) * 0.75F / 3.0F);
               }
            }
         }

         return epf;
      }

      private static int getEnchantLevel(ItemStack stack, String keyPart) {
         try {
            List<Object[]> ench = stack.getEnchantments();
            if (ench == null) {
               return 0;
            }

            for (int i = 0; i < ench.size(); i++) {
               Object[] pair = ench.get(i);
               if (pair != null && pair.length >= 2 && pair[0] != null && pair[1] instanceof Integer) {
                  String en = String.valueOf(pair[0]).toLowerCase();
                  if (en.equals(keyPart)
                     || keyPart.equals("protection")
                        && en.endsWith("protection")
                        && !en.contains("fire")
                        && !en.contains("blast")
                        && !en.contains("projectile")) {
                     return (Integer)pair[1];
                  }
               }
            }
         } catch (Exception exception) {
         }

         return 0;
      }

      private static int getPotionAmplifierPlusOne(Entity ent, int targetId) {
         try {
            List<Object[]> pots = ent.getPotionEffects();
            if (pots == null) {
               return 0;
            }

            for (int i = 0; i < pots.size(); i++) {
               Object[] pd = pots.get(i);
               if (pd != null && pd.length >= 3 && pd[0] instanceof Integer && pd[2] instanceof Integer && (Integer)pd[0] == targetId) {
                  return (Integer)pd[2] + 1;
               }
            }
         } catch (Exception exception2) {
         }

         return 0;
      }
   }

   static final class TextComp extends RisePresentation.ValueComp {
      private final TextSetting textSetting;
      final RisePresentation.RiseTextBox textBox;

      TextComp(Module mod, TextSetting ts, GroupSetting group, boolean conditional) {
         super(mod, ts, group, conditional);
         this.textSetting = ts;
         this.height = 28.0;
         this.textBox = new RisePresentation.RiseTextBox(
            new RisePresentation.Vec2d(0.0, 0.0),
            RisePresentation.RiseFont.F16,
            Color.WHITE,
            0,
            ts.getPlaceholder() != null && !ts.getPlaceholder().isEmpty() ? ts.getPlaceholder() : "Type here...",
            230.5F
         );
         this.textBox.maxLength = Math.max(1, ts.getMaxLength());
         this.textBox.setText(ts.getText());
      }

      @Override
      void render(RisePresentation.Vec2d pos, int mouseX, int mouseY, float partialTicks) {
         this.position = pos;
         this.height = 28.0;
         String label = this.textSetting.getName();
         RisePresentation.RiseFont.F16.draw(label, pos.x, pos.y, RisePresentation.Palette.rgbWithAlpha(RisePresentation.Palette.TEXT_SUB, this.alpha));
         if (!this.textBox.focused && !this.textBox.text.equals(this.textSetting.getText())) {
            this.textBox.setText(this.textSetting.getText());
         }

         this.textBox.color = RisePresentation.Palette.withAlpha(Color.WHITE, this.alpha);
         this.textBox.setPos(pos.x, pos.y + 14.0);
         this.textBox.width = 230.5F;
         this.textBox.draw();
         if (this.textBox.focused) {
            this.textSetting.setText(this.textBox.text);
         }
      }

      @Override
      boolean mouseClicked(int mouseX, int mouseY, int button) {
         if (this.position == null) {
            return false;
         }

         this.textBox.mouseClicked(mouseX, mouseY, button);
         return this.textBox.focused;
      }

      @Override
      void keyTyped(char typedChar, int keyCode) {
         if (this.textBox.focused) {
            if (keyCode == 28) {
               this.textSetting.setText(this.textBox.text);
               this.textSetting.submit();
               this.textBox.focused = false;
            } else {
               this.textBox.keyTyped(typedChar, keyCode);
               this.textSetting.setText(this.textBox.text);
            }
         }
      }

      @Override
      boolean hasFocusedText() {
         return this.textBox.focused;
      }

      @Override
      boolean unfocusText() {
         if (this.textBox.focused) {
            this.textBox.focused = false;
            return true;
         } else {
            return false;
         }
      }
   }

   static final class ThemeCard {
      final RisePresentation.RiseTheme theme;
      double hitX;
      double hitY;
      double hitW;
      final RisePresentation.Animation animX = new RisePresentation.Animation(RisePresentation.Easing.EASE_OUT_QUINT, 500L);
      final RisePresentation.Animation animY = new RisePresentation.Animation(RisePresentation.Easing.EASE_OUT_QUINT, 500L);
      final RisePresentation.Animation alphaAnim = new RisePresentation.Animation(RisePresentation.Easing.EASE_OUT_QUINT, 500L);
      final RisePresentation.Animation selectGlowAnim = new RisePresentation.Animation(RisePresentation.Easing.EASE_OUT_QUINT, 500L);

      ThemeCard(RisePresentation.RiseTheme theme) {
         this.theme = theme;
         this.alphaAnim.setValue(255.0);
      }

      void render(double scrollOffset, double width) {
         int alpha = RisePresentation.clampInt((int)this.alphaAnim.value, 0, 255);
         if (alpha > 2) {
            boolean selected = this.theme == RisePresentation.activeTheme;
            Color cardCol = selected ? new Color(15, 19, 26, alpha) : new Color(18, 21, 30, alpha);
            double x = this.animX.value;
            double y = this.animY.value + scrollOffset;
            this.hitX = x;
            this.hitY = y;
            this.hitW = width;
            if (RisePresentation.modernGui == null
               || !(y + 55.0 < RisePresentation.modernGui.position.y) && !(y > RisePresentation.modernGui.position.y + RisePresentation.modernGui.size.y)) {
               RisePresentation.DrawUtil.roundedRect(x, y, width, 50.0, 10.0, cardCol);
               Color c1 = RisePresentation.Palette.withAlpha(this.theme.firstColor(), alpha);
               Color c2 = RisePresentation.Palette.withAlpha(this.theme.secondColor(), alpha);
               if (this.theme.triColor) {
                  Color c3 = RisePresentation.Palette.withAlpha(this.theme.thirdColor(), alpha);
                  double halfW = width / 2.0;
                  RisePresentation.DrawUtil.roundedGradientH(x, y, halfW + 8.0, 38.0, 9.0, c1, c2);
                  RisePresentation.DrawUtil.roundedGradientH(x + halfW - 8.0, y, halfW + 8.0, 38.0, 9.0, c2, c3);
                  RisePresentation.DrawUtil.gradientRectH(x + halfW - 9.0, y, 18.0, 30.0, c2, c2);
               } else {
                  RisePresentation.DrawUtil.roundedGradientH(x, y, width, 38.0, 9.0, c1, c2);
               }

               RisePresentation.DrawUtil.rect(x, y + 30.0, width, 10.0, cardCol);
               int nameColor = selected
                  ? RisePresentation.Palette.rgbWithAlpha(RisePresentation.activeTheme.firstColor(), alpha)
                  : new Color(255, 255, 255, alpha).getRGB();
               RisePresentation.RiseFont.F16.drawCentered(this.theme.themeName, x + width / 2.0, y + 37.0, nameColor);
               this.selectGlowAnim.run(selected ? 255.0 : 0.0);
            } else {
               this.selectGlowAnim.run(selected ? 255.0 : 0.0);
            }
         }
      }

      void renderBloom(double scrollOffset, double width) {
         int alpha = RisePresentation.clampInt((int)this.alphaAnim.value, 0, 255);
         int glow = RisePresentation.clampInt((int)Math.min(this.selectGlowAnim.value, alpha), 0, 255);
         if (glow > 4 && RisePresentation.modernGui != null && !(RisePresentation.modernGui.scaleValue <= 0.8)) {
            double x = this.animX.value;
            double y = this.animY.value + scrollOffset;
            if (!(y + 55.0 < RisePresentation.modernGui.position.y) && !(y > RisePresentation.modernGui.position.y + RisePresentation.modernGui.size.y)) {
               Color c1 = RisePresentation.Palette.withAlpha(this.theme.firstColor(), glow);
               Color c2 = RisePresentation.Palette.withAlpha(this.theme.secondColor(), glow);
               if (this.theme.triColor) {
                  Color c3 = RisePresentation.Palette.withAlpha(this.theme.thirdColor(), glow);
                  double halfW = width / 2.0;
                  RisePresentation.DrawUtil.roundedGradientH(x, y, halfW + 6.0, 30.0, 9.0, c1, c2);
                  RisePresentation.DrawUtil.roundedGradientH(x + halfW - 6.0, y, halfW + 6.0, 30.0, 9.0, c2, c3);
               } else {
                  RisePresentation.DrawUtil.roundedGradientH(x + 1.0, y, width - 2.0, 30.0, 9.0, c1, c2);
               }

               RisePresentation.RiseFont.F16.drawCentered(this.theme.themeName, x + width / 2.0, y + 37.0, c1.getRGB());
            }
         }
      }
   }

   static final class ThemesPage extends RisePresentation.GuiPage {
      private final List<RisePresentation.ThemeCard> allThemes = new ArrayList<>();
      private List<RisePresentation.ThemeCard> visibleThemes = new ArrayList<>();
      private final List<RisePresentation.ColorFilterSelector> selectors = new ArrayList<>();
      private final RisePresentation.ScrollHandler scroll = new RisePresentation.ScrollHandler();
      private RisePresentation.ColorFilterSelector activeSelector = null;

      ThemesPage() {
         for (RisePresentation.RiseTheme t : RisePresentation.RiseTheme.values()) {
            this.allThemes.add(new RisePresentation.ThemeCard(t));
         }

         for (RisePresentation.KeyColor kc : RisePresentation.KeyColor.values()) {
            this.selectors.add(new RisePresentation.ColorFilterSelector(kc));
         }

         this.visibleThemes = new ArrayList<>(this.allThemes);
      }

      @Override
      void onOpen() {
         for (int i = 0; i < this.allThemes.size(); i++) {
            this.allThemes.get(i).alphaAnim.setValue(255.0);
         }

         this.visibleThemes = new ArrayList<>(this.allThemes);
         this.activeSelector = null;
         this.scroll.reset();
         this.snapPositionsImmediately();
      }

      void snapPositionsImmediately() {
         if (RisePresentation.modernGui != null) {
            double sideW = 100.0;
            double cardW = (RisePresentation.modernGui.size.x - sideW - 29.0) / 3.0;

            for (int i = 0; i < this.visibleThemes.size(); i++) {
               RisePresentation.ThemeCard tc = this.visibleThemes.get(i);
               tc.animX.setValue(RisePresentation.modernGui.position.x + sideW + 7.0 + (7.0 + cardW) * (i % 3));
               tc.animY.setValue(RisePresentation.modernGui.position.y + 44.0 + Math.floor(i / 3.0) * 57.0 + 60.0);
            }
         }
      }

      @Override
      void render(int mouseX, int mouseY, float partialTicks, int wheel) {
         if (RisePresentation.modernGui != null) {
            this.scroll.update(wheel, true);
            double rows = Math.ceil(this.visibleThemes.size() / 3.0);
            this.scroll.setMaxScrollRange(-57.0 * Math.max(0.0, rows - 3.0));
            double pad = 7.0;
            double sbX = RisePresentation.modernGui.position.x + RisePresentation.modernGui.size.x - 4.0;
            double sbY = RisePresentation.modernGui.position.y + pad;
            this.scroll.renderScrollBar(sbX, sbY, RisePresentation.modernGui.size.y - pad * 2.0);
            double sideW = 100.0;
            double filterStartY = RisePresentation.modernGui.position.y + 44.0 + this.scroll.scroll;
            double cardW = (RisePresentation.modernGui.size.x - sideW - 29.0) / 3.0;
            double selW = (RisePresentation.modernGui.size.x - sideW - 43.0) / 5.0;
            RisePresentation.RiseFont.F16
               .drawRight(
                  RisePresentation.Loc.tr("ui.themes.text"),
                  RisePresentation.modernGui.position.x + RisePresentation.modernGui.size.x - 20.0,
                  RisePresentation.modernGui.position.y + 20.0 + this.scroll.scroll,
                  new Color(255, 255, 255, 128).getRGB()
               );

            for (int i = 0; i < this.selectors.size(); i++) {
               RisePresentation.ColorFilterSelector sel = this.selectors.get(i);
               double sx = RisePresentation.modernGui.position.x + sideW + 7.0 + (7.0 + selW) * (i % 5);
               double sy = filterStartY + Math.floor(i / 5.0) * 24.0;
               sel.render(sx, sy, selW);
               sel.activeDimAnim.run(this.activeSelector != null && this.activeSelector != sel ? 0.0 : 1.0);
               sel.bloomAnim.run(this.activeSelector == sel ? 1.0 : 0.0);
            }

            for (int i = 0; i < this.visibleThemes.size(); i++) {
               RisePresentation.ThemeCard tc = this.visibleThemes.get(i);
               tc.animX.run(RisePresentation.modernGui.position.x + sideW + 7.0 + (7.0 + cardW) * (i % 3));
               tc.animY.run(RisePresentation.modernGui.position.y + 44.0 + Math.floor(i / 3.0) * 57.0 + 60.0);
            }

            for (int i = 0; i < this.allThemes.size(); i++) {
               RisePresentation.ThemeCard tc = this.allThemes.get(i);
               if (tc.alphaAnim.value > 0.5) {
                  tc.render(this.scroll.scroll, cardW);
               }

               tc.alphaAnim.run(this.visibleThemes.contains(tc) ? 255.0 : 0.0);
            }
         }
      }

      @Override
      void renderBloom() {
         if (RisePresentation.modernGui != null) {
            double sideW = 100.0;
            double cardW = (RisePresentation.modernGui.size.x - sideW - 29.0) / 3.0;

            for (int i = 0; i < this.selectors.size(); i++) {
               this.selectors.get(i).renderBloom();
            }

            for (int i = 0; i < this.allThemes.size(); i++) {
               RisePresentation.ThemeCard tc = this.allThemes.get(i);
               if (tc.alphaAnim.value > 0.5) {
                  tc.renderBloom(this.scroll.scroll, cardW);
               }
            }
         }
      }

      @Override
      void mouseClicked(int mouseX, int mouseY, int button) {
         if (button == 0) {
            for (int i = 0; i < this.visibleThemes.size(); i++) {
               RisePresentation.ThemeCard tc = this.visibleThemes.get(i);
               if (RisePresentation.DrawUtil.hovered(tc.hitX, tc.hitY, tc.hitW, 50.0, mouseX, mouseY)) {
                  RisePresentation.activeTheme = tc.theme;
                  RisePresentation.savePersistedState();
                  return;
               }
            }

            for (int i = 0; i < this.selectors.size(); i++) {
               RisePresentation.ColorFilterSelector sel = this.selectors.get(i);
               if (RisePresentation.DrawUtil.hovered(sel.lastX, sel.lastY, sel.lastW, 17.0, mouseX, mouseY)) {
                  this.activeSelector = this.activeSelector == sel ? null : sel;
                  this.rebuildFilteredThemes();
                  return;
               }
            }
         }
      }

      private void rebuildFilteredThemes() {
         this.visibleThemes.clear();
         if (this.activeSelector != null) {
            for (int i = 0; i < this.allThemes.size(); i++) {
               RisePresentation.ThemeCard tc = this.allThemes.get(i);
               if (tc.theme.keyColors.contains(this.activeSelector.keyColor)) {
                  this.visibleThemes.add(tc);
                  tc.alphaAnim.run(255.0);
               }
            }

            this.scroll.target = 0.0;
         } else {
            this.visibleThemes.addAll(this.allThemes);

            for (int i = 0; i < this.visibleThemes.size(); i++) {
               this.visibleThemes.get(i).alphaAnim.run(255.0);
            }
         }
      }
   }

   static final class ToastItem {
      final String title;
      final String body;
      final int durationMs;

      ToastItem(String title, String body, int durationMs) {
         this.title = title;
         this.body = body;
         this.durationMs = durationMs;
      }
   }

   static final class ToggleToastManager {
      private static final List<RisePresentation.ToastItem> queue = new ArrayList<>();
      private static RisePresentation.ToastItem current = null;
      private static final RisePresentation.StopWatch timer = new RisePresentation.StopWatch();
      private static final RisePresentation.Animation anim = new RisePresentation.Animation(RisePresentation.Easing.EASE_OUT_EXPO, 500L);
      private static double boxW = 140.0;
      private static final double boxH = 30.0;
      private static final double iconSize = 20.0;
      private static final double pad = 5.0;
      private static final double posX = 5.0;
      private static final double posY = 126.0;
      private static int tickCounter = 0;

      static void push(String title, String body, int durationMs) {
         if (queue.size() >= 5) {
            queue.remove(0);
         }

         queue.add(new RisePresentation.ToastItem(title, body, durationMs));
      }

      static void onTick() {
         tickCounter++;
         if (tickCounter % 5 == 0) {
            if (!queue.isEmpty() && (current == null || timer.finished(current.durationMs + 200L))) {
               if (current != null) {
                  queue.remove(current);
               }

               if (!queue.isEmpty()) {
                  current = queue.get(0);
                  timer.reset();
                  anim.setValue(1.1);
                  boxW = Math.max(140.0, RisePresentation.RiseFont.F15.width(current.body) + 15.0 + 20.0 + 2.0);
               } else {
                  current = null;
               }
            } else if (current != null && timer.finished(current.durationMs + 500L)) {
               current = null;
            }
         }
      }

      static void onRender2D() {
         final RisePresentation.ToastItem item = current;
         if (item != null) {
            boolean expired = timer.finished(item.durationMs);
            anim.setDuration(500L);
            anim.setEasing(RisePresentation.Easing.EASE_OUT_EXPO);
            anim.run(expired ? 1.1 : 1.0);
            final double scale = anim.value;
            final double alphaFactor = RisePresentation.clampDouble(1.0 - 10.0 * Math.abs(1.0 - scale), 0.0, 1.0);
            if ((!anim.finished || !expired) && !(alphaFactor <= 0.02)) {
               final double w = boxW;
               if (Math.abs(scale - 1.0) <= 0.045) {
                  RisePresentation.ShaderPipeline.addBlur(
                     new Runnable() {
                        @Override
                        public void run() {
                           gl.push();
                           gl.translate((5.0 + w / 2.0) * (1.0 - scale), 141.0 * (1.0 - scale), 0.0);
                           gl.scale((float)scale, (float)scale, 1.0F);
                           RisePresentation.DrawUtil.roundedRect(
                              5.0, 126.0, w, 30.0, 10.0, RisePresentation.Palette.withAlpha(Color.BLACK, (int)(255.0 * alphaFactor))
                           );
                           gl.pop();
                        }
                     }
                  );
               }

               RisePresentation.ShaderPipeline.addBloom(
                  new Runnable() {
                     @Override
                     public void run() {
                        gl.push();
                        gl.translate((5.0 + w / 2.0) * (1.0 - scale), 141.0 * (1.0 - scale), 0.0);
                        gl.scale((float)scale, (float)scale, 1.0F);
                        Color ds = RisePresentation.activeTheme.dropShadowColor();
                        RisePresentation.DrawUtil.roundedRect(
                           5.5, 126.5, w - 1.0, 29.0, 11.0, RisePresentation.Palette.withAlpha(ds, (int)(ds.getAlpha() * alphaFactor))
                        );
                        gl.pop();
                     }
                  }
               );
               RisePresentation.ShaderPipeline.addNormal(
                  1,
                  new Runnable() {
                     @Override
                     public void run() {
                        gl.push();
                        gl.translate((5.0 + w / 2.0) * (1.0 - scale), 141.0 * (1.0 - scale), 0.0);
                        gl.scale((float)scale, (float)scale, 1.0F);
                        Color bg = RisePresentation.RiseTheme.backgroundShade;
                        RisePresentation.DrawUtil.roundedRect(
                           5.0, 126.0, w, 30.0, 10.0, RisePresentation.Palette.withAlpha(bg, (int)(bg.getAlpha() * alphaFactor))
                        );
                        RisePresentation.DrawUtil.roundedRect(
                           10.0, 131.0, 20.0, 20.0, 6.0, RisePresentation.Palette.withAlpha(Color.WHITE, (int)(255.0 * alphaFactor))
                        );
                        int checkCol = RisePresentation.Palette.withAlpha(RisePresentation.activeTheme.firstColor(), (int)(255.0 * alphaFactor)).getRGB();
                        RiseDrawing.line(15.5, 141.5, 18.8, 144.8, 1.8F, checkCol);
                        RiseDrawing.line(18.8, 144.8, 24.8, 137.8, 1.8F, checkCol);
                        RisePresentation.RiseFont.F15
                           .drawShadow(
                              item.title,
                              35.0,
                              134.0,
                              RisePresentation.Palette.withAlpha(RisePresentation.activeTheme.firstColor(), (int)(255.0 * alphaFactor)).getRGB()
                           );
                        RisePresentation.RiseFont.F15
                           .drawShadow(
                              item.body,
                              35.0,
                              135.0 + RisePresentation.RiseFont.F15.height(),
                              RisePresentation.Palette.withAlpha(Color.WHITE, (int)(255.0 * alphaFactor)).getRGB()
                           );
                        gl.pop();
                     }
                  }
               );
            }
         }
      }
   }

   abstract static class ValueComp {
      final Module ownerModule;
      final Setting setting;
      final GroupSetting parentGroup;
      final boolean conditionalChild;
      double height = 14.0;
      RisePresentation.Vec2d position;
      int alpha = 255;

      ValueComp(Module ownerModule, Setting setting, GroupSetting parentGroup, boolean conditionalChild) {
         this.ownerModule = ownerModule;
         this.setting = setting;
         this.parentGroup = parentGroup;
         this.conditionalChild = conditionalChild;
      }

      boolean isVisibleNow() {
         return this.setting != null && this.setting.visible ? this.parentGroup == null || this.parentGroup.visible && this.parentGroup.isOpened() : false;
      }

      boolean isIndented() {
         return this.parentGroup != null || this.conditionalChild;
      }

      abstract void render(RisePresentation.Vec2d vec2d, int index, int index2, float value);

      abstract boolean mouseClicked(int index, int index2, int index3);

      void mouseReleased() {
      }

      void renderBloom() {
      }

      void keyTyped(char typedChar, int keyCode) {
      }

      boolean hasFocusedText() {
         return false;
      }

      boolean unfocusText() {
         return false;
      }
   }

   static final class Vec2d {
      double x;
      double y;

      Vec2d(double x, double y) {
         this.x = x;
         this.y = y;
      }
   }

   static final class Vec2f {
      float x;
      float y;

      Vec2f(float x, float y) {
         this.x = x;
         this.y = y;
      }

      void set(float x, float y) {
         this.x = x;
         this.y = y;
      }
   }

   static final class config {
      static String get(String key) {
         return RiseState.get(key);
      }

      static boolean set(String key, String value) {
         return RiseState.set(key, value);
      }
   }
}
