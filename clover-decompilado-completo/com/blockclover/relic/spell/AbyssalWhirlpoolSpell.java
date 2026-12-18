package com.blockclover.relic.spell;

import com.blockclover.BlockClover;
import com.blockclover.combat.CloverMagnaCombat;
import com.blockclover.combat.Combat;
import com.blockclover.combat.FighterKits;
import com.blockclover.combat.HitFeelKey;
import com.blockclover.combat.HitStun;
import com.blockclover.combat.Strike;
import com.blockclover.combat.TellShape;
import com.blockclover.combat.Tells;
import com.blockclover.magic.CloverCastRules;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.relic.EndReason;
import com.blockclover.relic.RelicCast;
import com.blockclover.relic.RelicSpell;
import com.blockclover.relic.RelicSwitch;
import com.blockclover.stats.EnemyProfile;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction.Axis;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.Tags.EntityTypes;
import org.jspecify.annotations.Nullable;

public final class AbyssalWhirlpoolSpell implements RelicSpell {
   public static final String MOVE = "scroll_abyssal_whirlpool";
   public static final Identifier SLOW_ID = BlockClover.id("abyssal_whirlpool_slow");
   private static final String DATA_PATH = "/data/blockclover/relic/scrolls/scroll_abyssal_whirlpool.json";
   private static final double SWIRL_PER_TICK = 0.035;
   private static final double MAX_SAFE_DROP = 1.25;
   @Nullable
   private static volatile AbyssalWhirlpoolRules.Params cachedParams;
   private static boolean registered;
   private static final Map<UUID, AbyssalWhirlpoolSpell.Pending> PENDING = new HashMap<>();
   private static final Map<UUID, AbyssalWhirlpoolSpell.Live> LIVE = new HashMap<>();
   private static final Map<UUID, AbyssalWhirlpoolSpell.SlowHold> SLOWED = new HashMap<>();

   public static AbyssalWhirlpoolRules.Params params() {
      AbyssalWhirlpoolRules.Params p = cachedParams;
      if (p == null) {
         cachedParams = p = loadParams();
      }

      return p;
   }

   private static AbyssalWhirlpoolRules.Params loadParams() {
      try {
         AbyssalWhirlpoolRules.Params var2;
         try (InputStream in = AbyssalWhirlpoolSpell.class.getResourceAsStream("/data/blockclover/relic/scrolls/scroll_abyssal_whirlpool.json")) {
            if (in == null) {
               throw new IllegalStateException("missing /data/blockclover/relic/scrolls/scroll_abyssal_whirlpool.json");
            }

            JsonObject root = JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
            var2 = (AbyssalWhirlpoolRules.Params)AbyssalWhirlpoolRules.Params.CODEC
               .parse(JsonOps.INSTANCE, root.getAsJsonObject("spell"))
               .getOrThrow(ex -> new IllegalStateException("/data/blockclover/relic/scrolls/scroll_abyssal_whirlpool.json spell: " + ex));
         }

         return var2;
      } catch (IOException var5) {
         throw new UncheckedIOException(var5);
      }
   }

   @Override
   public String moveId() {
      return "scroll_abyssal_whirlpool";
   }

   @Override
   public void onRegister() {
      register();
   }

   @Override
   public void onRunEntitiesDropped(Collection<UUID> ids) {
      dropIds(ids);
   }

   public static void register() {
      if (!registered) {
         registered = true;
         NeoForge.EVENT_BUS.addListener(e -> {
            if (!LIVE.isEmpty() || !SLOWED.isEmpty()) {
               tickAll();
            }
         });
         NeoForge.EVENT_BUS.addListener(e -> {
            if (!e.getEntity().level().isClientSide()) {
               dropIds(List.of(e.getEntity().getUUID()));
            }
         });
         NeoForge.EVENT_BUS.addListener(e -> dropIds(List.of(e.getEntity().getUUID())));
         NeoForge.EVENT_BUS.addListener(e -> dropIds(List.of(e.getEntity().getUUID())));
         NeoForge.EVENT_BUS.addListener(e -> dropIds(List.of(e.getEntity().getUUID())));
         NeoForge.EVENT_BUS.addListener(e -> clearAll());
      }
   }

