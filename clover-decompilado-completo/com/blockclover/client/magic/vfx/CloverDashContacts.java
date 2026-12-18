package com.blockclover.client.magic.vfx;

import com.blockclover.client.magic.CloverCastRig;
import com.blockclover.magic.CloverCastRules;
import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveDef;
import com.blockclover.magic.CloverMoveMotion;
import com.blockclover.magic.CloverMoveSpace;
import com.blockclover.network.DashContactPayload;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import net.minecraft.world.phys.Vec3;

public final class CloverDashContacts implements CloverVfxSource {
   private final CloverMoveDef move;
   private final CloverCastRig rig;
   private final CloverMoveMotion motion;
   private final BitSet preview = new BitSet();
   private final List<CloverDashContacts.Emitter> emitters = new ArrayList<>();
   private final List<DashContactPayload> hits = new ArrayList<>();
   private static int confirmed;
   private static int drawn;

   CloverDashContacts(CloverMoveDef move, CloverCastRig rig) {
      this.move = move;
      this.rig = rig;
      this.motion = CloverMoveMotion.forMove(move);
      JsonArray layers = move.json().getAsJsonArray("layers");

      for (CloverMoveDef.Layer l : move.layers()) {
         JsonObject contact = layers.get(l.index()).getAsJsonObject().getAsJsonObject("swordContact");
         if (contact != null) {
            this.preview.set(l.index());
            if (contact.get("source").getAsString().equals(l.id())) {
               JsonArray a = contact.getAsJsonArray("anchor");
               this.emitters.add(new CloverDashContacts.Emitter(l, new Vec3(a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble())));
            }
         }
      }
   }

   static void accept(DashContactPayload hit) {
      CloverActiveCasts.Cast cast = CloverActiveCasts.get(hit.caster());
      if (cast != null
         && cast.startTick() == hit.castStart()
         && cast.source() instanceof CloverDashContacts dash
         && hit.age() >= 0
         && hit.age() <= cast.move().lastTick()
         && CloverCastRules.finite(hit.point())
         && dash.hits.size() < 2048) {
         dash.hits.add(hit);
         confirmed++;
      }
   }

   public static int confirmed() {
      return confirmed;
   }

   public static int drawn() {
      return drawn;
   }

   @Override
   public void evaluate(double tick, CloverVfxSource.Sink sink) {
      this.rig.beginFrame();
      CloverMoveCoreVfxSource.walk(CloverMoveCore.evaluate(this.move, tick, this.rig, this.motion, layer -> !this.preview.get(layer.index())).layers(), sink);
   }

   static void submitted(int count) {
      drawn += count;
   }

   void drawContacts(CloverActiveCasts.Cast cast, double tick, CloverVfxSource.Sink sink) {
      if (!this.hits.isEmpty()) {
         CloverMoveSpace space = new CloverMoveSpace(cast.x(), cast.groundY(), cast.z(), cast.yaw());

         for (DashContactPayload hit : this.hits) {
            double age = tick - hit.age();
            if (!(age < 0.0)) {
               Vec3 at = hit.point();
               double[] local = space.toLab(new double[]{at.x, at.y, at.z});

               for (CloverDashContacts.Emitter e : this.emitters) {
                  CloverMoveDef.Layer l = e.layer();
                  if (!(age > l.end() - l.start() + l.lifetime() + l.lifetimeJitter())) {
                     double x = local[0] - e.previewAnchor().x;
                     double y = local[1] - e.previewAnchor().y - this.rig.feetY();
                     double z = local[2] - e.previewAnchor().z;

                     for (CloverMoveCore.Particle q : CloverMoveCore.emitterParticles(this.move, l, l.start() + age, this.rig, this.motion)) {
                        sink.particle(
                           l.index(),
                           x + q.pos()[0],
                           y + q.pos()[1],
                           z + q.pos()[2],
                           q.sizePx(),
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
                  }
               }
            }
         }
      }
   }

   private record Emitter(CloverMoveDef.Layer layer, Vec3 previewAnchor) {
   }
}
