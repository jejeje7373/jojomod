package com.blockclover.relic.spell;

import com.blockclover.combat.BanditRockWalls;
import com.blockclover.combat.CloverLotusCombat;
import com.blockclover.combat.Combat;
import com.blockclover.combat.TellPayload;
import com.blockclover.combat.TellShape;
import com.blockclover.combat.Tells;
import com.blockclover.magic.CloverMoveSounds;
import com.blockclover.registry.CloverEntities;
import com.blockclover.relic.EndReason;
import com.blockclover.relic.RelicCast;
import com.blockclover.relic.RelicSpell;
import com.blockclover.relic.net.SteelBulwarkPayload;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

public final class SteelBulwarkSpell implements RelicSpell {
   private static final int BROKEN_IMPACT = 132;
   private static final int BROKEN_TAIL = 30;
   private static final Map<UUID, SteelBulwarkSpell.Live> WALLS = new HashMap<>();
   private static boolean registered;

   @Override
   public String moveId() {
      return "scroll_steel_bulwark";
   }

   @Override
   public void onRegister() {
      register();
   }

   public static void register() {
      if (!registered) {
         registered = true;
         NeoForge.EVENT_BUS.addListener(e -> {
            if (!WALLS.isEmpty()) {
               tickAll();
            }
         });
         NeoForge.EVENT_BUS.addListener(e -> {
            SteelBulwarkSpell.Live live = e.getTarget() instanceof LivingEntity c ? WALLS.get(c.getUUID()) : null;
            if (live != null && live.caster == e.getTarget() && e.getEntity() instanceof ServerPlayer p) {
               PacketDistributor.sendToPlayer(p, live.payload(false), new CustomPacketPayload[0]);
            }
         });
         NeoForge.EVENT_BUS
            .addListener(
               e -> {
                  if (!e.getProjectile().level().isClientSide()
                     && e.getRayTraceResult() instanceof EntityHitResult hit
                     && hit.getEntity() instanceof SteelBulwarkPlate plate
                     && plate.caster() != null
                     && e.getProjectile().getOwner() instanceof LivingEntity shooter
                     && !foe(plate.caster(), shooter)) {
                     e.setCanceled(true);
                  }
               }
            );
         NeoForge.EVENT_BUS.addListener(e -> {
            for (SteelBulwarkSpell.Live live : List.copyOf(WALLS.values())) {
               remove(live, false);
            }
         });
      }
   }

   static boolean foe(LivingEntity caster, LivingEntity body) {
      return body != caster && !CloverLotusCombat.ally(caster, body) && Combat.canHarm(caster, body);
   }

   @Override
   public void lock(RelicCast cast) {
      LivingEntity caster = cast.caster();
      if (caster.level() instanceof ServerLevel level) {
         Vec3 var12 = caster.position();
         Vec3 aim = cast.aimAtLock() != null ? cast.aimAtLock() : ScrollServer.aim(cast, 8.0);
         Vec3 dir = ScrollAreaRules.direction(var12, aim, caster.getYRot());
         double[] feet = new double[]{var12.x, var12.y, var12.z};
         double[] heading = new double[]{dir.x, dir.z};
         SteelBulwarkRules.Wall wall = SteelBulwarkRules.raise(world(level), feet, heading);
         SteelBulwarkSpell.Live old = WALLS.get(caster.getUUID());
         if (old != null) {
            remove(old, true);
         }

         SteelBulwarkSpell.Live live = new SteelBulwarkSpell.Live(caster, level, cast.start(), feet, heading, wall);
         WALLS.put(caster.getUUID(), live);
         send(live, false);
      }
   }

   @Override
   public void release(RelicCast cast) {
      SteelBulwarkSpell.Live live = WALLS.get(cast.caster().getUUID());
      if (live == null || live.castStart != cast.start()) {
         this.lock(cast);
         live = WALLS.get(cast.caster().getUUID());
         if (live == null) {
            return;
         }
      }

      live.released = true;
      BanditRockWalls.add(live);
   }

   @Override
   public void end(RelicCast cast, EndReason reason) {
      SteelBulwarkSpell.Live live = WALLS.get(cast.caster().getUUID());
      if (live != null && live.castStart == cast.start() && (!live.released || reason == EndReason.CASTER_GONE)) {
         remove(live, true);
      }
   }

