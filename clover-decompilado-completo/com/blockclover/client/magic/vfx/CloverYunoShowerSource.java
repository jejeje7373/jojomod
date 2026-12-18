package com.blockclover.client.magic.vfx;

import com.blockclover.aim.SpellClip;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.CloverCastRig;
import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveDef;
import com.blockclover.magic.CloverMoveSpace;
import com.blockclover.magic.motion.YunoWindBladesMotion;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.YunoKnifePayload;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import org.jspecify.annotations.Nullable;

public final class CloverYunoShowerSource implements CloverVfxSource, CloverMoveCore.Env {
   public static final String MOVE = "yuno_wind_blades_shower";
   private final CloverMoveDef def;
   private final CloverCastRig rig;
   private final CastStartPayload cast;
   private final CloverMoveSpace fixed;
   private final CastStartPayload[] history = new CastStartPayload[96];
   private final YunoWindBladesMotion motion = new YunoWindBladesMotion();
   private final YunoWindBladesMotion.Shot[] shots = new YunoWindBladesMotion.Shot[60];
   private final YunoWindBladesMotion.Knife[] cache = new YunoWindBladesMotion.Knife[60];
   private final Map<String, CloverMoveDef.Layer> layers = new HashMap<>();
   private final double[][] formation = new double[60][];
   private int eventKnife = -1;
   private double birth = Double.NaN;
   private double clockShift;
   private CastStartPayload live;
   private int sample = -1;

   CloverYunoShowerSource(CloverMoveDef def, CloverCastRig rig, CastStartPayload cast) {
      this.def = def;
      this.rig = rig;
      this.cast = cast;
      this.live = cast;

      for (CloverMoveDef.Layer layer : def.layers()) {
         this.layers.put(layer.id(), layer);
      }

      this.fixed = new CloverMoveSpace(cast.origin().x, cast.groundY(), cast.origin().z, cast.yaw());
   }

   public static int receivedKnives(int entityId, long start, int contact) {
      CloverActiveCasts.Cast cast = CloverActiveCasts.get(entityId, start, "yuno_wind_blades_shower");
      if (cast != null && cast.source() instanceof CloverYunoShowerSource source) {
         int var11 = 0;

         for (YunoWindBladesMotion.Shot shot : source.shots) {
            if (shot != null && (contact < 0 || contact == shot.contact())) {
               var11++;
            }
         }

         return var11;
      } else {
         return 0;
      }
   }

   public static void accept(YunoKnifePayload packet) {
      CloverActiveCasts.Cast cast = CloverActiveCasts.get(packet.casterId(), packet.start(), "yuno_wind_blades_shower");
      if (cast != null && cast.source() instanceof CloverYunoShowerSource source) {
         for (YunoKnifePayload.Knife k : packet.knives()) {
            source.shots[k.index()] = new YunoWindBladesMotion.Shot(
               source.local(k.origin()), source.local(k.end()), k.flightRange(), k.contact(), k.impactAge()
            );
         }
      }
   }

   public double travelTick() {
      return this.def.beat("travel");
   }

   @Nullable
   public Vec3 knifeSoundPosition(int n, double castAge) {
      if (n >= 0 && n < this.shots.length && this.shots[n] != null) {
         YunoWindBladesMotion.Shot shot = this.shots[n];
         double age = Math.max(0.0, castAge - this.def.beat("travel") - YunoWindBladesMotion.launchOf(n)) / 8.0;
         double fraction = (age < 0.25 ? 2.0 * age * age : age - 0.125) / 0.875;
         double[] delta = new double[3];

         for (int i = 0; i < 3; i++) {
            delta[i] = shot.end()[i] - shot.origin()[i];
         }

         double line = CloverMoveCore.hypot(delta);
         double distance = fraction * shot.flightRange();
         if (shot.contact() != 0) {
            distance = Math.min(distance, line);
         }

         double[] at = (double[])shot.origin().clone();
         if (line > 0.0) {
            for (int i = 0; i < 3; i++) {
               at[i] += delta[i] * distance / line;
            }
         }

         at = this.fixed.toWorld(at);
         return new Vec3(at[0], at[1], at[2]);
      } else {
         return null;
      }
   }

   private double[] local(Vec3 p) {
      return this.fixed.toLab(new double[]{p.x, p.y, p.z});
   }

