package com.blockclover.release;

import com.blockclover.quest.QuestLoader;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.quest.site.SiteGround;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.worldgen.HageWorld;
import com.blockclover.worldgen.rules.HageSpawn;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundMoveVehiclePacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;

public final class ReleaseBoundary {
   public static final int CLIP_X = 1;
   public static final int CLIP_Z = 2;
   private static final Set<Relative> KEEP_VERTICAL = Set.of(Relative.DELTA_Y, Relative.Y_ROT, Relative.X_ROT);
   private static final Set<Relative> KEEP_X = Set.of(Relative.DELTA_X, Relative.DELTA_Y, Relative.Y_ROT, Relative.X_ROT);
   private static final Set<Relative> KEEP_Z = Set.of(Relative.DELTA_Z, Relative.DELTA_Y, Relative.Y_ROT, Relative.X_ROT);
   private static final WeakHashMap<ServerPlayer, ReleaseBoundary.Trail> TRAILS = new WeakHashMap<>();

   private ReleaseBoundary() {
   }

   public static void register() {
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, event -> {
         if (event.getEntity() instanceof ServerPlayer player) {
            check(player);
         }
      });
      NeoForge.EVENT_BUS.addListener(event -> TRAILS.remove(event.getEntity()));
      NeoForge.EVENT_BUS.addListener(event -> TRAILS.remove(event.getEntity()));
      NeoForge.EVENT_BUS
         .addListener(
            event -> {
               Entity subject = event.getEntity();
               if (subject instanceof ServerPlayer player) {
                  if (blockTeleport(player, event.getTargetLevel(), event.getTarget(), Set.of())) {
                     event.setCanceled(true);
                  }
               } else if (subject.getControllingPassenger() instanceof ServerPlayer rider
                  && rider.level().dimension() == HageWorld.LEVEL
                  && (
                     event.getTargetLevel().dimension() != HageWorld.LEVEL
                        || !fits(rider, subject, event.getTargetX() - subject.getX(), event.getTargetZ() - subject.getZ())
                  )
                  && !ReleaseGate.bypass(rider)) {
                  ReleaseGate.notice(rider);
                  event.setCanceled(true);
               }
            }
         );
   }

   private static boolean fits(ServerPlayer player, Entity body, double dx, double dz) {
      AABB box = body.getBoundingBox();
      return ReleaseGate.allows(player, box.minX + dx, box.minZ + dz, box.maxX + dx, box.maxZ + dz);
   }

   private static boolean inside(ServerPlayer player, Entity root, double dx, double dz) {
      return fits(player, player, dx, dz) && (root == player || fits(player, root, dx, dz));
   }

   public static boolean blockTeleport(ServerPlayer player, ServerLevel level, Vec3 target, Set<Relative> relatives) {
      if (level.dimension() != HageWorld.LEVEL) {
         if (player.level().dimension() != HageWorld.LEVEL || ReleaseGate.bypass(player)) {
            return false;
         }
      } else {
         double dx = relatives.contains(Relative.X) ? target.x : target.x - player.getX();
         double dz = relatives.contains(Relative.Z) ? target.z : target.z - player.getZ();
         if (dx == 0.0 && dz == 0.0 && player.level() == level || fits(player, player, dx, dz)) {
            return false;
         }
      }

      ReleaseGate.notice(player);
      return true;
   }

   public static int clippedAxes(ServerPlayer player, double x, double z) {
      if (player.level().dimension() == HageWorld.LEVEL && !player.isPassenger()) {
         double dx = x - player.getX();
         double dz = z - player.getZ();
         if (fits(player, player, dx, dz)) {
            return 0;
         } else if (fits(player, player, 0.0, dz)) {
            return 1;
         } else {
            return fits(player, player, dx, 0.0) ? 2 : 3;
         }
      } else {
         return 0;
      }
   }

   public static void correctPlayer(ServerPlayer player, Vec3 feet, int axes) {
      Set<Relative> keep = axes == 1 ? KEEP_Z : (axes == 2 ? KEEP_X : KEEP_VERTICAL);
      player.connection.teleport(new PositionMoveRotation(feet, Vec3.ZERO, 0.0F, 0.0F), keep);
      player.connection.resetPosition();
      ReleaseGate.notice(player);
   }

   public static boolean blockVehicle(ServerPlayer player, Entity root, double x, double z) {
      if (player.level().dimension() == HageWorld.LEVEL && !inside(player, root, x - root.getX(), z - root.getZ())) {
         stopVehicle(player, root);
         return true;
      } else {
         return false;
      }
   }

   private static void stopVehicle(ServerPlayer player, Entity root) {
      root.setDeltaMovement(0.0, root.getDeltaMovement().y, 0.0);
      player.connection.send(ClientboundMoveVehiclePacket.fromEntity(root));
      player.connection.resetPosition();
      ReleaseGate.notice(player);
   }

   private static void check(ServerPlayer player) {
      if (player.isAlive() && !player.isRemoved() && !player.hasData(CloverAttachments.HAGE_RESPAWN_PENDING)) {
         if (player.level().dimension() != HageWorld.LEVEL) {
            if (!(Boolean)player.getData(CloverAttachments.HAGE_PLACED) || ReleaseGate.bypass(player)) {
               return;
            }

            QuestState story = QuestService.state(player);
            if (story == null || !story.started) {
               return;
            }
         }

         ReleaseBoundary.Trail trail = TRAILS.computeIfAbsent(player, unused -> new ReleaseBoundary.Trail());
         Entity root = player.getRootVehicle();
         if (player.level().dimension() == HageWorld.LEVEL) {
            if (inside(player, root, 0.0, 0.0)) {
               trail.last = root.position();
               trail.vehicle = root.getId();
               return;
            }

            if (trail.last != null && trail.vehicle == root.getId() && trail.last.distanceToSqr(root.position()) <= 64.0) {
               Vec3 delta = trail.last.subtract(root.position());
               if (inside(player, root, delta.x, delta.z)
                  && player.level().hasChunkAt(BlockPos.containing(trail.last))
                  && player.level().noCollision(root, root.getBoundingBox().move(delta))) {
                  if (root == player) {
                     correctPlayer(player, trail.last, 3);
                  } else {
                     root.teleportTo(trail.last.x, trail.last.y, trail.last.z);
                     stopVehicle(player, root);
                  }

                  return;
               }
            }
         }

         if (!trail.loading && player.tickCount >= trail.retry) {
            MinecraftServer server = player.level().getServer();
            ServerLevel hage = server.getLevel(HageWorld.LEVEL);
            if (hage != null) {
               trail.loading = true;
               QuestLoader.Site tower = trail.tryTower ? QuestLoader.sites().get("tower_doors") : null;
               Vec3 at = tower == null ? HageSpawn.position() : Vec3.atBottomCenterOf(BlockPos.containing(tower.x(), tower.y(), tower.z()));
               ChunkPos chunk = ChunkPos.containing(BlockPos.containing(at));
               hage.getChunkSource()
                  .addTicketAndLoadWithRadius(TicketType.PLAYER_SPAWN, chunk, 1)
                  .whenCompleteAsync(
                     (ignored, error) -> {
                        trail.loading = false;
                        trail.retry = player.tickCount + 20;
                        if (error == null
                           && TRAILS.get(player) == trail
                           && server.getPlayerList().getPlayer(player.getUUID()) == player
                           && player.isAlive()
                           && !player.hasData(CloverAttachments.HAGE_RESPAWN_PENDING)
                           && !ReleaseGate.bypass(player)
                           && (player.level() != hage || !inside(player, player.getRootVehicle(), 0.0, 0.0))) {
                           Entity vehicle = player.getRootVehicle();
                           if (vehicle != player && vehicle.level() == hage && !(vehicle instanceof ServerPlayer)) {
                              float width = Math.max(vehicle.getBbWidth(), player.getBbWidth()) + 0.6F;
                              EntityDimensions mounted = EntityDimensions.fixed(width, vehicle.getBbHeight() + player.getDimensions(Pose.STANDING).height());
                              Vec3 berth = SiteGround.near(hage, at, 6, mounted);
                              if (berth != null) {
                                 vehicle.resetFallDistance();
                                 vehicle.setDeltaMovement(Vec3.ZERO);
                                 vehicle.teleportTo(berth.x, berth.y, berth.z);
                                 player.resetFallDistance();
                                 player.connection.teleport(player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot());
                                 stopVehicle(player, vehicle);
                                 return;
                              }
                           }

                           Vec3 safe = SiteGround.near(hage, at, 8, player.getDimensions(Pose.STANDING));
                           if (safe == null) {
                              trail.tryTower = !trail.tryTower;
                           } else {
                              player.stopRiding();
                              player.resetFallDistance();
                              player.setDeltaMovement(Vec3.ZERO);
                              player.teleportTo(hage, safe.x, safe.y, safe.z, Set.of(), player.getYRot(), player.getXRot(), true);
                              ReleaseGate.notice(player);
                           }
                        }
                     },
                     server
                  );
            }
         }
      }
   }

   private static final class Trail {
      Vec3 last;
      int vehicle;
      boolean loading;
      boolean tryTower;
      int retry;
   }
}
