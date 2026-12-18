package com.blockclover.client.magic.vfx;

import com.blockclover.client.magic.CloverCastRig;
import com.blockclover.combat.FighterWardView;
import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveDef;
import com.blockclover.magic.CloverMoveMotion;
import com.blockclover.network.CastStartPayload;
import java.util.ArrayDeque;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.LivingEntity;

final class BanditRockWallSource implements CloverVfxSource {
   private final CloverMoveDef def;
   private final CloverCastRig rig;
   private final CastStartPayload cast;
   private final CloverMoveMotion motion;
   private final ArrayDeque<BanditRockWallSource.Impact> impacts = new ArrayDeque<>();
   private final double[] strikeBeats;
   private float strength = 1.0F;
   private boolean seenWard;
   private int hits;
   private long lastHit = -1L;
   private double broken = Double.POSITIVE_INFINITY;

   BanditRockWallSource(CloverMoveDef def, CloverCastRig rig, CastStartPayload cast) {
      this.def = def;
      this.rig = rig;
      this.cast = cast;
      this.motion = CloverMoveMotion.forMove(def);
      this.strikeBeats = def.layers()
         .stream()
         .filter(layer -> layer.id().equals("struck_chips"))
         .findFirst()
         .orElseThrow()
         .burst()
         .stream()
         .mapToDouble(CloverMoveDef.Burst::at)
         .toArray();
   }

   private void sample(double tick) {
      ClientLevel level = Minecraft.getInstance().level;
      if (level != null && level.getEntity(this.cast.entityId()) instanceof LivingEntity caster) {
         FighterWardView ward = FighterWardView.of(caster);
         boolean live = ward.entityId() == caster.getId() && ward.start() >= this.cast.startTick();
         boolean thisWard = ward.start() >= this.cast.startTick() && (live || ward.hitAt() >= this.cast.startTick());
         if (thisWard) {
            this.seenWard = true;
         }

         if (thisWard && ward.hitAt() > this.lastHit) {
            this.lastHit = ward.hitAt();
            double at = this.lastHit - this.cast.startTick();
            double birth = this.strikeBeats[this.hits++ % this.strikeBeats.length];
            CloverMoveMotion point = (fn, local, context) -> {
               if (!fn.equals("struck")) {
                  return this.motion.path(fn, local, context);
               } else {
                  double[] foot = this.motion.path("foot", local, context);
                  double[] heading = this.motion.path("heading", local, context);
                  return new double[]{
                     foot[0] + heading[2] * ward.x() + heading[0] * ward.z(), foot[1] + ward.y(), foot[2] - heading[0] * ward.x() + heading[2] * ward.z()
                  };
               }
            };
            this.impacts.add(new BanditRockWallSource.Impact(at, new BanditRockWallSource.ImpactEnv(this.rig, birth), point));
         }

         this.strength = live ? ward.share() : (this.seenWard ? 0.0F : 1.0F);
         if (this.seenWard && !live) {
            this.broken = Math.min(this.broken, thisWard ? ward.hitAt() - this.cast.startTick() : tick);
         }

         while (!this.impacts.isEmpty() && tick - this.impacts.getFirst().at() > 20.0) {
            this.impacts.removeFirst();
         }
      }
   }

   @Override
   public void evaluate(double tick, CloverVfxSource.Sink sink) {
      this.rig.beginFrame();
      this.sample(tick);
      double end = this.def.beat("dissipate");
      double collapse = Math.min(end, this.broken);
      int cracks = this.strength >= 1.0F ? 0 : Math.min(3, (int)Math.ceil(3.0F * (1.0F - this.strength)));

      for (CloverMoveDef.Layer layer : this.def.layers()) {
         String id = layer.id();
         double clock = tick;
         if (id.startsWith("struck_")) {
            for (BanditRockWallSource.Impact hit : this.impacts) {
               CloverMoveCore.LayerState state = CloverMoveCore.evaluateLayer(
                  this.def, layer, hit.env.singleBirth() + tick - hit.at(), hit.env, hit.contact, 2048
               );
               if (state.visible()) {
                  CloverMoveCoreVfxSource.walkOne(state, layer.index(), sink);
               }
            }
         } else {
            if (!id.equals("wall") && !id.startsWith("wall_crack_")) {
               if ((id.equals("rubble") || id.startsWith("fall_") || id.equals("seam")) && tick >= collapse) {
                  clock = tick + (end - collapse);
               }
            } else {
               int stage = id.equals("wall") ? 0 : id.charAt(id.length() - 1) - '0';
               if (tick >= collapse || stage != cracks) {
                  continue;
               }

               clock = Math.min(layer.end() - 0.001, stage == 0 ? tick : Math.max(layer.start(), tick));
            }

            CloverMoveCore.LayerState state = CloverMoveCore.evaluateLayer(this.def, layer, clock, this.rig, this.motion, 2048);
            if (state.visible()) {
               CloverMoveCoreVfxSource.walkOne(state, layer.index(), sink);
            }
         }
      }
   }

   private record Impact(double at, BanditRockWallSource.ImpactEnv env, CloverMoveMotion contact) {
   }

   private record ImpactEnv(CloverCastRig rig, double singleBirth) implements CloverMoveCore.Env {
      @Override
      public CloverMoveCore.Frame frame(String name, double tick) {
         return this.rig.frame(name, tick);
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
      public double feetY() {
         return this.rig.feetY();
      }

      @Override
      public boolean settleOnTerrain() {
         return this.rig.settleOnTerrain();
      }

      @Override
      public double groundY(double x, double z, double y) {
         return this.rig.groundY(x, z, y);
      }
   }
}
