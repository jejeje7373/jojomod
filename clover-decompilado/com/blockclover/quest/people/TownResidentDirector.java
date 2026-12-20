package com.blockclover.quest.people;

import com.blockclover.encounter.FightTracking.Refresh;
import com.blockclover.npc.CloverNpcs;
import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestServiceRules;
import com.blockclover.quest.site.SiteGround;
import com.blockclover.worldgen.HageWorld;
import com.blockclover.worldgen.TownResidentsData;
import com.blockclover.worldgen.TownResidentsData.Bounds;
import com.blockclover.worldgen.TownResidentsData.Route;
import com.blockclover.worldgen.TownResidentsData.Sequence;
import com.blockclover.worldgen.TownResidentsData.Stop;
import com.blockclover.worldgen.TownResidentsData.Town;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

public final class TownResidentDirector {
   private static final int POLL_TICKS = 10;
   private static final int VIRTUAL_STEP_TICKS = 40;
   private static final Map<String, TownResidentDirector.ActiveSlot> ACTIVE = new HashMap<>();
   private static final Map<String, TownResidentDirector.SlotProgress> PROGRESS = new HashMap<>();
   private static final List<TownResidentPerson> RETIRING = new ArrayList<>();
   @Nullable
   private static String saussyEvacuationQuestId;
   @Nullable
   private static String saussyEvacuationStepId;
   private static boolean registered;

   private TownResidentDirector() {
   }

   public static void register() {
      if (!registered) {
         registered = true;
         NeoForge.EVENT_BUS.addListener(e -> {
            if (e.getServer().getTickCount() % 10 == 5) {
               poll(e.getServer());
            }
         });
         NeoForge.EVENT_BUS.addListener(e -> stop());
      }
   }

   public static void configureSaussyEvacuation(@Nullable String questId, @Nullable String stepId) {
      saussyEvacuationQuestId = questId;
      saussyEvacuationStepId = stepId;
   }

   static boolean visibleTo(TownResidentPerson resident, ServerPlayer viewer) {
      boolean evacuating = viewerEvacuatingSaussy(viewer);
      return TownResidentRules.visibleToViewer(resident.townId(), resident.position(), viewer.position(), evacuating);
   }

   public static boolean viewerEvacuatingSaussy(ServerPlayer viewer) {
      if (saussyEvacuationQuestId != null && saussyEvacuationStepId != null) {
         QuestData.Step step = QuestService.currentStep(viewer, saussyEvacuationQuestId);
         return TownResidentRules.evacuatingSaussy(saussyEvacuationQuestId, saussyEvacuationStepId, step == null ? null : step.id);
      } else {
         return false;
      }
   }

   private static void poll(MinecraftServer server) {
      RETIRING.removeIf(Entity::isRemoved);
      ServerLevel hage = server.getLevel(HageWorld.LEVEL);
      if (hage != null) {
         List<ServerPlayer> players = hage.players();
         if (players.isEmpty()) {
            if (!ACTIVE.isEmpty()) {
               despawnAll(false);
            }
         } else {
            TownResidentsData data = TownResidentsData.load();
            int hour = QuestServiceRules.hour(hage.getDefaultClockTime());
            long gameTime = hage.getGameTime();
            Map<String, List<ServerPlayer>> nearTownPlayers = new HashMap<>();
            Set<String> keepKeys = new HashSet<>();
            double pad = 80.0;

            for (Town town : data.towns) {
               Bounds bounds = town.bounds();
               List<ServerPlayer> townPlayers = null;
               List<Vec3> townPositions = null;

               for (ServerPlayer player : players) {
                  double px = player.getX();
                  double pz = player.getZ();
                  if (px >= bounds.minX() - pad && px <= bounds.maxX() + pad && pz >= bounds.minZ() - pad && pz <= bounds.maxZ() + pad) {
                     if (townPlayers == null) {
                        townPlayers = new ArrayList<>();
                        townPositions = new ArrayList<>();
                     }

                     townPlayers.add(player);
                     townPositions.add(player.position());
                  }
               }

               if (townPlayers != null) {
                  nearTownPlayers.put(town.id(), townPlayers);

                  for (TownResidentRules.Slot slot : TownResidentRules.scheduledSlots(town, hour)) {
                     String key = key(town.id(), slot.id());
                     TownResidentDirector.SlotProgress progress = PROGRESS.computeIfAbsent(key, ignored -> new TownResidentDirector.SlotProgress());
                     TownResidentDirector.ActiveSlot active = ACTIVE.get(key);
                     boolean live = active != null && active.entity != null && !active.entity.isRemoved();
                     if (!progress.initialized && slot.route() != null) {
                        progress.sequenceIndex = TownResidentRules.selectNextSequence(slot.route(), hour, 0, -1);
                        Sequence seq = slot.route().effectiveSequences().get(progress.sequenceIndex);
                        List<Integer> order = TownResidentRules.sequenceItinerary(seq);
                        progress.ordinal = TownResidentRules.initialStaggerOrdinal(slot.id(), order.size());
                        progress.lastVirtualTick = gameTime;
                        progress.initialized = true;
                     }

                     boolean near;
                     if (live) {
                        near = TownResidentRules.activeForPlayers(active.anchor(), townPositions, true);
                     } else if (slot.route() != null) {
                        advanceVirtual(slot.route(), progress, hour, gameTime);
                        List<Sequence> seqs = slot.route().effectiveSequences();
                        Sequence seq = seqs.get(Math.floorMod(progress.sequenceIndex, seqs.size()));
                        int startOrd = TownResidentRules.spawnOrdinalForSequence(seq, townPositions, progress.ordinal);
                        near = startOrd >= 0;
                        if (near) {
                           progress.ordinal = startOrd;
                        }
                     } else {
                        near = TownResidentRules.activeForPlayers(slot.anchor(), townPositions, false);
                     }

                     if (near) {
                        keepKeys.add(key);
                        if (active == null) {
                           active = new TownResidentDirector.ActiveSlot(slot, TownResidentRules.lookFor(town.id(), slot.id(), slot.role()), progress);
                           ACTIVE.put(key, active);
                        }

                        if (active.entity != null && active.entity.isRemoved()) {
                           syncProgressFrom(active.entity, progress, gameTime);
                           active.entity = null;
                           active.seenBy.clear();
                        }

                        if (active.entity == null) {
                           trySpawn(hage, active, data.exclusionRadius);
                        }
                     }
                  }
               }
            }

            ACTIVE.entrySet().removeIf(entry -> {
               if (keepKeys.contains(entry.getKey())) {
                  return false;
               } else {
                  TownResidentDirector.ActiveSlot activex = entry.getValue();
                  if (activex.entity != null && !activex.entity.isRemoved()) {
                     syncProgressFrom(activex.entity, activex.progress, gameTime);
                     activex.entity.retireWithFade();
                     RETIRING.add(activex.entity);
                  }

                  if (activex.entity != null) {
                     activex.entity = null;
                  }

                  activex.seenBy.clear();
                  return true;
               }
            });
            matchPairConversations(gameTime);
            refreshViewerTracking(hage, players, nearTownPlayers);
         }
      }
   }

