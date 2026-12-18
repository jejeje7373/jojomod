package com.blockclover.client.encounter;

import com.blockclover.encounter.ArenaEntranceRules;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

final class ClientArenaBoundary {
   private static final ClientArenaBoundary.GateStyle STYLE = style();
   private static final ClientArenaBoundary.Fit FIT = STYLE.fit;
   private static final int SAMPLES = 96;
   final Vec3 center;
   final float radius;
   private final boolean[] walkable = new boolean[96];
   private final ArrayList<FogGateState> doors = new ArrayList<>();
   private List<FogGateState.Shape> openings = List.of();
   private int sampled;
   private int scanDelay;
   private boolean retryScan;
   private double angle;
   @Nullable
   private final FogGateState approach;
   private boolean admitted;
   private boolean closing;
   private Vec3 previousFeet;
   private double inwardTick = Double.NEGATIVE_INFINITY;

   ClientArenaBoundary(ClientLevel level, Vec3 center, float radius, Vec3 feet, boolean admitted) {
      this.center = center;
      this.radius = radius;
      this.angle = Math.atan2(feet.x - center.x, feet.z - center.z);
      this.approach = new FogGateState(this.fitGate(level, this.angle), level.getGameTime());
      this.doors.add(this.approach);
      this.admitted = admitted;
      this.previousFeet = feet;
   }

   ClientArenaBoundary(Vec3 feet) {
      this.center = feet;
      this.radius = 0.0F;
      this.sampled = 96;
      this.approach = null;
      this.previousFeet = feet;
   }

   List<FogGateState> gates() {
      return this.doors;
   }

   boolean following(FogGateState door) {
      return door == this.approach;
   }

   boolean enteredSince(double tick) {
      return this.inwardTick >= tick;
   }

   float opacity(double tick) {
      return this.approach == null ? 0.0F : this.approach.opacity(tick);
   }

   void admitted(boolean value, long tick) {
      this.admitted |= value;
      if (this.closing) {
         this.closing = false;

         for (FogGateState door : this.doors) {
            door.show(true, tick);
         }
      }
   }

   void close(long tick) {
      this.closing = true;

      for (FogGateState door : this.doors) {
         door.show(false, tick);
      }
   }

   void reconcile(List<FogGateState.Shape> next, long tick) {
      for (FogGateState door : this.doors) {
         if (door != this.approach) {
            door.show(next.contains(door.shape()), tick);
         }
      }

      for (FogGateState.Shape shape : next) {
         if (this.doors.stream().noneMatch(d -> d.shape().equals(shape))) {
            this.doors.add(new FogGateState(shape, tick));
         }
      }
   }

   void tick(ClientLevel level, Vec3 feet, Vec3 eye) {
      long tick = level.getGameTime();
      this.doors.removeIf(doorx -> doorx.expired(tick));
      if (!this.closing) {
         boolean jumped = this.previousFeet.distanceToSqr(feet) > STYLE.crossing.teleport * STYLE.crossing.teleport;
         if (this.approach != null && !this.admitted) {
            double target = Math.atan2(feet.x - this.center.x, feet.z - this.center.z);
            double delta = ArenaEntranceRules.angleFrom(this.angle, target);
            double next = jumped ? target : this.angle + delta * (1.0 - Math.exp(-Math.log(20.0) / (FIT.followSeconds * 20.0)));
            if (Math.abs(next - this.angle) > 0.002 || tick % 10L == 0L) {
               this.angle = next;
               this.approach.refit(this.fitGate(level, this.angle));
               if (!this.openings.isEmpty()) {
                  this.selectOpenings(tick);
               }
            }
         }

         if (this.scanDelay > 0) {
            this.scanDelay--;
         } else if (this.sampled < 96) {
            this.scan(level, tick);
         }

         for (FogGateState door : this.doors) {
            if (jumped) {
               door.resetTouch();
            } else if (door.movement(this.previousFeet, feet, eye.y - feet.y, tick)) {
               this.inwardTick = tick;
            }
         }

         this.previousFeet = feet;
      }
   }

   private void scan(ClientLevel level, long tick) {
      int n = 0;

      while (n < 6 && this.sampled < 96) {
         double a = this.sampled * 2 * Math.PI / 96.0;
         Vec3 middle = this.point(this.radius, a);
         Vec3 inner = this.point(this.radius - 2.5, a);
         Vec3 outer = this.point(this.radius + 2.5, a);
         if (level.hasChunkAt(BlockPos.containing(inner)) && level.hasChunkAt(BlockPos.containing(outer)) && level.hasChunkAt(BlockPos.containing(middle))) {
            double h = floorY(level, middle);
            this.walkable[this.sampled] = Math.abs(h - this.center.y) <= 3.0
               && Math.abs(h - floorY(level, inner)) <= 1.75
               && Math.abs(h - floorY(level, outer)) <= 1.75;
         } else {
            this.retryScan = true;
         }

         n++;
         this.sampled++;
      }

      if (this.sampled >= 96) {
         if (this.retryScan) {
            this.scanDelay = 10;
            this.sampled = 0;
            this.retryScan = false;
         } else {
            if (this.approach != null) {
               this.approach.refit(this.fitGate(level, this.angle));
            }

            this.openings = ArenaEntranceRules.openings(this.walkable, this.radius)
               .stream()
               .filter(o -> o.width() <= FIT.max + 2.0 * FIT.wing)
               .map(o -> this.fitGate(level, o.angle()))
               .toList();
            this.selectOpenings(tick);
         }
      }
   }

