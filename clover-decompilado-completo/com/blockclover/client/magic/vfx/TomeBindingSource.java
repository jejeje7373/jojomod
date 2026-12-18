package com.blockclover.client.magic.vfx;

import com.blockclover.client.magic.CloverCastRig;
import com.blockclover.client.relic.ClientTomeBinding;
import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveDef;
import com.blockclover.magic.CloverMoveMotion;
import com.blockclover.magic.CloverMoveSpace;
import com.blockclover.magic.motion.TomeBindingEnv;
import com.blockclover.network.CastStartPayload;
import com.blockclover.relic.net.TomeBindingPayload;
import com.blockclover.skill.SkillBuild;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class TomeBindingSource implements CloverVfxSource {
   private static final Set<String> GONE_LAYERS = Set.of(
      "seal_fade", "spike_fall", "spike_rust", "scrape_fade", "plate_fall", "ring_fall", "bind_fall", "fall_rust", "fall_shards", "shell_rust"
   );
   private final CloverMoveDef def;
   private final CloverCastRig rig;
   private final CastStartPayload cast;
   private final TomeBindingSource.BindingEnv env;
   private final CloverMoveMotion motion;
   private final CloverMoveCoreVfxSource mainSource;
   private final CloverMoveCoreVfxSource goneSource;
   @Nullable
   private final CloverMoveDef.Layer bindTemplate;
   @Nullable
   private final CloverMoveDef.Layer scrapeTemplate;
   @Nullable
   private final CloverMoveDef.Layer clawTemplate;
   @Nullable
   private final CloverMoveDef.Layer plateTemplate;
   @Nullable
   private final CloverMoveDef.Layer ringTemplate;
   @Nullable
   private TomeBindingPayload state;
   private boolean seen;
   private int currentShift;

   TomeBindingSource(CloverMoveDef def, CloverCastRig rig, CastStartPayload cast) {
      this.def = def;
      this.rig = rig;
      this.cast = cast;
      this.env = new TomeBindingSource.BindingEnv(rig, this);
      this.motion = CloverMoveMotion.forMove(def);
      this.mainSource = new CloverMoveCoreVfxSource(def, this.env, this.motion, l -> !isGoneLayer(l));
      this.goneSource = new CloverMoveCoreVfxSource(def, this.env, this.motion, this::goneVisible);
      this.bindTemplate = findLayer(def, "bind");
      this.scrapeTemplate = findLayer(def, "scrape");
      this.clawTemplate = findLayer(def, "claw");
      this.plateTemplate = findLayer(def, "plate");
      this.ringTemplate = findLayer(def, "ring");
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

   private static boolean isGoneLayer(CloverMoveDef.Layer layer) {
      String id = layer.id();
      if (GONE_LAYERS.contains(id)) {
         return true;
      } else {
         for (String prefix : GONE_LAYERS) {
            if (id.startsWith(prefix + "_")) {
               return true;
            }
         }

         return false;
      }
   }

   private boolean goneVisible(CloverMoveDef.Layer layer) {
      return this.state != null && this.state.finishedAt() >= 0 && isGoneLayer(layer);
   }

   @Override
   public void evaluate(double tick, CloverVfxSource.Sink sink) {
      this.state = ClientTomeBinding.state(this.cast.entityId(), this.cast.startTick());
      if (this.state != null) {
         this.seen = true;
      } else if (this.seen) {
         return;
      }

      this.rig.beginFrame();
      int slamShift = this.state != null && this.state.slamTick() > 22 ? this.state.slamTick() - 22 : 0;
      int shift = 0;
      if (this.state != null && tick >= this.state.slamTick()) {
         double rel = tick - slamShift;
         if (!(rel > 70.0) || this.state.finishedAt() >= 0 && !(tick < this.state.finishedAt())) {
            shift = slamShift;
         } else {
            int extra = (int)Math.floor(rel - 54.0) / 16 * 16;
            shift = slamShift + extra;
         }
      }

      this.currentShift = shift;
      double evalTick = tick - shift;
      this.mainSource.evaluate(evalTick, sink);
      if (this.state != null && this.state.chains().size() > 1) {
         this.emitExtraChains(evalTick, sink);
      }

      if (this.state != null && this.state.finishedAt() >= 0 && tick >= this.state.finishedAt()) {
         this.currentShift = slamShift;
         double goneTick = this.def.beat("dissipate") + (tick - this.state.finishedAt());
         this.goneSource.evaluate(goneTick, sink);
      }
   }

   boolean finished(long now) {
      TomeBindingPayload p = ClientTomeBinding.state(this.cast.entityId(), this.cast.startTick());
      if (p != null) {
         if (p.gone()) {
            return true;
         } else {
            return p.finishedAt() >= 0 ? now - this.cast.startTick() > p.finishedAt() + 18L : now - this.cast.startTick() > 220L;
         }
      } else {
         return this.seen ? true : now - this.cast.startTick() > this.def.lastTick() + 1.0;
      }
   }

   private void emitExtraChains(double tick, CloverVfxSource.Sink sink) {
      if (this.state != null) {
         int n = this.state.chains().size();

         for (int c = 1; c < n; c++) {
            this.emitChainModel(this.bindTemplate, c, -1, false, tick, sink);
            this.emitChainModel(this.scrapeTemplate, c, -1, false, tick, sink);
         }

         for (int c = 3; c < n; c++) {
            this.emitChainModel(this.clawTemplate, c, -1, false, tick, sink);

            for (int j = 0; j < 15; j++) {
               this.emitChainModel(j % 2 == 0 ? this.plateTemplate : this.ringTemplate, c, j, j % 2 != 0, tick, sink);
            }
         }
      }
   }

   private void emitChainModel(@Nullable CloverMoveDef.Layer template, int chainIdx, int linkIdx, boolean odd, double tick, CloverVfxSource.Sink sink) {
      if (template != null && !(tick < template.start()) && !(tick >= template.end())) {
         double local = tick - template.start();
         JsonObject pj = new JsonObject();
         pj.addProperty("chain", chainIdx);
         pj.addProperty("k", chainIdx);
         if (linkIdx >= 0) {
            pj.addProperty("link", linkIdx);
         }

         if (odd) {
            pj.addProperty("odd", true);
         }

         CloverMoveMotion.Context ctx = new CloverMoveMotion.Context(
            template.start(), template.end(), this.def, new CloverMoveDef.Params(pj), this.env, template.index()
         );
         double[] pos = this.motion.path(template.anchor().substring("path:".length()), local, ctx);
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
            double roll = odd ? Math.PI / 2 : 0.0;
            double scale = template.scalePath() != null ? this.motion.scale(template.scalePath(), local, ctx) : 1.0;
            CloverMoveMotion.Look look = template.lookPath() != null ? this.motion.look(template.lookPath(), local, ctx) : new CloverMoveMotion.Look(0, 0.0);
            int frame = look.frame() != null ? look.frame() : 0;
            double dissolve = look.dissolve() != null ? look.dissolve() : 0.0;
            sink.model(template.index(), pos[0], pos[1], pos[2], 0.0, 0.0, 0.0, true, yaw, pitch, roll, scale, "", 0.0, frame, "", "", 0.0, 0, dissolve);
         }
      }
   }

   public static void sync(TomeBindingPayload p) {
      CloverActiveCasts.Cast main = CloverActiveCasts.get(p.caster(), p.castStart(), "tome_binding");
      if (main != null && main.source() instanceof TomeBindingSource) {
         ClientLevel level = Minecraft.getInstance().level;
         boolean slammed = !p.chains().isEmpty() || p.finishedAt() >= 0 || level != null && level.getGameTime() - p.castStart() >= p.slamTick();
         if (slammed && CloverActiveCasts.get(p.caster()) == main) {
            CloverActiveCasts.remove(p.caster(), p.castStart());
            CloverActiveCasts.resume(main);
         }
      }
   }

   public static void drop(int caster, long castStart) {
      CloverActiveCasts.remove(caster, castStart);
   }

   private static final class BindingEnv implements CloverMoveCore.Env, TomeBindingEnv {
      private final CloverCastRig rig;
      private final TomeBindingSource owner;

      BindingEnv(CloverCastRig rig, TomeBindingSource owner) {
         this.rig = rig;
         this.owner = owner;
      }

      @Override
      public boolean liveBinding() {
         return true;
      }

      @Nullable
      @Override
      public TomeBindingEnv.Anchor bindingAnchor() {
         TomeBindingPayload p = this.owner.state;
         if (p != null && !p.gone()) {
            CloverMoveSpace space = this.rig.space();
            int shift = this.owner.currentShift;
            double[] pos = space.toLab(new double[]{p.anchorX(), p.anchorY(), p.anchorZ()});
            double[] fromUp = new double[]{pos[0], pos[1] + 1.0, pos[2]};
            ClientLevel level = Minecraft.getInstance().level;
            float pt = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
            List<TomeBindingEnv.Chain> chains = new ArrayList<>(p.chains().size());

            for (TomeBindingPayload.Chain c : p.chains()) {
               double[] to = space.toLab(new double[]{c.toX(), c.toY() + 1.0, c.toZ()});
               double[] dragFrom = space.toLab(new double[]{c.dragFromX(), c.dragFromY(), c.dragFromZ()});
               double[] dragTo = space.toLab(new double[]{c.dragToX(), c.dragToY(), c.dragToZ()});
               double[] feet = dragTo;
               Entity target = level == null ? null : level.getEntity(c.targetEntityId());
               if (target != null && target.isAlive()) {
                  Vec3 ep = target.getPosition(pt);
                  feet = space.toLab(new double[]{ep.x, ep.y, ep.z});
               }

               chains.add(
                  new TomeBindingEnv.Chain(
                     c.index(),
                     c.phase() & 255,
                     c.launchTick() - shift,
                     c.arriveTick() - shift,
                     c.dragStartTick() >= 0 ? c.dragStartTick() - shift : -1,
                     c.dragEndTick() >= 0 ? c.dragEndTick() - shift : -1,
                     c.rootUntilTick() >= 0 ? c.rootUntilTick() - shift : -1,
                     c.endedAtTick() >= 0 ? c.endedAtTick() - shift : -1,
                     c.blocked(),
                     fromUp,
                     to,
                     dragFrom,
                     dragTo,
                     feet
                  )
               );
            }

            return new TomeBindingEnv.Anchor(pos, null, p.leaveTick() - shift, p.slamTick() - shift, p.finishedAt() >= 0 ? p.finishedAt() - shift : -1, chains);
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
