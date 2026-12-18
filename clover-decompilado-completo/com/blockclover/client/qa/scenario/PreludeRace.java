package com.blockclover.client.qa.scenario;

import com.blockclover.client.magic.anim.CloverPlayerAnimations;
import com.blockclover.client.npc.PersonFade;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.farming.FarmBasket;
import com.blockclover.magic.CloverGrimoireItem;
import com.blockclover.magic.CloverPosePlayer;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestReplyPayload;
import com.blockclover.quest.QuestRules;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestWaypointPayload;
import com.blockclover.quest.people.NashRace;
import com.blockclover.quest.site.DrillProp;
import com.blockclover.quest.site.SiteGround;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.worldgen.HageWorld;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.PrimaryLevelData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

final class PreludeRace {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final String M4 = "prelude/m4";
   private final ClientAudit.Script script;
   private final PreludeBot bot;
   private int wasId;
   private int leg;
   private int ticks;
   private int nashTop;
   private int running;
   private int frames;
   private int doubles;
   private int hops;
   private double last;
   private double worstStep;
   private boolean mid;
   private boolean nearRun;
   private Vec3 was;
   private int shots;
   private float lastShown;
   private final List<Float> fadeSteps = new ArrayList<>();

   PreludeRace(ClientAudit.Script script, PreludeBot bot) {
      this.script = script;
      this.bot = bot;
   }

   private void until(String name, float seconds, PreludeRace.Test test) {
      this.script.waitFor(name, ANY, 0.0F, seconds, mc -> {
         try {
            return test.get(mc);
         } catch (Exception var4) {
            throw new IllegalStateException(name, var4);
         }
      });
   }

   private void act(String name, PreludeRace.Job job) {
      this.script.action(name, ANY, 0.5F, (mc, s) -> job.run(mc));
   }

   private void pause(String name, float seconds) {
      int[] left = new int[]{Math.round(seconds * 20.0F)};
      this.until(name, seconds + 30.0F, mc -> --left[0] <= 0);
   }

   private static boolean at(ServerPlayer p, String step) {
      QuestData.Step st = QuestService.currentStep(p, "prelude/m4");
      return st != null && st.id.equals(step);
   }

   private static NashRace.Seen seen(Minecraft mc) throws Exception {
      return HageQa.onServer(mc, NashRace::seen);
   }

   private static boolean phase(Minecraft mc, String phase) throws Exception {
      NashRace.Seen s = seen(mc);
      return s != null && s.phase().equals(phase);
   }

   private static int trust(ServerPlayer p) {
      return QuestService.state(p).trust.getOrDefault("nash", 0);
   }

   private static long juice(ServerPlayer p) {
      return ((FarmBasket)p.getData(CloverAttachments.FARM_BASKET)).portions().stream().filter("moguro_juice"::equals).count();
   }

   private static CloverPerson nash(Minecraft mc) {
      for (Entity e : mc.level.entitiesForRendering()) {
         if (e instanceof CloverPerson c && c.npcId().equals("nash")) {
            return c;
         }
      }

      return null;
   }

   private static int nashes(Minecraft mc) {
      int n = 0;

      for (Entity e : mc.level.entitiesForRendering()) {
         n += e instanceof CloverPerson c && c.npcId().equals("nash") && !c.isRemoved() ? 1 : 0;
      }

      return n;
   }

   private void clock(Minecraft mc, int hour) throws Exception {
      HageQa.personalHour(mc, hour);
   }

   private static void go(Minecraft mc, Vec3 to) throws Exception {
      HageQa.onServer(mc, p -> p.teleportTo(HageQa.hage(p), to.x, to.y, to.z, Set.of(), p.getYRot(), 0.0F, true));
   }

   private static Vec3 top() {
      return SiteGround.anchor("overlook", "race_" + SiteGround.anchors("overlook", "race").size());
   }

