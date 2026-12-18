package com.blockclover.client.qa.scenario;

import com.blockclover.ceremony.CeremonyProgress;
import com.blockclover.ceremony.CloverCeremony;
import com.blockclover.client.audio.CloverCombatMusic;
import com.blockclover.client.audio.CloverSceneMusic;
import com.blockclover.client.camera.CloverTaskCamera;
import com.blockclover.client.magic.unlock.UnlockMoment;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.skill.ClientSkills;
import com.blockclover.combat.Combat;
import com.blockclover.combat.FighterClaim;
import com.blockclover.combat.FighterPhase;
import com.blockclover.combat.FighterStance;
import com.blockclover.combat.TellPayload;
import com.blockclover.combat.TellShape;
import com.blockclover.combat.Tells;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.site.Spars;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.skill.CloverSkills;
import com.blockclover.skill.SkillTreeDef;
import com.blockclover.skill.SkillTrees;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.Stat;
import com.google.gson.GsonBuilder;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

public final class FinalKnightNaturalScenario implements ClientQaScenario {
   private static final String QUEST = "prelude/sep_final_trial";
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private final String edition = System.getenv().getOrDefault("CLOVER_QA_TRIAL_BOOK", "yuno");
   private final boolean trained = Boolean.parseBoolean(System.getenv().getOrDefault("CLOVER_QA_TRIAL_TALENTS", "false"));
   private Set<String> talents = Set.of();
   private final List<FinalKnightNaturalScenario.Sample> samples = new ArrayList<>();
   private FightMotionCapture capture;
   private JuneFightPlayer pilot;
   private CameraType originalView;
   private int attempt;
   private int lastClientTick = -1;
   private int lastPhase = -1;
   private boolean fighting;
   private long firstTick;
   private long lastContactTick;
   private float lastKnightHealth;
   private float lastOwnerHealth;
   private Vec3 ring;

   @Override
   public String description() {
      return "Level nine Survival September trial, recorded from entry to verdict";
   }

   @Override
   public long timeoutSeconds() {
      return 905L;
   }

