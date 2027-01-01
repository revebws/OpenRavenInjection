package keystrokesmod.module.impl.network;

import io.github.raveninjection.client.protocol.InClientVia;
import io.github.raveninjection.client.protocol.ViaProxyLauncher;
import io.github.raveninjection.client.protocol.backend.viaversion.api.protocol.version.ProtocolVersion;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import keystrokesmod.module.Module;
import keystrokesmod.module.Module.category;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.DescriptionSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.module.setting.impl.TextSetting;
import keystrokesmod.utility.profile.GlobalModules;

public class ProtocolChanger extends Module {
   public static ProtocolChanger instance;
   private static final String[] FALLBACK_VERSIONS = new String[]{
      "26.4", "26.3", "26.2", "26.1", "1.21.11", "1.21.4", "1.20.6", "1.20.1", "1.19.4", "1.18.2", "1.17.1", "1.16.5", "1.12.2", "1.9.4", "1.9", "1.8"
   };
   private static final String[] VERSIONS = supportedVersions();
   private static final String[] ENGINES = new String[]{"In-client", "ViaProxy"};
   private static final String DEFAULT_UNBLOCK = "6b6t.org, 10b10t.org, 6b6t.cc, 6b6t.me, 7b7t.me, 8b8t.org, 8b8t.xyz, alacity.net, anarchypvp.pw, l2x9.org, simpleanarchy.org, arch.mc";
   private static final String DEFAULT_FLAGS = "cli --bind-address 127.0.0.1:{bind_port} --target-address {target_ip}:{target_port} --target-version {version} --fake-accept-resource-packs true";
   private static final List<String> LEGACY_FLAGS = Arrays.asList(
      "cli --bind_port {bind_port} --target_ip {target_ip} --target_port {target_port} --version {version}",
      "cli --bind-address 127.0.0.1:{bind_port} --target-address {target_ip}:{target_port} --target-version {version}"
   );
   private final SliderSetting version;
   private final SliderSetting engine;
   private final SliderSetting localPort;
   private final ButtonSetting autoStart;
   private final TextSetting jar;
   private final TextSetting java;
   private final TextSetting flags;
   private final TextSetting unblock;
   private final TextSetting proxy;

   private static String[] supportedVersions() {
      try {
         return ProtocolVersion.getProtocols()
            .stream()
            .filter(value -> value != ProtocolVersion.unknown)
            .sorted(Comparator.comparingInt(ProtocolVersion::getVersion).reversed())
            .map(ProtocolVersion::getName)
            .toArray(String[]::new);
      } catch (Throwable exception) {
         return FALLBACK_VERSIONS;
      }
   }

   public ProtocolChanger() {
      super("ProtocolChanger", category.network);
      instance = this;
      this.globalSettings = true;
      this.registerSetting(
         new DescriptionSetting(
            "Join newer servers. In-client translates inside the game like ViaFabricPlus; ViaProxy runs a local proxy. Unblock domains and the VPN proxy always use ViaProxy. The Via libraries are downloaded on first use."
         )
      );
      this.registerSetting(this.version = new SliderSetting("Version", Math.max(0, Arrays.asList(VERSIONS).indexOf("1.8")), VERSIONS));
      this.registerSetting(this.engine = new SliderSetting("Engine", 0, ENGINES));
      this.registerSetting(this.localPort = new SliderSetting("Local port", 25568.0, 1024.0, 65535.0, 1.0));
      this.registerSetting(this.autoStart = new ButtonSetting("Auto-start proxy", true));
      this.registerSetting(this.jar = new TextSetting("ViaProxy jar", "", "blank = newest jar in the viaproxy folder", 512));
      this.registerSetting(this.java = new TextSetting("Java path", "", "java 17+ (blank = game JVM)", 512));
      this.registerSetting(
         this.flags = new TextSetting(
            "CLI flags",
            "cli --bind-address 127.0.0.1:{bind_port} --target-address {target_ip}:{target_port} --target-version {version} --fake-accept-resource-packs true",
            "args after -jar <jar>",
            1024
         )
      );
      this.registerSetting(
         this.unblock = new TextSetting(
            "Unblock domains",
            "6b6t.org, 10b10t.org, 6b6t.cc, 6b6t.me, 7b7t.me, 8b8t.org, 8b8t.xyz, alacity.net, anarchypvp.pw, l2x9.org, simpleanarchy.org, arch.mc",
            "comma separated",
            2048
         )
      );
      this.registerSetting(this.proxy = new TextSetting("VPN proxy", "", "socks5://host:port or http://host:port (blank = direct)", 512));
      this.registerSetting(new ButtonSetting("Stop proxy", () -> ViaProxyLauncher.get().stop()));
   }

   public String versionToken() {
      return this.version.getSelectedOption();
   }

   public boolean inClient() {
      return this.engine.getInput() == 0.0;
   }

   public int localPort() {
      return (int)this.localPort.getInput();
   }

   public boolean autoStart() {
      return this.autoStart.isToggled();
   }

   public String jarPath() {
      return this.jar.getText();
   }

   public String javaPath() {
      return this.java.getText();
   }

   public String flags() {
      String text = this.flags.getText();
      if (text != null && !text.trim().isEmpty() && !LEGACY_FLAGS.contains(text.trim())) {
         return text;
      }

      this.flags
         .setText(
            "cli --bind-address 127.0.0.1:{bind_port} --target-address {target_ip}:{target_port} --target-version {version} --fake-accept-resource-packs true"
         );
      return "cli --bind-address 127.0.0.1:{bind_port} --target-address {target_ip}:{target_port} --target-version {version} --fake-accept-resource-packs true";
   }

   public String unblockDomains() {
      String text = this.unblock.getText();
      return text == null ? "" : text;
   }

   public String proxyUrl() {
      String text = this.proxy.getText();
      return text == null ? "" : text.trim();
   }

   public String buttonLabel() {
      return this.isEnabled() ? "Protocol: " + this.versionToken() : "Protocol: OFF";
   }

   public void cycle() {
      if (!this.isEnabled()) {
         this.version.setValue(0.0);
         this.toggle();
      } else {
         int next = (int)Math.round(this.version.getInput()) + 1;
         if (next >= VERSIONS.length) {
            this.toggle();
         } else {
            this.version.setValue(next);
         }
      }

      GlobalModules.save();
   }

   @Override
   public void onEnable() {
      if (this.inClient()) {
         InClientVia.preload();
      }
   }

   @Override
   public void onDisable() {
      ViaProxyLauncher.get().stop();
   }
}