   @Override
   public void evaluate(double tick, CloverVfxSource.Sink sink) {
      CastStartPayload now = ClientCasts.current(this.cast.entityId(), this.cast.startTick(), "yuno_wind_blades_shower");
      if (now != null) {
         this.live = now;
      }

      int age = Math.clamp((long)((int)Math.floor(tick)), 0, this.history.length - 1);

      for (int k = this.sample + 1; k <= age; k++) {
         this.history[k] = this.live;
      }

      this.sample = Math.max(this.sample, age);
      Arrays.fill(this.cache, null);
      this.rig.beginFrame();
      int room = 2048;
      double impact = this.def.beat("impact");
      double first = Double.POSITIVE_INFINITY;
      double lastTerminal = 0.0;

      for (int n = 0; n < this.shots.length; n++) {
         YunoWindBladesMotion.Shot shot = this.shots[n];
         if (shot != null && shot.contact() == 1) {
            first = Math.min(first, (double)shot.impactAge());
         }

         lastTerminal = Math.max(
            lastTerminal, shot != null && shot.contact() != 0 ? shot.impactAge() : this.travelTick() + YunoWindBladesMotion.launchOf(n) + 8.0 + 3.0
         );
      }

      for (CloverMoveDef.Layer l : this.def.layers()) {
         String id = l.id();
         if (!id.startsWith("ground_cut_") && !id.startsWith("cut_")) {
            double local = tick;
            if (id.equals("impact_flash")) {
               if (!Double.isFinite(first) || tick < first) {
                  continue;
               }

               local = impact + tick - first;
            } else if (id.equals("hit_spray")) {
               this.birth = impact + 40.0;
               local = this.birth + tick - (lastTerminal + 1.0);
            } else if (id.startsWith("churn_") && !id.equals("churn_kick")) {
               local = Math.max(impact, tick);
            }

            this.clockShift = tick - local;
            room -= this.draw(l, local, sink, room);
            this.birth = Double.NaN;
         }
      }

      for (int n = 0; n < this.shots.length; n++) {
         YunoWindBladesMotion.Shot hit = this.shots[n];
         if (hit != null && (hit.contact() == 1 || hit.contact() == 2)) {
            double ageSince = tick - hit.impactAge();
            if (!(ageSince < 0.0) && !(ageSince > 32.0)) {
               this.eventKnife = n;
               double nominal = impact + YunoWindBladesMotion.launchOf(n);
               String var10000;
               if (hit.contact() == 2) {
                  var10000 = "ground_cut_" + n % 12;
               } else {
                  switch (n % 3) {
                     case 0:
                        var10000 = "cut_0_0";
                        break;
                     case 1:
                        var10000 = "cut_0_1";
                        break;
                     default:
                        var10000 = "cut_2";
                  }
               }

               String id = var10000;
               this.clockShift = hit.impactAge() - nominal;
               if (ageSince < (hit.contact() == 2 ? 7.8 : 1.8)) {
                  room -= this.draw(this.layers.get(id), nominal + ageSince, sink, room);
               }

               this.birth = impact + 2 * Math.min(19, (n + 1) / 3);
               this.clockShift = hit.impactAge() - this.birth;
               room -= this.draw(this.layers.get(hit.contact() == 2 ? "churn_kick" : "hit_spray"), this.birth + ageSince, sink, room);
               this.birth = Double.NaN;
            }
         }
      }

      this.eventKnife = -1;
      this.clockShift = 0.0;
   }

   private int draw(CloverMoveDef.Layer layer, double tick, CloverVfxSource.Sink sink, int room) {
      CloverMoveCore.LayerState state = CloverMoveCore.evaluateLayer(this.def, layer, tick, this, this.motion, room);
      if (state.visible()) {
         CloverMoveCoreVfxSource.walkOne(state, layer.index(), sink);
      }

      return state.count();
   }

   @Override
   public int showerImpactKnife() {
      return this.eventKnife;
   }

   @Override
   public double showerClock(double tick) {
      return tick + this.clockShift;
   }

   @Override
   public double singleBirth() {
      return this.birth;
   }

