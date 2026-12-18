package com.blockclover.client.qa.scenario;

import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.npc.PersonMotion;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.combat.ComboOneMotion;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import java.util.List;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import org.joml.Vector3f;

public final class AstaYardIdleScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final double YARD_X = 123.5;
   private static final double YARD_Y = 73.0;
   private static final double YARD_Z = 57.5;
   private int savedFov;
   private int samples;
   private float lowSole = Float.POSITIVE_INFINITY;
   private float highSole = Float.NEGATIVE_INFINITY;
   private float minFootSep = Float.POSITIVE_INFINITY;
   private float minKneeSep = Float.POSITIVE_INFINITY;
   private float minHandSep = Float.POSITIVE_INFINITY;
   private float minElbowSep = Float.POSITIVE_INFINITY;
   private String observedTake = "";

   @Override
   public String description() {
      return "Story NPC Asta waiting at the Hage training yard plays grounded UE5 Manny idle without leg crossing or clipping";
   }

   @Override
   public long timeoutSeconds() {
      return 300L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.action("enter_hage_yard", ANY, 0.5F, (mc, x) -> {
         this.savedFov = (Integer)mc.options.fov().get();
         mc.options.fov().set(48);
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         hideHud(mc, true);
         HageQa.onServer(mc, player -> {
            QuestQa.reset(player);
            return null;
         });
         HageQa.teleport(mc, 119.5, 73.5, 57.5, -90.0F, 6.0F, GameType.SURVIVAL);
      });
      s.command("hage_noon", ANY, 0.4F, "execute in blockclover:hage run time set 6000");
      s.command("hage_clear", ANY, 0.2F, "execute in blockclover:hage run weather clear");
      s.command("hage_freeze_time", ANY, 0.2F, "gamerule advance_time false");
      s.action("begin_story", ANY, 0.4F, (mc, x) -> HageQa.onServer(mc, player -> {
         QuestService.begin(player);
         return null;
      }));
      s.waitFor("story_started", ANY, 0.0F, 60.0F, mc -> {
         try {
            return Boolean.TRUE.equals(HageQa.onServer(mc, player -> {
               QuestState state = QuestService.state(player);
               return state != null && state.started;
            }));
         } catch (Exception var2) {
            return false;
         }
      });
      s.action("spectate_yard", ANY, 0.3F, (mc, x) -> HageQa.teleport(mc, 119.9, 73.4, 57.5, -90.0F, 5.0F, GameType.SPECTATOR));
      s.waitFor("yard_settled", ANY, 0.5F, 90.0F, HageQa.settled(119.9, 57.5, 3));
      s.waitFor("asta_yard_present", ANY, 0.5F, 60.0F, mc -> {
         CloverPerson asta = this.findAsta(mc);
         if (asta == null) {
            return false;
         } else if (CharacterRenderer.drawnTier(asta.getId()) < 0) {
            return false;
         } else {
            String take = PersonMotion.take(asta);
            if (take == null) {
               return false;
            } else {
               this.observedTake = take;
               return "ue_melee_s2_idle".equals(take);
            }
         }
      });
      s.check("asta_uses_ue5_manny_idle", ANY, 0.1F, mc -> {
         CloverPerson asta = this.findAsta(mc);
         String take = asta == null ? null : PersonMotion.take(asta);
         s.log("Asta story NPC take at yard: " + take + " (observed=" + this.observedTake + ")");
         return "ue_melee_s2_idle".equals(take);
      });
      s.action("camera_front", ANY, 0.2F, (mc, x) -> this.frameAsta(mc, 0.0, 2.9, 0.0));
      s.waitFor("sample_pose", ANY, 0.2F, 15.0F, mc -> this.samplePose(mc) >= 60);
      s.check(
         "asta_pose_geometry",
         ANY,
         0.0F,
         mc -> {
            s.log(
               String.format(
                  "Asta yard idle pose (%d samples): sole=[%.2f, %.2f] px, minFootSep=%.2f px, minKneeSep=%.2f px, minHandSep=%.2f px, minElbowSep=%.2f px",
                  this.samples,
                  this.lowSole,
                  this.highSole,
                  this.minFootSep,
                  this.minKneeSep,
                  this.minHandSep,
                  this.minElbowSep
               )
            );
            return this.lowSole > -1.2F
               && this.highSole < 1.2F
               && this.minFootSep >= 3.5F
               && this.minKneeSep >= 3.5F
               && this.minHandSep >= 8.5F
               && this.minElbowSep >= 8.0F;
         }
      );
      s.capture("asta_yard_front", ANY, 0.4F);
      s.action("camera_quarter", ANY, 0.2F, (mc, x) -> this.frameAsta(mc, 38.0, 3.2, 0.0));
      s.capture("asta_yard_quarter", ANY, 0.6F);
      s.action("camera_side", ANY, 0.2F, (mc, x) -> this.frameAsta(mc, 88.0, 2.9, 0.0));
      s.capture("asta_yard_side", ANY, 0.6F);
      s.action("camera_quarter_mid", ANY, 2.0F, (mc, x) -> this.frameAsta(mc, -35.0, 3.2, 0.0));
      s.capture("asta_yard_quarter_mid", ANY, 0.6F);
      s.check("no_render_failures", ANY, 0.2F, mc -> CharacterRenderer.stats().failures() == 0);
      s.action("restore", ANY, 0.4F, (mc, x) -> {
         mc.options.fov().set(this.savedFov);
         hideHud(mc, false);
         HageQa.onServer(mc, player -> {
            player.setGameMode(GameType.CREATIVE);
            return player.teleportTo(player.level().getServer().overworld(), 0.5, -60.0, 0.5, Set.of(), 0.0F, 0.0F, true);
         });
      });
      s.done(ANY, 1.5F);
   }

   private CloverPerson findAsta(Minecraft mc) {
      if (mc.level == null) {
         return null;
      } else {
         List<CloverPerson> list = mc.level
            .getEntitiesOfClass(
               CloverPerson.class, new AABB(105.5, 65.0, 39.5, 141.5, 81.0, 75.5), p -> "asta".equals(p.npcId()) && !p.isInvisible() && p.brain() == null
            );
         return list.isEmpty() ? null : list.getFirst();
      }
   }

   private void frameAsta(Minecraft mc, double offsetDegrees, double distance, double yOffset) throws Exception {
      CloverPerson asta = this.findAsta(mc);
      if (asta == null) {
         throw new IllegalStateException("Story NPC Asta not found in yard");
      } else {
         double facingDeg = asta.yBodyRot + offsetDegrees;
         double rad = Math.toRadians(facingDeg);
         double camX = asta.getX() - Math.sin(rad) * distance;
         double camZ = asta.getZ() + Math.cos(rad) * distance;
         double camY = asta.getY() + yOffset;
         double dx = asta.getX() - camX;
         double dz = asta.getZ() - camZ;
         double dy = asta.getY() + 0.95 - (camY + 1.62);
         float yaw = (float)Math.toDegrees(Math.atan2(-dx, dz));
         float pitch = (float)(-Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz))));
         HageQa.teleport(mc, camX, camY, camZ, yaw, pitch, GameType.SPECTATOR);
      }
   }

   private int samplePose(Minecraft mc) {
      CloverPerson asta = this.findAsta(mc);
      ComboOneMotion.Pose pose = asta == null ? null : PersonMotion.pose(asta);
      if (pose == null) {
         return this.samples;
      } else {
         Vector3f rFoot = new Vector3f();
         Vector3f lFoot = new Vector3f();
         Vector3f rKnee = new Vector3f();
         Vector3f lKnee = new Vector3f();
         Vector3f rHand = new Vector3f();
         Vector3f lHand = new Vector3f();
         Vector3f rElbow = new Vector3f();
         Vector3f lElbow = new Vector3f();
         Vector3f normal = new Vector3f();
         pose.transform("bipedRightShin", rFoot.set(2.0F, 0.0F, 0.0F), normal.set(0.0F, 1.0F, 0.0F));
         pose.transform("bipedLeftShin", lFoot.set(-2.0F, 0.0F, 0.0F), normal.set(0.0F, 1.0F, 0.0F));
         pose.transform("bipedRightShin", rKnee.set(2.0F, 6.0F, 0.0F), normal.set(0.0F, 1.0F, 0.0F));
         pose.transform("bipedLeftShin", lKnee.set(-2.0F, 6.0F, 0.0F), normal.set(0.0F, 1.0F, 0.0F));
         pose.transform("bipedRightForearm", rHand.set(6.0F, 12.0F, 0.0F), normal.set(0.0F, 1.0F, 0.0F));
         pose.transform("bipedLeftForearm", lHand.set(-6.0F, 12.0F, 0.0F), normal.set(0.0F, 1.0F, 0.0F));
         pose.transform("bipedRightForearm", rElbow.set(6.0F, 18.0F, 0.0F), normal.set(0.0F, 1.0F, 0.0F));
         pose.transform("bipedLeftForearm", lElbow.set(-6.0F, 18.0F, 0.0F), normal.set(0.0F, 1.0F, 0.0F));
         this.minFootSep = Math.min(this.minFootSep, rFoot.x - lFoot.x);
         this.minKneeSep = Math.min(this.minKneeSep, rKnee.x - lKnee.x);
         this.minHandSep = Math.min(this.minHandSep, rHand.x - lHand.x);
         this.minElbowSep = Math.min(this.minElbowSep, rElbow.x - lElbow.x);
         float frameLow = Float.POSITIVE_INFINITY;

         for (String shin : List.of("bipedRightShin", "bipedLeftShin")) {
            float sx = shin.contains("Right") ? 2.0F : -2.0F;

            for (float sz : new float[]{-2.0F, 2.0F}) {
               Vector3f corner = new Vector3f(sx, 0.0F, sz);
               pose.transform(shin, corner, normal.set(0.0F, 1.0F, 0.0F));
               frameLow = Math.min(frameLow, corner.y);
            }
         }

         this.lowSole = Math.min(this.lowSole, frameLow);
         this.highSole = Math.max(this.highSole, frameLow);
         return ++this.samples;
      }
   }

   private static void hideHud(Minecraft mc, boolean hidden) {
      if (mc.gui.hud.isHidden() != hidden) {
         mc.gui.hud.toggle();
      }
   }
}
