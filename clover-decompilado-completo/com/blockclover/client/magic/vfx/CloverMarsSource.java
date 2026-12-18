package com.blockclover.client.magic.vfx;

import com.blockclover.client.combat.ClientDodgePose;
import com.blockclover.client.combat.ClientMeleeCombo;
import com.blockclover.client.combat.ClientMeleeLocomotion;
import com.blockclover.client.combat.ClientSwordLocomotion;
import com.blockclover.client.combat.ClientWarnings;
import com.blockclover.client.magic.ClientMarsEffects;
import com.blockclover.client.magic.CloverCastRig;
import com.blockclover.client.magic.CloverEffectClock;
import com.blockclover.client.magic.anim.CloverModeBones;
import com.blockclover.client.skill.ClientSkills;
import com.blockclover.combat.ComboOneMotion;
import com.blockclover.combat.WarningMotion;
import com.blockclover.magic.CloverMarsGeometry;
import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveDef;
import com.blockclover.magic.CloverMoveMotion;
import com.blockclover.magic.CloverMoveSpace;
import com.blockclover.magic.CloverSampledPaths;
import com.blockclover.magic.CloverUnrealMove;
import com.blockclover.magic.motion.MarsSkillMotion;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.CloverMarsEventPayload;
import com.blockclover.skill.CloverSkills;
import com.blockclover.skill.SkillBuild;
import com.blockclover.skill.SkillCueState;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4d;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.jspecify.annotations.Nullable;

final class CloverMarsSource implements CloverVfxSource, CloverMoveCore.Env, CloverMoveMotion {
   private static final int[] ORDER = new int[]{5, 4, 1, 0, 6, 3, 2, 8, 7, 9};
   private static final String[] SWORD_KEYS = new String[]{"sweep_left", "sweep_right", "chop"};
   private static final double[] ZERO = new double[]{0.0, 0.0, 0.0};
   private final ClientMarsEffects.Run run;
   private final CloverMoveDef def;
   private final CloverCastRig rig;
   private final String id;
   private final String[] requires;
   private final boolean[] tells;
   private final CloverMarsGeometry.Puppet[] routes = new CloverMarsGeometry.Puppet[5];
   private final Vec3[] routeFeet = new Vec3[5];
   private final Map<String, CloverMoveCore.Frame> frames = new HashMap<>();
   private final Map<CloverMarsSource.CueStartKey, CloverMarsSource.CueStartPose> cueStartPoses = new HashMap<>();
   private final Map<CloverMarsSource.CueKey, SkillCueState> observedCues = new LinkedHashMap<>();
   private Vec3 pivot;
   private Vec3 aim;
   @Nullable
   private Vec3 harpeTell;
   private double harpeTellAlpha = 1.0;
   private boolean harpeTellExpired;
   private boolean tellFadeOnly;
   private CastStartPayload placement;
   private CloverMoveSpace space;
   private double now;
   private double tick;
   private float part;
   private boolean local;
   private boolean first;
   private boolean over;
   private int room;
   private int count;
   private CloverMoveDef.Layer layer;
   private SkillBuild build = SkillBuild.EMPTY;
   @Nullable
   private SkillCueState activeCue;
   @Nullable
   private CloverMoveDef.KitSpec activeKit;
   private double activeCueStart;
   @Nullable
   private MarsSkillMotion.WearerPose wearerPose;
   private ComboOneMotion.Pose wornPose;
   private Matrix4d body;
   private CloverMarsEventPayload contact;

   CloverMarsSource(ClientMarsEffects.Run run, CloverMoveDef def, CloverCastRig rig) {
      this.run = run;
      this.def = def;
      this.rig = rig;
      this.id = def.id();
      int n = def.layers().size();
      this.requires = new String[n];
      this.tells = new boolean[n];

      for (CloverMoveDef.Layer l : def.layers()) {
         int idx = l.index();
         JsonObject row = def.json().getAsJsonArray("layers").get(idx).getAsJsonObject();
         if (row.has("requiresContact")) {
            this.requires[idx] = row.get("requiresContact").getAsString();
         }

         this.tells[idx] = l.id().equals("tell")
            || l.id().equals("tell_rim")
            || l.id().equals("volley_rim_quartz")
            || l.id().equals("volley_lane")
            || l.id().startsWith("mark");
      }
   }

   void prepare(CastStartPayload p, Vec3 pivot, double now, double tick) {
      this.prepare(p, pivot, now, tick, false);
   }