   private static void advanceVirtual(Route route, TownResidentDirector.SlotProgress progress, int hour, long gameTime) {
      if (gameTime - progress.lastVirtualTick >= 40L) {
         progress.lastVirtualTick = gameTime;
         List<Sequence> seqs = route.effectiveSequences();
         int seqIdx = Math.floorMod(progress.sequenceIndex, seqs.size());
         List<Integer> order = TownResidentRules.sequenceItinerary(seqs.get(seqIdx));
         if (!order.isEmpty()) {
            int ord = Math.floorMod(progress.ordinal, order.size());
            if (ord == 0 && seqs.size() > 1) {
               progress.cycle++;
               progress.sequenceIndex = TownResidentRules.selectNextSequence(route, hour, progress.cycle, seqIdx);
               List<Integer> nextOrder = TownResidentRules.sequenceItinerary(seqs.get(progress.sequenceIndex));
               progress.ordinal = nextOrder.size() > 1 ? 1 : 0;
            } else {
               progress.ordinal = TownResidentRules.nextOrdinal(ord, order.size());
            }
         }
      }
   }

   private static void syncProgressFrom(TownResidentPerson entity, TownResidentDirector.SlotProgress progress, long gameTime) {
      progress.sequenceIndex = entity.currentSequenceIndex();
      progress.ordinal = entity.currentOrdinal();
      progress.cycle = entity.currentCycle();
      progress.lastVirtualTick = gameTime;
   }

   private static void matchPairConversations(long gameTime) {
      if (ACTIVE.size() >= 2) {
         List<TownResidentPerson> ready = new ArrayList<>(ACTIVE.size());

         for (TownResidentDirector.ActiveSlot slot : ACTIVE.values()) {
            TownResidentPerson e = slot.entity;
            if (e != null && !e.isRemoved() && e.canChat()) {
               ready.add(e);
            }
         }

         int n = ready.size();

         for (int i = 0; i < n; i++) {
            TownResidentPerson a = ready.get(i);
            if (a.canChat()) {
               for (int j = i + 1; j < n; j++) {
                  TownResidentPerson b = ready.get(j);
                  if (b.canChat() && a.townId().equals(b.townId()) && TownResidentRules.canStartPairChat(a.position(), b.position(), false, false)) {
                     int duration = TownResidentRules.chatDurationTicks(a.slotId(), b.slotId(), gameTime);
                     boolean aFirst = TownResidentRules.firstSpeakerIsA(a.slotId(), b.slotId(), gameTime);
                     a.beginChat(b, duration, aFirst);
                     b.beginChat(a, duration, !aFirst);
                     break;
                  }
               }
            }
         }
      }
   }

