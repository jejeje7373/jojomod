package com.blockclover.relic.spell;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;

public final class SkySpearThunderfallRules {
   public static final String MOVE = "scroll_sky_spear_thunderfall";
   public static final int EMERGE = 12;
   public static final int MARK = 20;
   public static final int FOLLOW = 12;
   public static final int WARN = 8;
   public static final int LOCK = 32;
   public static final int IMPACT = 40;
   public static final double RANGE = 20.0;
   public static final double RADIUS = 1.5;
   public static final float DAMAGE = 20.0F;
   public static final double RING = 4.0;
   public static final double SLOW = 0.4;
   public static final int SLOW_TICKS = 40;
   public static final int LEAD_TICKS = 6;
   public static final int LEAD_OVER = 3;
   public static final double LEAD_MAX = 0.45;
   public static final double CLOUD_Y = 11.0;
   public static final double CLOUD_MIN = 3.0;
   public static final int FALL = 2;
   public static final int STAND = 12;
   public static final double RING_UP = 1.5;
   public static final double RING_DOWN = 1.0;
   public static final double SPEAR_DOWN = 1.0;

   private SkySpearThunderfallRules() {
   }

   public static SkySpearThunderfallRules.Timeline timeline(int start) {
      return timeline(start, SkySpearThunderfallRules.Params.DEFAULT);
   }

   public static SkySpearThunderfallRules.Timeline timeline(int start, SkySpearThunderfallRules.Params p) {
      return new SkySpearThunderfallRules.Timeline(
         start, start + p.emerge(), start + p.mark(), start + p.lock(), start + p.impact(), start + p.impact() + p.slowTicks()
      );
   }

   private static boolean isFoe(SkySpearThunderfallRules.Body b, SkySpearThunderfallRules.Body caster) {
      return b != null && b.alive() && !b.id().equals(caster.id()) && (caster.team() == null || !caster.team().equals(b.team()));
   }

   private static double level(double[] a, double[] b) {
      return Math.hypot(a[0] - b[0], a[2] - b[2]);
   }

   public static double[] led(double[] now, double[] before) {
      return led(now, before, SkySpearThunderfallRules.Params.DEFAULT);
   }

   public static double[] led(double[] now, double[] before, SkySpearThunderfallRules.Params p) {
      double vx = (now[0] - before[0]) / p.leadOver();
      double vz = (now[2] - before[2]) / p.leadOver();
      double v = Math.hypot(vx, vz);
      double s = v > p.leadMax() ? p.leadMax() / v : 1.0;
      vx *= s;
      vz *= s;
      return new double[]{now[0] + vx * p.leadTicks(), now[1], now[2] + vz * p.leadTicks()};
   }

   public static double[] inRange(double[] casterPos, double[] point) {
      return inRange(casterPos, point, SkySpearThunderfallRules.Params.DEFAULT);
   }

   public static double[] inRange(double[] casterPos, double[] point, SkySpearThunderfallRules.Params p) {
      double dx = point[0] - casterPos[0];
      double dz = point[2] - casterPos[2];
      double d = Math.hypot(dx, dz);
      double s = d > p.range() ? p.range() / d : 1.0;
      return new double[]{casterPos[0] + dx * s, point[1], casterPos[2] + dz * s};
   }

   public static SkySpearThunderfallRules.Target acquire(
      SkySpearThunderfallRules.Body caster, SkySpearThunderfallRules.Aim aim, List<SkySpearThunderfallRules.Body> bodies
   ) {
      return acquire(caster, aim, bodies, SkySpearThunderfallRules.Params.DEFAULT);
   }

   public static SkySpearThunderfallRules.Target acquire(
      SkySpearThunderfallRules.Body caster, SkySpearThunderfallRules.Aim aim, List<SkySpearThunderfallRules.Body> bodies, SkySpearThunderfallRules.Params p
   ) {
      SkySpearThunderfallRules.Body matched = null;
      if (aim.bodyId() != null) {
         for (SkySpearThunderfallRules.Body b : bodies) {
            if (aim.bodyId().equals(b.id())) {
               matched = b;
               break;
            }
         }
      }

      return isFoe(matched, caster) && level(matched.pos(), caster.pos()) <= p.range()
         ? SkySpearThunderfallRules.Target.entity(matched.id())
         : SkySpearThunderfallRules.Target.ground(inRange(caster.pos(), aim.point(), p));
   }

   public static double[] spotAt(
      int tick,
      SkySpearThunderfallRules.Timeline tl,
      SkySpearThunderfallRules.Target target,
      SkySpearThunderfallRules.Body caster,
      IntFunction<double[]> trail,
      SkySpearThunderfallRules.World world
   ) {
      return spotAt(tick, tl, target, caster, trail, world, SkySpearThunderfallRules.Params.DEFAULT);
   }

