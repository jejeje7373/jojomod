package com.blockclover.client.magic.vfx;

@FunctionalInterface
public interface CloverVfxSource {
   void evaluate(double var1, CloverVfxSource.Sink var3);

   public interface Sink {
      default void frameBlend(int next, double amount) {
      }

      default void viewerHint(double recipientEyeFade, boolean inRecipientEyes) {
      }

      default void recipientEyeFadeHint(double recipientEyeFade) {
         if (recipientEyeFade > 0.0) {
            this.viewerHint(recipientEyeFade, false);
         }
      }

      void particle(
         int var1,
         double var2,
         double var4,
         double var6,
         int var8,
         int var9,
         String var10,
         String var11,
         double var12,
         int var14,
         double var15,
         int var17,
         int var18,
         double[] var19
      );

      void sprite(
         int var1,
         double var2,
         double var4,
         double var6,
         int var8,
         int var9,
         int var10,
         String var11,
         String var12,
         double var13,
         int var15,
         double var16,
         boolean var18,
         double var19,
         double var21,
         double var23,
         double var25
      );

      void model(
         int var1,
         double var2,
         double var4,
         double var6,
         double var8,
         double var10,
         double var12,
         boolean var14,
         double var15,
         double var17,
         double var19,
         double var21,
         String var23,
         double var24,
         int var26,
         String var27,
         String var28,
         double var29,
         int var31,
         double var32
      );

      void screen(int var1, double var2, double var4, double var6, String var8, double var9, double var11, double var13, double var15);

      default void bookAura(int layer, String element, double strength) {
      }
   }
}
