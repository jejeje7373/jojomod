package com.blockclover.client.magic.vfx;

import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.CloverCastRig;
import com.blockclover.client.magic.CloverEffectClock;
import com.blockclover.client.skill.ClientSkills;
import com.blockclover.combat.CloverRevchiStatus;
import com.blockclover.combat.RevchiBindingAimRules;
import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveDef;
import com.blockclover.magic.CloverMoveMotion;
import com.blockclover.magic.CloverRevchiKit;
import com.blockclover.magic.RevchiReleasePoseMath;
import com.blockclover.network.CastAimPayload;
import com.blockclover.network.CastStartPayload;
import com.blockclover.npc.CloverPerson;
import com.blockclover.skill.SkillBuild;
import com.blockclover.skill.SkillCueState;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class ClientRevchiPrimarySource implements CloverVfxSource {
   private static final double EARLY_LASH_CUTOFF = 42.0;
   private static final double EARLY_LASH_DURATION = 14.0;
   private static final double AIM_GLIDE_TICKS = 1.0;
   private static final int MAX_TRACKED_CASTS = 64;
   private static final long MAX_BOUND_HOLD_TICKS = 140L;
   private static final Map<ClientRevchiPrimarySource.CastKey, ClientRevchiPrimarySource.AimTrack> TRACKS = new HashMap<>();
   private final CloverMoveDef move;
   private final CloverCastRig rig;
   private final CloverMoveMotion motion;
   private final CastStartPayload opening;
   private boolean primaryBound;
   private boolean sawStatusBound;
   private int primaryId = -1;
   @Nullable
   private Double endTick;

   public static boolean isPlayerBinding(CastStartPayload cast) {
      if (!"revchi_iron_chain_binding".equals(cast.moveId())) {
         return false;
      } else {
         ClientLevel level = Minecraft.getInstance().level;
         return level != null && !(level.getEntity(cast.entityId()) instanceof CloverPerson);
      }
   }

   public static void onAimSample(CastAimPayload payload, long clientGameTime) {
      if (payload.aim().isFinite() && Double.isFinite(payload.groundY())) {
         if (TRACKS.size() >= 64) {
            TRACKS.keySet().removeIf(k -> clientGameTime - k.startTick() > 160L);
            if (TRACKS.size() >= 64) {
               TRACKS.clear();
            }
         }

         ClientRevchiPrimarySource.CastKey key = new ClientRevchiPrimarySource.CastKey(payload.entityId(), payload.startTick());
         ClientRevchiPrimarySource.AimTrack track = TRACKS.computeIfAbsent(key, ignored -> new ClientRevchiPrimarySource.AimTrack());
         double now = clockNow();
         CloverRevchiKit.MoveSpec spec = CloverRevchiKit.binding();
         if (track.curAim != null && payload.aim().distanceToSqr(track.curAim) <= 1.0E-8) {
            track.curGroundY = payload.groundY();
            if (track.launchPos == null) {
               track.launchPos = payload.aim();
            }
         } else {
            Vec3 currentDrawn = sampleTrackAim(track, now);
            track.prevAim = currentDrawn != null ? currentDrawn : payload.aim();
            track.prevGroundY = currentDrawn != null ? sampleTrackGroundY(track, now) : payload.groundY();
            track.curAim = payload.aim();
            track.curGroundY = payload.groundY();
            track.arriveAt = now;
            if (track.launchPos == null || clientGameTime - payload.startTick() <= spec.beat("travel")) {
               track.launchPos = payload.aim();
            }
         }
      }
   }

   public static void cancel(int entityId, long startTick) {
      TRACKS.remove(new ClientRevchiPrimarySource.CastKey(entityId, startTick));
   }

   public static void conceal(int entityId) {
      TRACKS.keySet().removeIf(k -> k.entityId() == entityId);
   }

   public static void clear() {
      TRACKS.clear();
   }

   private static double clockNow() {
      double smooth = CloverEffectClock.now();
      if (Double.isFinite(smooth)) {
         return smooth;
      } else {
         Minecraft mc = Minecraft.getInstance();
         return mc.level == null ? 0.0 : (double)mc.level.getGameTime() + mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
      }
   }

   @Nullable
   private static Vec3 sampleTrackAim(@Nullable ClientRevchiPrimarySource.AimTrack track, double now) {
      if (track == null || track.curAim == null) {
         return null;
      } else if (track.prevAim != null && Double.isFinite(track.arriveAt)) {
         double u = Math.clamp((now - track.arriveAt) / 1.0, 0.0, 1.0);
         return track.prevAim.lerp(track.curAim, u * u * (3.0 - 2.0 * u));
      } else {
         return track.curAim;
      }
   }

   private static double sampleTrackGroundY(@Nullable ClientRevchiPrimarySource.AimTrack track, double now) {
      if (track == null || track.curAim == null) {
         return 0.0;
      } else if (!Double.isFinite(track.arriveAt)) {
         return track.curGroundY;
      } else {
         double u = Math.clamp((now - track.arriveAt) / 1.0, 0.0, 1.0);
         double s = u * u * (3.0 - 2.0 * u);
         return track.prevGroundY + (track.curGroundY - track.prevGroundY) * s;
      }
   }

   public ClientRevchiPrimarySource(CloverMoveDef move, CloverCastRig rig, CastStartPayload opening) {
      this.move = move;
      this.rig = rig;
      this.motion = CloverMoveMotion.forMove(move);
      this.opening = opening;
   }

   boolean finished(long now) {
      long age = now - this.opening.startTick();
      if (this.endTick != null) {
         double releaseTail = Math.max(24.0, this.move.lastTick() - 62.0 + 2.0);
         return now > this.endTick + releaseTail;
      } else {
         return this.primaryBound ? age > 140L : age > this.move.lastTick() + 1.0;
      }
   }

   public static boolean isPrimaryFormation(String id) {
      return "bind".equals(id) || id.startsWith("crack_");
   }

   public static boolean isPrimaryDebris(String id) {
      return "dead_links".equals(id) || "dead_dust".equals(id);
   }

   public static boolean isTargetContact(String id) {
      return "grind_sparks".equals(id) || "tug_sparks".equals(id) || "stake_chips".equals(id) || "stake_dust".equals(id) || "stake_aura".equals(id);
   }

   public static boolean isPrimaryBindingLayer(String id) {
      return isPrimaryFormation(id) || "bind_aura".equals(id) || "cinch_flash".equals(id) || isPrimaryDebris(id);
   }

   @Override
   public void evaluate(double tick, CloverVfxSource.Sink sink) {
      this.rig.beginFrame();
      double now = this.opening.startTick() + tick;
      CloverRevchiKit.MoveSpec spec = CloverRevchiKit.binding();
      CastStartPayload current = ClientCasts.current(this.opening.entityId(), this.opening.startTick(), this.opening.moveId());
      if (current == null) {
         current = this.opening;
      }

      ClientRevchiPrimarySource.AimTrack track = TRACKS.get(new ClientRevchiPrimarySource.CastKey(this.opening.entityId(), this.opening.startTick()));
      double clock = clockNow();
      Vec3 sampledAim = sampleTrackAim(track, clock);
      Vec3 smoothAim = sampledAim != null ? sampledAim : current.aim();
      double smoothGroundY = sampledAim != null ? sampleTrackGroundY(track, clock) : current.groundY();
      this.observePrimaryCues();
      this.observeStatusBind(tick, smoothAim, spec);
      if (tick >= spec.impact() && this.primaryBound) {
         Vec3 caughtPos = this.resolveCaughtFeet(current);
         if (caughtPos != null) {
            double u = Math.max(0.0, Math.min(1.0, (tick - spec.impact()) / 2.0));
            smoothAim = smoothAim.lerp(caughtPos, u * u * (3.0 - 2.0 * u));
            if (track != null && track.curAim != null) {
               smoothGroundY = track.curGroundY;
            }
         }
      }

      double[] labFeet = this.rig.toLab(smoothAim);
      Vec3 launchWorld = track != null && track.launchPos != null ? track.launchPos : this.opening.aim();
      double[] launchLabFeet = this.rig.toLab(launchWorld);
      double dx = -labFeet[0];
      double dz = -labFeet[2];
      double hLen = Math.hypot(dx, dz);
      double fx = hLen > 1.0E-5 ? dx / hLen : 0.0;
      double fz = hLen > 1.0E-5 ? dz / hLen : 1.0;
      double yawDeg = Math.abs(fx) < 1.0E-6 && fz > 0.0 ? 0.0 : Math.toDegrees(Math.atan2(fx, fz));
      CloverMoveCore.Env liveEnv = new ClientRevchiPrimarySource.LiveAimEnv(this.rig, labFeet, launchLabFeet, (double)spec.beat("travel"), fx, fz);
      if (!this.primaryBound && this.endTick == null) {
         boolean missed = tick >= 25.0;
         List<CloverMoveCore.LayerState> base = CloverMoveCore.evaluate(
               this.move,
               tick,
               liveEnv,
               this.motion,
               layerx -> !layerx.isSkillCueLayer() && (!missed || !isPrimaryBindingLayer(layerx.id()) && !isTargetContact(layerx.id()))
            )
            .layers();
         CloverMoveCoreVfxSource.walk(base, sink);
      } else {
         RevchiReleasePoseMath.PrimaryClock primaryClock = RevchiReleasePoseMath.primaryClock(now, this.opening.startTick(), this.endTick);
         double sourceTick = primaryClock.sourceTick();
         double stockTick = primaryClock.stockTick();
         Double releaseAgeObj = primaryClock.releaseAge();
         boolean released = releaseAgeObj != null;
         double releaseAge = released ? releaseAgeObj : 0.0;
         boolean earlyLashCut = released && sourceTick < 42.0;
         boolean airborne = RevchiBindingAimRules.isAirborneTell(smoothAim.y, smoothGroundY);
         double auraEdge = released ? Math.max(0.0, this.endTick - this.opening.startTick()) : tick + 1.0;
         double feetY = labFeet[1];
         CloverMoveCore.Env auraEnv = new ClientRevchiPrimarySource.AuraEdgeEnv(liveEnv, auraEdge);
         List<CloverMoveDef.Layer> layers = this.move.layers();

         for (int i = 0; i < layers.size(); i++) {
            CloverMoveDef.Layer layer = layers.get(i);
            if (!layer.isSkillCueLayer()) {
               String id = layer.id();
               if ("bind".equals(id)) {
                  if (!(sourceTick < layer.start()) && !(stockTick >= layer.end())) {
                     CloverMoveCore.LayerState state = CloverMoveCore.evaluateLayer(this.move, layer, stockTick, liveEnv, this.motion, 2048);
                     if (state.visible()) {
                        Minecraft mc = Minecraft.getInstance();
                        if (mc.options.getCameraType().isFirstPerson() && mc.getCameraEntity() != null && mc.getCameraEntity().getId() == this.primaryId) {
                           sink.viewerHint(1.6, true);
                        }

                        emitRotatedModel(state, i, yawDeg, sink);
                     }
                  }
               } else if (id.startsWith("crack_")) {
                  if (!airborne && !(sourceTick < layer.start()) && !(stockTick >= layer.end())) {
                     double sampleTick = released && stockTick < 72.0 ? sourceTick : stockTick;
                     CloverMoveCore.LayerState state = CloverMoveCore.evaluateLayer(this.move, layer, sampleTick, liveEnv, this.motion, 2048);
                     if (state.visible()) {
                        emitRotatedModel(state, i, yawDeg, sink);
                     }
                  }
               } else if ("bind_aura".equals(id)) {
                  CloverMoveCore.LayerState state = CloverMoveCore.evaluateLayer(this.move, layer, tick, auraEnv, this.motion, 2048);
                  if (state.visible()) {
                     CloverMoveCoreVfxSource.walkOne(state, i, sink);
                  }
               } else if (isPrimaryDebris(id)) {
                  if (released) {
                     double local = 62.0 + releaseAge;
                     CloverMoveCore.LayerState state = CloverMoveCore.evaluateLayer(this.move, layer, local, liveEnv, this.motion, 2048);
                     if (state.visible()) {
                        CloverMoveCoreVfxSource.walkOne(state, i, sink);
                     }
                  }
               } else if (!isTargetContact(id) || (!released || !(releaseAge > 0.0)) && (!airborne || !"stake_chips".equals(id) && !"stake_dust".equals(id))) {
                  if (!earlyLashCut || !id.startsWith("lash_")) {
                     CloverMoveCore.LayerState normal = CloverMoveCore.evaluateLayer(this.move, layer, tick, liveEnv, this.motion, 2048);
                     if (normal.visible()) {
                        CloverMoveCoreVfxSource.walkOne(normal, i, sink);
                     }
                  } else if (!(releaseAge >= 14.0)) {
                     CloverMoveCore.LayerState frozen = CloverMoveCore.evaluateLayer(this.move, layer, sourceTick, liveEnv, this.motion, 2048);
                     if (frozen.visible() && frozen.pos() != null) {
                        double[] pos = (double[])frozen.pos().clone();
                        pos[1] = RevchiReleasePoseMath.frozenLashY(pos[1], feetY, releaseAge);
                        double dissolve = RevchiReleasePoseMath.frozenLashDissolve(releaseAge);
                        boolean facing = frozen.facing() != null;
                        if (frozen.blend() != null) {
                           sink.frameBlend(frozen.blend().nextFrame(), frozen.blend().amount());
                        }

                        sink.model(
                           i,
                           pos[0],
                           pos[1],
                           pos[2],
                           frozen.rotation()[0],
                           frozen.rotation()[1],
                           frozen.rotation()[2],
                           facing,
                           facing ? frozen.facing()[0] : 0.0,
                           facing ? frozen.facing()[1] : 0.0,
                           facing ? frozen.facing()[2] : 0.0,
                           frozen.scale(),
                           frozen.clip(),
                           frozen.clipTime(),
                           frozen.frame(),
                           frozen.palA(),
                           frozen.palB(),
                           frozen.mix(),
                           frozen.shift(),
                           dissolve
                        );
                     }
                  }
               }
            }
         }
      }
   }

   private static void emitRotatedModel(CloverMoveCore.LayerState state, int slot, double yawDeg, CloverVfxSource.Sink sink) {
      if (Math.abs(yawDeg) < 1.0E-4) {
         CloverMoveCoreVfxSource.walkOne(state, slot, sink);
      } else {
         boolean facing = state.facing() != null;
         if (state.blend() != null) {
            sink.frameBlend(state.blend().nextFrame(), state.blend().amount());
         }

         sink.model(
            slot,
            state.pos()[0],
            state.pos()[1],
            state.pos()[2],
            state.rotation()[0],
            state.rotation()[1] + yawDeg,
            state.rotation()[2],
            facing,
            facing ? state.facing()[0] : 0.0,
            facing ? state.facing()[1] : 0.0,
            facing ? state.facing()[2] : 0.0,
            state.scale(),
            state.clip(),
            state.clipTime(),
            state.frame(),
            state.palA(),
            state.palB(),
            state.mix(),
            state.shift(),
            state.dissolve()
         );
      }
   }

   @Nullable
   private Vec3 resolveCaughtFeet(CastStartPayload current) {
      Minecraft mc = Minecraft.getInstance();
      if (this.primaryId >= 0 && mc.level != null) {
         Entity victim = mc.level.getEntity(this.primaryId);
         if (victim != null && victim.isAlive()) {
            return victim.getPosition(mc.getDeltaTracker().getGameTimeDeltaPartialTick(false));
         }
      }

      return current.aim();
   }

   private void observePrimaryCues() {
      if (this.endTick == null && ClientSkills.enabled()) {
         for (SkillCueState cue : ClientSkills.cues(this.opening.entityId())) {
            String kind = cue.kind();
            if ("revchi_primary_bind_hold".equals(kind)) {
               long castStart = Math.round(cue.number("castStart", -1.0));
               if (castStart == this.opening.startTick()) {
                  this.primaryId = cue.id();
                  this.primaryBound = true;
               }
            } else if ("revchi_primary_bind_end".equals(kind)) {
               long castStart = Math.round(cue.number("castStart", -1.0));
               if (castStart == this.opening.startTick()) {
                  this.primaryId = cue.id();
                  this.primaryBound = true;
                  this.endTick = (double)cue.from();
                  return;
               }
            }
         }
      }
   }

   private void observeStatusBind(double tick, Vec3 smoothAim, CloverRevchiKit.MoveSpec spec) {
      ClientLevel level = Minecraft.getInstance().level;
      if (level != null && this.endTick == null && !(tick < spec.impact())) {
         long gameTime = level.getGameTime();
         if (!this.primaryBound && !ClientSkills.enabled() && tick <= spec.impact() + CloverRevchiKit.DATA.bind().ticks()) {
            double r = spec.radius() + 1.0;
            AABB box = new AABB(smoothAim.x - r, smoothAim.y - 2.0, smoothAim.z - r, smoothAim.x + r, smoothAim.y + 3.0, smoothAim.z + r);
            long expectedImpact = this.opening.startTick() + spec.impact();
            double bestDist = Double.POSITIVE_INFINITY;
            int bestId = -1;

            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, box)) {
               if (e.getId() != this.opening.entityId() && e.isAlive()) {
                  CloverRevchiStatus st = CloverRevchiStatus.of(e);
                  if (!st.relayBind()
                     && st.bound(gameTime)
                     && st.bindDuration() > 0
                     && st.boundUntil() > expectedImpact
                     && st.boundUntil() <= expectedImpact + st.bindDuration() + 4L) {
                     double d = e.position().distanceToSqr(smoothAim);
                     if (d < bestDist) {
                        bestDist = d;
                        bestId = e.getId();
                     }
                  }
               }
            }

            if (bestId >= 0) {
               this.primaryId = bestId;
               this.primaryBound = true;
               this.sawStatusBound = true;
            }
         }

         if (this.primaryBound && this.primaryId >= 0 && tick >= spec.impact() + 1.0) {
            if (level.getEntity(this.primaryId) instanceof LivingEntity le && le.isAlive() && CloverRevchiStatus.of(le).bound(gameTime)) {
               this.sawStatusBound = true;
            } else if (this.sawStatusBound || tick >= spec.impact() + 4.0) {
               this.endTick = (double)gameTime;
            }
         }
      }
   }

   private static final class AimTrack {
      @Nullable
      Vec3 prevAim;
      @Nullable
      Vec3 curAim;
      double prevGroundY;
      double curGroundY;
      double arriveAt = Double.NaN;
      @Nullable
      Vec3 launchPos;
   }

   private record AuraEdgeEnv(CloverMoveCore.Env delegate, double edge) implements CloverMoveCore.Env {
      @Override
      public CloverMoveCore.Frame frame(String rigName, double tick) {
         return this.delegate.frame(rigName, tick);
      }

      @Override
      public double[][] bookRim(double tick) {
         return this.delegate.bookRim(tick);
      }

      @Override
      public long castSeed() {
         return this.delegate.castSeed();
      }

      @Override
      public double targetDistance(double authored) {
         return this.delegate.targetDistance(authored);
      }

      @Override
      public double feetY() {
         return this.delegate.feetY();
      }

      @Override
      public double standY(double feetY) {
         return this.delegate.standY(feetY);
      }

      @Override
      public boolean firstPerson() {
         return this.delegate.firstPerson();
      }

      @Override
      public double groundY(double x, double z, double feetY) {
         return this.delegate.groundY(x, z, feetY);
      }

      @Override
      public boolean settleOnTerrain() {
         return this.delegate.settleOnTerrain();
      }

      @Override
      public SkillBuild skills() {
         return this.delegate.skills();
      }

      @Override
      public double emitterEnd(CloverMoveDef.Layer layer) {
         return this.edge;
      }

      @Override
      public double closeEnd(CloverMoveDef.Layer layer, double extendedEnd) {
         return this.edge;
      }
   }

   private record CastKey(int entityId, long startTick) {
   }

   private record LiveAimEnv(CloverCastRig delegate, double[] feet, double[] launchFeet, double travelBeat, double fx, double fz) implements CloverMoveCore.Env {
      @Override
      public CloverMoveCore.Frame frame(String rigName, double tick) {
         if (!"target_feet".equals(rigName) && !"target".equals(rigName) && !"target_chest".equals(rigName) && !"target_head".equals(rigName)) {
            return this.delegate.frame(rigName, tick);
         } else {
            double[] src = tick <= this.travelBeat + 1.0E-6 ? this.launchFeet : this.feet;
            double yOff = "target_feet".equals(rigName) ? 0.0 : ("target_head".equals(rigName) ? 1.62 : 1.2);
            double[] at = new double[]{src[0], src[1] + yOff, src[2]};
            double[] right = new double[]{-this.fz, 0.0, this.fx};
            double[] up = new double[]{0.0, 1.0, 0.0};
            double[] forward = new double[]{this.fx, 0.0, this.fz};
            return new CloverMoveCore.Frame(at, right, up, forward);
         }
      }

      @Override
      public double[][] bookRim(double tick) {
         return this.delegate.bookRim(tick);
      }

      @Override
      public long castSeed() {
         return this.delegate.castSeed();
      }

      @Override
      public double targetDistance(double authored) {
         return this.delegate.targetDistance(authored);
      }

      @Override
      public double feetY() {
         return this.delegate.feetY();
      }

      @Override
      public double standY(double feetY) {
         return this.delegate.standY(feetY);
      }

      @Override
      public boolean firstPerson() {
         return this.delegate.firstPerson();
      }

      @Override
      public double groundY(double x, double z, double feetY) {
         return this.delegate.groundY(x, z, feetY);
      }

      @Override
      public boolean settleOnTerrain() {
         return this.delegate.settleOnTerrain();
      }

      @Override
      public SkillBuild skills() {
         return this.delegate.skills();
      }
   }
}
