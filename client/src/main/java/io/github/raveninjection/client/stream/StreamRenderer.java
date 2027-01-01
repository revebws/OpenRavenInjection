package io.github.raveninjection.client.stream;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.github.raveninjection.client.event.EventPriority;
import io.github.raveninjection.client.event.NativeEvents;
import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.RenderPlayerEvent;
import io.github.raveninjection.client.event.game.RenderWorldLastEvent;
import io.github.raveninjection.client.event.game.TickEvent;
import io.github.raveninjection.client.event.game.RenderLivingEvent.Post;
import io.github.raveninjection.client.event.game.RenderLivingEvent.Pre;
import io.github.raveninjection.client.runtime.ChatMessageRuntime;
import io.github.raveninjection.client.runtime.EntityRenderRuntime;
import io.github.raveninjection.client.runtime.HudMessageRuntime;
import io.github.raveninjection.client.runtime.InjectionRuntime;
import io.github.raveninjection.client.runtime.ParticleRuntime;
import io.github.raveninjection.client.runtime.StreamSpoofRuntime;
import io.github.raveninjection.client.runtime.ViewRuntime;
import io.github.raveninjection.client.runtime.WeatherRuntime;
import io.github.raveninjection.client.runtime.StreamSpoofRuntime.Backend;
import io.github.raveninjection.client.stream.RenderSnapshot.Group;
import io.github.raveninjection.client.stream.ViewVisualState.Action;
import io.github.raveninjection.hook.StreamBridge;
import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;
import java.util.function.IntConsumer;
import java.util.function.Predicate;
import keystrokesmod.Raven;
import keystrokesmod.command.impl.Track;
import keystrokesmod.event.ReceivePacketEvent;
import keystrokesmod.helper.RotationHelper;
import keystrokesmod.mixin.impl.accessor.IAccessorMinecraft;
import keystrokesmod.module.Module;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.impl.client.Settings;
import keystrokesmod.module.impl.combat.KillAura;
import keystrokesmod.module.impl.player.Freecam;
import keystrokesmod.module.impl.player.Scaffold;
import keystrokesmod.utility.ModuleUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.gui.GuiChat;
import net.minecraft.client.gui.GuiIngame;
import net.minecraft.client.gui.GuiNewChat;
import net.minecraft.client.gui.GuiPlayerTabOverlay;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.gui.achievement.GuiAchievement;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.client.particle.EffectRenderer;
import net.minecraft.client.particle.EntityFX;
import net.minecraft.client.particle.EntityParticleEmitter;
import net.minecraft.client.renderer.EntityRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.effect.EntityLightningBolt;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.network.play.server.S02PacketChat;
import net.minecraft.network.play.server.S03PacketTimeUpdate;
import net.minecraft.network.play.server.S2BPacketChangeGameState;
import net.minecraft.potion.PotionEffect;
import net.minecraft.profiler.Profiler;
import net.minecraft.profiler.Profiler.Result;
import net.minecraft.util.IChatComponent;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraft.world.storage.WorldInfo;
import org.apache.logging.log4j.LogManager;
import org.lwjgl.input.Mouse;

public final class StreamRenderer {
   private static volatile StreamRenderer instance;
   private static volatile ServerWeatherTracker preparedServerWeather;
   private static ViewVisualState preparedViews;
   private static BobbingVisualState unloadingBobbing;
   private static Runnable viewCleanupAudit;
   private static Runnable viewCleanupCapture;
   private static IntConsumer audit;
   private static IntConsumer achievementAudit;
   private static IntConsumer profilerAudit;
   private static Runnable rendererTickAudit;
   private static final Predicate<Object> POST_OVERLAYS = StreamRenderer::overlay;
   private static final Predicate<Object> WORLD_CONTRIBUTORS = owner -> {
      if (owner != instance && !overlay(owner)) {
         if (owner.getClass() == Track.class) {
            return !((Track)owner).trackedPlayers.isEmpty();
         } else if (owner.getClass() == Scaffold.class) {
            return ((Scaffold)owner).isEnabled();
         } else if (owner.getClass() == RotationHelper.class) {
            return ((RotationHelper)owner).changesRenderedArm();
         } else {
            return owner.getClass() != ModuleUtils.class ? true : KillAura.target != null && ModuleManager.killAura.rotationMode.getInput() == 0.0;
         }
      } else {
         return false;
      }
   };
   private final Minecraft mc;
   private final ArcStreamTransport arc;
   private final ReplayRecordingScope recording;
   private final GlSnapshot replayGuiGl = new GlSnapshot();
   private final Group replayGuiGraphics = new Group();
   private final CleanScene scene;
   private final PotionVisualState potions;
   private final WeatherVisualState weather;
   private final AchievementVisualState achievements;
   private final ProfilerVisualState profiler;
   private final HudVisualState hudState;
   private final HudMessageState hudMessages;
   private final ChatVisualState chat;
   private final ChatInputState chatInput;
   private final TabVisualState tabState;
   private final BobbingVisualState bobbing;
   private final ViewVisualState views;
   private final CameraVisualState cameraState;
   private final BossVisualState boss;
   private final Map<?, ?> scaffoldPlaced;
   private long session;
   private GuiScreen base;
   private boolean rendering;
   private volatile boolean failed;
   private volatile long frames;
   private volatile long activeFrames;
   private long accepted;
   private long reusedFrames;
   private long replayedFrames;
   private int worldStage;
   private WorldClient replayWorld;
   private boolean replayHidden;
   private boolean replayProjected;

   private static boolean overlay(Object owner) {
      Class<?> type = owner.getClass();
      return type == Scaffold.class && instance != null && !((Scaffold)owner).isEnabled()
         ? !instance.scaffoldPlaced.isEmpty()
         : type.getClassLoader() == StreamRenderer.class.getClassLoader() && WorldReusePolicy.overlay(type.getName());
   }

