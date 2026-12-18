package com.blockclover.combat;

import com.blockclover.aim.CloverAimMath;
import com.blockclover.aim.CloverAimServer;
import com.blockclover.aim.SpellClip;
import com.blockclover.magic.motion.MimosaFlowerfieldMotion;
import com.blockclover.quest.site.DrillProp;
import com.blockclover.quest.site.QuestTargets;
import com.blockclover.worldgen.HageWorld;
import java.util.function.Predicate;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import org.jspecify.annotations.Nullable;

record TruthPracticeContact(DrillProp prop, Vec3 eye, Vec3 from, Vec3 point) {
   private static final int[] BOARD_ROWS = new int[]{4, 6, 7, 8, 8, 7, 6, 4};

   @Nullable
   static TruthPracticeContact aimed(ServerPlayer player) {
      if (player.level().dimension() != HageWorld.LEVEL) {
         return null;
      } else {
         Vec3[] shoulder = CloverAimServer.ray(player);
         Vec3 eye = player.getEyePosition();
         Vec3 from = shoulder == null ? eye : shoulder[0];
         Vec3 direction = shoulder == null ? player.getLookAngle() : shoulder[1].subtract(from);
         TruthPracticeContact contact = first(player, eye, from, direction, null);
         if (contact != null && contact.yardTarget()) {
            DrillProp selected = QuestTargets.practiceTarget(player, contact.point);
            if (selected == null) {
               return null;
            } else if (selected == contact.prop) {
               return contact;
            } else {
               TruthPracticeContact shared = first(player, eye, from, direction, selected);
               return shared != null && shared.prop == selected ? shared : null;
            }
         } else {
            return contact;
         }
      }
   }

   boolean yardTarget() {
      return this.prop.kind() == DrillProp.Kind.TARGET || this.prop.kind() == DrillProp.Kind.SWING;
   }

   @Nullable
   private static TruthPracticeContact first(ServerPlayer player, Vec3 eye, Vec3 from, Vec3 direction, @Nullable DrillProp locked) {
      double boardRange = 24.0;
      Vec3 far = from.add(direction.normalize().scale(boardRange + from.distanceTo(eye)));
      Vec3 to = CloverAimMath.onCrosshair(from, far, eye, boardRange);
      BlockHitResult wall = SpellClip.clip(player.level(), from, to, player);
      if (wall.getType() == Type.BLOCK) {
         to = wall.getLocation();
      }

      AABB corridor = new AABB(from, to).inflate(0.05);
      TruthPracticeContact result = null;
      double nearest = Double.POSITIVE_INFINITY;
      boolean nearestSwing = false;

      for (Entity entity : player.level()
         .getEntities(
            player, corridor, e -> e.isPickable() && e.isAlive() && !e.isSpectator() && !(e instanceof DrillProp propx && !propx.broadcastToPlayer(player))
         )) {
         boolean board = entity instanceof DrillProp prop && prop.kind() == DrillProp.Kind.TARGET;
         Vec3 point = board ? boardFace(entity.position(), entity.getDirection(), from, to) : bodyContact(entity, from, to);
         if (point != null) {
            double distance = from.distanceToSqr(point);
            boolean swing = entity instanceof DrillProp propx && propx.kind() == DrillProp.Kind.SWING;
            if (firstSurface(distance, nearest, swing && entity == locked, nearestSwing)) {
               nearest = distance;
               nearestSwing = swing;
               double range = board ? boardRange : 16.0;
               result = entity instanceof DrillProp propxx && practice(propxx) && eye.distanceToSqr(point) <= range * range + 1.0E-8
                  ? new TruthPracticeContact(propxx, eye, from, point)
                  : null;
            }
         }
      }

      return result;
   }

   static boolean firstSurface(double distance, double nearest, boolean lockedSwing, boolean nearestSwing) {
      return distance < nearest || distance == nearest && lockedSwing && nearestSwing;
   }

   @Nullable
   private static Vec3 bodyContact(Entity entity, Vec3 from, Vec3 to) {
      AABB box = entity.getBoundingBox();
      return box.contains(from) ? from : (Vec3)box.clip(from, to).orElse(null);
   }

