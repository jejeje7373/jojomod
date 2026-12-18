package com.blockclover.qa;

import com.blockclover.BlockClover;
import com.blockclover.combat.Combat;
import com.blockclover.combat.FighterKits;
import com.blockclover.combat.HitStun;
import com.blockclover.combat.Strike;
import com.blockclover.encounter.FightGroups;
import com.blockclover.encounter.FightScopeQa;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverNoelleKit;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
import com.blockclover.worldevent.EventBattle;
import com.google.gson.GsonBuilder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;

final class WildMobPvpAudit {
   private static final int X = 160;
   private static final int Z = 176;
   private static final int PAD_Y = 200;
   private static final int BITES = 6;
   private static final int PERIOD = 20;
   private static final Strike HAND = new Strike(1.0F, -1, 0.0, Strike.Kind.HAND, 0.0, null);
   private final List<Map<String, Object>> steps = new ArrayList<>();
   private final List<String> failures = new ArrayList<>();
   private GroupScalingPeers peers;
   private ServerLevel level;
   private ServerPlayer a;
   private ServerPlayer b;
   private Mob zombie;
   private int age;
   private int castsStarted;
   private boolean done;
   private Mob bandit;
   private Mob boss;
   private EventBattle battle;
   private int eventDoneAt = -1;
   private Mob questMob;

