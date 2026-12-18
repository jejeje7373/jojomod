package com.blockclover.client.qa.scenario;

import com.blockclover.bench.FrameTimeRules;
import com.blockclover.client.bench.FrameSampler;
import com.blockclover.client.camera.CloverTaskCamera;
import com.blockclover.client.magic.vfx.CloverMoveVfxRenderer;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.skill.ClientSkills;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.network.BenchStartPayload;
import com.blockclover.network.CastStartPayload;
import com.blockclover.skill.CloverSkills;
import com.blockclover.skill.SkillCastSyncPayload;
import com.blockclover.skill.SkillCuePayload;
import com.blockclover.skill.SkillCueState;
import com.blockclover.skill.SkillTrackerSyncPayload;
import com.blockclover.skill.SkillTreeDef;
import com.blockclover.skill.SkillTrees;
import com.google.gson.GsonBuilder;
import com.mojang.authlib.GameProfile;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.CameraType;
import net.minecraft.client.InactivityFpsLimit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Entity.RemovalReason;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

public final class SkillTreeBenchScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final double ANCHOR_X = 960.5;
   private static final double ANCHOR_Y = -60.0;
   private static final double ANCHOR_Z = 960.5;
   private static final int WARMUP_S = 3;
   private static final int SAMPLE_S = 8;
   private static final List<SkillTreeBenchScenario.PeerSpec> SPECS = List.of(
      new SkillTreeBenchScenario.PeerSpec(
         "magna", "magna_exploding_fireball", List.of("wind_charge", "cold_cuff_cut", "singe_the_hem_cut", "cinder_return_refund"), -3.6, 6.2
      ),
      new SkillTreeBenchScenario.PeerSpec(
         "noelle", "noelle_sea_dragons_waterball", List.of("precision_tier_3", "sharp_contact", "tell_royal", "ribbon"), -2.2, 7.0
      ),
      new SkillTreeBenchScenario.PeerSpec(
         "yuno", "yuno_towering_tornado", List.of("caster_heel_wash", "caster_heel_curl", "sweeping_sleeves", "hunted_prey"), -0.7, 7.5
      ),
      new SkillTreeBenchScenario.PeerSpec(
         "mimosa", "mimosa_flowerbud_shot", List.of("walk_beside_me", "gardeners_pace", "first_petal", "briar_mouth"), 0.8, 7.5
      ),
      new SkillTreeBenchScenario.PeerSpec("sekke", "sekke_mana_blast", List.of("shedding_brass", "heel_glove_spend", "brass_recoil", "needle_eye"), 2.3, 7.0),
      new SkillTreeBenchScenario.PeerSpec("heath", "heath_heavenly_ice_fang", List.of("dial_claim", "dial_armed", "dial_brace", "held_stamp"), 3.7, 6.2)
   );
   private final List<RemotePlayer> peers = new ArrayList<>();
   private int targetId = -1;
   private final Map<String, Object> report = new LinkedHashMap<>();
   private volatile FrameSampler.Sample lastSample;
   private int phasePeakLive;
   private int phasePeakQuads;
   private boolean sawShaderPack;
   private long lastPulseTick = -10000L;
   private ParticleStatus savedParticles;

   @Override
   public String description() {
      return "Skill tree client performance benchmark: OFF vs ON FPS/spikes, Solas+DH compatibility, particle caps, and long-fight memory";
   }

   @Override
   public long timeoutSeconds() {
      return 420L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      HageQa.allPages(s);
      s.command("difficulty_peaceful", GAME, 0.2F, "difficulty peaceful");
      s.command("noon", GAME, 0.2F, "time set noon");
      s.command("clear_weather", GAME, 0.1F, "weather clear");
      s.command("clear_mobs", GAME, 0.2F, "kill @e[type=!minecraft:player]");
      s.action("stage_bench", GAME, 0.4F, (mc, x) -> {
         Options opts = mc.options;
         this.savedParticles = (ParticleStatus)opts.particles().get();
         opts.enableVsync().set(false);
         opts.framerateLimit().set(260);
         opts.inactivityFpsLimit().set(InactivityFpsLimit.MINIMIZED);
         opts.particles().set(ParticleStatus.ALL);
         opts.broadcastOptions();
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         CloverTaskCamera.setQaAllowFirstPerson(true);
         HageQa.onServer(mc, player -> {
            player.setGameMode(GameType.CREATIVE);
            player.getAbilities().flying = false;
            player.onUpdateAbilities();
            ServerLevel overworld = player.level().getServer().overworld();
            player.teleportTo(overworld, 960.5, -60.0, 960.5, Set.of(), 0.0F, 4.0F, true);
            player.setYBodyRot(0.0F);
            player.setYHeadRot(0.0F);
            CloverGrimoires.Book magna = CloverGrimoires.book("magna");
            if (magna != null) {
               CloverPlayerGrimoire.bind(player, magna);
            }

            Husk target = (Husk)EntityTypes.HUSK.create(overworld, EntitySpawnReason.COMMAND);
            if (target != null) {
               target.setNoAi(true);
               target.setPersistenceRequired();
               target.snapTo(960.5, -60.0, 972.0, 180.0F, 0.0F);
               overworld.addFreshEntity(target);
               this.targetId = target.getId();
            }

            return null;
         });
         this.spawnPeers(mc);
         this.report.put("renderer", mc.getWindow().getWidth() + "x" + mc.getWindow().getHeight());
         this.report.put("render_distance", opts.renderDistance().get());
      });
      s.waitFor(
         "chunks_ready",
         GAME,
         0.3F,
         15.0F,
         mc -> mc.level != null
            && mc.player != null
            && !this.peers.isEmpty()
            && mc.level.getChunkSource().hasChunk((int)Math.floor(960.5) >> 4, (int)Math.floor(960.5) >> 4)
      );
      this.scheduleSamplePhase(s, "baseline_off", false, false);
      this.scheduleSamplePhase(s, "skills_on", true, false);
      this.scheduleCapPhase(s, "cap_all", ParticleStatus.ALL, 2048);
      this.scheduleCapPhase(s, "cap_decreased", ParticleStatus.DECREASED, 1024);
      this.scheduleCapPhase(s, "cap_minimal", ParticleStatus.MINIMAL, 512);
      this.scheduleLongFightPhase(s);
      s.action("write_bench_report", GAME, 0.2F, (mc, x) -> {
         this.report.put("pack_in_use", this.sawShaderPack || CloverMoveVfxRenderer.packInUse());
         this.report.put("status", "passed");

         try {
            Path out = x.output().resolve("skill-tree-bench.json");
            Files.createDirectories(out.getParent());
            Files.writeString(out, new GsonBuilder().setPrettyPrinting().create().toJson(this.report));
            x.log("wrote skill-tree-bench.json: " + out);
         } catch (IOException var4) {
            x.fail("Could not write skill-tree-bench.json: " + var4);
         }
      });
      s.action("cleanup_bench", GAME, 0.2F, (mc, x) -> this.cleanup(mc));
      s.done(GAME, 0.3F);
   }

   private void scheduleSamplePhase(ClientAudit.Script s, String phaseName, boolean skillsOn, boolean overload) {
      s.action(phaseName + "_start", GAME, 0.1F, (mc, x) -> {
         this.lastSample = null;
         this.phasePeakLive = 0;
         this.phasePeakQuads = 0;
         this.lastPulseTick = -10000L;
         mc.options.particles().set(ParticleStatus.ALL);
         mc.options.broadcastOptions();
         HageQa.onServer(mc, player -> {
            CloverSkills.setRuntimeOverride(skillsOn);
            CloverSkills.onContextChanged(player);
            this.syncPeersFromServer(player, skillsOn);
            return null;
         });
         this.pulseEffects(mc, skillsOn, overload);
         FrameSampler.start(new BenchStartPayload(this.peers.size(), 7, 3, 8, false), new FrameSampler.Hooks() {
            {
               Objects.requireNonNull(SkillTreeBenchScenario.this);
            }

            @Override
            public void sampleStarted() {
               SkillTreeBenchScenario.this.phasePeakLive = 0;
               SkillTreeBenchScenario.this.phasePeakQuads = 0;
            }

            @Override
            public void done(FrameSampler.Sample sample) {
               SkillTreeBenchScenario.this.lastSample = sample;
            }
         });
      });
      s.waitFor(phaseName + "_sample", GAME, 0.05F, 26.0F, mc -> {
         if (mc.level != null) {
            long now = mc.level.getGameTime();
            this.phasePeakLive = Math.max(this.phasePeakLive, CloverMoveVfxRenderer.lastLive());
            this.phasePeakQuads = Math.max(this.phasePeakQuads, CloverMoveVfxRenderer.lastQuads());
            this.sawShaderPack = this.sawShaderPack | CloverMoveVfxRenderer.packInUse();
            if (this.lastPulseTick < 0L || now - this.lastPulseTick >= 12L) {
               this.lastPulseTick = now;
               this.pulseEffects(mc, skillsOn, overload);
            }
         }

         return this.lastSample != null && !FrameSampler.running();
      });
      s.action(
         phaseName + "_record",
         GAME,
         0.1F,
         (mc, x) -> {
            FrameSampler.Sample sm = this.lastSample;
            if (sm == null) {
               x.fail(phaseName + ": missing FrameSampler sample");
            } else {
               FrameTimeRules.Summary f = sm.frames();
               Map<String, Object> row = new LinkedHashMap<>();
               row.put("frames", f.frames());
               row.put("seconds", round2(f.seconds()));
               row.put("avgFps", round2(f.avgFps()));
               row.put("avgMs", round3(f.avgMs()));
               row.put("medianMs", round3(f.medianMs()));
               row.put("p99Ms", round3(f.p99Ms()));
               row.put("low1Fps", round2(f.low1Fps()));
               row.put("minMs", round3(f.minMs()));
               row.put("maxMs", round3(f.maxMs()));
               row.put("gpuAvgMs", round3(sm.gpu().avgMs()));
               row.put("gpuP99Ms", round3(sm.gpu().p99Ms()));
               row.put("drawCallsAvg", round2(sm.drawCallsAvg()));
               row.put("peakLiveParticles", this.phasePeakLive);
               row.put("peakQuads", this.phasePeakQuads);
               row.put("packInUse", this.sawShaderPack || CloverMoveVfxRenderer.packInUse());
               row.put("clientMaps", ClientSkills.diagnosticSizes());
               row.put("activeCueSpans", CloverMoveVfxRenderer.activeSkillCueSpans());
               this.report.put(phaseName, row);
               if (this.phasePeakLive <= 0 || skillsOn && CloverMoveVfxRenderer.activeSkillCueSpans() <= 0) {
                  x.fail(
                     phaseName + ": expected active particles/cues (live=" + this.phasePeakLive + " spans=" + CloverMoveVfxRenderer.activeSkillCueSpans() + ")"
                  );
               }

               x.log(
                  String.format(
                     Locale.ROOT,
                     "%s: fps=%.1f avg=%.2fms med=%.2fms p99=%.2fms low1=%.1ffps max=%.2fms live=%d quads=%d pack=%s",
                     phaseName,
                     f.avgFps(),
                     f.avgMs(),
                     f.medianMs(),
                     f.p99Ms(),
                     f.low1Fps(),
                     f.maxMs(),
                     this.phasePeakLive,
                     this.phasePeakQuads,
                     CloverMoveVfxRenderer.packInUse()
                  )
               );
            }
         }
      );
   }

   private void scheduleCapPhase(ClientAudit.Script s, String phaseName, ParticleStatus status, int expectedCap) {
      int[] observedFrames = new int[]{0};
      int[] peakLive = new int[]{0};
      int[] peakQuads = new int[]{0};
      int[] observedCap = new int[]{0};
      s.action(phaseName + "_setup", GAME, 0.1F, (mc, x) -> {
         observedFrames[0] = 0;
         peakLive[0] = 0;
         peakQuads[0] = 0;
         observedCap[0] = 0;
         this.lastPulseTick = -10000L;
         mc.options.particles().set(status);
         mc.options.broadcastOptions();
         HageQa.onServer(mc, player -> {
            CloverSkills.setRuntimeOverride(Boolean.TRUE);
            this.syncPeersFromServer(player, true);
            return null;
         });
         this.pulseEffects(mc, true, true);
      });
      s.waitFor(phaseName + "_measure", GAME, 0.05F, 10.0F, mc -> {
         if (mc.level == null) {
            return false;
         } else {
            long now = mc.level.getGameTime();
            if (this.lastPulseTick < 0L || now - this.lastPulseTick >= 8L) {
               this.lastPulseTick = now;
               this.pulseEffects(mc, true, true);
            }

            observedFrames[0]++;
            peakLive[0] = Math.max(peakLive[0], CloverMoveVfxRenderer.lastLive());
            peakQuads[0] = Math.max(peakQuads[0], CloverMoveVfxRenderer.lastQuads());
            observedCap[0] = CloverMoveVfxRenderer.lastLiveCap();
            return observedFrames[0] >= 45;
         }
      });
      s.action(
         phaseName + "_verify",
         GAME,
         0.05F,
         (mc, x) -> {
            boolean capOk = observedCap[0] == expectedCap && peakLive[0] <= expectedCap && peakQuads[0] <= 32768;
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("particleStatus", status.name());
            row.put("expectedCap", expectedCap);
            row.put("observedCap", observedCap[0]);
            row.put("peakLiveParticles", peakLive[0]);
            row.put("peakQuads", peakQuads[0]);
            row.put("maxQuads", 32768);
            row.put("passed", capOk);
            this.report.put(phaseName, row);
            HageQa.result(
               x,
               phaseName,
               capOk,
               "status=" + status + " cap=" + observedCap[0] + "/" + expectedCap + " peakLive=" + peakLive[0] + " peakQuads=" + peakQuads[0]
            );
         }
      );
   }

   private void scheduleLongFightPhase(ClientAudit.Script s) {
      long[] startWall = new long[]{0L};
      double[] heapStart = new double[]{0.0};
      double[] heapMid = new double[]{0.0};
      boolean[] midRecorded = new boolean[]{false};
      int[] pulses = new int[]{0};
      s.action("long_fight_start", GAME, 0.1F, (mc, x) -> {
         mc.options.particles().set(ParticleStatus.ALL);
         mc.options.broadcastOptions();
         System.gc();
         heapStart[0] = usedHeapMb();
         startWall[0] = System.nanoTime();
         midRecorded[0] = false;
         pulses[0] = 0;
         this.lastPulseTick = -10000L;
      });
      s.waitFor("long_fight_churn", GAME, 0.05F, 30.0F, mc -> {
         if (mc.level == null) {
            return false;
         } else {
            double elapsed = (System.nanoTime() - startWall[0]) / 1.0E9;
            if (!midRecorded[0] && elapsed >= 10.0) {
               midRecorded[0] = true;
               System.gc();
               heapMid[0] = usedHeapMb();
            }

            long now = mc.level.getGameTime();
            if (this.lastPulseTick < 0L || now - this.lastPulseTick >= 12L) {
               this.lastPulseTick = now;
               pulses[0]++;
               this.pulseEffects(mc, true, false);
            }

            return elapsed >= 20.0;
         }
      });
      s.waitFor("long_fight_settle", GAME, 5.0F, 12.0F, mc -> CloverMoveVfxRenderer.activeSkillCueSpans() == 0);
      s.action(
         "long_fight_verify",
         GAME,
         0.1F,
         (mc, x) -> {
            System.gc();
            double heapEnd = usedHeapMb();
            Map<String, Integer> maps = ClientSkills.diagnosticSizes();
            int spans = CloverMoveVfxRenderer.activeSkillCueSpans();
            boolean clean = pulses[0] > 0 && spans == 0 && maps.getOrDefault("cueEntries", 0) == 0;
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("pulses", pulses[0]);
            row.put("heapStartMb", round2(heapStart[0]));
            row.put("heapMidMb", round2(heapMid[0]));
            row.put("heapEndMb", round2(heapEnd));
            row.put("heapDeltaMb", round2(heapEnd - heapStart[0]));
            row.put("settledCueSpans", spans);
            row.put("settledClientMaps", maps);
            row.put("passed", clean);
            this.report.put("long_fight_client", row);
            HageQa.result(
               x,
               "long_fight_client_cleanup",
               clean,
               String.format(Locale.ROOT, "heap=%.1f->%.1f->%.1fMB spans=%d maps=%s", heapStart[0], heapMid[0], heapEnd, spans, maps)
            );
         }
      );
   }

   private void spawnPeers(Minecraft mc) {
      if (mc.level != null) {
         this.peers.clear();
         int nextId = 1300001;

         for (SkillTreeBenchScenario.PeerSpec spec : SPECS) {
            RemotePlayer peer = new RemotePlayer(mc.level, new GameProfile(UUID.randomUUID(), "Bench_" + spec.book()));

            while (mc.level.getEntity(nextId) != null) {
               nextId++;
            }

            peer.setId(nextId++);
            peer.snapTo(960.5 + spec.dx(), -60.0, 960.5 + spec.dz(), 180.0F, 0.0F);
            peer.syncPacketPositionCodec(peer.getX(), peer.getY(), peer.getZ());
            peer.setYHeadRot(180.0F);
            peer.setYBodyRot(180.0F);
            peer.setOnGround(true);
            mc.level.addEntity(peer);
            this.peers.add(peer);
         }
      }
   }

   private void syncPeersFromServer(ServerPlayer owner, boolean skillsOn) {
      for (int i = 0; i < this.peers.size(); i++) {
         RemotePlayer peer = this.peers.get(i);
         SkillTreeBenchScenario.PeerSpec spec = SPECS.get(i);
         SkillTreeDef.Tree tree = SkillTrees.get(spec.book());
         List<String> allNodes = skillsOn && tree != null ? tree.nodes().stream().map(SkillTreeDef.Node::id).toList() : List.of();
         PacketDistributor.sendToPlayer(owner, new SkillTrackerSyncPayload(peer.getId(), skillsOn, spec.book(), allNodes), new CustomPacketPayload[0]);
      }
   }

   private void pulseEffects(Minecraft mc, boolean skillsOn, boolean overload) {
      try {
         HageQa.onServer(
            mc,
            player -> {
               long now = player.level().getGameTime();
               Vec3 aim = new Vec3(960.5, -59.0, 972.0);
               int copies = overload ? 8 : 1;

               for (int i = 0; i < this.peers.size(); i++) {
                  RemotePlayer peer = this.peers.get(i);
                  SkillTreeBenchScenario.PeerSpec spec = SPECS.get(i);
                  Vec3 pos = new Vec3(960.5 + spec.dx(), -60.0, 960.5 + spec.dz());
                  int castId = (int)(now + i);
                  if (skillsOn) {
                     SkillTreeDef.Tree tree = SkillTrees.get(spec.book());
                     List<String> allNodes = tree == null ? List.of() : tree.nodes().stream().map(SkillTreeDef.Node::id).toList();
                     PacketDistributor.sendToPlayer(player, new SkillCastSyncPayload(peer.getId(), castId, spec.book(), allNodes), new CustomPacketPayload[0]);
                  }

                  PacketDistributor.sendToPlayer(
                     player, new CastStartPayload(peer.getId(), spec.baseMove(), now, pos, 0.0F, 0.0F, aim, -60.0, castId), new CustomPacketPayload[0]
                  );
                  if (overload) {
                     for (int extra = 1; extra <= 3; extra++) {
                        int extraCastId = castId + extra * 97;
                        PacketDistributor.sendToPlayer(
                           player,
                           new CastStartPayload(
                              peer.getId() + extra * 1000, spec.baseMove(), now, pos.add(0.0, 0.0, extra * 0.4), 0.0F, 0.0F, aim, -60.0, extraCastId
                           ),
                           new CustomPacketPayload[0]
                        );
                     }
                  }

                  if (skillsOn) {
                     for (int c = 0; c < copies; c++) {
                        for (String kind : spec.cues()) {
                           Vec3 offsetPos = pos.add(0.0, 0.0, c * 0.25);
                           int subject = this.targetId <= 0 || !kind.contains("contact") && !kind.contains("needle") && !kind.contains("briar")
                              ? peer.getId()
                              : this.targetId;
                           SkillCueState cue = new SkillCueState(
                              subject,
                              kind,
                              now,
                              30,
                              offsetPos,
                              0.0F,
                              false,
                              Map.of(
                                 "fixed",
                                 "true",
                                 "dirX",
                                 "0",
                                 "dirZ",
                                 "1",
                                 "fromX",
                                 Double.toString(pos.x),
                                 "fromY",
                                 Double.toString(pos.y),
                                 "fromZ",
                                 Double.toString(pos.z)
                              )
                           );
                           PacketDistributor.sendToPlayer(player, new SkillCuePayload(peer.getId(), false, cue), new CustomPacketPayload[0]);
                        }
                     }
                  }
               }

               return null;
            }
         );
      } catch (Exception var5) {
      }
   }

   @Override
   public void cleanup(Minecraft mc) {
      FrameSampler.abort();
      CloverTaskCamera.setQaAllowFirstPerson(false);
      if (this.savedParticles != null) {
         mc.options.particles().set(this.savedParticles);
         mc.options.broadcastOptions();
      }

      if (mc.level != null) {
         for (RemotePlayer p : this.peers) {
            mc.level.removeEntity(p.getId(), RemovalReason.DISCARDED);
         }
      }

      this.peers.clear();

      try {
         HageQa.onServer(mc, player -> {
            CloverSkills.setRuntimeOverride(null);
            CloverSkills.onContextChanged(player);
            Entity t = player.level().getEntity(this.targetId);
            if (t != null) {
               t.discard();
            }

            return null;
         });
      } catch (Exception var4) {
      }
   }

   private static double usedHeapMb() {
      Runtime rt = Runtime.getRuntime();
      return (rt.totalMemory() - rt.freeMemory()) / 1048576.0;
   }

   private static double round2(double v) {
      return Double.parseDouble(String.format(Locale.ROOT, "%.2f", v));
   }

   private static double round3(double v) {
      return Double.parseDouble(String.format(Locale.ROOT, "%.3f", v));
   }

   private record PeerSpec(String book, String baseMove, List<String> cues, double dx, double dz) {
   }
}
