package com.blockclover.client.farming.kitchen;

import com.blockclover.network.KitchenCookPayload;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import org.jspecify.annotations.Nullable;

public final class KitchenCooks {
   private static final Map<Integer, KitchenCookPayload> COOKS = new HashMap<>();
   private static final Map<Integer, KitchenCookPayload> VIEW = Collections.unmodifiableMap(COOKS);
   private static String aimed = "";
   private static String wanted = "";
   private static String shaken = "";
   private static long shakeTick = -1L;
   private static int watched = -1;

   private KitchenCooks() {
   }

   public static Map<Integer, KitchenCookPayload> all() {
      return VIEW;
   }

   @Nullable
   public static KitchenCookPayload shown() {
      KitchenCookPayload best = own();
      if (best == null) {
         best = COOKS.get(watched);
      }

      if (best != null) {
         return best;
      } else {
         for (KitchenCookPayload cook : COOKS.values()) {
            if (best == null || cook.changed() < best.changed() || cook.changed() == best.changed() && cook.entityId() < best.entityId()) {
               best = cook;
            }
         }

         if (best != null) {
            watched = best.entityId();
         }

         return best;
      }
   }

   @Nullable
   public static KitchenCookPayload own() {
      LocalPlayer player = Minecraft.getInstance().player;
      return player == null ? null : COOKS.get(player.getId());
   }

   public static String aimed() {
      return aimed;
   }

   public static String wanted() {
      return wanted;
   }

   public static String shaken() {
      return shaken;
   }

   public static long shakeTick() {
      return shakeTick;
   }

   public static void aim(String part, String needed) {
      aimed = part;
      wanted = needed;
   }

   public static void shake(String part, long tick) {
      shaken = part;
      shakeTick = tick;
   }

   public static void receive(KitchenCookPayload p) {
      if (p.recipe().isEmpty()) {
         COOKS.remove(p.entityId());
      } else {
         COOKS.put(p.entityId(), p);
      }
   }

   public static void leave(int entity) {
      COOKS.remove(entity);
   }

   public static void clear() {
      COOKS.clear();
      shaken = "";
      wanted = "";
      aimed = "";
      shakeTick = -1L;
   }
}
