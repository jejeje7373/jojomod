package com.blockclover.client.qa.scenario;

import com.blockclover.ceremony.CeremonyProgress;
import com.blockclover.ceremony.CeremonySite;
import com.blockclover.ceremony.CloverCeremony;
import com.blockclover.ceremony.GrimoirePoolRules;
import com.blockclover.client.ceremony.CeremonyVisuals;
import com.blockclover.client.ceremony.ClientCeremony;
import com.blockclover.client.magic.unlock.UnlockMoment;
import com.blockclover.client.magic.unlock.UnlockMomentQueue;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.magic.CloverGrimoireItem;
import com.blockclover.network.CeremonyStatePayload;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestRules;
import com.blockclover.quest.QuestService;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverStats;
import com.mojang.authlib.GameProfile;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.arguments.EntityAnchorArgument.Anchor;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.neoforged.neoforge.client.ClientHooks;
import net.neoforged.neoforge.client.event.InputEvent.InteractionKeyMappingTriggered;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent;
import org.joml.Vector3fc;

public final class TowerDepartureScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final Vec3 AISLE = CeremonySite.toWorld(new Vec3(21.85, 4.0, 37.75));
   private static final Vec3 BETWEEN_DOORS = CeremonySite.toWorld(new Vec3(21.5, 4.0, 42.0));
   private static final Vec3 THRESHOLD = CeremonySite.toWorld(new Vec3(21.5, 4.0, 46.9));
   private List<BlockPos> entranceDoors = List.of();
   private Vec3 residentCamera;

   @Override
   public String description() {
      return "The awarded tower cohort fades once on the owner's exit";
   }

   @Override
   public void build(ClientAudit.Script script) {
      script.action("enter_aisle", GAME, 0.5F, (mc, log) -> {
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         HageQa.onServer(mc, p -> {
            CloverCeremony.qaRestore(p, CeremonyProgress.NEW.reserve(GrimoirePoolRules.entry("noelle")));
            p.removeData(CloverAttachments.BOUND_GRIMOIRES);
            p.removeData(CloverAttachments.UNLOCK_MARKS);
            p.removeData(CloverAttachments.PAGE_BOOKMARKS);
            CloverStats.setLevel(p, 1);
            Inventory inventory = p.getInventory();

            for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
               if (inventory.getItem(slot).getItem() instanceof CloverGrimoireItem) {
                  inventory.setItem(slot, ItemStack.EMPTY);
               }
            }

            if (QuestQa.reset(p) && QuestQa.start(p, "prelude/m6") && !QuestRules.isDone(QuestService.state(p), "prelude/m6")) {
               return null;
            } else {
               throw new IllegalStateException("Tower fixture did not start with an unpaid March tower quest.");
            }
         });
         stage(mc, AISLE);
      });
      script.waitFor("tower_and_candidate_aisle_loaded", GAME, 0.0F, 65.0F, HageQa.settled(AISLE.x, AISLE.z, 2));
      script.waitFor("unaltered_ceremony_cohort", GAME, 0.0F, 65.0F, mc -> ClientCeremony.inHall() && CeremonyVisuals.lastCastCount() == 24);
      script.action(
         "speak_to_tower_candidate",
         GAME,
         0.15F,
         (mc, log) -> {
            InteractionKeyMappingTriggered input = ClientHooks.onClickInput(1, mc.options.keyUse, InteractionHand.MAIN_HAND);
            HageQa.result(
               log,
               "candidate_claimed_use",
               input.isCanceled(),
               "Native Use at " + mc.player.position() + " with candidate " + CeremonySite.TALKER + ", receipt " + ClientCeremony.state()
            );
         }
      );
      script.waitFor("candidate_reply", GAME, 0.0F, 8.0F, mc -> ClientCeremony.conversing());
      script.action("take_ordinary_mark", GAME, 0.1F, (mc, log) -> stage(mc, CeremonySite.MARK));
      script.waitFor("owner_scene_playing", GAME, 0.0F, 18.0F, mc -> ClientCeremony.active());
      script.action(
         "paid_neighbor_exits_during_live_award",
         GAME,
         0.1F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               CeremonyStatePayload before = CloverCeremony.snapshot(p);
               FakePlayer peer = new FakePlayer(p.level(), new GameProfile(UUID.randomUUID(), "TowerNeighbor"));
               peer.setPos(CeremonySite.MARK);
               CeremonyProgress paid = CeremonyProgress.NEW.converse().reserve(GrimoirePoolRules.entry("asta")).receive(true);
               CloverCeremony.qaRestore(peer, paid);
               boolean inside = !CloverCeremony.snapshot(peer).departed();
               peer.setPos(CeremonySite.toWorld(new Vec3(23.5, 4.0, 51.0)));
               NeoForge.EVENT_BUS.post(new PlayerLoggedOutEvent(peer));
               HageQa.result(
                  log,
                  "peer_only_retires_its_cohort",
                  inside && CloverCeremony.progress(peer).departed() && before.equals(CloverCeremony.snapshot(p)) && CloverCeremony.scheduled(p),
                  "Neighbor's paid receipt records exit while the live owner's cue and cast continue"
               );
               return null;
            }
         )
      );
      script.waitFor(
         "award_hands_back_with_cohort_present",
         ANY,
         0.0F,
         45.0F,
         mc -> !ClientCeremony.active() && ClientCeremony.completed() && ClientCeremony.cohortOpacity(0.0F) == 1.0F && CeremonyVisuals.lastCastCount() == 24
      );
      HageQa.putAwayReveal(script, "owner");
      script.waitFor(
         "ordinary_control_after_award_presentations",
         GAME,
         1.0F,
         35.0F,
         mc -> !UnlockMoment.active() && UnlockMomentQueue.queue().isEmpty() && !ClientCeremony.active()
      );
      script.action(
         "approach_inside_of_wooden_doors",
         GAME,
         0.25F,
         (mc, log) -> HageQa.teleport(mc, BETWEEN_DOORS.x, BETWEEN_DOORS.y, BETWEEN_DOORS.z, 90.0F, 0.0F, GameType.SURVIVAL)
      );
      script.waitFor(
         "find_two_actual_door_leaves",
         GAME,
         0.25F,
         12.0F,
         mc -> {
            if (mc.player.position().distanceToSqr(BETWEEN_DOORS) > 1.0) {
               return false;
            } else {
               BlockPos at = BlockPos.containing(BETWEEN_DOORS);
               this.entranceDoors = BlockPos.betweenClosedStream(at.offset(-4, -1, -3), at.offset(4, 2, 3))
                  .filter(
                     pos -> mc.level.getBlockState(pos).getBlock() instanceof DoorBlock
                        && mc.level.getBlockState(pos).getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER
                  )
                  .<BlockPos>map(BlockPos::immutable)
                  .sorted(Comparator.comparingDouble(pos -> Vec3.atCenterOf(pos).distanceToSqr(BETWEEN_DOORS)))
                  .limit(2L)
                  .toList();
               return this.entranceDoors.size() == 2;
            }
         }
      );

      for (int i = 0; i < 2; i++) {
         int leaf = i;
         script.action(
            "use_entrance_leaf_" + i,
            GAME,
            0.25F,
            (mc, log) -> {
               BlockPos door = this.entranceDoors.get(leaf);
               if (!(Boolean)mc.level.getBlockState(door).getValue(DoorBlock.OPEN)) {
                  Vec3 aim = Vec3.atCenterOf(door.above());
                  mc.player.lookAt(Anchor.EYES, aim);
                  BlockHitResult hit = mc.level
                     .clip(
                        new ClipContext(
                           mc.player.getEyePosition(), aim.add(aim.subtract(mc.player.getEyePosition()).normalize()), Block.OUTLINE, Fluid.NONE, mc.player
                        )
                     );
                  if (hit.getType() == Type.BLOCK && hit.getBlockPos().equals(door.above())) {
                     mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, hit);
                  } else {
                     throw new IllegalStateException("Cannot reach tower door " + door + " from " + mc.player.position() + ", hit " + hit.getBlockPos());
                  }
               }
            }
         );
         script.waitFor("door_leaf_open_" + i, GAME, 0.1F, 6.0F, mc -> (Boolean)mc.level.getBlockState(this.entranceDoors.get(leaf)).getValue(DoorBlock.OPEN));
      }

      script.action("stand_just_inside_open_door", GAME, 0.35F, (mc, log) -> stage(mc, THRESHOLD));
      script.action(
         "check_threshold_position",
         GAME,
         0.5F,
         (mc, log) -> log.log(
            "door feet="
               + mc.player.position()
               + " local="
               + CeremonySite.toLocal(mc.player.position())
               + " departed="
               + ClientCeremony.state().departed()
               + " opacity="
               + ClientCeremony.cohortOpacity(0.0F)
               + " cast="
               + CeremonyVisuals.lastCastCount()
         )
      );
      script.waitFor(
         "inside_door_looking_back_into_hall",
         GAME,
         0.0F,
         15.0F,
         mc -> mc.player.position().distanceToSqr(THRESHOLD) < 2.0 && ClientCeremony.inHall() && CeremonyVisuals.lastCastCount() == 24
      );
      script.capture("awarded_cohort_inside_door", GAME, 0.1F);
      script.action("walk_backwards_out_of_tower", GAME, 0.0F, (mc, log) -> mc.options.keyDown.setDown(true));
      script.waitFor("visible_partial_fade", GAME, 0.0F, 12.0F, mc -> {
         float opacity = ClientCeremony.cohortOpacity(0.0F);
         if (!(opacity >= 0.83F) && !(opacity <= 0.18F) && CeremonyVisuals.lastCastCount() != 0) {
            mc.options.keyDown.setDown(false);
            return true;
         } else {
            return false;
         }
      });
      script.capture("cohort_fading_outside_door", GAME, 0.0F);
      script.waitFor(
         "cohort_and_books_gone",
         GAME,
         0.0F,
         8.0F,
         mc -> ClientCeremony.state().departed()
            && CeremonyVisuals.lastCastCount() == 0
            && CeremonyVisuals.lastBookCount() == 0
            && ClientCeremony.cohortOpacity(0.0F) == 0.0F
      );
      script.action("return_to_tower", GAME, 0.1F, (mc, log) -> stage(mc, AISLE));
      script.waitFor(
         "return_keeps_tower_clear",
         GAME,
         0.25F,
         16.0F,
         mc -> ClientCeremony.inHall() && ClientCeremony.state().departed() && CeremonyVisuals.lastCastCount() == 0 && CeremonyVisuals.lastBookCount() == 0
      );
      script.capture("tower_after_return", GAME, 0.0F);
      script.action("leave_world_inside_tower", GAME, 0.25F, (mc, log) -> mc.disconnectFromWorld(Component.empty()));
      script.waitFor("saved_world_closed", ANY, 0.0F, 55.0F, mc -> mc.level == null && mc.getSingleplayerServer() == null);
      script.action(
         "reopen_same_world",
         ANY,
         0.3F,
         (mc, log) -> mc.createWorldOpenFlows().openWorld(System.getProperty("blockclover.clientAuditWorld", "CloverQaFlat"), () -> {})
      );
      script.waitFor(
         "rejoin_receipt_and_empty_hall",
         ANY,
         0.25F,
         70.0F,
         mc -> ClientCeremony.inHall() && ClientCeremony.completed() && ClientCeremony.state().departed() && CeremonyVisuals.lastCastCount() == 0
      );
      script.action("later_resident_visits_tower", GAME, 0.1F, (mc, log) -> HageQa.onServer(mc, p -> {
         QuestQa.start(p, "prelude/sep_inspect");
         return null;
      }));
      script.waitFor("ordinary_drouot_arrives", GAME, 0.2F, 24.0F, mc -> resident(mc) != null);
      script.action("face_the_visiting_resident", GAME, 0.2F, (mc, log) -> {
         CloverPerson actor = resident(mc);
         Vec3 position = actor.position();
         Vec3 toward = AISLE.subtract(position).multiply(1.0, 0.0, 1.0).normalize();
         this.residentCamera = position.add(toward.scale(4.0));
         float yaw = (float)Math.toDegrees(Math.atan2(toward.x, -toward.z));
         HageQa.teleport(mc, this.residentCamera.x, this.residentCamera.y, this.residentCamera.z, yaw, 0.0F, GameType.SURVIVAL);
      });
      script.waitFor(
         "tower_chunks_rendered_after_rejoin",
         GAME,
         0.0F,
         65.0F,
         mc -> mc.player.onGround()
            && Math.hypot(mc.player.getX() - this.residentCamera.x, mc.player.getZ() - this.residentCamera.z) < 2.0
            && HageQa.missingChunks(mc, mc.player.chunkPosition().x(), mc.player.chunkPosition().z(), 2) == 0
            && mc.levelRenderer.hasRenderedAllSections()
      );
      script.action("look_toward_drouot", GAME, 0.1F, (mc, log) -> mc.player.lookAt(Anchor.EYES, resident(mc).getEyePosition()));
      script.waitFor(
         "resident_on_screen_with_clear_sight",
         GAME,
         0.5F,
         20.0F,
         mc -> {
            CloverPerson actor = resident(mc);
            if (actor == null) {
               return false;
            } else {
               Vec3 eye = actor.getEyePosition();
               Camera cam = mc.gameRenderer.mainCamera();
               Vec3 aim = mc.gameRenderer.projectPointToScreen(eye);
               Vector3fc forward = cam.forwardVector();
               return eye.subtract(cam.position()).dot(new Vec3(forward.x(), forward.y(), forward.z())) > 0.0
                  && Math.abs(aim.x) < 0.85
                  && Math.abs(aim.y) < 0.85
                  && mc.player.hasLineOfSight(actor);
            }
         }
      );
      script.capture("resident_drouot_without_ceremony", GAME, 0.7F);
   }

   private static CloverPerson resident(Minecraft mc) {
      return (CloverPerson)mc.level
         .getEntitiesOfClass(CloverPerson.class, mc.player.getBoundingBox().inflate(44.0), person -> person.npcId().equals("drouot") && !person.isInvisible())
         .stream()
         .findFirst()
         .orElse(null);
   }

   private static void stage(Minecraft mc, Vec3 at) throws Exception {
      HageQa.teleport(mc, at.x, at.y, at.z, -90.0F, 0.0F, GameType.SURVIVAL);
   }
}
