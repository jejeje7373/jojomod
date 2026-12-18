package com.blockclover.client.qa.scenario;

import com.blockclover.client.combat.ClientComboOne;
import com.blockclover.client.combat.ClientSwordLocomotion;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.combat.ComboOneChain;
import com.blockclover.combat.ComboOneMotion;
import com.blockclover.combat.GreatswordTravel;
import com.blockclover.combat.StrikeExitBlend;
import com.blockclover.magic.CloverUnrealSword;
import java.io.IOException;
import java.nio.file.Files;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

public final class AstaSwordBlendScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final double DEGREES = 14.0;
   private static final double PIXELS = 3.5;
   private UnrealSwordScenario.SavedPlayer saved;
   private CameraType oldView;
   private boolean recording;
   private CloverUnrealSword.Start stroke;
   private ComboOneMotion.Pose previous;
   private float previousYaw;
   private double previousAt;
   private long pressTick;
   private double worstDeg;
   private double worstPx;
   private double worstOwnDeg;
   private double worstOwnPx;
   private double excess;
   private String worstAt = "";
   private String label = "";
   private int gaitKind;
   @Nullable
   private ClientSwordLocomotion.Frame shownFrame;
   private final StringBuilder trace = new StringBuilder("case,ticks_after_press,deg,joint,px,strike_deg,gait_deg,clip,seconds\n");
   private int frames;
   private int failures;

   @Override
   public String description() {
      return "Sword strike -> walk / sprint exit blend: per-frame pose jump for five strikes and the running thrust";
   }

   private static void keys(Minecraft mc, boolean forward, boolean sprint) {
      mc.options.keyUp.setDown(forward);
      mc.options.keySprint.setDown(sprint);
   }

   private static int release(CloverUnrealSword.Start st) {
      return st.runAttack() ? 9 : ComboOneChain.releaseTick(st.strike());
   }

   private ComboOneMotion.Pose shown(Minecraft mc, float partial, float[] yaw) {
      LocalPlayer p = mc.player;
      ComboOneChain.Phase phase = ClientComboOne.phase(p.getId(), partial);
      this.shownFrame = null;
      if (phase != null) {
         yaw[0] = ClientComboOne.bodyYaw(p.getId(), partial);
         return ComboOneMotion.sampleInPlace(phase);
      } else {
         ClientSwordLocomotion.Frame frame = ClientSwordLocomotion.sample(p, partial);
         this.shownFrame = frame;
         if (frame == null) {
            return null;
         } else {
            yaw[0] = frame.bodyYaw();
            return frame.pose();
         }
      }
   }

   private ComboOneMotion.Pose strikeAt(double at) {
      if (this.stroke.runAttack()) {
         return ComboOneMotion.sampleLocomotion(
            "ue_great_sword_s2_run_attack_02", Math.clamp(this.stroke.sourceAge(at) / 20.0, 0.0, GreatswordTravel.duration("ue_great_sword_s2_run_attack_02"))
         );
      } else {
         ComboOneChain.Phase phase = this.stroke.phase(at);
         return phase == null ? null : ComboOneMotion.sampleInPlace(phase);
      }
   }

   private void sample(Minecraft mc) {
      long tick = mc.level.getGameTime();

      for (int k = 0; k < 3; k++) {
         float partial = k / 3.0F;
         double at = (float)tick + partial;
         float[] yaw = new float[]{0.0F};
         ComboOneMotion.Pose pose = this.shown(mc, partial, yaw);
         if (pose == null) {
            this.previous = null;
         } else {
            if (this.previous != null && at > this.previousAt) {
               double[] j = StrikeExitBlend.jump(this.previous, this.previousYaw, pose, yaw[0]);
               double ownDeg = 0.0;
               double ownPx = 0.0;
               ComboOneMotion.Pose a = this.strikeAt(this.previousAt);
               ComboOneMotion.Pose b = this.strikeAt(at);
               if (a != null && b != null) {
                  double[] own = StrikeExitBlend.jump(a, 0.0F, b, 0.0F);
                  ownDeg = own[0];
                  ownPx = own[1];
               }

               double[] gait = new double[]{0.0, 0.0};
               if (this.shownFrame != null && this.shownFrame.clipId().startsWith("ue_great_sword_s2_")) {
                  String clip = this.shownFrame.clipId();
                  double sec = this.shownFrame.seconds();
                  double length = ComboOneMotion.locomotionDuration(clip);
                  double before = ((sec - (at - this.previousAt) / 20.0) % length + length) % length;
                  gait = StrikeExitBlend.jump(ComboOneMotion.sampleLocomotion(clip, before, true), 0.0F, ComboOneMotion.sampleLocomotion(clip, sec, true), 0.0F);
               }

               double var25 = Math.max(ownDeg, gait[0]);
               ownPx = Math.max(ownPx, gait[1]) + 26.0 * Math.toRadians(Math.abs(Mth.wrapDegrees(yaw[0] - this.previousYaw)));
               this.frames++;
               double age = at - this.pressTick;
               this.trace
                  .append(
                     String.format(
                        "%s,%.2f,%.2f,%d,%.2f,%.2f,%.2f,%s,%.3f%n",
                        this.label,
                        age,
                        j[0],
                        (int)j[2],
                        j[1],
                        ownDeg,
                        gait[0],
                        this.shownFrame == null ? "strike" : this.shownFrame.clipId().replace("ue_great_sword_s2_", ""),
                        this.shownFrame == null ? 0.0 : this.shownFrame.seconds()
                     )
                  );
               boolean exitWindow = age >= -0.5 && age <= StrikeExitBlend.upperTicks(this.gaitKind) + 1;
               double over = !exitWindow ? 0.0 : Math.max(j[0] - var25 - 14.0, j[1] - ownPx - 3.5);
               if (j[0] > this.worstDeg) {
                  this.worstDeg = j[0];
               }

               if (j[1] > this.worstPx) {
                  this.worstPx = j[1];
               }

               this.worstOwnDeg = Math.max(this.worstOwnDeg, var25);
               this.worstOwnPx = Math.max(this.worstOwnPx, ownPx);
               if (over > this.excess) {
                  this.excess = over;
                  this.worstAt = String.format(
                     "tick %+.2f after press: %.1f deg (joint %d) %.2f px (takes %.1f deg %.2f px), clip %s",
                     age,
                     j[0],
                     (int)j[2],
                     j[1],
                     var25,
                     ownPx,
                     this.shownFrame == null ? "strike" : this.shownFrame.clipId()
                  );
               }
            }

            this.previous = pose;
            this.previousYaw = yaw[0];
            this.previousAt = at;
         }
      }
   }

   private void exitCase(ClientAudit.Script s, String label, int strike, boolean run, int offset, boolean sprint) {
      s.waitFor(
         label + "_rest",
         GAME,
         0.1F,
         8.0F,
         mc -> CloverUnrealSword.start(mc.player).strike() < 0 && mc.player.onGround() && mc.player.getDeltaMovement().horizontalDistance() < 0.02
      );
      if (run) {
         s.action(label + "_sprint", GAME, 0.0F, (mc, script) -> {
            mc.player.setYRot(0.0F);
            mc.player.setXRot(-15.0F);
            keys(mc, true, true);
         });
         s.waitFor(label + "_sprinting", GAME, 0.1F, 5.0F, mc -> mc.player.isSprinting() && mc.player.getZ() - mc.player.zo > 0.2);
         s.action(label + "_thrust", GAME, 0.0F, (mc, script) -> {
            mc.options.keyAttack.setDown(true);
            KeyMapping.click(mc.options.keyAttack.getKey());
         });
         s.waitFor(label + "_thrusting", GAME, 0.0F, 4.0F, mc -> CloverUnrealSword.start(mc.player).runAttack());
         s.action(label + "_lift_m1", GAME, 0.0F, (mc, script) -> mc.options.keyAttack.setDown(false));
         s.action(label + "_let_go", GAME, 0.0F, (mc, script) -> keys(mc, false, false));
      } else {
         s.action(label + "_m1", GAME, 0.0F, (mc, script) -> KeyMapping.click(mc.options.keyAttack.getKey()));

         for (int j = 1; j <= strike; j++) {
            int queued = j;
            s.waitFor(label + "_strike_" + j, GAME, 0.0F, 4.0F, mc -> {
               CloverUnrealSword.Start st = ClientComboOne.displayed(mc.player, mc.level.getGameTime());
               return st.strike() == queued - 1 && st.sourceAge(mc.level.getGameTime()) >= 3.0;
            });
            s.action(label + "_queue_" + (j + 1), GAME, 0.0F, (mc, script) -> KeyMapping.click(mc.options.keyAttack.getKey()));
         }
      }

      s.waitFor(label + "_at_exit_tick", GAME, 0.0F, 5.0F, mc -> {
         CloverUnrealSword.Start st = ClientComboOne.displayed(mc.player, mc.level.getGameTime());
         boolean ours = run ? st.runAttack() : st.strike() == strike && !st.runAttack();
         if (ours && this.stroke == null) {
            this.stroke = st;
            this.label = label;
            this.gaitKind = sprint ? 2 : 0;
            this.recording = true;
            this.previous = null;
            this.worstDeg = this.worstPx = this.worstOwnDeg = this.worstOwnPx = this.excess = 0.0;
            this.worstAt = "";
            this.frames = 0;
         }

         return ours && st.sourceAge(mc.level.getGameTime()) >= release(st) + offset - 1;
      });
      s.action(label + "_press", GAME, 0.0F, (mc, script) -> {
         this.pressTick = mc.level.getGameTime();
         keys(mc, true, sprint);
      });
      s.waitFor(label + "_exit_window", GAME, 0.0F, 4.0F, mc -> mc.level.getGameTime() >= this.pressTick + 14L);
      s.action(
         label + "_measure",
         GAME,
         0.0F,
         (mc, script) -> {
            this.recording = false;
            this.stroke = null;
            keys(mc, false, false);
            boolean ok = this.frames >= 30 && this.excess <= 0.0;
            if (!ok) {
               this.failures++;
            }

            HageQa.result(
               script,
               label,
               ok,
               String.format(
                  "%d frames, worst %.1f deg %.2f px per frame (takes %.1f deg %.2f px); largest excess %s",
                  this.frames,
                  this.worstDeg,
                  this.worstPx,
                  this.worstOwnDeg,
                  this.worstOwnPx,
                  this.worstAt.isEmpty() ? "none" : this.worstAt
               )
            );
         }
      );
   }

   @Override
   public void build(ClientAudit.Script s) {
      NeoForge.EVENT_BUS.addListener(event -> {
         Minecraft mc = Minecraft.getInstance();
         if (this.recording && mc.player != null && mc.level != null && !mc.isPaused()) {
            this.sample(mc);
         }
      });
      s.action("equip_at_qa_lane", GAME, 0.25F, (mc, script) -> {
         this.oldView = mc.options.getCameraType();
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         UnrealSwordScenario.equipAtQaSite(mc, item -> this.saved = item);
      });
      s.waitFor("owner_equipped_and_grounded", GAME, 0.2F, 12.0F, mc -> CloverUnrealSword.held(mc.player) && mc.player.onGround() && !mc.player.isDeadOrDying());

      for (int strike = 0; strike < ComboOneChain.COUNT; strike++) {
         this.exitCase(s, "strike" + (strike + 1) + "_walk_at_release", strike, false, 0, false);
         this.exitCase(s, "strike" + (strike + 1) + "_sprint_at_release", strike, false, 0, true);
         this.exitCase(s, "strike" + (strike + 1) + "_walk_late", strike, false, 5, false);
      }

      this.exitCase(s, "run_thrust_walk_at_release", -1, true, 0, false);
      this.exitCase(s, "run_thrust_sprint_late", -1, true, 4, true);
      s.waitFor("frames_rest", GAME, 0.1F, 8.0F, mc -> CloverUnrealSword.start(mc.player).strike() < 0 && mc.player.onGround());

      for (boolean sprint : new boolean[]{false, true}) {
         String name = sprint ? "strike3_sprint" : "strike3_walk";
         s.action(name + "_m1", GAME, 0.2F, (mc, script) -> KeyMapping.click(mc.options.keyAttack.getKey()));
         s.waitFor(
            name + "_s2",
            GAME,
            0.0F,
            4.0F,
            mc -> ClientComboOne.displayed(mc.player, mc.level.getGameTime()).strike() == 0
               && ClientComboOne.displayed(mc.player, mc.level.getGameTime()).sourceAge(mc.level.getGameTime()) >= 3.0
         );
         s.action(name + "_q2", GAME, 0.0F, (mc, script) -> KeyMapping.click(mc.options.keyAttack.getKey()));
         s.waitFor(
            name + "_s3",
            GAME,
            0.0F,
            4.0F,
            mc -> ClientComboOne.displayed(mc.player, mc.level.getGameTime()).strike() == 1
               && ClientComboOne.displayed(mc.player, mc.level.getGameTime()).sourceAge(mc.level.getGameTime()) >= 3.0
         );
         s.action(name + "_q3", GAME, 0.0F, (mc, script) -> KeyMapping.click(mc.options.keyAttack.getKey()));
         s.waitFor(name + "_release", GAME, 0.0F, 5.0F, mc -> {
            CloverUnrealSword.Start st = ClientComboOne.displayed(mc.player, mc.level.getGameTime());
            return st.strike() == 2 && st.sourceAge(mc.level.getGameTime()) >= ComboOneChain.releaseTick(2) - 1;
         });
         s.action(name + "_go", GAME, 0.0F, (mc, script) -> keys(mc, true, sprint));
         s.capture(name + "_exit_tick3", GAME, 0.15F);
         s.capture(name + "_exit_tick6", GAME, 0.3F);
         s.action(name + "_stop", GAME, 0.2F, (mc, script) -> keys(mc, false, false));
         s.waitFor(
            name + "_rest", GAME, 0.1F, 8.0F, mc -> CloverUnrealSword.start(mc.player).strike() < 0 && mc.player.getDeltaMovement().horizontalDistance() < 0.02
         );
      }

      s.check("all_exits_within_gate", GAME, 0.0F, mc -> {
         s.log("Exit blend cases over the gate: " + this.failures);

         try {
            Files.writeString(s.output().resolve("asta-sword-blend.csv"), this.trace);
         } catch (IOException var4) {
            s.log("trace not written: " + var4);
         }

         return this.failures == 0;
      });
      s.action("restore_view", GAME, 0.0F, (mc, script) -> mc.options.setCameraType(this.oldView));
      UnrealSwordScenario.restoreHand(s, () -> this.saved);
      s.done(GAME, 0.0F);
   }
}
