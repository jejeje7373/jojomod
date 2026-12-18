package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.farming.FarmBasket;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.GrimoirePathRules;
import com.blockclover.magic.GrimoireUnlockRules;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestLoader;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestRules;
import com.blockclover.quest.QuestSave;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.quest.site.HageFieldEncounters;
import com.blockclover.quest.site.SiteGround;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverStats;
import com.google.gson.JsonObject;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.commands.arguments.EntityAnchorArgument.Anchor;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec3;

public final class HageFieldAnchorsScenario implements ClientQaScenario {
   private static final Class<?> SCREEN = ClientAudit.AnyScreen.class;
   private static final HageFieldAnchorsScenario.Job[] JOBS = new HageFieldAnchorsScenario.Job[]{
      new HageFieldAnchorsScenario.Job("tower_road", "runner", "lane_start", 24, true, "lane_start", "lookout_fire", "lane_start"),
      new HageFieldAnchorsScenario.Job("bandit_camp", "waybill", "loot_stand", 5, false, "entrance", "trail_ash", "entrance", "loot_stand"),
      new HageFieldAnchorsScenario.Job("f_sv", "prowler", "prowler_spawn", 28, false, "prowler_tracks", "prowler_tracks"),
      new HageFieldAnchorsScenario.Job("rib_edge", "ridge", "escape_point", 5, false, "wolf_den", "wolf_den", "dropped_pack"),
      new HageFieldAnchorsScenario.Job("rib_forest", "den_bobcat", "boss_spawn", 28, false, "boss_entry", "boss_entry", "boss_cairn"),
      new HageFieldAnchorsScenario.Job("skull", "matriarch", "boar_boss", 32, true, "wallow", "wallow")
   };
   private String baseline;
   private CloverPlayerGrimoire savedBooks;
   private long arrival;

   @Override
   public String description() {
      return "Verify released schema-9 Hage landmarks, field receipts, live encounter spawns, Wave 2 fixes, roster handoffs, and schema-7/8 migration";
   }

   @Override
   public long timeoutSeconds() {
      return 360L;
   }

