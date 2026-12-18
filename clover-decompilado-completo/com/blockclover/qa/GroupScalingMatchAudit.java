package com.blockclover.qa;

import com.blockclover.BlockClover;
import com.blockclover.aim.SpellClip;
import com.blockclover.combat.Combat;
import com.blockclover.combat.FighterKits;
import com.blockclover.combat.HitStun;
import com.blockclover.combat.Strike;
import com.blockclover.combat.ai.McBrain;
import com.blockclover.npc.CloverPerson;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.scaling.GroupScaling;
import com.blockclover.scaling.PartyLevel;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.Stat;
import com.blockclover.worldevent.EventBattle;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.ServerTickRateManager;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Entity.RemovalReason;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeInstance.Packed;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post;

final class GroupScalingMatchAudit implements AutoCloseable {
   private static final List<GroupScalingMatchAudit.Match> MATCHES = List.of(
      new GroupScalingMatchAudit.Match("boar", 2), new GroupScalingMatchAudit.Match("bandit_leader", 8), new GroupScalingMatchAudit.Match("temple_keeper", 13)
   );
   private static final Vec3 CENTER = new Vec3(24.5, 80.0, 72.5);
   private static final Vec3 EVENT_SITE = CENTER.add(48.0, 0.0, 0.0);
   private static final int[] BLOWS = new int[]{4, 4, 4, 5, 6};
   private final List<Map<String, Object>> results = new ArrayList<>();
   private final List<String> failures = new ArrayList<>();
   private final Set<UUID> dead = new HashSet<>();
   private final int[] swings = new int[8];
   private final int[] landed = new int[8];
   private final double[] damage = new double[8];
   private final double[] received = new double[8];
   private final int[] pursued = new int[8];
   private List<UUID> slots = List.of();
   private UUID lastTarget;
   private int switches;
   private GroupScalingPeers peers;
   private ServerLevel world;
   private float oldTickRate;
   private Mob enemy;
   private long started;
   private double peakHealthFactor;
   private int peakParticipants;
   private int mentorLevel;
   private int phase;
   private EventBattle raid;
   private CloverPerson rider;
   private GroupScaling.Encounter flightEncounter;
   private double flightHealthFraction;
   private long raidStart;
   private final Map<String, Object> flightResult = new LinkedHashMap<>();
   private final Map<String, Object> hazard = new LinkedHashMap<>();

