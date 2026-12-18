package com.blockclover.client.magic.vfx;

import com.blockclover.client.magic.ClientSekkeEffects;
import com.blockclover.client.magic.CloverCastRig;
import com.blockclover.client.skill.ClientSkills;
import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveDef;
import com.blockclover.magic.CloverMoveMotion;
import com.blockclover.magic.CloverMoveSpace;
import com.blockclover.magic.CloverSekkeKit;
import com.blockclover.magic.CloverSekkePaths;
import com.blockclover.magic.SekkeSkillRules;
import com.blockclover.magic.motion.SekkeSkillMotion;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.CloverSekkeEventPayload;
import com.blockclover.skill.CloverSkills;
import com.blockclover.skill.SkillBuild;
import com.blockclover.skill.SkillCueState;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

final class CloverSekkeSource implements CloverVfxSource, CloverMoveCore.Env, CloverMoveMotion {
   private final CloverMoveDef def;
   private final CloverCastRig rig;
   private final CastStartPayload cast;
   private final boolean whip;
   private final boolean blast;
   private final boolean cannon;
   private final boolean star;
   private final boolean lizard;
   private final boolean[] impacts;
   private final Map<Double, double[]> hands = new HashMap<>();
   private List<CloverSekkeEventPayload> events = List.of();
   private CloverSekkeEventPayload contact;
   private CloverSekkeEventPayload fire;
   private CloverSekkeEventPayload flightEnd;
   private CloverSekkeEventPayload stop;
   private CloverSekkeEventPayload ward;
   private SkillCueState trueBoreCue;
   private CloverSekkeCannonMotion.Landing landing;
   private SkillBuild castBuild = SkillBuild.EMPTY;
   private double actual;
   private double clock;
   private double reference;
   private int room;
   private boolean first;
   private boolean localCaster;

   CloverSekkeSource(CloverMoveDef def, CloverCastRig rig, CastStartPayload cast) {
      this.def = def;
      this.rig = rig;
      this.cast = cast;
      this.whip = def.id().equals("sekke_mana_whip");
      this.blast = def.id().equals("sekke_mana_blast");
      this.cannon = def.id().equals("sekke_magnum_cannonball");
      this.star = def.id().equals("sekke_shooting_star");
      this.lizard = def.id().equals("sekke_poison_lizard");
      this.impacts = new boolean[def.layers().size()];

      for (CloverMoveDef.Layer l : def.layers()) {
         String s = l.id();
         this.impacts[l.index()] = this.cannon
            ? CloverSekkeCannonMotion.isLanding(l)
            : (
               this.lizard
                  ? l.start() >= def.beat("impact")
                  : (
                     this.blast
                        ? l.start() >= def.beat("impact") && !s.startsWith("strip_") && !s.equals("tree_bore_wake")
                        : this.whip
                           && (
                              s.startsWith("pierce_")
                                 || s.startsWith("flecks_")
                                 || s.startsWith("hit_")
                                 || s.equals("impact")
                                 || s.equals("split")
                                 || s.equals("crack_dust")
                           )
                  )
            );
      }
   }

   boolean released(double t) {
      return t >= CloverSekkeKit.page(this.def.id()).commit();
   }

   @Nullable
   CloverMoveCore.Frame sleeveSocket(String name, double worldTick, Vec3 feet) {
      if (this.lizard && !(worldTick < this.cast.startTick()) && !(worldTick > this.cast.startTick() + this.def.lastTick())) {
         CloverMoveCore.Frame pose = this.rig.frame(name, worldTick - this.cast.startTick());
         CloverMoveSpace direction = new CloverMoveSpace(0.0, 0.0, 0.0, this.rig.yaw());
         double[] center = direction.toWorld(pose.at());
         center[0] += feet.x;
         center[1] += feet.y - this.rig.feetY();
         center[2] += feet.z;
         return new CloverMoveCore.Frame(center, direction.toWorld(pose.right()), direction.toWorld(pose.up()), direction.toWorld(pose.forward()));
      } else {
         return null;
      }
   }