   public static double[] spotAt(
      int tick,
      SkySpearThunderfallRules.Timeline tl,
      SkySpearThunderfallRules.Target target,
      SkySpearThunderfallRules.Body caster,
      IntFunction<double[]> trail,
      SkySpearThunderfallRules.World world,
      SkySpearThunderfallRules.Params p
   ) {
      if (target.spot() != null) {
         return target.spot();
      } else {
         int k = Math.min(tick, tl.lock());
         double[] now = trail.apply(k);

         while (now == null && k > tl.mark()) {
            now = trail.apply(--k);
         }

         if (now == null) {
            return null;
         } else {
            double[] before = trail.apply(k - p.leadOver());
            double[] ledPos = inRange(caster.pos(), led(now, before != null ? before : now, p), p);
            Double y = world != null ? world.floor(ledPos[0], ledPos[2], now[1] + 0.6) : null;
            return new double[]{ledPos[0], y != null ? y : now[1], ledPos[2]};
         }
      }
   }

   public static Double cloudHeight(double[] spot, SkySpearThunderfallRules.World world) {
      return cloudHeight(spot, world, SkySpearThunderfallRules.Params.DEFAULT);
   }

   public static Double cloudHeight(double[] spot, SkySpearThunderfallRules.World world, SkySpearThunderfallRules.Params p) {
      Double top = world.ceiling(spot[0], spot[2], spot[1]);
      double room = top == null ? p.cloudY() : Math.min(p.cloudY(), top - spot[1] - 0.5);
      return room < p.cloudMin() ? null : room;
   }

   public static SkySpearThunderfallRules.Warning warning(int tick, SkySpearThunderfallRules.Timeline tl, double[] spot, String viewerId, String casterId) {
      return warning(tick, tl, spot, viewerId, casterId, SkySpearThunderfallRules.Params.DEFAULT);
   }

   public static SkySpearThunderfallRules.Warning warning(
      int tick, SkySpearThunderfallRules.Timeline tl, double[] spot, String viewerId, String casterId, SkySpearThunderfallRules.Params p
   ) {
      return tick >= tl.mark() && tick < tl.impact() && !casterId.equals(viewerId) && spot != null
         ? new SkySpearThunderfallRules.Warning(spot, p.radius(), p.ring(), tick >= tl.lock(), tl.impact() - tick)
         : null;
   }

   public static List<SkySpearThunderfallRules.Hit> hitsAt(
      int tick, SkySpearThunderfallRules.Timeline tl, double[] spot, List<SkySpearThunderfallRules.Body> bodies, SkySpearThunderfallRules.Body caster
   ) {
      return hitsAt(tick, tl, spot, bodies, caster, 11.0, SkySpearThunderfallRules.Params.DEFAULT);
   }

   public static List<SkySpearThunderfallRules.Hit> hitsAt(
      int tick,
      SkySpearThunderfallRules.Timeline tl,
      double[] spot,
      List<SkySpearThunderfallRules.Body> bodies,
      SkySpearThunderfallRules.Body caster,
      double cloud,
      SkySpearThunderfallRules.Params p
   ) {
      List<SkySpearThunderfallRules.Hit> out = new ArrayList<>();
      if (tick == tl.impact() && spot != null) {
         for (SkySpearThunderfallRules.Body b : bodies) {
            if (isFoe(b, caster)) {
               double d = level(b.pos(), spot);
               double dy = b.pos()[1] - spot[1];
               if (d <= p.radius() && dy >= -p.spearDown() && dy <= cloud) {
                  out.add(new SkySpearThunderfallRules.Hit(b.id(), p.damage(), p.slow(), p.slowTicks(), SkySpearThunderfallRules.HitKind.SPEAR));
               } else if (d <= p.ring() && dy >= -p.ringDown() && dy <= p.ringUp()) {
                  out.add(new SkySpearThunderfallRules.Hit(b.id(), 0.0F, p.slow(), p.slowTicks(), SkySpearThunderfallRules.HitKind.SHOCK));
               }
            }
         }

         return out;
      } else {
         return out;
      }
   }

   public static Double spearHeightAt(double castTick) {
      double u = (castTick - 38.0) / 2.0;
      return !(u < 0.0) && !(castTick > 52.0) ? 11.0 * Math.pow(1.0 - Math.min(1.0, u), 1.6) : null;
   }

   public record Aim(double[] point, String bodyId) {
      public Aim(double[] point) {
         this(point, null);
      }
   }

   public record Body(String id, double[] pos, String team, boolean alive) {
      public Body(String id, double[] pos) {
         this(id, pos, null, true);
      }

      public Body(String id, double[] pos, String team) {
         this(id, pos, team, true);
      }
   }

   public record Hit(String id, float damage, double slow, int slowTicks, SkySpearThunderfallRules.HitKind kind) {
   }

   public static enum HitKind {
      SPEAR,
      SHOCK;
   }

   public record Lead(int ticks, int over, double maxSpeed) {
      public static final SkySpearThunderfallRules.Lead DEFAULT = new SkySpearThunderfallRules.Lead(6, 3, 0.45);
      public static final Codec<SkySpearThunderfallRules.Lead> CODEC = RecordCodecBuilder.create(
         i -> i.group(
               Codec.INT.fieldOf("ticks").forGetter(SkySpearThunderfallRules.Lead::ticks),
               Codec.INT.fieldOf("over").forGetter(SkySpearThunderfallRules.Lead::over),
               Codec.DOUBLE.fieldOf("maxSpeed").forGetter(SkySpearThunderfallRules.Lead::maxSpeed)
            )
            .apply(i, SkySpearThunderfallRules.Lead::new)
      );
   }

