package com.blockclover.client.magic.vfx;

import com.blockclover.client.magic.CloverCastRig;
import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveDef;
import com.blockclover.magic.CloverMoveMotion;
import java.util.List;

final class BanditHazardSource implements CloverVfxSource {
   private final CloverMoveDef def;
   private final CloverCastRig rig;
   private final CloverMoveMotion motion;
   private final List<CloverMoveDef.Layer> layers;
   private final int ember;

   BanditHazardSource(CloverMoveDef def, CloverCastRig rig, CloverMoveMotion motion) {
      this.def = def;
      this.rig = rig;
      this.motion = motion;
      this.ember = def.layers().stream().filter(layer -> layer.id().equals("bind_embers")).mapToInt(CloverMoveDef.Layer::index).findFirst().orElse(-1);
      this.layers = def.layers().stream().filter(layer -> {
         String id = layer.id();
         return id.equals("sheet") || id.equals("rim") || id.startsWith("rope_a_");
      }).toList();
   }

   @Override
   public void evaluate(double tick, CloverVfxSource.Sink sink) {
      this.rig.beginFrame();
      if (this.ember < 0 || Boolean.TRUE.equals(this.rig.bound())) {
         for (CloverMoveDef.Layer layer : this.layers) {
            CloverMoveCore.LayerState state = CloverMoveCore.evaluateLayer(this.def, layer, tick, this.rig, this.motion, 2048);
            if (state.visible()) {
               if (this.ember >= 0) {
                  double[] p = state.pos();
                  sink.sprite(this.ember, p[0], p[1], p[2], 4, 4, 0, null, null, 0.0, 0, 0.0, false, 0.0, 0.0, 0.0, 1.0);
               } else {
                  CloverMoveCoreVfxSource.walkOne(state, layer.index(), sink);
               }
            }
         }
      }
   }
}
