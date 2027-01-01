package keystrokesmod.script;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.crypto.Cipher;
import javax.crypto.spec.SecretKeySpec;

final class EncryptedScripts {
   private static final String PREFIX = "decrypt - \"";
   private static final byte[] AES_KEY = "K8ai@rUb^mj7X91P".getBytes(StandardCharsets.UTF_8);
   private static final byte[] HEX_KEY = new byte[]{-36, -73, 44, -25, -37, -37, -28, 35, -44, -11, -122, -9, -50, 16, 11, 19};
   private static final int SHIFT = 73;
   private static final Pattern MANGLED = Pattern.compile("\\bm[0-9a-f]{14}\\b");
   private static final String[] EVENTS = new String[]{
      "onPreUpdate",
      "onPreMotion",
      "onPostMotion",
      "onPostPlayerInput",
      "onChat",
      "onMouse",
      "onKey",
      "onWorldJoin",
      "onRenderTick",
      "onRenderWorld",
      "onGuiUpdate",
      "onPacketSent",
      "onPacketReceived",
      "getRotations",
      "getMovementYaw",
      "onAntiCheatFlag",
      "onBedWarsAlert",
      "onLocRaw",
      "onIRCMessage"
   };
   private static final int[] SALTS = new int[]{
      4827, 7314, 1958, 8642, 3271, 5906, 2483, 9175, 4068, 7539, 6812, 1397, 8246, 2754, 9681, 5143, 7925, 3469, 6284
   };
   private static final Map<String, String> ALIASES = new HashMap<>();

   private EncryptedScripts() {
   }

   static String decode(String text) {
      if (text != null && text.contains("decrypt - \"")) {
         for (String text2 : text.split("\n")) {
            String text3 = decryptLine(text2);
            if (text3 != null && text3.length() > 32) {
               return prepare(text3.substring(0, text3.length() - 32), text3.substring(text3.length() - 32));
            }
         }

         return null;
      } else {
         return null;
      }
   }

   static String prepare(String text, String text2) {
      HashMap hashMap = new HashMap();

      for (int i = 0; i < EVENTS.length; i++) {
         hashMap.put("m" + md5(text2 + SALTS[i]).substring(0, 14), EVENTS[i]);
      }

      LinkedHashSet<String> linkedHashSet = new LinkedHashSet<>();
      Matcher matcher2 = MANGLED.matcher(text);
      StringBuffer stringBuffer = new StringBuffer(text.length() + 256);

      while (matcher2.find()) {
         String text3 = matcher2.group();
         String text4 = (String)hashMap.get(text3);
         if (text4 == null && ALIASES.containsKey(text3)) {
            linkedHashSet.add(text3);
         }

         matcher2.appendReplacement(stringBuffer, text4 == null ? text3 : text4);
      }

      matcher2.appendTail(stringBuffer);

      for (String text5 : linkedHashSet) {
         stringBuffer.append('\n').append(ALIASES.get(text5));
      }

      return stringBuffer.toString();
   }

   private static String decryptLine(String text) {
      String text2 = text.trim();
      if (text2.startsWith("decrypt - \"") && text2.endsWith("\"") && text2.length() > "decrypt - \"".length() + 1) {
         try {
            Cipher cipher = Cipher.getInstance("AES");
            cipher.init(2, new SecretKeySpec(AES_KEY, "AES"));
            byte[] decoder = cipher.doFinal(Base64.getDecoder().decode(text2.substring("decrypt - \"".length(), text2.length() - 1)));
            String text3 = decodeHex(new String(decoder, StandardCharsets.UTF_8));
            return text3.isEmpty() ? null : text3;
         } catch (Exception | LinkageError exception) {
            return null;
         }
      } else {
         return null;
      }
   }

   private static String decodeHex(String text) {
      if (text != null && text.length() >= 2 && (text.length() - 2) % 2 == 0) {
         int index = (text.length() - 2) / 2;
         byte[] byteValues = new byte[HEX_KEY.length];

         for (int i = 0; i < byteValues.length; i++) {
            byteValues[i] = (byte)((HEX_KEY[i] & 255) - 29 & 0xFF ^ 109);
         }

         int index2 = (hex(text.charAt(0)) << 4 | hex(text.charAt(1))) & 0xFF;
         byte[] byteValues2 = new byte[index];

         for (int j = 0; j < index; j++) {
            int index3 = (hex(text.charAt(2 + j * 2)) << 4 | hex(text.charAt(3 + j * 2))) & 0xFF;
            int index4 = (index3 ^ byteValues[j % byteValues.length] & 255) - 73 & 0xFF ^ index2;
            byteValues2[j] = (byte)index4;
            index2 = index3;
         }

         return new String(byteValues2, StandardCharsets.UTF_8);
      } else {
         return "";
      }
   }

