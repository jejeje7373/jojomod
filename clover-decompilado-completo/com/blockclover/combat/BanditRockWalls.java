package com.blockclover.combat;

import com.blockclover.aim.SpellClip;
import com.blockclover.combat.magic.BanditMagicData;
import com.blockclover.network.CastStartPayload;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.Map.Entry;
import net.minecraft.core.Direction.Axis;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import org.jspecify.annotations.Nullable;

public final class BanditRockWalls {
   public static final String MOVE = "bandit_rock_wall";
   private static final Map<LivingEntity, BanditRockWalls.Wall> ACTIVE = new HashMap<>();
   private static final AABB SLAB = new AABB(-1.25, 0.0, -0.22, 1.25, 2.0, 0.22);
   private static final Axis[] AXES = Axis.values();
   private static final List<BanditRockWalls.Barrier> BARRIERS = new ArrayList<>();

   public static void add(BanditRockWalls.Barrier barrier) {
      BARRIERS.add(barrier);
   }

   public static void remove(BanditRockWalls.Barrier barrier) {
      BARRIERS.remove(barrier);
   }

   private BanditRockWalls() {
   }

   public static void raise(LivingEntity caster, CastStartPayload cast) {
      Vec3 facing = new Vec3(-Math.sin(Math.toRadians(cast.yaw())), 0.0, Math.cos(Math.toRadians(cast.yaw())));
      Vec3 foot = cast.origin().add(facing.scale(1.5));
      BlockHitResult floor = SpellClip.clip(caster.level(), foot.add(0.0, 1.0, 0.0), foot.add(0.0, -3.0, 0.0), caster);
      if (floor.getType() != Type.MISS) {
         foot = floor.getLocation();
      }

      JsonObject config = BanditMagicData.get().spell("bandit_rock_wall").option();
      WardRules.Ward ward = new WardRules.Ward(
         caster.getUUID(),
         config.get("absorb").getAsDouble(),
         config.get("blows").getAsInt(),
         HitStun.now(caster) + config.get("ticks").getAsInt(),
         config.get("stagger").getAsInt(),
         "",
         "bandit_rock_wall"
      );
      HitStun.ward(caster, ward);
      ACTIVE.put(caster, new BanditRockWalls.Wall(foot, facing, ward, new HashMap<>()));
   }

   static boolean inPlay() {
      return !ACTIVE.isEmpty() || !BARRIERS.isEmpty();
   }

   @Nullable
   static BanditRockWalls.Contact contact(LivingEntity attacker, Vec3 from, Vec3 to, double radius, String move, long castStart) {
      return contact(attacker, from, to, radius, move, castStart, false);
   }

   @Nullable
   static BanditRockWalls.Contact contact(LivingEntity attacker, Vec3 from, Vec3 to, double radius, String move, long castStart, boolean melee) {
      if (ACTIVE.isEmpty() && BARRIERS.isEmpty()) {
         return null;
      } else {
         long now = HitStun.now(attacker);
         BanditRockWalls.Impact impact = castStart >= 0L && !move.isEmpty() ? new BanditRockWalls.Impact(attacker.getUUID(), castStart, move) : null;
         BanditRockWalls.Contact first = null;
         double nearest = Double.POSITIVE_INFINITY;

         for (Entry<LivingEntity, BanditRockWalls.Wall> entry : ACTIVE.entrySet()) {
            LivingEntity owner = entry.getKey();
            BanditRockWalls.Wall wall = entry.getValue();
            if (owner.level() == attacker.level()
               && owner.isAlive()
               && (WardRules.live(wall.ward, now) || impact != null && wall.blocked.getOrDefault(impact, -1L) == now)
               && Combat.canHarm(attacker, owner)) {
               Vec3 start = wall.local(from);
               Vec3 end = wall.local(to);
               double t = firstContact(start, end, radius);
               if (t < nearest) {
                  nearest = t;
                  Vec3 hit = start.lerp(end, t);
                  Vec3 centre = from.lerp(to, t);
                  Vec3 surface = new Vec3(
                     Math.clamp(hit.x, SLAB.minX, SLAB.maxX), Math.clamp(hit.y, SLAB.minY, SLAB.maxY), Math.clamp(hit.z, SLAB.minZ, SLAB.maxZ)
                  );
                  first = new BanditRockWalls.Contact(owner, surface, centre, impact, attacker, null);
               }
            }
         }

         for (BanditRockWalls.Barrier barrier : BARRIERS) {
            if (!melee || barrier.blocksMelee()) {
               LivingEntity owner = barrier.owner();
               if (owner.level() == attacker.level()
                  && (barrier.blocksOwnerSide() || attacker != owner && !CloverLotusCombat.ally(owner, attacker) && Combat.canHarm(attacker, owner))) {
                  double t = barrier.contact(from, to, radius);
                  if (t < nearest) {
                     nearest = t;
                     Vec3 centre = from.lerp(to, t);
                     first = new BanditRockWalls.Contact(owner, Vec3.ZERO, centre, impact, attacker, barrier);
                  }
               }
            }
         }

         return first;
      }
   }

