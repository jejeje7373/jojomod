package com.blockclover.combat;

import org.jspecify.annotations.Nullable;

public record HitFeelKey(String move, int contact, boolean last) {
   public static final int AUTO = -1;
   @Nullable
   private static HitFeelKey next;
   @Nullable
   private static Object owner;

   public static boolean next(String move, int contact, boolean last) {
      return next(null, move, contact, last);
   }

   public static boolean next(@Nullable Object attacker, String move, int contact, boolean last) {
      next = new HitFeelKey(move, contact, last);
      owner = attacker;
      return true;
   }

   public static boolean lastContact() {
      return next(null, "", -1, true);
   }

   public static boolean lastContact(@Nullable Object attacker) {
      return next(attacker, "", -1, true);
   }

   @Nullable
   static HitFeelKey take(@Nullable Object attacker) {
      HitFeelKey key = next;
      if (key != null && (owner == null || owner == attacker)) {
         next = null;
         owner = null;
         return key;
      } else {
         return null;
      }
   }

   public static void clear() {
      next = null;
      owner = null;
   }
}
