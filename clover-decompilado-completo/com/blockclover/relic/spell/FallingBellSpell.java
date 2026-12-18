package com.blockclover.relic.spell;

import com.blockclover.combat.BanditRockWalls;
import com.blockclover.combat.CloverLotusCombat;
import com.blockclover.combat.Combat;
import com.blockclover.combat.FighterThrows;
import com.blockclover.combat.TellShape;
import com.blockclover.combat.Tells;
import com.blockclover.combat.hideout.HideoutScrollRules;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverMeleeCombo;
import com.blockclover.relic.EndReason;
import com.blockclover.relic.RelicCast;
import com.blockclover.relic.RelicSpell;
import com.blockclover.relic.RelicSwitch;
import com.blockclover.relic.net.FallingBellPayload;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

public final class FallingBellSpell implements RelicSpell {
   private static final double LIVE_SEND_EPS_SQ = 0.0064;
   private static final FallingBellRules.Timeline TL = FallingBellRules.timeline(0);
   private static final Map<UUID, FallingBellSpell.Live> BELLS = new HashMap<>();
   private static final Map<UUID, Long> STAGGER_UNTIL = new HashMap<>();
   private static final Map<UUID, Long> IMMUNE_UNTIL = new HashMap<>();
   private static final Set<UUID> QA_RESISTED = new HashSet<>();
   private static boolean registered;

   @Override
   public String moveId() {
      return "scroll_falling_bell";
   }

   @Override
   public void onRegister() {
      register();
   }

   @Override
   public void onRunEntitiesDropped(Collection<UUID> ids) {
      dropFor(ids);
   }

   @Override
   public boolean blocksRelicCast(ServerPlayer player) {
      return isStaggered(player);
   }

   public static void register() {
      if (!registered) {
         registered = true;
         NeoForge.EVENT_BUS.addListener(e -> {
            if (!BELLS.isEmpty()) {
               tickAll();
            }

            pruneStatus(e.getServer().overworld().getGameTime());
         });
         NeoForge.EVENT_BUS.addListener(e -> {
            FallingBellSpell.Live live = e.getTarget() instanceof LivingEntity c ? BELLS.get(c.getUUID()) : null;
            if (live != null && live.caster == e.getTarget() && e.getEntity() instanceof ServerPlayer p) {
               PacketDistributor.sendToPlayer(p, live.payload(false), new CustomPacketPayload[0]);
            }
         });
         NeoForge.EVENT_BUS.addListener(e -> dropFor(List.of(e.getEntity().getUUID())));
         NeoForge.EVENT_BUS.addListener(e -> {
            if (e.getEntity() instanceof LivingEntity le && le.getRemovalReason() != null) {
               dropFor(List.of(le.getUUID()));
            }
         });
         NeoForge.EVENT_BUS.addListener(e -> dropFor(List.of(e.getEntity().getUUID())));
         NeoForge.EVENT_BUS.addListener(e -> dropFor(List.of(e.getEntity().getUUID())));
         NeoForge.EVENT_BUS.addListener(e -> dropFor(List.of(e.getEntity().getUUID())));
         NeoForge.EVENT_BUS.addListener(e -> clearAllStatic());
      }
   }

   public static boolean isStaggered(LivingEntity entity) {
      if (!STAGGER_UNTIL.isEmpty() && !entity.level().isClientSide()) {
         Long until = STAGGER_UNTIL.get(entity.getUUID());
         if (until == null) {
            return false;
         } else {
            long now = entity.level().getGameTime();
            if (now < until) {
               return true;
            } else {
               STAGGER_UNTIL.remove(entity.getUUID(), until);
               return false;
            }
         }
      } else {
         return false;
      }
   }

   public static void dropFor(Collection<UUID> ids) {
      if (!ids.isEmpty()) {
         for (UUID id : ids) {
            FallingBellSpell.Live live = BELLS.get(id);
            if (live != null) {
               remove(live, true);
            }

            STAGGER_UNTIL.remove(id);
            IMMUNE_UNTIL.remove(id);
            QA_RESISTED.remove(id);
         }
      }
   }

   void dropIds(Set<UUID> drop) {
      dropFor(drop);
   }

   void clearAll() {
      clearAllStatic();
   }

   private static void clearAllStatic() {
      for (FallingBellSpell.Live live : List.copyOf(BELLS.values())) {
         remove(live, false);
      }

      STAGGER_UNTIL.clear();
      IMMUNE_UNTIL.clear();
      QA_RESISTED.clear();
   }