   private StreamRenderer() throws Exception {
      this.mc = Minecraft.getMinecraft();
      StreamBridge.resetRandoms();
      Field placed = Scaffold.class.getDeclaredField("placed");
      placed.setAccessible(true);
      this.scaffoldPlaced = (Map<?, ?>)placed.get(null);
      this.base = privateScreen(this.mc.currentScreen) ? null : this.mc.currentScreen;
      this.arc = ArcStreamTransport.connect(this.mc);
      if (this.arc == null) {
         StreamBridge.load(NativeAssets.extract(NativeAssets.library()).toString());
      }

      this.potions = new PotionVisualState(this.mc);
      this.weather = new WeatherVisualState(this.mc);
      this.achievements = new AchievementVisualState(this.mc);
      this.profiler = new ProfilerVisualState(this.mc);
      this.hudState = new HudVisualState(this.mc);
      this.hudMessages = new HudMessageState();
      this.hudMessages.beforeSet(this.mc.ingameGUI);
      this.chat = new ChatVisualState(this.mc);
      this.chatInput = new ChatInputState(this.mc);
      this.tabState = new TabVisualState(this.mc);
      this.bobbing = new BobbingVisualState(this.mc);
      this.cameraState = new CameraVisualState(this.mc, this.weather);
      this.boss = new BossVisualState(this.mc, this.cameraState::scriptEntity);
      prepare();
      this.views = preparedViews;
      this.views.healthy();
      preparedServerWeather.healthy();
      preparedServerWeather.attach(this.weather);
      this.weather.serverTracker(preparedServerWeather);
      this.scene = new CleanScene(this.mc, this.potions, this.weather, this.cameraState, this.bobbing, this.views, true, this.arc != null);
      this.recording = new ReplayRecordingScope(this.mc, this.potions, this.weather, this.cameraState, this.bobbing, this.views);
      this.replayGuiGraphics.statics(GlStateManager.class, true);
   }

   public static void prepare() throws Exception {
      StreamSpoofRuntime.prepare();
      if (ArcStreamTransport.supported(Minecraft.getMinecraft())) {
         StreamSpoofRuntime.prepareCompatibility();
      }

      if (preparedServerWeather == null) {
         preparedServerWeather = new ServerWeatherTracker(Minecraft.getMinecraft());
         WeatherRuntime.observe(preparedServerWeather);
      }

      if (preparedViews == null) {
         preparedViews = new ViewVisualState(Minecraft.getMinecraft());
         ViewRuntime.observe(preparedViews);
      }
   }

   public static void finishShutdownViews() throws Exception {
      ViewVisualState value = preparedViews;

      try {
         if (value != null) {
            value.finish();
         }
      } finally {
         preparedViews = null;
         StreamSpoofRuntime.reset();
         BobbingVisualState bobbing = unloadingBobbing;
         unloadingBobbing = null;

         try {
            if (bobbing != null) {
               bobbing.finish();
            }
         } finally {
            ServerWeatherTracker server = preparedServerWeather;
            preparedServerWeather = null;
            if (server != null) {
               server.close();
            }
         }
      }

      Runnable observer = viewCleanupAudit;
      viewCleanupAudit = null;
      if (observer != null) {
         observer.run();
      }
   }

   public static void viewFailed(Throwable failure) {
      StreamRenderer value = instance;
      if (value != null) {
         value.projectionFailed(failure);
      }
   }

   public static void initialize() throws Exception {
      if (instance == null) {
         final StreamRenderer value = new StreamRenderer();
         instance = value;
         if (value.arc != null) {
            StreamSpoofRuntime.prepareCompatibility();
         }

         HudMessageRuntime.observe(value.hudMessages);
         ChatMessageRuntime.observe(value.chat);
         EntityRenderRuntime.observe(value.boss);
         ParticleRuntime.observe(value.weather.particles);

         try {
            NativeEvents.EVENT_BUS.register(value);
         } catch (RuntimeException | Error failure) {
            shutdown();
            throw failure;
         }

         StreamSpoofRuntime.bind(
            new Backend() {
               @Override
               public void start() throws Exception {
                  value.activeFrames = 0L;
                  value.worldStage = 0;
                  value.session = value.arc == null
                     ? StreamBridge.open(NativeAssets.extract(NativeAssets.presenter()).toString(), value.mc.displayWidth, value.mc.displayHeight)
                     : value.arc.start();
               }

               @Override
               public void stop() {
                  try {
                     value.closeSession();
                  } finally {
                     value.session = 0L;
                     value.worldStage = 0;

                     try {
                        value.scene.suspend();
                     } finally {
                        StreamBridge.resetRandoms();
                     }
                  }
               }
            }
         );
      }
   }

   public static void shutdown() {
      Runnable capture = viewCleanupCapture;
      viewCleanupCapture = null;
      if (capture != null) {
         capture.run();
      }

      if (preparedViews != null) {
         preparedViews.unloading();
      }

      StreamRenderer value = instance;
      if (value == null) {
         StreamSpoofRuntime.reset();
      } else {
         unloadingBobbing = value.bobbing;
         audit = null;
         achievementAudit = null;
         profilerAudit = null;
         rendererTickAudit = null;
         NativeEvents.EVENT_BUS.unregister(value);
         HudMessageRuntime.observe(null);
         ChatMessageRuntime.observe(null);
         EntityRenderRuntime.observe(null);
         ParticleRuntime.observe(null);

         try {
            value.closeSession();
         } finally {
            value.session = 0L;

            try {
               value.scene.close();
            } finally {
               try {
                  value.potions.close();
               } finally {
                  try {
                     if (preparedServerWeather != null) {
                        preparedServerWeather.close();
                     }

                     value.cameraState.close();
                     value.weather.close();
                     value.bobbing.close();
                     value.achievements.close();
                     value.profiler.close();
                     value.hudState.close();
                     value.tabState.close();
                     value.hudMessages.close();
                     value.chat.close();
                     value.chatInput.close();
                     value.boss.close();
                  } finally {
                     try {
                        StreamBridge.resetRandoms();
                     } finally {
                        instance = null;
                        StreamSpoofRuntime.reset();
                     }
                  }
               }
            }
         }
      }
   }

   public static void setAudit(IntConsumer observer) {
      audit = observer;
   }

   public static void setRendererTickAudit(Runnable observer) {
      rendererTickAudit = observer;
   }

   public static void bossSet(Object source) {
      StreamRenderer value = instance;
      if (value != null && !value.failed) {
         value.boss.set(source);
      }
   }

   public static void bossDrawn() {
      StreamRenderer value = instance;
      if (value != null) {
         value.boss.commit();
      }
   }

   public static void beforeHud(GuiIngame hud, float partial) {
      StreamRenderer value = instance;
      if (value != null && !value.failed && !StreamBridge.clean()) {
         try {
            value.tabState.beforeHud();
            value.hudState.beforeOriginal(hud, partial);
         } catch (Throwable failure) {
            value.projectionFailed(failure);
         }
      }
   }

   public static void afterHud(GuiIngame hud) {
      StreamRenderer value = instance;
      if (value != null && !value.failed && !StreamBridge.clean()) {
         try {
            value.hudState.afterOriginal(hud);
         } catch (Throwable failure) {
            value.projectionFailed(failure);
         }
      }
   }

