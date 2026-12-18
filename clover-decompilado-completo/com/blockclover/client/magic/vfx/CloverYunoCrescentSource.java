package com.blockclover.client.magic.vfx;

import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.CloverCastRig;
import com.blockclover.client.skill.ClientSkills;
import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveDef;
import com.blockclover.magic.CloverMoveSpace;
import com.blockclover.magic.motion.YunoCrescentKamaitachiMotion;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.YunoKnifePayload;
import com.blockclover.skill.SkillBuild;
import com.blockclover.skill.SkillCueState;
import java.util.Arrays;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class CloverYunoCrescentSource implements CloverVfxSource, CloverMoveCore.Env, YunoCrescentKamaitachiMotion.FoldEnv {
   public static final String MOVE = "yuno_crescent_kamaitachi";
   private final CloverMoveDef def;
   private final CloverCastRig rig;
   private final CastStartPayload cast;
   private final CloverMoveSpace fixed;
   private final CastStartPayload[] history = new CastStartPayload[96];
   private final YunoCrescentKamaitachiMotion motion = new YunoCrescentKamaitachiMotion();
   private final YunoCrescentKamaitachiMotion.Shot[] shots = new YunoCrescentKamaitachiMotion.Shot[6];
   private final int[] contacts = new int[6];
   private final Vec3[] ends = new Vec3[6];
   private final Vec3[] origins = new Vec3[6];
   private final YunoCrescentKamaitachiMotion.Slash[] cache = new YunoCrescentKamaitachiMotion.Slash[5];
   private CastStartPayload live;
   private int sample = -1;
   private double previousTick = -1.0;
   @Nullable
   private YunoCrescentKamaitachiMotion.FoldGathering foldGathering;
   private boolean foldCommitted;

   CloverYunoCrescentSource(CloverMoveDef def, CloverCastRig rig, CastStartPayload cast) {
      this.def = def;
      this.rig = rig;
      this.cast = cast;
      this.live = cast;
      Arrays.fill(this.contacts, -1);
      this.fixed = new CloverMoveSpace(cast.origin().x, cast.groundY(), cast.origin().z, cast.yaw());
   }

   @Nullable
   private static CloverYunoCrescentSource of(int entityId, long start) {
      CloverActiveCasts.Cast active = CloverActiveCasts.get(entityId, start, "yuno_crescent_kamaitachi");
      return active != null && active.source() instanceof CloverYunoCrescentSource source ? source : null;
   }

   public static boolean accept(YunoKnifePayload packet) {
      CloverYunoCrescentSource source = of(packet.casterId(), packet.start());
      if (source == null) {
         return false;
      } else {
         for (YunoKnifePayload.Knife k : packet.knives()) {
            if (k.index() < source.shots.length) {
               double[] p = source.local(k.origin());
               double[] e = source.local(k.end());
               double[] d = new double[3];

               for (int i = 0; i < 3; i++) {
                  d[i] = e[i] - p[i];
               }

               double reach = CloverMoveCore.hypot(d[0], d[1], d[2]);
               if (reach < 1.0E-9) {
                  d = new double[]{0.0, 0.0, -1.0};
               } else {
                  for (int i = 0; i < 3; i++) {
                     d[i] /= reach;
                  }
               }

               int c = k.contact();
               double floor = CloverMoveVfxRenderer.terrainAt(k.end().x, k.end().z, k.end().y + 0.5) - source.fixed.groundY();
               source.shots[k.index()] = new YunoCrescentKamaitachiMotion.Shot(
                  p, d, reach, c == 1 || c == 4, c == 2 || c == 3, Double.isFinite(floor) ? floor : e[1] - 1.0, k.flightRange()
               );
               source.contacts[k.index()] = c;
               source.ends[k.index()] = k.end();
               source.origins[k.index()] = k.origin();
            }
         }

         return true;
      }
   }

   public static int contact(int entityId, long start, int n) {
      CloverYunoCrescentSource source = of(entityId, start);
      return source != null && n >= 0 && n < source.contacts.length ? source.contacts[n] : -1;
   }

   @Nullable
   public static Vec3 end(int entityId, long start, int n) {
      CloverYunoCrescentSource source = of(entityId, start);
      return source != null && n >= 0 && n < source.ends.length ? source.ends[n] : null;
   }

   @Nullable
   public static Vec3 origin(int entityId, long start, int n) {
      CloverYunoCrescentSource source = of(entityId, start);
      return source != null && n >= 0 && n < source.origins.length ? source.origins[n] : null;
   }

   private double[] local(Vec3 p) {
      return this.fixed.toLab(new double[]{p.x, p.y, p.z});
   }

   private double[] dirLocal(double dx, double dy, double dz) {
      return this.fixed.dirToLab(new double[]{dx, dy, dz});
   }

   private void refreshFoldCues() {
      this.foldGathering = null;
      this.foldCommitted = false;
      String castKey = Long.toString(this.cast.startTick());

      for (SkillCueState cue : ClientSkills.cues(this.cast.entityId())) {
         if (castKey.equals(cue.text("cast_start", ""))) {
            String kind = cue.kind();
            if ("yw_fold_gathering".equals(kind) && this.contacts[3] != 2 && this.contacts[3] != 3) {
               double[] from = this.fixed
                  .toLab(
                     new double[]{
                        cue.number("from_x", this.cast.origin().x), cue.number("from_y", this.cast.origin().y), cue.number("from_z", this.cast.origin().z)
                     }
                  );
               double[] to = this.fixed.toLab(new double[]{cue.number("to_x", cue.pos().x), cue.number("to_y", cue.pos().y), cue.number("to_z", cue.pos().z)});
               double[] dir = this.dirLocal(cue.number("dx", 0.0), cue.number("dy", 0.0), cue.number("dz", -1.0));
               int launch = (int)Math.round(cue.number("launch", 26.0));
               int impact = (int)Math.round(cue.number("impact", 33.0));
               this.foldGathering = new YunoCrescentKamaitachiMotion.FoldGathering(cue.text("outcome", ""), launch, impact, from, to, dir);
            } else if ("focused_cut".equals(kind) || "split_cut".equals(kind)) {
               this.foldCommitted = true;
            }
         }
      }
   }

   @Nullable
   @Override
   public YunoCrescentKamaitachiMotion.FoldGathering foldGathering() {
      return this.foldGathering;
   }

   @Override
   public boolean foldCommitted() {
      return this.foldCommitted;
   }

   @Override
   public SkillBuild skills() {
      return this.rig.skills();
   }

   @Override
   public void evaluate(double tick, CloverVfxSource.Sink sink) {
      CastStartPayload now = ClientCasts.current(this.cast.entityId(), this.cast.startTick(), "yuno_crescent_kamaitachi");
      if (now != null) {
         this.live = now;
      }

      int age = Math.clamp((long)((int)Math.floor(tick)), 0, this.history.length - 1);

      for (int k = this.sample + 1; k <= age; k++) {
         this.history[k] = this.live;
      }

      this.sample = Math.max(this.sample, age);

      for (int n = 0; n < this.cache.length; n++) {
         double launch = this.def.beat("travel") + YunoCrescentKamaitachiMotion.launchOf(n);
         if (this.previousTick < launch || tick < launch || this.shots[n] != null) {
            this.cache[n] = null;
         }
      }

      this.previousTick = tick;
      this.rig.beginFrame();
      this.refreshFoldCues();
      CloverMoveCoreVfxSource.walk("yuno_crescent_kamaitachi", CloverMoveCore.evaluate(this.def, tick, this, this.motion, null).layers(), sink, null);
   }

   private CastStartPayload at(double tick) {
      int k = Math.clamp((long)((int)Math.floor(tick)), 0, this.history.length - 1);
      return k < this.sample && this.history[k] != null ? this.history[k] : this.live;
   }

   @Override
   public YunoCrescentKamaitachiMotion.Shot crescentShot(int n) {
      return this.shots[n];
   }

   @Override
   public YunoCrescentKamaitachiMotion.Slash[] crescentCache() {
      return this.cache;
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
      CloverMoveCore.Frame f = this.rig.frame(name, tick);
      CastStartPayload pose = this.at(tick);
      return new CloverMoveCore.Frame(
         this.toFixed(f.at(), false, pose), this.toFixed(f.right(), true, pose), this.toFixed(f.up(), true, pose), this.toFixed(f.forward(), true, pose)
      );
   }

   private double[] toFixed(double[] p, boolean direction, CastStartPayload pose) {
      double a = Math.toRadians(this.fixed.yawDeg() - pose.yaw());
      double cs = Math.cos(a);
      double sn = Math.sin(a);
      double[] base = direction
         ? new double[3]
         : this.fixed.toLab(new double[]{pose.origin().x, this.live.groundY() + (pose.origin().y - this.live.origin().y), pose.origin().z});
      return new double[]{base[0] + p[0] * cs + p[2] * sn, base[1] + p[1], base[2] + p[2] * cs - p[0] * sn};
   }

   @Override
   public double[][] bookRim(double tick) {
      double[][] rim = this.rig.bookRim(tick);
      CastStartPayload pose = this.at(tick);

      for (int i = 0; i < rim.length; i++) {
         rim[i] = this.toFixed(rim[i], false, pose);
      }

      return rim;
   }
}
