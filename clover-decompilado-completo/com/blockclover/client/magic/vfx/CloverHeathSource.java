package com.blockclover.client.magic.vfx;

import com.blockclover.client.combat.ClientWarnings;
import com.blockclover.client.magic.ClientHeathEffects;
import com.blockclover.client.magic.CloverCastRig;
import com.blockclover.client.skill.ClientSkills;
import com.blockclover.combat.WarningMotion;
import com.blockclover.combat.clash.ClashRules;
import com.blockclover.magic.CloverHeathGeometry;
import com.blockclover.magic.CloverHeathKit;
import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveDef;
import com.blockclover.magic.CloverMoveMotion;
import com.blockclover.magic.CloverMoveSpace;
import com.blockclover.magic.HeathCrawlTerrain;
import com.blockclover.magic.motion.HeathIceMotion;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.CloverHeathEventPayload;
import com.blockclover.skill.CloverSkills;
import com.blockclover.skill.SkillBuild;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class CloverHeathSource implements CloverVfxSource, CloverVfxLook, CloverMoveCore.Env {
   private final CloverMoveDef def;
   private final CloverCastRig rig;
   private final CastStartPayload cast;
   private final CloverMoveMotion motion;
   private final HeathFuneralFlight funeral;
   private final boolean block;
   private final boolean wall;
   private final boolean cage;
   private final boolean freeze;
   private final boolean dial;
   private final double[] sag = new double[7];
   private final boolean[] personal;
   private final boolean[] ownerHidden;
   private final boolean[] otherHidden;
   private final boolean[] folded;
   private final String[] lifts;
   @Nullable
   private ClientLevel level;
   private final Map<Long, double[][]> profiles = new HashMap<>();
   private final Map<Long, Double> surfaces = new HashMap<>();
   private final CloverMoveSpace original;
   private SkillBuild build = SkillBuild.EMPTY;
   private CloverMoveSpace space;
   private Vec3 aim;
   private Vec3 actor;
   private Vec3 target;
   private Vec3 intercept;
   private List<CloverHeathEventPayload> events = List.of();
   private boolean own;
   private boolean cancelled;
   private int contactSeed;
   private int localPlayerId = -1;
   private boolean localStruck;
   private boolean localLifted;
   private boolean currentTargetReleased;
   private int currentTargetId = -1;
   private final Map<Integer, CloverHeathEventPayload> freezes = new LinkedHashMap<>();
   private final Map<Integer, Double> deadlines = new LinkedHashMap<>();
   private final Map<Integer, Integer> seeds = new LinkedHashMap<>();
   private final Map<CloverHeathEventPayload, Vec3> aggressors = new LinkedHashMap<>();
   private int eventCount = -1;
   private static final String FANG_KEY = "heath_fang";
   private int fangRead;
   private static final boolean AUDIT_FANG = System.getProperty("blockclover.clientAuditScenario") != null;
   private static final Map<Long, CloverHeathSource.FangVisual> QA_FANG = new ConcurrentHashMap<>();
   private static final int LOCK_FLASH = 2;
   @Nullable
   private HeathCrawlTerrain.Blocks blocks;
   private final Map<Integer, CloverHeathSource.FoldCells> foldCache = new HashMap<>();

   @Nullable
   public static CloverHeathSource.FangVisual qaFang(int casterId, long startTick) {
      return QA_FANG.get((long)casterId << 32 ^ startTick & 4294967295L);
   }

   CloverHeathSource(CloverMoveDef def, CloverCastRig rig, CastStartPayload cast) {
      this.def = def;
      this.rig = rig;
      this.cast = cast;
      this.block = def.id().equals("heath_ice_block");
      this.wall = def.id().equals("heath_ice_wall");
      this.freeze = def.id().equals("heath_ground_freeze");
      this.dial = def.id().equals("heath_rime_dial");
      this.original = new CloverMoveSpace(cast.origin().x, this.dial ? cast.origin().y : cast.groundY(), cast.origin().z, cast.yaw());
      this.space = this.original;
      this.aim = cast.aim();
      this.actor = cast.origin();
      this.funeral = def.json().has("funeralCounter") ? new HeathFuneralFlight(def.json().getAsJsonObject("funeralCounter"), cast.startTick()) : null;
      this.motion = (CloverMoveMotion)(this.funeral == null ? CloverMoveMotion.forMove(def) : this.funeral);
      if (this.funeral != null) {
         this.funeral.cancelled = ix -> CloverClashEffects.stoppedAt(cast.entityId(), def.id(), cast.startTick(), ix) - cast.startTick();
      }

      this.cage = def.id().equals("heath_cage_of_infinite_hail");
      int size = def.layers().size();
      this.personal = new boolean[size];
      this.ownerHidden = new boolean[size];
      this.otherHidden = new boolean[size];
      this.folded = new boolean[size];
      this.lifts = new String[size];
      JsonArray layers = def.json().getAsJsonArray("layers");

      for (int i = 0; i < size; i++) {
         JsonObject raw = layers.get(i).getAsJsonObject();
         this.personal[i] = raw.has("perContact") && raw.get("perContact").getAsBoolean();
         this.folded[i] = raw.has("fold") && def.id().equals("heath_ground_freeze");
         this.lifts[i] = raw.has("lift") && def.id().equals("heath_ground_freeze") ? raw.get("lift").getAsString() : null;
         JsonObject views = raw.getAsJsonObject("views");
         if (views != null) {
            this.ownerHidden[i] = views.has("caster") && !views.get("caster").getAsBoolean();
            this.otherHidden[i] = views.has("others") && !views.get("others").getAsBoolean();
         }
      }
   }

   CloverActiveCasts.Cast place(CloverActiveCasts.Cast c, ClientLevel level, float partial) {
      this.events = ClientHeathEffects.events(c.entityId(), c.startTick());
      if (this.level != level) {
         this.blocks = null;
      }

      this.level = level;
      Vec3 confirmedOrigin = null;

      for (CloverHeathEventPayload event : this.events) {
         String viewer = event.event();
         switch (viewer) {
            case "cast":
               this.aim = event.pos();
               break;
            case "plant":
               confirmedOrigin = event.origin();
               this.aim = event.pos();
               break;
            case "release":
               confirmedOrigin = event.origin();
               break;
            case "cancel":
               this.cancelled = true;
         }
      }

      Entity owner = level.getEntity(c.entityId());
      Minecraft mc = Minecraft.getInstance();
      Entity viewer = (Entity)(mc.getCameraEntity() != null ? mc.getCameraEntity() : mc.player);

      int viewerId;
      try {
         viewerId = viewer == null ? -1 : viewer.getId();
      } catch (IllegalStateException var21) {
         viewerId = -1;
      }

      this.localPlayerId = viewerId;
      this.own = viewerId >= 0 && viewerId == c.entityId();
      SkillBuild snap = ClientSkills.ofCast(c.entityId(), CloverSkills.castId(c.startTick()));
      this.build = snap.isEmpty() ? ClientSkills.ofPlayer(c.entityId()) : snap;
      this.localStruck = false;
      this.localLifted = false;
      if (this.localPlayerId >= 0) {
         for (CloverHeathEventPayload ev : this.events) {
            if (ev.targetId() == this.localPlayerId) {
               if (ev.event().equals("hit") || ev.event().equals("freeze")) {
                  this.localStruck = true;
               } else if (ev.event().equals("lift")) {
                  this.localStruck = true;
                  this.localLifted = true;
               }
            }
         }
      }

      this.actor = owner == null ? this.cast.origin() : owner.getPosition(partial);
      Vec3 placed = !this.block && this.funeral == null && !this.freeze && !this.dial
         ? this.cast.origin()
         : (confirmedOrigin == null ? this.actor : confirmedOrigin);
      double base = !this.block && this.funeral == null && !this.dial
         ? (this.freeze ? (confirmedOrigin == null ? this.actor.y : confirmedOrigin.y) : this.cast.groundY())
         : placed.y;
      Vec3 delta = this.aim.subtract(this.block ? placed : (this.freeze && confirmedOrigin != null ? confirmedOrigin : this.cast.origin()));
      float yaw = this.freeze
         ? this.cast.yaw()
         : (delta.horizontalDistanceSqr() > 1.0E-8 ? (float)Math.toDegrees(Math.atan2(-delta.x, delta.z)) : this.cast.yaw());
      WarningMotion.State drawn = this.def.id().equals("heath_heavenly_ice_fang") && this.sampleFang()
         ? ClientWarnings.drawnAir(this.cast.entityId(), this.cast.startTick(), "heath_fang", ClientWarnings.clock(partial))
         : null;
      if (drawn != null) {
         double r = Math.toRadians(drawn.yaw());
         this.aim = new Vec3(drawn.x(), drawn.y(), drawn.z());
         placed = new Vec3(drawn.x() + Math.sin(r) * drawn.size2(), drawn.y(), drawn.z() - Math.cos(r) * drawn.size2());
         base = drawn.y() - drawn.size();
         yaw = (float)drawn.yaw();
      }

      this.space = new CloverMoveSpace(placed.x, base, placed.z, yaw);
      if (this.funeral != null && this.eventCount != this.events.size()) {
         for (CloverHeathEventPayload event : this.events) {
            if (event.event().equals("charge") && !this.aggressors.containsKey(event)) {
               Entity attacker = level.getEntity(event.targetId());
               if (attacker != null) {
                  Vec3 deltaToAttacker = attacker.getPosition(partial).subtract(event.pos());
                  double[] d = this.space.dirToLab(new double[]{deltaToAttacker.x, 0.0, deltaToAttacker.z});
                  this.aggressors.put(event, vector(d).normalize());
               }
            }
         }
      }

      return new CloverActiveCasts.Cast(c.entityId(), c.move(), this, c.startTick(), placed.x, base, placed.z, yaw);
   }

   private boolean sampleFang() {
      while (this.fangRead < this.events.size()) {
         CloverHeathEventPayload e = this.events.get(this.fangRead);
         boolean start = e.event().equals("cast");
         boolean lock = e.event().equals("lock");
         if (start || lock || e.event().equals("aim")) {
            Vec3 o = e.origin();
            Vec3 p = e.pos();
            double dx = p.x - o.x;
            double dz = p.z - o.z;
            double ground = start ? this.cast.groundY() : e.value();
            double heading = dx * dx + dz * dz > 1.0E-8 ? Math.toDegrees(Math.atan2(-dx, dz)) : e.yaw();
            ClientWarnings.sample(
               this.cast.entityId(),
               this.cast.startTick(),
               "heath_fang",
               start ? e.start() : e.tick(),
               p,
               heading,
               Math.max(0.0, p.y - ground),
               Math.hypot(dx, dz),
               lock
            );
         }

         this.fangRead++;
      }

      return ClientWarnings.has(this.cast.entityId(), this.cast.startTick(), "heath_fang");
   }

   @Override
   public void evaluate(double age, CloverVfxSource.Sink sink) {
      if (!this.cancelled) {
         this.rig.beginFrame();
         if (this.funeral != null) {
            this.funeral.update(this.events, p -> vector(this.local(p)), this.aggressors);
         }

         if (this.eventCount != this.events.size()) {
            this.eventCount = this.events.size();
            this.freezes.clear();
            this.deadlines.clear();

            for (CloverHeathEventPayload e : this.events) {
               if (e.event().equals("freeze")) {
                  this.freezes.putIfAbsent(e.targetId(), e);
                  this.deadlines.put(e.targetId(), e.value());
                  this.seeds.computeIfAbsent(e.targetId(), CloverHeathSource::seed);
               } else if (e.event().equals("thaw")) {
                  this.deadlines.merge(e.targetId(), (double)e.tick(), Math::min);
               }
            }
         }

         ArrayList<CloverHeathSource.Frozen> frozen = new ArrayList<>(this.freezes.size());

         for (CloverHeathEventPayload ex : this.freezes.values()) {
            double elapsed = age - (ex.tick() - this.cast.startTick());
            if (!(elapsed < 0.0)) {
               double until = this.deadlines.get(ex.targetId());
               frozen.add(
                  new CloverHeathSource.Frozen(
                     ex,
                     age >= until - this.cast.startTick()
                        ? this.def.beat("dissipate") + age - (until - this.cast.startTick())
                        : this.def.beat("impact") + elapsed
                  )
               );
            }
         }

         int live = 0;

         for (CloverMoveDef.Layer l : this.def.layers()) {
            if (!this.personal[l.index()]) {
               if (!this.wall || !wallPractice(l.id())) {
                  live += this.draw(l, age, sink, 2048 - live);
               }
            } else {
               double tail = l.end() + (l.isEmitter() ? l.lifetime() + l.lifetimeJitter() : 0.0);
               int left = 0;
               int remaining = (int)Math.min((double)(2048 - live), Math.min(l.max(), 512.0));

               for (CloverHeathSource.Frozen hit : frozen) {
                  if (hit.sample >= l.start() && hit.sample < tail) {
                     left++;
                  }
               }

               Iterator var26 = frozen.iterator();

               while (true) {
                  if (var26.hasNext()) {
                     CloverHeathSource.Frozen hitx = (CloverHeathSource.Frozen)var26.next();
                     if (hitx.sample < l.start() || hitx.sample >= tail) {
                        continue;
                     }

                     int share = (remaining + left - 1) / left--;
                     if (!l.isEmitter() || share > 0) {
                        this.target = hitx.hit.pos();
                        this.contactSeed = this.seeds.get(hitx.hit.targetId());
                        this.currentTargetId = hitx.hit.targetId();
                        this.currentTargetReleased = hitx.sample >= this.def.beat("dissipate");
                        int used = this.draw(l, hitx.sample, sink, share);
                        live += used;
                        remaining -= used;
                        continue;
                     }
                  }

                  this.target = null;
                  this.currentTargetId = -1;
                  this.currentTargetReleased = false;
                  break;
               }
            }
         }

         if (this.wall) {
            for (CloverHeathEventPayload exx : this.events) {
               double elapsed = age - (exx.tick() - this.cast.startTick());
               if (exx.event().equals("intercept") && elapsed >= 0.0 && elapsed <= 26.0) {
                  this.intercept = exx.pos();

                  for (CloverMoveDef.Layer lx : this.def.layers()) {
                     if (lx.id().equals("steam_0") || lx.id().equals("sparks_0") || lx.id().equals("hit_chips_0") || lx.id().equals("impact_flash")) {
                        live += this.draw(lx, this.def.beat("impact") + elapsed, sink, 2048 - live);
                     }
                  }

                  this.intercept = null;
               }
            }
         }
      }
   }

   void warnings(double t, CloverMoveVfxRenderer renderer) {
      if (!this.cancelled) {
         double[] a = this.local(this.aim);
         CloverHeathKit.AimLive live = CloverHeathKit.page(this.def.id()).aimLive();
         boolean fangLocked = live != null && t >= live.until();
         boolean fangFlash = fangLocked && t < live.until() + 2;
         if (this.own) {
            if (live != null && t >= 0.0 && t < this.def.beat("impact") && (!fangLocked || fangFlash)) {
               circle(renderer, a[0], a[2], fangFlash ? 0.75 : 0.6, fangFlash ? 5 : 3);
               if (fangFlash) {
                  circle(renderer, a[0], a[2], 0.7, 5);
               }

               if (AUDIT_FANG) {
                  this.recordFangQa(t, a, fangLocked, fangFlash);
               }
            }
         } else {
            CloverHeathGeometry.Data data = CloverHeathGeometry.DATA;
            String var9 = this.def.id();
            switch (var9) {
               case "heath_ice_block":
                  if (t >= this.def.beat("release") && t < this.def.beat("impact")) {
                     circle(renderer, a[0], a[2], data.blockRadius());
                  }
                  break;
               case "heath_cage_of_infinite_hail":
                  for (double[] slot : data.hail()) {
                     if (t >= this.def.beat("travel") + slot[2] - 4.0 && t < Math.ceil(this.def.beat("impact") + slot[2])) {
                        circle(renderer, a[0] + slot[0], a[2] + slot[1], CloverHeathKit.page(this.def.id()).splash());
                     }
                  }
                  break;
               case "heath_ground_freeze":
                  double start = this.def.beat("travel") + data.lead();
                  double end = start + (this.def.beat("impact") - start) * data.reach() / 8.0;
                  if (t < this.def.beat("release") || t >= end) {
                     return;
                  }

                  double r = data.reach();
                  double inner = r * Math.max(0.0, Math.floor(t) - start) / (end - start);
                  double prev = -data.angle();

                  for (int i = 1; i <= 40; i++) {
                     double next = data.angle() * (i / 20.0 - 1.0);

                     for (double radius : new double[]{r, inner}) {
                        if (radius > 0.0) {
                           double from = this.reach(prev, radius);
                           double to = this.reach(next, radius);
                           if (from > 0.0 || to > 0.0) {
                              renderer.iceEdge(from * Math.sin(prev), -from * Math.cos(prev), to * Math.sin(next), -to * Math.cos(next));
                           }
                        }
                     }

                     prev = next;
                  }

                  for (double side : new double[]{-data.angle(), data.angle()}) {
                     double far = this.reach(side, r);
                     if (far > inner) {
                        renderer.iceEdge(inner * Math.sin(side), -inner * Math.cos(side), far * Math.sin(side), -far * Math.cos(side));
                     }
                  }
                  break;
               case "heath_heavenly_ice_fang":
                  if (t < this.def.beat("glow") || t >= this.def.beat("impact")) {
                     return;
                  }

                  Vec3 foot = CloverHeathGeometry.fangFoot(new Vec3(a[0], a[1], a[2]));
                  double[][] ring = CloverHeathGeometry.FANG_FOOTPRINT;
                  int frame = fangLocked ? 5 : 3;
                  boolean flash = fangFlash;
                  if (AUDIT_FANG) {
                     this.recordFangQa(t, a, fangLocked, fangFlash);
                  }

                  int n = ring.length;
                  double[][] miters = fangFlash ? miterOffsets(ring, 0.05) : null;

                  for (int i = 0; i < n; i++) {
                     int j = (i + 1) % n;
                     double[] p = ring[i];
                     double[] q = ring[j];

                     for (int k = flash ? -1 : 0; k <= (flash ? 1 : 0); k++) {
                        double mx0 = flash ? miters[i][0] * k : 0.0;
                        double mz0 = flash ? miters[i][1] * k : 0.0;
                        double mx1 = flash ? miters[j][0] * k : 0.0;
                        double mz1 = flash ? miters[j][1] * k : 0.0;
                        renderer.iceEdge(foot.x + p[0] + mx0, foot.z + p[1] + mz0, foot.x + q[0] + mx1, foot.z + q[1] + mz1, frame);
                     }
                  }
            }
         }
      }
   }

   private static double[][] miterOffsets(double[][] ring, double offset) {
      int n = ring.length;
      double[][] out = new double[n][2];

      for (int i = 0; i < n; i++) {
         double[] p0 = ring[(i - 1 + n) % n];
         double[] p1 = ring[i];
         double[] p2 = ring[(i + 1) % n];
         double dx0 = p1[0] - p0[0];
         double dz0 = p1[1] - p0[1];
         double l0 = Math.max(1.0E-5, Math.hypot(dx0, dz0));
         double dx1 = p2[0] - p1[0];
         double dz1 = p2[1] - p1[1];
         double l1 = Math.max(1.0E-5, Math.hypot(dx1, dz1));
         double nx0 = -dz0 / l0;
         double nz0 = dx0 / l0;
         double nx1 = -dz1 / l1;
         double nz1 = dx1 / l1;
         double bx = nx0 + nx1;
         double bz = nz0 + nz1;
         double bl = Math.hypot(bx, bz);
         if (bl < 1.0E-5) {
            out[i][0] = nx1 * offset;
            out[i][1] = nz1 * offset;
         } else {
            double ux = bx / bl;
            double uz = bz / bl;
            double scale = offset / Math.max(0.45, ux * nx1 + uz * nz1);
            out[i][0] = ux * scale;
            out[i][1] = uz * scale;
         }
      }

      return out;
   }

   private void recordFangQa(double age, double[] localAim, boolean locked, boolean flash) {
      if (QA_FANG.size() > 32) {
         QA_FANG.clear();
      }

      Vec3 localFoot = CloverHeathGeometry.fangFoot(new Vec3(localAim[0], localAim[1], localAim[2]));
      double[] wf = this.space.toWorld(new double[]{localFoot.x, localFoot.y, localFoot.z});
      QA_FANG.put(
         (long)this.cast.entityId() << 32 ^ this.cast.startTick() & 4294967295L,
         new CloverHeathSource.FangVisual(this.cast.entityId(), this.cast.startTick(), age, this.aim, new Vec3(wf[0], wf[1], wf[2]), locked, flash, this.own)
      );
   }

   private static void circle(CloverMoveVfxRenderer renderer, double x, double z, double radius) {
      circle(renderer, x, z, radius, 1);
   }

   private static void circle(CloverMoveVfxRenderer renderer, double x, double z, double radius, int frame) {
      double prevX = x + radius;
      double prevZ = z;

      for (int i = 1; i <= 40; i++) {
         double a = i * Math.PI / 20.0;
         double px = x + radius * Math.cos(a);
         double pz = z + radius * Math.sin(a);
         renderer.iceEdge(prevX, prevZ, px, pz, frame);
         prevX = px;
         prevZ = pz;
      }
   }

   CloverMoveSpace space() {
      return this.space;
   }

   int hailCount() {
      return CloverHeathGeometry.DATA.hail().length;
   }

   @Nullable
   Vec3 hail(int i, long tick) {
      double[] slot = CloverHeathGeometry.DATA.hail()[i];
      double[] a = this.local(this.aim);
      if (Math.ceil(this.def.beat("impact") + slot[2]) <= tick - this.cast.startTick()) {
         return null;
      } else {
         double[] w = this.space.toWorld(new double[]{a[0] + slot[0], a[1], a[2] + slot[1]});
         return new Vec3(w[0], w[1], w[2]);
      }
   }

   private boolean gone(String id, double age) {
      if (!id.startsWith("hail_") && !id.startsWith("plume_")) {
         return false;
      } else {
         try {
            return age
               >= CloverClashEffects.stoppedAt(this.cast.entityId(), this.def.id(), this.cast.startTick(), Integer.parseInt(id.substring(id.indexOf(95) + 1)))
                  - this.cast.startTick();
         } catch (NumberFormatException var5) {
            return false;
         }
      }
   }

   @Nullable
   @Override
   public float[] cut() {
      float[] z = this.def.id().equals("heath_ground_freeze") ? CloverClashEffects.waveCut(this.cast.entityId(), this.cast.startTick()) : null;
      return z == null ? null : new float[]{(float)this.space.originX(), (float)this.space.originZ(), z[0], z[1], z[2], z[3], 0.0F, -2.0F};
   }

   private double reach(double angle, double r) {
      float[] z = CloverClashEffects.waveCut(this.cast.entityId(), this.cast.startTick());
      if (z == null) {
         return r;
      } else {
         double[] c = this.space.toLab(new double[]{z[0], this.space.groundY(), z[1]});
         double dx = Math.sin(angle);
         double dz = -Math.cos(angle);
         return ClashRules.waveReach(true, z[3] > 0.0F, r, c[0] * dx + c[2] * dz, c[0] * dz - c[2] * dx, z[2]).stop();
      }
   }

   private void melt(CloverVfxModels.Model model, double[] pose) {
      double[][] panes = CloverHeathGeometry.DATA.wall();
      double width = Math.abs(panes[1][0] - panes[0][0]);

      for (int b = 0; b < model.boneCount(); b++) {
         if (!model.root(b)) {
            for (int i = 0; i < this.sag.length && i < panes.length; i++) {
               double d = Math.abs(-model.pivotX(b) / 16.0 - panes[i][0]);
               if (!(this.sag[i] <= 0.0) && !(d >= width * 0.75)) {
                  double k = 1.0 - this.sag[i] * (1.0 - d / width);
                  pose[b * 9 + 4] = pose[b * 9 + 4] - model.pivotY(b) * (1.0 - k);
                  pose[b * 9 + 7] = pose[b * 9 + 7] * k;
               }
            }
         }
      }
   }

   private int draw(CloverMoveDef.Layer l, double age, CloverVfxSource.Sink sink, int room) {
      if (this.cage && this.gone(l.id(), age)) {
         return 0;
      } else {
         if (this.wall && (l.id().equals("wall") || l.id().equals("wall_caster"))) {
            CloverClashEffects.sag(this.cast.entityId(), this.cast.startTick(), this.cast.startTick() + age, this.sag);
            boolean melted = false;

            for (double s : this.sag) {
               melted |= s > 0.0;
            }

            CloverVfxModels.poseHook = melted ? this::melt : null;
         }

         int var15;
         try {
            var15 = this.drawLayer(l, age, sink, room);
         } finally {
            CloverVfxModels.poseHook = null;
         }

         return var15;
      }
   }

   private int drawLayer(CloverMoveDef.Layer l, double age, CloverVfxSource.Sink sink, int room) {
      if (!l.isSkillCueLayer() && l.activeFor(this.build)) {
         if (!(this.own ? this.ownerHidden : this.otherHidden)[l.index()]
            && !(age < l.start())
            && !(age >= l.end() + (l.isEmitter() ? l.lifetime() + l.lifetimeJitter() + 2.0 : 0.0))) {
            CloverMoveCore.LayerState state = CloverMoveCore.evaluateLayer(this.def, l, age, this, this.motion, room);
            if (state.visible()) {
               CloverMoveDef.DefenderSightline ds = l.defenderSightline();
               if (ds != null && !this.own) {
                  boolean eyeActive = this.localStruck
                     && (!ds.afterLift() || this.localLifted)
                     && (!this.personal[l.index()] || (ds.afterRelease() ? this.currentTargetReleased : this.currentTargetId == this.localPlayerId));
                  if (eyeActive) {
                     sink.viewerHint(0.0, true);
                  }
               }

               String fn = this.lifts[l.index()];
               HeathIceMotion.Lift lift = fn == null
                  ? null
                  : HeathIceMotion.lift(fn, age - l.start(), new CloverMoveMotion.Context(l.start(), l.end(), this.def, l.params(), this, l.index()));
               if (lift != null && state.kind().equals("emitter")) {
                  for (CloverMoveCore.Particle q : state.particles()) {
                     q.pos()[1] += lift.shift(q.pos()[0], q.pos()[2]);
                  }
               }

               if (lift != null && state.kind().equals("model")) {
                  double[] pos = state.pos();
                  double yaw = state.facing() == null ? 0.0 : state.facing()[0];
                  double scale = state.scale();
                  CloverVfxModels.poseHook = (model, pose) -> liftBones(model, pose, lift, pos, yaw, scale);
               }

               CloverMoveCoreVfxSource.walkOne(state, l.index(), sink);
            }

            return state.count();
         } else {
            return 0;
         }
      } else {
         return 0;
      }
   }

   private static void liftBones(CloverVfxModels.Model model, double[] pose, HeathIceMotion.Lift lift, double[] pos, double yaw, double scale) {
      double k = scale / 16.0;
      double c = Math.cos(Math.toRadians(yaw));
      double n = Math.sin(Math.toRadians(yaw));

      for (int b = 0; b < model.boneCount(); b++) {
         if (!model.root(b) && model.root(model.parent(b))) {
            int up = model.parent(b);
            double px = model.restPos(up, 0) + pose[up * 9 + 3] + model.restPos(b, 0) + pose[b * 9 + 3];
            double pz = model.restPos(up, 2) + pose[up * 9 + 5] + model.restPos(b, 2) + pose[b * 9 + 5];
            pose[b * 9 + 4] = pose[b * 9 + 4] + lift.shift(pos[0] + (px * c + pz * n) * k, pos[2] + (pz * c - px * n) * k) / k;
         }
      }
   }

   private static boolean wallPractice(String id) {
      return id.startsWith("standin_fireball_")
         || id.startsWith("steam_")
         || id.startsWith("sparks_")
         || id.startsWith("hit_chips_")
         || id.equals("impact_flash");
   }

   private static Vec3 vector(double[] a) {
      return new Vec3(a[0], a[1], a[2]);
   }

   private double[] local(Vec3 p) {
      return this.space.toLab(new double[]{p.x, p.y, p.z});
   }

   @Override
   public double[] worldAnchor(CloverMoveDef.Layer l) {
      if (this.intercept == null) {
         return new double[3];
      } else {
         double[] p = this.local(this.intercept);
         double[] o = l.offset();
         return new double[]{p[0] - o[0], p[1] - o[1], p[2] - o[2]};
      }
   }

   @Override
   public CloverMoveCore.Frame frame(String name, double tick) {
      CloverMoveCore.Frame f = this.rig.frame(name, tick);
      if (name.startsWith("target_")) {
         double[] pos = this.local(this.target == null ? this.aim : this.target);
         double[] feet = this.rig.frame("target_feet", tick).at();
         pos[1] += f.at()[1] - feet[1];
         return new CloverMoveCore.Frame(pos, f.right(), f.up(), f.forward());
      } else {
         double[] world = this.original.toWorld(f.at());
         Vec3 posed = new Vec3(world[0], world[1], world[2]);
         if (!this.rig.firstPerson() || !name.equals("left_hand") && !name.equals("right_hand")) {
            posed = posed.add(this.actor.subtract(this.cast.origin()));
         }

         return new CloverMoveCore.Frame(this.local(posed), this.direction(f.right()), this.direction(f.up()), this.direction(f.forward()));
      }
   }

   private double[] direction(double[] d) {
      double[] p = this.original.toWorld(d);
      return this.space.dirToLab(new double[]{p[0] - this.original.originX(), p[1] - this.original.groundY(), p[2] - this.original.originZ()});
   }

   private static int seed(int id) {
      int h = -2128831035;

      for (char c : Integer.toString(id).toCharArray()) {
         h = (h ^ c) * 16777619;
      }

      return h;
   }

   @Override
   public int emitterSeed(CloverMoveDef.Layer l) {
      return this.target == null ? (int)l.seed() : (int)CloverMoveCore.hash32((int)l.seed(), this.contactSeed, 0);
   }

   @Override
   public boolean firstPerson() {
      return this.rig.firstPerson();
   }

   @Override
   public SkillBuild skills() {
      return this.build;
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
      return this.actor.y - this.space.groundY();
   }

   @Override
   public double standY(double feet) {
      return this.rig.standY(feet);
   }

   @Override
   public double targetDistance(double authored) {
      double[] a = this.local(this.target == null ? this.aim : this.target);
      return Math.hypot(a[0], a[2]);
   }

   @Override
   public boolean settleOnTerrain() {
      return true;
   }

   @Nullable
   @Override
   public double[][] terrain(double dx, double dz) {
      if (this.def.id().equals("heath_ground_freeze") && this.level != null) {
         long key = Math.round(Math.atan2(dx, dz) * 10000.0);
         double[][] known = this.profiles.get(key);
         if (known != null) {
            return known.length == 0 ? null : known;
         } else {
            double[] w = this.space.toWorld(new double[]{dx, 0.0, dz});
            double[][] out = HeathCrawlTerrain.profile(
               this.blocks(), this.space.originX(), this.space.originZ(), this.space.groundY(), w[0] - this.space.originX(), w[2] - this.space.originZ()
            );
            this.profiles.put(key, out);
            return out.length == 0 ? null : out;
         }
      } else {
         return null;
      }
   }

   private HeathCrawlTerrain.Blocks blocks() {
      if (this.blocks == null) {
         this.blocks = HeathCrawlTerrain.of(Objects.requireNonNull(this.level));
      }

      return this.blocks;
   }

   private double surface(int bx, int bz, double x, double z, double y) {
      return this.level == null ? Double.NaN : HeathCrawlTerrain.surface(this.blocks(), bx, bz, x, z, y);
   }

   private double surfaceAt(double labX, double labZ, double labY) {
      double[] p = this.space.toWorld(new double[]{labX, labY, labZ});
      long key = (long)Math.floor(p[0] * 8.0) << 40 ^ ((long)Math.floor(p[2] * 8.0) & 1048575L) << 20 ^ (long)Math.floor(p[1] * 2.0) & 1048575L;
      Double known = this.surfaces.get(key);
      if (known != null) {
         return known;
      } else {
         double v = this.surface((int)Math.floor(p[0]), (int)Math.floor(p[2]), p[0], p[2], p[1]) - this.space.groundY();
         this.surfaces.put(key, v);
         return v;
      }
   }

   private double faceAt(double labX, double labZ, double fx, double fz, double from, double to) {
      double[] p = this.space.toWorld(new double[]{labX, 0.0, labZ});
      double[] o = this.space.toWorld(new double[]{labX + fx, 0.0, labZ + fz});
      double wx = o[0] - p[0];
      double wz = o[2] - p[2];
      double best = Double.NaN;

      for (int axis = 0; axis < 2; axis++) {
         double pos = axis == 0 ? p[0] : p[2];
         double d = axis == 0 ? wx : wz;
         if (!(Math.abs(d) < 1.0E-9)) {
            double reach = 0.6 * Math.abs(d);

            for (double n = Math.ceil(pos - reach); n <= pos + reach; n++) {
               double sAt = (n - pos) / d;
               if (!(Math.abs(sAt) > 0.6)
                  && (Double.isNaN(best) || !(Math.abs(sAt) >= Math.abs(best)))
                  && Math.abs(this.surfaceAt(labX + fx * (sAt - 0.02), labZ + fz * (sAt - 0.02), from + 0.02) - from) <= 0.1
                  && Math.abs(this.surfaceAt(labX + fx * (sAt + 0.02), labZ + fz * (sAt + 0.02), to + 0.02) - to) <= 0.1) {
                  best = sAt;
               }
            }
         }
      }

      return best;
   }

   boolean folded(int layer) {
      return layer >= 0 && layer < this.folded.length && this.folded[layer];
   }

   boolean crawling() {
      for (double[][] p : this.profiles.values()) {
         if (p.length > 0) {
            return true;
         }
      }

      return false;
   }

   @Nullable
   List<double[]> foldCells(int layer, double[] pos, double[] span, double width, double up) {
      boolean qaPass = CloverHeathFoldQa.record && this.def.layers().get(layer).id().equals("frost_cone");
      double[] key = new double[]{pos[0], pos[1], pos[2], span[0], span[1], span[2], width, up};
      CloverHeathSource.FoldCells known = this.foldCache.get(layer);
      if (known != null && !qaPass && Arrays.equals(known.key(), key)) {
         return known.cells();
      } else {
         List<double[]> cells = this.buildFoldCells(layer, pos, span, width, up);
         this.foldCache.put(layer, new CloverHeathSource.FoldCells(key, cells));
         return cells;
      }
   }

   @Nullable
   private List<double[]> buildFoldCells(int layer, double[] pos, double[] span, double width, double up) {
      ArrayList<double[]> out = new ArrayList<>();
      CloverMoveDef.Layer l = this.def.layers().get(layer);
      List<double[]> strips = HeathIceMotion.fold(new CloverMoveMotion.Context(l.start(), l.end(), this.def, l.params(), this, l.index()), pos, span);
      if (strips == null) {
         return null;
      } else {
         double sl = Math.hypot(span[0], span[2]);
         double fx = span[0] / sl;
         double fz = span[2] / sl;
         double rx = -fz * width;
         double rz = fx * width;
         int nc = Math.max(1, (int)Math.ceil(width * 2.0));
         List<double[]> qa = CloverHeathFoldQa.record && l.id().equals("frost_cone") ? new ArrayList<>() : null;

         for (double[] q : strips) {
            boolean face = Math.abs(q[3]) < 1.0E-9 && Math.abs(q[5]) < 1.0E-9;
            int nr = face ? 1 : Math.max(1, (int)Math.ceil(Math.hypot(q[3], q[5]) * 2.0));

            for (int j = 0; j < nr; j++) {
               for (int i = 0; i < nc; i++) {
                  double t0 = -0.5 + (double)j / nr;
                  double t1 = -0.5 + (double)(j + 1) / nr;
                  double x0 = -0.5 + (double)i / nc;
                  double x1 = -0.5 + (double)(i + 1) / nc;
                  double tc = (t0 + t1) / 2.0;
                  double xc = (x0 + x1) / 2.0;
                  double cx = q[0] + q[3] * tc + rx * xc;
                  double cy = q[1] + q[4] * tc;
                  double cz = q[2] + q[5] * tc + rz * xc;
                  double lift = 0.0;
                  double slide = 0.0;
                  if (face) {
                     double from = q[1] - q[4] / 2.0 - up;
                     double to = q[1] + q[4] / 2.0 - up;
                     double rise = Math.signum(q[4]);
                     double cross = this.faceAt(cx, cz, fx, fz, from, to);
                     if (Double.isNaN(cross)) {
                        continue;
                     }

                     slide = cross - rise * up;
                  } else {
                     double expect = cy - up;
                     double real = this.surfaceAt(cx, cz, expect + 0.02);
                     if (!(Math.abs(real - expect) <= 1.01)) {
                        continue;
                     }

                     lift = real - expect;
                  }

                  double[] cell = new double[20];
                  double[][] corner = new double[][]{{x0, t1}, {x1, t1}, {x1, t0}, {x0, t0}};

                  for (int k = 0; k < 4; k++) {
                     double x = corner[k][0];
                     double t = corner[k][1];
                     cell[3 * k] = q[0] + q[3] * t + rx * x + fx * slide;
                     cell[3 * k + 1] = q[1] + q[4] * t + lift;
                     cell[3 * k + 2] = q[2] + q[5] * t + rz * x + fz * slide;
                     cell[12 + 2 * k] = x + 0.5;
                     cell[13 + 2 * k] = 1.0 - (q[6] + (t + 0.5) * (q[7] - q[6]));
                  }

                  out.add(cell);
                  if (qa != null) {
                     double[] w = this.space.toWorld(new double[]{(cell[0] + cell[6]) / 2.0, (cell[1] + cell[7]) / 2.0, (cell[2] + cell[8]) / 2.0});
                     double[] o = this.space.toWorld(new double[]{fx, 0.0, fz});
                     qa.add(new double[]{w[0], w[1], w[2], face ? 1.0 : 0.0, o[0] - this.space.originX(), o[2] - this.space.originZ()});
                  }
               }
            }
         }

         if (qa != null) {
            CloverHeathFoldQa.cells = qa;
         }

         return out;
      }
   }

   @Override
   public double groundY(double x, double z, double hint) {
      double[] p = this.space.toWorld(new double[]{x, hint, z});
      double floor = CloverMoveVfxRenderer.terrainAt(p[0], p[2], p[1]);
      return Double.isFinite(floor) ? floor - this.space.groundY() : 0.0;
   }

   public record FangVisual(int casterId, long startTick, double age, Vec3 aim, Vec3 foot, boolean locked, boolean flash, boolean own) {
   }

   private record FoldCells(double[] key, @Nullable List<double[]> cells) {
   }

   private record Frozen(CloverHeathEventPayload hit, double sample) {
   }
}