   private void talk(String tag, boolean fresh) {
      if (fresh) {
         this.act(tag + "_stage", mc -> {
            this.clock(mc, 9);
            HageQa.onServer(mc, p -> {
               QuestQa.start(p, "prelude/m4");

               for (int i = 0; i < 6; i++) {
                  QuestQa.step(p, "prelude/m4");
               }

               return null;
            });
            this.bot.only = "prelude/m4";
            this.bot.tag = tag + "_";
         });
         this.pause(tag + "_staged", 3.0F);
      }

      this.until(tag + "_talk", 120.0F, mc -> {
         this.bot.play(mc, "prelude/m4");
         return HageQa.onServer(mc, p -> at(p, "s3b"));
      });
   }

   private void reset() {
      this.leg = 1;
      this.ticks = this.nashTop = this.running = this.frames = this.doubles = this.hops = 0;
      this.last = 0.0;
      this.worstStep = 0.0;
      this.mid = this.nearRun = false;
      this.was = null;
   }

   private static void release(Minecraft mc) {
      mc.options.keyUp.setDown(false);
      mc.options.keyJump.setDown(false);
      mc.options.keySprint.setDown(false);
   }

   private void watch(Minecraft mc) {
      CloverPerson nash = nash(mc);
      this.doubles = this.doubles + (nashes(mc) > 1 ? 1 : 0);
      if (nash != null) {
         this.frames++;
         this.running = this.running + (CloverPlayerAnimations.gait(nash.getId()) == CloverPosePlayer.Gait.RUN ? 1 : 0);
         this.hops = this.hops + (nash.onGround() ? 0 : 1);
         if (this.wasId != nash.getId()) {
            this.wasId = nash.getId();
         } else if (this.was != null) {
            this.worstStep = Math.max(this.worstStep, nash.position().subtract(this.was).horizontalDistance());
         }
      }

      this.was = nash == null ? null : nash.position();
   }

   private static CloverPerson person(Minecraft mc, String npc) {
      for (Entity e : mc.level.entitiesForRendering()) {
         if (e instanceof CloverPerson c && c.npcId().equals(npc)) {
            return c;
         }
      }

      return null;
   }

   private void fades(String tag, String npc) {
      this.act(tag + "_watch", mc -> {
         this.shots = 0;
         this.lastShown = 1.0F;
         this.fadeSteps.clear();
         CloverPerson who = person(mc, npc);
         this.was = who == null ? null : who.position();
         this.wasId = who == null ? 0 : who.getId();
         this.bot.result(tag + "_in_view", who != null && who.distanceTo(mc.player) < 40.0F, this.was + "");
      });
      this.until(tag + "_gone", 60.0F, mc -> {
         CloverPerson who = person(mc, npc);
         if (who != null && who.getId() == this.wasId) {
            look(mc, who.getEyePosition());
            float shown = PersonFade.of(who);
            if (shown < 1.0F) {
               if (this.fadeSteps.isEmpty()) {
                  this.bot.log(tag + ": fades " + who.position().distanceTo(this.was) + " from where they stood; clickable " + who.isPickable());
                  this.bot.result(tag + "_fades_where_they_stand", npc.equals("nash") || who.position().distanceTo(this.was) < 0.7, who.position() + "");
               }

               this.fadeSteps.add(shown);
               if (this.shots < 4 && shown < 0.9F - 0.25F * this.shots) {
                  this.bot.shoot(mc, tag + "_fade_" + this.shots++);
               }
            }

            this.lastShown = shown;
            return false;
         } else {
            return true;
         }
      });
      this.act(
         tag + "_faded",
         mc -> this.bot
            .result(tag + "_faded_not_popped", this.fadeSteps.size() >= 8 && this.fadeSteps.getFirst() > 0.7F && this.lastShown < 0.15F, this.fadeSteps + "")
      );
   }

