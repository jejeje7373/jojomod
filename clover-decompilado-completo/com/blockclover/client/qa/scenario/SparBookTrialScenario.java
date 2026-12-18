package com.blockclover.client.qa.scenario;

import com.blockclover.ceremony.CeremonyProgress;
import com.blockclover.ceremony.CloverCeremony;
import com.blockclover.client.audio.CloverCombatMusic;
import com.blockclover.client.audio.CloverSceneMusic;
import com.blockclover.client.combat.BossBars;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.combat.Combat;
import com.blockclover.combat.FighterKits;
import com.blockclover.combat.FighterPhase;
import com.blockclover.encounter.FightGroups;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverModeService;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.UnlockMarks;
import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestRules;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.quest.site.SiteGround;
import com.blockclover.quest.site.Spars;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.skill.CloverSkills;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.Stat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.PrimaryLevelData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.EntityTickEvent.Post;
import net.neoforged.neoforge.event.tick.EntityTickEvent.Pre;
import org.jspecify.annotations.Nullable;

public final class SparBookTrialScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final long PER_FIGHT_CAP_SECONDS = 300L;
   private static final int TRIAL_ATTEMPTS = 4;
   private static final long RETRY_TRIAL_SECONDS = 1070L;
   private static final List<String> ALL_BOOKS = List.of("asta", "yuno", "noelle", "magna", "mimosa", "sekke", "heath", "lotus", "mars", "luck", "revchi");
   private final List<String> books;
   private final List<String> skillNodes;
   private final String variant;
   @Nullable
   private SparBookTrialScenario.PhaseHealthProbe phaseProbe;
   @Nullable
   private FightMotionCapture trialFilm;
   private boolean guardFrame;
   private boolean hallFrame;

   public SparBookTrialScenario() {
      this(null, null);
   }

   public SparBookTrialScenario(@Nullable String defaultBook, @Nullable String defaultVariant) {
      this.books = resolveBooks(defaultBook);
      this.skillNodes = parseCsv(System.getProperty("blockclover.qa.node", ""));
      String v = System.getProperty("blockclover.qa.variant", "");
      this.variant = (v != null && !v.isBlank() ? v : (defaultVariant == null ? "final_trial" : defaultVariant)).trim().toLowerCase(Locale.ROOT);
   }

   private static List<String> resolveBooks(@Nullable String defaultBook) {
      String multi = System.getProperty("blockclover.qa.books", "").trim();
      if (!multi.isEmpty()) {
         return "all".equalsIgnoreCase(multi) ? ALL_BOOKS : parseCsv(multi);
      } else {
         String single = System.getProperty("blockclover.qa.book", "").trim();
         String chosen = single.isEmpty() ? (defaultBook == null ? "noelle" : defaultBook) : single;
         return "all".equalsIgnoreCase(chosen) ? ALL_BOOKS : List.of(chosen.toLowerCase(Locale.ROOT));
      }
   }

   private static List<String> parseCsv(@Nullable String raw) {
      return raw != null && !raw.isBlank() ? Arrays.stream(raw.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList() : List.of();
   }

   @Override
   public String description() {
      return "Staged Hage spar check for books=" + this.books + ", variant=" + this.variant + (this.skillNodes.isEmpty() ? "" : ", nodes=" + this.skillNodes);
   }

   @Override
   public long timeoutSeconds() {
      int fightsPerBook = "all".equals(this.variant) ? 3 : 1;
      return Math.max(420L, this.books.size() * fightsPerBook * (this.fightCapSeconds() + 45L));
   }

   private long fightCapSeconds() {
      return "final_trial_retries".equals(this.variant) ? 1070L : 300L;
   }

   @Override
   public void build(ClientAudit.Script script) {
      JuneFightPlayer fighter = new JuneFightPlayer(script);
      if ("final_trial_retries".equals(this.variant)) {
         this.phaseProbe = new SparBookTrialScenario.PhaseHealthProbe(script);
      }

      script.waitFor("alive", ANY, 0.0F, 30.0F, mc -> {
         if (mc.player == null) {
            return false;
         } else {
            if (mc.gui.screen() instanceof DeathScreen) {
               mc.player.respawn();
            } else if (mc.gui.screen() instanceof QuestMonthScreen && mc.player.tickCount % 40 == 0) {
               ClientAudit.Script.press(mc, 257);
            }

            return mc.player.isAlive() && mc.gui.screen() == null;
         }
      });
      script.action(
         "prepare_world",
         ANY,
         1.0F,
         (mc, s) -> {
            mc.options.setCameraType(CameraType.FIRST_PERSON);

            for (String c : List.of(
               "gamerule spawn_mobs false",
               "gamerule advance_time false",
               "weather clear",
               "difficulty normal",
               "clear @a",
               "clover stats race @a human commoner",
               "clover stats grimoire @a none",
               "clover stats resetpoints @a"
            )) {
               ClientAudit.Script.runCommand(mc, c);
            }

            HageQa.personalHour(mc, 10);
            HageQa.onServer(mc, p -> {
               ((PrimaryLevelData)p.level().getServer().getWorldData()).setAllowCommands(false);
               p.setGameMode(GameType.SURVIVAL);
               p.getFoodData().setFoodLevel(20);
               return null;
            });
         }
      );

      for (String bookId : this.books) {
         if ("all".equals(this.variant) || "aug_asta".equals(this.variant)) {
            this.runSpar(script, fighter, bookId, bookId + "_aug_spar_s2_asta", "prelude/aug_spar", "s2", "square", 8, p -> {
               QuestQa.month(p, "august");
               QuestQa.start(p, "prelude/aug_spar");
               QuestQa.step(p, "prelude/aug_spar");
            });
         }

         if ("all".equals(this.variant) || "aug_yuno".equals(this.variant) || "aug_yuno_trace".equals(this.variant)) {
            this.runSpar(script, fighter, bookId, bookId + "_aug_spar_s4_yuno", "prelude/aug_spar", "s4", "square", 8, p -> {
               QuestQa.month(p, "august");
               QuestQa.start(p, "prelude/aug_spar");
               QuestQa.step(p, "prelude/aug_spar");
               QuestQa.step(p, "prelude/aug_spar");
               QuestQa.step(p, "prelude/aug_spar");
            });
         }

         if ("all".equals(this.variant)
            || "final_trial".equals(this.variant)
            || "final_trial_retries".equals(this.variant)
            || "final_trial_boundary".equals(this.variant)
            || "final_trial_guard".equals(this.variant)) {
            this.runSpar(script, fighter, bookId, bookId + "_sep_final_trial_bout", "prelude/sep_final_trial", "bout", "skull", 9, p -> {
               QuestQa.month(p, "september");
               QuestQa.start(p, "prelude/sep_final_trial");
               QuestQa.step(p, "prelude/sep_final_trial");
               QuestQa.step(p, "prelude/sep_final_trial");
            });
         }
      }

      script.action("cleanup", ANY, 0.3F, (mc, s) -> {
         if (BattleMode.on()) {
            KeyMapping.click(BattleMode.KEY.getKey());
         }

         HageQa.onServer(mc, p -> {
            ((PrimaryLevelData)p.level().getServer().getWorldData()).setAllowCommands(true);
            p.setGameMode(GameType.CREATIVE);
            return p.teleportTo(p.level().getServer().overworld(), 0.5, -60.0, 0.5, Set.of(), 0.0F, 0.0F, true);
         });
      });
      script.done(ANY, 1.0F);
   }

   private void runSpar(
      final ClientAudit.Script script,
      JuneFightPlayer fighter,
      String bookId,
      final String tag,
      String questId,
      String stepId,
      String place,
      int level,
      Consumer<ServerPlayer> stage
   ) {
      final class Tracker {
         long startMs;
         long firstBoutMs;
         long lastLogMs;
         long boutStartTick;
         long boutStartMs;
         long lastObservationTick;
         long rangeTick;
         long samples;
         long withinMelee;
         long withinCross;
         long withinGarden;
         long observedBoutTicks;
         long exitTick;
         int boutsStarted;
         int boutsWon;
         int boutsLost;
         int lastCount;
         boolean rivalActive;
         boolean timedOut;
         boolean sparDeath;
         Vec3 ring;
         boolean activeBanditChecked;
         boolean restBanditChecked;
         double lastBoutMana;
         double maxMana;
         double minBoutMana;
         float rivalMaxHp;
         float rivalLowestHp;
         float lastBoutHp;
         float boutLowestRivalHp;
         double boutStartMana;
         double boutLowestMana;
         List<String> unlockedPages;
         List<String> activeNodes;

         Tracker() {
            Objects.requireNonNull(SparBookTrialScenario.this);
            super();
            this.rangeTick = -1L;
            this.minBoutMana = Double.MAX_VALUE;
            this.rivalLowestHp = Float.MAX_VALUE;
            this.unlockedPages = List.of();
            this.activeNodes = List.of();
         }

         void logBout(String outcome, long endTick, long endMs) {
            this.observedBoutTicks = this.observedBoutTicks + (endTick - this.boutStartTick);
            script.log(
               String.format(
                  Locale.ROOT,
                  "BOOK_SPAR_BOUT %s try=%d outcome=%s ticks=%d gameSeconds=%.2f wallSeconds=%.2f rivalLowestHp=%.1f/%.1f lastPlayerHp=%.1f manaStart=%.1f manaMin=%.1f manaLast=%.1f/%.1f",
                  tag,
                  this.boutsStarted,
                  outcome,
                  endTick - this.boutStartTick,
                  (endTick - this.boutStartTick) / 20.0,
                  (endMs - this.boutStartMs) / 1000.0,
                  this.boutLowestRivalHp,
                  this.rivalMaxHp,
                  this.lastBoutHp,
                  this.boutStartMana,
                  this.boutLowestMana,
                  this.lastBoutMana,
                  this.maxMana
               )
            );
         }
      }

      Tracker tr = new Tracker();
      boolean captureGuardOnly = "final_trial_guard".equals(this.variant);
      boolean measureRetries = "final_trial_retries".equals(this.variant) || captureGuardOnly;
      boolean augustYuno = "prelude/aug_spar".equals(questId) && "s4".equals(stepId);
      boolean useSparPages = measureRetries || augustYuno && Set.of("lotus", "heath", "mimosa").contains(bookId);
      YunoSparTrace spacing = "aug_yuno_trace".equals(this.variant) ? new YunoSparTrace() : null;
      boolean filmBook = measureRetries && bookId.equals(System.getenv("CLOVER_QA_TRIAL_FILM"));

      class GuardCapture {
         long opened;
         long closed;

         GuardCapture() {
            Objects.requireNonNull(SparBookTrialScenario.this);
            super();
            this.opened = -1L;
            this.closed = -1L;
         }
      }

      script.action(
         "stage_" + tag,
         ANY,
         0.5F,
         (mc, s) -> {
            PreludeBot.release(mc);
            HageQa.personalHour(mc, 10);
            HageQa.onServer(
               mc,
               p -> {
                  Combat.forgetKits(p);
                  if (CloverModeService.active(p.getUUID())) {
                     CloverModeService.keyToggle(p);
                  }

                  p.getInventory().clearContent();
                  runServerCommand(p, "clover stats race " + p.getScoreboardName() + " human commoner");
                  runServerCommand(p, "clover stats grimoire " + p.getScoreboardName() + " none");
                  runServerCommand(p, "clover stats resetpoints " + p.getScoreboardName());
                  runServerCommand(p, "clover skill reset " + p.getScoreboardName());
                  if (!QuestQa.reset(p)) {
                     throw new IllegalStateException("Cannot reset quest save");
                  } else {
                     CloverGrimoires.Book edition = CloverGrimoires.book(bookId);
                     if (edition == null) {
                        throw new IllegalArgumentException("Unknown grimoire book id: " + bookId);
                     } else {
                        CloverPlayerGrimoire.bind(p, edition);
                        p.getInventory().setSelectedSlot(0);
                        p.setItemInHand(InteractionHand.MAIN_HAND, CloverPlayerGrimoire.stack(edition));
                        int leaves = "asta".equals(bookId) ? 5 : ("yuno".equals(bookId) ? 4 : 3);
                        CloverCeremony.qaRestore(p, new CeremonyProgress(1, true, leaves, true));
                        stage.accept(p);
                        QuestData.Step cur = QuestService.currentStep(p, questId);
                        if (cur != null && stepId.equals(cur.id)) {
                           setStoryLevel(p, level);
                           CloverPages.refresh(p);
                           UnlockMarks marks = (UnlockMarks)p.getData(CloverAttachments.UNLOCK_MARKS);
                           if (!marks.pending().isEmpty()) {
                              p.setData(CloverAttachments.UNLOCK_MARKS, new UnlockMarks(marks.books(), marks.known(), marks.fresh(), List.of()));
                              CloverPages.refresh(p);
                           }

                           List<String> active = new ArrayList<>();

                           for (String nodeId : this.skillNodes) {
                              runServerCommand(p, "clover skill learn " + nodeId + " " + p.getScoreboardName());
                              if (CloverSkills.of(p).active(nodeId)) {
                                 active.add(nodeId);
                              } else {
                                 HageQa.result(
                                    s,
                                    tag + "_skill_node_" + nodeId,
                                    false,
                                    "Requested skill node '" + nodeId + "' did not activate for " + bookId + " at Lv " + level
                                 );
                              }
                           }

                           tr.activeNodes = active;
                           if (measureRetries || augustYuno) {
                              Set<String> serverNodes = CloverSkills.of(p).nodes();
                              HageQa.result(
                                 s,
                                 tag + "_skill_build",
                                 serverNodes.equals(Set.copyOf(this.skillNodes)),
                                 "Requested " + this.skillNodes + ", server active " + serverNodes
                              );
                              tr.activeNodes = serverNodes.stream().sorted().toList();
                           }

                           CloverMana.fillFresh(p);
                           p.setGameMode(GameType.SURVIVAL);
                           p.setHealth(p.getMaxHealth());
                           p.getFoodData().setFoodLevel(20);
                           String site = augustYuno ? cur.place : place;
                           QuestQa.goTo(p, site);
                           tr.ring = SiteGround.place(p.level(), site);
                           fighter.start(p, questId);
                           tr.startMs = System.currentTimeMillis();
                           tr.lastLogMs = tr.startMs;
                           tr.maxMana = CloverMana.max(p);
                           tr.lastBoutMana = CloverMana.current(p);
                           tr.lastBoutHp = p.getHealth();
                           tr.lastCount = countOf(p, questId);
                           tr.unlockedPages = edition.moves().stream().map(CloverGrimoires.Move::id).filter(id -> CloverPages.unlocked(p, id)).toList();
                           s.log(
                              String.format(
                                 Locale.ROOT,
                                 "BOOK_SPAR_STAGE %s book=%s Lv=%d hp=%.1f mana=%.1f pages=%s nodes=%s",
                                 tag,
                                 bookId,
                                 CloverStats.stats(p).level(),
                                 p.getMaxHealth(),
                                 tr.maxMana,
                                 tr.unlockedPages,
                                 tr.activeNodes
                              )
                           );
                           return null;
                        } else {
                           throw new IllegalStateException("Expected " + questId + "/" + stepId + ", got " + cur);
                        }
                     }
                  }
               }
            );
         }
      );
      if ("final_trial_boundary".equals(this.variant)) {
         script.waitFor("admit_to_trial", ANY, 0.2F, 45.0F, mc -> server(mc, p -> Spars.rival(p) != null));
         script.action("verify_bandit_boundary", ANY, 0.0F, (mc, s) -> HageQa.onServer(mc, p -> {
            probeBandit(s, tag + "_bandit_active", p, true);
            p.teleportTo(tr.ring.x - 18.0, tr.ring.y, tr.ring.z + 5.0);
            p.teleportTo(p.getX() + 40.0, p.getY(), p.getZ());
            probeBandit(s, tag + "_relative_offset_still_on_floor", p, true);
            leaveTrialFloor(s, tag, p);
            return null;
         }));
      } else {
         GuardCapture guard = new GuardCapture();
         script.waitFor(
            "fight_" + tag,
            ANY,
            0.2F,
            (int)this.fightCapSeconds() + 30,
            mc -> {
               long nowMs = System.currentTimeMillis();
               if (nowMs - tr.startMs > this.fightCapSeconds() * 1000L) {
                  tr.timedOut = true;
                  if ((measureRetries || augustYuno) && tr.rivalActive) {
                     tr.logBout("unfinished", tr.lastObservationTick, nowMs);
                  }

                  fighter.releaseTrialKeys();
                  PreludeBot.release(mc);
                  return true;
               } else if (tr.sparDeath && mc.player != null && mc.gui.screen() instanceof DeathScreen) {
                  fighter.releaseTrialKeys();
                  PreludeBot.release(mc);
                  mc.player.respawn();
                  return false;
               } else {
                  JuneFightPlayer.Frame[] frameOut = new JuneFightPlayer.Frame[1];
                  boolean stepDone = server(
                     mc,
                     p -> {
                        if (p.isDeadOrDying()) {
                           if (tr.sparDeath) {
                              return false;
                           } else {
                              if (tr.rivalActive) {
                                 tr.logBout("death", p.level().getGameTime(), nowMs);
                              }

                              if (tr.rivalActive && sparDeathReset(script, tag, p, questId, stepId)) {
                                 tr.rivalActive = false;
                                 tr.boutsLost++;
                                 tr.lastCount = 0;
                                 tr.sparDeath = true;
                                 if (this.phaseProbe != null) {
                                    this.phaseProbe.end(false);
                                 }

                                 return measureRetries && tr.boutsLost >= 4;
                              } else {
                                 reportUnexpectedDeath(script, tag, p);
                                 return true;
                              }
                           }
                        } else {
                           if (tr.sparDeath) {
                              tr.sparDeath = false;
                              QuestQa.step(p, questId);
                              CloverMana.fillFresh(p);
                              QuestData.Step back = QuestService.currentStep(p, questId);
                              QuestQa.goTo(p, augustYuno && back != null ? back.place : place);
                              fighter.start(p, questId);
                           }

                           QuestData.Step cur = QuestService.currentStep(p, questId);
                           int count = countOf(p, questId);
                           Mob rival = Spars.rival(p);
                           boolean finished = cur == null || !stepId.equals(cur.id);
                           tr.lastObservationTick = p.level().getGameTime();
                           if (rival != null) {
                              if (augustYuno && tr.rangeTick != tr.lastObservationTick) {
                                 tr.rangeTick = tr.lastObservationTick;
                                 double range = p.distanceTo(rival);
                                 tr.samples++;
                                 if (range < 3.25) {
                                    tr.withinMelee++;
                                 }

                                 if (range <= 6.0) {
                                    tr.withinCross++;
                                 }

                                 if (range <= 8.0) {
                                    tr.withinGarden++;
                                 }
                              }

                              if (measureRetries && "mimosa".equals(bookId) && !tr.activeBanditChecked) {
                                 probeBandit(script, tag + "_bandit_active", p, true);
                                 tr.activeBanditChecked = true;
                              }

                              if (!tr.rivalActive) {
                                 tr.rivalActive = true;
                                 tr.boutsStarted++;
                                 if (tr.firstBoutMs == 0L) {
                                    tr.firstBoutMs = nowMs;
                                 }

                                 tr.boutStartTick = tr.lastObservationTick;
                                 tr.boutStartMs = nowMs;
                                 tr.boutLowestRivalHp = rival.getHealth();
                                 tr.boutStartMana = CloverMana.current(p);
                                 tr.boutLowestMana = tr.boutStartMana;
                                 if (augustYuno) {
                                    script.log(
                                       String.format(
                                          Locale.ROOT,
                                          "BOOK_SPAR_ADMIT %s try=%d actor=%s rivalHp=%.1f/%.1f",
                                          tag,
                                          tr.boutsStarted,
                                          rival.getUUID(),
                                          rival.getHealth(),
                                          rival.getMaxHealth()
                                       )
                                    );
                                 }

                                 if (this.phaseProbe != null) {
                                    this.phaseProbe.begin(p, rival, tag, tr.boutsStarted);
                                 }
                              }

                              tr.rivalMaxHp = Math.max(tr.rivalMaxHp, rival.getMaxHealth());
                              tr.rivalLowestHp = Math.min(tr.rivalLowestHp, rival.getHealth());
                              tr.lastBoutMana = CloverMana.current(p);
                              tr.boutLowestMana = Math.min(tr.boutLowestMana, tr.lastBoutMana);
                              tr.boutLowestRivalHp = Math.min(tr.boutLowestRivalHp, rival.getHealth());
                              tr.minBoutMana = Math.min(tr.minBoutMana, tr.lastBoutMana);
                              tr.lastBoutHp = p.getHealth();
                              if (nowMs - tr.lastLogMs >= 10000L) {
                                 tr.lastLogMs = nowMs;
                                 script.log(
                                    String.format(
                                       Locale.ROOT,
                                       "BOOK_SPAR_TICK %s bout=%d won=%d lost=%d rivalHp=%.1f/%.1f playerHp=%.1f/%.1f mana=%.1f/%.1f dist=%.1f",
                                       tag,
                                       tr.boutsStarted,
                                       tr.boutsWon,
                                       tr.boutsLost,
                                       rival.getHealth(),
                                       rival.getMaxHealth(),
                                       p.getHealth(),
                                       p.getMaxHealth(),
                                       tr.lastBoutMana,
                                       tr.maxMana,
                                       p.distanceTo(rival)
                                    )
                                 );
                              }

                              frameOut[0] = fighter.observe(p, List.of(rival));
                              if (spacing != null) {
                                 spacing.sample(p, rival, tr.ring, frameOut[0].warning(), tr.boutsStarted);
                              }
                           } else {
                              if (tr.rivalActive) {
                                 tr.rivalActive = false;
                                 boolean won = measureRetries ? cur != null && "verdict".equals(cur.id) : finished || count > tr.lastCount;
                                 if (this.phaseProbe != null) {
                                    this.phaseProbe.end(won);
                                 }

                                 if (won) {
                                    tr.boutsWon++;
                                 } else {
                                    tr.boutsLost++;
                                 }

                                 if (measureRetries || augustYuno) {
                                    tr.logBout(won ? "won" : "lost", tr.lastObservationTick, nowMs);
                                 }

                                 tr.lastCount = count;
                              }

                              if (measureRetries
                                 && "mimosa".equals(bookId)
                                 && !finished
                                 && tr.boutsLost > 0
                                 && !tr.restBanditChecked
                                 && tr.ring != null
                                 && p.position().distanceToSqr(tr.ring) <= 196.0) {
                                 probeBandit(script, tag + "_bandit_retry", p, true);
                                 tr.restBanditChecked = true;
                              }

                              frameOut[0] = fighter.observe(p, List.of());
                           }

                           return finished || measureRetries && tr.boutsLost >= 4;
                        }
                     }
                  );
                  if (measureRetries && frameOut[0] != null && mc.level != null) {
                     List<Integer> ids = frameOut[0].ids();
                     if (filmBook && tr.boutsStarted == 1 && tr.rivalActive && this.trialFilm == null) {
                        this.trialFilm = new FightMotionCapture(script, 8);
                        this.trialFilm.start(bookId + "_trial_first_bout");
                     }

                     if (filmBook && this.trialFilm != null && (!tr.rivalActive || stepDone)) {
                        this.trialFilm.stop();
                     }

                     if (captureGuardOnly) {
                        for (BossBars.Shown plate : BossBars.shown()) {
                           if (ids.contains(plate.entity()) && mc.level.getEntity(plate.entity()) instanceof Mob examiner) {
                              boolean open = plate.guardOpen();
                              long now = mc.level.getGameTime();
                              if (open && guard.opened < 0L || !open && guard.opened >= 0L) {
                                 String state = open ? "open" : "closed";
                                 script.captureFrame(mc, "guard_" + state);
                                 script.log(
                                    "KNIGHT_GUARD_PLATE state="
                                       + state
                                       + " name="
                                       + plate.name()
                                       + " tick="
                                       + now
                                       + " entity="
                                       + plate.entity()
                                       + " x="
                                       + plate.x()
                                       + " y="
                                       + plate.y()
                                       + " width="
                                       + plate.width()
                                       + " height="
                                       + plate.height()
                                       + " pose="
                                       + examiner.getPose()
                                 );
                                 if (!open) {
                                    guard.closed = now;
                                    fighter.releaseTrialKeys();
                                    PreludeBot.release(mc);
                                    return true;
                                 }

                                 guard.opened = now;
                              }
                           }
                        }
                     }

                     if (!this.guardFrame || !this.hallFrame) {
                        for (BossBars.Shown platex : BossBars.shown()) {
                           if (ids.contains(platex.entity()) && mc.level.getEntity(platex.entity()) instanceof Mob examinerx) {
                              if (!this.guardFrame && platex.guardOpen()) {
                                 this.guardFrame = true;
                                 script.captureFrame(mc, "knight_guard_open");
                                 script.log(
                                    "KNIGHT_GUARD_FRAME book="
                                       + bookId
                                       + " tick="
                                       + mc.level.getGameTime()
                                       + " plate="
                                       + platex.name()
                                       + " pose="
                                       + examinerx.getPose()
                                 );
                              }

                              FighterPhase phase = FighterPhase.of(examinerx);
                              if (!this.hallFrame
                                 && phase != null
                                 && phase.index() == 2
                                 && phase.arena() != null
                                 && mc.level.getGameTime() >= phase.arena().from() + 30L) {
                                 this.hallFrame = true;
                                 script.captureFrame(mc, "knight_enraged_hall");
                                 CloverSceneMusic layer = CloverCombatMusic.sound("layer");
                                 script.log(
                                    "KNIGHT_HALL_FRAME book="
                                       + bookId
                                       + " tick="
                                       + mc.level.getGameTime()
                                       + " swords="
                                       + phase.arena().swords()
                                       + " dim="
                                       + phase.arena().dim()
                                       + " layerGain="
                                       + (layer == null ? 0.0F : layer.gain())
                                 );
                              }
                           }
                        }
                     }
                  }

                  if (stepDone) {
                     fighter.releaseTrialKeys();
                     PreludeBot.release(mc);
                     return true;
                  } else {
                     if (frameOut[0] != null) {
                        boolean returning = tr.ring != null
                           && mc.player != null
                           && (
                              frameOut[0].ids().isEmpty()
                                 ? (measureRetries || augustYuno) && tr.ring.distanceToSqr(mc.player.position()) > 169.0
                                 : measureRetries && tr.ring.distanceToSqr(mc.player.position()) > 484.0
                           );
                        if (returning) {
                           fighter.releaseTrialKeys();
                           PreludeBot.release(mc);
                           PreludeBot.look(mc, tr.ring.add(0.0, 1.4, 0.0));
                           mc.options.keyUp.setDown(true);
                           mc.options.keySprint.setDown(true);
                           mc.options.keyJump.setDown(mc.player.horizontalCollision);
                        } else if (useSparPages) {
                           fighter.trialControls(mc, frameOut[0]);
                        } else {
                           fighter.controls(mc, frameOut[0], false);
                        }

                        if (spacing != null) {
                           spacing.keys(script, mc, returning);
                        }
                     }

                     return false;
                  }
               }
            }
         );
         if (captureGuardOnly) {
            script.action(
               "verify_guard_capture",
               ANY,
               0.2F,
               (mc, s) -> {
                  HageQa.result(
                     s,
                     "owned_guard_presentation",
                     guard.opened >= 0L && guard.closed > guard.opened && tr.rivalActive,
                     "Opened at tick " + guard.opened + ", closed at " + guard.closed + ", still fighting " + tr.rivalActive
                  );
                  HageQa.onServer(mc, p -> {
                     fighter.finish(p);
                     return null;
                  });
               }
            );
         } else {
            if (filmBook) {
               script.action("stop_trial_film", ANY, 0.0F, (mc, s) -> {
                  if (this.trialFilm != null) {
                     this.trialFilm.stop();
                  }
               });
               script.waitFor("flush_trial_film", ANY, 0.0F, 20.0F, mc -> this.trialFilm == null || this.trialFilm.flushed());
               script.action("save_trial_film", ANY, 0.0F, (mc, s) -> {
                  if (this.trialFilm != null) {
                     this.trialFilm.save();
                     this.trialFilm.close();
                     this.trialFilm = null;
                  }
               });
            }

            script.action(
               "report_" + tag,
               ANY,
               0.2F,
               (mc, s) -> HageQa.onServer(
                  mc,
                  p -> {
                     if (this.phaseProbe != null) {
                        this.phaseProbe.end(false);
                     }

                     fighter.finish(p);
                     QuestData.Step cur = QuestService.currentStep(p, questId);
                     boolean won = !tr.timedOut
                        && (measureRetries ? cur != null && "verdict".equals(cur.id) && tr.boutsWon == 1 : cur == null || !stepId.equals(cur.id));
                     if (augustYuno) {
                        QuestState state = QuestService.state(p);
                        boolean questDone = state != null && QuestRules.isDone(state, questId);
                        won &= tr.boutsWon >= 2 && questDone;
                        s.log(
                           "BOOK_SPAR_RANGE "
                              + tag
                              + " samples="
                              + tr.samples
                              + " melee="
                              + tr.withinMelee
                              + " cross="
                              + tr.withinCross
                              + " garden="
                              + tr.withinGarden
                              + " activeTicks="
                              + tr.observedBoutTicks
                              + " questDone="
                              + questDone
                        );
                     }

                     long elapsedSec = Math.max(0L, (System.currentTimeMillis() - (tr.firstBoutMs > 0L ? tr.firstBoutMs : tr.startMs)) / 1000L);
                     String summary = String.format(
                        Locale.ROOT,
                        "book=%s won=%s time=%ds boutsStarted=%d boutsWon=%d boutsLost=%d manaLeft=%.1f/%.1f minMana=%.1f hpLeft=%.1f rivalLowestHp=%.1f/%.1f pages=%s nodes=%s",
                        bookId,
                        won,
                        elapsedSec,
                        tr.boutsStarted,
                        tr.boutsWon,
                        tr.boutsLost,
                        tr.lastBoutMana,
                        tr.maxMana,
                        tr.minBoutMana == Double.MAX_VALUE ? tr.lastBoutMana : tr.minBoutMana,
                        tr.lastBoutHp,
                        tr.rivalLowestHp == Float.MAX_VALUE ? -1.0F : tr.rivalLowestHp,
                        tr.rivalMaxHp,
                        tr.unlockedPages,
                        tr.activeNodes
                     );
                     s.log("BOOK_SPAR_SUMMARY " + tag + " " + summary);
                     HageQa.result(s, tag + "_won", won, summary);
                     if (augustYuno) {
                        HageQa.result(
                           s,
                           tag + "_within_target",
                           won && tr.boutsLost <= 3 && tr.observedBoutTicks <= 4800L,
                           "wins=" + tr.boutsWon + " losses=" + tr.boutsLost + " activeTicks=" + tr.observedBoutTicks
                        );
                     }

                     if (augustYuno) {
                        if (!QuestQa.goTo(p, "church_door")) {
                           throw new IllegalStateException("Cannot leave the sparring ring");
                        }

                        tr.exitTick = p.level().getGameTime();
                     } else if (measureRetries && "mimosa".equals(bookId) && !p.isDeadOrDying()) {
                        leaveTrialFloor(s, tag, p);
                     } else {
                        p.teleportTo(p.getX() + 40.0, p.getY(), p.getZ());
                     }

                     return null;
                  }
               )
            );
            if (augustYuno) {
               script.waitFor(
                  "leave_ring_" + tag,
                  ANY,
                  0.0F,
                  8.0F,
                  mc -> server(
                     mc,
                     p -> p.level().getGameTime() - tr.exitTick >= 10L
                        && tr.ring != null
                        && p.position().distanceToSqr(tr.ring) > 1024.0
                        && Spars.rival(p) == null
                  )
               );
            }
         }
      }
   }

   @Override
   public void cleanup(Minecraft mc) {
      if (this.trialFilm != null) {
         this.trialFilm.close();
         this.trialFilm = null;
      }

      if (this.phaseProbe != null) {
         this.phaseProbe.close();
         this.phaseProbe = null;
      }
   }

   private static boolean sparDeathReset(ClientAudit.Script script, String tag, ServerPlayer p, String questId, String stepId) {
      QuestData.Step cur = QuestService.currentStep(p, questId);
      int count = countOf(p, questId);
      boolean reset = cur != null && !stepId.equals(cur.id) && "talk".equals(cur.type) && count == 0 && Spars.rival(p) == null;
      HageQa.result(
         script,
         tag + "_loss_kills_and_resets",
         reset,
         "step "
            + stepId
            + " -> "
            + (cur == null ? null : cur.id)
            + " ("
            + (cur == null ? null : cur.type)
            + ") count="
            + count
            + " rivalYielded="
            + (Spars.rival(p) == null)
      );
      return reset;
   }

   private static void reportUnexpectedDeath(ClientAudit.Script script, String tag, ServerPlayer player) {
      LivingEntity killer = player.getLastHurtByMob();
      HageQa.result(
         script,
         tag + "_no_unexpected_death",
         false,
         "Real death at " + player.position() + ", last attacker=" + (killer == null ? "unknown" : killer.getUUID() + "/" + Combat.kitOf(killer))
      );
   }

   private static void leaveTrialFloor(ClientAudit.Script script, String tag, ServerPlayer player) {
      if (!QuestQa.goTo(player, "square")) {
         throw new IllegalStateException("Could not return to Hage square");
      } else {
         probeBandit(script, tag + "_bandit_after_departure", player, false);
      }
   }

   private static void probeBandit(ClientAudit.Script script, String tag, ServerPlayer player, boolean protectedFloor) {
      Mob bandit = FighterKits.spawn(player.level(), "bandit", player.position().add(0.0, 0.0, 2.0), 180.0F, player.getUUID());
      if (bandit == null) {
         throw new IllegalStateException("Could not stage the trial boundary probe");
      } else {
         try {
            if (!FighterKits.attach(bandit, "bandit", 5, player.getUUID(), "", null, false)) {
               throw new IllegalStateException("Could not attach the bandit probe's kit");
            }

            boolean allowed = FightGroups.canInteract(bandit, player);
            boolean selected = FighterKits.engage(bandit, player);
            float before = player.getHealth();
            boolean damaged = protectedFloor && player.hurtServer(player.level(), bandit.damageSources().mobAttack(bandit), 1.0F);
            Vec3 ring = SiteGround.place(player.level(), "skull");
            boolean excluded = Spars.trialExcludes(player, bandit);
            HageQa.result(
               script,
               tag,
               excluded == protectedFloor && allowed != protectedFloor && selected != protectedFloor && !damaged && player.getHealth() == before,
               "position="
                  + player.position()
                  + ", ring="
                  + ring
                  + ", distance="
                  + (ring == null ? "unknown" : ring.distanceTo(player.position()))
                  + ", excluded="
                  + excluded
                  + ", interaction="
                  + allowed
                  + ", targeted="
                  + selected
                  + ", damage accepted="
                  + (protectedFloor ? damaged : "untested")
                  + ", health="
                  + before
                  + " -> "
                  + player.getHealth()
            );
         } finally {
            bandit.discard();
         }
      }
   }

   private static void setStoryLevel(ServerPlayer p, int targetLevel) {
      CloverStats.setLevel(p, targetLevel);
      int unspent = CloverStats.stats(p).unspent(CloverStats.table());
      if (unspent > 0) {
         int body = (unspent + 1) / 2;
         int power = unspent - body;
         if (body > 0) {
            CloverStats.train(p, Stat.BODY, body);
         }

         if (power > 0) {
            CloverStats.train(p, Stat.POWER, power);
         }
      }
   }

   private static void runServerCommand(ServerPlayer p, String command) {
      MinecraftServer server = p.level().getServer();
      server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), command);
   }

   private static int countOf(ServerPlayer p, String questId) {
      QuestState st = QuestService.state(p);
      if (st == null) {
         return 0;
      } else {
         QuestState.Progress q = st.quests.get(questId);
         return q == null ? 0 : q.count;
      }
   }

   private static <T> T server(Minecraft mc, Function<ServerPlayer, T> work) {
      try {
         return HageQa.onServer(mc, work);
      } catch (Exception var3) {
         throw new IllegalStateException(var3);
      }
   }

   private static final class PhaseHealthProbe {
      private final ClientAudit.Script script;
      private final Consumer<Pre> pre = this::before;
      private final Consumer<Post> post = this::after;
      @Nullable
      private Mob knight;
      private ServerPlayer player;
      private String attempt;
      private int previousPhase;
      private int observed;
      private float hpBefore;

      PhaseHealthProbe(ClientAudit.Script script) {
         this.script = script;
         NeoForge.EVENT_BUS.addListener(Pre.class, this.pre);
         NeoForge.EVENT_BUS.addListener(Post.class, this.post);
      }

      void begin(ServerPlayer player, Mob knight, String tag, int bout) {
         this.player = player;
         this.knight = knight;
         this.attempt = tag + "_try_" + bout;
         this.observed = 0;
      }

      private int phase() {
         FighterPhase phase = FighterPhase.of(this.knight);
         return phase == null ? 0 : phase.index();
      }

      private void before(Pre event) {
         if (event.getEntity() == this.knight) {
            this.previousPhase = this.phase();
            this.hpBefore = this.player.getHealth();
         }
      }

      private void after(Post event) {
         if (event.getEntity() == this.knight) {
            int next = this.phase();
            if (next > this.previousPhase) {
               this.observed++;
               float after = this.player.getHealth();
               double expected = Math.min((double)this.player.getMaxHealth(), this.hpBefore + this.player.getMaxHealth() * 0.35);
               HageQa.result(
                  this.script,
                  this.attempt + "_phase_" + (next + 1) + "_hp",
                  next == this.previousPhase + 1 && Math.abs(after - expected) < 0.01,
                  String.format(
                     Locale.ROOT,
                     "server tick=%d healthBefore=%.3f healthAfter=%.3f maxHealth=%.3f expected=%.3f",
                     this.player.level().getGameTime(),
                     this.hpBefore,
                     after,
                     this.player.getMaxHealth(),
                     expected
                  )
               );
            }
         }
      }

      void end(boolean won) {
         if (won) {
            HageQa.result(this.script, this.attempt + "_both_phase_heals", this.observed == 2, "observed=" + this.observed);
         }

         this.knight = null;
      }

      void close() {
         this.knight = null;
         NeoForge.EVENT_BUS.unregister(this.pre);
         NeoForge.EVENT_BUS.unregister(this.post);
      }
   }
}
