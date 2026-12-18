package com.blockclover.combat;

import com.blockclover.aim.SpellClip;
import com.blockclover.encounter.SoftWalls;
import com.blockclover.magic.CloverLotusKit;
import com.blockclover.magic.motion.LotusSmokeMotion;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.minecraft.world.phys.shapes.VoxelShape;

final class LotusCart {
   final LivingEntity owner;
   final ServerLevel level;
   final CloverLotusKit.Page page;
   final long start;
   final Vec3 origin;
   final Vec3 direction;
   final LivingEntity[] seats;
   final boolean[] exit;
   final Vec3[] departure;
   Vec3[] lastLanding;
   Vec3 position;

   LotusCart(LivingEntity owner, long start, Vec3 origin, Vec3 direction) {
      this.owner = owner;
      this.level = (ServerLevel)owner.level();
      this.start = start;
      this.origin = this.position = origin;
      this.direction = direction;
      this.page = CloverLotusKit.page("lotus_bustling_lazy_vehicle");
      this.seats = new LivingEntity[this.page.seats().size()];
      this.exit = new boolean[this.seats.length];
      this.departure = new Vec3[this.seats.length];
      this.seats[0] = owner;
   }

   Vec3 path(int age) {
      double[] p = LotusSmokeMotion.cartAt(age, this.page.beats().get("travel").intValue(), this.page.beats().get("impact").intValue(), this.page.distance());
      return this.origin.add(this.direction.scale(-p[2])).add(0.0, p[1], 0.0);
   }

   Vec3 seat(Vec3 centre, int i) {
      List<Double> offset = this.page.seats().get(i);
      return centre.add(
         -this.direction.z * offset.getFirst() + this.direction.x * offset.getLast(),
         0.0,
         this.direction.x * offset.getFirst() + this.direction.z * offset.getLast()
      );
   }

   static boolean loaded(ServerLevel level, AABB box) {
      for (int x = (int)Math.floor(box.minX) >> 4; x <= (int)Math.floor(box.maxX) >> 4; x++) {
         for (int z = (int)Math.floor(box.minZ) >> 4; z <= (int)Math.floor(box.maxZ) >> 4; z++) {
            if (!level.getChunkSource().hasChunk(x, z)) {
               return false;
            }
         }
      }

      return true;
   }

   private boolean clear(Vec3 p) {
      double dx = this.direction.x;
      double dz = this.direction.z;
      double w = this.page.halfWidth();
      double l = this.page.halfLength();
      double x = Math.abs(dz) * w + Math.abs(dx) * l;
      double z = Math.abs(dx) * w + Math.abs(dz) * l;
      AABB box = new AABB(p.x - x, p.y + 0.001, p.z - z, p.x + x, p.y + this.page.height(), p.z + z);
      if (loaded(this.level, box)
         && this.level.getWorldBorder().isWithinBounds(BlockPos.containing(box.minX, p.y, box.minZ))
         && this.level.getWorldBorder().isWithinBounds(BlockPos.containing(box.maxX, p.y, box.maxZ))) {
         for (VoxelShape shape : this.level.getBlockCollisions(this.owner, box)) {
            for (AABB solid : shape.toAabbs()) {
               if (hullMeets(solid, box, p, this.direction, w, l)) {
                  return false;
               }
            }
         }

         return true;
      } else {
         return false;
      }
   }

   static boolean hullMeets(AABB solid, AABB box, Vec3 p, Vec3 heading, double w, double l) {
      if (!box.intersects(solid)) {
         return false;
      } else {
         Vec3 centre = solid.getCenter().subtract(p);
         double dx = heading.x;
         double dz = heading.z;
         double hw = solid.getXsize() * 0.5;
         double hl = solid.getZsize() * 0.5;
         return Math.abs(centre.x * dx + centre.z * dz) < l + Math.abs(dx) * hw + Math.abs(dz) * hl
            && Math.abs(centre.x * dz - centre.z * dx) < w + Math.abs(dz) * hw + Math.abs(dx) * hl;
      }
   }

   static Vec3 ground(ServerLevel level, Vec3 p, double depth, double width, double height) {
      AABB column = new AABB(p.add(-width, -depth, -width), p.add(width, height + 0.15, width));
      if (!loaded(level, column)) {
         return null;
      } else {
         BlockHitResult hit = SpellClip.ground(level, p.add(0.0, 0.13, 0.0), p.subtract(0.0, depth, 0.0));
         if (hit.getType() == Type.BLOCK && level.getFluidState(hit.getBlockPos()).isEmpty()) {
            Vec3 floor = hit.getLocation();
            AABB headroom = new AABB(floor.add(-width, 0.001, -width), floor.add(width, height, width));
            return level.getBlockCollisions(null, headroom).iterator().hasNext() ? null : floor;
         } else {
            return null;
         }
      }
   }

   Vec3[] landing(Vec3 p) {
      Vec3[] feet = new Vec3[this.seats.length];

      for (int i = 0; i < this.seats.length; i++) {
         LivingEntity rider = this.seats[i];
         feet[i] = ground(this.level, this.seat(p, i), 0.2, rider == null ? 0.3 : rider.getBbWidth() / 2.0F, rider == null ? 1.8 : rider.getBbHeight());
         if (feet[i] == null || Math.abs(feet[i].y - p.y) > 0.16) {
            return null;
         }
      }

      return feet;
   }

   boolean routeSafe() {
      if (this.landing(this.origin) == null) {
         return false;
      } else {
         int end = this.page.beats().get("impact");

         for (int t = this.page.commit(); t <= end; t++) {
            if (!this.clear(this.path(t))) {
               return false;
            }
         }

         return this.landing(this.path(end)) != null;
      }
   }

   boolean advance(int age) {
      Vec3 next = this.path(age);
      if (!this.clear(next)) {
         return false;
      } else {
         for (int i = 0; i < this.seats.length; i++) {
            if (this.seats[i] instanceof ServerPlayer player) {
               Vec3 target = this.seat(next, i);
               if (SoftWalls.clipDestination(player, target) != target) {
                  return false;
               }
            }
         }

         this.position = next;
         Vec3[] landed = this.landing(next);
         if (landed != null) {
            this.lastLanding = landed;
         }

         return true;
      }
   }

   Vec3 safeExit(int seat) {
      LivingEntity passenger = this.seats[seat];
      double w = passenger.getBbWidth() * 0.5;
      double h = passenger.getBbHeight();

      for (Vec3 base : Arrays.asList(this.lastLanding == null ? null : this.lastLanding[seat], this.departure[seat], this.origin)) {
         if (base != null) {
            Vec3 result = ground(this.level, base, 2.0, w, h);
            if (result != null) {
               return result;
            }
         }
      }

      for (int r = 1; r <= 4; r++) {
         for (int x = -r; x <= r; x++) {
            for (int z = -r; z <= r; z++) {
               if (Math.max(Math.abs(x), Math.abs(z)) == r) {
                  Vec3 result = ground(this.level, this.origin.add(x, 2.0, z), 6.0, w, h);
                  if (result != null) {
                     return result;
                  }
               }
            }
         }
      }

      return passenger.position();
   }
}