   void prepare(CastStartPayload p, Vec3 pivot, double now, double tick, boolean tellFadeOnly) {
      this.now = now;
      this.tick = tick;
      this.pivot = pivot;
      this.placement = p;
      this.tellFadeOnly = tellFadeOnly;
      this.part = CloverEffectClock.partial();
      this.over = this.run.baseEnded(now);
      SkillBuild snap = ClientSkills.ofCast(p.entityId(), CloverSkills.castId(this.run.cast.start()));
      if (!snap.isEmpty()) {
         this.build = snap;
      } else if (this.build.isEmpty()) {
         this.build = ClientSkills.ofPlayer(p.entityId());
      }

      String castTag = Long.toString(this.run.cast.start());

      for (SkillCueState cue : ClientSkills.cues(p.entityId())) {
         String tagged = cue.text("cast", "");
         if (tagged.isEmpty() || tagged.equals(castTag)) {
            if ("sheltering_shoulder".equals(cue.kind())) {
               CloverMarsSource.CueKey key = new CloverMarsSource.CueKey(cue.kind(), cue.id(), 0L, "");
               this.observedCues.merge(key, cue, CloverMarsSource::shelterSpan);
            } else {
               String sub = cue.text("blade", cue.text("at", ""));
               this.observedCues.put(new CloverMarsSource.CueKey(cue.kind(), cue.id(), cue.from(), sub), cue);
            }
         }
      }

      this.observedCues.values().removeIf(c -> now > c.until() + 40.0);
      this.activeCue = null;
      this.activeKit = null;
      this.wearerPose = null;
      this.space = new CloverMoveSpace(pivot.x, pivot.y, pivot.z, p.yaw());
      this.aim = CloverMarsGeometry.local(pivot, p.yaw(), p.aim());
      Minecraft mc = Minecraft.getInstance();
      Entity viewer = (Entity)(mc.getCameraEntity() != null ? mc.getCameraEntity() : mc.player);
      this.local = viewer != null && viewer == mc.player && viewer.getId() == p.entityId();
      this.rig.beginFrame();
      this.first = this.local && this.rig.firstPerson();
      this.frames.clear();
      this.wornPose = null;
      this.body = null;
      this.cueStartPoses.keySet().removeIf(k -> now - k.from() > 160.0);
      ClientLevel level = Minecraft.getInstance().level;
      Entity casterEntity = level == null ? null : level.getEntity(p.entityId());
      if (this.id.equals("mars_nemean_armor") && casterEntity instanceof LivingEntity wearer) {
         Vec3 feet = wearer.getPosition(this.part);
         double floor = CloverMoveVfxRenderer.solidGroundAt(feet.x, feet.z, feet.y);
         Vec3 locFeet = this.local(new Vec3(feet.x, Double.isFinite(floor) ? floor : feet.y, feet.z));
         float coverYaw = Mth.rotLerp(this.part, wearer.yHeadRotO, wearer.yHeadRot);
         this.wearerPose = new MarsSkillMotion.WearerPose(array(locFeet), locFeet.y, Math.toRadians(p.yaw() - coverYaw));
      }

      if (this.id.equals("mars_nemean_armor") && casterEntity instanceof AbstractClientPlayer player) {
         CloverModeBones.Bones drawn = CloverModeBones.submitted(player.getId());
         if (drawn != null) {
            this.wornPose = drawn.pose();
            this.body = new Matrix4d().translation(drawn.x(), drawn.y(), drawn.z()).mul(new Matrix4d(drawn.skin()));
         } else {
            ClientSwordLocomotion.Frame frame = ClientSwordLocomotion.sampleForRender(player, this.part);
            if (frame == null) {
               frame = ClientMeleeCombo.frame(player, this.part);
            }

            if (frame == null) {
               frame = ClientMeleeLocomotion.sampleForRender(player, this.part);
            }

            if (frame == null) {
               frame = ClientMeleeLocomotion.ordinaryFrame(player, this.part);
            }

            if (frame != null) {
               this.wornPose = frame.pose();
               Vec3 v = ClientDodgePose.renderFeet(player, this.part, player.getPosition(this.part));
               this.body = new Matrix4d().translation(v.x, v.y, v.z).rotateY(Math.toRadians(180.0F - frame.bodyYaw())).scale(player.getScale() * 0.9375 / 16.0);
            }
         }
      }

      if (this.id.equals("mars_talos_puppet_cluster")) {
         for (int i = 0; i < 5; i++) {
            CloverMarsEventPayload order = this.run.event("order", i);
            Vec3 feet = order == null ? CloverMarsGeometry.fallbackSpot(this.aim, i) : this.local(order.pos());
            if (!feet.equals(this.routeFeet[i])) {
               this.routes[i] = CloverMarsGeometry.puppet(i, feet);
               this.routeFeet[i] = feet;
            }
         }
      }

      this.harpeTell = null;
      this.harpeTellAlpha = 1.0;
      this.harpeTellExpired = false;
      if (this.id.equals("mars_harpe")
         && !this.local
         && this.run.firstTellTick >= 0L
         && !this.run.cancelled
         && this.run.off == null
         && now < this.run.cast.start() + 68L) {
         WarningMotion.State st = ClientWarnings.drawnAir(this.run.cast.casterId(), this.run.cast.start(), "mars_harpe", ClientWarnings.clock(this.part));
         if (st != null) {
            this.harpeTell = new Vec3(st.x(), st.y(), st.z());
            this.harpeTellAlpha = st.alpha();
         } else {
            this.harpeTellExpired = true;
         }
      } else if (this.id.equals("mars_harpe") && tellFadeOnly) {
         this.harpeTellExpired = true;
      }
   }

   boolean harpeTellExpired() {
      return this.harpeTellExpired;
   }

   @Nullable
   private Vec3 harpeTellWorld() {
      if (this.harpeTell != null) {
         return this.harpeTell;
      } else {
         CloverMarsEventPayload warn = this.run.event("tell", -1);
         return warn != null ? warn.pos() : null;
      }
   }

   private static SkillCueState shelterSpan(SkillCueState current, SkillCueState incoming) {
      if (incoming.from() >= current.until()) {
         return incoming;
      } else {
         return incoming.until() <= current.until()
            ? current
            : new SkillCueState(
               current.id(),
               current.kind(),
               current.from(),
               Math.toIntExact(incoming.until() - current.from()),
               current.pos(),
               current.yaw(),
               current.own(),
               current.data()
            );
      }
   }

   private Vec3 local(Vec3 world) {
      return CloverMarsGeometry.local(this.pivot, this.placement.yaw(), world);
   }

   private static double[] array(Vec3 p) {
      return new double[]{p.x, p.y, p.z};
   }

   private static Vec3 vec(double[] p) {
      return new Vec3(p[0], p[1], p[2]);
   }

   private double[] sample(int l, String fn, double t) {
      return CloverSampledPaths.sample(this.id, l, fn, t, this.first);
   }

   private static double[] numbers(JsonArray a) {
      return new double[]{a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble()};
   }

   private static int slot(String s) {
      return Character.isDigit(s.charAt(s.length() - 1)) ? s.charAt(s.length() - 1) - 48 : -1;
   }

   static int bladeLayer(int step) {
      return step >= 0 && step < ORDER.length ? ORDER[step] : -1;
   }

   private static int order(int i) {
      for (int j = 0; j < ORDER.length; j++) {
         if (ORDER[j] == i) {
            return j;
         }
      }

      return -1;
   }

   private static double smooth(double t) {
      t = Math.clamp(t, 0.0, 1.0);
      return t * t * (3.0 - 2.0 * t);
   }

