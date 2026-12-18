package com.blockclover.aim;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

public final class CloverAimServer {
   static final int STALE_TICKS = 40;
   private static final Map<UUID, CloverAimServer.Aim> AIMS = new HashMap<>();
   private static final Map<UUID, ArrayDeque<CloverAimServer.Past>> PAST = new HashMap<>();

   private CloverAimServer() {
   }

   public static void register() {
      NeoForge.EVENT_BUS.addListener(e -> forget(e.getEntity().getUUID()));
      NeoForge.EVENT_BUS.addListener(e -> forget(e.getEntity().getUUID()));
      NeoForge.EVENT_BUS.addListener(e -> forget(e.getEntity().getUUID()));
      NeoForge.EVENT_BUS.addListener(e -> {
         AIMS.clear();
         PAST.clear();
      });
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getEntity() instanceof ServerPlayer player) {
            record(player);
         }
      });
   }

   private static void forget(UUID id) {
      AIMS.remove(id);
      PAST.remove(id);
   }

   private static void record(ServerPlayer player) {
      ArrayDeque<CloverAimServer.Past> past = PAST.computeIfAbsent(player.getUUID(), id -> new ArrayDeque<>());
      long now = player.level().getGameTime();
      if (!past.isEmpty() && past.peekLast().gameTime() >= now) {
         past.pollLast();
      }

      past.addLast(new CloverAimServer.Past(player.position(), now));

      while (past.size() > 9) {
         past.pollFirst();
      }
   }

   public static List<Vec3> past(LivingEntity e) {
      List<Vec3> out = new ArrayList<>(8);
      long now = e.level().getGameTime();
      if (e instanceof ServerPlayer) {
         ArrayDeque<CloverAimServer.Past> past = PAST.get(e.getUUID());
         if (past == null) {
            return out;
         } else {
            Iterator<CloverAimServer.Past> it = past.descendingIterator();
            long want = now - 1L;

            while (it.hasNext() && out.size() < 8) {
               CloverAimServer.Past p = it.next();
               if (p.gameTime() < now) {
                  if (p.gameTime() != want) {
                     break;
                  }

                  out.add(p.feet());
                  want--;
               }
            }

            return out;
         }
      } else {
         Vec3 v = e.getKnownMovement();
         if (e.onGround()) {
            v = new Vec3(v.x, 0.0, v.z);
         }

         double m = v.length();
         if (m > 1.0E-6 && Double.isFinite(m)) {
            if (m > 1.0) {
               v = v.scale(1.0 / m);
            }

            for (int k = 1; k <= 8; k++) {
               out.add(e.position().subtract(v.scale(k)));
            }

            return out;
         } else {
            return out;
         }
      }
   }

   public static List<Vec3> trail(LivingEntity e, int n) {
      List<Vec3> past = past(e);
      List<Vec3> out = new ArrayList<>(n);

      for (int i = Math.min(n - 1, past.size()) - 1; i >= 0; i--) {
         out.add(past.get(i));
      }

      out.add(e.position());
      return out;
   }

   @Nullable
   public static CloverAimServer.Seen seen(LivingEntity caster, Vec3 point, double reach, Predicate<LivingEntity> wanted) {
      if (!point.isFinite()) {
         return null;
      } else {
         boolean back = caster instanceof ServerPlayer;
         double around = reach + 2.0 + (back ? 8.0 : 0.0);
         Vec3 eye = caster.getEyePosition();
         Boolean[] clear = new Boolean[]{null};
         CloverAimServer.Seen best = null;

         for (LivingEntity e : caster.level()
            .getEntitiesOfClass(
               LivingEntity.class, new AABB(point, point).inflate(around), v -> v != caster && v.isAlive() && !v.isSpectator() && wanted.test(v)
            )) {
            List<Vec3> past = back ? past(e) : List.of();
            int k = CloverAimMath.lookBack(e.getBoundingBox(), e.position(), past, point, reach, () -> {
               if (clear[0] == null) {
                  clear[0] = SpellClip.clear(caster.level(), eye, point, caster);
               }

               return clear[0];
            });
            if (k == 0) {
               return new CloverAimServer.Seen(e, 0, point);
            }

            if (k > 0 && (best == null || k < best.ticksBack())) {
               best = new CloverAimServer.Seen(e, k, point.add(e.position().subtract(past.get(k - 1))));
            }
         }

         return best;
      }
   }

   public static void update(ServerPlayer player, @Nullable Vec3 point, Vec3 rayStart) {
      if (point != null && valid(player, point, rayStart)) {
         AIMS.put(player.getUUID(), new CloverAimServer.Aim(point, rayStart.subtract(player.getEyePosition()), player.level().getGameTime()));
      } else {
         AIMS.remove(player.getUUID());
      }
   }

   private static boolean valid(ServerPlayer player, Vec3 point, Vec3 rayStart) {
      Vec3 eye = player.getEyePosition();
      return rayStart.isFinite()
         && rayStart.distanceTo(eye) <= 4.5
         && CloverAimMath.consistent(eye, point, player.getLookAngle())
         && SpellClip.clear(player.level(), eye, rayStart, player);
   }

   @Nullable
   public static Vec3 aimPoint(ServerPlayer player) {
      CloverAimServer.Aim aim = fresh(player);
      return aim == null ? null : aim.point();
   }

   @Nullable
   public static Vec3 castTarget(ServerPlayer player, double range) {
      CloverAimServer.Aim aim = fresh(player);
      Vec3 eye = player.getEyePosition();
      return aim == null ? null : CloverAimMath.onCrosshair(eye.add(aim.offset()), aim.point(), eye, range);
   }

   @Nullable
   public static Vec3[] ray(ServerPlayer player) {
      CloverAimServer.Aim aim = fresh(player);
      return aim == null ? null : new Vec3[]{player.getEyePosition().add(aim.offset()), aim.point()};
   }

   @Nullable
   private static CloverAimServer.Aim fresh(ServerPlayer player) {
      CloverAimServer.Aim aim = AIMS.get(player.getUUID());
      if (aim == null) {
         return null;
      } else {
         long age = player.level().getGameTime() - aim.gameTime();
         Vec3 rayStart = player.getEyePosition().add(aim.offset());
         if (age >= 0L && age <= 40L && !player.isPassenger() && !player.isSpectator() && valid(player, aim.point(), rayStart)) {
            BlockHitResult hit = SpellClip.clip(player.level(), rayStart, aim.point(), player);
            return hit.getType() == Type.MISS ? aim : new CloverAimServer.Aim(hit.getLocation(), aim.offset(), aim.gameTime());
         } else {
            return null;
         }
      }
   }

   public static Vec3 rayStart(LivingEntity caster) {
      Vec3[] ray = caster instanceof ServerPlayer player ? ray(player) : null;
      return ray == null ? caster.getEyePosition() : ray[0];
   }

   public static Vec3 aimFrom(ServerPlayer player, Vec3 origin, Vec3 fallback) {
      return CloverAimMath.converge(origin, aimPoint(player), fallback);
   }

   private record Aim(Vec3 point, Vec3 offset, long gameTime) {
   }

   private record Past(Vec3 feet, long gameTime) {
   }

   public record Seen(LivingEntity entity, int ticksBack, Vec3 point) {
   }
}