   public record Params(
      int emerge,
      int mark,
      int follow,
      int warn,
      double range,
      double radius,
      float damage,
      double ring,
      double slow,
      int slowTicks,
      SkySpearThunderfallRules.Lead lead,
      SkySpearThunderfallRules.Vertical vertical
   ) {
      public static final SkySpearThunderfallRules.Params DEFAULT = new SkySpearThunderfallRules.Params(
         12, 20, 12, 8, 20.0, 1.5, 20.0F, 4.0, 0.4, 40, SkySpearThunderfallRules.Lead.DEFAULT, SkySpearThunderfallRules.Vertical.DEFAULT
      );
      public static final Codec<SkySpearThunderfallRules.Params> CODEC = RecordCodecBuilder.create(
         i -> i.group(
               Codec.INT.fieldOf("emerge").forGetter(SkySpearThunderfallRules.Params::emerge),
               Codec.INT.fieldOf("mark").forGetter(SkySpearThunderfallRules.Params::mark),
               Codec.INT.fieldOf("follow").forGetter(SkySpearThunderfallRules.Params::follow),
               Codec.INT.fieldOf("warn").forGetter(SkySpearThunderfallRules.Params::warn),
               Codec.DOUBLE.fieldOf("range").forGetter(SkySpearThunderfallRules.Params::range),
               Codec.DOUBLE.fieldOf("radius").forGetter(SkySpearThunderfallRules.Params::radius),
               Codec.FLOAT.fieldOf("damage").forGetter(SkySpearThunderfallRules.Params::damage),
               Codec.DOUBLE.fieldOf("ring").forGetter(SkySpearThunderfallRules.Params::ring),
               Codec.DOUBLE.fieldOf("slow").forGetter(SkySpearThunderfallRules.Params::slow),
               Codec.INT.fieldOf("slowTicks").forGetter(SkySpearThunderfallRules.Params::slowTicks),
               SkySpearThunderfallRules.Lead.CODEC.fieldOf("lead").forGetter(SkySpearThunderfallRules.Params::lead),
               SkySpearThunderfallRules.Vertical.CODEC.fieldOf("vertical").forGetter(SkySpearThunderfallRules.Params::vertical)
            )
            .apply(i, SkySpearThunderfallRules.Params::new)
      );

      public int lock() {
         return this.mark + this.follow;
      }

      public int impact() {
         return this.lock() + this.warn;
      }

      public int leadTicks() {
         return this.lead.ticks();
      }

      public int leadOver() {
         return this.lead.over();
      }

      public double leadMax() {
         return this.lead.maxSpeed();
      }

      public double cloudY() {
         return this.vertical.cloudY();
      }

      public double cloudMin() {
         return this.vertical.cloudMin();
      }

      public double ringUp() {
         return this.vertical.ringUp();
      }

      public double ringDown() {
         return this.vertical.ringDown();
      }

      public double spearDown() {
         return this.vertical.spearDown();
      }
   }

   public record Target(String id, double[] spot) {
      public static SkySpearThunderfallRules.Target entity(String id) {
         return new SkySpearThunderfallRules.Target(id, null);
      }

      public static SkySpearThunderfallRules.Target ground(double[] spot) {
         return new SkySpearThunderfallRules.Target(null, spot);
      }
   }

   public record Timeline(int start, int release, int mark, int lock, int impact, int slowEnd) {
   }

   public record Vertical(double cloudY, double cloudMin, double ringUp, double ringDown, double spearDown) {
      public static final SkySpearThunderfallRules.Vertical DEFAULT = new SkySpearThunderfallRules.Vertical(11.0, 3.0, 1.5, 1.0, 1.0);
      public static final Codec<SkySpearThunderfallRules.Vertical> CODEC = RecordCodecBuilder.create(
         i -> i.group(
               Codec.DOUBLE.fieldOf("cloudY").forGetter(SkySpearThunderfallRules.Vertical::cloudY),
               Codec.DOUBLE.fieldOf("cloudMin").forGetter(SkySpearThunderfallRules.Vertical::cloudMin),
               Codec.DOUBLE.fieldOf("ringUp").forGetter(SkySpearThunderfallRules.Vertical::ringUp),
               Codec.DOUBLE.fieldOf("ringDown").forGetter(SkySpearThunderfallRules.Vertical::ringDown),
               Codec.DOUBLE.fieldOf("spearDown").forGetter(SkySpearThunderfallRules.Vertical::spearDown)
            )
            .apply(i, SkySpearThunderfallRules.Vertical::new)
      );
   }

   public record Warning(double[] centre, double radius, double ring, boolean locked, int hitsIn) {
   }

   public interface World {
      Double floor(double var1, double var3, double var5);

      Double ceiling(double var1, double var3, double var5);
   }
}