   @Override
   public void evaluate(double clock, CloverVfxSource.Sink sink) {
      this.room = 2048;
      this.count = 0;
      this.contact = null;
      this.activeCue = null;
      this.activeKit = null;
      double struck = this.id.equals("mars_harpe") ? this.struckClear() : 0.0;
      double impact = this.def.beat("impact");

      for (CloverMoveDef.Layer l : this.def.layers()) {
         int idx = l.index();
         this.layer = l;
         boolean isCue = l.isSkillCueLayer();
         if ((!this.over || isCue)
            && l.activeFor(this.build)
            && (this.first ? l.firstPerson() : l.thirdPerson())
            && (this.local ? l.viewsCaster() : l.viewsOthers())) {
            if (isCue) {
               claimCueLayer(l, sink);
               this.evaluateKitSkill(l, l.kitSpec(), sink);
            } else if ((!this.tellFadeOnly || this.tells[idx])
               && (
                  !this.tells[idx]
                     || !this.local
                        && (!this.id.equals("mars_talos_puppet_cluster") || this.warned(slot(l.id())))
                        && (!this.id.equals("mars_harpe") || this.warned(-1))
                        && (
                           !this.id.equals("mars_laevateinn") && !this.id.equals("mars_heavy_armored_titan")
                              || this.run.swing != null && this.warned(this.run.swing.step())
                        )
               )) {
               if (!this.id.equals("mars_harpe") || !l.anchor().equals("path:hits") && !l.anchor().equals("path:grinding")) {
                  if ((!this.id.equals("mars_harpe") || !l.kind().equals("screen") || this.anyHit())
                     && (
                        !this.id.equals("mars_nemean_armor")
                           || !l.id().equals("hit_shards")
                           || this.run.absorbed != null && !(this.now - this.run.absorbed.tick() > 18.0)
                     )
                     && (
                        !this.id.equals("mars_heavy_armored_titan")
                           || !l.id().startsWith("hit_")
                           || this.run.swing != null && this.landed(this.run.swing.step())
                     )
                     && (!this.id.equals("mars_laevateinn") || !l.id().startsWith("swing_") || this.run.swinging(this.now))) {
                     String required = this.requires[l.index()];
                     if (required != null) {
                        int i = this.id.equals("mars_talos_puppet_cluster") ? slot(required) : Arrays.asList(SWORD_KEYS).indexOf(required);
                        if (i < 0 || !this.landed(i)) {
                           continue;
                        }

                        this.contact = this.run.event("hit", i);
                     }

                     if (this.id.equals("mars_laevateinn") && this.run.off != null && this.run.event("ground", 2) == null) {
                        double elapsed = this.now - this.run.off.tick();
                        if (elapsed < 18.0 && l.id().equals("sword")) {
                           double held = this.run.swing == null ? 136.0 : (this.run.swing.step() == 0 ? 168.0 : 192.0);
                           CloverMoveCore.LayerState s = CloverMoveCore.evaluateLayer(this.def, l, held, this, this, this.room);
                           if (s.visible()) {
                              sink.model(
                                 l.index(),
                                 s.pos()[0],
                                 s.pos()[1],
                                 s.pos()[2],
                                 s.rotation()[0],
                                 s.rotation()[1],
                                 s.rotation()[2],
                                 false,
                                 0.0,
                                 0.0,
                                 0.0,
                                 s.scale(),
                                 s.clip(),
                                 s.clipTime(),
                                 s.frame(),
                                 s.palA(),
                                 s.palB(),
                                 s.mix(),
                                 s.shift(),
                                 elapsed / 18.0
                              );
                              this.count++;
                           }
                        }

                        if (l.id().startsWith("crumble_")) {
                           this.draw(l, 236.0 + elapsed, sink);
                        }
                     } else if (!(struck > 0.0) || !(l.start() >= impact) && !this.struckBlade(l)) {
                        this.draw(l, clock, sink);
                     } else {
                        sink.viewerHint(struck, true);
                        this.draw(l, clock, sink);
                        sink.viewerHint(0.0, false);
                     }

                     this.contact = null;
                  }
               } else {
                  for (int i = 0; i < 10; i++) {
                     this.contact = this.run.event("hit", i);
                     if (this.contact != null && this.now >= this.contact.tick() && this.now - this.contact.tick() <= l.lifetime() + 8.0) {
                        double t = 58 + i + this.now - this.contact.tick();
                        if (struck > 0.0) {
                           sink.viewerHint(struck, true);
                        }

                        this.draw(l, t, sink);
                        if (struck > 0.0) {
                           sink.viewerHint(0.0, false);
                        }
                     }
                  }

                  this.contact = null;
               }
            }
         }
      }

      if (this.count > 0) {
         CloverMarsWorldVisuals.submitted(this.id, this.count);
      }
   }

   private void evaluateKitSkill(CloverMoveDef.Layer l, CloverMoveDef.KitSpec kitSpec, CloverVfxSource.Sink sink) {
      if (!this.observedCues.isEmpty()) {
         boolean onLeave = "leave".equals(kitSpec.on());
         int maxInstances = kitSpec.max() > 0 ? kitSpec.max() : 12;
         double extEnd = l.end() + CloverMoveCore.skillExtendTicks(l, this.build);
         double rest = l.isEmitter() ? l.lifetime() + l.lifetimeJitter() + 1.0 : 0.0;
         Minecraft mc = Minecraft.getInstance();
         Entity viewer = (Entity)(mc.getCameraEntity() != null ? mc.getCameraEntity() : mc.player);
         int viewerId = viewer != null && viewer == mc.player ? viewer.getId() : Integer.MIN_VALUE;
         boolean fpCam = mc.options.getCameraType().isFirstPerson() && viewer != null;
         int matched = 0;

         for (SkillCueState cue : this.observedCues.values()) {
            if (kitSpec.matchesKind(cue.kind()) && (!kitSpec.own() || cue.id() == this.run.cast.casterId()) && (!cue.own() || this.local)) {
               boolean inRecipientEyes = fpCam && cue.id() == viewerId;
               if ((!kitSpec.hideRecipientEyes() || !inRecipientEyes) && (!kitSpec.onlyRecipientEyes() || inRecipientEyes)) {
                  double edge = onLeave ? cue.until() : cue.from();
                  double startAt = edge + kitSpec.after();
                  if (!(this.now < startAt)) {
                     double stop = onLeave ? Double.POSITIVE_INFINITY : cue.until();
                     double localClock = l.start() + (this.now - startAt);
                     if (!(this.now >= Math.min(stop, startAt + (extEnd - l.start())) + rest)) {
                        if (++matched > maxInstances) {
                           break;
                        }

                        this.activeCue = cue;
                        this.activeKit = kitSpec;
                        this.activeCueStart = startAt;
                        this.draw(l, localClock, sink);
                     }
                  }
               }
            }
         }

         this.activeCue = null;
         this.activeKit = null;
      }
   }

