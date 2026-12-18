package com.blockclover.combat;

import com.blockclover.network.MoveHitFlashPayload;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

final class CombatState {
   private static final Map<UUID, CombatState> STATES = new HashMap<>();
   private static final Map<UUID, Set<UUID>> AGGRESSORS = new HashMap<>();
   final LivingEntity entity;
   final StunRules.Clock clock = new StunRules.Clock();
   final PoiseRules.Meter poise = new PoiseRules.Meter();
   long shieldUntil;
   double shieldArc;
   double shieldDamage;
   @Nullable
   WardRules.Ward ward;
   @Nullable
   Vec3 boundAt;
   @Nullable
   LivingEntity bindCaster;
   long originalBindUntil;
   long guardedBlows;
   @Nullable
   MoveHitFlashPayload lastFlashHit;
   long liftFreeUntil;

   static long guardedBlows(LivingEntity victim) {
      CombatState state = peek(victim);
      return state == null ? 0L : state.guardedBlows;
   }

   private CombatState(LivingEntity entity) {
      this.entity = entity;
   }

   static CombatState of(LivingEntity entity) {
      CombatState state = STATES.get(entity.getUUID());
      if (state == null || state.entity != entity) {
         state = new CombatState(entity);
         STATES.put(entity.getUUID(), state);
      }

      return state;
   }

   @Nullable
   static CombatState peek(LivingEntity entity) {
      CombatState state = STATES.get(entity.getUUID());
      return state != null && state.entity == entity ? state : null;
   }

   static boolean none() {
      return STATES.isEmpty();
   }

   static List<CombatState> all() {
      return List.copyOf(STATES.values());
   }

   void dropIdle(long now) {
      if (now >= this.liftFreeUntil
         && now >= this.shieldUntil
         && !WardRules.live(this.ward, now)
         && !PoiseRules.staggered(this.poise, now)
         && PoiseRules.value(this.poise, now, CombatTable.get().poise()) == 0.0
         && this.clock.idle(now, CombatTable.get().breakout().window())) {
         drop(this.entity);
      }
   }

   static Set<UUID> aggressors(LivingEntity entity) {
      return AGGRESSORS.getOrDefault(entity.getUUID(), Set.of());
   }

   static void aggressor(LivingEntity entity, UUID attacker) {
      AGGRESSORS.computeIfAbsent(entity.getUUID(), id -> new HashSet<>()).add(attacker);
   }

   static void forget(LivingEntity entity) {
      drop(entity);
      AGGRESSORS.remove(entity.getUUID());
   }

   static void drop(LivingEntity entity) {
      if (!STATES.isEmpty() && peek(entity) != null) {
         STATES.remove(entity.getUUID());
      }
   }

   static void clear() {
      STATES.clear();
      AGGRESSORS.clear();
   }
}
