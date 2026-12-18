package com.blockclover.client.qa.scenario;

import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.combat.ClientMeleeLocomotion;
import com.blockclover.client.combat.ClientSwordLocomotion;
import com.blockclover.client.combat.ComboOneFirstPerson;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.combat.ComboOneMotion;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent.Pre;
import net.neoforged.neoforge.client.event.RenderFrameEvent.Post;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Vector3f;

public final class PlayerLocomotionScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final int X = 25;
   private static final int Z = 22;
   private static final int LEDGE_HEIGHT = 4;
   private static final Set<String> REQUIRED = Set.of("crouch", "crouch_walk", "jump", "fall", "land");
   private final Set<String> drawn = new HashSet<>();
   private final Set<String> captured = new HashSet<>();
   private final List<String> flight = new ArrayList<>();
   private final Map<String, Long> started = new HashMap<>();
   private String displayed = "";
   private ComboOneMotion.Pose submittedPose;
   private int sleeveMask;
   private Vector3f lastCrouchSole;
   private double crouchFootTravel;
   private final Map<BlockPos, BlockState> terrain = new HashMap<>();
   private final Map<String, Double> latestTick = new HashMap<>();
   private ClientAudit.Script script;
   private CameraType oldCamera;
   private GameType oldMode;
   private ResourceKey<Level> oldLevel;
   private Vec3 home;
   private float oldYaw;
   private float oldPitch;
   private float oldHealth;
   private ItemStack oldMain;
   private ItemStack oldOff;
   private int floor;
   private int selected;
   private int jumpTicks;
   private int pending;
   private String view = "";
   private String test = "";
   private String submitted = "";
   private boolean active;
   private boolean sneak;
   private boolean forward;
   private boolean airborne;
   private boolean partialReverse;
   private boolean oldHudHidden;
   private double startZ;
   private double startY;
   private double highest;
   private double lowest;
   private double downTick;
   private double miningWristTravel;
   private long initialPalmDraws;

   @Override
   public String description() {
      return "Crouch idle, crouch walk, jump, fall and landing on the local player and both first-person sleeves";
   }

   @Override
   public void build(ClientAudit.Script audit) {
      this.script = audit;
      audit.action("respawn_if_needed", ClientAudit.AnyScreen.class, 0.25F, (mc, s) -> {
         if (mc.player.isDeadOrDying()) {
            mc.player.respawn();
         }
      });
      audit.command("daylight", GAME, 0.4F, "time set noon");
      audit.action("stage_flat_ground_and_solid_ledge", GAME, 0.5F, this::prepare);
      audit.waitFor(
         "flat_ground_loaded",
         GAME,
         1.2F,
         15.0F,
         mc -> mc.level.dimension() == Level.OVERWORLD
            && mc.player.onGround()
            && Math.abs(mc.player.getX() - 25.0 - 0.5) < 0.1
            && mc.player.getMainHandItem().isEmpty()
            && mc.player.getOffhandItem().isEmpty()
      );
      this.pass("rear", CameraType.THIRD_PERSON_BACK);
      this.pass("side", CameraType.THIRD_PERSON_FRONT);
      this.pass("first", CameraType.FIRST_PERSON);
      audit.action("cliff_top", GAME, 0.0F, (mc, s) -> {
         this.view = "side";
         mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
         HageQa.onServer(mc, p -> p.teleportTo(p.level(), 25.5, this.floor + 4, 33.5, Set.of(), 0.0F, 0.0F, true));
      });
      audit.waitFor(
         "stand_on_ledge",
         GAME,
         0.4F,
         8.0F,
         mc -> mc.player.onGround()
            && this.current("idle")
            && Math.abs(mc.player.getY() - this.floor - 4.0) < 0.01
            && Math.abs(mc.player.getZ() - 22.0 - 11.5) < 0.1
      );
      audit.action("walk_off_without_jumping", GAME, 0.0F, (mc, s) -> {
         this.beginFlight(mc, "ledge");
         this.forward = true;
      });
      audit.waitFor("walk_off_fall_land", GAME, 0.0F, 8.0F, mc -> {
         if (this.airborne) {
            this.forward = false;
         }

         return this.airborne && mc.player.onGround() && this.flight.contains("land");
      });
      audit.action(
         "ledge_order_and_height",
         GAME,
         0.0F,
         (mc, s) -> HageQa.result(
            s,
            "fall_without_takeoff",
            this.flight.equals(List.of("fall", "land")) && this.highest < this.startY + 0.02 && this.lowest <= this.floor + 0.02,
            this.flight + " from Y=" + this.startY + " to " + this.lowest
         )
      );
      audit.waitFor("all_frame_captures_saved", GAME, 0.0F, 8.0F, mc -> this.pending == 0);
      audit.action("restore_terrain_player_and_input", GAME, 0.0F, this::restore);
      audit.done(GAME, 0.2F);
   }

   private void prepare(Minecraft mc, ClientAudit.Script audit) throws Exception {
      this.oldCamera = mc.options.getCameraType();
      this.oldHudHidden = mc.gui.hud.isHidden();
      this.selected = mc.player.getInventory().getSelectedSlot();
      mc.setCameraEntity(mc.player);
      NeoForge.EVENT_BUS.addListener(e -> this.restoreTerrain(e.getServer().overworld()));
      HageQa.onServer(mc, p -> {
         this.oldMode = p.gameMode();
         this.oldLevel = p.level().dimension();
         this.home = p.position();
         this.oldYaw = p.getYRot();
         this.oldPitch = p.getXRot();
         this.oldHealth = p.getHealth();
         this.oldMain = p.getInventory().getItem(this.selected).copy();
         this.oldOff = p.getOffhandItem().copy();
         p.setGameMode(GameType.SURVIVAL);
         p.setHealth(p.getMaxHealth());
         p.getInventory().setSelectedSlot(this.selected);
         p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
         p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
         ServerLevel flat = p.level().getServer().overworld();
         this.floor = Math.max(flat.getMinY() + 4, flat.getChunk(1, 1).getHeight(Types.MOTION_BLOCKING_NO_LEAVES, 25, 22) + 1);

         for (int x = 23; x <= 27; x++) {
            for (int z = 20; z <= 43; z++) {
               flat.getChunk(x >> 4, z >> 4);
               BlockPos ground = new BlockPos(x, this.floor - 1, z);

               for (BlockPos pos = ground; pos.getY() >= flat.getMinY() && flat.getBlockState(pos).getCollisionShape(flat, pos).isEmpty(); pos = pos.below()) {
                  this.terrain.put(pos, flat.getBlockState(pos));
                  flat.setBlockAndUpdate(pos, Blocks.DIRT.defaultBlockState());
               }
            }
         }

         audit.log("flat stage xyz=25," + this.floor + ",22, ground=" + flat.getBlockState(new BlockPos(25, this.floor - 1, 22)));

         for (int x = 24; x <= 26; x++) {
            for (int z = 32; z <= 34; z++) {
               for (int y = this.floor; y < this.floor + 4; y++) {
                  BlockPos at = new BlockPos(x, y, z);
                  this.terrain.put(at, flat.getBlockState(at));
                  flat.setBlockAndUpdate(at, Blocks.STONE.defaultBlockState());
               }
            }
         }

         return p.teleportTo(flat, 25.5, this.floor, 22.5, Set.of(), 0.0F, 0.0F, true);
      });
      NeoForge.EVENT_BUS.addListener(this::input);
      CharacterRenderer.observeSwordDraws((tick, yaw, clip, pose, partial) -> {
         if (this.active && !this.view.equals("first") && !this.view.isEmpty() && clip != null && pose != null) {
            this.submitted = clip;
            this.submittedPose = pose;
            if (this.test.equals("mining") && mc.player.getAttackAnim(partial) > 0.1F) {
               ClientSwordLocomotion.Frame gait = ClientMeleeLocomotion.observedGait(mc.player, tick);
               if (gait != null) {
                  boolean right = mc.player.getMainArm() == HumanoidArm.RIGHT;
                  String bone = right ? "bipedRightForearm" : "bipedLeftForearm";
                  Vector3f target = new Vector3f(right ? 6.0F : -6.0F, 12.0F, 0.0F);
                  Vector3f neutral = new Vector3f(target);
                  pose.transform(bone, target, new Vector3f());
                  gait.pose().transform(bone, neutral, new Vector3f());
                  this.miningWristTravel = Math.max(this.miningWristTravel, (double)neutral.distance(target));
               }
            }
         }
      });
      CharacterRenderer.observeSleeveDraws((clip, pose, hand) -> {
         if (this.active && this.view.equals("first")) {
            this.sleeveMask |= hand == 0 ? 3 : (hand > 0 ? 1 : 2);
            if (this.sleeveMask == 3) {
               this.submitted = clip;
               this.submittedPose = pose;
            }
         }
      });
      NeoForge.EVENT_BUS.addListener(this::frame);
      NeoForge.EVENT_BUS.addListener(e -> {
         if (this.active && this.view.equals("side")) {
            e.setYaw(e.getYaw() - 68.0F);
         }
      });
      this.active = true;
   }

   private void pass(String camera, CameraType type) {
      this.script.action(camera + "_view", GAME, 0.0F, (mc, s) -> {
         this.view = camera;
         this.test = "";
         this.displayed = "";
         this.drawn.clear();
         this.latestTick.clear();
         this.started.clear();
         mc.options.setCameraType(type);
         boolean hideHud = type != CameraType.FIRST_PERSON;
         if (mc.gui.hud.isHidden() != hideHud) {
            mc.gui.hud.toggle();
         }
      });
      this.script.waitFor(camera + "_idle", GAME, 0.15F, 8.0F, mc -> this.drawn.contains("idle") && mc.player.onGround());
      this.script.action(camera + "_mine_empty_handed", GAME, 0.0F, (mc, s) -> {
         this.test = "mining";
         this.miningWristTravel = 0.0;
         this.initialPalmDraws = ComboOneFirstPerson.anchoredSleeves(mc.player.getMainArm());
         mc.gameMode.startDestroyBlock(mc.player.blockPosition().below(), Direction.UP);
         mc.player.swing(InteractionHand.MAIN_HAND);
      });
      this.script
         .waitFor(
            camera + "_mining_contact",
            GAME,
            0.0F,
            4.0F,
            mc -> camera.equals("first") ? ComboOneFirstPerson.anchoredSleeves(mc.player.getMainArm()) > this.initialPalmDraws : this.miningWristTravel > 1.0
         );
      this.script.action(camera + "_stop_mining", GAME, 0.0F, (mc, s) -> mc.gameMode.stopDestroyBlock());
      this.script.action(camera + "_short_press", GAME, 0.0F, (mc, s) -> {
         this.test = "tap";
         this.downTick = -1.0;
         this.partialReverse = false;
         this.sneak = true;
      });
      this.script.waitFor(camera + "_partial_crouch_reverses", GAME, 0.0F, 6.0F, mc -> this.partialReverse && !mc.player.isCrouching() && this.current("idle"));
      this.script.action(camera + "_hold_sneak", GAME, 0.0F, (mc, s) -> {
         this.test = "hold";
         this.sneak = true;
         this.drawn.clear();
         this.latestTick.clear();
         this.started.clear();
      });
      this.script
         .waitFor(
            camera + "_grounded_breath",
            GAME,
            0.0F,
            12.0F,
            mc -> mc.player.isCrouching() && mc.player.onGround() && this.latestTick.getOrDefault("crouch", 0.0) >= (camera.equals("rear") ? 72 : 20)
         );
      this.script.capture(camera + "_crouch_idle", GAME, 0.0F);
      this.script.action(camera + "_walk_while_crouched", GAME, 0.0F, (mc, s) -> {
         this.forward = true;
         this.startZ = mc.player.getZ();
         this.lastCrouchSole = null;
         this.crouchFootTravel = 0.0;
      });
      this.script
         .waitFor(
            camera + "_crouch_walk_advances",
            GAME,
            0.0F,
            8.0F,
            mc -> mc.player.isCrouching()
               && mc.player.onGround()
               && this.current("crouch_walk")
               && this.drawn.contains("crouch_walk")
               && this.crouchFootTravel > 1.0
               && mc.player.getZ() - this.startZ >= 1.3
         );
      this.script.capture(camera + "_crouch_walk", GAME, 0.0F);
      this.script.action(camera + "_stop_still_crouched", GAME, 0.0F, (mc, s) -> this.forward = false);
      this.script.waitFor(camera + "_stop_returns_to_crouch", GAME, 0.2F, 7.0F, mc -> mc.player.isCrouching() && this.current("crouch"));
      this.script.action(camera + "_stand", GAME, 0.0F, (mc, s) -> this.sneak = false);
      this.script.waitFor(camera + "_release_restores_idle", GAME, 0.2F, 6.0F, mc -> !mc.player.isCrouching() && this.current("idle"));
      this.script.action(camera + "_press_jump_once", GAME, 0.0F, (mc, s) -> {
         this.beginFlight(mc, "jump");
         this.jumpTicks = 1;
      });
      this.script.waitFor(camera + "_jump_returns_to_idle", GAME, 0.0F, 8.0F, mc -> this.airborne && mc.player.onGround() && this.current("idle"));
      this.script
         .action(
            camera + "_natural_jump_and_rendered_tracks",
            GAME,
            0.0F,
            (mc, s) -> {
               HageQa.result(
                  s,
                  camera + "_flight",
                  this.flight.equals(List.of("jump", "fall", "land")) && this.highest > this.startY + 0.75 && Math.abs(mc.player.getY() - this.startY) < 0.05,
                  this.flight + " apex above ground " + (this.highest - this.startY)
               );
               HageQa.result(s, camera + "_rendered_all_five", this.drawn.containsAll(REQUIRED), this.drawn.toString());
               this.test = "";
            }
         );
   }

   private void beginFlight(Minecraft mc, String kind) {
      this.test = kind;
      this.flight.clear();
      this.airborne = false;
      this.startY = this.highest = this.lowest = mc.player.getY();
   }

   private void input(Pre event) {
      if (this.active) {
         Minecraft mc = Minecraft.getInstance();
         mc.options.keyShift.setDown(this.sneak);
         mc.options.keyUp.setDown(this.forward);
         mc.options.keyJump.setDown(this.jumpTicks > 0);
         if (this.jumpTicks > 0) {
            this.jumpTicks--;
         }
      }
   }

   private boolean current(String clip) {
      return this.displayed.equals(clip);
   }

   private void frame(Post event) {
      this.sleeveMask = 0;
      Minecraft mc = Minecraft.getInstance();
      if (this.active && mc.player != null && !this.view.isEmpty() && !this.submitted.isEmpty() && this.submittedPose != null) {
         String take = this.submitted;
         ComboOneMotion.Pose pose = this.submittedPose;
         this.submitted = "";
         this.submittedPose = null;
         float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
         double weight = ClientMeleeLocomotion.crouchWeight(mc.player, partial);
         String id;
         if (take.startsWith("player/crouch")) {
            id = take.substring("player/".length());
            if (this.forward && id.equals("crouch_walk")) {
               Vector3f sole = new Vector3f(2.0F, 0.0F, 0.0F);
               pose.transform("bipedRightShin", sole, new Vector3f());
               if (this.lastCrouchSole != null) {
                  this.crouchFootTravel = this.crouchFootTravel + sole.distance(this.lastCrouchSole);
               }

               this.lastCrouchSole = sole;
            }

            if (this.test.equals("tap")) {
               if (this.sneak && weight > 0.1 && weight < 0.9) {
                  this.downTick = weight;
                  this.sneak = false;
               }

               if (!this.sneak && weight > 0.0 && weight < this.downTick) {
                  this.partialReverse = true;
               }
            }
         } else {
            if (!take.startsWith("ue_melee_")) {
               return;
            }

            if (take.contains("_jump_")) {
               if (take.endsWith("_end") && mc.player.onGround()) {
                  id = "land";
               } else if (take.endsWith("_start") && mc.player.getDeltaMovement().y > 0.0) {
                  id = "jump";
               } else {
                  id = "fall";
               }
            } else {
               id = take.contains("_idle") ? "idle" : "gait";
            }
         }

         this.displayed = id;
         this.drawn.add(id);
         long now = mc.player.level().getGameTime();
         double elapsed = (float)(now - this.started.computeIfAbsent(id, ignored -> now)) + partial;
         this.latestTick.put(id, elapsed);
         if (this.test.equals("jump") || this.test.equals("ledge")) {
            this.highest = Math.max(this.highest, mc.player.getY());
            this.lowest = Math.min(this.lowest, mc.player.getY());
            this.airborne = this.airborne | !mc.player.onGround();
            if (id.equals("jump") || id.equals("fall") || id.equals("land")) {
               if (this.flight.isEmpty() || !this.flight.getLast().equals(id)) {
                  this.flight.add(id);
               }

               String shot = this.view + "_" + this.test + "_" + id;
               if (this.captured.add(shot)) {
                  this.pending++;
                  this.script.log("rendered " + shot + " take=" + take + " playerY=" + mc.player.getY() + " onGround=" + mc.player.onGround());
                  Screenshot.grab(
                     this.script.output().toFile(), shot + ".png", mc.gameRenderer.mainRenderTarget(), 1, message -> mc.execute(() -> this.pending--)
                  );
               }
            }
         }
      }
   }

   private void restore(Minecraft mc, ClientAudit.Script audit) throws Exception {
      this.active = false;
      CharacterRenderer.observeSwordDraws(null);
      CharacterRenderer.observeSleeveDraws(null);
      mc.options.keyShift.setDown(false);
      mc.options.keyJump.setDown(false);
      mc.options.keyUp.setDown(false);
      mc.options.setCameraType(this.oldCamera);
      if (mc.gui.hud.isHidden() != this.oldHudHidden) {
         mc.gui.hud.toggle();
      }

      HageQa.onServer(mc, p -> {
         MinecraftServer server = p.level().getServer();
         this.restoreTerrain(server.overworld());
         p.getInventory().setItem(this.selected, this.oldMain);
         p.setItemInHand(InteractionHand.OFF_HAND, this.oldOff);
         p.setHealth(this.oldHealth);
         p.setGameMode(this.oldMode);
         return p.teleportTo(server.getLevel(this.oldLevel), this.home.x, this.home.y, this.home.z, Set.of(), this.oldYaw, this.oldPitch, true);
      });
   }

   private void restoreTerrain(ServerLevel level) {
      this.terrain.forEach(level::setBlockAndUpdate);
      this.terrain.clear();
   }
}
