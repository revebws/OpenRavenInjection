package keystrokesmod.utility.shader.effects;

public final class HudKawase {
   public static final float[][] DOWN = new float[][]{
      {0.0F, 0.0F, 0.5F}, {-1.0F, -1.0F, 0.125F}, {1.0F, 1.0F, 0.125F}, {1.0F, -1.0F, 0.125F}, {-1.0F, 1.0F, 0.125F}
   };
   public static final float[][] UP = new float[][]{
      {-2.0F, 0.0F, 0.083333336F},
      {-1.0F, 1.0F, 0.16666667F},
      {0.0F, 2.0F, 0.083333336F},
      {1.0F, 1.0F, 0.16666667F},
      {2.0F, 0.0F, 0.083333336F},
      {1.0F, -1.0F, 0.16666667F},
      {0.0F, -2.0F, 0.083333336F},
      {-1.0F, -1.0F, 0.16666667F}
   };
   private static final float[][] BLOOM_UP = new float[][]{
      {-1.0F, 0.0F, 0.083333336F},
      {-1.0F, 1.0F, 0.16666667F},
      {0.0F, 2.0F, 0.083333336F},
      {1.0F, 1.0F, 0.16666667F},
      {2.0F, 0.0F, 0.083333336F},
      {1.0F, -1.0F, 0.16666667F},
      {0.0F, -2.0F, 0.083333336F},
      {-1.0F, -1.0F, 0.16666667F}
   };

   private HudKawase() {
   }

   public static float mask(float value, float value2, float value3, float value4, float value5) {
      float value6 = Math.max(Math.abs(value - value3 * 0.5F) - value3 * 0.5F + value5, 0.0F);
      float value7 = Math.max(Math.abs(value2 - value4 * 0.5F) - value4 * 0.5F + value5, 0.0F);
      float value8 = Math.max(0.0F, Math.min(1.0F, (float)Math.sqrt(value6 * value6 + value7 * value7) - value5 + 0.5F));
      return 1.0F - value8 * value8 * (3.0F - 2.0F * value8);
   }

   public static float[] pass(float[] values, int index, int index2, int index3, int index4, float value, float[][] values2) {
      float[] values3 = new float[index3 * index4];

      for (int i = 0; i < index4; i++) {
         for (int j = 0; j < index3; j++) {
            float value2 = 0.0F;

            for (float[] values4 : values2) {
               float value3 = (j + 0.5F + values4[0] * value) * index / index3 - 0.5F;
               float value4 = (i + 0.5F + values4[1] * value) * index2 / index4 - 0.5F;
               value2 += sample(values, index, index2, value3, value4) * values4[2];
            }

            values3[i * index3 + j] = value2;
         }
      }

      return values3;
   }

   public static byte[][] masks(int index, int index2, float value, float value2, float value3, float value4, float value5) {
      float[] values = new float[index * index2];
      byte[] byteValues = new byte[values.length];

      for (int i = 0; i < index2; i++) {
         for (int j = 0; j < index; j++) {
            float value6 = mask((j + 0.5F - value) / value5, (i + 0.5F - value2) / value5, value3, value4, 5.0F);
            if (j + 0.5F < value || j + 0.5F > value + value3 * value5 || i + 0.5F < value2 || i + 0.5F > value2 + value4 * value5) {
               value6 = 0.0F;
            }

            values[i * index + j] = value6 * value6;
            byteValues[i * index + j] = (byte)Math.round(value6 * value6 * 255.0F);
         }
      }

      float[] values2 = pass(values, index, index2, index / 2, index2 / 2, 1.3F, DOWN);
      values2 = pass(values2, index / 2, index2 / 2, index / 4, index2 / 4, 1.3F, DOWN);
      values2 = pass(values2, index / 4, index2 / 4, index / 2, index2 / 2, 1.3F, BLOOM_UP);
      values2 = pass(values2, index / 2, index2 / 2, index, index2, 1.3F, BLOOM_UP);
      byte[] byteValues2 = new byte[values.length];
      float value7 = 0.8235294F;
      value7 *= value7;

      for (int k = 0; k < byteValues2.length; k++) {
         byteValues2[k] = (byte)Math.round(255.0F * values2[k] * value7 * (1.0F - values[k] * value7));
      }

      return new byte[][]{byteValues, byteValues2};
   }

   private static float sample(float[] values, int index, int index2, float value, float value2) {
      value = Math.max(0.0F, Math.min(index - 1, value));
      value2 = Math.max(0.0F, Math.min(index2 - 1, value2));
      int index3 = (int)value;
      int index4 = (int)value2;
      int index5 = Math.min(index - 1, index3 + 1);
      int index6 = Math.min(index2 - 1, index4 + 1);
      float value3 = values[index4 * index + index3];
      float value4 = values[index4 * index + index5];
      float value5 = values[index6 * index + index3];
      float value6 = values[index6 * index + index5];
      float value7 = value3 + (value4 - value3) * (value - index3);
      float value8 = value5 + (value6 - value5) * (value - index3);
      return value7 + (value8 - value7) * (value2 - index4);
   }
}
