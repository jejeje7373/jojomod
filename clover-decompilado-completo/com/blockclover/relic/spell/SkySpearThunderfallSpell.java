package com.blockclover.relic.spell;

import com.blockclover.BlockClover;
import com.blockclover.combat.CloverLotusCombat;
import com.blockclover.combat.Combat;
import com.blockclover.combat.TellShape;
import com.blockclover.combat.Tells;
import com.blockclover.magic.CloverCastService;
import com.blockclover.network.CastAimPayload;
import com.blockclover.network.CastStartPayload;
import com.blockclover.relic.EndReason;
import com.blockclover.relic.RelicCast;
import com.blockclover.relic.RelicSpell;
import com.blockclover.relic.RelicSwitch;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

public final class SkySpearThunderfallSpell implements RelicSpell {
   private static final Identifier SLOW_ID = BlockClover.id("sky_spear_thunderfall_slow");
   private static final String CASTER_TEAM = "caster";
   private static final double CEILING_COL_HALF = 0.25;
   private static final double SLICE = 0.25;
   private static boolean registered;
   private static final Map<UUID, SkySpearThunderfallSpell.Live> STRIKES = new HashMap<>();
   private static final Map<UUID, SkySpearThunderfallSpell.SlowEntry> SLOWS = new HashMap<>();

   @Override
   public String moveId() {
      return "scroll_sky_spear_thunderfall";
   }

   @Override
   public void onRegister() {
      register();
   }

   public static void register() {
      if (!registered) {
         registered = true;
         NeoForge.EVENT_BUS.addListener(e -> {
            if (!STRIKES.isEmpty() || !SLOWS.isEmpty()) {
               tickAll();
            }
         });
         NeoForge.EVENT_BUS.addListener(e -> {
            if (!e.getEntity().level().isClientSide()) {
               drop(e.getEntity().getUUID());
            }
         });
         NeoForge.EVENT_BUS.addListener(e -> drop(e.getEntity().getUUID()));
         NeoForge.EVENT_BUS.addListener(e -> drop(e.getEntity().getUUID()));
         NeoForge.EVENT_BUS.addListener(e -> clearAll());
      }
   }

   @Override
   public boolean canStart(LivingEntity caster) {
      if (caster.level() instanceof ServerLevel level && RelicSwitch.on(level.getServer())) {
         Vec3 spot = initialAimSpot(caster, level, null);
         return SkySpearThunderfallRules.cloudHeight(arr(spot), world(level, caster)) != null;
      } else {
         return false;
      }
   }

   @Override
   public boolean canRelease(RelicCast cast) {
      LivingEntity caster = cast.caster();
      if (caster.level() instanceof ServerLevel level && RelicSwitch.on(level.getServer())) {
         SkySpearThunderfallSpell.Live live = STRIKES.get(caster.getUUID());
         if (live != null && live.castStart == cast.start() && live.spot != null) {
            return !live.canceledByRoof && SkySpearThunderfallRules.cloudHeight(live.spot, world(level, caster)) != null;
         } else {
            Vec3 spot = initialAimSpot(caster, level, cast);
            return SkySpearThunderfallRules.cloudHeight(arr(spot), world(level, caster)) != null;
         }
      } else {
         return false;
      }
   }

   @Override
   public void lock(RelicCast cast) {
      LivingEntity caster = cast.caster();
      if (caster.level() instanceof ServerLevel level && RelicSwitch.on(level.getServer())) {
         SkySpearThunderfallSpell.Live old = STRIKES.remove(caster.getUUID());
         if (old != null) {
            Tells.drop(caster);
         }

         SkySpearThunderfallSpell.Live live = new SkySpearThunderfallSpell.Live(caster, level, cast);
         STRIKES.put(caster.getUUID(), live);
         stepStrike(live);
      }
   }

   @Override
   public void release(RelicCast cast) {
      LivingEntity caster = cast.caster();
      if (caster.level() instanceof ServerLevel level && RelicSwitch.on(level.getServer())) {
         SkySpearThunderfallSpell.Live live = STRIKES.get(caster.getUUID());
         if (live == null || live.castStart != cast.start()) {
            live = new SkySpearThunderfallSpell.Live(caster, level, cast);
            STRIKES.put(caster.getUUID(), live);
         }

         live.released = true;
      }
   }

