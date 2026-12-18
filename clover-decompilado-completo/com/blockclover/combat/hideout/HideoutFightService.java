package com.blockclover.combat.hideout;

import com.blockclover.BlockClover;
import com.blockclover.combat.CloverMagnaCombat;
import com.blockclover.combat.FighterEvents;
import com.blockclover.combat.FighterKits;
import com.blockclover.combat.Tells;
import com.blockclover.combat.ai.FighterDef;
import com.blockclover.combat.ai.FighterDefs;
import com.blockclover.combat.ai.McBrain;
import com.blockclover.encounter.FightGroups;
import com.blockclover.magic.CloverCastService;
import com.blockclover.npc.CloverFighter;
import com.blockclover.relic.RelicData;
import com.blockclover.relic.RelicRun;
import com.blockclover.relic.RelicRunData;
import com.blockclover.relic.RelicSwitch;
import com.blockclover.relic.place.PlaceDef;
import com.blockclover.relic.place.PlaceDefs;
import com.google.gson.JsonObject;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.Map.Entry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

public final class HideoutFightService {
   private static final String RUN_TAG_PREFIX = "blockclover_relic_run:";
   private static final String ACTOR_TAG = "blockclover_relic_actor";
   private static final Map<UUID, HideoutFightService.BossState> ACTIVE = new HashMap<>();
   private static final Map<UUID, HideoutFightRules.StatusState> STATUSES = new HashMap<>();

   private HideoutFightService() {
   }