   @Override
   public double[] formingOrigin(int n, double born, double[] p) {
      if (this.formation[n] != null) {
         return this.formation[n];
      } else {
         ClientLevel level = Minecraft.getInstance().level;
         Entity caster = level == null ? null : level.getEntity(this.cast.entityId());
         if (caster == null) {
            return p;
         } else {
            Vec3 feet = this.at(born).origin();
            Vec3 eye = feet.add(0.0, caster.getEyeY() - caster.getY(), 0.0);
            double[] at = this.fixed.toWorld(p);
            Vec3 goal = new Vec3(at[0], at[1], at[2]);
            BlockHitResult block = SpellClip.clip(level, eye, goal, caster);
            double[] result = block.getType() == Type.MISS ? p : this.local(block.getLocation().subtract(goal.subtract(eye).normalize().scale(0.02)));
            if (this.sample >= born) {
               this.formation[n] = result;
            }

            return result;
         }
      }
   }

   private CastStartPayload at(double tick) {
      int k = Math.clamp((long)((int)Math.floor(tick)), 0, this.history.length - 1);
      return this.history[k] != null ? this.history[k] : this.live;
   }

   @Override
   public long castSeed() {
      return this.cast.seed() & 4294967295L;
   }

   @Override
   public boolean firstPerson() {
      return this.rig.firstPerson();
   }

   @Override
   public double targetDistance(double fallback) {
      return this.cast.origin().subtract(this.cast.aim()).horizontalDistance();
   }

   @Override
   public double aimDistance(double tick, double authored) {
      CastStartPayload sample = this.at(tick);
      return sample.origin().subtract(sample.aim()).horizontalDistance();
   }

   @Override
   public double[] casterAt(double tick) {
      return this.local(this.at(tick).origin());
   }

   @Override
   public double[] aimPoint(double tick) {
      return this.local(this.at(tick).aim());
   }

   @Override
   public double aimYaw(double tick) {
      double[] feet = this.casterAt(tick);
      double[] aim = this.aimPoint(tick);
      return Math.atan2(feet[0] - aim[0], feet[2] - aim[2]);
   }

   @Override
   public YunoWindBladesMotion.Shot showerShot(int n) {
      return this.shots[n];
   }

   @Override
   public boolean authoritativeShower() {
      return true;
   }

   @Override
   public YunoWindBladesMotion.Knife[] showerCache() {
      return this.cache;
   }

   @Override
   public boolean settleOnTerrain() {
      return true;
   }

   @Override
   public double groundY(double x, double z, double y) {
      double[] w = this.fixed.toWorld(new double[]{x, y, z});
      return CloverMoveVfxRenderer.terrainAt(w[0], w[2], w[1]) - this.fixed.groundY();
   }

   @Override
   public CloverMoveCore.Frame frame(String name, double tick) {
      if (name.startsWith("target_")) {
         double at = this.showerClock(tick);
         YunoWindBladesMotion.Shot hit = null;

         for (YunoWindBladesMotion.Shot candidate : this.shots) {
            if (candidate != null && candidate.contact() == 1 && candidate.impactAge() <= at && (hit == null || candidate.impactAge() >= hit.impactAge())) {
               hit = candidate;
            }
         }

         if (hit != null) {
            double[] p = (double[])hit.end().clone();
            if (name.equals("target_feet")) {
               double floor = this.groundY(p[0], p[2], p[1]);
               p[1] = Double.isFinite(floor) ? floor : p[1] - 0.9;
            }

            return new CloverMoveCore.Frame(p, new double[]{1.0, 0.0, 0.0}, new double[]{0.0, 1.0, 0.0}, new double[]{0.0, 0.0, -1.0});
         }
      }

      CloverMoveCore.Frame f = this.rig.frame(name, tick);
      return new CloverMoveCore.Frame(this.toFixed(f.at(), false), this.toFixed(f.right(), true), this.toFixed(f.up(), true), this.toFixed(f.forward(), true));
   }

   private double[] toFixed(double[] p, boolean direction) {
      double a = Math.toRadians(this.fixed.yawDeg() - this.live.yaw());
      double cs = Math.cos(a);
      double sn = Math.sin(a);
      double[] base = direction ? new double[3] : this.fixed.toLab(new double[]{this.live.origin().x, this.live.groundY(), this.live.origin().z});
      return new double[]{base[0] + p[0] * cs + p[2] * sn, base[1] + p[1], base[2] + p[2] * cs - p[0] * sn};
   }

   @Override
   public double[][] bookRim(double tick) {
      double[][] rim = this.rig.bookRim(tick);

      for (int i = 0; i < rim.length; i++) {
         rim[i] = this.toFixed(rim[i], false);
      }

      return rim;
   }
}
