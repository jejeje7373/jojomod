package com.blockclover.client.qa.scenario;

import com.blockclover.aim.CloverAimMath;
import com.blockclover.client.camera.CloverFollowCamera;
import com.blockclover.client.camera.CloverShoulderAim;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.combat.ComboOneChain;
import com.blockclover.combat.ComboOneMotion;
import com.blockclover.magic.CloverSwordGuard;
import com.blockclover.magic.CloverUnrealSword;
import java.lang.reflect.Method;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Vector3f;

public final class UnrealSwordFacingScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final String PREFIX = "ue_great_sword_s2_";
   private final SwordRenderProbe probe = new SwordRenderProbe();
   private final Map<BlockPos, BlockState> originals = new LinkedHashMap<>();
   private UnrealSwordScenario.SavedPlayer saved;
   private CameraType previousView;
   private boolean hiddenHud;
   private Vec3 feet;
   private Vec3 blockPoint;
   private Vec3 personPoint;
   private Vec3 walkStart;
   private BlockPos block;
   private BlockPos behind;
   private int person = -1;
   private int samples;
   private final int[] streak = new int[]{0};
   private double walkHead;
   private double walkBody;
   private double walkPitch;
   private float beforeTurn;
   private float clickYaw;
   private float cameraBefore;
   private long pivotTick;
   private float sprintFace;
   private float sprintLook;
   private int strafeTicks;

   @Override
   public String description() {
      return "Painted Demon-Slayer player faces the real shoulder-crosshair block or obstructing body while camera and strikes remain free";
   }

   private static float off(float a, float b) {
      return Math.abs(Mth.wrapDegrees(a - b));
   }

   private boolean aimed(Minecraft mc, Vec3 at) {
      return ShoulderAimScenario.aimAt(mc, at, this.streak, false);
   }

   private void followWhileWalking(Minecraft mc) {
      Camera cam = mc.gameRenderer.mainCamera();
      Vec3 delta = this.personPoint.subtract(mc.player.getEyePosition());
      Vec3 renderEye = mc.player.getEyePosition(mc.getDeltaTracker().getGameTimeDeltaPartialTick(false));
      Vec3 offset = cam.position().subtract(renderEye);
      double yaw = Math.toRadians(cam.yRot());
      double shoulder = -offset.x * Math.cos(yaw) - offset.z * Math.sin(yaw);
      this.aimed(mc, this.personPoint);
      float targetYaw = CloverAimMath.rotation(delta)[0];
      float mouseYaw = targetYaw - (float)Math.toDegrees(Math.asin(Math.clamp(shoulder / delta.horizontalDistance(), -1.0, 1.0)));
      mc.player.setYRot(mouseYaw);
      mc.player.yRotO = mouseYaw;
   }

   private void place(Minecraft mc, BlockPos pos, BlockState state) throws Exception {
      HageQa.onServer(mc, p -> {
         this.originals.putIfAbsent(pos, p.level().getBlockState(pos));
         return p.level().setBlockAndUpdate(pos, state);
      });
   }

   private void restore(ServerLevel level) {
      Entity entity = level.getEntity(this.person);
      if (entity instanceof ArmorStand) {
         entity.discard();
      }

      this.person = -1;
      this.originals.forEach((pos, state) -> level.setBlockAndUpdate(pos, state));
      this.originals.clear();
   }

   private boolean picked(Minecraft mc, boolean body) {
      return body
         ? mc.hitResult instanceof EntityHitResult hitx && hitx.getEntity().getId() == this.person
         : mc.hitResult instanceof BlockHitResult hit && hit.getBlockPos().equals(this.block);
   }

   private UnrealSwordFacingScenario.Facing facing(Minecraft mc) {
      SwordRenderProbe.Draw draw = this.probe.last();
      if (draw != null && !(mc.level.getGameTime() - draw.time() > 2.0)) {
         Vec3 target = CloverShoulderAim.target(mc.player, 1.0F);
         if (target == null) {
            return null;
         } else {
            float[] aim = CloverAimMath.rotation(target.subtract(mc.player.getEyePosition()));
            float pitch = (float)(-Math.toDegrees(Math.asin(Math.clamp(draw.front().y, -1.0F, 1.0F))));
            Vector3f nativeChest = new Vector3f(0.0F, 0.0F, -1.0F);
            if (draw.strike() < 0) {
               ComboOneMotion.sampleLocomotion("ue_great_sword_s2_" + draw.clip(), 0.0).transform("bipedBody", new Vector3f(0.0F, 19.0F, 0.0F), nativeChest);
            }

            return new UnrealSwordFacingScenario.Facing(
               aim[0],
               aim[1],
               draw.face(),
               pitch,
               draw.body(),
               draw.chest(),
               (float)Math.toDegrees(Math.atan2(nativeChest.x, -nativeChest.z)),
               mc.gameRenderer.mainCamera().yRot(),
               draw.clip()
            );
         }
      } else {
         return null;
      }
   }

   private void settled(ClientAudit.Script s, String label, boolean entity) {
      s.check(
         label,
         GAME,
         0.65F,
         mc -> {
            UnrealSwordFacingScenario.Facing f = this.facing(mc);
            if (f == null) {
               return false;
            } else {
               s.log(label + ": " + f.describe());
               return CloverFollowCamera.owns(mc.gameRenderer.mainCamera())
                  && this.picked(mc, entity)
                  && off(f.camera, mc.player.getYRot()) < 0.1
                  && off(f.camera, f.yaw) > 20.0F
                  && off(f.head, f.yaw) < 3.0F
                  && Math.abs(f.pitch - f.headPitch) < 3.0F
                  && off(f.body, f.yaw) < 6.0F
                  && off(f.chest, f.yaw + f.authoredChest) < 12.0F;
            }
         }
      );
   }

   private boolean seesFloor(Minecraft mc) {
      Camera cam = mc.gameRenderer.mainCamera();
      Vec3 forward = new Vec3(cam.forwardVector());
      Vec3 start = CloverAimMath.rayStart(cam.position(), forward, mc.player.getEyePosition());
      BlockHitResult hit = mc.level.clip(new ClipContext(start, start.add(forward.scale(96.0)), Block.COLLIDER, Fluid.NONE, mc.player));
      return hit.getType() == Type.BLOCK && hit.getDirection() == Direction.UP && Math.abs(hit.getLocation().y - mc.player.getY()) < 0.3 && cam.xRot() > 12.0F;
   }

   private void groundSteering(ClientAudit.Script s) {
      s.action("sprint_on_open_ground_at_default_camera_tilt", GAME, 0.2F, (mc, script) -> HageQa.onServer(mc, p -> {
         this.restore(p.level());
         return p.teleportTo(p.level(), this.feet.x, this.feet.y, this.feet.z, Set.of(), 0.0F, 0.0F, true);
      }));
      s.action("press_forward_and_sprint", GAME, 0.35F, (mc, script) -> {
         mc.player.setYRot(0.0F);
         mc.player.setXRot(0.0F);
         mc.options.keyUp.setDown(true);
         mc.options.keySprint.setDown(true);
      });
      s.waitFor(
         "running_on_real_floor_hit",
         GAME,
         0.0F,
         5.0F,
         mc -> mc.player.isSprinting() && this.probe.last().clip().equals("run_fast_combat_loop") && this.seesFloor(mc)
      );
      s.action("look_right_155_while_holding_sprint", GAME, 0.0F, (mc, script) -> {
         this.pivotTick = mc.level.getGameTime();
         this.sprintFace = this.probe.last().face();
         this.sprintLook = mc.player.getYRot() + 155.0F;
         mc.player.setYRot(this.sprintLook);
      });
      s.waitFor(
         "visible_run_fast_right_pivot_over_floor",
         GAME,
         0.0F,
         0.4F,
         mc -> this.probe.last().clip().equals("run_fast_combat_turn_r") && Mth.wrapDegrees(this.probe.last().face() - this.sprintFace) > 2.0F
      );
      s.check(
         "actual_pivot_responded_within_five_ticks",
         GAME,
         0.0F,
         mc -> {
            SwordRenderProbe.Draw drawn = this.probe.last();
            double elapsed = drawn.time() - this.pivotTick;
            s.log(
               String.format(
                  Locale.ROOT,
                  "155-degree sprint input over floor: %s at %.2f ticks, painted face %.1f to %.1f, look %.1f",
                  drawn.clip(),
                  elapsed,
                  this.sprintFace,
                  drawn.face(),
                  this.sprintLook
               )
            );
            return drawn.clip().equals("run_fast_combat_turn_r") && elapsed <= 5.5 && this.seesFloor(mc);
         }
      );
      s.action("release_sprint_into_left_strafe", GAME, 0.0F, (mc, script) -> {
         mc.options.keySprint.setDown(false);
         mc.options.keyUp.setDown(false);
         mc.options.keyLeft.setDown(true);
      });
      s.waitFor(
         "sustained_walks_sideways_with_ground_under_reticle",
         GAME,
         0.0F,
         5.0F,
         mc -> {
            Vec3 delta = mc.player.position().subtract(mc.player.xo, mc.player.yo, mc.player.zo);
            double yaw = Math.toRadians(this.sprintLook);
            double alongLeft = delta.x * Math.cos(yaw) + delta.z * Math.sin(yaw);
            boolean walking = !mc.player.isSprinting()
               && this.probe.last().clip().equals("walk_combat_loop_f_l_90")
               && delta.horizontalDistance() > 0.14
               && delta.horizontalDistance() < 0.255
               && alongLeft > delta.horizontalDistance() * 0.94
               && this.seesFloor(mc);
            this.strafeTicks = walking ? this.strafeTicks + 1 : 0;
            return this.strafeTicks >= 5;
         }
      );
      s.action("release_ground_steering_keys", GAME, 0.0F, (mc, script) -> mc.options.keyLeft.setDown(false));
   }

   @Override
   public void build(ClientAudit.Script s) {
      this.probe.register();
      NeoForge.EVENT_BUS.addListener(e -> this.restore(e.getServer().overworld()));
      s.action("equip_jointed_grimoire_sword", GAME, 0.25F, (mc, script) -> {
         this.previousView = mc.options.getCameraType();
         this.hiddenHud = mc.gui.hud.isHidden();
         if (this.hiddenHud) {
            mc.gui.hud.toggle();
         }

         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         UnrealSwordScenario.equipAtQaSite(mc, p -> this.saved = p);
      });
      s.waitFor(
         "painted_carry_idle_submitted",
         GAME,
         0.0F,
         6.0F,
         mc -> CloverUnrealSword.held(mc.player) && mc.player.onGround() && this.probe.last() != null && this.probe.last().clip().equals("idle")
      );
      s.action("place_high_close_block", GAME, 0.0F, (mc, script) -> {
         this.feet = mc.player.position();
         this.block = BlockPos.containing(this.feet).offset(1, 2, 2);
         this.blockPoint = new Vec3(this.block.getX() + 0.5, this.block.getY() + 0.68, this.block.getZ() + 0.002);
         this.place(mc, this.block, Blocks.GOLD_BLOCK.defaultBlockState());
      });
      s.waitFor("camera_crosshair_hits_elevated_block", GAME, 0.15F, 7.0F, mc -> this.aimed(mc, this.blockPoint) && this.picked(mc, false));
      this.settled(s, "painted_idle_eyes_and_chest_face_high_block", false);
      s.check(
         "elevated_target_requires_real_neck_pitch",
         GAME,
         0.05F,
         mc -> this.facing(mc) != null && this.facing(mc).pitch < -18.0F && this.probe.last().clip().equals("idle")
      );
      s.capture("sword_facing_block", GAME, 0.1F);
      s.action("place_off_axis_training_target", GAME, 0.05F, (mc, script) -> {
         this.beforeTurn = this.probe.last().face();
         this.place(mc, this.block, this.originals.get(this.block));
         Vec3 center = this.feet.add(-0.7, 0.0, -2.0);
         this.personPoint = center.add(0.0, 1.25, 0.0);
         this.person = HageQa.onServer(mc, p -> {
            ArmorStand stand = new ArmorStand(p.level(), center.x, center.y, center.z);
            stand.getAttribute(Attributes.SCALE).setBaseValue(1.4);
            stand.setNoGravity(true);
            stand.setInvulnerable(true);
            stand.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.GOLDEN_HELMET));
            stand.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
            p.level().addFreshEntity(stand);
            return stand.getId();
         });
         this.streak[0] = 0;
         float yaw = CloverAimMath.rotation(this.personPoint.subtract(mc.player.getEyePosition()))[0];
         mc.player.setYRot(yaw + 30.0F);
      });
      s.waitFor("camera_retargets_entity_after_large_turn", GAME, 0.2F, 7.0F, mc -> this.aimed(mc, this.personPoint) && this.picked(mc, true));
      s.action("place_occluded_block_on_same_ray", GAME, 0.1F, (mc, script) -> {
         Vec3 direction = new Vec3(mc.gameRenderer.mainCamera().forwardVector());
         this.behind = BlockPos.containing(this.personPoint.add(direction.scale(3.0)));
         this.place(mc, this.behind, Blocks.EMERALD_BLOCK.defaultBlockState());
      });
      this.settled(s, "painted_idle_faces_obstructing_entity", true);
      s.check(
         "large_yaw_rotates_onto_nearer_pick",
         GAME,
         0.0F,
         mc -> {
            Camera camera = mc.gameRenderer.mainCamera();
            BlockHitResult hit = mc.level
               .clip(
                  new ClipContext(camera.position(), camera.position().add(new Vec3(camera.forwardVector()).scale(15.0)), Block.OUTLINE, Fluid.NONE, mc.player)
               );
            return this.picked(mc, true) && hit.getBlockPos().equals(this.behind) && off(this.probe.last().face(), this.beforeTurn) > 115.0F;
         }
      );
      s.action("strafe_while_keeping_target_under_reticle", GAME, 0.1F, (mc, script) -> {
         this.walkStart = mc.player.position();
         mc.options.keyLeft.setDown(true);
         mc.options.keyUp.setDown(true);
      });
      s.waitFor("measure_walk_submissions", GAME, 0.0F, 4.0F, mc -> {
         this.followWhileWalking(mc);
         UnrealSwordFacingScenario.Facing f = this.facing(mc);
         if (f != null && this.picked(mc, true) && f.clip.contains("walk") && mc.player.position().distanceTo(this.walkStart) > 0.12) {
            this.samples++;
            this.walkHead = Math.max(this.walkHead, (double)off(f.head, f.yaw));
            this.walkPitch = Math.max(this.walkPitch, (double)Math.abs(f.headPitch - f.pitch));
            this.walkBody = Math.max(this.walkBody, (double)off(f.body, f.yaw));
         }

         return mc.player.position().distanceTo(this.walkStart) > 1.9;
      });
      s.action("release_strafe", GAME, 0.0F, (mc, script) -> {
         mc.options.keyLeft.setDown(false);
         mc.options.keyUp.setDown(false);
      });
      s.check(
         "moving_painted_face_tracks_real_target",
         GAME,
         0.0F,
         mc -> {
            s.log(
               "Near target during strafe: "
                  + this.samples
                  + " moving samples, largest face yaw/pitch error "
                  + this.walkHead
                  + "/"
                  + this.walkPitch
                  + " and body yaw error "
                  + this.walkBody
            );
            return this.samples >= 5 && this.walkHead < 17.0 && this.walkPitch < 15.0 && this.walkBody < 24.0;
         }
      );
      s.action("return_to_test_mark", GAME, 0.1F, (mc, script) -> {
         HageQa.onServer(mc, p -> p.teleportTo(p.level(), this.feet.x, this.feet.y, this.feet.z, Set.of(), p.getYRot(), 0.0F, true));
         this.streak[0] = 0;
      });
      s.waitFor("guard_target_recentred", GAME, 0.3F, 7.0F, mc -> this.aimed(mc, this.personPoint) && this.picked(mc, true));
      s.action("hold_guard_on_target", GAME, 0.0F, (mc, script) -> {
         mc.options.keyUse.setDown(true);
         KeyMapping.click(mc.options.keyUse.getKey());
      });
      s.waitFor("authored_guard_submitted", GAME, 0.0F, 5.0F, mc -> CloverSwordGuard.blocksAttack(mc.player) && this.probe.last().clip().equals("block_loop"));
      this.settled(s, "painted_guard_tracks_entity_without_moving_camera", true);
      s.capture("sword_facing_guard", GAME, 0.1F);
      s.action("release_guard", GAME, 0.0F, (mc, script) -> mc.options.keyUse.setDown(false));
      s.waitFor(
         "ready_to_strike_from_guard", GAME, 0.0F, 5.0F, mc -> !CloverSwordGuard.blocksAttack(mc.player) && this.probe.last().clip().equals("idle_combat")
      );
      s.action("attack_actual_pick", GAME, 0.0F, (mc, script) -> {
         this.clickYaw = this.facing(mc).yaw;
         this.cameraBefore = mc.player.getYRot();
         Method button = MouseHandler.class.getDeclaredMethod("onButton", long.class, MouseButtonInfo.class, int.class);
         button.setAccessible(true);
         MouseButtonInfo left = new MouseButtonInfo(0, 0);
         button.invoke(mc.mouseHandler, mc.getWindow().handle(), left, 1);
         button.invoke(mc.mouseHandler, mc.getWindow().handle(), left, 0);
      });
      s.waitFor("first_cut_confirmed", GAME, 0.0F, 3.0F, mc -> CloverUnrealSword.start(mc.player).strike() == 0);
      s.action(
         "turn_free_camera_during_committed_cut",
         GAME,
         0.0F,
         (mc, script) -> mc.player.setYRot(this.cameraBefore + Math.copySign(85.0F, Mth.wrapDegrees(this.cameraBefore - this.clickYaw)))
      );
      s.waitFor("authored_contact_passed", GAME, 0.0F, 3.0F, mc -> this.probe.last().strike() == 0 && this.probe.last().local() >= 0.31);
      s.action(
         "captured_hit_facing_preserves_authored_swing",
         GAME,
         0.0F,
         (mc, script) -> {
            SwordRenderProbe.Draw draw = this.probe.last();
            float authority = HageQa.onServer(mc, p -> CloverUnrealSword.start(p).yaw());
            ComboOneMotion.Pose nativePose = ComboOneMotion.sampleInPlace(ComboOneChain.phaseAt(0, draw.local()));
            Vector3f normal = new Vector3f(0.0F, 0.0F, -1.0F);
            nativePose.transform("bipedHead", new Vector3f(0.0F, 24.0F, 0.0F), normal);
            normal.rotateY((float)Math.toRadians(-authority));
            double error = Math.toDegrees(normal.angle(draw.front()));
            HageQa.result(
               s,
               "M1 respects click and free look",
               draw.strike() == 0
                  && off(authority, this.clickYaw) < 3.0F
                  && off(draw.body(), authority) < 1.0F
                  && off(mc.player.getYRot(), this.cameraBefore) > 80.0F
                  && error < 1.0,
               String.format(
                  Locale.ROOT,
                  "eye-to-pick %.2f, click camera %.2f, server %.2f, drawable body %.2f, free camera %.2f, authored head error %.2f",
                  this.clickYaw,
                  this.cameraBefore,
                  authority,
                  draw.body(),
                  mc.player.getYRot(),
                  error
               )
            );
         }
      );
      s.waitFor("original_equipped_idle_returns", GAME, 0.0F, 5.0F, mc -> CloverUnrealSword.start(mc.player).strike() < 0);
      this.groundSteering(s);
      s.action("restore_world_and_camera", GAME, 0.1F, (mc, script) -> {
         this.probe.close();
         HageQa.onServer(mc, p -> {
            this.restore(p.level());
            return null;
         });
         mc.options.setCameraType(this.previousView);
         if (this.hiddenHud != mc.gui.hud.isHidden()) {
            mc.gui.hud.toggle();
         }
      });
      UnrealSwordScenario.restoreHand(s, () -> this.saved);
      s.done(GAME, 0.1F);
   }

   private record Facing(float yaw, float pitch, float head, float headPitch, float body, float chest, float authoredChest, float camera, String clip) {
      String describe() {
         return String.format(
            Locale.ROOT,
            "%s aim %.2f/%.2f, painted head %.2f/%.2f, body %.2f, chest %.2f (native %.2f), camera %.2f",
            this.clip,
            this.yaw,
            this.pitch,
            this.head,
            this.headPitch,
            this.body,
            this.chest,
            this.authoredChest,
            this.camera
         );
      }
   }
}