   static void beginHudProjection(boolean advance) throws Exception {
      StreamRenderer value = instance;
      if (value != null) {
         value.hudState.begin(advance);

         try {
            value.hudMessages.begin(value.mc.ingameGUI);
         } catch (Throwable failure) {
            value.hudState.restore();
            throw failure;
         }
      }
   }

   static void endHudProjection() throws Exception {
      StreamRenderer value = instance;
      if (value != null) {
         try {
            value.hudMessages.restore();
         } finally {
            value.hudState.restore();
         }
      }
   }

   public static void beforeHudMessage(GuiIngame hud) {
      StreamRenderer value = instance;
      if (value != null && !value.failed && hud == value.mc.ingameGUI) {
         try {
            value.hudMessages.beforeSet(hud);
         } catch (Throwable failure) {
            value.projectionFailed(failure);
         }
      }
   }

   public static void afterHudMessage(GuiIngame hud) {
      StreamRenderer value = instance;
      if (value != null && !value.failed && hud == value.mc.ingameGUI && !value.chat.server()) {
         try {
            value.hudMessages.afterSet(hud);
         } catch (Throwable failure) {
            value.projectionFailed(failure);
         }
      }
   }

   public static void afterHudTitle(GuiIngame hud, String title, String subtitle, int fadeIn, int duration, int fadeOut) {
      StreamRenderer value = instance;
      if (value != null && !value.failed && hud == value.mc.ingameGUI) {
         try {
            value.hudMessages.title(hud, title, subtitle, fadeIn, duration, fadeOut);
         } catch (Throwable failure) {
            value.projectionFailed(failure);
         }
      }
   }

   public static void resetHudTitleTimes(GuiIngame hud) {
      StreamRenderer value = instance;
      if (value != null && !value.failed && hud == value.mc.ingameGUI) {
         try {
            value.hudMessages.titleDefaults(hud);
         } catch (Throwable failure) {
            value.projectionFailed(failure);
         }
      }
   }

   public static void tickHudMessages(GuiIngame hud) {
      StreamRenderer value = instance;
      if (value != null && !value.failed && hud == value.mc.ingameGUI) {
         try {
            value.hudMessages.tick(hud);
         } catch (Throwable failure) {
            value.projectionFailed(failure);
         }
      }
   }

   public static GuiNewChat chatDrawing(GuiNewChat source) {
      StreamRenderer value = instance;
      if (value != null && !value.failed) {
         try {
            return value.chat.drawing(source);
         } catch (Throwable failure) {
            value.projectionFailed(failure);
            return null;
         }
      } else {
         return null;
      }
   }

   public static boolean beginChatInput(GuiChat source) {
      StreamRenderer value = instance;
      if (value != null && !value.failed) {
         try {
            return value.chatInput.begin(source);
         } catch (Throwable failure) {
            value.projectionFailed(failure);
            return false;
         }
      } else {
         return false;
      }
   }

   public static void endChatInput() {
      StreamRenderer value = instance;
      if (value != null) {
         try {
            value.chatInput.restore();
         } catch (Throwable failure) {
            value.projectionFailed(failure);
         }
      }
   }

   public static int beginChat(GuiNewChat source, IChatComponent message) {
      StreamRenderer value = instance;
      if (value != null && !value.failed) {
         try {
            return value.chat.begin(source, message);
         } catch (Throwable failure) {
            value.projectionFailed(failure);
            return 0;
         }
      } else {
         return 0;
      }
   }

   public static void endChat(GuiNewChat source, int cookie, int operation, IChatComponent message, int first, int second, boolean refresh) {
      if (cookie != 0) {
         StreamRenderer value = instance;
         if (value != null) {
            try {
               value.chat.end(source, cookie, operation, message, first, second, refresh);
            } catch (Throwable failure) {
               value.projectionFailed(failure);
            }
         }
      }
   }

   public static boolean beforeServerChat(S02PacketChat packet) {
      StreamRenderer value = instance;
      if (value != null && !value.failed) {
         try {
            if (packet.getType() == 2) {
               value.chat.beginServerAction();
               value.hudMessages.serverRecord(value.mc.ingameGUI, packet.getChatComponent().getUnformattedText());
            } else {
               value.chat.beforeServer(packet.getChatComponent(), value.mc.ingameGUI.getUpdateCounter());
            }

            return true;
         } catch (Throwable failure) {
            value.projectionFailed(failure);
            return false;
         }
      } else {
         return false;
      }
   }

   public static void afterServerChat() {
      StreamRenderer value = instance;
      if (value != null) {
         try {
            value.chat.afterServer();
         } catch (Throwable failure) {
            value.projectionFailed(failure);
         }
      }
   }

   public static boolean projectingHud() {
      StreamRenderer value = instance;
      return value != null && value.hudState.projecting();
   }

   public static long hudClock(long actual, boolean clean, int site) {
      StreamRenderer value = instance;
      return value == null ? actual : value.hudState.time(actual, clean, site);
   }

   public static void beforeTab(GuiPlayerTabOverlay tab) {
      StreamRenderer value = instance;
      if (value != null && !value.failed) {
         value.tabState.beforeOriginal(tab);
      }
   }

   public static void afterTab() {
      StreamRenderer value = instance;
      if (value != null && !value.failed) {
         value.tabState.afterOriginal();
      }
   }

   public static void beginTab(GuiPlayerTabOverlay tab) {
      StreamRenderer value = instance;
      if (value != null && !value.failed) {
         value.tabState.begin(tab, value.hudState.advancing());
      }
   }

   public static void endTab() {
      StreamRenderer value = instance;
      if (value != null) {
         value.tabState.restore();
      }
   }

   public static NetworkPlayerInfo tabEntry(NetworkPlayerInfo info, boolean clean) {
      StreamRenderer value = instance;
      return value == null ? null : value.tabState.enter(info);
   }

   public static void leaveTabEntry(NetworkPlayerInfo previous) {
      StreamRenderer value = instance;
      if (value != null) {
         value.tabState.leave(previous);
      }
   }

   public static long tabClock(long actual, boolean clean, int site) {
      StreamRenderer value = instance;
      return value == null ? actual : value.tabState.time(actual, clean, site);
   }

   public static void setViewCleanupAudit(Runnable observer) {
      viewCleanupAudit = observer;
   }

   public static void setViewCleanupCapture(Runnable observer) {
      viewCleanupCapture = observer;
   }

   public static void setAchievementAudit(IntConsumer observer) {
      achievementAudit = observer;
   }

