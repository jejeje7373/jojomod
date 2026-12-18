package com.blockclover.combat;

import com.blockclover.aim.SpellClip;
import com.blockclover.magic.CloverMimosaKit;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import org.jspecify.annotations.Nullable;

final class MimosaTruthArea {
   static final double SIGHT = 0.9;

   private MimosaTruthArea() {
   }

   @Nullable
   static Vec3 visibleSoil(ServerLevel level, LivingEntity owner, Vec3 aim) {
      if (!level.isLoaded(BlockPos.containing(aim))) {
         return null;
      } else {
         BlockHitResult hit = SpellClip.ground(level, aim.add(0.0, 0.05, 0.0), aim.subtract(0.0, 24.0, 0.0));
         if (hit.getType() == Type.BLOCK && !hit.isInside() && hit.getDirection() == Direction.UP && level.getFluidState(hit.getBlockPos()).isEmpty()) {
            Vec3 soil = hit.getLocation();
            return SpellClip.clear(level, owner.getEyePosition(), soil.add(0.0, 0.06, 0.0), owner) ? soil : null;
         } else {
            return null;
         }
      }
   }

   static double distanceSquared(Vec3 a, Vec3 b) {
      double x = a.x - b.x;
      double z = a.z - b.z;
      return x * x + z * z;
   }

   static boolean inside(Vec3 center, Vec3 feet, double radius, double height) {
      return Math.abs(center.y - feet.y) <= height && distanceSquared(center, feet) <= radius * radius;
   }

   static double reachSquared(Vec3 center, Vec3 feet, double width) {
      double half = width / 2.0;
      double x = Math.max(Math.abs(feet.x - center.x) - half, 0.0);
      double z = Math.max(Math.abs(feet.z - center.z) - half, 0.0);
      return x * x + z * z;
   }

   static boolean touches(Vec3 center, LivingEntity t, double radius, double height) {
      return Math.abs(center.y - t.getY()) <= height && reachSquared(center, t.position(), t.getBbWidth()) <= radius * radius;
   }

   static boolean visible(ServerLevel level, LivingEntity owner, Vec3 soil, LivingEntity recipient) {
      AABB box = recipient.getBoundingBox();
      Vec3 from = soil.add(0.0, 0.9, 0.0);
      Vec3 middle = box.getCenter();
      return SpellClip.clear(level, from, middle, owner) || SpellClip.clear(level, from, new Vec3(middle.x, box.maxY - 0.1, middle.z), owner);
   }

   static List<LivingEntity> candidates(ServerLevel level, LivingEntity owner, Vec3 center, CloverMimosaKit.Page page, Predicate<LivingEntity> enemy) {
      AABB bounds = new AABB(center, center).inflate(page.radius() + 0.001, page.heightTolerance() + 0.001, page.radius() + 0.001);
      return level.getEntitiesOfClass(
            LivingEntity.class, bounds, t -> enemy.test(t) && touches(center, t, page.radius(), page.heightTolerance()) && visible(level, owner, center, t)
         )
         .stream()
         .sorted(Comparator.<LivingEntity>comparingDouble(t -> distanceSquared(center, t.position())).thenComparingInt(Entity::getId))
         .toList();
   }
}
