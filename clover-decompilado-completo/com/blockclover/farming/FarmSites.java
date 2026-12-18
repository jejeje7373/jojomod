package com.blockclover.farming;

import com.blockclover.BlockClover;
import com.blockclover.farming.kitchen.KitchenParts;
import com.blockclover.network.FarmMotionPayload;
import com.blockclover.worldgen.HageWorld;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

public final class FarmSites {
   public static final BlockPos STOVE;
   public static final Vec3 STAND;
   public static final double STOVE_RANGE = 5.25;
   private static final FarmSites.Target STOVE_TARGET;
   private static final List<FarmSites.Row> ROWS;
   private static final Map<Long, List<FarmSites.HitBox>> COLUMNS = new HashMap<>();
   private static final double SOIL_HEIGHT = 0.32;
   private static final double RIPE_HEIGHT = 0.74;
   private static final double HITBOX_BOTTOM = -0.02;
   public static final String WEST_FARMSTEAD_FIELD = "f_se1";
   private static final double SHOULDER_REACH = 1.5;

   private FarmSites() {
   }

   public static List<FarmSites.Row> rows() {
      return ROWS;
   }

   @Nullable
   public static FarmSites.Row visitRow(String field, Vec3 feet, @Nullable FarmMotionPayload motion) {
      FarmSites.Row active = motion != null && field.equals(motion.site()) ? row(field, motion.crop()) : null;
      return active != null && FarmCatalog.tasks().containsKey(motion.task())
         ? active
         : ROWS.stream()
            .filter(r -> field.equals(r.site()))
            .min(Comparator.comparingDouble(r -> feet.distanceToSqr(r.work().get(r.work().size() / 2))))
            .orElse(null);
   }

   public static Vec3 visitGuide(FarmSites.Row row, @Nullable FarmMotionPayload motion, long tick) {
      boolean active = motion != null && row.site().equals(motion.site()) && row.crop().equals(motion.crop());
      boolean harvest = active && motion.task().equals("harvest");
      List<Vec3> cells = harvest ? row.ripe() : row.work();
      int index = active && motion.startTick() >= 0L
         ? Math.clamp((tick - motion.startTick()) / Math.max(1, motion.ticks()), 0, cells.size() - 1)
         : cells.size() / 2;
      return cells.get(index).add(0.0, (-0.02 + (harvest ? 0.74 : 0.32)) / 2.0, 0.0);
   }

   @Nullable
   public static FarmSites.Row row(String site, String crop) {
      for (FarmSites.Row row : ROWS) {
         if (row.site.equals(site) && row.crop.equals(crop)) {
            return row;
         }
      }

      return null;
   }

   private static Vec3 point(JsonElement entry) {
      JsonArray a = entry.getAsJsonArray();
      return new Vec3(a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble());
   }

   private static List<Vec3> points(JsonElement entry) {
      return entry.getAsJsonArray().asList().stream().map(FarmSites::point).toList();
   }

   private static void add(FarmSites.Row row, Vec3 p, String kind, double radius, double height) {
      FarmSites.Target target = new FarmSites.Target(row, kind.equals("ripe"), kind, BlockPos.containing(p.x, p.y - 0.01, p.z));
      index(new FarmSites.HitBox(target, new AABB(p.x - radius, p.y + -0.02, p.z - radius, p.x + radius, p.y + height, p.z + radius)));
   }

   private static long column(int chunkX, int chunkZ) {
      return (long)chunkX << 32 ^ chunkZ & 4294967295L;
   }

   private static void index(FarmSites.HitBox box) {
      BlockPos p = box.target.block();
      COLUMNS.computeIfAbsent(column(p.getX() >> 4, p.getZ() >> 4), key -> new ArrayList<>()).add(box);
   }

