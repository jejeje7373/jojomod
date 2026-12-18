package com.blockclover.client.magic.vfx;

import com.blockclover.client.magic.CloverCastRig;
import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveDef;
import com.blockclover.magic.CloverMoveMotion;
import com.blockclover.magic.CloverMoveSpace;
import com.blockclover.magic.motion.SkywardGaleEnv;
import com.blockclover.network.CastStartPayload;
import com.blockclover.relic.spell.SkywardGaleRules;
import com.blockclover.skill.SkillBuild;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class SkywardGaleSource implements CloverVfxSource {
   private static final int STREAMERS_LAYER_NONE = -1;
   private final CloverMoveDef def;
   private final CloverCastRig rig;
   private final CastStartPayload cast;
   private final SkywardGaleSource.GaleEnv env;
   private final CloverMoveCoreVfxSource inner;
   private final int streamersLayer;
   private final boolean[] landingLayer;
   @Nullable
   private double[] livePos;
   @Nullable
   private double[] wakePos;
   @Nullable
   private double[] aheadPos;
   private double peakY;
   private double takeoffGroundY;
   private boolean launched;
   private boolean ended;
   private double landedAtTick = -1.0;
   @Nullable
   private double[] landingPos;
   private double lastSampleTick = -100.0;
   private final double[][] history = new double[8][3];
   private int historyCount;
   private double now;

   SkywardGaleSource(CloverMoveDef def, CloverCastRig rig, CastStartPayload cast) {
      this.def = def;
      this.rig = rig;
      this.cast = cast;
      this.env = new SkywardGaleSource.GaleEnv(rig, this);
      this.inner = new CloverMoveCoreVfxSource(def, this.env, CloverMoveMotion.forMove(def), this::visible);
      int streamers = -1;
      List<CloverMoveDef.Layer> layers = def.layers();
      this.landingLayer = new boolean[layers.size()];

      for (int i = 0; i < layers.size(); i++) {
         String id = layers.get(i).id();
         if ("streamers".equals(id)) {
            streamers = i;
         }

         if (id.endsWith("_land") || id.startsWith("land_")) {
            this.landingLayer[i] = true;
         }
      }

      this.streamersLayer = streamers;
   }

   @Override
   public void evaluate(double tick, CloverVfxSource.Sink sink) {
      this.now = tick;
      this.rig.beginFrame();
      this.sampleEntity(tick);
      if (this.landedAtTick >= 0.0 && tick >= this.landedAtTick && this.landedAtTick < 111.5) {
         double shift = 112.0 - this.landedAtTick;
         this.inner.evaluate(tick, new SkywardGaleSource.LiveSink(sink, this, false));
         double landTick = tick + shift;
         if (landTick <= this.def.lastTick()) {
            this.inner.evaluate(landTick, new SkywardGaleSource.LiveSink(sink, this, true));
         }
      } else {
         this.inner.evaluate(tick, new SkywardGaleSource.LiveSink(sink, this, false));
      }
   }

   private void sampleEntity(double tick) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.level != null) {
         Entity entity = mc.level.getEntity(this.cast.entityId());
         if (entity != null) {
            CloverMoveSpace space = this.rig.space();
            float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
            Vec3 worldPos = entity.getPosition(partial);
            double[] lab = space.toLab(new double[]{worldPos.x, worldPos.y, worldPos.z});
            this.livePos = lab;
            if (tick < 20.0) {
               this.takeoffGroundY = this.rig.groundY(0.0, 0.0, lab[1]);
            }

            if (tick >= 20.0 && lab[1] > this.peakY) {
               this.peakY = lab[1];
            }

            if (tick >= 22.0 && !entity.onGround()) {
               this.launched = true;
            }

            if (tick - this.lastSampleTick >= 0.8) {
               this.lastSampleTick = tick;
               System.arraycopy(lab, 0, this.history[this.historyCount & 7], 0, 3);
               this.historyCount++;
            }

            int backIdx = Math.max(0, this.historyCount - 4);
            this.wakePos = this.historyCount > 0 ? (double[])this.history[backIdx & 7].clone() : (double[])lab.clone();
            double yawRad = Math.toRadians(entity.getYRot());
            double[] dirLab = space.dirToLab(new double[]{-Math.sin(yawRad), 0.0, Math.cos(yawRad)});
            double len = Math.hypot(dirLab[0], dirLab[2]);
            double fx = len > 1.0E-6 ? dirLab[0] / len : 0.0;
            double fz = len > 1.0E-6 ? dirLab[2] / len : -1.0;
            this.aheadPos = new double[]{lab[0] + fx * 4.2, lab[1], lab[2] + fz * 4.2};
            if (!this.ended && this.launched && tick >= 24.0 && (entity.onGround() || entity.isInWater())) {
               this.ended = true;
               if (entity.onGround()) {
                  this.landedAtTick = tick;
                  double gy = this.rig.groundY(lab[0], lab[2], lab[1]);
                  this.landingPos = new double[]{lab[0], gy, lab[2]};
               }
            } else if (!this.ended && tick > 112.0) {
               this.ended = true;
               if (entity.onGround()) {
                  this.landedAtTick = 112.0;
                  double gy = this.rig.groundY(lab[0], lab[2], lab[1]);
                  this.landingPos = new double[]{lab[0], gy, lab[2]};
               }
            }
         }
      }
   }

   private boolean visible(CloverMoveDef.Layer layer) {
      String id = layer.id();
      return !"streamers".equals(id) || !this.ended || !(this.landedAtTick < 0.0) && !(this.now > this.landedAtTick + 6.0);
   }

   private boolean isLandingLayer(int layer) {
      return layer >= 0 && layer < this.landingLayer.length && this.landingLayer[layer];
   }

   private double[] streamerShift() {
      if (this.livePos == null) {
         return new double[]{0.0, 0.0, 0.0};
      } else {
         double[] baked = SkywardGaleRules.flightAt(this.now);
         return new double[]{this.livePos[0] - baked[0], this.livePos[1] - baked[1], this.livePos[2] - baked[2]};
      }
   }

   private static final class GaleEnv implements CloverMoveCore.Env, SkywardGaleEnv {
      private final CloverCastRig rig;
      private final SkywardGaleSource owner;

      GaleEnv(CloverCastRig rig, SkywardGaleSource owner) {
         this.rig = rig;
         this.owner = owner;
      }

      @Nullable
      @Override
      public double[] galeLivePos() {
         return this.owner.livePos;
      }

      @Nullable
      @Override
      public double[] galeWakePos() {
         return this.owner.wakePos;
      }

      @Nullable
      @Override
      public double[] galeAheadPos() {
         return this.owner.aheadPos;
      }

      @Override
      public double galePeakY() {
         return this.owner.peakY;
      }

      @Override
      public boolean galeEnded() {
         return this.owner.ended;
      }

      @Nullable
      @Override
      public double[] galeLandingPos() {
         return this.owner.landingPos;
      }

      @Override
      public double galeTakeoffGroundY() {
         return this.owner.takeoffGroundY;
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

   private static final class LiveSink implements CloverVfxSource.Sink {
      private final CloverVfxSource.Sink inner;
      private final SkywardGaleSource owner;
      private final boolean onlyLanding;

      LiveSink(CloverVfxSource.Sink inner, SkywardGaleSource owner, boolean onlyLanding) {
         this.inner = inner;
         this.owner = owner;
         this.onlyLanding = onlyLanding;
      }

      private boolean allow(int layer) {
         boolean isLand = this.owner.isLandingLayer(layer);
         return this.onlyLanding ? isLand : !(this.owner.landedAtTick >= 0.0) || !(this.owner.landedAtTick < 111.5) || !isLand;
      }

      @Override
      public void frameBlend(int next, double amount) {
         this.inner.frameBlend(next, amount);
      }

      @Override
      public void viewerHint(double recipientEyeFade, boolean inRecipientEyes) {
         this.inner.viewerHint(recipientEyeFade, inRecipientEyes);
      }

      @Override
      public void recipientEyeFadeHint(double recipientEyeFade) {
         this.inner.recipientEyeFadeHint(recipientEyeFade);
      }

      @Override
      public void bookAura(int layer, String element, double strength) {
         if (this.allow(layer)) {
            this.inner.bookAura(layer, element, strength);
         }
      }

      @Override
      public void particle(
         int layer,
         double x,
         double y,
         double z,
         int sizePx,
         int frame,
         String palA,
         String palB,
         double mix,
         int shift,
         double dissolve,
         int seed,
         int rot,
         double[] span
      ) {
         if (this.allow(layer)) {
            this.inner.particle(layer, x, y, z, sizePx, frame, palA, palB, mix, shift, dissolve, seed, rot, span);
         }
      }

      @Override
      public void sprite(
         int layer,
         double x,
         double y,
         double z,
         int widthPx,
         int heightPx,
         int frame,
         String palA,
         String palB,
         double mix,
         int shift,
         double dissolve,
         boolean hasSpan,
         double spanX,
         double spanY,
         double spanZ,
         double revealed
      ) {
         if (this.allow(layer)) {
            this.inner.sprite(layer, x, y, z, widthPx, heightPx, frame, palA, palB, mix, shift, dissolve, hasSpan, spanX, spanY, spanZ, revealed);
         }
      }

      @Override
      public void model(
         int layer,
         double x,
         double y,
         double z,
         double rotX,
         double rotY,
         double rotZ,
         boolean hasFacing,
         double yaw,
         double pitch,
         double roll,
         double scale,
         String clip,
         double clipTime,
         int frame,
         String palA,
         String palB,
         double mix,
         int shift,
         double dissolve
      ) {
         if (this.allow(layer)) {
            if (layer == this.owner.streamersLayer) {
               double[] d = this.owner.streamerShift();
               x += d[0];
               y += d[1];
               z += d[2];
            }

            this.inner.model(layer, x, y, z, rotX, rotY, rotZ, hasFacing, yaw, pitch, roll, scale, clip, clipTime, frame, palA, palB, mix, shift, dissolve);
         }
      }

      @Override
      public void screen(int layer, double x, double y, double z, String mode, double intensity, double near, double far, double rays) {
         if (this.allow(layer)) {
            this.inner.screen(layer, x, y, z, mode, intensity, near, far, rays);
         }
      }
   }
}