   private void finish(String tag) {
      this.act(tag + "_finish_start", mc -> {
         this.shots = 0;
         this.bot.tag = tag + "_";
         this.clock(mc, 10);
      });
      this.until(tag + "_finish_talk", 60.0F, mc -> {
         if (HageQa.onServer(mc, p -> at(p, "s4"))) {
            return true;
         } else {
            this.bot.play(mc, "prelude/m4");
            this.shots = this.shots + (HageQa.onServer(mc, p -> QuestService.state(p).session != null) ? 1 : 0);
            if (this.shots == 12) {
               this.shots++;
               this.bot.shoot(mc, "finish_talk");
               this.bot.log(tag + " says " + HageQa.onServer(mc, p -> QuestService.state(p).flags.get("prelude.race.beat")));
            }

            return false;
         }
      });
      this.act(tag + "_runs_off", mc -> {
         release(mc);
         this.bot.result(tag + "_runs_off_after_the_talk", phase(mc, "LEAVE") && nashes(mc) == 1, seen(mc) + ", " + nashes(mc));
      });
      int[] t = new int[]{0};
      this.act(tag + "_off_start", mc -> t[0] = 0);
      this.until(tag + "_off_seen", 10.0F, mc -> {
         if (nash(mc) != null) {
            look(mc, nash(mc).getEyePosition());
         }

         if (t[0] == 20 || t[0] == 60) {
            this.bot.shoot(mc, "run_off_" + t[0]);
         }

         return ++t[0] > 65;
      });
      this.fades(tag + "_nash", "nash");
      this.act(tag + "_off_gone", mc -> this.bot.result(tag + "_nash_gone", seen(mc) == null, seen(mc) + ""));
   }

   private void relog(String tag) {
      this.script.action(tag + "_out", ANY, 0.5F, (mc, s) -> mc.disconnectFromWorld(Component.empty()));
      this.script.waitFor(tag + "_title", ANY, 0.0F, 60.0F, mc -> mc.level == null && mc.getSingleplayerServer() == null);
      this.script.action(tag + "_in", ANY, 2.0F, (mc, s) -> mc.createWorldOpenFlows().openWorld("CloverQaFlat", () -> s.fail("the world did not open again")));
      this.script
         .waitFor(
            tag + "_back",
            ANY,
            2.0F,
            120.0F,
            mc -> mc.level != null && mc.player != null && mc.level.dimension() == HageWorld.LEVEL && mc.player.tickCount > 60
         );
   }

   private void lesson() {
      this.act("lesson_stage", mc -> {
         this.bot.only = "prelude/m4";
         this.bot.tag = "m4_";
      });
      this.until("orsi_talk", 120.0F, mc -> {
         if (HageQa.onServer(mc, p -> at(p, "s2"))) {
            release(mc);
            return true;
         } else {
            this.bot.play(mc, "prelude/m4");
            return false;
         }
      });
      this.fades("orsi", "orsi");
      this.until("dummies", 200.0F, mc -> {
         this.bot.play(mc, "prelude/m4");
         return HageQa.onServer(mc, p -> at(p, "s2b"));
      });
      this.until("lily_talk", 120.0F, mc -> {
         this.bot.play(mc, "prelude/m4");
         return HageQa.onServer(mc, p -> at(p, "s2c"));
      });
      this.act(
         "lily_taught",
         mc -> {
            this.bot
               .result(
                  "the_step_names_the_action",
                  "blockclover.prelude.q.m4.s2c".equals(QuestClientModel.view().tracker().text()),
                  QuestClientModel.view().tracker() + ""
               );
            this.bot.shoot(mc, "lily_stays");
         }
      );
      int[] blows = new int[]{0};
      this.until("punches", 60.0F, mc -> {
         Entity dummy = null;

         for (Entity e : mc.level.entitiesForRendering()) {
            dummy = e instanceof DrillProp d && d.kind() == DrillProp.Kind.DUMMY ? e : dummy;
         }

         if (dummy == null) {
            return false;
         } else {
            if (blows[0] == 0) {
               go(mc, dummy.position().add(-1.8, 0.0, 0.0));
            } else if (blows[0] % 14 == 0) {
               look(mc, dummy.getBoundingBox().getCenter());
               mc.gameMode.attack(mc.player, dummy);
            }

            return ++blows[0] > 140;
         }
      });
      this.act("punches_done", mc -> this.bot.result("punches_do_not_count", HageQa.onServer(mc, p -> at(p, "s2c")), "10 blows, the step wants casts"));
      this.until("casts", 400.0F, mc -> {
         if (HageQa.onServer(mc, p -> at(p, "s2e"))) {
            return true;
         } else {
            this.bot.play(mc, "prelude/m4");
            return false;
         }
      });
      this.act(
         "casts_done",
         mc -> {
            release(mc);
            this.bot
               .result("casts_with_the_grimoire_in_hand", mc.player.getMainHandItem().getItem() instanceof CloverGrimoireItem, mc.player.getMainHandItem() + "");
         }
      );
      this.until("points", 60.0F, mc -> {
         if (HageQa.onServer(mc, p -> at(p, "s3"))) {
            return true;
         } else {
            this.bot.play(mc, "prelude/m4");
            return false;
         }
      });
      this.act("lily_stage", mc -> {
         HageQa.onServer(mc, p -> {
            QuestQa.start(p, "prelude/m4");

            for (int i = 0; i < 4; i++) {
               QuestQa.step(p, "prelude/m4");
            }

            return null;
         });
         go(mc, SiteGround.anchor("yard", "trainer_dummies"));
      });
      this.until("lily_near", 30.0F, mc -> person(mc, "lily") != null && person(mc, "lily").distanceTo(mc.player) < 16.0F);
      this.act("lily_look", mc -> look(mc, person(mc, "lily").getEyePosition()));
      this.pause("lily_stands", 3.0F);
      this.act("lily_step", mc -> HageQa.onServer(mc, p -> QuestQa.step(p, "prelude/m4")));
      this.fades("lily", "lily");
   }

