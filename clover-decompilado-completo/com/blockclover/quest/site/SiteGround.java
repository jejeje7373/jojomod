package com.blockclover.quest.site;

import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestLoader;
import com.blockclover.quest.QuestWaypoints;
import com.blockclover.worldgen.map.CloverMapUpdates;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.Direction.Axis;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FarmlandBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

public final class SiteGround {
   static final int REACH = 16;
   private static final int STEP = 3;
   private static final int TIDY = 4;

   private SiteGround() {
   }

   @Nullable
   public static Vec3 place(ServerLevel hage, String place) {
      QuestData data = QuestLoader.data();
      QuestData.Place p = data == null ? null : data.place(place);
      Vec3 at = p == null ? null : QuestWaypoints.position(hage, p);
      return at != null && !Double.isNaN(at.y) ? at : null;
   }

   @Nullable
   public static Vec3 anchor(String place, String name) {
      QuestLoader.Site site = QuestLoader.sites().get(place);
      JsonObject anchors = site != null && site.anchors() != null && site.anchors().isJsonObject() ? site.anchors().getAsJsonObject() : null;
      if (anchors != null && anchors.has(name) && anchors.get(name).isJsonArray() && anchors.getAsJsonArray(name).size() == 3) {
         JsonArray a = anchors.getAsJsonArray(name);
         return new Vec3(a.get(0).getAsInt() + 0.5, a.get(1).getAsInt(), a.get(2).getAsInt() + 0.5);
      } else {
         return null;
      }
   }

   public static List<Vec3> anchors(String place, String prefix) {
      List<Vec3> out = new ArrayList<>();

      Vec3 at;
      while ((at = anchor(place, prefix + "_" + (out.size() + 1))) != null) {
         out.add(at);
      }

      return out;
   }

   @Nullable
   public static Vec3 near(ServerLevel level, Vec3 at) {
      return near(level, at, 16);
   }

   @Nullable
   public static Vec3 near(ServerLevel level, Vec3 at, int reach) {
      return near(level, at, reach, null);
   }

   @Nullable
   public static Vec3 near(ServerLevel level, Vec3 at, int reach, @Nullable EntityDimensions body) {
      Vec3 tidy = search(level, at, Math.min(4, reach), true, body, null, null);
      return tidy != null ? tidy : search(level, at, reach, false, body, null, null);
   }

   @Nullable
   public static Vec3 groundOf(ServerLevel level, Vec3 at) {
      Vec3 grounded = near(level, at, 2, null);
      return grounded != null ? grounded : stand(level, at, false, null);
   }

   public static boolean reachableOnFoot(ServerLevel level, Vec3 from, Vec3 to) {
      int fx = Mth.floor(from.x);
      int fy = Mth.floor(from.y);
      int fz = Mth.floor(from.z);
      int tx = Mth.floor(to.x);
      int ty = Mth.floor(to.y);
      int tz = Mth.floor(to.z);
      if (loaded(level, fx, fz) && loaded(level, tx, tz)) {
         SiteReachRules.ColumnProbe probe = columnProbe(level);
         return SiteReachRules.reachableOnFoot(probe, fx, fy, fz, tx, ty, tz, SiteReachRules.stepBudget(fx, fz, tx, tz), 1200);
      } else {
         return false;
      }
   }

   @Nullable
   public static Vec3 nearReachable(
      ServerLevel level, Vec3 at, int reach, @Nullable EntityDimensions body, @Nullable Vec3 arenaOrigin, @Nullable Vec3 playerFrom
   ) {
      Vec3 tidy = search(level, at, Math.min(4, reach), true, body, arenaOrigin, playerFrom);
      return tidy != null ? tidy : search(level, at, reach, false, body, arenaOrigin, playerFrom);
   }

   @Nullable
   public static Vec3 firm(ServerLevel level, Vec3 at) {
      int x = Mth.floor(at.x);
      int z = Mth.floor(at.z);
      if (!CloverMapUpdates.siteAvailable(level, BlockPos.containing(at))) {
         return null;
      } else if (loaded(level, x - 16 - 2, z - 16 - 2)
         && loaded(level, x + 16 + 2, z + 16 + 2)
         && loaded(level, x - 16 - 2, z + 16 + 2)
         && loaded(level, x + 16 + 2, z - 16 - 2)
         && loaded(level, x, z)) {
         for (int r = 0; r <= 16; r++) {
            for (int dx = -r; dx <= r; dx++) {
               for (int dz = -r; dz <= r; dz += Math.abs(dx) == r ? 1 : Math.max(1, 2 * r)) {
                  Vec3 spot = stand(level, new Vec3(x + dx + 0.5, surface(level, x + dx, z + dz), z + dz + 0.5), true, null);
                  if (spot != null && flat(level, x + dx, z + dz)) {
                     return spot;
                  }
               }
            }
         }

         return null;
      } else {
         return null;
      }
   }

   private static boolean flat(ServerLevel level, int x, int z) {
      int y = surface(level, x, z);

      for (int dx = -2; dx <= 2; dx++) {
         for (int dz = -2; dz <= 2; dz++) {
            int there = surface(level, x + dx, z + dz);
            if (Math.abs(there - y) > 1
               || level.getBlockState(new BlockPos(x + dx, there - 1, z + dz)).getCollisionShape(level, new BlockPos(x + dx, there - 1, z + dz)).isEmpty()
               || level.getBlockState(new BlockPos(x + dx, there - 2, z + dz)).isAir()) {
               return false;
            }
         }
      }

      return true;
   }