   public static void beforeAchievement(GuiAchievement source) {
      StreamRenderer value = instance;
      if (value != null && !value.failed) {
         try {
            IntConsumer observer = achievementAudit;
            if (observer != null) {
               observer.accept(0);
            }

            value.achievements.beforeOriginal(source);
         } catch (Throwable failure) {
            value.projectionFailed(failure);
         }
      }
   }

   public static long achievementClock(GuiAchievement source, long actual) {
      StreamRenderer value = instance;
      return value != null && !value.failed ? value.achievements.time(source, actual, StreamBridge.clean()) : actual;
   }

   static void renderAchievements() throws Exception {
      StreamRenderer value = instance;
      if (value != null && !value.failed) {
         IntConsumer observer = achievementAudit;
         if (observer != null) {
            observer.accept(1);
         }

         value.achievements.render();
      }
   }

   public static void beforeProfiler(long nanos) {
      StreamRenderer value = instance;
      if (value != null && !value.failed) {
         try {
            IntConsumer observer = profilerAudit;
            if (observer != null) {
               observer.accept(0);
            }

            value.profiler.beforeOriginal(nanos);
         } catch (Throwable failure) {
            value.projectionFailed(failure);
         }
      }
   }

   public static List<Result> profilerResults(Profiler source, String name, List<Result> actual) {
      StreamRenderer value = instance;
      return value != null && !value.failed ? value.profiler.results(source, name, actual, StreamBridge.clean()) : actual;
   }

   public static void setProfilerAudit(IntConsumer observer) {
      profilerAudit = observer;
   }

   static void renderProfiler() throws Exception {
      StreamRenderer value = instance;
      if (value != null && !value.failed) {
         IntConsumer observer = profilerAudit;
         if (observer != null) {
            observer.accept(1);
         }

         value.profiler.render();
      }
   }

   public static Object beginServerWeather(World world) {
      ServerWeatherTracker value = preparedServerWeather;
      if (value != null && !world.isRemote && !StreamBridge.clean()) {
         try {
            return value.begin(world);
         } catch (Throwable failure) {
            value.failed(failure);
            return null;
         }
      } else {
         return null;
      }
   }

   public static void endServerWeather(Object token) {
      if (token != null) {
         ServerWeatherTracker.finish(token);
      }
   }

   public static void serverWeatherCommand(WorldInfo info, int kind) {
      ServerWeatherTracker value = preparedServerWeather;
      if (value != null && !StreamBridge.clean()) {
         try {
            value.authoritative(info, kind);
         } catch (Throwable failure) {
            value.failed(failure);
         }
      }
   }

   private static void shaderOperation(EntityRenderer renderer, int kind, Action actual, Action baseline) {
      ViewVisualState value = preparedViews;

      try {
         if (value != null && Minecraft.getMinecraft().isCallingFromMinecraftThread()) {
            value.shader(renderer, kind, actual, baseline);
         } else {
            actual.run();
         }
      } catch (Throwable failure) {
         if (value == null) {
            throw new IllegalStateException(failure);
         }

         value.failed(failure);
      }
   }

   public static void shaderEntity(EntityRenderer renderer, Entity entity, Operation<Void> original) {
      shaderOperation(
         renderer,
         1,
         () -> original.call(new Object[]{entity}),
         () -> original.call(new Object[]{preparedViews == null ? entity : preparedViews.naturalEntity(entity)})
      );
   }

   public static void shaderSimple(EntityRenderer renderer, int kind, Operation<Void> original) {
      shaderOperation(renderer, kind, () -> original.call(new Object[0]), () -> original.call(new Object[0]));
   }

   public static void shaderNext(EntityRenderer renderer, Operation<Void> original) {
      shaderSimple(renderer, 2, original);
   }

   public static void shaderStop(EntityRenderer renderer, Operation<Void> original) {
      shaderSimple(renderer, 3, original);
   }

   public static void shaderToggle(EntityRenderer renderer, Operation<Void> original) {
      shaderSimple(renderer, 4, original);
   }

   public static void shaderLoad(EntityRenderer renderer, ResourceLocation resource, Operation<Void> original) {
      shaderOperation(renderer, 5, () -> original.call(new Object[]{resource}), () -> original.call(new Object[]{resource}));
   }

   public static void shaderReload(EntityRenderer renderer, IResourceManager resources, Operation<Void> original) {
      shaderOperation(renderer, 6, () -> original.call(new Object[]{resources}), () -> original.call(new Object[]{resources}));
   }

   public static void shaderResize(EntityRenderer renderer, int width, int height, Operation<Void> original) {
      shaderOperation(renderer, 7, () -> original.call(new Object[]{width, height}), () -> original.call(new Object[]{width, height}));
   }

   public static void manualPerspective(int value) {
      ViewVisualState state = preparedViews;
      if (state != null && !StreamBridge.clean()) {
         try {
            state.manualPerspective(value);
         } catch (Throwable failure) {
            state.failed(failure);
         }
      }
   }

   public static void endViewTick() {
      if (preparedViews != null) {
         preparedViews.endTick();
      }
   }

   public static void manualFov(float value) {
      if (preparedViews != null && !StreamBridge.clean()) {
         preparedViews.manualFov(value);
      }
   }

   public static boolean active() {
      return instance != null && !instance.failed && instance.session != 0L;
   }

   public static boolean ready() {
      StreamRenderer value = instance;
      if (value == null || value.failed) {
         throw new IllegalStateException("Private rendering did not remain active");
      } else {
         return !StreamSpoofRuntime.requested() && value.session == 0L
            ? true
            : value.activeFrames >= 2L && value.session != 0L && (value.arc == null ? StreamBridge.state(value.session) == 1 : value.arc.ready());
      }
   }

   public static long[] counters() {
      StreamRenderer value = instance;
      return value == null
         ? new long[0]
         : new long[]{value.frames, value.accepted, value.scene.framebuffer(), value.failed ? 1L : 0L, value.reusedFrames, value.replayedFrames};
   }

   public static void frameBegin() {
      StreamRenderer value = instance;
      if (value != null && !value.failed && (value.session != 0L || value.protectedReplay()) && !StreamBridge.clean()) {
         value.worldStage = 0;

         try {
            value.boss.frame();
            value.views.beforeFrame(value.reusableStage() == 1);
         } catch (Throwable failure) {
            value.projectionFailed(failure);
         }
      }
   }

   private void projectionFailed(Throwable failure) {
      this.failed = true;
      LogManager.getLogger("RavenInjection").error("Private visual state tracking stopped", failure);
      InjectionRuntime.requestDetach();
   }