   @Override
   public SkillBuild skills() {
      return this.build;
   }

   @Nullable
   @Override
   public SkillCueState kitInstance() {
      return this.activeCue;
   }

   @Override
   public int emitterSeed(CloverMoveDef.Layer l) {
      if (this.activeCue == null) {
         return (int)l.seed();
      } else {
         String tag = "crystal_debt_mana".equals(this.activeCue.kind())
            ? "mars"
            : this.activeCue.id() + "#" + this.activeCue.from() + "#" + this.activeCue.text("blade", this.activeCue.text("at", ""));
         return (int)CloverMoveCore.hash32((int)l.seed(), (int)CloverMoveDef.seedOf(tag), 0);
      }
   }

   @Override
   public double emitterEnd(CloverMoveDef.Layer l) {
      return this.activeCue != null && this.activeKit != null && !"leave".equals(this.activeKit.on())
         ? Math.min(l.end(), l.start() + Math.max(0.0, this.activeCue.until() - this.activeCueStart))
         : l.end();
   }

   @Override
   public double closeEnd(CloverMoveDef.Layer l, double extendedEnd) {
      return this.activeCue != null && this.activeKit != null && !"leave".equals(this.activeKit.on())
         ? Math.min(extendedEnd, l.start() + Math.max(0.0, this.activeCue.until() - this.activeCueStart))
         : extendedEnd;
   }

   private Vec3 bladeAim(int n) {
      for (int j = n; j >= 0; j--) {
         CloverMarsEventPayload e = this.run.event("aim", j);
         if (e != null) {
            return this.local(e.pos());
         }
      }

      return this.aim;
   }

   private boolean warned(int i) {
      if (this.run.cancelled || this.run.off != null) {
         return false;
      } else if (!this.id.equals("mars_harpe")) {
         CloverMarsEventPayload t = this.run.event("tell", i);
         return t == null ? false : this.now >= t.tick() && this.now < t.tick() + 12L;
      } else {
         return this.run.firstTellTick >= 0L && !this.harpeTellExpired ? this.now >= this.run.firstTellTick && this.now < this.run.cast.start() + 68L : false;
      }
   }

   private boolean anyHit() {
      for (CloverMarsEventPayload e : this.run.events()) {
         if (e.event().equals("hit")) {
            return true;
         }
      }

      return false;
   }

   double groundBase(double base) {
      if (this.layer == null || !this.tells[this.layer.index()] || this.id.equals("mars_laevateinn")) {
         return base;
      } else if (this.id.equals("mars_harpe")) {
         Vec3 pos = this.harpeTellWorld();
         return pos == null ? base : pos.y;
      } else {
         int step = this.id.equals("mars_talos_puppet_cluster")
            ? slot(this.layer.id())
            : (this.id.equals("mars_heavy_armored_titan") && this.run.swing != null ? this.run.swing.step() : -1);
         CloverMarsEventPayload tell = this.run.event("tell", step);
         return tell == null ? base : tell.pos().y;
      }
   }

   boolean airborneTell(String layerId) {
      if (this.id.equals("mars_harpe") && ("mark".equals(layerId) || "volley_rim_quartz".equals(layerId))) {
         Vec3 pos = this.harpeTellWorld();
         if (pos == null) {
            pos = this.placement.aim();
         }

         double solid = CloverMoveVfxRenderer.terrainAt(pos.x, pos.z, pos.y + 0.05);
         return !Double.isFinite(solid) || pos.y - solid > 0.35;
      } else {
         return false;
      }
   }

   private double struckClear() {
      Minecraft mc = Minecraft.getInstance();
      if (!this.local && mc.player != null && mc.getCameraEntity() == mc.player) {
         boolean struck = false;

         for (int i = 0; i < 10 && !struck; i++) {
            CloverMarsEventPayload h = this.run.event("hit", i);
            struck = h != null && h.targetId() == mc.player.getId();
         }

         if (!struck) {
            return 0.0;
         } else {
            double toBody = mc.gameRenderer.mainCamera().position().distanceTo(mc.player.getBoundingBox().getCenter());
            return Math.max(2.6, 2.0 * toBody + 0.4);
         }
      } else {
         return 0.0;
      }
   }

   private boolean struckBlade(CloverMoveDef.Layer l) {
      if (!l.anchor().equals("path:blade")) {
         return false;
      } else {
         CloverMarsEventPayload h = this.run.event("hit", order(slot(l.id())));
         Minecraft mc = Minecraft.getInstance();
         return h != null && mc.player != null && h.targetId() == mc.player.getId() && this.now >= h.tick();
      }
   }

   private boolean landed(int i) {
      CloverMarsEventPayload h = this.run.event("hit", i);
      return h != null
         && (this.run.swing == null || this.id.equals("mars_talos_puppet_cluster") || h.tick() >= this.run.swing.tick() && this.run.swing.step() == i);
   }

   private static void claimCueLayer(CloverMoveDef.Layer l, CloverVfxSource.Sink sink) {
      sink.particle(l.index(), 0.0, 0.0, 0.0, 0, 0, null, null, 0.0, 0, 1.0, 0, 0, null);
   }

