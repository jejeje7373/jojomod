package com.blockclover.magic;

import com.blockclover.combat.CloverLotusStatus;
import com.blockclover.combat.Combat;
import com.blockclover.combat.GreatswordContacts;
import com.blockclover.quest.site.DrillProp;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class CloverMeleeTarget {
   public static final double FIST_RANGE = 3.0;
   public static final double SWORD_RANGE = 4.5;
   public static final double PICK_DISTANCE = 6.0;
   private static final double PRESS_SLACK = 8.0;
   private static final double CONTINUE_SLACK = 18.0;
   private static final double CONTINUE_PITCH_SLACK = 32.0;
   private static final double VIEW_LAG_TICKS = 3.0;

   private CloverMeleeTarget() {
   }

   @Nullable
   public static Entity select(Player player, float clickedYaw, int requestedId, int previousId, boolean sword) {
      return select(player, clickedYaw, requestedId, previousId, sword, player.getYRot(), player.getXRot());
   }

   @Nullable
   public static Entity select(Player player, float clickedYaw, int requestedId, int previousId, boolean sword, float lookYaw, float lookPitch) {
      if (Float.isFinite(clickedYaw) && requestedId >= -1) {
         boolean direct = requestedId != -1;
         Entity target = continueTarget(player, direct ? requestedId : previousId, sword);
         if (target == null) {
            return null;
         } else {
            AABB box = target.getBoundingBox();
            Vec3 eye = player.getEyePosition();
            Vec3 center = box.getCenter();
            double dx = center.x - eye.x;
            double dz = center.z - eye.z;
            double horizontal = Math.hypot(dx, dz);
            double radius = 0.5 * Math.hypot(box.getXsize(), box.getZsize());
            double halfAngle = Math.toDegrees(Math.asin(Math.min(1.0, radius / Math.max(0.001, horizontal))));
            double slack = direct ? 8.0 : 18.0;
            if (direct) {
               double moved = target.getKnownMovement().horizontalDistance() * 3.0;
               slack += Math.toDegrees(Math.atan2(moved, Math.max(0.5, horizontal)));
            }

            float heading = yaw(player, target, clickedYaw);
            if (Math.abs(Mth.wrapDegrees(heading - clickedYaw)) > halfAngle + slack) {
               return null;
            } else if (Math.abs(Mth.wrapDegrees(heading - lookYaw)) > 90.0 + Math.min(halfAngle, 25.0)) {
               return null;
            } else {
               double closest = Math.max(0.01, horizontal - radius);
               double high = box.maxY - eye.y;
               double low = box.minY - eye.y;
               double up = -Math.toDegrees(Math.atan2(high, high > 0.0 ? closest : horizontal + radius));
               double down = -Math.toDegrees(Math.atan2(low, low < 0.0 ? closest : horizontal + radius));
               double pitchSlack = direct ? 8.0 : 32.0;
               return lookPitch >= up - pitchSlack && lookPitch <= down + pitchSlack ? target : null;
            }
         }
      } else {
         return null;
      }
   }

   @Nullable
   public static Entity continueTarget(Player player, int id, boolean sword) {
      Entity target = id < 0 ? null : player.level().getEntity(id);
      if (target != null
         && target != player
         && target.isAlive()
         && target.isPickable()
         && !target.isInvisibleTo(player)
         && !player.isAlliedTo(target)
         && !player.isPassengerOfSameVehicle(target)) {
         AABB a = player.getBoundingBox();
         AABB b = target.getBoundingBox();
         double maxAbove = sword ? a.minY + 3.3 * player.getScale() : a.maxY + 0.25;
         if (!(maxAbove < b.minY) && !(b.maxY + 0.25 < a.minY)) {
            double x = Math.max(0.0, Math.max(a.minX - b.maxX, b.minX - a.maxX));
            double z = Math.max(0.0, Math.max(a.minZ - b.maxZ, b.minZ - a.maxZ));
            double range = (sword ? 4.5 : 3.0) * player.getScale();
            if (x * x + z * z > range * range) {
               return null;
            } else if (target instanceof DrillProp prop) {
               return prop.kind() == DrillProp.Kind.DUMMY && prop.visibleFrom(player) ? prop : null;
            } else if (target instanceof LivingEntity living
               && living.isAttackable()
               && !living.isInvulnerable()
               && CloverLotusStatus.of(living).cloakUntil() <= player.level().getGameTime()
               && player.hasLineOfSight(living)) {
               return (sword ? !GreatswordContacts.enemy(player, living) : !CloverComboService.fistTarget(living) || !Combat.canHarm(player, living))
                  ? null
                  : living;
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

   public static float yaw(Player player, Entity target, float fallbackYaw) {
      Vec3 center = target.getBoundingBox().getCenter();
      double dx = center.x - player.getX();
      double dz = center.z - player.getZ();
      return dx * dx + dz * dz < 1.0E-8 ? fallbackYaw : (float)Math.toDegrees(Math.atan2(-dx, dz));
   }
}
