package com.blockclover.quest;

import com.blockclover.quest.people.StoryHooks;
import com.blockclover.quest.site.Errands;
import com.blockclover.worldgen.HageWorld;
import com.google.gson.JsonParser;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class QuestQa {
   public static Map<String, String> upgradeBackups(ServerPlayer player) {
      return Map.copyOf((Map<? extends String, ? extends String>)player.getData(CloverQuests.QUEST_BACKUPS));
   }

   private QuestQa() {
   }

   public static void returningRoadTraveler(ServerPlayer player, boolean atGate, int ticksBeforeOpening) {
      QuestData data = QuestLoader.data();
      QuestState state = QuestServiceRules.fresh(data, player.getUUID());
      state.started = true;
      state.chapterDone = true;
      state.month = data.month("september");
      state.day = 24;
      state.hour = 23;

      for (QuestData.Quest q : data.quests) {
         if (q.id.equals("journey/west_portal") && !atGate) {
            break;
         }

         if ("main".equals(q.kind)) {
            QuestServiceRules.fillDone(data, state, q.id);
         }
      }

      if (!atGate) {
         QuestRules.startQuest(state, data.quest("journey/west_portal"), "quest_started");
         state.tracked = "journey/west_portal";
      }

      state.roadClockStart = 12000L;
      state.roadClock = (atGate ? 72000 : 18000) - ticksBeforeOpening;
      state.roadDayTwoStart = atGate ? 18000L : -1L;
      state.roadArrival = atGate ? 56000L : -1L;
      player.setData(CloverQuests.QUEST_SAVE, QuestSave.EMPTY.with(state));
      setStoryTime(player, state.day, 17800);
      QuestService.load(player, null);
   }

   public static void setStoryTime(ServerPlayer player, int day, int solarTicks) {
      StoryClock.setFixture(player, day, solarTicks);
   }

   public static boolean start(ServerPlayer player, String quest) {
      return QuestService.run(player, QuestDialogueEndPayload.Reason.CLOSED, ctx -> {
         QuestState state = QuestService.state(player);
         QuestData.Quest q = ctx.data().quest(quest);
         QuestServiceRules.begin(ctx, state);
         if (q != null) {
            QuestRules.startQuest(state, q, "quest_started");
            QuestRules.refresh(ctx, state);
         }

         return q != null;
      });
   }

   public static boolean complete(ServerPlayer player, String quest) {
      return QuestService.run(player, QuestDialogueEndPayload.Reason.CLOSED, ctx -> {
         QuestState state = QuestService.state(player);
         QuestData.Quest q = ctx.data().quest(quest);
         if (q == null) {
            return false;
         } else {
            QuestServiceRules.begin(ctx, state);
            QuestState.Progress qs = state.quests.computeIfAbsent(quest, k -> new QuestState.Progress());
            qs.step = q.steps.size();
            qs.count = 0;
            QuestRules.complete(ctx, state, q);
            QuestRules.refresh(ctx, state);
            return true;
         }
      });
   }

   public static boolean step(ServerPlayer player, String quest) {
      return QuestService.run(player, QuestDialogueEndPayload.Reason.CLOSED, ctx -> {
         QuestState state = QuestService.state(player);
         QuestData.Quest q = ctx.data().quest(quest);
         if (QuestRules.currentStep(ctx.data(), state, quest) == null) {
            return false;
         } else {
            int step = state.quests.get(quest).step;

            while (QuestRules.isActive(state, quest) && state.quests.get(quest).step == step) {
               QuestRules.credit(ctx, state, q);
            }

            QuestRules.refresh(ctx, state);
            return true;
         }
      });
   }

   @Nullable
   public static QuestQa.Skipped skip(ServerPlayer player) {
      QuestState state = QuestService.state(player);
      QuestData data = QuestLoader.data();
      if (state != null && data != null && state.started) {
         QuestData.Quest q = QuestSkipRules.target(state.tracked, QuestRules.activeQuests(data, state));
         QuestData.Step st = q == null ? null : QuestRules.currentStep(data, state, q.id);
         if (st == null) {
            return null;
         } else if (st.type.equals("ceremony_received") && !StoryHooks.hasGrimoire(player)) {
            return new QuestQa.Skipped(q.title, st.text, null, true);
         } else {
            int index = state.quests.get(q.id).step;
            QuestService.endDialogue(player, QuestDialogueEndPayload.Reason.CLOSED);
            provide(player, data, state, st);
            String[] text = new String[2];
            QuestService.run(player, QuestDialogueEndPayload.Reason.CLOSED, ctx -> {
               text[0] = QuestRules.textOf(ctx, state, st.alt, st.text);
               QuestRules.basket(ctx, state, Errands.held(player, data, state));

               for (int guard = st.of() + 1; guard > 0 && QuestRules.isActive(state, q.id) && state.quests.get(q.id).step == index; guard--) {
                  QuestRules.credit(ctx, state, q);
               }

               QuestRules.refresh(ctx, state);
               QuestData.Step next = QuestRules.currentStep(data, state, q.id);
               text[1] = next == null ? null : QuestRules.textOf(ctx, state, next.alt, next.text);
               return true;
            });
            return text[0] == null ? null : new QuestQa.Skipped(q.title, text[0], text[1], false);
         }
      } else {
         return null;
      }
   }

   private static void provide(ServerPlayer player, QuestData data, QuestState state, QuestData.Step st) {
      String id;
      int want;
      if (st.type.equals("gather")) {
         id = st.crop;
         want = st.count;
      } else if (st.type.equals("cook")) {
         id = st.dish;
         want = 1;
      } else {
         if (!st.type.equals("kill") || st.item == null || Errands.item(st.item) == null) {
            return;
         }

         id = st.item;
         want = st.of();
      }

      int lack = want - Errands.held(player, data, state).getOrDefault(id, 0);

      for (int i = 0; i < lack; i++) {
         if (Errands.item(id) != null) {
            player.getInventory().placeItemBackInInventory(new ItemStack(Errands.item(id)));
         } else {
            Errands.give(player, id);
         }
      }
   }

   public static void load(ServerPlayer player, @Nullable String json) {
      QuestService.load(player, json == null ? null : new QuestSave(JsonParser.parseString(json).getAsJsonObject()));
   }

   public static boolean reset(ServerPlayer player) {
      return QuestService.reset(player);
   }

   public static boolean goTo(ServerPlayer player, String place) {
      QuestData data = QuestLoader.data();
      ServerLevel hage = player.level().getServer().getLevel(HageWorld.LEVEL);
      if (data != null && hage != null && data.place(place) != null) {
         QuestData.Place p = data.place(place);
         hage.getChunk(SectionPos.blockToSectionCoord(Mth.floor(p.x)), SectionPos.blockToSectionCoord(Mth.floor(p.z)));
         Vec3 at = QuestWaypoints.position(hage, p);
         return player.teleportTo(hage, at.x, at.y, at.z, Set.of(), player.getYRot(), player.getXRot(), true);
      } else {
         return false;
      }
   }

   public static boolean month(ServerPlayer player, String month) {
      return QuestService.run(player, QuestDialogueEndPayload.Reason.CLOSED, ctx -> {
         QuestState state = QuestService.state(player);
         int to = ctx.data().month(month);
         if (to < 0) {
            return false;
         } else {
            QuestServiceRules.begin(ctx, state);

            for (QuestData.Quest q : ctx.data().quests) {
               if (q.kind.equals("main") && ctx.data().month(q.month) < to) {
                  QuestServiceRules.fillDone(ctx.data(), state, q.id);
               }
            }

            state.month = to;
            state.monthStartDay = state.day;
            state.monthStart = new QuestState.Snapshot(state.xpEarned, state.level, state.day, state.minutes);
            state.montage = null;
            state.chapterDone = false;
            QuestRules.refresh(ctx, state);
            return true;
         }
      });
   }

   public static boolean day(ServerPlayer player, int days) {
      return QuestService.run(player, QuestDialogueEndPayload.Reason.CLOSED, ctx -> {
         QuestState state = QuestService.state(player);
         if (state.started && days >= 1 && days <= 400) {
            StoryClock clock = StoryClock.of(player);
            clock.advance(days * 24000L);
            QuestServiceRules.syncCalendar(ctx, state, clock);
            return true;
         } else {
            return false;
         }
      });
   }

   public static String show(ServerPlayer player) {
      QuestState state = QuestService.state(player);
      QuestData data = QuestLoader.data();
      if (state != null && data != null) {
         String var10008 = state.untracked ? " (untracked)" : "";
         StringBuilder out = new StringBuilder(
            "started "
               + state.started
               + ", month "
               + data.months.get(state.month).id
               + ", day "
               + state.day
               + ", hour "
               + state.hour
               + ", place '"
               + state.place
               + "', tracked "
               + state.tracked
               + var10008
               + ", chapter done "
               + state.chapterDone
         );
         state.quests
            .forEach((id, qs) -> out.append("\n").append(id).append(": ").append(qs.status).append(" step ").append(qs.step).append(" count ").append(qs.count));
         QuestLoader.errors().forEach(e -> out.append("\nrefused: ").append(e));
         return out.toString();
      } else {
         return "story off " + QuestLoader.errors();
      }
   }

   public record Skipped(String questTitle, String step, @Nullable String next, boolean held) {
   }
}