   @Nullable
   static Vec3 boardFace(Vec3 at, Direction facing, Vec3 from, Vec3 to) {
      Vec3 normal = facing.getUnitVec3();
      Vec3 line = to.subtract(from);
      double approach = line.dot(normal);
      if (approach >= 0.0) {
         return null;
      } else {
         double fraction = (0.1 - from.subtract(at).dot(normal)) / approach;
         if (!(fraction < 0.0) && !(fraction > 1.0)) {
            Vec3 hit = from.add(line.scale(fraction));
            double y = hit.y - at.y;
            if (!(y < 0.0) && !(y >= 1.0)) {
               double across = (hit.x - at.x) * normal.z - (hit.z - at.z) * normal.x;
               return Math.abs(across) <= BOARD_ROWS[(int)(8.0 * y)] / 16.0 ? hit : null;
            } else {
               return null;
            }
         } else {
            return null;
         }
      }
   }

   @Nullable
   static Vec3 boardInField(Vec3 at, Direction facing, Vec3 center, Predicate<Vec3> visible) {
      Vec3 normal = facing.getUnitVec3();
      Vec3 face = at.add(normal.scale(0.1));
      if (center.subtract(face).dot(normal) < -1.0E-6) {
         return null;
      } else {
         Vec3 across = new Vec3(-normal.z, 0.0, normal.x);
         double offset = center.subtract(face).dot(across);
         Vec3 best = null;
         double nearest = Double.POSITIVE_INFINITY;

         for (int i = 0; i < BOARD_ROWS.length; i++) {
            double width = BOARD_ROWS[i] / 16.0;
            double y = Math.clamp(center.y - at.y, i / 8.0, (i + 1) / 8.0);
            Vec3 p = face.add(across.scale(Math.clamp(offset, -width, width))).add(0.0, y, 0.0);
            double distance = p.distanceToSqr(center);
            if (distance < nearest && MimosaFlowerfieldMotion.inside(center, p) && visible.test(p)) {
               nearest = distance;
               best = p;
            }
         }

         return best;
      }
   }

   private static boolean practice(DrillProp prop) {
      return switch (prop.kind()) {
         case DUMMY, TARGET, SWING, CROW, MOTE -> true;
         default -> false;
      };
   }

   @Nullable
   TruthPracticeContact atBind(ServerPlayer player, double reach) {
      if (this.prop.isAlive() && this.prop.isPickable() && this.prop.level() == player.level()) {
         Vec3 current = this.prop.kind() == DrillProp.Kind.TARGET ? this.point : aimWithinRoots(this.prop.getBoundingBox(), this.point, reach);
         if (current == null) {
            return null;
         } else {
            TruthPracticeContact hit = first(player, this.eye, this.from, current.subtract(this.from), this.prop);
            return hit != null && hit.prop == this.prop && hit.point.distanceToSqr(this.point) <= reach * reach ? hit : null;
         }
      } else {
         return null;
      }
   }

   @Nullable
   static Vec3 aimWithinRoots(AABB box, Vec3 roots, double reach) {
      Vec3 aim = closest(box, roots).lerp(box.getCenter(), 1.0E-4);
      return aim.distanceToSqr(roots) <= reach * reach ? aim : null;
   }

   @Nullable
   static TruthPracticeContact inRoots(ServerPlayer player, Vec3 roots, double radius) {
      if (player.level().dimension() != HageWorld.LEVEL) {
         return null;
      } else {
         TruthPracticeContact result = null;
         double nearest = radius * radius;

         for (DrillProp prop : player.level()
            .getEntitiesOfClass(
               DrillProp.class,
               new AABB(roots, roots).inflate(radius),
               p -> practice(p) && p.kind() != DrillProp.Kind.TARGET && p.isPickable() && p.broadcastToPlayer(player)
            )) {
            Vec3 contact = closest(prop.getBoundingBox(), roots);
            double distance = roots.distanceToSqr(contact);
            if (!(distance > nearest) && SpellClip.clear(player.level(), roots.add(0.0, 0.02, 0.0), contact.add(0.0, 0.02, 0.0), player)) {
               Vec3 eye = player.getEyePosition();
               TruthPracticeContact hit = first(player, eye, eye, prop.getBoundingBox().getCenter().subtract(eye), null);
               if (hit != null && hit.prop == prop) {
                  result = new TruthPracticeContact(prop, eye, eye, contact);
                  nearest = distance;
               }
            }
         }

         return result;
      }
   }

   private static Vec3 closest(AABB box, Vec3 at) {
      return new Vec3(Mth.clamp(at.x, box.minX, box.maxX), Mth.clamp(at.y, box.minY, box.maxY), Mth.clamp(at.z, box.minZ, box.maxZ));
   }
}
