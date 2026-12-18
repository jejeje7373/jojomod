package com.blockclover.combat;

import com.blockclover.combat.ai.RoadFighterAudio;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverMeleeCombo;
import com.blockclover.relic.spell.LullabyOfDreamsSpell;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

public final class HitStun {
   private HitStun() {
   }

   public static boolean isStunned(LivingEntity e) {
      CombatState s = CombatState.peek(e);
      return s != null && s.clock.stunned(now(e));
   }

   public static boolean canAct(LivingEntity e) {
      if (CloverHeathCombat.disabled(e)) {
         return false;
      } else if (CloverMimosaCombat.handsBusy(e)) {
         return false;
      } else if (CloverLotusCombat.riding(e)) {
         return false;
      } else if (LullabyOfDreamsSpell.isSleeping(e)) {
         return false;
      } else {
         CombatState s = CombatState.peek(e);
         return s == null || !s.clock.stunned(now(e)) && (!s.clock.bound(now(e)) || CloverMagnaCombat.isCaged(e) || CloverNoelleCombat.drowning(e));
      }
   }

   public static boolean stun(LivingEntity e, int ticks) {
      if (ticks <= 0) {
         return false;
      } else {
         CombatTable.HitStunRow row = CombatTable.get().hitStun();
         boolean player = e instanceof Player;
         CombatState s = CombatState.of(e);
         long now = now(e);
         if (!StunRules.hit(s.clock, now, ticks, player ? row.playerCap() : row.mobCap(), player ? row.playerGap() : row.mobGap())) {
            return false;
         } else {
            stunned(s, now);
            return true;
         }
      }
   }

   public static void parried(LivingEntity attacker) {
      CombatTable.ParryRow row = CombatTable.get().parry();
      CombatState s = CombatState.of(attacker);
      long now = now(attacker);
      StunRules.parried(s.clock, now, row.stun(), row.opening(), CombatTable.get().hitStun().mobGap());
      stunned(s, now);
   }

   public static boolean opening(LivingEntity e) {
      CombatState s = CombatState.peek(e);
      return s != null && s.clock.opening(now(e));
   }

   public static void open(LivingEntity e, int ticks) {
      StunRules.Clock c = CombatState.of(e).clock;
      c.openUntil = Math.max(c.openUntil, now(e) + ticks);
   }

   public static void hyperArmour(LivingEntity e, long untilTick) {
      CombatState.of(e).clock.armourUntil = untilTick;
   }

   public static void fighterAttackArmour(LivingEntity e, long untilTick) {
      CombatState.of(e).clock.attackArmourUntil = untilTick;
   }

   public static boolean armoured(LivingEntity e) {
      CombatState s = CombatState.peek(e);
      return s != null && s.clock.armoured(now(e));
   }

   public static void guard(LivingEntity e, long untilTick) {
      CombatState.of(e).clock.guardUntil = untilTick;
   }

   public static boolean guarding(LivingEntity e) {
      CombatState s = CombatState.peek(e);
      return s != null && now(e) < s.clock.guardUntil && !s.clock.stunned(now(e));
   }

   public static void parry(LivingEntity e, long untilTick) {
      CombatState.of(e).clock.parryUntil = untilTick;
   }

   public static boolean parrying(LivingEntity e) {
      CombatState s = CombatState.peek(e);
      return s != null && now(e) < s.clock.parryUntil && !s.clock.stunned(now(e));
   }

   public static boolean breakoutDue(LivingEntity e) {
      CombatState s = CombatState.peek(e);
      CombatTable.BreakoutRow row = CombatTable.get().breakout();
      return s != null && !s.clock.opening(now(e)) && StunRules.breakoutDue(s.clock, now(e), row.blows(), row.window());
   }

   public static boolean staggered(LivingEntity e) {
      CombatState s = CombatState.peek(e);
      return s != null && PoiseRules.staggered(s.poise, now(e));
   }

   public static boolean shielded(LivingEntity e) {
      CombatState s = CombatState.peek(e);
      return s != null && now(e) < s.shieldUntil && !isStunned(e) && !staggered(e);
   }

   public static void shield(LivingEntity e, double arc, double damage, long until) {
      CombatState s = CombatState.of(e);
      s.shieldUntil = until;
      s.shieldArc = arc;
      s.shieldDamage = damage;
   }

   public static boolean warded(LivingEntity e) {
      CombatState s = CombatState.peek(e);
      return s != null && WardRules.live(s.ward, now(e));
   }

   public static void ward(LivingEntity e, WardRules.Ward ward) {
      CombatState.of(e).ward = ward;
      FighterWardView.update(e, ward);
   }

   static void stagger(LivingEntity victim, int ticks) {
      CombatState s = CombatState.of(victim);
      RoadFighterAudio.eventAt(victim, "stagger");
      PoiseRules.stagger(s.clock, s.poise, now(victim), ticks);
      s.shieldUntil = 0L;
      CloverCastService.cancel(victim);
      FighterThrows.interrupt(victim);
      Tells.interrupt(victim);
      if (victim instanceof Mob mob) {
         mob.getNavigation().stop();
      }
   }

   static void poise(LivingEntity victim, double max, @Nullable Strike strike, boolean guarded) {
      if (!(max <= 0.0) && victim.isAlive()) {
         CombatTable table = CombatTable.get();
         CombatState s = CombatState.of(victim);
         long now = now(victim);
         double add = PoiseRules.scaled(
            strike == null ? table.poise().hand() : PoiseRules.of(strike, table.poise()), guarded, s.clock.armoured(now), table.poise()
         );
         String kit = Combat.kitOf(victim);
         CombatTable.Kit row = kit == null ? null : table.kit(kit);
         if (row != null && PoiseRules.add(s.poise, now, add, max, table.poise())) {
            stagger(victim, PoiseRules.staggerTicks(row, table.poise()));
         }
      }
   }

   public static void breakout(LivingEntity e) {
      StunRules.Clock c = CombatState.of(e).clock;
      c.blows.clear();
      c.stunUntil = c.bindUntil = Math.min(c.stunUntil, now(e));
      c.armourUntil = now(e) + CombatTable.get().breakout().armour();
   }

   private static void stunned(CombatState s, long now) {
      if (s.entity instanceof ServerPlayer player) {
         CloverMeleeCombo.stop(player);
      }

      CloverMarsCombat.interrupted(s.entity);
      CloverLuckCombat.interrupted(s.entity);
      CloverHeathCombat.interrupted(s.entity);
      CloverMagnaCombat.interrupted(s.entity);
      CloverNoelleCombat.stunned(s.entity);
      FighterThrows.interrupt(s.entity);
      CloverCastService.cancel(s.entity);
      Tells.interrupt(s.entity);
      if (s.entity instanceof Mob mob) {
         mob.getNavigation().stop();
      }

      if (s.entity instanceof ServerPlayer player && (!s.clock.bound(now) || CloverMagnaCombat.isCaged(player) || CloverNoelleCombat.drowning(player))) {
         PacketDistributor.sendToPlayer(player, new ControlLockPayload(0, (int)(s.clock.stunUntil - now)), new CustomPacketPayload[0]);
      }
   }

   static long now(LivingEntity e) {
      return e.level().getGameTime();
   }
}
