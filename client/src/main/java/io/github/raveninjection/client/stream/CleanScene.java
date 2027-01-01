/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  io.github.raveninjection.hook.StreamBridge
 *  org.lwjgl.input.Mouse
 *  org.lwjgl.opengl.ARBFramebufferObject
 *  org.lwjgl.opengl.GL11
 *  org.lwjgl.opengl.GL30
 *  org.lwjgl.opengl.GLContext
 */
package io.github.raveninjection.client.stream;

import io.github.raveninjection.client.stream.BobbingVisualState;
import io.github.raveninjection.client.stream.CameraVisualState;
import io.github.raveninjection.client.stream.CleanLightmap;
import io.github.raveninjection.client.stream.CleanShaderHistory;
import io.github.raveninjection.client.stream.CleanWorldView;
import io.github.raveninjection.client.stream.GlSnapshot;
import io.github.raveninjection.client.stream.PotionVisualState;
import io.github.raveninjection.client.stream.RenderContext;
import io.github.raveninjection.client.stream.RenderSnapshot;
import io.github.raveninjection.client.stream.StreamRenderer;
import io.github.raveninjection.client.stream.ViewVisualState;
import io.github.raveninjection.client.stream.WeatherVisualState;
import io.github.raveninjection.client.stream.mixin.StreamInventoryEffectsAccess;
import io.github.raveninjection.client.stream.mixin.StreamMinecraftAccess;
import io.github.raveninjection.client.stream.mixin.StreamRendererAccess;
import io.github.raveninjection.hook.StreamBridge;
import java.lang.reflect.Field;
import keystrokesmod.mixin.impl.accessor.IAccessorEntityRenderer;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.impl.player.Freecam;
import keystrokesmod.module.impl.render.Freelook;
import keystrokesmod.module.impl.render.Tracers;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.particle.EntityFX;
import net.minecraft.client.renderer.ActiveRenderInfo;
import net.minecraft.client.renderer.EntityRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.InventoryEffectRenderer;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.client.shader.Framebuffer;
import net.minecraft.client.shader.ShaderGroup;
import net.minecraft.entity.Entity;
import net.minecraft.entity.boss.BossStatus;
import net.minecraft.util.MovingObjectPosition;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.ARBFramebufferObject;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GLContext;