   private void draw(CloverMoveDef.Layer l, double clock, CloverVfxSource.Sink sink) {
      double extEnd = l.end() + CloverMoveCore.skillExtendTicks(l, this.build);
      if (!(clock < l.start()) && !(clock >= extEnd + (l.isEmitter() ? l.lifetime() + l.lifetimeJitter() + 1.0 : 0.0))) {
         CloverMoveCore.LayerState s = CloverMoveCore.evaluateLayer(this.def, l, clock, this, this, this.room);
         if (s.visible()) {
            if (l.kind().equals("model") && l.cullNear() > 0.0 && !"frame".equals(l.orient())) {
               double[] w = this.space.toWorld(s.pos());
               Vec3 cam = Minecraft.getInstance().gameRenderer.mainCamera().position();
               double dx = w[0] - cam.x;
               double dy = w[1] - cam.y;
               double dz = w[2] - cam.z;
               if (dx * dx + dy * dy + dz * dz < l.cullNear() * l.cullNear()) {
                  return;
               }
            }

            if (this.id.equals("mars_harpe") && this.tells[l.index()] && this.harpeTellAlpha < 0.999) {
               if (this.harpeTellAlpha <= 0.0) {
                  return;
               }

               double dissolve = Math.clamp(1.0 - (1.0 - s.dissolve()) * this.harpeTellAlpha, 0.0, 1.0);
               if ("sprite".equals(s.kind())) {
                  this.room = this.room - s.count();
                  this.count++;
                  boolean span = s.span() != null;
                  sink.sprite(
                     l.index(),
                     s.pos()[0],
                     s.pos()[1],
                     s.pos()[2],
                     (int)Math.round(s.sizePx()[0]),
                     (int)Math.round(s.sizePx()[1]),
                     s.frame(),
                     s.palA(),
                     s.palB(),
                     s.mix(),
                     s.shift(),
                     dissolve,
                     span,
                     span ? s.span()[0] : 0.0,
                     span ? s.span()[1] : 0.0,
                     span ? s.span()[2] : 0.0,
                     Double.isNaN(s.revealed()) ? 1.0 : s.revealed()
                  );
                  return;
               }

               if ("model".equals(s.kind())) {
                  this.room = this.room - s.count();
                  this.count++;
                  CloverMoveCoreVfxSource.model(s, l.index(), sink, dissolve);
                  return;
               }
            }

            this.room = this.room - s.count();
            this.count = this.count + (l.isEmitter() ? s.count() : 1);
            CloverMoveCoreVfxSource.walkOne(s, l.index(), sink);
            if (CloverMarsWorldVisuals.bladeObserver != null && this.id.equals("mars_harpe") && l.id().equals("blade_0")) {
               double[] w = this.space.toWorld(s.pos());
               CloverMarsWorldVisuals.bladeObserver.drawn(this.run.cast.casterId(), this.now, w[0], w[1], w[2]);
            }

            if (CloverMarsWorldVisuals.titanArmObserver != null
               && this.id.equals("mars_heavy_armored_titan")
               && this.run.swinging(this.now)
               && (l.id().equals("arm_r") || l.id().equals("arm_l"))) {
               CloverMarsWorldVisuals.titanArmObserver.drawn(this.run.cast.casterId(), this.run.swing.step(), this.run.swing.tick(), l.id(), clock);
            }
         }
      }
   }

   @Override
   public double[] path(String fn, double t, CloverMoveMotion.Context ctx) {
      double k = ctx.start() + t;
      int i = (int)ctx.params().num("i", -1.0);
      if (this.id.equals("mars_nemean_armor")) {
         return this.armor(fn, t, k, ctx);
      } else {
         if (this.id.equals("mars_harpe")) {
            double[] skill = this.harpeSkillPath(fn, t, k, ctx);
            if (skill != null || isHarpeSkillFn(fn)) {
               return skill;
            }

            if (fn.equals("volleyLane")) {
               Vec3 warnPos = this.harpeTellWorld();
               Vec3 tellFeet = warnPos != null ? this.local(warnPos) : this.aim;
               return CloverMarsGeometry.harpeVolleyLaneStart(tellFeet);
            }

            if (fn.equals("forming")) {
               Vec3 f = CloverMarsGeometry.harpeForming(k, this.aim);
               return f == null ? null : array(f);
            }

            if (fn.equals("onBlade")) {
               Vec3 ob = CloverMarsGeometry.harpeOnBlade(k, ctx.params().num("r", 0.0), (int)ctx.params().num("salt", 0.0), this.aim);
               return ob == null ? null : array(ob);
            }

            if (fn.equals("glitter")) {
               Vec3 g = CloverMarsGeometry.harpeGlitter(k, bi -> this.bladeAim(order(bi)), this::groundY);
               return g == null ? null : array(g);
            }

            if (fn.equals("hits") || fn.equals("grinding")) {
               if (this.contact == null) {
                  return null;
               }

               double birth = 58 + this.contact.step() + ctx.params().num("late", 0.0);
               if (fn.equals("hits") ? !(Math.abs(k - birth) > 0.51) : !(k < birth) && !(k >= birth + 3.0)) {
                  return array(this.local(this.contact.pos()));
               }

               return null;
            }

            if (i >= 0) {
               int n = order(i);
               CloverMarsEventPayload stopped = this.run.event("hit", n);
               if (stopped == null) {
                  stopped = this.run.event("miss", n);
               }

               double begin = 50 + n;
               if (fn.length() == 5 && fn.startsWith("shed") && Character.isDigit(fn.charAt(4))) {
                  return array(CloverMarsGeometry.harpeShed(i, fn.charAt(4) - '0', k, this.bladeAim(n)));
               }

               if (fn.equals("blade") && stopped != null && k >= stopped.tick() - this.run.cast.start()) {
                  return array(this.local(stopped.pos()));
               }

               if (fn.equals("blade") || fn.equals("heading")) {
                  Vec3 to = k < begin ? this.aim : this.bladeAim(n);
                  return array(fn.equals("heading") ? CloverMarsGeometry.harpeHeading(i, k, to) : CloverMarsGeometry.harpeBlade(i, k, to));
               }
            }
         }

         double[] p = this.sample(ctx.layer(), fn, k);
         if (p == null) {
            return null;
         } else if (this.id.equals("mars_talos_puppet_cluster")) {
            return this.puppet(fn, k, ctx, p);
         } else {
            if (this.id.equals("mars_laevateinn")) {
               if (this.run.off != null && this.run.event("ground", 2) == null && this.layer.id().startsWith("crumble_")) {
                  double held = this.run.swing == null ? 136.0 : (this.run.swing.step() == 0 ? 168.0 : 192.0);
                  double[] grip = this.sample(-1, "grip", held);
                  double[] tip = this.sample(-1, "tip", held);
                  if (grip != null && tip != null) {
                     double u = Math.clamp((k - 236.0) / 18.0, 0.0, 1.0);
                     return array(vec(tip).lerp(vec(grip), u));
                  }
               }

               if (this.contact != null) {
                  double[] baked = this.sample(-1, "target", k);
                  if (baked != null) {
                     return array(vec(p).add(this.local(this.contact.pos())).subtract(vec(baked)));
                  }
               }

               if (fn.equals("tell") && this.run.swing != null && this.run.swing.step() == 2) {
                  double[] base = this.sample(-1, "target_feet", 211.0);
                  double[] ride = this.sample(-1, "ride", 211.0);
                  if (base != null && ride != null) {
                     Vec3 shift = this.swordBite(this.aim, vec(ride)).subtract(this.swordBite(vec(base), vec(ride)));
                     p[0] += shift.x;
                     p[2] += shift.z;
                  }

                  return p;
               }

               if (k >= 204.0) {
                  double[] base = this.sample(-1, "target_feet", 211.0);
                  double[] ride = this.sample(-1, "ride", 211.0);
                  if (base != null && ride != null) {
                     Vec3 shift = this.swordBite(this.aim, vec(ride)).subtract(this.swordBite(vec(base), vec(ride)));
                     double h = smooth((k - 204.0) / 4.0);
                     double v = Math.pow(Math.clamp((k - 204.0) / 7.0, 0.0, 1.0), 2.0);
                     p[0] += h * shift.x;
                     p[1] += v * shift.y;
                     p[2] += h * shift.z;
                  }
               }
            }

            if (this.id.equals("mars_heavy_armored_titan") && this.tells[this.layer.index()] && this.run.swing != null) {
               CloverMarsEventPayload h = this.run.event("tell", this.run.swing.step());
               if (h != null) {
                  return array(this.local(h.pos()).add(0.0, 0.02, 0.0));
               }
            }

            return p;
         }
      }
   }

