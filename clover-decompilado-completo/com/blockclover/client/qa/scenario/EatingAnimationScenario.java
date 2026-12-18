package com.blockclover.client.qa.scenario;

import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.character.ClientEatingPose;
import com.blockclover.client.farming.ClientFarming;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.ui.wheel.FoodWheelScreen;
import com.blockclover.combat.ComboOneMotion;
import com.blockclover.farming.CloverFarming;
import com.blockclover.farming.FarmBasket;
import com.blockclover.network.EatFoodPayload;
import com.blockclover.network.FarmMotionPayload;
import com.blockclover.registry.CloverAttachments;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Matrix4f;
import org.joml.Vector3f;

public final class EatingAnimationScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private final List<EatingAnimationScenario.Sample> samples = new ArrayList<>();
   private final Set<String> clips = new HashSet<>();
   private volatile boolean recording;
   private volatile boolean leftEatingArm;
   private double startZ;
   private FarmBasket savedBasket = FarmBasket.EMPTY;
   private CameraType savedCamera;
   private boolean savedHud;
   private GameType savedMode;
   private Vec3 savedHome;

   @Override
   public String description() {
      return "Articulated Unreal eating animation from the R food wheel (standing, walking, sprinting, crouching, drinking) with live legs";
   }

   @Override
   public long timeoutSeconds() {
      return 180L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.command("peaceful", GAME, 0.3F, "difficulty peaceful");
      s.command("clear_mobs", GAME, 0.3F, "kill @e[type=!minecraft:player]");
      s.command("day", GAME, 0.3F, "time set noon");
      s.command("clear_weather", GAME, 0.3F, "weather clear");
      s.action("stage_player_for_eating_qa", GAME, 0.4F, (mc, a) -> {
         this.savedCamera = mc.options.getCameraType();
         this.savedHud = mc.gui.hud.isHidden();
         if (!this.savedHud) {
            mc.gui.hud.toggle();
         }

         HageQa.onServer(mc, p -> {
            this.savedMode = p.gameMode();
            this.savedHome = p.position();
            this.savedBasket = (FarmBasket)p.getData(CloverAttachments.FARM_BASKET);
            p.setGameMode(GameType.SURVIVAL);
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
            p.getInventory().clearContent();
            p.getInventory().setSelectedSlot(0);
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
            p.getInventory().setItem(2, new ItemStack(Items.BREAD, 8));
            p.setData(CloverAttachments.FARM_BASKET, FarmBasket.packed(0, List.of("boiled_tatoes", "moguro_juice")));
            PacketDistributor.sendToPlayer(p, CloverFarming.snapshot(p), new CustomPacketPayload[0]);
            p.getFoodData().setFoodLevel(6);
            p.getFoodData().setSaturation(0.0F);
            p.setHealth(p.getMaxHealth());
            return p.teleportTo(p.level().getServer().overworld(), 16.5, -60.0, 16.5, Set.of(), 0.0F, 5.0F, true);
         });
         mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
         CharacterRenderer.observeSwordDraws(this::onDraw);
      });
      s.waitFor(
         "player_ready",
         GAME,
         0.5F,
         8.0F,
         mc -> mc.player.onGround() && mc.player.getFoodData().getFoodLevel() <= 10 && mc.player.getInventory().getItem(2).is(Items.BREAD)
      );
      s.action("open_wheel_standing", GAME, 0.2F, (mc, a) -> ClientAudit.Script.keyEvent(mc, 82, true));
      s.waitFor("wheel_open_standing", FoodWheelScreen.class, 0.1F, 5.0F, mc -> mc.gui.screen() instanceof FoodWheelScreen w && w.entries().size() == 3);
      s.action("pick_bread_standing", FoodWheelScreen.class, 0.1F, (mc, a) -> {
         this.begin(true);
         ClientAudit.Script.press(mc, 51);
         ClientAudit.Script.keyEvent(mc, 82, false);
      });
      s.waitFor("bread_standing_active", GAME, 0.0F, 5.0F, mc -> mc.player.isUsingItem() && mc.player.getOffhandItem().is(Items.BREAD));
      s.capture("eat_bread_standing_front", GAME, 0.7F);
      s.waitFor("bread_standing_done", GAME, 0.0F, 6.0F, mc -> !mc.player.isUsingItem());
      s.action("verify_bread_standing", GAME, 0.1F, (mc, a) -> {
         this.recording = false;
         this.verifyArm(a, "bread_standing_left_arm_at_mouth");
      });
      s.action("eat_bread_walking", GAME, 0.2F, (mc, a) -> {
         hungry(mc, 6, 20.0F);
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         mc.player.setYRot(0.0F);
         mc.player.setXRot(5.0F);
         this.startZ = mc.player.getZ();
         mc.options.keyUp.setDown(true);
         this.begin(true);
         ClientAudit.Script.tapKey(mc, 82);
      });
      s.waitFor("bread_walking_active", GAME, 0.0F, 5.0F, mc -> mc.player.isUsingItem() && mc.player.getOffhandItem().is(Items.BREAD));
      s.capture("eat_bread_walking_rear", GAME, 0.8F);
      s.waitFor("bread_walking_done", GAME, 0.0F, 6.0F, mc -> !mc.player.isUsingItem());
      s.action(
         "verify_bread_walking",
         GAME,
         0.05F,
         (mc, a) -> {
            mc.options.keyUp.setDown(false);
            this.recording = false;
            double moved = mc.player.getZ() - this.startZ;
            boolean walkedClip = this.clips.stream().anyMatch(c -> c.contains("walk_f_0"));
            double legSwing = this.legSwingDegrees();
            HageQa.result(
               a,
               "bread_walking_legs_live",
               moved > 0.5 && walkedClip && legSwing > 20.0,
               "moved=" + moved + " blocks, clips=" + this.clips + ", legSwing=" + legSwing + " deg"
            );
            this.verifyArm(a, "bread_walking_left_arm_at_mouth");
         }
      );
      s.action("start_crouch_walk", GAME, 0.3F, (mc, a) -> {
         hungry(mc, 6, 20.0F);
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         mc.player.setYRot(0.0F);
         mc.player.setXRot(5.0F);
         mc.options.keyShift.setDown(true);
         mc.options.keyUp.setDown(true);
      });
      s.waitFor("crouching_ready", GAME, 0.1F, 5.0F, mc -> mc.player.isCrouching());
      s.action("eat_bread_crouching", GAME, 0.05F, (mc, a) -> {
         this.startZ = mc.player.getZ();
         this.begin(true);
         ClientAudit.Script.tapKey(mc, 82);
      });
      s.waitFor(
         "bread_crouching_active", GAME, 0.0F, 5.0F, mc -> mc.player.isUsingItem() && mc.player.isCrouching() && mc.player.getOffhandItem().is(Items.BREAD)
      );
      s.capture("eat_bread_crouching_rear", GAME, 0.8F);
      s.waitFor("bread_crouching_done", GAME, 0.0F, 6.0F, mc -> !mc.player.isUsingItem());
      s.action(
         "verify_bread_crouching",
         GAME,
         0.05F,
         (mc, a) -> {
            mc.options.keyUp.setDown(false);
            mc.options.keyShift.setDown(false);
            this.recording = false;
            double moved = mc.player.getZ() - this.startZ;
            boolean crouchClip = this.clips.contains("player/crouch_walk");
            double legSwing = this.legSwingDegrees();
            HageQa.result(
               a,
               "bread_crouching_legs_live",
               moved > 0.12 && crouchClip && legSwing > 8.0,
               "moved=" + moved + " blocks, clips=" + this.clips + ", legSwing=" + legSwing + " deg"
            );
            this.verifyArm(a, "bread_crouching_left_arm_at_mouth");
         }
      );
      s.action("eat_basket_sprinting", GAME, 0.3F, (mc, a) -> {
         hungry(mc, 6, 20.0F);
         mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
         mc.player.setYRot(0.0F);
         mc.player.setXRot(5.0F);
         this.startZ = mc.player.getZ();
         mc.options.keyUp.setDown(true);
         mc.options.keySprint.setDown(true);
      });
      s.waitFor("sprint_started", GAME, 0.1F, 5.0F, mc -> mc.player.isSprinting());
      s.action("trigger_basket_tatoes", GAME, 0.0F, (mc, a) -> {
         this.begin(false);
         ClientPacketDistributor.sendToServer(new EatFoodPayload(true, 0, "boiled_tatoes"), new CustomPacketPayload[0]);
      });
      s.waitFor("basket_tatoes_active", GAME, 0.0F, 5.0F, mc -> {
         FarmMotionPayload m = ClientFarming.motion(mc.player.getId());
         return m != null && m.task().equals("consume");
      });
      s.capture("eat_basket_sprinting_front", GAME, 0.65F);
      s.waitFor("basket_tatoes_done", GAME, 0.0F, 6.0F, mc -> ClientFarming.motion(mc.player.getId()) == null);
      s.action(
         "verify_basket_sprinting",
         GAME,
         0.05F,
         (mc, a) -> {
            mc.options.keyUp.setDown(false);
            mc.options.keySprint.setDown(false);
            this.recording = false;
            double moved = mc.player.getZ() - this.startZ;
            boolean ranClip = this.clips.stream().anyMatch(c -> c.contains("run"));
            double legSwing = this.legSwingDegrees();
            boolean handTracked = this.samples.stream().anyMatch(EatingAnimationScenario.Sample::hasHandSnap);
            HageQa.result(
               a,
               "basket_sprinting_legs_live",
               moved > 2.5 && ranClip && legSwing > 35.0,
               "moved=" + moved + " blocks, clips=" + this.clips + ", legSwing=" + legSwing + " deg"
            );
            HageQa.result(a, "basket_meal_attached_to_hand", handTracked, "samples=" + this.samples.size());
            this.verifyArm(a, "basket_sprinting_right_arm_at_mouth");
         }
      );
      s.action("drink_moguro_juice", GAME, 0.3F, (mc, a) -> {
         hungry(mc, 10, 12.0F);
         mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
         mc.player.setYRot(0.0F);
         mc.player.setXRot(5.0F);
         this.begin(false);
         ClientPacketDistributor.sendToServer(new EatFoodPayload(true, 0, "moguro_juice"), new CustomPacketPayload[0]);
      });
      s.waitFor("drink_active", GAME, 0.0F, 5.0F, mc -> {
         FarmMotionPayload m = ClientFarming.motion(mc.player.getId());
         return m != null && m.task().equals("consume") && m.crop().equals("moguro_juice");
      });
      s.capture("drink_moguro_front", GAME, 0.9F);
      s.waitFor("drink_done", GAME, 0.0F, 6.0F, mc -> ClientFarming.motion(mc.player.getId()) == null);
      s.action("verify_drink", GAME, 0.05F, (mc, a) -> {
         this.recording = false;
         this.verifyArm(a, "drink_moguro_right_arm_at_mouth");
      });
      s.action("restore", GAME, 0.1F, (mc, a) -> {
         this.recording = false;
         CharacterRenderer.observeSwordDraws(null);
         mc.options.keyUp.setDown(false);
         mc.options.keySprint.setDown(false);
         mc.options.keyShift.setDown(false);
         mc.options.setCameraType(this.savedCamera);
         if (mc.gui.hud.isHidden() != this.savedHud) {
            mc.gui.hud.toggle();
         }

         HageQa.onServer(mc, p -> {
            p.getInventory().clearContent();
            p.setData(CloverAttachments.FARM_BASKET, this.savedBasket);
            PacketDistributor.sendToPlayer(p, CloverFarming.snapshot(p), new CustomPacketPayload[0]);
            p.setGameMode(this.savedMode);
            p.getFoodData().setFoodLevel(20);
            p.setHealth(p.getMaxHealth());
            return p.teleportTo(p.level().getServer().overworld(), this.savedHome.x, this.savedHome.y, this.savedHome.z, Set.of(), 0.0F, 0.0F, true);
         });
      });
      s.command("normal_diff", GAME, 0.1F, "difficulty normal");
      s.done(GAME, 0.1F);
   }

   private void begin(boolean leftArm) {
      this.samples.clear();
      this.clips.clear();
      this.leftEatingArm = leftArm;
      this.recording = true;
   }

   private static void hungry(Minecraft mc, int food, float health) throws Exception {
      HageQa.onServer(mc, p -> {
         p.getFoodData().setFoodLevel(food);
         p.getFoodData().setSaturation(0.0F);
         p.setHealth(health >= 20.0F ? p.getMaxHealth() : health);
         return null;
      });
   }

   private void onDraw(double tick, float yaw, String body, ComboOneMotion.Pose pose, float partial) {
      if (this.recording && pose != null && body != null) {
         Minecraft mc = Minecraft.getInstance();
         if (mc.player != null) {
            boolean eating = mc.player.isUsingItem() || ClientEatingPose.isConsumingBasket(mc.player.getId());
            if (eating) {
               this.clips.add(body);
               boolean left = this.leftEatingArm;
               float side = left ? -1.0F : 1.0F;
               String upper = left ? "bipedLeftArm" : "bipedRightArm";
               String lower = left ? "bipedLeftForearm" : "bipedRightForearm";
               Vector3f sh = new Vector3f(side * 5.0F, 22.0F, 0.0F);
               Vector3f el = new Vector3f(side * 6.0F, 18.0F, 0.0F);
               Vector3f palm = new Vector3f(side * 6.0F, 12.0F, 0.0F);
               pose.transform(upper, sh, new Vector3f());
               pose.transform(lower, el, new Vector3f());
               pose.transform(lower, palm, new Vector3f());
               Matrix4f headInv = pose.boneMatrix("bipedHead", 24.0F, new Matrix4f()).invert();
               Vector3f palmHead = headInv.transformPosition(new Vector3f(palm));
               float dist = palmHead.distance(0.0F, 25.5F, -4.0F);
               boolean clip = palmHead.x > -3.9F && palmHead.x < 3.9F && palmHead.y > 24.1F && palmHead.y < 31.9F && palmHead.z > -3.9F && palmHead.z < 3.9F;
               Vector3f uVec = el.sub(sh, new Vector3f()).normalize();
               Vector3f lVec = palm.sub(el, new Vector3f()).normalize();
               float bendDeg = (float)Math.toDegrees(Math.acos(Math.clamp(uVec.dot(lVec), -1.0F, 1.0F)));
               float rLeg = legPitchDeg(pose, "bipedRightLeg", 2.0F);
               float lLeg = legPitchDeg(pose, "bipedLeftLeg", -2.0F);
               boolean handSnap = ClientEatingPose.hand(mc.player.getId(), tick) != null;
               this.samples.add(new EatingAnimationScenario.Sample(body, rLeg, lLeg, dist, bendDeg, clip, handSnap));
            }
         }
      }
   }

   private static float legPitchDeg(ComboOneMotion.Pose pose, String bone, float x) {
      Vector3f hip = new Vector3f(x, 12.0F, 0.0F);
      Vector3f knee = new Vector3f(x, 6.0F, 0.0F);
      pose.transform(bone, hip, new Vector3f());
      pose.transform(bone, knee, new Vector3f());
      Vector3f dir = knee.sub(hip, new Vector3f()).normalize();
      return (float)Math.toDegrees(Math.atan2(-dir.z, -dir.y));
   }

   private double legSwingDegrees() {
      if (this.samples.isEmpty()) {
         return 0.0;
      } else {
         double minR = Double.POSITIVE_INFINITY;
         double maxR = Double.NEGATIVE_INFINITY;
         double minL = Double.POSITIVE_INFINITY;
         double maxL = Double.NEGATIVE_INFINITY;

         for (EatingAnimationScenario.Sample s : this.samples) {
            minR = Math.min(minR, (double)s.rightLegPitch());
            maxR = Math.max(maxR, (double)s.rightLegPitch());
            minL = Math.min(minL, (double)s.leftLegPitch());
            maxL = Math.max(maxL, (double)s.leftLegPitch());
         }

         return Math.max(maxR - minR, maxL - minL);
      }
   }

   private void verifyArm(ClientAudit.Script a, String rule) {
      float bestDist = Float.POSITIVE_INFINITY;
      float maxElbow = 0.0F;
      int faceClips = 0;

      for (EatingAnimationScenario.Sample s : this.samples) {
         bestDist = Math.min(bestDist, s.eatPalmDist());
         maxElbow = Math.max(maxElbow, s.elbowDeg());
         if (s.faceClip()) {
            faceClips++;
         }
      }

      boolean ok = !this.samples.isEmpty() && bestDist < 4.0F && maxElbow >= 40.0F && faceClips == 0;
      HageQa.result(
         a, rule, ok, "samples=" + this.samples.size() + ", closestMouthDist=" + bestDist + "px, maxElbowBend=" + maxElbow + "deg, faceClips=" + faceClips
      );
   }

   private record Sample(String clip, float rightLegPitch, float leftLegPitch, float eatPalmDist, float elbowDeg, boolean faceClip, boolean hasHandSnap) {
   }
}
