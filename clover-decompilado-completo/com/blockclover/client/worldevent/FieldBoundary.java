package com.blockclover.client.worldevent;

import com.blockclover.worldevent.EventDispatch;
import com.blockclover.worldgen.HageWorld;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

public final class FieldBoundary {
   private static final double CELL = 0.5;
   private static final double RADIUS = 7.0;
   private static List<Vec3> cells = List.of();
   @Nullable
   private static BlockPos origin;
   private static long sampled;

   private FieldBoundary() {
   }

   public static int prepare(Minecraft mc) {
      EventDispatch d = FieldDispatchHud.current();
      if (mc.level != null
         && mc.player != null
         && mc.level.dimension() == HageWorld.LEVEL
         && d.member().equals("joined")
         && (d.phase().equals("defend") || d.phase().equals("capture") || d.kind().equals("herd_break") && d.phase().equals("intercept"))
         && !(mc.player.distanceToSqr(Vec3.atBottomCenterOf(d.center())) > 4096.0)) {
         long now = mc.level.getGameTime();
         if (!d.center().equals(origin) || now < sampled || now - sampled >= 40L) {
            origin = d.center();
            sampled = now;
            cells = sample(mc.level, Vec3.atBottomCenterOf(origin));
         }

         return cells.size();
      } else {
         if (origin != null) {
            clear();
         }

         return 0;
      }
   }

   private static List<Vec3> sample(ClientLevel level, Vec3 center) {
      List<Vec3> result = new ArrayList<>();
      MutableBlockPos pos = new MutableBlockPos();

      for (double x = -7.5; x < 7.5; x += 0.5) {
         for (double z = -7.5; z < 7.5; z += 0.5) {
            double r = Math.hypot(x + 0.25, z + 0.25);
            if (!(r < 5.95) && !(r > 7.4)) {
               double tx = center.x + x + 0.25;
               double tz = center.z + z + 0.25;
               int bx = Mth.floor(tx);
               int bz = Mth.floor(tz);
               double closest = Double.NaN;

               for (int y = Mth.floor(center.y) - 5; y <= Mth.floor(center.y) + 4; y++) {
                  pos.set(bx, y, bz);
                  if (!level.isLoaded(pos)) {
                     break;
                  }

                  BlockState state = level.getBlockState(pos);
                  if (!state.is(BlockTags.LEAVES)) {
                     VoxelShape shape = state.getCollisionShape(level, pos);
                     double surface = -1.0;

                     for (AABB box : shape.toAabbs()) {
                        if (tx - bx >= box.minX && tx - bx < box.maxX && tz - bz >= box.minZ && tz - bz < box.maxZ) {
                           surface = Math.max(surface, box.maxY);
                        }
                     }

                     double stand = y + surface;
                     if (surface >= 0.0
                        && Math.abs(stand - center.y) <= 4.0
                        && (Double.isNaN(closest) || Math.abs(stand - center.y) < Math.abs(closest - center.y))) {
                        AABB headroom = new AABB(tx - 0.01, stand + 0.01, tz - 0.01, tx + 0.01, stand + 1.8, tz + 0.01);
                        if (!level.getBlockCollisions(null, headroom).iterator().hasNext()) {
                           closest = stand;
                        }
                     }
                  }
               }

               if (Double.isFinite(closest)) {
                  result.add(new Vec3(center.x + x, closest + 0.025, center.z + z));
               }
            }
         }
      }

      return result;
   }

   public static void write(FloatBuffer out, Vec3 camera) {
      if (origin != null) {
         float breach = FieldDispatchHud.current().breach() / 18.0F;
         Vec3 center = Vec3.atBottomCenterOf(origin);

         for (Vec3 cell : cells) {
            for (int corner = 0; corner < 4; corner++) {
               double x = cell.x + (corner != 1 && corner != 2 ? 0.0 : 0.5);
               double z = cell.z + (corner >= 2 ? 0.5 : 0.0);
               out.put((float)(x - camera.x)).put((float)(cell.y - camera.y)).put((float)(z - camera.z));
               out.put((float)(x - center.x)).put((float)(z - center.z));
               out.put(3.0F).put(0.0F).put(7.0F).put(0.0F).put(breach).put(1.0F);
            }
         }
      }
   }

   public static void clear() {
      cells = List.of();
      origin = null;
   }

   public static double sampledTop(int x, int z) {
      return cells.stream().filter(c -> Mth.floor(c.x + 0.25) == x && Mth.floor(c.z + 0.25) == z).mapToDouble(c -> c.y - 0.025).max().orElse(Double.NaN);
   }
}
