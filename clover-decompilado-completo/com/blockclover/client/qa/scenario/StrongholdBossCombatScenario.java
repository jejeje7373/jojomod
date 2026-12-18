package com.blockclover.client.qa.scenario;

import com.blockclover.client.combat.BossBars;
import com.blockclover.client.combat.EnemyBars;
import com.blockclover.client.combat.FighterPoses;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.combat.Combat;
import com.blockclover.combat.Strike;
import com.blockclover.combat.Tells;
import com.blockclover.combat.ai.McBrain;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverMoveSounds;
import com.blockclover.npc.CloverFighter;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.site.Encounters;
import com.blockclover.quest.site.SiteGround;
import com.blockclover.quest.site.StrongholdEncounters;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Function;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.arguments.EntityAnchorArgument.Anchor;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

public final class StrongholdBossCombatScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final Vec3 FORT_GATE = new Vec3(-185.5, 90.0, 242.5);
   private static final Vec3 FORT_YARD = new Vec3(-185.5, 90.0, 249.5);
   private static final Vec3 BOSS_HALL_STAND = new Vec3(-185.5, 90.0, 260.0);
   private static volatile boolean observeTells;
   private static volatile UUID activeBossId;
   private static final CopyOnWriteArrayList<Long> TELL_STARTS = new CopyOnWriteArrayList<>();
   private static final CopyOnWriteArrayList<Long> TELL_ENDS = new CopyOnWriteArrayList<>();
   private static final AtomicInteger GARRISON_OVERLAPS = new AtomicInteger();
   private static final AtomicInteger BOSS_TELLS = new AtomicInteger();
   private static final AtomicLong LAST_BOSS_TELL_TICK = new AtomicLong(-100L);
   private static boolean tellHookRegistered;
   private Difficulty savedDifficulty = Difficulty.NORMAL;
   private final List<Mob> garrison = new ArrayList<>();
   private Mob boss;
   private int bossEntityId = -1;
   private final Set<String> garrisonActiveKits = new LinkedHashSet<>();
   private final Set<String> bossMovesSeen = new LinkedHashSet<>();
   private final Set<String> bossOptionsSeen = new LinkedHashSet<>();
   private final List<FighterPoses.TraceSample> poseTrace = Collections.synchronizedList(new ArrayList<>());
   private int garrisonTicks;
   private int phaseTicks;
   private long audioCuesBefore;
   private boolean phase2Entered;
   private boolean dodgedSpell;
   private long activeTellDodgedUntil = -1L;
   private float hpAtTellStart = -1.0F;
   private int dodgeSide = 1;

   @Override
   public String description() {
      return "Hill Stronghold garrison (gate/yard/towers) and Bandit Leader Garrick Calder boosted fire boss fight in Survival";
   }

   @Override
   public long timeoutSeconds() {
      return 300L;
   }

   private static void ensureTellHook() {
      if (!tellHookRegistered) {
         tellHookRegistered = true;
         Tells.observe((caster, shape, startTick, ticks, moveId) -> {
            if (observeTells) {
               long now = caster.level().getGameTime();
               long end = startTick + Math.max(1, ticks);
               if (activeBossId != null && activeBossId.equals(caster.getUUID())) {
                  BOSS_TELLS.incrementAndGet();
                  LAST_BOSS_TELL_TICK.set(now);
               } else {
                  int live = 0;

                  for (int i = 0; i < TELL_STARTS.size(); i++) {
                     if (now >= TELL_STARTS.get(i) && now < TELL_ENDS.get(i)) {
                        live++;
                     }
                  }

                  if (live >= 1) {
                     GARRISON_OVERLAPS.incrementAndGet();
                  }

                  TELL_STARTS.add(startTick);
                  TELL_ENDS.add(end);
               }
            }
         });
      }
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.action("prepare_stronghold_gate", ANY, 0.4F, (mc, log) -> {
         ensureTellHook();
         TELL_STARTS.clear();
         TELL_ENDS.clear();
         GARRISON_OVERLAPS.set(0);
         BOSS_TELLS.set(0);
         LAST_BOSS_TELL_TICK.set(-100L);
         activeBossId = null;
         observeTells = false;
         this.garrison.clear();
         this.garrisonActiveKits.clear();
         this.bossMovesSeen.clear();
         this.bossOptionsSeen.clear();
         this.poseTrace.clear();
         this.garrisonTicks = 0;
         this.phaseTicks = 0;
         this.phase2Entered = false;
         this.dodgedSpell = false;
         this.activeTellDodgedUntil = -1L;
         this.bossEntityId = -1;
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         HageQa.teleport(mc, FORT_GATE.x, FORT_GATE.y, FORT_GATE.z, 0.0F, 8.0F, GameType.SURVIVAL);
         HageQa.onServer(mc, p -> {
            this.savedDifficulty = p.level().getDifficulty();
            p.level().getServer().setDifficulty(Difficulty.NORMAL, true);
            Encounters.qaClear(p);
            QuestQa.reset(p);
            QuestQa.month(p, "august");
            p.setHealth(p.getMaxHealth());
            p.getFoodData().setFoodLevel(20);
            return null;
         });
      });
      s.command("hage_noon", ANY, 0.2F, "execute in blockclover:hage run time set 6000");
      s.command("hage_clear", ANY, 0.2F, "execute in blockclover:hage run weather clear");
      s.command("hage_freeze_time", ANY, 0.2F, "gamerule advance_time false");
      s.waitFor("gate_chunks_settled", ANY, 0.4F, 90.0F, HageQa.settled(FORT_GATE.x, FORT_GATE.z, 3));
      s.action(
         "spawn_and_verify_garrison",
         ANY,
         0.3F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               ServerLevel level = p.level();
               observeTells = true;
               this.garrison.addAll(StrongholdEncounters.spawnGarrison(level, p.getUUID(), p));
               List<String> kits = new ArrayList<>();
               int towerCount = 0;
               int validCount = 0;
               int groupOk = 0;
               StringBuilder detail = new StringBuilder();
               Vec3 gateOrigin = SiteGround.anchor("hill_stronghold", "gate");
               if (gateOrigin == null) {
                  gateOrigin = FORT_GATE;
               }

               for (Mob m : this.garrison) {
                  String kit = Combat.claimOf(m).kit();
                  kits.add(kit);
                  if ("stronghold_garrison".equals(Combat.claimOf(m).groupId())) {
                     groupOk++;
                  }

                  if (m.getY() >= 93.5) {
                     towerCount++;
                  }

                  boolean valid = StrongholdEncounters.isSpawnValid(level, m, gateOrigin);
                  if (valid) {
                     validCount++;
                  }

                  detail.append(kit)
                     .append("@(")
                     .append(String.format("%.1f,%.1f,%.1f", m.getX(), m.getY(), m.getZ()))
                     .append(",ok=")
                     .append(valid)
                     .append(") ");
               }

               Collections.sort(kits);
               List<String> expected = List.of("bandit", "bandit", "hage_camp_ember", "hage_camp_ember", "hage_camp_gale", "hage_camp_gale");
               HageQa.result(
                  log,
                  "garrison_six_fighters_mixed_kits_and_towers",
                  kits.equals(expected) && groupOk == 6 && towerCount == 2,
                  "kits=" + kits + " groupOk=" + groupOk + " towers=" + towerCount + " " + detail
               );
               HageQa.result(
                  log,
                  "garrison_all_spawns_solid_headroom_reachable",
                  this.garrison.size() == 6 && validCount == 6,
                  "valid=" + validCount + "/" + this.garrison.size() + " " + detail
               );
               return null;
            }
         )
      );
      s.action("move_into_yard_for_skirmish", ANY, 0.2F, (mc, log) -> HageQa.teleport(mc, FORT_YARD.x, FORT_YARD.y, FORT_YARD.z, 0.0F, 8.0F, GameType.SURVIVAL));
      s.waitFor("garrison_coordinated_skirmish", ANY, 0.1F, 25.0F, mc -> {
         this.garrisonTicks++;
         boolean done = serverBool(mc, p -> {
            p.setHealth(p.getMaxHealth());
            double angle = this.garrisonTicks * 0.12;
            double tx = FORT_YARD.x + Math.sin(angle) * 3.0;
            double tz = FORT_YARD.z + Math.cos(angle) * 1.6;
            Vec3 move = new Vec3(tx - p.getX(), 0.0, tz - p.getZ());
            if (move.lengthSqr() > 0.04) {
               Vec3 step = move.normalize().scale(0.24);
               p.setDeltaMovement(step.x, p.getDeltaMovement().y, step.z);
               p.hurtMarked = true;
            }

            for (Mob m : this.garrison) {
               if (m.isAlive() && m instanceof CloverFighter f && f.brain() instanceof McBrain brain) {
                  String opt = brain.kit().option();
                  if (opt != null && !opt.isEmpty()) {
                     this.garrisonActiveKits.add(Combat.claimOf(m).kit());
                  }
               }
            }

            return this.garrisonTicks >= 90 && this.garrisonActiveKits.size() >= 2;
         });
         return done || this.garrisonTicks >= 110;
      });
      s.capture("stronghold_garrison_assault", ANY, 0.2F);
      s.action(
         "verify_garrison_coordination_and_clear",
         ANY,
         0.2F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               HageQa.result(
                  log,
                  "garrison_coordinated_no_tell_overlap",
                  GARRISON_OVERLAPS.get() == 0 && this.garrisonActiveKits.size() >= 2,
                  "overlaps=" + GARRISON_OVERLAPS.get() + " activeKits=" + this.garrisonActiveKits + " tells=" + TELL_STARTS.size()
               );

               for (Mob m : this.garrison) {
                  if (!m.isRemoved()) {
                     m.discard();
                  }
               }

               this.garrison.clear();
               return null;
            }
         )
      );
      s.action(
         "enter_boss_hall_and_spawn_garrick",
         ANY,
         0.3F,
         (mc, log) -> {
            FighterPoses.setTraceListener(this.poseTrace::add);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            HageQa.teleport(mc, BOSS_HALL_STAND.x, BOSS_HALL_STAND.y, BOSS_HALL_STAND.z + 1.0, 0.0F, 4.0F, GameType.SURVIVAL);
            HageQa.onServer(
               mc,
               p -> {
                  ServerLevel level = p.level();
                  p.setHealth(p.getMaxHealth());
                  this.audioCuesBefore = CloverMoveSounds.timedCueCount();
                  this.boss = StrongholdEncounters.spawnBoss(level, p.getUUID(), p);
                  this.bossEntityId = this.boss == null ? -1 : this.boss.getId();
                  activeBossId = this.boss == null ? null : this.boss.getUUID();
                  Vec3 doorOrigin = SiteGround.anchor("hill_stronghold", "boss_door");
                  if (doorOrigin == null) {
                     doorOrigin = BOSS_HALL_STAND;
                  }

                  boolean valid = this.boss != null && StrongholdEncounters.isSpawnValid(level, this.boss, doorOrigin);
                  String kit = this.boss == null ? "" : Combat.claimOf(this.boss).kit();
                  String name = this.boss != null && this.boss.getCustomName() != null ? this.boss.getCustomName().getString() : "";
                  boolean ok = this.boss != null
                     && valid
                     && "hage_stronghold_boss".equals(kit)
                     && name.contains("Garrick Calder")
                     && "stronghold_boss".equals(Combat.claimOf(this.boss).groupId());
                  HageQa.result(
                     log,
                     "boss_spawn_valid_dais_and_name",
                     ok,
                     "valid="
                        + valid
                        + " kit="
                        + kit
                        + " name="
                        + name
                        + " pos="
                        + (this.boss == null ? "null" : String.format("(%.1f,%.1f,%.1f)", this.boss.getX(), this.boss.getY(), this.boss.getZ()))
                  );
                  if (this.boss != null) {
                     p.lookAt(Anchor.EYES, this.boss.getEyePosition());
                  }

                  return null;
               }
            );
         }
      );
      s.waitFor(
         "boss_bar_visible",
         ANY,
         0.2F,
         20.0F,
         mc -> BossBars.shown().stream().anyMatch(bar -> bar.entity() == this.bossEntityId && bar.name().contains("Garrick Calder"))
      );
      s.action(
         "verify_boss_bar",
         ANY,
         0.1F,
         (mc, log) -> {
            List<BossBars.Shown> matched = BossBars.shown().stream().filter(bar -> bar.entity() == this.bossEntityId).toList();
            boolean overhead = EnemyBars.shown().stream().anyMatch(bar -> bar.entity() == this.bossEntityId);
            HageQa.result(
               log,
               "boss_bar_hud_and_name",
               matched.size() == 1 && matched.getFirst().name().contains("Garrick Calder") && !overhead,
               "matched=" + matched + " overhead=" + overhead
            );
         }
      );
      s.capture("stronghold_boss_look", ANY, 0.15F);
      s.action("reset_timer_cinder", ANY, 0.05F, (mc, log) -> this.phaseTicks = 0);
      s.waitFor("boss_cast_cinder_burst", ANY, 0.05F, 35.0F, mc -> {
         this.phaseTicks++;
         return serverBool(mc, p -> this.tickBossBout(p, 2.2, "mage_cinder_burst", 20, 27, 240));
      });
      s.capture("stronghold_boss_cinder_burst", ANY, 0.0F);
      s.action("reset_timer_lance", ANY, 0.05F, (mc, log) -> this.phaseTicks = 0);
      s.waitFor("boss_cast_blaze_lance", ANY, 0.05F, 35.0F, mc -> {
         this.phaseTicks++;
         return serverBool(mc, p -> this.tickBossBout(p, 7.2, "mage_blaze_lance", 18, 23, 240));
      });
      s.capture("stronghold_boss_blaze_lance", ANY, 0.0F);
      s.action("push_boss_phase2", ANY, 0.05F, (mc, log) -> {
         this.phaseTicks = 0;
         HageQa.onServer(mc, p -> {
            if (this.boss != null && this.boss.isAlive()) {
               Combat.strike(p, this.boss, Strike.hand(this.boss.getMaxHealth() * 0.56F, 0, 0.0));
            }

            return null;
         });
      });
      s.waitFor("boss_phase2_and_inferno_wave", ANY, 0.05F, 40.0F, mc -> {
         this.phaseTicks++;
         return serverBool(mc, p -> this.tickBossBout(p, 5.4, "mage_inferno_wave", 28, 35, 300));
      });
      s.capture("stronghold_boss_inferno_wave", ANY, 0.0F);
      s.action(
         "verify_boss_combat_audio_phase2_and_handoffs",
         ANY,
         0.2F,
         (mc, log) -> {
            FighterPoses.setTraceListener(null);
            long cuesDelta = CloverMoveSounds.timedCueCount() - this.audioCuesBefore;
            HageQa.onServer(
               mc,
               p -> {
                  boolean hasLance = this.bossMovesSeen.contains("mage_blaze_lance");
                  boolean hasBurst = this.bossMovesSeen.contains("mage_cinder_burst");
                  boolean hasWave = this.bossMovesSeen.contains("mage_inferno_wave");
                  HageQa.result(
                     log,
                     "boss_casts_all_three_boosted_fire_spells",
                     hasLance && hasBurst && hasWave,
                     "moves=" + this.bossMovesSeen + " options=" + this.bossOptionsSeen
                  );
                  HageQa.result(
                     log,
                     "boss_honest_tells_and_dodgeable",
                     BOSS_TELLS.get() >= 3 && this.dodgedSpell,
                     "tells=" + BOSS_TELLS.get() + " dodgedSpell=" + this.dodgedSpell
                  );
                  HageQa.result(log, "boss_audio_cues_fired", cuesDelta > 0L, "timedCuesDelta=" + cuesDelta);
                  HageQa.result(
                     log,
                     "boss_phase2_inferno_triggered",
                     this.phase2Entered && this.bossOptionsSeen.contains("roar"),
                     "phase2=" + this.phase2Entered + " options=" + this.bossOptionsSeen
                  );
                  if (this.boss != null && !this.boss.isRemoved()) {
                     this.boss.discard();
                  }

                  this.boss = null;
                  activeBossId = null;
                  observeTells = false;
                  p.level().getServer().setDifficulty(this.savedDifficulty, true);
                  return null;
               }
            );
            this.analyzeAndWritePoseTrace(log);
         }
      );
      s.done(ANY, 0.2F);
   }

   private boolean tickBossBout(ServerPlayer p, double desiredDist, String targetMove, int captureMinAge, int captureMaxAge, int maxPhaseTicks) {
      if (this.boss != null && this.boss.isAlive()) {
         long now = p.level().getGameTime();
         if (this.activeTellDodgedUntil > 0L && now >= this.activeTellDodgedUntil) {
            if (p.getHealth() >= this.hpAtTellStart - 0.1F) {
               this.dodgedSpell = true;
            }

            this.activeTellDodgedUntil = -1L;
         }

         if (p.getHealth() < p.getMaxHealth() * 0.65F) {
            p.setHealth(p.getMaxHealth());
            if (this.activeTellDodgedUntil > 0L) {
               this.hpAtTellStart = p.getHealth();
            }
         }

         if (this.boss.getHealth() < this.boss.getMaxHealth() * 0.25F) {
            this.boss.setHealth(this.boss.getMaxHealth() * 0.42F);
         }

         CloverCastService.Running running = CloverCastService.casting(this.boss);
         boolean readyToCapture = false;
         if (running != null) {
            String moveId = running.moveId();
            int age = (int)(now - running.startTick());
            this.bossMovesSeen.add(moveId);
            if (targetMove.equals(moveId) && age >= captureMinAge && age <= captureMaxAge) {
               readyToCapture = true;
            }
         }

         if (this.boss instanceof CloverFighter f && f.brain() instanceof McBrain brain) {
            String opt = brain.kit().option();
            if (opt != null && !opt.isEmpty()) {
               this.bossOptionsSeen.add(opt);
            }

            if (brain.kit().view().phases().contains("inferno")) {
               this.phase2Entered = true;
            }
         }

         Vec3 toBoss = this.boss.position().subtract(p.position());
         double horiz = Math.hypot(toBoss.x, toBoss.z);
         Vec3 fwd = horiz > 0.05 ? new Vec3(toBoss.x / horiz, 0.0, toBoss.z / horiz) : new Vec3(0.0, 0.0, 1.0);
         Vec3 right = new Vec3(-fwd.z, 0.0, fwd.x);
         boolean dodgingTell = now - LAST_BOSS_TELL_TICK.get() >= 0L && now - LAST_BOSS_TELL_TICK.get() <= 20L;
         if (dodgingTell && this.activeTellDodgedUntil < 0L) {
            this.hpAtTellStart = p.getHealth();
            this.activeTellDodgedUntil = LAST_BOSS_TELL_TICK.get() + 26L;
            this.dodgeSide = -this.dodgeSide;
         }

         Vec3 vel;
         if (dodgingTell) {
            Vec3 escape = right.scale(this.dodgeSide * 0.34).add(horiz < 4.0 ? fwd.scale(-0.22) : Vec3.ZERO);
            vel = escape.normalize().scale(0.32);
         } else {
            double radial = Math.max(-0.22, Math.min(0.22, (horiz - desiredDist) * 0.14));
            double strafe = Math.sin(this.phaseTicks * 0.08) * 0.16;
            vel = fwd.scale(radial).add(right.scale(strafe));
         }

         double nx = p.getX() + vel.x;
         double nz = p.getZ() + vel.z;
         if (nx < -194.0 || nx > -176.0) {
            vel = new Vec3(-vel.x, 0.0, vel.z);
         }

         if (nz < 258.5 || nz > 266.5) {
            vel = new Vec3(vel.x, 0.0, -vel.z);
         }

         p.setDeltaMovement(vel.x, p.getDeltaMovement().y, vel.z);
         p.hurtMarked = true;
         p.lookAt(Anchor.EYES, this.boss.getEyePosition());
         return !readyToCapture || "mage_inferno_wave".equals(targetMove) && !this.phase2Entered ? this.phaseTicks >= maxPhaseTicks : true;
      } else {
         return true;
      }
   }

   private void analyzeAndWritePoseTrace(ClientAudit.Script log) {
      List<FighterPoses.TraceSample> bossSamples = new ArrayList<>();
      synchronized (this.poseTrace) {
         for (FighterPoses.TraceSample sample : this.poseTrace) {
            if (sample.entityId() == this.bossEntityId) {
               bossSamples.add(sample);
            }
         }
      }

      int transitions = 0;
      int blended = 0;
      int pingPong = 0;
      JsonArray arr = new JsonArray();
      FighterPoses.TraceSample prev = null;
      FighterPoses.TraceSample prevTransitionFrom = null;
      long prevTransitionTick = Long.MIN_VALUE;

      for (FighterPoses.TraceSample s : bossSamples) {
         if (prev != null && !s.source().equals(prev.source())) {
            transitions++;
            if (s.blending()) {
               blended++;
            }

            if (prevTransitionFrom != null && s.source().equals(prevTransitionFrom.source()) && s.tick() - prevTransitionTick <= 3L) {
               pingPong++;
            }

            prevTransitionFrom = prev;
            prevTransitionTick = s.tick();
            JsonObject row = new JsonObject();
            row.addProperty("tick", s.tick());
            row.addProperty("from", prev.source());
            row.addProperty("to", s.source());
            row.addProperty("clip", s.clip());
            row.addProperty("blending", s.blending());
            arr.add(row);
         }

         prev = s;
      }

      HageQa.result(
         log,
         "boss_animation_handoffs_smooth",
         transitions >= 4 && blended == transitions && pingPong == 0,
         "samples=" + bossSamples.size() + " transitions=" + transitions + " blended=" + blended + " pingPong=" + pingPong
      );

      try {
         JsonObject root = new JsonObject();
         root.addProperty("entityId", this.bossEntityId);
         root.addProperty("samples", bossSamples.size());
         root.addProperty("transitions", transitions);
         root.addProperty("blended", blended);
         root.addProperty("pingPong", pingPong);
         root.add("handoffs", arr);
         Path out = Path.of("qa-reports", "pose-handoff-trace.json");
         Files.createDirectories(out.getParent());
         Files.writeString(out, root.toString());
      } catch (Exception var14) {
      }
   }

   private static boolean serverBool(Minecraft mc, Function<ServerPlayer, Boolean> fn) {
      try {
         return Boolean.TRUE.equals(HageQa.onServer(mc, fn::apply));
      } catch (Exception var3) {
         return false;
      }
   }
}