   @Override
   public void build(ClientAudit.Script script) {
      script.waitFor("world_loaded", SCREEN, 0.0F, 80.0F, mc -> {
         RoadQuestScenario.closeChapterCards(mc);
         return mc.player != null && mc.level != null && mc.getSingleplayerServer() != null && mc.gui.screen() == null;
      });
      script.action(
         "released_schema_nine_data",
         SCREEN,
         0.0F,
         (mc, log) -> HageQa.onServer(
            mc,
            player -> {
               QuestData data = QuestLoader.data();
               if (data != null && data.schema == 9 && step(JOBS[4]) != null) {
                  boolean retiredGone = data.quest("prelude/may_chores") == null && data.quest("prelude/jun_festival") == null;
                  boolean targetsOnlyInM4 = data.quests
                     .stream()
                     .flatMap(
                        q -> q.steps
                           .stream()
                           .filter(s -> "drill".equals(s.type) && List.of("cast_targets", "cast_range", "moving_target").contains(s.drill))
                           .map(s -> q.id)
                     )
                     .allMatch("prelude/m4"::equals);
                  boolean m4HasTargets = data.quest("prelude/m4")
                     .steps
                     .stream()
                     .filter(s -> "drill".equals(s.type))
                     .map(s -> s.drill)
                     .collect(Collectors.toSet())
                     .containsAll(List.of("cast_targets", "moving_target"));
                  boolean noLogCarry = data.quest("prelude/m4").steps.stream().noneMatch(s -> "log_carry".equals(s.drill));
                  boolean aprDirectToOverlook = "overlook".equals(data.quest("prelude/apr_water").steps.getFirst().id)
                     && data.quest("prelude/apr_water").steps.stream().anyMatch(s -> "fight".equals(s.id) && "kill".equals(s.type) && "skull".equals(s.place));
                  boolean noRetreatOrEarlyYield = data.quest("prelude/may_west_fence").steps.stream().allMatch(s -> s.retreatHealth == 0.0)
                     && data.quest("prelude/jul_pouch").steps.stream().allMatch(s -> s.retreatHealth == 0.0)
                     && data.quest("prelude/sep_final_trial").steps.stream().allMatch(s -> s.yieldHealth == 0.0);
                  HageQa.result(
                     log,
                     "released_schema_nine_roster",
                     data.schema == 12 && retiredGone && targetsOnlyInM4 && m4HasTargets && noLogCarry && aprDirectToOverlook && noRetreatOrEarlyYield,
                     "schema="
                        + data.schema
                        + " retiredGone="
                        + retiredGone
                        + " targetsOnlyInM4="
                        + targetsOnlyInM4
                        + " m4HasTargets="
                        + m4HasTargets
                        + " noLogCarry="
                        + noLogCarry
                        + " aprDirect="
                        + aprDirectToOverlook
                        + " combatFloors="
                        + noRetreatOrEarlyYield
                  );
                  player.setGameMode(GameType.SURVIVAL);
                  this.savedBooks = (CloverPlayerGrimoire)player.getData(CloverAttachments.BOUND_GRIMOIRES);
                  player.setData(CloverAttachments.BOUND_GRIMOIRES, CloverPlayerGrimoire.NONE);
                  ServerLevel hage = HageQa.hage(player);
                  hage.getGameRules().set(GameRules.SPAWN_MOBS, false, hage.getServer());
                  QuestQa.goTo(player, "square");
                  player.setHealth(player.getMaxHealth());
                  player.getFoodData().setFoodLevel(20);
                  QuestQa.reset(player);
                  QuestQa.month(player, "may");
                  this.baseline = ((QuestSave)player.getData(CloverQuests.QUEST_SAVE)).json().toString();
                  log.log("Survival traveler " + player.getUUID() + ", schema " + data.schema + ", May, no giver dialogue.");
                  return null;
               } else {
                  throw new IllegalStateException("Released schema-9 prelude data missing. Quest loader: " + QuestLoader.errors());
               }
            }
         )
      );

      for (HageFieldAnchorsScenario.Job job : JOBS) {
         this.arrive(script, job, null);

         for (String sign : job.signs()) {
            this.arrive(script, job, sign);
         }

         script.action("credit_" + job.deed(), SCREEN, 0.0F, (mc, log) -> HageQa.onServer(mc, player -> {
            this.credit(log, player, job);
            return null;
         }));
      }

      script.action("verify_released_roster_and_migration", SCREEN, 0.0F, (mc, log) -> HageQa.onServer(mc, player -> {
         this.verifyRosterHandoffs(log, player);
         this.verifyLiveSchemaSevenMigration(log, player);
         return null;
      }));
      script.done(SCREEN, 0.1F);
   }

   private static Vec3 center(HageFieldAnchorsScenario.Job job) {
      QuestLoader.Site site = QuestLoader.sites().get(job.place());
      return new Vec3(site.x(), site.y(), site.z());
   }

   private static QuestData.Step step(HageFieldAnchorsScenario.Job job) {
      return QuestLoader.data()
         .quests
         .stream()
         .flatMap(quest -> quest.steps.stream())
         .filter(step -> job.deed().equals(step.deed) && job.place().equals(step.place))
         .findFirst()
         .orElse(null);
   }

   private static Vec3 anchor(HageFieldAnchorsScenario.Job job, String name) {
      Vec3 point = SiteGround.anchor(job.place(), name);
      if (point == null) {
         throw new IllegalStateException("Missing " + job.place() + "/" + name);
      } else {
         return point;
      }
   }

   private static void travel(ServerPlayer player, Vec3 point) {
      ServerLevel level = HageQa.hage(player);
      level.getChunkAt(BlockPos.containing(point));
      if (!player.teleportTo(level, point.x, point.y, point.z, Set.of(), player.getYRot(), player.getXRot(), true)) {
         throw new IllegalStateException("Cannot reach " + point);
      } else {
         player.fallDistance = 0.0;
      }
   }

   private static boolean visited(ServerPlayer player, HageFieldAnchorsScenario.Job job, String sign) {
      return QuestService.state(player).flags.getOrDefault("hage.site." + job.place() + "." + sign, false);
   }