   boolean tick(ServerLevel level, ServerPlayer owner, ServerPlayer helper) {
      if (this.world == null) {
         this.world = level;
         ServerTickRateManager clock = level.getServer().tickRateManager();
         this.oldTickRate = clock.tickrate();
         clock.setTickRate(80.0F);

         for (int x = -12; x <= 12; x++) {
            for (int z = -12; z <= 12; z++) {
               BlockPos floor = BlockPos.containing(CENTER).offset(x, -1, z);
               level.setBlockAndUpdate(floor, Blocks.STONE.defaultBlockState());
               if (Math.abs(x) == 12 || Math.abs(z) == 12) {
                  level.setBlockAndUpdate(floor.above(), Blocks.OAK_FENCE.defaultBlockState());
               }
            }
         }

         this.peers = GroupScalingPeers.open(level, 6);
      }

      this.peers.tick();
      ArrayList<ServerPlayer> players = new ArrayList<>();
      players.add(owner);
      players.add(helper);
      players.addAll(this.peers.players());
      if (players.size() != 8) {
         throw new IllegalStateException("Expected eight connected QA players, got " + players.size());
      } else {
         if (this.enemy == null) {
            boolean respawned = false;

            for (ServerPlayer player : players) {
               if (player.isDeadOrDying()) {
                  ServerPlayer reborn = level.getServer().getPlayerList().respawn(player, false, RemovalReason.KILLED);
                  reborn.connection.player = reborn;
                  reborn.removeData(CloverAttachments.HAGE_RESPAWN_PENDING);
                  reborn.connection.resetPosition();
                  this.place(reborn, CENTER.add(0.0, 0.0, -2.0));
                  respawned = true;
               }
            }

            if (respawned) {
               return false;
            }

            if (this.phase == MATCHES.size() * 8) {
               return this.checkFlight(players);
            }

            this.begin(players);
         }

         long elapsed = level.getGameTime() - this.started;
         GroupScalingMatchAudit.Match match = MATCHES.get(this.phase / 8);
         int size = this.phase % 8 + 1;
         UUID target = FighterKits.targetId(this.enemy);
         int focus = target == null ? -1 : this.slots.indexOf(target);
         if (focus >= 0) {
            this.pursued[focus]++;
            if (this.lastTarget != null && !target.equals(this.lastTarget)) {
               this.switches++;
            }

            this.lastTarget = target;
         }

         for (int i = 0; i < size && this.enemy.isAlive(); i++) {
            int slot = (int)((i + elapsed / 14L) % size);
            ServerPlayer playerx = players.get(slot);
            if (!playerx.isAlive()) {
               this.dead.add(playerx.getUUID());
            } else {
               if ((elapsed + slot) % 5L == 0L) {
                  this.approach(playerx, slot, size);
               }

               if ((elapsed + 3 * slot) % 14L == 0L
                  && HitStun.canAct(playerx)
                  && playerx.distanceToSqr(this.enemy) <= 9.0
                  && SpellClip.sees(playerx, this.enemy)) {
                  double before = this.fraction();
                  double probe = BLOWS[this.swings[slot]++ % BLOWS.length] * (slot == 1 ? 4.2 : 1.0);
                  Combat.strike(playerx, this.enemy, Strike.hand(probe, 1, 0.0));
                  double loss = Math.max(0.0, before - this.fraction());
                  if (loss > 0.0) {
                     this.landed[slot]++;
                     this.damage[slot] = this.damage[slot] + loss;
                  }
               }
            }
         }

         if (this.enemy.isAlive() && (elapsed < 28L || elapsed % 10L == 0L)) {
            this.peakHealthFactor = Math.max(this.peakHealthFactor, GroupScaling.forNpc(this.enemy).health());
            this.peakParticipants = Math.max(this.peakParticipants, GroupScaling.participants(this.enemy).size());
            if (size > 1 && players.get(1).isAlive()) {
               this.mentorLevel = Math.min(this.mentorLevel, PartyLevel.effective(players.get(1)));
            }
         }

         if (!this.enemy.isAlive() || this.dead.size() == size || elapsed >= 3000L || this.enemy.getY() < CENTER.y - 3.0) {
            this.finish(match, size, elapsed);
         }

         return false;
      }
   }

   private void begin(List<ServerPlayer> players) {
      GroupScalingMatchAudit.Match match = MATCHES.get(this.phase / 8);
      int size = this.phase % 8 + 1;
      this.dead.clear();
      Arrays.fill(this.damage, 0.0);
      Arrays.fill(this.swings, 0);
      Arrays.fill(this.landed, 0);
      Arrays.fill(this.received, 0.0);
      Arrays.fill(this.pursued, 0);
      this.slots = players.subList(0, size).stream().<UUID>map(Entity::getUUID).toList();
      this.lastTarget = null;
      this.switches = 0;
      this.peakHealthFactor = 1.0;
      this.peakParticipants = 0;
      this.mentorLevel = 40;

      for (int slot = 0; slot < players.size(); slot++) {
         ServerPlayer player = players.get(slot);
         player.setGameMode(slot < size ? GameType.SURVIVAL : GameType.SPECTATOR);
         if (slot < size) {
            int level = slot == 1 ? 40 : match.level;
            CloverStats.setRace(player, "human", "commoner");
            CloverStats.setLevel(player, level);
            CloverStats.resetPoints(player);
            CloverStats.train(player, Stat.BODY, (level - 1) / 2);
            player.setHealth(player.getMaxHealth());
            player.getFoodData().setFoodLevel(20);
            this.place(player, CENTER.add(offset(slot, size, 2.1)));
         } else {
            this.place(player, CENTER.add(0.0, 5.0, 40.0));
         }
      }

      this.enemy = FighterKits.spawnEncounter(this.world, match.kit, match.level, CENTER, 0.0F, null, "", null, false, (LivingEntity)players.getFirst());
      if (this.enemy == null) {
         throw new IllegalStateException("Native match could not spawn " + match.kit);
      } else {
         this.started = this.world.getGameTime();
      }
   }