   @Override
   public void end(RelicCast cast, EndReason reason) {
      SkySpearThunderfallSpell.Live live = STRIKES.get(cast.caster().getUUID());
      if (live != null && live.castStart == cast.start() && (!live.released || reason == EndReason.CASTER_GONE)) {
         dropStrike(live);
      }
   }

   private static void tickAll() {
      for (SkySpearThunderfallSpell.Live live : List.copyOf(STRIKES.values())) {
         LivingEntity c = live.caster;
         if (RelicSwitch.on(live.level.getServer()) && !c.isRemoved() && c.isAlive() && c.level() == live.level) {
            stepStrike(live);
         } else {
            dropStrike(live);
         }
      }

      for (SkySpearThunderfallSpell.SlowEntry entry : List.copyOf(SLOWS.values())) {
         LivingEntity v = entry.victim();
         if (!RelicSwitch.on(entry.level().getServer())
            || v.isRemoved()
            || !v.isAlive()
            || v.level() != entry.level()
            || entry.level().getGameTime() >= entry.expiresAt()) {
            removeSlow(entry.victim().getUUID());
         }
      }
   }

   private static void stepStrike(SkySpearThunderfallSpell.Live live) {
      ServerLevel level = live.level;
      LivingEntity caster = live.caster;
      long now = level.getGameTime();
      int age = (int)(now - live.castStart);
      if (age > live.lastAge) {
         live.lastAge = age;
         if (age >= 20) {
            SkySpearThunderfallRules.World world = world(level, caster);
            SkySpearThunderfallRules.Body casterBody = new SkySpearThunderfallRules.Body(caster.getUUID().toString(), arr(caster.position()), "caster", true);
            if (live.target == null) {
               acquireTarget(live, casterBody);
            }

            if (age <= 32) {
               if (live.targetUuid != null && level.getEntity(live.targetUuid) instanceof LivingEntity targetEntity && targetEntity.isAlive()) {
                  double[] p = arr(targetEntity.position());
                  live.trail.put(age, p);
                  if (age == 20) {
                     live.trail.put(17, p);
                  }
               }

               double[] spot = SkySpearThunderfallRules.spotAt(age, live.tl, live.target, casterBody, live.trail::get, world);
               if (spot == null) {
                  dropStrike(live);
               } else {
                  Double cloud = SkySpearThunderfallRules.cloudHeight(spot, world);
                  if (cloud == null) {
                     live.canceledByRoof = true;
                     dropStrike(live);
                  } else {
                     live.cloud = cloud;
                     long warnStart = live.castStart + 20L;
                     TellShape shape = TellShape.circle(vec(spot), 1.5);
                     if (age < 32) {
                        Vec3 shown = Tells.follow(caster, shape, warnStart, 20, live.castStart + 32L).origin();
                        live.spot = arr(shown);
                        syncClientSpot(live, shown, false);
                     } else {
                        Vec3 locked = Tells.lock(caster, shape, warnStart).origin();
                        live.spot = arr(locked);
                        live.locked = true;
                        syncClientSpot(live, locked, true);
                     }
                  }
               }
            } else if (age < 40) {
               if (live.spot != null && live.released) {
                  Double cloud = SkySpearThunderfallRules.cloudHeight(live.spot, world);
                  if (cloud == null) {
                     live.canceledByRoof = true;
                     dropStrike(live);
                  } else {
                     live.cloud = cloud;
                  }
               } else {
                  if (!live.released && age > 33) {
                     dropStrike(live);
                  }
               }
            } else {
               STRIKES.remove(caster.getUUID(), live);
               if (live.released && live.spot != null) {
                  Double cloud = SkySpearThunderfallRules.cloudHeight(live.spot, world);
                  if (cloud == null) {
                     live.canceledByRoof = true;
                     Tells.drop(caster);
                  } else {
                     live.cloud = cloud;
                     live.struck = true;
                     resolveImpact(live, casterBody, now);
                  }
               } else {
                  Tells.drop(caster);
               }
            }
         }
      }
   }

