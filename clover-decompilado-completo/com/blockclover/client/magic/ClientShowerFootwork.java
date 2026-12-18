package com.blockclover.client.magic;

import com.blockclover.magic.CloverYunoShowerStride;
import com.blockclover.network.CastStartPayload;
import java.util.Arrays;
import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction.Axis;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

final class ClientShowerFootwork {
   private final CloverYunoShowerStride.Feet[] history;
   private final Vec3 origin;
   private int last;
   private boolean observed;
   private CloverYunoShowerStride.Feet previous;
   private double partialTick = Double.NaN;
   private float liveYaw;

   ClientShowerFootwork(CastStartPayload cast, int duration) {
      this.origin = cast.origin();
      this.history = new CloverYunoShowerStride.Feet[duration + 2];
      this.history[0] = new CloverYunoShowerStride.Feet(0.0, 0.0, -Math.toRadians(cast.yaw()));
      this.previous = this.history[0];
   }

   void record(int age, LivingEntity entity, float facing) {
      double yaw = -Math.toRadians(facing);
      CloverYunoShowerStride.Feet before = new CloverYunoShowerStride.Feet(this.origin.x - entity.xo, this.origin.z - entity.zo, yaw);
      CloverYunoShowerStride.Feet after = new CloverYunoShowerStride.Feet(this.origin.x - entity.getX(), this.origin.z - entity.getZ(), yaw);
      this.record(age, before, after);
   }

   void record(int age, CloverYunoShowerStride.Feet before, CloverYunoShowerStride.Feet after) {
      if (age >= 0 && age + 1 < this.history.length && age + 1 >= this.last) {
         boolean teleported = distance(before, after) > 2.0;
         if (teleported) {
            before = after;
         }

         if (!this.observed && age > 0 || teleported || this.history[age] != null && distance(before, this.history[age]) > 2.0) {
            Arrays.fill(this.history, 0, age + 1, before);
            this.previous = before;
            this.last = age;
         }

         this.observed = true;
         if (age == 0) {
            this.previous = new CloverYunoShowerStride.Feet(2.0 * before.x() - after.x(), 2.0 * before.z() - after.z(), before.yaw());
         }

         if (age > this.last) {
            CloverYunoShowerStride.Feet from = this.history[this.last];

            for (int k = this.last + 1; k < age; k++) {
               this.history[k] = interpolate(from, before, (double)(k - this.last) / (age - this.last));
            }
         }

         double oldYaw = this.history[age] == null ? before.yaw() : this.history[age].yaw();
         this.history[age] = new CloverYunoShowerStride.Feet(before.x(), before.z(), oldYaw);
         this.history[age + 1] = after;
         this.last = age + 1;
      }
   }

   private static double distance(CloverYunoShowerStride.Feet a, CloverYunoShowerStride.Feet b) {
      return Math.hypot(a.x() - b.x(), a.z() - b.z());
   }

   void frame(double age, float facing) {
      this.partialTick = age;
      this.liveYaw = facing;
   }

   private static CloverYunoShowerStride.Feet interpolate(CloverYunoShowerStride.Feet a, CloverYunoShowerStride.Feet b, double f) {
      double d = b.yaw() - a.yaw();
      return new CloverYunoShowerStride.Feet(a.x() + (b.x() - a.x()) * f, a.z() + (b.z() - a.z()) * f, a.yaw() + Math.atan2(Math.sin(d), Math.cos(d)) * f);
   }

   CloverYunoShowerStride.Feet sample(double t) {
      if (t < 0.0) {
         return interpolate(this.previous, this.history[0], Math.clamp(t + 1.0, 0.0, 1.0));
      } else {
         double age = Math.clamp(t, 0.0, (double)this.last);
         int k = (int)age;
         CloverYunoShowerStride.Feet p = k == this.last ? this.history[k] : interpolate(this.history[k], this.history[k + 1], age - k);
         return Math.abs(t - this.partialTick) < 1.0E-7 ? new CloverYunoShowerStride.Feet(p.x(), p.z(), -Math.toRadians(this.liveYaw)) : p;
      }
   }

   static float facing(LivingEntity entity, CastStartPayload cast, double now, double end) {
      ClientModes.Mode mode = ClientModes.get(entity.getId(), now);
      if (mode != null && "yuno_spirit_dive".equals(mode.state().moveId()) && mode.phase(cast.startTick()) == ClientModes.Phase.HELD) {
         double tick = now - cast.startTick();
         double x = Math.clamp(Math.min(tick / 9.0, (end - tick) / 16.0), 0.0, 1.0);
         float body = Mth.rotLerp((float)(now - Math.floor(now)), entity.yBodyRotO, entity.yBodyRot);
         return Mth.rotLerp((float)(x * x * (3.0 - 2.0 * x)), body, cast.yaw());
      } else {
         return cast.yaw();
      }
   }

   CloverYunoShowerStride.Stage stage(final LivingEntity entity, double now) {
      final Vec3 pos = entity.getPosition((float)(now - Math.floor(now)));
      final double scale = entity.getScale() * (entity instanceof Player ? 0.9375 : 1.0);
      return new CloverYunoShowerStride.Stage() {
         {
            Objects.requireNonNull(ClientShowerFootwork.this);
         }

         @Override
         public CloverYunoShowerStride.Feet at(double t) {
            return ClientShowerFootwork.this.sample(t);
         }

         @Override
         public double modelScale() {
            return scale;
         }

         @Override
         public double floor(double dx, double dz) {
            double x = pos.x - dx * scale / 16.0;
            double z = pos.z - dz * scale / 16.0;
            Level level = entity.level();
            int bx = Mth.floor(x);
            int bz = Mth.floor(z);
            if (!level.hasChunk(bx >> 4, bz >> 4)) {
               return 0.0;
            } else {
               int top = Mth.floor(pos.y + 0.55);

               for (int y = top; y >= Mth.floor(pos.y - 0.75); y--) {
                  BlockPos block = new BlockPos(bx, y, bz);
                  VoxelShape shape = level.getBlockState(block).getCollisionShape(level, block);
                  if (!shape.isEmpty()) {
                     double delta = y + shape.max(Axis.Y, z - bz, x - bx) - pos.y;
                     if (Double.isFinite(delta) && delta <= 0.6) {
                        return Math.max(-0.6, delta) * 16.0 / scale;
                     }
                  }
               }

               return 0.0;
            }
         }
      };
   }
}