   private void approach(ServerPlayer player, int slot, int size) {
      Vec3 wanted = this.enemy.position().add(offset(slot, size, 1.8));
      Vec3 step = wanted.subtract(player.position()).multiply(1.0, 0.0, 1.0);
      if (!(step.horizontalDistance() <= 0.8) || !(Math.abs(player.getY() - CENTER.y) < 1.5)) {
         Vec3 at = player.position().add(step.scale(Math.min(1.0, 1.2 / Math.max(0.01, step.horizontalDistance()))));
         this.place(player, new Vec3(Math.clamp(at.x, CENTER.x - 10.0, CENTER.x + 10.0), CENTER.y, Math.clamp(at.z, CENTER.z - 10.0, CENTER.z + 10.0)));
      }
   }

   private static Vec3 offset(int slot, int size, double radius) {
      double angle = slot * Math.PI * 2.0 / size;
      return new Vec3(radius * Math.cos(angle), 0.0, radius * Math.sin(angle));
   }

   private void place(ServerPlayer player, Vec3 pos) {
      player.removeData(CloverAttachments.HAGE_RESPAWN_PENDING);
      player.teleportTo(this.world, pos.x, pos.y, pos.z, Set.of(), player.getYRot(), 0.0F, true);
      player.connection.resetPosition();
      player.connection.markClientLoaded();
   }

   private double fraction() {
      return this.enemy.isAlive() ? (double)this.enemy.getHealth() / this.enemy.getMaxHealth() : 0.0;
   }

   void damaged(Post event) {
      if (this.enemy != null && event.getSource().getEntity() == this.enemy && event.getEntity() instanceof ServerPlayer player) {
         int slot = this.slots.indexOf(player.getUUID());
         if (slot >= 0) {
            this.received[slot] = this.received[slot] + event.getHealthDamage();
         }
      }
   }

   private void finish(GroupScalingMatchAudit.Match match, int size, long elapsed) {
      this.peakParticipants = Math.max(this.peakParticipants, GroupScaling.participants(this.enemy).size());
      boolean won = this.enemy.getHealth() <= 0.0F;
      boolean wipe = this.dead.size() == size;
      double total = Arrays.stream(this.damage).sum();
      List<Double> shares = new ArrayList<>();

      for (int i = 0; i < size; i++) {
         shares.add(total > 0.0 ? this.damage[i] / total : 0.0);
      }

      Map<String, Object> row = new LinkedHashMap<>();
      row.put("kit", match.kit);
      row.put("level", match.level);
      row.put("players", size);
      row.put("result", won ? "victory" : (wipe ? "wipe" : "incomplete"));
      row.put("elapsedTicks", elapsed);
      if (won) {
         row.put("timeToWinSeconds", elapsed / 20.0);
      }

      row.put("deaths", this.dead.size());
      row.put("damageShares", shares);
      row.put("submittedSwings", Arrays.copyOf(this.swings, size));
      row.put("landedSwings", Arrays.copyOf(this.landed, size));
      row.put("damageTakenHp", Arrays.copyOf(this.received, size));
      row.put("ticksPursued", Arrays.copyOf(this.pursued, size));
      row.put("targetSwitches", this.switches);
      row.put("landedHealthFraction", total);
      row.put("peakHealthMultiplier", this.peakHealthFactor);
      row.put("peakParticipantCount", this.peakParticipants);
      if (size > 1) {
         row.put("minimumMentorLevel", this.mentorLevel);
      }

      this.results.add(row);
      if (!won && !wipe || total <= 0.0 || this.peakParticipants != size || size > 1 && this.mentorLevel != match.level + 1) {
         this.failures.add("Native match " + row);
      }

      BlockClover.LOGGER
         .info(
            "Group scaling match {}/24: {} L{} roster {}/{}, {}, {} ticks, {} deaths, landed {}, shares {}",
            new Object[]{
               this.phase + 1,
               match.kit,
               match.level,
               this.peakParticipants,
               size,
               row.get("result"),
               elapsed,
               this.dead.size(),
               Arrays.toString(Arrays.copyOf(this.landed, size)),
               shares
            }
         );
      this.enemy.discard();
      this.enemy = null;
      this.phase++;
   }