   boolean finished(double t) {
      return this.star
         ? t > this.def.lastTick() + CloverSekkeKit.page(this.def.id()).ride().maxExtraCruise() + 1.0
         : t > this.def.lastTick() + (!this.cannon && !this.blast && !this.lizard ? 1 : 20);
   }

   private static double time(CloverSekkeEventPayload e) {
      return e.tick() - e.start();
   }

   private CloverSekkeEventPayload latest(String kind, double tick) {
      for (int i = this.events.size() - 1; i >= 0; i--) {
         CloverSekkeEventPayload e = this.events.get(i);
         if (e.event().equals(kind) && time(e) <= tick + 1.0E-7) {
            return e;
         }
      }

      return null;
   }

   private double effectiveBlastRange() {
      return SekkeSkillRules.blastRange(CloverSekkeKit.page(this.def.id()).range(), this.castBuild);
   }

   @Override
   public void evaluate(double age, CloverVfxSource.Sink sink) {
      this.rig.beginFrame();
      this.actual = age;
      this.first = this.rig.firstPerson();
      this.room = 2048;
      Minecraft mc = Minecraft.getInstance();
      Entity viewer = (Entity)(mc.getCameraEntity() != null ? mc.getCameraEntity() : mc.player);
      int viewerId = Integer.MIN_VALUE;
      if (viewer != null) {
         try {
            viewerId = viewer.getId();
         } catch (IllegalStateException var12) {
            viewerId = Integer.MIN_VALUE;
         }
      }

      this.localCaster = viewerId == this.cast.entityId();
      SkillBuild snap = ClientSkills.ofCast(this.cast.entityId(), CloverSkills.castId(this.cast.startTick()));
      this.castBuild = snap.isEmpty() ? ClientSkills.ofPlayer(this.cast.entityId()) : snap;
      this.events = ClientSekkeEffects.events(this.cast.entityId(), this.cast.startTick());
      this.fire = this.latest("fire", this.actual);
      this.flightEnd = this.blast ? this.latest("flight_end", this.actual) : null;
      this.trueBoreCue = this.blast ? this.findTrueBoreCue() : null;
      this.stop = this.latest("cast_stop", this.actual);
      this.ward = this.latest("ward_break", this.actual);
      if (this.ward == null) {
         this.ward = this.latest("ward_end", this.actual);
      }

      if (this.stop == null || this.cannon) {
         this.hands.clear();
         this.contact = null;
         this.landing = null;
         this.clock = this.star ? CloverSekkeSpecialMotion.ridePoseTick(age, this.events) : age;

         for (CloverMoveDef.Layer l : this.def.layers()) {
            if (!l.isSkillCueLayer() && !this.impacts[l.index()] && (!this.cannon || !this.cutBall(l.id(), age))) {
               double t = this.clock;
               if (this.cannon && this.ward != null && !projectileLayer(l.id())) {
                  if (l.id().startsWith("shards")) {
                     t = this.def.beat("dissipate") + age - time(this.ward);
                  } else if (this.ward.index() < 0 || this.ward.event().equals("ward_break")) {
                     continue;
                  }
               }

               if (!this.blast
                  || !l.id().startsWith("cone")
                  || this.fire == null
                  || !(age >= (this.flightEnd != null ? time(this.flightEnd) : time(this.fire) + 6.0))) {
                  this.draw(l, t, sink);
               }
            }
         }

         Iterator var13 = this.events.iterator();

         while (true) {
            CloverSekkeEventPayload e;
            while (true) {
               if (!var13.hasNext()) {
                  this.contact = null;
                  this.landing = null;
                  return;
               }

               e = (CloverSekkeEventPayload)var13.next();
               if (!(time(e) > age)
                  && (e.event().equals("hit") || e.event().equals("body") || e.event().equals("ground") || e.event().equals("blocked"))
                  && !this.star
                  && !(age - time(e) > 65.0)) {
                  this.contact = e;
                  if (this.cannon) {
                     if (e.index() >= 0 && e.index() < 8 && CloverSekkeCannonMotion.terminal(e)) {
                        this.reference = CloverSekkeCannonMotion.nominal(e);
                        this.landing = CloverSekkeCannonMotion.Landing.of(e, this.rig, this.events);
                        break;
                     }
                  } else {
                     if (this.whip) {
                        List<CloverSekkeKit.Lash> lashes = CloverSekkeKit.page(this.def.id()).lashes();
                        if (e.index() < 0 || e.index() >= lashes.size()) {
                           continue;
                        }

                        this.reference = lashes.get(e.index()).contact();
                        break;
                     }

                     this.reference = this.def.beat("impact");
                     break;
                  }
               }
            }

            this.clock = this.reference + age - time(e);

            for (CloverMoveDef.Layer lx : this.def.layers()) {
               if (!lx.isSkillCueLayer()
                  && this.impacts[lx.index()]
                  && (!this.cannon || CloverSekkeCannonMotion.serves(lx, e))
                  && (!this.whip || whipImpact(lx, e.index()))) {
                  this.draw(lx, this.clock, sink);
               }
            }
         }
      }
   }