   private static void acquireTarget(SkySpearThunderfallSpell.Live live, SkySpearThunderfallRules.Body casterBody) {
      ServerLevel level = live.level;
      LivingEntity caster = live.caster;
      LivingEntity aimedEntity = null;
      Vec3 point;
      if (caster instanceof ServerPlayer sp) {
         CloverCastService.Aimed aimed = CloverCastService.aimed(sp, level, "scroll_sky_spear_thunderfall", true);
         point = aimed.goal();
         aimedEntity = aimed.target();
         if (aimedEntity == null) {
            aimedEntity = findFoeAt(caster, level, point);
         }
      } else if (caster instanceof Mob mob && mob.getTarget() != null && mob.getTarget().isAlive() && !isAlly(caster, mob.getTarget())) {
         aimedEntity = mob.getTarget();
         point = aimedEntity.position();
      } else {
         point = ScrollServer.aim(live.cast, 20.0);
         aimedEntity = findFoeAt(caster, level, point);
      }

      Vec3 clamped = vec(SkySpearThunderfallRules.inRange(casterBody.pos(), arr(point)));
      Vec3 grounded = ScrollServer.onGround(level, caster, clamped);
      List<SkySpearThunderfallRules.Body> bodies = new ArrayList<>();

      for (LivingEntity e : ScrollServer.near(caster, caster.position(), 22.0, 12.0, 12.0)) {
         bodies.add(asRuleBody(caster, e));
      }

      SkySpearThunderfallRules.Aim aim = new SkySpearThunderfallRules.Aim(arr(grounded), aimedEntity != null ? aimedEntity.getUUID().toString() : null);
      live.target = SkySpearThunderfallRules.acquire(casterBody, aim, bodies);
      if (live.target.id() != null) {
         live.targetUuid = UUID.fromString(live.target.id());
         if (aimedEntity != null && aimedEntity.getUUID().equals(live.targetUuid)) {
            double[] p = arr(aimedEntity.position());
            live.trail.put(17, p);
            live.trail.put(20, p);
         }
      } else if (live.target.spot() != null) {
         live.spot = live.target.spot();
      }
   }

   private static void resolveImpact(SkySpearThunderfallSpell.Live live, SkySpearThunderfallRules.Body casterBody, long now) {
      ServerLevel level = live.level;
      LivingEntity caster = live.caster;
      double[] spot = live.spot;
      Vec3 spotVec = vec(spot);
      double down = Math.max(1.0, 1.0) + 1.0;
      double up = Math.max(1.5, live.cloud) + 1.5;
      AABB query = new AABB(spot[0] - 4.0 - 1.5, spot[1] - down, spot[2] - 4.0 - 1.5, spot[0] + 4.0 + 1.5, spot[1] + up, spot[2] + 4.0 + 1.5);
      Map<String, LivingEntity> byId = new HashMap<>();
      List<SkySpearThunderfallRules.Body> bodies = new ArrayList<>();

      for (LivingEntity e : ScrollServer.near(caster, query)) {
         String key = e.getUUID().toString();
         byId.put(key, e);
         bodies.add(asRuleBody(caster, e));
      }

      for (SkySpearThunderfallRules.Hit hit : SkySpearThunderfallRules.hitsAt(
         40, live.tl, spot, bodies, casterBody, live.cloud, SkySpearThunderfallRules.Params.DEFAULT
      )) {
         LivingEntity victim = byId.get(hit.id());
         if (victim != null && victim.isAlive()) {
            if (hit.kind() == SkySpearThunderfallRules.HitKind.SPEAR) {
               ScrollServer.hit(caster, victim, "scroll_sky_spear_thunderfall", hit.damage(), spotVec, true);
               if (victim.isAlive()) {
                  applySlow(victim, level, caster.getUUID(), now + hit.slowTicks(), hit.slow());
               }
            } else {
               applySlow(victim, level, caster.getUUID(), now + hit.slowTicks(), hit.slow());
            }
         }
      }
   }

