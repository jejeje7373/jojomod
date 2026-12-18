package com.blockclover.client.qa.scenario;

import com.blockclover.client.camera.CloverTaskCamera;
import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.combat.ClientMeleeLocomotion;
import com.blockclover.client.combat.ClientSwordLocomotion;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.combat.ComboOneMotion;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverMeleeCombo;
import com.blockclover.magic.CloverPlayerGrimoire;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Vector3f;

public final class CrouchCycleScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final int X = 120;
   private static final int Z = 116;
   private final List<String> frames = new ArrayList<>();
   private final Set<String> shots = new HashSet<>();
   private ClientAudit.Script audit;
   private CameraType camera;
   private CameraType savedCamera;
   private boolean active;
   private boolean sneak;
   private boolean oldBattle;
   private boolean oldHudHidden;
   private int oldFov;
   private int right;
   private int forward;
   private int strideSamples;
   private float bodyYaw;
   private float drawPartial;
   private Vec3 drawnFeet;
   private Vec3 strideStart;
   private double bootGap;
   private double kneeGap;
   private double lowSole;
   private double highSupport;
   private double wideStance;
   private long phaseStart;
   private long originalDaylight;
   private Difficulty originalDifficulty;
   private String trial = "";
   private String phase = "";
   private double lastDraw = -1.0;
   private double originZ;
   private double walkDistance;
   private int count;
   private int pending;
   private int sleeves;
   private double holdKneeDifference;
   private double holdHighBoot;
   private double holdLowBoot;
   private double transitionLowBoot;
   private boolean entered;
   private boolean released;
   private boolean sawHold;
   private boolean sawWalk;
   private String take = "";
   private ComboOneMotion.Pose pose;
   private GameType oldMode;
   private Vec3 oldPosition;
   private ResourceKey<Level> oldLevel;
   private float oldYaw;
   private float oldPitch;
   private ItemStack oldMain;
   private ItemStack oldOff;
   private boolean oldFlying;

   @Override
   public String description() {
      return "Crouch entry, hold, prowl, diagonal and sideways steps and release on the submitted rig with B off and on";
   }

   @Override
   public void build(ClientAudit.Script script) {
      this.audit = script;
      script.action("respawn_if_needed", ClientAudit.AnyScreen.class, 0.2F, (mc, a) -> {
         if (mc.player.isDeadOrDying()) {
            mc.player.respawn();
         }
      });
      script.action("stage_grounded_empty_hands", GAME, 0.2F, this::prepare);
      script.waitFor(
         "grounded_on_stage",
         GAME,
         0.0F,
         15.0F,
         mc -> mc.level.dimension() == Level.OVERWORLD
            && mc.player.onGround()
            && Math.abs(mc.player.getX() - 120.0 - 0.5) < 0.1
            && Math.abs(mc.player.getZ() - 116.0 - 0.5) < 0.1
            && mc.player.getMainHandItem().isEmpty()
      );

      for (boolean battle : List.of(false, true)) {
         if (battle) {
            script.action("equip_battle_book", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
               p.setItemInHand(InteractionHand.MAIN_HAND, CloverPlayerGrimoire.stack(CloverGrimoires.book("heath")));
               p.inventoryMenu.broadcastChanges();
               return null;
            }));
            script.waitFor("battle_book_received", GAME, 0.0F, 8.0F, mc -> CloverPlayerGrimoire.is(mc.player, "heath"));
         }

         script.action("set_battle_" + battle, GAME, 0.0F, (mc, a) -> {
            if (BattleMode.on() != battle) {
               KeyMapping.click(BattleMode.KEY.getKey());
            }
         });
         script.waitFor("battle_" + battle, GAME, 0.0F, 8.0F, mc -> BattleMode.on() == battle && CloverMeleeCombo.bookBattle(mc.player) == battle);
         this.pass(battle, CameraType.THIRD_PERSON_BACK);
         this.pass(battle, CameraType.THIRD_PERSON_FRONT);
         this.pass(battle, CameraType.FIRST_PERSON);
      }

      script.waitFor("native_frames_saved", GAME, 0.0F, 15.0F, mc -> this.pending == 0);
      script.action("save_trace_and_restore", GAME, 0.0F, this::restore);
      script.done(GAME, 0.2F);
   }

   private void prepare(Minecraft mc, ClientAudit.Script script) throws Exception {
      this.savedCamera = mc.options.getCameraType();
      this.oldFov = (Integer)mc.options.fov().get();
      this.oldHudHidden = mc.gui.hud.isHidden();
      this.oldBattle = BattleMode.on();
      HageQa.onServer(mc, p -> {
         this.oldPosition = p.position();
         this.oldLevel = p.level().dimension();
         this.oldMode = p.gameMode();
         this.oldYaw = p.getYRot();
         this.oldPitch = p.getXRot();
         this.oldFlying = p.getAbilities().flying;
         this.oldMain = p.getMainHandItem().copy();
         this.oldOff = p.getOffhandItem().copy();
         p.setGameMode(GameType.SURVIVAL);
         p.getAbilities().flying = false;
         p.onUpdateAbilities();
         p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
         p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
         ServerLevel level = p.level().getServer().overworld();
         this.originalDaylight = level.getDefaultClockTime();
         MinecraftServer server = level.getServer();
         this.originalDifficulty = server.getWorldData().getDifficulty();
         server.setDifficulty(Difficulty.PEACEFUL, true);
         server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "time set noon");
         LevelChunk chunk = level.getChunk(7, 7);
         int ground = chunk.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, 8, 4) + 1;
         return p.teleportTo(level, 120.5, ground, 116.5, Set.of(), 0.0F, 5.0F, true);
      });
      this.frames
         .add(
            "trial,phase,world_tick,clip,crouch_weight,is_crouching,grounded,x,y,z,eye,camera_y,root_x,root_y,root_z,head_y,right_boot,left_boot,right_knee_x,right_knee_y,right_knee_z,left_knee_x,left_knee_y,left_knee_z,right_wrist_y,left_wrist_y,right_boot_z,left_boot_z,right_boot_x,left_boot_x,partial,body_yaw,drawn_x,drawn_y,drawn_z,camera_yaw,right_hip_y,right_hip_z,left_hip_y,left_hip_z,right_ankle_y,left_ankle_y"
         );
      NeoForge.EVENT_BUS.addListener(e -> {
         if (this.active) {
            this.input(mc);
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> {
         if (this.active && this.phase.startsWith("side_")) {
            e.setYaw(e.getYaw() + (this.phase.startsWith("side_turn_") && BattleMode.on() ? 90 : -90));
            e.setPitch(6.0F);
         }
      });
      CharacterRenderer.observeAvatarDraws((id, at, yaw, clip, body, partial, feet) -> {
         if (this.active && this.camera != CameraType.FIRST_PERSON && id == mc.player.getId() && clip != null && body != null) {
            this.pose = body;
            this.take = clip;
            this.drawnFeet = feet;
            this.bodyYaw = yaw;
            this.drawPartial = partial;
         }
      });
      CharacterRenderer.observeSleeveDraws((clip, body, hand) -> {
         if (this.active && this.camera == CameraType.FIRST_PERSON) {
            this.sleeves |= hand == 0 ? 3 : (hand > 0 ? 1 : 2);
            this.pose = body;
            this.take = clip;
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> this.frame(mc));
   }

   private void input(Minecraft mc) {
      mc.options.keyShift.setDown(this.sneak);
      mc.options.keyUp.setDown(this.forward > 0);
      mc.options.keyDown.setDown(this.forward < 0);
      mc.options.keyLeft.setDown(this.right < 0);
      mc.options.keyRight.setDown(this.right > 0);
   }

   private void pass(boolean battle, CameraType type) {
      String label = (battle ? "battle_" : "normal_") + switch (type) {
         case THIRD_PERSON_BACK -> "rear";
         case THIRD_PERSON_FRONT -> "front";
         case FIRST_PERSON -> "hands";
         default -> throw new MatchException(null, null);
      };
      this.audit.action(label + "_begin", GAME, 0.0F, (mc, a) -> {
         this.trial = label;
         this.phase = "";
         this.camera = type;
         this.pose = null;
         this.active = true;
         this.entered = this.released = this.sawHold = this.sawWalk = false;
         this.holdKneeDifference = this.holdHighBoot = 0.0;
         this.holdLowBoot = this.transitionLowBoot = Double.POSITIVE_INFINITY;
         CloverTaskCamera.setQaAllowFirstPerson(true);
         mc.options.setCameraType(type);
         mc.options.fov().set(type == CameraType.THIRD_PERSON_FRONT ? 40 : this.oldFov);
         boolean hideHud = !type.isFirstPerson();
         if (mc.gui.hud.isHidden() != hideHud) {
            mc.gui.hud.toggle();
         }
      });
      this.phase(label, "idle", false, false, 8);
      this.phase(label, "enter", true, false, 8);
      this.phase(label, "hold", true, false, 12);
      this.phase(label, "walk", true, true, 28);
      int side = battle ? 1 : -1;
      String direction = side > 0 ? "right" : "left";
      if (type != CameraType.THIRD_PERSON_BACK) {
         this.stride(label, "forward_" + direction, side, 1);
      }

      this.stride(label, direction, side, 0);
      if (type == CameraType.THIRD_PERSON_FRONT) {
         this.stride(label, "side_" + direction, side, 0);

         for (String view : List.of("turn_", "side_turn_")) {
            this.stride(label, view + "forward", 0, 1);
            this.stride(label, view + "from_forward_" + direction, side, 0);
            this.stride(label, view + "backward", 0, -1);
            this.stride(label, view + "from_backward_" + direction, side, 0);
         }
      }

      if (type != CameraType.THIRD_PERSON_BACK) {
         this.stride(label, "back_" + direction, side, -1);
      }

      this.phase(label, "settle", true, false, 10);
      this.phase(label, "stand", false, false, 10);
      this.audit
         .action(
            label + "_verify",
            GAME,
            0.0F,
            (mc, a) -> {
               HageQa.result(
                  a,
                  label + "_movement",
                  this.walkDistance > 0.5
                     && mc.player.onGround()
                     && !mc.player.isCrouching()
                     && BattleMode.on() == battle
                     && CloverMeleeCombo.bookBattle(mc.player) == battle,
                  "forward travel=" + this.walkDistance + ", grounded=" + mc.player.onGround() + ", battle book=" + CloverMeleeCombo.bookBattle(mc.player)
               );
               HageQa.result(
                  a,
                  label + "_authored_transitions",
                  this.entered && this.released && this.sawHold && this.sawWalk,
                  "entry=" + this.entered + ", release=" + this.released + ", held take=" + this.sawHold + ", walk take=" + this.sawWalk
               );
               HageQa.result(
                  a,
                  label + "_both_boots_planted",
                  this.holdKneeDifference < 2.0 && this.holdHighBoot < 0.2 && this.holdLowBoot > -0.002,
                  "model px: maximum knee height difference="
                     + this.holdKneeDifference
                     + ", highest boot sole="
                     + this.holdHighBoot
                     + ", lowest sole="
                     + this.holdLowBoot
               );
               HageQa.result(
                  a,
                  label + "_transition_floor",
                  Double.isFinite(this.transitionLowBoot) && this.transitionLowBoot > -0.002,
                  "lowest boot sole during rendered crouch entry and rise, model px=" + this.transitionLowBoot
               );
               this.phase = "";
               this.active = false;
               this.input(mc);
            }
         );
   }

   private void phase(String label, String name, boolean down, boolean walk, int ticks) {
      this.audit.action(label + "_" + name, GAME, 0.0F, (mc, a) -> {
         this.phase = name;
         this.phaseStart = mc.level.getGameTime();
         this.count = 0;
         this.sneak = down;
         this.right = 0;
         this.forward = walk ? 1 : 0;
         if (walk) {
            this.originZ = mc.player.getZ();
         }
      });
      this.audit
         .waitFor(
            label + "_" + name + "_sampled",
            GAME,
            0.0F,
            12.0F,
            mc -> mc.level.getGameTime() >= this.phaseStart + ticks && this.count > 0 && mc.player.isCrouching() == down
         );
      if (walk) {
         this.audit.action(label + "_distance", GAME, 0.0F, (mc, a) -> this.walkDistance = mc.player.getZ() - this.originZ);
      }
   }

   private void stride(String label, String name, int side, int along) {
      String id = label + "_" + name;
      boolean turn = name.contains("turn_");
      this.audit.action(id, GAME, 0.0F, (mc, a) -> {
         this.phase = name;
         this.phaseStart = mc.level.getGameTime();
         this.strideStart = mc.player.position();
         this.sneak = true;
         this.right = side;
         this.forward = along;
         this.count = this.strideSamples = 0;
         this.bootGap = this.kneeGap = this.lowSole = Double.POSITIVE_INFINITY;
         this.highSupport = this.wideStance = 0.0;
      });
      this.audit.waitFor(id + "_sampled", GAME, 0.0F, 8.0F, mc -> mc.level.getGameTime() >= this.phaseStart + (turn ? 15 : 22) && this.strideSamples >= 6);
      this.audit
         .action(
            id + "_verify",
            GAME,
            0.0F,
            (mc, a) -> {
               Vec3 travel = mc.player.position().subtract(this.strideStart);
               HageQa.result(
                  a,
                  id + "_moving",
                  (side == 0 || -side * travel.x > 0.55)
                     && (along == 0 || along * travel.z > 0.45)
                     && (!turn || this.strideSamples == this.count)
                     && this.shots.contains(id)
                     && mc.options.getCameraType() == this.camera,
                  "travel=" + travel + ", stride frames=" + this.strideSamples + "/" + this.count
               );
               HageQa.result(
                  a,
                  id + "_stance",
                  this.bootGap > 4.0
                     && this.kneeGap > 3.0
                     && (side == 0 || this.wideStance - this.bootGap > 2.0)
                     && this.lowSole > -0.02
                     && this.highSupport < 0.25,
                  "model px: boot gap="
                     + this.bootGap
                     + ".."
                     + this.wideStance
                     + ", minimum knee gap="
                     + this.kneeGap
                     + ", supporting sole="
                     + this.lowSole
                     + ".."
                     + this.highSupport
               );
            }
         );
   }

   private static Vector3f point(ComboOneMotion.Pose pose, String bone, float x, float y, float z) {
      Vector3f p = new Vector3f(x, y, z);
      pose.transform(bone, p, new Vector3f());
      return p;
   }

   private static double boot(ComboOneMotion.Pose pose, String bone, float center) {
      float side = Math.signum(center);
      float inflation = side > 0.0F ? 0.24F : 0.28F;
      float half = 2.0F + inflation;
      double low = Double.POSITIVE_INFINITY;

      for (float x : new float[]{-half, half}) {
         for (float z : new float[]{-half, half}) {
            low = Math.min(low, (double)point(pose, bone, center + x, -inflation, z).y);
         }
      }

      for (float x : new float[]{-1.77F, 1.98F}) {
         low = Math.min(low, (double)point(pose, bone, center + side * x, -0.017931F, -3.085317F).y);
      }

      return low;
   }

   private void frame(Minecraft mc) {
      ComboOneMotion.Pose framePose = this.pose;
      this.pose = null;
      boolean drawn = this.camera != CameraType.FIRST_PERSON || this.sleeves == 3;
      this.sleeves = 0;
      if (this.active && !this.phase.isEmpty() && framePose != null && drawn) {
         if (this.camera.isFirstPerson()) {
            this.drawPartial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
            this.drawnFeet = mc.player.getPosition(this.drawPartial);
            ClientSwordLocomotion.Frame gait = ClientMeleeLocomotion.observedGait(mc.player, (double)mc.level.getGameTime() + this.drawPartial);
            this.bodyYaw = gait == null ? mc.player.getYRot() : gait.bodyYaw();
         }

         float partial = this.drawPartial;
         double at = (double)mc.level.getGameTime() + partial;
         if (this.lastDraw != at) {
            this.lastDraw = at;
            this.count++;
            Vector3f root = point(framePose, "biped", 0.0F, 0.0F, 0.0F);
            Vector3f rk = point(framePose, "bipedRightShin", 2.0F, 6.0F, 0.0F);
            Vector3f lk = point(framePose, "bipedLeftShin", -2.0F, 6.0F, 0.0F);
            Vector3f rb = point(framePose, "bipedRightShin", 2.0F, 0.0F, 0.0F);
            Vector3f lb = point(framePose, "bipedLeftShin", -2.0F, 0.0F, 0.0F);
            double weight = ClientMeleeLocomotion.crouchWeight(mc.player, partial);
            double rightBoot = boot(framePose, "bipedRightShin", 2.0F);
            double leftBoot = boot(framePose, "bipedLeftShin", -2.0F);
            if (this.take.equals("player/crouch_entry")) {
               this.transitionLowBoot = Math.min(this.transitionLowBoot, Math.min(rightBoot, leftBoot));
            }

            if (weight > 0.05 && weight < 0.95 && this.take.equals("player/crouch_entry")) {
               this.entered = this.entered | this.phase.equals("enter");
               this.released = this.released | this.phase.equals("stand");
            }

            if (this.phase.equals("hold") && this.take.equals("player/crouch")) {
               this.sawHold = true;
               this.holdKneeDifference = Math.max(this.holdKneeDifference, (double)Math.abs(rk.y - lk.y));
               this.holdHighBoot = Math.max(this.holdHighBoot, Math.max(rightBoot, leftBoot));
               this.holdLowBoot = Math.min(this.holdLowBoot, Math.min(rightBoot, leftBoot));
            } else if (this.phase.equals("walk")) {
               this.sawWalk = this.sawWalk | this.take.equals("player/crouch_walk");
            }

            boolean turn = this.phase.contains("turn_");
            boolean stepping = (turn || this.right != 0 && at - this.phaseStart >= 8.0)
               && this.take.equals("player/crouch_walk")
               && mc.player.onGround()
               && mc.player.isCrouching();
            if (stepping) {
               this.strideSamples++;
               this.bootGap = Math.min(this.bootGap, (double)(rb.x - lb.x));
               this.wideStance = Math.max(this.wideStance, (double)(rb.x - lb.x));
               this.kneeGap = Math.min(this.kneeGap, (double)(rk.x - lk.x));
               this.lowSole = Math.min(this.lowSole, Math.min(rightBoot, leftBoot));
               this.highSupport = Math.max(this.highSupport, Math.min(rightBoot, leftBoot));
            }

            double floor = mc.player.getY();
            Vector3f rh = point(framePose, "bipedRightLeg", 2.0F, 12.0F, 0.0F);
            Vector3f lh = point(framePose, "bipedLeftLeg", -2.0F, 12.0F, 0.0F);
            this.frames
               .add(
                  String.format(
                     Locale.ROOT,
                     "%s,%s,%.4f,%s,%.4f,%b,%b" + ",%.5f".repeat(35),
                     this.trial,
                     this.phase,
                     at,
                     this.take,
                     weight,
                     mc.player.isCrouching(),
                     mc.player.onGround(),
                     mc.player.getX(),
                     floor,
                     mc.player.getZ(),
                     mc.player.getEyeY() - floor,
                     mc.gameRenderer.mainCamera().position().y - floor,
                     root.x,
                     root.y,
                     root.z,
                     point(framePose, "bipedHead", 0.0F, 24.0F, 0.0F).y,
                     rightBoot,
                     leftBoot,
                     rk.x,
                     rk.y,
                     rk.z,
                     lk.x,
                     lk.y,
                     lk.z,
                     point(framePose, "bipedRightForearm", 6.0F, 12.0F, 0.0F).y,
                     point(framePose, "bipedLeftForearm", -6.0F, 12.0F, 0.0F).y,
                     rb.z,
                     lb.z,
                     rb.x,
                     lb.x,
                     partial,
                     this.bodyYaw,
                     this.drawnFeet.x,
                     this.drawnFeet.y,
                     this.drawnFeet.z,
                     mc.gameRenderer.mainCamera().yRot(),
                     rh.y,
                     rh.z,
                     lh.y,
                     lh.z,
                     rb.y,
                     lb.y
                  )
               );
            if (this.right == 0 || stepping) {
               boolean mid = weight > 0.18 && weight < 0.83;
               if (turn || (!this.phase.equals("enter") && !this.phase.equals("stand") ? !(at - this.phaseStart < (this.phase.equals("walk") ? 12 : 5)) : mid)) {
                  String name = this.trial + "_" + this.phase;
                  if (turn) {
                     double elapsed = at - this.phaseStart;
                     if (elapsed >= 2.0) {
                        name = name + (elapsed < 4.0 ? "_b" : (elapsed < 6.0 ? "_c" : (elapsed < 9.0 ? "_d" : "_e")));
                     }
                  } else if (stepping && this.shots.contains(name) && at - this.phaseStart >= 11.0) {
                     name = name + (at - this.phaseStart < 14.0 ? "_b" : (at - this.phaseStart < 17.0 ? "_c" : "_d"));
                  }

                  if (this.shots.add(name)) {
                     this.pending++;
                     Screenshot.grab(
                        this.audit.output().toFile(), name + ".png", mc.gameRenderer.mainRenderTarget(), 1, msg -> mc.execute(() -> this.pending--)
                     );
                  }
               }
            }
         }
      }
   }

   private void restore(Minecraft mc, ClientAudit.Script script) throws Exception {
      this.active = false;
      Files.write(script.output().resolve("crouch-frames.csv"), this.frames);
      script.log(this.frames.size() - 1 + " submitted frames, " + this.shots.size() + " phase captures");
      CharacterRenderer.observeAvatarDraws(null);
      CharacterRenderer.observeSleeveDraws(null);
      CloverTaskCamera.setQaAllowFirstPerson(false);
      mc.options.setCameraType(this.savedCamera);
      mc.options.fov().set(this.oldFov);
      if (mc.gui.hud.isHidden() != this.oldHudHidden) {
         mc.gui.hud.toggle();
      }

      if (BattleMode.on() != this.oldBattle) {
         KeyMapping.click(BattleMode.KEY.getKey());
      }

      HageQa.onServer(
         mc,
         p -> {
            MinecraftServer server = p.level().getServer();
            server.setDifficulty(this.originalDifficulty, true);
            long elapsed = server.overworld().getDefaultClockTime() - 6000L;
            server.getCommands()
               .performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "time set " + (this.originalDaylight + elapsed));
            p.setItemInHand(InteractionHand.MAIN_HAND, this.oldMain);
            p.setItemInHand(InteractionHand.OFF_HAND, this.oldOff);
            p.setGameMode(this.oldMode);
            p.getAbilities().flying = this.oldFlying;
            p.onUpdateAbilities();
            return p.teleportTo(
               p.level().getServer().getLevel(this.oldLevel),
               this.oldPosition.x,
               this.oldPosition.y,
               this.oldPosition.z,
               Set.of(),
               this.oldYaw,
               this.oldPitch,
               true
            );
         }
      );
   }
}
