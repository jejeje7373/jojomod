package com.blockclover.relic.spell;

import com.blockclover.aim.CloverAimMath;
import com.blockclover.aim.SpellClip;
import com.blockclover.combat.CloverDefaultDodge;
import com.blockclover.combat.CloverLotusCombat;
import com.blockclover.combat.Combat;
import com.blockclover.combat.TellShape;
import com.blockclover.combat.Tells;
import com.blockclover.relic.EndReason;
import com.blockclover.relic.RelicCast;
import com.blockclover.relic.RelicSpell;
import com.blockclover.relic.RelicSwitch;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.Map.Entry;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class GlacierBreathSpell implements RelicSpell {
   public static final String MOVE = "scroll_glacier_breath";
   private static final int WARN_START = 12;
   @Nullable
   private static volatile GlacierBreathRules.Params cachedParams;
   private static final Map<UUID, GlacierBreathSpell.State> CASTS = new HashMap<>();

   public GlacierBreathSpell() {
      ScrollServer.attach(this);
   }

   public static GlacierBreathRules.Params params() {
      GlacierBreathRules.Params p = cachedParams;
      if (p == null) {
         cachedParams = p = ScrollParamLoader.load("scroll_glacier_breath", GlacierBreathRules.Params.CODEC);
      }

      return p;
   }

   @Override
   public String moveId() {
      return "scroll_glacier_breath";
   }

   @Override
   public void onRegister() {
      ScrollServer.register();
   }

   @Override
   public void start(RelicCast cast) {
      LivingEntity caster = cast.caster();
      if (caster.level() instanceof ServerLevel level && RelicSwitch.on(level.getServer())) {
         CASTS.put(caster.getUUID(), new GlacierBreathSpell.State(level, caster, cast.start(), params()));
      }
   }

   @Override
   public void release(RelicCast cast) {
      LivingEntity caster = cast.caster();
      if (caster.level() instanceof ServerLevel level && RelicSwitch.on(level.getServer())) {
         GlacierBreathSpell.State s = CASTS.get(caster.getUUID());
         if (s == null || s.castStart != cast.start()) {
            s = new GlacierBreathSpell.State(level, caster, cast.start(), params());
            CASTS.put(caster.getUUID(), s);
         }

         s.released = true;
         s.releaseTick = level.getGameTime();
         GlacierBreathRules.Heading init = headingToward(caster, ScrollServer.aim(cast, s.params.reach()), s.params);
         s.rulesState = new GlacierBreathRules.CastState(init, Map.of());
         stepChannel(cast, level, s);
      }
   }

   @Override
   public void tick(RelicCast cast, int age) {
      LivingEntity caster = cast.caster();
      GlacierBreathSpell.State s = CASTS.get(caster.getUUID());
      if (s != null && s.castStart == cast.start()) {
         if (!(caster.level() instanceof ServerLevel level && level == s.level && caster.isAlive() && !caster.isRemoved() && RelicSwitch.on(level.getServer()))
            )
          {
            CASTS.remove(caster.getUUID(), s);
            Tells.drop(caster);
         } else if (!s.released) {
            if (age >= 12 && age < s.params.windupTicks()) {
               GlacierBreathRules.Heading aimHeading = headingToward(caster, ScrollServer.aim(cast, s.params.reach()), s.params);
               TellShape cone = TellShape.cone(caster.position(), (float)aimHeading.yaw(), s.params.reach(), s.params.halfAngleDeg());
               Tells.follow(caster, cone, s.castStart + 12L, s.params.windupTicks() - 12, s.castStart + s.params.windupTicks());
            }
         } else {
            stepChannel(cast, level, s);
         }
      }
   }

   @Override
   public void end(RelicCast cast, EndReason reason) {
      UUID id = cast.caster().getUUID();
      GlacierBreathSpell.State s = CASTS.remove(id);
      if (s != null && reason != EndReason.FINISHED) {
         Tells.drop(cast.caster());
      }

      if (reason == EndReason.CASTER_GONE) {
         ScrollControlServer.dropIds(Set.of(id));
      }
   }

   void dropIds(Set<UUID> drop) {
      for (UUID id : drop) {
         GlacierBreathSpell.State s = CASTS.remove(id);
         if (s != null) {
            Tells.drop(s.caster);
         }
      }
   }

   void clearAll() {
      CASTS.clear();
   }

   private static void stepChannel(RelicCast cast, ServerLevel level, GlacierBreathSpell.State s) {
      long now = level.getGameTime();
      if (now != s.lastStepTick && s.rulesState != null) {
         s.lastStepTick = now;
         int channelTick = (int)(now - s.releaseTick);
         GlacierBreathRules.Params p = s.params;
         if (channelTick >= 0 && channelTick < p.channelTicks()) {
            LivingEntity caster = s.caster;
            GlacierBreathRules.Heading look = headingToward(caster, ScrollServer.aim(cast, p.reach()), p);
            GlacierBreathRules.Body casterBody = new GlacierBreathRules.Body(
               caster.getUUID().toString(), new double[]{caster.getX(), caster.getY(), caster.getZ()}, caster.getBbHeight()
            );
            List<LivingEntity> nearby = ScrollServer.near(caster, caster.position(), p.reach() + 2.5, 4.0, p.reach() + 3.0);
            Map<String, LivingEntity> byId = new HashMap<>(nearby.size() + s.seenTargets.size());
            List<GlacierBreathRules.Body> targets = new ArrayList<>(nearby.size());
            Set<String> dodging = new HashSet<>();

            for (LivingEntity e : nearby) {
               String key = e.getUUID().toString();
               byId.put(key, e);
               s.seenTargets.put(e.getUUID(), e);
               targets.add(new GlacierBreathRules.Body(key, new double[]{e.getX(), e.getY(), e.getZ()}, e.getBbHeight()));
               if (CloverDefaultDodge.isDodgingAny(e, now)) {
                  dodging.add(key);
               }
            }

            for (LivingEntity prev : List.copyOf(s.seenTargets.values())) {
               String key = prev.getUUID().toString();
               if (!byId.containsKey(key) && prev.isAlive() && !prev.isRemoved() && prev.level() == level) {
                  byId.put(key, prev);
                  targets.add(new GlacierBreathRules.Body(key, new double[]{prev.getX(), prev.getY(), prev.getZ()}, prev.getBbHeight()));
               }
            }

            GlacierBreathRules.World world = new GlacierBreathRules.World(
               (a, b) -> !SpellClip.clear(level, new Vec3(a[0], a[1], a[2]), new Vec3(b[0], b[1], b[2]), caster), body -> {
                  LivingEntity target = byId.get(body.id());
                  return target == null || CloverLotusCombat.ally(caster, target) || !Combat.canHarm(caster, target);
               }, (bx, bz) -> waterSurfaceY(level, bx, bz, caster.getY())
            );
            GlacierBreathRules.ChannelResult result = GlacierBreathRules.channelTick(s.rulesState, casterBody, look, targets, channelTick, world, dodging, p);
            s.rulesState = result.cast();
            GlacierBreathRules.Heading heading = s.rulesState.heading();
            TellShape liveCone = TellShape.cone(caster.position(), (float)heading.yaw(), p.reach(), p.halfAngleDeg());
            Tells.follow(caster, liveCone, s.releaseTick, p.channelTicks(), s.releaseTick + p.channelTicks());

            for (Entry<String, GlacierBreathRules.TargetState> entry : s.rulesState.states().entrySet()) {
               LivingEntity victim = byId.get(entry.getKey());
               if (victim != null && !CloverLotusCombat.ally(caster, victim) && Combat.canHarm(caster, victim)) {
                  ScrollControlServer.updateGlacierSlow(caster, victim, entry.getValue().slow(), p.slowDecayPerTick());
               }
            }

            double[] mouthArr = GlacierBreathRules.mouthOf(casterBody, p);
            Vec3 mouthVec = new Vec3(mouthArr[0], mouthArr[1], mouthArr[2]);
            boolean lastTick = channelTick + p.damageEveryTicks() >= p.channelTicks();

            for (GlacierBreathRules.CastEvent ce : result.events()) {
               LivingEntity victim = byId.get(ce.id());
               if (victim != null && victim.isAlive()) {
                  if (ce.event().type() == GlacierBreathRules.EventType.DAMAGE) {
                     ScrollServer.hit(caster, victim, "scroll_glacier_breath", ce.event().amount(), mouthVec, lastTick);
                  } else if (ce.event().type() == GlacierBreathRules.EventType.FREEZE) {
                     ScrollControlServer.applyFreeze(caster, victim, p.freezeTicks());
                  }
               }
            }

            if ((channelTick & 1) == 0) {
               for (GlacierBreathRules.FrostCell cell : GlacierBreathRules.frostCells(mouthArr, heading, world.surfaceAt(), p)) {
                  Vec3 cellTop = new Vec3(cell.x() + 0.5, cell.y() + 0.1, cell.z() + 0.5);
                  if (SpellClip.clear(level, mouthVec, cellTop, caster)) {
                     BlockPos waterPos = new BlockPos(cell.x(), (int)Math.floor(cell.y() - 0.1), cell.z());
                     ScrollControlServer.frostWater(level, waterPos, caster.getUUID(), p.frostWaterTicks());
                  }
               }
            }
         } else {
            if (channelTick >= p.channelTicks()) {
               CASTS.remove(s.caster.getUUID(), s);
            }
         }
      }
   }

   private static GlacierBreathRules.Heading headingToward(LivingEntity caster, Vec3 aim, GlacierBreathRules.Params p) {
      Vec3 mouth = new Vec3(caster.getX(), caster.getY() + p.mouthHeight(), caster.getZ());
      Vec3 delta = aim.subtract(mouth);
      if (delta.lengthSqr() < 1.0E-6) {
         return new GlacierBreathRules.Heading(GlacierBreathRules.wrapDeg(caster.getYHeadRot()), Math.clamp((double)caster.getXRot(), -90.0, 90.0));
      } else {
         float[] rot = CloverAimMath.rotation(delta);
         return new GlacierBreathRules.Heading(GlacierBreathRules.wrapDeg(rot[0]), Math.clamp((double)rot[1], -90.0, 90.0));
      }
   }

   @Nullable
   static Double waterSurfaceY(ServerLevel level, int bx, int bz, double refY) {
      int baseY = (int)Math.floor(refY);
      BlockPos probe = new BlockPos(bx, baseY, bz);
      if (!level.hasChunkAt(probe)) {
         return null;
      } else {
         for (int dy = 4; dy >= -4; dy--) {
            BlockPos pos = new BlockPos(bx, baseY + dy, bz);
            BlockState bs = level.getBlockState(pos);
            if (bs.getFluidState().is(FluidTags.WATER)) {
               BlockState above = level.getBlockState(pos.above());
               if (!above.getFluidState().is(FluidTags.WATER) && !above.isCollisionShapeFullBlock(level, pos.above())) {
                  return (double)(pos.getY() + 1);
               }
            }
         }

         return null;
      }
   }

   public static boolean qaActive(UUID casterId) {
      return CASTS.containsKey(casterId);
   }

   private static final class State {
      final ServerLevel level;
      final LivingEntity caster;
      final long castStart;
      final GlacierBreathRules.Params params;
      boolean released;
      long releaseTick = Long.MIN_VALUE;
      long lastStepTick = Long.MIN_VALUE;
      @Nullable
      GlacierBreathRules.CastState rulesState;
      final Map<UUID, LivingEntity> seenTargets = new HashMap<>();

      State(ServerLevel level, LivingEntity caster, long castStart, GlacierBreathRules.Params params) {
         this.level = level;
         this.caster = caster;
         this.castStart = castStart;
         this.params = params;
      }
   }
}
