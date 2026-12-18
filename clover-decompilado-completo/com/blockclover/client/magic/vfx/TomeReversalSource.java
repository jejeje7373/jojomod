package com.blockclover.client.magic.vfx;

import com.blockclover.client.magic.CloverCastRig;
import com.blockclover.client.relic.ClientTomeReversal;
import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveDef;
import com.blockclover.magic.CloverMoveMotion;
import com.blockclover.magic.CloverMoveSpace;
import com.blockclover.magic.motion.TomeReversalEnv;
import com.blockclover.network.CastStartPayload;
import com.blockclover.relic.net.TomeReversalPayload;
import com.blockclover.skill.SkillBuild;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class TomeReversalSource implements CloverVfxSource {
   private static final Set<String> PREVIEW_ONLY = Set.of("incoming", "impact", "volley_sparks", "impact_sparks");
   private static final Set<String> RELEASE_LAYERS = Set.of(
      "volley", "volley_trail_m", "release_burst", "pulse", "release_flecks", "release_sparks", "release_embers", "pulse_motes", "pulse_embers"
   );
   private final CloverMoveDef def;
   private final CloverCastRig rig;
   private final CastStartPayload cast;
   private final TomeReversalSource.ReversalEnv env;
   private final CloverMoveMotion motion;
   private final CloverMoveCoreVfxSource mainSource;
   private final CloverMoveCoreVfxSource releaseSource;
   @Nullable
   private final CloverMoveDef.Layer pieceTemplate;
   @Nullable
   private final CloverMoveDef.Layer laneTemplate;
   @Nullable
   private TomeReversalPayload state;
   private boolean seen;
   private int currentShift;

   TomeReversalSource(CloverMoveDef def, CloverCastRig rig, CastStartPayload cast) {
      this.def = def;
      this.rig = rig;
      this.cast = cast;
      this.env = new TomeReversalSource.ReversalEnv(rig, this);
      this.motion = CloverMoveMotion.forMove(def);
      this.mainSource = new CloverMoveCoreVfxSource(def, this.env, this.motion, this::mainVisible);
      this.releaseSource = new CloverMoveCoreVfxSource(def, this.env, this.motion, this::releaseVisible);
      this.pieceTemplate = findLayer(def, "piece");
      this.laneTemplate = findLayer(def, "lane_draw");
   }

   @Nullable
   private static CloverMoveDef.Layer findLayer(CloverMoveDef def, String id) {
      for (CloverMoveDef.Layer l : def.layers()) {
         if (id.equals(l.id()) || l.id().startsWith(id + "_")) {
            return l;
         }
      }

      return null;
   }

   private static boolean isReleaseLayer(CloverMoveDef.Layer layer) {
      String id = layer.id();
      if (RELEASE_LAYERS.contains(id)) {
         return true;
      } else {
         for (String prefix : RELEASE_LAYERS) {
            if (id.startsWith(prefix + "_")) {
               return true;
            }
         }

         return false;
      }
   }

   private static boolean isPreviewOnly(CloverMoveDef.Layer layer) {
      String id = layer.id();
      if (PREVIEW_ONLY.contains(id)) {
         return true;
      } else {
         for (String prefix : PREVIEW_ONLY) {
            if (id.startsWith(prefix + "_")) {
               return true;
            }
         }

         return false;
      }
   }

   private boolean mainVisible(CloverMoveDef.Layer layer) {
      return !isPreviewOnly(layer) && !isReleaseLayer(layer);
   }

   private boolean releaseVisible(CloverMoveDef.Layer layer) {
      return this.state != null && this.state.releasedAt() >= 0 ? isReleaseLayer(layer) : false;
   }

   @Override
   public void evaluate(double tick, CloverVfxSource.Sink sink) {
      this.state = ClientTomeReversal.state(this.cast.entityId(), this.cast.startTick());
      if (this.state != null) {
         this.seen = true;
      } else if (this.seen && tick > this.def.beat("emerge")) {
         return;
      }

      this.rig.beginFrame();
      int shift = 0;
      if (this.state != null) {
         if (this.state.releasedAt() >= 0 && this.state.releasedAt() > 68 && tick >= this.state.releasedAt()) {
            shift = this.state.releasedAt() - 68;
         } else if (this.state.releasedAt() < 0 && tick > 66.0) {
            shift = (int)Math.floor(tick - 42.0) / 24 * 24;
         }
      }

      this.currentShift = shift;
      double mainTick = tick - shift;
      this.mainSource.evaluate(mainTick, sink);
      if (this.state != null && this.state.pieces().size() > 8) {
         this.emitExtraHeldPieces(mainTick, sink);
      }

      if (this.state != null && this.state.releasedAt() >= 0 && tick >= this.state.releasedAt()) {
         this.currentShift = 0;
         double relEvalTick = this.def.beat("dissipate") + (tick - this.state.releasedAt());
         this.releaseSource.evaluate(relEvalTick, sink);
      }
   }

   boolean finished(long now) {
      TomeReversalPayload p = ClientTomeReversal.state(this.cast.entityId(), this.cast.startTick());
      if (p != null) {
         if (p.gone()) {
            return true;
         } else {
            return p.releasedAt() >= 0
               ? now - this.cast.startTick() > p.releasedAt() + 38L
               : now - this.cast.startTick() > Math.max((long)Math.ceil(this.def.lastTick()), p.closeTick() + 38L);
         }
      } else {
         return this.seen ? true : now - this.cast.startTick() > this.def.lastTick() + 1.0;
      }
   }

   private void emitExtraHeldPieces(double tick, CloverVfxSource.Sink sink) {
      if (this.state != null) {
         for (int k = 8; k < this.state.pieces().size() && k < 12; k++) {
            this.emitExtraModelLayer(this.pieceTemplate, k, tick, sink);
            this.emitExtraModelLayer(this.laneTemplate, k, tick, sink);
         }
      }
   }

   private void emitExtraModelLayer(@Nullable CloverMoveDef.Layer template, int k, double tick, CloverVfxSource.Sink sink) {
      if (template != null && !(tick < template.start()) && !(tick >= template.end())) {
         double local = tick - template.start();
         JsonObject pj = new JsonObject();
         pj.addProperty("k", k);
         CloverMoveMotion.Context ctx = new CloverMoveMotion.Context(
            template.start(), template.end(), this.def, new CloverMoveDef.Params(pj), this.env, template.index()
         );
         String posFn = template.anchor().substring("path:".length());
         double[] pos = this.motion.path(posFn, local, ctx);
         if (pos != null) {
            double[] dir = template.orient() != null && template.orient().startsWith("path:")
               ? this.motion.path(template.orient().substring("path:".length()), local, ctx)
               : new double[]{0.0, 0.0, -1.0};
            if (dir == null) {
               dir = new double[]{0.0, 0.0, -1.0};
            }

            double len = Math.sqrt(dir[0] * dir[0] + dir[1] * dir[1] + dir[2] * dir[2]);
            double yaw = len > 1.0E-6 ? Math.atan2(-dir[0], -dir[2]) : 0.0;
            double pitch = len > 1.0E-6 ? Math.asin(Math.max(-1.0, Math.min(1.0, dir[1] / len))) : 0.0;
            double scale = template.scalePath() != null ? this.motion.scale(template.scalePath(), local, ctx) : 1.0;
            CloverMoveMotion.Look look = template.lookPath() != null ? this.motion.look(template.lookPath(), local, ctx) : new CloverMoveMotion.Look(0, 0.0);
            int frame = look.frame() != null ? look.frame() : 0;
            double dissolve = look.dissolve() != null ? look.dissolve() : 0.0;
            sink.model(template.index(), pos[0], pos[1], pos[2], 0.0, 0.0, 0.0, true, yaw, pitch, 0.0, scale, "", 0.0, frame, "", "", 0.0, 0, dissolve);
         }
      }
   }

   public static void sync(TomeReversalPayload p) {
      CloverActiveCasts.Cast main = CloverActiveCasts.get(p.caster(), p.castStart(), "tome_reversal");
      if (main != null && main.source() instanceof TomeReversalSource) {
         if (p.releasedAt() >= 0 && CloverActiveCasts.get(p.caster()) == main) {
            CloverActiveCasts.remove(p.caster(), p.castStart());
            CloverActiveCasts.resume(main);
         }
      }
   }

   public static void drop(int caster, long castStart) {
      CloverActiveCasts.remove(caster, castStart);
   }

   private static final class ReversalEnv implements CloverMoveCore.Env, TomeReversalEnv {
      private final CloverCastRig rig;
      private final TomeReversalSource owner;

      ReversalEnv(CloverCastRig rig, TomeReversalSource owner) {
         this.rig = rig;
         this.owner = owner;
      }

      @Override
      public boolean liveReversal() {
         return true;
      }

      @Nullable
      @Override
      public TomeReversalEnv.Seal reversalSeal(double castTick) {
         TomeReversalPayload p = this.owner.state;
         if (p != null && !p.gone()) {
            CloverMoveSpace space = this.rig.space();
            double[] posLab;
            double[] normalLab;
            if ((Minecraft.getInstance().level == null ? null : Minecraft.getInstance().level.getEntity(p.caster())) instanceof LivingEntity living
               && p.releasedAt() < 0) {
               float pt = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
               Vec3 ePos = living.getPosition(pt);
               Vec3 look = living.getViewVector(pt);
               double flatLen = Math.hypot(look.x, look.z);
               double nx = flatLen > 1.0E-6 ? look.x / flatLen : 0.0;
               double nz = flatLen > 1.0E-6 ? look.z / flatLen : -1.0;
               Vec3 worldSeal = new Vec3(ePos.x + nx * p.distance(), ePos.y + p.height(), ePos.z + nz * p.distance());
               posLab = space.toLab(new double[]{worldSeal.x, worldSeal.y, worldSeal.z});
               normalLab = unitFlat(space.dirToLab(new double[]{nx, 0.0, nz}));
            } else {
               posLab = space.toLab(new double[]{p.relX(), p.relY(), p.relZ()});
               normalLab = unitFlat(space.dirToLab(new double[]{p.relDirX(), 0.0, p.relDirZ()}));
            }

            double[] rightLab = new double[]{-normalLab[2], 0.0, normalLab[0]};
            double[] relPosLab = space.toLab(new double[]{p.relX(), p.relY(), p.relZ()});
            double[] relDirLab = unit3(space.dirToLab(new double[]{p.relDirX(), p.relDirY(), p.relDirZ()}));
            int shift = this.owner.currentShift;
            List<TomeReversalEnv.Piece> pieces = new ArrayList<>(p.pieces().size());
            double lastCatch = -999.0;

            for (TomeReversalPayload.Piece sp : p.pieces()) {
               int cAt = sp.caughtAt() - shift;
               lastCatch = Math.max(lastCatch, (double)cAt);
               pieces.add(
                  new TomeReversalEnv.Piece(
                     sp.slot(),
                     cAt,
                     sp.elementIdx() & 255,
                     sp.pieceKind() & 255,
                     space.toLab(new double[]{sp.caughtX(), sp.caughtY(), sp.caughtZ()}),
                     space.toLab(new double[]{sp.cameX(), sp.cameY(), sp.cameZ()}),
                     space.toLab(new double[]{sp.launchFromX(), sp.launchFromY(), sp.launchFromZ()}),
                     unit3(space.dirToLab(new double[]{sp.launchDirX(), sp.launchDirY(), sp.launchDirZ()})),
                     sp.speed()
                  )
               );
            }

            int relAt = p.releasedAt() >= 0 ? p.releasedAt() - shift : -1;
            return new TomeReversalEnv.Seal(
               posLab,
               normalLab,
               rightLab,
               p.width(),
               p.formTick() - shift,
               p.openTick() - shift,
               p.closeTick() - shift,
               pieces.size(),
               relAt,
               p.emptyPulse(),
               null,
               lastCatch,
               relPosLab,
               relDirLab,
               pieces
            );
         } else {
            return null;
         }
      }

      private static double[] unitFlat(double[] v) {
         double d = Math.hypot(v[0], v[2]);
         return d > 1.0E-6 ? new double[]{v[0] / d, 0.0, v[2] / d} : new double[]{0.0, 0.0, -1.0};
      }

      private static double[] unit3(double[] v) {
         double d = Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]);
         return d > 1.0E-6 ? new double[]{v[0] / d, v[1] / d, v[2] / d} : new double[]{0.0, 0.0, -1.0};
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