   @Override
   public void build(ClientAudit.Script script) {
      script.waitFor("ready_in_disposable_world", ANY, 0.0F, 65.0F, mc -> {
         RoadQuestScenario.closeChapterCards(mc);
         return mc.player != null && mc.level != null && mc.getSingleplayerServer() != null;
      });
      script.action(
         "prepare_september_survival_save",
         ANY,
         0.0F,
         (mc, log) -> {
            this.originalView = mc.options.getCameraType();
            CloverTaskCamera.setQaAllowFirstPerson(true);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            this.capture = new FightMotionCapture(script, 12);
            this.pilot = new JuneFightPlayer(script);
            HageQa.onServer(
               mc,
               p -> {
                  p.level().getServer().setDifficulty(Difficulty.NORMAL, true);
                  p.setGameMode(GameType.SURVIVAL);
                  QuestQa.reset(p);
                  CloverGrimoires.Book book = CloverGrimoires.book(this.edition);
                  if (book == null) {
                     throw new IllegalArgumentException("Unknown trial book " + this.edition);
                  } else {
                     CloverCeremony.qaRestore(p, new CeremonyProgress(1, true, 3, true));
                     CloverPlayerGrimoire.bind(p, book);
                     p.setItemInHand(InteractionHand.MAIN_HAND, CloverPlayerGrimoire.stack(book));
                     QuestQa.month(p, "september");

                     for (String prior : List.of(
                        "m1", "m2", "m3", "m4", "m5", "m6", "m7", "apr_water", "may_mark", "jun_grow", "jul_wolves", "aug_spar", "sep_inspect"
                     )) {
                        QuestQa.complete(p, "prelude/" + prior);
                     }

                     CloverStats.setRace(p, "human", "commoner");
                     CloverStats.setLevel(p, 9);

                     for (int i = 0; i < 8; i++) {
                        for (Stat stat : List.of(Stat.POWER, Stat.BODY, Stat.CONTROL)) {
                           CloverStats.train(p, stat, 1);
                        }
                     }

                     QuestQa.start(p, "prelude/sep_final_trial");
                     QuestQa.step(p, "prelude/sep_final_trial");
                     QuestQa.step(p, "prelude/sep_final_trial");
                     CloverPages.refresh(p);
                     CloverMana.fill(p);
                     p.setHealth(p.getMaxHealth());
                     p.getFoodData().setFoodLevel(20);
                     QuestData.Step step = QuestService.currentStep(p, "prelude/sep_final_trial");
                     if (step != null && "bout".equals(step.id)) {
                        log.log(
                           "NATURAL_LOADOUT "
                              + this.edition
                              + " "
                              + CloverStats.stats(p)
                              + " pages "
                              + book.moves().stream().filter(m -> CloverPages.unlocked(p, m.id())).map(m -> m.id()).toList()
                        );
                        return null;
                     } else {
                        throw new IllegalStateException("Missing bout step");
                     }
                  }
               }
            );
         }
      );
      script.waitFor("read_earned_pages_before_travelling", ANY, 1.0F, 40.0F, mc -> {
         RoadQuestScenario.closeChapterCards(mc);
         if (UnlockMoment.active()) {
            if (mc.player != null && mc.player.tickCount % 12 == 0) {
               try {
                  ClientAudit.Script.tapKey(mc, 257);
               } catch (ReflectiveOperationException var3) {
                  throw new IllegalStateException("Could not turn the earned page", var3);
               }
            }

            return false;
         } else if (mc.player == null) {
            return false;
         } else {
            CloverGrimoires.Book book = CloverPlayerGrimoire.equipped(mc.player);
            return book != null && book.id().equals(this.edition) && book.moves().stream().anyMatch(m -> CloverPages.unlocked(mc.player, m.id()));
         }
      });
      if (this.trained) {
         script.waitFor(
            "ordinary_grimoire_point_budget",
            ANY,
            0.0F,
            15.0F,
            mc -> ClientSkills.enabled() && this.edition.equals(ClientSkills.equippedBook()) && ClientSkills.pointsTotal() == 9
         );
         script.action("confirm_authored_level_nine_build", ANY, 0.0F, (mc, log) -> {
            SkillTreeDef.Tree tree = SkillTrees.get(this.edition);
            if (tree != null && !tree.builds().isEmpty()) {
               SkillTreeDef.Preset preset = tree.builds().getFirst();
               this.talents = new LinkedHashSet<>(preset.order().subList(0, 9));
               ClientSkills.request(this.talents, ClientSkills.revision());
               log.log("NATURAL_TALENTS " + preset.name() + " requested " + this.talents);
            } else {
               throw new IllegalStateException("No Hage preset for " + this.edition);
            }
         });
         script.waitFor("server_and_owner_accept_the_build", ANY, 0.0F, 12.0F, mc -> {
            if (!ClientSkills.own().nodes().equals(this.talents)) {
               return false;
            } else {
               try {
                  return HageQa.onServer(mc, p -> CloverSkills.of(p).nodes().equals(this.talents));
               } catch (Exception var3) {
                  throw new IllegalStateException("Could not verify purchased talents", var3);
               }
            }
         });
      }

      script.action("enter_skull_hall", ANY, 0.0F, (mc, log) -> HageQa.onServer(mc, p -> {
         if (!CloverSkills.of(p).nodes().equals(this.talents)) {
            throw new IllegalStateException("Trial build differs from selection");
         } else if (!QuestQa.goTo(p, "skull")) {
            throw new IllegalStateException("Skull hall unavailable");
         } else {
            return null;
         }
      }));
      script.waitFor("full_bout_through_verdict", ANY, 0.0F, 795.0F, mc -> this.advance(mc, script));
      script.action("close_the_continuous_take", ANY, 0.0F, (mc, log) -> this.capture.stop());
      script.waitFor("all_recorded_frames_written", ANY, 0.0F, 15.0F, mc -> this.capture.flushed());
      script.action("save_native_movie_and_damage_history", ANY, 0.0F, (mc, log) -> {
         this.capture.save();
         Files.writeString(log.output().resolve("natural-fight.json"), new GsonBuilder().setPrettyPrinting().create().toJson(this.samples));
      });
      script.done(ANY, 0.1F);
   }

