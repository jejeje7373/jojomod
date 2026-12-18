package com.blockclover.client.qa.scenario;

import com.blockclover.ceremony.CeremonyProgress;
import com.blockclover.ceremony.CloverCeremony;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.combat.Combat;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverModeService;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.UnlockMarks;
import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.quest.site.SiteGround;
import com.blockclover.quest.site.Spars;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.Stat;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.PrimaryLevelData;
import net.minecraft.world.phys.Vec3;

public final class RevchiAstaSparScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final long CAP_SECONDS = 600L;
   private static final String BOOK_ID = "revchi";
   private static final String QUEST_ID = "prelude/aug_spar";
   private static final String STEP_ID = "s2";
   private static final String TAG = "revchi_aug_spar_s2_asta_600";

   @Override
   public String description() {
      return "Revchi vs August Asta (600s cap, zero skill nodes, ring-return enabled)";
   }

   @Override
   public long timeoutSeconds() {
      return 690L;
   }

   @Override
   public void build(final ClientAudit.Script script) {
      JuneFightPlayer fighter = new JuneFightPlayer(script);

      final class Tracker {
         long startMs;
         long firstBoutMs;
         long lastLogMs;
         long boutStartTick;
         long boutStartMs;
         long lastObservationTick;
         int boutsStarted;
         int boutsWon;
         int boutsLost;
         int ringReturns;
         int lastCount;
         boolean rivalActive;
         boolean timedOut;
         boolean sparDeath;
         Vec3 ring;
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

         Tracker() {
            Objects.requireNonNull(RevchiAstaSparScenario.this);
            super();
            this.minBoutMana = Double.MAX_VALUE;
            this.rivalLowestHp = Float.MAX_VALUE;
            this.unlockedPages = List.of();
         }

         void logBout(String outcome, long endTick, long endMs, double distFromRing) {
            script.log(
               String.format(
                  Locale.ROOT,
                  "BOOK_SPAR_BOUT %s try=%d outcome=%s ticks=%d gameSeconds=%.2f wallSeconds=%.2f rivalLowestHp=%.1f/%.1f lastPlayerHp=%.1f manaStart=%.1f manaMin=%.1f manaLast=%.1f/%.1f distFromRing=%.1f",
                  "revchi_aug_spar_s2_asta_600",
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
                  this.maxMana,
                  distFromRing
               )
            );
         }
      }

      Tracker tr = new Tracker();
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
      script.action(
         "stage_revchi_aug_spar_s2_asta_600",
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
                     CloverGrimoires.Book edition = CloverGrimoires.book("revchi");
                     if (edition == null) {
                        throw new IllegalArgumentException("Unknown grimoire book id: revchi");
                     } else {
                        CloverPlayerGrimoire.bind(p, edition);
                        p.getInventory().setSelectedSlot(0);
                        p.setItemInHand(InteractionHand.MAIN_HAND, CloverPlayerGrimoire.stack(edition));
                        CloverCeremony.qaRestore(p, new CeremonyProgress(1, true, 3, true));
                        QuestQa.month(p, "august");
                        QuestQa.start(p, "prelude/aug_spar");
                        QuestQa.step(p, "prelude/aug_spar");
                        QuestData.Step cur = QuestService.currentStep(p, "prelude/aug_spar");
                        if (cur != null && "s2".equals(cur.id)) {
                           setStoryLevel(p, 8);
                           CloverPages.refresh(p);
                           UnlockMarks marks = (UnlockMarks)p.getData(CloverAttachments.UNLOCK_MARKS);
                           if (!marks.pending().isEmpty()) {
                              p.setData(CloverAttachments.UNLOCK_MARKS, new UnlockMarks(marks.books(), marks.known(), marks.fresh(), List.of()));
                              CloverPages.refresh(p);
                           }

                           CloverMana.fillFresh(p);
                           p.setGameMode(GameType.SURVIVAL);
                           p.setHealth(p.getMaxHealth());
                           p.getFoodData().setFoodLevel(20);
                           QuestQa.goTo(p, "square");
                           tr.ring = SiteGround.place(p.level(), "square");
                           fighter.start(p, "prelude/aug_spar");
                           tr.startMs = System.currentTimeMillis();
                           tr.lastLogMs = tr.startMs;
                           tr.maxMana = CloverMana.max(p);
                           tr.lastBoutMana = CloverMana.current(p);
                           tr.lastBoutHp = p.getHealth();
                           tr.lastCount = countOf(p, "prelude/aug_spar");
                           tr.unlockedPages = edition.moves().stream().map(CloverGrimoires.Move::id).filter(id -> CloverPages.unlocked(p, id)).toList();
                           s.log(
                              String.format(
                                 Locale.ROOT,
                                 "BOOK_SPAR_STAGE %s book=%s Lv=%d hp=%.1f mana=%.1f pages=%s nodes=[]",
                                 "revchi_aug_spar_s2_asta_600",
                                 "revchi",
                                 CloverStats.stats(p).level(),
                                 p.getMaxHealth(),
                                 tr.maxMana,
                                 tr.unlockedPages
                              )
                           );
                           return null;
                        } else {
                           throw new IllegalStateException("Expected prelude/aug_spar/s2, got " + cur);
                        }
                     }
                  }
               }
            );
         }
      );
      script.waitFor(
         "fight_revchi_aug_spar_s2_asta_600",
         ANY,
         0.2F,
         630.0F,
         mc -> {
            long nowMs = System.currentTimeMillis();
            if (nowMs - tr.startMs > 600000L) {
               tr.timedOut = true;
               if (tr.rivalActive) {
                  tr.logBout("unfinished", tr.lastObservationTick, nowMs, -1.0);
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
                           QuestData.Step back = QuestService.currentStep(p, "prelude/aug_spar");
                           int backCount = countOf(p, "prelude/aug_spar");
                           boolean reset = tr.rivalActive && back != null && "s1".equals(back.id) && backCount == 0 && Spars.rival(p) == null;
                           HageQa.result(
                              script,
                              "revchi_aug_spar_s2_asta_600_loss_kills_and_resets",
                              reset,
                              "death at "
                                 + p.position()
                                 + ", step "
                                 + (back == null ? null : back.id)
                                 + " count "
                                 + backCount
                                 + ", rival active before "
                                 + tr.rivalActive
                           );
                           if (!reset) {
                              return true;
                           } else {
                              tr.logBout("death", p.level().getGameTime(), nowMs, tr.ring == null ? 0.0 : tr.ring.distanceTo(p.position()));
                              tr.rivalActive = false;
                              tr.boutsLost++;
                              tr.lastCount = 0;
                              tr.sparDeath = true;
                              return false;
                           }
                        }
                     } else {
                        if (tr.sparDeath) {
                           tr.sparDeath = false;
                           QuestQa.step(p, "prelude/aug_spar");
                           CloverMana.fillFresh(p);
                           QuestQa.goTo(p, "square");
                           fighter.start(p, "prelude/aug_spar");
                        }

                        QuestData.Step cur = QuestService.currentStep(p, "prelude/aug_spar");
                        int count = countOf(p, "prelude/aug_spar");
                        Mob rival = Spars.rival(p);
                        boolean finished = cur == null || !"s2".equals(cur.id);
                        tr.lastObservationTick = p.level().getGameTime();
                        double distFromRing = tr.ring == null ? 0.0 : tr.ring.distanceTo(p.position());
                        if (rival != null) {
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
                                    "BOOK_SPAR_TICK %s bout=%d won=%d lost=%d rivalHp=%.1f/%.1f playerHp=%.1f/%.1f mana=%.1f/%.1f dist=%.1f ringDist=%.1f",
                                    "revchi_aug_spar_s2_asta_600",
                                    tr.boutsStarted,
                                    tr.boutsWon,
                                    tr.boutsLost,
                                    rival.getHealth(),
                                    rival.getMaxHealth(),
                                    p.getHealth(),
                                    p.getMaxHealth(),
                                    tr.lastBoutMana,
                                    tr.maxMana,
                                    p.distanceTo(rival),
                                    distFromRing
                                 )
                              );
                           }

                           frameOut[0] = fighter.observe(p, List.of(rival));
                        } else {
                           if (tr.rivalActive) {
                              tr.rivalActive = false;
                              boolean won = finished || count > tr.lastCount;
                              if (won) {
                                 tr.boutsWon++;
                              } else {
                                 tr.boutsLost++;
                              }

                              String outcome = won ? "won" : (distFromRing > 26.0 ? "ring_exit" : "lost");
                              tr.logBout(outcome, tr.lastObservationTick, nowMs, distFromRing);
                              tr.lastCount = count;
                           }

                           frameOut[0] = fighter.observe(p, List.of());
                        }

                        return finished;
                     }
                  }
               );
               if (stepDone) {
                  fighter.releaseTrialKeys();
                  PreludeBot.release(mc);
                  return true;
               } else {
                  if (frameOut[0] != null) {
                     if (tr.ring == null
                        || mc.player == null
                        || (
                           frameOut[0].ids().isEmpty()
                              ? !(tr.ring.distanceToSqr(mc.player.position()) > 169.0)
                              : !(tr.ring.distanceToSqr(mc.player.position()) > 484.0)
                        )) {
                        fighter.controls(mc, frameOut[0], false);
                     } else {
                        tr.ringReturns++;
                        fighter.releaseTrialKeys();
                        PreludeBot.release(mc);
                        PreludeBot.look(mc, tr.ring.add(0.0, 1.4, 0.0));
                        mc.options.keyUp.setDown(true);
                        mc.options.keySprint.setDown(true);
                        mc.options.keyJump.setDown(mc.player.horizontalCollision);
                     }
                  }

                  return false;
               }
            }
         }
      );
      script.action(
         "report_revchi_aug_spar_s2_asta_600",
         ANY,
         0.2F,
         (mc, s) -> HageQa.onServer(
            mc,
            p -> {
               fighter.finish(p);
               QuestData.Step cur = QuestService.currentStep(p, "prelude/aug_spar");
               boolean won = !tr.timedOut && (cur == null || !"s2".equals(cur.id));
               long elapsedSec = Math.max(0L, (System.currentTimeMillis() - (tr.firstBoutMs > 0L ? tr.firstBoutMs : tr.startMs)) / 1000L);
               String summary = String.format(
                  Locale.ROOT,
                  "book=%s won=%s time=%ds boutsStarted=%d boutsWon=%d boutsLost=%d ringReturns=%d manaLeft=%.1f/%.1f minMana=%.1f hpLeft=%.1f rivalLowestHp=%.1f/%.1f pages=%s nodes=[]",
                  "revchi",
                  won,
                  elapsedSec,
                  tr.boutsStarted,
                  tr.boutsWon,
                  tr.boutsLost,
                  tr.ringReturns,
                  tr.lastBoutMana,
                  tr.maxMana,
                  tr.minBoutMana == Double.MAX_VALUE ? tr.lastBoutMana : tr.minBoutMana,
                  tr.lastBoutHp,
                  tr.rivalLowestHp == Float.MAX_VALUE ? -1.0F : tr.rivalLowestHp,
                  tr.rivalMaxHp,
                  tr.unlockedPages
               );
               s.log("BOOK_SPAR_SUMMARY revchi_aug_spar_s2_asta_600 " + summary);
               HageQa.result(s, "revchi_aug_spar_s2_asta_600_won", won, summary);
               p.teleportTo(p.getX() + 40.0, p.getY(), p.getZ());
               return null;
            }
         )
      );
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
}