   public static void register() {
      FighterEvents.onSpawned((level, fighter, owner, kit, levelNum) -> {
         if (HideoutFightRules.isHideoutBoss(kit) && RelicSwitch.on(level.getServer())) {
            ACTIVE.put(fighter.getUUID(), new HideoutFightService.BossState(level, fighter.getUUID(), kit, levelNum, owner, fighter.position()));
         }
      });
      FighterEvents.onDefeated((level, fighter, owner, killer, kit) -> {
         HideoutFightService.BossState st = ACTIVE.remove(fighter.getUUID());
         if (st != null) {
            discardAdds(st);
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> STATUSES.remove(e.getEntity().getUUID()));
      NeoForge.EVENT_BUS.addListener(e -> STATUSES.remove(e.getEntity().getUUID()));
      NeoForge.EVENT_BUS.addListener(e -> tick(e.getServer()));
      NeoForge.EVENT_BUS.addListener(e -> clear());
   }

   public static void applyStatus(LivingEntity caster, LivingEntity victim, JsonObject params, String moveId) {
      if (params != null && !params.isEmpty() && victim.level() instanceof ServerLevel level && RelicSwitch.on(level.getServer()) && victim.isAlive()) {
         boolean hasHideout = params.has("burn") || params.has("silence") || params.has("echo") || params.has("offBalance");
         if (hasHideout) {
            long now = level.getGameTime();
            HideoutFightRules.StatusState state = STATUSES.computeIfAbsent(victim.getUUID(), ignored -> new HideoutFightRules.StatusState());
            if (params.has("burn")) {
               int add = state.burnStacksToAdd(now, moveId, params.get("burn").getAsInt());
               if (add > 0) {
                  CloverMagnaCombat.applyBurnForQa(caster, victim, add);
               }
            }

            if (params.has("echo")) {
               state.applyEcho(now, params.get("echo").getAsInt());
            }

            if (params.has("silence")) {
               state.applySilence(now, params.get("silence").getAsInt());
            }

            if (params.has("offBalance")) {
               state.applyOffBalance(now, params.get("offBalance").getAsInt());
            }
         }
      }
   }

   public static boolean isSilenced(LivingEntity entity) {
      HideoutFightRules.StatusState st = STATUSES.get(entity.getUUID());
      return st != null && st.isSilenced(entity.level().getGameTime());
   }

   public static boolean isOffBalance(LivingEntity entity) {
      HideoutFightRules.StatusState st = STATUSES.get(entity.getUUID());
      return st != null && st.isOffBalance(entity.level().getGameTime());
   }

   public static boolean cannotCast(LivingEntity entity) {
      HideoutFightRules.StatusState st = STATUSES.get(entity.getUUID());
      return st != null && st.cannotCast(entity.level().getGameTime());
   }

   private static void tick(MinecraftServer server) {
      if (!ACTIVE.isEmpty() || !STATUSES.isEmpty()) {
         if (RelicSwitch.on(server)) {
            if (server.getTickCount() % 40 == 0 && !STATUSES.isEmpty()) {
               long overworldNow = server.overworld().getGameTime();
               STATUSES.values().removeIf(stx -> stx.isIdle(overworldNow));
            }

            if (!ACTIVE.isEmpty()) {
               Iterator<Entry<UUID, HideoutFightService.BossState>> it = ACTIVE.entrySet().iterator();

               while (it.hasNext()) {
                  HideoutFightService.BossState st = it.next().getValue();
                  if (st.level.getEntity(st.bossId) instanceof Mob boss && boss.isAlive()) {
                     st.adds.removeIf(id -> {
                        Entity e = st.level.getEntity(id);
                        return e == null || !e.isAlive();
                     });
                     PlaceDef place = hideoutPlace(st.placeId);
                     PlaceDef.Room bossRoom = place == null ? null : place.room(st.roomId).orElse(null);
                     if (st.runId == null) {
                        st.runId = runTagOf(boss);
                     }

                     if (st.runId != null && bossRoom != null) {
                        RelicRun run = RelicRunData.of(server).runs().get(st.runId).orElse(null);
                        if (run != null && run.running() && st.placeId.equals(run.dungeonId())) {
                           int here = guardArena(server, st, boss, place.bounds(), bossRoom.box(), run);
                           if (server.getTickCount() % 5 == 0) {
                              checkReset(st, boss, run.alive().size(), here);
                           }
                        }
                     }

                     double hpFrac = boss.getMaxHealth() <= 0.0F ? 1.0 : boss.getHealth() / boss.getMaxHealth();
                     HideoutFightRules.BossPhase currentPhase = HideoutFightRules.phaseForHealth(hpFrac);
                     if (currentPhase != st.phase) {
                        st.phase = currentPhase;
                        BlockClover.LOGGER
                           .debug(
                              "Hideout boss {} ({}) shifted to {} (music layer gain {})",
                              new Object[]{st.bossId, st.kitId, currentPhase, currentPhase.layerGain()}
                           );
                     }

                     boolean callOptionActive = boss instanceof CloverFighter cf
                        && cf.brain() instanceof McBrain brain
                        && ("call_moths".equals(brain.kit().option()) || "call_bats".equals(brain.kit().option()));
                     if (!st.addsSummoned && (callOptionActive || HideoutFightRules.shouldSummonAdds(hpFrac, false))) {
                        summonAdds(server, st, boss, bossRoom);
                     }
                  } else {
                     discardAdds(st);
                     it.remove();
                  }
               }
            }
         }
      }
   }

   private static int guardArena(MinecraftServer server, HideoutFightService.BossState st, Mob boss, PlaceDef.Box place, PlaceDef.Box box, RelicRun run) {
      HideoutFightRules.Arena arena = new HideoutFightRules.Arena(roomBounds(box), box.min().y() + 1, box.max().y() + 1);
      st.lastFloor.keySet().removeIf(idx -> !idx.equals(st.bossId) && !run.alive().contains(idx));
      guard(st, arena, boss);
      int here = 0;

      for (UUID id : run.alive()) {
         ServerPlayer player = server.getPlayerList().getPlayer(id);
         if (player == null
            || !player.isAlive()
            || player.isSpectator()
            || player.level() != st.level
            || !place.contains(player.getX(), player.getY(), player.getZ())) {
            st.lastFloor.remove(id);
         } else if (guard(st, arena, player)) {
            here++;
         }
      }

      return here;
   }

   private static HideoutFightRules.RoomBounds roomBounds(PlaceDef.Box box) {
      return new HideoutFightRules.RoomBounds(box.min().x(), box.max().x() + 1.0, box.min().z(), box.max().z() + 1.0);
   }

   private static boolean guard(HideoutFightService.BossState st, HideoutFightRules.Arena arena, LivingEntity actor) {
      UUID id = actor.getUUID();
      Vec3 last = st.lastFloor.get(id);
      HideoutFightRules.ArenaStep step = arena.step(id.equals(st.bossId) || last != null, actor.getX(), actor.getY(), actor.getZ());
      switch (step) {
         case APPROACH:
            return false;
         case REMEMBER:
            st.lastFloor.put(id, actor.position());
            break;
         case INSIDE:
            if (last == null) {
               st.lastFloor.put(id, center(arena));
            }
            break;
         case RECOVER:
            recover(st, arena, actor, last);
      }

      return true;
   }

   private static Vec3 center(HideoutFightRules.Arena arena) {
      HideoutFightRules.RoomBounds b = arena.bounds();
      return new Vec3((b.minX() + b.maxX()) / 2.0, arena.floorY(), (b.minZ() + b.maxZ()) / 2.0);
   }

   private static void recover(HideoutFightService.BossState st, HideoutFightRules.Arena arena, LivingEntity actor, @Nullable Vec3 last) {
      Vec3 at = last;
      if (last == null || !canLand(st.level, actor, last)) {
         at = fallback(st, arena, actor);
         if (at == null) {
            return;
         }
      }

      if (actor instanceof ServerPlayer player) {
         player.connection.teleport(new PositionMoveRotation(at, Vec3.ZERO, 0.0F, 0.0F), Set.of(Relative.Y_ROT, Relative.X_ROT));
      } else {
         actor.teleportTo(at.x, at.y, at.z);
      }

      actor.setDeltaMovement(Vec3.ZERO);
      actor.resetFallDistance();
      st.lastFloor.put(actor.getUUID(), at);
   }

   @Nullable
   private static Vec3 fallback(HideoutFightService.BossState st, HideoutFightRules.Arena arena, LivingEntity actor) {
      Vec3 middle = center(arena);
      Vec3 first = actor instanceof Mob ? st.spawnPos : middle;
      Vec3 second = actor instanceof Mob ? middle : st.spawnPos;

      for (Vec3 at : List.of(first, second, middle.add(3.0, 0.0, 0.0), middle.add(-3.0, 0.0, 0.0))) {
         if (canLand(st.level, actor, at)) {
            return at;
         }
      }

      return null;
   }

   private static boolean canLand(ServerLevel level, LivingEntity actor, Vec3 at) {
      BlockPos support = BlockPos.containing(at).below();
      AABB body = actor.getBoundingBox().move(at.subtract(actor.position()));
      AABB scan = body.inflate(1.000001);

      for (int cx = Mth.floor(scan.minX) >> 4; cx <= Mth.floor(scan.maxX) >> 4; cx++) {
         for (int cz = Mth.floor(scan.minZ) >> 4; cz <= Mth.floor(scan.maxZ) >> 4; cz++) {
            if (level.getChunkSource().getChunkNow(cx, cz) == null) {
               return false;
            }
         }
      }

      return level.getBlockState(support).isFaceSturdy(level, support, Direction.UP) && level.noCollision(actor, body);
   }

   private static void summonAdds(MinecraftServer server, HideoutFightService.BossState st, Mob boss, @Nullable PlaceDef.Room bossRoom) {
      st.addsSummoned = true;
      HideoutFightRules.RoomBounds bounds = bossRoom != null
         ? roomBounds(bossRoom.box())
         : new HideoutFightRules.RoomBounds(st.spawnPos.x - 10.0, st.spawnPos.x + 10.0, st.spawnPos.z - 10.0, st.spawnPos.z + 10.0);
      List<HideoutFightRules.Spot> spots = HideoutFightRules.addSpawnSpots(st.kitId, new HideoutFightRules.Spot(boss.getX(), boss.getZ()), bounds);
      String addKit = HideoutFightRules.addKitForBoss(st.kitId);
      Set<UUID> roster = runRoster(server, st);
      UUID claimOwner = st.owner != null ? st.owner : boss.getUUID();
      LivingEntity target = boss.getTarget() != null && boss.getTarget().isAlive() ? boss.getTarget() : null;

      for (HideoutFightRules.Spot spot : spots) {
         Vec3 at = new Vec3(spot.x(), st.spawnPos.y + 1.0, spot.z());
         Mob add = roster.isEmpty()
            ? FighterKits.spawnEncounter(st.level, addKit, st.fightLevel, at, boss.getYRot(), st.owner, "", (Component)null, false, target)
            : FightGroups.withRoster(
               claimOwner,
               roster,
               () -> FighterKits.spawnEncounter(st.level, addKit, st.fightLevel, at, boss.getYRot(), st.owner, "", (Component)null, false, target)
            );
         if (add != null) {
            add.addTag("blockclover_relic_actor");
            if (st.runId != null) {
               add.addTag("blockclover_relic_run:" + st.runId);
            }

            if ("echo_bat".equals(addKit)) {
               add.addTag("blockclover_relic_bat");
            }

            st.adds.add(add.getUUID());
         }
      }

      BlockClover.LOGGER.info("Hideout boss {} ({}) summoned {} {} adds", new Object[]{st.bossId, st.kitId, st.adds.size(), addKit});
   }

   private static void checkReset(HideoutFightService.BossState st, Mob boss, int aliveInRun, int aliveInRoom) {
      if (aliveInRoom > 0) {
         st.emptyTicks = 0;
      } else if (st.emptyTicks >= 0) {
         st.emptyTicks += 5;
         if (HideoutFightRules.shouldReset(aliveInRun, aliveInRoom, st.emptyTicks)) {
            HideoutFightRules.ResetState reset = HideoutFightRules.resetState(new HideoutFightRules.Spot(st.spawnPos.x, st.spawnPos.z));
            if (reset.despawnAdds()) {
               discardAdds(st);
            }

            if (reset.addsReset()) {
               st.addsSummoned = false;
            }

            st.emptyTicks = -1;
            st.phase = reset.phase();
            st.lastFloor.clear();
            FighterKits.interruptAttack(boss);
            CloverCastService.cancel(boss);
            Tells.drop(boss);
            boss.setPos(reset.home().x(), st.spawnPos.y, reset.home().z());
            boss.setHealth((float)(boss.getMaxHealth() * reset.healthFraction()));
            if (boss instanceof CloverFighter cf && cf.brain() instanceof McBrain brain) {
               FighterDef fresh = FighterDefs.get().kit(st.kitId);
               if (fresh != null) {
                  brain.kit().reload(fresh);
               }

               brain.stop();
            }

            BlockClover.LOGGER.info("Hideout boss {} ({}) reset cleanly to Phase 1 at boss_spawn (run {})", new Object[]{st.bossId, st.kitId, st.runId});
         }
      }
   }

   private static Set<UUID> runRoster(MinecraftServer server, HideoutFightService.BossState st) {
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

   private static void discardAdds(HideoutFightService.BossState st) {
      for (UUID id : List.copyOf(st.adds)) {
         Entity e = st.level.getEntity(id);
         if (e != null) {
            e.discard();
         }
      }

      st.adds.clear();
   }

   @Nullable
   private static PlaceDef hideoutPlace(String placeId) {
      PlaceDefs places = RelicData.places();
      return places == null ? null : places.places().get(placeId);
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

   public static Set<UUID> qaAdds(UUID bossId) {
      HideoutFightService.BossState st = ACTIVE.get(bossId);
      return st == null ? Set.of() : Set.copyOf(st.adds);
   }

   public static boolean qaAddsSummoned(UUID bossId) {
      HideoutFightService.BossState st = ACTIVE.get(bossId);
      return st != null && st.addsSummoned;
   }

   @Nullable
   public static HideoutFightRules.BossPhase qaPhase(UUID bossId) {
      HideoutFightService.BossState st = ACTIVE.get(bossId);
      return st == null ? null : st.phase;
   }

   public static void clear() {
      ACTIVE.clear();
      STATUSES.clear();
   }

   private static final class BossState {
      final ServerLevel level;
      final UUID bossId;
      final String kitId;
      final String placeId;
      final String roomId;
      final int fightLevel;
      @Nullable
      final UUID owner;
      @Nullable
      String runId;
      final Vec3 spawnPos;
      final Set<UUID> adds = new HashSet<>();
      final Map<UUID, Vec3> lastFloor = new HashMap<>();
      HideoutFightRules.BossPhase phase = HideoutFightRules.BossPhase.PHASE_1;
      boolean addsSummoned;
      int emptyTicks;

      BossState(ServerLevel level, UUID bossId, String kitId, int fightLevel, @Nullable UUID owner, Vec3 spawnPos) {
         this.level = level;
         this.bossId = bossId;
         this.kitId = kitId;
         this.placeId = HideoutFightRules.placeForBoss(kitId);
         this.roomId = HideoutFightRules.roomForBoss(kitId);
         this.fightLevel = fightLevel;
         this.owner = owner;
         this.spawnPos = spawnPos;
      }
   }
}