   private static void tickAll() {
      for (SteelBulwarkSpell.Live live : List.copyOf(WALLS.values())) {
         LivingEntity c = live.caster;
         if (c.isRemoved() || !c.isAlive() || c.level() != live.level) {
            remove(live, true);
         } else if (live.released) {
            step(live);
         }
      }
   }

   private static void step(SteelBulwarkSpell.Live live) {
      int t = live.tick();
      SteelBulwarkRules.Wall wall = live.wall;
      long now = live.level.getGameTime();
      live.blocked.values().removeIf(at -> at < now);

      for (SteelBulwarkRules.Plate p : wall.plates) {
         boolean up = SteelBulwarkRules.plateState(wall, p.i(), t) == SteelBulwarkRules.State.STANDING;
         SteelBulwarkPlate body = live.bodies[p.i()];
         if (up && body == null) {
            live.bodies[p.i()] = spawn(live, p);
         } else if (!up && body != null) {
            body.discard();
            live.bodies[p.i()] = null;
         }
      }

      sounds(live, t);
      if (t == 166 && wall.brokenAt == null) {
         warn(live);
      }

      if (wall.brokenAt == null && t >= SteelBulwarkRules.land(4) && t <= 196) {
         topple(live, t);
      }

      if (wall.brokenAt != null ? t > wall.brokenAt + 30 : t > 196) {
         remove(live, false);
      }
   }

   private static SteelBulwarkPlate spawn(SteelBulwarkSpell.Live live, SteelBulwarkRules.Plate p) {
      SteelBulwarkPlate body = new SteelBulwarkPlate(CloverEntities.STEEL_BULWARK_PLATE.get(), live.level);
      double halfX = 0.53125 * Math.abs(p.along()[0]) + 0.1875 * Math.abs(p.out()[0]);
      double halfZ = 0.53125 * Math.abs(p.along()[1]) + 0.1875 * Math.abs(p.out()[1]);
      body.configure(live.caster, 2.0 * Math.max(halfX, halfZ), p.height());
      body.snapTo(p.at()[0], p.y(), p.at()[1], 0.0F, 0.0F);
      live.level.addFreshEntity(body);
      return body;
   }

   private static void sounds(SteelBulwarkSpell.Live live, int t) {
      int from = live.sounded;
      live.sounded = t;
      if (t > from) {
         Vec3 at = live.middle();
         Integer broke = live.wall.brokenAt;
         int last = broke == null ? t : Math.min(t, broke - 1);
         if (last > from) {
            CloverMoveSounds.timedAt(live.caster, "scroll_steel_bulwark", at, from, last, s -> !s.endsWith("_struck"));
         }

         if (broke != null) {
            int shift = broke - 132;
            CloverMoveSounds.timedAt(live.caster, "scroll_steel_bulwark_broken", at, Math.max(from, broke - 1) - shift, t - shift, s -> !s.endsWith("_struck"));
         }
      }
   }

   private static void warn(SteelBulwarkSpell.Live live) {
      List<SteelBulwarkRules.Strip> band = SteelBulwarkRules.bandOf(live.wall);
      if (!band.isEmpty()) {
         SteelBulwarkRules.Strip a = band.getFirst();
         SteelBulwarkRules.Strip b = band.getLast();
         double mid = 1.6875;
         Vec3 from = new Vec3(a.at()[0] + a.out()[0] * mid, a.y(), a.at()[1] + a.out()[1] * mid);
         Vec3 to = new Vec3(b.at()[0] + b.out()[0] * mid, b.y(), b.at()[1] + b.out()[1] * mid);
         TellShape shape = from.distanceTo(to) < 0.001 ? TellShape.circle(from, 1.5) : TellShape.line(from, to, 1.5);
         Tells.show(
            live.caster, shape, SteelBulwarkRules.land(4) - 166, "scroll_steel_bulwark", new TellPayload.Authored("scroll_steel_bulwark", live.castStart)
         );
      }
   }