   private static boolean isHarpeSkillFn(String fn) {
      return switch (fn) {
         case "facetSeat", "facetInto", "facetTip", "facetSpall", "fractureFacing", "facetSpallFacing" -> true;
         default -> false;
      };
   }

   @Nullable
   private double[] harpeSkillPath(String fn, double t, double k, CloverMoveMotion.Context ctx) {
      return switch (fn) {
         case "facetSeat" -> MarsSkillMotion.facetSeat(this.frame("target_chest", k));
         case "facetInto" -> MarsSkillMotion.facetInto(this.frame("target_chest", k));
         case "facetTip" -> MarsSkillMotion.facetTip(this.frame("target_chest", k));
         case "facetSpall" -> {
            CloverMarsSource.CueStartPose pose = this.cueStartPose(ctx.start());
            yield MarsSkillMotion.facetSpall(
               t, pose.target(), pose.chest(), ctx.params().num("branch", 0.0) != 0.0, ctx.params().num("side", 1.0), (int)ctx.params().num("rank", -1.0)
            );
         }
         case "fractureFacing" -> {
            CloverMarsSource.CueStartPose pose = this.cueStartPose(ctx.start());
            yield MarsSkillMotion.fractureFacing(pose.chest(), pose.target().at());
         }
         case "facetSpallFacing" -> {
            CloverMarsSource.CueStartPose pose = this.cueStartPose(ctx.start());
            yield MarsSkillMotion.facetSpallFacing(t, pose.target().forward(), ctx.params().num("branch", 0.0) != 0.0, ctx.params().num("side", 1.0));
         }
         default -> null;
      };
   }

   @Override
   public CloverMoveMotion.Span span(String fn, double t, CloverMoveMotion.Context ctx) {
      if ("volleyLaneLine".equals(fn)) {
         Vec3 warnPos = this.harpeTellWorld();
         Vec3 tellFeet = warnPos != null ? this.local(warnPos) : this.aim;
         return CloverMarsGeometry.harpeVolleyLaneSpan(tellFeet);
      } else {
         throw new IllegalArgumentException("no span function " + fn);
      }
   }

   @Override
   public double scale(String fn, double t, CloverMoveMotion.Context ctx) {
      if ("facetSpallScale".equals(fn)) {
         CloverMarsSource.CueStartPose pose = this.cueStartPose(ctx.start());
         return MarsSkillMotion.facetSpallScale(pose.chest(), pose.target().at());
      } else if ("fractureScale".equals(fn)) {
         CloverMarsSource.CueStartPose pose = this.cueStartPose(ctx.start());
         return MarsSkillMotion.fractureScale(pose.chest(), pose.target().at());
      } else {
         throw new IllegalArgumentException("no scale function " + fn);
      }
   }

   @Override
   public double bonePitch(String fn, double headPitch) {
      if ("collarPitch".equals(fn)) {
         return Math.min(headPitch, 0.0);
      } else {
         throw new IllegalArgumentException("no bonePitch function " + fn);
      }
   }

   private CloverMarsSource.CueStartPose cueStartPose(double k) {
      if (this.activeCue == null) {
         return new CloverMarsSource.CueStartPose(this.frame("target_chest", k), this.frame("chest", k).at());
      } else {
         CloverMarsSource.CueStartKey key = new CloverMarsSource.CueStartKey(this.activeCue.kind(), this.activeCue.id(), this.activeCue.from());
         return this.cueStartPoses.computeIfAbsent(key, x -> new CloverMarsSource.CueStartPose(this.frame("target_chest", k).copy(), this.casterChestLocal()));
      }
   }

   private double[] casterChestLocal() {
      ClientLevel level = Minecraft.getInstance().level;
      Entity caster = level == null ? null : level.getEntity(this.run.cast.casterId());
      return caster != null ? array(this.local(caster.getPosition(this.part).add(0.0, 1.2, 0.0))) : new double[]{0.0, 1.2, 0.0};
   }

   private Vec3 swordBite(Vec3 feet, Vec3 rider) {
      return CloverMarsGeometry.swordShift(feet.subtract(rider.x, 0.0, rider.z));
   }