   private static void pruneStatus(long now) {
      if (!STAGGER_UNTIL.isEmpty()) {
         STAGGER_UNTIL.values().removeIf(until -> until <= now);
      }

      if (!IMMUNE_UNTIL.isEmpty()) {
         IMMUNE_UNTIL.values().removeIf(until -> until <= now);
      }
   }

   @Override
   public void tick(RelicCast cast, int age) {
      LivingEntity caster = cast.caster();
      if (caster.level() instanceof ServerLevel level && RelicSwitch.on(level.getServer())) {
         FallingBellSpell.Live live = BELLS.get(caster.getUUID());
         if (live != null && live.castStart != cast.start()) {
            remove(live, true);
            live = null;
         }

         if (live == null && age >= TL.shadow()) {
            Vec3 aim = ScrollServer.aim(cast, 16.0);
            FallingBellRules.World w = world(level);
            FallingBellRules.Spot spot = resolveSpot(level, w, caster, aim, null);
            double[] dir = heading(caster.position(), spot.pos(), caster.getYRot());
            float skyH = (float)FallingBellRules.ceilingSkyHeight(w, spot);
            live = new FallingBellSpell.Live(caster, level, cast.start(), cast, spot, dir[0], dir[1], skyH);
            BELLS.put(caster.getUUID(), live);
            send(live, false);
            live.lastSent = live.spotVec();
            TellShape mark = TellShape.circle(live.spotVec(), 2.5);
            if (live.fixed) {
               Tells.show(caster, TellShape.circle(live.spotVec(), 5.0), TL.toll() - age, "scroll_falling_bell");
               Tells.show(caster, mark, TL.impact() - age, "scroll_falling_bell");
            } else {
               Tells.follow(caster, mark, cast.start(), Math.max(1, TL.impact() - age), cast.start() + TL.lock());
            }
         }

         if (live != null) {
            step(live);
         }
      }
   }

   @Override
   public void release(RelicCast cast) {
      LivingEntity caster = cast.caster();
      if (caster.level() instanceof ServerLevel level && RelicSwitch.on(level.getServer())) {
         FallingBellSpell.Live live = BELLS.get(caster.getUUID());
         if (live == null || live.castStart != cast.start()) {
            if (live != null) {
               remove(live, true);
            }

            Vec3 aim = ScrollServer.aim(cast, 16.0);
            FallingBellRules.World w = world(level);
            FallingBellRules.Spot spot = resolveSpot(level, w, caster, aim, null);
            double[] dir = heading(caster.position(), spot.pos(), caster.getYRot());
            float skyH = (float)FallingBellRules.ceilingSkyHeight(w, spot);
            live = new FallingBellSpell.Live(caster, level, cast.start(), cast, spot, dir[0], dir[1], skyH);
            BELLS.put(caster.getUUID(), live);
         }

         live.released = true;
         send(live, false);
         live.lastSent = live.spotVec();
      }
   }

   @Override
   public void end(RelicCast cast, EndReason reason) {
      FallingBellSpell.Live live = BELLS.get(cast.caster().getUUID());
      if (live != null && live.castStart == cast.start()) {
         if (!live.released || reason == EndReason.CASTER_GONE) {
            remove(live, true);
         }
      }
   }

   private static void tickAll() {
      for (FallingBellSpell.Live live : List.copyOf(BELLS.values())) {
         if (!live.caster.isRemoved() && live.caster.isAlive() && live.caster.level() == live.level && RelicSwitch.on(live.level.getServer())) {
            step(live);
         } else {
            remove(live, true);
         }
      }
   }

