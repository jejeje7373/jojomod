package com.blockclover.client.magic.vfx;

import com.blockclover.client.magic.CloverCastRig;
import com.blockclover.client.relic.ClientFallingBell;
import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveDef;
import com.blockclover.magic.CloverMoveMotion;
import com.blockclover.magic.CloverMoveSpace;
import com.blockclover.magic.motion.FallingBellEnv;
import com.blockclover.network.CastStartPayload;
import com.blockclover.relic.net.FallingBellPayload;
import com.blockclover.skill.SkillBuild;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class FallingBellSource implements CloverVfxSource {
   private final CloverCastRig rig;
   private final CastStartPayload cast;
   private final CloverMoveCoreVfxSource inner;
   @Nullable
   private ClientFallingBell.Entry state;
   private boolean seen;
   private boolean localCaster;
   private double frameNow;

   FallingBellSource(CloverMoveDef def, CloverCastRig rig, CastStartPayload cast) {
      this.rig = rig;
      this.cast = cast;
      FallingBellSource.BellEnv env = new FallingBellSource.BellEnv(rig, this);
      this.inner = new CloverMoveCoreVfxSource(def, env, CloverMoveMotion.forMove(def), this::visible);
   }

   @Override
   public void evaluate(double tick, CloverVfxSource.Sink sink) {
      this.state = ClientFallingBell.state(this.cast.entityId(), this.cast.startTick());
      if (this.state != null) {
         this.seen = true;
      } else if (this.seen) {
         return;
      }

      LocalPlayer player = Minecraft.getInstance().player;
      this.localCaster = player != null && player.getId() == this.cast.entityId();
      this.frameNow = ClientFallingBell.now();
      this.rig.beginFrame();
      this.inner.evaluate(tick, sink);
   }

   private boolean visible(CloverMoveDef.Layer layer) {
      if (this.localCaster ? layer.viewsCaster() : layer.viewsOthers()) {
         if (this.state != null && this.state.payload().sunk()) {
            String id = layer.id();
            if ("plates".equals(id) || id.startsWith("break_") || "hum".equals(id)) {
               return false;
            }
         }

         return true;
      } else {
         return false;
      }
   }

   public static void sync(FallingBellPayload p) {
      CloverActiveCasts.Cast main = CloverActiveCasts.get(p.caster(), p.castStart(), "scroll_falling_bell");
      if (main != null && main.source() instanceof FallingBellSource) {
         if (CloverActiveCasts.get(p.caster()) == main && p.locked()) {
            CloverActiveCasts.remove(p.caster(), p.castStart());
            CloverActiveCasts.resume(main);
         }
      }
   }

   public static void drop(int caster, long castStart) {
      CloverActiveCasts.remove(caster, castStart);
   }

   private static final class BellEnv implements CloverMoveCore.Env, FallingBellEnv {
      private final CloverCastRig rig;
      private final FallingBellSource owner;

      BellEnv(CloverCastRig rig, FallingBellSource owner) {
         this.rig = rig;
         this.owner = owner;
      }

      @Nullable
      @Override
      public double[] bellSpot() {
         ClientFallingBell.Entry entry = this.owner.state;
         if (entry == null) {
            return null;
         } else {
            Vec3 w = entry.spotAt(this.owner.frameNow);
            CloverMoveSpace s = this.rig.space();
            return s.toLab(new double[]{w.x, w.y, w.z});
         }
      }

      @Nullable
      @Override
      public double[] bellHeading() {
         ClientFallingBell.Entry entry = this.owner.state;
         if (entry == null) {
            return null;
         } else {
            FallingBellPayload p = entry.payload();
            CloverMoveSpace s = this.rig.space();
            double[] h = s.dirToLab(new double[]{p.headingX(), 0.0, p.headingZ()});
            double d = Math.hypot(h[0], h[2]);
            return d > 1.0E-6 ? new double[]{h[0] / d, h[2] / d} : new double[]{0.0, -1.0};
         }
      }

      @Override
      public double bellSkyHeight() {
         ClientFallingBell.Entry entry = this.owner.state;
         return entry == null ? 10.8 : entry.payload().skyHeight();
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
