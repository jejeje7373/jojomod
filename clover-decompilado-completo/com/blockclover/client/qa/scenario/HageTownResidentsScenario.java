package com.blockclover.client.qa.scenario;

import com.blockclover.client.npc.PersonMotion;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.people.TownResidentDirector;
import com.blockclover.quest.people.TownResidentPerson;
import com.blockclover.quest.people.TownResidentRules;
import com.blockclover.quest.site.SiteGround;
import com.blockclover.worldgen.TownResidentsData;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.arguments.EntityAnchorArgument.Anchor;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

public final class HageTownResidentsScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private UUID trackedWalkerId;
   private Vec3 trackedWalkerStart;
   private long walkStartTick;

   @Override
   public String description() {
      return "Verify ordinary roaming town residents across all 6 towns, movement, unload hysteresis and D-178 #9 Saussy visibility";
   }

   @Override
   public long timeoutSeconds() {
      return 420L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("world_loaded", ANY, 0.0F, 80.0F, mc -> {
         RoadQuestScenario.closeChapterCards(mc);
         return mc.player != null && mc.level != null && mc.getSingleplayerServer() != null;
      });
      s.command("set_hage_morning", ANY, 0.05F, "execute in blockclover:hage run time set 2000");
      s.action("setup_hage_daytime", ANY, 0.0F, (mc, log) -> HageQa.onServer(mc, player -> {
         player.setGameMode(GameType.SURVIVAL);
         QuestQa.reset(player);
         QuestQa.month(player, "may");
         travel(player, new Vec3(-24.5, 72.0, 4.5));
         return null;
      }));
      s.waitFor("hage_residents_spawn", ANY, 0.1F, 25.0F, mc -> {
         RoadQuestScenario.closeChapterCards(mc);
         return serverBool(mc, player -> {
            List<TownResidentPerson> hageResidents = TownResidentDirector.activeResidents("hage");
            return !hageResidents.isEmpty();
         });
      });
      s.action(
         "verify_hage_residents_and_pick_walker",
         ANY,
         0.1F,
         (mc, log) -> HageQa.onServer(
            mc,
            player -> {
               TownResidentsData.Town hageTown = TownResidentsData.load().town("hage");
               List<TownResidentPerson> list = TownResidentDirector.activeResidents("hage");
               boolean withinCap = !list.isEmpty() && list.size() <= hageTown.ambientTargetCount();
               boolean propertiesOk = list.stream()
                  .allMatch(
                     r -> r.transientSpawn() && !r.shouldBeSaved() && r.npcId().isEmpty() && !r.isSilent() && r.broadcastToPlayer(player) && r.brain() == null
                  );
               HageQa.result(
                  log,
                  "hage_residents_cap_and_flags",
                  withinCap && propertiesOk,
                  "count=" + list.size() + "/" + hageTown.ambientTargetCount() + " props=" + propertiesOk
               );
               TownResidentPerson walker = list.stream().filter(r -> r.distanceTo(player) <= 42.0).findFirst().orElse(list.getFirst());
               this.trackedWalkerId = walker.getUUID();
               this.trackedWalkerStart = walker.position();
               this.walkStartTick = player.level().getGameTime();
               player.lookAt(Anchor.EYES, walker.getEyePosition());
               return null;
            }
         )
      );
      s.waitFor("hage_resident_walks", ANY, 0.1F, 25.0F, mc -> {
         RoadQuestScenario.closeChapterCards(mc);
         return serverBool(mc, player -> {
            ServerLevel hage = HageQa.hage(player);
            if (hage.getEntity(this.trackedWalkerId) instanceof TownResidentPerson walker && !walker.isRemoved()) {
               double moved = walker.position().subtract(this.trackedWalkerStart).horizontalDistance();
               return moved >= 1.2 || hage.getGameTime() - this.walkStartTick >= 180L;
            } else {
               return false;
            }
         });
      });
      s.action(
         "check_hage_walk_and_pose",
         ANY,
         0.1F,
         (mc, log) -> {
            double moved = serverDouble(mc, player -> {
               if (HageQa.hage(player).getEntity(this.trackedWalkerId) instanceof TownResidentPerson walker) {
                  player.lookAt(Anchor.EYES, walker.getEyePosition());
                  return walker.position().subtract(this.trackedWalkerStart).horizontalDistance();
               } else {
                  return -1.0;
               }
            });
            boolean articulated = false;
            if (mc.level != null) {
               for (Entity clientEntity : mc.level.entitiesForRendering()) {
                  if (clientEntity instanceof CloverPerson person && person.getUUID().equals(this.trackedWalkerId)) {
                     articulated = PersonMotion.take(person) != null;
                     break;
                  }
               }
            }

            HageQa.result(
               log,
               "hage_resident_walked_and_articulated",
               moved >= 1.2 && articulated,
               "moved=" + String.format("%.2f", moved) + " articulated=" + articulated
            );
         }
      );
      s.capture("hage_residents_walk", ANY, 0.4F);
      s.action("check_well_speaker_clearance", ANY, 0.1F, (mc, log) -> HageQa.onServer(mc, player -> {
         Vec3 well = new Vec3(0.5, 73.0, 4.5);
         boolean clear = TownResidentDirector.activeResidents("hage").stream().allMatch(r -> r.position().distanceTo(well) >= 2.9);
         HageQa.result(log, "hage_well_speaker_unobstructed", clear, "active=" + TownResidentDirector.activeResidents("hage").size());
         return null;
      }));
      s.command("set_nighttime", ANY, 0.05F, "execute in blockclover:hage run time set 17000");
      s.waitFor("night_residents_unloaded", ANY, 0.1F, 15.0F, mc -> serverBool(mc, player -> TownResidentDirector.activeSlotCount() == 0));
      s.action("verify_night_zero", ANY, 0.05F, (mc, log) -> HageQa.onServer(mc, player -> {
         HageQa.result(log, "nightfall_zero_residents", TownResidentDirector.activeSlotCount() == 0, "activeSlots=" + TownResidentDirector.activeSlotCount());
         return null;
      }));
      s.command("set_daytime_again", ANY, 0.05F, "execute in blockclover:hage run time set 4000");
      s.waitFor("daytime_residents_restored", ANY, 0.1F, 20.0F, mc -> serverBool(mc, player -> !TownResidentDirector.activeResidents("hage").isEmpty()));
      s.action("move_to_wilderness", ANY, 0.1F, (mc, log) -> HageQa.onServer(mc, player -> {
         travel(player, new Vec3(320.5, 92.0, 420.5));
         return null;
      }));
      s.waitFor("wilderness_zero_slots", ANY, 0.1F, 15.0F, mc -> serverBool(mc, player -> TownResidentDirector.activeSlotCount() == 0));
      s.action(
         "verify_wilderness_zero",
         ANY,
         0.05F,
         (mc, log) -> HageQa.onServer(
            mc,
            player -> {
               HageQa.result(
                  log, "wilderness_zero_active_slots", TownResidentDirector.activeSlotCount() == 0, "activeSlots=" + TownResidentDirector.activeSlotCount()
               );
               return null;
            }
         )
      );
      this.visitTown(s, "millers_hamlet", new Vec3(1390.5, 93.0, 91.5), false);
      this.visitTown(s, "upper_muster", new Vec3(2000.5, 135.0, 66.5), true);
      this.visitTown(s, "kikka", new Vec3(2920.5, 125.0, -120.5), true);
      this.visitTown(s, "saussy", new Vec3(910.5, 86.0, 2447.5), true);
      s.action(
         "verify_saussy_d178_9_hook",
         ANY,
         0.1F,
         (mc, log) -> HageQa.onServer(
            mc,
            player -> {
               List<TownResidentPerson> saussy = TownResidentDirector.activeResidents("saussy");
               boolean defaultVisible = !saussy.isEmpty() && saussy.stream().allMatch(r -> r.broadcastToPlayer(player));
               QuestQa.start(player, "prelude/may_mark");
               QuestData.Step activeStep = QuestService.currentStep(player, "prelude/may_mark");
               String stepId = activeStep == null ? "" : activeStep.id;

               boolean hiddenForEvacuator;
               boolean visibleForPeer;
               try {
                  TownResidentDirector.configureSaussyEvacuation("prelude/may_mark", stepId);
                  hiddenForEvacuator = !stepId.isEmpty() && saussy.stream().noneMatch(r -> r.broadcastToPlayer(player));
                  visibleForPeer = saussy.stream().allMatch(r -> TownResidentRules.visibleToViewer("saussy", r.position(), player.position(), false));
               } finally {
                  TownResidentDirector.configureSaussyEvacuation(null, null);
               }

               boolean restoredAfterEnd = saussy.stream().allMatch(r -> r.broadcastToPlayer(player));
               HageQa.result(
                  log,
                  "saussy_d178_9_default_and_per_viewer_hook",
                  defaultVisible && hiddenForEvacuator && visibleForPeer && restoredAfterEnd,
                  "count="
                     + saussy.size()
                     + " defaultVisible="
                     + defaultVisible
                     + " hiddenForEvacuator="
                     + hiddenForEvacuator
                     + " visibleForPeer="
                     + visibleForPeer
                     + " restored="
                     + restoredAfterEnd
               );
               return null;
            }
         )
      );
      this.visitTown(s, "royal_capital", new Vec3(4480.5, 431.0, -149.5), false);
      s.done(ANY, 0.1F);
   }

   private void visitTown(ClientAudit.Script s, String townId, Vec3 nearStop, boolean capture) {
      s.action("travel_" + townId, ANY, 0.05F, (mc, log) -> HageQa.onServer(mc, player -> {
         TownResidentsData.Town town = TownResidentsData.load().town(townId);
         Vec3 target = nearStop;
         if (town != null && !town.routes().isEmpty()) {
            BlockPos stop = town.routes().getFirst().stops().getFirst().at();
            target = new Vec3(stop.getX() + 0.5, stop.getY(), stop.getZ() + 0.5);
         }

         ServerLevel hage = HageQa.hage(player);
         hage.getChunkAt(BlockPos.containing(target));
         Vec3 safe = SiteGround.near(hage, target, 4);
         travel(player, safe != null ? safe : target);
         return null;
      }));
      s.waitFor("spawn_" + townId, ANY, 0.1F, 25.0F, mc -> serverBool(mc, player -> !TownResidentDirector.activeResidents(townId).isEmpty()));
      s.action(
         "verify_" + townId,
         ANY,
         0.1F,
         (mc, log) -> HageQa.onServer(
            mc,
            player -> {
               TownResidentsData.Town town = TownResidentsData.load().town(townId);
               List<TownResidentPerson> list = TownResidentDirector.activeResidents(townId);
               boolean ok = !list.isEmpty()
                  && list.size() <= town.ambientTargetCount()
                  && list.stream().allMatch(r -> r.broadcastToPlayer(player) && r.transientSpawn() && !r.shouldBeSaved());
               if (!list.isEmpty()) {
                  player.lookAt(Anchor.EYES, list.getFirst().getEyePosition());
               }

               HageQa.result(log, "town_residents_live_" + townId, ok, "count=" + list.size() + "/" + town.ambientTargetCount());
               return null;
            }
         )
      );
      if (capture) {
         s.capture(townId + "_residents", ANY, 0.4F);
      }
   }

   private static void travel(ServerPlayer player, Vec3 point) {
      ServerLevel hage = HageQa.hage(player);
      hage.getChunkAt(BlockPos.containing(point));
      player.teleportTo(hage, point.x, point.y, point.z, Set.of(), player.getYRot(), player.getXRot(), true);
      player.fallDistance = 0.0;
   }

   private static boolean serverBool(Minecraft mc, Function<ServerPlayer, Boolean> fn) {
      try {
         return Boolean.TRUE.equals(HageQa.onServer(mc, fn));
      } catch (Exception var3) {
         throw new IllegalStateException(var3);
      }
   }

   private static double serverDouble(Minecraft mc, Function<ServerPlayer, Double> fn) {
      try {
         return HageQa.onServer(mc, fn);
      } catch (Exception var3) {
         throw new IllegalStateException(var3);
      }
   }
}
