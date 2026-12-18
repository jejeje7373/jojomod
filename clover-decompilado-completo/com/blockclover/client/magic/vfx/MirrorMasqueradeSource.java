package com.blockclover.client.magic.vfx;

import com.blockclover.client.magic.CloverCastRig;
import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveDef;
import com.blockclover.magic.CloverMoveMotion;
import com.blockclover.magic.CloverMoveSpace;
import com.blockclover.magic.motion.MirrorMasqueradeEnv;
import com.blockclover.network.CastStartPayload;
import com.blockclover.relic.spell.MirrorMasqueradeCopyEntity;
import com.blockclover.relic.spell.MirrorMasqueradeRules;
import com.blockclover.skill.SkillBuild;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class MirrorMasqueradeSource implements CloverVfxSource {
   private static final double[] LAB_SHATTER_TICK = new double[]{138.0, 72.0, 138.0};
   private final CloverCastRig rig;
   private final CastStartPayload cast;
   private final MirrorMasqueradeSource.MirrorEnv env;
   private final CloverMoveCoreVfxSource inner;
   private final int[] shatterCopyOfLayer;
   private final boolean[] seenCopy = new boolean[3];
   private final boolean[] aliveNow = new boolean[3];
   private final double[][] lastCopyPos = new double[3][];
   private final double[] liveShatterAt = new double[]{-1.0, -1.0, -1.0};
   private final double[] portalGroundY = new double[3];
   private double originGroundY;
   private boolean groundSampled;

   MirrorMasqueradeSource(CloverMoveDef def, CloverCastRig rig, CastStartPayload cast) {
      this.rig = rig;
      this.cast = cast;
      this.env = new MirrorMasqueradeSource.MirrorEnv(rig, this);
      this.inner = new CloverMoveCoreVfxSource(def, this.env, CloverMoveMotion.forMove(def), layer -> true);
      List<CloverMoveDef.Layer> layers = def.layers();
      this.shatterCopyOfLayer = new int[layers.size()];

      for (int i = 0; i < layers.size(); i++) {
         String id = layers.get(i).id();
         if (id.startsWith("shatter_0")) {
            this.shatterCopyOfLayer[i] = 0;
         } else if (id.startsWith("shatter_1")) {
            this.shatterCopyOfLayer[i] = 1;
         } else if (id.startsWith("shatter_2")) {
            this.shatterCopyOfLayer[i] = 2;
         } else {
            this.shatterCopyOfLayer[i] = -1;
         }
      }
   }

   @Override
   public void evaluate(double tick, CloverVfxSource.Sink sink) {
      this.rig.beginFrame();
      this.sampleWorld(tick);
      this.inner.evaluate(tick, new MirrorMasqueradeSource.FilteredSink(sink, this.shatterCopyOfLayer, -1));

      for (int k = 0; k < 3; k++) {
         double at = this.liveShatterAt[k];
         if (!(at < 0.0)) {
            double local = tick - at;
            if (!(local < 0.0) && !(local > 10.0)) {
               double labTick = LAB_SHATTER_TICK[k] + local;
               this.inner.evaluate(labTick, new MirrorMasqueradeSource.FilteredSink(sink, this.shatterCopyOfLayer, k));
            }
         }
      }
   }

   private void sampleWorld(double tick) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.level != null) {
         CloverMoveSpace space = this.rig.space();
         if (!this.groundSampled) {
            this.groundSampled = true;
            this.originGroundY = this.rig.groundY(0.0, 0.0, 0.0);

            for (int k = 0; k < 3; k++) {
               double[] pp = MirrorMasqueradeRules.portalPosAt(k);
               this.portalGroundY[k] = this.rig.groundY(pp[0], pp[2], this.originGroundY);
            }
         }

         if (!(tick < 18.0)) {
            for (int k = 0; k < 3; k++) {
               this.aliveNow[k] = false;
            }

            Entity caster = mc.level.getEntity(this.cast.entityId());
            Vec3 center = caster != null ? caster.position() : this.cast.origin();
            float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);

            for (MirrorMasqueradeCopyEntity copy : mc.level.getEntitiesOfClass(MirrorMasqueradeCopyEntity.class, new AABB(center, center).inflate(10.0))) {
               LivingEntity owner = copy.caster();
               if (owner != null && owner.getId() == this.cast.entityId()) {
                  int idx = copy.copyIndex();
                  if (idx >= 0 && idx < 3) {
                     this.aliveNow[idx] = true;
                     this.seenCopy[idx] = true;
                     Vec3 p = copy.getPosition(partial);
                     this.lastCopyPos[idx] = space.toLab(new double[]{p.x, p.y, p.z});
                  }
               }
            }

            for (int k = 0; k < 3; k++) {
               if (this.seenCopy[k] && !this.aliveNow[k] && this.liveShatterAt[k] < 0.0) {
                  this.liveShatterAt[k] = tick;
               }
            }
         }
      }
   }

   private record FilteredSink(CloverVfxSource.Sink inner, int[] copyOfLayer, int wantedCopy) implements CloverVfxSource.Sink {
      private boolean allow(int layer) {
         int c = layer >= 0 && layer < this.copyOfLayer.length ? this.copyOfLayer[layer] : -1;
         return c == this.wantedCopy;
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

   private static final class MirrorEnv implements CloverMoveCore.Env, MirrorMasqueradeEnv {
      private final CloverCastRig rig;
      private final MirrorMasqueradeSource owner;

      MirrorEnv(CloverCastRig rig, MirrorMasqueradeSource owner) {
         this.rig = rig;
         this.owner = owner;
      }

      @Nullable
      @Override
      public double[] mirrorCopyPos(int k) {
         return k >= 0 && k < this.owner.lastCopyPos.length ? this.owner.lastCopyPos[k] : null;
      }

      @Override
      public double mirrorPortalGroundY(int k) {
         return k >= 0 && k < this.owner.portalGroundY.length ? this.owner.portalGroundY[k] : 0.0;
      }

      @Override
      public double mirrorOriginGroundY() {
         return this.owner.originGroundY;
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
