package com.blockclover.skill;

import com.blockclover.BlockClover;
import com.blockclover.combat.CloverHeathCombat;
import com.blockclover.combat.CloverLotusCombat;
import com.blockclover.combat.CloverLuckCombat;
import com.blockclover.combat.CloverMagnaCombat;
import com.blockclover.combat.CloverMarsCombat;
import com.blockclover.combat.CloverMimosaCombat;
import com.blockclover.combat.CloverNoelleCombat;
import com.blockclover.combat.CloverRevchiCombat;
import com.blockclover.combat.CloverSekkeCombat;
import com.blockclover.config.CloverServerConfig;
import com.blockclover.encounter.FightGroups;
import com.blockclover.magic.CloverAstaKit;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverModeService;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.UnlockMarks;
import com.blockclover.network.CloverNetwork;
import com.blockclover.party.Parties;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestRules;
import com.blockclover.quest.QuestSave;
import com.blockclover.quest.QuestService;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.HealthCombatActivity;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.Map.Entry;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerChangedDimensionEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerRespawnEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.StartTracking;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries.Keys;
import org.jspecify.annotations.Nullable;

public final class CloverSkills {
   private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(Keys.ATTACHMENT_TYPES, "blockclover");
   public static final Supplier<AttachmentType<SkillSave>> SKILL_SAVE = ATTACHMENTS.register(
      "skill_save", () -> AttachmentType.builder(() -> SkillSave.EMPTY).serialize(SkillSave.CODEC, save -> !save.isEmpty()).copyOnDeath().build()
   );
   private static final SkillEngine ENGINE = new SkillEngine();
   private static final Map<String, List<SkillListener>> LISTENERS = new HashMap<>();
   private static final Map<String, SkillMoveCaster> MOVE_CASTERS = new HashMap<>();
   private static final Map<UUID, String> LAST_EQUIPPED = new HashMap<>();
   private static final Map<UUID, Boolean> LAST_IN_COMBAT = new HashMap<>();
   private static final Map<UUID, Long> LAST_SKILL_MOVE_CAST = new HashMap<>();
   private static final Map<UUID, List<String>> PENDING_RETIRED_REFUNDS = new HashMap<>();
   private static final Map<UUID, CloverSkills.CachedActive> ACTIVE_BUILD_CACHE = new HashMap<>();
   private static final SkillTrackerSyncGate TRACKER_SYNC_GATE = new SkillTrackerSyncGate();
   @Nullable
   private static volatile Boolean runtimeOverride;
   private static boolean lastObservedEnabled;
   private static boolean eventsRegistered;

   private CloverSkills() {
   }

   public static void register(IEventBus modBus) {
      ATTACHMENTS.register(modBus);
      if (Boolean.getBoolean("blockclover.serverAudit") && Boolean.parseBoolean(System.getenv("CLOVER_QA_TWO_PLAYER"))) {
         modBus.addListener(ServerSkillTwoPlayerDirector::configureObserverJoin);
      }

      register();
   }