   @SubscribeEvent(priority = EventPriority.HIGHEST)
   public void beforeTickModules(TickEvent.ClientTickEvent event) {
      if (!this.failed && event.phase == TickEvent.Phase.END) {
         try {
            this.bobbing.beforeModules();
            this.weather.beforeModules();
            this.potions.captureBeforeModules();
         } catch (Throwable failure) {
            this.projectionFailed(failure);
         }
      }
   }

   @SubscribeEvent(priority = EventPriority.LOWEST)
   public void afterTickModules(TickEvent.ClientTickEvent event) {
      if (!this.failed && event.phase == TickEvent.Phase.END) {
         try {
            this.potions.captureAfterModules();
            this.weather.afterModules();
         } catch (Throwable failure) {
            this.projectionFailed(failure);
         }
      }
   }

   @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
   public void consumedWeatherTime(ReceivePacketEvent event) {
      if (!this.failed && event.isCanceled() && event.getPacket() instanceof S03PacketTimeUpdate) {
         S03PacketTimeUpdate packet = (S03PacketTimeUpdate)event.getPacket();
         WorldClient expectedWorld = this.mc.theWorld;
         long total = packet.getTotalWorldTime();
         long time = packet.getWorldTime();
         Runnable update = () -> {
            if (instance == this && !this.failed) {
               try {
                  this.weather.consumedTime(expectedWorld, total, time);
               } catch (Throwable failure) {
                  this.projectionFailed(failure);
               }
            }
         };
         if (this.mc.isCallingFromMinecraftThread()) {
            update.run();
         } else {
            this.mc.addScheduledTask(update);
         }
      }
   }

   public static void weatherTimeApplied(S03PacketTimeUpdate packet) {
      StreamRenderer value = instance;
      if (value != null && !value.failed && !StreamBridge.clean()) {
         try {
            value.weather.appliedTime(packet);
         } catch (Throwable failure) {
            value.projectionFailed(failure);
         }
      }
   }

   public static void weatherRainApplied(S2BPacketChangeGameState packet) {
      StreamRenderer value = instance;
      if (value != null && !value.failed && !StreamBridge.clean()) {
         try {
            value.weather.appliedRain(packet);
         } catch (Throwable failure) {
            value.projectionFailed(failure);
         }
      }
   }

   public static EntityLightningBolt weatherLightningTick(EntityLightningBolt next) {
      StreamRenderer value = instance;
      if (value != null
         && !value.failed
         && !StreamBridge.clean()
         && value.mc.isCallingFromMinecraftThread()
         && (next == null || next.worldObj == value.mc.theWorld)) {
         try {
            return value.weather.lightningTick(next);
         } catch (Throwable failure) {
            value.projectionFailed(failure);
            return null;
         }
      } else {
         return null;
      }
   }

   public static boolean weatherClientWorld(World world) {
      StreamRenderer value = instance;
      return value != null && !value.failed && !StreamBridge.clean() && value.mc.theWorld == world && value.mc.isCallingFromMinecraftThread();
   }

   public static void weatherFlash(World world, int flash) {
      StreamRenderer value = instance;
      if (weatherClientWorld(world)) {
         try {
            value.weather.flash(world, flash);
         } catch (Throwable failure) {
            value.projectionFailed(failure);
         }
      }
   }

   private static StreamRenderer particleOwner(EffectRenderer renderer) {
      StreamRenderer value = instance;
      return value != null
            && !value.failed
            && !StreamBridge.clean()
            && value.mc.effectRenderer == renderer
            && value.mc.theWorld != null
            && value.mc.isCallingFromMinecraftThread()
         ? value
         : null;
   }

   public static boolean beforeRainParticles(EntityRenderer renderer) {
      StreamRenderer value = instance;
      if (value != null && particleOwner(value.mc.effectRenderer) == value) {
         try {
            return value.weather.particles.beforeRain(renderer);
         } catch (Throwable failure) {
            value.projectionFailed(failure);
            return false;
         }
      } else {
         return false;
      }
   }

   public static void endPrivateRainParticles() {
      StreamRenderer value = instance;
      if (value != null) {
         value.weather.particles.endPrivateRain();
      }
   }

   public static void replayRainParticles(EntityRenderer renderer, Operation<Void> original) {
      StreamRenderer value = instance;
      if (value != null && particleOwner(value.mc.effectRenderer) == value) {
         try {
            value.weather.particles.replayRain(renderer, original);
         } catch (Throwable failure) {
            value.projectionFailed(failure);
         }
      }
   }

   public static void particleAdded(EffectRenderer renderer, EntityFX particle) {
      if (instance != null && instance.weather.particles.tracking()) {
         StreamRenderer value = particleOwner(renderer);
         if (value != null) {
            try {
               value.weather.particles.added(renderer, particle);
            } catch (Throwable failure) {
               value.projectionFailed(failure);
            }
         }
      }
   }

   public static void particlesCleared(EffectRenderer renderer) {
      StreamRenderer value = instance;
      if (value != null && !value.failed && !StreamBridge.clean() && renderer == value.mc.effectRenderer && value.mc.isCallingFromMinecraftThread()) {
         try {
            value.weather.particles.cleared(renderer);
         } catch (Throwable failure) {
            value.projectionFailed(failure);
         }
      }
   }

   public static void particleMoved(EffectRenderer renderer, EntityFX particle, int from, int to) {
      if (instance != null && instance.weather.particles.tracking()) {
         StreamRenderer value = particleOwner(renderer);
         if (value != null) {
            try {
               value.weather.particles.moved(renderer, particle, from, to);
            } catch (Throwable failure) {
               value.projectionFailed(failure);
            }
         }
      }
   }

   public static boolean particleTicked(EffectRenderer renderer, EntityFX particle) {
      if (instance != null && instance.weather.particles.tracking()) {
         StreamRenderer value = particleOwner(renderer);
         return value != null && value.weather.particles.ticked(renderer, particle);
      } else {
         return false;
      }
   }

   public static boolean beforeParticleUpdate(EffectRenderer renderer) {
      StreamRenderer value = particleOwner(renderer);
      if (value == null) {
         return false;
      }

      try {
         return value.weather.particles.beforeUpdate(renderer);
      } catch (Throwable failure) {
         value.projectionFailed(failure);
         return false;
      }
   }

   public static void afterParticleUpdate(EffectRenderer renderer, boolean completed) {
      StreamRenderer value = particleOwner(renderer);
      if (value != null) {
         try {
            value.weather.particles.afterUpdate(renderer, completed);
         } catch (Throwable failure) {
            value.projectionFailed(failure);
         }
      }
   }