   private boolean cutBall(String id, double age) {
      if (!id.startsWith("sekcbshot_ball_") && !id.startsWith("sekcbshot_wake_")) {
         return false;
      } else {
         int shot = Integer.parseInt(id.substring(id.lastIndexOf(95) + 1));
         return age >= CloverClashEffects.stoppedAt(this.cast.entityId(), this.def.id(), this.cast.startTick(), shot) - this.cast.startTick();
      }
   }

   private static boolean projectileLayer(String s) {
      return s.startsWith("sekcbshot_ball_")
         || s.startsWith("sekcbshot_wake_")
         || s.startsWith("sekcbshot_peel")
         || s.startsWith("sekcbshot_shed")
         || s.startsWith("sekcbshot_chips")
         || s.startsWith("sekcbshot_glints");
   }

   private static boolean whipImpact(CloverMoveDef.Layer l, int n) {
      String id = l.id();
      if (id.startsWith("pierce_") || id.startsWith("flecks_")) {
         return id.endsWith("_" + (n + 1));
      } else {
         return !id.equals("split") && !id.equals("crack_dust") && !id.equals("hit_flash") ? !id.equals("hit_scatter") || n >= 2 : n == 3;
      }
   }

   private void draw(CloverMoveDef.Layer l, double t, CloverVfxSource.Sink sink) {
      if (l.activeFor(this.castBuild)) {
         if (this.localCaster ? l.viewsCaster() : l.viewsOthers()) {
            if ((this.first ? l.firstPerson() : l.thirdPerson())
               && !(t < l.start())
               && !(t >= l.end() + (l.isEmitter() ? l.lifetime() + l.lifetimeJitter() + 1.0 : 0.0))) {
               CloverMoveCore.LayerState state = CloverMoveCore.evaluateLayer(this.def, l, t, this, this, this.room);
               if (state.visible()) {
                  this.room = this.room - state.count();
                  CloverMoveCoreVfxSource.walkOne(state, l.index(), sink);
               }
            }
         }
      }
   }

   private double[] baked(int layer, String fn, double tick) {
      return CloverSekkePaths.sample(this.def.id(), layer, fn, tick, this.first);
   }

   private SkillCueState findTrueBoreCue() {
      String wantCast = String.valueOf(CloverSkills.castId(this.cast.startTick()));

      for (SkillCueState cue : ClientSkills.cues(this.cast.entityId())) {
         if ("true_bore_lane".equals(cue.kind()) && wantCast.equals(cue.text("castId", ""))) {
            return cue;
         }
      }

      return null;
   }

   private double[] blastLaneOriginLab() {
      if (this.trueBoreCue != null) {
         return this.rig.toLab(this.trueBoreCue.pos());
      } else if (this.fire != null) {
         double[] dir = this.blastLaneDir2();
         double[] palmLab = this.rig.toLab(this.fire.pos());
         double floorY = this.groundY(palmLab[0] - dir[0] * 0.88, palmLab[2] - dir[1] * 0.88, this.rig.feetY());
         return new double[]{palmLab[0] - dir[0] * 0.88, Double.isFinite(floorY) ? floorY : this.rig.feetY(), palmLab[2] - dir[1] * 0.88};
      } else {
         return this.rig.toLab(this.cast.origin());
      }
   }

