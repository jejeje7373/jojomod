package com.blockclover.client.ui.battle;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

public final class ClientMoveLocks {
   private static final Map<Identifier, MoveCooldownRules.Lock> GROUPS = new HashMap<>();
   @Nullable
   private static MoveCooldownRules.Lock hands;
   @Nullable
   private static MoveCooldownRules.Lock dodge;
   @Nullable
   private static MoveCooldownRules.Lock dodgeHeld;
   private static long clock;

   private ClientMoveLocks() {
   }

   public static void register() {
      NeoForge.EVENT_BUS.addListener(e -> {
         Minecraft mc = Minecraft.getInstance();
         if (mc.level != null && !mc.isPaused()) {
            clock++;
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> clear());
      NeoForge.EVENT_BUS.addListener(e -> clear());
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getOldPlayer().isDeadOrDying()) {
            GROUPS.clear();
         }
      });
   }

   private static void clear() {
      GROUPS.clear();
      dodgeHeld = null;
      dodge = null;
      hands = null;
   }

   public static long now() {
      return clock;
   }

   public static void cooldown(Identifier group, int duration) {
      if (duration > 0) {
         GROUPS.put(group, MoveCooldownRules.Lock.started(clock, duration));
      } else {
         GROUPS.remove(group);
      }
   }

   public static void ready(int lock, int ticks) {
      MoveCooldownRules.Lock l = ticks == 0 ? null : MoveCooldownRules.Lock.started(clock, ticks);
      switch (lock) {
         case 0:
            hands = l;
            break;
         case 1:
            dodge = l;
            break;
         case 2:
            dodgeHeld = l;
      }
   }

   @Nullable
   public static MoveCooldownRules.Lock dodge() {
      return dodge;
   }

   public static boolean dodgeHeld() {
      return dodgeHeld != null;
   }

   @Nullable
   public static MoveCooldownRules.Lock group(Identifier group) {
      return GROUPS.get(group);
   }

   @Nullable
   public static MoveCooldownRules.Lock hands() {
      return hands;
   }
}