   private FinalKnightNaturalScenario.Reading observe(ServerPlayer owner, String view, float layerGain, ClientAudit.Script script) {
      Mob mob = Spars.rival(owner);
      QuestData.Step step = QuestService.currentStep(owner, "prelude/sep_final_trial");
      String stepId = step == null ? "" : step.id;
      long now = owner.level().getGameTime();
      if (mob == null) {
         return new FinalKnightNaturalScenario.Reading(
            new FinalKnightNaturalScenario.Sample(now, stepId, -1, -1, 0.0F, owner.getHealth(), 0.0, view, layerGain, "", -1L, "", -1L, owner.position(), null),
            null,
            null
         );
      } else {
         FighterClaim claim = Combat.claimOf(mob);
         if (owner.getUUID().equals(claim.owner()) && "hage_trial_knight".equals(claim.kit())) {
            if (!this.fighting) {
               this.pilot.start(owner, "prelude/sep_final_trial");
               script.log("NATURAL_ATTEMPT " + (this.attempt + 1) + " " + mob.getUUID() + " at " + mob.position());
            }

            FighterPhase phase = FighterPhase.of(mob);
            FighterStance stance = (FighterStance)mob.getExistingDataOrNull(CloverAttachments.FIGHTER_STANCE);
            CloverCastService.Running cast = CloverCastService.casting(mob);
            return new FinalKnightNaturalScenario.Reading(
               new FinalKnightNaturalScenario.Sample(
                  now,
                  stepId,
                  mob.getId(),
                  phase == null ? 0 : phase.index(),
                  mob.getHealth(),
                  owner.getHealth(),
                  (double)mob.distanceTo(owner),
                  view,
                  layerGain,
                  stance == null ? "" : stance.option(),
                  stance == null ? -1L : stance.optionSince(),
                  cast == null ? "" : cast.moveId(),
                  cast == null ? -1L : cast.startTick(),
                  owner.position(),
                  mob.position()
               ),
               this.pilot.observe(owner, List.of(mob)),
               Tells.active(mob)
            );
         } else {
            throw new IllegalStateException("Unexpected encounter owner or kit " + claim);
         }
      }
   }

