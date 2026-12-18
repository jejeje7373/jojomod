package com.blockclover.relic.spell;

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
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class RequiemOfEchoesSpell implements RelicSpell {
   public static final String MOVE = "scroll_requiem_of_echoes";
   private static final double PLANT_DRIFT = 0.35;
   @Nullable
   private static volatile RequiemOfEchoesRules.Params cachedParams;
   private static final Map<UUID, RequiemOfEchoesSpell.State> CASTS = new HashMap<>();
   private static final List<RequiemOfEchoesSpell.State> IN_FLIGHT = new ArrayList<>();

   public RequiemOfEchoesSpell() {
      ScrollServer.attach(this);
   }

   public static RequiemOfEchoesRules.Params params() {
      RequiemOfEchoesRules.Params p = cachedParams;
      if (p == null) {
         cachedParams = p = ScrollParamLoader.load("scroll_requiem_of_echoes", RequiemOfEchoesRules.Params.CODEC);
      }

      return p;
   }

   @Override
   public String moveId() {
      return "scroll_requiem_of_echoes";
   }

   @Override
   public void onRegister() {
      ScrollServer.register();
   }

   @Override
   public void start(RelicCast cast) {
      LivingEntity caster = cast.caster();
      if (caster.level() instanceof ServerLevel level && RelicSwitch.on(level.getServer())) {
         CASTS.put(caster.getUUID(), new RequiemOfEchoesSpell.State(level, caster, cast.start(), params()));
      }
   }

   @Override
   public void tick(RelicCast cast, int age) {
      LivingEntity caster = cast.caster();
      RequiemOfEchoesSpell.State s = CASTS.get(caster.getUUID());
      if (s != null && s.castStart == cast.start()) {
         if (caster.level() instanceof ServerLevel level && level == s.level && caster.isAlive() && !caster.isRemoved() && RelicSwitch.on(level.getServer())) {
            stepState(s, age);
         } else {
            CASTS.remove(caster.getUUID(), s);
            Tells.drop(caster);
         }
      }
   }

   @Override
   public void end(RelicCast cast, EndReason reason) {
      UUID id = cast.caster().getUUID();
      RequiemOfEchoesSpell.State s = CASTS.remove(id);
      if (s != null) {
         if (reason == EndReason.CASTER_GONE) {
            Tells.drop(cast.caster());
            IN_FLIGHT.removeIf(st -> st.caster.getUUID().equals(id));
            ScrollControlServer.dropIds(Set.of(id));
         } else {
            if (reason != EndReason.FINISHED) {
               int age = (int)Math.max(0L, s.level.getGameTime() - s.castStart);
               RequiemOfEchoesRules.cancelCast(s.rulesState, age, s.params);
               Tells.drop(cast.caster());
               if (!s.rulesState.live.isEmpty() && age < s.lastRingEnd) {
                  s.detached = true;
                  IN_FLIGHT.add(s);
               }
            }
         }
      }
   }

   void tickDetached(MinecraftServer server) {
      if (!IN_FLIGHT.isEmpty()) {
         Iterator<RequiemOfEchoesSpell.State> it = IN_FLIGHT.iterator();

         while (it.hasNext()) {
            RequiemOfEchoesSpell.State s = it.next();
            if (RelicSwitch.on(server) && !s.caster.isRemoved() && s.caster.isAlive() && s.caster.level() == s.level) {
               int age = (int)(s.level.getGameTime() - s.castStart);
               if (age > s.lastRingEnd) {
                  it.remove();
               } else {
                  stepState(s, age);
               }
            } else {
               it.remove();
            }
         }
      }
   }

   void dropIds(Set<UUID> drop) {
      for (UUID id : drop) {
         RequiemOfEchoesSpell.State s = CASTS.remove(id);
         if (s != null) {
            Tells.drop(s.caster);
         }
      }

      IN_FLIGHT.removeIf(st -> drop.contains(st.caster.getUUID()));
   }

   void clearAll() {
      CASTS.clear();
      IN_FLIGHT.clear();
   }

   private static void stepState(RequiemOfEchoesSpell.State s, int age) {
      ServerLevel level = s.level;
      long now = level.getGameTime();
      if (now != s.lastStepTick) {
         s.lastStepTick = now;
         if (age <= s.lastRingEnd) {
            LivingEntity caster = s.caster;
            RequiemOfEchoesRules.Params p = s.params;
            if (!s.detached && !s.rulesState.cancelled && age >= s.rootWindow.from() && age <= s.rootWindow.until()) {
               if (s.plantPos == null) {
                  s.plantPos = caster.position();
               }

               holdPlanted(caster, s.plantPos);
            }

            double maxR = p.radii().getLast() + 2.0;
            Vec3 queryOrigin = s.rulesState.centre != null
               ? new Vec3(s.rulesState.centre[0], s.rulesState.centre[1], s.rulesState.centre[2])
               : caster.position();
            List<LivingEntity> nearby = ScrollServer.near(caster, queryOrigin, maxR, p.reachDown() + 2.0, p.reachUp() + 2.5);
            Map<String, LivingEntity> byId = new HashMap<>(nearby.size());
            List<RequiemOfEchoesRules.Body> targets = new ArrayList<>(nearby.size());

            for (LivingEntity e : nearby) {
               String key = e.getUUID().toString();
               byId.put(key, e);
               targets.add(
                  new RequiemOfEchoesRules.Body(key, new double[]{e.getX(), e.getY(), e.getZ()}, e.getBbHeight(), CloverDefaultDodge.isDodgingAny(e, now))
               );
            }

            RequiemOfEchoesRules.Body casterBody = new RequiemOfEchoesRules.Body(
               caster.getUUID().toString(), new double[]{caster.getX(), caster.getY(), caster.getZ()}, caster.getBbHeight()
            );
            RequiemOfEchoesRules.World world = new RequiemOfEchoesRules.World(body -> {
               LivingEntity target = byId.get(body.id());
               return target == null || CloverLotusCombat.ally(caster, target) || !Combat.canHarm(caster, target);
            }, (bx, by, bz) -> isSolidWallBlock(level, bx, by, bz), (bx, bz) -> GlacierBreathSpell.waterSurfaceY(level, bx, bz, queryOrigin.y), (bx, bz) -> {
               double gy = ScrollServer.ground(level, bx.intValue() + 0.5, bz.intValue() + 0.5, queryOrigin.y + 3.0, 8.0);
               return Double.isFinite(gy) ? gy : queryOrigin.y;
            });
            List<RequiemOfEchoesRules.Event> events = RequiemOfEchoesRules.stepCast(s.rulesState, age, casterBody, targets, world, p);
            Vec3 centreVec = s.rulesState.centre != null ? new Vec3(s.rulesState.centre[0], s.rulesState.centre[1], s.rulesState.centre[2]) : caster.position();
            int lastRing = p.radii().size() - 1;

            for (RequiemOfEchoesRules.Event ev : events) {
               if (ev.type() == RequiemOfEchoesRules.EventType.WARN) {
                  Tells.show(caster, TellShape.circle(centreVec, ev.radius()), p.warnTicks(), "scroll_requiem_of_echoes");
               } else if (ev.type() == RequiemOfEchoesRules.EventType.HIT) {
                  LivingEntity victim = byId.get(ev.id());
                  if (victim != null && victim.isAlive()) {
                     ScrollServer.hit(caster, victim, "scroll_requiem_of_echoes", ev.damage(), centreVec, ev.ring() == lastRing);
                  }
               } else if (ev.type() == RequiemOfEchoesRules.EventType.SILENCE) {
                  LivingEntity victim = byId.get(ev.id());
                  if (victim != null && victim.isAlive()) {
                     ScrollControlServer.applySilence(caster, victim, p.silenceTicks());
                  }
               }
            }
         }
      }
   }

   private static void holdPlanted(LivingEntity caster, Vec3 anchor) {
      if (caster instanceof Mob mob) {
         mob.getNavigation().stop();
      }

      caster.setDeltaMovement(0.0, Math.min(0.0, caster.getDeltaMovement().y), 0.0);
      double dx = caster.getX() - anchor.x;
      double dz = caster.getZ() - anchor.z;
      if (caster instanceof ServerPlayer player && dx * dx + dz * dz > 0.12249999999999998) {
         player.connection
            .teleport(new PositionMoveRotation(new Vec3(anchor.x, player.getY(), anchor.z), Vec3.ZERO, 0.0F, 0.0F), Set.of(Relative.Y_ROT, Relative.X_ROT));
      }
   }

   private static boolean isSolidWallBlock(ServerLevel level, int bx, int by, int bz) {
      BlockPos pos = new BlockPos(bx, by, bz);
      if (!level.hasChunkAt(pos)) {
         return false;
      } else {
         BlockState bs = level.getBlockState(pos);
         return !bs.getFluidState().isEmpty() ? false : bs.isCollisionShapeFullBlock(level, pos);
      }
   }

   public static boolean qaActive(UUID casterId) {
      return CASTS.containsKey(casterId) || IN_FLIGHT.stream().anyMatch(s -> s.caster.getUUID().equals(casterId));
   }

   private static final class State {
      final ServerLevel level;
      final LivingEntity caster;
      final long castStart;
      final RequiemOfEchoesRules.Params params;
      final int lastRingEnd;
      final RequiemOfEchoesRules.RootWindow rootWindow;
      final RequiemOfEchoesRules.CastState rulesState;
      long lastStepTick = Long.MIN_VALUE;
      @Nullable
      Vec3 plantPos;
      boolean detached;

      State(ServerLevel level, LivingEntity caster, long castStart, RequiemOfEchoesRules.Params params) {
         this.level = level;
         this.caster = caster;
         this.castStart = castStart;
         this.params = params;
         List<RequiemOfEchoesRules.RingTiming> tl = RequiemOfEchoesRules.ringTimeline(params);
         this.lastRingEnd = tl.getLast().endAt();
         this.rootWindow = RequiemOfEchoesRules.rootWindow(params);
         RequiemOfEchoesRules.Body casterBody = new RequiemOfEchoesRules.Body(
            caster.getUUID().toString(), new double[]{caster.getX(), caster.getY(), caster.getZ()}, caster.getBbHeight()
         );
         this.rulesState = RequiemOfEchoesRules.beginCast(casterBody, 0);
      }
   }
}
