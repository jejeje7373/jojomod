package com.blockclover.stats;

import com.blockclover.aim.CloverAimServer;
import com.blockclover.aim.SpellClip;
import com.blockclover.combat.CloverLotusCombat;
import com.blockclover.combat.Combat;
import com.blockclover.combat.CombatTable;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post;
import org.jspecify.annotations.Nullable;

public final class HealthCombatActivity {
   private HealthCombatActivity() {
   }

   public static long lastThreatTick(ServerPlayer player) {
      PlayerActivity activity = XpAwards.activity(player);
      if (activity.lastThreatTick == -4611686018427387904L) {
         activity.lastThreatTick = player.level().getGameTime();
      }

      return Math.max(Math.max(activity.lastThreatTick, activity.lastCombatTick), activity.lastPlayerThreatTick);
   }

   public static long lastHurtTick(ServerPlayer player) {
      PlayerActivity activity = XpAwards.activity(player);
      if (activity.lastHurtTick == -4611686018427387904L) {
         activity.lastHurtTick = player.level().getGameTime();
      }

      return activity.lastHurtTick;
   }

   static long quietNpc(ServerPlayer player, long now) {
      return Math.max(0L, now - lastThreatTick(player));
   }

   static long quietPlayer(ServerPlayer player, long now) {
      long last = XpAwards.activity(player).lastPlayerThreatTick;
      return last == -4611686018427387904L ? 2305843009213693951L : Math.max(0L, now - last);
   }

   static long hurtQuiet(ServerPlayer player, long now) {
      return Math.max(0L, now - lastHurtTick(player));
   }

   public static void pursued(ServerPlayer player) {
      long now = player.level().getGameTime();
      XpAwards.activity(player).lastThreatTick = now;
      if (now % 20L == 0L || !CloverStats.recentCombat(player)) {
         CloverStats.recordCombat(player);
      }
   }

   public static void pursuedByPlayer(ServerPlayer player) {
      long now = player.level().getGameTime();
      PlayerActivity activity = XpAwards.activity(player);
      activity.lastThreatTick = now;
      activity.lastPlayerThreatTick = now;
      CloverStats.recordCombat(player);
   }

   public static void hurt(ServerPlayer player) {
      long now = player.level().getGameTime();
      PlayerActivity activity = XpAwards.activity(player);
      activity.lastHurtTick = now;
      activity.lastThreatTick = Math.max(activity.lastThreatTick, now);
      float max = player.getMaxHealth();
      activity.lastHealthFraction = max > 0.0F ? player.getHealth() / max : 1.0F;
   }

   public static void attacked(ServerPlayer player, @Nullable Entity target) {
      if (target instanceof LivingEntity victim
         && victim.isAlive()
         && victim.isAttackable()
         && !victim.isInvulnerable()
         && !CloverLotusCombat.ally(player, victim)
         && Combat.canHarm(player, victim)) {
         if (victim instanceof ServerPlayer opponent) {
            pursuedByPlayer(player);
            pursuedByPlayer(opponent);
         } else {
            pursued(player);
         }
      }
   }

   public static void incoming(LivingIncomingDamageEvent event) {
      LivingEntity victim = event.getEntity();
      if (!victim.level().isClientSide()
         && event.getSource().getEntity() instanceof LivingEntity attacker
         && attacker != victim
         && (victim instanceof ServerPlayer || attacker instanceof ServerPlayer)
         && !CloverLotusCombat.ally(attacker, victim)
         && Combat.canHarm(attacker, victim)) {
         boolean pvp = victim instanceof ServerPlayer && attacker instanceof ServerPlayer;
         if (victim instanceof ServerPlayer player) {
            if (pvp) {
               pursuedByPlayer(player);
            } else {
               pursued(player);
            }
         }

         if (attacker instanceof ServerPlayer playerx) {
            if (pvp) {
               pursuedByPlayer(playerx);
            } else {
               pursued(playerx);
            }
         }
      }
   }

   public static void damaged(Post event) {
      LivingEntity victim = event.getEntity();
      if (!victim.level().isClientSide() && !(event.getInflictedDamage() <= 0.0F)) {
         if (victim instanceof ServerPlayer player) {
            hurt(player);
            if (event.getSource().getEntity() instanceof ServerPlayer attacker
               && attacker != player
               && !CloverLotusCombat.ally(attacker, player)
               && Combat.canHarm(attacker, player)) {
               pursuedByPlayer(player);
               pursuedByPlayer(attacker);
            }
         }
      }
   }

   public static boolean offensivePage(String id) {
      return switch (id) {
         case "heath_ground_freeze", "heath_heavenly_ice_fang", "heath_ice_block", "heath_cage_of_infinite_hail", "lotus_smoke_garden", "lotus_smoke_binding_cross_prison", "lotus_degenerate_kings_smoke_prison", "luck_lightning_blitz", "magna_exploding_buckshot", "magna_flame_rope_binding", "magna_grand_slam", "magna_prison_kill_buckshot", "mars_harpe", "mars_talos_puppet_cluster", "mars_laevateinn", "mimosa_flower_of_truth", "noelle_sea_dragons_waterball", "sekke_mana_blast", "sekke_mana_whip", "sekke_poison_lizard", "sekke_magnum_cannonball", "asta_demon_slayer_leap_slam", "asta_demon_slayer_flank_lunge" -> true;
         default -> CombatTable.get()
            .moves()
            .getOrDefault(id, List.of())
            .stream()
            .anyMatch(shape -> shape.damage() > 0.0F || shape.bind() > 0 || shape.stun() > 0);
      };
   }

   public static void cast(ServerPlayer player, String move) {
      CloverStats.recordCombat(player);
      if (offensivePage(move)) {
         Vec3 eye = player.getEyePosition();
         Vec3[] ray = CloverAimServer.ray(player);
         Vec3 from = ray == null ? eye : ray[0];
         Vec3 direction = ray == null ? player.getLookAngle() : ray[1].subtract(from).normalize();
         double reach = ray == null ? 16.0 : Math.min(16.0, from.distanceTo(ray[1]) + 0.05);
         Vec3 end = SpellClip.clip(player.level(), from, from.add(direction.scale(reach)), player).getLocation();
         EntityHitResult hit = ProjectileUtil.getEntityHitResult(
            player,
            from,
            end,
            new AABB(from, end).inflate(1.0),
            entity -> entity instanceof LivingEntity living
               && living.isAlive()
               && living.isPickable()
               && !living.isSpectator()
               && CloverLotusCombat.canTarget(player, living),
            from.distanceToSqr(end)
         );
         if (hit != null) {
            attacked(player, hit.getEntity());
         }
      }
   }
}
