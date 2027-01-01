package io.github.raveninjection.forge;

import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLLoadCompleteEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/** Forge version of the client: drop the jar in mods/ and Raven loads by itself once the game is up. */
@Mod(modid = "raveninjection", name = "RavenInjection", version = "${version}", clientSideOnly = true, acceptedMinecraftVersions = "[1.8.9]")
public final class RavenForgeMod {
    @Mod.EventHandler
    public void onLoadComplete(FMLLoadCompleteEvent event) {
        FMLCommonHandler.instance().bus().register(this);
    }

    /** The first tick means every mod is initialised and the render loop is running, as when injecting. */
    @SubscribeEvent
    public void onFirstTick(TickEvent.ClientTickEvent event) {
        FMLCommonHandler.instance().bus().unregister(this);
        RavenLauncher.start();
    }
}
