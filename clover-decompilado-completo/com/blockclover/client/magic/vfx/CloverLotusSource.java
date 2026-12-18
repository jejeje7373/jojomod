package com.blockclover.client.magic.vfx;

import com.blockclover.client.combat.ClientWarnings;
import com.blockclover.client.magic.ClientLotusEffects;
import com.blockclover.client.magic.CloverCastRig;
import com.blockclover.client.skill.ClientSkills;
import com.blockclover.combat.CloverLotusCombat;
import com.blockclover.combat.WarningMotion;
import com.blockclover.magic.CloverLotusKit;
import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveDef;
import com.blockclover.magic.CloverMoveMotion;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.CloverLotusEventPayload;
import com.blockclover.skill.CloverSkills;
import com.blockclover.skill.SkillBuild;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

final class CloverLotusSource implements CloverVfxSource, CloverMoveCore.Env {
   static final int PUFF_TICKS = 20;
   static final double DOME_PUFF_SHRINK = 0.16;
   static final double DOME_PUFF_DROP = 1.2;
   private final CloverMoveDef def;
   private final CloverMoveMotion motion;
   private final CloverCastRig rig;
   private final CastStartPayload cast;
   private final boolean dome;
   private final boolean cross;
   private final boolean garden;
   private final boolean hermit;
   private final boolean cart;
   private final boolean[] casterHidden;
   private final boolean[] othersHidden;
   private final Vec3[] feetAtTick;
   private static final String MARK_KEY = "lotus_mark";
   private int crossRead;
   private List<CloverLotusEventPayload> events = List.of();
   @Nullable
   private Vec3 center;
   @Nullable
   private Vec3 personalReveal;
   @Nullable
   private Vec3 cartLanding;
   @Nullable
   private Vec3 casterFeet;
   @Nullable
   private Vec3 formation;
   private double now;
   private double visualAge;
   private double socketBias;
   @Nullable
   private Vec3 strand;
   private boolean caught;
   private boolean impacted;
   private boolean friendlyView;
   private boolean ownView;
   private boolean concealed;
   private boolean gardenRecipientEyes;
   @Nullable
   private LivingEntity stalkCaster;
   private int doors;

   CloverLotusSource(CloverMoveDef def, CloverCastRig rig, CastStartPayload cast) {
      this.def = def;
      this.rig = rig;
      this.cast = cast;
      this.dome = def.id().equals("lotus_degenerate_kings_smoke_prison");
      this.cross = def.id().equals("lotus_smoke_binding_cross_prison");
      this.garden = def.id().equals("lotus_smoke_garden");
      this.hermit = def.id().equals("lotus_hermits_thick_smoke");
      this.cart = def.id().equals("lotus_bustling_lazy_vehicle");
      this.feetAtTick = new Vec3[this.hermit ? (int)Math.ceil(def.lastTick()) + 1 : 0];
      CloverMoveMotion paths = CloverMoveMotion.forMove(def);
      this.motion = this.cart
         ? (fn, t, ctx) -> {
            double[] p = paths.path(fn, t, ctx);
            if (fn.equals("cart") && this.cartLanding != null) {
               return rig.toLab(this.cartLanding);
            } else {
               if (this.formation != null) {
                  translate(p, rig.toLab(this.formation));
               }

               return p;
            }
         }
         : (
            this.hermit
               ? (fn, t, ctx) -> fn.equals("spill") && this.personalReveal != null
                  ? rig.toLab(this.personalReveal.add(0.0, 0.02, 0.0))
                  : paths.path(fn, t, ctx)
               : paths
         );
      int n = def.layers().size();
      this.casterHidden = new boolean[n];
      this.othersHidden = new boolean[n];
      JsonArray layers = def.json().getAsJsonArray("layers");

      for (int i = 0; i < n; i++) {
         JsonObject views = layers.get(i).getAsJsonObject().getAsJsonObject("views");
         if (views != null) {
            this.casterHidden[i] = views.has("caster") && !views.get("caster").getAsBoolean();
            this.othersHidden[i] = views.has("others") && !views.get("others").getAsBoolean();
         }
      }
   }