   private static int hex(char character) {
      if (character >= '0' && character <= '9') {
         return character - 48;
      } else if (character >= 'A' && character <= 'F') {
         return character - 65 + 10;
      } else {
         return character >= 97 && character <= 102 ? character - 97 + 10 : 0;
      }
   }

   private static String md5(String text) {
      try {
         MessageDigest messageDigest = MessageDigest.getInstance("MD5");
         return String.format("%032x", new BigInteger(1, messageDigest.digest(text.getBytes(StandardCharsets.UTF_8))));
      } catch (Exception exception) {
         return "";
      }
   }

   static {
      String[] texts = new String[]{
         "mdd3633583e7d33",
         "public static int mdd3633583e7d33() {\nreturn inventory.getSize();\n}",
         "m1af74fef8fc377",
         "public static boolean m1af74fef8fc377() {\nreturn client.allowEditing();\n}",
         "m546db8b3dc50f4",
         "public static void m546db8b3dc50f4(CPacket cPacket) {\nclient.sendPacket(cPacket);\n}",
         "mac039f9b7d3ae3",
         "public static void mac039f9b7d3ae3(String string, Object object) {\nbridge.add(string, object);\n}\npublic static void mac039f9b7d3ae3(String string) {\nbridge.add(string);\n}",
         "m3d0ce66b6ef37d",
         "public static void m3d0ce66b6ef37d() {\nbridge.clear();\n}",
         "mf33a824ef31eec",
         "public static void mf33a824ef31eec(float f, float f2, float f3) {\ngl.normal(f, f2, f3);\n}\npublic static void mf33a824ef31eec(double d, double d2, double d3) {\ngl.normal(d, d2, d3);\n}",
         "m185ad04565aad7",
         "public static void m185ad04565aad7(String string, float f, float f2, float f3, int n, boolean bl) {\nrender.text(string, f, f2, f3, n, bl);\n}",
         "m4f5cda78272a4d",
         "public static Object[] m4f5cda78272a4d(double d) {\nreturn client.raycastEntity(d);\n}\npublic static Object[] m4f5cda78272a4d(double d, float f, float f2) {\nreturn client.raycastEntity(d, f, f2);\n}",
         "me892fc59daeb87",
         "public static void me892fc59daeb87(int n, float f) {\nrender.bloom.apply(n, f);\n}",
         "mfa7a986f479fc5",
         "public static void mfa7a986f479fc5() {\nclient.swing();\n}",
         "mde7d7e4a3985e8",
         "public static void mde7d7e4a3985e8(boolean bl) {\ngl.enableItemLighting(bl);\n}",
         "m29132265b76392",
         "public static void m29132265b76392(double d, double d2) {\ngl.texCoord2(d, d2);\n}\npublic static void m29132265b76392(float f, float f2) {\ngl.texCoord2(f, f2);\n}",
         "m953a5f7ddfc415",
         "public static void m953a5f7ddfc415(boolean bl) {\ngl.scissor(bl);\n}\npublic static void m953a5f7ddfc415(int n, int n2, int n3, int n4) {\ngl.scissor(n, n2, n3, n4);\n}",
         "mdc3ab0a92aa4a4",
         "public static void mdc3ab0a92aa4a4(double d) {\ngl.lineWidth(d);\n}\npublic static void mdc3ab0a92aa4a4(float f) {\ngl.lineWidth(f);\n}",
         "m00ad2a4437038f",
         "public static Map<String, Object> m00ad2a4437038f(String string) {\nreturn modules.getSettings(string);\n}",
         "md5e586c80dd84c",
         "public static void md5e586c80dd84c(boolean bl, boolean bl2, boolean bl3, boolean bl4) {\ngl.colorMask(bl, bl2, bl3, bl4);\n}",
         "me3259e23ea00b4",
         "public static boolean me3259e23ea00b4() {\nreturn client.isFlying();\n}",
         "me800e361c6285e",
         "public static void me800e361c6285e(Vec3 vec3) {\nclient.setMotion(vec3.x, vec3.y, vec3.z);\n}\npublic static void me800e361c6285e(double d, double d2, double d3) {\nclient.setMotion(d, d2, d3);\n}",
         "mc1569e33fa2277",
         "public static double mc1569e33fa2277(double d) {\nreturn Math.sin(d);\n}",
         "meecca183577287",
         "public static void meecca183577287(int n) {\nclient.removePotionEffect(n);\n}",
         "mf8330127bfd6f8",
         "public static ItemStack mf8330127bfd6f8(int n) {\nreturn inventory.getStackInChestSlot(n);\n}",
         "mdfd946b5a90474",
         "public static String mdfd946b5a90474(String string, String string2) {\nreturn modules.getSliderString(string, string2);\n}",
         "m28a24107977ad8",
         "public static boolean m28a24107977ad8(String string) {\nreturn client.isFriend(string);\n}",
         "md7aaa2f08e71ca",
         "public static double md7aaa2f08e71ca(String string, String string2) {\nreturn modules.getSliderMax(string, string2);\n}",
         "m36e1e4a8abbf23",
         "public static int m36e1e4a8abbf23(int n, int n2) {\nreturn util.randomInt(n, n2);\n}",
         "m1c968ea86f53ba",
         "public static boolean m1c968ea86f53ba(String string) {\nreturn bridge.has(string);\n}",
         "me330f9aed55da9",
         "public static int me330f9aed55da9() {\nreturn gl.getBoundTexture();\n}",
         "m5eba1266aa2c40",
         "public static void m5eba1266aa2c40(double d, double d2, double d3, double d4) {\ngl.color(d, d2, d3, d4);\n}\npublic static void m5eba1266aa2c40(int n) {\ngl.color((n >> 16 & 255) / 255f, (n >> 8 & 255) / 255f, (n & 255) / 255f, (n >>> 24) / 255f);\n}\npublic static void m5eba1266aa2c40(float f, float f2, float f3, float f4) {\ngl.color(f, f2, f3, f4);\n}\npublic static void m5eba1266aa2c40(int n, int n2, int n3, int n4) {\ngl.color(n, n2, n3, n4);\n}",
         "m9b0e5e0b1bac1a",
         "public static void m9b0e5e0b1bac1a(Entity entity, int n, float f, boolean bl, boolean bl2) {\nrender.entity(entity, n, f, bl, bl2);\n}",
         "m8e2c353266dfc0",
         "public static void m8e2c353266dfc0(double d, double d2, double d3, double d4, float f, int n) {\nrender.line2D(d, d2, d3, d4, f, n);\n}",
         "m27f8906475f111",
         "public static boolean m27f8906475f111() {\nreturn client.isJump();\n}",
         "mc15bbb9c75c1ca",
         "public static float mc15bbb9c75c1ca() {\nreturn client.getForward();\n}",
         "m8605b32c6a144d",
         "public static void m8605b32c6a144d(String string, String string2) {\nclient.setTabName(string, string2);\n}",
         "maf259e9b5e39ec",
         "public static void maf259e9b5e39ec(CPacket cPacket) {\nclient.sendPacketNoEvent(cPacket);\n}",
         "ma07fe23195153e",
         "public static void ma07fe23195153e(String string) {\nclient.removeFriend(string);\n}",
         "me055b71d99fb47",
         "public static Block me055b71d99fb47(int n, int n2, int n3) {\nreturn world.getBlockAt(n, n2, n3);\n}\npublic static Block me055b71d99fb47(Vec3 vec3) {\nreturn world.getBlockAt(vec3);\n}",
         "ma6212788a85c03",
         "public static int ma6212788a85c03(String string) {\nreturn render.getThemeRGB(string);\n}",
         "mc6b713c110a518",
         "public static void mc6b713c110a518(Image image, float f, float f2, float f3, float f4) {\nrender.image(image, f, f2, f3, f4);\n}",
         "m855b15bb2ae8a8",
         "public static String m855b15bb2ae8a8() {\nreturn world.getTitleText();\n}",
         "me0a1c755ccff88",
         "public static void me0a1c755ccff88(float f, float f2, float f3) {\ngl.vertex3(f, f2, f3);\n}\npublic static void me0a1c755ccff88(double d, double d2, double d3) {\ngl.vertex3(d, d2, d3);\n}",
         "m6b1068853973b1",
         "public static String m6b1068853973b1() {\nreturn inventory.getChest();\n}",
         "med2be72c9bff0b",
         "public static Object med2be72c9bff0b(String string) {\nreturn bridge.get(string);\n}",
         "m7986035be6be7e",
         "public static int m7986035be6be7e(int n, int n2) {\nreturn Math.max(n, n2);\n}\npublic static double m7986035be6be7e(double d, double d2) {\nreturn Math.max(d, d2);\n}\npublic static float m7986035be6be7e(float f, float f2) {\nreturn Math.max(f, f2);\n}\npublic static long m7986035be6be7e(long l, long l2) {\nreturn Math.max(l, l2);\n}",
         "me09283c565c742",
         "public static void me09283c565c742(double d, double d2, double d3) {\ngl.scale((float) d, (float) d2, (float) d3);\n}\npublic static void me09283c565c742(float f, float f2, float f3) {\ngl.scale(f, f2, f3);\n}",
         "mec665253088a75",
         "public static void mec665253088a75(String string, boolean bl) {\nkeybinds.setPressed(string, bl);\n}",
         "m1ccc03bf1dcc02",
         "public static void m1ccc03bf1dcc02(float f) {\nclient.setRenderArmPitch(f);\n}",
         "m4b5e8525dbfdfc",
         "public static Entity m4b5e8525dbfdfc() {\nreturn modules.getAimAssistTarget();\n}",
         "m04799cddcc8a7b",
         "public static void m04799cddcc8a7b(double d, double d2, double d3, double d4) {\ngl.rotate(d, d2, d3, d4);\n}\npublic static void m04799cddcc8a7b(float f, float f2, float f3, float f4) {\ngl.rotate(f, f2, f3, f4);\n}",
         "m98c33d21a00129",
         "public static Entity m98c33d21a00129() {\nreturn modules.getKillAuraTarget();\n}",
         "m351d12ebfcdc1f",
         "public static double m351d12ebfcdc1f(String string, String string2) {\nreturn modules.getSlider(string, string2);\n}",
         "m0ecbf38f7d5747",
         "public static void m0ecbf38f7d5747(String string) {\nclient.chat(string);\n}",
         "mc586d0dc380c07",
         "public static boolean mc586d0dc380c07() {\nreturn client.allowFlying();\n}",
         "m8c29e8614a0ef2",
         "public static void m8c29e8614a0ef2(Vec3 vec3, int n, boolean bl, boolean bl2) {\nrender.block(vec3, n, bl, bl2);\n}\npublic static void m8c29e8614a0ef2(int n, int n2, int n3, int n4, boolean bl, boolean bl2) {\nrender.block(n, n2, n3, n4, bl, bl2);\n}",
         "ma8f1a79fb233d3",
         "public static void ma8f1a79fb233d3(Entity entity) {\nclient.attack(entity);\n}",
         "me395e4aff1afa9",
         "public static void me395e4aff1afa9(int n, float f) {\nrender.blur.apply(n, f);\n}",
         "m95afc2ac9f9f84",
         "public static boolean m95afc2ac9f9f84() {\nreturn modules.isScaffolding();\n}",
         "m6bab061890dc7c",
         "public static void m6bab061890dc7c() {\nkeybinds.leftClick();\n}",
         "m7d3d20b91b9cd4",
         "public static void m7d3d20b91b9cd4() {\nclient.jump();\n}",
         "m9d418a3b9fcbb6",
         "public static boolean m9d418a3b9fcbb6() {\nreturn client.isCreative();\n}",
         "mecc0542efd6108",
         "public static void mecc0542efd6108() {\ngl.disableItemLighting();\n}",
         "m42729bbc9cb0a5",
         "public static void m42729bbc9cb0a5() {\nrender.blur.prepare();\n}",
         "m854902085fd2c2",
         "public static double m854902085fd2c2(double d) {\nreturn Math.cos(d);\n}",
         "mc8e4bee14e04e0",
         "public static long mc8e4bee14e04e0() {\nreturn client.getTotalMemory();\n}",
         "mcc90058f464ac0",
         "public static long mcc90058f464ac0() {\nreturn client.getFreeMemory();\n}",
         "m6dbc5b6f65b465",
         "public static boolean m6dbc5b6f65b465(long l) {\nclient.sleep(l);\nreturn true;\n}",
         "m80838a7cde9cf3",
         "public static void m80838a7cde9cf3(boolean bl) {\nclient.setSneak(bl);\n}",
         "m68463e7ed61479",
         "public static void m68463e7ed61479(boolean bl) {\nclient.setJump(bl);\n}",
         "m561fb4b556a781",
         "public static Vec3 m561fb4b556a781() {\nreturn client.getMotion();\n}",
         "m453a86ec2d6a16",
         "public static int m453a86ec2d6a16(int n) {\nreturn Math.abs(n);\n}\npublic static double m453a86ec2d6a16(double d) {\nreturn Math.abs(d);\n}\npublic static float m453a86ec2d6a16(float f) {\nreturn Math.abs(f);\n}\npublic static long m453a86ec2d6a16(long l) {\nreturn Math.abs(l);\n}",
         "meb3ff1ee276835",
         "public static List<String> meb3ff1ee276835() {\nreturn world.getScoreboard();\n}",
         "medd3f4994c880b",
         "public static float medd3f4994c880b(float f, float f2) {\nreturn Math.min(f, f2);\n}\npublic static double medd3f4994c880b(double d, double d2) {\nreturn Math.min(d, d2);\n}\npublic static long medd3f4994c880b(long l, long l2) {\nreturn Math.min(l, l2);\n}\npublic static int medd3f4994c880b(int n, int n2) {\nreturn Math.min(n, n2);\n}",
         "m281863e2efcda6",
         "public static boolean m281863e2efcda6() {\nreturn world.exists();\n}",
         "md1b86243863a44",
         "public static String md1b86243863a44() {\nreturn client.getScreen();\n}",
         "m05e90ff16070da",
         "public static void m05e90ff16070da(Entity entity, float f, int n, float f2) {\nrender.tracer(entity, f, n, f2);\n}",
         "mebf2506b505f4b",
         "public static String mebf2506b505f4b() {\nreturn client.getServerIP();\n}",
         "ma9669d9f2a5ffe",
         "public static Object ma9669d9f2a5ffe(String string) {\nbridge.remove(string);\nreturn null;\n}",
         "m38bc00efa958fc",
         "public static void m38bc00efa958fc(ItemStack itemStack, float f, float f2, float f3) {\nrender.item(itemStack, f, f2, f3);\n}",
         "m67e7e838f620c3",
         "public static void m67e7e838f620c3(double d) {\nclient.setTimer(d);\n}",
         "m0268d71e7608c3",
         "public static void m0268d71e7608c3(float f) {\nclient.setStrafe(f);\n}",
         "mec23a44e078eb3",
         "public static void mec23a44e078eb3(double d) {\nclient.multiplyMotion(d);\n}",
         "m90948d6ff3e8fa",
         "public static List<NetworkPlayer> m90948d6ff3e8fa() {\nreturn world.getNetworkPlayers();\n}",
         "m8de38ef0beefb4",
         "public static void m8de38ef0beefb4(Entity entity, int n, int n2, float f, float f2, int n3) {\nrender.entityGui(entity, n, n2, f, f2, n3);\n}",
         "m0b6c53e6038cb3",
         "public static long m0b6c53e6038cb3() {\nreturn client.getMaxMemory();\n}",
         "m040a8eeaf7f24c",
         "public static double m040a8eeaf7f24c(double d, double d2) {\nreturn Math.atan2(d, d2);\n}",
         "m77f53666dde1e4",
         "public static int m77f53666dde1e4() {\nreturn client.getUID();\n}",
         "m9866379cacfb36",
         "public static void m9866379cacfb36(float f, float f2, float f3, float f4, float f5, int n) {\nrender.roundedRect(f, f2, f3, f4, f5, n);\n}",
         "mbaeb6f1b627814",
         "public static String mbaeb6f1b627814(String string) {\nreturn util.strip(string);\n}",
         "med53d00cb85603",
         "public static boolean med53d00cb85603(String string, String string2) {\nreturn modules.getButton(string, string2);\n}",
         "mb7aa1d5d8e0d32",
         "public static void mb7aa1d5d8e0d32(int n) {\ngl.begin(n);\n}",
         "m21eba45aea8060",
         "public static boolean m21eba45aea8060(String string) {\nreturn keybinds.isPressed(string);\n}",
         "mcddb23d9d93af2",
         "public static ItemStack mcddb23d9d93af2(int n) {\nreturn inventory.getStackInSlot(n);\n}",
         "m5f6dfdc85e1411",
         "public static boolean m5f6dfdc85e1411() {\nreturn client.isSneak();\n}",
         "m2db878eb3da599",
         "public static void m2db878eb3da599(String string, String string2, boolean bl) {\nmodules.setButton(string, string2, bl);\n}",
         "me1a1d4dcccfab5",
         "public static double me1a1d4dcccfab5(double d) {\nreturn Math.tan(d);\n}",
         "md954cf44f2f89b",
         "public static int md954cf44f2f89b() {\nreturn inventory.getSlot();\n}",
         "m50c4ded863baed",
         "public static String m50c4ded863baed(String string) {\nreturn config.get(string);\n}",
         "mf2079d4b61ac85",
         "public static void mf2079d4b61ac85() {\nworld.clearTitleText();\n}",
         "med58d44c6355fc",
         "public static boolean med58d44c6355fc() {\nreturn client.isDiagonal();\n}",
         "m871f660ab8aaa5",
         "public static long m871f660ab8aaa5(double d) {\nreturn Math.round(d);\n}\npublic static int m871f660ab8aaa5(float f) {\nreturn Math.round(f);\n}",
         "m8921a371a8fe22",
         "public static String m8921a371a8fe22(String string) {\nreturn util.color(string);\n}",
         "m2f24b888fe3f96",
         "public static double m2f24b888fe3f96(double d, int n) {\nreturn util.round(d, n);\n}",
         "m290e3ed6a26d96",
         "public static Entity m290e3ed6a26d96() {\nreturn modules.getBacktrackTarget();\n}",
         "mc1c335986adfd9",
         "public static int mc1c335986adfd9() {\nreturn render.getFontHeight();\n}",
         "mb6cb1cd3241227",
         "public static boolean mb6cb1cd3241227(int n) {\nreturn keybinds.isMouseDown(n);\n}",
         "m95650c6a61892e",
         "public static String m95650c6a61892e() {\nreturn world.getTabFooter();\n}",
         "m7b390610ce13f1",
         "public static void m7b390610ce13f1(Vec3 vec3, Vec3 vec32, float f, int n) {\nrender.line3D(vec3, vec32, f, n);\n}\npublic static void m7b390610ce13f1(double d, double d2, double d3, double d4, double d5, double d6, float f, int n) {\nrender.line3D(d, d2, d3, d4, d5, d6, f, n);\n}",
         "m2fbe45d8b38789",
         "public static void m2fbe45d8b38789(boolean bl) {\nclient.setFlying(bl);\n}",
         "mbaae2e9b6ce051",
         "public static Vec3 mbaae2e9b6ce051() {\nreturn modules.getBedAuraPosition();\n}",
         "m1bbc8a0ce32204",
         "public static void m1bbc8a0ce32204(boolean bl) {\ngl.alpha(bl);\n}",
         "m8246c06a696131",
         "public static void m8246c06a696131(String string) {\nmodules.enable(string);\n}",
         "me0952c6b0fb76a",
         "public static void me0952c6b0fb76a(float f, float f2) {\ngl.vertex2(f, f2);\n}\npublic static void me0952c6b0fb76a(double d, double d2) {\ngl.vertex2((float) d, (float) d2);\n}",
         "m16a99ae0de7452",
         "public static double m16a99ae0de7452(String string, String string2) {\nreturn modules.getSliderMin(string, string2);\n}",
         "m24be62d71cc84c",
         "public static boolean m24be62d71cc84c(String string) {\ngl.bindTexture(string);\nreturn true;\n}",
         "mf58ad24838894d",
         "public static void mf58ad24838894d(boolean bl) {\ngl.lighting(bl);\n}",
         "m2426d48c0afb22",
         "public static void m2426d48c0afb22(int n) {\ngl.disable(n);\n}",
         "mc954fdf467b8c9",
         "public static void mc954fdf467b8c9(boolean bl) {\nclient.dropItem(bl);\n}",
         "m2878149fb33f9c",
         "public static List<Entity> m2878149fb33f9c() {\nreturn world.getEntities();\n}",
         "m1faebc42cb44d0",
         "public static double m1faebc42cb44d0(double d, double d2) {\nreturn util.randomDouble(d, d2);\n}",
         "m7099690dcd081f",
         "public static void m7099690dcd081f(boolean bl) {\ngl.polygonOffset(bl);\n}\npublic static void m7099690dcd081f(float f, float f2) {\ngl.polygonOffset(f, f2);\n}",
         "m6eb36c7aa4e10c",
         "public static void m6eb36c7aa4e10c(boolean bl) {\ngl.cull(bl);\n}",
         "mbd17e59e39c093",
         "public static boolean mbd17e59e39c093(String string, String string2) {\nreturn config.set(string, string2);\n}",
         "m83af62475f6081",
         "public static Map<String, List<String>> m83af62475f6081() {\nreturn modules.getCategories();\n}",
         "mde70cdae6121c9",
         "public static String mde70cdae6121c9() {\nreturn world.getDimension();\n}",
         "m2185c0d24cd9b7",
         "public static Object[] m2185c0d24cd9b7(double d) {\nreturn client.raycastBlock(d);\n}\npublic static Object[] m2185c0d24cd9b7(double d, float f, float f2) {\nreturn client.raycastBlock(d, f, f2);\n}",
         "m1a50b61fe803b7",
         "public static void m1a50b61fe803b7(float f) {\nclient.setForward(f);\n}",
         "m0dee334df8cbf8",
         "public static void m0dee334df8cbf8(String string) {\nclient.removeEnemy(string);\n}",
         "mf5c3d5169e5fd4",
         "public static Entity mf5c3d5169e5fd4() {\nreturn modules.getLagRangeTarget();\n}",
         "me8fce7cd6becd0",
         "public static void me8fce7cd6becd0() {\ngl.resetColor();\n}",
         "m51699116dc0d32",
         "public static boolean m51699116dc0d32() {\nreturn client.isMoving();\n}",
         "ma340d7b22f2cbd",
         "public static boolean ma340d7b22f2cbd() {\nreturn modules.isTowering();\n}",
         "maa00019f32541b",
         "public static int maa00019f32541b(String string) {\nreturn keybinds.getKeycode(string);\n}",
         "m6de92a3398625f",
         "public static void m6de92a3398625f(boolean bl) {\ngl.blend(bl);\n}",
         "m8ed0a0604d0b3b",
         "public static void m8ed0a0604d0b3b(double d) {\nclient.setSpeed(d);\n}",
         "m8df4a6c012f52c",
         "public static void m8df4a6c012f52c() {\ngl.pop();\n}",
         "md4e19304382adf",
         "public static void md4e19304382adf() {\nclient.swingReset();\n}",
         "m4244608c71e6e5",
         "public static boolean m4244608c71e6e5(Vec3 vec3, String string, Vec3 vec32) {\nreturn client.placeBlock(vec3, string, vec32);\n}",
         "mef74bbf389a75c",
         "public static void mef74bbf389a75c(int n) {\ninventory.setSlot(n);\n}",
         "m0d3e2df49b5358",
         "public static int m0d3e2df49b5358(String string) {\nreturn render.getFontWidth(string);\n}",
         "me2100da9b36a7a",
         "public static void me2100da9b36a7a(boolean bl) {\nclient.setSprinting(bl);\n}",
         "m51e8a7d3c9bf42",
         "public static String m51e8a7d3c9bf42() {\nreturn scriptName;\n}",
         "ma6a5b35d1711dd",
         "public static float[] ma6a5b35d1711dd() {\nreturn modules.getBedAuraProgress();\n}",
         "mcfd033cca02a03",
         "public static void mcfd033cca02a03() {\nkeybinds.rightClick();\n}",
         "me0ef0d2d6d8947",
         "public static boolean me0ef0d2d6d8947(String string) {\nreturn modules.isEnabled(string);\n}",
         "md5f03fca9857d7",
         "public static void md5f03fca9857d7(Object object) {\nclient.log(object);\n}",
         "m282ffeba28dcb5",
         "public static Vec3 m282ffeba28dcb5(double d, double d2, double d3, int n, float f) {\nreturn render.worldToScreen(d, d2, d3, n, f);\n}\npublic static Vec3 m282ffeba28dcb5(Vec3 vec3, int n, float f) {\nreturn render.worldToScreen(vec3.x, vec3.y, vec3.z, n, f);\n}",
         "ma1da5bf03ec1d5",
         "public static Entity ma1da5bf03ec1d5() {\nreturn client.getPlayer();\n}",
         "m3fca3d49bc5c40",
         "public static void m3fca3d49bc5c40(String string, float f, float f2) {\nclient.playSound(string, f, f2);\n}",
         "m8d292598440528",
         "public static void m8d292598440528(int n) {\ngl.bindTextureId(n);\n}",
         "mf05c888f157741",
         "public static long mf05c888f157741() {\nreturn client.nanoTime();\n}",
         "m30fd0ef1340249",
         "public static List<Entity> m30fd0ef1340249() {\nreturn world.getPlayerEntities();\n}",
         "ma03258600c2d43",
         "public static void ma03258600c2d43() {\ngl.push();\n}",
         "m273b7e3f39ca1e",
         "public static void m273b7e3f39ca1e(String string) {\nmodules.disable(string);\n}",
         "m3864f8b6ab2ac5",
         "public static int m3864f8b6ab2ac5() {\nreturn inventory.getChestSize();\n}",
         "mb336c0d5a55ff1",
         "public static void mb336c0d5a55ff1(SPacket sPacket) {\nclient.processPacket(sPacket);\n}",
         "m65fddd71d64518",
         "public static String m65fddd71d64518() {\nreturn inventory.getContainer();\n}",
         "mc57265675f94e9",
         "public static void mc57265675f94e9(double d, double d2, double d3) {\ngl.translate(d, d2, d3);\n}\npublic static void mc57265675f94e9(float f, float f2, float f3) {\ngl.translate(f, f2, f3);\n}",
         "m512063da427e55",
         "public static String m512063da427e55() {\nreturn world.getTabHeader();\n}",
         "m7f9bd98a84114e",
         "public static boolean m7f9bd98a84114e(Entity entity) {\nreturn render.isInView(entity);\n}",
         "m70b304793c2be6",
         "public static boolean m70b304793c2be6(String string) {\nreturn client.isEnemy(string);\n}",
         "mc9cc9ee3c096ef",
         "public static double[] mc9cc9ee3c096ef() {\nreturn render.getRotations();\n}",
         "m5f938e6a2bf3dc",
         "public static void m5f938e6a2bf3dc() {\nrender.bloom.prepare();\n}",
         "m553f62a0e7c256",
         "public static float m553f62a0e7c256() {\nreturn client.getRenderArmPitch();\n}",
         "m3fd9a8cdd0b860",
         "public static double m3fd9a8cdd0b860(double d) {\nreturn Math.sqrt(d);\n}",
         "m59b52fda01d0c1",
         "public static void m59b52fda01d0c1(String string) {\nclient.addEnemy(string);\n}",
         "m7b6f4c4f4213df",
         "public static int m7b6f4c4f4213df() {\nreturn client.getFPS();\n}",
         "m7e79b326fc6e30",
         "public static float m7e79b326fc6e30() {\nreturn client.getStrafe();\n}",
         "m3820eb7af2f4de",
         "public static void m3820eb7af2f4de(Object object) {\nclient.print(object);\n}",
         "m847f3ea4155e20",
         "public static void m847f3ea4155e20(boolean bl) {\ngl.texture2d(bl);\n}",
         "ma79704fafafda0",
         "public static void ma79704fafafda0() {\ninventory.open();\n}",
         "m83eba01017358a",
         "public static String m83eba01017358a() {\nreturn client.getUser();\n}",
         "m3cb75614ee4976",
         "public static boolean m3cb75614ee4976(int n) {\nreturn keybinds.isKeyDown(n);\n}",
         "m6acae7cce7b395",
         "public static void m6acae7cce7b395(Runnable runnable) {\nclient.async(runnable);\n}",
         "mbc99457df9804f",
         "public static void mbc99457df9804f(boolean bl) {\ngl.lineSmooth(bl);\n}",
         "m667a512a1583a1",
         "public static void m667a512a1583a1(int n, int n2, int n3) {\ninventory.click(n, n2, n3);\n}",
         "mc9e9651588b2cd",
         "public static void mc9e9651588b2cd(boolean bl) {\ngl.depth(bl);\n}",
         "md76d1acc7d335e",
         "public static float[] md76d1acc7d335e(Entity entity) {\nreturn client.getRotationsToEntity(entity);\n}",
         "mf2e1f6b7d7175f",
         "public static long mf2e1f6b7d7175f() {\nreturn client.time();\n}",
         "m6dc53bb6d3e9a0",
         "public static void m6dc53bb6d3e9a0(int n) {\ngl.enable(n);\n}",
         "mfc369f2f7806b9",
         "public static void mfc369f2f7806b9(boolean bl) {\ngl.depthMask(bl);\n}",
         "mbc0ea1e8a151f8",
         "public static void mbc0ea1e8a151f8(String string, String string2, double d) {\nmodules.setSlider(string, string2, d);\n}",
         "mff16ce049ee001",
         "public static void mff16ce049ee001(float f, float f2, float f3, float f4, int n) {\nrender.rect(f, f2, f3, f4, n);\n}",
         "mdfecbab2d0614d",
         "public static List<String> mdfecbab2d0614d() {\nreturn inventory.getBookContents();\n}",
         "m08cc5285f9c491",
         "public static boolean m08cc5285f9c491(Entity entity) {\nreturn world.isValidEntity(entity);\n}",
         "m9d43496368ef56",
         "public static int[] m9d43496368ef56() {\nreturn keybinds.getMousePosition();\n}",
         "m18c1a7869e06b8",
         "public static int[] m18c1a7869e06b8() {\nreturn client.getDisplaySize();\n}",
         "m6819a202b32c17",
         "public static void m6819a202b32c17() {\nclient.closeScreen();\n}",
         "m1827f9253f9864",
         "public static float[] m1827f9253f9864(Vec3 vec3) {\nreturn client.getRotationsToBlock(vec3);\n}",
         "m184663ac3accc6",
         "public static Vec3 m184663ac3accc6() {\nreturn render.getPosition();\n}",
         "mcde6e3f1988429",
         "public static void mcde6e3f1988429(int n) {\ngl.depthFunc(n);\n}",
         "me383a8a14f149b",
         "public static void me383a8a14f149b() {\ngl.end();\n}",
         "mc42e80c3dcf47d",
         "public static Map<String, List<String>> mc42e80c3dcf47d() {\nreturn world.getTeams();\n}",
         "mbb65122787aa51",
         "public static Entity mbb65122787aa51(int n) {\nreturn world.getEntityById(n);\n}",
         "mca3366b26c7d6f",
         "public static List<TileEntity> mca3366b26c7d6f() {\nreturn world.getTileEntities();\n}",
         "mcc178139d03b37",
         "public static void mcc178139d03b37(String string) {\nclient.addFriend(string);\n}",
         "m9e30ee825cc7a8",
         "public static double m9e30ee825cc7a8(double d) {\nreturn Math.toRadians(d);\n}"
      };

      for (byte byteValue = 0; byteValue < texts.length; byteValue += 2) {
         ALIASES.put(texts[byteValue], texts[byteValue + 1]);
      }
   }
}
