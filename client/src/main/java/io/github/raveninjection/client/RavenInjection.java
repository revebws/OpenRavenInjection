package io.github.raveninjection.client;

import io.github.raveninjection.client.runtime.ClientBootstrap;
import net.fabricmc.api.ClientModInitializer;

public final class RavenInjection implements ClientModInitializer {
   public void onInitializeClient() {
      ClientBootstrap.request();
   }

   public static void initializeWhenReady() {
      ClientBootstrap.initializeWhenReady();
      System.out.println("Client Bootsrapped With No Problem.");
   }
}
