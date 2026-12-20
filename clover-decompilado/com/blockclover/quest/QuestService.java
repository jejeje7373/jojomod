package com.blockclover.quest;

import com.blockclover.BlockClover;
import com.blockclover.admin.AdminAnalytics;
import com.blockclover.combat.CloverLotusCombat;
import com.blockclover.combat.Combat;
import com.blockclover.encounter.FightGroups;
import com.blockclover.loot.RewardLoot;
import com.blockclover.loot.RoadTrinkets;
import com.blockclover.loot.TrinketLoot;
import com.blockclover.magic.CloverPages;
import com.blockclover.quest.people.NashRace;
import com.blockclover.quest.people.ResidentDialogue;
import com.blockclover.quest.people.StoryHooks;
import com.blockclover.quest.site.DynamicEncounterDialogue;
import com.blockclover.quest.site.DynamicEncounterDirector;
import com.blockclover.quest.site.DynamicEncounterRules;
import com.blockclover.quest.site.Encounters;
import com.blockclover.quest.site.Errands;
import com.blockclover.quest.site.HageFieldRules;
import com.blockclover.quest.site.HolloPouch;
import com.blockclover.quest.site.PreludePickups;
import com.blockclover.quest.site.SiteGround;
import com.blockclover.release.ReleaseGate;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.PlayerStats;
import com.blockclover.stats.StoryPace;
import com.blockclover.trade.TradeService;
import com.blockclover.worldgen.HageWorld;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

public final class QuestService {
   public static final double TALK_RANGE = 8.0;
   static final String OFFERED_FLAG = "prelude.offered";
   private static final int POLL_TICKS = 20;
   private static final int RATE_TICKS = 4;
   private static final int REPLY_RATE_KEY = -1;
   static final Set<String> HOOK_EVENTS = Set.of("farm_visit", "cook", "eat", "drill", "ceremony_received", "companions_depart", "open_journal", "spend_points");
   private static final Map<UUID, QuestService.Live> LIVE = new HashMap<>();
   private static final Set<UUID> DIRTY_GOODS = new HashSet<>();

   private QuestService() {
   }

