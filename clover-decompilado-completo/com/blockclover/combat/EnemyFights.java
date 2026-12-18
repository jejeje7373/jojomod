package com.blockclover.combat;

import com.blockclover.combat.ai.FighterDef;
import com.blockclover.combat.ai.FighterDefs;
import com.blockclover.combat.ai.McBrain;
import com.blockclover.combat.ai.PhaseRules;
import com.blockclover.encounter.FightGroups;
import com.blockclover.npc.CloverFighter;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.EnemyProfile;
import com.blockclover.worldevent.EventBattle;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.TraceableEntity;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.StartTracking;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.StopTracking;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

public final class EnemyFights {
   private static final long NEVER = -4611686018427387904L;
   private static final Map<UUID, EnemyFights.Fight> FIGHTS = new HashMap<>();

   private EnemyFights() {
   }

   static void blow(LivingEntity attacker, LivingEntity victim, float damage) {
      ServerPlayer attackerPlayer = playerOf(attacker);
      ServerPlayer victimPlayer = playerOf(victim);
      float before = (victim.getHealth() + Math.max(0.0F, damage)) / Math.max(1.0F, victim.getMaxHealth());
      if (attackerPlayer != null) {
         activate(victim, attackerPlayer, before);
      } else if (isAllyFighter(attacker) && isHostileFighter(victim)) {
         activate(victim, null, before);
      }

      if (victimPlayer != null) {
         activate(attacker, victimPlayer, 0.0F);
      } else if (isAllyFighter(victim) && isHostileFighter(attacker)) {
         activate(attacker, null, 0.0F);
      }
   }

   public static void targets(LivingEntity fighter, @Nullable UUID target, boolean pressing) {
      EnemyFights.Fight fight = FIGHTS.get(fighter.getUUID());
      if (fight != null && fight.fighter == fighter) {
         if (fight.privateBoss) {
            return;
         }

         fight.pressingTarget = target;
         fight.pressing = pressing;
      }

      if (target != null && fighter.level() instanceof ServerLevel level) {
         long var10 = HitStun.now(fighter);
         boolean due = fight == null || fight.fighter != fighter || var10 - fight.lastActivity >= 80L || !fight.viewers.containsKey(target);
         if (due) {
            if (level.getEntity(target) instanceof ServerPlayer player && !player.isSpectator() && player.distanceToSqr(fighter) <= 1024.0) {
               EnemyFights.Fight active = activate(fighter, player, 0.0F);
               if (active != null) {
                  active.pressingTarget = target;
                  active.pressing = pressing;
               }
            }
         }
      }
   }

   @Nullable
   private static ServerPlayer playerOf(Entity entity) {
      if (entity instanceof ServerPlayer player) {
         return player;
      } else if (entity instanceof OwnableEntity pet && pet.getOwner() instanceof ServerPlayer owner) {
         return owner;
      } else {
         return entity instanceof TraceableEntity traced && traced.getOwner() instanceof ServerPlayer owner ? owner : null;
      }
   }

   private static boolean isAllyFighter(LivingEntity entity) {
      FighterClaim claim = Combat.claimOf(entity);
      CombatTable.Kit kit = claim.present() ? CombatTable.get().kit(claim.kit()) : null;
      return kit != null && "allies".equals(kit.side());
   }

   private static boolean isHostileFighter(LivingEntity entity) {
      FighterClaim claim = Combat.claimOf(entity);
      CombatTable.Kit kit = claim.present() ? CombatTable.get().kit(claim.kit()) : null;
      return kit != null && !claim.over() && !"allies".equals(kit.side());
   }