   public static void beforePlayerVisualTick(EntityPlayerSP player) {
      StreamRenderer value = instance;
      if (value != null && !value.failed && !StreamBridge.clean()) {
         try {
            value.potions.beforePlayerUpdate(player);
         } catch (Throwable failure) {
            value.projectionFailed(failure);
         }
      }
   }

   public static void bobbingTarget(EntityPlayer player, float amount) {
      StreamRenderer value = instance;
      if (value != null && !value.failed && !StreamBridge.clean() && value.mc.thePlayer == player && value.mc.isCallingFromMinecraftThread()) {
         try {
            value.bobbing.target(player, amount);
         } catch (Throwable failure) {
            value.projectionFailed(failure);
         }
      }
   }

   public static void bobbingRidden(EntityPlayer player) {
      StreamRenderer value = instance;
      if (value != null && !value.failed && !StreamBridge.clean() && value.mc.thePlayer == player && value.mc.isCallingFromMinecraftThread()) {
         try {
            value.bobbing.ridden(player);
         } catch (Throwable failure) {
            value.projectionFailed(failure);
         }
      }
   }

   public static void bobbingOption(GameSettings settings) {
      StreamRenderer value = instance;
      if (value != null && !value.failed && !StreamBridge.clean() && value.mc.gameSettings == settings && value.mc.isCallingFromMinecraftThread()) {
         value.bobbing.optionChanged();
      }
   }

   public static Entity projectedCamera() {
      StreamRenderer value = instance;
      return value != null && !value.failed ? value.cameraState.projection() : null;
   }

   public static Entity pushPlayerCamera() {
      StreamRenderer value = instance;
      return value != null && !value.failed ? value.cameraState.projectPlayer() : null;
   }

   public static void popPlayerCamera(Entity previous) {
      StreamRenderer value = instance;
      if (value != null) {
         value.cameraState.restoreProjection(previous);
      }
   }

   public static boolean beginPrivateCameraEntity(Entity entity) {
      StreamRenderer value = instance;
      if (value != null
         && !value.failed
         && !StreamBridge.clean()
         && value.mc.isCallingFromMinecraftThread()
         && entity == Freecam.freeEntity
         && entity.worldObj == value.mc.theWorld) {
         try {
            value.weather.particles.beginPrivateSource();
            return true;
         } catch (Throwable failure) {
            value.projectionFailed(failure);
            return false;
         }
      } else {
         return false;
      }
   }

   public static boolean beginPrivateEntityParticles(Entity entity) {
      StreamRenderer value = instance;
      if (value != null
         && !value.failed
         && !StreamBridge.clean()
         && value.mc.isCallingFromMinecraftThread()
         && entity != null
         && entity.worldObj == value.mc.theWorld
         && value.cameraState.privateEntity(entity)) {
         try {
            value.weather.particles.beginPrivateSource();
            return true;
         } catch (Throwable failure) {
            value.projectionFailed(failure);
            return false;
         }
      } else {
         return false;
      }
   }

   public static boolean beginEmitterParticles(EntityParticleEmitter emitter, Entity attached) {
      StreamRenderer value = instance;
      if (value != null && !value.failed && !StreamBridge.clean() && value.mc.isCallingFromMinecraftThread() && emitter.worldObj == value.mc.theWorld) {
         try {
            return value.weather.particles.emitterTicked(emitter, attached != null && value.cameraState.privateEntity(attached));
         } catch (Throwable failure) {
            value.projectionFailed(failure);
            return false;
         }
      } else {
         return false;
      }
   }

   public static void endPrivateCameraEntity() {
      endPrivateParticles();
   }

   public static void endPrivateParticles() {
      StreamRenderer value = instance;
      if (value != null) {
         value.weather.particles.endPrivateSource();
      }
   }

   public static void beforeCameraPlayerTick(EntityPlayerSP player) {
      StreamRenderer value = instance;
      if (value != null && !value.failed && !StreamBridge.clean() && value.mc.isCallingFromMinecraftThread()) {
         try {
            value.cameraState.beforePlayer(player);
         } catch (Throwable failure) {
            value.projectionFailed(failure);
         }
      }
   }

   public static void afterCameraPlayerTick(EntityPlayerSP player) {
      StreamRenderer value = instance;
      if (value != null && !value.failed && !StreamBridge.clean() && value.mc.isCallingFromMinecraftThread()) {
         try {
            value.cameraState.afterPlayer(player);
         } catch (Throwable failure) {
            value.projectionFailed(failure);
         }
      }
   }

   public static void beforeCameraRendererTick(EntityRenderer renderer) {
      StreamRenderer value = instance;
      if (value != null && !value.failed && !StreamBridge.clean() && value.mc.isCallingFromMinecraftThread()) {
         try {
            Runnable observer = rendererTickAudit;
            if (observer != null && renderer == value.mc.entityRenderer) {
               observer.run();
            }

            value.views.distance.beforeTick(renderer);
            value.cameraState.beforeRenderer(renderer);
         } catch (Throwable failure) {
            value.projectionFailed(failure);
         }
      }
   }

   public static void afterCameraRendererTick(EntityRenderer renderer) {
      StreamRenderer value = instance;
      if (value != null && !value.failed && !StreamBridge.clean() && value.mc.isCallingFromMinecraftThread()) {
         try {
            value.views.distance.afterTick(renderer);
            value.cameraState.afterRenderer(renderer);
            value.boss.tick(renderer);
         } catch (Throwable failure) {
            value.projectionFailed(failure);
         }
      }
   }

   public static void cleanWorldBlockChanged(RenderGlobal source, int x, int y, int z, int endX, int endY, int endZ) {
      StreamRenderer value = instance;
      if (value != null && !value.failed && value.mc.isCallingFromMinecraftThread()) {
         try {
            value.scene.blockChanged(source, x, y, z, endX, endY, endZ);
         } catch (Throwable failure) {
            value.projectionFailed(failure);
         }
      }
   }

   public static void cleanWorldRendererReloaded(RenderGlobal source) {
      StreamRenderer value = instance;
      if (value != null && !value.failed && value.mc.isCallingFromMinecraftThread()) {
         value.scene.worldReloaded(source);
      }
   }

   public static void afterPlayerVisualTick(EntityPlayerSP player) {
      StreamRenderer value = instance;
      if (value != null && !value.failed && !StreamBridge.clean()) {
         try {
            value.potions.afterPlayerUpdate(player);
            value.bobbing.afterPlayer(player);
         } catch (Throwable failure) {
            value.projectionFailed(failure);
         }
      }
   }

