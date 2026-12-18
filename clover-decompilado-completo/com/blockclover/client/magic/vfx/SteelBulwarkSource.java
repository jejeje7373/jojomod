package com.blockclover.client.magic.vfx;

import com.blockclover.client.magic.CloverCastRig;
import com.blockclover.client.relic.ClientSteelBulwark;
import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveDef;
import com.blockclover.magic.CloverMoveMotion;
import com.blockclover.magic.CloverMoveSpace;
import com.blockclover.magic.motion.BulwarkWallEnv;
import com.blockclover.network.CastStartPayload;
import com.blockclover.relic.net.SteelBulwarkPayload;
import com.blockclover.skill.SkillBuild;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import org.jspecify.annotations.Nullable;

public final class SteelBulwarkSource implements CloverVfxSource {
   private final CloverMoveDef def;
   private final CloverCastRig rig;
   private final CastStartPayload cast;
   private final boolean broken;
   private final SteelBulwarkSource.WallEnv env;
   private final CloverMoveCoreVfxSource inner;
   private final int[] worn2;
   @Nullable
   private SteelBulwarkPayload state;
   private boolean seen;
   private boolean localCaster;
   private double now;

   SteelBulwarkSource(CloverMoveDef def, CloverCastRig rig, CastStartPayload cast) {
      this(def, rig, cast, false);
   }

   private SteelBulwarkSource(CloverMoveDef def, CloverCastRig rig, CastStartPayload cast, boolean broken) {
      this.def = def;
      this.rig = rig;
      this.cast = cast;
      this.broken = broken;
      this.seen = broken;
      this.env = new SteelBulwarkSource.WallEnv(rig, this);
      this.inner = new CloverMoveCoreVfxSource(def, this.env, CloverMoveMotion.forMove(def), this::visible);
      JsonArray layers = def.json().getAsJsonArray("layers");
      this.worn2 = new int[layers.size()];

      for (int i = 0; i < layers.size(); i++) {
         JsonObject l = layers.get(i).getAsJsonObject();
         if (l.get("id").getAsString().startsWith("plate_") && l.has("frames")) {
            this.worn2[i] = 5;

            for (JsonElement f : l.getAsJsonArray("frames")) {
               if (f.getAsJsonArray().get(1).getAsInt() == 6) {
                  this.worn2[i] = 6;
               }
            }
         }
      }
   }

   @Override
   public void evaluate(double tick, CloverVfxSource.Sink sink) {
      this.state = ClientSteelBulwark.state(this.cast.entityId(), this.cast.startTick());
      if (this.state != null) {
         this.seen = true;
      } else if (this.seen) {
         return;
      }

      LocalPlayer player = Minecraft.getInstance().player;
      this.localCaster = player != null && player.getId() == this.cast.entityId();
      this.now = tick;
      this.rig.beginFrame();
      this.inner
         .evaluate(tick, (CloverVfxSource.Sink)(this.state != null && !this.broken ? new SteelBulwarkSource.WornSink(sink, this, this.state.health()) : sink));
   }

   private boolean visible(CloverMoveDef.Layer layer) {
      String id = layer.id();
      if (id.startsWith("struck_")) {
         return false;
      } else if (this.localCaster ? layer.viewsCaster() : layer.viewsOthers()) {
         return this.broken
            ? this.now >= this.def.beat("impact") && !id.startsWith("crack_")
            : this.state == null || this.state.brokenAt() < 0 || this.now < this.state.brokenAt() || id.startsWith("crack_");
      } else {
         return false;
      }
   }

   private int worn(int layer, int frame, int health) {
      if (layer >= 0 && layer < this.worn2.length && this.worn2[layer] != 0 && frame >= 3 && frame <= 6) {
         return 3 * health > 140 ? 3 : (3 * health > 70 ? 4 : this.worn2[layer]);
      } else {
         return frame;
      }
   }

