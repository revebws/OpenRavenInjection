package io.github.raveninjection.client.stream;

import io.github.raveninjection.client.platform.ReflectionAccess;
import io.github.raveninjection.client.render.RenderBackend;
import io.github.raveninjection.client.stream.RenderSnapshot.Group;
import io.github.raveninjection.client.stream.mixin.StreamChunkDispatcherAccess;
import io.github.raveninjection.client.stream.mixin.StreamChunkWorkerAccess;
import io.github.raveninjection.client.stream.mixin.StreamRendererAccess;
import io.github.raveninjection.hook.StreamBridge;
import java.lang.reflect.Field;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.BlockingQueue;
import keystrokesmod.mixin.impl.accessor.IAccessorEntityRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.renderer.EntityRenderer;
import net.minecraft.client.renderer.GLAllocation;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RegionRenderCacheBuilder;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.client.renderer.ViewFrustum;
import net.minecraft.client.renderer.chunk.ChunkCompileTaskGenerator;
import net.minecraft.client.renderer.chunk.ChunkRenderDispatcher;
import net.minecraft.client.renderer.chunk.ChunkRenderWorker;
import net.minecraft.client.renderer.chunk.CompiledChunk;
import net.minecraft.client.renderer.chunk.RenderChunk;
import net.minecraft.client.renderer.chunk.SetVisibility;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.vertex.VertexBuffer;
import net.minecraft.client.shader.ShaderGroup;
import net.minecraft.entity.Entity;

public final class CleanWorldView implements AutoCloseable {
   private static final IdentityHashMap<ChunkRenderDispatcher, CleanWorldView> OWNED = new IdentityHashMap<>();
   private static CleanWorldView constructing;
   private static Thread constructingThread;
   private final Minecraft mc;
   private final RenderContext context = new RenderContext();
   private final GlSnapshot setupGl = new GlSnapshot();
   private final Group setupGraphics = new Group();
   private final GlSnapshot releaseGl = new GlSnapshot();
   private final Group releaseGraphics = new Group();
   private final Field dispatcherField = ReflectionAccess.findField(RenderGlobal.class, "renderDispatcher");
   private final Field frustum = ReflectionAccess.findField(RenderGlobal.class, "viewFrustum");
   private final Field cloudTick = ReflectionAccess.findField(RenderGlobal.class, "cloudTickCounter");
   private final Field damage = ReflectionAccess.findField(RenderGlobal.class, "damagedBlocks");
   private final Field outline = ReflectionAccess.findField(RenderGlobal.class, "entityOutlineShader");
   private final Field startup = ReflectionAccess.findField(RenderGlobal.class, "renderEntitiesStartupCounter");
   private final Field pending = ReflectionAccess.findField(RenderGlobal.class, "chunksToUpdate");
   private final Field dirty = ReflectionAccess.findField(RenderGlobal.class, "displayListEntitiesDirty");
   private final Field infos = ReflectionAccess.findField(RenderGlobal.class, "renderInfos");
   private final Field fov = ReflectionAccess.findField(EntityRenderer.class, "fovModifierHand");
   private final Field previousFov = ReflectionAccess.findField(EntityRenderer.class, "fovModifierHandPrev");
   private final Field zoom = ReflectionAccess.findField(EntityRenderer.class, "cameraZoom");
   private final Field cameraDistance = ReflectionAccess.findField(EntityRenderer.class, "thirdPersonDistance");
   private final Field previousDistance = ReflectionAccess.findField(EntityRenderer.class, "thirdPersonDistanceTemp");
   private final Field[] skies = new Field[]{
      ReflectionAccess.findField(RenderGlobal.class, "skyVBO"),
      ReflectionAccess.findField(RenderGlobal.class, "sky2VBO"),
      ReflectionAccess.findField(RenderGlobal.class, "starVBO")
   };
   private final Field[] lists = new Field[]{
      ReflectionAccess.findField(RenderGlobal.class, "glSkyList"),
      ReflectionAccess.findField(RenderGlobal.class, "glSkyList2"),
      ReflectionAccess.findField(RenderGlobal.class, "starGLCallList")
   };
   private RenderGlobal own;
   private RenderGlobal source;
   private RenderGlobal saved;
   private WorldClient world;
   private ChunkRenderDispatcher dispatcher;
   private int allowance;
   private long deadline;
   private boolean scoped;
   private boolean invalid;
   private int width;
   private int height;
   private boolean cold;
   private int initialCompiled;
   private long initialBuildNs;
   private long cacheCreationNs;
   private int initialRemaining;
   private int projectionFov;
   private int projectionPerspective;
   private int projectionWidth;
   private int projectionHeight;
   private long projectionZoom;
   private int projectionDistance;
   private boolean projectionKnown;
   private final IdentityHashMap<RenderChunk, Integer> indices = new IdentityHashMap<>();
   private final IdentityHashMap<RenderChunk, Boolean> privateVisible = new IdentityHashMap<>();
   private Field infoChunk;
   private boolean borrowedSky;
   private boolean outlineAttempted;
   private ArgentumWorldView argentum;
   private int skippedSkyBuilds;
   private int outlineCreations;
   private CleanChunkBuilder<ChunkCompileTaskGenerator> builder;
   private boolean fresh;