   public static void potionAdded(EntityLivingBase entity, PotionEffect effect) {
      StreamRenderer value = instance;
      if (value != null && !value.failed && !StreamBridge.clean()) {
         try {
            value.potions.effectAdded(entity, effect);
         } catch (Throwable failure) {
            value.projectionFailed(failure);
         }
      }
   }

   public static void potionRemovedByServer(int entity, int effect) {
      StreamRenderer value = instance;
      if (value != null && !value.failed && !StreamBridge.clean()) {
         try {
            value.potions.serverRemoved(entity, effect);
         } catch (Throwable failure) {
            value.projectionFailed(failure);
         }
      }
   }

   public static void captureWorld() {
      StreamRenderer value = instance;
      if (value != null) {
         value.capture(1, 0.0F);
      }
   }

   @SubscribeEvent(priority = EventPriority.HIGHEST, receiveCanceled = true)
   public void beforeOverlays(RenderWorldLastEvent event) {
      if (this.session != 0L) {
         try {
            this.cameraState.beforeOverlay();
         } catch (Throwable failure) {
            this.projectionFailed(failure);
            return;
         }

         this.capture(2, event.partialTicks);
      }
   }

   private void capture(int stage, float partial) {
      if (this.session != 0L && !this.failed && !this.rendering && !StreamBridge.clean() && this.worldStage == 0) {
         try {
            if (this.reusableStage() != stage) {
               return;
            }

            if (this.scene.captureWorld(stage == 2, partial)) {
               this.worldStage = stage;
            }
         } catch (Exception failure) {
            this.worldStage = 0;
            LogManager.getLogger("RavenInjection").debug("Private world checkpoint unavailable", failure);
         }
      }
   }

   private int reusableStage() throws Exception {
      if (this.arc != null) {
         return 0;
      }

      boolean player = this.mc.theWorld != null && this.mc.thePlayer != null && this.mc.getRenderViewEntity() == this.mc.thePlayer;
      if (!player) {
         return 0;
      }

      if (this.cameraState.requiresReplay()) {
         return 0;
      }

      if (this.boss.requiresReplay()) {
         return 0;
      }

      if (this.bobbing.requiresReplay()) {
         return 0;
      }

      if (this.views.requiresReplay()) {
         return 0;
      }

      if (this.scene.worldReplayNeeded()) {
         return 0;
      }

      if (this.potions.requiresReplay()) {
         return 0;
      }

      if (this.weather.requiresReplay()) {
         return 0;
      }

      if (Settings.customCapes != null && Settings.customCapes.getInput() != 0.0) {
         return 0;
      }

      boolean callbacks = NativeEvents.EVENT_BUS.listening(RenderWorldLastEvent.class, WORLD_CONTRIBUTORS)
         || NativeEvents.EVENT_BUS.listening(Pre.class)
         || NativeEvents.EVENT_BUS.listening(Post.class)
         || NativeEvents.EVENT_BUS.listening(io.github.raveninjection.client.event.game.RenderLivingEvent.Specials.Pre.class)
         || NativeEvents.EVENT_BUS.listening(io.github.raveninjection.client.event.game.RenderLivingEvent.Specials.Post.class)
         || NativeEvents.EVENT_BUS.listening(RenderPlayerEvent.Pre.class)
         || NativeEvents.EVENT_BUS.listening(RenderPlayerEvent.Post.class);
      if (callbacks) {
         return 0;
      }

      boolean risky = false;
      boolean overlays = NativeEvents.EVENT_BUS.listening(RenderWorldLastEvent.class, POST_OVERLAYS);

      for (Module module : ModuleManager.modules) {
         if (module.isEnabled() && WorldReusePolicy.needsWorldReplay(module.getClass().getSimpleName(), this.mc.gameSettings.thirdPersonView)) {
            if (!overlay(module)) {
               risky = true;
               break;
            }

            overlays = true;
         }
      }

      boolean scripts = false;
      if (Raven.scriptManager != null) {
         for (Module script : Raven.scriptManager.scripts.values()) {
            if (script.isEnabled()) {
               scripts = true;
               break;
            }
         }
      }

      int result = WorldReusePolicy.stage(player, callbacks, risky, scripts, overlays, this.mc.gameSettings.anaglyph);
      return result == 1 && this.views.temporalReplayNeeded() ? 2 : result;
   }

   public static void screenChanging(GuiScreen next) {
      StreamRenderer value = instance;
      if (value != null) {
         if (next != null || !privateScreen(value.mc.currentScreen) || !replayScreen(value.base)) {
            if (!privateScreen(next)) {
               value.base = next;
            } else if (!privateScreen(value.mc.currentScreen)) {
               value.base = value.mc.currentScreen;
            }
         }
      }
   }

   private static boolean privateScreen(GuiScreen value) {
      return value != null && value.getClass().getClassLoader() == StreamRenderer.class.getClassLoader();
   }

   private static boolean replayScreen(GuiScreen guiScreen) {
      return guiScreen != null
         && (
            guiScreen.getClass().getName().equals("dev.aetheris.mc189.gui.ReplayScreen")
               || guiScreen.getClass().getName().equals("dev.aetheris.mc189.gui.LookScreen")
         );
   }

   public static boolean privateReplayScreen(GuiScreen guiScreen) {
      return instance != null && privateScreen(guiScreen);
   }

   public static GuiScreen replayReturnScreen() {
      StreamRenderer streamRenderer = instance;
      return streamRenderer != null && privateScreen(streamRenderer.mc.currentScreen) && replayScreen(streamRenderer.base) ? streamRenderer.base : null;
   }

   public static void beforeSwap() {
      StreamRenderer value = instance;
      if (value != null && value.arc == null) {
         beforeSwap(value);
      }
   }

   public static void beforeArcSwap() {
      StreamRenderer streamRenderer = instance;
      if (streamRenderer != null && streamRenderer.arc != null) {
         try {
            if (!streamRenderer.arc.inFrame()) {
               return;
            }
         } catch (Exception exception) {
            streamRenderer.projectionFailed(exception);
            return;
         }

         beforeSwap(streamRenderer);
      }
   }

   public static void afterArcSwap() {
      StreamRenderer streamRenderer = instance;
      if (streamRenderer != null && streamRenderer.arc != null && streamRenderer.session != 0L && !streamRenderer.failed) {
         try {
            streamRenderer.arc.afterFrame();
            streamRenderer.accepted = streamRenderer.arc.accepted();
         } catch (Throwable exception) {
            streamRenderer.projectionFailed(exception);
            InjectionRuntime.requestDetach();
         }
      }
   }

