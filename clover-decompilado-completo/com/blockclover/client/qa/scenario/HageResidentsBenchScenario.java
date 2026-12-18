package com.blockclover.client.qa.scenario;

import com.blockclover.client.magic.unlock.UnlockMoment;
import com.blockclover.client.npc.PersonMotion;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.people.TownResidentDirector;
import com.blockclover.quest.people.TownResidentPerson;
import com.blockclover.quest.people.TownResidentRules;
import com.blockclover.quest.site.SiteGround;
import com.blockclover.worldgen.TownResidentsData;
import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.arguments.EntityAnchorArgument.Anchor;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Entity.RemovalReason;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Pre;

public final class HageResidentsBenchScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final int MEASURE_TICKS = 200;
   private FakePlayer secondPlayer;
   private boolean recording;
   private long tickStartNs;
   private final List<Long> tickNanos = new ArrayList<>(216);
   private final Map<UUID, Vec3> firstPos = new HashMap<>();
   private final Map<UUID, Double> totalWalked = new HashMap<>();
   private final Map<UUID, Vec3> prevPos = new HashMap<>();
   private final Map<UUID, Integer> talkTicks = new HashMap<>();
   private int minActive = Integer.MAX_VALUE;
   private int maxActive;
   private int morningCount;
   private int middayCount;
   private int eveningCount;
   private UUID observedWalkerId;
   private UUID observedTalkerId;
   private Consumer<Pre> preListener;
   private Consumer<Post> postListener;

   @Override
   public String description() {
      return "Two-player Hage server tick benchmark and resident movement/conversation/vanish audit";
   }

   @Override
   public long timeoutSeconds() {
      return 360L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("world_loaded", ANY, 0.0F, 80.0F, mc -> {
         dismissOverlays(mc);
         return mc.player != null && mc.level != null && mc.getSingleplayerServer() != null;
      });
      s.command("set_morning", ANY, 0.05F, "execute in blockclover:hage run time set 2000");
      s.action("place_two_players_in_hage", ANY, 0.05F, (mc, log) -> HageQa.onServer(mc, p1 -> {
         ServerLevel hage = HageQa.hage(p1);
         p1.setGameMode(GameType.SURVIVAL);
         QuestQa.reset(p1);
         QuestQa.month(p1, "may");
         Vec3 p1At = new Vec3(-24.5, 72.0, 4.5);
         Vec3 p2At = new Vec3(22.5, 73.0, 22.5);
         safeTeleport(hage, p1, p1At, 90.0F);
         hage.getChunkAt(BlockPos.containing(p2At));
         this.secondPlayer = new FakePlayer(hage, new GameProfile(UUID.randomUUID(), "HageBenchPeer"));
         this.secondPlayer.setGameMode(GameType.SURVIVAL);
         this.secondPlayer.connection.markClientLoaded();
         this.secondPlayer.snapTo(p2At.x, p2At.y, p2At.z, -90.0F, 0.0F);
         p1.connection.send(ClientboundPlayerInfoUpdatePacket.createPlayerInitializing(List.of(this.secondPlayer)));
         hage.addNewPlayer(this.secondPlayer);
         this.preListener = e -> {
            if (this.recording) {
               this.tickStartNs = System.nanoTime();
            }
         };
         this.postListener = e -> {
            if (this.recording) {
               long elapsed = System.nanoTime() - this.tickStartNs;
               if (this.tickNanos.size() < 200) {
                  this.tickNanos.add(elapsed);
                  List<TownResidentPerson> active = TownResidentDirector.activeResidents("hage");
                  this.minActive = Math.min(this.minActive, active.size());
                  this.maxActive = Math.max(this.maxActive, active.size());

                  for (TownResidentPerson r : active) {
                     UUID id = r.getUUID();
                     Vec3 pos = r.position();
                     this.firstPos.putIfAbsent(id, pos);
                     Vec3 prev = this.prevPos.put(id, pos);
                     if (prev != null) {
                        this.totalWalked.merge(id, pos.subtract(prev).horizontalDistance(), Double::sum);
                     }

                     if (r.isChatting() || r.talkerId() >= 0) {
                        this.talkTicks.merge(id, 1, Integer::sum);
                     }
                  }
               }

               if (this.tickNanos.size() >= 200) {
                  this.recording = false;
               }
            }
         };
         NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, this.preListener);
         NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, this.postListener);
         log.log("Two players placed in Hage: players=" + hage.players().size());
         return null;
      }));
      s.waitFor("wait_residents_and_clear_overlays", ANY, 0.2F, 25.0F, mc -> {
         dismissOverlays(mc);
         return UnlockMoment.active() ? false : serverBool(mc, p -> TownResidentDirector.activeResidents("hage").size() >= 6);
      });
      s.action("start_measurement", ANY, 1.5F, (mc, log) -> {
         dismissOverlays(mc);
         HageQa.onServer(mc, p -> {
            this.tickNanos.clear();
            this.firstPos.clear();
            this.prevPos.clear();
            this.totalWalked.clear();
            this.talkTicks.clear();
            this.minActive = Integer.MAX_VALUE;
            this.maxActive = 0;
            this.morningCount = TownResidentDirector.activeResidents("hage").size();
            this.recording = true;
            log.log("Started 200-tick two-player measurement; morningActive=" + this.morningCount);
            return null;
         });
      });
      s.waitFor("measurement_done", ANY, 0.2F, 40.0F, mc -> {
         dismissOverlays(mc);
         return serverBool(mc, p -> !this.recording && this.tickNanos.size() >= 200);
      });
      s.action(
         "frame_walking_resident",
         ANY,
         0.1F,
         (mc, log) -> {
            dismissOverlays(mc);
            HageQa.onServer(
               mc,
               p -> {
                  ServerLevel hage = HageQa.hage(p);
                  List<TownResidentPerson> list = TownResidentDirector.activeResidents("hage");
                  TownResidentPerson best = list.stream()
                     .filter(r -> !r.isChatting() && this.totalWalked.getOrDefault(r.getUUID(), 0.0) >= 3.0)
                     .min((a, b) -> Double.compare(a.distanceToSqr(p), b.distanceToSqr(p)))
                     .orElse(list.isEmpty() ? null : list.getFirst());
                  if (best != null) {
                     this.observedWalkerId = best.getUUID();
                     Vec3 ahead = best.position().add(Vec3.directionFromRotation(0.0F, best.getYRot()).scale(4.2));
                     Vec3 safe = SiteGround.near(hage, ahead, 2);
                     Vec3 cam = safe != null ? safe : best.position().add(0.0, 0.0, 3.5);
                     safeTeleport(hage, p, cam, p.getYRot());
                     p.lookAt(Anchor.EYES, best.getEyePosition());
                  }

                  return null;
               }
            );
         }
      );
      s.waitFor("wait_articulated_walk_render", ANY, 0.1F, 5.0F, mc -> {
         dismissOverlays(mc);
         if (mc.level != null && this.observedWalkerId != null) {
            for (Entity e : mc.level.entitiesForRendering()) {
               if (e instanceof CloverPerson cp && cp.getUUID().equals(this.observedWalkerId) && PersonMotion.take(cp) != null) {
                  return true;
               }
            }

            return false;
         } else {
            return false;
         }
      });
      s.capture("hage_residents_walking", ANY, 0.25F);
      s.action("verify_articulated_walk", ANY, 0.05F, (mc, log) -> {
         String take = null;
         if (mc.level != null && this.observedWalkerId != null) {
            for (Entity e : mc.level.entitiesForRendering()) {
               if (e instanceof CloverPerson cp && cp.getUUID().equals(this.observedWalkerId)) {
                  take = PersonMotion.take(cp);
                  break;
               }
            }
         }

         HageQa.result(log, "hage_resident_articulated_walk", take != null, "take=" + take);
      });
      s.command("set_midday", ANY, 0.1F, "execute in blockclover:hage run time set 5500");
      s.action("record_midday", ANY, 1.0F, (mc, log) -> HageQa.onServer(mc, p -> {
         this.middayCount = TownResidentDirector.activeResidents("hage").size();
         log.log("Midday (11:30) active=" + this.middayCount);
         return null;
      }));
      s.command("set_evening", ANY, 0.1F, "execute in blockclover:hage run time set 12500");
      s.action("record_evening", ANY, 1.0F, (mc, log) -> HageQa.onServer(mc, p -> {
         this.eveningCount = TownResidentDirector.activeResidents("hage").size();
         log.log("Evening (18:30) active=" + this.eveningCount);
         return null;
      }));
      s.command("set_afternoon_for_chat", ANY, 0.05F, "execute in blockclover:hage run time set 7500");
      s.waitFor("observe_organic_pair_chat", ANY, 0.15F, 55.0F, mc -> {
         dismissOverlays(mc);
         return serverBool(mc, p -> {
            for (TownResidentPerson r : TownResidentDirector.activeResidents("hage")) {
               if (r.isChatting() && r.talkerId() >= 0) {
                  this.observedTalkerId = r.getUUID();
                  return true;
               }
            }

            return false;
         });
      });
      s.action(
         "frame_pair_conversation",
         ANY,
         0.05F,
         (mc, log) -> {
            dismissOverlays(mc);
            HageQa.onServer(
               mc,
               p -> {
                  ServerLevel hage = HageQa.hage(p);
                  TownResidentPerson a = this.observedTalkerId != null && hage.getEntity(this.observedTalkerId) instanceof TownResidentPerson tr
                     ? tr
                     : TownResidentDirector.activeResidents("hage").stream().filter(TownResidentPerson::isChatting).findFirst().orElse(null);
                  if (a != null) {
                     Entity partner = hage.getEntity(a.talkerId());
                     Vec3 mid = partner != null ? a.position().add(partner.position()).scale(0.5) : a.position();
                     Vec3 dir = partner != null
                        ? partner.position().subtract(a.position()).multiply(1.0, 0.0, 1.0)
                        : Vec3.directionFromRotation(0.0F, a.getYRot());
                     Vec3 norm = dir.lengthSqr() > 1.0E-4 ? dir.normalize() : new Vec3(1.0, 0.0, 0.0);
                     Vec3 cam = mid.add(-norm.z * 3.8, 0.0, norm.x * 3.8);
                     Vec3 safe = SiteGround.near(hage, cam, 2);
                     if (safe == null) {
                        safe = SiteGround.near(hage, mid.add(norm.z * 3.8, 0.0, -norm.x * 3.8), 2);
                     }

                     if (safe != null) {
                        safeTeleport(hage, p, safe, p.getYRot());
                     }

                     p.lookAt(Anchor.EYES, mid.add(0.0, 1.35, 0.0));
                     log.log("Framed pair conversation between " + a.slotId() + " and partnerId=" + a.talkerId() + " at " + mid);
                  }

                  return null;
               }
            );
         }
      );
      s.capture("hage_residents_pair_chat", ANY, 0.35F);
      s.action(
         "verify_pair_chat_and_bench_metrics",
         ANY,
         0.1F,
         (mc, log) -> {
            String chatTake = null;
            if (mc.level != null && this.observedTalkerId != null) {
               for (Entity e : mc.level.entitiesForRendering()) {
                  if (e instanceof CloverPerson cp && cp.getUUID().equals(this.observedTalkerId)) {
                     chatTake = PersonMotion.take(cp);
                     break;
                  }
               }
            }

            String finalChatTake = chatTake;
            HageQa.onServer(
               mc,
               p -> {
                  long[] sorted = this.tickNanos.stream().mapToLong(Long::longValue).sorted().toArray();
                  double sum = 0.0;

                  for (long v : sorted) {
                     sum += v;
                  }

                  double meanMs = sorted.length == 0 ? 0.0 : sum / sorted.length / 1000000.0;
                  double p50Ms = sorted.length == 0 ? 0.0 : sorted[sorted.length / 2] / 1000000.0;
                  double p95Ms = sorted.length == 0 ? 0.0 : sorted[(int)Math.min((double)(sorted.length - 1), sorted.length * 0.95)] / 1000000.0;
                  double maxMs = sorted.length == 0 ? 0.0 : sorted[sorted.length - 1] / 1000000.0;
                  int tracked = this.firstPos.size();
                  int moved2b = 0;
                  int frozen = 0;
                  double minWalk = Double.POSITIVE_INFINITY;
                  double maxWalk = 0.0;

                  for (UUID id : this.firstPos.keySet()) {
                     double d = this.totalWalked.getOrDefault(id, 0.0);
                     minWalk = Math.min(minWalk, d);
                     maxWalk = Math.max(maxWalk, d);
                     if (d >= 2.0) {
                        moved2b++;
                     }

                     if (d < 0.25) {
                        frozen++;
                     }
                  }

                  if (minWalk == Double.POSITIVE_INFINITY) {
                     minWalk = 0.0;
                  }

                  int talkers = this.talkTicks.size();
                  int totalTalkTicks = this.talkTicks.values().stream().mapToInt(Integer::intValue).sum();
                  boolean pairObserved = this.observedTalkerId != null && finalChatTake != null;
                  boolean noFrozen = tracked >= 6 && frozen == 0 && moved2b >= tracked - 1;
                  boolean noDayVanish = this.morningCount >= 6 && this.middayCount >= 6 && this.eveningCount >= 6;
                  HageQa.result(
                     log,
                     "hage_residents_bench_summary",
                     sorted.length >= 200 && noFrozen && noDayVanish && pairObserved,
                     String.format(
                        "ticks=%d meanMs=%.3f p50Ms=%.3f p95Ms=%.3f maxMs=%.3f active=%d..%d morning=%d midday=%d evening=%d tracked=%d moved2b=%d frozen=%d minWalk=%.2f maxWalk=%.2f benchTalkers=%d benchTalkTicks=%d organicChat=%s chatTake=%s",
                        sorted.length,
                        meanMs,
                        p50Ms,
                        p95Ms,
                        maxMs,
                        this.minActive == Integer.MAX_VALUE ? 0 : this.minActive,
                        this.maxActive,
                        this.morningCount,
                        this.middayCount,
                        this.eveningCount,
                        tracked,
                        moved2b,
                        frozen,
                        minWalk,
                        maxWalk,
                        talkers,
                        totalTalkTicks,
                        pairObserved,
                        finalChatTake
                     )
                  );
                  Vec3 well = new Vec3(0.5, 73.0, 4.5);
                  boolean clear = TownResidentDirector.activeResidents("hage").stream().allMatch(r -> r.position().distanceTo(well) >= 2.9);
                  HageQa.result(log, "hage_well_speaker_unobstructed", clear, "active=" + TownResidentDirector.activeResidents("hage").size());
                  this.cleanupBenchPeer(HageQa.hage(p));
                  return null;
               }
            );
         }
      );
      s.command("set_nightfall", ANY, 0.05F, "execute in blockclover:hage run time set 17000");
      s.waitFor("night_zero_slots", ANY, 0.1F, 15.0F, mc -> serverBool(mc, p -> TownResidentDirector.activeSlotCount() == 0));
      s.action("verify_night_zero", ANY, 0.05F, (mc, log) -> HageQa.onServer(mc, p -> {
         HageQa.result(log, "nightfall_zero_residents", TownResidentDirector.activeSlotCount() == 0, "activeSlots=" + TownResidentDirector.activeSlotCount());
         return null;
      }));
      s.command("restore_daytime", ANY, 0.05F, "execute in blockclover:hage run time set 4000");
      s.waitFor("daytime_restored", ANY, 0.1F, 15.0F, mc -> serverBool(mc, p -> !TownResidentDirector.activeResidents("hage").isEmpty()));
      s.action("move_to_wilderness", ANY, 0.05F, (mc, log) -> HageQa.onServer(mc, p -> {
         ServerLevel hage = HageQa.hage(p);
         safeTeleport(hage, p, new Vec3(320.5, 92.0, 420.5), 0.0F);
         return null;
      }));
      s.waitFor("wilderness_zero_slots", ANY, 0.1F, 15.0F, mc -> serverBool(mc, p -> TownResidentDirector.activeSlotCount() == 0));
      s.action(
         "verify_wilderness_zero",
         ANY,
         0.05F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               HageQa.result(
                  log, "wilderness_zero_active_slots", TownResidentDirector.activeSlotCount() == 0, "activeSlots=" + TownResidentDirector.activeSlotCount()
               );
               return null;
            }
         )
      );
      s.action("travel_saussy", ANY, 0.05F, (mc, log) -> HageQa.onServer(mc, p -> {
         ServerLevel hage = HageQa.hage(p);
         TownResidentsData.Town saussyTown = TownResidentsData.load().town("saussy");
         BlockPos stop = saussyTown.routes().getFirst().stops().getFirst().at();
         Vec3 target = new Vec3(stop.getX() + 0.5, stop.getY(), stop.getZ() + 0.5);
         hage.getChunkAt(stop);
         Vec3 safe = SiteGround.near(hage, target, 4);
         safeTeleport(hage, p, safe != null ? safe : target, 0.0F);
         return null;
      }));
      s.waitFor("saussy_spawn", ANY, 0.1F, 25.0F, mc -> serverBool(mc, p -> !TownResidentDirector.activeResidents("saussy").isEmpty()));
      s.action(
         "verify_saussy_d178_9",
         ANY,
         0.1F,
         (mc, log) -> HageQa.onServer(
            mc,
            player -> {
               List<TownResidentPerson> saussy = TownResidentDirector.activeResidents("saussy");
               boolean defaultVisible = !saussy.isEmpty() && saussy.stream().allMatch(r -> r.broadcastToPlayer(player));
               QuestQa.start(player, "prelude/may_mark");
               QuestData.Step activeStep = QuestService.currentStep(player, "prelude/may_mark");
               String stepId = activeStep == null ? "" : activeStep.id;

               boolean hiddenForEvacuator;
               boolean visibleForPeer;
               try {
                  TownResidentDirector.configureSaussyEvacuation("prelude/may_mark", stepId);
                  hiddenForEvacuator = !stepId.isEmpty() && saussy.stream().noneMatch(r -> r.broadcastToPlayer(player));
                  visibleForPeer = saussy.stream().allMatch(r -> TownResidentRules.visibleToViewer("saussy", r.position(), player.position(), false));
               } finally {
                  TownResidentDirector.configureSaussyEvacuation(null, null);
               }

               boolean restoredAfterEnd = saussy.stream().allMatch(r -> r.broadcastToPlayer(player));
               HageQa.result(
                  log,
                  "saussy_d178_9_default_and_per_viewer_hook",
                  defaultVisible && hiddenForEvacuator && visibleForPeer && restoredAfterEnd,
                  "count="
                     + saussy.size()
                     + " defaultVisible="
                     + defaultVisible
                     + " hiddenForEvacuator="
                     + hiddenForEvacuator
                     + " visibleForPeer="
                     + visibleForPeer
                     + " restored="
                     + restoredAfterEnd
               );
               return null;
            }
         )
      );
      s.done(ANY, 0.1F);
   }

   private static void safeTeleport(ServerLevel hage, ServerPlayer p, Vec3 to, float yaw) {
      hage.getChunkAt(BlockPos.containing(to));
      p.teleportTo(hage, to.x, to.y, to.z, Set.of(), yaw, 0.0F, true);
      p.setDeltaMovement(Vec3.ZERO);
      p.fallDistance = 0.0;
      p.setHealth(p.getMaxHealth());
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

   private void cleanupBenchPeer(ServerLevel hage) {
      if (this.preListener != null) {
         NeoForge.EVENT_BUS.unregister(this.preListener);
         this.preListener = null;
      }

      if (this.postListener != null) {
         NeoForge.EVENT_BUS.unregister(this.postListener);
         this.postListener = null;
      }

      if (this.secondPlayer != null) {
         hage.removePlayerImmediately(this.secondPlayer, RemovalReason.DISCARDED);
         this.secondPlayer = null;
      }
   }

   private static boolean serverBool(Minecraft mc, Function<ServerPlayer, Boolean> fn) {
      try {
         return Boolean.TRUE.equals(HageQa.onServer(mc, fn));
      } catch (Exception var3) {
         return false;
      }
   }
}