   CleanWorldView(Minecraft mc) throws Exception {
      this.mc = mc;
      this.setupGraphics.statics(GlStateManager.class, true);
      this.releaseGraphics.statics(GlStateManager.class, true);
   }

   void begin(boolean needed) throws Exception {
      if (this.scoped) {
         throw new IllegalStateException("Nested clean world renderer scope");
      }

      if (needed && this.mc.theWorld != null) {
         if (this.own != null
            && (
               this.invalid
                  || !this.context.current()
                  || this.world != this.mc.theWorld
                  || this.source != this.mc.renderGlobal
                  || this.argentum != null && !this.argentum.valid()
            )) {
            this.close();
         }

         this.context.requireCurrent();
         Throwable buildFailure = this.builder == null ? null : this.builder.failure();
         if (buildFailure != null) {
            this.close();
            throw new IllegalStateException("Clean chunk compilation failed", buildFailure);
         }

         if (this.own == null) {
            long creating = System.nanoTime();
            this.source = this.mc.renderGlobal;
            this.world = this.mc.theWorld;
            if (this.source.getClass() != RenderGlobal.class) {
               throw new IllegalStateException("The custom world renderer needs explicit camera-cache support");
            }

            this.setupGraphics.save();
            this.setupGl.save(RenderBackend.usesCompatibilityRenderer());

            try {
               CleanWorldView previous = constructing;
               Thread previousThread = constructingThread;
               constructing = this;
               constructingThread = Thread.currentThread();
               this.skippedSkyBuilds = 0;

               try {
                  this.own = new RenderGlobal(this.mc);
               } finally {
                  constructing = previous;
                  constructingThread = previousThread;
               }

               this.dispatcher = (ChunkRenderDispatcher)this.dispatcherField.get(this.own);
               OWNED.put(this.dispatcher, this);

               for (Field field : this.skies) {
                  field.set(this.own, field.get(this.source));
               }

               for (Field field : this.lists) {
                  field.setInt(this.own, field.getInt(this.source));
               }

               this.borrowedSky = true;
               this.outlineAttempted = false;
               this.outlineCreations = 0;
               this.own.setWorldAndLoadRenderers(this.world);
               this.world.removeWorldAccess(this.own);
               this.argentum = ArgentumWorldView.open(this.source, this.own);
               if (this.argentum == null) {
                  this.builder = startBuilder(this.dispatcher);
               }

               this.startup.setInt(this.own, 0);
               CompiledChunk transparent = new CompiledChunk();
               SetVisibility visible = new SetVisibility();
               visible.setAllVisible(true);
               transparent.setVisibility(visible);
               RenderChunk[] chunks = ((ViewFrustum)this.frustum.get(this.own)).renderChunks;

               for (int index = 0; index < chunks.length; index++) {
                  RenderChunk chunk = chunks[index];
                  this.indices.put(chunk, index);
                  if (chunk.getCompiledChunk() == CompiledChunk.DUMMY) {
                     chunk.setCompiledChunk(transparent);
                  }
               }

               this.width = this.mc.displayWidth;
               this.height = this.mc.displayHeight;
               this.invalid = false;
               this.cold = this.fresh = true;
               this.initialCompiled = 0;
            } catch (Throwable failure) {
               this.close();
               throw failure;
            } finally {
               try {
                  this.setupGraphics.restore();
               } finally {
                  this.setupGl.restore();
               }
            }

            this.cacheCreationNs = System.nanoTime() - creating;
         }

         if (this.width != this.mc.displayWidth || this.height != this.mc.displayHeight) {
            this.own.createBindEntityOutlineFbs(this.mc.displayWidth, this.mc.displayHeight);
            this.width = this.mc.displayWidth;
            this.height = this.mc.displayHeight;
         }

         if (!this.outlineAttempted && this.mc.thePlayer.isSpectator() && this.mc.gameSettings.keyBindSpectatorOutlines.isKeyDown()) {
            this.setupGraphics.save();
            this.setupGl.save(RenderBackend.usesCompatibilityRenderer());
            this.outlineAttempted = true;

            try {
               this.own.makeEntityOutlineShader();
               if (this.outline.get(this.own) != null) {
                  this.outlineCreations++;
               }
            } finally {
               try {
                  this.setupGraphics.restore();
               } finally {
                  this.setupGl.restore();
               }
            }
         }

         this.cloudTick.setInt(this.own, this.cloudTick.getInt(this.source));
         Map<Object, Object> targetDamage = (Map<Object, Object>)this.damage.get(this.own);
         targetDamage.clear();
         targetDamage.putAll((Map<? extends Object, ? extends Object>)this.damage.get(this.source));
         this.allowance = 2;
         this.deadline = 0L;
         if (this.builder != null) {
            this.dispatcher.runChunkUploads(System.nanoTime() + 1000000L);
         }

         this.saved = this.mc.renderGlobal;
         this.mc.renderGlobal = this.own;
         this.scoped = true;
      } else {
         this.close();
      }
   }