   static void register() {
      NeoForge.EVENT_BUS.addListener(e -> e.addListener(BlockClover.id("quests"), new QuestLoader()));
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getPlayer() == null) {
            e.getPlayerList().getPlayers().forEach(QuestService::onReload);
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getEntity() instanceof ServerPlayer player) {
            LIVE.remove(player.getUUID());
            rejoin(player);
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getEntity() instanceof ServerPlayer player) {
            endDialogue(player, QuestDialogueEndPayload.Reason.DEATH);
            rejoin(player);
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getEntity() instanceof ServerPlayer player) {
            endDialogue(player, QuestDialogueEndPayload.Reason.DIMENSION);
            rejoin(player);
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getEntity() instanceof ServerPlayer player) {
            endDialogue(player, QuestDialogueEndPayload.Reason.LOGOUT);
            DIRTY_GOODS.remove(player.getUUID());
            QuestService.Live live = LIVE.remove(player.getUUID());
            if (live != null && live.state != null && live.state.roadClockStart >= 0L) {
               player.setData(CloverQuests.QUEST_SAVE, ((QuestSave)player.getData(CloverQuests.QUEST_SAVE)).with(live.state));
            }
         }
      });
      NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, true, e -> {
         if (e.getPlayer() instanceof ServerPlayer player && Errands.isTrackedGood(e.getEntity().getItem())) {
            goodsChanged(player);
            markGoodsDirty(player);
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getEntity() instanceof ServerPlayer player) {
            goodsChanged(player);
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getEntity() instanceof ServerPlayer player) {
            endDialogue(player, QuestDialogueEndPayload.Reason.DEATH);
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getEntity() instanceof ServerPlayer player && !e.wakeImmediately() && !e.updateLevel()) {
            slept(player);
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getEntity() instanceof ServerPlayer player) {
            tick(player);
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> flushDirtyGoods(e.getServer()));
      NeoForge.EVENT_BUS.addListener(e -> {
         LIVE.clear();
         DIRTY_GOODS.clear();
      });
   }

   @Nullable
   static QuestRules.Ctx ctx() {
      QuestData data = QuestLoader.data();
      return data == null ? null : new QuestRules.Ctx(data, CloverStats.table(), true, StoryPace.game());
   }

   @Nullable
   private static QuestService.Live live(ServerPlayer player) {
      QuestService.Live live = LIVE.get(player.getUUID());
      if (live == null) {
         QuestRules.Ctx ctx = ctx();
         if (ctx == null || player.connection == null) {
            return null;
         }

         live = new QuestService.Live();
         QuestSave save = (QuestSave)player.getData(CloverQuests.QUEST_SAVE);

         try {
            if (save.newer() || save.unreadable() != null) {
               throw new IllegalStateException(save.newer() ? "written by a newer build" : "not a quest save");
            }

            boolean migrating = save.needsUpgrade();
            String from = save.revision();
            if (migrating) {
               Map<String, String> backups = (Map<String, String>)player.getData(CloverQuests.QUEST_BACKUPS);
               Map<String, String> updated = save.backup(backups);
               if (updated != backups) {
                  player.setData(CloverQuests.QUEST_BACKUPS, updated);
               }
            }

            QuestSave.Upgrade upgrade = save.isEmpty() ? null : save.upgrade();
            QuestState state = upgrade == null ? QuestServiceRules.fresh(ctx.data(), player.getUUID()) : QuestState.fromJson(upgrade.record().json());
            releaseFor(player, ctx).bind(state);
            if (save.isEmpty()) {
               state.level = CloverStats.stats(player).level();
               state.xp = CloverStats.stats(player).xp();
            }

            long before = state.xpEarned;
            if (state.started) {
               state.basket = Errands.held(player, ctx.data(), state);
               live.goodsSynced = true;
            }

            QuestServiceRules.repair(ctx, state);
            if (state.xpEarned > before) {
               CloverStats.addXp(player, state.xpEarned - before);
            }

            if (migrating || state.xpEarned > before) {
               QuestSave result = (upgrade == null ? save : upgrade.record()).with(state);
               player.setData(CloverQuests.QUEST_SAVE, result);
               if (migrating) {
                  BlockClover.LOGGER
                     .info(
                        "Quests: upgraded {} from {} to {} ({} quest records). {}",
                        new Object[]{player.getUUID(), from, result.revision(), state.quests.size(), upgrade.changes()}
                     );
               }
            }

            live.state = state;
            live.saved = new JsonObject();
         } catch (RuntimeException var11) {
            BlockClover.LOGGER.error("Quests: the save of {} cannot be read; it is kept as it is and their story is off", player.getPlainTextName(), var11);
         }

         LIVE.put(player.getUUID(), live);
      }

      return live.state == null ? null : live;
   }

   public static boolean finished(ServerPlayer player, String quest) {
      return flags(player).getOrDefault(QuestRules.doneFlag(quest), false);
   }

   public static Map<String, Boolean> flags(ServerPlayer player) {
      QuestService.Live live = LIVE.get(player.getUUID());
      if (live != null && live.state != null) {
         return live.state.flags;
      } else {
         QuestSave save = (QuestSave)player.getData(CloverQuests.QUEST_SAVE);

         try {
            return !save.isEmpty() && !save.newer() && save.unreadable() == null ? save.state().flags : Map.of();
         } catch (RuntimeException var4) {
            return Map.of();
         }
      }
   }

   @Nullable
   public static Map<String, Boolean> liveFlagsOrNull(ServerPlayer player) {
      QuestService.Live live = LIVE.get(player.getUUID());
      return live != null && live.state != null ? live.state.flags : null;
   }

   @Nullable
   public static QuestState state(ServerPlayer player) {
      QuestService.Live live = live(player);
      return live == null ? null : live.state;
   }

   public static void grimoireChanged(ServerPlayer player) {
      QuestService.Live live = LIVE.get(player.getUUID());
      if (live != null && live.state != null && live.state.started) {
         run(player, QuestDialogueEndPayload.Reason.CLOSED, ctx -> true);
      }
   }

   @Nullable
   public static QuestData.Step currentStep(ServerPlayer player, String quest) {
      QuestState state = state(player);
      QuestData data = QuestLoader.data();
      return state != null && data != null && state.started ? QuestRules.currentStep(data, state, quest) : null;
   }

   static boolean run(ServerPlayer player, QuestDialogueEndPayload.Reason ended, Predicate<QuestRules.Ctx> rules) {
      return run(player, ended, true, rules);
   }

   private static boolean run(ServerPlayer player, QuestDialogueEndPayload.Reason ended, boolean syncBefore, Predicate<QuestRules.Ctx> rules) {
      QuestService.Live live = live(player);
      QuestRules.Ctx ctx = ctx();
      if (live != null && ctx != null) {
         QuestState state = live.state;
         QuestServiceRules.loadStats(ctx, state, CloverStats.stats(player));
         if (!state.flags.getOrDefault("grimoire.received", false) && StoryHooks.hasGrimoire(player)) {
            state.flags.put("grimoire.received", true);
         }

         if (state.flags.getOrDefault("grimoire.received", false)) {
            StoryHooks.bookFlags(player, state);
         }

         long before = state.xpEarned;
         if (syncBefore) {
            StoryClock clock = StoryClock.of(player);
            QuestServiceRules.syncCalendar(ctx, state, clock);
         }

         boolean wasStarted = state.started;
         boolean result = rules.test(ctx);
         if (!wasStarted && state.started || state.started && !live.goodsSynced) {
            refreshGoods(player, ctx, state);
            live.goodsSynced = true;
         }

         CookedCredit.settle(ctx, state);
         if (!state.notices.isEmpty() && Errands.settle(player, ctx.data(), state.notices)) {
            refreshGoods(player, ctx, state);
         }

         if (state.xpEarned > before) {
            CloverStats.addXp(player, state.xpEarned - before);
         }

         CloverStats.openHolds(player, quest -> QuestRules.isDone(state, quest));
         QuestServiceRules.loadStats(ctx, state, CloverStats.stats(player));
         if (!live.speakerNpc.isEmpty() && state.session == null) {
            dialogueOver(player, live, ended);
         }

         commit(player, live, ctx);
         return result;
      } else {
         return false;
      }
   }

   private static void commit(ServerPlayer player, QuestService.Live live, QuestRules.Ctx ctx) {
      QuestState state = live.state;
      List<QuestState.Notice> notices = new ArrayList<>(state.notices);
      state.notices.clear();

      for (QuestState.Notice n : notices) {
         if (n.kind().equals("road_reward")) {
            RoadTrinkets.grant(player, n.source());
         }
      }

      notices.removeIf(nx -> nx.kind().equals("road_reward"));
      notices.addAll(RewardLoot.settle(player, state, notices));

      for (QuestState.Notice nx : notices) {
         if (nx.kind().equals("quest_done") && nx.quest() != null) {
            TrinketLoot.awardChest(player, nx.quest());
         }
      }

      List<String> cutscenes = QuestServiceRules.cutscenes(ctx.data(), state, notices);
      JsonObject now = state.toJson();
      boolean changed = !now.equals(live.saved);
      if (changed) {
         live.dirty = true;
         live.saved = now;
         player.setData(CloverQuests.QUEST_SAVE, ((QuestSave)player.getData(CloverQuests.QUEST_SAVE)).with(state));
      }

      if (changed || live.sent == null) {
         AdminAnalytics.progress(player, ctx.data(), state, notices);
         QuestView view = DynamicEncounterDirector.trackerOverlay(player, QuestView.of(ctx, state));
         if (!view.equals(live.sent)) {
            live.sent = view;
            PacketDistributor.sendToPlayer(player, new QuestSyncPayload(view, StoryClock.timeOfDay(player)), new CustomPacketPayload[0]);
         }
      }

      if (!notices.isEmpty()) {
         PacketDistributor.sendToPlayer(player, new QuestNoticesPayload(notices), new CustomPacketPayload[0]);
      }

      String gate = state.release.notice(state);
      if (!gate.equals(live.releaseNotice)) {
         live.releaseNotice = gate;
         if (!gate.isEmpty()) {
            ReleaseGate.notice(player);
         }
      }

      waypoint(player, live, ctx);
      NashRace.settle(player, ctx.data(), notices);
      cutscenes.forEach(id -> QuestEvents.cutscenePoint(player, id));
      if (changed) {
         CloverPages.refresh(player);
         QuestEvents.changed(player, state);
      }
   }

   private static void waypoint(ServerPlayer player, QuestService.Live live, QuestRules.Ctx ctx) {
      QuestWaypointPayload waypoint = DynamicEncounterDirector.waypointOverlay(player, QuestWaypoints.resolve(player, ctx, live.state));
      if (!waypoint.equals(live.waypoint)) {
         live.waypoint = waypoint;
         PacketDistributor.sendToPlayer(player, waypoint, new CustomPacketPayload[0]);
      }
   }

   private static QuestRelease releaseFor(ServerPlayer player, QuestRules.Ctx ctx) {
      int stage = ReleaseGate.current(player);
      return QuestRelease.at(ctx.data(), stage, ReleaseGate::required, ReleaseGate.gateKey(stage));
   }

   public static void releaseChanged(ServerPlayer player) {
      if (LIVE.containsKey(player.getUUID())) {
         rejoin(player);
      }
   }

   private static void rejoin(ServerPlayer player) {
      QuestService.Live live = live(player);
      QuestRules.Ctx ctx = ctx();
      if (live != null && ctx != null) {
         releaseFor(player, ctx).bind(live.state);
         if (live.state.session != null && !live.state.release.allows(live.state.session.quest)) {
            endDialogue(player, QuestDialogueEndPayload.Reason.RELOAD);
         }

         live.polled = null;
         live.sent = null;
         live.waypoint = null;
         live.saved = null;
         live.goodsSynced = false;
         run(player, QuestDialogueEndPayload.Reason.CLOSED, c -> {
            refreshGoods(player, c, live.state);
            live.goodsSynced = live.state.started;
            QuestServiceRules.repair(c, live.state);
            if (live.state.started) {
               QuestRules.refresh(c, live.state);
            }

            for (QuestData.Quest q : c.data().quests) {
               if (live.state.release.allows(q.id)) {
                  QuestState.Progress progress = live.state.quests.get(q.id);
                  if (q.roadPay != null && progress != null && (progress.paid || QuestRules.isDone(live.state, q.id))) {
                     RoadTrinkets.grant(player, q.roadPay);
                  }
               }
            }

            return true;
         });
         poll(player);
      }
   }

   private static void onReload(ServerPlayer player) {
      endDialogue(player, QuestDialogueEndPayload.Reason.RELOAD);
      QuestService.Live live = LIVE.get(player.getUUID());
      if (live != null && live.state == null) {
         LIVE.remove(player.getUUID());
      }

      rejoin(player);
      CloverPages.refresh(player);
   }

   private static void tick(ServerPlayer player) {
      StoryClock.tick(player);
      QuestService.Live live = LIVE.get(player.getUUID());
      if (live != null && live.speaker != null) {
         Entity speaker = live.speaker;
         if (!speaker.isRemoved() && speaker.isAlive()) {
            if (speaker.level() != player.level() || speaker.distanceToSqr(player) > 64.0) {
               endDialogue(player, QuestDialogueEndPayload.Reason.FAR);
            }
         } else {
            endDialogue(player, QuestDialogueEndPayload.Reason.SPEAKER_GONE);
         }
      }

      QuestRules.Ctx ctx = live != null && live.resend && (player.tickCount + player.getId()) % 4 == 0 ? ctx() : null;
      if (ctx != null) {
         live.resend = false;
         if (live.speaker != null && live.state.session != null) {
            send(player, ctx, QuestRules.dialogueBox(ctx, live.state), live.speaker);
         }
      }

      if ((player.tickCount + player.getId()) % 20 == 0 && player.isAlive() && !player.isSpectator()) {
         poll(player);
      }
   }

   private static void poll(ServerPlayer player) {
      QuestService.Live live = live(player);
      QuestRules.Ctx now = ctx();
      if (live != null && now != null) {
         StoryClock clock = StoryClock.of(player);
         int solar = clock.timeOfDay();
         int personalDay = clock.day();
         boolean hage = player.level().dimension() == HageWorld.LEVEL;
         QuestService.Inputs inputs = new QuestService.Inputs(
            now.data(),
            hage,
            hage ? at(player, live, now) : null,
            (long)personalDay,
            QuestServiceRules.hour(solar),
            live.state.session != null,
            CloverStats.stats(player)
         );
         boolean roadClock = RoadDays.travelling(live.state);
         boolean due = false;
         if (roadClock) {
            long dayTwo = live.state.roadDayTwoStart;
            int previousHour = QuestServiceRules.hour(live.state.roadClock);
            long gameTime = player.level().getGameTime();
            RoadDays.tick(live.state, clock.ticks());
            int remaining = live.state.roadArrival >= 0L ? RoadDays.examWait(live.state) : 0;

            for (QuestData.Quest active : QuestRules.activeQuests(now.data(), live.state)) {
               QuestData.Step st = QuestRules.currentStep(now.data(), live.state, active.id);
               if (st != null && RoadDays.waiting(live.state, active, st)) {
                  remaining = RoadDays.minutes(live.state, active);
               }
            }

            due = dayTwo != live.state.roadDayTwoStart
               || remaining != live.roadWait
               || previousHour != QuestServiceRules.hour(live.state.roadClock)
               || live.lastRoadFlush < 0L
               || gameTime - live.lastRoadFlush >= 1200L;
            if (due) {
               live.lastRoadFlush = gameTime;
            }

            live.roadWait = remaining;
         }

         if (hage && FieldLandmarks.visit(now.data(), live.state, player.position())) {
            live.dirty = true;
         }

         if (!due && !live.dirty && inputs.equals(live.polled)) {
            waypoint(player, live, now);
         } else {
            live.polled = inputs;
            live.dirty = false;
            run(player, QuestDialogueEndPayload.Reason.CLOSED, false, ctx -> {
               QuestState state = live.state;
               if (!hage) {
                  state.place = "";
                  QuestServiceRules.syncCalendar(ctx, state, clock);
                  return true;
               } else {
                  if (!state.started) {
                     QuestServiceRules.syncCalendar(ctx, state, clock);
                     offer(player, ctx, state);
                  }

                  if (state.started) {
                     place(player, live, ctx);
                     QuestServiceRules.syncCalendar(ctx, state, clock, true);
                  }

                  return true;
               }
            });
            if (roadClock) {
               live.dirty = false;
            }
         }
      }
   }

   private static void offer(ServerPlayer player, QuestRules.Ctx ctx, QuestState state) {
      QuestData.Quest open = QuestServiceRules.opening(ctx.data(), state);
      if (open != null && CloverStats.rollDone(player)) {
         if (QuestServiceRules.newPlayer(CloverStats.stats(player))) {
            QuestServiceRules.begin(ctx, state);
         } else if (state.flags.putIfAbsent("prelude.offered", true) == null) {
            state.notices.add(new QuestState.Notice("offer", open.title, open.id, null, null, null, 0L, 0));
         }
      }
   }

   private static void place(ServerPlayer player, QuestService.Live live, QuestRules.Ctx ctx) {
      QuestState state = live.state;
      if (state.session == null) {
         String at = at(player, live, ctx);
         if (at == null) {
            state.place = "";
         } else if (!at.equals(state.place)) {
            QuestRules.act(ctx, state, new QuestRules.Event("travel", at));
         }
      }
   }

   @Nullable
   private static String at(ServerPlayer player, QuestService.Live live, QuestRules.Ctx ctx) {
      for (QuestData.Quest q : QuestRules.activeQuests(ctx.data(), live.state)) {
         if (q.roadFlag != null) {
            QuestData.Step step = QuestRules.currentStep(ctx.data(), live.state, q.id);
            QuestLoader.Site site = QuestLoader.sites().get(step.place);
            if (site != null
               && Math.hypot(player.getX() - site.x(), player.getZ() - site.z()) <= site.radius()
               && Math.abs(player.getY() - site.y()) <= Math.max(4.0, site.radius())) {
               return step.place;
            }
         }
      }

      return QuestServiceRules.placeAt(ctx.data(), QuestLoader.sites()::get, player.getX(), player.getY(), player.getZ(), live.state.place);
   }

   private static void slept(ServerPlayer player) {
      QuestService.Live live = live(player);
      if (live != null && live.state.started && player.level().dimension() == HageWorld.LEVEL) {
         run(player, QuestDialogueEndPayload.Reason.CLOSED, ctx -> QuestServiceRules.useBunk(ctx, live.state, StoryClock.of(player), false));
      }
   }

   public static boolean rest(ServerPlayer player) {
      QuestService.Live live = live(player);
      return live != null && live.state.started && player.level().dimension() == HageWorld.LEVEL
         ? run(player, QuestDialogueEndPayload.Reason.CLOSED, ctx -> QuestServiceRules.useBunk(ctx, live.state, StoryClock.of(player), true))
         : false;
   }

   public static boolean event(ServerPlayer player, String type, @Nullable String id) {
      return event(player, type, id, false, null);
   }

   public static boolean event(ServerPlayer player, String type, @Nullable String id, boolean mana, @Nullable String place) {
      QuestService.Live live = live(player);
      if (live != null && live.state.started && HOOK_EVENTS.contains(type)) {
         if ("open_journal".equals(type) && place == null && live.state.journalOpened && !live.dirty && live.polled != null) {
            QuestData data = QuestLoader.data();
            if (data != null && !data.hasActiveStep(live.state, "open_journal") && !RoadDays.travelling(live.state)) {
               StoryClock clock = StoryClock.of(player);
               if (live.polled.data() == data
                  && live.polled.day() == clock.day()
                  && live.polled.hour() == QuestServiceRules.hour(clock.timeOfDay())
                  && live.polled.stats().equals(CloverStats.stats(player))) {
                  return true;
               }
            }
         }

         return run(player, QuestDialogueEndPayload.Reason.CLOSED, ctx -> {
            QuestState state = live.state;
            if (place != null && ctx.data().place(place) == null) {
               return false;
            } else {
               String was = state.place;
               if (place != null) {
                  state.place = place;
               }

               boolean ok = QuestRules.act(ctx, state, new QuestRules.Event(type, id, mana));
               if (ok && (type.equals("cook") || type.equals("eat") || type.equals("drill"))) {
                  CloverLotusCombat.action(player);
               }

               state.place = was;
               return ok;
            }
         });
      } else {
         return false;
      }
   }

   public static boolean encounterDefeat(ServerPlayer player, Mob fighter, String quest, String step, @Nullable UUID killer) {
      if (!QuestServiceRules.huntInHage(player.level().dimension(), fighter.level().dimension())) {
         return false;
      } else {
         UUID owner = Combat.claimOf(fighter).owner();
         if (owner != null
            && FightGroups.canInteract(player, fighter)
            && player.isAlive()
            && !player.isSpectator()
            && !(player.distanceToSqr(fighter) > 2304.0)) {
            Encounters.HuntTarget target = Encounters.huntTarget(owner, quest, step, fighter);
            if (target == null) {
               return false;
            } else {
               QuestService.Live live = live(player);
               return live != null && live.state.started
                  ? run(
                     player,
                     QuestDialogueEndPayload.Reason.CLOSED,
                     ctx -> QuestServiceRules.encounterDefeat(
                        ctx,
                        live.state,
                        quest,
                        step,
                        target.enemy(),
                        target.place(),
                        target.slot(),
                        killer != null && FightGroups.roster(fighter).contains(killer)
                     )
                  )
                  : false;
            }
         } else {
            return false;
         }
      }
   }

   public static boolean hasFieldDeed(ServerPlayer player, String deed) {
      QuestState state = state(player);
      return state != null && state.flags.getOrDefault("hage.field." + deed, false);
   }

   public static boolean hasFieldLandmark(ServerPlayer player, String place, String anchor) {
      QuestState state = state(player);
      return state != null && state.flags.getOrDefault("hage.site." + place + "." + anchor, false);
   }

   @Nullable
   public static QuestData.Step fieldDeedStep(String place, String deed) {
      QuestData data = QuestLoader.data();
      QuestRules.FieldObjective objective = data == null ? null : QuestRules.fieldObjective(data, place, deed);
      return objective == null ? null : objective.step();
   }

   public static boolean canStartFieldDeed(ServerPlayer player, String place, String deed) {
      QuestState state = state(player);
      QuestData data = QuestLoader.data();
      if (state != null && data != null && player.isAlive() && !player.isSpectator() && player.level().dimension() == HageWorld.LEVEL) {
         QuestRules.FieldObjective objective = QuestRules.fieldObjective(data, place, deed);
         return objective != null && HageFieldRules.isEligible(data, state, objective.quest(), objective.step());
      } else {
         return false;
      }
   }

   public static boolean fieldWin(ServerPlayer player, String place, String deed) {
      return fieldWin(player, place, deed, false);
   }

   public static boolean fieldWin(ServerPlayer player, String place, String deed, boolean bonus) {
      QuestService.Live live = live(player);
      if (live != null && live.state.started && player.isAlive() && !player.isSpectator() && player.level().dimension() == HageWorld.LEVEL) {
         QuestLoader.Site site = QuestLoader.sites().get(place);
         return site == null
            ? false
            : run(
               player,
               QuestDialogueEndPayload.Reason.CLOSED,
               ctx -> {
                  QuestRules.FieldObjective objective = QuestRules.fieldObjective(ctx.data(), place, deed);
                  if (objective == null) {
                     return false;
                  } else {
                     QuestData.Step step = objective.step();
                     Vec3 centre = step.creditAnchor == null ? new Vec3(site.x(), site.y(), site.z()) : SiteGround.anchor(place, step.creditAnchor);
                     return !HageFieldRules.withinCreditRange(player.position(), centre, deed, step.creditRadius, site.radius())
                        ? false
                        : QuestRules.fieldWin(ctx, live.state, objective, bonus);
                  }
               }
            );
      } else {
         return false;
      }
   }

   public static boolean activateBankableStep(ServerPlayer player, String questId, String stepId) {
      QuestService.Live live = live(player);
      return live != null && live.state.started && player.isAlive() && !player.isSpectator() && player.level().dimension() == HageWorld.LEVEL
         ? run(player, QuestDialogueEndPayload.Reason.CLOSED, ctx -> QuestRules.activateBankableStep(ctx, live.state, questId, stepId))
         : false;
   }

   public static boolean targetedEvent(ServerPlayer player, String type, String id, String quest, String step, String place) {
      QuestService.Live live = live(player);
      return live != null && live.state.started && player.level().dimension() == HageWorld.LEVEL ? run(player, QuestDialogueEndPayload.Reason.CLOSED, ctx -> {
         QuestData.Step current = QuestRules.currentStep(ctx.data(), live.state, quest);
         if (current != null && place.equals(current.place) && step.equals(current.id) && type.equals(current.type)) {
            if ("recover".equals(type) && "hollo_pouch".equals(id)) {
               if (!HolloPouch.withinReach(player)) {
                  return false;
               }
            } else if ("recover".equals(type) && PreludePickups.handles(id)) {
               if (!PreludePickups.withinReach(player, id)) {
                  return false;
               }
            } else {
               QuestLoader.Site site = QuestLoader.sites().get(place);
               if (site == null) {
                  return false;
               }

               double radius = type.equals("drill") ? 48.0 : site.radius();
               double vertical = type.equals("drill") ? Math.max(12.0, site.radius()) : Math.max(4.0, site.radius());
               if (Math.hypot(player.getX() - site.x(), player.getZ() - site.z()) > radius || Math.abs(player.getY() - site.y()) > vertical) {
                  return false;
               }
            }

            String previous = live.state.place;
            live.state.place = place;

            boolean var18;
            try {
               var18 = QuestServiceRules.targetedEvent(ctx, live.state, type, id, quest, step);
            } finally {
               live.state.place = previous;
            }

            return var18;
         } else {
            return false;
         }
      }) : false;
   }

   public static boolean roadAction(ServerPlayer player, String quest, String step) {
      QuestService.Live live = live(player);
      return live != null && live.state.started && player.level().dimension() == HageWorld.LEVEL ? run(player, QuestDialogueEndPayload.Reason.CLOSED, ctx -> {
         QuestData.Quest q = ctx.data().quest(quest);
         QuestData.Step st = QuestRules.currentStep(ctx.data(), live.state, quest);
         if (q != null && q.roadFlag != null && st != null && st.id.equals(step) && !RoadDays.waiting(live.state, q, st)) {
            if (st.roadCargo && Integer.bitCount(live.state.quests.get(quest).roadBits) != st.roster.size()) {
               return false;
            } else {
               QuestRules.credit(ctx, live.state, q);
               QuestRules.refresh(ctx, live.state);
               return true;
            }
         } else {
            return false;
         }
      }) : false;
   }

   public static void saveRoadState(ServerPlayer player) {
      saveSiteState(player);
   }

   public static void saveSiteState(ServerPlayer player) {
      QuestService.Live live = live(player);
      QuestRules.Ctx ctx = ctx();
      if (live != null && ctx != null) {
         commit(player, live, ctx);
      }
   }

   public static void dynamicGuideChanged(ServerPlayer player) {
      QuestService.Live live = LIVE.get(player.getUUID());
      if (live != null && live.state != null) {
         live.sent = null;
         saveSiteState(player);
      }
   }

   public static boolean sparRetry(ServerPlayer player, String quest, String step) {
      QuestService.Live live = live(player);
      return live != null && run(player, QuestDialogueEndPayload.Reason.CLOSED, ctx -> QuestRules.sparRetry(ctx, live.state, quest, step));
   }

   public static void raceOff(ServerPlayer player, String drill) {
      QuestService.Live live = live(player);
      if (live != null) {
         run(player, QuestDialogueEndPayload.Reason.CLOSED, ctx -> QuestRules.raceOff(ctx, live.state, drill));
      }
   }

   public static boolean raceOver(ServerPlayer player, boolean won, String npc, String dish) {
      QuestService.Live live = live(player);
      return live != null && run(player, QuestDialogueEndPayload.Reason.CLOSED, ctx -> {
         live.state.flags.put("prelude.race.beat", won);
         if (won && live.state.flags.putIfAbsent("prelude.race.won", true) == null) {
            live.state.trust.merge(npc, 1, Integer::sum);
            QuestData.Dish what = ctx.data().dishes.stream().filter(d -> d.id.equals(dish)).findFirst().orElse(null);
            if (what != null) {
               live.state.notices.add(new QuestState.Notice("gift", what.name, null, null, null, dish, 0L, 0));
            }

            return true;
         } else {
            return false;
         }
      });
   }

   public static void cookedEarly(ServerPlayer player, String dish) {
      QuestService.Live live = live(player);
      if (live != null && live.state.started) {
         run(player, QuestDialogueEndPayload.Reason.CLOSED, ctx -> {
            CookedCredit.remember(live.state, dish);
            return true;
         });
      }
   }

   public static void markGoodsDirty(ServerPlayer player) {
      QuestService.Live live = LIVE.get(player.getUUID());
      if (live != null && live.state != null && live.state.started) {
         DIRTY_GOODS.add(player.getUUID());
      }
   }

   private static void flushDirtyGoods(MinecraftServer server) {
      if (!DIRTY_GOODS.isEmpty()) {
         List<UUID> pending = List.copyOf(DIRTY_GOODS);
         DIRTY_GOODS.clear();

         for (UUID id : pending) {
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player != null) {
               goodsChanged(player);
            }
         }
      }
   }

   public static void goodsChanged(ServerPlayer player) {
      QuestService.Live live = live(player);
      QuestData data = QuestLoader.data();
      if (live != null && live.state.started && data != null) {
         Map<String, Integer> held = Errands.held(player, data, live.state);
         live.goodsSynced = true;
         if (!live.state.basket.equals(held)) {
            run(player, QuestDialogueEndPayload.Reason.CLOSED, ctx -> {
               QuestRules.basket(ctx, live.state, held);
               return true;
            });
         }
      }
   }

   private static void refreshGoods(ServerPlayer player, QuestRules.Ctx ctx, QuestState state) {
      if (state.started) {
         Map<String, Integer> held = Errands.held(player, ctx.data(), state);
         if (!state.basket.equals(held)) {
            QuestRules.basket(ctx, state, held);
         }
      }
   }

   public static boolean grantDynamicCompletion(
      ServerPlayer player, String encounterId, boolean unique, double rewardEnemies, String noticeTitleKey, String completeKey
   ) {
      QuestService.Live live = live(player);
      if (live == null) {
         PacketDistributor.sendToPlayer(
            player,
            new QuestNoticesPayload(List.of(new QuestState.Notice("said", completeKey, null, null, null, noticeTitleKey, 0L, 0))),
            new CustomPacketPayload[0]
         );
         return false;
      } else {
         return run(player, QuestDialogueEndPayload.Reason.CLOSED, ctx -> {
            QuestState state = live.state;
            String flag = DynamicEncounterRules.doneFlag(encounterId);
            boolean alreadyDoneUnique = unique && state.flags.getOrDefault(flag, false);
            if (unique) {
               state.flags.put(flag, true);
            }

            if (!alreadyDoneUnique && rewardEnemies > 0.0) {
               long xp = QuestRules.enemyWorth(ctx, state, rewardEnemies);
               if (xp > 0L) {
                  QuestRules.gainXp(ctx, state, xp, "dynamic:" + encounterId);
               }
            }

            state.notices.add(new QuestState.Notice("said", completeKey, null, null, null, noticeTitleKey, 0L, 0));
            return true;
         });
      }
   }

   public static boolean begin(ServerPlayer player) {
      QuestService.Live live = live(player);
      return live != null && !live.state.started && run(player, QuestDialogueEndPayload.Reason.CLOSED, ctx -> {
         QuestServiceRules.begin(ctx, live.state);
         return true;
      });
   }

   public static boolean dialogueOpen(ServerPlayer player) {
      QuestService.Live live = LIVE.get(player.getUUID());
      return live != null && live.speaker != null || ResidentDialogue.open(player) || DynamicEncounterDialogue.open(player);
   }

   public static boolean openDialogue(ServerPlayer player, String npc, Entity speaker) {
      return openDialogue(player, npc, speaker, null);
   }

   public static boolean openDialogue(ServerPlayer player, String npc, Entity speaker, @Nullable String at) {
      QuestService.Live live = live(player);
      if (live != null
         && player.isAlive()
         && !player.isSpectator()
         && player.level().dimension() == HageWorld.LEVEL
         && !TradeService.isCommitting(player.getUUID())
         && speaker.level() == player.level()
         && !(speaker.distanceToSqr(player) > 64.0)) {
         endDialogue(player, QuestDialogueEndPayload.Reason.REPLACED);
         return run(player, QuestDialogueEndPayload.Reason.CLOSED, ctx -> {
            QuestState state = live.state;
            refreshGoods(player, ctx, state);
            StoryHooks.bookFlags(player, state);
            if (at == null || ctx.data().place(at) == null) {
               place(player, live, ctx);
            } else if (!state.started) {
               state.place = at;
            } else if (!at.equals(state.place)) {
               QuestRules.act(ctx, state, new QuestRules.Event("travel", at));
            }

            if (!state.started) {
               QuestData.Quest open = QuestServiceRules.opening(ctx.data(), state);
               if (open == null || !CloverStats.rollDone(player) || !npc.equals(open.giver) || !state.place.equals(open.steps.get(0).place)) {
                  return false;
               }

               QuestServiceRules.begin(ctx, state);
            }

            QuestRules.Box box = QuestRules.openDialogue(ctx, state, npc);
            if (box == null) {
               return false;
            } else {
               state.session.entity = speaker.getUUID();
               CloverLotusCombat.action(player);
               live.speaker = speaker;
               live.speakerNpc = npc;
               send(player, ctx, box, speaker);
               return true;
            }
         });
      } else {
         return false;
      }
   }

   private static void send(ServerPlayer player, QuestRules.Ctx ctx, QuestRules.Box box, Entity speaker) {
      QuestData.Npc who = ctx.data().npc(box.speaker());
      PacketDistributor.sendToPlayer(
         player,
         new QuestDialoguePayload(
            box.token(),
            box.npc(),
            speaker.getId(),
            box.speaker(),
            who == null ? "" : who.name,
            box.text(),
            box.replies().stream().map(r -> new QuestDialoguePayload.Reply(r.index(), r.text())).toList()
         ),
         new CustomPacketPayload[0]
      );
   }

   public static void endDialogue(ServerPlayer player, QuestDialogueEndPayload.Reason reason) {
      DynamicEncounterDialogue.close(player, reason);
      ResidentDialogue.close(player, reason);
      QuestService.Live live = LIVE.get(player.getUUID());
      if (live != null && live.state != null && !live.speakerNpc.isEmpty()) {
         live.state.session = null;
         dialogueOver(player, live, reason);
         live.dirty = true;
      }
   }

   private static void dialogueOver(ServerPlayer player, QuestService.Live live, QuestDialogueEndPayload.Reason reason) {
      String npc = live.speakerNpc;
      live.speaker = null;
      live.speakerNpc = "";
      if (reason != QuestDialogueEndPayload.Reason.LOGOUT) {
         PacketDistributor.sendToPlayer(player, new QuestDialogueEndPayload(reason), new CustomPacketPayload[0]);
      }

      QuestEvents.dialogueEnded(player, npc, reason);
   }

   private static boolean tooSoon(ServerPlayer player, QuestService.Live live, int key) {
      long now = player.level().getGameTime();
      Long last = live.lastRequest.get(key);
      if (last != null && now >= last && now - last < 4L) {
         return true;
      } else {
         live.lastRequest.put(key, now);
         return false;
      }
   }

   static void onReply(ServerPlayer player, QuestReplyPayload request) {
      if (!TradeService.isCommitting(player.getUUID())) {
         if (!DynamicEncounterDialogue.onReply(player, request)) {
            if (!ResidentDialogue.onReply(player, request)) {
               QuestService.Live live = live(player);
               if (live != null && player.isAlive() && live.speaker != null) {
                  Entity speaker = live.speaker;
                  live.resend = tooSoon(player, live, -1) || !run(player, QuestDialogueEndPayload.Reason.DONE, ctx -> {
                     QuestState state = live.state;
                     refreshGoods(player, ctx, state);
                     if (!QuestRules.reply(ctx, state, request.token(), request.index())) {
                        return false;
                     } else {
                        if (state.session != null) {
                           state.session.token = ++state.tokenSeq;
                           send(player, ctx, QuestRules.dialogueBox(ctx, state), speaker);
                        }

                        return true;
                     }
                  });
               }
            }
         }
      }
   }

   static void onAction(ServerPlayer player, QuestActionPayload request) {
      QuestService.Live live = live(player);
      if (live != null && request.action() >= 0 && request.action() < 6 && !tooSoon(player, live, request.action())) {
         QuestState state = live.state;
         switch (request.action()) {
            case 0:
               endDialogue(player, QuestDialogueEndPayload.Reason.CLOSED);
               break;
            case 1:
               track(player, request.quest().trim());
               break;
            case 2:
               run(player, QuestDialogueEndPayload.Reason.CLOSED, ctx -> {
                  QuestRules.untrack(state);
                  return true;
               });
               break;
            case 3:
               event(player, "open_journal", null);
               break;
            case 4:
               run(player, QuestDialogueEndPayload.Reason.CLOSED, ctx -> {
                  if (state.started && state.montage != null) {
                     QuestRules.dismissMontage(state);
                     QuestRules.refresh(ctx, state);
                  }

                  return true;
               });
               break;
            case 5:
               run(player, QuestDialogueEndPayload.Reason.CLOSED, ctx -> QuestRules.abandon(ctx, state, request.quest().trim()));
         }
      }
   }

   private static void track(ServerPlayer player, String quest) {
      QuestState state = state(player);
      run(player, QuestDialogueEndPayload.Reason.CLOSED, ctx -> {
         if (!state.started) {
            QuestData.Quest open = QuestServiceRules.opening(ctx.data(), state);
            if (open != null && open.id.equals(quest) && player.isAlive() && CloverStats.rollDone(player)) {
               QuestServiceRules.begin(ctx, state);
            }
         } else {
            QuestRules.track(ctx, state, quest);
         }

         return true;
      });
   }

   static void load(ServerPlayer player, @Nullable QuestSave save) {
      endDialogue(player, QuestDialogueEndPayload.Reason.CLOSED);
      LIVE.remove(player.getUUID());
      if (save != null) {
         player.setData(CloverQuests.QUEST_SAVE, save);
         player.removeData(CloverQuests.STORY_CLOCK);
      }

      rejoin(player);
   }

   static boolean reset(ServerPlayer player) {
      if (((QuestSave)player.getData(CloverQuests.QUEST_SAVE)).newer()) {
         return false;
      } else {
         endDialogue(player, QuestDialogueEndPayload.Reason.CLOSED);
         LIVE.remove(player.getUUID());
         player.removeData(CloverQuests.QUEST_SAVE);
         player.removeData(CloverQuests.STORY_CLOCK);
         rejoin(player);
         return true;
      }
   }

   private record Inputs(QuestData data, boolean hage, @Nullable String place, long day, int hour, boolean talking, PlayerStats stats) {
   }

   private static final class Live {
      @Nullable
      QuestState state;
      @Nullable
      JsonObject saved;
      @Nullable
      QuestView sent;
      @Nullable
      QuestWaypointPayload waypoint;
      @Nullable
      Entity speaker;
      String speakerNpc = "";
      String releaseNotice = "";
      final Map<Integer, Long> lastRequest = new HashMap<>();
      boolean resend;
      boolean dirty = true;
      long lastRoadFlush = -1L;
      int roadWait = -1;
      @Nullable
      QuestService.Inputs polled;
      boolean goodsSynced;
   }
}