   private double[] blastLaneDir2() {
      if (this.trueBoreCue != null && this.trueBoreCue.data().containsKey("dirX") && this.trueBoreCue.data().containsKey("dirZ")) {
         Vec3 origin = this.trueBoreCue.pos();
         Vec3 dir = new Vec3(this.trueBoreCue.number("dirX", 0.0), 0.0, this.trueBoreCue.number("dirZ", -1.0));
         double[] a = this.rig.toLab(origin);
         double[] b = this.rig.toLab(origin.add(dir));
         double dx = b[0] - a[0];
         double dz = b[2] - a[2];
         double len = Math.hypot(dx, dz);
         if (len > 1.0E-6) {
            return new double[]{dx / len, dz / len};
         }
      }

      if (this.fire == null) {
         return new double[]{0.0, -1.0};
      } else {
         double[] a = this.rig.toLab(this.fire.pos());
         double[] b = this.rig.toLab(this.fire.pos().add(this.fire.direction()));
         double dx = b[0] - a[0];
         double dz = b[2] - a[2];
         double len = Math.hypot(dx, dz);
         return len > 1.0E-6 ? new double[]{dx / len, dz / len} : new double[]{0.0, -1.0};
      }
   }

   private double blastCurrentLength() {
      double max = this.effectiveBlastRange();
      if (this.trueBoreCue != null) {
         max = Math.min(max, this.trueBoreCue.number("range", max));
      }

      if (this.fire != null && this.flightEnd != null) {
         Vec3 refOrigin = this.trueBoreCue != null ? this.trueBoreCue.pos() : this.fire.pos();
         return Math.min(max, this.flightEnd.pos().subtract(refOrigin).horizontalDistance());
      } else {
         return max;
      }
   }

