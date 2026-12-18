package com.blockclover.client.magic.vfx;

import com.blockclover.client.magic.CloverCastRig;
import com.blockclover.client.relic.ClientTomeConfinement;
import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveDef;
import com.blockclover.magic.CloverMoveMotion;
import com.blockclover.magic.CloverMoveSpace;
import com.blockclover.magic.motion.TomeConfinementEnv;
import com.blockclover.network.CastStartPayload;
import com.blockclover.relic.net.TomeConfinementPayload;
import com.blockclover.skill.SkillBuild;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

public final class TomeConfinementSource implements CloverVfxSource {
   private final CloverMoveDef def;
   private final CloverCastRig rig;
   private final CastStartPayload cast;
   private final TomeConfinementSource.ArenaEnv env;
   private final CloverMoveCoreVfxSource inner;
   @Nullable
   private TomeConfinementPayload state;
   private boolean seen;
   private int currentShift;

   TomeConfinementSource(CloverMoveDef def, CloverCastRig rig, CastStartPayload cast) {
      this.def = def;
      this.rig = rig;
      this.cast = cast;
      this.env = new TomeConfinementSource.ArenaEnv(rig, this);
      this.inner = new CloverMoveCoreVfxSource(def, this.env, CloverMoveMotion.forMove(def), null);
   }

   @Override
   public void evaluate(double tick, CloverVfxSource.Sink sink) {
      this.state = ClientTomeConfinement.state(this.cast.entityId(), this.cast.startTick());
      if (this.state != null) {
         this.seen = true;
      } else if (this.seen) {
         return;
      }

      this.rig.beginFrame();
      int shift = 0;
      if (this.state != null) {
         int riseShift = this.state.riseTick() > 22 ? this.state.riseTick() - 22 : 0;
         if (tick > this.state.holdEndTick()) {
            shift = this.state.holdEndTick() > 180 ? this.state.holdEndTick() - 184 : riseShift;
         } else if (tick >= this.state.riseTick()) {
            double rel = tick - riseShift;
            if (rel > 160.0) {
               int extra = (int)Math.floor(rel - 120.0) / 40 * 40;
               shift = riseShift + extra;
            } else {
               shift = riseShift;
            }
         }
      }

      this.currentShift = shift;
      this.inner.evaluate(tick - shift, sink);
   }

   boolean finished(long now) {
      TomeConfinementPayload p = ClientTomeConfinement.state(this.cast.entityId(), this.cast.startTick());
      if (p != null) {
         if (p.gone()) {
            return true;
         } else {
            long end = Math.max((long)Math.ceil(this.def.lastTick()), (long)p.holdEndTick() + p.fadeTicks() + 6L);
            return now - this.cast.startTick() > end;
         }
      } else {
         return this.seen ? true : now - this.cast.startTick() > this.def.lastTick() + 1.0;
      }
   }

   public static void sync(TomeConfinementPayload p) {
      CloverActiveCasts.Cast main = CloverActiveCasts.get(p.caster(), p.castStart(), "tome_confinement");
      if (main != null && main.source() instanceof TomeConfinementSource) {
         if (p.eventKind() >= 1 && CloverActiveCasts.get(p.caster()) == main) {
            CloverActiveCasts.remove(p.caster(), p.castStart());
            CloverActiveCasts.resume(main);
         }
      }
   }

   public static void drop(int caster, long castStart) {
      CloverActiveCasts.remove(caster, castStart);
   }

   private static final class ArenaEnv implements CloverMoveCore.Env, TomeConfinementEnv {
      private final CloverCastRig rig;
      private final TomeConfinementSource owner;

      ArenaEnv(CloverCastRig rig, TomeConfinementSource owner) {
         this.rig = rig;
         this.owner = owner;
      }

      @Override
      public boolean liveConfinement() {
         return true;
      }

