package com.blockclover.relic.spell;

import com.blockclover.combat.Binds;
import com.blockclover.combat.HitStun;
import com.blockclover.encounter.SoftWalls;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverMoveSounds;
import com.blockclover.relic.EndReason;
import com.blockclover.relic.RelicCast;
import com.blockclover.relic.RelicSpell;
import com.blockclover.relic.RelicSwitch;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

public final class SkywardGaleSpell implements RelicSpell {
   private static final double HALF_W = 0.29;
   private static final double SCAN_TOP = 12.5;
   private static final double SLICE = 0.25;
   private static final double SOFT_WALL_PAD = 0.35;
   private static final double SOFT_WALL_EXTRA_Y = 12.0;
   private static boolean registered;
   private static final Map<UUID, SkywardGaleSpell.Live> FLIGHTS = new HashMap<>();

   @Override
   public String moveId() {
      return "scroll_skyward_gale";
   }

   @Override
   public void onRegister() {
      register();
   }

   public static void register() {
      if (!registered) {
         registered = true;
         NeoForge.EVENT_BUS.addListener(e -> {
            if (!FLIGHTS.isEmpty()) {
               tickAll();
            }
         });
         NeoForge.EVENT_BUS.addListener(e -> {
            if (!e.getEntity().level().isClientSide() && e.getSource().is(DamageTypes.FALL) && isFallImmune(e.getEntity())) {
               e.setCanceled(true);
               e.getEntity().resetFallDistance();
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
      return caster.level() instanceof ServerLevel level && RelicSwitch.on(level.getServer()) ? SkywardGaleRules.canStart(clearance(level, caster)) : false;
   }

   @Override
   public boolean canRelease(RelicCast cast) {
      return this.canStart(cast.caster());
   }

   @Override
   public void release(RelicCast cast) {
      LivingEntity caster = cast.caster();
      if (caster.level() instanceof ServerLevel level && RelicSwitch.on(level.getServer())) {
         double rise = SkywardGaleRules.launchRise(clearance(level, caster));
         if (!(rise < 1.5)) {
            drop(caster.getUUID());
            Vec3 pos = caster.position();
            SkywardGaleRules.State state = SkywardGaleRules.begin(new double[]{pos.x, pos.y, pos.z}, caster.getYRot(), rise);
            SkywardGaleSpell.Live live = new SkywardGaleSpell.Live(caster, level, cast.start(), state);
            caster.setNoGravity(true);
            caster.setDeltaMovement(Vec3.ZERO);
            caster.resetFallDistance();
            FLIGHTS.put(caster.getUUID(), live);
         }
      }
   }

   @Override
   public void end(RelicCast cast, EndReason reason) {
      if (reason == EndReason.CASTER_GONE) {
         drop(cast.caster().getUUID());
      }
   }

   private static void tickAll() {
      for (SkywardGaleSpell.Live live : List.copyOf(FLIGHTS.values())) {
         LivingEntity c = live.caster;
         if (!RelicSwitch.on(live.level.getServer()) || c.isRemoved() || !c.isAlive() || c.level() != live.level) {
            drop(live);
         } else if (live.state.phase() != SkywardGaleRules.Phase.DONE) {
            stepFlight(live);
         } else {
            stepGrace(live);
         }
      }
   }

   private static void stepFlight(SkywardGaleSpell.Live live) {
      LivingEntity c = live.caster;
      String interrupt = interruptReason(live);
      double yaw = targetYaw(c);
      boolean brake = c instanceof ServerPlayer sp && (sp.getLastClientInput().backward() || sp.getLastClientInput().shift());
      Vec3 from = new Vec3(live.state.pos()[0], live.state.pos()[1], live.state.pos()[2]);
      SkywardGaleRules.World world = world(live.level, c, from);
      SkywardGaleRules.StepResult res = SkywardGaleRules.step(live.state, new SkywardGaleRules.Input(yaw, brake, interrupt), world);
      live.state = res.state();
      live.ticksSinceRelease++;
      Vec3 next = new Vec3(live.state.pos()[0], live.state.pos()[1], live.state.pos()[2]);
      moveAuthoritative(c, next);
      c.resetFallDistance();
      if (live.state.phase() == SkywardGaleRules.Phase.DONE) {
         c.setNoGravity(live.hadNoGravity);
         if ("landed".equals(res.event())) {
            CloverMoveSounds.cueAt(c, "scroll_skyward_gale", "road/scroll_gale_land", next);
         }
      }
   }

   private static void stepGrace(SkywardGaleSpell.Live live) {
      LivingEntity c = live.caster;
      live.ticksSinceRelease++;
      c.resetFallDistance();
      if (live.ticksSinceRelease > live.state.endedAt() + 1 && (c.onGround() || c.isInWater())) {
         live.touchedGroundSinceEnd = true;
      }

      if (!SkywardGaleRules.fallImmune(live.state, live.ticksSinceRelease, live.touchedGroundSinceEnd)) {
         FLIGHTS.remove(c.getUUID(), live);
      }
   }

   @Nullable
   private static String interruptReason(SkywardGaleSpell.Live live) {
      LivingEntity c = live.caster;
      if (!HitStun.isStunned(c) && !Binds.isBound(c)) {
         CloverCastService.Running running = CloverCastService.casting(c);
         return running == null || running.startTick() == live.castStart && "scroll_skyward_gale".equals(running.moveId()) ? null : "cast";
      } else {
         return "stun";
      }
   }

   private static double targetYaw(LivingEntity c) {
      if (c instanceof Mob mob && mob.getTarget() != null && mob.getTarget().isAlive()) {
         Vec3 d = mob.getTarget().position().subtract(mob.position());
         if (d.horizontalDistanceSqr() > 1.0E-4) {
            return Math.toDegrees(Math.atan2(-d.x, d.z));
         }
      }

      return c.getYRot();
   }

   private static void moveAuthoritative(LivingEntity e, Vec3 p) {
      if (p.isFinite()) {
         if (e instanceof ServerPlayer sp) {
            sp.connection.teleport(new PositionMoveRotation(p, Vec3.ZERO, 0.0F, 0.0F), Set.of(Relative.Y_ROT, Relative.X_ROT));
         } else {
            e.setPos(p);
         }

         e.setDeltaMovement(Vec3.ZERO);
      }
   }

   public static double clearance(ServerLevel level, LivingEntity caster) {
      Vec3 pos = caster.position();
      if (!level.hasChunkAt(BlockPos.containing(pos.x, pos.y, pos.z))) {
         return 0.0;
      } else {
         AABB body = new AABB(pos.x - 0.29, pos.y + 0.05, pos.z - 0.29, pos.x + 0.29, pos.y + 1.8 - 0.02, pos.z + 0.29);
         if (level.getBlockCollisions(caster, body).iterator().hasNext()) {
            return 0.0;
         } else {
            double lowest = Double.POSITIVE_INFINITY;

            for (double h = 1.8; h <= 12.5; h += 0.25) {
               double yLo = pos.y + h - 0.25;
               double yHi = pos.y + h;
               AABB slice = new AABB(pos.x - 0.29, yLo, pos.z - 0.29, pos.x + 0.29, yHi, pos.z + 0.29);

               for (VoxelShape shape : level.getBlockCollisions(caster, slice)) {
                  if (!shape.isEmpty()) {
                     for (AABB b : shape.toAabbs()) {
                        if (b.intersects(slice) && b.minY >= pos.y + 0.05 && b.minY < lowest) {
                           lowest = b.minY;
                        }
                     }
                  }
               }

               if (Double.isFinite(lowest)) {
                  return Math.max(0.0, lowest - pos.y);
               }
            }

            return Double.POSITIVE_INFINITY;
         }
      }
   }

   private static SkywardGaleRules.World world(final ServerLevel level, final LivingEntity caster, final Vec3 from) {
      return new SkywardGaleRules.World() {
         @Override
         public boolean free(double x, double y, double z) {
            if (!level.hasChunkAt(BlockPos.containing(x, y, z))) {
               return false;
            } else if (caster instanceof ServerPlayer sp && SoftWalls.blocksStep(sp, from, new Vec3(x, y, z), 0.35, 12.0)) {
               return false;
            } else {
               AABB box = new AABB(x - 0.29, y + 0.01, z - 0.29, x + 0.29, y + 1.8 - 0.01, z + 0.29);
               return !level.getBlockCollisions(caster, box).iterator().hasNext();
            }
         }

         @Override
         public boolean loaded(double x, double z) {
            return level.hasChunkAt(BlockPos.containing(x, from.y, z));
         }

         @Override
         public boolean wet(double x, double y, double z) {
            BlockPos bp = BlockPos.containing(x, y + 0.1, z);
            return level.hasChunkAt(bp) && !level.getFluidState(bp).isEmpty();
         }
      };
   }

   public static boolean isFlying(LivingEntity caster) {
      SkywardGaleSpell.Live live = FLIGHTS.get(caster.getUUID());
      return live != null && live.state.phase() != SkywardGaleRules.Phase.DONE;
   }

   public static boolean isFallImmune(LivingEntity caster) {
      SkywardGaleSpell.Live live = FLIGHTS.get(caster.getUUID());
      return live != null && SkywardGaleRules.fallImmune(live.state, live.ticksSinceRelease, live.touchedGroundSinceEnd);
   }

   public static void drop(UUID casterId) {
      SkywardGaleSpell.Live live = FLIGHTS.get(casterId);
      if (live != null) {
         drop(live);
      }
   }

   private static void drop(SkywardGaleSpell.Live live) {
      FLIGHTS.remove(live.caster.getUUID(), live);
      if (live.state.phase() != SkywardGaleRules.Phase.DONE && !live.caster.isRemoved()) {
         live.caster.setNoGravity(live.hadNoGravity);
      }
   }

   public static void dropFor(Collection<UUID> members) {
      for (UUID id : members) {
         drop(id);
      }
   }

   static void clearAll() {
      for (SkywardGaleSpell.Live live : List.copyOf(FLIGHTS.values())) {
         drop(live);
      }

      FLIGHTS.clear();
   }

   @Nullable
   public static SkywardGaleSpell.QaView qa(LivingEntity caster) {
      SkywardGaleSpell.Live live = FLIGHTS.get(caster.getUUID());
      return live == null
         ? null
         : new SkywardGaleSpell.QaView(
            live.state.phase(),
            live.state.age(),
            live.state.glide(),
            live.state.rise(),
            live.state.reason(),
            SkywardGaleRules.fallImmune(live.state, live.ticksSinceRelease, live.touchedGroundSinceEnd),
            live.touchedGroundSinceEnd
         );
   }

   private static final class Live {
      final LivingEntity caster;
      final ServerLevel level;
      final long castStart;
      final boolean hadNoGravity;
      SkywardGaleRules.State state;
      int ticksSinceRelease;
      boolean touchedGroundSinceEnd;

      Live(LivingEntity caster, ServerLevel level, long castStart, SkywardGaleRules.State state) {
         this.caster = caster;
         this.level = level;
         this.castStart = castStart;
         this.hadNoGravity = caster.isNoGravity();
         this.state = state;
      }
   }

   public record QaView(SkywardGaleRules.Phase phase, int age, int glide, double rise, @Nullable String reason, boolean fallImmune, boolean touchedGround) {
   }
}
