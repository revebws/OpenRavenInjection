package io.github.raveninjection.client.protocol;

import io.github.raveninjection.client.protocol.backend.viabackwards.protocol.v1_20_5to1_20_3.provider.TransferProvider;
import io.github.raveninjection.client.protocol.backend.vialoadingbase.ViaLoadingBase;
import io.github.raveninjection.client.protocol.backend.vialoadingbase.netty.VLBPipeline;
import io.github.raveninjection.client.protocol.backend.vialoadingbase.netty.event.CompressionReorderEvent;
import io.github.raveninjection.client.protocol.backend.viamcp.MCPVLBPipeline;
import io.github.raveninjection.client.protocol.backend.viamcp.ViaMCP;
import io.github.raveninjection.client.protocol.backend.viaversion.api.Via;
import io.github.raveninjection.client.protocol.backend.viaversion.api.connection.UserConnection;
import io.github.raveninjection.client.protocol.backend.viaversion.api.protocol.version.ProtocolVersion;
import io.github.raveninjection.client.protocol.backend.viaversion.connection.UserConnectionImpl;
import io.github.raveninjection.client.protocol.backend.viaversion.protocol.ProtocolPipelineImpl;
import io.github.raveninjection.slf4j.LoggerFactory;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandler;
import io.netty.channel.socket.SocketChannel;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.Comparator;
import java.util.logging.Level;
import keystrokesmod.module.impl.network.ProtocolChanger;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.GuiConnecting;

public final class InClientVia {
   private static final Object LOCK = new Object();
   private static volatile boolean ready;
   private static volatile String failure;
   private static volatile boolean loading;
   private static volatile boolean horizontalCollision;

   private InClientVia() {
   }

   public static boolean supported() {
      return true;
   }

   public static boolean ready() {
      return ready;
   }

   public static String failure() {
      return failure;
   }

   public static void setHorizontalCollision(boolean flag) {
      horizontalCollision = flag;
   }

   public static boolean horizontalCollision() {
      return horizontalCollision;
   }

   public static void preload() {
      if (!ready && !loading) {
         loading = true;
         Thread worker = new Thread(() -> {
            try {
               ensure();
            } catch (Throwable exception) {
            } finally {
               loading = false;
            }
         }, "RavenVia-Load");
         worker.setDaemon(true);
         worker.start();
      }
   }

   public static void ensure() throws IOException {
      if (!ready) {
         synchronized (LOCK) {
            if (!ready) {
               if (ViaLoadingBase.getInstance() != null) {
                  throw new IOException("ViaVersion failed to start: " + failure);
               }

               try {
                  ViaMCP.create();
                  Via.getManager().getProviders().register(TransferProvider.class, (value, value2, value3) -> reconnect(value2, value3));
                  ready = true;
                  failure = null;
               } catch (Throwable wrapped) {
                  failure = wrapped.toString();
                  wrapped.printStackTrace();
                  throw new IOException("ViaVersion failed to start: " + wrapped, wrapped);
               }
            }
         }
      }
   }

   private static ProtocolVersion resolveTarget(String text) {
      ProtocolVersion protocolVersion = text == null ? null : ProtocolVersion.getClosest(text);
      return protocolVersion != null && protocolVersion != ProtocolVersion.unknown
         ? protocolVersion
         : ProtocolVersion.getProtocols()
            .stream()
            .filter(value -> value != ProtocolVersion.unknown)
            .max(Comparator.comparingInt(ProtocolVersion::getVersion))
            .orElse(ProtocolVersion.v26_4);
   }

   public static void inject(Channel channel, boolean clientSide) {
      ProtocolChanger changer = ProtocolChanger.instance;
      LoggerFactory.getLogger("RavenInjection")
         .debug("InClientVia.inject ready={} clientSide={} enabled={}", ready, clientSide, changer != null && changer.isEnabled());
      if (ready && clientSide && changer != null && changer.isEnabled() && changer.inClient()) {
         if (channel instanceof SocketChannel && changer.proxyUrl().isEmpty()) {
            if (!(
               channel.remoteAddress() instanceof InetSocketAddress address
                  && address.getAddress() != null
                  && address.getAddress().isLoopbackAddress()
                  && address.getPort() == changer.localPort()
            )) {
               try {
                  ProtocolVersion target2 = resolveTarget(changer.versionToken());
                  if (target2.getVersion() == 47) {
                     return;
                  }

                  ViaLoadingBase.getInstance().reload(target2);
                  LoggerFactory.getLogger("RavenInjection").debug("InClientVia installing pipeline target={}", target2.getName());
                  UserConnectionImpl userConnectionImpl = new UserConnectionImpl(channel, true);
                  new ProtocolPipelineImpl(userConnectionImpl);
                  channel.pipeline().addLast(new ChannelHandler[]{new MCPVLBPipeline(userConnectionImpl)});
                  channel.eventLoop().execute(() -> ViaLoadingBase.LOGGER.info("Via pipeline " + target2.getName() + " " + channel.pipeline().names()));
               } catch (Throwable problem) {
                  failure = problem.toString();
                  problem.printStackTrace();
               }
            }
         }
      }
   }

   private static void reconnect(String text, int index) {
      Minecraft minecraft = Minecraft.getMinecraft();
      if (minecraft != null) {
         minecraft.addScheduledTask(() -> minecraft.displayGuiScreen(new GuiConnecting(minecraft.currentScreen, minecraft, text, index)));
      }
   }

   public static void closed(Channel channel, String text, Throwable throwable) {
      if (channel != null && channel.pipeline().get("via-decoder") != null) {
         UserConnection userConnection = channel.pipeline().get(MCPVLBPipeline.class) == null
            ? null
            : ((VLBPipeline)channel.pipeline().get(MCPVLBPipeline.class)).getUser();
         String text2 = userConnection == null ? "?" : userConnection.getProtocolInfo().getClientState() + "/" + userConnection.getProtocolInfo().getServerState();
         ViaLoadingBase.LOGGER.log(Level.WARNING, "Via connection closed state=" + text2 + " reason=" + text, throwable);
      }
   }

   public static void reorder(Channel channel) {
      if (ready && channel != null) {
         try {
            channel.pipeline().fireUserEventTriggered(new CompressionReorderEvent());
            if (channel.pipeline().get("via-decoder") != null) {
               ViaLoadingBase.LOGGER.info("Via compression " + channel.pipeline().names());
            }
         } catch (Throwable problem) {
            problem.printStackTrace();
         }
      }
   }
}