   List<Map<String, Object>> results() {
      return List.copyOf(this.results);
   }

   List<String> failures() {
      return List.copyOf(this.failures);
   }

   Map<String, Object> flightResult() {
      return Map.copyOf(this.flightResult);
   }

   Map<String, Object> loopbackResult() {
      return Map.of("connections", this.peers.players().size(), "receivedBytes", this.peers.receivedBytes());
   }

   Map<String, Object> hazardResult() {
      return Map.copyOf(this.hazard);
   }

   private boolean checkFlight(List<ServerPlayer> players) {
      List<ServerPlayer> volunteers = players.subList(0, 2);
      if (this.raid == null) {
         for (int x = -18; x <= 18; x++) {
            for (int z = -18; z <= 18; z++) {
               this.world.setBlockAndUpdate(BlockPos.containing(EVENT_SITE).offset(x, -1, z), Blocks.STONE.defaultBlockState());
            }
         }

         for (int i = 0; i < players.size(); i++) {
            ServerPlayer player = players.get(i);
            player.setGameMode(i < 2 ? GameType.SURVIVAL : GameType.SPECTATOR);
            if (i < 2) {
               CloverStats.setLevel(player, 8);
               this.place(player, EVENT_SITE.add(i == 0 ? 2.0 : -2.0, 0.0, 0.0));
            }
         }

         this.checkEnvironmentalDamage(volunteers.getFirst());
         this.raid = new EventBattle(this.world, new UUID(42L, 17L), "witch_raid", EVENT_SITE);
         this.raidStart = this.world.getGameTime();
      }

      volunteers.forEach(p -> p.setHealth(p.getMaxHealth()));
      this.raid.tick(volunteers);
      if (this.rider == null) {
         for (Mob actor : this.raid.actors()) {
            if (actor instanceof CloverPerson witch && (witch.witchLane() & 1) == 1 && witch.brain() != null && !(witch.brain() instanceof McBrain)) {
               GroupScaling.Scale scale = GroupScaling.forNpc(witch);
               if (!(scale.health() <= 1.0) && GroupScaling.participants(witch).size() == 2) {
                  this.rider = witch;
                  this.flightEncounter = witch.brain().scaling();
                  witch.setHealth(witch.getMaxHealth() / 2.0F);
                  this.flightHealthFraction = (double)witch.getHealth() / witch.getMaxHealth();
                  this.flightResult.put("airborneHealthMultiplier", scale.health());
                  this.flightResult.put("airborneDamageMultiplier", GroupScaling.damageMultiplier(witch, (LivingEntity)players.getFirst()));
                  break;
               }
            }
         }
      } else if (this.rider.brain() instanceof McBrain foot) {
         GroupScaling.Scale scale = GroupScaling.forNpc(this.rider);
         double fraction = (double)this.rider.getHealth() / this.rider.getMaxHealth();
         this.flightResult.put("sameEncounter", foot.scaling() == this.flightEncounter);
         this.flightResult.put("groundHealthMultiplier", scale.health());
         this.flightResult.put("groundParticipants", GroupScaling.participants(this.rider).size());
         this.flightResult.put("healthFractionBefore", this.flightHealthFraction);
         this.flightResult.put("healthFractionAfter", fraction);
         if (foot.scaling() != this.flightEncounter
            || scale.health() <= 1.0
            || GroupScaling.participants(this.rider).size() != 2
            || Math.abs(fraction - this.flightHealthFraction) > 1.0E-5) {
            this.failures.add("Flight handoff " + this.flightResult);
         }

         return true;
      }

      if (this.world.getGameTime() - this.raidStart > 1000L) {
         this.failures.add("No airborne to ground handoff within 1000 ticks, actors " + this.raid.actors().size() + ", " + this.flightResult);
         return true;
      } else {
         return false;
      }
   }