   public static boolean stovePresent(Level level) {
      return level.dimension() == HageWorld.LEVEL
         && level.isLoaded(STOVE)
         && BuiltInRegistries.BLOCK.getKey(level.getBlockState(STOVE).getBlock()).equals(BlockClover.id("hage_yard_stove"));
   }

   public static FarmSites.Target stoveTarget() {
      return STOVE_TARGET;
   }

   public static boolean stoveInRange(Player player) {
      return stovePresent(player.level()) && player.getEyePosition().distanceToSqr(Vec3.atCenterOf(STOVE)) <= 27.56251;
   }

   public static boolean stoveVisible(Player player) {
      if (!stovePresent(player.level())) {
         return false;
      } else {
         Vec3 eye = player.getEyePosition();
         Vec3 center = Vec3.atCenterOf(STOVE);
         BlockHitResult hit = player.level().clip(new ClipContext(eye, center, Block.COLLIDER, Fluid.NONE, player));
         return hit.getType() == Type.MISS || hit.getBlockPos().equals(STOVE);
      }
   }

   public static boolean stoveBlockHit(Player player, BlockPos pos) {
      return (pos.equals(STOVE) || pos.equals(STOVE.above())) && stoveInRange(player) && stoveVisible(player);
   }

   public static Vec3 stoveFocus(Player player, @Nullable Vec3[] crosshair) {
      Vec3 fallback = Vec3.atCenterOf(STOVE).add(0.0, 0.2, 0.0);
      if (crosshair == null) {
         return fallback;
      } else {
         Vec3 from = crosshair[0];
         Vec3 line = crosshair[1].subtract(from);
         if (line.lengthSqr() < 1.0E-9) {
            return fallback;
         } else {
            Vec3 end = crosshair[1].add(line.normalize().scale(0.05));
            Vec3 best = null;
            double closest = Double.MAX_VALUE;
            List<FarmSites.HitBox> boxes = COLUMNS.get(column(STOVE.getX() >> 4, STOVE.getZ() >> 4));
            if (boxes != null) {
               for (FarmSites.HitBox box : boxes) {
                  if (box.target().kind().equals("stove")) {
                     Vec3 hit = box.box().contains(from) ? from : (Vec3)box.box().clip(from, end).orElse(null);
                     if (hit != null) {
                        double d = from.distanceToSqr(hit);
                        if (d < closest) {
                           closest = d;
                           best = hit;
                        }
                     }
                  }
               }
            }

            return best != null ? best : fallback;
         }
      }
   }

   @Nullable
   public static FarmSites.Target aim(Player player, @Nullable Vec3[] crosshair) {
      double reach = Math.min(4.5, player.blockInteractionRange());
      if (crosshair == null) {
         Vec3 eye = player.getEyePosition();
         return aim(player, eye, eye.add(player.getLookAngle().scale(reach)), reach);
      } else {
         Vec3 line = crosshair[1].subtract(crosshair[0]);
         return aim(player, crosshair[0], crosshair[1].add(line.normalize().scale(0.05)), reach + 1.5);
      }
   }

   @Nullable
   public static String kitchen(Player player, @Nullable Vec3[] crosshair, String wanted) {
      if (!stovePresent(player.level())) {
         return null;
      } else {
         double reach = Math.min(4.5, player.blockInteractionRange());
         Vec3 eye = player.getEyePosition();
         Vec3 from = crosshair == null ? eye : crosshair[0];
         Vec3 look = crosshair == null ? player.getLookAngle() : crosshair[1].subtract(from).normalize();
         Vec3 end = from.add(look.scale(reach + 1.5));
         String part = KitchenParts.pick(from, end, eye, reach, wanted);
         if (part == null) {
            return null;
         } else {
            ClipContext walls = new ClipContext(from, KitchenParts.hit(part, from, end), Block.COLLIDER, Fluid.NONE, player) {
               public VoxelShape getBlockShape(BlockState state, BlockGetter level, BlockPos pos) {
                  return KitchenParts.block(pos) ? Shapes.empty() : super.getBlockShape(state, level, pos);
               }
            };
            return player.level().clip(walls).getType() == Type.MISS ? part : null;
         }
      }
   }