   private static void syncClientSpot(SkySpearThunderfallSpell.Live live, Vec3 spot, boolean force) {
      if (!force && live.lastSentSpot != null) {
         double dx = spot.x - live.lastSentSpot[0];
         double dy = spot.y - live.lastSentSpot[1];
         double dz = spot.z - live.lastSentSpot[2];
         if (dx * dx + dy * dy + dz * dz < 0.0025) {
            return;
         }
      }

      live.lastSentSpot = new double[]{spot.x, spot.y, spot.z};
      LivingEntity c = live.caster;
      CastStartPayload placed = CloverCastService.placed(c);
      float yaw = placed != null ? placed.yaw() : c.getYRot();
      float pitch = placed != null ? placed.pitch() : c.getXRot();
      CloverCastService.relock(c, new CastAimPayload(c.getId(), live.castStart, yaw, pitch, spot, spot.y, false));
   }

   private static void applySlow(LivingEntity victim, ServerLevel level, UUID casterId, long expiresAt, double slowFraction) {
      AttributeInstance attr = victim.getAttribute(Attributes.MOVEMENT_SPEED);
      if (attr != null) {
         attr.addOrUpdateTransientModifier(new AttributeModifier(SLOW_ID, -slowFraction, Operation.ADD_MULTIPLIED_TOTAL));
         SkySpearThunderfallSpell.SlowEntry prev = SLOWS.get(victim.getUUID());
         long until = prev != null ? Math.max(prev.expiresAt(), expiresAt) : expiresAt;
         SLOWS.put(victim.getUUID(), new SkySpearThunderfallSpell.SlowEntry(victim, level, casterId, until));
      }
   }

   private static void removeSlow(UUID victimId) {
      SkySpearThunderfallSpell.SlowEntry removed = SLOWS.remove(victimId);
      if (removed != null && !removed.victim().isRemoved()) {
         AttributeInstance attr = removed.victim().getAttribute(Attributes.MOVEMENT_SPEED);
         if (attr != null) {
            attr.removeModifier(SLOW_ID);
         }
      }
   }

   public static boolean isSlowed(LivingEntity entity) {
      return SLOWS.containsKey(entity.getUUID());
   }

   private static Vec3 initialAimSpot(LivingEntity caster, ServerLevel level, @Nullable RelicCast cast) {
      Vec3 point;
      if (cast != null) {
         point = ScrollServer.aim(cast, 20.0);
      } else if (caster instanceof ServerPlayer sp) {
         point = CloverCastService.aim(sp, level, "scroll_sky_spear_thunderfall");
      } else if (caster instanceof Mob mob && mob.getTarget() != null && mob.getTarget().isAlive()) {
         point = mob.getTarget().position();
      } else {
         point = caster.getEyePosition().add(caster.getLookAngle().scale(20.0));
      }

      Vec3 clamped = vec(SkySpearThunderfallRules.inRange(arr(caster.position()), arr(point)));
      return ScrollServer.onGround(level, caster, clamped);
   }

   @Nullable
   private static LivingEntity findFoeAt(LivingEntity caster, ServerLevel level, Vec3 point) {
      LivingEntity best = null;
      double bestDist = Double.POSITIVE_INFINITY;

      for (LivingEntity e : ScrollServer.near(caster, new AABB(point, point).inflate(1.0))) {
         if (!isAlly(caster, e) && e.getBoundingBox().inflate(0.5).contains(point)) {
            double d = e.position().distanceToSqr(point);
            if (d < bestDist) {
               bestDist = d;
               best = e;
            }
         }
      }

      return best;
   }

   private static boolean isAlly(LivingEntity caster, LivingEntity other) {
      return other == caster || CloverLotusCombat.ally(caster, other) || !Combat.canHarm(caster, other);
   }

   private static SkySpearThunderfallRules.Body asRuleBody(LivingEntity caster, LivingEntity e) {
      boolean ally = isAlly(caster, e);
      return new SkySpearThunderfallRules.Body(e.getUUID().toString(), arr(e.position()), ally ? "caster" : null, e.isAlive());
   }