   private void checkEnvironmentalDamage(ServerPlayer owner) {
      Mob body = FighterKits.spawnEncounter(this.world, "boar", 8, EVENT_SITE, 0.0F, null, "", null, false, null);
      if (body == null) {
         throw new IllegalStateException("Could not spawn health-cap fixture");
      } else {
         try {
            body.setNoAi(true);
            AttributeInstance hp = body.getAttribute(Attributes.MAX_HEALTH);
            if (hp == null) {
               throw new IllegalStateException("Boar has no health attribute");
            }

            hp.addPermanentModifier(new AttributeModifier(BlockClover.id("qa_independent_health"), 900.0 - hp.getValue(), Operation.ADD_VALUE));
            body.setHealth(body.getMaxHealth());
            float soloBefore = body.getHealth();
            body.hurtServer(this.world, this.world.damageSources().generic(), 90.0F);
            double soloDamage = soloBefore - body.getHealth();
            body.invulnerableTime = 0;
            if (!FighterKits.engage(body, owner)) {
               throw new IllegalStateException("Could not engage the capped health fixture");
            }

            double expected = 900.0 * GroupScaling.forNpc(body).health();
            float before = body.getHealth();
            body.invulnerableTime = 0;
            body.hurtServer(this.world, this.world.damageSources().generic(), 90.0F);
            double loss = before - body.getHealth();
            double reloadedLoss = this.checkPackedHealth(hp.pack(), body.getHealth());
            body.invulnerableTime = 0;
            body.hurtServer(this.world, this.world.damageSources().genericKill(), Float.MAX_VALUE);
            this.hazard.put("soloDamage", soloDamage);
            this.hazard.put("effectiveGroupMax", expected);
            this.hazard.put("displayedGroupMax", body.getMaxHealth());
            this.hazard.put("scaledDamage", loss);
            this.hazard.put("scaledDamageAfterReattach", reloadedLoss);
            this.hazard.put("killBypass", body.isDeadOrDying());
            if (Math.abs(soloDamage - 90.0) > 0.01
               || expected <= 1024.0
               || body.getMaxHealth() != 1024.0F
               || Math.abs(loss - 92160.0 / expected) > 0.01
               || Math.abs(reloadedLoss - loss) > 0.01
               || !body.isDeadOrDying()) {
               this.failures.add("Environmental damage on capped health: " + this.hazard);
            }
         } finally {
            body.discard();
         }
      }
   }

   private double checkPackedHealth(Packed saved, float savedHealth) {
      Mob copy = FighterKits.spawn(this.world, "boar", EVENT_SITE.add(3.0, 0.0, 0.0), 0.0F);
      if (copy == null) {
         throw new IllegalStateException("Could not spawn saved-health fixture");
      } else {
         double var5;
         try {
            AttributeInstance hp = copy.getAttribute(Attributes.MAX_HEALTH);
            if (hp == null) {
               throw new IllegalStateException("Missing saved maximum-health attribute");
            }

            hp.apply(saved);
            copy.setHealth(savedHealth);
            if (!FighterKits.attach(copy, "boar", 8, null, "", null, false)) {
               throw new IllegalStateException("Could not restore kit");
            }

            copy.setHealth(Math.min(savedHealth, copy.getMaxHealth()));
            this.hazard.put("restoredDisplayMax", copy.getMaxHealth());
            if (copy.getMaxHealth() != 1024.0F || copy.getHealth() != savedHealth) {
               this.failures.add("Saved NPC health changed on restore");
            }

            copy.hurtServer(this.world, this.world.damageSources().generic(), 90.0F);
            var5 = savedHealth - copy.getHealth();
         } finally {
            copy.discard();
         }

         return var5;
      }
   }

   @Override
   public void close() {
      if (this.raid != null) {
         this.raid.close();
      }

      this.raid = null;
      if (this.enemy != null) {
         this.enemy.discard();
      }

      this.enemy = null;
      if (this.world != null) {
         this.world.getServer().tickRateManager().setTickRate(this.oldTickRate);
      }

      this.world = null;
      if (this.peers != null) {
         this.peers.close();
      }

      this.peers = null;
   }

   private record Match(String kit, int level) {
   }
}