   private static void step(FallingBellSpell.Live live) {
      long now = live.level.getGameTime();
      if (now != live.lastTicked) {
         live.lastTicked = now;
         int age = live.age();
         if (!live.locked && age >= TL.shadow()) {
            Vec3 aim = liveAim(live);
            FallingBellRules.World w = world(live.level);
            FallingBellRules.Spot next = resolveSpot(live.level, w, live.caster, aim, live.spot);
            double[] dir = heading(live.caster.position(), next.pos(), live.caster.getYRot());
            float skyH = (float)FallingBellRules.ceilingSkyHeight(w, next);
            live.spot = next;
            live.hx = dir[0];
            live.hz = dir[1];
            live.skyHeight = skyH;
            Vec3 vec = live.spotVec();
            if (age >= TL.lock()) {
               live.locked = true;
               Tells.lock(live.caster, TellShape.circle(vec, 2.5), live.castStart);
               send(live, false);
               live.lastSent = vec;
            } else {
               Tells.follow(live.caster, TellShape.circle(vec, 2.5), live.castStart, Math.max(1, TL.impact() - age), live.castStart + TL.lock());
               if (live.lastSent == null || live.lastSent.distanceToSqr(vec) >= 0.0064) {
                  send(live, false);
                  live.lastSent = vec;
               }
            }
         }

         if (live.released && !live.impacted && age >= TL.impact()) {
            live.impacted = true;
            if (!live.locked) {
               live.locked = true;
               send(live, false);
            }

            doImpact(live);
         }

         if (live.released && live.impacted && !live.tolled && age >= TL.toll()) {
            live.tolled = true;
            doToll(live, now);
         }

         if (live.isStanding()) {
            interceptProjectiles(live);
         } else if (live.barrierActive) {
            BanditRockWalls.remove(live);
            live.barrierActive = false;
            live.prevProjPos.clear();
         }

         if (age >= 161) {
            remove(live, true);
         }
      }
   }

   private static void doImpact(FallingBellSpell.Live live) {
      Vec3 centre = live.spotVec();
      FallingBellRules.World w = world(live.level);
      double up = 3.0 + (live.spot.sunk() ? 0 : live.spot.water());
      double[] casterPos = new double[]{live.caster.getX(), live.caster.getY(), live.caster.getZ()};

      for (LivingEntity e : ScrollServer.near(live.caster, centre, 3.0, 1.5, up + 1.0)) {
         if (isFoe(live.caster, e)) {
            double[] pos = new double[]{e.getX(), e.getY(), e.getZ()};
            if (FallingBellRules.inside(live.spot, pos, 2.5, up, 1.0)) {
               ScrollServer.hit(live.caster, e, "scroll_falling_bell", 16.0F, centre, true);
               if (e.isAlive()) {
                  double[] dest = FallingBellRules.safePushOut(w, live.spot, pos, casterPos, e.getBbHeight(), e.getBbWidth() * 0.5);
                  if (dest != null) {
                     Vec3 to = new Vec3(dest[0], dest[1], dest[2]);
                     AABB moved = e.getBoundingBox().move(to.subtract(e.position()));
                     if (live.level.noCollision(e, moved)) {
                        e.teleportTo(to.x, to.y, to.z);
                        e.setDeltaMovement(e.getDeltaMovement().multiply(0.25, 1.0, 0.25));
                     }
                  }
               }
            }
         }
      }

      if (!live.fixed) {
         Tells.show(live.caster, TellShape.circle(centre, 5.0), 10, "scroll_falling_bell");
      }

      if (!live.spot.sunk()) {
         BanditRockWalls.add(live);
         live.barrierActive = true;
      }
   }

   private static void doToll(FallingBellSpell.Live live, long now) {
      Vec3 centre = live.spotVec();
      double up = 4.0 + live.spot.water();

      for (LivingEntity e : ScrollServer.near(live.caster, centre, 5.5, 2.5, up + 1.0)) {
         if (isFoe(live.caster, e)) {
            double[] pos = new double[]{e.getX(), e.getY(), e.getZ()};
            if (FallingBellRules.inside(live.spot, pos, 5.0, up, 2.0)) {
               boolean boss = ScrollServer.isBoss(e);
               boolean armoured = ScrollServer.isArmoured(e);
               long immune = IMMUNE_UNTIL.getOrDefault(e.getUUID(), Long.MIN_VALUE);
               if (!FallingBellRules.canStagger(boss, armoured, immune, now)) {
                  if (boss || armoured) {
                     QA_RESISTED.add(e.getUUID());
                     ScrollServer.particles(live.level, ParticleTypes.ENCHANTED_HIT, e.position().add(0.0, 1.0, 0.0), 8, 0.35, 0.35, 0.35, 0.05);
                  }
               } else {
                  QA_RESISTED.remove(e.getUUID());
                  STAGGER_UNTIL.put(e.getUUID(), now + 10L);
                  IMMUNE_UNTIL.put(e.getUUID(), now + 10L + 40L);
                  if (e instanceof ServerPlayer sp) {
                     CloverMeleeCombo.stop(sp);
                  }

                  CloverCastService.cancel(e);
                  FighterThrows.interrupt(e);
                  Tells.interrupt(e);
               }
            }
         }
      }
   }

