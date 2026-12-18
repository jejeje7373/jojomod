package com.blockclover.combat.vault;

import com.blockclover.BlockClover;
import com.blockclover.combat.FighterEvents;
import com.blockclover.combat.FighterKits;
import com.blockclover.combat.Tells;
import com.blockclover.combat.ai.FighterDef;
import com.blockclover.combat.ai.FighterDefs;
import com.blockclover.combat.ai.McBrain;
import com.blockclover.encounter.FightGroups;
import com.blockclover.magic.CloverCastService;
import com.blockclover.npc.CloverFighter;
import com.blockclover.npc.CloverPerson;
import com.blockclover.relic.RelicData;
import com.blockclover.relic.RelicRun;
import com.blockclover.relic.RelicRunData;
import com.blockclover.relic.RelicSwitch;
import com.blockclover.relic.place.PlaceDef;
import com.blockclover.relic.place.PlaceDefs;
import com.blockclover.relic.place.PlaceService;
import com.blockclover.relic.place.VaultBoundary;
import com.blockclover.relic.spell.TomePowersServer;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.Map.Entry;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

public final class VaultFightService {
   public static final String WARDEN_KIT = "vault_warden";
   public static final String SUMMON_HUSK_KIT = "vault_rune_husk";
   private static final String PLACE_ID = "vault_three_vows";
   private static final String BOSS_ROOM_ID = "rotunda";
   private static final String RUN_TAG_PREFIX = "blockclover_relic_run:";
   private static final String ACTOR_TAG = "blockclover_relic_actor";
   private static final Map<UUID, VaultFightService.WardenState> ACTIVE = new HashMap<>();

   private VaultFightService() {
   }