   private static void trySpawn(ServerLevel level, TownResidentDirector.ActiveSlot active, double exclusionRadius) {
      Vec3 target = active.slot.anchor();
      float yaw = active.slot.place() != null ? active.slot.place().yaw() : 0.0F;
      if (active.slot.route() != null) {
         List<Sequence> seqs = active.slot.route().effectiveSequences();
         Sequence seq = seqs.get(Math.floorMod(active.progress.sequenceIndex, seqs.size()));
         List<Integer> order = TownResidentRules.sequenceItinerary(seq);
         if (!order.isEmpty()) {
            Stop wp = seq.waypoints().get(order.get(Math.floorMod(active.progress.ordinal, order.size())));
            target = TownResidentRules.stopCenter(wp);
            yaw = wp.yaw();
         }
      }

      BlockPos block = BlockPos.containing(target);
      if (level.isPositionEntityTicking(block)) {
         Vec3 ground = SiteGround.near(level, target, 3, ((EntityType)CloverNpcs.PERSON.get()).getDimensions());
         if (ground != null) {
            List<Vec3> speakers = new ArrayList<>();
            AABB nearBox = AABB.ofSize(ground, exclusionRadius * 2.5, 6.0, exclusionRadius * 2.5);

            for (StoryPerson speaker : level.getEntitiesOfClass(StoryPerson.class, nearBox)) {
               speakers.add(speaker.position());
            }

            if (TownResidentRules.clearOfSpeakers(ground, speakers, exclusionRadius)) {
               active.entity = TownResidentPerson.spawn(
                  level, active.slot, ground, yaw, active.lookId, active.progress.sequenceIndex, active.progress.ordinal, active.progress.cycle
               );
            }
         }
      }
   }

   private static void refreshViewerTracking(ServerLevel level, List<ServerPlayer> players, Map<String, List<ServerPlayer>> nearTownPlayers) {
      if (!ACTIVE.isEmpty()) {
         Map<UUID, ServerPlayer> online = new HashMap<>(players.size() * 2);

         for (ServerPlayer player : players) {
            online.put(player.getUUID(), player);
         }

         Refresh tracking = (Refresh)level.getChunkSource().chunkMap;

         for (TownResidentDirector.ActiveSlot slot : ACTIVE.values()) {
            TownResidentPerson entity = slot.entity;
            if (entity != null && !entity.isRemoved()) {
               if (!slot.seenBy.isEmpty()) {
                  Iterator<UUID> it = slot.seenBy.iterator();

                  while (it.hasNext()) {
                     UUID id = it.next();
                     ServerPlayer viewer = online.get(id);
                     if (viewer == null) {
                        it.remove();
                     } else if (!visibleTo(entity, viewer)) {
                        it.remove();
                        tracking.blockclover$refresh(entity, viewer);
                     }
                  }
               }

               List<ServerPlayer> candidates = nearTownPlayers.get(slot.slot.townId());
               if (candidates != null) {
                  for (ServerPlayer viewer : candidates) {
                     if (!slot.seenBy.contains(viewer.getUUID()) && visibleTo(entity, viewer)) {
                        slot.seenBy.add(viewer.getUUID());
                        tracking.blockclover$refresh(entity, viewer);
                     }
                  }
               }
            } else {
               slot.seenBy.clear();
            }
         }
      }
   }

   private static void despawnAll(boolean immediate) {
      for (TownResidentDirector.ActiveSlot active : ACTIVE.values()) {
         if (active.entity != null && !active.entity.isRemoved()) {
            if (immediate) {
               active.entity.discard();
            } else {
               active.entity.retireWithFade();
               RETIRING.add(active.entity);
            }

            active.entity = null;
         }
      }

      ACTIVE.clear();
      if (immediate) {
         for (TownResidentPerson e : RETIRING) {
            if (!e.isRemoved()) {
               e.discard();
            }
         }

         RETIRING.clear();
      }
   }

   private static void stop() {
      despawnAll(true);
      PROGRESS.clear();
      saussyEvacuationQuestId = null;
      saussyEvacuationStepId = null;
   }

   private static String key(String townId, String slotId) {
      return townId + ":" + slotId;
   }

   public static List<TownResidentPerson> activeResidents(@Nullable String townId) {
      List<TownResidentPerson> out = new ArrayList<>();

      for (TownResidentDirector.ActiveSlot active : ACTIVE.values()) {
         if (active.entity != null && !active.entity.isRemoved() && (townId == null || townId.equals(active.slot.townId()))) {
            out.add(active.entity);
         }
      }

      return List.copyOf(out);
   }

   public static int activeSlotCount() {
      return ACTIVE.size();
   }

   private static final class ActiveSlot {
      final TownResidentRules.Slot slot;
      final String lookId;
      final TownResidentDirector.SlotProgress progress;
      final Set<UUID> seenBy = new HashSet<>();
      @Nullable
      TownResidentPerson entity;

      ActiveSlot(TownResidentRules.Slot slot, String lookId, TownResidentDirector.SlotProgress progress) {
         this.slot = slot;
         this.lookId = lookId;
         this.progress = progress;
      }

      Vec3 anchor() {
         return this.entity != null && !this.entity.isRemoved() ? this.entity.position() : this.slot.anchor();
      }
   }

   private static final class SlotProgress {
      int sequenceIndex;
      int ordinal;
      int cycle;
      long lastVirtualTick;
      boolean initialized;
   }
}
