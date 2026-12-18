package com.blockclover.client.magic.vfx;

import com.blockclover.client.magic.CloverCastRig;
import com.blockclover.combat.BoltScaleRules;
import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveDef;
import com.blockclover.magic.CloverMoveMotion;
import java.util.List;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;

public record CloverMoveCoreVfxSource(CloverMoveDef move, CloverMoveCore.Env env, CloverMoveMotion motion, @Nullable Predicate<CloverMoveDef.Layer> only)
   implements CloverVfxSource {
   public CloverMoveCoreVfxSource(CloverMoveDef move, CloverMoveCore.Env env, CloverMoveMotion motion) {
      this(move, env, motion, null);
   }

   @Override
   public void evaluate(double tick, CloverVfxSource.Sink sink) {
      if (this.env instanceof CloverCastRig rig) {
         rig.beginFrame();
      }

      if ("yuno_towering_tornado".equals(this.move.id()) && this.env instanceof CloverCastRig rig) {
         walk(this.move.id(), CloverYunoTornadoClock.evaluate(this.move, tick, rig, this.motion, this.only), sink, null);
      } else {
         walk(this.move.id(), CloverMoveCore.evaluate(this.move, tick, this.env, this.motion, this.only).layers(), sink, null);
      }
   }

   static void walk(List<CloverMoveCore.LayerState> layers, CloverVfxSource.Sink sink) {
      walk("", layers, sink, null);
   }

   static void walk(List<CloverMoveCore.LayerState> layers, CloverVfxSource.Sink sink, @Nullable int[] atlasSlots) {
      walk("", layers, sink, atlasSlots);
   }

   static void walk(String moveId, List<CloverMoveCore.LayerState> layers, CloverVfxSource.Sink sink, @Nullable int[] atlasSlots) {
      double pScale = moveId.isEmpty() ? 1.0 : BoltScaleRules.particleScale(moveId);

      for (int i = 0; i < layers.size(); i++) {
         CloverMoveCore.LayerState s = layers.get(i);
         if (s != null && s.visible()) {
            int slot = atlasSlots == null ? i : atlasSlots[i];
            double mScale = moveId.isEmpty() ? 1.0 : BoltScaleRules.modelScale(moveId, s.id());
            walkOne(s, slot, sink, mScale, pScale);
         }
      }
   }

   static void walkOne(CloverMoveCore.LayerState s, int slot, CloverVfxSource.Sink sink) {
      walkOne(s, slot, sink, 1.0, 1.0);
   }

   static void walkOne(CloverMoveCore.LayerState s, int slot, CloverVfxSource.Sink sink, double modelScale, double particleScale) {
      try {
         if (s.recipientEyeFade() > 0.0) {
            sink.recipientEyeFadeHint(s.recipientEyeFade());
         }

         String var7 = s.kind();
         switch (var7) {
            case "emitter":
               for (CloverMoveCore.Particle q : s.particles()) {
                  int sizePx = (int)Math.max(1L, Math.round(q.sizePx() * particleScale));
                  sink.particle(
                     slot,
                     q.pos()[0],
                     q.pos()[1],
                     q.pos()[2],
                     sizePx,
                     q.frame(),
                     q.palA(),
                     q.palB(),
                     q.mix(),
                     q.shift(),
                     q.dissolve(),
                     q.seed(),
                     Math.max(0, q.rot()),
                     q.span()
                  );
               }
               break;
            case "sprite":
               boolean span = s.span() != null;
               sink.sprite(
                  slot,
                  s.pos()[0],
                  s.pos()[1],
                  s.pos()[2],
                  (int)Math.round(s.sizePx()[0]),
                  (int)Math.round(s.sizePx()[1]),
                  s.frame(),
                  s.palA(),
                  s.palB(),
                  s.mix(),
                  s.shift(),
                  s.dissolve(),
                  span,
                  span ? s.span()[0] : 0.0,
                  span ? s.span()[1] : 0.0,
                  span ? s.span()[2] : 0.0,
                  Double.isNaN(s.revealed()) ? 1.0 : s.revealed()
               );
               break;
            case "model":
               model(s, slot, sink, s.dissolve(), modelScale);
               break;
            case "screen":
               sink.screen(slot, s.pos()[0], s.pos()[1], s.pos()[2], s.mode(), s.intensity(), s.falloff()[0], s.falloff()[1], s.rays());
               break;
            case "bookAura":
               sink.bookAura(slot, s.element(), s.strength());
         }
      } finally {
         sink.viewerHint(0.0, false);
      }
   }

   static void model(CloverMoveCore.LayerState s, int slot, CloverVfxSource.Sink sink, double dissolve) {
      model(s, slot, sink, dissolve, 1.0);
   }

   static void model(CloverMoveCore.LayerState s, int slot, CloverVfxSource.Sink sink, double dissolve, double scaleMul) {
      boolean facing = s.facing() != null;
      if (s.blend() != null) {
         sink.frameBlend(s.blend().nextFrame(), s.blend().amount());
      }

      sink.model(
         slot,
         s.pos()[0],
         s.pos()[1],
         s.pos()[2],
         s.rotation()[0],
         s.rotation()[1],
         s.rotation()[2],
         facing,
         facing ? s.facing()[0] : 0.0,
         facing ? s.facing()[1] : 0.0,
         facing ? s.facing()[2] : 0.0,
         s.scale() * scaleMul,
         s.clip(),
         s.clipTime(),
         s.frame(),
         s.palA(),
         s.palB(),
         s.mix(),
         s.shift(),
         dissolve
      );
   }
}