   private void arrive(ClientAudit.Script script, HageFieldAnchorsScenario.Job job, String sign) {
      String name = job.deed() + "_" + (sign == null ? "old_center" : sign);
      script.action("travel_" + name, SCREEN, 0.0F, (mc, log) -> HageQa.onServer(mc, player -> {
         if (!QuestQa.goTo(player, "square")) {
            throw new IllegalStateException("Missing village starting point");
         } else {
            QuestQa.load(player, this.baseline);
            player.setHealth(player.getMaxHealth());
            player.getFoodData().setFoodLevel(20);
            Vec3 point = sign == null ? center(job) : anchor(job, sign);
            travel(player, point);
            if (sign != null) {
               HageQa.result(log, "unknown_before_visit_" + name, !visited(player, job, sign), "fresh May save, prior to the ordinary landmark poll");
               Vec3 floor = SiteGround.near(player.level(), point, 4);
               if (floor != null && floor.distanceToSqr(point) <= 36.0) {
                  travel(player, floor);
               }
            }

            this.arrival = player.level().getGameTime();
            log.log("Travel " + name + " target=" + point + " placed=" + player.position());
            return null;
         }
      }));
      script.waitFor(
         "normal_poll_" + name,
         SCREEN,
         0.05F,
         18.0F,
         mc -> {
            RoadQuestScenario.closeChapterCards(mc);

            try {
               return HageQa.onServer(
                  mc,
                  player -> {
                     if (player.level().getGameTime() - this.arrival < 25L) {
                        return false;
                     } else {
                        if (sign == null) {
                           for (String compare : job.signs()) {
                              double distance = player.position().distanceTo(anchor(job, compare));
                              boolean expected = distance <= 6.0;
                              HageQa.result(
                                 script,
                                 "old_center_discovery_" + job.deed() + "_" + compare,
                                 visited(player, job, compare) == expected,
                                 "feet=" + player.position() + " distance=" + distance + " discovered=" + visited(player, job, compare)
                              );
                           }
                        } else {
                           boolean found = visited(player, job, sign);
                           if (sign.equals(job.spawnCheckSign())) {
                              QuestData.Step objective = step(job);
                              Mob foe = HageFieldEncounters.activeFoe(player, job.deed());
                              boolean expectedSpawn = objective != null && objective.bankable;
                              HageQa.result(
                                 script,
                                 "live_encounter_spawn_" + job.deed(),
                                 foe != null == expectedSpawn,
                                 "bankable=" + expectedSpawn + " foe=" + (foe == null ? "none" : foe.getName().getString() + "@" + foe.position())
                              );
                           }

                           QuestQa.load(player, null);
                           HageQa.result(
                              script,
                              "named_discovery_" + name,
                              found && visited(player, job, sign),
                              "feet=" + player.position() + " marker=" + anchor(job, sign) + " survived save reload"
                           );
                        }

                        return true;
                     }
                  }
               );
            } catch (Exception var7) {
               throw new IllegalStateException("Survey " + name, var7);
            }
         }
      );
      if ("trail_ash".equals(sign) || "boss_entry".equals(sign)) {
         script.action("face_trail_" + name, SCREEN, 0.0F, (mc, log) -> HageQa.onServer(mc, player -> {
            Vec3 target = anchor(job, "trail_ash".equals(sign) ? "entrance" : "boss_cairn");
            player.lookAt(Anchor.EYES, target.add(0.0, 1.0, 0.0));
            return null;
         }));
         script.capture("arrival_" + name, SCREEN, 0.5F);
      }
   }

   private void ready(ServerPlayer player, HageFieldAnchorsScenario.Job job) {
      QuestQa.load(player, this.baseline);
      if (job.deed().equals("runner")) {
         QuestQa.start(player, "prelude/may_mark");
         QuestQa.step(player, "prelude/may_mark");
      }
   }

