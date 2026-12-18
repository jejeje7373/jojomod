package com.blockclover.client.qa.scenario;

import com.blockclover.client.magic.unlock.UnlockMoment;
import com.blockclover.client.magic.unlock.UnlockMomentQueue;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.ProgressCues;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.quest.RoadTrinketScreen;
import com.blockclover.loot.RoadTrinkets;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestDialogueEndPayload;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestRules;
import com.blockclover.quest.QuestSave;
import com.blockclover.quest.QuestService;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.LevelHolds;
import com.blockclover.stats.LevelRules;
import com.blockclover.stats.PlayerStats;
import com.blockclover.stats.StatsTable;
import com.google.gson.GsonBuilder;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;
import net.neoforged.neoforge.common.NeoForge;

public final class ProgressSfxScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final List<String> CUES = List.of("level_up", "quest_done", "task_done", "receipt", "quest_new", "event_start", "month", "gate");
   private static final String BELL = "prelude/apr_bell_key";
   private final List<ProgressSfxScenario.Heard> heard = new ArrayList<>();
   private final Consumer<PlaySoundEvent> onSound = e -> {
      SoundInstance s = e.getOriginalSound();
      if (s != null) {
         Minecraft mc = Minecraft.getInstance();
         this.heard.add(new ProgressSfxScenario.Heard(s, mc.player == null ? -1 : mc.player.tickCount));
      }
   };
   private long start;
   private long stageAt;
   private String current = "";
   private double master;
   private double uiBus;
   private String savedQuests;
   private PlayerStats savedStats;
   private CloverPlayerGrimoire savedBooks;
   private RoadTrinkets.Collection savedTrinkets;
   private final List<ItemStack> savedSlots = new ArrayList<>();
   private ResourceKey<Level> dimension;
   private Vec3 home;
   private GameType mode;
   private float yaw;
   private float pitch;
   private int gateLevel = -1;
   private boolean eventStarted;
   private boolean held;

   @Override
   public String description() {
      return "Progression popup cues: level up, quest new/done, task done, receipt, event, month and gate, once each, none on replay or relog";
   }

   @Override
   public long timeoutSeconds() {
      return 480L;
   }

   private List<ProgressSfxScenario.Heard> cues(String stage) {
      return this.heard.stream().filter(h -> h.cue() != null && (stage == null || h.stage.equals(stage))).toList();
   }

   private long count(String stage, String cue) {
      return this.cues(stage).stream().filter(h -> h.cue().equals(cue)).count();
   }

   private String list(String stage) {
      return this.cues(stage).stream().map(h -> h.cue() + "@" + h.cueTick).toList().toString();
   }

   private void stage(ClientAudit.Script s, String name) {
      s.action("stage_" + name, ANY, 0.0F, (mc, a) -> {
         this.current = name;
         this.stageAt = Util.getMillis();
      });
   }

   private void settle(ClientAudit.Script s, String name) {
      s.waitFor(name + "_settled", ANY, 0.0F, 30.0F, mc -> {
         long now = Util.getMillis();
         List<ProgressSfxScenario.Heard> c = this.cues(null);
         long last = c.isEmpty() ? 0L : c.getLast().ms + this.start;
         return now - this.stageAt >= 3000L && now - last >= 3000L;
      });
   }

   private static boolean run(ServerPlayer p, Predicate<QuestRules.Ctx> rules) {
      try {
         Method m = QuestService.class.getDeclaredMethod("run", ServerPlayer.class, QuestDialogueEndPayload.Reason.class, Predicate.class);
         m.setAccessible(true);
         return (Boolean)m.invoke(null, p, QuestDialogueEndPayload.Reason.CLOSED, rules);
      } catch (ReflectiveOperationException var3) {
         throw new IllegalStateException(var3);
      }
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("world", ANY, 0.0F, 90.0F, mc -> mc.player != null && mc.level != null);
      s.action("respawn_if_needed", ANY, 0.0F, (mc, a) -> {
         if (mc.gui.screen() instanceof DeathScreen) {
            mc.player.respawn();
         }
      });
      s.command("peaceful", GAME, 0.5F, "difficulty peaceful");
      s.command("clear_mobs", GAME, 0.5F, "kill @e[type=!minecraft:player]");
      s.waitFor("no_moment_before_start", GAME, 0.3F, 40.0F, mc -> {
         if (!UnlockMoment.active() && UnlockMomentQueue.queue().isEmpty()) {
            return true;
         } else {
            try {
               if (UnlockMoment.active()) {
                  ClientAudit.Script.tapKey(mc, 257);
               }

               return false;
            } catch (ReflectiveOperationException var2) {
               throw new IllegalStateException(var2);
            }
         }
      });
      this.stage(s, "setup");
      s.action("save_and_listen", GAME, 0.2F, (mc, a) -> {
         HageQa.onServer(mc, p -> {
            this.savedQuests = ((QuestSave)p.getData(CloverQuests.QUEST_SAVE)).json().toString();
            this.savedStats = CloverStats.stats(p);
            this.savedBooks = CloverPlayerGrimoire.of(p);
            this.savedTrinkets = RoadTrinkets.of(p);

            for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
               this.savedSlots.add(p.getInventory().getItem(i).copy());
            }

            this.dimension = p.level().dimension();
            this.home = p.position();
            this.yaw = p.getYRot();
            this.pitch = p.getXRot();
            this.mode = p.gameMode();
            return null;
         });
         this.master = (Double)mc.options.getSoundSourceOptionInstance(SoundSource.MASTER).get();
         this.uiBus = (Double)mc.options.getSoundSourceOptionInstance(SoundSource.UI).get();
         mc.options.getSoundSourceOptionInstance(SoundSource.MASTER).set(0.02);
         mc.options.getSoundSourceOptionInstance(SoundSource.UI).set(1.0);
         this.start = Util.getMillis();
         NeoForge.EVENT_BUS.addListener(PlaySoundEvent.class, this.onSound);
         a.log("buses master=" + mc.options.getFinalSoundSourceVolume(SoundSource.MASTER) + " ui=" + mc.options.getFinalSoundSourceVolume(SoundSource.UI));
      });
      s.action("stage_story", GAME, 0.2F, (mc, a) -> HageQa.onServer(mc, p -> {
         QuestQa.load(p, "{}");
         QuestQa.reset(p);
         p.removeData(CloverAttachments.BOUND_GRIMOIRES);
         p.setData(CloverAttachments.ROAD_TRINKETS, RoadTrinkets.Collection.EMPTY);
         CloverStats.setLevel(p, 1);
         CloverPages.refresh(p);
         boolean april = QuestQa.month(p, "april");
         a.log("story april=" + april + "\n" + QuestQa.show(p));
         p.setGameMode(GameType.SURVIVAL);
         return p.teleportTo(p.level().getServer().overworld(), 16.5, -60.0, 16.5, Set.of(), 0.0F, 10.0F, true);
      }));
      s.waitFor("on_ground", GAME, 0.5F, 20.0F, mc -> mc.player.onGround());
      this.settle(s, "setup");
      this.stage(s, "level");
      s.action("two_levels", GAME, 0.2F, (mc, a) -> HageQa.onServer(mc, p -> {
         StatsTable t = CloverStats.table();
         PlayerStats st = CloverStats.stats(p);
         long need = LevelRules.xpToNext(t, st.level()) - st.xp() + LevelRules.xpToNext(t, st.level() + 1) + 1L;
         int gained = CloverStats.addXp(p, need, false);
         a.log("level " + st.level() + " -> " + CloverStats.stats(p).level() + " (+" + need + " xp, gained " + gained + ")");
         return null;
      }));
      this.settle(s, "level");
      s.action("level_checks", GAME, 0.0F, (mc, a) -> {
         HageQa.result(a, "one_level_up_for_two_levels", this.count("level", "level_up") == 1L, this.list("level"));
         HageQa.result(a, "no_unlock_moment", !UnlockMoment.active() && UnlockMomentQueue.queue().isEmpty(), "");
      });
      this.stage(s, "event");
      s.action("start_event", GAME, 0.2F, (mc, a) -> HageQa.onServer(mc, p -> {
         for (String ev : List.of("prelude/ev_merchant", "prelude/ev_boar", "prelude/ev_storm")) {
            if (run(p, ctx -> QuestRules.startEvent(ctx, QuestService.state(p), ev))) {
               this.eventStarted = true;
               a.log("event started " + ev);
               break;
            }
         }

         return null;
      }));
      this.settle(s, "event");
      s.action(
         "event_checks",
         GAME,
         0.0F,
         (mc, a) -> HageQa.result(
            a, "event_start_cue", this.eventStarted && this.count("event", "event_start") == 1L, "started=" + this.eventStarted + " " + this.list("event")
         )
      );
      this.stage(s, "quest_start");
      s.action("start_bell_key", GAME, 0.2F, (mc, a) -> HageQa.onServer(mc, p -> {
         a.log("start prelude/apr_bell_key " + QuestQa.start(p, "prelude/apr_bell_key"));
         return null;
      }));
      this.settle(s, "quest_start");
      s.action(
         "quest_start_checks", GAME, 0.0F, (mc, a) -> HageQa.result(a, "quest_new_cue", this.count("quest_start", "quest_new") == 1L, this.list("quest_start"))
      );
      this.stage(s, "step_alone");
      s.action("step_one", GAME, 0.2F, (mc, a) -> HageQa.onServer(mc, p -> {
         a.log("step " + QuestQa.step(p, "prelude/apr_bell_key"));
         return null;
      }));
      this.settle(s, "step_alone");
      s.action(
         "step_checks",
         GAME,
         0.0F,
         (mc, a) -> HageQa.result(
            a, "step_alone_one_task_done", this.count("step_alone", "task_done") == 1L && this.cues("step_alone").size() == 1, this.list("step_alone")
         )
      );
      this.stage(s, "quest_done");
      s.action("final_step", GAME, 0.2F, (mc, a) -> HageQa.onServer(mc, p -> {
         a.log("final step " + QuestQa.step(p, "prelude/apr_bell_key") + " done=" + QuestRules.isDone(QuestService.state(p), "prelude/apr_bell_key"));
         return null;
      }));
      this.settle(s, "quest_done");
      s.action(
         "quest_done_checks",
         GAME,
         0.0F,
         (mc, a) -> {
            List<ProgressSfxScenario.Heard> c = this.cues("quest_done");
            ProgressSfxScenario.Heard done = c.stream().filter(h -> h.cue().equals("quest_done")).findFirst().orElse(null);
            ProgressSfxScenario.Heard receipt = c.stream().filter(h -> h.cue().equals("receipt")).findFirst().orElse(null);
            HageQa.result(
               a,
               "quest_done_covers_step",
               this.count("quest_done", "quest_done") == 1L && this.count("quest_done", "task_done") == 0L,
               this.list("quest_done")
            );
            HageQa.result(
               a,
               "receipt_after_quest_done",
               done != null && receipt != null && receipt.cueTick - done.cueTick >= 12L,
               done != null && receipt != null ? "gap " + (receipt.cueTick - done.cueTick) + " ticks" : this.list("quest_done")
            );
         }
      );
      this.stage(s, "trinket");
      s.action("grant_washout", GAME, 0.2F, (mc, a) -> HageQa.onServer(mc, p -> {
         a.log("trinket " + RoadTrinkets.grant(p, "washout"));
         return null;
      }));
      s.waitFor("trinket_card", ANY, 0.0F, 15.0F, mc -> mc.gui.screen() instanceof RoadTrinketScreen);
      this.settle(s, "trinket");
      s.action(
         "trinket_checks",
         RoadTrinketScreen.class,
         0.0F,
         (mc, a) -> HageQa.result(a, "trinket_one_receipt", this.count("trinket", "receipt") == 1L && this.cues("trinket").size() == 1, this.list("trinket"))
      );
      s.action("close_card", RoadTrinketScreen.class, 0.3F, (mc, a) -> mc.gui.screen().onClose());
      this.stage(s, "replay");
      s.action("replay_card", GAME, 0.5F, (mc, a) -> {
         String quest = "journey/" + RoadTrinkets.source("washout").orElseThrow().progression();
         Method m = RoadTrinketScreen.class.getDeclaredMethod("replay", Minecraft.class, String.class, Screen.class);
         m.setAccessible(true);
         m.invoke(null, mc, quest, null);
         a.log("replay " + quest + " -> " + mc.gui.screen());
      });
      s.waitFor("replay_open", ANY, 0.0F, 5.0F, mc -> mc.gui.screen() instanceof RoadTrinketScreen);
      this.settle(s, "replay");
      s.action("replay_checks", RoadTrinketScreen.class, 0.0F, (mc, a) -> HageQa.result(a, "replay_silent", this.cues("replay").isEmpty(), this.list("replay")));
      s.action("close_replay", RoadTrinketScreen.class, 0.3F, (mc, a) -> mc.gui.screen().onClose());
      this.stage(s, "month_close");
      s.action("finish_april", GAME, 0.5F, (mc, a) -> HageQa.onServer(mc, p -> {
         a.log("april closes on apr_water " + QuestQa.complete(p, "prelude/apr_water"));
         return null;
      }));
      this.settle(s, "month_close");
      this.stage(s, "month");
      s.action("pass_a_day", GAME, 0.2F, (mc, a) -> HageQa.onServer(mc, p -> {
         a.log("day " + QuestQa.day(p, 1) + "\n" + QuestQa.show(p));
         return null;
      }));
      s.waitFor("month_card", ANY, 0.0F, 15.0F, mc -> mc.gui.screen() instanceof QuestMonthScreen);
      this.settle(s, "month");
      s.action("month_checks", ANY, 0.0F, (mc, a) -> HageQa.result(a, "month_cue", this.count("month", "month") == 1L, this.list("month")));
      s.action("close_month_card", QuestMonthScreen.class, 0.5F, (mc, a) -> mc.gui.screen().onClose());
      s.waitFor("month_card_closed", ANY, 0.0F, 10.0F, mc -> mc.gui.screen() == null);
      this.stage(s, "gate_fill");
      s.action("fill_to_gate", GAME, 0.5F, (mc, a) -> HageQa.onServer(mc, p -> {
         StatsTable t = CloverStats.table();
         this.gateLevel = LevelHolds.levels(t).stream().filter(lv -> LevelRules.isStageGate(t, lv)).findFirst().orElse(-1);
         if (this.gateLevel < 0) {
            return null;
         } else {
            CloverStats.setGate(p, this.gateLevel, false);
            CloverStats.setLevel(p, this.gateLevel);
            CloverStats.set(p, CloverStats.stats(p).withProgress(this.gateLevel, LevelRules.xpToNext(t, this.gateLevel) - 1L));
            return null;
         }
      }));
      this.settle(s, "gate_fill");
      this.stage(s, "gate");
      s.action(
         "pay_into_hold",
         GAME,
         0.2F,
         (mc, a) -> HageQa.onServer(
            mc,
            p -> {
               if (this.gateLevel < 0) {
                  return null;
               } else {
                  QuestQa.start(p, "prelude/may_chores");
                  boolean ok = QuestQa.complete(p, "prelude/may_chores");
                  this.held = QuestService.state(p).held;
                  a.log(
                     "gate "
                        + this.gateLevel
                        + " complete may_chores "
                        + ok
                        + " held "
                        + this.held
                        + " stats "
                        + CloverStats.stats(p).level()
                        + "/"
                        + CloverStats.stats(p).xp()
                  );
                  return null;
               }
            }
         )
      );
      this.settle(s, "gate");
      s.action("gate_checks", GAME, 0.0F, (mc, a) -> {
         if (this.held) {
            HageQa.result(a, "gate_cue", this.count("gate", "gate") == 1L, this.list("gate"));
         } else {
            a.log("rule gate_cue SKIPPED hold not reached (gate " + this.gateLevel + ") " + this.list("gate"));
         }
      });
      this.stage(s, "relog");
      s.action("disconnect", GAME, 0.0F, (mc, a) -> mc.disconnectFromWorld(Component.empty()));
      s.waitFor("world_closed", ANY, 0.0F, 60.0F, mc -> mc.level == null && mc.getSingleplayerServer() == null);
      s.action(
         "rejoin", ANY, 0.2F, (mc, a) -> mc.createWorldOpenFlows().openWorld(System.getProperty("blockclover.clientAuditWorld", "CloverQaFlat"), () -> {})
      );
      s.waitFor("rejoined", GAME, 0.0F, 100.0F, mc -> mc.player != null && mc.level != null);
      s.action("silent_after_relog", GAME, 5.0F, (mc, a) -> HageQa.result(a, "no_cue_on_relog", this.cues("relog").isEmpty(), this.list("relog")));
      s.action(
         "summary",
         GAME,
         0.2F,
         (mc, a) -> {
            NeoForge.EVENT_BUS.unregister(this.onSound);
            List<ProgressSfxScenario.Heard> all = this.cues(null);
            HageQa.result(a, "progress_cues_on_ui_bus", all.stream().allMatch(hx -> hx.sound.getSource() == SoundSource.UI), all.size() + " cues");

            for (ProgressSfxScenario.Heard h : all) {
               a.log("cue " + new GsonBuilder().create().toJson(h.json()));
            }

            a.log("ProgressCues.played " + ProgressCues.played());
            Path out = a.output().resolve("progress_sounds.json");
            Files.writeString(
               out, new GsonBuilder().setPrettyPrinting().create().toJson(Map.of("heard", this.heard.stream().map(ProgressSfxScenario.Heard::json).toList()))
            );
            a.log("wrote " + out + " (" + this.heard.size() + " sounds)");
         }
      );
      s.action("restore", GAME, 0.2F, (mc, a) -> {
         mc.options.getSoundSourceOptionInstance(SoundSource.MASTER).set(this.master);
         mc.options.getSoundSourceOptionInstance(SoundSource.UI).set(this.uiBus);
         HageQa.onServer(mc, p -> {
            QuestQa.load(p, this.savedQuests);
            CloverStats.set(p, this.savedStats);
            p.setData(CloverAttachments.BOUND_GRIMOIRES, this.savedBooks);
            p.setData(CloverAttachments.ROAD_TRINKETS, this.savedTrinkets);

            for (int i = 0; i < this.savedSlots.size(); i++) {
               p.getInventory().setItem(i, this.savedSlots.get(i));
            }

            p.getInventory().setChanged();
            CloverPages.refresh(p);
            p.setGameMode(this.mode);
            return p.teleportTo(p.level().getServer().getLevel(this.dimension), this.home.x, this.home.y, this.home.z, Set.of(), this.yaw, this.pitch, true);
         });
      });
      s.done(GAME, 0.5F);
   }

   private final class Heard {
      final long ms;
      final long cueTick;
      final int tick;
      final SoundInstance sound;
      final String stage;

      Heard(SoundInstance sound, int tick) {
         Objects.requireNonNull(ProgressSfxScenario.this);
         super();
         this.ms = Util.getMillis() - ProgressSfxScenario.this.start;
         this.cueTick = ProgressCues.now();
         this.stage = ProgressSfxScenario.this.current;
         this.sound = sound;
         this.tick = tick;
      }

      String id() {
         return this.sound.getIdentifier().toString();
      }

      String cue() {
         String id = this.id();
         return id.startsWith("blockclover:ui/") && ProgressSfxScenario.CUES.contains(id.substring(15)) ? id.substring(15) : null;
      }

      Map<String, Object> json() {
         Map<String, Object> m = new LinkedHashMap<>();
         m.put("ms", this.ms);
         m.put("tick", this.tick);
         m.put("cueTick", this.cueTick);
         m.put("id", this.id());
         m.put("source", this.sound.getSource().getName());
         m.put("stage", this.stage);
         return m;
      }
   }
}
