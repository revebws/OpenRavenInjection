package io.github.raveninjection.client.protocol;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.github.raveninjection.client.mixin.GuiConnectingAccess;
import java.util.Hashtable;
import java.util.Locale;
import javax.naming.directory.Attribute;
import javax.naming.directory.Attributes;
import javax.naming.directory.InitialDirContext;
import keystrokesmod.module.impl.network.ProtocolChanger;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiDisconnected;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.multiplayer.GuiConnecting;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.util.ChatComponentText;

public final class ViaProxyConnect {
   private static final long PENDING_MILLIS = 30000L;
   private static volatile String pendingHost;
   private static volatile int pendingPort;
   private static volatile long pendingAt;

   private ViaProxyConnect() {
   }

   public static String disguise(ServerData server) {
      ProtocolChanger changer = ProtocolChanger.instance;
      if (server != null && server.serverIP != null && changer != null && changer.isEnabled()) {
         String original = server.serverIP;
         String address = original.trim();
         String host = address;
         int port = -1;
         int colon = address.lastIndexOf(58);
         if (colon > 0 && address.indexOf(58) == colon) {
            host = address.substring(0, colon);

            try {
               port = Integer.parseInt(address.substring(colon + 1).trim());
            } catch (NumberFormatException invalid) {
               return null;
            }
         }

         if (!bypassed(host, changer.unblockDomains())) {
            return null;
         }

         pendingHost = host;
         pendingPort = port;
         pendingAt = System.currentTimeMillis();
         server.serverIP = "127.0.0.1:" + changer.localPort();
         return original;
      } else {
         return null;
      }
   }

   public static void restore(ServerData server, String original) {
      if (server != null && original != null) {
         server.serverIP = original;
      }
   }

   public static boolean routes(String ip, int port) {
      ProtocolChanger changer = ProtocolChanger.instance;
      if (changer == null || !changer.isEnabled()) {
         return false;
      } else {
         return !loopback(ip) ? true : pending(port, changer) != null;
      }
   }

   public static void connect(GuiConnecting screen, String ip, int port, Operation<Void> original) {
      ProtocolChanger changer = ProtocolChanger.instance;
      GuiScreen previous = ((GuiConnectingAccess)screen).raveninjection$previous();
      int local = changer.localPort();
      String version = changer.versionToken();
      boolean autoStart = changer.autoStart();
      String java = changer.javaPath();
      String jar = changer.jarPath();
      String flags = changer.flags();
      String proxy = changer.proxyUrl();
      String disguised = loopback(ip) ? pending(port, changer) : null;
      int disguisedPort = pendingPort;
      if (disguised != null) {
         pendingHost = null;
      }

      boolean inClient = disguised == null && changer.inClient() && proxy.isEmpty() && InClientVia.supported();
      Thread worker = new Thread(() -> {
         if (inClient) {
            try {
               InClientVia.ensure();
               if (!cancelled(screen)) {
                  original.call(new Object[]{ip, port});
               }

               return;
            } catch (Throwable fallback) {
               fallback.printStackTrace();
            }
         }

         try {
            String targetHost = ip;
            int targetPort = port;
            if (disguised != null) {
               String[] resolved = resolve(disguised, disguisedPort);
               targetHost = resolved[0];
               targetPort = Integer.parseInt(resolved[1]);
            }

            ViaProxyLauncher.get().ensure(targetHost, targetPort, version, autoStart, java, jar, flags, proxy, local);
         } catch (Throwable failure) {
            if (!cancelled(screen)) {
               fail(previous, failure);
            }

            return;
         }

         if (!cancelled(screen)) {
            original.call(new Object[]{"127.0.0.1", local});
         }
      }, "ViaProxy-Connect");
      worker.setDaemon(true);
      worker.start();
   }

   private static String pending(int port, ProtocolChanger changer) {
      String host = pendingHost;
      if (host != null && port == changer.localPort()) {
         if (System.currentTimeMillis() - pendingAt > 30000L) {
            pendingHost = null;
            return null;
         } else {
            return host;
         }
      } else {
         return null;
      }
   }

   private static boolean bypassed(String host, String domains) {
      String name = trimDots(host.toLowerCase(Locale.ROOT));
      if (name.isEmpty()) {
         return false;
      }

      for (String entry : domains.split("[,\\s]+")) {
         String domain = trimDots(entry.trim().toLowerCase(Locale.ROOT));
         if (domain.startsWith("*.")) {
            domain = domain.substring(2);
         }

         if (!domain.isEmpty() && (name.equals(domain) || name.endsWith("." + domain))) {
            return true;
         }
      }

      return false;
   }

   private static String trimDots(String text) {
      String value = text;

      while (value.startsWith(".")) {
         value = value.substring(1);
      }

      while (value.endsWith(".")) {
         value = value.substring(0, value.length() - 1);
      }

      return value;
   }

   private static String[] resolve(String host, int port) {
      if (port > 0) {
         return new String[]{host, Integer.toString(port)};
      }

      try {
         Hashtable<String, String> environment = new Hashtable<>();
         environment.put("java.naming.factory.initial", "com.sun.jndi.dns.DnsContextFactory");
         environment.put("java.naming.provider.url", "dns:");
         environment.put("com.sun.jndi.dns.timeout.retries", "1");
         Attributes attributes = new InitialDirContext(environment).getAttributes("_minecraft._tcp." + host, new String[]{"SRV"});
         Attribute srv = attributes.get("srv");
         if (srv != null && srv.size() > 0) {
            String[] parts = srv.get(0).toString().split(" ", 4);
            String target = parts[3];
            if (target.endsWith(".")) {
               target = target.substring(0, target.length() - 1);
            }

            return new String[]{target, parts[2]};
         }
      } catch (Throwable exception) {
      }

      return new String[]{host, "25565"};
   }

   private static boolean cancelled(GuiConnecting screen) {
      return ((GuiConnectingAccess)screen).raveninjection$cancelled();
   }

   private static void fail(GuiScreen previous, Throwable failure) {
      String message = failure.getMessage() == null ? failure.toString() : failure.getMessage();
      Minecraft mc = Minecraft.getMinecraft();
      mc.addScheduledTask(() -> mc.displayGuiScreen(new GuiDisconnected(previous, "connect.failed", new ChatComponentText("ProtocolChanger: " + message))));
   }

   private static boolean loopback(String ip) {
      if (ip == null) {
         return false;
      }

      String host = ip.toLowerCase(Locale.ROOT);
      return host.equals("127.0.0.1") || host.equals("localhost") || host.equals("::1");
   }
}
