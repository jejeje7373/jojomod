package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.npc.CloverBeast;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.site.SiteGround;
import com.blockclover.registry.CloverAttachments;
import java.util.Iterator;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteract;

public final class RoadPupScenario implements ClientQaScenario {
   private static final String QUEST = "journey/forest_kin";

   @Override
   public String description() {
      return "Carry the forest pup from the oak back to its parent";
   }

   @Override
   public long timeoutSeconds() {
      return 200L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      Class<ClientAudit.AnyScreen> any = ClientAudit.AnyScreen.class;
      s.action("stage_cloverqaflat_at_the_oak", any, 0.0F, (mc, sc) -> {
         RoadQuestScenario.closeChapterCards(mc);
         HageQa.teleport(mc, 1088.0, 96.0, 8.0, -95.0F, 0.0F, GameType.SURVIVAL);
         HageQa.onServer(mc, p -> {
            QuestQa.reset(p);
            QuestQa.start(p, "journey/forest_kin");

            for (int i = 0; i < 6 && !QuestService.currentStep(p, "journey/forest_kin").id.equals("search"); i++) {
               QuestQa.step(p, "journey/forest_kin");
            }

            if (!QuestService.currentStep(p, "journey/forest_kin").id.equals("search")) {
               throw new IllegalStateException("Oak objective missing");
            } else {
               QuestQa.goTo(p, "road_forest_pup");
               return true;
            }
         });
         ClientAudit.Script.runCommand(mc, "execute in blockclover:hage run time set day");
      });
      s.waitFor("pick_up_the_pup", any, 0.0F, 45.0F, mc -> interact(mc, "road_lost_pup", "reunion"));
      s.action("walk_away_and_turn", any, 0.5F, (mc, sc) -> HageQa.onServer(mc, p -> {
         Vec3 at = SiteGround.near(p.level(), SiteGround.place(p.level(), "road_forest_boar"));
         if (at == null) {
            throw new IllegalStateException("Boar clearing unavailable");
         } else {
            p.teleportTo(p.level(), at.x, at.y, at.z, Set.of(), 30.0F, 0.0F, true);
            return true;
         }
      }));
      photograph(s);
      s.waitFor("reunite_the_family", any, 0.0F, 30.0F, mc -> interact(mc, "road_wolf_parent", "return"));
      s.waitFor(
         "released_pup_and_parent_on_the_ground",
         any,
         0.0F,
         12.0F,
         mc -> mc.player != null
            && (Integer)mc.player.getData(CloverAttachments.CARRIED_PUP) == 0
            && !mc.level
               .getEntitiesOfClass(
                  CloverBeast.class, mc.player.getBoundingBox().inflate(10.0), beast -> beast.npcId().equals("road_returned_pup") && beast.carrierId() == 0
               )
               .isEmpty()
      );
      s.done(any, 0.5F);
   }

   private static boolean interact(Minecraft mc, String npc, String next) {
      RoadQuestScenario.closeChapterCards(mc);

      try {
         return HageQa.onServer(
            mc,
            p -> {
               if (QuestService.currentStep(p, "journey/forest_kin").id.equals(next)) {
                  return true;
               } else {
                  Iterator i$ = p.level()
                     .getEntitiesOfClass(CloverBeast.class, p.getBoundingBox().inflate(50.0), b -> npc.equals(b.npcId()) && p.getUUID().equals(b.storyOwner()))
                     .iterator();
                  if (i$.hasNext()) {
                     CloverBeast beast = (CloverBeast)i$.next();
                     p.teleportTo(p.level(), beast.getX() + 0.85, beast.getY(), beast.getZ(), Set.of(), p.getYRot(), 0.0F, true);
                     NeoForge.EVENT_BUS.post(new EntityInteract(p, InteractionHand.MAIN_HAND, beast, Vec3.ZERO));
                  }

                  return false;
               }
            }
         );
      } catch (Exception var4) {
         throw new IllegalStateException(var4);
      }
   }

   private static boolean held(Player p) {
      int id = (Integer)p.getData(CloverAttachments.CARRIED_PUP);
      return id != 0
         && p.level().getEntity(id) instanceof CloverBeast pup
         && pup.npcId().equals("road_carried_pup")
         && pup.carrierId() == p.getId()
         && pup.position().distanceToSqr(CloverBeast.carryPosition(p)) < 0.0144
         && !pup.isPushable()
         && pup.isNoGravity();
   }

   static void photograph(ClientAudit.Script s) {
      Class<ClientAudit.AnyScreen> any = ClientAudit.AnyScreen.class;
      CameraType[] original = new CameraType[]{CameraType.FIRST_PERSON};
      int[] originalFov = new int[]{70};
      boolean[] wasHidden = new boolean[]{false};
      s.waitFor("carried_pup_reaches_the_traveler", any, 0.15F, 30.0F, mc -> {
         RoadQuestScenario.closeChapterCards(mc);
         if (mc.gui.screen() == null && mc.player != null && held(mc.player)) {
            try {
               return HageQa.onServer(mc, RoadPupScenario::held);
            } catch (Exception var2x) {
               throw new IllegalStateException(var2x);
            }
         } else {
            return false;
         }
      });
      s.action("frame_the_traveler_and_pup", ClientAudit.InGame.class, 0.1F, (mc, sc) -> {
         original[0] = mc.options.getCameraType();
         originalFov[0] = (Integer)mc.options.fov().get();
         mc.options.fov().set(38);
         wasHidden[0] = mc.gui.hud.isHidden();
         if (!wasHidden[0]) {
            mc.gui.hud.toggle();
         }

         LocalPlayer p = mc.player;
         Vec3 focus = p.position().lerp(CloverBeast.carryPosition(p), 0.5).add(0.0, 0.67, 0.0);
         Vec3 front = Vec3.directionFromRotation(0.0F, p.yBodyRot);
         Vec3 right = new Vec3(front.z, 0.0, -front.x);
         Vec3 eye = focus;

         for (double side : new double[]{1.65, 2.05, 1.25, -1.65, -1.25}) {
            Vec3 target = focus.add(front.scale(1.15)).add(right.scale(side)).add(0.0, 0.15, 0.0);
            BlockHitResult hit = mc.level.clip(new ClipContext(focus, target, Block.COLLIDER, Fluid.NONE, p));
            Vec3 possible = hit.getType() == Type.MISS ? target : focus.lerp(hit.getLocation(), 0.91);
            if (possible.distanceToSqr(focus) > eye.distanceToSqr(focus)) {
               eye = possible;
            }

            if (hit.getType() == Type.MISS) {
               break;
            }
         }

         Vec3 look = focus.subtract(eye);
         float yaw = (float)Math.toDegrees(Math.atan2(-look.x, look.z));
         float pitch = (float)(-Math.toDegrees(Math.atan2(look.y, look.horizontalDistance())));
         ArmorStand camera = new ArmorStand(mc.level, 0.0, 0.0, 0.0);
         camera.snapTo(eye.x, eye.y - camera.getEyeHeight(), eye.z, yaw, pitch);
         camera.setYHeadRot(yaw);
         camera.setOldPosAndRot();
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         mc.setCameraEntity(camera);
      });
      s.capture("forest_pup", ClientAudit.InGame.class, 0.75F);
      s.action("restore_travelers_camera", ClientAudit.InGame.class, 0.1F, (mc, sc) -> {
         mc.setCameraEntity(mc.player);
         mc.options.setCameraType(original[0]);
         mc.options.fov().set(originalFov[0]);
         if (mc.gui.hud.isHidden() != wasHidden[0]) {
            mc.gui.hud.toggle();
         }
      });
   }
}
