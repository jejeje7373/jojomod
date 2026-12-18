package com.blockclover.combat;

import com.blockclover.encounter.FightGroups;
import com.blockclover.magic.CloverCastService;
import com.blockclover.party.Parties;
import java.util.Set;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

public final class Binds {
   private static final double DRIFT = 0.75;

   private Binds() {
   }

   public static boolean bind(LivingEntity victim, Vec3 centre, double radius, int ticks) {
      return bind(victim, centre, radius, ticks, false);
   }

   public static boolean bind(LivingEntity victim, Vec3 centre, double radius, int ticks, boolean throughAttack) {
      return bind(null, victim, centre, radius, ticks, throughAttack);
   }

   static boolean bind(@Nullable LivingEntity caster, LivingEntity victim, Vec3 centre, double radius, int ticks, boolean throughAttack) {
      if (caster == null || FightGroups.canInteract(caster, victim) && Parties.canHarm(caster, victim)) {
         double dx = victim.getX() - centre.x;
         double dz = victim.getZ() - centre.z;
         if (victim.isAlive()
            && !(dx * dx + dz * dz > radius * radius)
            && !(Math.abs(victim.getY() - centre.y) > 2.0)
            && !(victim instanceof Player p && (p.isCreative() || p.isSpectator()))) {
            CombatTable.BindRow row = CombatTable.get().bind();
            CombatState s = CombatState.of(victim);
            long now = HitStun.now(victim);
            if (throughAttack
               ? StunRules.bindThroughAttack(s.clock, now, ticks, row.maxTicks(), row.immune())
               : StunRules.bind(s.clock, now, ticks, row.maxTicks(), row.immune())) {
               s.boundAt = victim.position();
               s.bindCaster = caster;
               s.originalBindUntil = s.clock.bindUntil;
               if (caster != null) {
                  Parties.recordPvp(caster, victim);
               }

               CloverHeathCombat.interrupted(victim);
               CloverMagnaCombat.interrupted(victim);
               FighterThrows.interrupt(victim);
               CloverCastService.cancel(victim);
               Tells.interrupt(victim);
               sync(s, now);
               return true;
            } else {
               return false;
            }
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   public static boolean isBound(LivingEntity e) {
      CombatState s = CombatState.peek(e);
      return s != null && s.clock.bound(HitStun.now(e));
   }

   public static boolean isBindImmune(LivingEntity e) {
      CombatState s = CombatState.peek(e);
      return s != null && HitStun.now(e) < s.clock.bindFreeUntil;
   }

   public static void grantBindImmunity(LivingEntity e, int ticks) {
      if (ticks > 0) {
         CombatState s = CombatState.of(e);
         s.clock.bindFreeUntil = Math.max(s.clock.bindFreeUntil, HitStun.now(e) + ticks);
      }
   }

   public static void free(LivingEntity e) {
      CombatState s = CombatState.peek(e);
      if (s != null && s.clock.bound(HitStun.now(e))) {
         s.clock.bindUntil = HitStun.now(e);
         sync(s, s.clock.bindUntil);
      }
   }

   static void press(ServerPlayer player) {
      if (!CloverHeathCombat.struggle(player) && !CloverNoelleCombat.press(player) && !CloverMagnaCombat.struggle(player)) {
         CombatState s = CombatState.peek(player);
         CombatTable.BindRow row = CombatTable.get().bind();
         long now = HitStun.now(player);
         if (s != null && StunRules.press(s.clock, now, row.pressCut(), row.pressGap(), row.immune())) {
            sync(s, now);
            CloverRevchiCombat.onStruggle(player);
            CloverLotusCombat.struggle(player);
         }
      }
   }

   static void hold(CombatState s, long now) {
      LivingEntity e = s.entity;
      if (s.boundAt != null) {
         if (!s.clock.bound(now)) {
            clearEscapedRope(s);
            s.boundAt = null;
            s.bindCaster = null;
         } else if (s.bindCaster == null || !s.bindCaster.isRemoved() && FightGroups.canInteract(s.bindCaster, e) && Parties.canHarm(s.bindCaster, e)) {
            e.setDeltaMovement(0.0, Math.min(0.0, e.getDeltaMovement().y), 0.0);
            double dx = e.getX() - s.boundAt.x;
            double dz = e.getZ() - s.boundAt.z;
            if (e instanceof ServerPlayer player && dx * dx + dz * dz > 0.5625) {
               player.connection
                  .teleport(
                     new PositionMoveRotation(new Vec3(s.boundAt.x, player.getY(), s.boundAt.z), Vec3.ZERO, 0.0F, 0.0F), Set.of(Relative.Y_ROT, Relative.X_ROT)
                  );
            }
         } else {
            free(e);
            s.boundAt = null;
            s.bindCaster = null;
         }
      }
   }

   private static void sync(CombatState s, long now) {
      if (!s.clock.bound(now)) {
         clearEscapedRope(s);
      }

      if (s.entity instanceof ServerPlayer player) {
         PacketDistributor.sendToPlayer(player, new ControlLockPayload(1, (int)Math.max(0L, s.clock.bindUntil - now)), new CustomPacketPayload[0]);
      }
   }

   private static void clearEscapedRope(CombatState s) {
      LivingEntity caster = s.bindCaster;
      if (caster != null && s.clock.bindUntil < s.originalBindUntil && FighterBindView.of(caster).entityId() == s.entity.getId()) {
         caster.setData(CloverCombat.BIND, FighterBindView.NONE);
      }
   }
}