   public static boolean isSlowed(LivingEntity entity) {
      return SLOWED.containsKey(entity.getUUID());
   }

   @Nullable
   private static double[] plantSpot(RelicCast cast, boolean preferLiveLook) {
      LivingEntity caster = cast.caster();
      if (!(caster.level() instanceof ServerLevel level)) {
         return null;
      } else {
         Vec3 var14 = caster.getEyePosition();
         AbyssalWhirlpoolRules.Params params = params();
         Vec3 aim = null;
         if (!cast.npc()) {
            aim = !preferLiveLook && cast.aimAtLock() != null ? cast.aimAtLock() : ScrollServer.aim(cast, params.rangeBlocks());
         } else if (cast.aimAtLock() != null && cast.aimAtLock().distanceToSqr(var14) > 1.0E-4) {
            aim = cast.aimAtLock();
         } else if (caster instanceof Mob mob
            && mob.getTarget() != null
            && mob.getTarget().isAlive()
            && mob.getTarget().getEyePosition().distanceToSqr(var14) > 1.0E-4) {
            aim = mob.getTarget().getEyePosition();
         }

         double marchRange = params.rangeBlocks();
         Vec3 dir;
         if (aim != null && aim.distanceToSqr(var14) > 1.0E-4) {
            Vec3 delta = aim.subtract(var14);
            double dist = delta.length();
            dir = delta.scale(1.0 / dist);
            marchRange = Math.min(params.rangeBlocks(), dist);
         } else {
            dir = CloverCastRules.lookVector(caster.getYRot(), caster.getXRot()).normalize();
         }

         ScrollPlanting.Aim march = new ScrollPlanting.Aim(marchRange, params.stepBlocks(), params.maxDropBlocks());
         ScrollPlanting.Planting p = ScrollPlanting.plant(
            march, GreatTreeSanctuarySpell.world(level), new double[]{var14.x, var14.y, var14.z}, new double[]{dir.x, dir.y, dir.z}
         );
         if (!p.ok()) {
            return null;
         } else {
            double groundY = exactGroundY(level, p.x(), p.y(), p.z());
            return new double[]{p.x(), groundY, p.z()};
         }
      }
   }

   private static double exactGroundY(ServerLevel level, double x, int topY, double z) {
      BlockPos support = new BlockPos((int)Math.floor(x), topY - 1, (int)Math.floor(z));
      if (!level.hasChunkAt(support)) {
         return topY;
      } else {
         VoxelShape shape = level.getBlockState(support).getCollisionShape(level, support);
         if (shape.isEmpty()) {
            return topY;
         } else {
            double max = shape.max(Axis.Y);
            return Double.isFinite(max) && max > 0.0 ? topY - 1 + max : topY;
         }
      }
   }

   @Override
   public boolean canRelease(RelicCast cast) {
      LivingEntity caster = cast.caster();
      if (caster.level() instanceof ServerLevel level && RelicSwitch.on(level.getServer())) {
         double[] spot = plantSpot(cast, false);
         if (spot == null) {
            PENDING.remove(caster.getUUID());
            return false;
         } else {
            PENDING.put(caster.getUUID(), new AbyssalWhirlpoolSpell.Pending(cast.start(), spot));
            return true;
         }
      } else {
         return false;
      }
   }