   private boolean advance(Minecraft mc, ClientAudit.Script script) {
      RoadQuestScenario.closeChapterCards(mc);
      if (mc.player != null && mc.player.tickCount != this.lastClientTick) {
         this.lastClientTick = mc.player.tickCount;

         try {
            String view = mc.options.getCameraType().name();
            CloverSceneMusic layer = CloverCombatMusic.sound("layer");
            float gain = layer == null ? 0.0F : layer.gain();
            FinalKnightNaturalScenario.Reading read = HageQa.onServer(mc, p -> this.observe(p, view, gain, script));
            FinalKnightNaturalScenario.Sample sample = read.sample();
            if (read.frame() != null && "bout".equals(sample.step())) {
               if (!this.fighting) {
                  this.fighting = true;
                  this.firstTick = sample.tick();
                  this.lastPhase = -1;
                  this.ring = sample.knightPosition();
                  this.lastContactTick = this.firstTick;
                  this.lastKnightHealth = sample.knight();
                  this.lastOwnerHealth = sample.player();
                  this.capture.start("trial_attempt_" + ++this.attempt);
               }

               if (sample.knight() < this.lastKnightHealth || sample.player() < this.lastOwnerHealth) {
                  this.lastContactTick = sample.tick();
               }

               this.lastKnightHealth = sample.knight();
               this.lastOwnerHealth = sample.player();
               if (sample.phase() >= this.lastPhase && sample.tick() - this.lastContactTick <= 1800L) {
                  if (sample.phase() != this.lastPhase
                     || this.samples.isEmpty()
                     || sample.tick() - this.samples.getLast().tick() >= 5L
                     || sample.actionStart() != this.samples.getLast().actionStart()
                     || sample.castStart() != this.samples.getLast().castStart()) {
                     this.samples.add(sample);
                  }

                  if (sample.phase() != this.lastPhase) {
                     this.lastPhase = sample.phase();
                     script.log("NATURAL_PHASE " + this.attempt + " " + sample);
                  }

                  mc.options.setCameraType((sample.tick() - this.firstTick) / 180L % 2L == 0L ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK);
                  if (!this.leaveVisibleMark(mc, read) && !this.returnToHall(mc)) {
                     this.pilot.trialControls(mc, read.frame());
                     if (CloverMana.current(mc.player) < 20.0 && read.tell() == null && sample.distance() > 2.4) {
                        mc.options.keyUp.setDown(true);
                        mc.options.keyDown.setDown(false);
                        mc.options.keySprint.setDown(sample.distance() > 4.0);
                     }
                  }

                  return false;
               } else {
                  this.samples.add(sample);
                  this.capture.stop();
                  this.pilot.releaseTrialKeys();
                  PreludeBot.release(mc);
                  HageQa.onServer(mc, p -> {
                     this.pilot.finish(p);
                     return null;
                  });
                  HageQa.result(
                     script, "uninterrupted_natural_bout", false, "Lost the engagement after " + (sample.tick() - this.firstTick) + " ticks: " + sample
                  );
                  return true;
               }
            } else {
               this.pilot.releaseTrialKeys();
               PreludeBot.release(mc);
               if (!this.fighting) {
                  return false;
               } else {
                  this.capture.stop();
                  this.samples.add(sample);
                  HageQa.onServer(mc, p -> {
                     this.pilot.finish(p);
                     return null;
                  });
                  this.fighting = false;
                  script.log(
                     "NATURAL_END attempt="
                        + this.attempt
                        + " step="
                        + sample.step()
                        + " ticks="
                        + (sample.tick() - this.firstTick)
                        + " phase="
                        + this.lastPhase
                  );
                  if ("verdict".equals(sample.step())) {
                     HageQa.result(script, "natural_all_three_phases", this.lastPhase == 2, "final phase " + this.lastPhase);
                     boolean bothViews = this.samples
                           .stream()
                           .filter(s -> s.tick() >= this.firstTick && s.entity() >= 0)
                           .map(FinalKnightNaturalScenario.Sample::view)
                           .distinct()
                           .count()
                        == 2L;
                     HageQa.result(script, "natural_two_camera_views", bothViews, "first person and right shoulder");

                     for (int i = 0; i <= 2; i++) {
                        int phase = i;
                        List<FinalKnightNaturalScenario.Sample> inPhase = this.samples
                           .stream()
                           .filter(s -> s.tick() >= this.firstTick && s.phase() == phase)
                           .toList();
                        double wanted = phase == 0 ? 0.0 : (phase == 1 ? 0.45 : 1.0);
                        boolean heard = inPhase.stream()
                           .anyMatch(s -> s.tick() >= inPhase.getFirst().tick() + 40L && Math.abs(s.musicLayerGain() - wanted) < 0.02);
                        HageQa.result(
                           script,
                           "natural_phase_" + (phase + 1) + "_music_layer",
                           heard,
                           "expected "
                              + wanted
                              + ", max observed "
                              + inPhase.stream().mapToDouble(FinalKnightNaturalScenario.Sample::musicLayerGain).max().orElse(0.0)
                        );
                     }

                     return true;
                  } else if (this.attempt >= 4) {
                     HageQa.result(script, "natural_verdict", false, "Four attempts ended before the verdict");
                     return true;
                  } else {
                     return false;
                  }
               }
            }
         } catch (Exception var15) {
            throw new IllegalStateException("Could not observe the natural bout", var15);
         }
      } else {
         return false;
      }
   }

