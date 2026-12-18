package com.blockclover.client.qa.scenario;

import com.blockclover.client.magic.unlock.UnlockMoment;
import com.blockclover.client.npc.PersonMotion;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.people.TownResidentDirector;
import com.blockclover.quest.people.TownResidentPerson;
import com.blockclover.quest.people.TownResidentRules;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.arguments.EntityAnchorArgument.Anchor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FarmlandBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Pre;

public final class HageWaveTwoScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final int BENCH_TICKS = 200;
   private static final int GAIT_TRACE_TICKS = 360;
   private volatile boolean recording;
   private boolean tickStarted;
   private long tickStartNs;
   private final AtomicInteger recordedTicks = new AtomicInteger();
   private final ConcurrentLinkedQueue<Long> tickNanos = new ConcurrentLinkedQueue<>();
   private final Set<String> observedTools = new HashSet<>();
   private final Set<String> vanillaViolations = new HashSet<>();
   private final Set<Double> observedSpeeds = new HashSet<>();
   private final Set<String> observedMoveTakes = new HashSet<>();
   private final Map<UUID, HageWaveTwoScenario.GaitTrace> gaitTraces = new HashMap<>();
   private volatile long gaitTraceStartTick = Long.MIN_VALUE;
   private boolean pannedToJoggers;
   private double walkSpeedSum;
   private double runSpeedSum;
   private double sprintSpeedSum;
   private int walkSpeedSamples;
   private int runSpeedSamples;
   private int sprintSpeedSamples;
   private int peakResidents;
   private int totalRunTicks;
   private int totalSprintTicks;
   private Consumer<Pre> preListener;
   private Consumer<Post> postListener;

   @Override
   public String description() {
      return "Hage Wave 2: walkable Sunken Skull Crypt stairs, custom chore tools & hand-bone grips, grounded off-road chores, varied speeds/sprinting Unreal run takes, and 200-tick server benchmark";
   }

   @Override
   public long timeoutSeconds() {
      return 360L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("world_loaded", ANY, 0.0F, 90.0F, mc -> {
         dismissOverlays(mc);
         return mc.player != null && mc.level != null && mc.getSingleplayerServer() != null;
      });
      s.command("set_morning", ANY, 0.05F, "execute in blockclover:hage run time set 2500");
      s.action("prepare_player", ANY, 0.05F, (mc, log) -> {
         mc.options.renderDistance().set(8);
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         mc.options.broadcastOptions();
         HageQa.onServer(mc, p -> {
            p.setGameMode(GameType.CREATIVE);
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
            QuestQa.reset(p);
            QuestQa.month(p, "may");
            return null;
         });
      });
      s.action(
         "crypt_entrance_and_walk_check",
         ANY,
         0.1F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               ServerLevel hage = HageQa.hage(p);

               for (int cx = -30; cx <= -29; cx++) {
                  for (int cz = 1; cz <= 3; cz++) {
                     hage.getChunk(cx, cz);
                  }
               }

               int stairOk = 0;
               int blockedCells = 0;

               for (int step = 0; step < 16; step++) {
                  int wz = 28 + step;
                  int sy = 54 - step;

                  for (int wx = -467; wx <= -465; wx++) {
                     BlockState st = hage.getBlockState(new BlockPos(wx, sy, wz));
                     if (st.getBlock() instanceof StairBlock) {
                        stairOk++;
                     } else {
                        blockedCells++;
                     }

                     for (int dy = 1; dy <= 4; dy++) {
                        BlockPos headPos = new BlockPos(wx, sy + dy, wz);
                        if (!hage.getBlockState(headPos).getCollisionShape(hage, headPos).isEmpty()) {
                           blockedCells++;
                        }
                     }
                  }
               }

               int walkStepsOk = 0;
               int walkStepsTotal = 0;

               for (int wz = 26; wz <= 45; wz++) {
                  double standY = wz <= 27 ? 55.0 : (wz <= 43 ? 55.0 - (wz - 28) : 39.0);
                  AABB box = new AABB(-465.8, standY, wz + 0.2, -465.2, standY + 1.8, wz + 0.8);
                  walkStepsTotal++;
                  if (hage.noCollision(box)) {
                     walkStepsOk++;
                  }
               }

               HageQa.result(
                  log,
                  "crypt_stairs_16_continuous_walkable",
                  stairOk == 48 && blockedCells == 0 && walkStepsOk == walkStepsTotal,
                  "stairOk=" + stairOk + "/48 blocked=" + blockedCells + " walkAABB=" + walkStepsOk + "/" + walkStepsTotal
               );
               tp(hage, p, new Vec3(-465.5, 55.0, 26.2), new Vec3(-465.5, 48.0, 35.0));
               return null;
            }
         )
      );
      s.waitFor("settled_crypt_top", ANY, 0.25F, 25.0F, HageQa.settled(-465.5, 26.2, 2));
      s.capture("01_crypt_stairs_top", ANY, 0.2F);
      s.action("crypt_mid_stairwell", ANY, 0.1F, (mc, log) -> HageQa.onServer(mc, p -> {
         tp(HageQa.hage(p), p, new Vec3(-465.5, 47.0, 36.5), new Vec3(-465.5, 39.8, 45.5));
         return null;
      }));
      s.waitFor("settled_crypt_mid", ANY, 0.2F, 15.0F, HageQa.settled(-465.5, 36.5, 2));
      s.capture("02_crypt_stairs_mid", ANY, 0.2F);
      s.action("crypt_room1_landing", ANY, 0.1F, (mc, log) -> HageQa.onServer(mc, p -> {
         tp(HageQa.hage(p), p, new Vec3(-465.5, 39.0, 45.2), new Vec3(-465.5, 46.5, 34.0));
         return null;
      }));
      s.waitFor("settled_crypt_bottom", ANY, 0.2F, 15.0F, HageQa.settled(-465.5, 45.2, 2));
      s.capture("03_crypt_room1_landing", ANY, 0.2F);
      s.action("enter_hage_and_start_bench", ANY, 0.1F, (mc, log) -> HageQa.onServer(mc, p -> {
         ServerLevel hage = HageQa.hage(p);
         tp(hage, p, new Vec3(-12.5, 73.0, 14.5), new Vec3(-6.0, 74.2, 28.0));
         this.tickNanos.clear();
         this.recordedTicks.set(0);
         this.tickStarted = false;
         this.observedTools.clear();
         this.vanillaViolations.clear();
         this.observedSpeeds.clear();
         this.observedMoveTakes.clear();
         this.gaitTraces.clear();
         this.gaitTraceStartTick = Long.MIN_VALUE;
         this.pannedToJoggers = false;
         this.walkSpeedSum = this.runSpeedSum = this.sprintSpeedSum = 0.0;
         this.walkSpeedSamples = this.runSpeedSamples = this.sprintSpeedSamples = 0;
         this.peakResidents = 0;
         this.totalRunTicks = 0;
         this.totalSprintTicks = 0;
         this.recording = true;
         this.preListener = ev -> {
            if (this.recording) {
               this.tickStartNs = System.nanoTime();
               this.tickStarted = true;
            }
         };
         this.postListener = ev -> {
            if (this.recording && this.tickStarted) {
               this.tickStarted = false;
               this.tickNanos.add(System.nanoTime() - this.tickStartNs);
               int count = this.recordedTicks.incrementAndGet();
               List<TownResidentPerson> active = TownResidentDirector.activeResidents("hage");
               if (active.size() > this.peakResidents) {
                  this.peakResidents = active.size();
               }

               for (TownResidentPerson r : active) {
                  if (r.routeBaseSpeed() > 0.0) {
                     this.observedSpeeds.add(Math.round(r.routeBaseSpeed() * 100.0) / 100.0);
                  }

                  ItemStack held = r.getMainHandItem();
                  if (!held.isEmpty()) {
                     Identifier id = BuiltInRegistries.ITEM.getKey(held.getItem());
                     this.observedTools.add(id.toString());
                     if (!"blockclover".equals(id.getNamespace())) {
                        this.vanillaViolations.add(r.slotId() + ":" + id);
                     }
                  }
               }

               if (count >= 200) {
                  this.recording = false;
                  this.unregisterBenchListeners();
               }
            }
         };
         NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, false, Pre.class, this.preListener);
         NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, Post.class, this.postListener);
         return null;
      }));
      s.waitFor("collect_200_ticks_and_sample_client_takes", ANY, 0.05F, 45.0F, mc -> {
         dismissOverlays(mc);
         if (mc.level == null) {
            return false;
         } else {
            long nowTick = mc.level.getGameTime();
            if (this.gaitTraceStartTick == Long.MIN_VALUE) {
               this.gaitTraceStartTick = nowTick;
            }

            if (!this.pannedToJoggers && nowTick - this.gaitTraceStartTick >= 200L && mc.player != null) {
               this.pannedToJoggers = true;
               mc.player.lookAt(Anchor.EYES, new Vec3(18.0, 75.0, -10.0));
            }

            for (Entity e : mc.level.entitiesForRendering()) {
               if (e instanceof CloverPerson cp && cp.npcId().isEmpty() && cp.tickCount - PersonMotion.lastUpdateTick(cp) <= 1) {
                  String take = PersonMotion.take(cp);
                  HageWaveTwoScenario.GaitTrace tr = this.gaitTraces.computeIfAbsent(cp.getUUID(), ignored -> new HageWaveTwoScenario.GaitTrace());
                  if (nowTick != tr.lastSampleTick) {
                     tr.lastSampleTick = nowTick;
                     boolean isMove = take != null && (take.contains("walk") || take.contains("run"));
                     if (isMove) {
                        this.observedMoveTakes.add(take);
                        tr.moveSamples++;
                        if (!tr.wasMoving && tr.lastIdleStartTick != Long.MIN_VALUE && nowTick - tr.lastIdleStartTick < 6L) {
                           tr.moveIdleFlickers++;
                        }

                        tr.wasMoving = true;
                        if (tr.lastTake == null) {
                           tr.lastTake = take;
                           tr.lastChangeTick = nowTick;
                           tr.steadyTicks = 1;
                        } else if (!take.equals(tr.lastTake)) {
                           long dt = nowTick - tr.lastChangeTick;
                           tr.gaitSwitches++;
                           if (dt < 20L) {
                              tr.rapidToggles++;
                           }

                           if (take.equals(tr.prevTake) && nowTick - tr.prevChangeTick < 50L) {
                              tr.roundTripFlickers++;
                           }

                           tr.prevTake = tr.lastTake;
                           tr.prevChangeTick = tr.lastChangeTick;
                           tr.lastTake = take;
                           tr.lastChangeTick = nowTick;
                           tr.steadyTicks = 1;
                        } else {
                           tr.steadyTicks++;
                           if (tr.steadyTicks >= 15) {
                              double spd = PersonMotion.smoothedSpeed(cp);
                              if (take.contains("run_fast")) {
                                 this.sprintSpeedSum += spd;
                                 this.sprintSpeedSamples++;
                              } else if (take.contains("run")) {
                                 this.runSpeedSum += spd;
                                 this.runSpeedSamples++;
                              } else if (take.contains("walk")) {
                                 this.walkSpeedSum += spd;
                                 this.walkSpeedSamples++;
                              }
                           }
                        }
                     } else {
                        if (tr.wasMoving) {
                           tr.lastIdleStartTick = nowTick;
                           tr.wasMoving = false;
                        }

                        tr.lastTake = null;
                        tr.prevTake = null;
                        tr.steadyTicks = 0;
                     }
                  }
               }
            }

            return this.recordedTicks.get() >= 200 && nowTick - this.gaitTraceStartTick >= 360L;
         }
      });
      s.action(
         "finish_bench_and_verify_speeds_and_tools",
         ANY,
         0.1F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               this.recording = false;
               this.unregisterBenchListeners();

               for (TownResidentPerson r : TownResidentDirector.activeResidents("hage")) {
                  this.totalRunTicks = this.totalRunTicks + r.runTicksCompleted();
                  this.totalSprintTicks = this.totalSprintTicks + r.sprintTicksCompleted();
               }

               List<Long> sorted = new ArrayList<>(this.tickNanos);
               Collections.sort(sorted);
               double sumMs = 0.0;

               for (long ns : sorted) {
                  sumMs += ns / 1000000.0;
               }

               double avgMs = sorted.isEmpty() ? 0.0 : sumMs / sorted.size();
               double p95Ms = sorted.isEmpty()
                  ? 0.0
                  : sorted.get((int)Math.min((double)(sorted.size() - 1), Math.floor(sorted.size() * 0.95))).longValue() / 1000000.0;
               double maxMs = sorted.isEmpty() ? 0.0 : sorted.getLast().longValue() / 1000000.0;
               boolean runTakeObserved = this.observedMoveTakes.stream().anyMatch(t -> t.contains("run"));
               int tracedMovingResidents = 0;
               int totalMoveSamples = 0;
               int totalGaitSwitches = 0;
               int totalRapidToggles = 0;
               int totalRoundTripFlickers = 0;
               int totalIdleFlickers = 0;

               for (HageWaveTwoScenario.GaitTrace tr : this.gaitTraces.values()) {
                  if (tr.moveSamples > 0) {
                     tracedMovingResidents++;
                  }

                  totalMoveSamples += tr.moveSamples;
                  totalGaitSwitches += tr.gaitSwitches;
                  totalRapidToggles += tr.rapidToggles;
                  totalRoundTripFlickers += tr.roundTripFlickers;
                  totalIdleFlickers += tr.moveIdleFlickers;
               }

               double walkAvg = this.walkSpeedSamples > 0 ? this.walkSpeedSum / this.walkSpeedSamples : 0.0;
               double runAvg = this.runSpeedSamples > 0 ? this.runSpeedSum / this.runSpeedSamples : 0.0;
               double sprintAvg = this.sprintSpeedSamples > 0 ? this.sprintSpeedSum / this.sprintSpeedSamples : 0.0;
               boolean walkSlideOk = this.walkSpeedSamples >= 50 && walkAvg >= 1.04 && walkAvg <= 1.62;
               boolean runSlideOk = this.runSpeedSamples >= 20 && runAvg >= 2.75 && runAvg <= 4.3;
               boolean sprintSlideOk = this.sprintSpeedSamples >= 10 && sprintAvg >= 5.13 && sprintAvg <= 8.03;
               HageQa.result(
                  log,
                  "zero_vanilla_tools_on_residents",
                  this.vanillaViolations.isEmpty() && !this.observedTools.isEmpty(),
                  "customTools=" + this.observedTools + " vanillaViolations=" + this.vanillaViolations
               );
               HageQa.result(
                  log,
                  "varied_walk_speeds_and_live_sprinting",
                  this.observedSpeeds.size() >= 6 && this.totalRunTicks >= 40 && this.totalSprintTicks >= 15 && runTakeObserved,
                  "distinctSpeeds="
                     + this.observedSpeeds.size()
                     + " speeds="
                     + this.observedSpeeds
                     + " runTicks="
                     + this.totalRunTicks
                     + " sprintTicks="
                     + this.totalSprintTicks
                     + " moveTakes="
                     + this.observedMoveTakes
               );
               HageQa.result(
                  log,
                  "gait_stability_zero_rapid_toggles_and_foot_slide",
                  tracedMovingResidents >= 5
                     && totalMoveSamples >= 300
                     && totalRapidToggles == 0
                     && totalRoundTripFlickers == 0
                     && totalIdleFlickers == 0
                     && walkSlideOk
                     && runSlideOk
                     && sprintSlideOk,
                  String.format(
                     "residents=%d moveSamples=%d switches=%d rapidToggles=%d flickers=%d idleFlickers=%d walkAvg=%.2fb/s(%d) runAvg=%.2fb/s(%d) sprintAvg=%.2fb/s(%d)",
                     tracedMovingResidents,
                     totalMoveSamples,
                     totalGaitSwitches,
                     totalRapidToggles,
                     totalRoundTripFlickers,
                     totalIdleFlickers,
                     walkAvg,
                     this.walkSpeedSamples,
                     runAvg,
                     this.runSpeedSamples,
                     sprintAvg,
                     this.sprintSpeedSamples
                  )
               );
               HageQa.result(
                  log,
                  "server_tick_bench_200t",
                  sorted.size() >= 200 && avgMs < 15.0 && p95Ms < 25.0,
                  String.format("ticks=%d peakResidents=%d avg=%.2fms p95=%.2fms max=%.2fms", sorted.size(), this.peakResidents, avgMs, p95Ms, maxMs)
               );
               return null;
            }
         )
      );
      this.captureResidentChore(
         s,
         "hage_chore_woodchopper_north",
         "04_woodchopper_h07_stump",
         new Vec3(-13.8, 73.0, -35.8),
         new Vec3(-11.0, 74.0, -36.5),
         "blockclover:hage_wood_axe",
         (hage, r) -> hage.getBlockState(new BlockPos(-11, 73, -36)).is(Blocks.STRIPPED_SPRUCE_LOG)
            && r.position().distanceTo(new Vec3(-11.5, 73.0, -36.5)) <= 5.5
      );
      this.captureResidentChore(
         s,
         "hage_chore_washing_south",
         "05_washer_h14_cauldron",
         new Vec3(12.2, 73.0, 44.2),
         new Vec3(15.2, 74.0, 42.5),
         "blockclover:hage_laundry_basket",
         (hage, r) -> hage.getBlockState(new BlockPos(15, 73, 43)).is(Blocks.WATER_CAULDRON) && r.position().distanceTo(new Vec3(15.5, 73.0, 43.5)) <= 5.5
      );
      this.captureResidentChore(
         s,
         "hage_chore_well_water",
         "06_well_water_pail",
         new Vec3(-2.6, 73.0, -5.2),
         new Vec3(0.5, 74.0, -2.5),
         "blockclover:hage_water_pail",
         (hage, r) -> r.position().subtract(4.5, r.getY(), 12.0).horizontalDistance() <= 22.0
      );
      this.captureResidentChore(
         s,
         "hage_chore_sweeper_west",
         "07_sweeper_h02_stoop",
         new Vec3(-36.5, 72.0, 9.2),
         new Vec3(-39.5, 73.0, 11.2),
         "blockclover:hage_yard_broom",
         (hage, r) -> r.position().distanceTo(new Vec3(-39.0, 72.0, 11.5)) <= 4.0
      );
      this.captureResidentChore(
         s,
         "hage_chore_field_hoer_west",
         "08_west_field_hoe",
         new Vec3(-74.5, 73.0, 68.0),
         new Vec3(-79.0, 74.0, 71.5),
         "blockclover:hage_farm_hoe",
         (hage, r) -> hasNearbyFarmland(hage, r.blockPosition(), 3)
      );
      this.captureResidentChore(
         s,
         "hage_chore_field_hoer_south",
         "09_south_field_sickle",
         new Vec3(-63.5, 73.0, 122.0),
         new Vec3(-59.5, 74.0, 126.0),
         "blockclover:hage_farm_sickle",
         (hage, r) -> hasNearbyFarmland(hage, r.blockPosition(), 3)
      );
      s.action("frame_sprinting_child", ANY, 0.1F, (mc, log) -> HageQa.onServer(mc, p -> {
         ServerLevel hage = HageQa.hage(p);
         tp(hage, p, new Vec3(-22.5, 73.0, 44.5), new Vec3(-12.0, 74.0, 52.0));
         return null;
      }));
      s.waitFor(
         "wait_sprinting_child_spawn",
         ANY,
         0.15F,
         20.0F,
         mc -> {
            dismissOverlays(mc);
            return serverBool(
               mc,
               p -> TownResidentDirector.activeResidents("hage")
                  .stream()
                  .anyMatch(r -> "hage_sw_cottages_walk".equals(r.slotId()) || "hage_south_lane_market_walk".equals(r.slotId()))
            );
         }
      );
      s.action(
         "look_at_sprinting_child",
         ANY,
         0.1F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               ServerLevel hage = HageQa.hage(p);
               TownResidentPerson runner = TownResidentDirector.activeResidents("hage")
                  .stream()
                  .filter(
                     r -> ("hage_sw_cottages_walk".equals(r.slotId()) || "hage_south_lane_market_walk".equals(r.slotId()))
                        && TownResidentRules.isRunningPace(r.activePace())
                  )
                  .findFirst()
                  .orElseGet(
                     () -> TownResidentDirector.activeResidents("hage")
                        .stream()
                        .filter(r -> "hage_sw_cottages_walk".equals(r.slotId()) || "hage_south_lane_market_walk".equals(r.slotId()))
                        .findFirst()
                        .orElse(null)
                  );
               boolean ok = runner != null && runner.runTicksCompleted() > 0;
               if (runner != null) {
                  Vec3 rPos = runner.position();
                  tp(hage, p, new Vec3(rPos.x + 3.4, rPos.y + 0.6, rPos.z + 3.4), runner.getEyePosition());
               }

               HageQa.result(
                  log,
                  "sprinting_child_framed",
                  ok,
                  runner == null
                     ? "missing"
                     : runner.slotId()
                        + " pace="
                        + runner.activePace()
                        + " runTicks="
                        + runner.runTicksCompleted()
                        + " sprintTicks="
                        + runner.sprintTicksCompleted()
               );
               return null;
            }
         )
      );
      s.capture("10_sprinting_child_run", ANY, 0.25F);
      s.done(ANY, 0.1F);
   }

   private void captureResidentChore(
      ClientAudit.Script s,
      String slotId,
      String shotName,
      Vec3 fallbackCam,
      Vec3 fallbackLook,
      String expectedToolId,
      BiPredicate<ServerLevel, TownResidentPerson> anchorCheck
   ) {
      s.action("approach_" + slotId, ANY, 0.1F, (mc, log) -> HageQa.onServer(mc, p -> {
         tp(HageQa.hage(p), p, fallbackCam, fallbackLook);
         return null;
      }));
      s.waitFor(
         "spawn_" + slotId,
         ANY,
         0.15F,
         25.0F,
         mc -> {
            dismissOverlays(mc);
            return serverBool(
               mc,
               p -> TownResidentDirector.activeResidents("hage")
                  .stream()
                  .anyMatch(r -> slotId.equals(r.slotId()) && (!r.chore().isEmpty() || r.tickCount >= 90))
            );
         }
      );
      s.action(
         "verify_and_frame_" + slotId,
         ANY,
         0.1F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               ServerLevel hage = HageQa.hage(p);
               p.getAbilities().flying = true;
               p.onUpdateAbilities();
               TownResidentPerson r = TownResidentDirector.activeResidents("hage").stream().filter(x -> slotId.equals(x.slotId())).findFirst().orElse(null);
               if (r == null) {
                  HageQa.result(log, "chore_grounded_" + slotId, false, "not active");
                  return null;
               } else {
                  ItemStack held = r.getMainHandItem();
                  String heldId = held.isEmpty() ? "empty" : BuiltInRegistries.ITEM.getKey(held.getItem()).toString();
                  boolean anchorOk = anchorCheck.test(hage, r);
                  boolean toolOk = expectedToolId.equals(heldId);
                  Vec3 rPos = r.position();
                  double rad = Math.toRadians(r.getYRot());
                  double fx = -Math.sin(rad);
                  double fz = Math.cos(rad);
                  double cx = rPos.x + fx * 1.9 - fz * 1.65;
                  double cz = rPos.z + fz * 1.9 + fx * 1.65;
                  tp(hage, p, new Vec3(cx, rPos.y + 0.45, cz), new Vec3(rPos.x + fx * 0.3, rPos.y + 1.0, rPos.z + fz * 0.3));
                  HageQa.result(
                     log,
                     "chore_grounded_" + slotId,
                     toolOk && anchorOk,
                     "held="
                        + heldId
                        + " expected="
                        + expectedToolId
                        + " chore="
                        + r.chore()
                        + " at="
                        + r.blockPosition().toShortString()
                        + " anchorOk="
                        + anchorOk
                  );
                  return null;
               }
            }
         )
      );
      s.waitFor("settled_" + slotId, ANY, 0.35F, 15.0F, mc -> {
         dismissOverlays(mc);
         return true;
      });
      s.capture(shotName, ANY, 0.25F);
   }

   private void unregisterBenchListeners() {
      Consumer<Pre> pre = this.preListener;
      Consumer<Post> post = this.postListener;
      this.preListener = null;
      this.postListener = null;
      if (pre != null) {
         NeoForge.EVENT_BUS.unregister(pre);
      }

      if (post != null) {
         NeoForge.EVENT_BUS.unregister(post);
      }
   }

   private static boolean hasNearbyFarmland(ServerLevel level, BlockPos center, int radius) {
      for (int dz = -radius; dz <= radius; dz++) {
         for (int dx = -radius; dx <= radius; dx++) {
            for (int dy = -2; dy <= 1; dy++) {
               if (level.getBlockState(center.offset(dx, dy, dz)).getBlock() instanceof FarmlandBlock) {
                  return true;
               }
            }
         }
      }

      return false;
   }

   private static void tp(ServerLevel level, ServerPlayer player, Vec3 pos, Vec3 lookAt) {
      level.getChunkAt(BlockPos.containing(pos));
      player.teleportTo(level, pos.x, pos.y, pos.z, Set.of(), player.getYRot(), player.getXRot(), true);
      player.fallDistance = 0.0;
      player.lookAt(Anchor.EYES, lookAt);
   }

   private static boolean serverBool(Minecraft mc, Function<ServerPlayer, Boolean> fn) {
      try {
         return Boolean.TRUE.equals(HageQa.onServer(mc, fn));
      } catch (Exception var3) {
         throw new IllegalStateException(var3);
      }
   }

   private static void dismissOverlays(Minecraft mc) {
      RoadQuestScenario.closeChapterCards(mc);
      if (UnlockMoment.active()) {
         try {
            ClientAudit.Script.tapKey(mc, 257);
         } catch (ReflectiveOperationException var2) {
         }
      }
   }

   private static final class GaitTrace {
      String lastTake;
      String prevTake;
      long lastSampleTick = Long.MIN_VALUE;
      long lastChangeTick = Long.MIN_VALUE;
      long prevChangeTick = Long.MIN_VALUE;
      long lastIdleStartTick = Long.MIN_VALUE;
      boolean wasMoving;
      int steadyTicks;
      int moveSamples;
      int gaitSwitches;
      int rapidToggles;
      int roundTripFlickers;
      int moveIdleFlickers;
   }
}