   boolean needsReplay() throws Exception {
      if (this.own != null && this.world == this.mc.theWorld && this.source == this.mc.renderGlobal) {
         ViewFrustum privateView = (ViewFrustum)this.frustum.get(this.source);
         if (privateView != null && !this.invalid) {
            List<?> visible = (List<?>)this.infos.get(this.own);
            if (visible.isEmpty()) {
               return true;
            }

            this.privateVisible.clear();

            for (Object info : (List)this.infos.get(this.source)) {
               if (this.infoChunk == null) {
                  this.infoChunk = ReflectionAccess.findField(info.getClass(), "renderChunk");
               }

               this.privateVisible.put((RenderChunk)this.infoChunk.get(info), Boolean.TRUE);
            }

            for (Object info : visible) {
               if (this.infoChunk == null) {
                  this.infoChunk = ReflectionAccess.findField(info.getClass(), "renderChunk");
               }

               RenderChunk chunk = (RenderChunk)this.infoChunk.get(info);
               Integer index = this.indices.get(chunk);
               if (index != null && index < privateView.renderChunks.length) {
                  RenderChunk current = privateView.renderChunks[index];
                  CompiledChunk compiled = current.getCompiledChunk();
                  if (!chunk.getCompiledChunk().isEmpty() && !this.privateVisible.containsKey(current)) {
                     return true;
                  }

                  boolean unloadedEmpty = chunk.getCompiledChunk().isEmpty() && !this.world.isBlockLoaded(chunk.getPosition(), false);
                  if (current.getPosition().equals(chunk.getPosition())
                     && !current.isNeedsUpdate()
                     && (compiled != CompiledChunk.DUMMY || unloadedEmpty)
                     && (chunk.getCompiledChunk().isEmpty() || !compiled.isEmpty())) {
                     continue;
                  }

                  return true;
               }

               return true;
            }

            return false;
         } else {
            return true;
         }
      } else {
         return false;
      }
   }

