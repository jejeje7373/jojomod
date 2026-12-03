package net.arna.jcraft.client.util;

import java.util.HashMap;

public abstract class Easing {
   public static final HashMap<String, Easing> EASINGS = new HashMap<>();
   public final String name;
   public static final Easing CIRC_OUT = new Easing("circOut") {
      @Override
      public float ease(float t, float b, float c, float d) {
         float var5;
         return c * (float)Math.sqrt((double)(1.0F - (var5 = t / d - 1.0F) * var5)) + b;
      }
   };

   public Easing(String name) {
      this.name = name;
      EASINGS.put(name, this);
   }

   public static Easing valueOf(String name) {
      return EASINGS.get(name);
   }

   public abstract float ease(float var1, float var2, float var3, float var4);
}