   private static void interceptProjectiles(FallingBellSpell.Live live) {
      Vec3 c = live.spotVec();
      AABB box = new AABB(c.x - 2.0 - 3.5, c.y - 1.0, c.z - 2.0 - 3.5, c.x + 2.0 + 3.5, c.y + 5.0 + 2.0, c.z + 2.0 + 3.5);
      List<Projectile> nearby = live.level.getEntitiesOfClass(Projectile.class, box, p -> p.isAlive() && !p.isRemoved() && !p.onGround());
      Set<Integer> seen = new HashSet<>(nearby.size());

      for (Projectile proj : nearby) {
         int id = proj.getId();
         seen.add(id);
         Vec3 cur = proj.position();
         Vec3 prev = live.prevProjPos.getOrDefault(id, new Vec3(proj.xo, proj.yo, proj.zo));
         Vec3 next = cur.add(proj.getDeltaMovement());
         boolean hit = FallingBellRules.blocksShot(live.spot, new double[]{prev.x, prev.y, prev.z}, new double[]{cur.x, cur.y, cur.z})
            || FallingBellRules.blocksShot(live.spot, new double[]{cur.x, cur.y, cur.z}, new double[]{next.x, next.y, next.z});
         if (hit) {
            ScrollServer.particles(live.level, ParticleTypes.CRIT, cur, 4, 0.15, 0.15, 0.15, 0.04);
            proj.discard();
            live.prevProjPos.remove(id);
         } else {
            live.prevProjPos.put(id, cur);
         }
      }

      live.prevProjPos.keySet().retainAll(seen);
   }

   private static void remove(FallingBellSpell.Live live, boolean notify) {
      BELLS.remove(live.caster.getUUID(), live);
      if (live.barrierActive) {
         BanditRockWalls.remove(live);
         live.barrierActive = false;
      }

      live.prevProjPos.clear();
      if (!live.impacted || !live.tolled) {
         Tells.drop(live.caster);
      }

      if (notify) {
         send(live, true);
      }
   }

   private static void send(FallingBellSpell.Live live, boolean gone) {
      FallingBellPayload payload = live.payload(gone);
      double[] p = live.spot.pos();
      PacketDistributor.sendToPlayersNear(live.level, null, p[0], p[1], p[2], 128.0, payload, new CustomPacketPayload[0]);
      if (live.caster instanceof ServerPlayer sp && !sp.hasDisconnected() && sp.distanceToSqr(p[0], p[1], p[2]) > 14400.0) {
         PacketDistributor.sendToPlayer(sp, payload, new CustomPacketPayload[0]);
      }
   }

   private static boolean isFoe(LivingEntity caster, LivingEntity body) {
      return body != caster && !CloverLotusCombat.ally(caster, body) && Combat.canHarm(caster, body);
   }

   private static Vec3 liveAim(FallingBellSpell.Live live) {
      if (live.relicCast != null) {
         return ScrollServer.aim(live.relicCast, 16.0);
      } else if (live.caster instanceof ServerPlayer sp) {
         return CloverCastService.aim(sp, live.level, "scroll_falling_bell");
      } else {
         return live.caster instanceof Mob mob && mob.getTarget() != null && mob.getTarget().isAlive()
            ? mob.getTarget().position()
            : live.caster.getEyePosition().add(live.caster.getLookAngle().scale(16.0));
      }
   }

   private static FallingBellRules.Spot resolveSpot(
      ServerLevel level, FallingBellRules.World w, LivingEntity caster, Vec3 aim, @Nullable FallingBellRules.Spot last
   ) {
      double[] cPos = new double[]{caster.getX(), caster.getY(), caster.getZ()};
      double[] aPos = new double[]{aim.x, aim.y, aim.z};
      FallingBellRules.Spot placed = FallingBellRules.place(w, cPos, aPos);
      if (placed != null) {
         return placed;
      } else if (last != null) {
         return last;
      } else {
         Vec3 clamped = ScrollAreaRules.spot(caster.position(), aim, 16.0, caster.getYRot());
         Vec3 grounded = ScrollServer.onGround(level, caster, clamped);
         return new FallingBellRules.Spot(new double[]{grounded.x, grounded.y, grounded.z}, 0, false);
      }
   }

   private static double[] heading(Vec3 caster, double[] spot, float fallbackYaw) {
      double dx = spot[0] - caster.x;
      double dz = spot[2] - caster.z;
      double d = Math.hypot(dx, dz);
      if (d > 1.0E-6) {
         return new double[]{dx / d, dz / d};
      } else {
         double rad = Math.toRadians(fallbackYaw);
         return new double[]{-Math.sin(rad), Math.cos(rad)};
      }
   }

