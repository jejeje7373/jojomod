package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.release.ReleaseGate;
import com.blockclover.worldgen.HageWorld;
import com.blockclover.worldgen.rules.HageSpawn;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ServerboundMoveVehiclePacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.Pos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.vehicle.boat.Boat;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public final class ReleaseBoundaryChecks {
   private static final Class<?> GAME = ClientAudit.InGame.class;

   private ReleaseBoundaryChecks() {
   }

   public static void append(ClientAudit.Script s) {
      float[] health = new float[1];
      s.action("gate_face_road", GAME, 0.0F, (mc, log) -> {
         HageQa.teleport(mc, 766.5, 77.0, 86.5, -90.0F, 0.0F, GameType.SURVIVAL);
         health[0] = HageQa.onServer(mc, p -> p.getHealth());
      });
      s.waitFor("gate_road_arrival", GAME, 0.3F, 15.0F, mc -> mc.player != null && Math.abs(mc.player.getX() - 766.5) < 0.1 && mc.player.onGround());
      s.action("gate_press_forward", GAME, 0.0F, (mc, log) -> mc.options.keyUp.setDown(true));
      s.capture("gate_road_edge", GAME, 0.95F);
      s.action("gate_release_forward", GAME, 1.4F, (mc, log) -> mc.options.keyUp.setDown(false));
      s.action(
         "gate_walk_and_warps",
         GAME,
         1.7F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               Vec3 edge = p.position();
               HageQa.result(
                  log,
                  "forward_stops_at_body_edge",
                  ReleaseGate.current(p) == 1 && p.getX() > 767.0 && p.getBoundingBox().maxX <= 768.0 && p.getHealth() >= health[0],
                  edge + " hp=" + p.getHealth()
               );
               denied(log, p, "east_road", 768.2, 77.0, 86.0);
               denied(log, p, "west_terrain", -1152.5, 118.0, 0.0);
               denied(log, p, "north_terrain", 0.0, 142.0, -768.5);
               denied(log, p, "south_terrain", 0.0, 138.0, 768.5);
               denied(log, p, "diagonal_corner", 767.85, 220.0, -767.85);
               denied(log, p, "below_terrain", 768.5, -48.0, 86.0);
               denied(log, p, "distant_horizon", 4600.0, 246.0, 2100.0);
               MinecraftServer server = p.level().getServer();
               boolean world = p.teleportTo(server.overworld(), 0.5, 90.0, 0.5, Set.of(), 0.0F, 0.0F, true);
               HageQa.result(log, "no_dimension_exit", !world && p.level().dimension() == HageWorld.LEVEL, p.level().dimension().toString());
               server.getCommands()
                  .performPrefixedCommand(server.createCommandSourceStack().withEntity(p).withLevel(p.level()).withSuppressedOutput(), "tp @s 847 77 105");
               HageQa.result(log, "command_nonop_target", edge.equals(p.position()), p.position().toString());
               p.connection.teleport(820.0, 85.0, 86.5, -90.0F, 0.0F);
               HageQa.result(log, "direct_connection_warp", edge.equals(p.position()), p.position().toString());
               p.teleportRelative(5.0, 0.0, 0.0);
               HageQa.result(log, "relative_warp", edge.equals(p.position()), p.position().toString());
               p.teleportTo(p.level(), 766.5, 77.0, 86.5, Set.of(), -90.0F, 0.0F, true);
               return null;
            }
         )
      );
      s.waitFor("gate_water_ready", GAME, 2.2F, 5.0F, mc -> mc.player != null && mc.player.onGround() && Math.abs(mc.player.getX() - 766.5) < 0.1);
      s.action("gate_water_crossing", GAME, 0.0F, (mc, log) -> HageQa.onServer(mc, p -> {
         BlockPos start = p.blockPosition();
         ServerLevel level = p.level();
         List<BlockState> old = IntStream.range(0, 3).mapToObj(ix -> level.getBlockState(start.east(ix))).toList();
         boolean var9 = false /* VF: Semaphore variable */;

         try {
            var9 = true;

            for (int i = 0; i < old.size(); i++) {
               level.setBlock(start.east(i), Blocks.WATER.defaultBlockState(), 2);
            }

            packetProbe(log, p, "water", !level.getFluidState(start).isEmpty(), 0.0);
            var9 = false;
         } finally {
            if (var9) {
               for (int i = 0; i < old.size(); i++) {
                  level.setBlock(start.east(i), old.get(i), 2);
               }
            }
         }

         for (int i = 0; i < old.size(); i++) {
            level.setBlock(start.east(i), old.get(i), 2);
         }

         p.getAbilities().mayfly = true;
         p.getAbilities().flying = true;
         p.onUpdateAbilities();
         p.teleportTo(level, 766.5, 230.0, 86.5, Set.of(), -90.0F, 0.0F, true);
         return null;
      }));
      s.waitFor("gate_airborne", GAME, 0.4F, 8.0F, mc -> mc.player != null && mc.player.getY() > 210.0);
      s.action("gate_flight", GAME, 0.0F, (mc, log) -> HageQa.onServer(mc, p -> {
         packetProbe(log, p, "flight", p.getAbilities().flying && p.getY() > 210.0, -0.5);
         p.teleportTo(p.level(), 766.5, 77.0, 86.5, Set.of(), -90.0F, 0.0F, true);
         p.getAbilities().flying = false;
         p.getAbilities().mayfly = false;
         p.onUpdateAbilities();
         p.resetFallDistance();
         return null;
      }));
      s.waitFor("gate_boat_ready", GAME, 0.5F, 8.0F, mc -> mc.player != null && mc.player.onGround());
      s.action("gate_board_boat", GAME, 0.0F, (mc, log) -> HageQa.onServer(mc, p -> {
         Boat boat = (Boat)EntityTypes.OAK_BOAT.create(p.level(), EntitySpawnReason.COMMAND);
         if (boat == null) {
            throw new IllegalStateException("Cannot create gate test boat");
         } else {
            boat.snapTo(p.getX(), p.getY(), p.getZ(), -90.0F, 0.0F);
            p.level().addFreshEntity(boat);
            if (!p.startRiding(boat, true, true)) {
               boat.discard();
               log.fail("Gate fixture could not board its boat");
            }

            return null;
         }
      }));
      s.waitFor("gate_seated", GAME, 0.5F, 5.0F, mc -> mc.player != null && mc.player.isPassenger());
      s.action(
         "gate_mounted_crossing",
         GAME,
         0.0F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               Entity boat = p.getRootVehicle();
               if (boat == p) {
                  log.fail("No boat at the gate");
                  return null;
               } else {
                  try {
                     double start = boat.getX();
                     p.connection.handleMoveVehicle(new ServerboundMoveVehiclePacket(boat.position().add(0.12, 0.0, 0.0), -90.0F, 0.0F, true));
                     double moved = boat.getX();
                     p.connection.handleMoveVehicle(new ServerboundMoveVehiclePacket(new Vec3(767.55, boat.getY(), boat.getZ()), -90.0F, 0.0F, true));
                     HageQa.result(
                        log,
                        "mounted_body_stays_inside",
                        moved > start && boat.getX() == moved && boat.getBoundingBox().maxX <= 768.0 && p.isPassenger(),
                        "start=" + start + " accepted=" + moved + " edge=" + boat.getBoundingBox().maxX
                     );
                  } finally {
                     p.stopRiding();
                     boat.discard();
                  }

                  return null;
               }
            }
         )
      );
      s.action("gate_old_outside_position", GAME, 0.55F, (mc, log) -> HageQa.onServer(mc, p -> {
         p.snapTo(1200.5, 218.0, 86.5);
         HageQa.result(log, "old_position_outside", !ReleaseGate.allows(p, p.getX(), p.getZ()), p.position().toString());
         return null;
      }));
      s.waitFor(
         "gate_safe_return",
         GAME,
         0.8F,
         35.0F,
         mc -> mc.player != null && mc.player.onGround() && mc.player.position().distanceToSqr(HageSpawn.position()) < 400.0
      );
      s.action(
         "gate_verify_return",
         GAME,
         0.0F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               HageQa.result(
                  log,
                  "old_save_church_safe",
                  p.level().dimension() == HageWorld.LEVEL
                     && p.position().distanceToSqr(HageSpawn.position()) < 400.0
                     && p.onGround()
                     && p.level().noCollision(p)
                     && !p.isInWater()
                     && p.getHealth() >= health[0],
                  p.position() + " hp=" + p.getHealth() + " initial=" + health[0]
               );
               return p.teleportTo(p.level(), 766.5, 77.0, 86.5, Set.of(), -90.0F, 0.0F, true);
            }
         )
      );
      s.waitFor("gate_back_at_road", GAME, 0.5F, 15.0F, mc -> mc.player != null && mc.player.onGround() && Math.abs(mc.player.getX() - 766.5) < 0.1);
   }

   private static void packetProbe(ClientAudit.Script log, ServerPlayer p, String name, boolean staged, double dy) {
      double start = p.getX();
      p.connection.handleMovePlayer(new Pos(p.position().add(0.15, 0.0, 0.0), false, false));
      double moved = p.getX();
      double y = p.getY() + dy;
      double z = p.getZ() + 0.15;
      p.connection.handleMovePlayer(new Pos(768.5, y, z, false, false));
      HageQa.result(
         log,
         name + "_crossing",
         staged && moved > start && p.getX() == moved && p.getBoundingBox().maxX <= 768.0 && Math.abs(p.getY() - y) < 0.001 && Math.abs(p.getZ() - z) < 0.001,
         "staged=" + staged + " start=" + start + " accepted=" + moved + " final=" + p.position()
      );
   }

   private static void denied(ClientAudit.Script log, ServerPlayer p, String name, double x, double y, double z) {
      Vec3 from = p.position();
      boolean moved = p.teleportTo(p.level(), x, y, z, Set.of(), -90.0F, 0.0F, true);
      HageQa.result(log, name + "_denied", !moved && p.position().equals(from), "target=" + new Vec3(x, y, z) + " final=" + p.position());
   }
}