      @Nullable
      @Override
      public TomeConfinementEnv.Arena confinementArena() {
         TomeConfinementPayload p = this.owner.state;
         if (p != null && !p.gone()) {
            CloverMoveSpace space = this.rig.space();
            double[] centre = space.toLab(new double[]{p.centerX(), p.centerY(), p.centerZ()});
            int shift = this.owner.currentShift;
            List<TomeConfinementEnv.Seg> segs = new ArrayList<>(p.segments().size());

            for (TomeConfinementPayload.Seg s : p.segments()) {
               double[] a = space.toLab(new double[]{s.ax(), s.ay(), s.az()});
               double[] b = space.toLab(new double[]{s.bx(), s.by(), s.bz()});
               double groundY = Math.min(a[1], b[1]);
               double[] mid = new double[]{(a[0] + b[0]) * 0.5, groundY, (a[2] + b[2]) * 0.5};
               double dx = centre[0] - mid[0];
               double dz = centre[2] - mid[2];
               double len = Math.hypot(dx, dz);
               double[] normal = len > 1.0E-6 ? new double[]{dx / len, 0.0, dz / len} : new double[]{0.0, 0.0, 1.0};
               int hitTick = s.hitTick() >= 0 ? s.hitTick() - shift : -1;
               int brokenTick = s.brokenTick() >= 0 ? s.brokenTick() - shift : -1;
               segs.add(new TomeConfinementEnv.Seg(s.seg(), s.gap(), a, b, mid, normal, s.health(), p.maxHealth(), hitTick, s.hitLost(), brokenTick));
            }

            return new TomeConfinementEnv.Arena(
               centre, null, p.riseTick() - shift, p.riseEndTick() - shift, p.holdEndTick() - shift, p.fadeTicks(), p.maxHealth(), segs
            );
         } else {
            return null;
         }
      }

      @Override
      public CloverMoveCore.Frame frame(String rigName, double tick) {
         return this.rig.frame(rigName, tick);
      }

      @Override
      public double[][] bookRim(double tick) {
         return this.rig.bookRim(tick);
      }

      @Override
      public long castSeed() {
         return this.rig.castSeed();
      }

      @Override
      public double closeEnd(CloverMoveDef.Layer layer, double extendedEnd) {
         return this.rig.closeEnd(layer, extendedEnd);
      }

      @Override
      public SkillBuild skills() {
         return this.rig.skills();
      }

      @Override
      public double feetY() {
         return this.rig.feetY();
      }

      @Override
      public double targetDistance(double authored) {
         return this.rig.targetDistance(authored);
      }

      @Override
      public double[] worldAnchor(CloverMoveDef.Layer layer) {
         return this.rig.worldAnchor(layer);
      }

      @Override
      public boolean firstPerson() {
         return this.rig.firstPerson();
      }

      @Override
      public boolean settleOnTerrain() {
         return this.rig.settleOnTerrain();
      }

      @Nullable
      @Override
      public double[] lockedLanding() {
         return this.rig.lockedLanding();
      }

      @Nullable
      @Override
      public double[] waveFoot(int tick) {
         return this.rig.waveFoot(tick);
      }

      @Override
      public double plantedGroundY(double x, double z, double stage) {
         return this.rig.plantedGroundY(x, z, stage);
      }

      @Override
      public double groundY(double x, double z, double feetY) {
         return this.rig.groundY(x, z, feetY);
      }

      @Nullable
      @Override
      public Boolean bound() {
         return this.rig.bound();
      }

      @Nullable
      @Override
      public double[] boundFeet() {
         return this.rig.boundFeet();
      }

      @Override
      public double standY(double feetY) {
         return this.rig.standY(feetY);
      }

      @Override
      public double hiltClip(CloverMoveDef.Layer layer, double localTick) {
         return this.rig.hiltClip(layer, localTick);
      }

      @Override
      public double hawkLiftCorrection(double tick) {
         return this.rig.hawkLiftCorrection(tick);
      }
   }
}