   public static void register() {
      FighterEvents.onSpawned((level, fighter, owner, kit, levelNum) -> {
         if ("vault_warden".equals(kit) && RelicSwitch.on(level.getServer())) {
            ACTIVE.put(fighter.getUUID(), new VaultFightService.WardenState(level, fighter.getUUID(), owner, fighter.position()));
         }
      });
      FighterEvents.onDefeated((level, fighter, owner, killer, kit) -> {
         VaultFightService.WardenState st = ACTIVE.remove(fighter.getUUID());
         if (st != null) {
            if (fighter instanceof CloverPerson person) {
               person.setRotunda(null);
            }

            TomePowersServer.forget(fighter);
            discardAdds(st);
            st.confined.clear();
            st.lastControlEnd.clear();
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> tick(e.getServer()));
      NeoForge.EVENT_BUS.addListener(e -> ACTIVE.clear());
   }

   public static boolean controlAllowed(UUID bossId, UUID player, long now) {
      VaultFightService.WardenState st = ACTIVE.get(bossId);
      return st == null ? true : VaultFightRules.controlAllowed(st.lastControlEnd.getOrDefault(player, -4611686018427387904L), now);
   }

   public static void markControlEnd(UUID bossId, UUID player, long endTick) {
      VaultFightService.WardenState st = ACTIVE.get(bossId);
      if (st != null) {
         st.lastControlEnd.put(player, endTick);
      }
   }

   public static void markConfined(UUID bossId, UUID player, Vec3 centre, double radius, int holdTicks, long now) {
      VaultFightService.WardenState st = ACTIVE.get(bossId);
      if (st != null) {
         st.confined.put(player, new VaultFightService.ConfinedRing(centre, radius, now + holdTicks));
         st.lastControlEnd.put(player, now + holdTicks);
      }
   }

   private static void tick(MinecraftServer server) {
      if (!ACTIVE.isEmpty() && RelicSwitch.on(server)) {
         PlaceDef place = vaultPlace();
         PlaceDef.Room rotunda = place == null ? null : place.rooms().stream().filter(r -> "rotunda".equals(r.id())).findFirst().orElse(null);
         Iterator<Entry<UUID, VaultFightService.WardenState>> it = ACTIVE.entrySet().iterator();

         while (it.hasNext()) {
            VaultFightService.WardenState st = it.next().getValue();
            if (st.level.getEntity(st.bossId) instanceof Mob boss && boss.isAlive()) {
               if (!st.checkedRun) {
                  st.checkedRun = true;
                  st.runId = runTagOf(boss);
                  if (place != null
                     && boss instanceof CloverPerson person
                     && PlaceService.get(st.runId)
                        .filter(r -> "vault_three_vows".equals(r.placeId()))
                        .filter(r -> r.actors().getOrDefault("rotunda", Set.of()).contains(st.bossId))
                        .isPresent()) {
                     st.boundary = VaultBoundary.of(place);
                     person.setRotunda(st.boundary);
                  }
               }

               long now = st.level.getGameTime();
               st.adds.removeIf(id -> {
                  Entity e = st.level.getEntity(id);
                  return e == null || !e.isAlive();
               });
               double hpFrac = boss.getMaxHealth() <= 0.0F ? 1.0 : boss.getHealth() / boss.getMaxHealth();
               VaultFightRules.Phase currentPhase = VaultFightRules.phaseForHealth(hpFrac);
               if (currentPhase != st.phase) {
                  st.phase = currentPhase;
                  BlockClover.LOGGER
                     .debug(
                        "Vault Warden {} shifted to phase {} (music layer {})", new Object[]{st.bossId, currentPhase.musicPhase(), currentPhase.layerIndex()}
                     );
               }

               keepConfined(st, now);
               handleReversalTome(st, boss);
               handleConfinementCall(server, st, boss, rotunda, now);
               if (server.getTickCount() % 5 == 0 && st.runId != null && rotunda != null) {
                  checkReset(server, st, boss, rotunda);
               }
            } else {
               discardAdds(st);
               it.remove();
            }
         }
      }
   }

   private static void keepConfined(VaultFightService.WardenState st, long now) {
      if (!st.confined.isEmpty()) {
         Iterator<Entry<UUID, VaultFightService.ConfinedRing>> it = st.confined.entrySet().iterator();

         while (it.hasNext()) {
            Entry<UUID, VaultFightService.ConfinedRing> e = it.next();
            if (now >= e.getValue().untilTick()) {
               it.remove();
            } else if (st.level.getEntity(e.getKey()) instanceof LivingEntity living && living.isAlive()) {
               VaultFightService.ConfinedRing ring = e.getValue();
               VaultFightRules.Spot clamped = VaultFightRules.keepInside(
                  new VaultFightRules.Spot(ring.centre().x, ring.centre().z), ring.radius(), 0.4, new VaultFightRules.Spot(living.getX(), living.getZ())
               );
               double dx = clamped.x() - living.getX();
               double dz = clamped.z() - living.getZ();
               if (dx * dx + dz * dz > 1.0E-4) {
                  Vec3 dest = new Vec3(clamped.x(), living.getY(), clamped.z());
                  if (st.boundary != null && st.boundary.inside(living.position())) {
                     dest = st.boundary.constrain(dest.x, dest.y, dest.z, living.getBbWidth());
                  }

                  if (st.boundary == null || clear(st.level, living, dest)) {
                     living.setPos(dest);
                  }
               }
            } else {
               it.remove();
            }
         }
      }
   }

   private static boolean clear(ServerLevel level, LivingEntity actor, Vec3 dest) {
      return level.hasChunkAt(BlockPos.containing(dest)) && level.noCollision(actor, actor.getBoundingBox().move(dest.subtract(actor.position())));
   }

   private static void handleReversalTome(VaultFightService.WardenState st, Mob boss) {
      if (boss instanceof CloverFighter cf && cf.brain() instanceof McBrain brain) {
         String var9 = brain.kit().option();
         if (!"reversal".equals(var9)) {
            st.reversalTomeStarted = false;
         } else if (!st.reversalTomeStarted) {
            UUID targetId = brain.kit().targetId();
            LivingEntity target = targetId != null && st.level.getEntity(targetId) instanceof LivingEntity le && le.isAlive() ? le : null;
            Vec3 aimSpot = target != null ? target.getEyePosition() : boss.getEyePosition().add(boss.getLookAngle().scale(8.0));
            st.reversalTomeStarted = true;
            CloverCastService.tryCastNpc(boss, "tome_reversal", () -> {
               LivingEntity cur = targetId != null && st.level.getEntity(targetId) instanceof LivingEntity lex && lex.isAlive() ? lex : null;
               return cur != null ? cur.getEyePosition() : aimSpot;
            });
         }
      }
   }

   private static void handleConfinementCall(MinecraftServer server, VaultFightService.WardenState st, Mob boss, @Nullable PlaceDef.Room rotunda, long now) {
      if (boss instanceof CloverFighter cf && cf.brain() instanceof McBrain brain) {
         String var19 = brain.kit().option();
         if (!"confine_call".equals(var19)) {
            st.confineCallHandled = false;
         } else if (!st.confineCallHandled) {
            UUID targetId = brain.kit().targetId();
            LivingEntity target = targetId != null && st.level.getEntity(targetId) instanceof LivingEntity le && le.isAlive() ? le : null;
            if (target != null) {
               TomePowersServer.ArenaSnapshot tomeArena = TomePowersServer.activeConfinementOf(boss.getUUID());
               VaultFightService.ConfinedRing ring = st.confined.get(target.getUUID());
               Vec3 centre = tomeArena != null ? tomeArena.centre() : (ring != null ? ring.centre() : target.position());
               double radius = tomeArena != null ? tomeArena.radius() : (ring != null ? ring.radius() : 4.5);
               int players = countLivingPlayers(server, st, rotunda);
               VaultFightRules.Spot spot = VaultFightRules.placeInside(
                  new VaultFightRules.Spot(centre.x, centre.z), radius, new VaultFightRules.Spot(boss.getX(), boss.getZ())
               );
               Vec3 dest = new Vec3(spot.x(), centre.y, spot.z());
               st.confineCallHandled = true;
               if (st.boundary != null) {
                  dest = st.boundary.constrain(dest.x, dest.y, dest.z, boss.getBbWidth());
                  if (!clear(st.level, boss, dest)) {
                     return;
                  }
               }

               if (VaultFightRules.casterStepsIn(players)) {
                  boss.setPos(dest.x, dest.y, dest.z);
               } else if (st.adds.isEmpty()) {
                  spawnConfinedAdd(server, st, boss, target, dest);
               }
            }
         }
      }
   }

   private static void spawnConfinedAdd(MinecraftServer server, VaultFightService.WardenState st, Mob boss, LivingEntity target, Vec3 at) {
      Set<UUID> roster = runRoster(server, st);
      UUID claimOwner = st.owner != null ? st.owner : boss.getUUID();
      Mob add = roster.isEmpty()
         ? FighterKits.spawnEncounter(st.level, "vault_rune_husk", 10, at, boss.getYRot(), st.owner, "", (Component)null, false, target)
         : FightGroups.withRoster(
            claimOwner,
            roster,
            () -> FighterKits.spawnEncounter(st.level, "vault_rune_husk", 10, at, boss.getYRot(), st.owner, "", (Component)null, false, target)
         );
      if (add != null) {
         add.addTag("blockclover_relic_actor");
         if (st.runId != null) {
            add.addTag("blockclover_relic_run:" + st.runId);
         }

         AttributeInstance hpAttr = add.getAttribute(Attributes.MAX_HEALTH);
         if (hpAttr != null) {
            hpAttr.setBaseValue(10.0);
            add.setHealth(10.0F);
         }

         st.adds.add(add.getUUID());
      }
   }

   private static void checkReset(MinecraftServer server, VaultFightService.WardenState st, Mob boss, PlaceDef.Room rotunda) {
      RelicRun run = RelicRunData.of(server).runs().get(st.runId).orElse(null);
      int aliveInRun = run != null && run.running() ? run.alive().size() : 0;
      int aliveInRotunda = countLivingPlayers(server, st, rotunda);
      if (aliveInRotunda <= 0) {
         st.emptyTicks += 5;
         if (VaultFightRules.shouldReset(aliveInRun, aliveInRotunda, st.emptyTicks)) {
            VaultFightRules.ResetState reset = VaultFightRules.resetState(new VaultFightRules.Spot(st.spawnPos.x, st.spawnPos.z));
            if (reset.despawnAdds()) {
               discardAdds(st);
            }

            if (reset.clearConfinement()) {
               st.confined.clear();
            }

            if (reset.clearControlGaps()) {
               st.lastControlEnd.clear();
            }

            st.emptyTicks = 0;
            st.phase = reset.phase();
            st.confineCallHandled = false;
            st.reversalTomeStarted = false;
            TomePowersServer.forget(boss);
            FighterKits.interruptAttack(boss);
            CloverCastService.cancel(boss);
            Tells.drop(boss);
            boss.setPos(reset.home().x(), st.spawnPos.y, reset.home().z());
            boss.setHealth((float)(boss.getMaxHealth() * reset.healthFraction()));
            if (boss instanceof CloverFighter cf && cf.brain() instanceof McBrain brain) {
               FighterDef fresh = FighterDefs.get().kit("vault_warden");
               if (fresh != null) {
                  brain.kit().reload(fresh);
               }

               brain.stop();
            }

            BlockClover.LOGGER.info("Vault Warden {} reset cleanly to Phase 1 at boss_spawn (run {})", st.bossId, st.runId);
         }
      } else {
         st.emptyTicks = 0;
      }
   }

   private static int countLivingPlayers(MinecraftServer server, VaultFightService.WardenState st, @Nullable PlaceDef.Room rotunda) {
      if (st.runId == null) {
         List<ServerPlayer> near = st.level
            .getEntitiesOfClass(ServerPlayer.class, AABB.ofSize(st.spawnPos, 48.0, 24.0, 48.0), px -> px.isAlive() && !px.isSpectator());
         return Math.max(1, near.size());
      } else {
         RelicRun run = RelicRunData.of(server).runs().get(st.runId).orElse(null);
         if (run != null && run.running()) {
            int count = 0;

            for (UUID pid : run.alive()) {
               ServerPlayer p = server.getPlayerList().getPlayer(pid);
               if (p != null
                  && p.isAlive()
                  && p.level() == st.level
                  && (st.boundary != null ? st.boundary.inside(p.position()) : rotunda == null || rotunda.box().contains(p.getX(), p.getY(), p.getZ()))) {
                  count++;
               }
            }

            return count;
         } else {
            return 0;
         }
      }
   }

   private static Set<UUID> runRoster(MinecraftServer server, VaultFightService.WardenState st) {
      if (st.runId == null) {
         return Set.of();
      } else {
         RelicRun run = RelicRunData.of(server).runs().get(st.runId).orElse(null);
         if (run == null) {
            return Set.of();
         } else {
            Set<UUID> roster = new HashSet<>(run.alive());
            roster.addAll(run.away().keySet());
            return Set.copyOf(roster);
         }
      }
   }

   private static void discardAdds(VaultFightService.WardenState st) {
      for (UUID id : List.copyOf(st.adds)) {
         Entity e = st.level.getEntity(id);
         if (e != null) {
            e.discard();
         }
      }

      st.adds.clear();
   }

   @Nullable
   private static PlaceDef vaultPlace() {
      PlaceDefs places = RelicData.places();
      return places == null ? null : places.places().get("vault_three_vows");
   }

   @Nullable
   private static String runTagOf(Entity entity) {
      for (String tag : entity.entityTags()) {
         if (tag.startsWith("blockclover_relic_run:")) {
            return tag.substring("blockclover_relic_run:".length());
         }
      }

      return null;
   }

   public static void clear() {
      ACTIVE.clear();
   }

   private record ConfinedRing(Vec3 centre, double radius, long untilTick) {
   }

   private static final class WardenState {
      final ServerLevel level;
      final UUID bossId;
      @Nullable
      final UUID owner;
      @Nullable
      String runId;
      @Nullable
      VaultBoundary boundary;
      boolean checkedRun;
      final Vec3 spawnPos;
      final Set<UUID> adds = new HashSet<>();
      final Map<UUID, Long> lastControlEnd = new HashMap<>();
      final Map<UUID, VaultFightService.ConfinedRing> confined = new HashMap<>();
      boolean confineCallHandled;
      boolean reversalTomeStarted;
      int emptyTicks;
      VaultFightRules.Phase phase = VaultFightRules.Phase.REVERSAL;

      WardenState(ServerLevel level, UUID bossId, @Nullable UUID owner, Vec3 spawnPos) {
         this.level = level;
         this.bossId = bossId;
         this.owner = owner;
         this.spawnPos = spawnPos;
      }
   }
}