   static SkySpearThunderfallRules.World world(final ServerLevel level, final LivingEntity caster) {
      return new SkySpearThunderfallRules.World() {
         @Nullable
         @Override
         public Double floor(double x, double z, double y) {
            double gy = ScrollServer.ground(level, x, z, y, 24.0);
            return Double.isFinite(gy) ? gy : null;
         }

         @Nullable
         @Override
         public Double ceiling(double x, double z, double y) {
            if (!level.hasChunkAt(BlockPos.containing(x, y, z))) {
               return y;
            } else {
               double lowest = Double.POSITIVE_INFINITY;

               for (double h = 0.75; h <= 12.5; h += 0.25) {
                  double yLo = y + h - 0.25;
                  double yHi = y + h;
                  AABB slice = new AABB(x - 0.25, yLo, z - 0.25, x + 0.25, yHi, z + 0.25);

                  for (VoxelShape shape : level.getBlockCollisions(caster, slice)) {
                     if (!shape.isEmpty()) {
                        for (AABB b : shape.toAabbs()) {
                           if (b.intersects(slice) && b.minY >= y + 0.25 && b.minY < lowest) {
                              lowest = b.minY;
                           }
                        }
                     }
                  }

                  if (Double.isFinite(lowest)) {
                     return lowest;
                  }
               }

               return null;
            }
         }
      };
   }

   private static double[] arr(Vec3 v) {
      return new double[]{v.x, v.y, v.z};
   }

   private static Vec3 vec(double[] a) {
      return new Vec3(a[0], a[1], a[2]);
   }

   public static void drop(UUID entityId) {
      dropStrike(entityId);
      removeSlow(entityId);

      for (SkySpearThunderfallSpell.SlowEntry e : List.copyOf(SLOWS.values())) {
         if (e.casterId().equals(entityId)) {
            removeSlow(e.victim().getUUID());
         }
      }
   }

   private static void dropStrike(UUID casterId) {
      SkySpearThunderfallSpell.Live live = STRIKES.remove(casterId);
      if (live != null) {
         dropStrike(live);
      }
   }

   private static void dropStrike(SkySpearThunderfallSpell.Live live) {
      STRIKES.remove(live.caster.getUUID(), live);
      if (!live.caster.isRemoved()) {
         Tells.drop(live.caster);
      }
   }

   public static void dropFor(Collection<UUID> members) {
      for (UUID id : members) {
         drop(id);
      }
   }

   static void clearAll() {
      for (SkySpearThunderfallSpell.Live live : List.copyOf(STRIKES.values())) {
         dropStrike(live);
      }

      STRIKES.clear();

      for (UUID id : List.copyOf(SLOWS.keySet())) {
         removeSlow(id);
      }

      SLOWS.clear();
   }

   @Nullable
   public static SkySpearThunderfallSpell.QaView qa(LivingEntity caster) {
      SkySpearThunderfallSpell.Live live = STRIKES.get(caster.getUUID());
      return live == null ? null : new SkySpearThunderfallSpell.QaView(true, live.locked, live.cloud, live.spot, live.targetUuid);
   }

   private static final class Live {
      final LivingEntity caster;
      final ServerLevel level;
      final RelicCast cast;
      final long castStart;
      final SkySpearThunderfallRules.Timeline tl;
      final Map<Integer, double[]> trail = new HashMap<>();
      @Nullable
      SkySpearThunderfallRules.Target target;
      @Nullable
      UUID targetUuid;
      @Nullable
      double[] spot;
      double cloud = 11.0;
      boolean locked;
      boolean released;
      boolean struck;
      boolean canceledByRoof;
      int lastAge = -1;
      @Nullable
      double[] lastSentSpot;

      Live(LivingEntity caster, ServerLevel level, RelicCast cast) {
         this.caster = caster;
         this.level = level;
         this.cast = cast;
         this.castStart = cast.start();
         this.tl = SkySpearThunderfallRules.timeline(0);
      }
   }

   public record QaView(boolean active, boolean locked, double cloud, @Nullable double[] spot, @Nullable UUID targetUuid) {
   }

   private record SlowEntry(LivingEntity victim, ServerLevel level, UUID casterId, long expiresAt) {
   }
}