   private void selectOpenings(long tick) {
      if (this.approach != null) {
         FogGateState.Shape main = this.approach.shape();
         this.reconcile(this.openings.stream().filter(door -> {
            double spacing = (main.width() + door.width()) * 0.5 + 2.0;
            return door.feet().distanceToSqr(main.feet()) >= spacing * spacing;
         }).toList(), tick);
      }
   }

   private Vec3 point(double r, double a) {
      return this.center.add(r * Math.sin(a), 0.0, r * Math.cos(a));
   }

   private FogGateState.Shape fitGate(ClientLevel level, double a) {
      Vec3 anchor = this.point(this.radius, a);
      double floor = floorY(level, anchor);
      Vec3 origin = Double.isFinite(floor) ? new Vec3(anchor.x, floor, anchor.z) : anchor;
      Vec3 right = new Vec3(Math.cos(a), 0.0, -Math.sin(a));
      double leftWall = wall(level, origin, right, -1);
      double rightWall = wall(level, origin, right, 1);
      boolean openLeft = leftWall < 0.0;
      boolean openRight = rightWall < 0.0;
      double left = openLeft ? FIT.openWidth / 2.0 : Math.max(0.0, leftWall);
      double rightSide = openRight ? FIT.openWidth / 2.0 : Math.max(0.0, rightWall);
      float shift = (float)((rightSide - left) * 0.5);
      Vec3 feet = origin.add(right.scale(shift));
      int wallHeight = Math.max(
         openLeft ? 0 : wallHeight(level, origin.subtract(right.scale(leftWall))), openRight ? 0 : wallHeight(level, origin.add(right.scale(rightWall)))
      );

      for (int y = 2; y < wallHeight; y++) {
         if (blocked(level, feet.add(0.0, y + 0.125, 0.0))) {
            wallHeight = y - 1;
            break;
         }
      }

      return new FogGateState.Shape(
         feet,
         (float)a,
         (float)Math.clamp(left + rightSide, FIT.min, FIT.max),
         openLeft ? (float)FIT.wing : 0.0F,
         openRight ? (float)FIT.wing : 0.0F,
         FogGateState.mistHeight(wallHeight)
      );
   }

   private static int wallHeight(ClientLevel level, Vec3 at) {
      int height = 2;

      while (height < 16 && blocked(level, at.add(0.0, height + 0.125, 0.0))) {
         height++;
      }

      return height;
   }

   private static double wall(ClientLevel level, Vec3 feet, Vec3 tangent, int side) {
      for (double d = 0.25; d <= FIT.probe; d += 0.25) {
         Vec3 sample = feet.add(tangent.scale(side * d)).add(0.0, 1.125, 0.0);
         if (blocked(level, sample)) {
            return d;
         }
      }

      return -1.0;
   }

   private static boolean blocked(ClientLevel level, Vec3 point) {
      BlockPos pos = BlockPos.containing(point);
      if (!level.hasChunkAt(pos)) {
         return false;
      } else {
         VoxelShape shape = level.getBlockState(pos).getCollisionShape(level, pos);

         for (AABB box : shape.toAabbs()) {
            if (box.contains(point.x - pos.getX(), point.y - pos.getY(), point.z - pos.getZ())) {
               return true;
            }
         }

         return false;
      }
   }

   private static double floorY(ClientLevel level, Vec3 anchor) {
      BlockPos base = BlockPos.containing(anchor);
      if (!level.hasChunkAt(base)) {
         return Double.NaN;
      } else {
         double best = Double.POSITIVE_INFINITY;
         double result = Double.NaN;
         double x = anchor.x - base.getX();
         double z = anchor.z - base.getZ();

         for (int dy = -16; dy <= 16; dy++) {
            BlockPos pos = base.above(dy);
            if (!(Math.abs(pos.getY() - anchor.y) > best + 1.0)) {
               VoxelShape shape = level.getBlockState(pos).getCollisionShape(level, pos);

               for (AABB box : shape.toAabbs()) {
                  if (!(x < box.minX) && !(x >= box.maxX) && !(z < box.minZ) && !(z >= box.maxZ)) {
                     double top = pos.getY() + box.maxY;
                     double distance = Math.abs(top - anchor.y);
                     if (!(distance >= best)) {
                        Vec3 foot = new Vec3(anchor.x, top, anchor.z);
                        if (!blocked(level, foot.add(0.0, 0.1, 0.0)) && !blocked(level, foot.add(0.0, 1.0, 0.0)) && !blocked(level, foot.add(0.0, 1.79, 0.0))) {
                           result = top;
                           best = distance;
                        }
                     }
                  }
               }
            }
         }

         return result;
      }
   }

   private static ClientArenaBoundary.GateStyle style() {
      String resource = "/assets/blockclover/encounter/presentation.json";

      try {
         ClientArenaBoundary.GateStyle var3;
         try (InputStreamReader input = new InputStreamReader(
               Objects.requireNonNull(ClientArenaBoundary.class.getResourceAsStream(resource)), StandardCharsets.UTF_8
            )) {
            JsonObject gate = JsonParser.parseReader(input).getAsJsonObject().getAsJsonObject("gate");
            var3 = (ClientArenaBoundary.GateStyle)new Gson().fromJson(gate, ClientArenaBoundary.GateStyle.class);
         }

         return var3;
      } catch (IOException var6) {
         throw new IllegalStateException(resource, var6);
      }
   }

   private record CrossStyle(double teleport) {
   }

   record Fit(double probe, double min, double max, double openWidth, double wing, double followSeconds) {
   }

   private record GateStyle(ClientArenaBoundary.Fit fit, ClientArenaBoundary.CrossStyle crossing) {
   }
}