   private double[] puppet(String fn, double t, CloverMoveMotion.Context ctx, double[] p) {
      int i = (int)ctx.params().num("k", -1.0);
      if (fn.startsWith("crystalSite")) {
         i = slot(fn);
      }

      if (i < 0 && (fn.equals("bootDust") || fn.equals("shedChips"))) {
         double best = Double.POSITIVE_INFINITY;

         for (int n = 0; n < 5; n++) {
            double[] old = this.sample(-1, "feet" + n, t);
            if (old != null) {
               double d = Math.hypot(old[0] - p[0], old[2] - p[2]);
               if (d < best) {
                  best = d;
                  i = n;
               }
            }
         }
      }

      if (i >= 0 && this.routes[i] != null) {
         CloverMarsGeometry.Puppet route = this.routes[i];
         if (fn.equals("facing")) {
            return array(route.facing(t));
         } else if (fn.equals("hit")) {
            return array(this.contact == null ? route.fist() : this.local(this.contact.pos()));
         } else if (fn.equals("mark")) {
            CloverMarsEventPayload warn = this.run.event("tell", i);
            return warn == null ? null : array(this.local(warn.pos()).add(0.0, 0.026, 0.0));
         } else {
            Vec3 pos = route.position(t);
            double[] start = this.sample(-1, "feet" + i, t);
            double[] dir = this.sample(-1, "facing" + i, t);
            if (start != null && dir != null) {
               Vec3 forward = route.facing(t);
               double angle = Math.atan2(-forward.x, -forward.z) - Math.atan2(-dir[0], -dir[2]);
               double co = Math.cos(angle);
               double si = Math.sin(angle);
               double x = p[0] - start[0];
               double z = p[2] - start[2];
               double floor = this.groundY(pos.x, pos.z, this.routeFeet[i] != null ? Math.max(0.0, this.routeFeet[i].y) + 0.05 : 0.05);
               if (!Double.isFinite(floor)) {
                  floor = pos.y;
               }

               return new double[]{pos.x + co * x + si * z, p[1] + floor, pos.z - si * x + co * z};
            } else {
               return p;
            }
         }
      } else {
         return p;
      }
   }

   @Nullable
   private double[] armor(String fn, double t, double k, CloverMoveMotion.Context ctx) {
      switch (fn) {
         case "coverFeet":
            return MarsSkillMotion.coverFeet(this.wearerPose);
         case "coverFacing":
            return MarsSkillMotion.coverFacing(this.wearerPose);
         case "glintPlateR":
            return MarsSkillMotion.glintPlateR(this.frame("right_upper_arm", k));
         case "glintPlateL":
            return MarsSkillMotion.glintPlateL(this.frame("left_upper_arm", k));
         case "glintFistR":
            return MarsSkillMotion.glintFistR(this.liveFirstFrame("right_hand", k));
         case "glintFistL":
            return MarsSkillMotion.glintFistL(this.liveFirstFrame("left_hand", k));
         case "peelPlate":
            return MarsSkillMotion.peelPlate(t, ctx.end() - ctx.start(), this.frame("right_upper_arm", k));
         case "peelFist":
            return MarsSkillMotion.peelFist(t, ctx.end() - ctx.start(), this.liveFirstFrame("right_hand", k), this.liveFirstFrame("eye", k));
         default:
            JsonObject o = ctx.params().json();
            JsonElement point = o;
            if (fn.equals("fitted")) {
               point = o.getAsJsonObject("sites").get(Integer.toString((int)Math.floor(k)));
            } else if (fn.startsWith("shed")) {
               JsonElement lanes = o.getAsJsonObject("spots").get(Integer.toString((int)Math.round(k)));
               int lane = fn.charAt(4) - 'A';
               if (lanes == null || !lanes.isJsonArray() || lane < 0 || lane >= lanes.getAsJsonArray().size()) {
                  return null;
               }

               point = lanes.getAsJsonArray().get(lane);
            }

            if (point == null || point.isJsonNull()) {
               return null;
            } else if (point.isJsonArray()) {
               return numbers(point.getAsJsonArray());
            } else {
               JsonObject site = point.getAsJsonObject();
               if (!this.first || site.has("hand") && site.get("hand").getAsBoolean()) {
                  String name = site.get("anchor").getAsString();
                  CloverMoveCore.Frame f = this.frame(CloverMoveCore.rigName(name), k);
                  double[] q = numbers(site.getAsJsonArray("point"));
                  double[] a = (double[])f.at().clone();

                  for (int j = 0; j < 3; j++) {
                     a[j] += f.right()[j] * q[0] + f.up()[j] * q[1] - f.forward()[j] * q[2];
                  }

                  return a;
               } else {
                  return null;
               }
            }
      }
   }

   @Override
   public CloverMoveCore.Frame frame(String name, double k) {
      if (name.startsWith("target")) {
         if (this.activeCue != null) {
            CloverMoveCore.Frame cueFrame = this.cueTargetFrame(name, this.activeCue);
            if (cueFrame != null) {
               return cueFrame;
            }
         }

         Vec3 warnPos = this.id.equals("mars_harpe") && this.tells[this.layer.index()] ? this.harpeTellWorld() : null;
         Vec3 p = warnPos != null ? this.local(warnPos) : this.aim;
         if (name.equals("target_chest")) {
            p = p.add(0.0, 1.0, 0.0);
         }

         if (name.equals("target_head")) {
            p = p.add(0.0, 1.62, 0.0);
         }

         return new CloverMoveCore.Frame(array(p), new double[]{1.0, 0.0, 0.0}, new double[]{0.0, 1.0, 0.0}, new double[]{0.0, 0.0, -1.0});
      } else {
         boolean worn = !this.first && this.id.equals("mars_nemean_armor") && this.body != null && CloverUnrealMove.socket(name) != null;
         CloverMoveCore.Frame frame = worn ? this.frames.computeIfAbsent(name, this::bone) : this.rig.frame(name, k);
         if (this.id.equals("mars_nemean_armor") && name.equals("head") && this.layer.id().equals("collar")) {
            CloverMoveCore.Frame chest = worn ? this.frames.computeIfAbsent("chest", this::bone) : this.rig.frame("chest", k);
            double pitch = Math.asin(Math.clamp(vec(frame.forward()).dot(vec(chest.up())), -1.0, 1.0));
            if (pitch > 1.0E-9) {
               double c = Math.cos(-pitch);
               double s = Math.sin(-pitch);
               Vec3 front = vec(frame.forward());
               Vec3 oldUp = vec(frame.up());
               Vec3 up = oldUp.scale(c).subtract(front.scale(s));
               return new CloverMoveCore.Frame(
                  array(vec(frame.at()).add(up.subtract(oldUp).scale(0.25))), frame.right(), array(up), array(front.scale(c).add(oldUp.scale(s)))
               );
            }
         }

         return frame;
      }
   }

