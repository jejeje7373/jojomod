package com.blockclover.client.qa.scenario;

import com.blockclover.client.farming.ClientFarming;
import com.blockclover.client.farming.FarmGesture;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.network.FarmMotionPayload;
import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestLoader;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.quest.site.DrillProp;
import com.blockclover.quest.site.SiteGround;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.arguments.EntityAnchorArgument.Anchor;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;

public final class RoadMiningScenario implements ClientQaScenario {
   private static final String QUEST = "journey/copperwood_watermill";
   private CameraType originalCamera;
   private int oreId;
   private boolean thirdPeak;
   private boolean sidePeak;
   private boolean hidden;

   @Override
   public String description() {
      return "Copperroot gathering from the player's shoulder and a side view of the real deposit";
   }

   @Override
   public long timeoutSeconds() {
      return 210L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      Class<ClientAudit.InGame> game = ClientAudit.InGame.class;
      s.action(
         "stage_mill_at_gather",
         game,
         0.3F,
         (mc, audit) -> {
            this.originalCamera = mc.options.getCameraType();
            this.hidden = mc.gui.hud.isHidden();
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            HageQa.onServer(
               mc,
               p -> {
                  p.setGameMode(GameType.CREATIVE);
                  if (!QuestQa.goTo(p, "road_mill_mine")) {
                     throw new IllegalStateException("Missing Copperroot site");
                  } else {
                     QuestQa.start(p, "journey/copperwood_watermill");
                     QuestState state = QuestService.state(p);
                     List<QuestData.Step> rows = QuestLoader.data().quest("journey/copperwood_watermill").steps;
                     QuestState.Progress progress = state.quests.get("journey/copperwood_watermill");
                     progress.step = rows.indexOf(rows.stream().filter(step -> step.id.equals("gather")).findFirst().orElseThrow());
                     progress.count = 0;
                     state.tracked = "journey/copperwood_watermill";
                     state.untracked = false;
                     QuestService.saveRoadState(p);
                     Vec3 at = Objects.requireNonNull(SiteGround.place(p.level(), "road_mill_mine"));
                     p.teleportTo(p.level(), at.x + 1.65, at.y, at.z + 1.25, Set.of(), -35.0F, 25.0F, true);
                     HageQa.result(
                        audit,
                        "staged_gather",
                        QuestService.currentStep(p, "journey/copperwood_watermill").id.equals("gather"),
                        "owner at " + p.position() + "; site " + at
                     );
                     return null;
                  }
               }
            );
         }
      );
      s.waitFor(
         "ore_and_mine_loaded",
         game,
         0.5F,
         65.0F,
         mc -> mc.level != null
            && mc.player != null
            && !mc.level.getEntitiesOfClass(DrillProp.class, mc.player.getBoundingBox().inflate(12.0), e -> e.kind() == DrillProp.Kind.ORE).isEmpty()
      );
      s.action(
         "interact_with_deposit",
         game,
         0.5F,
         (mc, audit) -> HageQa.onServer(
            mc,
            p -> {
               DrillProp ore = (DrillProp)p.level()
                  .getEntitiesOfClass(DrillProp.class, p.getBoundingBox().inflate(12.0), e -> e.kind() == DrillProp.Kind.ORE)
                  .getFirst();
               this.oreId = ore.getId();
               Vec3 at = ore.position().add(1.65, 0.0, 1.25);
               p.teleportTo(p.level(), at.x, at.y, at.z, Set.of(), p.getYRot(), 20.0F, true);
               p.lookAt(Anchor.EYES, ore.position().add(0.0, 0.65, 0.0));
               ore.interact(p, InteractionHand.MAIN_HAND, Vec3.ZERO);
               return null;
            }
         )
      );
      s.waitFor("right_and_left_arms_reach_ore", game, 0.0F, 12.0F, mc -> this.thirdPeak = this.peak(mc, 0));
      s.capture("copperroot_third_person", game, 0.05F);
      s.action("side_camera", game, 0.1F, (mc, audit) -> this.sideView(mc));
      s.waitFor("side_pose_at_rest", game, 0.0F, 12.0F, mc -> {
         FarmGesture pose = FarmGesture.sample(mc.player.getId(), mc.level.getGameTime(), mc.player.getMainArm());
         return pose != null && pose.mine() && pose.effort() < 0.03;
      });
      s.capture("copperroot_side_rest", game, 0.07F);
      s.waitFor("second_target_full_cycle", game, 0.0F, 12.0F, mc -> this.sidePeak = this.peak(mc, 1));
      s.capture("copperroot_side_reach", game, 0.05F);
      s.waitFor(
         "ten_iron_and_pose_released",
         game,
         0.0F,
         40.0F,
         mc -> {
            if (this.thirdPeak && this.sidePeak && ClientFarming.motion(mc.player.getId()) == null) {
               try {
                  return HageQa.onServer(
                     mc,
                     p -> QuestService.currentStep(p, "journey/copperwood_watermill") != null
                        && QuestService.currentStep(p, "journey/copperwood_watermill").id.equals("return")
                  );
               } catch (Exception var3) {
                  throw new IllegalStateException(var3);
               }
            } else {
               return false;
            }
         }
      );
      s.action("restore_camera", game, 0.1F, (mc, audit) -> {
         mc.setCameraEntity(mc.player);
         mc.options.setCameraType(this.originalCamera);
         if (mc.gui.hud.isHidden() != this.hidden) {
            mc.gui.hud.toggle();
         }
      });
   }