   void observeProjection(float partial) throws Exception {
      if (this.scoped && this.own != null) {
         float before = this.previousFov.getFloat(this.mc.entityRenderer);
         float now = this.fov.getFloat(this.mc.entityRenderer);
         int value = Float.floatToIntBits(this.mc.gameSettings.fovSetting * (before + (now - before) * partial));
         long scale = Double.doubleToLongBits(this.zoom.getDouble(this.mc.entityRenderer));
         float oldDistance = this.previousDistance.getFloat(this.mc.entityRenderer);
         float nowDistance = this.cameraDistance.getFloat(this.mc.entityRenderer);
         int distance = Float.floatToIntBits(oldDistance + (nowDistance - oldDistance) * partial);
         if (!this.projectionKnown
            || value != this.projectionFov
            || scale != this.projectionZoom
            || this.projectionPerspective != this.mc.gameSettings.thirdPersonView
            || distance != this.projectionDistance
            || this.projectionWidth != this.mc.displayWidth
            || this.projectionHeight != this.mc.displayHeight) {
            this.dirty.setBoolean(this.own, true);
            if (this.argentum != null) {
               this.argentum.projectionChanged();
            }

            this.cold = true;
         }

         this.projectionKnown = true;
         this.projectionFov = value;
         this.projectionZoom = scale;
         this.projectionPerspective = this.mc.gameSettings.thirdPersonView;
         this.projectionDistance = distance;
         this.projectionWidth = this.mc.displayWidth;
         this.projectionHeight = this.mc.displayHeight;
      }
   }

   void prepareCold(float partial) throws Exception {
      if (this.scoped && this.cold && this.own != null) {
         if (!this.fresh && this.builder != null) {
            this.cold = false;
         } else {
            long start = System.nanoTime();
            ((IAccessorEntityRenderer)this.mc.entityRenderer).callSetupCameraTransform(partial, 0);
            Frustum camera = new Frustum();
            Entity entity = this.mc.getRenderViewEntity();
            camera.setPosition(
               entity.lastTickPosX + (entity.posX - entity.lastTickPosX) * partial,
               entity.lastTickPosY + (entity.posY - entity.lastTickPosY) * partial,
               entity.lastTickPosZ + (entity.posZ - entity.lastTickPosZ) * partial
            );
            int frame = ((StreamRendererAccess)this.mc.entityRenderer).ravenstream$getFrameCount();
            this.own.setupTerrain(entity, partial, camera, frame ^ 268435456, this.mc.thePlayer.isSpectator());
            Set<RenderChunk> work = (Set<RenderChunk>)this.pending.get(this.own);

            for (Iterator<RenderChunk> iterator = work.iterator(); iterator.hasNext(); this.initialCompiled++) {
               RenderChunk chunk = iterator.next();
               this.dispatcher.updateChunkNow(chunk);
               chunk.setNeedsUpdate(false);
               iterator.remove();
            }

            this.own.setupTerrain(entity, partial, camera, frame ^ 536870912, this.mc.thePlayer.isSpectator());
            this.initialRemaining = ((Set)this.pending.get(this.own)).size();
            this.initialBuildNs = System.nanoTime() - start;
            this.cold = this.fresh = false;
         }
      }
   }

   void restore() {
      if (this.scoped) {
         this.mc.renderGlobal = this.saved;
         this.saved = null;
         this.scoped = false;
      }
   }

   void blockChanged(RenderGlobal caller, int x, int y, int z, int endX, int endY, int endZ) {
      if (this.own != null && caller == this.source && this.world == this.mc.theWorld) {
         try {
            if (this.argentum != null) {
               this.own.markBlockRangeForRenderUpdate(x, y, z, endX, endY, endZ);
               return;
            }

            ViewFrustum chunks = (ViewFrustum)this.frustum.get(this.own);
            if (chunks != null) {
               chunks.markBlocksForUpdate(x, y, z, endX, endY, endZ);
            }
         } catch (IllegalAccessException failure) {
            throw new IllegalStateException("Cannot update clean chunk state", failure);
         }
      }
   }

   void reloaded(RenderGlobal caller) {
      if (caller == this.source) {
         this.invalid = true;
      }
   }

   public static boolean process(ChunkRenderDispatcher owner, BlockingQueue<ChunkCompileTaskGenerator> queue, ChunkCompileTaskGenerator task) {
      CleanWorldView view = OWNED.get(owner);
      if (view == null) {
         return queue.offer(task);
      }

      if (view.builder != null) {
         if (view.allowance != 0 && queue.size() < 4) {
            view.allowance--;
            return queue.offer(task);
         } else {
            return false;
         }
      } else {
         if (view.deadline == 0L) {
            view.deadline = System.nanoTime() + 2000000L;
         }

         if (view.allowance != 0 && System.nanoTime() < view.deadline) {
            view.allowance--;

            try {
               ((StreamChunkWorkerAccess)((StreamChunkDispatcherAccess)owner).ravenstream$getWorker()).ravenstream$process(task);
               return true;
            } catch (InterruptedException failure) {
               Thread.currentThread().interrupt();
               task.finish();
               throw new IllegalStateException("Clean chunk compilation interrupted", failure);
            }
         } else {
            return false;
         }
      }
   }