   private static void topple(SteelBulwarkSpell.Live live, int t) {
      boolean lands = false;

      for (SteelBulwarkRules.Plate p : live.wall.plates) {
         lands |= SteelBulwarkRules.land(p.i()) == t;
      }

      if (lands) {
         LivingEntity caster = live.caster;
         Map<UUID, LivingEntity> byId = new HashMap<>();
         List<SteelBulwarkRules.Target> targets = new ArrayList<>();

         for (LivingEntity e : ScrollServer.near(caster, live.band)) {
            byId.put(e.getUUID(), e);
            targets.add(new SteelBulwarkRules.Target(e.getUUID(), new double[]{e.getX(), e.getY(), e.getZ()}, Math.max(0.3, (double)(e.getBbWidth() / 2.0F))));
         }

         for (SteelBulwarkRules.Hit hit : SteelBulwarkRules.toppleHits(live.wall, t, targets, q -> !foe(caster, byId.get((UUID)q.id())))) {
            SteelBulwarkRules.Plate p = live.wall.plate(hit.plate());
            Vec3 from = p == null ? live.middle() : new Vec3(p.at()[0], p.y(), p.at()[1]);
            ScrollServer.hit(caster, byId.get((UUID)hit.id()), "scroll_steel_bulwark", hit.damage(), from, true);
         }
      }
   }

   private static void blow(SteelBulwarkSpell.Live live, LivingEntity attacker, float amount) {
      SteelBulwarkRules.Struck r = SteelBulwarkRules.strike(live.wall, live.tick(), amount, !foe(live.caster, attacker));
      if (!(r.absorbed() <= 0.0)) {
         CloverMoveSounds.cueAt(live.caster, "scroll_steel_bulwark", "road/steel_bulwark_struck", live.middle());
         if (r.broke()) {
            for (int i = 0; i < 9; i++) {
               if (live.bodies[i] != null) {
                  live.bodies[i].discard();
               }

               live.bodies[i] = null;
            }

            BanditRockWalls.remove(live);
            Tells.drop(live.caster);
         }

         send(live, false);
      }
   }

   static boolean blow(SteelBulwarkPlate body, DamageSource source, float amount) {
      SteelBulwarkSpell.Live live = ownerOf(body);
      if (live != null && source.getEntity() instanceof LivingEntity attacker) {
         blow(live, attacker, amount);
         return foe(live.caster, attacker);
      } else {
         return false;
      }
   }

   static boolean owns(SteelBulwarkPlate body) {
      return ownerOf(body) != null;
   }

   @Nullable
   private static SteelBulwarkSpell.Live ownerOf(SteelBulwarkPlate body) {
      for (SteelBulwarkSpell.Live live : WALLS.values()) {
         for (SteelBulwarkPlate b : live.bodies) {
            if (b == body) {
               return live;
            }
         }
      }

      return null;
   }

   private static void send(SteelBulwarkSpell.Live live, boolean gone) {
      PacketDistributor.sendToPlayersTrackingEntityAndSelf(live.caster, live.payload(gone), new CustomPacketPayload[0]);
   }

   private static void remove(SteelBulwarkSpell.Live live, boolean tellClients) {
      WALLS.remove(live.caster.getUUID(), live);
      BanditRockWalls.remove(live);

      for (int i = 0; i < 9; i++) {
         if (live.bodies[i] != null) {
            live.bodies[i].discard();
         }

         live.bodies[i] = null;
      }

      if (tellClients) {
         if (live.wall.brokenAt == null && live.tick() >= 166 && live.tick() <= 196) {
            Tells.drop(live.caster);
         }

         if (!live.caster.isRemoved()) {
            send(live, true);
         }
      }
   }

   public static void dropFor(Collection<UUID> members) {
      for (UUID id : members) {
         SteelBulwarkSpell.Live live = WALLS.get(id);
         if (live != null) {
            remove(live, true);
         }
      }
   }

   private static SteelBulwarkRules.World world(final ServerLevel level) {
      return new SteelBulwarkRules.World() {
         @Override
         public boolean solid(int bx, int by, int bz) {
            BlockPos pos = new BlockPos(bx, by, bz);
            return level.isLoaded(pos) && !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
         }

         @Override
         public boolean water(int bx, int by, int bz) {
            BlockPos pos = new BlockPos(bx, by, bz);
            return level.isLoaded(pos) && level.getFluidState(pos).is(FluidTags.WATER);
         }
      };
   }