   @Nullable
   private static Vec3 search(
      ServerLevel level, Vec3 at, int reach, boolean tidy, @Nullable EntityDimensions body, @Nullable Vec3 arenaOrigin, @Nullable Vec3 playerFrom
   ) {
      int x = Mth.floor(at.x);
      int y = Mth.floor(at.y);
      int z = Mth.floor(at.z);
      if (!CloverMapUpdates.siteAvailable(level, BlockPos.containing(at))) {
         return null;
      } else {
         boolean sky = loaded(level, x, z) && surface(level, x, z) <= y + 1;

         for (int r = 0; r <= reach; r++) {
            for (int dx = -r; dx <= r; dx++) {
               for (int dz = -r; dz <= r; dz += Math.abs(dx) == r ? 1 : Math.max(1, 2 * r)) {
                  if (loaded(level, x + dx, z + dz)) {
                     for (int i = 0; i <= 6; i++) {
                        Vec3 spot = stand(level, at.add(dx, i % 2 == 0 ? -i / 2 : (i + 1) / 2, dz), tidy, body);
                        if (spot != null && (!sky || surface(level, x + dx, z + dz) <= Mth.floor(spot.y) + 1) && reaches(level, spot, arenaOrigin, playerFrom)) {
                           return spot;
                        }
                     }
                  }
               }
            }
         }

         return null;
      }
   }

   private static boolean reaches(ServerLevel level, Vec3 spot, @Nullable Vec3 arenaOrigin, @Nullable Vec3 playerFrom) {
      return arenaOrigin != null && !reachableOnFoot(level, arenaOrigin, spot)
         ? false
         : playerFrom == null || !(playerFrom.subtract(spot).horizontalDistance() <= 56.0) || reachableOnFoot(level, playerFrom, spot);
   }

   private static SiteReachRules.ColumnProbe columnProbe(final ServerLevel level) {
      return new SiteReachRules.ColumnProbe() {
         @Override
         public int standingY(int x, int hintY, int z) {
            if (!SiteGround.loaded(level, x, z)) {
               return Integer.MIN_VALUE;
            } else {
               for (int dy : new int[]{0, 1, -1}) {
                  int y = hintY + dy;
                  BlockPos feet = new BlockPos(x, y, z);
                  BlockPos below = feet.below();
                  BlockPos head = feet.above();
                  if (level.getFluidState(feet).isEmpty()
                     && level.getFluidState(below).isEmpty()
                     && level.getFluidState(head).isEmpty()
                     && SiteGround.passableForWalk(level, head)) {
                     if (SiteGround.passableForWalk(level, feet)) {
                        VoxelShape under = level.getBlockState(below).getCollisionShape(level, below);
                        if (!under.isEmpty() && under.max(Axis.Y) <= 1.0) {
                           return y;
                        }
                     } else {
                        VoxelShape in = level.getBlockState(feet).getCollisionShape(level, feet);
                        if (!in.isEmpty() && in.max(Axis.Y) <= 0.5) {
                           return y;
                        }
                     }
                  }
               }

               return Integer.MIN_VALUE;
            }
         }

         @Override
         public boolean clearStepHeadroom(int fromX, int fromY, int fromZ) {
            return SiteGround.loaded(level, fromX, fromZ) && SiteGround.passableForWalk(level, new BlockPos(fromX, fromY + 2, fromZ));
         }
      };
   }

   private static boolean passableForWalk(ServerLevel level, BlockPos pos) {
      if (!level.getFluidState(pos).isEmpty()) {
         return false;
      } else {
         BlockState state = level.getBlockState(pos);
         if (state.getBlock() instanceof DoorBlock door && door.type().canOpenByHand()) {
            return true;
         } else {
            return state.getBlock() instanceof FenceGateBlock ? true : state.getCollisionShape(level, pos).isEmpty();
         }
      }
   }

   @Nullable
   private static Vec3 stand(ServerLevel level, Vec3 at, boolean tidy, @Nullable EntityDimensions body) {
      BlockPos feet = BlockPos.containing(at);
      BlockPos below = feet.below();
      if (loaded(level, feet.getX(), feet.getZ()) && CloverMapUpdates.siteAvailable(level, feet)) {
         BlockState state = level.getBlockState(feet);
         BlockState floor = level.getBlockState(below);
         VoxelShape in = state.getCollisionShape(level, feet);
         VoxelShape under = floor.getCollisionShape(level, below);
         if (in.isEmpty() ? !under.isEmpty() && !(under.max(Axis.Y) > 1.0) : !(in.max(Axis.Y) > 0.5)) {
            if (state.getFluidState().isEmpty()
               && floor.getFluidState().isEmpty()
               && level.getFluidState(feet.above()).isEmpty()
               && (!tidy || !(floor.getBlock() instanceof FarmlandBlock) && (!in.isEmpty() || state.isAir()))) {
               double y = in.isEmpty() ? below.getY() + under.max(Axis.Y) : feet.getY() + in.max(Axis.Y);
               AABB box = body == null ? new AABB(at.x - 0.3, y, at.z - 0.3, at.x + 0.3, y + 1.8, at.z + 0.3) : body.makeBoundingBox(at.x, y, at.z);
               box = box.setMinY(y + 0.01);
               if (body == null
                  || level.hasChunksAt(Mth.floor(box.minX), Mth.floor(box.minZ), Mth.floor(box.maxX), Mth.floor(box.maxZ)) && !level.containsAnyLiquid(box)) {
                  return level.noCollision(box) ? new Vec3(at.x, y, at.z) : null;
               } else {
                  return null;
               }
            } else {
               return null;
            }
         } else {
            return null;
         }
      } else {
         return null;
      }
   }

   private static int surface(ServerLevel level, int x, int z) {
      return level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, x, z);
   }

   private static boolean loaded(ServerLevel level, int x, int z) {
      return level.hasChunk(SectionPos.blockToSectionCoord(x), SectionPos.blockToSectionCoord(z));
   }
}