   @Override
   public double[] path(String fn, double local, CloverMoveMotion.Context ctx) {
      double tick = ctx.start() + local;
      if (this.landing != null) {
         return this.landing.path(fn, tick, ctx);
      } else if (!this.cannon || !fn.equals("shot") && !fn.equals("wake") && !fn.startsWith("peel") && !fn.startsWith("shed") && !fn.startsWith("ride")) {
         if (this.blast) {
            double baseRange = CloverSekkeKit.page(this.def.id()).range();
            double range = this.blastCurrentLength();
            boolean trueBore = this.effectiveBlastRange() > baseRange + 1.0E-8;
            if (fn.equals("boreFoot")) {
               if (trueBore && this.fire != null) {
                  double[] origin = this.blastLaneOriginLab();
                  double[] pt = SekkeSkillMotion.boreFoot(origin, this.blastLaneDir2(), baseRange, range, true);
                  if (pt != null) {
                     double floor = this.groundY(pt[0], pt[2], pt[1]);
                     if (Double.isFinite(floor)) {
                        pt[1] = floor + 0.028;
                     }
                  }

                  return pt;
               }

               return null;
            }

            if (fn.equals("boreHeading")) {
               return this.fire == null ? null : SekkeSkillMotion.boreHeading(this.blastLaneDir2());
            }

            if (fn.equals("boreWake")) {
               if (trueBore && this.fire != null && !(range <= baseRange)) {
                  double[] fromLab = this.rig.toLab(this.fire.pos());
                  double[] laneOrigin = this.blastLaneOriginLab();
                  double[] dir2 = this.blastLaneDir2();
                  double targetY = this.flightEnd != null
                     ? this.rig.toLab(this.flightEnd.pos())[1]
                     : this.rig.toLab(this.fire.pos().add(this.fire.direction().scale(range)))[1];
                  double travel = time(this.fire);
                  double impact = travel + 6.0;
                  return SekkeSkillMotion.boreWake(tick, travel, impact, fromLab, targetY, laneOrigin, dir2, baseRange, range, true);
               }

               return null;
            }
         }

         double[] p = this.baked(ctx.layer(), fn, tick);
         if (this.lizard || this.star) {
            double real = this.star ? tick + this.actual - this.clock : tick;
            return CloverSekkeSpecialMotion.path(this.def, fn, real, ctx, p, this.rig, this.events);
         } else if (this.cannon) {
            if (p != null) {
               p[1] += this.rig.feetY();
            }

            return p;
         } else {
            boolean vector = fn.endsWith("Dir");
            if (!this.whip
               || this.contact == null
               || !(tick < this.reference - 1.1)
                  && (!fn.equals("impact") || !(tick >= this.reference + 8.0))
                  && (!fn.startsWith("fan") && !fn.startsWith("hang") && !fn.startsWith("skip") || !(tick > this.reference + 1.1))) {
               if (p == null) {
                  return null;
               } else if (fn.equals("tip") || fn.equals("palm")) {
                  return (double[])this.hand(tick).clone();
               } else if (this.contact != null) {
                  double[] impact = this.rig.toLab(this.contact.pos());
                  if (!fn.equals("cone") && !fn.equals("impact")) {
                     double[] source = this.baked(-1, "target", this.reference);
                     if (this.whip) {
                        if (this.contact.index() == 2) {
                           source = this.baked(-1, "target_feet", this.reference);
                        }
                        source[1] += switch (this.contact.index()) {
                           case 0 -> 0.1;
                           case 1 -> 0.3;
                           case 2 -> 0.5;
                           default -> 0.15;
                        };
                        source[2] += this.contact.index() == 2 ? 0.15 : 0.2;
                     } else {
                        source[2] += 0.28;
                     }

                     return this.contactSpace(p, source, impact, vector);
                  } else {
                     return impact;
                  }
               } else {
                  double orientTick = this.whip ? 37.0 : this.def.beat("travel");
                  double rootTick = this.whip ? tick : orientTick;
                  double[] oldRoot = this.baked(-1, "hand", rootTick);
                  double[] oldAim = this.baked(-1, "target", this.whip ? 37.0 : this.def.beat("impact"));
                  if (oldRoot != null && oldAim != null) {
                     double[] root = this.hand(rootTick);
                     double[] aim;
                     if (this.whip) {
                        CloverSekkeEventPayload lash = this.latest("lash", tick);
                        aim = lash != null ? this.rig.toLab(lash.pos()) : this.rig.frame("target_chest", orientTick).at();
                        if (lash != null && lash.targetId() >= 0) {
                           oldAim = CloverSekkePaths.whipFaceAnchor(lash.index());
                        }
                     } else if (this.fire != null) {
                        double maxRange = this.effectiveBlastRange();
                        root = this.rig.toLab(this.fire.pos());
                        aim = this.rig.toLab(this.fire.pos().add(this.fire.direction().scale(maxRange)));
                        if (fn.equals("cone")) {
                           if (this.flightEnd != null && tick >= time(this.flightEnd)) {
                              return this.rig.toLab(this.flightEnd.pos());
                           }

                           double distance = SekkeSkillRules.blastTravel(maxRange, tick - time(this.fire));
                           return this.rig.toLab(this.fire.pos().add(this.fire.direction().scale(distance)));
                        }

                        if (fn.equals("strip") && this.flightEnd != null && Math.ceil(tick - 1.0E-6) > time(this.flightEnd)) {
                           return null;
                        }

                        if (fn.equals("strip") && Math.abs(tick - Math.rint(tick)) < 1.0E-6) {
                           double distance = SekkeSkillRules.blastTravel(maxRange, tick - time(this.fire));
                           double[] at = this.rig.toLab(this.fire.pos().add(this.fire.direction().scale(distance)));

                           for (int i = 0; i < 3; i++) {
                              at[i] *= ctx.params().num("keep", 0.0);
                           }

                           return at;
                        }
                     } else {
                        aim = this.rig.frame("target_chest", orientTick).at();
                     }

                     double[] moved = CloverSekkePaths.retarget(p, oldRoot, oldAim, root, aim, vector, this.whip ? 13.48 : Double.POSITIVE_INFINITY);
                     if (this.whip && !vector && moved[1] < this.rig.feetY() + 0.8 && !fn.startsWith("shed")) {
                        double floor = this.groundY(moved[0], moved[2], moved[1]);
                        if (Double.isFinite(floor)) {
                           moved[1] = Math.max(moved[1], floor + 0.06);
                        }
                     }

                     return moved;
                  } else {
                     return p;
                  }
               }
            } else {
               return null;
            }
         }
      } else {
         return CloverSekkeCannonMotion.flight(fn, tick, ctx, this.rig, this.events);
      }
   }