   private static FallingBellRules.World world(ServerLevel level) {
      MutableBlockPos pos = new MutableBlockPos();
      return (bx, by, bz) -> {
         pos.set(bx, by, bz);
         if (!level.hasChunkAt(pos)) {
            return FallingBellRules.Cell.SOLID;
         } else {
            BlockState state = level.getBlockState(pos);
            if (!state.getCollisionShape(level, pos).isEmpty()) {
               return FallingBellRules.Cell.SOLID;
            } else {
               return state.getFluidState().is(FluidTags.WATER) ? FallingBellRules.Cell.WATER : FallingBellRules.Cell.AIR;
            }
         }
      };
   }

   @Nullable
   public static FallingBellSpell.QaView qa(LivingEntity caster) {
      FallingBellSpell.Live live = BELLS.get(caster.getUUID());
      if (live == null) {
         return null;
      } else {
         double[] p = live.spot.pos();
         return new FallingBellSpell.QaView(
            p[0], p[1], p[2], live.skyHeight, live.locked, live.spot.sunk(), live.released, live.impacted, live.tolled, live.isStanding(), live.age()
         );
      }
   }

   public static boolean qaResisted(UUID victimId) {
      return QA_RESISTED.contains(victimId);
   }

   public static boolean qaImmune(LivingEntity victim) {
      Long until = IMMUNE_UNTIL.get(victim.getUUID());
      return until != null && until > victim.level().getGameTime();
   }

   private static final class Live implements BanditRockWalls.Barrier {
      final LivingEntity caster;
      final ServerLevel level;
      final long castStart;
      @Nullable
      final RelicCast relicCast;
      final boolean fixed;
      @Nullable
      final Supplier<Vec3> npcAim;
      FallingBellRules.Spot spot;
      double hx;
      double hz;
      float skyHeight;
      boolean released;
      boolean locked;
      boolean impacted;
      boolean tolled;
      boolean barrierActive;
      @Nullable
      Vec3 lastSent;
      long lastTicked = Long.MIN_VALUE;
      final Map<Integer, Vec3> prevProjPos = new HashMap<>();

      Live(
         LivingEntity caster,
         ServerLevel level,
         long castStart,
         @Nullable RelicCast relicCast,
         FallingBellRules.Spot spot,
         double hx,
         double hz,
         float skyHeight
      ) {
         this.caster = caster;
         this.level = level;
         this.castStart = castStart;
         this.relicCast = relicCast;
         this.fixed = HideoutScrollRules.usesScroll(Combat.kitOf(caster), "scroll_falling_bell");
         this.locked = this.fixed;
         this.npcAim = null;
         this.spot = spot;
         this.hx = hx;
         this.hz = hz;
         this.skyHeight = skyHeight;
      }

      int age() {
         return (int)(this.level.getGameTime() - this.castStart);
      }

      Vec3 spotVec() {
         double[] p = this.spot.pos();
         return new Vec3(p[0], p[1], p[2]);
      }

      boolean isStanding() {
         return FallingBellRules.standing(this.age(), FallingBellSpell.TL, this.spot) && this.released && this.impacted;
      }

      @Override
      public LivingEntity owner() {
         return this.caster;
      }

      @Override
      public boolean blocksOwnerSide() {
         return true;
      }

      @Override
      public boolean blocksMelee() {
         return false;
      }

      @Override
      public double contact(Vec3 from, Vec3 to, double radius) {
         return this.isStanding() && this.caster.level() == this.level
            ? FallingBellRules.contactShot(this.spot, new double[]{from.x, from.y, from.z}, new double[]{to.x, to.y, to.z}, radius)
            : Double.POSITIVE_INFINITY;
      }

      @Override
      public boolean absorb(LivingEntity attacker, @Nullable Object impact, float damage) {
         return this.isStanding();
      }

      FallingBellPayload payload(boolean gone) {
         double[] p = this.spot.pos();
         return new FallingBellPayload(
            this.caster.getId(), this.castStart, p[0], p[1], p[2], this.hx, this.hz, this.skyHeight, this.locked, this.spot.sunk(), gone
         );
      }
   }

   public record QaView(
      double x,
      double y,
      double z,
      float skyHeight,
      boolean locked,
      boolean sunk,
      boolean released,
      boolean impacted,
      boolean tolled,
      boolean standing,
      int age
   ) {
   }
}
