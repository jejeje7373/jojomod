package com.blockclover.client.magic.vfx;

import com.blockclover.client.magic.CloverCastRig;
import com.blockclover.client.relic.ClientCrimsonBloodthorn;
import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveDef;
import com.blockclover.magic.CloverMoveMotion;
import com.blockclover.magic.CloverMoveSpace;
import com.blockclover.magic.motion.BloodthornEnv;
import com.blockclover.network.CastStartPayload;
import com.blockclover.relic.net.CrimsonBloodthornPayload;
import com.blockclover.skill.SkillBuild;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class CrimsonBloodthornSource implements CloverVfxSource {
   private final CloverCastRig rig;
   private final CastStartPayload cast;
   private final CloverMoveCoreVfxSource inner;
   @Nullable
   private ClientCrimsonBloodthorn.Entry state;
   private boolean seen;
   private boolean localCaster;
   private double frameNow;
   private double casterGroundY;

   CrimsonBloodthornSource(CloverMoveDef def, CloverCastRig rig, CastStartPayload cast) {
      this.rig = rig;
      this.cast = cast;
      CrimsonBloodthornSource.Env env = new CrimsonBloodthornSource.Env(rig, this);
      this.inner = new CloverMoveCoreVfxSource(def, env, CloverMoveMotion.forMove(def), this::visible);
   }

   @Override
   public void evaluate(double tick, CloverVfxSource.Sink sink) {
      this.state = ClientCrimsonBloodthorn.state(this.cast.entityId(), this.cast.startTick());
      if (this.state != null) {
         this.seen = true;
      } else if (this.seen) {
         return;
      }

      LocalPlayer player = Minecraft.getInstance().player;
      this.localCaster = player != null && player.getId() == this.cast.entityId();
      this.frameNow = ClientCrimsonBloodthorn.now();
      this.rig.beginFrame();
      double gy = this.groundYAt(0.0, 0.0, this.rig.feetY());
      this.casterGroundY = Double.isFinite(gy) ? gy : this.rig.feetY();
      this.inner.evaluate(tick, sink);
   }

   private double groundYAt(double labX, double labZ, double approxLabY) {
      CloverMoveSpace space = this.rig.space();
      double[] world = space.toWorld(new double[]{labX, approxLabY, labZ});
      double terrain = CloverMoveVfxRenderer.terrainAt(world[0], world[2], world[1]);
      return Double.isFinite(terrain) ? terrain - space.groundY() : approxLabY;
   }

   private boolean visible(CloverMoveDef.Layer layer) {
      if (this.localCaster ? layer.viewsCaster() : layer.viewsOthers()) {
         ClientCrimsonBloodthorn.Entry s = this.state;
         if (s == null) {
            return true;
         } else {
            String id = layer.id();
            if (layer.params().json().has("v")) {
               int v = (int)layer.params().num("v", 0.0);
               if (v >= s.count()) {
                  return false;
               }

               if (id.startsWith("heal_")) {
                  return (s.hitMask() & 1 << v) != 0;
               }
            }

            return "absorb".equals(id) ? s.hitMask() != 0 : true;
         }
      } else {
         return false;
      }
   }

   public static void sync(CrimsonBloodthornPayload p) {
      CloverActiveCasts.Cast main = CloverActiveCasts.get(p.caster(), p.castStart(), "scroll_crimson_bloodthorn");
      if (main != null && main.source() instanceof CrimsonBloodthornSource) {
         if (CloverActiveCasts.get(p.caster()) == main && p.locked()) {
            CloverActiveCasts.remove(p.caster(), p.castStart());
            CloverActiveCasts.resume(main);
         }
      }
   }

   public static void drop(int caster, long castStart) {
      CloverActiveCasts.remove(caster, castStart);
   }

   private static final class Env implements CloverMoveCore.Env, BloodthornEnv {
      private final CloverCastRig rig;
      private final CrimsonBloodthornSource owner;

      Env(CloverCastRig rig, CrimsonBloodthornSource owner) {
         this.rig = rig;
         this.owner = owner;
      }

      @Override
      public boolean hasBloodthornState() {
         return this.owner.state != null;
      }

      @Override
      public int bloodthornCount() {
         return this.owner.state == null ? 0 : this.owner.state.count();
      }

      @Nullable
      @Override
      public double[] bloodthornRing(int v) {
         ClientCrimsonBloodthorn.Entry entry = this.owner.state;
         if (entry == null) {
            return null;
         } else {
            Vec3 w = entry.ringAt(v, this.owner.frameNow);
            return w == null ? null : this.rig.space().toLab(new double[]{w.x, w.y, w.z});
         }
      }

      @Override
      public double bloodthornCasterGroundY() {
         return this.owner.casterGroundY;
      }

      @Override
      public double bloodthornGroundY(double x, double z, double approxY) {
         return this.owner.groundYAt(x, z, approxY);
      }

      @Override
      public boolean settleOnTerrain() {
         return true;
      }

      @Override
      public double groundY(double x, double z, double feetY) {
         return this.owner.groundYAt(x, z, feetY);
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
