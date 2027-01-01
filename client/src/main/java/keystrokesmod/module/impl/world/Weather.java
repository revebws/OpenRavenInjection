package keystrokesmod.module.impl.world;

import io.github.raveninjection.client.event.SubscribeEvent;
import io.github.raveninjection.client.event.game.WorldEvent.Unload;
import io.github.raveninjection.client.platform.ReflectionAccess;
import io.github.raveninjection.client.runtime.WeatherRuntime;
import java.lang.reflect.Field;
import java.util.List;
import java.util.Random;
import java.util.Set;
import keystrokesmod.event.ReceivePacketEvent;
import keystrokesmod.module.Module;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.effect.EntityLightningBolt;
import net.minecraft.network.play.server.S03PacketTimeUpdate;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.BlockPos;
import net.minecraft.util.MathHelper;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.storage.WorldInfo;

public class Weather extends Module {
   public final SliderSetting time;
   public final SliderSetting lightning;
   public final ButtonSetting rain;
   private static final Weather.Lightning[] LIGHTNING_MODES = Weather.Lightning.values();
   public Weather.Lightning mode = Weather.Lightning.Disabled;
   private static final Random RANDOM = new Random();
   private static Field activeChunkSet;
   private static Field updateLCG;
   private WorldClient weatherWorld;
   private WorldInfo rainInfo;
   private long savedTime = -9L;
   private long savedRain = -1L;
   private boolean savedDaylightCycle;
   private boolean savedServerRain;
   private float savedRainStrength;
   private long lastThunder;

   public Weather() {
      super("Weather", category.world);
      this.registerSetting(this.time = new SliderSetting("Time", "", "§eVanilla", 0.0, 0.0, 24.0, 0.3));
      this.registerSetting(
         this.lightning = new SliderSetting("Lightning", 0, new String[]{"Disabled", "Vanilla", "Uncommon", "Common", "Frequent", "Intense", "Chaotic"})
      );
      this.lightning.setMinString("§cDisabled");
      this.registerSetting(this.rain = new ButtonSetting("Rain", false));
      this.liteModule = true;
      this.closetModule = true;
   }

   @Override
   public void onEnable() {
      this.synchronizeWorld();
      this.guiUpdate();
   }

   @Override
   public void guiUpdate() {
      this.mode = LIGHTNING_MODES[MathHelper.clamp_int((int)this.lightning.getInput(), 0, LIGHTNING_MODES.length - 1)];
   }

   @Override
   public void onUpdate() {
      this.synchronizeWorld();
      if (this.weatherWorld != null) {
         this.guiUpdate();
         this.updateTime();
         this.updateRain();
         this.strike();
      }
   }

   @Override
   public void onDisable() {
      this.restoreTime();
      this.restoreRain();
      this.weatherWorld = null;
      this.lastThunder = 0L;
   }

   @SubscribeEvent
   public void onWorldUnload(Unload event) {
      if (event.world == this.weatherWorld) {
         this.onDisable();
      }
   }

   private void synchronizeWorld() {
      if (this.weatherWorld != mc.theWorld) {
         this.restoreTime();
         this.restoreRain();
         this.weatherWorld = mc.theWorld;
         this.lastThunder = 0L;
      }
   }

   private void updateTime() {
      if (this.time.getInput() != 0.0) {
         if (this.savedTime == -9L) {
            this.savedTime = this.weatherWorld.getWorldTime();
            this.savedDaylightCycle = this.weatherWorld.getGameRules().getBoolean("doDaylightCycle");
         }

         this.weatherWorld.setWorldTime((long)(-1000.0 * (16.0 + this.time.getInput())));
      } else {
         this.restoreTime();
      }
   }

   private void restoreTime() {
      if (this.savedTime != -9L && this.weatherWorld != null) {
         this.weatherWorld.setWorldTime(this.savedTime);
         this.weatherWorld.getGameRules().setOrCreateGameRule("doDaylightCycle", Boolean.toString(this.savedDaylightCycle));
      }

      this.savedTime = -9L;
   }

   private void updateRain() {
      if (this.rain.isToggled()) {
         if (this.savedRain == -1L) {
            this.savedRain = this.weatherWorld.getWorldInfo().isRaining() ? 1L : 0L;
            this.savedRainStrength = this.weatherWorld.getRainStrength(1.0F);
            this.rainInfo = this.worldInfo();
            this.savedServerRain = this.rainInfo.isRaining();
         }

         this.rainInfo.setRaining(true);
         this.weatherWorld.getWorldInfo().setRaining(true);
         this.weatherWorld.setRainStrength(1.0F);
      } else {
         this.restoreRain();
      }
   }

   private void restoreRain() {
      if (this.savedRain != -1L) {
         if (this.rainInfo != null) {
            this.rainInfo.setRaining(this.savedServerRain);
         }

         if (this.weatherWorld != null) {
            this.weatherWorld.getWorldInfo().setRaining(this.savedRain == 1L);
            this.weatherWorld.setRainStrength(this.savedRainStrength);
         }
      }

      this.savedRain = -1L;
      this.rainInfo = null;
   }

