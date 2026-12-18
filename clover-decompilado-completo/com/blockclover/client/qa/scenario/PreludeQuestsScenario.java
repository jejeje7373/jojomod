package com.blockclover.client.qa.scenario;

import com.blockclover.aim.SpellClip;
import com.blockclover.ceremony.CeremonyProgress;
import com.blockclover.ceremony.CloverCeremony;
import com.blockclover.ceremony.GrimoirePoolRules;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.client.quest.QuestJournalScreen;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.quest.QuestUiQa;
import com.blockclover.farming.FarmBasket;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestDialoguePayload;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestRules;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestStage;
import com.blockclover.quest.QuestState;
import com.blockclover.quest.QuestView;
import com.blockclover.quest.QuestWaypointPayload;
import com.blockclover.quest.StoryClock;
import com.blockclover.quest.site.DrillProp;
import com.blockclover.quest.site.Drills;
import com.blockclover.quest.site.Spars;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.PlayerStats;
import com.blockclover.stats.Stat;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.PrimaryLevelData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import org.jspecify.annotations.Nullable;

public final class PreludeQuestsScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final List<String> PART1 = List.of("m6", "m1", "m2", "m3", "m4");
   private static final List<String> PART2 = List.of("m5", "m7");
   private static final List<String> PART3 = List.of(
      "apr_water", "may_mark", "jun_grow", "jul_wolves", "aug_spar", "sep_inspect", "sep_final_trial", "sep_sendoff"
   );
   private static final int[] LEVELS = new int[]{4, 6, 9};
   private static final int[] XP = new int[]{568, 1152, 2330};
   private final List<String> quests = new ArrayList<>();
   private final int from;
   private final int to;
   private final int leaf;
   private PreludeBot bot;
   private boolean septemberOnly;
   private boolean augustTail;
   private boolean farAhead;
   private boolean checkRevchiRearFaces;
   @Nullable
   private final String book;

   public static PreludeQuestsScenario farAheadRealm() {
      PreludeQuestsScenario scenario = new PreludeQuestsScenario(1, 3, 0);
      scenario.farAhead = true;
      return scenario;
   }

   public static PreludeQuestsScenario augSepContinuation(String bookId) {
      PreludeQuestsScenario scenario = new PreludeQuestsScenario(3, 3, 3, bookId);
      scenario.augustTail = true;
      scenario.farAhead = true;
      scenario.quests.removeIf(id -> !id.startsWith("aug_") && !id.startsWith("sep_"));
      return scenario;
   }

   public static PreludeQuestsScenario luckThreeSteps() {
      return new PreludeQuestsScenario(12, 12, 3, "luck");
   }

   public static PreludeQuestsScenario revchiRearFaces() {
      PreludeQuestsScenario scenario = new PreludeQuestsScenario(9, 9, 3, "revchi");
      scenario.checkRevchiRearFaces = true;
      return scenario;
   }

   public PreludeQuestsScenario(int from, int to, int leaf) {
      this(from, to, leaf, null);
   }

   public static PreludeQuestsScenario september() {
      PreludeQuestsScenario scenario = new PreludeQuestsScenario(3, 3, 3);
      scenario.septemberOnly = true;
      scenario.quests.removeIf(id -> !id.startsWith("sep_"));
      return scenario;
   }

   public PreludeQuestsScenario(int from, int to, int leaf, @Nullable String book) {
      this.book = book;
      this.from = from;
      this.to = to;
      this.leaf = leaf;
      List<List<String>> parts = List.of(PART1, PART2, PART3);

      for (int i = from; i <= to && i <= 3; i++) {
         this.quests.addAll(parts.get(i - 1));
      }

      if (from == 2) {
         this.quests.addFirst("m6");
      }
   }

   @Override
   public String description() {
      return this.septemberOnly
         ? "Drouot’s inspection, the knight’s trial and the Send-Off with Noelle’s earned pages"
         : "Hage prelude, parts " + this.from + " to " + this.to + ", played by hand with the " + this.leaf + "-leaf book";
   }

   @Override
   public long timeoutSeconds() {
      return this.from == 11 ? 420L : (this.from == 12 ? 1200L : 6000L);
   }

   @Override
   public void build(ClientAudit.Script script) {
      this.bot = new PreludeBot(script);
      this.bot.leaf = this.leaf;
      this.bot.book = this.book;
      script.waitFor("alive", ANY, 0.0F, 30.0F, mc -> {
         if (mc.gui.screen() instanceof DeathScreen) {
            mc.player.respawn();
         } else if (mc.gui.screen() instanceof QuestMonthScreen && mc.player.tickCount % 60 == 0) {
            ClientAudit.Script.press(mc, 257);
         }

         return mc.player.isAlive() && mc.gui.screen() == null;
      });
      script.action(
         "prepare",
         ClientAudit.InGame.class,
         1.0F,
         (mc, s) -> {
            mc.options.setCameraType(CameraType.FIRST_PERSON);

            for (String c : List.of(
               "gamerule spawn_mobs false",
               "gamerule advance_time true",
               "weather clear",
               "difficulty normal",
               "clear @a",
               "clover stats race @a human commoner",
               "clover stats grimoire @a none",
               "clover stats resetpoints @a",
               "clover stats gate @a 10 false",
               "clover stats gate @a 13 false",
               "clover stats level @a " + (!this.septemberOnly && !this.augustTail ? (this.from != 1 && this.from < 5 ? LEVELS[this.from - 2] : 1) : 8)
            )) {
               ClientAudit.Script.runCommand(mc, c);
            }

            HageQa.onServer(mc, p -> {
               ((PrimaryLevelData)p.level().getServer().getWorldData()).setAllowCommands(false);
               p.setData(CloverAttachments.FARM_BASKET, FarmBasket.EMPTY);
               CloverCeremony.qaRestore(p, this.leaf == 0 && this.book == null ? CeremonyProgress.NEW : new CeremonyProgress(1, false, 0, false));
               p.setHealth(p.getMaxHealth());
               p.getFoodData().setFoodLevel(20);
               return null;
            });
            if (this.farAhead) {
               ClientAudit.Script.runCommand(mc, "gamerule advance_time false");
               ClientAudit.Script.runCommand(mc, "execute in blockclover:hage run time set 24010000");
            }

            HageQa.personalHour(mc, 7);
         }
      );
      script.action(
         "enter",
         ClientAudit.InGame.class,
         2.0F,
         (mc, s) -> {
            HageQa.onServer(mc, p -> {
               if (this.from == 9) {
                  p.removeData(CloverAttachments.BOUND_GRIMOIRES);
                  CloverCeremony.qaRestore(p, CeremonyProgress.NEW);
               }

               if (!QuestQa.reset(p)) {
                  throw new IllegalStateException("Cannot reset the test traveler's quest save");
               } else {
                  return null;
               }
            });
            if (this.farAhead) {
               HageQa.onServer(
                  mc,
                  p -> {
                     this.bot
                        .result(
                           "first_personal_morning_on_old_realm",
                           StoryClock.day(p) == 1 && HageQa.hage(p).getDefaultClockTime() == 24010000L,
                           "personal date " + StoryClock.day(p) + ", Hage solar " + HageQa.hage(p).getDefaultClockTime()
                        );
                     return null;
                  }
               );
            }

            if (this.from != 1 && this.from != 9) {
               HageQa.teleport(mc, 83.0, 75.0, 35.0, 0.0F, 0.0F, GameType.SURVIVAL);
            } else {
               HageQa.teleport(mc, 196.0, 107.0, -201.0, -90.0F, 0.0F, GameType.SURVIVAL);
            }
         }
      );
      script.waitFor(
         "story_begins_by_itself",
         ANY,
         0.0F,
         60.0F,
         mc -> server(
            mc,
            p -> {
               QuestState state = QuestService.state(p);
               return this.from == 9
                  ? state != null && state.started && QuestService.currentStep(p, "prelude/m6") != null && CloverPlayerGrimoire.owned(p) == null
                  : state != null && (state.started || this.from > 1);
            }
         )
      );
      if (this.from == 12) {
         this.luckThreeSteps(script);
         this.finish(script);
      } else if (this.from == 10) {
         for (GrimoirePoolRules.Entry entry : GrimoirePoolRules.pool()) {
            if (this.book == null || this.book.equals(entry.id())) {
               this.books(script, entry);
            }
         }

         this.finish(script);
      } else if (this.from == 9) {
         PreludeQuestsScenario.LessonTracker lesson = new PreludeQuestsScenario.LessonTracker();
         boolean checkBriefing = !this.checkRevchiRearFaces && ("lotus".equals(this.book) || "revchi".equals(this.book));
         PreludeQuestsScenario.YardBriefing briefing = new PreludeQuestsScenario.YardBriefing();
         this.play(script, "prelude/m6", "m6");
         script.action(
            "lesson",
            ANY,
            1.0F,
            (mc, s) -> {
               HageQa.onServer(
                  mc,
                  p -> {
                     CloverGrimoires.Book earned = CloverPlayerGrimoire.owned(p);
                     if (earned != null
                        && ((CeremonyProgress)p.getData(CloverAttachments.HAGE_CEREMONY)).received()
                        && QuestRules.isDone(QuestService.state(p), "prelude/m6")) {
                        s.log("Fresh tower receipt: " + earned.id() + ", requested " + this.leaf + " leaves");

                        for (int i = 1; i <= 3; i++) {
                           QuestQa.complete(p, "prelude/m" + i);
                        }

                        for (int i = 0; i < (checkBriefing ? 2 : 3); i++) {
                           QuestQa.step(p, "prelude/m4");
                        }

                        return null;
                     } else {
                        throw new IllegalStateException("The tower did not award this traveler a grimoire");
                     }
                  }
               );
               ClientAudit.Script.runCommand(mc, "clover stats level @a 3");
            }
         );
         if (this.checkRevchiRearFaces) {
            new RevchiRearFaces().build(script);
            this.finish(script);
         } else {
            script.waitFor("casts", ANY, 2.0F, 600.0F, mc -> {
               lesson.observe(mc);
               if (server(mc, p -> {
                  QuestData.Step step = QuestService.currentStep(p, "prelude/m4");
                  return step != null && step.id.equals("s3");
               })) {
                  lesson.report("onboarding");
                  if (checkBriefing) {
                     briefing.report();
                  }

                  return true;
               } else {
                  try {
                     if (checkBriefing && briefing.observe(mc)) {
                        return false;
                     } else {
                        this.bot.play(mc, "prelude/m4");
                        return false;
                     }
                  } catch (Exception var6x) {
                     throw new IllegalStateException(var6x);
                  }
               }
            });
            this.finish(script);
         }
      } else if (this.from == 8) {
         new PreludeRace(script, this.bot).build();
      } else {
         if (this.from == 1) {
            script.waitFor("doors_drawn", ANY, 0.0F, 60.0F, mc -> HageQa.missingChunks(mc, 12, -13, 4) == 0 && mc.levelRenderer.hasRenderedAllSections());
            script.action("at_the_doors", ANY, 2.0F, (mc, s) -> this.bot.shoot(mc, "start_at_the_doors"));
         }

         if (this.from >= 4) {
            PreludeEdges edges = new PreludeEdges(script, this.bot);
            if (this.from == 4) {
               edges.build();
            } else if (this.from == 6) {
               edges.buildClarity();
            } else if (this.from == 7) {
               edges.buildSpark();
            } else if (this.from == 11) {
               edges.buildBread();
            } else {
               edges.buildLily();
            }
         } else {
            if (this.from > 1) {
               script.action("skip_ahead", ANY, 1.0F, (mc, s) -> HageQa.onServer(mc, p -> {
                  if (this.from == 2) {
                     QuestService.begin(p);
                  } else {
                     QuestQa.month(p, this.septemberOnly ? "september" : (this.augustTail ? "august" : "april"));
                  }

                  return null;
               }));
            }

            if (this.from == 3) {
               script.action(
                  "book",
                  ANY,
                  1.0F,
                  (mc, s) -> HageQa.onServer(
                     mc,
                     p -> {
                        String id = this.book != null
                           ? this.book
                           : GrimoirePoolRules.pool().stream().filter(e -> e.leaf() == this.leaf).findFirst().orElseThrow().id();
                        CloverGrimoires.Book edition = CloverGrimoires.book(id);
                        CloverPlayerGrimoire.bind(p, edition);
                        p.setItemInHand(InteractionHand.MAIN_HAND, CloverPlayerGrimoire.stack(edition));
                        if (this.augustTail) {
                           CloverPages.refresh(p);
                           PlayerStats stats = CloverStats.stats(p);
                           int unspent = Math.max(0, stats.unspent(CloverStats.table()));
                           int body = (unspent + 1) / 2;
                           int power = unspent - body;
                           if (body > 0) {
                              CloverStats.train(p, Stat.BODY, body);
                           }

                           if (power > 0) {
                              CloverStats.train(p, Stat.POWER, power);
                           }
                        }

                        return null;
                     }
                  )
               );
            }

            for (String quest : this.quests) {
               this.play(script, "prelude/" + quest, quest);
               script.action(quest + "_after", ANY, 0.0F, (mc, s) -> this.after(mc, quest));
            }

            this.finish(script);
         }
      }
   }

   private void books(ClientAudit.Script script, GrimoirePoolRules.Entry entry) {
      String id = entry.id();
      PreludeQuestsScenario.LessonTracker lesson = new PreludeQuestsScenario.LessonTracker();
      boolean[] failed = new boolean[1];
      script.action(id + "_stage", ANY, 1.0F, (mc, s) -> {
         this.bot.book = id;
         this.bot.leaf = entry.leaf();
         ClientAudit.Script.runCommand(mc, "clear @a");
         ClientAudit.Script.runCommand(mc, "clover stats level @a 1");
         HageQa.onServer(mc, p -> {
            p.setData(CloverAttachments.BOUND_GRIMOIRES, CloverPlayerGrimoire.NONE);
            CloverCeremony.qaRestore(p, CeremonyProgress.NEW);
            QuestQa.reset(p);
            p.setHealth(p.getMaxHealth());
            return null;
         });
         HageQa.teleport(mc, 196.0, 107.0, -201.0, -90.0F, 0.0F, GameType.SURVIVAL);
      });
      this.cappedPlay(script, id, "prelude/m6", failed, null);
      script.action(
         id + "_lesson",
         ANY,
         1.0F,
         (mc, s) -> {
            HageQa.onServer(
               mc,
               p -> {
                  for (int i = 1; i <= 3; i++) {
                     QuestQa.complete(p, "prelude/m" + i);
                  }

                  for (int i = 0; i < 3; i++) {
                     QuestQa.step(p, "prelude/m4");
                  }

                  this.bot
                     .result(
                        id + "_book_flag",
                        QuestService.state(p).flags.getOrDefault("grimoire.book." + id, false)
                           && QuestService.state(p).flags.getOrDefault("grimoire.anti_magic", false) == id.equals("asta"),
                        "flags " + QuestService.state(p).flags.keySet()
                     );
                  return null;
               }
            );
            ClientAudit.Script.runCommand(mc, "clover stats level @a 3");
         }
      );
      this.cappedPlay(script, id, "prelude/m4", failed, mc -> {
         lesson.observe(mc);
         return server(mc, p -> {
            QuestData.Step st = QuestService.currentStep(p, "prelude/m4");
            if (st != null && st.id.equals("s3")) {
               for (int i = 0; i < 4; i++) {
                  QuestQa.step(p, "prelude/m4");
               }

               return true;
            } else {
               return false;
            }
         });
      });
      script.action(
         id + "_lesson_done",
         ANY,
         0.5F,
         (mc, s) -> {
            String suffix = Set.of("mimosa", "heath", "luck", "lotus", "revchi").contains(id) ? "." + id : (id.equals("asta") ? ".anti" : "");
            this.bot
               .result(
                  id + "_lesson_text",
                  ("blockclover.prelude.q.m4.s2c" + suffix).equals(lesson.fixedText) && ("blockclover.prelude.q.m4.s2d" + suffix).equals(lesson.swingText),
                  lesson.fixedText + " / " + lesson.swingText
               );
            lesson.report(id);
         }
      );
      script.action(
         id + "_done",
         ANY,
         0.5F,
         (mc, s) -> this.bot
            .result(
               id + "_onboarding",
               !failed[0],
               failed[0] ? "a step ran past its limit (see the _over results)" : "M4 fixed targets, swinging targets and boars done"
            )
      );
   }

   private static int cap(QuestData.Step step) {
      return step.type.equals("drill") ? 90 : (step.type.equals("kill") ? 120 : (step.type.equals("ceremony_received") ? 120 : 60));
   }

   private void cappedPlay(ClientAudit.Script script, String id, String quest, boolean[] failed, @Nullable Predicate<Minecraft> hook) {
      String[] at = new String[1];
      long[] since = new long[1];
      script.waitFor(id + "_" + quest.substring(quest.indexOf(47) + 1), ANY, 0.0F, 1200.0F, mc -> {
         try {
            return this.cappedTick(mc, id, quest, failed, hook, at, since);
         } catch (Exception var9) {
            throw new IllegalStateException(id + " " + quest, var9);
         }
      });
   }

   private boolean cappedTick(Minecraft mc, String id, String quest, boolean[] failed, @Nullable Predicate<Minecraft> hook, String[] at, long[] since) throws Exception {
      if (hook != null && hook.test(mc)) {
         return false;
      } else {
         QuestData.Step step = HageQa.onServer(mc, p -> QuestService.currentStep(p, quest));
         if (step == null) {
            return this.bot.play(mc, quest);
         } else {
            long now = System.currentTimeMillis();
            if (!step.id.equals(at[0])) {
               at[0] = step.id;
               since[0] = now;
            }

            if (now - since[0] > cap(step) * 1000L) {
               failed[0] = true;
               this.bot
                  .result(
                     id + "_" + quest.substring(quest.indexOf(47) + 1) + "_" + step.id + "_over",
                     false,
                     step.type + (step.drill == null ? "" : " " + step.drill) + " ran past " + cap(step) + " s; skipped"
                  );
               HageQa.onServer(mc, p -> QuestQa.step(p, quest));
               at[0] = null;
               return false;
            } else {
               return this.bot.play(mc, quest);
            }
         }
      }
   }

   private void play(ClientAudit.Script script, String quest, String name) {
      script.waitFor(name, ANY, 0.0F, 1500.0F, mc -> {
         try {
            return this.bot.play(mc, quest);
         } catch (Exception var5) {
            throw new IllegalStateException(name, var5);
         }
      });
   }

   private void luckThreeSteps(ClientAudit.Script script) {
      long[] stepStartMs = new long[]{0L};
      long[] stepStartTick = new long[]{0L};
      int[] boutResets = new int[]{0};
      boolean[] sawRival = new boolean[]{false};
      script.action("stage_luck_m4_s2c", ANY, 1.0F, (mc, s) -> {
         HageQa.personalHour(mc, 10);
         HageQa.onServer(mc, p -> {
            CloverGrimoires.Book edition = CloverGrimoires.book("luck");
            CloverPlayerGrimoire.bind(p, edition);
            p.setItemInHand(InteractionHand.MAIN_HAND, CloverPlayerGrimoire.stack(edition));
            CloverCeremony.qaRestore(p, new CeremonyProgress(1, true, 3, true));
            CloverStats.setLevel(p, 3);
            QuestService.begin(p);

            for (String id : List.of("prelude/m6", "prelude/m1", "prelude/m2", "prelude/m3")) {
               QuestQa.complete(p, id);
            }

            for (int i = 0; i < 3; i++) {
               QuestQa.step(p, "prelude/m4");
            }

            QuestData.Step step = QuestService.currentStep(p, "prelude/m4");
            if (step != null && "s2c".equals(step.id)) {
               CloverPages.refresh(p);
               CloverMana.fill(p);
               p.setHealth(p.getMaxHealth());
               QuestQa.goTo(p, "yard");
               stepStartMs[0] = System.currentTimeMillis();
               stepStartTick[0] = p.level().getGameTime();
               return null;
            } else {
               throw new IllegalStateException("Expected prelude/m4/s2c, got " + step);
            }
         });
      });
      script.waitFor("luck_m4_s2c", ANY, 0.5F, 240.0F, mc -> {
         if (server(mc, p -> {
            QuestData.Step step = QuestService.currentStep(p, "prelude/m4");
            return step == null || !"s2c".equals(step.id);
         })) {
            return true;
         } else {
            try {
               this.bot.play(mc, "prelude/m4");
               return false;
            } catch (Exception var3x) {
               throw new IllegalStateException("luck_m4_s2c", var3x);
            }
         }
      });
      script.action("check_luck_m4_s2c", ANY, 0.2F, (mc, s) -> {
         long sec = Math.max(0L, (System.currentTimeMillis() - stepStartMs[0]) / 1000L);
         boolean forced = this.bot.staged().stream().anyMatch(x -> x.contains("prelude/m4/s2c"));
         HageQa.result(s, "luck_m4_s2c_clean", !forced, "finished in " + sec + "s, forced=" + forced);
      });
      script.action("stage_luck_may_mark_s2", ANY, 0.5F, (mc, s) -> {
         HageQa.personalHour(mc, 10);
         HageQa.onServer(mc, p -> {
            QuestQa.month(p, "may");
            CloverStats.setLevel(p, 7);
            QuestQa.start(p, "prelude/may_mark");
            QuestQa.step(p, "prelude/may_mark");
            QuestData.Step step = QuestService.currentStep(p, "prelude/may_mark");
            if (step != null && "s2".equals(step.id)) {
               CloverPages.refresh(p);
               CloverMana.fill(p);
               p.setHealth(p.getMaxHealth());
               QuestQa.goTo(p, "tower_road");
               stepStartMs[0] = System.currentTimeMillis();
               stepStartTick[0] = p.level().getGameTime();
               return null;
            } else {
               throw new IllegalStateException("Expected prelude/may_mark/s2, got " + step);
            }
         });
      });
      script.waitFor("luck_may_mark_s2", ANY, 0.5F, 300.0F, mc -> {
         if (server(mc, p -> {
            QuestData.Step step = QuestService.currentStep(p, "prelude/may_mark");
            return step == null || !"s2".equals(step.id);
         })) {
            return true;
         } else {
            try {
               this.bot.play(mc, "prelude/may_mark");
               return false;
            } catch (Exception var3x) {
               throw new IllegalStateException("luck_may_mark_s2", var3x);
            }
         }
      });
      script.action("check_luck_may_mark_s2", ANY, 0.2F, (mc, s) -> {
         long sec = Math.max(0L, (System.currentTimeMillis() - stepStartMs[0]) / 1000L);
         boolean forced = this.bot.staged().stream().anyMatch(x -> x.contains("prelude/may_mark/s2"));
         HageQa.result(s, "luck_may_mark_s2_clean", !forced, "finished in " + sec + "s, forced=" + forced);
      });
      script.action("stage_luck_sep_final_trial_bout", ANY, 0.5F, (mc, s) -> {
         HageQa.personalHour(mc, 10);
         HageQa.onServer(mc, p -> {
            QuestQa.month(p, "september");
            CloverStats.setLevel(p, 9);
            QuestQa.start(p, "prelude/sep_final_trial");
            QuestQa.step(p, "prelude/sep_final_trial");
            QuestQa.step(p, "prelude/sep_final_trial");
            QuestData.Step step = QuestService.currentStep(p, "prelude/sep_final_trial");
            if (step != null && "bout".equals(step.id)) {
               CloverPages.refresh(p);
               CloverMana.fill(p);
               p.setHealth(p.getMaxHealth());
               QuestQa.goTo(p, "skull");
               stepStartMs[0] = System.currentTimeMillis();
               stepStartTick[0] = p.level().getGameTime();
               boutResets[0] = 0;
               sawRival[0] = false;
               return null;
            } else {
               throw new IllegalStateException("Expected prelude/sep_final_trial/bout, got " + step);
            }
         });
      });
      script.waitFor("luck_sep_final_trial_bout", ANY, 0.5F, 840.0F, mc -> {
         boolean done = server(mc, p -> {
            Mob rival = Spars.rival(p);
            if (rival != null) {
               sawRival[0] = true;
            } else if (sawRival[0]) {
               sawRival[0] = false;
               QuestData.Step cur = QuestService.currentStep(p, "prelude/sep_final_trial");
               if (cur != null && "bout".equals(cur.id)) {
                  boutResets[0]++;
               }
            }

            QuestData.Step step = QuestService.currentStep(p, "prelude/sep_final_trial");
            return step == null || !"bout".equals(step.id);
         });
         if (done) {
            try {
               this.bot.play(mc, "prelude/sep_final_trial");
               return true;
            } catch (Exception var6) {
               throw new IllegalStateException("luck_sep_final_trial_bout_flush", var6);
            }
         } else {
            try {
               this.bot.play(mc, "prelude/sep_final_trial");
               return false;
            } catch (Exception var7) {
               throw new IllegalStateException("luck_sep_final_trial_bout", var7);
            }
         }
      });
      script.action(
         "check_luck_sep_final_trial_bout",
         ANY,
         0.2F,
         (mc, s) -> HageQa.onServer(
            mc,
            p -> {
               long sec = Math.max(0L, (System.currentTimeMillis() - stepStartMs[0]) / 1000L);
               long ticks = p.level().getGameTime() - stepStartTick[0];
               QuestData.Step step = QuestService.currentStep(p, "prelude/sep_final_trial");
               boolean forced = this.bot.staged().stream().anyMatch(x -> x.contains("prelude/sep_final_trial/bout"));
               HageQa.result(
                  s,
                  "luck_sep_final_trial_bout_clean",
                  !forced && step != null && "verdict".equals(step.id),
                  "finished in "
                     + sec
                     + "s ("
                     + ticks
                     + " ticks), boutResets="
                     + boutResets[0]
                     + ", nextStep="
                     + (step == null ? "null" : step.id)
                     + ", forced="
                     + forced
               );
               return null;
            }
         )
      );
   }

   private void finish(ClientAudit.Script script) {
      script.action("summary", ANY, 0.5F, (mc, s) -> {
         this.bot.staged().forEach(line -> s.log("staged: " + line));
         HageQa.onServer(mc, p -> {
            ((PrimaryLevelData)p.level().getServer().getWorldData()).setAllowCommands(true);
            p.setGameMode(GameType.CREATIVE);
            return p.teleportTo(p.level().getServer().overworld(), 0.5, -60.0, 0.5, Set.of(), 0.0F, 0.0F, true);
         });
      });
      script.done(ANY, 2.0F);
   }

   private void after(Minecraft mc, String quest) throws Exception {
      int part = quest.equals("m4") ? 1 : (quest.equals("m7") ? 2 : (quest.equals("sep_sendoff") ? 3 : 0));
      if (quest.equals("m6")) {
         HageQa.onServer(mc, p -> {
            CloverGrimoires.Book owned = CloverPlayerGrimoire.owned(p);
            CeremonyProgress prog = CloverCeremony.progress(p);
            this.bot.log("ROLLED_BOOK " + (owned == null ? "none" : owned.id()) + " leaf=" + prog.leaf());
            if (this.from == 2) {
               PART1.subList(1, PART1.size()).forEach(q -> QuestQa.complete(p, "prelude/" + q));
            }

            for (String move : List.of("yuno_wind_blades_shower", "yuno_spirit_dive")) {
               this.bot.result("survival_refuses_" + move, !QuestStage.pageUnlocked(p, move) && !CloverPages.unlocked(p, move), "page lock");
            }

            return null;
         });
      }

      if (part > 0) {
         HageQa.onServer(
            mc,
            p -> {
               int level = CloverStats.stats(p).level();
               long paid = QuestService.state(p).xpEarned;
               this.bot
                  .result(
                     "part" + part + "_level",
                     this.from > 1 && part != this.to || Math.abs(level - LEVELS[part - 1]) <= (part == 3 ? 1 : 0),
                     "Lv " + level + ", check.mjs " + LEVELS[part - 1] + "; XP total " + this.bot.now.xp() + ", quests " + paid + ", check.mjs " + XP[part - 1]
                  );
               return null;
            }
         );
         this.bot.shoot(mc, "part" + part + "_end");
      }

      if (quest.equals("sep_sendoff")) {
         if (!this.septemberOnly) {
            this.bot.result("month_gates_seen_shut", this.bot.gates > 0, this.bot.gates + " of the months");
         }

         HageQa.onServer(
            mc,
            p -> {
               this.bot.result("chapter_done", QuestStage.chapter(p) == 1, "chapter " + QuestStage.chapter(p));
               if (this.farAhead) {
                  this.bot
                     .result(
                        "same_distant_sky_at_departure",
                        p.level().getDefaultClockTime() == 24010000L,
                        "Hage solar " + p.level().getDefaultClockTime() + ", own date " + StoryClock.day(p)
                     );
               }

               CloverStats.addXp(p, 100000L);
               PlayerStats stats = CloverStats.stats(p);
               this.bot
                  .result(
                     "sendoff_opens_10_road_holds_at_13",
                     stats.gateCleared(10) && !stats.gateCleared(13) && stats.level() == 13,
                     "Lv " + stats.level() + ", opened gates " + stats.gatesCleared()
                  );
               return null;
            }
         );
      }
   }

   private static boolean server(Minecraft mc, Function<ServerPlayer, Boolean> check) {
      try {
         return HageQa.onServer(mc, check);
      } catch (Exception var3) {
         throw new IllegalStateException(var3);
      }
   }

   private final class LessonTracker {
      private boolean fixedZero;
      private boolean swingZero;
      private boolean fixedHit;
      private boolean swingHit;
      private boolean testedWall;
      private boolean recordedUpper;
      private int lastFixed;
      private int lastSwing;
      private String fixedText;
      private String swingText;

      private LessonTracker() {
         Objects.requireNonNull(PreludeQuestsScenario.this);
         super();
         this.lastFixed = -1;
         this.lastSwing = -1;
      }

      void observe(Minecraft mc) {
         QuestView view = QuestClientModel.view();
         QuestView.TrackerView tracker = view == null ? null : view.tracker();
         if (tracker != null && "prelude/m4".equals(tracker.quest()) && tracker.counter() != null) {
            CloverGrimoires.Book book = mc.player == null ? null : CloverPlayerGrimoire.owned(mc.player);
            String name = book == null ? "onboarding" : book.id();
            QuestView.Counter counter = tracker.counter();
            boolean countDrawn = QuestUiQa.trackerCounterLines().stream().anyMatch(line -> line.contains(counter.count() + "/" + counter.goal()));
            if ("s2c".equals(tracker.step()) && "cast_targets".equals(counter.unit()) && counter.goal() == 5) {
               if (!this.testedWall) {
                  this.testedWall = PreludeQuestsScenario.server(
                     mc,
                     p -> {
                        List<DrillProp> faces = Drills.props(p, DrillProp.Kind.TARGET);
                        DrillProp upper = faces.stream().filter(f -> f.spot() == 2).findFirst().orElse(null);
                        if (upper != null && faces.size() == 5 && !(p.distanceTo(upper) > 20.0F)) {
                           Vec3 guide = Drills.guide(p, "cast_targets");
                           PreludeQuestsScenario.this.bot
                              .result(
                                 "first_yard_sightline_within_starter_reach",
                                 guide != null
                                    && faces.stream().allMatch(f -> f.hittableFace(p.level().getGameTime()).subtract(guide).horizontalDistance() <= 8.0),
                                 "safe firing position " + guide
                              );
                           Vec3 paint = upper.hittableFace(p.level().getGameTime());
                           Vec3 origin = paint.add(-0.8, -2.1, 0.0);
                           AABB box = upper.getBoundingBox().inflate(0.1);
                           BlockHitResult old = SpellClip.clip(p.level(), origin, box.getCenter(), p);
                           boolean clipped = old.getType() == Type.BLOCK && !box.contains(old.getLocation());
                           PreludeQuestsScenario.this.bot
                              .result(
                                 "raised_painted_face_visible_from_overlapping_field",
                                 clipped && upper.visibleFrom(p, origin),
                                 "field " + origin + ", paint " + paint + ", backing " + old.getLocation()
                              );
                           BlockPos blocker = BlockPos.containing(origin.add(0.0, 0.75, 0.0));
                           BlockState original = p.level().getBlockState(blocker);

                           try {
                              p.level().setBlock(blocker, Blocks.STONE.defaultBlockState(), 2);
                              PreludeQuestsScenario.this.bot.result("opaque_block_hides_raised_face", !upper.visibleFrom(p, origin), "barrier " + blocker);
                           } finally {
                              p.level().setBlock(blocker, original, 2);
                           }

                           return true;
                        } else {
                           return false;
                        }
                     }
                  );
               }

               this.fixedText = tracker.text();
               this.fixedZero = this.fixedZero | counter.count() == 0;
               if (this.lastFixed != counter.count()) {
                  PreludeQuestsScenario.this.bot
                     .log(name + " fixed faces " + this.lastFixed + " -> " + counter.count() + " on world tick " + mc.level.getGameTime());
                  this.lastFixed = counter.count();
               }

               if (!this.recordedUpper && countDrawn && (view.yardFaces().getOrDefault("cast_target", 0) & 4) != 0) {
                  this.recordedUpper = true;
                  PreludeQuestsScenario.this.bot.shoot(mc, name + "_hanging_face_credited");
               }

               if (!this.fixedHit && countDrawn && counter.count() > 0) {
                  this.fixedHit = true;
                  PreludeQuestsScenario.this.bot.shoot(mc, name + "_fixed_targets_in_progress");
               }
            }

            if ("s2d".equals(tracker.step()) && "moving_target".equals(counter.unit()) && counter.goal() == 3) {
               this.swingText = tracker.text();
               this.swingZero = this.swingZero | counter.count() == 0;
               if (this.lastSwing != counter.count()) {
                  PreludeQuestsScenario.this.bot
                     .log(name + " swinging faces " + this.lastSwing + " -> " + counter.count() + " on world tick " + mc.level.getGameTime());
                  this.lastSwing = counter.count();
               }

               if (!this.swingHit && countDrawn && counter.count() > 0) {
                  this.swingHit = true;
                  PreludeQuestsScenario.this.bot.shoot(mc, name + "_swinging_targets_in_progress");
               }
            }
         }
      }

      void report(String id) {
         PreludeQuestsScenario.this.bot.result(id + "_fixed_bank_controls_ran", this.testedWall, "Checked the yard guide and occlusion in the actual M4 bank");
         PreludeQuestsScenario.this.bot
            .result(id + "_fixed_tracker", this.fixedZero && this.fixedHit, "Fixed targets 0/5 to first hit: " + this.fixedZero + "/" + this.fixedHit);
         PreludeQuestsScenario.this.bot
            .result(id + "_swing_tracker", this.swingZero && this.swingHit, "Swinging targets 0/3 to first hit: " + this.swingZero + "/" + this.swingHit);
      }
   }

   private final class YardBriefing {
      private final Set<String> read;
      private int dialogueTicks;
      private int journalTicks;
      private String expectedJournal;

      private YardBriefing() {
         Objects.requireNonNull(PreludeQuestsScenario.this);
         super();
         this.read = new HashSet<>();
         this.expectedJournal = "";
      }

      boolean observe(Minecraft mc) throws Exception {
         QuestDialoguePayload box = QuestClientModel.dialogue();
         if (box != null
            && "lily".equals(box.npc())
            && !this.read.contains(box.text())
            && (
               box.text().equals("blockclover.prelude.dlg.m4_lily.n2." + PreludeQuestsScenario.this.book)
                  || box.text().equals("blockclover.prelude.dlg.m4_lily.n3")
            )) {
            if (QuestUiQa.drawnDialogueTop(box.token()) < 0 || ++this.dialogueTicks < 35) {
               return true;
            }

            this.dialogueTicks = 0;
            this.read.add(box.text());
            PreludeQuestsScenario.this.bot.log("Lily spoke " + box.text() + " — " + I18n.get(box.text(), new Object[0]));
            PreludeQuestsScenario.this.bot
               .shoot(mc, PreludeQuestsScenario.this.book + (box.text().endsWith(".n3") ? "_lily_three_swinging" : "_lily_fixed_briefing"));
         }

         QuestView.TrackerView tracker = QuestClientModel.view().tracker();
         if (tracker != null
            && "prelude/m4".equals(tracker.quest())
            && tracker.counter() != null
            && ("s2c".equals(tracker.step()) || "s2d".equals(tracker.step()))) {
            String key = "blockclover.prelude.q.m4." + tracker.step() + "." + PreludeQuestsScenario.this.book;
            boolean hit = tracker.counter().count() > 0;
            String review = key + (hit ? "_hit" : "_start");
            String count = tracker.counter().count() + "/" + tracker.counter().goal();
            if (this.read.contains(review)) {
               return false;
            } else if (++this.journalTicks > 140) {
               PreludeQuestsScenario.this.bot
                  .result(
                     tracker.step() + "_journal_presented",
                     false,
                     "Expected " + key + "; received " + tracker.text() + "; journal open: " + (mc.gui.screen() instanceof QuestJournalScreen)
                  );
               this.read.add(review);
               this.expectedJournal = "";
               this.journalTicks = 0;
               return false;
            } else {
               String keycap = ((Component)KeyMapping.createNameSupplier("key.blockclover.battle_slot_1").get()).getString();
               String text = I18n.get(key, new Object[0]).replace("{key.blockclover.battle_slot_1}", keycap);
               if (mc.gui.screen() instanceof QuestJournalScreen journal) {
                  if (journal.displayedObjective().isEmpty()) {
                     return true;
                  } else {
                     PreludeQuestsScenario.this.bot
                        .result(
                           tracker.step() + "_journal_presented",
                           review.equals(this.expectedJournal)
                              && text.equals(journal.displayedObjective())
                              && journal.displayedObjectiveKeys().contains(keycap)
                              && count.equals(journal.displayedObjectiveCount()),
                           journal.displayedObjective()
                              + " (binding: "
                              + journal.displayedObjectiveKeys()
                              + ", count: "
                              + journal.displayedObjectiveCount()
                              + ")"
                        );
                     String yard = I18n.get("blockclover.prelude.q.m4." + tracker.step() + ".where", new Object[0]);
                     QuestWaypointPayload pin = QuestClientModel.waypoint();
                     PreludeQuestsScenario.this.bot
                        .result(
                           tracker.step() + "_journal_points_to_firing_yard",
                           journal.displayedDestination().equals(yard) && pin.shown() && "blockclover.prelude.place.yard".equals(pin.placeName()),
                           "Journal: " + journal.displayedDestination() + ", waypoint: " + pin.placeName()
                        );
                     PreludeQuestsScenario.this.bot
                        .shoot(mc, PreludeQuestsScenario.this.book + "_" + tracker.step() + (hit ? "_journal_in_progress" : "_journal"));
                     this.read.add(review);
                     this.expectedJournal = "";
                     this.journalTicks = 0;
                     ClientAudit.Script.tapKey(mc, 74);
                     return true;
                  }
               } else if (mc.gui.screen() != null || box != null) {
                  return false;
               } else if (key.equals(tracker.text())
                  && QuestUiQa.trackerLines().contains(text)
                  && !QuestUiQa.trackerCounterLines().stream().noneMatch(line -> line.contains(count))) {
                  if (this.expectedJournal.isEmpty()) {
                     PreludeQuestsScenario.this.bot
                        .result(tracker.step() + "_hud_presented", QuestUiQa.trackerObjectiveKeys().contains(keycap), key + " — " + text);
                     PreludeQuestsScenario.this.bot.shoot(mc, PreludeQuestsScenario.this.book + "_" + tracker.step() + (hit ? "_hud_in_progress" : "_hud"));
                     this.expectedJournal = review;
                     ClientAudit.Script.tapKey(mc, 74);
                  }

                  return true;
               } else {
                  return true;
               }
            }
         } else {
            return false;
         }
      }

      void report() {
         PreludeQuestsScenario.this.bot
            .result(
               "lily_explained_both_target_rounds",
               this.read.contains("blockclover.prelude.dlg.m4_lily.n2." + PreludeQuestsScenario.this.book)
                  && this.read.contains("blockclover.prelude.dlg.m4_lily.n3"),
               String.join(", ", this.read)
            );

         for (String stage : List.of("s2c", "s2d")) {
            String key = "blockclover.prelude.q.m4." + stage + "." + PreludeQuestsScenario.this.book;
            PreludeQuestsScenario.this.bot
               .result(stage + "_journal_zero_and_live_count", this.read.contains(key + "_start") && this.read.contains(key + "_hit"), key);
         }
      }
   }
}