   private CloverMoveCore.Frame liveFirstFrame(String name, double k) {
      CloverMoveCore.Frame f = this.frame(name, k);
      if (!this.first) {
         return f;
      } else {
         CloverMoveSpace from = this.rig.space();
         if (from.equals(this.space)) {
            return f;
         } else {
            double[] o = from.toWorld(ZERO);
            return new CloverMoveCore.Frame(
               this.space.toLab(from.toWorld(f.at())),
               this.reframeDir(from, o, f.right()),
               this.reframeDir(from, o, f.up()),
               this.reframeDir(from, o, f.forward())
            );
         }
      }
   }

   private double[] reframeDir(CloverMoveSpace from, double[] originWorld, double[] labDir) {
      double[] w = from.toWorld(labDir);
      return this.space.dirToLab(new double[]{w[0] - originWorld[0], w[1] - originWorld[1], w[2] - originWorld[2]});
   }

   private CloverMoveCore.Frame bone(String name) {
      CloverUnrealMove.Point s = CloverUnrealMove.socket(name);
      String boneName = CloverUnrealMove.BONES.get(s.bone());
      boolean upper = boneName.endsWith("Arm");
      Matrix4f b = this.wornPose.boneMatrix(boneName, (float)s.y() + (upper ? 2 : 0), new Matrix4f());
      Matrix4d m = new Matrix4d(this.body).mul(new Matrix4d(b)).translate(s.x(), s.y(), s.z());
      Vec3 pos = new Vec3(m.m30(), m.m31(), m.m32());
      double[] center = array(this.local(pos));
      double[][] axes = new double[][]{{1.0, 0.0, 0.0}, {0.0, 1.0, 0.0}, {0.0, 0.0, -1.0}};

      for (int j = 0; j < 3; j++) {
         Vector3d v = m.transformDirection(new Vector3d(axes[j])).normalize();
         axes[j] = this.space.dirToLab(new double[]{v.x, v.y, v.z});
      }

      return new CloverMoveCore.Frame(center, axes[0], axes[1], axes[2]);
   }

   @Nullable
   private CloverMoveCore.Frame cueTargetFrame(String name, SkillCueState cue) {
      ClientLevel level = Minecraft.getInstance().level;
      Entity subject = level == null ? null : level.getEntity(cue.id());
      if (subject == null) {
         return null;
      } else {
         boolean facet = "set_the_edge".equals(cue.kind()) || "chisel_edge".equals(cue.kind()) || "crystal_provocation".equals(cue.kind());
         if (facet && name.equals("target_chest")) {
            boolean back = "1".equals(cue.text("back", ""));
            CloverModeBones.Bones drawn = CloverModeBones.submitted(subject.getId());
            if (drawn == null) {
               Vec3 feet = subject.getPosition(this.part);
               float bodyYaw = subject instanceof LivingEntity living
                  ? Mth.rotLerp(this.part, living.yBodyRotO, living.yBodyRot)
                  : subject.getViewYRot(this.part);
               double rad = Math.toRadians(bodyYaw);
               double fx = -Math.sin(rad);
               double fz = Math.cos(rad);
               double outX = back ? -fx : fx;
               double outZ = back ? -fz : fz;
               double depth = Math.max(0.117, subject.getBbWidth() * 0.2);
               double chestY = subject.getBbHeight() * 0.635;
               Vec3 seatWorld = feet.add(outX * depth, chestY, outZ * depth);
               double[] fwd = this.space.dirToLab(new double[]{-outX, 0.0, -outZ});
               double n = Math.hypot(fwd[0], fwd[2]);
               if (n > 1.0E-7) {
                  fwd[0] /= n;
                  fwd[2] /= n;
               }

               double[] right = new double[]{-fwd[2], 0.0, fwd[0]};
               return new CloverMoveCore.Frame(array(this.local(seatWorld)), right, new double[]{0.0, 1.0, 0.0}, fwd);
            } else {
               Matrix4f bm = drawn.pose().boneMatrix("bipedBody", 19.5F, new Matrix4f());
               Matrix4d m = new Matrix4d()
                  .translation(drawn.x(), drawn.y(), drawn.z())
                  .mul(new Matrix4d(drawn.skin()))
                  .mul(new Matrix4d(bm))
                  .translate(0.0, 19.5, back ? 2.0 : -2.0);
               double[] center = array(this.local(new Vec3(m.m30(), m.m31(), m.m32())));
               double sign = back ? 1.0 : -1.0;
               double[][] raw = new double[][]{{sign, 0.0, 0.0}, {0.0, 1.0, 0.0}, {0.0, 0.0, -sign}};
               double[][] axes = new double[3][];

               for (int j = 0; j < 3; j++) {
                  Vector3d v = m.transformDirection(new Vector3d(raw[j])).normalize();
                  axes[j] = this.space.dirToLab(new double[]{v.x, v.y, v.z});
               }

               return new CloverMoveCore.Frame(center, axes[0], axes[1], axes[2]);
            }
         } else {
            double h = name.equals("target_head") ? 1.75 : (name.equals("target_feet") ? 0.0 : 1.2);
            if (this.activeKit != null && this.activeKit.at() != null) {
               h = "head".equals(this.activeKit.at()) ? 1.75 : ("feet".equals(this.activeKit.at()) ? 0.0 : 1.2);
            }

            Vec3 pos = this.local(subject.getPosition(this.part).add(0.0, h, 0.0));
            return new CloverMoveCore.Frame(array(pos), new double[]{1.0, 0.0, 0.0}, new double[]{0.0, 1.0, 0.0}, new double[]{0.0, 0.0, -1.0});
         }
      }
   }

   @Override
   public long castSeed() {
      return 0L;
   }

   @Override
   public boolean firstPerson() {
      return this.first;
   }

   @Override
   public double[][] bookRim(double k) {
      return this.rig.bookRim(k);
   }

   @Override
   public boolean settleOnTerrain() {
      return true;
   }

   @Override
   public double groundY(double x, double z, double y) {
      double[] p = this.space.toWorld(new double[]{x, y, z});
      return CloverMoveVfxRenderer.terrainAt(p[0], p[2], p[1]) - this.pivot.y;
   }

   private record CueKey(String kind, int subject, long from, String sub) {
   }

   private record CueStartKey(String kind, int subject, long from) {
   }

   private record CueStartPose(CloverMoveCore.Frame target, double[] chest) {
   }
}
