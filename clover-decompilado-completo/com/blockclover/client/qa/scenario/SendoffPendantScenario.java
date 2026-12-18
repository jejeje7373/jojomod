package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.client.quest.QuestUiQa;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestDialoguePayload;
import com.blockclover.quest.QuestLoader;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestRules;
import com.blockclover.quest.QuestSave;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.stats.CloverStats;
import java.util.List;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import org.jspecify.annotations.Nullable;

public final class SendoffPendantScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final String SENDOFF = "prelude/sep_sendoff";
   private static final String CHARM = "lily_charm";
   private final int[] aim = new int[]{0};
   private int beforeTalk;
   private int afterTalk;
   private boolean patched;

   @Override
   public String description() {
      return "Sister Lily's send-off charm arrives at her dialogue line, once";
   }

   @Override
   public long timeoutSeconds() {
      return 240L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("living_integrated_player", ANY, 0.0F, 80.0F, mc -> {
         if (mc.player != null && mc.player.isDeadOrDying()) {
            mc.player.respawn();
            return false;
         } else {
            RoadQuestScenario.closeChapterCards(mc);
            return mc.player != null && mc.getSingleplayerServer() != null && mc.gui.screen() == null;
         }
      });
      s.action("stage_sendoff_at_lilys_goodbye", ANY, 0.0F, (mc, log) -> server(mc, p -> {
         this.stage(p);
         return null;
      }));
      s.waitFor(
         "lily_is_the_guide",
         ANY,
         0.2F,
         30.0F,
         mc -> "lily".equals(QuestClientModel.waypoint().npc()) && server(mc, p -> "lily".equals(npcOf(QuestService.currentStep(p, "prelude/sep_sendoff"))))
      );
      s.action("count_keepsakes_before_talk", ANY, 0.0F, (mc, log) -> {
         this.beforeTalk = QuestUiQa.keepsakesReceived().size();
         log.log("KEEPSAKES before talk " + QuestUiQa.keepsakesReceived() + (this.patched ? " (runtime stand-in for the data)" : ""));
      });
      s.waitFor("talk_to_lily_through_her_dialogue", ANY, 0.1F, 90.0F, mc -> {
         if (!server(mc, p -> "lily".equals(npcOf(QuestService.currentStep(p, "prelude/sep_sendoff"))))) {
            return true;
         } else {
            QuestDialoguePayload box = QuestClientModel.dialogue();
            if (box == null || box.replies().isEmpty()) {
               JuneEncountersScenario.talkAtGuide(mc, "lily", this.aim);
            } else if (mc.player.tickCount % 8 == 0) {
               QuestClientModel.reply(box.replies().getFirst().index());
            }

            return false;
         }
      });
      s.capture("keepsake_toast_at_lilys_line", GAME, 0.4F);
      s.action("charm_arrived_at_her_line", ANY, 0.0F, (mc, log) -> {
         List<String> got = QuestUiQa.keepsakesReceived().subList(this.beforeTalk, QuestUiQa.keepsakesReceived().size());
         this.afterTalk = QuestUiQa.keepsakesReceived().size();
         boolean held = server(mc, p -> QuestService.state(p).items.contains("lily_charm") && !QuestRules.isDone(QuestService.state(p), "prelude/sep_sendoff"));
         HageQa.result(s, "charm_toast_at_lilys_line", got.equals(List.of(charmName())) && held, "toasts at the talk " + got + ", held " + held);
      });
      s.waitFor("walk_on_to_the_eastern_road", ANY, 0.2F, 90.0F, mc -> {
         RoadQuestScenario.closeChapterCards(mc);
         return server(mc, p -> {
            QuestState state = QuestService.state(p);
            if (QuestRules.isDone(state, "prelude/sep_sendoff")) {
               return true;
            } else {
               QuestData.Step step = QuestService.currentStep(p, "prelude/sep_sendoff");
               if (step != null && "east_gate".equals(step.place) && p.tickCount % 40 == 0) {
                  QuestQa.goTo(p, "east_gate");
               } else if (p.tickCount % 60 == 0) {
                  QuestQa.step(p, "prelude/sep_sendoff");
               }

               return false;
            }
         });
      });
      s.waitFor("toasts_arrive", ANY, 1.5F, 5.0F, mc -> true);
      s.action(
         "no_second_charm_on_the_road",
         ANY,
         0.0F,
         (mc, log) -> {
            List<String> got = QuestUiQa.keepsakesReceived().subList(this.afterTalk, QuestUiQa.keepsakesReceived().size());
            long owned = server(mc, p -> QuestService.state(p).items.stream().filter("lily_charm"::equals).count());
            HageQa.result(
               s,
               "road_completion_gives_no_second_charm",
               !got.contains(charmName()) && owned == 1L && !got.isEmpty(),
               "toasts at the road " + got + ", charms owned " + owned
            );
         }
      );
      s.done(ANY, 0.2F);
   }

   private void stage(ServerPlayer p) {
      p.setData(CloverQuests.QUEST_SAVE, QuestSave.EMPTY);
      QuestQa.load(p, null);
      HageQa.pastTower(p);
      p.setGameMode(GameType.SURVIVAL);
      MinecraftServer srv = p.level().getServer();
      srv.getCommands().performPrefixedCommand(srv.createCommandSourceStack().withSuppressedOutput(), "execute in blockclover:hage run time set 1000");
      CloverStats.setRace(p, "human", "commoner");
      CloverStats.setLevel(p, 9);
      if (!QuestQa.month(p, "september")) {
         throw new IllegalStateException("Missing september");
      } else {
         for (String q : List.of("prelude/sep_inspect", "prelude/sep_final_trial")) {
            if (!QuestQa.complete(p, q)) {
               throw new IllegalStateException("Missing " + q);
            }
         }

         if (!QuestQa.start(p, "prelude/sep_sendoff")) {
            throw new IllegalStateException("Missing prelude/sep_sendoff");
         } else {
            QuestData.Quest sendoff = QuestLoader.data().quest("prelude/sep_sendoff");
            QuestData.Step lily = sendoff.steps.stream().filter(st -> "lily".equals(st.npc)).findFirst().orElseThrow();
            if (lily.keepsakes.isEmpty()) {
               lily.keepsakes = List.of("lily_charm");
               this.patched = true;
            }

            while (!"lily".equals(npcOf(QuestService.currentStep(p, "prelude/sep_sendoff")))) {
               if (!QuestQa.step(p, "prelude/sep_sendoff")) {
                  throw new IllegalStateException("Could not reach Lily's step");
               }
            }

            QuestQa.goTo(p, "orphanage");
         }
      }
   }

   private static String charmName() {
      return I18n.get(QuestLoader.data().item("lily_charm").name, new Object[0]);
   }

   private static String npcOf(@Nullable QuestData.Step step) {
      return step == null ? "" : (step.npc == null ? "" : step.npc);
   }

   private static <T> T server(Minecraft mc, Function<ServerPlayer, T> work) {
      try {
         return HageQa.onServer(mc, work);
      } catch (Exception var3) {
         throw new IllegalStateException(var3);
      }
   }
}
