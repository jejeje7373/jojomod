package com.blockclover.stats;

import java.util.ArrayDeque;

public final class PlayerActivity {
   static final long NEVER = -4611686018427387904L;
   long lastActiveTick = -4611686018427387904L;
   long lastMovedTick = -4611686018427387904L;
   long lastCombatTick = -4611686018427387904L;
   long lastSpellTick = -4611686018427387904L;
   long lastThreatTick = -4611686018427387904L;
   long lastPlayerThreatTick = -4611686018427387904L;
   long lastHurtTick = -4611686018427387904L;
   long lastSurpassTick = -4611686018427387904L;
   float lastHealthFraction = -1.0F;
   boolean resetWindowDirty;
   boolean sampled;
   boolean composureActive;
   double lastX;
   double lastY;
   double lastZ;
   float lastYaw;
   float lastPitch;
   boolean anchored;
   double anchorX;
   double anchorY;
   double anchorZ;
   int killsInPlace;
   final ArrayDeque<long[]> recentKills = new ArrayDeque<>();

   boolean resolvingHitOrSpell(long now) {
      long last = Math.max(this.lastCombatTick, this.lastSpellTick);
      return last <= now && last >= now - 1L;
   }
}