final class CleanScene
implements AutoCloseable {
    private final Minecraft mc;
    private final boolean arc;
    private final RenderContext context = new RenderContext();
    private final GlSnapshot gl = new GlSnapshot();
    private final RenderSnapshot.Group graphics = new RenderSnapshot.Group();
    private final CleanLightmap lightmap = new CleanLightmap();
    private final CleanShaderHistory shaderHistory;
    private final PotionVisualState potions;
    private final WeatherVisualState weather;
    private final CameraVisualState cameraState;
    private final BobbingVisualState bobbingState;
    private final ViewVisualState views;
    private final CleanWorldView worldView;
    private boolean separateWorld;
    private RenderSnapshot.Group state;
    private Object renderer;
    private Object hud;
    private Object font;
    private GuiScreen cachedScreen;
    private RenderSnapshot screenState;
    private Framebuffer image;
    private Framebuffer main;
    private RenderSnapshot mainState;
    private RenderSnapshot imageState;
    private boolean valid;
    private boolean checkpointFromFinishedWorld;
    private EntityRenderer checkpointRenderer;
    private int checkpointMainTexture;
    private int checkpointMainFramebuffer;
    private final Field freelookPerspective;
    private final Field freelookFov;
    private final Field tracerBobbing;

    CleanScene(Minecraft mc) throws Exception {
        this(mc, null, null, null);
    }

    CleanScene(Minecraft mc, boolean separateWorld) throws Exception {
        this(mc, null, null, null);
        this.separateWorld = separateWorld;
    }

    CleanScene(Minecraft mc, PotionVisualState potions, WeatherVisualState weather, CameraVisualState cameraState) throws Exception {
        this(mc, potions, weather, cameraState, null);
    }

    CleanScene(Minecraft mc, PotionVisualState potions, WeatherVisualState weather, CameraVisualState cameraState, BobbingVisualState bobbing) throws Exception {
        this(mc, potions, weather, cameraState, bobbing, null);
    }

    CleanScene(Minecraft mc, PotionVisualState potions, WeatherVisualState weather, CameraVisualState cameraState, BobbingVisualState bobbing, ViewVisualState views) throws Exception {
        this(mc, potions, weather, cameraState, bobbing, views, false);
    }

    CleanScene(Minecraft mc, PotionVisualState potions, WeatherVisualState weather, CameraVisualState cameraState, BobbingVisualState bobbing, ViewVisualState views, boolean lazy) throws Exception {
        this(mc, potions, weather, cameraState, bobbing, views, lazy, false);
    }

    CleanScene(Minecraft minecraft, PotionVisualState potionVisualState, WeatherVisualState weatherVisualState, CameraVisualState cameraVisualState, BobbingVisualState bobbingVisualState, ViewVisualState viewVisualState, boolean flag, boolean flag2) throws Exception {
        this.mc = minecraft;
        this.arc = flag2;
        this.potions = potionVisualState;
        this.weather = weatherVisualState;
        this.cameraState = cameraVisualState;
        this.bobbingState = bobbingVisualState;
        this.views = viewVisualState;
        this.separateWorld = viewVisualState != null;
        this.shaderHistory = viewVisualState == null ? new CleanShaderHistory() : viewVisualState.history;
        this.worldView = new CleanWorldView(minecraft);
        if (!flag2 && !OpenGlHelper.isFramebufferEnabled()) {
            throw new IllegalStateException("Private rendering requires framebuffer support");
        }
        this.graphics.statics(GlStateManager.class, true);
        this.graphics.statics(ActiveRenderInfo.class, false);
        this.graphics.statics(BossStatus.class, false);
        this.graphics.statics(EntityFX.class, false);
        this.freelookPerspective = Freelook.class.getDeclaredField("previousPerspective");
        this.freelookFov = Freelook.class.getDeclaredField("lastFov");
        this.tracerBobbing = Tracers.class.getDeclaredField("viewBobbingEnabled");
        this.freelookPerspective.setAccessible(true);
        this.freelookFov.setAccessible(true);
        this.tracerBobbing.setAccessible(true);
        if (!flag) {
            this.resize();
        }
    }

    private void resize() {
        this.context.requireCurrent();
        if (this.arc) {
            return;
        }
        if (this.image != null && this.image.framebufferWidth == this.mc.displayWidth && this.image.framebufferHeight == this.mc.displayHeight && this.main == this.mc.getFramebuffer()) {
            return;
        }
        if (this.image != null) {
            this.image.deleteFramebuffer();
        }
        this.main = this.mc.getFramebuffer();
        this.image = new Framebuffer(this.mc.displayWidth, this.mc.displayHeight, true);
        this.mainState = new RenderSnapshot(this.main, Framebuffer.class);
        this.imageState = new RenderSnapshot(this.image, Framebuffer.class);
        this.valid = false;
    }

    private void objects() {
        if (this.renderer == this.mc.entityRenderer && this.hud == this.mc.ingameGUI && this.font == this.mc.fontRendererObj) {
            return;
        }
        this.renderer = this.mc.entityRenderer;
        this.hud = this.mc.ingameGUI;
        this.font = this.mc.fontRendererObj;
        this.state = new RenderSnapshot.Group();
        this.state.add(this.mc.entityRenderer);
        this.state.add(this.mc.entityRenderer.itemRenderer);
        this.state.add(this.mc.ingameGUI);
        this.state.add(this.mc.ingameGUI.getChatGUI());
        this.state.add(this.mc.ingameGUI.getTabList());
        this.state.add(this.mc.getRenderManager());
        this.state.add(this.mc.getRenderItem());
        this.state.add(this.font);
    }

    boolean checkpointValid() {
        if (this.arc) {
            return false;
        }
        return this.context.current() && this.main == this.mc.getFramebuffer() && this.image != null && this.checkpointRenderer == this.mc.entityRenderer && this.image.framebufferWidth == this.mc.displayWidth && this.image.framebufferHeight == this.mc.displayHeight && this.main.framebufferTexture == this.checkpointMainTexture && this.main.framebufferObject == this.checkpointMainFramebuffer;
    }

    /*
     * WARNING - Removed try catching itself - possible behaviour change.
     */
    boolean captureWorld(boolean finishWorld, float partial) throws Exception {
        if (this.arc) {
            return false;
        }
        boolean bl = this.checkpointFromFinishedWorld = !finishWorld;
        if (GL11.glGetInteger((int)36006) != this.mc.getFramebuffer().framebufferObject) {
            return false;
        }
        if (finishWorld) {
            this.objects();
        }
        this.graphics.save();
        this.gl.save(this.arc);
        boolean stateSaved = false;
        boolean framebufferSaved = false;
        boolean clean = false;
        try {
            this.resize();
            this.valid = false;
            this.checkpointRenderer = this.mc.entityRenderer;
            this.checkpointMainTexture = this.main.framebufferTexture;
            this.checkpointMainFramebuffer = this.main.framebufferObject;
            int source = this.main.framebufferObject;
            boolean core = GLContext.getCapabilities().OpenGL30;
            if (core) {
                GL30.glBindFramebuffer((int)36008, (int)source);
            } else {
                ARBFramebufferObject.glBindFramebuffer((int)36008, (int)source);
            }
            int buffer = GL11.glGetInteger((int)3074);
            try {
                GL11.glReadBuffer((int)36064);
                if (core) {
                    GL30.glBindFramebuffer((int)36009, (int)this.image.framebufferObject);
                } else {
                    ARBFramebufferObject.glBindFramebuffer((int)36009, (int)this.image.framebufferObject);
                }
                GL11.glDrawBuffer((int)36064);
                GL11.glDisable((int)3089);
                GL11.glDisable((int)36281);
                if (core) {
                    GL30.glBlitFramebuffer((int)0, (int)0, (int)this.mc.displayWidth, (int)this.mc.displayHeight, (int)0, (int)0, (int)this.mc.displayWidth, (int)this.mc.displayHeight, (int)16384, (int)9728);
                } else {
                    ARBFramebufferObject.glBlitFramebuffer((int)0, (int)0, (int)this.mc.displayWidth, (int)this.mc.displayHeight, (int)0, (int)0, (int)this.mc.displayWidth, (int)this.mc.displayHeight, (int)16384, (int)9728);
                }
            }
            finally {
                GL11.glReadBuffer((int)buffer);
            }
            if (finishWorld) {
                this.state.save();
                stateSaved = true;
                this.mainState.save();
                this.imageState.save();
                framebufferSaved = true;
                StreamBridge.beginClean();
                clean = true;
                this.imageState.restoreTo(this.main);
                this.main.bindFramebuffer(true);
                StreamRendererAccess access = (StreamRendererAccess)((Object)this.mc.entityRenderer);
                if (access.ravenstream$getRenderHand()) {
                    GlStateManager.clear(256);
                    access.ravenstream$renderHand(partial, 2);
                    access.ravenstream$renderDirections(partial);
                }
                this.finishWorld(partial, this.checkpointMainTexture);
            }
            boolean bl2 = true;
            return bl2;
        }
        finally {
            try {
                if (framebufferSaved) {
                    this.mainState.restore();
                }
                if (stateSaved) {
                    this.state.restore();
                }
                this.graphics.restore();
            }
            finally {
                try {
                    this.gl.restore();
                }
                finally {
                    if (clean) {
                        StreamBridge.endClean();
                    }
                }
            }
        }
    }

    /*
     * WARNING - Removed try catching itself - possible behaviour change.
     */
    private void finishWorld(float partial, int privateMainTexture) throws Exception {
        boolean use;
        if (!OpenGlHelper.shadersSupported) {
            return;
        }
        this.mc.renderGlobal.renderEntityOutlineFramebuffer();
        ShaderGroup shader = this.views == null ? this.mc.entityRenderer.getShaderGroup() : this.views.shader();
        boolean bl = use = this.views == null ? ((IAccessorEntityRenderer)((Object)this.mc.entityRenderer)).getUseShader() : this.views.useShader();
        if (shader != null && use) {
            GlStateManager.matrixMode(5890);
            GlStateManager.pushMatrix();
            GlStateManager.loadIdentity();
            try {
                this.shaderHistory.begin(shader, this.main, privateMainTexture);
                shader.loadShaderGroup(partial);
            }
            finally {
                try {
                    this.shaderHistory.restore();
                }
                finally {
                    GlStateManager.popMatrix();
                }
            }
        }
        if (shader == null) {
            this.shaderHistory.close();
        }
        this.main.bindFramebuffer(true);
    }

    /*
     * Opcode count of 13843 triggered aggressive code reduction.  Override with --aggressivesizethreshold.
     * WARNING - Removed try catching itself - possible behaviour change.
     */
    void render(float partial, GuiScreen base, boolean reuseWorld) throws Exception {
        this.objects();
        if (base != this.cachedScreen) {
            this.cachedScreen = base;
            this.screenState = base == null ? null : new RenderSnapshot(base, base.getClass());
        }
        this.state.save();
        this.graphics.save();
        Entity camera = this.mc.getRenderViewEntity();
        Entity pointed = this.mc.pointedEntity;
        MovingObjectPosition hit = this.mc.objectMouseOver;
        GuiScreen screen = this.mc.currentScreen;
        int perspective = this.mc.gameSettings.thirdPersonView;
        float fov = this.mc.gameSettings.fovSetting;
        boolean bobbing = this.mc.gameSettings.viewBobbing;
        boolean profiler = this.mc.mcProfiler.profilingEnabled;
        boolean focus = this.mc.inGameHasFocus;
        boolean snapshot = false;
        boolean clean = false;
        boolean screenSaved = false;
        boolean framebufferSaved = false;
        int privateMainTexture = -1;
        this.gl.save(this.arc);
        snapshot = true;
        try {
            StreamBridge.beginClean();
            clean = true;
            if (this.views != null && reuseWorld && this.checkpointFromFinishedWorld) {
                this.views.originalFrame();
            }
            if (this.potions != null) {
                this.potions.begin();
            }
            if (this.weather != null) {
                this.weather.begin(partial);
            }
            if (this.cameraState != null) {
                this.cameraState.begin();
            }
            if (this.bobbingState != null) {
                this.bobbingState.begin();
            }
            if (this.views != null) {
                this.views.begin();
            }
            this.resize();
            if (!this.arc) {
                this.mainState.save();
                privateMainTexture = this.main.framebufferTexture;
                this.imageState.save();
                framebufferSaved = true;
                this.imageState.restoreTo(this.main);
            }
            this.mc.currentScreen = base;
            this.mc.inGameHasFocus = false;
            this.mc.mcProfiler.profilingEnabled = false;
            if (base != null) {
                ScaledResolution scale = new ScaledResolution(this.mc);
                if (base.width != scale.getScaledWidth() || base.height != scale.getScaledHeight()) {
                    base.setWorldAndResolution(this.mc, scale.getScaledWidth(), scale.getScaledHeight());
                }
                this.screenState.save();
                screenSaved = true;
                if (this.potions != null && base instanceof InventoryEffectRenderer) {
                    ((StreamInventoryEffectsAccess)((Object)base)).ravenstream$refreshPotionLayout();
                }
            }
            if (this.cameraState == null && camera == Freecam.freeEntity && camera != null && StreamRenderer.projectedCamera() == null) {
                ((StreamMinecraftAccess)((Object)this.mc)).ravenstream$setView(this.mc.thePlayer);
            }
            Freelook freelook = ModuleManager.freelook;
            if (this.views == null && freelook != null && freelook.isEnabled() && Freelook.perspectiveToggled) {
                this.mc.gameSettings.thirdPersonView = this.freelookPerspective.getInt(freelook);
                this.mc.gameSettings.fovSetting = this.freelookFov.getFloat(freelook);
            }
            Tracers tracers = (Tracers)ModuleManager.getModule(Tracers.class);
            if (this.bobbingState == null && tracers != null && tracers.isEnabled()) {
                this.mc.gameSettings.viewBobbing = this.tracerBobbing.getBoolean(tracers);
            }
            if (!this.arc) {
                this.main.bindFramebuffer(true);
            }
            GlStateManager.colorMask(true, true, true, true);
            GlStateManager.depthMask(true);
            GlStateManager.clearColor(0.0f, 0.0f, 0.0f, 1.0f);
            GlStateManager.clear((reuseWorld ? 0 : 16384) | 0x100);
            EntityRenderer view = this.mc.entityRenderer;
            if (this.mc.theWorld != null && this.mc.thePlayer != null) {
                if (!reuseWorld) {
                    this.worldView.begin(this.separateWorld);
                    this.worldView.observeProjection(partial);
                    if (this.cameraState != null && this.cameraState.projectsEntities()) {
                        view.getMouseOver(partial);
                    }
                    this.lightmap.begin(view);
                    StreamRendererAccess traversal = (StreamRendererAccess)((Object)view);
                    traversal.ravenstream$setFrameCount(traversal.ravenstream$getFrameCount() ^ Integer.MIN_VALUE);
                    this.worldView.prepareCold(partial);
                    view.renderWorld(partial, 0L);
                } else {
                    this.worldView.begin(false);
                }
                if (!reuseWorld) {
                    this.finishWorld(partial, privateMainTexture);
                }
                if (!this.mc.gameSettings.hideGUI || base != null) {
                    GlStateManager.alphaFunc(516, 0.1f);
                    StreamRenderer.beginHudProjection(this.views != null);
                    try {
                        this.mc.ingameGUI.renderGameOverlay(partial);
                    }
                    finally {
                        StreamRenderer.endHudProjection();
                    }
                }
            } else {
                this.worldView.close();
                this.shaderHistory.close();
                GlStateManager.viewport(0, 0, this.mc.displayWidth, this.mc.displayHeight);
                GlStateManager.matrixMode(5889);
                GlStateManager.loadIdentity();
                GlStateManager.matrixMode(5888);
                GlStateManager.loadIdentity();
                view.setupOverlayRendering();
            }
            if (base != null) {
                ScaledResolution scale = new ScaledResolution(this.mc);
                GlStateManager.clear(256);
                int x = Mouse.getX() * scale.getScaledWidth() / this.mc.displayWidth;
                int y = scale.getScaledHeight() - Mouse.getY() * scale.getScaledHeight() / this.mc.displayHeight - 1;
                base.drawScreen(x, y, partial);
            }
            StreamRenderer.renderProfiler();
            StreamRenderer.renderAchievements();
            if (this.views != null) {
                StreamRenderer.bossDrawn();
            }
            if (!this.arc) {
                this.image.unbindFramebuffer();
                this.image.framebufferRender(this.mc.displayWidth, this.mc.displayHeight);
            }
            this.valid = true;
        }
        finally {
            try {
                this.worldView.restore();
                if (this.cameraState != null) {
                    this.cameraState.restore();
                }
            }
            finally {
                try {
                    if (this.views != null) {
                        this.views.restore();
                    }
                }
                finally {
                    try {
                        if (this.bobbingState != null) {
                            this.bobbingState.restore();
                        }
                    }
                    finally {
                        try {
                            if (this.weather != null) {
                                this.weather.restore();
                            }
                        }
                        finally {
                            try {
                                if (this.potions != null) {
                                    this.potions.restore();
                                }
                            }
                            finally {
                                try {
                                    this.lightmap.restore();
                                }
                                finally {
                                    try {
                                        this.mc.currentScreen = screen;
                                        this.mc.inGameHasFocus = focus;
                                        if (this.mc.getRenderViewEntity() != camera) {
                                            ((StreamMinecraftAccess)((Object)this.mc)).ravenstream$setView(camera);
                                        }
                                        this.mc.pointedEntity = pointed;
                                        this.mc.objectMouseOver = hit;
                                        this.mc.gameSettings.thirdPersonView = perspective;
                                        this.mc.gameSettings.fovSetting = fov;
                                        this.mc.gameSettings.viewBobbing = bobbing;
                                        this.mc.mcProfiler.profilingEnabled = profiler;
                                        if (framebufferSaved) {
                                            this.mainState.restore();
                                        }
                                        if (screenSaved) {
                                            this.screenState.restore();
                                        }
                                        this.state.restore();
                                        this.graphics.restore();
                                    }
                                    finally {
                                        try {
                                            if (snapshot) {
                                                this.gl.restore();
                                            }
                                        }
                                        finally {
                                            if (clean) {
                                                StreamBridge.endClean();
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    void fallback() {
        if (!RenderContext.available()) {
            return;
        }
        try {
            this.graphics.save();
        }
        catch (IllegalAccessException failure) {
            throw new IllegalStateException(failure);
        }
        this.gl.save(this.arc);
        try {
            if (!this.arc) {
                OpenGlHelper.glBindFramebuffer(OpenGlHelper.GL_FRAMEBUFFER, 0);
            }
            if (!this.arc && this.valid && this.context.current() && this.image.framebufferWidth == this.mc.displayWidth && this.image.framebufferHeight == this.mc.displayHeight) {
                this.image.framebufferRender(this.mc.displayWidth, this.mc.displayHeight);
            } else {
                GL11.glDisable((int)3089);
                GL11.glColorMask((boolean)true, (boolean)true, (boolean)true, (boolean)true);
                GL11.glClearColor((float)0.0f, (float)0.0f, (float)0.0f, (float)1.0f);
                GL11.glClear((int)16384);
            }
        }
        finally {
            try {
                this.graphics.restore();
            }
            catch (IllegalAccessException failure) {
                throw new IllegalStateException(failure);
            }
            finally {
                this.gl.restore();
            }
        }
    }

    int framebuffer() {
        return this.image == null ? -1 : this.image.framebufferObject;
    }

    void blockChanged(RenderGlobal source, int x, int y, int z, int endX, int endY, int endZ) {
        this.worldView.blockChanged(source, x, y, z, endX, endY, endZ);
    }

    void worldReloaded(RenderGlobal source) {
        this.worldView.reloaded(source);
    }

    boolean worldReplayNeeded() throws Exception {
        return this.worldView.needsReplay();
    }

    void suspend() {
        try {
            this.close();
        }
        finally {
            this.valid = false;
            this.main = null;
            this.imageState = null;
            this.mainState = null;
        }
    }

    @Override
    public void close() {
        try {
            this.worldView.close();
            if (this.views == null) {
                this.shaderHistory.close();
            }
        }
        catch (Exception failure) {
            throw new IllegalStateException(failure);
        }
        finally {
            try {
                this.lightmap.close();
            }
            finally {
                if (this.image != null) {
                    if (this.context.current()) {
                        this.image.deleteFramebuffer();
                    }
                    this.image = null;
                }
            }
        }
    }
}