   @Override
   public void release(RelicCast cast) {
      LivingEntity caster = cast.caster();
      if (caster.level() instanceof ServerLevel level && RelicSwitch.on(level.getServer())) {
         AbyssalWhirlpoolSpell.Pending pending = PENDING.remove(caster.getUUID());
         double[] spot0 = pending != null && pending.castStart == cast.start() ? pending.spot : plantSpot(cast, false);
         if (spot0 != null) {
            AbyssalWhirlpoolSpell.Live old = LIVE.remove(caster.getUUID());
            if (old != null) {
               cleanupLive(old);
            }

            AbyssalWhirlpoolRules.Params p = params();
            AbyssalWhirlpoolRules.Phases ph = AbyssalWhirlpoolRules.phases(p);
            long now = level.getGameTime();
            AbyssalWhirlpoolSpell.Live live = new AbyssalWhirlpoolSpell.Live(caster, level, cast, now, spot0);
            LIVE.put(caster.getUUID(), live);
            Vec3 centre = new Vec3(spot0[0], spot0[1], spot0[2]);
            Tells.follow(caster, TellShape.circle(centre, p.radiusBlocks()), now, p.warnTicks(), now + ph.lockAge());
         }
      }
   }

   @Override
   public void end(RelicCast cast, EndReason reason) {
      UUID id = cast.caster().getUUID();
      PENDING.remove(id);
      if (reason == EndReason.CASTER_GONE) {
         AbyssalWhirlpoolSpell.Live live = LIVE.remove(id);
         if (live != null) {
            cleanupLive(live);
         }
      }
   }

   private static void tickAll() {
      AbyssalWhirlpoolRules.Params p = params();
      AbyssalWhirlpoolRules.Phases ph = AbyssalWhirlpoolRules.phases(p);

      for (AbyssalWhirlpoolSpell.Live live : List.copyOf(LIVE.values())) {
         LivingEntity caster = live.caster;
         if (RelicSwitch.on(live.level.getServer()) && !caster.isRemoved() && caster.isAlive() && caster.level() == live.level) {
            int age = (int)(live.level.getGameTime() - live.releaseTick);
            if (age > live.lastAge) {
               if (age >= ph.closeAge()) {
                  LIVE.remove(caster.getUUID(), live);
                  cleanupLive(live);
               } else {
                  live.lastAge = age;
                  step(live, p, ph, age);
               }
            }
         } else {
            LIVE.remove(caster.getUUID(), live);
            cleanupLive(live);
         }
      }

      Iterator<AbyssalWhirlpoolSpell.SlowHold> it = SLOWED.values().iterator();

      while (it.hasNext()) {
         AbyssalWhirlpoolSpell.SlowHold h = it.next();
         AbyssalWhirlpoolSpell.Live owner = LIVE.get(h.casterId);
         Entity raw = h.level.getEntity(h.victimId);
         if (owner == null
            || owner.pool == null
            || !(owner.pool.inside().contains(h.victimId.toString()) && raw instanceof LivingEntity le)
            || !le.isAlive()
            || le.level() != h.level
            || !RelicSwitch.on(h.level.getServer())) {
            it.remove();
            if (raw instanceof LivingEntity lex) {
               removeSlowModifier(lex);
            }
         }
      }
   }

