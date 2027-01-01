package io.github.raveninjection.client.gui;

public enum GuiTheme {
   EMBER("Ember", -15263717, -14868958, -14079440, -13092544, -659222, -5922400, -12658, -751771),
   JADE("Jade", -15721703, -15260383, -14666707, -13481663, -1378321, -6244691, -4527987, -11150416),
   GLACIER("Glacier", -15656414, -15194832, -14535868, -13350821, -1247490, -6114106, -6688531, -8934145),
   ROSEWOOD("Rosewood", -14870756, -14213852, -13096911, -11519934, -3853, -4611155, -16485, -687188),
   GRAPHITE("Graphite", -15197668, -14671065, -13815755, -12499380, -789001, -5393478, -920329, -5718833),
   ECLIPSE("Eclipse", -401271531, -14935012, -14408668, -13619152, -658187, -6909034, -10157876, -5242736),
   MIDNIGHT("Midnight", -12682246, -6467841),
   OCEAN("Ocean", -16736769, -16718373),
   LAGOON("Lagoon", -16724058, -16741121),
   SEAFOAM("Seafoam", -11731013, -13182465),
   MATCHA("Matcha", -8330950, -2623160),
   SAGE("Sage", -11413861, -4788893),
   CITRUS("Citrus", -1507527, -10096020),
   AMBER("Amber", -11977, -31442),
   PEACH("Peach", -17030, -34147),
   SUNSET("Sunset", -31166, -45674),
   BLUSH("Blush", -28231, -1025053),
   RUBY("Ruby", -49291, -34497),
   ORCHID("Orchid", -1878273, -7972353),
   IRIS("Iris", -10191361, -4957185),
   AMETHYST("Amethyst", -6923265, -1680411),
   LAVENDER("Lavender", -5006849, -24097),
   ICE("Ice", -5507073, -9847297),
   MOONSTONE("Moonstone", -1511169, -5652737),
   MOCHA("Mocha", -11872, -1073042),
   SAND("Sand", -8052, -21917),
   NEON("Neon", -12976248, -16725761),
   MINT("Mint", -6488112, -11546203),
   CORAL("Coral", -30086, -41374),
   PLUM("Plum", -5219370, -9818991),
   CRIMSON("Crimson", -2084546, -7467485),
   COBALT("Cobalt", -12751873, -14729281),
   TEAL("Teal", -13839164, -15496566),
   LIME("Lime", -3735747, -8660949),
   TANGERINE("Tangerine", -23491, -38400),
   BUBBLEGUM("Bubblegum", -22816, -41040),
   STORM("Storm", -7428926, -11772552),
   STEEL("Steel", -3550243, -8417632),
   COPPER("Copper", -1533349, -5220049),
   BRONZE("Bronze", -2710180, -7443917),
   PINE("Pine", -12603798, -14783675),
   MOSS("Moss", -6570150, -10584267),
   CYBER("Cyber", -53295, -13638145),
   VAPOR("Vapor", -34839, -8745729),
   DUSK("Dusk", -28816, -8758017),
   DAWN("Dawn", -7261, -24654),
   ARCTIC("Arctic", -2032641, -8397825),
   COCOA("Cocoa", -4158878, -8761805),
   WINE("Wine", -5096869, -9756870),
   ELECTRIC("Electric", -16715521, -9745153),
   TOXIC("Toxic", -4915456, -16711830),
   MAGMA("Magma", -38374, -3932129),
   NEBULA("Nebula", -7643905, -41816),
   GALAXY("Galaxy", -11846401, -3978241),
   HONEY("Honey", -14006, -1009126),
   SLATE("Slate", -6049338, -10786174),
   SAPPHIRE("Sapphire", -13060353, -13947943),
   EMERALD("Emerald", -13700454, -16480433),
   SCARLET("Scarlet", -54742, -25990),
   FUCHSIA("Fuchsia", -57420, -6225665),
   SAKURA("Sakura", -10520, -28740),
   WATERMELON("Watermelon", -45203, -10690422),
   TROPICAL("Tropical", -16714300, -10163),
   LEMONADE("Lemonade", -2662, -24892),
   MANGO("Mango", -7591, -37023),
   BLUEBERRY("Blueberry", -8745729, -12899700),
   GRAPE("Grape", -6467329, -11919978),
   RASPBERRY("Raspberry", -49781, -7400880),
   PISTACHIO("Pistachio", -2492496, -7943829),
   CARAMEL("Caramel", -15750, -4691154),
   CINNAMON("Cinnamon", -2067637, -7720156),
   PEARL("Pearl", -2836, -1650699),
   HOLOGRAPHIC("Holographic", -5701648, -22288),
   REEF("Reef", -25994, -13712202),
   TWILIGHT("Twilight", -10654721, -33101),
   HORIZON("Horizon", -11220737, -18325),
   SUNRISE("Sunrise", -3972, -41876),
   PHANTOM("Phantom", -2500120, -9610328),
   VENOM("Venom", -7536850, -8773674),
   PEACOCK("Peacock", -16725593, -11258881),
   SYNTHWAVE("Synthwave", -38187, -11410),
   PLASMA("Plasma", -50004, -13924667),
   MATRIX("Matrix", -16711871, -16740591),
   DENIM("Denim", -6503196, -12948838),
   CHAMPAGNE("Champagne", -3632, -2575750),
   OLIVE("Olive", -2696854, -8618198);

   private static final GuiTheme[] PALETTES = values();
   public final String label;
   public final int background;
   public final int panel;
   public final int raised;
   public final int border;
   public final int text;
   public final int muted;
   public final int first;
   public final int second;

   GuiTheme(String label, int first, int second) {
      this(label, -401271531, -14935012, -14408668, -13619152, -658187, -6909034, first, second);
   }

   GuiTheme(String label, int background, int panel, int raised, int border, int text, int muted, int first, int second) {
      this.label = label;
      this.background = background;
      this.panel = panel;
      this.raised = raised;
      this.border = border;
      this.text = text;
      this.muted = muted;
      this.first = first;
      this.second = second;
   }

   public static GuiTheme at(int index) {
      return PALETTES[Math.max(0, Math.min(index, PALETTES.length - 1))];
   }
}
