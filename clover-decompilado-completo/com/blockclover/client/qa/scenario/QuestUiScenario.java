package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestJournalScreen;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.quest.QuestUiQa;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.QuestDialoguePayload;
import com.blockclover.quest.QuestState;
import com.blockclover.quest.QuestView;
import com.blockclover.quest.QuestWaypointPayload;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

public final class QuestUiScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final String Q = "blockclover.prelude.";
   private int savedWidth;
   private int savedHeight;
   private int savedGuiScale;
   private int token = 100;
   private int taps;
   private int tapsAtSkip;
   private final Consumer<PlaySoundEvent> onSound = e -> {
      if (e.getName().equals("dialogue_type") && Minecraft.getInstance().getSoundManager().getSoundEvent(e.getOriginalSound().getIdentifier()) != null) {
         this.taps++;
      }
   };

   @Override
   public String description() {
      return "Quest UI: tracker, toasts, marks, guide, dialogue, journal and month card at three window sizes";
   }

   @Override
   public long timeoutSeconds() {
      return 420L;
   }

   @Override
   public void build(ClientAudit.Script script) {
      script.command("peaceful", GAME, 0.5F, "difficulty peaceful");
      script.command("clear_mobs", GAME, 0.5F, "kill @e[type=!minecraft:player]");
      script.command("stage", GAME, 0.6F, "execute in minecraft:overworld run tp @a 16.5 -60 16.5 0 0");
      script.command("noon", GAME, 0.6F, "time set noon");
      script.command("survival", GAME, 0.7F, "gamemode survival @a");
      script.command("lily", GAME, 1.2F, "execute as @p at @s positioned ~ ~ ~3 rotated 180 0 run clover npc spawn lily");
      script.waitFor("lily_here", GAME, 1.4F, 15.0F, mc -> lily(mc) != null);
      script.action("remember_window", GAME, 0.2F, (mc, s) -> {
         this.savedWidth = mc.getWindow().getScreenWidth();
         this.savedHeight = mc.getWindow().getScreenHeight();
         this.savedGuiScale = (Integer)mc.options.guiScale().get();
         QuestUiQa.hold(true);
         NeoForge.EVENT_BUS.addListener(PlaySoundEvent.class, this.onSound);
      });
      this.pass(script, "480p", 854, 480, 0, true);
      this.pass(script, "1080p", 1920, 1080, 2, true);
      this.pass(script, "1080p_gs3", 1920, 1080, 3, false);
      this.pass(script, "1440p", 2560, 1440, 3, true);
      script.action("restore", GAME, 0.4F, (mc, s) -> {
         QuestUiQa.view(QuestView.EMPTY);
         QuestUiQa.waypoint(QuestWaypointPayload.NONE);
         QuestUiQa.hold(false);
         NeoForge.EVENT_BUS.unregister(this.onSound);
         mc.options.guiScale().set(this.savedGuiScale);
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), this.savedWidth, this.savedHeight);
      });
      script.command("creative", GAME, 0.8F, "gamemode creative @a");
      script.command("remove_lily", GAME, 0.8F, "kill @e[type=!minecraft:player]");
      script.command("normal", GAME, 0.8F, "difficulty normal");
      script.done(GAME, 1.4F);
   }

   private void pass(ClientAudit.Script script, String tag, int width, int height, int guiScale, boolean full) {
      script.action(
         "size_" + tag,
         GAME,
         0.5F,
         (mc, s) -> {
            mc.options.guiScale().set(guiScale);
            GLFW.glfwSetWindowSize(mc.getWindow().handle(), width, height);
            QuestUiQa.view(view(null));
            QuestUiQa.waypoint(
               new QuestWaypointPayload(
                  true, false, mc.level.dimension().identifier().toString(), "blockclover.prelude.place.stove", "lily", 14.5, -60.0, 58.5, 2.0F
               )
            );
            QuestUiQa.notices(
               List.of(
                  notice("quest_started", "blockclover.prelude.q.m3.title", 0L, 0),
                  notice("xp", null, 35L, 0),
                  notice("xp", null, 20L, 0),
                  notice("drill_progress", "blockclover.prelude.drill.dummies", 3L, 12)
               )
            );
         }
      );
      script.waitFor("hud_up_" + tag, GAME, 0.6F, 10.0F, mc -> mc.getWindow().getWidth() == width && QuestUiQa.trackerShown() && QuestUiQa.toastsShown() >= 3);
      script.capture("quest_hud_" + tag, GAME, 0.9F);
      script.action(
         "arrow_" + tag,
         GAME,
         1.1F,
         (mc, s) -> {
            QuestUiQa.waypoint(
               new QuestWaypointPayload(
                  true, false, mc.level.dimension().identifier().toString(), "blockclover.prelude.place.stove", "lily", -80.5, -60.0, -40.5, 2.0F
               )
            );
            QuestUiQa.notices(
               List.of(
                  notice("level_up", "blockclover.prelude.ui.level_up", 0L, 4),
                  notice("gate_held", "blockclover.prelude.ui.gate_held", 0L, 10),
                  notice("blocked", "blockclover.prelude.ui.sleep_when", 0L, 0),
                  notice("drill_progress", "blockclover.prelude.drill.dummies", 4L, 12)
               )
            );
         }
      );
      script.capture("quest_arrow_" + tag, GAME, 2.4F);
      script.action("taps_" + tag, GAME, 2.6F, (mc, s) -> this.taps = 0);
      script.action(
         "talk_" + tag,
         GAME,
         2.6F,
         (mc, s) -> QuestUiQa.dialogue(
            new QuestDialoguePayload(
               this.token++,
               "lily",
               lily(mc).getId(),
               "lily",
               "blockclover.prelude.npc.lily",
               "blockclover.prelude.dlg.m1_lily.n1",
               List.of(
                  new QuestDialoguePayload.Reply(0, "blockclover.prelude.dlg.m1_orsi.r1"),
                  new QuestDialoguePayload.Reply(1, "blockclover.prelude.ui.continue"),
                  new QuestDialoguePayload.Reply(2, "blockclover.prelude.q.m3.title"),
                  new QuestDialoguePayload.Reply(3, "blockclover.prelude.ui.farewell")
               )
            )
         )
      );
      script.check("talking_" + tag, GAME, 2.8F, mc -> QuestUiQa.talking() && QuestUiQa.portraitShown());
      script.capture("quest_dialogue_reveal_" + tag, GAME, 3.2F);
      script.action("pick_" + tag, GAME, 3.4F, (mc, s) -> {
         QuestUiQa.skipReveal();
         this.tapsAtSkip = this.taps;
         s.log("typing taps before the skip: " + this.taps);
         ClientAudit.Script.tapKey(mc, 264);
      });
      script.check("typing_taps_" + tag, GAME, 3.75F, mc -> this.tapsAtSkip >= 3 && this.tapsAtSkip <= 20 && this.taps == this.tapsAtSkip);
      script.capture("quest_dialogue_" + tag, GAME, 3.8F);
      script.waitFor("cursor_free_" + tag, GAME, 3.9F, 3.0F, mc -> QuestUiQa.cursorFree());
      script.action("hover_" + tag, GAME, 0.1F, (mc, s) -> mouse(mc, QuestUiQa.replyPoint(3), 0.0, false));
      script.waitFor("hovered_" + tag, GAME, 0.2F, 3.0F, mc -> QuestUiQa.selected() == 3);
      script.capture("quest_dialogue_hover_" + tag, GAME, 0.3F);
      script.action("click_beside_" + tag, GAME, 0.5F, (mc, s) -> mouse(mc, QuestUiQa.replyPoint(0), -30.0, true));
      script.check("nothing_picked_" + tag, GAME, 0.8F, mc -> QuestUiQa.talking() && !QuestUiQa.answered() && QuestUiQa.selected() == 3);
      script.action("click_reply_" + tag, GAME, 1.0F, (mc, s) -> mouse(mc, QuestUiQa.replyPoint(1), 0.0, true));
      script.waitFor("reply_sent_" + tag, GAME, 1.1F, 3.0F, mc -> QuestUiQa.answered() && QuestUiQa.selected() == 1);
      script.action(
         "next_" + tag,
         GAME,
         0.2F,
         (mc, s) -> {
            QuestUiQa.dialogue(
               new QuestDialoguePayload(
                  this.token++,
                  "lily",
                  lily(mc).getId(),
                  "orsi",
                  "blockclover.prelude.npc.orsi",
                  "blockclover.prelude.dlg.m1_orsi.n3",
                  List.of(new QuestDialoguePayload.Reply(0, "blockclover.prelude.ui.continue"))
               )
            );
            QuestUiQa.skipReveal();
         }
      );
      script.check("cursor_back_" + tag, GAME, 0.5F, mc -> QuestUiQa.talking() && !QuestUiQa.cursorFree());
      script.capture("quest_dialogue_next_" + tag, GAME, 0.6F);
      if (!full) {
         script.action("end_talk_" + tag, GAME, 0.8F, (mc, s) -> QuestUiQa.endDialogue());
         script.waitFor("talk_over_" + tag, GAME, 0.9F, 5.0F, mc -> !QuestUiQa.talking());
      } else {
         script.action("journal_" + tag, GAME, 0.8F, (mc, s) -> {
            QuestUiQa.endDialogue();
            ClientAudit.Script.tapKey(mc, 74);
         });
         Class<?> journal = QuestJournalScreen.class;
         script.check("journal_open_" + tag, journal, 0.3F, mc -> mc.gui.screen() instanceof QuestJournalScreen j && j.tab().equals("main"));
         script.capture("quest_journal_" + tag, journal, 0.7F);
         script.key("journal_down_" + tag, journal, 0.9F, 264);
         script.capture("quest_journal_done_" + tag, journal, 1.3F);
         script.key("journal_side_" + tag, journal, 1.5F, 50);
         script.capture("quest_journal_side_" + tag, journal, 1.9F);
         script.key("journal_hidden_" + tag, journal, 2.1F, 51);
         script.capture("quest_journal_hidden_" + tag, journal, 2.5F);
         script.key("journal_close_" + tag, journal, 2.7F, 74);
         script.action(
            "montage_" + tag,
            GAME,
            0.3F,
            (mc, s) -> QuestUiQa.view(
               view(
                  new QuestView.MontageView(
                     "blockclover.prelude.month.july", "blockclover.prelude.montage.july", 1840L, 2, 8, 9, 46, List.of("yuno_wind_blades_shower"), false
                  )
               )
            )
         );
         Class<?> month = QuestMonthScreen.class;
         script.capture("quest_month_" + tag, month, 1.8F);
         script.key("month_close_" + tag, month, 2.0F, 257);
         script.check("month_closed_" + tag, GAME, 0.3F, mc -> mc.gui.screen() == null);
      }
   }

   static void mouse(Minecraft mc, double[] at, double dy, boolean click) throws ReflectiveOperationException {
      long window = mc.getWindow().handle();
      Method move = MouseHandler.class.getDeclaredMethod("onMove", long.class, double.class, double.class);
      move.setAccessible(true);
      move.invoke(mc.mouseHandler, window, at[0], at[1] + dy);
      move.invoke(mc.mouseHandler, window, at[0], at[1] + dy);
      if (click) {
         Method button = MouseHandler.class.getDeclaredMethod("onButton", long.class, MouseButtonInfo.class, int.class);
         button.setAccessible(true);
         button.invoke(mc.mouseHandler, window, new MouseButtonInfo(0, 0), 1);
         button.invoke(mc.mouseHandler, window, new MouseButtonInfo(0, 0), 0);
      }
   }

   @Nullable
   private static Entity lily(Minecraft mc) {
      for (Entity e : mc.level.entitiesForRendering()) {
         if (e instanceof CloverPerson p && p.npcId().equals("lily")) {
            return e;
         }
      }

      return null;
   }

   private static QuestState.Notice notice(String kind, @Nullable String key, long amount, int level) {
      return new QuestState.Notice(kind, key, null, null, null, null, amount, level);
   }

   private static QuestView.Entry entry(String id, String kind, String status, int level, QuestView.StepView... steps) {
      return new QuestView.Entry(
         "prelude/" + id,
         kind,
         "blockclover.prelude.q." + id + ".title",
         "blockclover.prelude.q." + id + ".summary",
         "blockclover.prelude.q.m3.hint",
         "blockclover.prelude.npc.lily",
         "blockclover.prelude.month.march",
         status,
         level,
         List.of(steps),
         new QuestView.Rewards(
            status.equals("active") ? 120L : 0L, List.of("blockclover.prelude.item.lily_charm"), Map.of("blockclover.prelude.npc.lily", 1), List.of(), "", ""
         )
      );
   }

   private static QuestView.StepView step(String key, int count, int of, boolean done) {
      return new QuestView.StepView("blockclover.prelude.q." + key, count, of, done, null);
   }

   static QuestView view(@Nullable QuestView.MontageView montage) {
      QuestView.TrackerView tracker = new QuestView.TrackerView(
         "prelude/m3",
         "blockclover.prelude.q.m3.title",
         "main",
         "s2",
         "blockclover.prelude.q.m3.s2",
         2,
         3,
         "blockclover.prelude.place.stove",
         "blockclover.prelude.q.m3.s1.hint",
         0,
         "blockclover.prelude.npc.orsi",
         false,
         3,
         false,
         null,
         null,
         null
      );
      List<QuestView.Entry> journal = List.of(
         entry("m3", "main", "active", 3, step("m3.s1", 1, 1, true), step("m3.s2", 2, 3, false)),
         entry("jul_wolves", "main", "active", 7, step("jul_wolves.s1", 1, 1, true), step("jul_wolves.s2", 1, 1, true), step("jul_wolves.s3", 3, 6, false)),
         entry("apr_water", "side", "active", 0, step("apr_water.s1", 0, 1, false)),
         entry("ev_merchant", "event", "active", 0, step("ev_merchant.s1", 0, 1, false)),
         entry("m2", "main", "done", 0, step("m2.s1", 1, 1, true), step("m2.s2", 1, 1, true)),
         entry("m1", "main", "done", 0, step("m1.s1", 1, 1, true), step("m1.s2", 1, 1, true), step("m1.s3", 1, 1, true), step("m1.s4", 1, 1, true))
      );
      return new QuestView(
         true,
         null,
         null,
         false,
         tracker,
         journal,
         "blockclover.prelude.month.march",
         1,
         12,
         "morning",
         "blockclover.prelude.period.morning",
         montage,
         List.of(new QuestView.MarkView("lily", "blockclover.prelude.npc.lily", "prelude/m3", true, false)),
         false,
         List.of()
      );
   }
}