   private static void step(AbyssalWhirlpoolSpell.Live live, AbyssalWhirlpoolRules.Params p, AbyssalWhirlpoolRules.Phases ph, int age) {
      if (age < ph.openAge()) {
         if (!live.locked) {
            if (age > 0 && age <= ph.lockAge()) {
               double[] next = plantSpot(live.relicCast, true);
               live.spots.add(next);
            }

            double[] c = AbyssalWhirlpoolRules.centreAt(p, age, live.spots);
            if (c != null) {
               live.lockedCentre = c;
            }

            Vec3 cVec = new Vec3(live.lockedCentre[0], live.lockedCentre[1], live.lockedCentre[2]);
            if (age >= ph.lockAge()) {
               live.locked = true;
               TellShape locked = Tells.lock(live.caster, TellShape.circle(cVec, p.radiusBlocks()), live.releaseTick);
               live.lockedCentre = new double[]{locked.origin().x, locked.origin().y, locked.origin().z};
            } else {
               Tells.follow(live.caster, TellShape.circle(cVec, p.radiusBlocks()), live.releaseTick, p.warnTicks(), live.releaseTick + ph.lockAge());
            }
         }
      } else {
         if (live.pool == null) {
            Tells.drop(live.caster);
            live.pool = new AbyssalWhirlpoolRules.Pool(live.lockedCentre, live.caster.getUUID().toString());
         }

         List<LivingEntity> nearby = queryBodies(live, p);
         List<AbyssalWhirlpoolRules.Body> bodies = new ArrayList<>(nearby.size());
         Map<String, LivingEntity> byId = new HashMap<>(nearby.size() * 2);

         for (LivingEntity e : nearby) {
            String id = e.getUUID().toString();
            bodies.add(new AbyssalWhirlpoolRules.Body(id, posOf(e)));
            byId.put(id, e);
         }

         List<AbyssalWhirlpoolRules.Effect> effects = AbyssalWhirlpoolRules.tickPool(p, live.pool, age, bodies, b -> {
            LivingEntity cand = byId.get(b.id());
            return cand == null || GreatTreeSanctuarySpell.isAlly(live.caster, cand) || !Combat.canHarm(live.caster, cand);
         }, (from, to) -> false);
         Vec3 centreVec = new Vec3(live.lockedCentre[0], live.lockedCentre[1], live.lockedCentre[2]);

         for (AbyssalWhirlpoolRules.Effect eff : effects) {
            LivingEntity victim = byId.get(eff.id());
            if (victim != null && victim.isAlive()) {
               boolean boss = isBoss(victim);
               boolean armoured = HitStun.armoured(victim) || CloverMagnaCombat.flightArmoured(victim);
               if (eff.damage() > 0.0F) {
                  HitFeelKey.next(live.caster, "scroll_abyssal_whirlpool", -1, age + p.damageEveryTicks() >= ph.closeAge());
                  Combat.strike(
                     live.caster, victim, new Strike((float)(eff.damage() * Combat.moveScale(live.caster)), -1, 0.0, Strike.Kind.MOVE, 0.0, centreVec)
                  );
                  if (!victim.isAlive()) {
                     continue;
                  }
               }

               if (boss) {
                  removeSlow(victim);
               } else {
                  applySlow(live, victim, eff.slow());
                  if (!armoured) {
                     double[] pos = posOf(victim);
                     double[] safePull = AbyssalWhirlpoolRules.pull(p, live.lockedCentre, pos, (from, to) -> isPullBlocked(live.level, victim, from, to));
                     double[] step = addSafeSwirl(live.level, victim, live.lockedCentre, pos, safePull);
                     applySmoothDrag(victim, step[0], step[2]);
                  }
               }
            }
         }
      }
   }

   static boolean isPullBlocked(ServerLevel level, LivingEntity victim, double[] from, double[] to) {
      double dx = to[0] - from[0];
      double dz = to[2] - from[2];
      if (Math.abs(dx) < 1.0E-9 && Math.abs(dz) < 1.0E-9) {
         return false;
      } else {
         BlockPos destPos = BlockPos.containing(to[0], from[1], to[2]);
         if (!level.hasChunkAt(destPos)) {
            return true;
         } else if (level.getFluidState(destPos).is(FluidTags.LAVA)) {
            return true;
         } else {
            AABB moved = victim.getBoundingBox().move(dx, 0.0, dz).deflate(0.02, 0.05, 0.02);
            if (level.getBlockCollisions(victim, moved).iterator().hasNext()) {
               return true;
            } else {
               double hw = victim.getBbWidth() * 0.5;
               double edgeX = to[0] + (Math.abs(dx) > 1.0E-6 ? Math.signum(dx) * hw : 0.0);
               double edgeZ = to[2] + (Math.abs(dz) > 1.0E-6 ? Math.signum(dz) * hw : 0.0);
               return !hasSafeFloor(level, to[0], from[1], to[2])
                  || !hasSafeFloor(level, edgeX, from[1], to[2])
                  || !hasSafeFloor(level, to[0], from[1], edgeZ)
                  || !hasSafeFloor(level, edgeX, from[1], edgeZ);
            }
         }
      }
   }

