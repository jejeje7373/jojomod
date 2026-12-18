package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.client.quest.QuestJournalScreen;
import com.blockclover.client.quest.QuestUiQa;
import com.blockclover.combat.Combat;
import com.blockclover.combat.FighterClaim;
import com.blockclover.combat.ai.McBrain;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.npc.CloverFighter;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestDialoguePayload;
import com.blockclover.quest.QuestLoader;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestReplyPayload;
import com.blockclover.quest.QuestRules;
import com.blockclover.quest.QuestSave;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.quest.QuestView;
import com.blockclover.quest.StoryClock;
import com.blockclover.quest.site.DrillProp;
import com.blockclover.quest.site.Encounters;
import com.blockclover.quest.site.Errands;
import com.blockclover.quest.site.HageFieldEncounters;
import com.blockclover.quest.site.SiteGround;
import com.blockclover.quest.site.Spars;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.Stat;
import com.blockclover.worldgen.HageWorld;
import com.google.gson.JsonObject;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

public final class HageSeasonScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final String PRE = "prelude/";
   private static final String TRIAL = "prelude/sep_final_trial";
   private static final String SENDOFF = "prelude/sep_sendoff";
   private static final String POUCH = "prelude/jul_pouch";
   private static final String POCKET = "hollo_pouch";
   private final String month;
   private final boolean guidanceEdges;
   private ClientAudit.Script audit;
   private JuneFightPlayer fighter;
   private final Set<String> visited = new HashSet<>();
   private final Map<UUID, String> encountered = new HashMap<>();
   private final int[] aim = new int[]{0};
   private int lastInput = -80;
   private int lastReply = -1;
   private int replyIndex;
   private long xpAtReport;
   private long paidXp;
   private UUID firstRival;
   private float minimumHp;
   private float initialHp;
   private boolean initialLoss;
   private boolean fought;
   private boolean pickup;
   private boolean pickedFromOutside;
   private boolean respawnPending;
   private int dayBeforeReadiness;

   public HageSeasonScenario(String month) {
      this(month, false);
   }

   public HageSeasonScenario(String month, boolean guidanceEdges) {
      this.month = month;
      this.guidanceEdges = guidanceEdges;
   }

   @Override
   public String description() {
      return "Hage " + this.month + " combat from native journal to normal quest hand-in";
   }

   @Override
   public long timeoutSeconds() {
      return 860L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      this.audit = s;
      s.waitFor("living_integrated_player", ANY, 0.0F, 80.0F, mc -> {
         if (mc.player != null && mc.player.isDeadOrDying()) {
            mc.player.respawn();
            return false;
         } else {
            RoadQuestScenario.closeChapterCards(mc);
            return mc.player != null && mc.getSingleplayerServer() != null && mc.gui.screen() == null;
         }
      });
      s.action("load_prior_story_and_equipped_book", ANY, 0.0F, (mc, log) -> {
         this.fighter = new JuneFightPlayer(log);
         HageQa.onServer(mc, p -> {
            this.stage(p);
            return null;
         });
      });
      if (this.guidanceEdges) {
         this.guidanceEdges(s);
         s.done(ANY, 0.15F);
      } else {
         String q = this.month;
         switch (q) {
            case "may":
               this.playQuest(s, "prelude/may_first_to_yield", "After the Opening", "asta", "return");
               this.playQuest(s, "prelude/may_west_fence", "Wolves at the West Fence", "farmer", "return");
               break;
            case "june":
               this.playQuest(s, "prelude/jun_tower_road", "Clear the Tower Road", "merchant", "report");
               break;
            case "july":
               this.playQuest(s, "prelude/jul_pouch", "Bring the Pouch Back", "hollo", "report");
               break;
            case "september":
               this.playQuest(s, "prelude/sep_final_trial", "One Last Trial", "drouot", "verdict");
               break;
            default:
               throw new IllegalArgumentException(this.month);
         }

         if (this.month.equals("september") || this.month.equals("july")) {
            reopen(s, "handed_in");
            q = this.month.equals("september") ? "prelude/sep_final_trial" : "prelude/jul_pouch";
            s.waitFor(
               "rejoined_owner_keeps_one_reward_and_next_objective",
               ANY,
               0.2F,
               60.0F,
               mc -> mc.player != null
                  && mc.level != null
                  && server(
                     mc,
                     p -> QuestRules.isDone(QuestService.state(p), q)
                        && QuestService.state(p).quests.get(q).completions == 1
                        && QuestService.state(p).xpEarned == this.paidXp
                  )
                  && (!q.equals("prelude/sep_final_trial") || "orsi".equals(QuestClientModel.waypoint().npc()))
            );
            if (q.equals("prelude/sep_final_trial")) {
               s.waitFor("father_orsi_receives_the_player_for_sendoff", ANY, 0.2F, 95.0F, mc -> this.drive(mc, "prelude/sep_sendoff", "s2"));
               s.capture("sendoff_after_orsis_invitation", GAME, 0.25F);
            }
         }

         if (this.month.equals("july")) {
            s.waitFor(
               "second_live_fight_listed_after_hand_in",
               GAME,
               0.3F,
               20.0F,
               mc -> QuestClientModel.view()
                  .waiting()
                  .stream()
                  .anyMatch(e -> Set.of("prelude/er_tusks", "prelude/er_pelts", "prelude/jul_ridge_pack", "prelude/jul_yuno_practice").contains(e.id()))
            );
            s.action("open_remaining_offers", GAME, 0.1F, (mc, log) -> ClientAudit.Script.tapKey(mc, 74));
            s.capture("journal_remaining_fight", QuestJournalScreen.class, 0.4F);
            s.key("close_remaining_offers", QuestJournalScreen.class, 0.1F, 74);
         }

         s.done(ANY, 0.15F);
      }
   }

   private void stage(ServerPlayer p) {
      p.setData(CloverQuests.QUEST_SAVE, QuestSave.EMPTY);
      QuestQa.load(p, null);
      HageQa.pastTower(p);
      QuestQa.goTo(p, "orphanage");
      p.setGameMode(GameType.SURVIVAL);
      MinecraftServer srv = p.level().getServer();
      srv.getCommands().performPrefixedCommand(srv.createCommandSourceStack().withSuppressedOutput(), "difficulty normal");
      int clock = this.month.equals("september") ? 11600 : 8000;
      QuestQa.setStoryTime(p, 1, clock);
      p.level().getGameRules().set(GameRules.ADVANCE_TIME, this.month.equals("may") || this.month.equals("september"), srv);
      p.level().getGameRules().set(GameRules.NATURAL_HEALTH_REGENERATION, true, srv);
      p.level().getGameRules().set(GameRules.SPAWN_MOBS, false, srv);
      p.removeAllEffects();
      p.setAbsorptionAmount(0.0F);
      CloverStats.setRace(p, "human", "commoner");
      int level = this.month.equals("september") ? 9 : (this.month.equals("july") ? 8 : 7);
      CloverStats.setLevel(p, level);
      CloverStats.resetPoints(p);
      int points = CloverStats.stats(p).unspent(CloverStats.table());
      CloverStats.train(p, Stat.BODY, points / 3);
      CloverStats.train(p, Stat.POWER, points / 3);
      CloverStats.train(p, Stat.CONTROL, points - 2 * (points / 3));
      CloverGrimoires.Book edition = CloverGrimoires.book(this.month.equals("september") ? "yuno" : "asta");
      CloverPlayerGrimoire.bind(p, edition);
      p.setItemInHand(InteractionHand.MAIN_HAND, CloverPlayerGrimoire.stack(edition));
      if (!QuestQa.month(p, this.month)) {
         throw new IllegalStateException("Missing " + this.month);
      } else {
         String old = this.month;

         String prerequisite = switch (old) {
            case "may" -> "may_mark";
            case "june" -> "jun_grow";
            case "july" -> "jul_wolves";
            default -> "sep_inspect";
         };
         if (!QuestQa.complete(p, "prelude/" + prerequisite)) {
            throw new IllegalStateException("Missing " + prerequisite);
         } else {
            JsonObject old = QuestService.state(p).toJson();
            int oldSchema = !this.month.equals("may") && !this.month.equals("june") ? 5 : 6;
            old.addProperty("schema", oldSchema);
            JsonObject quests = old.getAsJsonObject("quests");
            if (oldSchema == 5) {
               for (String id : List.of(
                  "may_first_to_yield", "may_west_fence", "jun_tower_road", "jul_pouch", "aug_lane_watch", "sep_gate_patrol", "sep_final_trial"
               )) {
                  quests.remove("prelude/" + id);
               }
            }

            if (this.month.equals("september")) {
               JsonObject legacySendoff = new JsonObject();
               legacySendoff.addProperty("status", "active");
               legacySendoff.addProperty("step", 0);
               legacySendoff.addProperty("stepDay", old.get("day").getAsInt());
               quests.add("prelude/sep_sendoff", legacySendoff);
               old.addProperty("tracked", "prelude/sep_sendoff");
            }

            long before = old.get("xpEarned").getAsLong();
            QuestQa.load(p, old.toString());
            QuestState state = QuestService.state(p);
            HageQa.result(
               this.audit,
               "released_save_restored_without_extra_pay",
               state.xpEarned == before && QuestRules.isDone(state, "prelude/" + prerequisite),
               "old schema " + oldSchema + ", new schema " + state.schema + ", completed " + prerequisite + ", xp " + before + "/" + state.xpEarned
            );
            CloverPages.refresh(p);
            CloverMana.fill(p);
            p.setHealth(p.getMaxHealth());
            p.getFoodData().setFoodLevel(20);
            p.getFoodData().setSaturation(5.0F);
            this.audit
               .log(
                  "SEASON_LOAD "
                     + this.month
                     + " level="
                     + CloverStats.stats(p).level()
                     + " HP="
                     + p.getHealth()
                     + " book="
                     + edition.id()
                     + " unlocked="
                     + edition.moves().stream().filter(m -> CloverPages.unlocked(p, m.id())).map(CloverGrimoires.Move::id).toList()
               );
         }
      }
   }

   private void playQuest(ClientAudit.Script s, String q, String title, String giver, String report) {
      String part = q.substring("prelude/".length());
      boolean crossMidnight = part.equals("may_west_fence") || part.equals("jun_tower_road");
      if (!q.equals("prelude/sep_final_trial")) {
         s.waitFor(
            part + "_named_offer_in_hud",
            ANY,
            0.2F,
            32.0F,
            mc -> {
               RoadQuestScenario.closeChapterCards(mc);
               QuestView view = QuestClientModel.view();
               List<String> lines = QuestUiQa.trackerLines();
               return view.guidedTraining()
                  && view.mainRest() == null
                  && view.journalWait() == null
                  && view.waiting().stream().anyMatch(e -> q.equals(e.id()))
                  && onlyQuestGuidance(lines)
                  && lines.stream().anyMatch(line -> line.contains(title));
            }
         );
         s.waitFor(part + "_open_j", ANY, 0.15F, 25.0F, mc -> {
            if (mc.gui.screen() instanceof QuestJournalScreen) {
               return true;
            } else {
               RoadQuestScenario.closeChapterCards(mc);
               if (mc.gui.screen() == null && mc.player != null && mc.player.tickCount % 5 == 0) {
                  try {
                     ClientAudit.Script.tapKey(mc, 74);
                  } catch (ReflectiveOperationException var2x) {
                     throw new IllegalStateException(var2x);
                  }
               }

               return false;
            }
         });
         s.waitFor(
            part + "_select_real_journal_offer",
            QuestJournalScreen.class,
            0.1F,
            9.0F,
            mc -> {
               List<String> lines = ((QuestJournalScreen)mc.gui.screen()).waitDetailLines();
               if (lines.size() < 4) {
                  return false;
               } else if (!title.equals(lines.getFirst())) {
                  if (mc.player.tickCount % 6 == 0) {
                     try {
                        ClientAudit.Script.tapKey(mc, 264);
                     } catch (ReflectiveOperationException var4x) {
                        throw new IllegalStateException(var4x);
                     }
                  }

                  return false;
               } else {
                  return ((QuestJournalScreen)mc.gui.screen()).waitInstruction().isEmpty()
                     && onlyQuestGuidance(lines)
                     && Set.of("Track", "Untrack").contains(lines.get(3));
               }
            }
         );
         s.capture(part + "_journal_offer", QuestJournalScreen.class, 0.2F);
         s.action(part + "_follow_from_j", QuestJournalScreen.class, 0.15F, (mc, log) -> {
            if ("Track".equals(((QuestJournalScreen)mc.gui.screen()).waitDetailLines().get(3))) {
               ClientAudit.Script.tapKey(mc, 257);
            }
         });
         s.key(part + "_close_j", QuestJournalScreen.class, 0.25F, 74);
      }

      s.waitFor(
         part + "_tracker_and_world_pin",
         GAME,
         0.15F,
         20.0F,
         mc -> q.equals(this.tracked()) && giver.equals(QuestClientModel.waypoint().npc()) && QuestClientModel.waypoint().shown()
      );
      s.action(part + "_observe_normal_fight", GAME, 0.1F, (mc, log) -> server(mc, p -> {
         this.visited.clear();
         this.encountered.clear();
         this.initialLoss = false;
         this.firstRival = null;
         this.fought = false;
         this.pickup = false;
         this.pickedFromOutside = false;
         this.lastReply = -1;
         this.initialHp = this.minimumHp = p.getHealth();
         this.fighter.start(p, q);
         return null;
      }));
      if (q.equals("prelude/sep_final_trial")) {
         s.waitFor("receive_drouots_trial_brief", ANY, 0.1F, 70.0F, mc -> this.drive(mc, q, "meet"));
         s.waitFor("accept_passing_knights_challenge", ANY, 0.1F, 70.0F, mc -> this.drive(mc, q, "bout"));
         s.waitFor(
            "knight_beats_owner_and_spar_restarts_from_talk",
            ANY,
            0.1F,
            115.0F,
            mc -> {
               if (mc.player != null && mc.gui.screen() instanceof DeathScreen) {
                  if (!this.initialLoss) {
                     this.trialDeath(mc);
                  }

                  mc.player.respawn();
                  this.respawnPending = true;
                  return false;
               } else {
                  if (this.respawnPending && mc.player != null && mc.player.isAlive()) {
                     this.respawnPending = false;
                     server(
                        mc,
                        p -> {
                           QuestLoader.Site skull = QuestLoader.sites().get("skull");
                           double away = skull == null ? Double.NaN : Math.hypot(p.getX() - skull.x(), p.getZ() - skull.z());
                           HageQa.result(
                              this.audit,
                              "trial_respawn_beside_the_skull",
                              p.level().dimension() == HageWorld.LEVEL && away < 24.0,
                              "respawn "
                                 + p.blockPosition()
                                 + " in "
                                 + p.level().dimension().identifier()
                                 + ", "
                                 + Math.round(away)
                                 + " blocks from the skull site"
                           );
                           return null;
                        }
                     );
                  }

                  if (mc.player != null && !mc.player.isDeadOrDying()) {
                     this.drive(mc, q, "verdict");
                     return this.initialLoss && server(mc, p -> Spars.rival(p) != null);
                  } else {
                     return false;
                  }
               }
            }
         );
         s.capture("knight_after_actual_loss_and_retry", GAME, 0.1F);
      }

      if (q.equals("prelude/jul_pouch")) {
         s.waitFor("actually_drive_off_or_defeat_thief", ANY, 0.1F, 200.0F, mc -> this.drive(mc, q, "pouch"));
         s.capture("camp_before_separate_pickup", GAME, 0.1F);
      }

      if (crossMidnight) {
         this.followThroughMidnight(s, q, this.month.equals("may") ? "fight" : "bandit");
      }

      s.waitFor(
         part + "_reach_after_fight",
         ANY,
         0.1F,
         310.0F,
         mc -> {
            if (!q.equals("prelude/sep_final_trial")
               || !this.initialLoss
               || mc.player == null
               || !(mc.gui.screen() instanceof DeathScreen) && !mc.player.isDeadOrDying()) {
               if (this.respawnPending && mc.player != null && mc.player.isAlive()) {
                  this.respawnPending = false;
                  server(
                     mc,
                     p -> {
                        QuestLoader.Site skull = QuestLoader.sites().get("skull");
                        double away = skull == null ? Double.NaN : Math.hypot(p.getX() - skull.x(), p.getZ() - skull.z());
                        HageQa.result(
                           this.audit,
                           "trial_respawn_beside_the_skull",
                           p.level().dimension() == HageWorld.LEVEL && away < 24.0,
                           "respawn "
                              + p.blockPosition()
                              + " in "
                              + p.level().dimension().identifier()
                              + ", "
                              + Math.round(away)
                              + " blocks from the skull site"
                        );
                        return null;
                     }
                  );
               }

               return this.drive(mc, q, report);
            } else {
               if (mc.gui.screen() instanceof DeathScreen) {
                  mc.player.respawn();
                  this.visited.remove("meet");
                  this.visited.remove("bout");
                  this.respawnPending = true;
               }

               return false;
            }
         }
      );
      s.action(
         part + "_check_prerequisites_before_reward",
         ANY,
         0.0F,
         (mc, log) -> server(
            mc,
            p -> {
               this.xpAtReport = QuestService.state(p).xpEarned;
               HageQa.result(
                  this.audit,
                  part + "_fought_owned_roster",
                  this.fought && !this.encountered.isEmpty() && this.everyKit(q),
                  "encountered " + this.encountered + ", minimum owner HP " + this.minimumHp + ", loss " + this.initialLoss
               );
               if (q.equals("prelude/jul_pouch")) {
                  HageQa.result(
                     this.audit,
                     "picked_up_one_pouch",
                     this.pickup && goods(p) == 1 && this.pickedFromOutside,
                     "owned " + goods(p) + ", normal Use from beyond camp radius " + this.pickedFromOutside
                  );
               }

               this.fighter.finish(p);
               return null;
            }
         )
      );
      if (q.equals("prelude/jul_pouch")) {
         s.capture("camp_pouch_picked_up", GAME, 0.1F);
         reopen(s, "before_returning_pouch");
         s.waitFor("same_owner_reopens_with_one_pouch", ANY, 0.3F, 45.0F, mc -> mc.player != null && server(mc, p -> goods(p) == 1 && at(p, q, report)));
      }

      s.waitFor(part + "_normal_giver_turn_in", ANY, 0.0F, 60.0F, mc -> this.drive(mc, q, "done"));
      if (crossMidnight) {
         String next = this.month.equals("may") ? "prelude/jun_grow" : "prelude/jul_wolves";
         s.waitFor(part + "_automatic_main_after_turn_in", ANY, 0.2F, 35.0F, mc -> {
            RoadQuestScenario.closeChapterCards(mc);
            return mc.gui.screen() == null && next.equals(this.tracked()) && QuestClientModel.waypoint().shown() && onlyQuestGuidance(QuestUiQa.trackerLines());
         });
      }

      s.action(part + "_repeat_last_response", GAME, 0.0F, (mc, log) -> {
         if (this.lastReply < 0) {
            throw new IllegalStateException("No actual reward conversation");
         } else {
            this.paidXp = server(mc, p -> QuestService.state(p).xpEarned);
            ClientPacketDistributor.sendToServer(new QuestReplyPayload(this.lastReply, this.replyIndex), new CustomPacketPayload[0]);
         }
      });
      s.waitFor(
         part + "_one_payment_and_next_guide",
         GAME,
         0.5F,
         14.0F,
         mc -> server(
            mc,
            p -> {
               QuestState state = QuestService.state(p);
               return state.quests.get(q).completions == 1
                  && this.paidXp >= this.xpAtReport
                  && state.xpEarned == this.paidXp
                  && (!q.equals("prelude/jul_pouch") || goods(p) == 0)
                  && (!q.equals("prelude/sep_final_trial") || at(p, "prelude/sep_sendoff", "s1") && "orsi".equals(QuestClientModel.waypoint().npc()));
            }
         )
      );
      s.capture(part + "_next_objective", GAME, 0.3F);
   }

   private static boolean at(ServerPlayer p, String q, String id) {
      QuestData.Step step = QuestService.currentStep(p, q);
      return step != null && id.equals(step.id);
   }

   private static boolean onlyQuestGuidance(List<String> lines) {
      if (lines.isEmpty()) {
         return false;
      } else {
         String painted = String.join(" ", lines).toLowerCase(Locale.ROOT);
         return !painted.contains("while you wait")
            && !painted.contains("rest at the orphanage")
            && !painted.contains("in about")
            && !painted.contains("let the days pass");
      }
   }

   private void followThroughMidnight(ClientAudit.Script s, String quest, String fight) {
      s.waitFor("accept_side_before_midnight", ANY, 0.1F, 60.0F, mc -> this.drive(mc, quest, fight));
      s.action("stage_last_seconds_of_personal_day", GAME, 0.2F, (mc, log) -> server(mc, p -> {
         QuestState state = QuestService.state(p);
         this.dayBeforeReadiness = state.day;
         QuestQa.setStoryTime(p, StoryClock.day(p), 17970);
         return null;
      }));
      s.waitFor(
         "midnight_retains_accepted_side_and_pin",
         GAME,
         0.25F,
         25.0F,
         mc -> server(
            mc,
            p -> {
               QuestState state = QuestService.state(p);
               return state.day > this.dayBeforeReadiness
                  && state.month == QuestLoader.data().month(this.month)
                  && state.montage == null
                  && at(p, quest, fight)
                  && quest.equals(this.tracked())
                  && QuestClientModel.waypoint().shown()
                  && onlyQuestGuidance(QuestUiQa.trackerLines());
            }
         )
      );
      s.capture("ready_while_on_side_mission", GAME, 0.3F);
      if (this.month.equals("may")) {
         reopen(s, "pending_main_and_accepted_fight");
         s.waitFor(
            "reopened_owner_keeps_fight_before_main",
            ANY,
            0.3F,
            60.0F,
            mc -> mc.player != null
               && mc.getSingleplayerServer() != null
               && quest.equals(this.tracked())
               && server(mc, p -> this.stateAndStep(p, quest, fight))
         );
      }
   }

   private boolean stateAndStep(ServerPlayer player, String quest, String step) {
      QuestState state = QuestService.state(player);
      return state != null
         && state.month == QuestLoader.data().month(this.month)
         && state.day > this.dayBeforeReadiness
         && state.montage == null
         && at(player, quest, step);
   }

   private void guidanceEdges(ClientAudit.Script s) {
      String spar = "prelude/may_first_to_yield";
      s.waitFor("unaccepted_spar_is_the_direct_guide", ANY, 0.2F, 50.0F, mc -> {
         RoadQuestScenario.closeChapterCards(mc);
         return spar.equals(this.tracked()) && QuestClientModel.waypoint().shown() && "asta".equals(QuestClientModel.waypoint().npc());
      });
      s.action("follow_astas_pin_to_the_square", GAME, 0.15F, (mc, log) -> server(mc, p -> {
         QuestData.Step offer = QuestService.currentStep(p, spar);
         if (offer != null && "asta".equals(offer.npc)) {
            QuestQa.goTo(p, offer.place);
            return null;
         } else {
            throw new IllegalStateException("Asta's offer is missing");
         }
      }));
      s.waitFor("decline_asta_from_his_live_offer", ANY, 0.15F, 60.0F, mc -> {
         if (mc.player == null || mc.gui.screen() != null) {
            return false;
         } else if (server(mc, p -> QuestService.state(p).quests.get(spar).declinedMonth == QuestService.state(p).month)) {
            return true;
         } else {
            QuestDialoguePayload box = QuestClientModel.dialogue();
            if (box == null) {
               JuneEncountersScenario.talkAtGuide(mc, "asta", this.aim);
            } else if ("asta".equals(box.npc()) && !box.replies().isEmpty() && mc.player.tickCount % 4 == 0) {
               Optional<QuestDialoguePayload.Reply> later = box.replies().stream().filter(r -> r.text().endsWith(".later")).findFirst();
               QuestClientModel.reply(later.orElse(box.replies().getFirst()).index());
            }

            return false;
         }
      });
      reopen(s, "declined_offer");
      s.waitFor(
         "rejoin_keeps_the_next_reachable_lead",
         ANY,
         0.2F,
         60.0F,
         mc -> mc.player != null
            && QuestClientModel.view().guidedTraining()
            && !QuestClientModel.view().waiting().isEmpty()
            && QuestClientModel.view().waiting().stream().noneMatch(lead -> spar.equals(lead.id()))
            && this.tracked() != null
            && !spar.equals(this.tracked())
            && QuestClientModel.waypoint().shown()
      );
      s.capture("next_lead_after_declining_and_rejoin", GAME, 0.25F);
      s.action(
         "reopen_a_save_with_no_remaining_side_offers",
         GAME,
         0.2F,
         (mc, log) -> server(
            mc,
            p -> {
               QuestState state = QuestService.state(p);
               JsonObject saved = state.toJson();
               JsonObject receipts = saved.getAsJsonObject("quests");

               for (QuestData.Quest quest : QuestLoader.data().quests) {
                  if (quest.id.startsWith("prelude/")
                     && !quest.kind.equals("main")
                     && (quest.month == null || QuestLoader.data().month(quest.month) <= state.month)) {
                     JsonObject progress = new JsonObject();
                     progress.addProperty("status", "done");
                     progress.addProperty("step", quest.steps.size());
                     progress.addProperty("completions", 1);
                     receipts.add(quest.id, progress);
                  }
               }

               saved.remove("tracked");
               saved.remove("trainingSide");
               saved.addProperty("untracked", false);
               QuestQa.load(p, saved.toString());
               return null;
            }
         )
      );
      s.waitFor(
         "all_side_offers_finished_suggests_exploration",
         GAME,
         0.3F,
         25.0F,
         mc -> {
            QuestView view = QuestClientModel.view();
            return view.waiting().isEmpty()
               && view.mainRest() == null
               && view.journalWait() == null
               && view.tracker() != null
               && "blockclover.quest.guidance.explore".equals(view.tracker().text())
               && !QuestClientModel.waypoint().shown()
               && onlyQuestGuidance(QuestUiQa.trackerLines());
         }
      );
      s.capture("exploration_without_fabricated_quota_or_pin", GAME, 0.2F);
      s.action("last_seconds_of_idle_personal_day", GAME, 0.1F, (mc, log) -> server(mc, p -> {
         QuestQa.setStoryTime(p, StoryClock.day(p), 17970);
         return null;
      }));
      s.waitFor("idle_owner_receives_next_main_at_readiness", ANY, 0.2F, 30.0F, mc -> {
         RoadQuestScenario.closeChapterCards(mc);
         return mc.gui.screen() == null && "prelude/jun_grow".equals(this.tracked()) && QuestClientModel.waypoint().shown();
      });
      s.capture("idle_player_guided_to_june", GAME, 0.2F);
   }

   private boolean everyKit(String q) {
      Set<String> kits = Set.copyOf(this.encountered.values());
      if (!q.equals("prelude/sep_final_trial")) {
         if (q.endsWith("/may_first_to_yield")) {
            return kits.equals(Set.of("hage_may_asta@5"));
         } else if (q.endsWith("/may_west_fence")) {
            return kits.equals(Set.of("wolf@6", "road_wolf@6"));
         } else {
            return q.endsWith("/jun_tower_road") ? kits.equals(Set.of("road_bandit@7/front", "road_bandit@7/caster")) : kits.equals(Set.of("bandit@7"));
         }
      } else {
         return this.initialLoss && kits.equals(Set.of("hage_trial_knight@8"));
      }
   }

   private static int goods(ServerPlayer p) {
      Item item = Errands.item("hollo_pouch");
      return item == null ? 0 : p.getInventory().countItem(item);
   }

   private String tracked() {
      QuestView.TrackerView tr = QuestClientModel.view().tracker();
      return tr == null ? "" : tr.quest();
   }

   private void trialDeath(Minecraft mc) {
      server(
         mc,
         p -> {
            QuestData.Step step = QuestService.currentStep(p, "prelude/sep_final_trial");
            QuestState.Progress progress = QuestService.state(p).quests.get("prelude/sep_final_trial");
            Mob knight = this.firstRival == null ? null : (p.level().getEntity(this.firstRival) instanceof Mob m ? m : null);
            boolean yielded = knight == null || Combat.claimOf(knight).over() || !Combat.claimOf(knight).present();
            HageQa.result(
               this.audit,
               "trial_loss_kills_and_resets_to_meet",
               p.isDeadOrDying() && this.firstRival != null && step != null && "meet".equals(step.id) && progress.count == 0 && !Spars.hasActive(p) && yielded,
               "first "
                  + this.firstRival
                  + ", minimum HP "
                  + this.minimumHp
                  + ", dead="
                  + p.isDeadOrDying()
                  + ", step="
                  + (step == null ? null : step.id)
                  + " count="
                  + progress.count
                  + ", rival yielded="
                  + yielded
            );
            return null;
         }
      );
      this.initialLoss = true;
      this.visited.remove("meet");
      this.visited.remove("bout");
   }

   private boolean drive(Minecraft mc, String q, String goal) {
      RoadQuestScenario.closeChapterCards(mc);
      if (mc.player == null || mc.level == null) {
         return false;
      } else if (mc.player.isDeadOrDying()) {
         throw new IllegalStateException("Owner died unexpectedly on " + q + " " + this.visited);
      } else if (mc.gui.screen() != null) {
         return false;
      } else {
         int tick = mc.player.tickCount;
         if (tick == this.lastInput) {
            return false;
         } else {
            this.lastInput = tick;
            HageSeasonScenario.State snap = server(mc, p -> {
               QuestState state = QuestService.state(p);
               QuestData.Step step = QuestService.currentStep(p, q);
               if (step == null) {
                  return new HageSeasonScenario.State(QuestRules.isDone(state, q) ? "done" : "missing", "", "", null);
               } else if (step.id.equals(goal)) {
                  return new HageSeasonScenario.State(step.id, step.type, step.npc, null);
               } else {
                  if (this.visited.add(step.id)) {
                     if (!step.type.equals("recover")) {
                        QuestQa.goTo(p, step.place);
                     }

                     this.audit.log("SEASON_STEP " + q + "/" + step.id + " " + step.type + " " + step.place + " xp=" + state.xpEarned);
                  }

                  if (!step.type.equals("kill") && !step.type.equals("drill") && !step.type.equals("field_deed")) {
                     return new HageSeasonScenario.State(step.id, step.type, step.npc, null);
                  } else {
                     List<Mob> foes = Encounters.foes(p).stream().filter(LivingEntity::isAlive).toList();
                     Mob rival = Spars.rival(p);
                     if (step.type.equals("drill")) {
                        foes = rival == null ? List.of() : List.of(rival);
                     }

                     if (step.type.equals("field_deed") && step.deed != null) {
                        Mob fieldFoe = HageFieldEncounters.activeFoe(p, step.deed);
                        foes = fieldFoe == null ? List.of() : List.of(fieldFoe);
                     }

                     for (Mob mob : foes) {
                        FighterClaim claim = Combat.claimOf(mob);
                        if (!p.getUUID().equals(claim.owner())) {
                           throw new IllegalStateException("Unexpected other owner's foe in " + q);
                        }

                        String profile = claim.kit() + "@" + claim.level();
                        if (q.endsWith("/jun_tower_road") && mob instanceof CloverFighter nativeFighter && nativeFighter.brain() instanceof McBrain brain) {
                           profile = profile + "/" + brain.kit().role();
                        }

                        if (this.encountered.putIfAbsent(mob.getUUID(), profile) == null) {
                           this.audit.log("SEASON_OPPONENT " + profile + " " + mob.getUUID() + " HP=" + mob.getHealth() + "/" + mob.getMaxHealth());
                        }
                     }

                     if (q.equals("prelude/sep_final_trial") && rival != null && this.firstRival == null) {
                        this.firstRival = rival.getUUID();
                     }

                     this.minimumHp = Math.min(this.minimumHp, p.getHealth());
                     if (!foes.isEmpty() && (!q.equals("prelude/sep_final_trial") || this.initialLoss)) {
                        this.fought = true;
                     }

                     return new HageSeasonScenario.State(step.id, step.type, step.npc, this.fighter.observe(p, foes));
                  }
               }
            });
            if (goal.equals(snap.step)) {
               PreludeBot.release(mc);
               return true;
            } else {
               if (snap.type.equals("talk")) {
                  PreludeBot.release(mc);
                  QuestDialoguePayload box = QuestClientModel.dialogue();
                  if (box == null || box.replies().isEmpty()) {
                     JuneEncountersScenario.talkAtGuide(mc, snap.npc, this.aim);
                  } else if (tick % 5 == 0) {
                     this.lastReply = box.token();
                     this.replyIndex = box.replies().getFirst().index();
                     QuestClientModel.reply(this.replyIndex);
                  }
               } else if (snap.type.equals("recover")) {
                  PreludeBot.release(mc);
                  if (tick % 4 == 0) {
                     this.interactPouch(mc);
                  }
               } else if (snap.foes != null) {
                  this.fighter.controls(mc, snap.foes, q.equals("prelude/sep_final_trial") ? !this.initialLoss : this.minimumHp >= this.initialHp);
               }

               return false;
            }
         }
      }
   }

   private void interactPouch(Minecraft mc) {
      int id = server(
         mc,
         p -> {
            DrillProp propx = p.level()
               .getEntitiesOfClass(
                  DrillProp.class,
                  p.getBoundingBox().inflate(80.0),
                  e -> "hollo_pouch".equals(BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath()) && e.broadcastToPlayer(p)
               )
               .stream()
               .min(Comparator.comparingDouble(e -> p.distanceToSqr(e)))
               .orElse(null);
            if (propx == null) {
               if (p.tickCount % 80 < 5) {
                  BlockClover.LOGGER.info("Hollo QA no camp pouch near {} guide {}", p.position(), QuestClientModel.waypoint());
               }

               return -1;
            } else {
               QuestLoader.Site camp = QuestLoader.sites().get("bandit_camp");
               if (p.distanceTo(propx) > 3.0F || Math.hypot(p.getX() - camp.x(), p.getZ() - camp.z()) <= camp.radius() || p.tickCount % 80 < 5) {
                  double[] offsets = new double[]{0.0, -0.75, 0.75};
                  double x = offsets[Math.floorMod(p.tickCount / 80, offsets.length)];
                  Vec3 near = SiteGround.near(p.level(), propx.position().add(x, 0.0, -2.2), 2);
                  if (near != null && near.distanceToSqr(p.position()) > 0.01) {
                     p.teleportTo(p.level(), near.x, near.y, near.z, Set.of(), p.getYRot(), 0.0F, true);
                  }
               }

               return propx.getId();
            }
         }
      );
      Entity prop = mc.level.getEntity(id);
      if (prop != null) {
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         ShoulderAimScenario.aimAt(mc, prop.getBoundingBox().getCenter(), this.aim);
         if (mc.player.tickCount % 80 < 5) {
            BlockClover.LOGGER.info("Hollo QA pouch {} player {} crosshair {}", new Object[]{prop.position(), mc.player.position(), mc.hitResult});
         }

         if (mc.hitResult instanceof EntityHitResult hit && hit.getEntity() == prop) {
            boolean outside = server(mc, p -> {
               QuestLoader.Site camp = QuestLoader.sites().get("bandit_camp");
               return Math.hypot(p.getX() - camp.x(), p.getZ() - camp.z()) > camp.radius();
            });
            if (outside) {
               KeyMapping.click(mc.options.keyUse.getKey());
               this.pickup = true;
               this.pickedFromOutside = true;
            }
         }
      }
   }

   private static void reopen(ClientAudit.Script s, String tag) {
      s.action("leave_" + tag, ANY, 0.3F, (mc, log) -> {
         PreludeBot.release(mc);
         mc.disconnectFromWorld(Component.empty());
      });
      s.waitFor("world_closed_" + tag, ANY, 0.0F, 50.0F, mc -> mc.level == null && mc.getSingleplayerServer() == null);
      s.action(
         "reopen_" + tag,
         ANY,
         0.3F,
         (mc, log) -> mc.createWorldOpenFlows().openWorld(System.getProperty("blockclover.clientAuditWorld", "CloverQaFlat"), () -> {})
      );
   }

   private static <T> T server(Minecraft mc, Function<ServerPlayer, T> work) {
      try {
         return HageQa.onServer(mc, work);
      } catch (Exception var3) {
         throw new IllegalStateException(var3);
      }
   }

   private record State(String step, String type, String npc, JuneFightPlayer.Frame foes) {
   }
}