   private void credit(ClientAudit.Script log, ServerPlayer player, HageFieldAnchorsScenario.Job job) {
      QuestData.Step objective = step(job);
      HageQa.result(
         log,
         "authored_" + job.deed(),
         objective != null && job.finish().equals(objective.creditAnchor) && job.radius() == objective.creditRadius,
         "finish=" + job.finish() + " radius=" + job.radius()
      );
      Vec3 finish = anchor(job, job.finish());
      this.ready(player, job);
      travel(player, center(job));
      boolean old = QuestService.fieldWin(player, job.place(), job.deed());
      HageQa.result(
         log,
         "old_center_credit_" + job.deed(),
         old == job.oldInside(),
         "feet=" + player.position() + " distance=" + player.position().distanceTo(finish) + " accepted=" + old
      );
      this.ready(player, job);
      travel(player, finish.add(0.0, job.radius() + 0.02, 0.0));
      HageQa.result(
         log,
         "outside_vertical_" + job.deed(),
         !QuestService.fieldWin(player, job.place(), job.deed()),
         "feet=" + player.position() + " distance=" + player.position().distanceTo(finish)
      );
      travel(player, finish.add(job.radius(), 0.0, 0.0));
      HageQa.result(
         log,
         "inclusive_edge_" + job.deed(),
         QuestService.fieldWin(player, job.place(), job.deed()),
         "feet=" + player.position() + " distance=" + player.position().distanceTo(finish)
      );
      QuestQa.load(player, this.baseline);
      travel(player, finish);
      long xp = QuestService.state(player).xpEarned;
      boolean bank = objective.bankable;
      boolean preoffer = QuestService.fieldWin(player, job.place(), job.deed());
      HageQa.result(log, "pre_lead_" + job.deed(), preoffer == bank, "feet=" + player.position() + " accepted=" + preoffer);
      if (!bank) {
         this.ready(player, job);
         HageQa.result(
            log,
            "assigned_" + job.deed(),
            QuestService.fieldWin(player, job.place(), job.deed()),
            "feet=" + player.position() + " after accepting the required objective"
         );
      }

      QuestQa.load(player, null);
      HageQa.result(
         log,
         "once_after_reload_" + job.deed(),
         QuestService.state(player).flags.getOrDefault("hage.field." + job.deed(), false)
            && !QuestService.fieldWin(player, job.place(), job.deed())
            && QuestService.state(player).xpEarned == xp,
         "same owner after reload, no repeat receipt or direct XP; xpEarned=" + QuestService.state(player).xpEarned
      );
      this.ready(player, job);
      Vec3 supported = SiteGround.near(player.level(), finish, 4);
      if (supported == null) {
         throw new IllegalStateException("No nearby supported footing at " + finish);
      } else {
         travel(player, supported);
         HageQa.result(
            log,
            "walkable_finish_" + job.deed(),
            player.level().noCollision(player, player.getBoundingBox()) && QuestService.fieldWin(player, job.place(), job.deed()),
            "supported feet=" + player.position() + " anchor=" + finish + " distance=" + player.position().distanceTo(finish)
         );
      }
   }

   private static QuestRules.Ctx rulesCtx() {
      return new QuestRules.Ctx(QuestLoader.data(), CloverStats.table(), true);
   }

   private static void acceptNpc(ServerPlayer player, String quest, String place, String npc) {
      QuestQa.goTo(player, place);
      QuestRules.Ctx ctx = rulesCtx();
      QuestState state = QuestService.state(player);
      state.place = place;
      state.tracked = quest;
      state.untracked = false;
      QuestRules.Box box = QuestRules.openDialogue(ctx, state, npc);
      if (box == null) {
         throw new IllegalStateException("No dialogue for " + npc + " on " + quest + " at " + place);
      } else {
         for (int i = 0; i < 8 && box != null; i++) {
            QuestRules.reply(ctx, state, box.token(), box.replies().getFirst().index());
            box = QuestRules.dialogueBox(ctx, state);
         }

         QuestService.saveSiteState(player);
      }
   }