   static boolean hasSafeFloor(ServerLevel level, double x, double footY, double z) {
      int bx = (int)Math.floor(x);
      int bz = (int)Math.floor(z);
      int startY = (int)Math.floor(footY + 0.15);
      int minY = (int)Math.floor(footY - 1.25);

      for (int by = startY; by >= minY; by--) {
         BlockPos pos = new BlockPos(bx, by, bz);
         if (!level.hasChunkAt(pos)) {
            return false;
         }

         if (level.getFluidState(pos).is(FluidTags.LAVA)) {
            return false;
         }

         VoxelShape shape = level.getBlockState(pos).getCollisionShape(level, pos);
         if (!shape.isEmpty()) {
            double top = by + shape.max(Axis.Y);
            if (top >= footY - 1.25 - 1.0E-4 && top <= footY + 0.55) {
               return true;
            }
         }
      }

      return false;
   }

   private static double[] addSafeSwirl(ServerLevel level, LivingEntity victim, double[] centre, double[] pos, double[] pull) {
      double rx = pos[0] - centre[0];
      double rz = pos[2] - centre[2];
      double r = Math.hypot(rx, rz);
      if (r < 0.45) {
         return pull;
      } else {
         double tx = -rz / r * 0.035;
         double tz = rx / r * 0.035;
         double[] afterPull = new double[]{pos[0] + pull[0], pos[1], pos[2] + pull[2]};
         double sx = pull[0];
         double sz = pull[2];
         if (!isPullBlocked(level, victim, afterPull, new double[]{afterPull[0] + tx, afterPull[1], afterPull[2]})) {
            sx += tx;
            afterPull = new double[]{afterPull[0] + tx, afterPull[1], afterPull[2]};
         }

         if (!isPullBlocked(level, victim, afterPull, new double[]{afterPull[0], afterPull[1], afterPull[2] + tz})) {
            sz += tz;
         }

         return new double[]{sx, 0.0, sz};
      }
   }

   private static void applySmoothDrag(LivingEntity victim, double mx, double mz) {
      if (!(Math.abs(mx) < 1.0E-6) || !(Math.abs(mz) < 1.0E-6)) {
         if (victim instanceof ServerPlayer sp) {
            if (sp.isCreative() && sp.getAbilities().flying) {
               return;
            }

            Vec3 cur = sp.getDeltaMovement();
            sp.setDeltaMovement(cur.x * 0.7 + mx, cur.y, cur.z * 0.7 + mz);
            sp.hurtMarked = true;
         } else {
            victim.move(MoverType.SELF, new Vec3(mx, 0.0, mz));
         }
      }
   }

   private static void applySlow(AbyssalWhirlpoolSpell.Live live, LivingEntity victim, double slow) {
      if (!(slow <= 0.0)) {
         AttributeInstance attr = victim.getAttribute(Attributes.MOVEMENT_SPEED);
         if (attr != null && attr.getModifier(SLOW_ID) == null) {
            attr.addTransientModifier(new AttributeModifier(SLOW_ID, -slow, Operation.ADD_MULTIPLIED_TOTAL));
         }

         SLOWED.put(victim.getUUID(), new AbyssalWhirlpoolSpell.SlowHold(live.caster.getUUID(), live.level, victim.getUUID()));
      }
   }

   private static void removeSlow(LivingEntity victim) {
      SLOWED.remove(victim.getUUID());
      removeSlowModifier(victim);
   }

   private static void removeSlowModifier(LivingEntity entity) {
      AttributeInstance attr = entity.getAttribute(Attributes.MOVEMENT_SPEED);
      if (attr != null) {
         attr.removeModifier(SLOW_ID);
      }
   }

   private static boolean isBoss(LivingEntity victim) {
      if (victim.entityTags().contains("blockclover_unbindable") || victim.entityTags().contains("blockclover_relic_boss")) {
         return true;
      } else if (victim instanceof EnderDragon || victim instanceof WitherBoss || victim.is(EntityTypes.BOSSES)) {
         return true;
      } else if (victim.hasData(CloverAttachments.ENEMY_PROFILE) && "boss".equals(((EnemyProfile)victim.getData(CloverAttachments.ENEMY_PROFILE)).kind())) {
         return true;
      } else {
         String kit = Combat.kitOf(victim);
         return kit != null && !kit.isEmpty() && FighterKits.isBossKit(kit);
      }
   }