   @Nullable
   private static EnemyFights.Fight activate(LivingEntity fighter, @Nullable ServerPlayer primary, float before) {
      FighterClaim claim = Combat.claimOf(fighter);
      CombatTable.Kit kit = claim.present() ? CombatTable.get().kit(claim.kit()) : null;
      if (kit == null || claim.over() || "allies".equals(kit.side())) {
         return null;
      } else if (claim.owner() != null && BossBarRules.major(claim.kit())) {
         return null;
      } else if (primary == null || FightGroups.canInteract(primary, fighter) && FightGroups.canTrack(primary, fighter)) {
         EnemyFights.Fight fight = FIGHTS.get(fighter.getUUID());
         if (fight == null || fight.fighter != fighter) {
            fight = new EnemyFights.Fight(fighter, claim);
            FIGHTS.put(fighter.getUUID(), fight);
         }

         long now = HitStun.now(fighter);
         boolean newActivity = fight.lastActivity != now;
         fight.lastActivity = now;
         if (fight.boss != null) {
            for (ServerPlayer player : collectAudience(fighter)) {
               openBoss(fight, player, before);
            }

            return fight;
         } else {
            if (primary != null && !primary.isSpectator()) {
               EnemyFights.Viewer viewer = fight.viewers.computeIfAbsent(primary.getUUID(), id -> new EnemyFights.Viewer());
               EnemyBarPayload payload = state(fighter, claim, isPressing(fight, primary.getUUID()));
               if (newActivity || viewer.sent == null || !payload.equals(viewer.sent) || before > 0.0F) {
                  send(primary, viewer, payload, now, fight.lastActivity, before);
               }
            }

            for (ServerPlayer viewerPlayer : collectAudience(fighter)) {
               if (primary == null || !viewerPlayer.getUUID().equals(primary.getUUID())) {
                  EnemyFights.Viewer viewer = fight.viewers.computeIfAbsent(viewerPlayer.getUUID(), id -> new EnemyFights.Viewer());
                  EnemyBarPayload payload = state(fighter, claim, isPressing(fight, viewerPlayer.getUUID()));
                  boolean first = viewer.sent == null;
                  boolean changed = !payload.equals(viewer.sent);
                  if (EnemyFightAudienceRules.shouldSend(now, !first, changed, fight.lastActivity, viewer.lastActivitySent) || first && before > 0.0F) {
                     send(viewerPlayer, viewer, payload, now, fight.lastActivity, first ? before : 0.0F);
                  }
               }
            }

            return fight;
         }
      } else {
         return null;
      }
   }

   static void tick() {
      Iterator<EnemyFights.Fight> it = FIGHTS.values().iterator();

      while (it.hasNext()) {
         EnemyFights.Fight fight = it.next();
         LivingEntity fighter = fight.fighter;
         long now = HitStun.now(fighter);
         if (Math.floorMod(now + fighter.getId(), 2) == 0) {
            FighterClaim claim = Combat.claimOf(fighter);
            boolean active = claim.present()
               && !fighter.isRemoved()
               && fighter.isAlive()
               && (fight.boss == null || !claim.over() && fight.boss.kit().equals(claim.kit()))
               && (fight.privateBoss || EnemyFightAudienceRules.isFightActive(now, fight.lastActivity));
            if (!active) {
               closeBoss(fight);
               it.remove();
            } else if (!fight.privateBoss) {
               if (!claim.over() && EnemyFightAudienceRules.isAudiencePollTick(now, fighter.getId())) {
                  for (ServerPlayer candidate : collectAudience(fighter)) {
                     fight.viewers.computeIfAbsent(candidate.getUUID(), id -> new EnemyFights.Viewer());
                  }
               }

               ServerLevel level = fighter.level() instanceof ServerLevel sl ? sl : null;
               fight.viewers
                  .entrySet()
                  .removeIf(
                     entry -> {
                        EnemyFights.Viewer viewer = entry.getValue();
                        ServerPlayer player = level == null ? null : level.getServer().getPlayerList().getPlayer(entry.getKey());
                        boolean keep = player != null
                           && EnemyFightAudienceRules.shouldKeepViewer(
                              true,
                              player.level() == fighter.level(),
                              FightGroups.canInteract(player, fighter),
                              FightGroups.canTrack(player, fighter),
                              player.isSpectator(),
                              player.distanceToSqr(fighter)
                           );
                        if (!keep) {
                           if (fight.boss != null && player != null && player.level() == fighter.level()) {
                              PacketDistributor.sendToPlayer(player, EnemyBarPayload.closeBoss(fighter.getId()), new CustomPacketPayload[0]);
                           }

                           return true;
                        } else if (fight.boss != null) {
                           openBoss(fight, player, 0.0F);
                           return false;
                        } else {
                           EnemyBarPayload payload = state(fighter, claim, isPressing(fight, player.getUUID()));
                           boolean hasSent = viewer.sent != null;
                           boolean changed = !payload.equals(viewer.sent);
                           if (EnemyFightAudienceRules.shouldSend(now, hasSent, changed, fight.lastActivity, viewer.lastActivitySent)) {
                              send(player, viewer, payload, now, fight.lastActivity, 0.0F);
                           }

                           return false;
                        }
                     }
                  );
            }
         }
      }
   }