   public static void sync(SteelBulwarkPayload p) {
      CloverActiveCasts.Cast main = CloverActiveCasts.get(p.caster(), p.castStart(), "scroll_steel_bulwark");
      if (main != null && main.source() instanceof SteelBulwarkSource source) {
         if (CloverActiveCasts.get(p.caster()) == main) {
            CloverActiveCasts.remove(p.caster(), p.castStart());
            CloverActiveCasts.resume(main);
         }

         if (p.brokenAt() >= 0) {
            CloverMoveDef def = CloverMoveVfxRenderer.def("scroll_steel_bulwark_broken");
            CloverVfxMove move = CloverMoveVfxRenderer.move("scroll_steel_bulwark_broken");
            if (def != null && move != null) {
               long start = brokenStart(p, def);
               if (CloverActiveCasts.get(p.caster(), start, "scroll_steel_bulwark_broken") == null) {
                  CloverActiveCasts.resume(
                     new CloverActiveCasts.Cast(
                        p.caster(), move, new SteelBulwarkSource(def, source.rig, source.cast, true), start, main.x(), main.groundY(), main.z(), main.yaw()
                     )
                  );
               }
            }
         }
      }
   }

   public static void drop(int caster, long castStart, int brokenAt) {
      CloverActiveCasts.remove(caster, castStart);
      CloverMoveDef def = CloverMoveVfxRenderer.def("scroll_steel_bulwark_broken");
      if (brokenAt >= 0 && def != null) {
         CloverActiveCasts.remove(caster, castStart + brokenAt - (long)def.beat("impact"));
      }
   }

   private static long brokenStart(SteelBulwarkPayload p, CloverMoveDef broken) {
      return p.castStart() + p.brokenAt() - (long)broken.beat("impact");
   }

   private static final class WallEnv implements CloverMoveCore.Env, BulwarkWallEnv {
      private final CloverCastRig rig;
      private final SteelBulwarkSource owner;
      @Nullable
      private SteelBulwarkPayload from;
      @Nullable
      private CloverMoveSpace space;
      private double[] feet;
      private double[] heading;
      private final double[] ground = new double[9];

      WallEnv(CloverCastRig rig, SteelBulwarkSource owner) {
         this.rig = rig;
         this.owner = owner;
      }

      private boolean placed() {
         SteelBulwarkPayload p = this.owner.state;
         if (p == null) {
            return false;
         } else {
            CloverMoveSpace s = this.rig.space();
            if (p != this.from || s != this.space) {
               double[] f = s.toLab(new double[]{p.x(), p.y(), p.z()});
               double[] h = s.dirToLab(new double[]{p.headingX(), 0.0, p.headingZ()});
               double d = Math.hypot(h[0], h[2]);
               this.feet = new double[]{f[0], f[2]};
               this.heading = d > 1.0E-6 ? new double[]{h[0] / d, h[2] / d} : new double[]{0.0, -1.0};

               for (int i = 0; i < this.ground.length; i++) {
                  float y = p.plateY().get(i);
                  this.ground[i] = Float.isNaN(y) ? Double.NaN : y - s.groundY();
               }

               this.from = p;
               this.space = s;
            }

            return true;
         }
      }

      @Nullable
      @Override
      public double[] bulwarkFeet() {
         return this.placed() ? this.feet : null;
      }

      @Nullable
      @Override
      public double[] bulwarkHeading() {
         return this.placed() ? this.heading : null;
      }

      @Override
      public double bulwarkGround(int i) {
         return this.placed() ? this.ground[i] : 0.0;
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

   private record WornSink(CloverVfxSource.Sink sink, SteelBulwarkSource source, int health) implements CloverVfxSource.Sink {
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
               scale,
               clip,
               clipTime,
               this.source.worn(layer, frame, this.health),
               palA,
               palB,
               mix,
               shift,
               dissolve
            );
      }

      @Override
      public void screen(int layer, double x, double y, double z, String mode, double intensity, double near, double far, double rays) {
         this.sink.screen(layer, x, y, z, mode, intensity, near, far, rays);
      }
   }
}
