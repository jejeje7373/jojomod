package com.blockclover.client.qa.scenario;

import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.combat.ClientComboOne;
import com.blockclover.client.combat.ClientMeleeLocomotion;
import com.blockclover.client.combat.ClientSwordLocomotion;
import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.combat.ComboOneChain;
import com.blockclover.combat.ComboOneMotion;
import com.blockclover.magic.CloverUnrealSword;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Vector3f;

public final class UnrealSwordLocomotionScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final String PREFIX = "ue_great_sword_s2_";
   private UnrealSwordScenario.SavedPlayer previous;
   private CameraType originalView;
   private boolean originalHud;
   private long baseline;
   private long settlingSince;
   private long movingAttackStart;
   private Vec3 origin;
   private long cadenceStart;
   private double lastPhase;
   private double sourceElapsed;
   private float wantedLook;
   private final SwordLocomotionTrace trace = new SwordLocomotionTrace();
   private final SwordRenderProbe renderedFrames = new SwordRenderProbe();
   private final SwordTurnResponseQa response = new SwordTurnResponseQa(this.renderedFrames);
   private volatile boolean restored;
   private final boolean gaitHandoffs;

   public UnrealSwordLocomotionScenario() {
      this(false);
   }

   public UnrealSwordLocomotionScenario(boolean gaitHandoffs) {
      this.gaitHandoffs = gaitHandoffs;
   }

   @Override
   public String description() {
      return this.gaitHandoffs
         ? "Grimoire sword carry and combat rear-side footwork, moving M1 release and return to empty hands"
         : "Equipped Demon-Slayer in third person: authored walking cadence, directional walk and fast-run transitions, turns and free look";
   }

   private static long draws(Minecraft mc) {
      CharacterRenderer.LocomotionDraws stats = CharacterRenderer.locomotionDraws();
      return stats.bodies();
   }

   private static String rendered(Minecraft mc) {
      CharacterRenderer.LocomotionDraws stats = CharacterRenderer.locomotionDraws();
      return stats.bodyClip();
   }

   private void awaitRender(ClientAudit.Script s, String label, String clip) {
      s.waitFor(label, GAME, 0.0F, 6.0F, mc -> draws(mc) > this.baseline && ("ue_great_sword_s2_" + clip).equals(rendered(mc)));
   }

   private static void showHud(Minecraft mc, boolean show) {
      if (mc.gui.hud.isHidden() == show) {
         mc.gui.hud.toggle();
      }
   }

   private void assertMount(ClientAudit.Script s, String name, boolean combat) {
      s.check(name, GAME, 0.0F, mc -> {
         ClientSwordLocomotion.Frame frame = ClientSwordLocomotion.sample(mc.player, 0.0F);
         if (frame != null && CloverUnrealSword.combatStance(mc.player) == combat) {
            Vector3f palm = new Vector3f(6.0F, 13.3F, 0.0F);
            Vector3f origin = new Vector3f();
            Vector3f normal = new Vector3f();
            frame.pose().transform("bipedRightForearm", palm, normal);
            frame.pose().sword(origin, normal);
            double gap = origin.distance(palm);
            s.log(name + " actual weapon origin to right palm " + gap + " px, clip " + frame.clipId());
            return combat ? gap < 0.3 : gap > 5.0;
         } else {
            return false;
         }
      });
   }

   private static void releaseMovement(Minecraft mc) {
      mc.options.keyUp.setDown(false);
      mc.options.keyDown.setDown(false);
      mc.options.keyLeft.setDown(false);
      mc.options.keyRight.setDown(false);
      mc.options.keySprint.setDown(false);
   }

   private boolean aligned(Minecraft mc, String idle) {
      ClientSwordLocomotion.Frame frame = ClientSwordLocomotion.sample(mc.player, 0.0F);
      if (frame != null && ("ue_great_sword_s2_" + idle).equals(frame.clipId())) {
         float visible = SwordLocomotionTrace.face(frame.pose(), frame.bodyYaw());
         float nativeFacing = SwordLocomotionTrace.face(ComboOneMotion.sampleLocomotion(frame.clipId(), frame.seconds()), mc.player.getYRot());
         return Math.abs(Mth.wrapDegrees(visible - nativeFacing)) < 4.0F;
      } else {
         return false;
      }
   }

   private void measureWalking(ClientAudit.Script s, String stance, String clip) {
      s.action(stance + "_begin_steady_walk_measurement", GAME, 0.0F, (mc, script) -> {
         ClientSwordLocomotion.Frame frame = ClientSwordLocomotion.sample(mc.player, 0.0F);
         this.cadenceStart = mc.level.getGameTime();
         this.origin = mc.player.position();
         this.lastPhase = frame.seconds();
         this.sourceElapsed = 0.0;
      });
      s.waitFor(stance + "_sample_complete_walk_cycle", GAME, 0.0F, 4.0F, mc -> {
         ClientSwordLocomotion.Frame frame = ClientSwordLocomotion.sample(mc.player, 0.0F);
         if (frame != null && ("ue_great_sword_s2_" + clip).equals(frame.clipId())) {
            double delta = frame.seconds() - this.lastPhase;
            if (delta < 0.0) {
               delta += ComboOneMotion.locomotionDuration(frame.clipId());
            }

            this.sourceElapsed += delta;
            this.lastPhase = frame.seconds();
            return mc.level.getGameTime() - this.cadenceStart >= 30L;
         } else {
            return false;
         }
      });
      s.check(
         stance + "_walk_uses_source_cadence",
         GAME,
         0.0F,
         mc -> {
            double elapsed = (mc.level.getGameTime() - this.cadenceStart) / 20.0;
            ClientSwordLocomotion.Frame frame = ClientSwordLocomotion.sample(mc.player, 0.0F);
            if (frame != null && ("ue_great_sword_s2_" + clip).equals(frame.clipId())) {
               double remaining = frame.seconds() - this.lastPhase;
               if (remaining < 0.0) {
                  remaining += ComboOneMotion.locomotionDuration(frame.clipId());
               }

               double measured = (this.sourceElapsed + remaining) / elapsed;
               double distance = mc.player.position().subtract(this.origin).horizontalDistance();
               double stride = ComboOneMotion.locomotionStride(frame.clipId()) * 0.9375 * mc.player.getScale();
               double estimatedOldRate = distance / elapsed * ComboOneMotion.locomotionDuration(frame.clipId()) / stride;
               s.log(
                  stance
                     + " forward walk: "
                     + (this.sourceElapsed + remaining)
                     + " source s over "
                     + elapsed
                     + " game s; "
                     + distance
                     + " blocks; clock "
                     + measured
                     + "x; distance-matched rate would be "
                     + estimatedOldRate
                     + "x; native stride "
                     + stride
                     + " blocks"
               );
               return Math.abs(measured - 1.0) < 0.015 && distance > 2.0 && !mc.player.isSprinting();
            } else {
               return false;
            }
         }
      );
   }

   private void fastRun(ClientAudit.Script s, String stance, String variant, String idle) {
      String fast = "run_fast" + variant;
      s.action(stance + "_walk_into_sprint", GAME, 0.0F, (mc, script) -> {
         this.baseline = draws(mc);
         mc.options.keyUp.setDown(true);
      });
      this.awaitRender(s, stance + "_second_walk_start", "walk" + variant + "_start_f_0");
      this.awaitRender(s, stance + "_second_walk_loop", "walk" + variant + "_loop_f_0");
      s.action(stance + "_press_sprint_while_walking", GAME, 0.0F, (mc, script) -> {
         this.trace.begin();
         mc.options.keySprint.setDown(true);
      });
      this.awaitRender(s, stance + "_fast_run_starts", fast + "_start");
      this.awaitRender(s, stance + "_fast_run_loop_on_real_sprint", fast + "_loop");
      s.capture(stance + "_fast_run_loop", GAME, 0.17F);
      s.check(stance + "_fast_start_meets_fast_loop_continuously", GAME, 0.0F, mc -> this.trace.finish(s, stance + " fast start"));
      s.check(stance + "_sprinting_in_loop", GAME, 0.0F, mc -> mc.player.isSprinting());
      s.action(stance + "_release_straight_sprint", GAME, 0.0F, (mc, script) -> {
         this.trace.begin();
         releaseMovement(mc);
      });
      this.awaitRender(s, stance + "_fast_run_stop", fast + "_stop");
      s.capture(stance + "_fast_run_stop", GAME, 0.27F);
      this.awaitRender(s, stance + "_fast_run_settled", idle);
      s.check(stance + "_fast_stop_pose_continuity", GAME, 0.25F, mc -> this.trace.finish(s, stance + " fast stop"));
      int side = variant.isEmpty() ? 1 : -1;
      String steer = side > 0 ? "r" : "l";
      s.action(stance + "_start_sprint_from_rest", GAME, 0.0F, (mc, script) -> {
         this.baseline = draws(mc);
         mc.options.keyUp.setDown(true);
         mc.options.keySprint.setDown(true);
      });
      this.awaitRender(s, stance + "_sprint_from_rest_start", fast + "_start");
      this.awaitRender(s, stance + "_sprint_from_rest_loop", fast + "_loop");
      s.waitFor(stance + "_curve_forward_into_lean_" + steer, GAME, 0.0F, 3.0F, mc -> {
         if (("ue_great_sword_s2_" + fast + "_lean_" + steer + "_loop").equals(rendered(mc))) {
            return true;
         } else {
            mc.player.setYRot(mc.player.getYRot() + side * 6);
            return false;
         }
      });
      this.awaitRender(s, stance + "_straighten_after_lean", fast + "_loop");
      s.action(stance + "_reverse_fast_run", GAME, 0.25F, (mc, script) -> {
         this.trace.begin();
         mc.player.setYRot(mc.player.getYRot() + side * 155);
      });
      this.awaitRender(s, stance + "_fast_running_turn_" + steer, fast + "_turn_" + steer);
      this.awaitRender(s, stance + "_resume_after_fast_turn", fast + "_loop");
      s.check(stance + "_running_turn_world_pose_continuity", GAME, 0.17F, mc -> this.trace.finish(s, stance + " running turn"));
      this.response.sprintReversals(s, stance, fast, side);
      s.action(stance + "_release_curved_sprint", GAME, 0.2F, (mc, script) -> releaseMovement(mc));
      this.awaitRender(s, stance + "_curved_sprint_brakes", fast + "_stop");
      this.awaitRender(s, stance + "_curved_sprint_still", idle);
   }

   private void strafeStop(ClientAudit.Script s, String stance, String variant, String idle) {
      String walk = "walk" + variant;
      s.action(stance + "_strafe_right", GAME, 0.22F, (mc, script) -> {
         this.baseline = draws(mc);
         mc.options.keyRight.setDown(true);
      });
      this.awaitRender(s, stance + "_native_strafe_start", walk + "_start_f_r_90");
      this.awaitRender(s, stance + "_native_strafe_loop", walk + "_loop_f_r_90");
      s.action(stance + "_release_strafe_and_look_aside", GAME, 0.2F, (mc, script) -> {
         this.trace.begin();
         this.wantedLook = mc.player.getYRot() + 32.0F;
         mc.options.keyRight.setDown(false);
         mc.player.setYRot(this.wantedLook);
      });
      this.awaitRender(s, stance + "_native_strafe_brake", walk + "_stop_f_r_90");
      s.capture(stance + "_strafe_braking", GAME, 0.26F);
      this.awaitRender(s, stance + "_strafe_returns_to_idle", idle);
      s.waitFor(
         stance + "_idle_faces_new_look",
         GAME,
         0.0F,
         4.0F,
         mc -> this.aligned(mc, idle) && Math.abs(Mth.wrapDegrees(mc.player.getYRot() - this.wantedLook)) < 1.0F
      );
      s.check(stance + "_strafe_stop_face_and_limbs_are_continuous", GAME, 0.2F, mc -> this.trace.finish(s, stance + " strafe stop"));
   }

   private void exerciseStance(ClientAudit.Script s, boolean combat) {
      String stance = combat ? "combat" : "carry";
      String variant = combat ? "_combat" : "";
      String idle = "idle" + variant;
      String walk = "walk" + variant;
      this.assertMount(s, stance + "_sword_socket", combat);
      s.capture(stance + "_idle_third_person", GAME, 0.27F);
      s.action(stance + "_walk_forward", GAME, 0.0F, (mc, script) -> {
         this.trace.begin();
         this.baseline = draws(mc);
         mc.options.keyUp.setDown(true);
      });
      this.awaitRender(s, stance + "_authored_walk_start", walk + "_start_f_0");
      this.awaitRender(s, stance + "_walk_loop_on_real_movement", walk + "_loop_f_0");
      s.capture(stance + "_walking", GAME, 0.15F);
      s.check(stance + "_walk_start_meets_loop_continuously", GAME, 0.0F, mc -> this.trace.finish(s, stance + " walk start"));
      this.measureWalking(s, stance, walk + "_loop_f_0");
      s.action(stance + "_release_walk", GAME, 0.0F, (mc, script) -> {
         this.trace.begin();
         releaseMovement(mc);
      });
      this.awaitRender(s, stance + "_authored_walk_stop", walk + "_stop_f_0");
      this.awaitRender(s, stance + "_walk_settles", idle);
      s.check(stance + "_walk_stop_pose_continuity", GAME, 0.25F, mc -> this.trace.finish(s, stance + " walk stop"));
      this.fastRun(s, stance, variant, idle);
      this.strafeStop(s, stance, variant, idle);
      this.rearFootwork(s, stance, walk, idle);
      s.action(stance + "_tap_forward", GAME, 0.3F, (mc, script) -> {
         this.trace.begin();
         this.baseline = draws(mc);
         mc.options.keyUp.setDown(true);
      });
      this.awaitRender(s, stance + "_tap_starts_walking", walk + "_start_f_0");
      s.action(stance + "_interrupt_early_walk_start", GAME, 0.0F, (mc, script) -> {
         ClientSwordLocomotion.Frame f = ClientSwordLocomotion.sample(mc.player, 0.0F);
         if (f == null || f.seconds() > 0.38) {
            script.fail(stance + " tap missed the start phase");
         }

         releaseMovement(mc);
      });
      this.awaitRender(s, stance + "_short_tap_brakes", walk + "_stop_f_0");
      if (combat) {
         s.action("interrupt_brake_with_right_strafe", GAME, 0.0F, (mc, script) -> mc.options.keyRight.setDown(true));
         this.awaitRender(s, "fresh_strafe_start_interrupts_the_combat_stop", walk + "_start_f_r_90");
         this.awaitRender(s, "resumed_combat_strafe_reaches_its_loop", walk + "_loop_f_r_90");
         s.check("repeat_input_remained_a_walk", GAME, 0.0F, mc -> !mc.player.isSprinting());
         s.action("release_restarted_walk", GAME, 0.15F, (mc, script) -> releaseMovement(mc));
         this.awaitRender(s, "restarted_strafe_brakes", walk + "_stop_f_r_90");
      }

      this.awaitRender(s, stance + "_short_tap_settles", idle);
      s.check(stance + "_short_tap_continuity", GAME, 0.2F, mc -> this.trace.finish(s, stance + " early release"));

      for (int delta : new int[]{90, -90, 175, -175}) {
         String clip = "turn" + variant + "_" + (Math.abs(delta) == 90 ? 90 : 180) + (delta > 0 ? "_r" : "_l");
         s.action("look_" + clip, GAME, 0.35F, (mc, script) -> {
            this.trace.begin();
            this.baseline = draws(mc);
            mc.player.setYRot(mc.player.getYRot() + delta);
         });
         this.awaitRender(s, "render_" + clip, clip);
         if (delta == 175) {
            s.capture(stance + "_turning_180", GAME, 0.55F);
         }

         this.awaitRender(s, "finish_" + clip, idle);
         s.check("seam_" + clip, GAME, 0.25F, mc -> this.trace.finish(s, clip));
      }
   }

   private void rearFootwork(ClientAudit.Script s, String stance, String walk, String idle) {
      s.action(stance + "_backpedal_diagonally", GAME, 0.0F, (mc, script) -> {
         this.baseline = draws(mc);
         mc.options.keyDown.setDown(true);
         mc.options.keyRight.setDown(true);
      });
      this.awaitRender(s, stance + "_back_right_stride", walk + "_loop_b_r_45");
      s.action(stance + "_keep_strafing_from_backpedal", GAME, 0.0F, (mc, script) -> mc.options.keyDown.setDown(false));
      this.awaitRender(s, stance + "_uses_rear_side_footwork", walk + "_loop_b_r_90");
      s.action(stance + "_release_rear_side_step", GAME, 0.0F, (mc, script) -> releaseMovement(mc));
      this.awaitRender(s, stance + "_plants_rear_side_foot", walk + "_stop_b_r_90");
      this.awaitRender(s, stance + "_settled_from_rear_side_step", idle);
   }

   private void movingStrikeExit(ClientAudit.Script s) {
      s.action("walk_before_moving_sword_strike", GAME, 0.0F, (mc, script) -> mc.options.keyUp.setDown(true));
      this.awaitRender(s, "walking_before_combat_strike", "walk_combat_loop_f_0");
      s.action("attack_with_forward_still_held", GAME, 0.0F, (mc, script) -> KeyMapping.click(mc.options.keyAttack.getKey()));
      s.waitFor("moving_sword_attack_owns_body", GAME, 0.0F, 4.0F, mc -> ClientComboOne.phase(mc.player.getId(), 0.0F) != null);
      s.action("record_moving_attack", GAME, 0.0F, (mc, script) -> this.movingAttackStart = CloverUnrealSword.start(mc.player).strikeTick());
      s.waitFor(
         "first_grounded_frame_after_moving_sword_attack",
         GAME,
         0.0F,
         5.0F,
         mc -> ClientComboOne.phase(mc.player.getId(), 0.0F) == null && ClientSwordLocomotion.sample(mc.player, 0.0F) != null
      );
      s.check("moving_attack_reenters_stride_without_replaying_launch", GAME, 0.0F, mc -> {
         ClientSwordLocomotion.Frame frame = ClientSwordLocomotion.sample(mc.player, 0.0F);
         long age = mc.level.getGameTime() - this.movingAttackStart;
         if (frame != null) {
            s.log("Post-M1 sword stride " + frame.clipId() + " at attack tick " + age);
         }

         return frame != null && frame.clipId().equals("ue_great_sword_s2_walk_combat_loop_f_0") && age >= 9L && age < 20L;
      });
      s.action("release_post_attack_walk", GAME, 0.0F, (mc, script) -> releaseMovement(mc));
      this.awaitRender(s, "post_attack_release_settles", "idle_combat");
   }

   private void unequip(ClientAudit.Script s) {
      s.action("unequip", GAME, 0.0F, (mc, script) -> {
         IntegratedServer server = mc.getSingleplayerServer();
         server.execute(() -> {
            ServerPlayer p = (ServerPlayer)server.getPlayerList().getPlayers().getFirst();
            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            p.inventoryMenu.broadcastChanges();
            this.restored = true;
         });
      });
      s.waitFor(
         "ordinary_rendering_restored",
         GAME,
         0.0F,
         5.0F,
         mc -> this.restored && !CloverUnrealSword.held(mc.player) && ClientSwordLocomotion.sample(mc.player, 0.0F) == null
      );
      s.waitFor(
         "sheathe_finishes_and_unarmed_body_is_drawn",
         GAME,
         0.0F,
         8.0F,
         mc -> ClientMeleeLocomotion.eligible(mc.player) && rendered(mc).startsWith("ue_melee_s2_")
      );
      s.action("watch_unequipped_renderer", GAME, 0.0F, (mc, script) -> {
         this.baseline = CharacterRenderer.worldSwordSubmits();
         this.settlingSince = mc.level.getGameTime();
      });
      s.waitFor("ordinary_frames_drawn", GAME, 0.0F, 3.0F, mc -> mc.level.getGameTime() - this.settlingSince >= 6L);
      s.check(
         "no_stale_sword_mesh_after_unequip",
         GAME,
         0.0F,
         mc -> CharacterRenderer.worldSwordSubmits() == this.baseline && rendered(mc).startsWith("ue_melee_s2_")
      );
   }

   @Override
   public void build(ClientAudit.Script s) {
      NeoForge.EVENT_BUS.addListener(this.trace::tick);
      this.renderedFrames.register();
      s.action("return_to_qa_world", ClientAudit.AnyScreen.class, 0.25F, (mc, script) -> {
         if (mc.player != null && mc.player.isDeadOrDying()) {
            mc.player.respawn();
         }
      });
      s.command("daylight", GAME, 0.25F, "time set noon");
      s.command("clear_skies", GAME, 0.25F, "weather clear");
      s.action("equip_in_ordinary_grounded_stance", GAME, 0.25F, (mc, script) -> {
         this.originalView = mc.options.getCameraType();
         this.originalHud = mc.gui.hud.isHidden();
         showHud(mc, false);
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         this.baseline = draws(mc);
         UnrealSwordScenario.equipAtQaSite(mc, stack -> this.previous = stack);
      });
      s.waitFor(
         "physical_player_on_ground_with_sword",
         GAME,
         0.0F,
         12.0F,
         mc -> CloverUnrealSword.held(mc.player) && mc.player.onGround() && !mc.player.isSpectator() && !mc.player.getAbilities().flying
      );
      s.action("aim_at_clear_horizon", GAME, 0.0F, (mc, script) -> mc.player.setXRot(-CloverClientConfig.cameraTilt() - 1));
      s.action(
         "record_grounded_player_state",
         GAME,
         0.0F,
         (mc, script) -> script.log(
            "Position "
               + mc.player.position()
               + ", held "
               + mc.player.getMainHandItem()
               + ", ground "
               + mc.player.onGround()
               + ", spectator "
               + mc.player.isSpectator()
               + ", flight "
               + mc.player.getAbilities().flying
               + ", stance "
               + CloverUnrealSword.combatStance(mc.player)
               + ", last body "
               + CharacterRenderer.locomotionDraws()
         )
      );
      this.awaitRender(s, "initial_drawn_grimoire_sword", "idle_combat");
      if (this.gaitHandoffs) {
         this.rearFootwork(s, "combat", "walk_combat", "idle_combat");
         this.movingStrikeExit(s);
         this.unequip(s);
         this.finish(s);
      } else {
         s.action("face_combat_pose", GAME, 0.0F, (mc, script) -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
         this.exerciseStance(s, true);
         this.movingStrikeExit(s);
         this.response.add(s, true);
         this.response.movingAttackEntry(s);
         s.action("crouch_uses_grimoire_mode_pose", GAME, 0.0F, (mc, script) -> mc.options.keyShift.setDown(true));
         s.waitFor(
            "grounded_crouch_falls_back",
            GAME,
            0.0F,
            5.0F,
            mc -> mc.player.isCrouching() && ClientSwordLocomotion.sample(mc.player, 0.0F) == null && !ClientSwordLocomotion.owns(mc.player)
         );
         s.action("stand_up", GAME, 0.0F, (mc, script) -> {
            this.baseline = draws(mc);
            mc.options.keyShift.setDown(false);
         });
         this.awaitRender(s, "standing_restores_combat_pose", "idle_combat");
         s.action("attack_directly_from_combat_idle", GAME, 0.0F, (mc, script) -> {
            this.renderedFrames.begin();
            KeyMapping.click(mc.options.keyAttack.getKey());
         });
         s.waitFor(
            "attack_takes_priority_over_walk_and_draw",
            GAME,
            0.0F,
            5.0F,
            mc -> ClientComboOne.phase(mc.player.getId(), 0.0F) != null
               && CloverUnrealSword.combatStance(mc.player)
               && ClientSwordLocomotion.sample(mc.player, 0.0F) == null
         );
         s.check("standing_carry_attack_entry_uses_visible_player_pose", GAME, 0.32F, mc -> this.renderedFrames.finish(s, "standing combat -> first attack"));
         s.waitFor("single_strike_at_late_recovery", GAME, 0.0F, 5.0F, mc -> {
            ComboOneChain.Phase p = ClientComboOne.phase(mc.player.getId(), 0.0F);
            return p != null && p.strike() == 0 && p.localSeconds() >= 1.65;
         });
         s.action("look_away_before_attack_finishes", GAME, 0.0F, (mc, script) -> {
            this.trace.begin();
            this.renderedFrames.begin();
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            this.wantedLook = mc.player.getYRot() + 80.0F;
            mc.player.setYRot(this.wantedLook);
         });
         s.check(
            "attack_keeps_its_facing_while_camera_looks_away",
            GAME,
            0.19F,
            mc -> ClientComboOne.phase(mc.player.getId(), 0.0F) != null
               && Math.abs(Mth.wrapDegrees(mc.player.getYRot() - ClientComboOne.startYaw(mc.player.getId()))) > 70.0F
               && Math.abs(Mth.wrapDegrees(mc.gameRenderer.mainCamera().yRot() - this.wantedLook)) < 3.0F
         );
         s.waitFor(
            "attack_yields_to_grounded_motion",
            GAME,
            0.0F,
            5.0F,
            mc -> ClientComboOne.phase(mc.player.getId(), 0.0F) == null && ClientSwordLocomotion.sample(mc.player, 0.0F) != null
         );
         s.waitFor(
            "idle_turns_to_the_players_current_look",
            GAME,
            0.3F,
            5.0F,
            mc -> this.aligned(mc, "idle_combat") && Math.abs(Mth.wrapDegrees(mc.player.getYRot() - this.wantedLook)) < 1.0F
         );
         s.check("attack_release_face_and_limbs_are_continuous", GAME, 0.2F, mc -> {
            boolean tickSeams = this.trace.finish(s, "late attack look and idle");
            boolean rendered = this.renderedFrames.finish(s, "last attack pose through the grounded turn");
            return tickSeams && rendered;
         });
         this.unequip(s);
         this.finish(s);
      }
   }

   private void finish(ClientAudit.Script s) {
      UnrealSwordScenario.restoreHand(s, () -> this.previous);
      s.action("restore_view", GAME, 0.0F, (mc, script) -> {
         this.renderedFrames.close();
         mc.options.setCameraType(this.originalView);
         showHud(mc, !this.originalHud);
      });
      s.done(GAME, 0.0F);
   }
}