   public static void register() {
      if (!eventsRegistered) {
         eventsRegistered = true;
         NeoForge.EVENT_BUS.addListener(CloverSkills::onLogin);
         NeoForge.EVENT_BUS.addListener(CloverSkills::onRespawn);
         NeoForge.EVENT_BUS.addListener(CloverSkills::onChangedDimension);
         NeoForge.EVENT_BUS.addListener(CloverSkills::onLogout);
         NeoForge.EVENT_BUS.addListener(CloverSkills::onStartTracking);
         NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, CloverSkills::onDeath);
         NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, CloverSkills::onDamagePost);
         NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, CloverSkills::onAttack);
         NeoForge.EVENT_BUS.addListener(CloverSkills::onPlayerTick);
         NeoForge.EVENT_BUS.addListener(CloverSkills::onServerTick);
         NeoForge.EVENT_BUS.addListener(CloverSkills::onServerStarted);
         NeoForge.EVENT_BUS.addListener(CloverSkills::onServerStopped);
      }
   }

   public static void payloads(PayloadRegistrar registrar) {
      registrar.playToClient(SkillSyncPayload.TYPE, SkillSyncPayload.STREAM_CODEC);
      registrar.playToClient(SkillTrackerSyncPayload.TYPE, SkillTrackerSyncPayload.STREAM_CODEC);
      registrar.playToClient(SkillCastSyncPayload.TYPE, SkillCastSyncPayload.STREAM_CODEC);
      registrar.playToClient(SkillCuePayload.TYPE, SkillCuePayload.STREAM_CODEC);
      registrar.playToServer(SkillConfirmPayload.TYPE, SkillConfirmPayload.STREAM_CODEC, CloverNetwork.duringGameplay(SkillConfirmPayload::handle));
      registrar.playToServer(CastSkillMovePayload.TYPE, CastSkillMovePayload.STREAM_CODEC, CastSkillMovePayload.GAMEPLAY_HANDLER);
   }

   public static boolean enabled() {
      Boolean over = runtimeOverride;
      if (over != null) {
         return over;
      } else {
         return Boolean.getBoolean("blockclover.serverAudit") && "true".equalsIgnoreCase(System.getenv("CLOVER_QA_SKILL_TREES"))
            ? true
            : CloverServerConfig.skillTreesEnabled();
      }
   }

   @Nullable
   public static Boolean runtimeOverride() {
      return runtimeOverride;
   }

   public static void setRuntimeOverride(@Nullable Boolean value) {
      runtimeOverride = value;
      ACTIVE_BUILD_CACHE.clear();
   }

   public static int castId(long startTick) {
      return (int)startTick;
   }

   public static SkillBuild of(ServerPlayer player) {
      if (!enabled()) {
         return SkillBuild.EMPTY;
      } else {
         String book = equippedBookId(player);
         if (book.isEmpty()) {
            return SkillBuild.EMPTY;
         } else {
            SkillSave save = saveOf(player);
            List<String> rawNodes = save.nodesOf(book);
            if (rawNodes.isEmpty()) {
               return SkillBuild.EMPTY;
            } else {
               int level = CloverStats.stats(player).level();
               QuestSave qSave = (QuestSave)player.getData(CloverQuests.QUEST_SAVE);
               UnlockMarks marks = (UnlockMarks)player.getData(CloverAttachments.UNLOCK_MARKS);
               boolean qaOpen = CloverPages.isQaOpen(player);
               Map<String, Boolean> liveFlags = QuestService.liveFlagsOrNull(player);
               int liveFlagsSize = liveFlags == null ? -1 : liveFlags.size();
               UUID id = player.getUUID();
               CloverSkills.CachedActive cached = ACTIVE_BUILD_CACHE.get(id);
               if (cached != null
                  && book.equals(cached.book)
                  && save.revision() == cached.revision
                  && rawNodes == cached.nodes
                  && save.bankedPoints() == cached.bankedPoints
                  && level == cached.level
                  && qSave == cached.questSave
                  && marks == cached.marks
                  && qaOpen == cached.qaOpen
                  && liveFlags == cached.liveFlags
                  && liveFlagsSize == cached.liveFlagsSize) {
                  return cached.build;
               } else {
                  Map<String, Boolean> flags = liveFlags != null ? liveFlags : QuestService.flags(player);
                  Predicate<String> finished = q -> flags.getOrDefault(QuestRules.doneFlag(q), false);
                  SkillTreeRules.BuildContext ctx = contextOf(player, book, save.bankedPoints(), level, finished);
                  SkillBuild resolved = ENGINE.resolveActive(save, book, ctx, true);
                  ACTIVE_BUILD_CACHE.put(
                     id,
                     new CloverSkills.CachedActive(
                        book, save.revision(), rawNodes, save.bankedPoints(), level, qSave, marks, qaOpen, liveFlags, liveFlagsSize, resolved
                     )
                  );
                  return resolved;
               }
            }
         }
      }
   }

   public static SkillBuild of(@Nullable LivingEntity entity) {
      return entity instanceof ServerPlayer player ? of(player) : SkillBuild.EMPTY;
   }

   public static SkillBuild ofCast(ServerPlayer player, int castId) {
      return ENGINE.ofCast(player.getUUID(), castId, enabled());
   }

   public static SkillBuild ofCast(@Nullable LivingEntity entity, int castId) {
      return entity instanceof ServerPlayer player ? ofCast(player, castId) : SkillBuild.EMPTY;
   }

   public static void cue(ServerPlayer caster, String kind, @Nullable Entity subject, SkillCue cue) {
      if (enabled() && kind != null && !kind.isEmpty() && cue != null && cue.ticks() > 0) {
         int subjectId = subject == null ? caster.getId() : subject.getId();
         long from = caster.level().getGameTime();
         SkillCueState state = ENGINE.addCue(caster.getUUID(), subjectId, kind, from, cue, evicted -> deliverCue(caster, evicted, true));
         if (state != null) {
            deliverCue(caster, state, false);
         }
      }
   }

   public static void endCue(ServerPlayer caster, String kind, @Nullable Entity subject) {
      if (kind != null && !kind.isEmpty()) {
         int subjectId = subject == null ? caster.getId() : subject.getId();

         for (SkillCueState row : ENGINE.endCue(caster.getUUID(), kind, subjectId)) {
            deliverCue(caster, row, true);
         }
      }
   }

   private static boolean isFriendlyViewer(ServerPlayer caster, LivingEntity viewer) {
      return FightGroups.canInteract(caster, viewer) && (CloverLotusCombat.ally(caster, viewer) || Parties.together(caster, viewer));
   }

   private static void deliverCue(ServerPlayer caster, SkillCueState row, boolean remove) {
      SkillCuePayload packet = new SkillCuePayload(caster.getId(), remove, row);
      String recipient = row.text("recipient", "");
      if (!recipient.isEmpty()) {
         try {
            int recId = Integer.parseInt(recipient);
            if (caster.level().getEntity(recId) instanceof ServerPlayer recPlayer) {
               PacketDistributor.sendToPlayer(recPlayer, packet, new CustomPacketPayload[0]);
            }
         } catch (NumberFormatException var10) {
         }
      } else {
         String visibleTo = row.text("visibleTo", "");
         if ("wearer".equals(visibleTo)) {
            if (caster.level().getEntity(row.id()) instanceof ServerPlayer wearer) {
               PacketDistributor.sendToPlayer(wearer, packet, new CustomPacketPayload[0]);
            }
         } else if ("observers".equals(visibleTo)) {
            PacketDistributor.sendToPlayersTrackingEntity(caster, packet, new CustomPacketPayload[0]);
         } else if (row.own()) {
            PacketDistributor.sendToPlayer(caster, packet, new CustomPacketPayload[0]);
         } else {
            String visibility = row.text("visibility", "");
            if ("true".equals(row.text("friendly", "")) || "party".equals(visibility)) {
               PacketDistributor.sendToPlayer(caster, packet, new CustomPacketPayload[0]);
               ServerLevel var8 = caster.level();
               if (var8 instanceof ServerLevel) {
                  for (ServerPlayer viewer : var8.getChunkSource().chunkMap.getPlayersWatching(caster)) {
                     if (viewer != caster && isFriendlyViewer(caster, viewer)) {
                        PacketDistributor.sendToPlayer(viewer, packet, new CustomPacketPayload[0]);
                     }
                  }
               }
            } else if ("others".equals(visibility)) {
               PacketDistributor.sendToPlayersTrackingEntity(caster, packet, new CustomPacketPayload[0]);
            } else {
               PacketDistributor.sendToPlayersTrackingEntityAndSelf(caster, packet, new CustomPacketPayload[0]);
            }
         }
      }
   }

   public static boolean onCooldown(ServerPlayer player, String family) {
      return cooldownLeft(player, family) > 0;
   }

   public static int cooldownLeft(ServerPlayer player, String family) {
      return family != null && !family.isEmpty() ? saveOf(player).cooldownLeft(family, worldClock(player)) : 0;
   }

   public static void startCooldown(ServerPlayer player, String family, int ticks) {
      if (family != null && !family.isEmpty() && ticks > 0) {
         SkillSave current = saveOf(player);
         SkillSave next = current.withCooldown(family, worldClock(player), ticks);
         if (!next.equals(current)) {
            player.setData(SKILL_SAVE, next);
         }
      }
   }

   public static void reduceCooldown(ServerPlayer player, String family, int refundTicks) {
      if (family != null && !family.isEmpty() && refundTicks > 0) {
         SkillSave current = saveOf(player);
         SkillSave next = current.reduceCooldown(family, worldClock(player), refundTicks);
         if (!next.equals(current)) {
            player.setData(SKILL_SAVE, next);
         }
      }
   }

   public static int snapshotCast(ServerPlayer player, int castId, String moveId) {
      if (!enabled()) {
         return castId;
      } else {
         SkillBuild snapshot = of(player);
         if (snapshot.book().isEmpty()) {
            snapshot = new SkillBuild(equippedBookId(player), Set.of());
         }

         ENGINE.snapshotCast(player.getUUID(), castId, snapshot);
         if (HealthCombatActivity.offensivePage(moveId)) {
            markCombat(player);
         }

         PacketDistributor.sendToPlayersTrackingEntityAndSelf(
            player, new SkillCastSyncPayload(player.getId(), castId, snapshot.book(), List.copyOf(snapshot.nodes())), new CustomPacketPayload[0]
         );
         return castId;
      }
   }

   public static void endCast(ServerPlayer player, int castId) {
      ENGINE.endCast(player.getUUID(), castId);
   }

   public static void registerListener(String book, SkillListener listener) {
      if (book != null && !book.isEmpty() && listener != null) {
         List<SkillListener> list = LISTENERS.computeIfAbsent(book, ignored -> new ArrayList<>());
         if (!list.contains(listener)) {
            list.add(listener);
         }
      }
   }

   public static void fireHit(SkillEvent.Hit event) {
      if (enabled() && event != null) {
         markCombat(event.caster());

         for (SkillListener listener : listenersOf(event.build().book())) {
            listener.hit(event);
         }
      }
   }

   public static void fireHitTaken(SkillEvent.HitTaken event) {
      if (enabled() && event != null) {
         markCombat(event.victim());

         for (SkillListener listener : listenersOf(event.build().book())) {
            listener.hitTaken(event);
         }
      }
   }

   public static void fireDodge(SkillEvent.Dodge event) {
      if (enabled() && event != null) {
         if (event.evaded()) {
            markCombat(event.player());
         }

         for (SkillListener listener : listenersOf(event.build().book())) {
            listener.dodge(event);
         }
      }
   }

   public static void fireCast(SkillEvent.Cast event) {
      if (enabled() && event != null) {
         for (SkillListener listener : listenersOf(event.build().book())) {
            listener.cast(event);
         }
      }
   }

   public static void fireKill(SkillEvent.Kill event) {
      if (enabled() && event != null) {
         markCombat(event.killer());

         for (SkillListener listener : listenersOf(event.build().book())) {
            listener.kill(event);
         }
      }
   }

   private static List<SkillListener> listenersOf(String book) {
      if (book != null && !book.isEmpty()) {
         List<SkillListener> list = LISTENERS.get(book);
         return list == null ? List.of() : List.copyOf(list);
      } else {
         return List.of();
      }
   }

   public static void registerMoveCaster(String moveId, SkillMoveCaster caster) {
      if (moveId != null && !moveId.isEmpty() && caster != null) {
         MOVE_CASTERS.put(moveId, caster);
      }
   }

   public static boolean tryCastSkillMove(ServerPlayer player, String moveId) {
      if (!enabled() || moveId == null || moveId.isEmpty()) {
         return false;
      } else if (canUseSkills(player) && CloverPages.free(player)) {
         String ownerBook = SkillTrees.bookOfMove(moveId);
         String nodeId = SkillTrees.nodeOfMove(moveId);
         if (ownerBook != null && nodeId != null) {
            CloverGrimoires.Book equipped = CloverPlayerGrimoire.equipped(player);
            if (equipped != null && ownerBook.equals(equipped.id())) {
               SkillBuild build = of(player);
               if (!build.active(nodeId)) {
                  return false;
               } else {
                  String reqMode = SkillSlotRules.requiresMode(moveId);
                  if (reqMode != null && !CloverCastService.modeReadyForSkillMove(player, reqMode)) {
                     return false;
                  } else if (onCooldown(player, moveId)) {
                     return false;
                  } else {
                     long now = worldClock(player);
                     Long last = LAST_SKILL_MOVE_CAST.get(player.getUUID());
                     if (last != null && now >= last && now - last < 4L) {
                        return false;
                     } else {
                        long castTick = player.level().getGameTime();
                        int cid = castId(castTick);
                        SkillMoveCaster custom = MOVE_CASTERS.get(moveId);
                        boolean started;
                        if (custom != null) {
                           started = custom.cast(player, build, cid);
                           if (started) {
                              LAST_SKILL_MOVE_CAST.put(player.getUUID(), now);
                              CloverStats.recordCombat(player);
                              snapshotCast(player, cid, moveId);
                              fireCast(new SkillEvent.Cast(player, build, moveId, cid, player.position(), player.position(), 0.0, castTick));
                           }
                        } else {
                           started = CloverCastService.tryCastSkillMove(player, equipped, moveId);
                           if (started) {
                              LAST_SKILL_MOVE_CAST.put(player.getUUID(), now);
                           }
                        }

                        return started;
                     }
                  }
               }
            } else {
               return false;
            }
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   public static SkillSave saveOf(ServerPlayer player) {
      return (SkillSave)player.getData(SKILL_SAVE);
   }

   public static String equippedBookId(ServerPlayer player) {
      CloverGrimoires.Book book = CloverPlayerGrimoire.equipped(player);
      return book == null ? "" : book.id();
   }

   public static Set<String> milestonesOf(ServerPlayer player) {
      Map<String, Boolean> flags = QuestService.flags(player);
      return milestonesOf(player, q -> flags.getOrDefault(QuestRules.doneFlag(q), false));
   }

   private static Set<String> milestonesOf(ServerPlayer player, Predicate<String> finished) {
      boolean hasBook = CloverPlayerGrimoire.equipped(player) != null || !CloverPlayerGrimoire.of(player).books().isEmpty();
      return SkillTreeRules.milestonesFromQuests(hasBook, finished);
   }

   public static Set<String> openPagesOf(ServerPlayer player, String book) {
      Map<String, Boolean> flags = QuestService.flags(player);
      return CloverPages.openIds(player, book, q -> flags.getOrDefault(QuestRules.doneFlag(q), false));
   }

   public static SkillTreeRules.BuildContext contextOf(ServerPlayer player, String book, int bankedPoints) {
      int level = CloverStats.stats(player).level();
      Map<String, Boolean> flags = QuestService.flags(player);
      return contextOf(player, book, bankedPoints, level, q -> flags.getOrDefault(QuestRules.doneFlag(q), false));
   }

   private static SkillTreeRules.BuildContext contextOf(ServerPlayer player, String book, int bankedPoints, int level, Predicate<String> finished) {
      return new SkillTreeRules.BuildContext(level, milestonesOf(player, finished), CloverPages.openIds(player, book, finished), bankedPoints);
   }

   public static boolean inCombat(ServerPlayer player) {
      return ENGINE.inCombat(player.getUUID(), worldClock(player));
   }

   public static boolean castOrChannelInProgress(ServerPlayer player) {
      long now = player.level().getGameTime();
      return CloverCastService.drawing(player.getUUID(), now)
         || CloverAstaKit.busy(player)
         || CloverMarsCombat.busy(player)
         || CloverHeathCombat.busy(player)
         || CloverLuckCombat.busy(player)
         || CloverRevchiCombat.busy(player)
         || CloverMimosaCombat.handsBusy(player)
         || CloverSekkeCombat.busy(player)
         || CloverLotusCombat.busy(player)
         || CloverNoelleCombat.castingOrHoldingNest(player)
         || CloverMagnaCombat.dashBusy(player)
         || CloverMagnaCombat.isCaged(player);
   }

   public static boolean canRespec(ServerPlayer player) {
      return canUseSkills(player) && !inCombat(player) && !castOrChannelInProgress(player);
   }

   private static boolean canUseSkills(ServerPlayer player) {
      return player.isAlive() && !player.isRemoved() && !player.isSpectator();
   }

   static void handleConfirmRequest(ServerPlayer player, String book, List<String> nodes, int revision) {
      if (ENGINE.admitConfirm(player.getUUID(), worldClock(player))) {
         handleConfirm(player, book, nodes, revision);
      }
   }

   static boolean admitMoveRequest(ServerPlayer player) {
      return canUseSkills(player) && ENGINE.admitMove(player.getUUID(), worldClock(player));
   }

   static void handleConfirm(ServerPlayer player, String book, List<String> requestedNodes, int revision) {
      if (canUseSkills(player)) {
         SkillSave save = saveOf(player);
         String equipped = equippedBookId(player);
         SkillTreeRules.BuildContext ctx = contextOf(player, equipped, save.bankedPoints());
         SkillEngine.ConfirmOutcome outcome = ENGINE.confirm(
            player.getUUID(),
            save,
            equipped,
            ctx,
            enabled(),
            inCombat(player),
            castOrChannelInProgress(player),
            book,
            requestedNodes,
            revision,
            worldClock(player)
         );
         if (outcome.status() == SkillEngine.Status.ACCEPTED) {
            player.setData(SKILL_SAVE, outcome.save());
            ACTIVE_BUILD_CACHE.remove(player.getUUID());
            if (!outcome.save().nodesOf(book).containsAll(save.nodesOf(book))) {
               clearAndBroadcastCues(player);
               CloverLuckCombat.clearEquipment(player);
               CloverMarsCombat.clearModes(player);
               CloverModeService.forceStop(player);
            }

            syncOwner(player, outcome.newlyAdded(), "");
            syncTrackers(player);
         } else if (outcome.status() == SkillEngine.Status.IDEMPOTENT) {
            if (!outcome.save().equals(save)) {
               player.setData(SKILL_SAVE, outcome.save());
               ACTIVE_BUILD_CACHE.remove(player.getUUID());
            }

            syncOwner(player, List.of(), "");
         } else {
            syncOwner(player, List.of(), outcome.refusal());
         }
      }
   }

   public static void onContextChanged(ServerPlayer player) {
      ACTIVE_BUILD_CACHE.remove(player.getUUID());
      if (player.connection != null) {
         String equipped = equippedBookId(player);
         String prev = LAST_EQUIPPED.put(player.getUUID(), equipped);
         if (prev != null && !prev.equals(equipped)) {
            clearAndBroadcastCues(player);
            ENGINE.onBookSwap(player.getUUID());
         }

         sanitizeEquippedSave(player, equipped);
         syncOwner(player, List.of(), "");
         syncTrackersIfChanged(player);
      }
   }

   private static void sanitizeEquippedSave(ServerPlayer player, String equipped) {
      if (enabled() && !equipped.isEmpty()) {
         SkillTreeDef.Tree tree = SkillTrees.get(equipped);
         if (tree != null) {
            SkillSave save = saveOf(player);
            List<String> stored = save.nodesOf(equipped);
            if (!stored.isEmpty()) {
               List<String> clean = stored.stream().filter(id -> tree.node(id) != null).toList();
               if (!clean.equals(stored)) {
                  List<String> retiredDropped = stored.stream().filter(id -> tree.node(id) == null && tree.retired(id) != null).toList();
                  if (!retiredDropped.isEmpty()) {
                     PENDING_RETIRED_REFUNDS.put(player.getUUID(), retiredDropped);
                  }

                  player.setData(SKILL_SAVE, save.withCleanedBook(equipped, clean));
                  ACTIVE_BUILD_CACHE.remove(player.getUUID());
               }
            }
         }
      }
   }

   public static void syncOwner(ServerPlayer player, List<String> newlyAdded, String refusal) {
      if (player.connection != null) {
         SkillSave save = saveOf(player);
         String equipped = equippedBookId(player);
         int level = CloverStats.stats(player).level();
         Map<String, Boolean> flags = QuestService.flags(player);
         Predicate<String> finished = q -> flags.getOrDefault(QuestRules.doneFlag(q), false);
         Set<String> milestones = milestonesOf(player, finished);
         boolean combat = !canRespec(player);
         LAST_IN_COMBAT.put(player.getUUID(), combat);
         Set<String> booksToSend = new LinkedHashSet<>(CloverPlayerGrimoire.of(player).books());
         if (!equipped.isEmpty()) {
            booksToSend.add(equipped);
         }

         booksToSend.addAll(save.books().keySet());
         Map<String, SkillTreeRules.BuildContext> contexts = new LinkedHashMap<>();
         Map<String, List<String>> openPages = new LinkedHashMap<>();

         for (String book : booksToSend) {
            if (SkillTrees.get(book) != null) {
               Set<String> open = CloverPages.openIds(player, book, finished);
               openPages.put(book, List.copyOf(open));
               contexts.put(book, new SkillTreeRules.BuildContext(level, milestones, open, save.bankedPoints()));
            }
         }

         Map<String, List<String>> legalBooks = ENGINE.legalBooksMap(save, contexts);
         List<String> retiredRefunds = PENDING_RETIRED_REFUNDS.remove(player.getUUID());
         PacketDistributor.sendToPlayer(
            player,
            new SkillSyncPayload(
               enabled(),
               save.revision(),
               equipped,
               level,
               save.bankedPoints(),
               combat,
               List.copyOf(milestones),
               legalBooks,
               openPages,
               newlyAdded,
               refusal,
               retiredRefunds == null ? List.of() : retiredRefunds
            ),
            new CustomPacketPayload[0]
         );
      }
   }

   public static void syncTrackers(ServerPlayer player) {
      if (player.connection != null) {
         boolean on = enabled();
         SkillBuild active = of(player);
         TRACKER_SYNC_GATE.recordSent(player.getUUID(), SkillTrackerSyncGate.Snapshot.of(player.getId(), on, active));
         PacketDistributor.sendToPlayersTrackingEntityAndSelf(
            player, new SkillTrackerSyncPayload(player.getId(), on, active.book(), List.copyOf(active.nodes())), new CustomPacketPayload[0]
         );
      }
   }

   private static void syncTrackersIfChanged(ServerPlayer player) {
      if (player.connection != null) {
         boolean on = enabled();
         SkillBuild active = of(player);
         if (TRACKER_SYNC_GATE.markIfChanged(player.getUUID(), SkillTrackerSyncGate.Snapshot.of(player.getId(), on, active))) {
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(
               player, new SkillTrackerSyncPayload(player.getId(), on, active.book(), List.copyOf(active.nodes())), new CustomPacketPayload[0]
            );
         }
      }
   }

   static void syncAllOnline(MinecraftServer server) {
      boolean nowEnabled = enabled();
      lastObservedEnabled = nowEnabled;
      ACTIVE_BUILD_CACHE.clear();
      TRACKER_SYNC_GATE.clear();
      if (nowEnabled) {
         for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            SkillSave save = saveOf(player);
            SkillSave pruned = save.pruneCooldowns(worldClock(player));
            if (!pruned.equals(save)) {
               player.setData(SKILL_SAVE, pruned);
            }

            sanitizeEquippedSave(player, equippedBookId(player));
            syncOwner(player, List.of(), "");
            syncTrackers(player);
         }
      } else {
         for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            clearAndBroadcastCues(player);
         }

         ENGINE.clearAll();
         LAST_IN_COMBAT.clear();
         LAST_SKILL_MOVE_CAST.clear();
         PENDING_RETIRED_REFUNDS.clear();

         for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            syncOwner(player, List.of(), "");
            syncTrackers(player);
         }
      }
   }

   static SkillSave giveBankedPoints(ServerPlayer player, int delta) {
      SkillSave save = saveOf(player);
      SkillSave updated = save.withBankedPoints(save.bankedPoints() + delta);
      if (!updated.equals(save)) {
         SkillBuild previous = of(player);
         player.setData(SKILL_SAVE, updated);
         ACTIVE_BUILD_CACHE.remove(player.getUUID());
         syncOwner(player, List.of(), "");
         if (!of(player).nodes().equals(previous.nodes())) {
            syncTrackers(player);
         }
      }

      return updated;
   }

   static SkillTreeRules.CheckResult adminLearn(ServerPlayer player, String nodeId) {
      if (!enabled()) {
         return SkillTreeRules.CheckResult.fail("Skill trees are disabled on this server.");
      } else {
         String book = equippedBookId(player);
         SkillTreeDef.Tree tree = SkillTrees.get(book);
         if (tree == null) {
            return SkillTreeRules.CheckResult.fail("no skill tree for equipped book");
         } else {
            SkillSave save = saveOf(player);
            SkillTreeRules.BuildContext ctx = contextOf(player, book, save.bankedPoints());
            SkillTreeRules.BuildState state = SkillTreeRules.sanitize(tree, save.nodesOf(book), ctx);
            SkillTreeRules.CheckResult check = SkillTreeRules.canAllocate(tree, state, nodeId);
            if (!check.ok()) {
               return check;
            } else {
               SkillTreeRules.BuildState next = SkillTreeRules.allocate(tree, state, nodeId);
               SkillEngine.ConfirmOutcome outcome = ENGINE.confirm(
                  player.getUUID(),
                  save,
                  book,
                  ctx,
                  enabled(),
                  inCombat(player),
                  castOrChannelInProgress(player),
                  book,
                  next.selected(),
                  save.revision(),
                  worldClock(player)
               );
               if (outcome.status() != SkillEngine.Status.ACCEPTED) {
                  return SkillTreeRules.CheckResult.fail(Component.translatable(outcome.refusal()).getString());
               } else {
                  player.setData(SKILL_SAVE, outcome.save());
                  ACTIVE_BUILD_CACHE.remove(player.getUUID());
                  syncOwner(player, List.of(nodeId), "");
                  syncTrackers(player);
                  return SkillTreeRules.CheckResult.OK;
               }
            }
         }
      }
   }

   static void adminReset(ServerPlayer player, String book) {
      SkillSave save = saveOf(player);
      SkillSave updated = save.withBook(book, List.of());
      player.setData(SKILL_SAVE, updated);
      ACTIVE_BUILD_CACHE.remove(player.getUUID());
      if (book.equals(equippedBookId(player))) {
         clearAndBroadcastCues(player);
         CloverLuckCombat.clearEquipment(player);
         CloverMarsCombat.clearModes(player);
         CloverModeService.forceStop(player);
      }

      syncOwner(player, List.of(), "");
      syncTrackers(player);
   }

   @Nullable
   static List<String> adminApplyPreset(ServerPlayer player, String book, String presetName) {
      SkillTreeDef.Tree tree = SkillTrees.get(book);
      if (tree != null && tree.build(presetName) != null) {
         SkillSave save = saveOf(player);
         SkillTreeRules.BuildContext ctx = contextOf(player, book, save.bankedPoints());
         SkillTreeRules.BuildState loaded = SkillTreeRules.loadBuild(tree, SkillTreeRules.emptyBuild(ctx), presetName);
         player.setData(SKILL_SAVE, save.withBook(book, loaded.selected()));
         ACTIVE_BUILD_CACHE.remove(player.getUUID());
         syncOwner(player, loaded.selected(), "");
         syncTrackers(player);
         return loaded.selected();
      } else {
         return null;
      }
   }

   public static List<SkillCueState> cuesVisibleTo(ServerPlayer caster, LivingEntity viewer) {
      return ENGINE.cuesForViewer(caster.getUUID(), caster.getId(), viewer.getId(), isFriendlyViewer(caster, viewer), caster.level().getGameTime());
   }

   static void cleanupAuditPlayer(ServerPlayer player) {
      UUID id = player.getUUID();
      ENGINE.clearCombat(id);
      ENGINE.onLogout(id);
      LAST_EQUIPPED.remove(id);
      LAST_IN_COMBAT.remove(id);
      LAST_SKILL_MOVE_CAST.remove(id);
      PENDING_RETIRED_REFUNDS.remove(id);
      ACTIVE_BUILD_CACHE.remove(id);
      TRACKER_SYNC_GATE.invalidate(id);
   }

   static Map<String, Integer> diagnosticSizes() {
      Map<String, Integer> out = new LinkedHashMap<>(ENGINE.diagnosticSizes());
      out.put("lastEquipped", LAST_EQUIPPED.size());
      out.put("lastInCombat", LAST_IN_COMBAT.size());
      out.put("lastSkillMoveCast", LAST_SKILL_MOVE_CAST.size());
      out.put("activeBuildCache", ACTIVE_BUILD_CACHE.size());
      out.put("lastTrackerSync", TRACKER_SYNC_GATE.size());
      return out;
   }

   static void pruneCuesNow(long now) {
      ENGINE.pruneCues(now);
   }

   static void markCombatForAudit(ServerPlayer player) {
      markCombat(player);
   }

   static void handleLogin(ServerPlayer player) {
      SkillSave save = saveOf(player);
      SkillSave pruned = save.pruneCooldowns(worldClock(player));
      if (!pruned.equals(save)) {
         player.setData(SKILL_SAVE, pruned);
      }

      LAST_EQUIPPED.put(player.getUUID(), equippedBookId(player));
      TRACKER_SYNC_GATE.invalidate(player.getUUID());
      onContextChanged(player);
   }

   static void handleRespawn(ServerPlayer player) {
      ENGINE.onDeath(player.getUUID());
      LAST_EQUIPPED.put(player.getUUID(), equippedBookId(player));
      TRACKER_SYNC_GATE.invalidate(player.getUUID());
      onContextChanged(player);
   }

   static void handleChangedDimension(ServerPlayer player) {
      clearAndBroadcastCues(player);
      TRACKER_SYNC_GATE.invalidate(player.getUUID());
      onContextChanged(player);
   }

   static void handleLogout(ServerPlayer player) {
      UUID id = player.getUUID();
      ENGINE.onLogout(id);
      LAST_EQUIPPED.remove(id);
      LAST_IN_COMBAT.remove(id);
      LAST_SKILL_MOVE_CAST.remove(id);
      PENDING_RETIRED_REFUNDS.remove(id);
      ACTIVE_BUILD_CACHE.remove(id);
      TRACKER_SYNC_GATE.invalidate(id);
   }

   static void handleDeath(ServerPlayer dead) {
      clearAndBroadcastCues(dead);
      ENGINE.onDeath(dead.getUUID());
      ACTIVE_BUILD_CACHE.remove(dead.getUUID());
      LAST_IN_COMBAT.remove(dead.getUUID());
      TRACKER_SYNC_GATE.invalidate(dead.getUUID());
   }

   static void handleServerStopped() {
      ENGINE.clearAll();
      LAST_EQUIPPED.clear();
      LAST_IN_COMBAT.clear();
      LAST_SKILL_MOVE_CAST.clear();
      ACTIVE_BUILD_CACHE.clear();
      TRACKER_SYNC_GATE.clear();
      lastObservedEnabled = false;
      runtimeOverride = null;
   }

   static void checkLiveSwitch(MinecraftServer server) {
      boolean nowEnabled = enabled();
      if (nowEnabled != lastObservedEnabled) {
         syncAllOnline(server);
      }
   }

   private static long worldClock(ServerPlayer player) {
      MinecraftServer server = player.level().getServer();
      return server != null ? server.overworld().getGameTime() : player.level().getGameTime();
   }

   private static void markCombat(ServerPlayer player) {
      if (enabled()) {
         long now = worldClock(player);
         boolean was = ENGINE.inCombat(player.getUUID(), now);
         ENGINE.markCombat(player.getUUID(), now);
         if (!was) {
            LAST_IN_COMBAT.put(player.getUUID(), true);
            syncOwner(player, List.of(), "");
         }
      }
   }

   private static void clearAndBroadcastCues(ServerPlayer player) {
      for (SkillCueState row : ENGINE.clearCues(player.getUUID())) {
         deliverCue(player, row, true);
      }
   }

   private static void onLogin(PlayerLoggedInEvent event) {
      if (event.getEntity() instanceof ServerPlayer player) {
         handleLogin(player);
      }
   }

   private static void onRespawn(PlayerRespawnEvent event) {
      if (event.getEntity() instanceof ServerPlayer player) {
         handleRespawn(player);
      }
   }

   private static void onChangedDimension(PlayerChangedDimensionEvent event) {
      if (event.getEntity() instanceof ServerPlayer player) {
         handleChangedDimension(player);
      }
   }

   private static void onLogout(PlayerLoggedOutEvent event) {
      if (event.getEntity() instanceof ServerPlayer player) {
         handleLogout(player);
      }
   }

   private static void onStartTracking(StartTracking event) {
      if (enabled() && event.getEntity() instanceof ServerPlayer tracker && event.getTarget() instanceof ServerPlayer target) {
         SkillBuild var8 = of(target);
         PacketDistributor.sendToPlayer(
            tracker, new SkillTrackerSyncPayload(target.getId(), enabled(), var8.book(), List.copyOf(var8.nodes())), new CustomPacketPayload[0]
         );

         for (Entry<Integer, SkillBuild> cast : ENGINE.activeCasts(target.getUUID()).entrySet()) {
            SkillBuild b = cast.getValue();
            PacketDistributor.sendToPlayer(
               tracker, new SkillCastSyncPayload(target.getId(), cast.getKey(), b.book(), List.copyOf(b.nodes())), new CustomPacketPayload[0]
            );
         }

         for (SkillCueState cue : cuesVisibleTo(target, tracker)) {
            PacketDistributor.sendToPlayer(tracker, new SkillCuePayload(target.getId(), false, cue), new CustomPacketPayload[0]);
         }
      }
   }

   private static void onDeath(LivingDeathEvent event) {
      if (!event.getEntity().level().isClientSide()) {
         if (event.getEntity() instanceof ServerPlayer dead) {
            handleDeath(dead);
         }

         if (enabled() && event.getSource().getEntity() instanceof ServerPlayer killer && killer != event.getEntity()) {
            SkillBuild build = of(killer);
            if (!build.isEmpty()) {
               fireKill(new SkillEvent.Kill(killer, build, event.getEntity(), "", 0, killer.level().getGameTime()));
            }
         }
      }
   }

   private static void onDamagePost(Post event) {
      if (!event.getEntity().level().isClientSide() && !(event.getHealthDamage() <= 0.0F)) {
         if (event.getEntity() instanceof ServerPlayer victim) {
            markCombat(victim);
         }

         if (event.getSource().getEntity() instanceof ServerPlayer attacker && attacker != event.getEntity()) {
            markCombat(attacker);
         }
      }
   }

   private static void onAttack(AttackEntityEvent event) {
      if (event.getEntity() instanceof ServerPlayer player
         && !player.level().isClientSide()
         && event.getTarget() instanceof LivingEntity living
         && living.isAlive()) {
         markCombat(player);
      }
   }

   private static void onPlayerTick(net.neoforged.neoforge.event.tick.PlayerTickEvent.Post event) {
      if (event.getEntity() instanceof ServerPlayer player && player.connection != null) {
         if ((player.level().getGameTime() & 3L) == 0L && enabled()) {
            boolean nowLocked = !canRespec(player);
            Boolean prev = LAST_IN_COMBAT.get(player.getUUID());
            if (prev != null && prev != nowLocked) {
               LAST_IN_COMBAT.put(player.getUUID(), nowLocked);
               syncOwner(player, List.of(), "");
            }
         }
      }
   }

   private static void onServerTick(net.neoforged.neoforge.event.tick.ServerTickEvent.Post event) {
      MinecraftServer server = event.getServer();
      checkLiveSwitch(server);
      long now = server.overworld().getGameTime();
      if (now % 20L == 0L) {
         ENGINE.pruneCues(id -> {
            ServerPlayer caster = server.getPlayerList().getPlayer(id);
            return caster == null ? Long.MAX_VALUE : caster.level().getGameTime();
         });
         ENGINE.pruneCombat(now);
      }
   }

   private static void onServerStarted(ServerStartedEvent event) {
      lastObservedEnabled = enabled();
      int totalNodes = SkillTrees.all().values().stream().mapToInt(t -> t.nodes().size()).sum();
      BlockClover.LOGGER.info("Skill trees: {} ({} books, {} nodes)", new Object[]{lastObservedEnabled ? "ON" : "OFF", SkillTrees.all().size(), totalNodes});
   }

   private static void onServerStopped(ServerStoppedEvent event) {
      handleServerStopped();
   }

   private record CachedActive(
      String book,
      int revision,
      List<String> nodes,
      int bankedPoints,
      int level,
      QuestSave questSave,
      UnlockMarks marks,
      boolean qaOpen,
      @Nullable Map<String, Boolean> liveFlags,
      int liveFlagsSize,
      SkillBuild build
   ) {
   }
}