   private static List<LivingEntity> queryBodies(AbyssalWhirlpoolSpell.Live live, AbyssalWhirlpoolRules.Params p) {
      double r = p.radiusBlocks() + 1.0;
      double[] c = live.lockedCentre;
      AABB box = new AABB(c[0] - r, c[1] - p.heightBelowBlocks() - 1.0, c[2] - r, c[0] + r, c[1] + p.heightAboveBlocks() + 1.0, c[2] + r);
      return live.level.getEntitiesOfClass(LivingEntity.class, box, e -> e != live.caster && e.isAlive() && !e.isSpectator());
   }

   private static double[] posOf(LivingEntity e) {
      return new double[]{e.getX(), e.getY(), e.getZ()};
   }

   private static void cleanupLive(AbyssalWhirlpoolSpell.Live live) {
      Tells.drop(live.caster);
      UUID casterId = live.caster.getUUID();
      Iterator<AbyssalWhirlpoolSpell.SlowHold> it = SLOWED.values().iterator();

      while (it.hasNext()) {
         AbyssalWhirlpoolSpell.SlowHold h = it.next();
         if (h.casterId.equals(casterId)) {
            it.remove();
            if (h.level.getEntity(h.victimId) instanceof LivingEntity le) {
               removeSlowModifier(le);
            }
         }
      }
   }

   public static void dropIds(Collection<UUID> ids) {
      if (!ids.isEmpty()) {
         Set<UUID> drop = (Set<UUID>)(ids instanceof Set<UUID> s ? s : new HashSet<>(ids));

         for (UUID id : drop) {
            PENDING.remove(id);
            AbyssalWhirlpoolSpell.Live live = LIVE.remove(id);
            if (live != null) {
               cleanupLive(live);
            }
         }

         Iterator<AbyssalWhirlpoolSpell.SlowHold> it = SLOWED.values().iterator();

         while (it.hasNext()) {
            AbyssalWhirlpoolSpell.SlowHold h = it.next();
            if (drop.contains(h.casterId) || drop.contains(h.victimId)) {
               it.remove();
               if (h.level.getEntity(h.victimId) instanceof LivingEntity le) {
                  removeSlowModifier(le);
               }
            }
         }
      }
   }

   public static void clearAll() {
      for (AbyssalWhirlpoolSpell.Live live : List.copyOf(LIVE.values())) {
         cleanupLive(live);
      }

      for (AbyssalWhirlpoolSpell.SlowHold h : List.copyOf(SLOWED.values())) {
         if (h.level.getEntity(h.victimId) instanceof LivingEntity le) {
            removeSlowModifier(le);
         }
      }

      LIVE.clear();
      SLOWED.clear();
      PENDING.clear();
   }

   public static boolean qaActive(UUID casterId) {
      return LIVE.containsKey(casterId);
   }

   @Nullable
   public static Vec3 qaCentre(UUID casterId) {
      AbyssalWhirlpoolSpell.Live live = LIVE.get(casterId);
      return live == null ? null : new Vec3(live.lockedCentre[0], live.lockedCentre[1], live.lockedCentre[2]);
   }

   private static final class Live {
      final LivingEntity caster;
      final ServerLevel level;
      final RelicCast relicCast;
      final long releaseTick;
      final List<double[]> spots = new ArrayList<>();
      double[] lockedCentre;
      boolean locked;
      @Nullable
      AbyssalWhirlpoolRules.Pool pool;
      int lastAge = -1;

      Live(LivingEntity caster, ServerLevel level, RelicCast relicCast, long releaseTick, double[] spot0) {
         this.caster = caster;
         this.level = level;
         this.relicCast = relicCast;
         this.releaseTick = releaseTick;
         this.spots.add(spot0);
         this.lockedCentre = spot0;
      }
   }

   private record Pending(long castStart, double[] spot) {
   }

   private record SlowHold(UUID casterId, ServerLevel level, UUID victimId) {
   }
}