   public static void checkArcExport(Object object) {
      StreamRenderer streamRenderer = instance;
      if (object != null && streamRenderer != null && streamRenderer.arc != null && streamRenderer.session != 0L) {
         throw new IllegalStateException("Disable StreamProof before starting an Aetheris video export");
      }
   }

   public static AutoCloseable beginReplayRecording(float value) throws Exception {
      StreamRenderer streamRenderer = instance;
      return streamRenderer != null
            && !streamRenderer.failed
            && StreamSpoofRuntime.requested()
            && !StreamBridge.clean()
            && streamRenderer.mc.isCallingFromMinecraftThread()
            && streamRenderer.mc.theWorld != null
            && streamRenderer.mc.thePlayer != null
         ? streamRenderer.recording.begin(value, privateScreen(streamRenderer.mc.currentScreen) ? streamRenderer.base : streamRenderer.mc.currentScreen)
         : null;
   }

   public static void replayFrame(int index) {
      StreamRenderer streamRenderer = instance;
      if (streamRenderer != null) {
         streamRenderer.replayWorld = streamRenderer.mc.theWorld;
         streamRenderer.replayHidden = ReplayFramePolicy.hidden(index);
      }
   }

   private boolean protectedReplay() {
      if (this.replayWorld != this.mc.theWorld) {
         this.replayWorld = null;
         this.replayHidden = false;
      }

      return this.replayHidden && this.replayWorld != null;
   }

   private void closeSession() {
      if (this.arc != null) {
         this.arc.close();
      } else if (this.session != 0L) {
         StreamBridge.close(this.session);
      }
   }

   private void drawReplayGui(GuiScreen guiScreen, float value) throws Exception {
      RenderSnapshot renderSnapshot = new RenderSnapshot(guiScreen, guiScreen.getClass());
      renderSnapshot.save();
      this.replayGuiGraphics.save();
      this.replayGuiGl.save(true);

      try {
         ScaledResolution scaledResolution = new ScaledResolution(this.mc);
         this.mc.entityRenderer.setupOverlayRendering();
         GlStateManager.clear(256);
         int index = Mouse.getX() * scaledResolution.getScaledWidth() / this.mc.displayWidth;
         int scaledHeight = scaledResolution.getScaledHeight() - Mouse.getY() * scaledResolution.getScaledHeight() / this.mc.displayHeight - 1;
         guiScreen.drawScreen(index, scaledHeight, value);
      } finally {
         try {
            renderSnapshot.restore();
         } finally {
            try {
               this.replayGuiGraphics.restore();
            } finally {
               this.replayGuiGl.restore();
            }
         }
      }
   }

   private static void beforeSwap(StreamRenderer streamRenderer) {
      if (!streamRenderer.rendering && !StreamBridge.clean()) {
         streamRenderer.rendering = true;

         try {
            StreamSpoofRuntime.apply();
            if (!privateScreen(streamRenderer.mc.currentScreen)) {
               streamRenderer.base = streamRenderer.mc.currentScreen;
            }

            IntConsumer intConsumer = audit;
            boolean flag = streamRenderer.protectedReplay();
            if (streamRenderer.session != 0L || flag) {
               if (streamRenderer.failed) {
                  streamRenderer.scene.fallback();
                  return;
               }

               if (intConsumer != null) {
                  intConsumer.accept(0);
               }

               if (!flag) {
                  if (streamRenderer.arc != null) {
                     streamRenderer.arc.capture();
                  } else if (StreamBridge.submit(streamRenderer.session, 0, streamRenderer.mc.displayWidth, streamRenderer.mc.displayHeight)) {
                     streamRenderer.accepted++;
                  }
               }

               if (streamRenderer.mc.theWorld != null && streamRenderer.mc.getRenderViewEntity() == null) {
                  streamRenderer.scene.fallback();
                  return;
               }

               float timer = ((IAccessorMinecraft)streamRenderer.mc).getTimer().renderPartialTicks;
               boolean flag2 = WorldReusePolicy.reusable(streamRenderer.worldStage, streamRenderer.reusableStage()) && streamRenderer.scene.checkpointValid();
               streamRenderer.boss.begin();

               try {
                  streamRenderer.scene.render(timer, streamRenderer.base, flag2);
               } finally {
                  streamRenderer.boss.restore();
               }

               if (flag) {
                  GuiScreen guiScreen = privateScreen(streamRenderer.mc.currentScreen) ? streamRenderer.mc.currentScreen : null;
                  if (guiScreen != null) {
                     streamRenderer.drawReplayGui(guiScreen, timer);
                  }

                  if (streamRenderer.session != 0L) {
                     if (streamRenderer.arc != null) {
                        streamRenderer.arc.capture();
                     } else if (StreamBridge.submit(streamRenderer.session, 0, streamRenderer.mc.displayWidth, streamRenderer.mc.displayHeight)) {
                        streamRenderer.accepted++;
                     }
                  }

                  if (guiScreen != null && streamRenderer.session != 0L) {
                     streamRenderer.boss.begin();

                     try {
                        streamRenderer.scene.render(timer, streamRenderer.base, false);
                     } finally {
                        streamRenderer.boss.restore();
                     }
                  }
               }

               if (flag2) {
                  streamRenderer.reusedFrames++;
               } else {
                  streamRenderer.replayedFrames++;
               }

               streamRenderer.replayProjected = flag;
               streamRenderer.frames++;
               if (streamRenderer.session != 0L) {
                  streamRenderer.activeFrames++;
               }

               if (intConsumer != null) {
                  intConsumer.accept(1);
               }

               return;
            }

            if (streamRenderer.replayProjected) {
               streamRenderer.scene.suspend();
               streamRenderer.replayProjected = false;
            }

            if (intConsumer != null) {
               intConsumer.accept(0);
               intConsumer.accept(1);
            }
         } catch (Throwable exception) {
            streamRenderer.failed = true;
            streamRenderer.scene.fallback();
            LogManager.getLogger("RavenInjection").error("Private rendering stopped", exception);
            InjectionRuntime.requestDetach();
            return;
         } finally {
            streamRenderer.achievements.finishFrame();
            streamRenderer.profiler.finishFrame();
            streamRenderer.rendering = false;
            streamRenderer.worldStage = 0;
         }
      } else {
         throw new IllegalStateException("Nested display update during private rendering");
      }
   }
}