   @Override
   public CloverMoveMotion.Span span(String fn, double local, CloverMoveMotion.Context ctx) {
      if (this.blast && fn.equals("boreSpan")) {
         double baseRange = CloverSekkeKit.page(this.def.id()).range();
         double[][] pair = SekkeSkillMotion.boreSpan(this.blastLaneDir2(), baseRange, this.blastCurrentLength());
         return new CloverMoveMotion.Span(pair[0], pair[1], Double.NaN);
      } else {
         return CloverMoveMotion.super.span(fn, local, ctx);
      }
   }

   @Override
   public double scale(String fn, double local, CloverMoveMotion.Context ctx) {
      return this.lizard && fn.equals("cloudScale") ? CloverSekkeSpecialMotion.cloudScale(ctx, this.events) : CloverMoveMotion.super.scale(fn, local, ctx);
   }

   private double[] contactSpace(double[] p, double[] center, double[] at, boolean vector) {
      double[] from = this.baked(-1, "hand", this.whip ? this.reference : this.def.beat("travel"));
      double[] dir = this.rig.toLab(this.contact.pos().add(this.contact.direction()));
      double reach = Math.sqrt(Math.pow(center[0] - from[0], 2.0) + Math.pow(center[1] - from[1], 2.0) + Math.pow(center[2] - from[2], 2.0));
      double[] behind = new double[3];

      for (int i = 0; i < 3; i++) {
         behind[i] = at[i] - (dir[i] - at[i]) * reach;
      }

      return CloverSekkePaths.retarget(p, from, center, behind, at, vector, Double.POSITIVE_INFINITY);
   }

   private double[] hand(double t) {
      return this.hands.computeIfAbsent(t, k -> {
         CloverMoveCore.Frame f = this.rig.frame("right_hand", k);
         double n = this.blast ? 0.16 : 0.1;
         return new double[]{f.at()[0] - f.up()[0] * n, f.at()[1] - f.up()[1] * n, f.at()[2] - f.up()[2] * n};
      });
   }

   @Override
   public CloverMoveCore.Frame frame(String name, double tick) {
      CloverMoveCore.Frame f = this.rig.frame(name, tick);
      if (this.contact != null && name.startsWith("target_")) {
         double[] at = this.lizard ? CloverSekkeSpecialMotion.impactAnchor(name, this.rig, this.events) : this.rig.toLab(this.contact.pos());
         if (at == null) {
            return f;
         } else {
            if (name.equals("target_feet")) {
               at[1] = this.groundY(at[0], at[2], at[1]);
            }

            return new CloverMoveCore.Frame(at, f.right(), f.up(), f.forward());
         }
      } else {
         return f;
      }
   }

   @Override
   public SkillBuild skills() {
      return this.castBuild;
   }

   @Override
   public double groundY(double x, double z, double y) {
      return this.rig.groundY(x, z, y);
   }

   @Override
   public boolean settleOnTerrain() {
      return true;
   }

   @Override
   public double feetY() {
      return this.rig.feetY();
   }

   @Override
   public double[][] bookRim(double t) {
      return this.rig.bookRim(t);
   }

   @Override
   public boolean firstPerson() {
      return this.first;
   }

   @Override
   public long castSeed() {
      return this.rig.castSeed();
   }
}