   private static CleanChunkBuilder<ChunkCompileTaskGenerator> startBuilder(final ChunkRenderDispatcher owner) {
      CleanChunkBuilder.reserve(((StreamChunkDispatcherAccess)owner).ravenstream$getFreeBuilders(), RegionRenderCacheBuilder::new);
      final StreamChunkWorkerAccess worker = (StreamChunkWorkerAccess)(new ChunkRenderWorker(owner));
      return new CleanChunkBuilder<>("Raven Stream chunk builder", new CleanChunkBuilder.Source<ChunkCompileTaskGenerator>() {
         public ChunkCompileTaskGenerator next() throws InterruptedException {
            return owner.getNextChunkUpdate();
         }

         public void process(ChunkCompileTaskGenerator task) throws InterruptedException {
            worker.ravenstream$process(task);
         }

         public void abandon(ChunkCompileTaskGenerator task) {
            task.finish();
         }
      });
   }

   public static boolean stopIfOwned(ChunkRenderDispatcher owner) {
      return OWNED.containsKey(owner);
   }

   public static boolean skipSky(RenderGlobal renderer) {
      if (!StreamBridge.clean()) {
         return false;
      }

      CleanWorldView view = constructingThread == Thread.currentThread() ? constructing : null;
      if (view == null) {
         for (CleanWorldView candidate : OWNED.values()) {
            if (candidate.own == renderer) {
               view = candidate;
               break;
            }
         }
      }

      if (view == null) {
         return false;
      }

      view.skippedSkyBuilds++;
      return true;
   }

   @Override
   public void close() {
      this.restore();
      CleanChunkBuilder<ChunkCompileTaskGenerator> running = this.builder;
      this.builder = null;
      if (running != null) {
         running.close();
      }

      RenderGlobal value = this.own;
      if (value != null) {
         try {
            if (this.world != null) {
               this.world.removeWorldAccess(value);
            }

            if (this.context.current()) {
               this.releaseGraphics.save();
               this.releaseGl.save(RenderBackend.usesCompatibilityRenderer());

               try {
                  try {
                     if (this.argentum != null) {
                        this.argentum.close();
                     } else {
                        ArgentumWorldView.dispose(value, true);
                     }
                  } finally {
                     ViewFrustum chunks = (ViewFrustum)this.frustum.get(value);
                     if (chunks != null) {
                        chunks.deleteGlResources();
                     }

                     if (!this.borrowedSky) {
                        for (Field field : this.skies) {
                           VertexBuffer buffer = (VertexBuffer)field.get(value);
                           if (buffer != null) {
                              buffer.deleteGlBuffers();
                           }
                        }

                        for (Field field : this.lists) {
                           int list = field.getInt(value);
                           if (list >= 0) {
                              GLAllocation.deleteDisplayLists(list);
                           }
                        }
                     }

                     ShaderGroup shader = (ShaderGroup)this.outline.get(value);
                     if (shader != null) {
                        shader.deleteShaderGroup();
                     }
                  }
               } finally {
                  try {
                     this.releaseGraphics.restore();
                  } finally {
                     this.releaseGl.restore();
                  }
               }
            } else if (this.argentum != null) {
               this.argentum.close(false);
            } else {
               ArgentumWorldView.dispose(value, false);
            }
         } catch (Exception failure) {
            throw new IllegalStateException("Cannot release the clean world renderer", failure);
         } finally {
            OWNED.remove(this.dispatcher);
            this.own = this.source = null;
            this.world = null;
            this.dispatcher = null;
            this.argentum = null;
            this.invalid = this.cold = this.fresh = this.projectionKnown = this.borrowedSky = this.outlineAttempted = false;
            this.indices.clear();
            this.privateVisible.clear();
            this.infoChunk = null;
         }
      }
   }
}
