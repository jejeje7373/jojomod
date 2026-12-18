package com.blockclover.magic.motion;

import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveDef;
import com.google.gson.JsonObject;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class CloverTruthAreaMotion {
   public final double tellTick;
   public final double bindTick;
   public final double bloomTick;
   public final double releaseTick;
   public final double lockTick;
   public final double bodyStart;
   public final double openHoldFrom;
   private final double close;
   private final double lightSpeed;
   private final double turnStart;
   private final double turnEase;
   private final double turnSpeed;
   private final CloverTruthAreaMotion.Tail empty;
   private final CloverTruthAreaMotion.Tail ground;
   private final CloverTruthAreaMotion.Tail broken;
   private final int density;
   private final Set<String> field = new HashSet<>();

   public CloverTruthAreaMotion(CloverMoveDef def) {
      JsonObject a = def.json().getAsJsonObject("truthArea");
      JsonObject rim = a.getAsJsonObject("border");
      this.tellTick = n(a, "tellTick");
      this.bindTick = n(a, "bindTick");
      this.bloomTick = n(a, "bloomTick");
      this.releaseTick = n(a, "releaseTick");
      this.lockTick = n(a, "lockTick");
      this.bodyStart = n(a, "bodyStart");
      this.openHoldFrom = n(a, "openHoldFrom");
      this.close = def.beat("dissipate");
      this.density = def.density();
      this.lightSpeed = n(rim, "degreesPerTick");
      this.turnStart = n(rim, "turnStart");
      this.turnEase = n(rim, "turnEase");
      this.turnSpeed = n(rim, "turnDegreesPerTick");
      this.empty = new CloverTruthAreaMotion.Tail(rim.getAsJsonObject("empty"));
      this.ground = new CloverTruthAreaMotion.Tail(rim.getAsJsonObject("ground"));
      this.broken = new CloverTruthAreaMotion.Tail(rim.getAsJsonObject("broken"));
      a.getAsJsonArray("fieldLayers").forEach(item -> this.field.add(item.getAsString()));
   }

   private static double n(JsonObject obj, String key) {
      return obj.get(key).getAsDouble();
   }

   private static double or(double first, double fallback) {
      return Double.isNaN(first) ? fallback : first;
   }

   public boolean isField(String id) {
      return this.field.contains(id);
   }

   private double release(CloverTruthAreaMotion.Sprout s) {
      return Math.max(s.bind + this.bloomTick - this.bindTick, or(s.end, s.bindEnd));
   }

   public double bodyTick(CloverTruthAreaMotion.Sprout s, double now) {
      double bloom = s.bind + this.bloomTick - this.bindTick;
      double release = this.release(s);
      if (now <= bloom) {
         return this.bodyStart + now - s.bind;
      } else {
         return now >= release ? this.close + now - release : this.openHoldFrom + (this.close - this.openHoldFrom) * (now - bloom) / (release - bloom);
      }
   }

   public CloverTruthAreaMotion.Border border(double finish, List<CloverTruthAreaMotion.Sprout> sprouts) {
      double wilt = finish + this.empty.hold;
      double clear = wilt + this.empty.wilt;

      for (CloverTruthAreaMotion.Sprout s : sprouts) {
         CloverTruthAreaMotion.Tail tail = Double.isNaN(s.broken) ? this.ground : this.broken;
         double start = or(s.broken, this.release(s)) + tail.hold;
         if (start + tail.wilt >= clear) {
            wilt = start;
            clear = start + tail.wilt;
         }
      }

      return new CloverTruthAreaMotion.Border(wilt, clear);
   }

   public static boolean planted(String id) {
      return id.equals("field_rim") || id.equals("field_flowers") || id.equals("rim_light") || id.equals("meadow_leaves") || id.equals("meadow_flowers");
   }

   public CloverMoveCore.LayerState borderLayer(CloverMoveCore.LayerState s, double fieldTick, double now, CloverTruthAreaMotion.Border b) {
      if (!s.visible()) {
         return s;
      } else {
         String id = s.id();
         String clip = s.clip();
         double dissolved = s.dissolve();
         double clipTime = s.clipTime();
         if (planted(id) && fieldTick >= this.bindTick) {
            if (now >= b.clearAt) {
               return null;
            }

            if (now > b.wiltAt) {
               double wilt = (now - b.wiltAt) / (b.clearAt - b.wiltAt);
               dissolved = CloverMoveCore.round6(wilt * wilt);
               if (id.equals("field_flowers") || id.equals("meadow_flowers")) {
                  clip = "wilt";
                  clipTime = CloverMoveCore.round6(0.7 * wilt);
               }
            }
         }

         double[] rotation = s.rotation();
         double[] span = s.span();
         if (!id.equals("meadow_leaves") && !id.equals("meadow_flowers")) {
            double time = Math.max(0.0, fieldTick - this.turnStart);
            double turn = this.turnSpeed * (time < this.turnEase ? time * time / (2.0 * this.turnEase) : time - this.turnEase / 2.0);
            if (s.kind().equals("model")) {
               rotation = new double[]{rotation[0], CloverMoveCore.round6(-turn), rotation[2]};
            } else {
               boolean light = id.equals("rim_light") || id.equals("aim_light");
               if (light || turn > 0.0 && !id.equals("tell_intent")) {
                  double angle = Math.toRadians(light ? fieldTick * this.lightSpeed : turn);
                  double d = s.sizePx()[0] / this.density;
                  span = new double[]{CloverMoveCore.round6(Math.sin(angle) * d), 0.0, CloverMoveCore.round6(-Math.cos(angle) * d)};
               }
            }
         }

         return new CloverMoveCore.LayerState(
            id,
            s.kind(),
            s.texture(),
            true,
            s.pos(),
            s.frame(),
            s.palA(),
            s.palB(),
            s.mix(),
            s.shift(),
            dissolved,
            s.sizePx(),
            span,
            s.revealed(),
            rotation,
            s.scale(),
            s.facing(),
            clip,
            clipTime,
            s.count(),
            s.particles(),
            s.mode(),
            s.intensity(),
            s.falloff(),
            s.rays(),
            s.element(),
            s.strength(),
            s.blend()
         );
      }
   }

   public record Border(double wiltAt, double clearAt) {
   }

   public record Sprout(double bind, double bindEnd, double bloom, double broken, double end) {
   }

   private record Tail(double hold, double wilt) {
      Tail(JsonObject object) {
         this(CloverTruthAreaMotion.n(object, "holdTicks"), CloverTruthAreaMotion.n(object, "wiltTicks"));
      }
   }
}
