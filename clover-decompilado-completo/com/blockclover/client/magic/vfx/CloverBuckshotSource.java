package com.blockclover.client.magic.vfx;

import com.blockclover.client.magic.CloverCastRig;
import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveDef;
import com.blockclover.magic.CloverMoveMotion;
import com.blockclover.network.CastStartPayload;
import java.util.Arrays;

final class CloverBuckshotSource implements CloverVfxSource {
   private final CastStartPayload cast;
   private final CloverMoveDef def;
   private final CloverCastRig rig;
   private final CloverMoveMotion motion;
   private final int[] piece;
   private final double[] stop = new double[9];

   CloverBuckshotSource(CloverMoveDef def, CloverCastRig rig, CastStartPayload cast) {
      this.cast = cast;
      this.def = def;
      this.rig = rig;
      CloverMoveMotion authored = CloverMoveMotion.forMove(def);
      this.motion = (name, t, ctx) -> {
         if (name.equals("field") && this.allStopped(ctx.start() + t)) {
            return null;
         } else {
            if (name.length() == 2 && (name.charAt(0) == 's' || name.charAt(0) == 'p')) {
               int index = name.charAt(1) - '0';
               if (index >= 0 && index < this.stop.length && ctx.start() + t >= this.stop[index]) {
                  return null;
               }
            }

            return authored.path(name, t, ctx);
         }
      };
      this.piece = new int[def.layers().size()];
      Arrays.fill(this.piece, -1);

      for (CloverMoveDef.Layer layer : def.layers()) {
         String id = layer.id();
         if (id.matches("(shot|pop|pock)_[1-9]")) {
            this.piece[layer.index()] = id.charAt(id.length() - 1) - '1';
         }
      }
   }

   @Override
   public void evaluate(double age, CloverVfxSource.Sink sink) {
      this.rig.beginFrame();

      for (int i = 0; i < this.stop.length; i++) {
         double tick = CloverClashEffects.stoppedAt(this.cast.entityId(), this.cast.moveId(), this.cast.startTick(), i);
         this.stop[i] = Double.isNaN(tick) ? Double.POSITIVE_INFINITY : tick - this.cast.startTick();
      }

      boolean flash = !this.allStopped(age);
      CloverMoveCore.State frame = CloverMoveCore.evaluate(
         this.def,
         age,
         this.rig,
         this.motion,
         l -> (flash || !l.id().equals("chain_flash")) && (this.piece[l.index()] < 0 || age < this.stop[this.piece[l.index()]])
      );
      CloverMoveCoreVfxSource.walk(frame.layers(), sink);
   }

   private boolean allStopped(double tick) {
      for (double at : this.stop) {
         if (tick < at) {
            return false;
         }
      }

      return true;
   }
}