   static double firstContact(Vec3 start, Vec3 end, double radius) {
      for (Axis axis : AXES) {
         double a = start.get(axis);
         double b = end.get(axis);
         if (Math.max(a, b) < SLAB.min(axis) - radius || Math.min(a, b) > SLAB.max(axis) + radius) {
            return Double.POSITIVE_INFINITY;
         }
      }

      double[] cuts = new double[8];
      cuts[1] = 1.0;
      int count = 2;
      Vec3 delta = end.subtract(start);

      for (Axis axisx : AXES) {
         double v = delta.get(axisx);
         if (v != 0.0) {
            double low = (SLAB.min(axisx) - start.get(axisx)) / v;
            double high = (SLAB.max(axisx) - start.get(axisx)) / v;
            if (low > 0.0 && low < 1.0) {
               cuts[count++] = low;
            }

            if (high > 0.0 && high < 1.0) {
               cuts[count++] = high;
            }
         }
      }

      Arrays.sort(cuts, 0, count);

      for (int i = 1; i < count; i++) {
         double from = cuts[i - 1];
         double to = cuts[i];
         if (to != from) {
            double mid = (from + to) * 0.5;
            double a = 0.0;
            double b = 0.0;
            double c = -radius * radius;

            for (Axis axisxx : AXES) {
               double v = delta.get(axisxx);
               double origin = start.get(axisxx);
               double coord = origin + mid * v;
               if (!(coord >= SLAB.min(axisxx)) || !(coord <= SLAB.max(axisxx))) {
                  double side = coord < SLAB.min(axisxx) ? SLAB.min(axisxx) : SLAB.max(axisxx);
                  double gap = origin + from * v - side;
                  a += v * v;
                  b += v * gap;
                  c += gap * gap;
               }
            }

            if (c <= 1.0E-14) {
               return from;
            }

            if (a != 0.0 && !(b >= 0.0)) {
               double disc = b * b - a * c;
               if (!(disc < -8.0 * Math.ulp(Math.max(b * b, a * c)))) {
                  double dt = c / (-b + Math.sqrt(Math.max(0.0, disc)));
                  if (dt <= to - from + 1.0E-14) {
                     return Math.min(to, from + dt);
                  }
               }
            }
         }
      }

      return Double.POSITIVE_INFINITY;
   }

   static boolean absorb(BanditRockWalls.Contact contact, float damage, boolean antiMagic) {
      if (contact.barrier != null) {
         return contact.barrier.absorb(contact.attacker, contact.impact, damage);
      } else {
         BanditRockWalls.Wall wall = ACTIVE.get(contact.owner);
         if (wall == null) {
            return false;
         } else {
            long now = HitStun.now(contact.owner);
            if (contact.impact != null && wall.blocked.getOrDefault(contact.impact, -1L) == now) {
               return true;
            } else {
               if (contact.impact != null) {
                  wall.blocked.put(contact.impact, now);
               }

               WardRules.Taken taken = WardRules.take(wall.ward, now, damage, antiMagic);
               FighterWardView.wallHit(contact.owner, wall.ward, contact.local);
               if (taken.broke()) {
                  HitStun.stagger(contact.owner, wall.ward.stagger);
               }

               return taken.absorbed();
            }
         }
      }
   }

   static void tick() {
      ACTIVE.entrySet().removeIf(e -> {
         long now = HitStun.now(e.getKey());
         BanditRockWalls.Wall wall = e.getValue();
         wall.blocked.values().removeIf(tick -> tick < now);
         return !e.getKey().isAlive() || !WardRules.live(wall.ward, now) && wall.blocked.isEmpty();
      });
   }

   static void clear() {
      ACTIVE.clear();
   }

   public interface Barrier {
      LivingEntity owner();

      double contact(Vec3 var1, Vec3 var2, double var3);

      boolean absorb(LivingEntity var1, @Nullable Object var2, float var3);

      default boolean blocksOwnerSide() {
         return false;
      }

      default boolean blocksMelee() {
         return true;
      }
   }

   record Contact(LivingEntity owner, Vec3 local, Vec3 centre, BanditRockWalls.Impact impact, LivingEntity attacker, @Nullable BanditRockWalls.Barrier barrier) {
   }

   record Impact(UUID attacker, long castStart, String move) {
   }

   private record Wall(Vec3 foot, Vec3 facing, WardRules.Ward ward, Map<BanditRockWalls.Impact, Long> blocked) {
      Vec3 local(Vec3 at) {
         Vec3 d = at.subtract(this.foot);
         return new Vec3(d.x * this.facing.z - d.z * this.facing.x, d.y, d.dot(this.facing));
      }
   }
}