   private void sideView(Minecraft mc) {
      Vec3 ore = mc.level.getEntity(this.oreId).position();
      Vec3 person = mc.player.position();
      Vec3 focus = person.lerp(ore, 0.33).add(0.0, 0.85, 0.0);
      Vec3 forward = ore.subtract(person).multiply(1.0, 0.0, 1.0).normalize();
      Vec3 side = new Vec3(-forward.z, 0.0, forward.x);
      Vec3 eye = focus;

      for (int sign : new int[]{1, -1}) {
         Vec3 candidate = focus.add(side.scale(3 * sign)).subtract(forward.scale(0.6)).add(0.0, 0.6, 0.0);
         BlockHitResult hit = mc.level.clip(new ClipContext(focus, candidate, Block.COLLIDER, Fluid.NONE, mc.player));
         Vec3 open = hit.getType() == Type.MISS ? candidate : focus.lerp(hit.getLocation(), 0.88);
         if (open.distanceToSqr(focus) > eye.distanceToSqr(focus)) {
            eye = open;
         }
      }

      Vec3 to = focus.subtract(eye);
      float yaw = (float)Math.toDegrees(Math.atan2(-to.x, to.z));
      float pitch = (float)(-Math.toDegrees(Math.atan2(to.y, to.horizontalDistance())));
      ArmorStand camera = new ArmorStand(mc.level, 0.0, 0.0, 0.0);
      camera.snapTo(eye.x, eye.y - camera.getEyeHeight(), eye.z, yaw, pitch);
      camera.setYHeadRot(yaw);
      camera.xRotO = pitch;
      camera.yRotO = yaw;
      mc.options.setCameraType(CameraType.FIRST_PERSON);
      mc.setCameraEntity(camera);
      if (!mc.gui.hud.isHidden()) {
         mc.gui.hud.toggle();
      }
   }

   private boolean peak(Minecraft mc, int minimumStage) {
      FarmMotionPayload motion = ClientFarming.motion(mc.player.getId());
      if (motion != null && motion.task().equals("mine") && motion.step() >= minimumStage && mc.level.getEntity(this.oreId) != null) {
         FarmGesture pose = FarmGesture.sample(mc.player.getId(), mc.level.getGameTime(), mc.player.getMainArm());
         return pose != null
            && pose.mine()
            && pose.effort() > 0.93
            && pose.arm(true).rot()[0] < -45.0
            && pose.arm(false).rot()[0] < -45.0
            && pose.arm(false).rot()[2] * pose.arm(true).rot()[2] < 0.0;
      } else {
         return false;
      }
   }
}