   private static List<ServerPlayer> collectAudience(LivingEntity fighter) {
      if (!(fighter.level() instanceof ServerLevel level)) {
         return List.of();
      } else {
         List<ServerPlayer> eventVolunteers = EventBattle.localParticipants(fighter);
         List<ServerPlayer> candidates;
         if (eventVolunteers != null) {
            candidates = eventVolunteers;
         } else if (!FightGroups.isPublic(fighter)) {
            Set<UUID> roster = FightGroups.roster(fighter);
            candidates = new ArrayList<>(roster.size());
            PlayerList players = level.getServer().getPlayerList();

            for (UUID id : roster) {
               ServerPlayer p = players.getPlayer(id);
               if (p != null) {
                  candidates.add(p);
               }
            }
         } else {
            candidates = level.getEntitiesOfClass(ServerPlayer.class, fighter.getBoundingBox().inflate(32.0), px -> !px.isSpectator());
         }

         if (candidates.isEmpty()) {
            return List.of();
         } else {
            List<ServerPlayer> eligible = new ArrayList<>(candidates.size());

            for (ServerPlayer player : candidates) {
               if (EnemyFightAudienceRules.shouldKeepViewer(
                  true,
                  player.level() == fighter.level(),
                  FightGroups.canInteract(player, fighter),
                  FightGroups.canTrack(player, fighter),
                  player.isSpectator(),
                  player.distanceToSqr(fighter)
               )) {
                  eligible.add(player);
               }
            }

            return eligible;
         }
      }
   }

   private static boolean isPressing(EnemyFights.Fight fight, UUID playerId) {
      return fight.pressing && playerId.equals(fight.pressingTarget);
   }

   private static void send(ServerPlayer player, EnemyFights.Viewer viewer, EnemyBarPayload state, long now, long lastActivity, float before) {
      viewer.sent = state;
      viewer.lastActivitySent = lastActivity;
      PacketDistributor.sendToPlayer(player, state.told(EnemyFightAudienceRules.payloadAge(now, lastActivity), before), new CustomPacketPayload[0]);
   }

   private static boolean helpless(LivingEntity e) {
      CombatState s = CombatState.peek(e);
      long now = HitStun.now(e);
      return s != null
         && (s.clock.opening(now) || s.clock.bound(now) || s.clock.stunned(now) && s.clock.stunUntil - s.clock.stunFrom > CombatTable.get().hitStun().base());
   }

   private static EnemyBarPayload state(LivingEntity e, FighterClaim claim, boolean pressing) {
      EnemyProfile profile = e.hasData(CloverAttachments.ENEMY_PROFILE) ? (EnemyProfile)e.getData(CloverAttachments.ENEMY_PROFILE) : EnemyProfile.NONE;
      String def = profile.kind();

      int tier = switch (def) {
         case "elite" -> 1;
         case "boss" -> 2;
         default -> 0;
      };
      FighterDef def = FighterDefs.get().kit(claim.kit());
      List<FighterDef.Phase> phases = def == null ? List.of() : def.phases();
      int flags = (helpless(e) ? 1 : 0) | (HitStun.armoured(e) ? 2 : 0) | (claim.over() ? 4 : 0) | (pressing ? 8 : 0);
      float poise = -1.0F;
      if (e instanceof CloverFighter fighter && fighter.brain() instanceof McBrain brain) {
         double max = brain.kit().poise();
         if (max > 0.0) {
            CombatState status = CombatState.peek(e);
            poise = status == null ? 0.0F : (float)Math.clamp(PoiseRules.value(status.poise, HitStun.now(e), CombatTable.get().poise()) / max, 0.0, 1.0);
         }
      }

      double floor = 0.0;
      if (claim.spar()) {
         floor = 1.0 / Math.max(1.0, (double)e.getMaxHealth());
      }

      FighterPhase phase = FighterPhase.of(e);
      return new EnemyBarPayload(
         e.getId(), claim.kit(), claim.level(), tier, PhaseRules.barMarker(phases, phase == null ? 0 : phase.index()), (float)floor, flags, 0, 0.0F, poise
      );
   }

   static void onStartTracking(StartTracking event) {
      if (event.getEntity() instanceof ServerPlayer player && !player.isSpectator()) {
         if (event.getTarget() instanceof CloverFighter && event.getTarget() instanceof LivingEntity mob) {
            FighterClaim claim = Combat.claimOf(mob);
            if (claim.owner() != null && BossBarRules.major(claim.kit())) {
               trackBoss(mob, claim, player);
               return;
            }
         }

         EnemyFights.Fight fight = FIGHTS.get(event.getTarget().getUUID());
         if (fight != null && fight.fighter == event.getTarget()) {
            LivingEntity fighter = fight.fighter;
            if (player.level() == fighter.level() && !(player.distanceToSqr(fighter) > 1024.0)) {
               long now = HitStun.now(fighter);
               FighterClaim claim = Combat.claimOf(fighter);
               if (claim.present() && !claim.over() && fighter.isAlive() && EnemyFightAudienceRules.isFightActive(now, fight.lastActivity)) {
                  if (FightGroups.canInteract(player, fighter) && FightGroups.canTrack(player, fighter)) {
                     if (fight.boss != null) {
                        openBoss(fight, player, 0.0F);
                     } else {
                        EnemyFights.Viewer viewer = fight.viewers.computeIfAbsent(player.getUUID(), id -> new EnemyFights.Viewer());
                        EnemyBarPayload payload = state(fighter, claim, isPressing(fight, player.getUUID()));
                        send(player, viewer, payload, now, fight.lastActivity, 0.0F);
                     }
                  }
               }
            }
         }
      }
   }

