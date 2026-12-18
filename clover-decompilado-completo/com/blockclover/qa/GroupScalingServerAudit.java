package com.blockclover.qa;

import com.blockclover.BlockClover;
import com.blockclover.aim.SpellClip;
import com.blockclover.combat.Combat;
import com.blockclover.combat.FighterKits;
import com.blockclover.combat.HitStun;
import com.blockclover.combat.Strike;
import com.blockclover.encounter.FightGroups;
import com.blockclover.party.Parties;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.scaling.GroupScaling;
import com.blockclover.scaling.PartyLevel;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.LevelRules;
import com.blockclover.stats.PlayerStats;
import com.blockclover.stats.Stat;
import com.blockclover.stats.StatPoints;
import com.blockclover.stats.XpAwards;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;

final class GroupScalingServerAudit {
   private static final Path DIR = Path.of(System.getenv().getOrDefault("CLOVER_QA_COORD_DIR", "."));
   private static final Vec3 CENTER = new Vec3(8.5, 80.0, 8.5);
   private static final Vec3 KEEPER_CENTER = new Vec3(26.5, 80.0, 8.5);
   private static final int[] BLOWS = new int[]{4, 4, 4, 5, 6};
   private static final Map<String, Object> measurements = new LinkedHashMap<>();
   private static final List<String> failures = new ArrayList<>();
   private static Mob enemy;
   private static float soloMax;
   private static double wounded;
   private static float savedMax;
   private static PlayerStats savedStats;
   private static double keeperPeakHealth = 1.0;
   private static int keeperMentorLevel = 40;
   private static int keeperSwingsA;
   private static int keeperSwingsB;
   private static int phase;
   private static long start;
   private static long since;
   private static long observerEntered = -1L;
   private static boolean finished;

   private GroupScalingServerAudit() {
   }