   @Override
   public void evaluate(double age, CloverVfxSource.Sink sink) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.level != null) {
         this.rig.beginFrame();
         this.now = age;
         this.visualAge = age;
         this.doors = 0;
         this.center = null;
         this.personalReveal = null;
         this.cartLanding = null;
         this.formation = null;
         this.caught = this.impacted = this.concealed = false;
         boolean dropped = false;
         Entity owner = mc.level.getEntity(this.cast.entityId());
         this.casterFeet = owner == null ? this.cast.origin() : owner.getPosition(mc.getDeltaTracker().getGameTimeDeltaPartialTick(false));
         int wholeTick = (int)Math.floor(age);
         if (wholeTick >= 0 && wholeTick < this.feetAtTick.length && owner != null) {
            this.feetAtTick[wholeTick] = owner.getPosition(0.0F);
         }

         Entity rawCam = mc.getCameraEntity();
         Entity camEntity = (Entity)(rawCam != null && !(rawCam instanceof ArmorStand) ? rawCam : mc.player);
         LivingEntity viewer = (LivingEntity)(camEntity instanceof LivingEntity l ? l : mc.player);
         this.ownView = owner != null && owner == camEntity;
         this.friendlyView = this.ownView || owner instanceof LivingEntity living && viewer != null && CloverLotusCombat.ally(living, viewer);
         this.stalkCaster = null;
         boolean gardenHitViewer = false;
         this.events = ClientLotusEffects.events(this.cast.entityId(), this.cast.startTick());

         for (CloverLotusEventPayload e : this.events) {
            String elapsed = e.event();
            switch (elapsed) {
               case "drop":
                  dropped = true;
                  break;
               case "tell":
               case "steer":
                  this.center = e.pos();
                  break;
               case "impact":
                  this.impacted = e.targetId() >= 0;
                  break;
               case "pulse":
                  if (this.garden && !this.friendlyView && viewer != null && e.targetId() == viewer.getId()) {
                     gardenHitViewer = true;
                  }
                  break;
               case "bind":
                  this.caught = true;
                  this.center = e.pos();
                  break;
               case "breach":
                  this.doors = this.doors | 1 << (e.value() & 7);
                  break;
               case "refill":
                  this.doors = this.doors & ~(1 << (e.value() & 7));
                  break;
               case "endField":
                  if (this.dome) {
                     this.visualAge = this.ending(e, "dissipate");
                     this.doors = 0;
                  }
                  break;
               case "free":
                  if (this.cross) {
                     this.visualAge = this.ending(e, "dissipate");
                  }
                  break;
               case "cloak":
                  if (this.cast.entityId() == e.targetId()) {
                     this.concealed = true;
                     this.formation = e.pos();
                  }
                  break;
               case "reveal":
                  if (e.targetId() == this.cast.entityId()) {
                     this.concealed = false;
                     this.personalReveal = e.pos();
                     this.visualAge = this.ending(e, "dissipate");
                  }
                  break;
               case "boarding":
                  this.formation = e.pos();
                  break;
               case "releaseCart":
                  this.cartLanding = e.pos();
                  this.visualAge = this.ending(e, "impact");
            }
         }

         if (!dropped) {
            if ((this.cross || this.garden) && !this.caught) {
               double clientNow = ClientWarnings.now();
               this.sampleCross(clientNow);
               WarningMotion.State drawn = ClientWarnings.drawn(this.cast.entityId(), this.cast.startTick(), "lotus_mark", clientNow);
               if (drawn != null) {
                  this.center = new Vec3(drawn.x(), drawn.y(), drawn.z());
                  ClientLotusEffects.recordAuditCenter(this.cast.entityId(), this.cast.startTick(), this.center);
               }
            }

            this.gardenRecipientEyes = gardenHitViewer && viewer != null && mc.options.getCameraType().isFirstPerson() && rawCam == viewer;
            if (this.gardenRecipientEyes && this.center != null && viewer != null && owner instanceof LivingEntity caster) {
               CloverLotusKit.Page page = CloverLotusKit.page("lotus_smoke_garden");
               SkillBuild build = this.skills();
               boolean extended = build.active("long_reach")
                  && Math.hypot(this.center.x - this.cast.origin().x, this.center.z - this.cast.origin().z) > page.range();
               boolean widened = build.active("twisted_stem") && Math.hypot(this.center.x - viewer.getX(), this.center.z - viewer.getZ()) >= page.radius();
               if (extended || widened) {
                  this.stalkCaster = caster;
               }
            }

            if (this.hermit && this.formation == null) {
               this.formation = this.casterFeet;
            }

            if (this.cart && this.formation == null) {
               this.formation = this.cast.origin();
            }

            this.socketBias = 0.0;
            this.draw(this.visualAge, this::allowed, sink, null);

            for (CloverLotusEventPayload e : this.events) {
               double elapsed = age - (e.tick() - this.cast.startTick());
               if (!(elapsed < 0.0)) {
                  if (this.garden && e.event().equals("pulse") && elapsed < 15.0) {
                     double sample = this.def.beat("impact") + 8.0 + elapsed;
                     this.strand = e.pos();
                     this.socketBias = age - sample;
                     this.draw(sample, lx -> lx.id().equals("strand_0"), sink, null);
                     this.strand = null;
                     this.socketBias = 0.0;
                  }

                  if (elapsed < 20.0) {
                     this.puff(e, elapsed, sink);
                  }

                  if (this.hermit && e.event().equals("reveal") && e.targetId() != this.cast.entityId() && elapsed < 28.0) {
                     double[] shift = this.rig.toLab(e.pos());
                     shift[0]--;
                     shift[2] += 0.9;
                     this.draw(
                        this.def.beat("dissipate") + elapsed,
                        lx -> lx.id().equals("spill_ally") || lx.id().equals("burst_ally") || lx.id().equals("puff_ally"),
                        sink,
                        shift
                     );
                  } else if (this.dome && e.event().equals("breach") && elapsed < 19.0 && this.center != null) {
                     this.drawBreach(e, elapsed, sink);
                  }
               }
            }
         }
      }
   }

   private void puff(CloverLotusEventPayload e, double elapsed, CloverVfxSource.Sink sink) {
      int n = (int)this.events.stream().filter(v -> v.event().equals("struggle") && v.tick() < e.tick()).count();
      String var6 = e.event();
      switch (var6) {
         case "pulse":
            if (this.garden) {
               this.replay("ash", elapsed, e.pos(), sink);
            }

            if (this.dome) {
               this.domePuff(elapsed, e.pos(), sink);
            }
            break;
         case "struggle":
            if (this.cross) {
               this.replay("wisp" + n % 5, elapsed, null, sink);
            }
            break;
         case "resist":
            if (this.cross) {
               this.replay("boil", elapsed, e.pos(), sink);
            }
            break;
         case "free":
            if (this.cross && (e.value() == 2 || e.value() == 4)) {
               for (int i = 0; i < 4; i++) {
                  this.replay("burst" + i, elapsed, null, sink);
               }
            }
      }
   }

   private void replay(String id, double elapsed, @Nullable Vec3 at, CloverVfxSource.Sink sink) {
      CloverMoveDef.Layer layer = this.def.layers().stream().filter(l -> l.id().equals(id)).findFirst().orElse(null);
      if (layer != null) {
         Vec3 kept = this.center;
         if (at != null) {
            this.center = at;
         }

         this.draw(layer.start() + elapsed, l -> l == layer, sink, null);
         this.center = kept;
      }
   }

   private void domePuff(double elapsed, Vec3 at, CloverVfxSource.Sink sink) {
      CloverMoveDef.Layer layer = this.def.layers().stream().filter(l -> l.id().equals("fall_wisps")).findFirst().orElse(null);
      if (layer != null) {
         Vec3 kept = this.center;
         this.center = at;
         double sample = layer.start() + elapsed;
         List<CloverMoveCore.LayerState> layers = CloverMoveCore.evaluate(this.def, sample, this, this.motion, l -> l == layer).layers();
         double[] feet = this.frame("target_feet", sample).at();
         this.center = kept;
         CloverMoveCore.LayerState s = layers.get(layer.index());
         if (s != null && s.visible()) {
            for (CloverMoveCore.Particle particle : s.particles()) {
               double[] p = particle.pos();
               p[0] = feet[0] + (p[0] - feet[0]) * 0.16;
               p[1]--;
               p[2] = feet[2] + (p[2] - feet[2]) * 0.16;
            }

            CloverMoveCoreVfxSource.walk(layers, sink);
         }
      }
   }

   private double ending(CloverLotusEventPayload e, String beat) {
      return this.def.beat(beat) + this.now - (e.tick() - this.cast.startTick());
   }

   private boolean allowed(CloverMoveDef.Layer l) {
      if (l.isSkillCueLayer()) {
         return false;
      } else {
         String id = l.id();
         if ((this.ownView ? this.casterHidden : this.othersHidden)[l.index()]) {
            return false;
         } else if ((!this.garden || !l.anchor().equals("path:drain")) && (!this.dome || !id.equals("hole_chunks"))) {
            if (this.cross && this.now >= this.def.beat("impact") && !this.caught) {
               return id.equals("well") || id.equals("runner") || id.equals("trail") || this.impacted && id.startsWith("burst");
            } else if (!this.hermit) {
               return true;
            } else if (id.endsWith("_ally") || id.startsWith("ghost_")) {
               return false;
            } else if (!id.startsWith("self") && !id.equals("wisp") && !id.equals("trail")) {
               return !id.equals("puff") && !id.equals("burst") && !id.equals("spill") ? true : this.personalReveal != null;
            } else {
               return this.concealed && this.friendlyView;
            }
         } else {
            return false;
         }
      }
   }

   private void draw(double at, Predicate<CloverMoveDef.Layer> filter, CloverVfxSource.Sink sink, @Nullable double[] offset) {
      List<CloverMoveCore.LayerState> layers = CloverMoveCore.evaluate(this.def, at, this, this.motion, filter).layers();

      for (int i = 0; i < layers.size(); i++) {
         CloverMoveCore.LayerState s = layers.get(i);
         if (s.visible()) {
            double[] shift = offset;
            if (offset == null && this.formation != null && this.def.layers().get(i).anchor().equals("world")) {
               shift = this.rig.toLab(this.formation);
            }

            if (shift != null) {
               if (s.pos() != null) {
                  translate(s.pos(), shift);
               }

               if (s.particles() != null) {
                  for (CloverMoveCore.Particle p : s.particles()) {
                     translate(p.pos(), shift);
                  }
               }
            }

            if ((this.friendlyView || this.garden && !this.gardenRecipientEyes) && s.recipientEyeFade() > 0.0) {
               s = new CloverMoveCore.LayerState(
                  s.id(),
                  s.kind(),
                  s.texture(),
                  s.visible(),
                  s.pos(),
                  s.frame(),
                  s.palA(),
                  s.palB(),
                  s.mix(),
                  s.shift(),
                  s.dissolve(),
                  s.sizePx(),
                  s.span(),
                  s.revealed(),
                  s.rotation(),
                  s.scale(),
                  s.facing(),
                  s.clip(),
                  s.clipTime(),
                  s.count(),
                  s.particles(),
                  s.mode(),
                  s.intensity(),
                  s.falloff(),
                  s.rays(),
                  s.element(),
                  s.strength(),
                  s.blend(),
                  0.0
               );
            }

            CloverMoveCoreVfxSource.walkOne(s, i, sink);
         }
      }
   }

   private void drawBreach(CloverLotusEventPayload event, double elapsed, CloverVfxSource.Sink sink) {
      CloverMoveDef.Layer layer = this.def.layers().stream().filter(l -> l.id().equals("hole_chunks")).findFirst().orElseThrow();
      List<CloverMoveCore.LayerState> layers = CloverMoveCore.evaluate(this.def, layer.start() + 1.0 + elapsed, this, this.motion, l -> l == layer).layers();
      CloverMoveCore.LayerState s = layers.get(layer.index());
      if (s != null && s.visible()) {
         double[] at = this.rig.toLab(event.pos());
         double[] original = this.frame("target_feet", this.now).at();
         double[] offset = layer.offset();
         double turn = Math.atan2(at[0] - original[0], at[2] - original[2]) - Math.atan2(offset[0], offset[2]);
         double c = Math.cos(turn);
         double sn = Math.sin(turn);

         for (CloverMoveCore.Particle particle : s.particles()) {
            double[] p = particle.pos();
            double dx = p[0] - original[0] - offset[0];
            double dz = p[2] - original[2] - offset[2];
            p[0] = at[0] + c * dx + sn * dz;
            p[1] += at[1] - original[1];
            p[2] = at[2] - sn * dx + c * dz;
         }

         CloverMoveCoreVfxSource.walk(layers, sink);
      }
   }

   private void sampleCross(double clientNow) {
      if (this.events.size() < this.crossRead) {
         this.crossRead = 0;
      }

      if (this.crossRead < this.events.size()) {
         boolean wasEmpty = !ClientWarnings.has(this.cast.entityId(), this.cast.startTick(), "lotus_mark");

         List<CloverLotusEventPayload> batch;
         for (batch = null; this.crossRead < this.events.size(); this.crossRead++) {
            CloverLotusEventPayload e = this.events.get(this.crossRead);
            if ((e.event().equals("tell") || e.event().equals("steer")) && e.pos().isFinite()) {
               if (batch == null) {
                  batch = new ArrayList<>(4);
               }

               batch.add(e);
            }
         }

         if (batch != null && !batch.isEmpty()) {
            int startIdx = 0;
            if (wasEmpty && batch.size() > 1) {
               double firstArrive = ClientLotusEffects.arrival(this.cast.entityId(), this.cast.startTick(), batch.getFirst(), clientNow);
               double lastArrive = ClientLotusEffects.arrival(this.cast.entityId(), this.cast.startTick(), batch.getLast(), clientNow);
               if (Math.abs(lastArrive - firstArrive) < 1.0E-4) {
                  startIdx = batch.size() - 1;
               }
            }

            Vec3 origin = this.casterFeet != null ? this.casterFeet : this.cast.origin();

            for (int i = startIdx; i < batch.size(); i++) {
               CloverLotusEventPayload e = batch.get(i);
               double arrive = ClientLotusEffects.arrival(this.cast.entityId(), this.cast.startTick(), e, clientNow);
               Vec3 p = e.pos();
               double dx = p.x - origin.x;
               double dz = p.z - origin.z;
               double yaw = dx * dx + dz * dz > 1.0E-8 ? Math.toDegrees(Math.atan2(-dx, dz)) : this.cast.yaw();
               ClientWarnings.sample(this.cast.entityId(), this.cast.startTick(), "lotus_mark", e.tick(), arrive, p, yaw, 0.0, 0.0, e.value() != 0);
            }
         }
      }
   }

   private static void translate(double[] p, double[] delta) {
      for (int i = 0; i < 3; i++) {
         p[i] += delta[i];
      }
   }

   @Override
   public CloverMoveCore.Frame frame(String name, double tick) {
      CloverMoveCore.Frame f = this.rig.frame(name, tick + this.socketBias);
      if (name.startsWith("target_") && this.center != null) {
         if (this.strand != null && name.equals("target_chest")) {
            return new CloverMoveCore.Frame(this.rig.toLab(this.strand.add(0.0, 1.15, 0.0)), f.right(), f.up(), f.forward());
         } else {
            double[] pos = this.rig.toLab(this.center);
            double[] base = this.rig.frame("target_feet", tick + this.socketBias).at();

            for (int i = 0; i < 3; i++) {
               pos[i] += f.at()[i] - base[i];
            }

            return new CloverMoveCore.Frame(pos, f.right(), f.up(), f.forward());
         }
      } else if (this.hermit && this.casterFeet != null && !name.startsWith("target_") && !name.equals("book")) {
         Vec3 place = this.personalReveal != null && tick >= this.def.beat("dissipate") ? this.personalReveal : this.footPosition(tick);
         double[] shift = this.rig.toLab(place);
         shift[1] -= this.rig.feetY();
         return new CloverMoveCore.Frame(CloverMoveCore.add3(f.at(), shift), f.right(), f.up(), f.forward());
      } else {
         return f;
      }
   }

   private Vec3 footPosition(double tick) {
      int k = (int)Math.floor(tick);
      if (k < 0) {
         return this.cast.origin();
      } else if (k < this.feetAtTick.length && this.feetAtTick[k] != null && !(tick >= this.now)) {
         if (k + 1 < this.feetAtTick.length && this.feetAtTick[k + 1] != null) {
            return this.feetAtTick[k].lerp(this.feetAtTick[k + 1], tick - k);
         } else {
            return k == (int)Math.floor(this.now) && this.now > k ? this.feetAtTick[k].lerp(this.casterFeet, (tick - k) / (this.now - k)) : this.feetAtTick[k];
         }
      } else {
         return this.casterFeet;
      }
   }

   double groundBase(double base) {
      return this.center == null ? base : this.center.y;
   }

   boolean fixedPatch(String id) {
      return this.dome && this.visualAge >= 105.0 && this.visualAge <= 133.0 && (id.equals("patch") || id.equals("lining"));
   }

   int doors() {
      return this.doors;
   }

   @Nullable
   Vec3 center() {
      return this.center;
   }

   @Nullable
   LivingEntity stalkCaster(String id) {
      return "garden".equals(id) ? this.stalkCaster : null;
   }

   @Override
   public SkillBuild skills() {
      if (!ClientSkills.enabled()) {
         return SkillBuild.EMPTY;
      } else {
         SkillBuild snapped = ClientSkills.ofCast(this.cast.entityId(), CloverSkills.castId(this.cast.startTick()));
         return snapped.book().isEmpty() ? ClientSkills.ofPlayer(this.cast.entityId()) : snapped;
      }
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
      return this.formation == null ? this.rig.feetY() : 0.0;
   }

   @Override
   public double standY(double feet) {
      return this.rig.standY(feet);
   }

   @Override
   public double targetDistance(double authored) {
      return this.rig.targetDistance(authored);
   }
}