   static void onSpawned(ServerLevel level, Mob fighter, @Nullable UUID owner, String kit, int levelNum) {
      if (owner != null && BossBarRules.major(kit)) {
         FighterClaim claim = Combat.claimOf(fighter);

         for (ServerPlayer player : level.getChunkSource().chunkMap.getPlayersWatching(fighter)) {
            trackBoss(fighter, claim, player);
         }
      }
   }

   private static void trackBoss(LivingEntity fighter, FighterClaim claim, ServerPlayer player) {
      if (fighter.isAlive()
         && !claim.over()
         && !FightGroups.arenaCenter(fighter).isEmpty()
         && FightGroups.canTrack(player, fighter)
         && FightGroups.canInteract(player, fighter)) {
         EnemyFights.Fight fight = FIGHTS.get(fighter.getUUID());
         if (fight == null || fight.fighter != fighter || !fight.privateBoss || !fight.boss.kit().equals(claim.kit())) {
            if (fight != null) {
               closeBoss(fight);
            }

            fight = new EnemyFights.Fight(fighter, claim);
            FIGHTS.put(fighter.getUUID(), fight);
         }

         openBoss(fight, player, 0.0F);
      }
   }

   private static void openBoss(EnemyFights.Fight fight, ServerPlayer player, float before) {
      EnemyFights.Viewer viewer = fight.viewers.computeIfAbsent(player.getUUID(), id -> new EnemyFights.Viewer());
      if (viewer.sent == null && fight.boss != null) {
         viewer.sent = fight.boss;
         PacketDistributor.sendToPlayer(player, before > 0.0F ? fight.boss.told(0, before) : fight.boss, new CustomPacketPayload[0]);
      }
   }

   static void onStopTracking(StopTracking event) {
      if (event.getTarget() instanceof CloverFighter) {
         EnemyFights.Fight fight = FIGHTS.get(event.getTarget().getUUID());
         if (fight != null && fight.fighter == event.getTarget() && fight.boss != null) {
            fight.viewers.remove(event.getEntity().getUUID());
         }
      }
   }

   public static void endBoss(Entity boss) {
      EnemyFights.Fight fight = FIGHTS.get(boss.getUUID());
      if (fight != null && fight.fighter == boss && fight.privateBoss) {
         forget(boss.getUUID());
      }
   }

   private static void closeBoss(EnemyFights.Fight fight) {
      if (fight.boss != null && fight.fighter.level() instanceof ServerLevel level) {
         EnemyBarPayload var6 = EnemyBarPayload.closeBoss(fight.fighter.getId());

         for (UUID id : fight.viewers.keySet()) {
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(id);
            if (player != null && player.level() == level) {
               PacketDistributor.sendToPlayer(player, var6, new CustomPacketPayload[0]);
            }
         }
      }
   }

   static void forget(UUID fighter) {
      EnemyFights.Fight removed = FIGHTS.remove(fighter);
      if (removed != null) {
         closeBoss(removed);
      }
   }

   static void clear() {
      FIGHTS.clear();
   }

   private static final class Fight {
      final LivingEntity fighter;
      final Map<UUID, EnemyFights.Viewer> viewers = new HashMap<>();
      @Nullable
      final EnemyBarPayload boss;
      final boolean privateBoss;
      long lastActivity = -4611686018427387904L;
      @Nullable
      UUID pressingTarget;
      boolean pressing;

      Fight(LivingEntity fighter, FighterClaim claim) {
         this.fighter = fighter;
         this.boss = BossBarRules.major(claim.kit())
            ? new EnemyBarPayload(
               fighter.getId(), claim.kit(), claim.level(), 2, 0.0F, claim.spar() ? 1.0F / Math.max(1.0F, fighter.getMaxHealth()) : 0.0F, 16, 0, 0.0F
            )
            : null;
         this.privateBoss = this.boss != null && claim.owner() != null;
      }
   }

   private static final class Viewer {
      long lastActivitySent = -4611686018427387904L;
      @Nullable
      EnemyBarPayload sent;
   }
}