   @Nullable
   public static FarmSites.Target aim(Player player) {
      return aim(player, null);
   }

   @Nullable
   private static FarmSites.Target aim(Player player, Vec3 from, Vec3 end, double reach) {
      Level level = player.level();
      if (level.dimension() != HageWorld.LEVEL) {
         return null;
      } else {
         Vec3 eye = player.getEyePosition();
         int cx = player.blockPosition().getX() >> 4;
         int cz = player.blockPosition().getZ() >> 4;
         FarmSites.Target result = null;
         double closest = Double.MAX_VALUE;

         for (int x = cx - 1; x <= cx + 1; x++) {
            for (int z = cz - 1; z <= cz + 1; z++) {
               List<FarmSites.HitBox> boxes = COLUMNS.get(column(x, z));
               if (boxes != null) {
                  for (FarmSites.HitBox box : boxes) {
                     if (!box.target().kind().equals("stove") || stoveInRange(player)) {
                        Vec3 hit = box.box().contains(from) ? from : (Vec3)box.box().clip(from, end).orElse(null);
                        if (hit != null && !(eye.distanceToSqr(hit) > reach * reach + 1.0E-5)) {
                           double distance = from.distanceToSqr(hit);
                           if (distance < closest) {
                              result = box.target();
                              closest = distance;
                           }
                        }
                     }
                  }
               }
            }
         }

         if (result == null || !level.isLoaded(result.block()) || level.getBlockState(result.block()).isAir()) {
            return null;
         } else if (result.kind().equals("stove") && !stovePresent(level)) {
            return null;
         } else {
            BlockHitResult barrier = level.clip(new ClipContext(from, end, Block.COLLIDER, Fluid.NONE, player));
            return barrier.getType() == Type.BLOCK
                  && !barrier.getBlockPos().equals(result.block())
                  && from.distanceToSqr(barrier.getLocation()) + 0.002 < closest
               ? null
               : result;
         }
      }
   }

   static {
      JsonObject data = FarmCatalog.load("stations");
      STOVE = BlockPos.containing(point(data.get("stove")));
      STAND = point(data.get("stand"));
      List<FarmSites.Row> rows = new ArrayList<>();

      for (JsonElement entry : data.getAsJsonArray("rows")) {
         JsonObject r = entry.getAsJsonObject();
         FarmSites.Row row = new FarmSites.Row(
            r.get("site").getAsString(),
            r.get("crop").getAsString(),
            points(r.get("work")),
            points(r.get("ripe")),
            point(r.get("basket")),
            point(r.get("pail"))
         );
         rows.add(row);

         for (Vec3 p : row.work()) {
            add(row, p, "work", 0.5, 0.32);
         }

         for (Vec3 p : row.ripe()) {
            add(row, p, "ripe", 0.5, 0.74);
         }

         add(row, row.basket(), "basket", 0.43, 0.54);
      }

      ROWS = List.copyOf(rows);
      STOVE_TARGET = new FarmSites.Target(null, false, "stove", STOVE);
      index(new FarmSites.HitBox(STOVE_TARGET, new AABB(STOVE)));
      KitchenParts.Part vessel = KitchenParts.PARTS.get("vessel");
      if (vessel != null) {
         index(new FarmSites.HitBox(STOVE_TARGET, vessel.box()));
      }
   }

   private record HitBox(FarmSites.Target target, AABB box) {
   }

   public record Row(String site, String crop, List<Vec3> work, List<Vec3> ripe, Vec3 basket, Vec3 pail) {
      public String questName() {
         return "blockclover.prelude.row." + this.site + "." + this.crop;
      }
   }

   public record Target(@Nullable FarmSites.Row row, boolean ripe, String kind, BlockPos block) {
   }
}
