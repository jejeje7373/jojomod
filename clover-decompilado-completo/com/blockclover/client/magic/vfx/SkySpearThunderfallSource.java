package com.blockclover.client.magic.vfx;

import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.CloverCastRig;
import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveDef;
import com.blockclover.magic.CloverMoveMotion;
import com.blockclover.magic.CloverMoveSpace;
import com.blockclover.magic.motion.SkySpearEnv;
import com.blockclover.network.CastStartPayload;
import com.blockclover.relic.spell.SkySpearThunderfallRules;
import com.blockclover.skill.SkillBuild;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

public final class SkySpearThunderfallSource implements CloverVfxSource {
   private static final double COL_HALF = 0.25;
   private static final double SLICE = 0.25;
   private final CloverCastRig rig;
   private final CastStartPayload cast;
   private final SkySpearThunderfallSource.SpearEnv env;
   private final CloverMoveCoreVfxSource inner;
   @Nullable
   private double[] liveSpot;
   private double liveCloudY = 11.0;
   private boolean localCaster;
   private boolean roofBlocked;

   SkySpearThunderfallSource(CloverMoveDef def, CloverCastRig rig, CastStartPayload cast) {
      this.rig = rig;
      this.cast = cast;
      this.env = new SkySpearThunderfallSource.SpearEnv(rig, this);
      this.inner = new CloverMoveCoreVfxSource(def, this.env, CloverMoveMotion.forMove(def), this::visible);
   }

   @Override
   public void evaluate(double tick, CloverVfxSource.Sink sink) {
      Minecraft mc = Minecraft.getInstance();
      this.localCaster = mc.player != null && mc.player.getId() == this.cast.entityId();
      this.rig.beginFrame();
      this.sampleSpot(mc.level);
      if (!this.roofBlocked || !(tick >= 20.0)) {
         this.inner.evaluate(tick, sink);
      }
   }

   private void sampleSpot(@Nullable Level level) {
      CastStartPayload current = ClientCasts.current(this.cast.entityId(), this.cast.startTick(), this.cast.moveId());
      if (current == null) {
         current = this.cast;
      }

      Vec3 aim = current.aim();
      double gy = current.groundY();
      CloverMoveSpace space = this.rig.space();
      double[] lab = space.toLab(new double[]{aim.x, gy, aim.z});
      this.liveSpot = SkySpearThunderfallRules.inRange(new double[]{0.0, 0.0, 0.0}, lab);
      if (level == null) {
         this.liveCloudY = 11.0;
         this.roofBlocked = false;
      } else {
         double[] worldSpot = space.toWorld(this.liveSpot);
         Double top = ceilingY(level, worldSpot[0], worldSpot[2], worldSpot[1]);
         double room = top == null ? 11.0 : Math.min(11.0, top - worldSpot[1] - 0.5);
         if (room < 3.0) {
            this.roofBlocked = true;
            this.liveCloudY = 3.0;
         } else {
            this.roofBlocked = false;
            this.liveCloudY = room;
         }
      }
   }

   @Nullable
   private static Double ceilingY(Level level, double x, double z, double y) {
      if (!level.hasChunkAt(BlockPos.containing(x, y, z))) {
         return null;
      } else {
         double lowest = Double.POSITIVE_INFINITY;

         for (double h = 0.75; h <= 12.5; h += 0.25) {
            double yLo = y + h - 0.25;
            double yHi = y + h;
            AABB slice = new AABB(x - 0.25, yLo, z - 0.25, x + 0.25, yHi, z + 0.25);

            for (VoxelShape shape : level.getBlockCollisions(null, slice)) {
               if (!shape.isEmpty()) {
                  for (AABB b : shape.toAabbs()) {
                     if (b.intersects(slice) && b.minY >= y + 0.25 && b.minY < lowest) {
                        lowest = b.minY;
                     }
                  }
               }
            }

            if (Double.isFinite(lowest)) {
               return lowest;
            }
         }

         return null;
      }
   }

   private boolean visible(CloverMoveDef.Layer layer) {
      return this.localCaster ? layer.viewsCaster() : layer.viewsOthers();
   }

   private static final class SpearEnv implements CloverMoveCore.Env, SkySpearEnv {
      private final CloverCastRig rig;
      private final SkySpearThunderfallSource owner;

      SpearEnv(CloverCastRig rig, SkySpearThunderfallSource owner) {
         this.rig = rig;
         this.owner = owner;
      }

      @Nullable
      @Override
      public double[] skySpearSpot() {
         return this.owner.liveSpot;
      }

      @Override
      public double skySpearCloudY() {
         return this.owner.liveCloudY;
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