   void build() {
      this.act("race_stage", mc -> {
         this.clock(mc, 9);
         HageQa.onServer(mc, p -> {
            HageQa.pastChurch(p, 3);
            p.getFoodData().setFoodLevel(20);
            return null;
         });
      });
      this.lesson();
      this.act("win_tag", mc -> {
         this.bot.tag = "win_";
         this.clock(mc, 9);
      });
      this.talk("win", false);
      this.until("win_count", 15.0F, mc -> phase(mc, "COUNT"));
      this.act("win_start", mc -> {
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         this.bot.result("one_nash_at_the_start", nashes(mc) == 1, nashes(mc) + " at " + (nash(mc) == null ? null : nash(mc).position()));
         CloverPerson nash = nash(mc);
         if (nash != null) {
            look(mc, nash.getEyePosition());
         }
      });
      this.pause("win_start_seen", 0.7F);
      this.act("win_start_shot", mc -> this.bot.shoot(mc, "start"));
      this.until("win_go", 10.0F, mc -> phase(mc, "RUN"));
      this.act(
         "win_go_shot",
         mc -> {
            this.bot.shoot(mc, "go");
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            this.reset();
            QuestWaypointPayload wp = QuestClientModel.waypoint();
            this.bot
               .result(
                  "arrow_to_the_top_only",
                  new Vec3(wp.x(), 0.0, wp.z()).distanceTo(new Vec3(70.5, 0.0, -85.5)) < 3.0
                     && "blockclover.prelude.q.m4.s3b".equals(QuestClientModel.view().tracker().text()),
                  wp + " " + QuestClientModel.view().tracker().text()
               );
         }
      );
      this.until(
         "win_run",
         150.0F,
         mc -> {
            this.ticks++;
            NashRace.Seen before = seen(mc);
            if (before == null || !before.top()) {
               this.watch(mc);
            }

            List<Vec3> way = SiteGround.anchors("overlook", "race");
            Vec3 to = way.get(Math.min(this.leg, way.size() - 1));
            if (this.leg < way.size() - 1 && to.subtract(mc.player.position()).horizontalDistance() < 0.7 && Math.abs(to.y - mc.player.getY()) < 1.6) {
               this.leg++;
            }

            look(mc, to.add(0.0, 1.62, 0.0));
            mc.options.keyUp.setDown(true);
            mc.options.keySprint.setDown(true);
            mc.options.keyJump.setDown(mc.player.horizontalCollision);
            NashRace.Seen s = seen(mc);
            CloverPerson nash = nash(mc);
            if (!this.nearRun && this.ticks > 60 && nash != null && mc.player.distanceTo(nash) < 14.0F) {
               this.nearRun = true;
               look(mc, nash.getEyePosition());
               this.bot.shoot(mc, "run");
            }

            if (!this.mid && s != null && s.done() > s.length() * 0.6) {
               this.mid = true;
               this.bot.shoot(mc, "mid");
            }

            if (this.ticks % 100 == 0) {
               this.bot
                  .log(
                     "at "
                        + this.ticks / 20
                        + " s: player "
                        + mc.player.position()
                        + " leg "
                        + this.leg
                        + ", Nash "
                        + (nash == null ? null : nash.position())
                        + " "
                        + s
                  );
            }

            if (s != null && s.phase().equals("RUN")) {
               this.last = s.done();
            }

            return s == null || s.phase().equals("TALK");
         }
      );
      this.act(
         "win_over",
         mc -> {
            release(mc);
            this.was = null;
            NashRace.Seen s = seen(mc);
            this.bot
               .result(
                  "won_by_following_at_a_sprint",
                  s != null && s.won(),
                  "player " + this.ticks / 20.0 + " s, Nash then at " + this.last + " of " + (s == null ? 0.0 : s.length()) + "; " + s
               );
            this.bot
               .result(
                  "a_win_gives_trust_and_juice_and_a_talk",
                  HageQa.onServer(mc, p -> at(p, "s3c") && trust(p) == 1 && juice(p) == 1L),
                  HageQa.onServer(mc, p -> "trust " + trust(p) + ", juice " + juice(p) + ", " + QuestService.currentStep(p, "prelude/m4").id)
               );
            look(mc, SiteGround.anchor("overlook", "race_24").add(0.0, 1.0, 0.0));
            this.shots = 0;
         }
      );
      this.until("win_nash_up", 60.0F, mc -> {
         this.ticks++;
         this.watch(mc);
         CloverPerson nash = nash(mc);
         if (nash != null) {
            look(mc, nash.getEyePosition());
            float shown = PersonFade.of(nash);
            if (shown > 0.2F && shown < 0.7F && this.shots < 3) {
               this.bot.shoot(mc, "nash_comes_" + this.shots++);
            }

            if (nash.getId() != seen(mc).entity()) {
               return false;
            }
         }

         return nash != null && nash.distanceTo(mc.player) < 2.8;
      });
      this.act(
         "win_finish",
         mc -> {
            NashRace.Seen s = seen(mc);
            if (nash(mc) != null) {
               look(mc, nash(mc).getEyePosition());
            }

            this.bot.log("Nash at the top " + this.ticks / 20.0 + " s after Go");
            this.bot
               .result(
                  "nash_smooth_on_the_client",
                  this.worstStep < 1.0 && this.doubles == 0 && this.running > this.frames * 0.85 && this.hops > 10,
                  "longest step "
                     + this.worstStep
                     + ", run clip "
                     + this.running
                     + " of "
                     + this.frames
                     + " ticks, in the air "
                     + this.hops
                     + ", two Nashes "
                     + this.doubles
               );
            this.bot.result("nash_never_stuck", s != null && s.stuck() <= 40, s + "");
         }
      );
      this.pause("win_finish_look", 1.0F);
      this.act(
         "win_finish_shot",
         mc -> {
            this.bot.shoot(mc, "finish");
            QuestWaypointPayload wp = QuestClientModel.waypoint();
            this.bot
               .result(
                  "arrow_on_nash_at_the_top",
                  "nash".equals(wp.npc()) && nash(mc) != null && nash(mc).position().subtract(wp.x(), nash(mc).getY(), wp.z()).horizontalDistance() < 3.0,
                  wp + ""
               );
         }
      );
      this.finish("win");
      this.talk("lose", true);
      this.until("lose_go", 25.0F, mc -> phase(mc, "RUN"));
      this.act("lose_reset", mc -> this.reset());
      this.until("lose_waits", 150.0F, mc -> {
         this.ticks++;
         NashRace.Seen s = seen(mc);
         return s != null && s.top();
      });
      this.act("lose_top", mc -> {
         NashRace.Seen s = seen(mc);
         this.bot.log("Nash alone: " + s.ticks() / 20.0 + " s for " + s.length() + " blocks, longest stand " + s.stuck() + " ticks");
         this.bot.result("nash_alone_reaches_the_top", s.stuck() <= 40 && s.ticks() < 1800, s + "");
         go(mc, top());
      });
      this.until("lose_over", 20.0F, mc -> HageQa.onServer(mc, p -> at(p, "s3c")));
      this.act("lose_done", mc -> {
         NashRace.Seen s = seen(mc);
         this.bot.result("a_lost_race_still_goes_on", s != null && !s.won() && HageQa.onServer(mc, p -> trust(p) == 1 && juice(p) == 1L), s + "");
      });
      this.pause("lose_seen", 2.0F);
      this.act("lose_shot", mc -> {
         this.bot.shoot(mc, "lost");
         this.bot.result("he_waits_at_the_top", nashes(mc) == 1 && nash(mc).distanceTo(mc.player) < 8.0F, nashes(mc) + "");
         go(mc, new Vec3(-176.0, 80.0, 17.0));
      });
      this.pause("lose_away", 4.0F);
      this.act("lose_return", mc -> {
         this.bot.result("leaving_keeps_the_talk", HageQa.onServer(mc, p -> at(p, "s3c")) && nashes(mc) == 0, nashes(mc) + "");
         go(mc, top());
      });
      this.until("lose_again_there", 20.0F, mc -> nash(mc) != null && nash(mc).distanceTo(mc.player) < 8.0F);
      this.relog("lose_relog");
      this.until("lose_relog_there", 20.0F, mc -> nash(mc) != null && nash(mc).distanceTo(mc.player) < 8.0F);
      this.pause("lose_relog_seen", 2.0F);
      this.act("lose_relogged", mc -> {
         this.bot.result("relog_keeps_the_talk_and_one_nash", HageQa.onServer(mc, p -> at(p, "s3c")) && nashes(mc) == 1, nashes(mc) + "");
         go(mc, SiteGround.anchor("overlook", "race_26"));
      });
      this.until("lose_wandered", 40.0F, mc -> nash(mc) != null && nash(mc).distanceTo(mc.player) < 3.2);
      this.finish("lose");
      this.talk("off", true);
      this.until("off_go", 25.0F, mc -> phase(mc, "RUN"));
      this.act("off_leave", mc -> go(mc, new Vec3(-176.0, 80.0, 17.0)));
      this.until("off_back", 20.0F, mc -> HageQa.onServer(mc, p -> at(p, "s3")));
      this.pause("off_seen", 2.0F);
      this.act(
         "off_text",
         mc -> {
            this.bot
               .result(
                  "given_up_asks_to_race_again",
                  "blockclover.prelude.q.m4.s3.again".equals(QuestClientModel.view().tracker().text()),
                  QuestClientModel.view().tracker() + ""
               );
            this.bot.shoot(mc, "again");
         }
      );
      this.talk("relog", false);
      this.until("relog_go", 25.0F, mc -> phase(mc, "RUN"));
      this.pause("relog_mid", 5.0F);
      this.relog("relog");
      this.act(
         "relog_state",
         mc -> this.bot
            .result(
               "relog_gives_the_race_up",
               HageQa.onServer(mc, p -> at(p, "s3") && NashRace.seen(p) == null) && nashes(mc) <= 1,
               "step s3, " + nashes(mc) + " Nash here"
            )
      );
      this.talk("again", false);
      this.until("again_go", 25.0F, mc -> phase(mc, "RUN"));
      this.act("again_top", mc -> go(mc, top()));
      this.until("again_over", 20.0F, mc -> HageQa.onServer(mc, p -> at(p, "s3c")));
      this.act("rested", mc -> HageQa.onServer(mc, p -> {
         p.setHealth(p.getMaxHealth());
         p.getFoodData().setFoodLevel(20);
         return null;
      }));
      this.until("rest_of_m4", 900.0F, mc -> this.bot.play(mc, "prelude/m4"));
      this.act(
         "m4_done",
         mc -> this.bot
            .result(
               "m4_done_by_the_boars",
               HageQa.onServer(mc, p -> QuestRules.isDone(QuestService.state(p), "prelude/m4")),
               "logs, then four boars with bolts and fists"
            )
      );
      this.act("rematch_stage", mc -> {
         this.bot.only = null;
         this.clock(mc, 9);
         HageQa.onServer(mc, p -> {
            QuestQa.complete(p, "prelude/m4");
            QuestService.state(p).quests.forEach((id, qs) -> {
               if (id.startsWith("prelude/er_")) {
                  qs.status = "lapsed";
               }
            });
            return null;
         });
         go(mc, new Vec3(82.5, 73.0, 66.5));
      });
      this.until("rematch_nash", 60.0F, mc -> nash(mc) != null && nash(mc).distanceTo(mc.player) < 8.0F && mc.player.tickCount % 20 == 0);
      this.act(
         "rematch_ask",
         mc -> {
            int id = nash(mc).getId();
            this.bot
               .result("nash_talks_at_home", HageQa.onServer(mc, p -> QuestService.openDialogue(p, "nash", p.level().getEntity(id), "orphanage")), "idle box");
         }
      );
      this.pause("rematch_box", 1.5F);
      this.act("rematch_reply", mc -> {
         this.bot.shoot(mc, "rematch");
         int token = HageQa.onServer(mc, p -> QuestService.state(p).session == null ? -1 : QuestService.state(p).session.token);
         ClientPacketDistributor.sendToServer(new QuestReplyPayload(token, 1), new CustomPacketPayload[0]);
      });
      this.until("rematch_meet", 10.0F, mc -> phase(mc, "MEET"));
      this.act("rematch_gate", mc -> go(mc, SiteGround.anchor("overlook", "race_1").add(3.0, 0.0, 0.0)));
      this.until("rematch_go", 25.0F, mc -> phase(mc, "RUN"));
      this.act("rematch_top", mc -> {
         this.bot.result("one_nash_in_the_rematch", nashes(mc) == 1, nashes(mc) + "");
         go(mc, top());
      });
      this.until("rematch_over", 20.0F, mc -> phase(mc, "OVER"));
      this.act(
         "rematch_done",
         mc -> this.bot
            .result(
               "a_rematch_pays_no_second_gift",
               HageQa.onServer(mc, p -> trust(p) == 1 && juice(p) == 1L && QuestRules.isDone(QuestService.state(p), "prelude/m4")),
               seen(mc) + ""
            )
      );
      this.act("summary", mc -> HageQa.onServer(mc, p -> {
         ((PrimaryLevelData)p.level().getServer().getWorldData()).setAllowCommands(true);
         p.setGameMode(GameType.CREATIVE);
         return p.teleportTo(p.level().getServer().overworld(), 0.5, -60.0, 0.5, Set.of(), 0.0F, 0.0F, true);
      }));
      this.script.done(ANY, 2.0F);
   }

   private static void look(Minecraft mc, Vec3 at) {
      Vec3 d = at.subtract(mc.player.getEyePosition());
      mc.player.setYRot((float)Math.toDegrees(Math.atan2(-d.x, d.z)));
      mc.player.setXRot((float)(-Math.toDegrees(Math.atan2(d.y, d.horizontalDistance()))));
   }

   private interface Job {
      void run(Minecraft var1) throws Exception;
   }

   private interface Test {
      boolean get(Minecraft var1) throws Exception;
   }
}