   private boolean returnToHall(Minecraft mc) {
      Vec3 back = this.ring.subtract(mc.player.position());
      if (back.horizontalDistance() < 14.0) {
         return false;
      } else {
         this.pilot.releaseTrialKeys();
         PreludeBot.release(mc);
         PreludeBot.look(mc, this.ring.add(0.0, 1.4, 0.0));
         mc.options.keyUp.setDown(true);
         mc.options.keySprint.setDown(true);
         if (mc.player.horizontalCollision) {
            mc.options.keyJump.setDown(true);
            boolean left = mc.player.tickCount / 40 % 2 == 0;
            mc.options.keyLeft.setDown(left);
            mc.options.keyRight.setDown(!left);
         }

         return true;
      }
   }

   private boolean leaveVisibleMark(Minecraft mc, FinalKnightNaturalScenario.Reading read) {
      TellPayload tell = read.tell();
      LocalPlayer player = mc.player;
      if (tell != null && read.sample().tick() >= tell.startTick() + 5L && tell.shape().hits(player.getBoundingBox())) {
         Entity knight = mc.level.getEntity(read.sample().entity());
         if (knight == null) {
            return false;
         } else {
            this.pilot.releaseTrialKeys();
            PreludeBot.look(mc, knight.getBoundingBox().getCenter());
            Vec3 forward = Vec3.directionFromRotation(0.0F, player.getYRot());
            Vec3 left = new Vec3(forward.z, 0.0, -forward.x);
            Vec3 away = player.position().subtract(tell.shape().origin()).multiply(1.0, 0.0, 1.0);
            if (tell.shape().kind() != TellShape.Kind.CIRCLE) {
               Vec3 lane = Vec3.directionFromRotation(0.0F, tell.shape().yaw());
               away = away.subtract(lane.scale(away.dot(lane)));
            }

            if (away.lengthSqr() < 0.01) {
               away = left;
            }

            away = away.normalize();
            PreludeBot.release(mc);
            double strafe = away.dot(left);
            double ahead = away.dot(forward);
            mc.options.keyLeft.setDown(strafe > 0.35);
            mc.options.keyRight.setDown(strafe < -0.35);
            mc.options.keyUp.setDown(ahead > 0.35);
            mc.options.keyDown.setDown(ahead < -0.35);
            mc.options.keySprint.setDown(ahead > 0.35);
            mc.options.keyJump.setDown(player.horizontalCollision || tell.shape().kind() == TellShape.Kind.CIRCLE && tell.shape().length() > 0.0);
            return true;
         }
      } else {
         return false;
      }
   }

   @Override
   public void cleanup(Minecraft mc) {
      if (this.pilot != null) {
         this.pilot.releaseTrialKeys();
      }

      PreludeBot.release(mc);
      if (this.capture != null) {
         this.capture.close();
      }

      if (this.originalView != null) {
         mc.options.setCameraType(this.originalView);
      }

      CloverTaskCamera.setQaAllowFirstPerson(false);
   }

   private record Reading(FinalKnightNaturalScenario.Sample sample, JuneFightPlayer.Frame frame, TellPayload tell) {
   }

   private record Sample(
      long tick,
      String step,
      int entity,
      int phase,
      float knight,
      float player,
      double distance,
      String view,
      float musicLayerGain,
      String action,
      long actionStart,
      String spell,
      long castStart,
      Vec3 ownerPosition,
      Vec3 knightPosition
   ) {
   }
}