   private WorldInfo worldInfo() {
      MinecraftServer server = mc.getIntegratedServer();
      if (server != null && server.worldServers != null && server.worldServers.length > 0) {
         WorldServer world = server.worldServerForDimension(this.weatherWorld.provider.getDimensionId());
         if (world != null) {
            WeatherRuntime.beforeServerRain(world);
            return world.getWorldInfo();
         }
      }

      return this.weatherWorld.getWorldInfo();
   }

   private void strike() {
      Minecraft mc = Minecraft.getMinecraft();
      if (this.lightning.getInput() != 0.0 && !mc.isGamePaused()) {
         try {
            if (activeChunkSet == null) {
               activeChunkSet = ReflectionAccess.findField(World.class, "activeChunkSet", "field_72993_I");
               updateLCG = ReflectionAccess.findField(World.class, "updateLCG", "field_73005_l");
            }

            long l = System.currentTimeMillis();

            for (ChunkCoordIntPair c : (Iterable<ChunkCoordIntPair>) (Set)activeChunkSet.get(mc.theWorld)) {
               if (this.mode.shouldStrike()) {
                  int x = c.chunkXPos * 16;
                  int z = c.chunkZPos * 16;
                  int n3 = (Integer)updateLCG.get(mc.theWorld);
                  n3 = n3 * 3 + 1013904223;
                  updateLCG.set(mc.theWorld, n3);
                  int n4 = n3 >> 2;
                  BlockPos pos = this.target(new BlockPos(x + (n4 & 15), 0, z + (n4 >> 8 & 15)));
                  if (mc.theWorld.canSeeSky(pos)) {
                     mc.theWorld.addWeatherEffect(new EntityLightningBolt(mc.theWorld, pos.getX(), pos.getY(), pos.getZ()));
                     if (Math.abs(l - this.lastThunder) > 250L) {
                        mc.theWorld.playSound(pos.getX(), pos.getY(), pos.getZ(), "ambient.weather.thunder", 10.0F, 0.8F + RANDOM.nextFloat() * 0.2F, false);
                        this.lastThunder = l;
                     }
                  }
               }
            }
         } catch (Exception exception) {
         }
      }
   }

   private BlockPos target(BlockPos blockPos) {
      Minecraft mc = Minecraft.getMinecraft();
      BlockPos top = mc.theWorld.getPrecipitationHeight(blockPos);
      BlockPos sky = new BlockPos(top.getX(), mc.theWorld.getHeight(), top.getZ());
      AxisAlignedBB box = new AxisAlignedBB(top, sky).expand(3.0, 3.0, 3.0);
      List<EntityLivingBase> list = mc.theWorld.getEntitiesWithinAABB(EntityLivingBase.class, box, Weather::canStrike);
      return !list.isEmpty() ? list.get(RANDOM.nextInt(list.size())).getPosition() : top;
   }

   private static boolean canStrike(EntityLivingBase e) {
      return e != null && e.isEntityAlive() && Minecraft.getMinecraft().theWorld.canSeeSky(e.getPosition());
   }

   @SubscribeEvent
   public void onReceivePacket(ReceivePacketEvent event) {
      if (this.time.getInput() != 0.0 && event.getPacket() instanceof S03PacketTimeUpdate && mc.theWorld != null) {
         S03PacketTimeUpdate packet = (S03PacketTimeUpdate)event.getPacket();
         WorldClient world = mc.theWorld;
         event.setCanceled(true);
         Runnable update = () -> {
            if (mc.theWorld == world) {
               world.setTotalWorldTime(packet.getTotalWorldTime());
               if (this.isEnabled() && this.time.getInput() != 0.0) {
                  this.synchronizeWorld();
                  this.savedTime = packet.getWorldTime();
                  this.savedDaylightCycle = this.savedTime >= 0L;
               } else {
                  world.setWorldTime(packet.getWorldTime());
                  this.savedTime = -9L;
               }
            }
         };
         if (mc.isCallingFromMinecraftThread()) {
            update.run();
         } else {
            mc.addScheduledTask(update);
         }
      }
   }

   public enum Lightning {
      Disabled,
      Vanilla,
      Uncommon,
      Common,
      Frequent,
      Intense,
      Chaotic;

      public boolean shouldStrike() {
         if (this == Vanilla) {
            return Weather.RANDOM.nextInt(100000) == 0;
         }

         double d = Math.random();
         switch (this) {
            case Uncommon:
               return d > 0.9999;
            case Common:
               return d > 0.999;
            case Frequent:
               return d > 0.99;
            case Intense:
               return d > 0.9;
            case Chaotic:
               return d > 0.3;
            default:
               return false;
         }
      }
   }
}