   static void register() {
      if (Boolean.parseBoolean(System.getenv("CLOVER_QA_SCALING_COHORTS"))) {
         GroupScalingCohortAudit.register();
      } else {
         NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class, e -> {
            ServerLevel level = e.getServer().overworld();
            level.getGameRules().set(GameRules.NATURAL_HEALTH_REGENERATION, false, e.getServer());
            level.getGameRules().set(GameRules.SPAWN_MOBS, false, e.getServer());

            for (int x = -8; x <= 8; x++) {
               for (int z = -8; z <= 8; z++) {
                  level.setBlockAndUpdate(BlockPos.containing(CENTER).offset(x, -1, z), Blocks.STONE.defaultBlockState());
                  if (Math.max(Math.abs(x), Math.abs(z)) == 2) {
                     level.setBlockAndUpdate(BlockPos.containing(CENTER).offset(x, 0, z), Blocks.OAK_FENCE.defaultBlockState());
                  }
               }
            }

            start = level.getGameTime();
            signal("server_ready.txt");
         });
         NeoForge.EVENT_BUS.addListener(Post.class, e -> {
            if (!finished) {
               try {
                  tick(e.getServer());
               } catch (RuntimeException var2) {
                  failures.add(var2.toString());
                  finish(e.getServer());
               }
            }
         });
      }
   }

   private static void tick(MinecraftServer server) {
      ServerLevel level = server.overworld();
      long now = level.getGameTime();
      if (now - start > 50000L) {
         throw new IllegalStateException("Timed out at phase " + phase);
      } else {
         ServerPlayer a = server.getPlayerList().getPlayerByName("CloverQaA");
         ServerPlayer b = server.getPlayerList().getPlayerByName("CloverQaB");
         ServerPlayer observer = server.getPlayerList().getPlayerByName("CloverQaC");
         switch (phase) {
            case 0:
               if (a == null || a.tickCount < 20) {
                  return;
               }

               prepare(a, level, 8, -5);
               enemy = FighterKits.spawnEncounter(level, "boar", 8, CENTER, 0.0F, null, "", null, true, a);
               if (enemy == null) {
                  throw new IllegalStateException("Boar kit did not spawn");
               }

               soloMax = enemy.getMaxHealth();
               if (!Combat.strike(a, enemy, Strike.hand(4.0, 1, 0.0))) {
                  throw new IllegalStateException("Solo opening missed");
               }

               wounded = fraction();
               check("solo_wounded", wounded, wounded > 0.0 && wounded < 1.0 && GroupScaling.forNpc(enemy).health() == 1.0);
               signal("launch_b.txt");
               break;
            case 1:
               if (observer == null || observer.tickCount < 20) {
                  return;
               }

               if (observerEntered < 0L) {
                  prepare(observer, level, 8, 26);
                  observerEntered = now;
               }

               if (now - observerEntered < 35L || b == null || b.tickCount < 20) {
                  return;
               }

               check("public_unengaged_observer", enemy.getMaxHealth(), enemy.getMaxHealth() == soloMax && observer.distanceToSqr(enemy) < 1024.0);
               check(
                  "public_bystander_story_credit",
                  XpAwards.earnedEncounter(observer, enemy),
                  !XpAwards.earnedEncounter(observer, enemy) && XpAwards.earnedEncounter(a, enemy)
               );
               prepare(b, level, 40, 5);
               if (!Combat.strike(b, enemy, Strike.hand(2.0, 1, 0.0))) {
                  throw new IllegalStateException("Late player could not fight");
               }

               wounded = fraction();
               break;
            case 2:
               if (now - since < 60L) {
                  return;
               }

               double ratio = enemy.getMaxHealth() / soloMax;
               check("two_fighters_hp_ratio", ratio, Math.abs(ratio - 1.55) < 0.005);
               check("fraction_after_join", fraction(), Math.abs(fraction() - wounded) < 0.005);
               check("no_party_level", PartyLevel.effective(b), PartyLevel.effective(b) == 40);
               place(b, level, 120);
               break;
            case 3:
               if (now - since < 220L) {
                  return;
               }

               check("range_exit_max", enemy.getMaxHealth(), Math.abs(enemy.getMaxHealth() - soloMax) < 0.01);
               check("fraction_after_range_exit", fraction(), Math.abs(fraction() - wounded) < 0.005);
               place(b, level, 5);
               if (!Combat.strike(b, enemy, Strike.hand(2.0, 1, 0.0))) {
                  throw new IllegalStateException("Returning player missed");
               }

               wounded = fraction();
               break;
            case 4:
               if (now - since < 60L) {
                  return;
               }

               check("return_to_fight_max", enemy.getMaxHealth(), enemy.getMaxHealth() > soloMax * 1.5);
               enemy.discard();
               enemy = FighterKits.spawnEncounter(level, "boar", 8, CENTER, 0.0F, a.getUUID(), "", null, true, a);
               if (enemy == null) {
                  throw new IllegalStateException("Private kit did not spawn");
               }

               FightGroups.claim(enemy, a);
               CloverStats.set(b, CloverStats.stats(b).withTrained(new StatPoints(40, 12, 8)));
               savedMax = b.getMaxHealth();
               b.setHealth(savedMax * 0.5F);
               savedStats = CloverStats.stats(b);
               if (!Combat.strike(a, enemy, Strike.hand(4.0, 1, 0.0))) {
                  throw new IllegalStateException("Owner opening missed");
               }

               soloMax = enemy.getMaxHealth();
               write("CloverQaA.uuid", a.getUUID().toString());
               write("CloverQaB.uuid", b.getUUID().toString());
               signal("private_fixture");
               break;
            case 5:
               if (!Files.exists(DIR.resolve("helper_baseline")) || observer == null || observer.tickCount < 20) {
                  return;
               }

               prepare(observer, level, 8, 6);
               boolean hit = Combat.strike(b, enemy, Strike.hand(100.0, 1, 0.0));
               check("outsider_rejected", hit, !hit && FightGroups.participants(enemy).size() == 1);
               check("private_solo_max", enemy.getMaxHealth(), enemy.getMaxHealth() == soloMax);
               b.setHealth(savedMax * 0.5F);
               signal("invite_one");
               break;
            case 6:
               if (!Parties.together(a, b)) {
                  return;
               }

               check("frozen_solo_excludes_late_party", FightGroups.canInteract(b, enemy), !FightGroups.canInteract(b, enemy));
               enemy.discard();
               b.setHealth(savedMax * 0.5F);
               enemy = FighterKits.spawnEncounter(level, "boar", 8, CENTER, 0.0F, a.getUUID(), "", null, true, a);
               if (enemy == null) {
                  throw new IllegalStateException("Party private kit did not spawn");
               }

               FightGroups.claim(enemy, a);
               if (!Combat.strike(a, enemy, Strike.hand(4.0, 1, 0.0))) {
                  throw new IllegalStateException("Party private opening missed");
               }

               signal("observer_in_private_fight_area");
               break;
            case 7:
               if (now - since < 45L || !Files.exists(DIR.resolve("observed_private"))) {
                  return;
               }

               check(
                  "eligible_of_three_nearby",
                  FightGroups.participants(enemy).size(),
                  FightGroups.participants(enemy).size() == 2
                     && observer != null
                     && observer.distanceToSqr(enemy) < 100.0
                     && !FightGroups.canInteract(observer, enemy)
               );
               boolean supportsOwner = PartyLevel.allowsSupport(b, a, enemy);
               boolean outsiderSupportsOwner = PartyLevel.allowsSupport(observer, a, enemy);
               check("private_ally_support", supportsOwner, supportsOwner);
               check("private_outsider_support", outsiderSupportsOwner, !outsiderSupportsOwner);
               signal("release_c");
               float before = enemy.getHealth();
               Combat.strike(b, enemy, Strike.hand(100.0, 1, 0.0));
               float after = enemy.getHealth();
               Combat.strike(b, enemy, Strike.hand(100.0, 1, 0.0));
               check("mentor_opener_damage", before - after, before - after > 0.0F && before - after <= 22.81);
               check("same_tick_burst_remaining", after - enemy.getHealth(), Math.abs(after - enemy.getHealth()) < 0.01);
               check("server_effective", PartyLevel.effective(b), PartyLevel.effective(b) == 9);
               check("mentor_max_health", b.getMaxHealth(), b.getMaxHealth() < savedMax);
               check("mentor_health_fraction", b.getHealth() / b.getMaxHealth(), Math.abs(b.getHealth() / b.getMaxHealth() - 0.5) < 0.01);
               TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, b.registryAccess());
               b.saveWithoutId(output);
               float savedHp = output.buildResult().getFloatOr("Health", -1.0F);
               check("saved_health_in_level_40_units", savedHp, Math.abs(savedHp - savedMax * 0.5F) < 0.05);
               check("trained_points_and_level_preserved", CloverStats.stats(b).level(), savedStats.equals(CloverStats.stats(b)));
               signal("mentor_checked");
               break;
            case 8:
               if (!Files.exists(DIR.resolve("hud_points_done"))) {
                  return;
               }

               int unspent = CloverStats.stats(b).unspent(CloverStats.table());
               StatPoints trained = savedStats.trained();
               CloverStats.set(b, savedStats.withTrained(new StatPoints(trained.body(), trained.power(), trained.control() + unspent)));
               check(
                  "hud_nopoints_unspent_zero",
                  CloverStats.stats(b).unspent(CloverStats.table()),
                  CloverStats.stats(b).unspent(CloverStats.table()) == 0 && PartyLevel.effective(b) == 9
               );
               signal("hud_no_points_ready");
               break;
            case 9:
               if (!Files.exists(DIR.resolve("hud_no_points_done"))) {
                  return;
               }

               CloverStats.set(b, savedStats);
               signal("hud_points_restored");
               break;
            case 10:
               if (!Files.exists(DIR.resolve("left_party")) || Parties.together(a, b)) {
                  return;
               }

               check("left_party_frozen_sync", PartyLevel.effective(b), PartyLevel.effective(b) == 9 && b.getMaxHealth() < savedMax);
               float before = enemy.getHealth();
               Combat.strike(b, enemy, Strike.hand(1000.0, 1, 0.0));
               float frozenDmg = before - enemy.getHealth();
               check("left_party_frozen_burst_cap", frozenDmg, frozenDmg <= 22.81 && enemy.isAlive());
               enemy.discard();
               enemy = FighterKits.spawnEncounter(level, "boar", 8, CENTER, 0.0F, a.getUUID(), "", null, true, a);
               if (enemy == null) {
                  throw new IllegalStateException("Post-leave private kit did not spawn");
               }

               FightGroups.claim(enemy, a);
               Combat.strike(a, enemy, Strike.hand(1.0, 1, 0.0));
               boolean hit = Combat.strike(b, enemy, Strike.hand(1000.0, 1, 0.0));
               check("last_hit_after_leave", hit, !hit && enemy.isAlive());
               boolean precast = PartyLevel.allowsSupport(b, a, null);
               check("private_precast_support_after_leave", precast, !precast);
               break;
            case 11:
               if (now - since < 10L) {
                  return;
               }

               check("left_party_max_health", b.getMaxHealth(), b.getMaxHealth() == savedMax && PartyLevel.effective(b) == 40);
               signal("invite_two");
               break;
            case 12:
               if (!Parties.together(a, b)) {
                  return;
               }

               enemy.discard();
               Mob carryProbe = FighterKits.spawnEncounter(level, "boar", 8, CENTER, 0.0F, a.getUUID(), "", null, true, a);
               if (carryProbe == null) {
                  throw new IllegalStateException("Carry-probe kit did not spawn");
               }

               FightGroups.claim(carryProbe, a);
               place(a, level, -40);
               float probeBefore = carryProbe.getHealth();
               Combat.strike(b, carryProbe, Strike.hand(100.0, 1, 0.0));
               float distantOwnerHit = probeBefore - carryProbe.getHealth();
               check("distant_owner_private_sync", PartyLevel.effective(b), PartyLevel.effective(b) == 9);
               check("distant_owner_private_damage", distantOwnerHit, distantOwnerHit > 0.0F && distantOwnerHit <= 22.81);
               place(b, level, 40);
               float snipeBefore = carryProbe.getHealth();
               Combat.strike(b, carryProbe, Strike.hand(100.0, 1, 0.0));
               check("out_of_range_private_snipe", snipeBefore - carryProbe.getHealth(), Math.abs(snipeBefore - carryProbe.getHealth()) < 0.01);
               carryProbe.discard();
               prepare(a, level, 3, -5);
               prepare(b, level, 9, 5);
               QuestState aState = QuestService.state(a);
               QuestState bState = QuestService.state(b);
               if (aState == null || bState == null) {
                  throw new IllegalStateException("Quest state unavailable for XP payout check");
               }

               aState.flags.put("prelude.m3.done", true);
               bState.flags.put("prelude.sep_sendoff.done", true);
               Mob reward = FighterKits.spawnEncounter(level, "bandit_leader", 3, CENTER, 0.0F, a.getUUID(), "", null, true, a);
               if (reward == null) {
                  throw new IllegalStateException("Reward kit did not spawn");
               }

               FightGroups.claim(reward, a);
               long ownerXp = xp(a);
               long helperXp = xp(b);
               Combat.strike(b, reward, Strike.hand(14.0, 1, 0.0));
               Combat.strike(a, reward, Strike.hand(1000.0, 1, 0.0));
               check("reward_earned_by_combat", reward.isDeadOrDying(), reward.isDeadOrDying());
               check("owner_kill_xp", xp(a) - ownerXp, xp(a) > ownerXp);
               check("mentor_assist_xp", xp(b) - helperXp, xp(b) > helperXp && xp(b) - helperXp < xp(a) - ownerXp);

               for (int x = -8; x <= 8; x++) {
                  for (int z = -8; z <= 8; z++) {
                     BlockPos floor = BlockPos.containing(KEEPER_CENTER).offset(x, -1, z);
                     level.setBlockAndUpdate(floor, Blocks.STONE.defaultBlockState());
                     if (Math.abs(x) == 8 || Math.abs(z) == 8) {
                        level.setBlockAndUpdate(floor.above(), Blocks.OAK_FENCE.defaultBlockState());
                     }
                  }
               }

               prepare(a, level, 13, 0);
               CloverStats.resetPoints(a);
               CloverStats.train(a, Stat.BODY, 10);
               a.setHealth(a.getMaxHealth());
               prepare(b, level, 40, 0);
               CloverStats.resetPoints(b);
               CloverStats.train(b, Stat.BODY, 25);
               b.setHealth(b.getMaxHealth());
               teleportFacing(a, level, KEEPER_CENTER.add(-2.1, 0.0, 0.0), KEEPER_CENTER);
               teleportFacing(b, level, KEEPER_CENTER.add(2.1, 0.0, 0.0), KEEPER_CENTER);
               enemy = FighterKits.spawnEncounter(level, "temple_keeper", 13, KEEPER_CENTER, 0.0F, null, "", null, false, b);
               if (enemy == null) {
                  throw new IllegalStateException("Live temple_keeper kit did not spawn");
               }

               keeperPeakHealth = 1.0;
               keeperMentorLevel = 40;
               keeperSwingsA = 0;
               keeperSwingsB = 0;
               break;
            case 13:
               if (a == null || b == null) {
                  throw new IllegalStateException("Client disconnected during live temple_keeper match");
               }

               long elapsed = now - since;
               if (enemy.isAlive()) {
                  if (elapsed % 5L == 0L) {
                     stepToward(a, level, enemy, -1.8);
                     stepToward(b, level, enemy, 1.8);
                  }

                  if (elapsed % 12L == 0L && b.isAlive() && HitStun.canAct(b) && b.distanceToSqr(enemy) <= 9.0 && SpellClip.sees(b, enemy)) {
                     Combat.strike(b, enemy, Strike.hand(BLOWS[keeperSwingsB++ % BLOWS.length] * 4.2, 1, 0.0));
                  }

                  if (enemy.isAlive()
                     && (elapsed + 6L) % 12L == 0L
                     && a.isAlive()
                     && HitStun.canAct(a)
                     && a.distanceToSqr(enemy) <= 9.0
                     && SpellClip.sees(a, enemy)) {
                     Combat.strike(a, enemy, Strike.hand(BLOWS[keeperSwingsA++ % BLOWS.length], 1, 0.0));
                  }

                  if (enemy.isAlive() && (elapsed < 28L || elapsed % 10L == 0L)) {
                     keeperPeakHealth = Math.max(keeperPeakHealth, GroupScaling.forNpc(enemy).health());
                     if (b.isAlive()) {
                        keeperMentorLevel = Math.min(keeperMentorLevel, PartyLevel.effective(b));
                     }
                  }
               }

               if (enemy.isAlive() && a.isAlive() && b.isAlive() && elapsed < 1800L) {
                  return;
               }

               measurements.put("temple_keeper_live_elapsed_ticks", elapsed);
               check("temple_keeper_live_victory", !enemy.isAlive() && a.isAlive() && b.isAlive(), !enemy.isAlive() && a.isAlive() && b.isAlive());
               check("temple_keeper_live_hp_mult", keeperPeakHealth, Math.abs(keeperPeakHealth - 1.75) < 0.01);
               check("temple_keeper_live_mentor_level", keeperMentorLevel, keeperMentorLevel == 14);
               enemy.discard();
               prepare(a, level, 8, -5);
               prepare(b, level, 40, 5);
               enemy = FighterKits.spawnEncounter(level, "boar", 8, CENTER, 0.0F, null, "", null, true, a);
               if (enemy == null) {
                  throw new IllegalStateException("Disconnect fixture did not spawn");
               }
               break;
            case 14:
               if (now - since < 60L) {
                  return;
               }

               if (!Combat.strike(a, enemy, Strike.hand(4.0, 1, 0.0))) {
                  throw new IllegalStateException("Disconnect fixture not engaged");
               }

               wounded = fraction();
               check("pre_disconnect_max", enemy.getMaxHealth(), enemy.getMaxHealth() > soloMax * 1.5);
               place(b, level, 120);
               boolean shield = PartyLevel.allowsSupport(b, a, enemy);
               boolean healingField = PartyLevel.allowsSupport(b, a, null);
               check("public_shield_after_range_exit", shield, !shield);
               check("public_heal_after_range_exit", healingField, !healingField);
               place(b, level, 5);
               signal("exit_public_party");
               break;
            case 15:
               if (b == null || Parties.together(a, b)) {
                  return;
               }

               check("former_mentor_public_defensive_sync", PartyLevel.effective(b), PartyLevel.effective(b) == 9);
               float before = enemy.getHealth();
               Combat.strike(b, enemy, Strike.hand(1000.0, 1, 0.0));
               float firstHit = before - enemy.getHealth();
               check("former_mentor_public_hit", firstHit, firstHit > 0.0F && firstHit <= 22.81);
               before = enemy.getHealth();
               Combat.strike(b, enemy, Strike.hand(1000.0, 1, 0.0));
               check("former_mentor_burst_exhausted", before - enemy.getHealth(), before == enemy.getHealth());
               boolean precast = PartyLevel.allowsSupport(b, a, null);
               check("former_mentor_public_support", precast, !precast);
               wounded = fraction();
               signal("release_b");
               break;
            case 16:
               if (b != null || !Files.exists(DIR.resolve("b_finished"))) {
                  return;
               }
               break;
            case 17:
               if (now - since < 220L) {
                  return;
               }

               check("disconnect_max", enemy.getMaxHealth(), Math.abs(enemy.getMaxHealth() - soloMax) < 0.01);
               check("fraction_after_disconnect", fraction(), Math.abs(fraction() - wounded) < 0.005);
               signal("complete");
               break;
            case 18:
               if (!Files.exists(DIR.resolve("a_finished")) || a != null) {
                  return;
               }

               finish(server);
               break;
            default:
               throw new IllegalStateException("Unexpected phase " + phase);
         }

         BlockClover.LOGGER.info("Group scaling QA phase {} completed at tick {}. Failures: {}", new Object[]{phase, now, failures});
         write("server-progress.txt", "Completed phase " + phase + " at " + now + "; " + failures);
         phase++;
         since = now;
      }
   }

   private static double fraction() {
      return enemy.getHealth() / enemy.getMaxHealth();
   }

   private static long xp(ServerPlayer p) {
      PlayerStats stats = CloverStats.stats(p);
      return LevelRules.xpTotal(CloverStats.table(), stats.level()) + stats.xp();
   }

   private static void prepare(ServerPlayer p, ServerLevel level, int lv, int offset) {
      p.setGameMode(GameType.SURVIVAL);
      CloverStats.setRace(p, "human", "commoner");
      CloverStats.setLevel(p, lv);
      if (lv == 40) {
         CloverStats.set(p, CloverStats.stats(p).withGate(40, true));
      }

      p.setHealth(p.getMaxHealth());
      place(p, level, offset);
   }

   private static void place(ServerPlayer p, ServerLevel level, int offset) {
      double x = CENTER.x + offset;
      level.setBlockAndUpdate(BlockPos.containing(x, CENTER.y - 1.0, CENTER.z), Blocks.STONE.defaultBlockState());
      p.teleportTo(level, x, CENTER.y, CENTER.z, Set.of(), offset < 0 ? -90.0F : 90.0F, 0.0F, true);
   }

   private static void teleportFacing(ServerPlayer p, ServerLevel level, Vec3 pos, Vec3 target) {
      double dx = target.x - pos.x;
      double dz = target.z - pos.z;
      float yaw = (float)Math.toDegrees(Math.atan2(-dx, dz));
      p.teleportTo(level, pos.x, pos.y, pos.z, Set.of(), yaw, 0.0F, true);
   }

   private static void stepToward(ServerPlayer p, ServerLevel level, Mob target, double xOffset) {
      Vec3 wanted = target.position().add(xOffset, 0.0, 0.0);
      Vec3 step = wanted.subtract(p.position()).multiply(1.0, 0.0, 1.0);
      Vec3 at = step.horizontalDistance() <= 0.8 && Math.abs(p.getY() - KEEPER_CENTER.y) < 1.5
         ? p.position()
         : p.position().add(step.scale(Math.min(1.0, 1.2 / Math.max(0.01, step.horizontalDistance()))));
      Vec3 clamped = new Vec3(
         Math.clamp(at.x, KEEPER_CENTER.x - 6.5, KEEPER_CENTER.x + 6.5), KEEPER_CENTER.y, Math.clamp(at.z, KEEPER_CENTER.z - 6.5, KEEPER_CENTER.z + 6.5)
      );
      teleportFacing(p, level, clamped, target.position());
   }

   private static void check(String name, Object observed, boolean passed) {
      measurements.put(name, observed);
      if (!passed) {
         failures.add(name + " observed " + observed);
      }
   }

   private static void signal(String name) {
      write(name, "ok");
   }

   private static void write(String name, String value) {
      try {
         Files.writeString(DIR.resolve(name), value);
      } catch (IOException var3) {
         throw new UncheckedIOException(var3);
      }
   }

   private static void finish(MinecraftServer server) {
      finished = true;
      Map<String, Object> report = Map.of(
         "status",
         failures.isEmpty() ? "passed" : "failed",
         "dedicated",
         server.isDedicatedServer(),
         "phase",
         phase,
         "measurements",
         measurements,
         "failures",
         failures
      );
      if (!failures.isEmpty()) {
         write("failure.txt", failures.toString());
      }

      try {
         Files.writeString(Path.of(System.getProperty("blockclover.serverAuditOutput")), new GsonBuilder().setPrettyPrinting().create().toJson(report));
      } catch (IOException var6) {
         throw new UncheckedIOException(var6);
      } finally {
         signal("release_b");
         signal("release_c");
         signal("complete");
         server.halt(false);
      }
   }
}
