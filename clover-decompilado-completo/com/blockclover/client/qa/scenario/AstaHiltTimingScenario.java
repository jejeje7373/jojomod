package com.blockclover.client.qa.scenario;

import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.combat.ClientHiltWindup;
import com.blockclover.client.combat.ClientSwordLocomotion;
import com.blockclover.client.combat.ClientTakes;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.anim.CloverPlayerAnimations;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.skill.ClientSkills;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.combat.ComboOneMotion;
import com.blockclover.magic.CloverUnrealMove;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.CastTrackingPayload;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestRules;
import com.blockclover.quest.QuestSave;
import com.blockclover.quest.QuestState;
import com.blockclover.skill.CloverSkills;
import com.blockclover.skill.SkillBuild;
import com.blockclover.skill.SkillTreeRules;
import com.google.gson.GsonBuilder;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Quaternionf;
import org.jspecify.annotations.Nullable;

public final class AstaHiltTimingScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final String MOVE = "asta_hilt_check";
   private static final int ARM = CloverUnrealMove.BONES.indexOf("bipedRightArm");
   private static final int FOREARM = CloverUnrealMove.BONES.indexOf("bipedRightForearm");
   private static final int REPEATS = 10;
   private final SkillTreeScenario arena = new SkillTreeScenario("asta");
   private final Consumer<CastStartPayload> listener = this::receive;
   private final List<AstaHiltTimingScenario.Trial> trials = new ArrayList<>();
   private CastStartPayload current;
   private AstaHiltTimingScenario.Trial trial;
   private final AstaHiltTimingScenario.Trial lateTracking = new AstaHiltTimingScenario.Trial();
   private final Quaternionf idleArm = new Quaternionf();
   private final Quaternionf idleForearm = new Quaternionf();
   private boolean sawIdle;
   private QuestSave savedQuest;

   @Override
   public String description() {
      return "Ten Hilt Bash casts with Lead Boot unlearned, measured at packet receipt and world mesh submission";
   }

   @Override
   public void build(ClientAudit.Script s) {
      this.arena.stageArena(s);
      s.action("learn_hilt_without_lead_boot", GAME, 0.0F, (mc, x) -> {
         HageQa.onServer(mc, player -> {
            if (!CloverSkills.milestonesOf(player).contains("oath")) {
               this.savedQuest = (QuestSave)player.getData(CloverQuests.QUEST_SAVE);
               QuestState state = this.savedQuest.state();
               state.flags.put(QuestRules.doneFlag(SkillTreeRules.MILESTONE_QUESTS.get("oath")), true);
               player.setData(CloverQuests.QUEST_SAVE, new QuestSave(state.toJson()));
               QuestQa.load(player, null);
               CloverSkills.onContextChanged(player);
            }

            return null;
         });
         SkillTreeScenario.runSkillCommand(mc, "clover skill reset");
         SkillTreeScenario.runSkillCommand(mc, "clover skill learn braced_wrists");
         SkillTreeScenario.runSkillCommand(mc, "clover skill learn hilt_check");
         HageQa.onServer(mc, player -> {
            SkillBuild build = CloverSkills.of(player);
            if (!build.active("hilt_check")) {
               throw new IllegalStateException("Expected Hilt Bash unlocked and Lead Boot untaken");
            } else {
               player.setGameMode(GameType.SURVIVAL);
               return null;
            }
         });
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         ClientCasts.addListener(this.listener);
         CharacterRenderer.observeSwordDraws(this::draw);
      });
      s.waitFor(
         "hilt_slot_ready",
         GAME,
         0.0F,
         10.0F,
         mc -> ClientSkills.own().active("hilt_check")
            && BattleMode.bar() != null
            && "asta_hilt_check".equals(BattleMode.bar().slots().get(4).icon())
            && !BattleMode.bar().slots().get(4).unlock().away()
      );

      for (int i = 1; i <= 10; i++) {
         int number = i;
         s.waitFor(
            "cooldown_" + number, GAME, 0.0F, 18.0F, mc -> this.sawIdle && (this.current == null || mc.level.getGameTime() >= this.current.startTick() + 164L)
         );
         s.action("press_" + number, GAME, 0.0F, (mc, x) -> {
            HageQa.onServer(mc, player -> {
               List<Husk> targets = player.level().getEntitiesOfClass(Husk.class, player.getBoundingBox().inflate(10.0));
               if (targets.size() != 1) {
                  throw new IllegalStateException("Expected one staged enemy");
               } else {
                  Husk target = targets.getFirst();
                  target.setHealth(target.getMaxHealth());
                  target.setDeltaMovement(Vec3.ZERO);
                  target.snapTo(player.getX(), player.getY(), player.getZ() + 1.54, 180.0F, 0.0F);
                  return null;
               }
            });
            this.current = null;
            this.trial = new AstaHiltTimingScenario.Trial();
            this.trials.add(this.trial);
            this.trial.number = number;
            this.trial.keyQueued = mc.level.getGameTime();
            KeyMapping.click(BattleMode.slotKey(4).getKey());
         });
         s.waitFor("observe_" + number, GAME, 0.0F, 8.0F, mc -> this.current != null && mc.level.getGameTime() >= this.current.startTick() + 21L);
      }

      s.action(
         "late_tracking_packet",
         GAME,
         0.5F,
         (mc, x) -> {
            CastStartPayload previous = this.current;
            this.trial = this.lateTracking;
            this.current = null;
            HageQa.onServer(
               mc,
               player -> {
                  long start = player.level().getGameTime() - 10L;
                  CastStartPayload snapshot = new CastStartPayload(
                     player.getId(),
                     "asta_hilt_check",
                     start,
                     previous.origin(),
                     previous.yaw(),
                     previous.pitch(),
                     previous.aim(),
                     previous.groundY(),
                     previous.seed()
                  );
                  PacketDistributor.sendToPlayer(player, new CastTrackingPayload(snapshot), new CustomPacketPayload[0]);
                  return null;
               }
            );
         }
      );
      s.waitFor("late_tracking_drawn", GAME, 0.0F, 4.0F, mc -> this.current != null && mc.level.getGameTime() >= this.current.startTick() + 19L);
      s.waitFor("tracker_finished", GAME, 0.0F, 4.0F, mc -> ClientCasts.active(mc.player.getId(), mc.level.getGameTime()) == null);
      s.action(
         "server_cooldown_refusal",
         GAME,
         0.0F,
         (mc, x) -> {
            this.trial = null;
            ClientSkills.castMove("asta_hilt_check", ClientHiltWindup.request(11));
            ClientSwordLocomotion.Frame opening = ClientSwordLocomotion.sampleForRender(mc.player, 0.0F);
            HageQa.result(
               x,
               "wind-up is available on the input tick",
               opening != null && "move:asta_hilt_check".equals(opening.clipId()),
               "client requested while server cooldown was active"
            );
         }
      );
      s.action(
         "refusal_clears_windup",
         GAME,
         0.3F,
         (mc, x) -> {
            ClientSwordLocomotion.Frame body = ClientSwordLocomotion.sampleForRender(mc.player, 0.0F);
            HageQa.result(
               x,
               "server refusal clears anticipation before contact",
               ClientCasts.active(mc.player.getId(), mc.level.getGameTime()) == null && body != null && !"move:asta_hilt_check".equals(body.clipId()),
               "client clip=" + (body == null ? null : body.clipId())
            );
         }
      );
      s.action(
         "ten_client_swings",
         GAME,
         0.0F,
         (mc, x) -> {
            Map<String, Object> report = Map.of("casts", this.trials, "lateTrackingSnapshot", this.lateTracking);
            Files.writeString(x.output().resolve("asta_hilt_timing.json"), new GsonBuilder().setPrettyPrinting().create().toJson(report));

            for (AstaHiltTimingScenario.Trial t : this.trials) {
               boolean ok = t.firstInputPose != null
                  && t.firstInputPose.equals(t.firstFrameAfterPress)
                  && t.firstInputMotion != null
                  && t.firstInputMotion - t.firstFrameAfterPress < 1.0
                  && t.firstMotion != null
                  && t.firstDraw.equals(t.firstFrameAfterReceipt)
                  && t.firstMotion - t.firstDraw < 1.0
                  && t.contactSample != null
                  && t.wrongClipFrames == 0
                  && t.authoredFrames > 0
                  && t.largestArmErrorDegrees < 0.2;
               HageQa.result(
                  x,
                  "hilt_" + t.number,
                  ok,
                  "start="
                     + t.start
                     + " firstDraw="
                     + t.firstDraw
                     + " motion="
                     + t.firstMotion
                     + " contact="
                     + t.contactSample
                     + " maxArmError="
                     + t.largestArmErrorDegrees
               );
            }

            HageQa.result(
               x,
               "tracking starts on the current animation frame",
               this.lateTracking.firstDraw != null
                  && this.lateTracking.firstDraw >= 3.0
                  && this.lateTracking.authoredFrames > 0
                  && this.lateTracking.wrongClipFrames == 0
                  && this.lateTracking.largestArmErrorDegrees < 0.2,
               "first age=" + this.lateTracking.firstDraw + " maxArmError=" + this.lateTracking.largestArmErrorDegrees
            );
         }
      );
      s.done(GAME, 0.1F);
   }

   private void receive(CastStartPayload cast) {
      Minecraft mc = Minecraft.getInstance();
      if (this.trial != null && "asta_hilt_check".equals(cast.moveId()) && cast.entityId() == mc.player.getId()) {
         this.current = cast;
         this.trial.start = cast.startTick();
         this.trial.received = mc.level.getGameTime();
      }
   }

   private void draw(double at, float yaw, @Nullable String clip, @Nullable ComboOneMotion.Pose pose, float partial) {
      if (pose != null && (this.trial != null || this.current == null)) {
         boolean hilt = "move:asta_hilt_check".equals(clip);
         double moved = Math.max(degrees(this.idleArm, pose.boneRotation(ARM)), degrees(this.idleForearm, pose.boneRotation(FOREARM)));
         if (this.trial != null && this.trial != this.lateTracking) {
            long start = ClientHiltWindup.startedAt(Minecraft.getInstance().player);
            if (start >= this.trial.keyQueued) {
               this.trial.press = start;
               double sincePress = at - start;
               if (this.trial.firstFrameAfterPress == null) {
                  this.trial.firstFrameAfterPress = sincePress;
               }

               if (hilt && this.trial.firstInputPose == null) {
                  this.trial.firstInputPose = sincePress;
               }

               if (hilt && moved > 0.25 && this.trial.firstInputMotion == null) {
                  this.trial.firstInputMotion = sincePress;
               }
            }
         }

         if (this.current != null && !(at >= this.current.startTick() + 20L)) {
            double age = at - this.current.startTick();
            if (this.trial.firstFrameAfterReceipt == null) {
               this.trial.firstFrameAfterReceipt = age;
            }

            if (!hilt) {
               if (age >= 0.0) {
                  this.trial.wrongClipFrames++;
               }
            } else {
               if (this.trial.firstDraw == null) {
                  this.trial.firstDraw = age;
               }

               if (this.trial.firstMotion == null && moved > 0.25) {
                  this.trial.firstMotion = age;
               }

               if (!(age < 5.0) && !(age >= 15.0)) {
                  LocalPlayer player = Minecraft.getInstance().player;
                  ComboOneMotion.Pose expected = new ClientTakes.Play(
                        "", "asta_hilt_check", age, yaw, CloverPlayerAnimations.rig(this.current), this.current, false
                     )
                     .body(player, at);
                  this.trial.authoredFrames++;
                  double error = Math.max(
                     degrees(expected.boneRotation(ARM), pose.boneRotation(ARM)), degrees(expected.boneRotation(FOREARM), pose.boneRotation(FOREARM))
                  );
                  this.trial.largestArmErrorDegrees = Math.max(this.trial.largestArmErrorDegrees, error);
                  if (age >= 10.0 && age < 11.0 && this.trial.contactSample == null) {
                     this.trial.contactSample = age;
                  }
               }
            }
         } else {
            if (!hilt) {
               this.idleArm.set(pose.boneRotation(ARM));
               this.idleForearm.set(pose.boneRotation(FOREARM));
               this.sawIdle = true;
            }
         }
      }
   }

   private static double degrees(Quaternionf a, Quaternionf b) {
      double dot = Math.abs(a.dot(b)) / Math.sqrt((double)a.lengthSquared() * b.lengthSquared());
      return Math.toDegrees(2.0 * Math.acos(Math.min(1.0, dot)));
   }

   @Override
   public void cleanup(Minecraft mc) {
      ClientCasts.removeListener(this.listener);
      CharacterRenderer.observeSwordDraws(null);
      if (this.savedQuest != null && mc.player != null && mc.getSingleplayerServer() != null) {
         try {
            HageQa.onServer(mc, player -> {
               player.setData(CloverQuests.QUEST_SAVE, this.savedQuest);
               QuestQa.load(player, null);
               CloverSkills.onContextChanged(player);
               return null;
            });
         } catch (Exception var3) {
            throw new IllegalStateException("Could not restore the combat fixture's quest state", var3);
         }

         this.savedQuest = null;
      }

      this.arena.cleanup(mc);
   }

   private static final class Trial {
      int number;
      long keyQueued;
      long press;
      long start;
      long received;
      Double firstFrameAfterPress;
      Double firstInputPose;
      Double firstInputMotion;
      Double firstFrameAfterReceipt;
      Double firstDraw;
      Double firstMotion;
      Double contactSample;
      int wrongClipFrames;
      int authoredFrames;
      double largestArmErrorDegrees;
   }
}
