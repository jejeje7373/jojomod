package com.jojo.mod.client.renderer;

public final class StoneMaskHandMaskRenderState {
   private static boolean renderingTrackedHandMask = false;

   private StoneMaskHandMaskRenderState() {
   }

   public static void beginTrackedHandMaskRender() {
      renderingTrackedHandMask = true;
   }

   public static void endTrackedHandMaskRender() {
      renderingTrackedHandMask = false;
   }

   public static boolean isRenderingTrackedHandMask() {
      return renderingTrackedHandMask;
   }
}