   private void verifyRosterHandoffs(ClientAudit.Script log, ServerPlayer player) {
      QuestQa.goTo(player, "square");
      QuestQa.load(player, this.baseline);
      travel(player, anchor(JOBS[1], "loot_stand"));
      boolean banked = QuestService.fieldWin(player, "bandit_camp", "waybill");
      long beforePay = QuestService.state(player).xpEarned;
      acceptNpc(player, "prelude/may_waybill", "well", "merchant");
      boolean jumpedToReport = "report".equals(QuestService.currentStep(player, "prelude/may_waybill").id);
      acceptNpc(player, "prelude/may_waybill", "well", "merchant");
      long afterPay = QuestService.state(player).xpEarned;
      QuestQa.load(player, null);
      HageQa.result(
         log,
         "may_waybill_banked_hand_in",
         banked
            && jumpedToReport
            && QuestRules.isDone(QuestService.state(player), "prelude/may_waybill")
            && afterPay > beforePay
            && QuestService.state(player).xpEarned == afterPay,
         "banked=" + banked + " jumped=" + jumpedToReport + " xp=" + beforePay + "->" + afterPay
      );
      QuestQa.reset(player);
      QuestQa.month(player, "july");
      QuestQa.complete(player, "prelude/jul_wolves");
      QuestQa.goTo(player, "yard");
      boolean rejectedPreOffer = !QuestService.fieldWin(player, "yard", "wind_spar");
      acceptNpc(player, "prelude/jul_yuno_practice", "yard", "yuno");
      QuestData.Step activeStep = QuestService.currentStep(player, "prelude/jul_yuno_practice");
      boolean onFieldStep = activeStep != null && "fight".equals(activeStep.id) && "field_deed".equals(activeStep.type);
      QuestQa.goTo(player, "yard");
      boolean sparWon = QuestService.fieldWin(player, "yard", "wind_spar");
      acceptNpc(player, "prelude/jul_yuno_practice", "yard", "yuno");
      HageQa.result(
         log,
         "jul_yuno_wind_spar_handoff",
         rejectedPreOffer && onFieldStep && sparWon && QuestRules.isDone(QuestService.state(player), "prelude/jul_yuno_practice"),
         "preRejected=" + rejectedPreOffer + " onFieldStep=" + onFieldStep + " sparWon=" + sparWon
      );
      boolean bobcatHiddenInitially = QuestService.currentStep(player, "prelude/jul_cairn_bobcat") == null;
      travel(player, anchor(JOBS[4], "boss_spawn"));
      boolean bobcatWon = QuestService.fieldWin(player, "rib_forest", "den_bobcat");
      boolean bobcatReportReady = QuestService.currentStep(player, "prelude/jul_cairn_bobcat") != null
         && "report".equals(QuestService.currentStep(player, "prelude/jul_cairn_bobcat").id);
      acceptNpc(player, "prelude/jul_cairn_bobcat", "farmstead", "farmer");
      HageQa.result(
         log,
         "jul_cairn_bobcat_hidden_handoff",
         bobcatHiddenInitially && bobcatWon && bobcatReportReady && QuestRules.isDone(QuestService.state(player), "prelude/jul_cairn_bobcat"),
         "initiallyHidden=" + bobcatHiddenInitially + " won=" + bobcatWon + " reportReady=" + bobcatReportReady
      );
      boolean matriarchHiddenInJuly = QuestService.currentStep(player, "prelude/jul_matriarch") == null;
      QuestQa.month(player, "august");
      travel(player, anchor(JOBS[5], "boar_boss"));
      boolean matriarchWon = QuestService.fieldWin(player, "skull", "matriarch");
      boolean matriarchReportReady = QuestService.currentStep(player, "prelude/jul_matriarch") != null
         && "report".equals(QuestService.currentStep(player, "prelude/jul_matriarch").id);
      acceptNpc(player, "prelude/jul_matriarch", "farmstead", "farmer");
      HageQa.result(
         log,
         "aug_matriarch_hidden_handoff",
         matriarchHiddenInJuly && matriarchWon && matriarchReportReady && QuestRules.isDone(QuestService.state(player), "prelude/jul_matriarch"),
         "hiddenInJuly=" + matriarchHiddenInJuly + " won=" + matriarchWon + " reportReady=" + matriarchReportReady
      );
      List<GrimoirePathRules.Step> mimosa = GrimoirePathRules.steps("mimosa");
      List<String> lvl1 = GrimoireUnlockRules.open(GrimoireUnlockRules.pathState(mimosa, 1, Set.of("prelude/m6")::contains));
      List<String> lvl3AfterM3 = GrimoireUnlockRules.open(GrimoireUnlockRules.pathState(mimosa, 3, Set.of("prelude/m6", "prelude/m3")::contains));
      HageQa.result(
         log,
         "mimosa_starter_preserved",
         lvl1.equals(List.of("mimosa_flowerbud_shot")) && lvl3AfterM3.equals(List.of("mimosa_flowerbud_shot", "mimosa_flower_of_truth")),
         "lvl1=" + lvl1 + " lvl3AfterM3=" + lvl3AfterM3
      );
      QuestQa.goTo(player, "square");
      QuestQa.load(player, this.baseline);
      acceptNpc(player, "prelude/may_waybill", "well", "merchant");
      QuestData.Step trailStep = QuestService.currentStep(player, "prelude/may_waybill");
      boolean onTrailStep = trailStep != null && "trail".equals(trailStep.id) && "trail_ash".equals(trailStep.anchor);
      QuestRules.act(rulesCtx(), QuestService.state(player), new QuestRules.Event("field_visit", "bandit_camp", false, null, "trail_ash"));
      QuestData.Step campStep = QuestService.currentStep(player, "prelude/may_waybill");
      boolean movedToEntrance = campStep != null && "s2".equals(campStep.id) && campStep.waypoint != null && "entrance".equals(campStep.waypoint.anchor);
      HageQa.result(
         log,
         "may_waybill_waypoint_advances",
         onTrailStep && movedToEntrance,
         "trailStep="
            + (trailStep == null ? "null" : trailStep.id + "/" + trailStep.anchor)
            + " campStep="
            + (campStep == null ? "null" : campStep.id + "/" + (campStep.waypoint == null ? "null" : campStep.waypoint.anchor))
      );
      QuestQa.load(player, this.baseline);
      QuestState guideState = QuestService.state(player);

      for (QuestData.Quest q : QuestLoader.data().quests) {
         if (q.id.startsWith("prelude/")
            && !"main".equals(q.kind)
            && !"prelude/apr_bell_key".equals(q.id)
            && (q.month == null || QuestLoader.data().month(q.month) <= guideState.month)) {
            QuestQa.complete(player, q.id);
         }
      }

      QuestState afterWait = QuestService.state(player);
      afterWait.day++;
      afterWait.errandDay = -1;
      QuestRules.refresh(rulesCtx(), afterWait);
      boolean tusksNotRepeated = !QuestRules.isActive(afterWait, "prelude/er_tusks");
      afterWait.monthStartDay = afterWait.day;
      QuestQa.complete(player, "prelude/may_mark");
      List<QuestRules.Suggestion> waitLeads = QuestRules.waiting(rulesCtx(), QuestService.state(player));
      boolean guidesToDiscovery = waitLeads.stream().anyMatch(s -> "discover:prelude/apr_bell_key".equals(s.id()));
      HageQa.result(
         log,
         "no_repeat_filler_and_organic_discovery_lead",
         tusksNotRepeated && guidesToDiscovery,
         "tusksNotRepeated=" + tusksNotRepeated + " leads=" + waitLeads.stream().map(QuestRules.Suggestion::id).toList()
      );
      QuestQa.reset(player);
      QuestQa.month(player, "april");
      QuestQa.goTo(player, "overlook");
      QuestRules.act(rulesCtx(), QuestService.state(player), new QuestRules.Event("travel", "overlook"));
      boolean movedToSkull = QuestService.currentStep(player, "prelude/apr_water") != null
         && "skull".equals(QuestService.currentStep(player, "prelude/apr_water").id);
      QuestQa.goTo(player, "skull");
      QuestRules.act(rulesCtx(), QuestService.state(player), new QuestRules.Event("travel", "skull"));
      QuestData.Step skullFight = QuestService.currentStep(player, "prelude/apr_water");
      boolean onSkullFight = skullFight != null && "fight".equals(skullFight.id) && "kill".equals(skullFight.type);
      HageQa.result(
         log,
         "apr_water_overlook_to_skull_fight",
         movedToSkull && onSkullFight,
         "movedToSkull=" + movedToSkull + " fightStep=" + (skullFight == null ? "null" : skullFight.id + "/" + skullFight.type)
      );
   }

