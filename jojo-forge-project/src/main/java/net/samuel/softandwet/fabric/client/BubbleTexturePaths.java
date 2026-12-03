package net.samuel.softandwet.fabric.client;

import net.samuel.softandwet.common.BubbleKind;

public final class BubbleTexturePaths {
   private static final String ROOT = "textures/projectile/";

   private BubbleTexturePaths() {
   }

   public static String plunder(BubbleKind kind, boolean blue) {
      String name = blue && kind == BubbleKind.WEAPONIZED ? "saw_bubble_weapnized" : kind.serializedName();
      return "textures/projectile/" + (blue ? "all_blue_bubbles/" : "") + name + ".png";
   }

   public static String heldCollect(boolean blue) {
      return "textures/projectile/" + (blue ? "all_blue_bubbles/" : "") + "bubble_collect_held.png";
   }
}
