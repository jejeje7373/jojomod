package com.blockclover.client.magic.vfx;

import com.blockclover.client.magic.CloverCastRig;
import com.blockclover.client.relic.ClientVeilOfNight;
import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveDef;
import com.blockclover.magic.CloverMoveMotion;
import com.blockclover.magic.CloverMoveSpace;
import com.blockclover.magic.motion.VeilOfNightEnv;
import com.blockclover.network.CastStartPayload;
import com.blockclover.relic.net.VeilOfNightPayload;
import com.blockclover.relic.spell.VeilOfNightRules;
import com.blockclover.skill.SkillBuild;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class VeilOfNightSource implements CloverVfxSource {
   private final CloverCastRig rig;
   private final CastStartPayload cast;
   private final CloverMoveCoreVfxSource inner;
   private final int duskSlot;
   private final int blindSlot;
   @Nullable
   private VeilOfNightPayload state;
   private boolean seen;
   private boolean friendly;
   private double eyeDist = Double.POSITIVE_INFINITY;
   private double camDist = Double.POSITIVE_INFINITY;
   private double blindScale = 1.0;
   private double duskExtraDissolve = 1.0;
   @Nullable
   private double[] camLab;

   VeilOfNightSource(CloverMoveDef def, CloverCastRig rig, CastStartPayload cast) {
      this.rig = rig;
      this.cast = cast;
      int dSlot = -1;
      int bSlot = -1;
      List<CloverMoveDef.Layer> layers = def.layers();

      for (int i = 0; i < layers.size(); i++) {
         String id = layers.get(i).id();
         if ("dusk".equals(id)) {
            dSlot = i;
         } else if ("blind".equals(id)) {
            bSlot = i;
         }
      }

      this.duskSlot = dSlot;
      this.blindSlot = bSlot;
      VeilOfNightSource.DomeEnv env = new VeilOfNightSource.DomeEnv(rig, this);
      this.inner = new CloverMoveCoreVfxSource(def, env, CloverMoveMotion.forMove(def), this::visible);
   }

   @Override
   public void evaluate(double tick, CloverVfxSource.Sink sink) {
      this.state = ClientVeilOfNight.state(this.cast.entityId(), this.cast.startTick());
      if (this.state != null) {
         this.seen = true;
      } else if (this.seen) {
         return;
      }

      Minecraft mc = Minecraft.getInstance();
      this.friendly = ClientVeilOfNight.isFriendly(this.cast.entityId());
      Vec3 cam = mc.gameRenderer != null ? mc.gameRenderer.mainCamera().position() : Vec3.ZERO;
      Vec3 eye = ClientVeilOfNight.viewerEye(mc, cam);
      Vec3 anchor = this.state != null
         ? new Vec3(this.state.x(), this.state.y(), this.state.z())
         : new Vec3(this.cast.origin().x, this.cast.groundY(), this.cast.origin().z);
      this.eyeDist = eye.distanceTo(anchor);
      this.camDist = cam.distanceTo(anchor);
      double boom = ClientVeilOfNight.cameraBoom(mc, cam);
      this.blindScale = (boom + 3.0) / 3.0;
      this.duskExtraDissolve = this.friendly ? VeilOfNightRules.duskRimDissolve(this.eyeDist) : 1.0;
      this.rig.beginFrame();
      CloverMoveSpace space = this.rig.space();
      this.camLab = space.toLab(new double[]{cam.x, cam.y, cam.z});
      boolean wrapDusk = this.friendly && this.duskSlot >= 0 && this.eyeDist < 5.0 && this.duskExtraDissolve < 0.999;
      boolean wrapBlind = !this.friendly && this.blindSlot >= 0 && this.eyeDist <= 5.0 && this.blindScale > 1.01;
      CloverVfxSource.Sink out = (CloverVfxSource.Sink)(!wrapDusk && !wrapBlind
         ? sink
         : new VeilOfNightSource.VeilSink(sink, this.duskSlot, this.blindSlot, this.duskExtraDissolve, this.camLab, this.blindScale));
      this.inner.evaluate(tick, out);
   }

   private boolean visible(CloverMoveDef.Layer layer) {
      String var2 = layer.id();

      return switch (var2) {
         case "blind" -> !this.friendly && this.eyeDist <= 5.0;
         case "dusk" -> this.friendly && this.eyeDist < 5.0 && this.duskExtraDissolve < 0.999;
         case "dome" -> this.friendly ? this.eyeDist >= 5.25 && this.camDist >= 5.25 : this.eyeDist > 5.0;
         default -> true;
      };
   }

   public static void sync(VeilOfNightPayload p) {
      CloverActiveCasts.Cast main = CloverActiveCasts.get(p.caster(), p.castStart(), "scroll_veil_of_night");
      if (main != null && main.source() instanceof VeilOfNightSource) {
         if (CloverActiveCasts.get(p.caster()) == main) {
            CloverActiveCasts.remove(p.caster(), p.castStart());
            CloverActiveCasts.resume(main);
         }
      }
   }

   public static void drop(int caster, long castStart) {
      CloverActiveCasts.remove(caster, castStart);
   }

   private static final class DomeEnv implements CloverMoveCore.Env, VeilOfNightEnv {
      private final CloverCastRig rig;
      private final VeilOfNightSource owner;

      DomeEnv(CloverCastRig rig, VeilOfNightSource owner) {
         this.rig = rig;
         this.owner = owner;
      }

      @Nullable
      @Override
      public double[] veilAnchor() {
         VeilOfNightPayload p = this.owner.state;
         return p == null ? null : this.rig.space().toLab(new double[]{p.x(), p.y(), p.z()});
      }

      @Nullable
      @Override
      public double[] veilBlindEye() {
         if (!this.owner.friendly && !(this.owner.eyeDist > 5.0)) {
            return this.owner.camLab == null ? null : (double[])this.owner.camLab.clone();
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

   private record VeilSink(CloverVfxSource.Sink sink, int duskLayer, int blindLayer, double extraDissolve, @Nullable double[] camLab, double blindScale)
      implements CloverVfxSource.Sink {
      @Override
      public void frameBlend(int next, double amount) {
         this.sink.frameBlend(next, amount);
      }

      @Override
      public void viewerHint(double recipientEyeFade, boolean inRecipientEyes) {
         this.sink.viewerHint(recipientEyeFade, inRecipientEyes);
      }

      @Override
      public void recipientEyeFadeHint(double recipientEyeFade) {
         this.sink.recipientEyeFadeHint(recipientEyeFade);
      }

      @Override
      public void bookAura(int layer, String element, double strength) {
         this.sink.bookAura(layer, element, strength);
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
         this.sink.particle(layer, x, y, z, sizePx, frame, palA, palB, mix, shift, dissolve, seed, rot, span);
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
         this.sink.sprite(layer, x, y, z, widthPx, heightPx, frame, palA, palB, mix, shift, dissolve, hasSpan, spanX, spanY, spanZ, revealed);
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
         if (layer == this.duskLayer) {
            double cx = this.camLab != null ? this.camLab[0] : x;
            double cy = this.camLab != null ? this.camLab[1] : y;
            double cz = this.camLab != null ? this.camLab[2] : z;
            if (this.extraDissolve <= 0.001) {
               this.sink.model(layer, cx, cy, cz, rotX, rotY, rotZ, hasFacing, yaw, pitch, roll, scale, clip, clipTime, frame, palA, palB, mix, shift, 0.0);
            } else {
               double alphaScale = 1.0 - this.extraDissolve;
               double level = (Math.clamp((long)frame, 0, 3) + 1.0) * alphaScale;
               if (!(level < 0.15)) {
                  double f = Math.clamp(level - 1.0, 0.0, 3.0);
                  int f0 = (int)Math.floor(f);
                  int f1 = Math.min(3, f0 + 1);
                  double frac = f - f0;
                  if (frac > 0.01 && f1 != f0) {
                     this.sink.frameBlend(f1, frac);
                  }

                  this.sink.model(layer, cx, cy, cz, rotX, rotY, rotZ, hasFacing, yaw, pitch, roll, scale, clip, clipTime, f0, palA, palB, mix, shift, 0.0);
               }
            }
         } else if (layer == this.blindLayer && this.blindScale > 1.01) {
            this.sink
               .model(
                  layer,
                  x,
                  y,
                  z,
                  rotX,
                  rotY,
                  rotZ,
                  hasFacing,
                  yaw,
                  pitch,
                  roll,
                  scale * this.blindScale,
                  clip,
                  clipTime,
                  frame,
                  palA,
                  palB,
                  mix,
                  shift,
                  dissolve
               );
         } else {
            this.sink.model(layer, x, y, z, rotX, rotY, rotZ, hasFacing, yaw, pitch, roll, scale, clip, clipTime, frame, palA, palB, mix, shift, dissolve);
         }
      }

      @Override
      public void screen(int layer, double x, double y, double z, String mode, double intensity, double near, double far, double rays) {
         this.sink.screen(layer, x, y, z, mode, intensity, near, far, rays);
      }
   }
}