   private void verifyLiveSchemaSevenMigration(ClientAudit.Script log, ServerPlayer player) {
      QuestQa.goTo(player, "square");
      QuestQa.load(player, this.baseline);
      QuestState state = QuestService.state(player);
      JsonObject may7 = state.toJson();
      may7.addProperty("schema", 7);
      JsonObject mayQuests = may7.getAsJsonObject("quests");
      JsonObject mark = new JsonObject();
      mark.addProperty("status", "active");
      mark.addProperty("step", 1);
      mayQuests.add("prelude/may_mark", mark);
      JsonObject chores = new JsonObject();
      chores.addProperty("status", "active");
      chores.addProperty("step", 1);
      mayQuests.add("prelude/may_chores", chores);
      mayQuests.remove("prelude/may_waybill");
      JsonObject hits = new JsonObject();
      JsonObject moving = new JsonObject();
      moving.addProperty("0", 1);
      hits.add("moving_target", moving);
      may7.add("drillHits", hits);
      player.setData(CloverAttachments.FARM_BASKET, FarmBasket.packed(0, List.of("tato", "tato")));
      JsonObject basket = new JsonObject();
      basket.addProperty("tato", 2);
      may7.add("basket", basket);
      may7.addProperty("tracked", "prelude/may_chores");
      long mayXp = may7.get("xpEarned").getAsLong();
      QuestQa.load(player, may7.toString());
      QuestState migratedMay = QuestService.state(player);
      int tatoStock = ((FarmBasket)player.getData(CloverAttachments.FARM_BASKET)).countOf("tato");
      HageQa.result(
         log,
         "live_schema7_migration_may",
         migratedMay.schema == 9
            && "lapsed".equals(migratedMay.quests.get("prelude/may_chores").status)
            && QuestRules.isActive(migratedMay, "prelude/may_waybill")
            && "prelude/may_waybill".equals(migratedMay.tracked)
            && migratedMay.quests.get("prelude/may_mark").step == 1
            && migratedMay.quests.get("prelude/may_mark").count == 0
            && !migratedMay.drillHits.containsKey("moving_target")
            && tatoStock == 2
            && migratedMay.basket.getOrDefault("tato", 0) == 2
            && migratedMay.xpEarned == mayXp,
         "schema=" + migratedMay.schema + " xp=" + migratedMay.xpEarned + "/" + mayXp + " stock=" + tatoStock + " basket=" + migratedMay.basket
      );
      player.setData(CloverAttachments.FARM_BASKET, FarmBasket.EMPTY);
      QuestQa.reset(player);
      QuestQa.month(player, "june");
      JsonObject june7 = QuestService.state(player).toJson();
      june7.addProperty("schema", 7);
      JsonObject juneQuests = june7.getAsJsonObject("quests");
      JsonObject grow = new JsonObject();
      grow.addProperty("status", "active");
      grow.addProperty("step", 1);
      grow.addProperty("count", 2);
      juneQuests.add("prelude/jun_grow", grow);
      JsonObject fest = new JsonObject();
      fest.addProperty("status", "done");
      fest.addProperty("step", 3);
      fest.addProperty("completions", 1);
      juneQuests.add("prelude/jun_festival", fest);
      juneQuests.remove("prelude/jun_fence_prowler");
      long juneXp = june7.get("xpEarned").getAsLong();
      QuestQa.load(player, june7.toString());
      QuestState migratedJune = QuestService.state(player);
      HageQa.result(
         log,
         "live_schema7_migration_june",
         migratedJune.schema == 9
            && migratedJune.quests.get("prelude/jun_grow").count == 2
            && "done".equals(migratedJune.quests.get("prelude/jun_festival").status)
            && QuestRules.isActive(migratedJune, "prelude/jun_fence_prowler")
            && migratedJune.xpEarned == juneXp,
         "schema=" + migratedJune.schema + " growCount=" + migratedJune.quests.get("prelude/jun_grow").count + " xp=" + migratedJune.xpEarned + "/" + juneXp
      );
      QuestQa.reset(player);
      QuestQa.month(player, "july");
      JsonObject july7 = QuestService.state(player).toJson();
      july7.addProperty("schema", 7);
      JsonObject julyQuests = july7.getAsJsonObject("quests");
      JsonObject wolves = new JsonObject();
      wolves.addProperty("status", "active");
      wolves.addProperty("step", 3);
      wolves.addProperty("roadBits", 3);
      julyQuests.add("prelude/jul_wolves", wolves);
      JsonObject boar0 = new JsonObject();
      boar0.addProperty("status", "active");
      boar0.addProperty("step", 0);
      julyQuests.add("prelude/jul_matriarch", boar0);
      QuestQa.load(player, july7.toString());
      QuestState migratedJuly0 = QuestService.state(player);
      boolean unacceptedHidden = migratedJuly0.quests.get("prelude/jul_wolves").step == 3
         && migratedJuly0.quests.get("prelude/jul_wolves").roadBits == 0
         && !migratedJuly0.quests.containsKey("prelude/jul_matriarch");
      boar0.addProperty("step", 1);
      QuestQa.load(player, july7.toString());
      QuestState migratedJuly1 = QuestService.state(player);
      boolean acceptedKept = QuestRules.isActive(migratedJuly1, "prelude/jul_matriarch") && migratedJuly1.quests.get("prelude/jul_matriarch").step == 0;
      HageQa.result(
         log, "live_schema7_migration_july", unacceptedHidden && acceptedKept, "unacceptedHidden=" + unacceptedHidden + " acceptedKept=" + acceptedKept
      );
      if (this.savedBooks != null) {
         player.setData(CloverAttachments.BOUND_GRIMOIRES, this.savedBooks);
      }
   }

   private record Job(String place, String deed, String finish, int radius, boolean oldInside, String spawnCheckSign, String... signs) {
   }
}