   @Nullable
   public static SteelBulwarkSpell.QaView qa(LivingEntity caster) {
      SteelBulwarkSpell.Live live = WALLS.get(caster.getUUID());
      if (live == null) {
         return null;
      } else {
         int standing = 0;

         for (SteelBulwarkPlate b : live.bodies) {
            if (b != null && !b.isRemoved()) {
               standing++;
            }
         }

         return new SteelBulwarkSpell.QaView(
            live.wall.health, live.wall.brokenAt == null ? -1 : live.wall.brokenAt, live.wall.plates.size(), standing, live.castStart, live.released
         );
      }
   }

   @Nullable
   public static Entity qaPlate(LivingEntity caster, int i) {
      SteelBulwarkSpell.Live live = WALLS.get(caster.getUUID());
      return live == null ? null : live.bodies[i];
   }

   private static final class Live implements BanditRockWalls.Barrier {
      final LivingEntity caster;
      final ServerLevel level;
      final long castStart;
      final double[] feet;
      final double[] heading;
      final SteelBulwarkRules.Wall wall;
      final SteelBulwarkPlate[] bodies = new SteelBulwarkPlate[9];
      final Map<Object, Long> blocked = new HashMap<>();
      final AABB band;
      boolean released;
      int sounded = 20;

      Live(LivingEntity caster, ServerLevel level, long castStart, double[] feet, double[] heading, SteelBulwarkRules.Wall wall) {
         this.caster = caster;
         this.level = level;
         this.castStart = castStart;
         this.feet = feet;
         this.heading = heading;
         this.wall = wall;
         AABB box = new AABB(feet[0], feet[1], feet[2], feet[0], feet[1], feet[2]);

         for (SteelBulwarkRules.Plate p : wall.plates) {
            double reach = 4.25;
            box = box.minmax(new AABB(p.at()[0] - reach, p.y() - 1.5 - 2.0, p.at()[1] - reach, p.at()[0] + reach, p.y() + 3.0, p.at()[1] + reach));
         }

         this.band = box;
      }

      int tick() {
         return (int)(this.level.getGameTime() - this.castStart);
      }

      Vec3 middle() {
         SteelBulwarkRules.Plate p = this.wall.plate(4);
         double[] at = p != null ? p.at() : new double[]{this.feet[0] + this.heading[0] * 3.0, this.feet[2] + this.heading[1] * 3.0};
         return new Vec3(at[0], p != null ? p.y() + 1 : this.feet[1] + 1.0, at[1]);
      }

      @Override
      public LivingEntity owner() {
         return this.caster;
      }

      @Override
      public double contact(Vec3 from, Vec3 to, double radius) {
         if (this.released && this.caster.level() == this.level) {
            SteelBulwarkRules.Block b = SteelBulwarkRules.blocks(
               this.wall, this.tick(), new double[]{from.x, from.y, from.z}, new double[]{to.x, to.y, to.z}, radius
            );
            return b == null ? Double.POSITIVE_INFINITY : b.t();
         } else {
            return Double.POSITIVE_INFINITY;
         }
      }

      @Override
      public boolean absorb(LivingEntity attacker, @Nullable Object impact, float damage) {
         long now = this.level.getGameTime();
         if (impact != null && this.blocked.getOrDefault(impact, -1L) == now) {
            return true;
         } else {
            if (impact != null) {
               this.blocked.put(impact, now);
            }

            SteelBulwarkSpell.blow(this, attacker, damage);
            return true;
         }
      }

      SteelBulwarkPayload payload(boolean gone) {
         List<Float> ys = new ArrayList<>(9);

         for (int i = 0; i < 9; i++) {
            SteelBulwarkRules.Plate p = this.wall.plate(i);
            ys.add(p == null ? Float.NaN : p.y());
         }

         return new SteelBulwarkPayload(
            this.caster.getId(),
            this.castStart,
            this.feet[0],
            this.feet[1],
            this.feet[2],
            this.heading[0],
            this.heading[1],
            ys,
            (int)Math.ceil(this.wall.health),
            this.wall.brokenAt == null ? -1 : this.wall.brokenAt,
            gone
         );
      }
   }

   public record QaView(double health, int brokenAt, int plates, int standing, long castStart, boolean released) {
   }
}