   static void register() {
      WildMobPvpAudit audit = new WildMobPvpAudit();
      NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, Post.class, e -> {
         if (!audit.done) {
            try {
               audit.tick(e.getServer());
            } catch (AssertionError | Exception var3) {
               BlockClover.LOGGER.error("Wild mob PvP audit", var3);
               audit.finish(e.getServer(), var3.toString());
            }
         }
      });
   }

   private void tick(MinecraftServer server) {
      if (this.peers == null) {
         this.stage(server);
      } else {
         this.peers.tick();
         if (++this.age > 3000) {
            throw new IllegalStateException("Timed out at age " + this.age);
         } else if (this.age >= 100 && this.level.isPositionEntityTicking(BlockPos.containing(this.a.position()))) {
            int t = this.age - 100;
            if (this.a.isAlive() && this.b.isAlive()) {
               int biteEnd = 140;
               if (t == 0) {
                  this.step1();
               } else if (t >= 20 && t < biteEnd) {
                  this.step3(t - 20);
               } else if (t == biteEnd + 40) {
                  this.step4();
               } else if (t == biteEnd + 60) {
                  this.step5Stage();
               } else if (t == biteEnd + 65) {
                  this.step5();
               } else if (t == biteEnd + 70) {
                  this.caseBanditStage();
               } else if (t == biteEnd + 75) {
                  this.caseBandit();
               } else if (t > biteEnd + 80 && this.eventDoneAt < 0) {
                  if (!this.caseEvent(t - biteEnd - 80)) {
                     this.eventDoneAt = t;
                  }
               } else if (this.eventDoneAt >= 0 && t == this.eventDoneAt + 5) {
                  this.caseBossStage();
               } else if (this.eventDoneAt >= 0 && t == this.eventDoneAt + 45) {
                  this.caseBoss();
                  this.finish(server, null);
               }
            } else {
               throw new IllegalStateException("a test player died at t=" + t);
            }
         }
      }
   }

   private void caseBanditStage() {
      this.bandit = FighterKits.spawnEncounter(this.level, "bandit", 5, this.b.position().add(0.0, 0.0, -1.6), 0.0F, this.b.getUUID(), "", null, false, this.b);
      if (this.bandit == null) {
         throw new IllegalStateException("bandit kit did not spawn");
      } else {
         FightGroups.claim(this.bandit, this.b);
         this.bandit.setNoAi(true);
         this.bandit.setTarget(this.b);
      }
   }

   private void caseBandit() {
      this.heal();
      Map<String, Object> row = this.row("b_bandit_claimed_to_b", 0);
      row.put("b_to_bandit", this.strike(this.b, this.bandit, HAND));
      this.pvpBothWays(row, "b");
      row.put("a_to_bandit", this.strike(this.a, this.bandit, HAND));
      this.steps.add(row);
      this.bandit.discard();
   }

   private boolean caseEvent(int t) {
      if (this.battle == null) {
         this.battle = new EventBattle(this.level, new UUID(1464421444L, 1L), "hold_point", this.b.position());
      }

      this.battle.tick(this.peers.players());
      this.battle.actors().forEach(m -> m.setNoAi(true));
      if (this.battle.actors().isEmpty()) {
         if (t > 900) {
            throw new IllegalStateException("hold_point spawned no fighter");
         } else {
            return true;
         }
      } else {
         Mob actor = this.battle.actors().getFirst();
         this.heal();
         Map<String, Object> row = this.row("c_world_event_fighter", 0);
         row.put("event_fighter_public", FightGroups.isPublic(actor));
         row.put("b_to_event_fighter", this.strike(this.b, actor, HAND));
         this.pvpBothWays(row, "c");
         this.steps.add(row);
         this.battle.close();
         this.battle = null;
         return false;
      }
   }

   private void caseBossStage() {
      this.boss = this.spawn(this.b.position().add(0.0, 0.0, -2.0));
      FightGroups.claimBoss(this.boss, this.b);
   }

   private void caseBoss() {
      this.heal();
      Map<String, Object> row = this.row("d_private_boss_arena", 0);
      row.put("b_in_private_arena", FightGroups.inPrivateArena(this.b));
      row.put("a_to_boss", this.strike(this.a, this.boss, HAND));
      row.put("b_to_boss", this.strike(this.b, this.boss, HAND));
      row.put("a_to_b", this.strike(this.a, this.b, HAND));
      row.put("b_to_a", this.strike(this.b, this.a, HAND));
      row.putAll(this.states());
      row.put("design_stranger_kept_out", !landed(row, "a_to_boss") && !landed(row, "a_to_b") && !landed(row, "b_to_a"));
      this.steps.add(row);
      this.boss.discard();
   }

   private void pvpBothWays(Map<String, Object> row, String label) {
      row.put("a_to_b", this.strike(this.a, this.b, HAND));
      row.put("b_to_a", this.strike(this.b, this.a, HAND));
      row.putAll(this.states());
      if (!landed(row, "a_to_b") || !landed(row, "b_to_a")) {
         this.failures.add("case " + label + ": PvP did not land both ways, refused_by=" + ((Map)row.get("scope")).get("refused_by"));
      }
   }

   private void stage(MinecraftServer server) {
      this.level = server.overworld();
      this.level.getGameRules().set(GameRules.SPAWN_MOBS, false, server);
      this.level.getGameRules().set(GameRules.NATURAL_HEALTH_REGENERATION, false, server);
      this.level.getGameRules().set(GameRules.PVP, true, server);
      this.level.getGameRules().set(GameRules.ADVANCE_TIME, false, server);
      server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "time set midnight");
      int y = 201;

      for (int x = 136; x <= 184; x++) {
         for (int z = 152; z <= 200; z++) {
            this.level.setBlockAndUpdate(new BlockPos(x, 200, z), Blocks.STONE.defaultBlockState());

            for (int h = 1; h <= 4; h++) {
               this.level.setBlockAndUpdate(new BlockPos(x, 200 + h, z), Blocks.AIR.defaultBlockState());
            }
         }
      }

      this.peers = GroupScalingPeers.open(this.level, 2);
      this.a = this.peers.players().get(0);
      this.b = this.peers.players().get(1);
      this.place(this.a, new Vec3(158.0, y, 176.5), -90.0F);
      this.place(this.b, new Vec3(160.5, y, 176.5), -90.0F);
      this.b.setXRot(-35.0F);
      CloverPlayerGrimoire.bind(this.b, CloverGrimoires.book("noelle"));
      this.zombie = this.spawn(new Vec3(160.5, y, 177.7));
   }

   private void place(ServerPlayer p, Vec3 at, float yaw) {
      p.setGameMode(GameType.SURVIVAL);
      CloverStats.setLevel(p, 10);
      p.teleportTo(this.level, at.x, at.y, at.z, Set.of(), yaw, 0.0F, true);
      p.setYHeadRot(yaw);
      p.connection.resetPosition();
      p.connection.markClientLoaded();
      this.level.getChunkSource().chunkMap.move(p);
   }

   private Mob spawn(Vec3 at) {
      Mob mob = Objects.requireNonNull((Zombie)EntityTypes.ZOMBIE.create(this.level, EntitySpawnReason.COMMAND));
      mob.snapTo(at, 0.0F, 0.0F);
      mob.setNoAi(true);
      mob.setPersistenceRequired();
      this.level.addFreshEntity(mob);
      return mob;
   }

   private void step1() {
      this.heal();
      Map<String, Object> row = this.row("1_before_bite", 0);
      row.put("a_to_b", this.strike(this.a, this.b, HAND));
      row.put("b_to_a", this.strike(this.b, this.a, HAND));
      row.putAll(this.states());
      if (!landed(row, "a_to_b") || !landed(row, "b_to_a")) {
         this.failures.add("step 1: a PvP hand strike missed before any bite");
      }

      this.steps.add(row);
   }

   private void step3(int t) {
      int bite = t / 20;
      int phase = t % 20;
      if (phase == 0) {
         this.heal();
         Map<String, Object> row = this.row("2_zombie_bite", bite);
         boolean castBefore = CloverCastService.casting(this.b) != null;
         float hp = this.b.getHealth();
         row.put("zombie_alive", this.zombie.isAlive());
         row.put("zombie_hp", this.zombie.getHealth());
         if (!this.zombie.isAlive()) {
            this.failures.add("bite " + bite + ": the zombie is dead, so its bite is not a real one");
         }

         row.put("bite_hit", this.zombie.doHurtTarget(this.level, this.b));
         row.put("b_hp_before", hp);
         row.put("b_hp_after", this.b.getHealth());
         row.put("b_cast_running_before", castBefore);
         row.put("b_cast_dropped_by_bite", castBefore && CloverCastService.casting(this.b) == null);
         row.putAll(this.states());
         if (!(Boolean)row.get("bite_hit") || this.b.getHealth() >= hp) {
            this.failures.add("bite " + bite + ": the zombie's bite did not land");
         }

         if (!HitStun.canAct(this.b)) {
            this.failures.add("bite " + bite + ": B cannot act after a wild bite");
         }

         if ((Boolean)row.get("b_cast_dropped_by_bite")) {
            this.failures.add("bite " + bite + ": the bite dropped B's cast");
         }

         this.steps.add(row);
      } else if (phase == 1 || phase == 5 || phase == 10 || phase == 15) {
         Map<String, Object> rowx = this.row("3_pvp_after_bite", bite);
         rowx.put("ticks_after_bite", phase);
         rowx.put("a_to_b", this.strike(this.a, this.b, HAND));
         if (phase == 1) {
            rowx.put("b_to_a", this.strike(this.b, this.a, HAND));
            CloverMana.set(this.b, CloverMana.max(this.b));
            boolean ready = CloverNoelleKit.cooldownLeft(this.b, "noelle_sea_dragons_waterball", 0.0F) <= 0.0F && CloverCastService.casting(this.b) == null;
            rowx.put("b_cast_ready", ready);
            if (ready) {
               boolean started = CloverCastService.tryCastSkillMove(this.b, CloverGrimoires.book("noelle"), "noelle_sea_dragons_waterball");
               rowx.put("b_cast_started", started);
               if (started) {
                  this.castsStarted++;
               }

               if (!started) {
                  this.failures.add("bite " + bite + ": B's ready Waterball did not start");
               }
            }
         }

         rowx.putAll(this.states());
         if (!landed(rowx, "a_to_b")) {
            this.failures.add("bite " + bite + " +" + phase + ": A->B hand strike missed");
         }

         if (rowx.containsKey("b_to_a") && !landed(rowx, "b_to_a")) {
            this.failures.add("bite " + bite + " +" + phase + ": B->A hand strike missed");
         }

         if (!HitStun.canAct(this.b)) {
            this.failures.add("bite " + bite + " +" + phase + ": B cannot act");
         }

         this.steps.add(rowx);
      }
   }

   private void step4() {
      if (this.castsStarted == 0) {
         this.failures.add("step 3: B started no Waterball during the bites");
      }

      this.heal();
      Mob fighter = this.spawn(this.b.position().add(0.0, 0.0, -1.2));
      Combat.claim(fighter, "road_mage_fire", 5, null);
      Map<String, Object> row = this.row("4_fighter_strike_control", 0);
      row.put("fighter_to_b", this.strike(fighter, this.b, new Strike(2.0F, 12, 0.0, Strike.Kind.HAND, 0.0, fighter.position())));
      row.putAll(this.states());
      if (!landed(row, "fighter_to_b") || HitStun.canAct(this.b) || !HitStun.isStunned(this.b)) {
         this.failures.add("step 4: the claimed fighter's strike did not stun B");
      }

      this.steps.add(row);
      fighter.discard();
   }

   private void step5Stage() {
      this.questMob = this.spawn(this.b.position().add(0.0, 0.0, -1.5));
      FightGroups.claim(this.questMob, this.b);
   }

   private void step5() {
      this.heal();
      Map<String, Object> row = this.row("5_private_fight", 0);
      row.put("b_to_quest_mob", this.strike(this.b, this.questMob, HAND));
      row.put("a_to_quest_mob", this.strike(this.a, this.questMob, HAND));
      row.put("a_to_b_while_b_fights", this.strike(this.a, this.b, HAND));
      row.put("b_to_a_while_b_fights", this.strike(this.b, this.a, HAND));
      row.put("a_can_interact_quest_mob", FightGroups.canInteract(this.a, this.questMob));
      row.put("a_can_interact_b", FightGroups.canInteract(this.a, this.b));
      row.putAll(this.states());
      row.put("design_stranger_kept_out", !landed(row, "a_to_quest_mob") && landed(row, "b_to_quest_mob"));
      this.steps.add(row);
      this.questMob.discard();
   }

   private Map<String, Object> strike(LivingEntity attacker, LivingEntity victim, Strike strike) {
      float hp = victim.getHealth();
      boolean landed = Combat.strike(attacker, victim, strike);
      LinkedHashMap<String, Object> out = new LinkedHashMap<>();
      out.put("landed", landed);
      out.put("hp_before", hp);
      out.put("hp_after", victim.getHealth());
      return out;
   }

   private static boolean landed(Map<String, Object> row, String key) {
      return (Boolean)((Map)row.get(key)).get("landed");
   }

   private Map<String, Object> row(String step, int index) {
      LinkedHashMap<String, Object> row = new LinkedHashMap<>();
      row.put("step", step);
      row.put("index", index);
      row.put("game_time", this.level.getGameTime());
      return row;
   }

   private Map<String, Object> states() {
      LinkedHashMap<String, Object> out = new LinkedHashMap<>();
      out.put("b_can_act", HitStun.canAct(this.b));
      out.put("b_stunned", HitStun.isStunned(this.b));
      out.put("a_can_act", HitStun.canAct(this.a));
      out.put("a_stunned", HitStun.isStunned(this.a));
      out.put("a_hp", this.a.getHealth());
      out.put("b_hp", this.b.getHealth());
      out.put("scope", FightScopeQa.pair(this.a, this.b));
      return out;
   }

   private void heal() {
      this.a.setHealth(this.a.getMaxHealth());
      this.b.setHealth(this.b.getMaxHealth());
   }

   private void finish(MinecraftServer server, String failure) {
      this.done = true;
      if (this.zombie != null) {
         this.zombie.discard();
      }

      if (this.battle != null) {
         this.battle.close();
      }

      if (this.peers != null) {
         this.peers.close();
      }

      LinkedHashMap<String, Object> report = new LinkedHashMap<>();
      report.put("status", failure == null && this.failures.isEmpty() ? "passed" : "failed");
      report.put("dedicated", server.isDedicatedServer());
      report.put("old_wild_stun", Boolean.parseBoolean(System.getenv("CLOVER_QA_WILD_STUN_OLD")));
      report.put(
         "method",
         "Two loopback ServerPlayers on real tracking, PvP on. A NoAI vanilla zombie bites B with its real attack (Mob.doHurtTarget) every 20 ticks; PvP strikes are Combat.strike HAND with no own stun."
      );
      report.put("failures", this.failures);
      report.put("steps", this.steps);
      if (failure != null) {
         report.put("failure", failure);
      }

      try {
         Files.writeString(Path.of(System.getProperty("blockclover.serverAuditOutput")), new GsonBuilder().setPrettyPrinting().create().toJson(report));
      } catch (Exception var8) {
         throw new IllegalStateException(var8);
      } finally {
         server.halt(false);
      }
   }
}
