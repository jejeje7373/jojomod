package com.blockclover.client.magic.vfx;

import com.blockclover.client.combat.ClientSwordLocomotion;
import com.blockclover.client.combat.ClientWarnings;
import com.blockclover.client.magic.ClientMimosaEffects;
import com.blockclover.client.magic.CloverCastRig;
import com.blockclover.client.skill.ClientSkills;
import com.blockclover.magic.CloverMimosaKit;
import com.blockclover.magic.CloverModeClock;
import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveDef;
import com.blockclover.magic.CloverMoveMotion;
import com.blockclover.magic.CloverUnrealMove;
import com.blockclover.magic.MimosaSkillRules;
import com.blockclover.magic.motion.CloverTruthAreaMotion;
import com.blockclover.magic.motion.MimosaFlowerfieldVisualMotion;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.CloverMimosaEventPayload;
import com.blockclover.quest.site.DrillProp;
import com.blockclover.quest.site.DrillRules;
import com.blockclover.skill.CloverSkills;
import com.blockclover.skill.SkillBuild;
import com.blockclover.stats.CloverMana;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4d;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.jspecify.annotations.Nullable;

final class CloverMimosaSource implements CloverVfxSource, CloverMoveCore.Env, MimosaFlowerfieldVisualMotion.Stage {
   private final CloverMoveDef def;
   private final CloverCastRig rig;
   private final CastStartPayload cast;
   private final CloverMoveMotion motion;
   private final boolean basket;
   private final boolean touch;
   private final boolean truth;
   private final boolean guide;
   private final boolean robe;
   private final boolean flowerfield;
   private final CloverTruthAreaMotion truthArea;
   private CloverTruthAreaMotion.Border truthBorder;
   private double truthFieldTick;
   private Vec3 truthAnchor;
   private CloverFlowerfieldSurface fieldSurface;
   private final double[] fieldBaseScratch = new double[3];
   private final MimosaFlowerfieldVisualMotion.Scratch fieldScratch = new MimosaFlowerfieldVisualMotion.Scratch();
   private double fieldReleaseOffset;
   private double fieldLag;
   private double fieldClock;
   private double fieldDrawnAge = Double.NaN;
   private double fieldDrawnClock;
   private static final double FIELD_CATCH_UP = 1.1;
   private final boolean[] hiddenCaster;
   private final boolean[] soil;
   private final double mountedScale;
   private final double originBelowHit;
   private final double openHoldFrom;
   private final List<List<CloverMimosaSource.Drive>> drives = new ArrayList<>();
   private ClientMimosaEffects.Events history;
   private CloverMimosaEventPayload terminal;
   private CloverMimosaEventPayload plant;
   private CloverMimosaEventPayload shelter;
   private CloverMimosaEventPayload target;
   private boolean placed;
   private boolean auto;
   private boolean ownerView;
   private int firstPersonViewerId;
   private boolean propMounted;
   private boolean propBody;
   private Vec3 propBase;
   private Vec3 propContact;
   private double[] propLabBase;
   private double age;
   private double anchorBias;
   private double partial;
   private double turn;
   private double spawnEnd;
   private double hitOut;
   private double[] shift;
   private int room;
   private final Map<String, CloverMoveCore.Frame> bodyFrames = new HashMap<>();
   private ClientSwordLocomotion.Frame livePose;
   private Matrix4d liveBody;
   private SkillBuild build = SkillBuild.EMPTY;
   private boolean activeSproutBriar;
   private boolean activeSproutTreeHit;
   String overlay;
   double overlayTime;
   boolean mixOverlay;

   CloverMimosaSource(CloverMoveDef def, CloverCastRig rig, CastStartPayload cast) {
      this.def = def;
      this.rig = rig;
      this.cast = cast;
      this.motion = CloverMoveMotion.forMove(def);
      this.basket = def.id().equals("mimosa_dream_healing_flower_basket");
      this.touch = def.id().equals("mimosa_healing_flower_touch");
      this.truth = def.id().equals("mimosa_flower_of_truth");
      this.guide = def.id().equals("mimosa_magic_flower_guidepost");
      this.robe = def.id().equals("mimosa_princess_healing_flower_robe");
      this.flowerfield = def.id().equals("mimosa_flowerbud_shot");
      this.truthArea = def.json().has("truthArea") ? new CloverTruthAreaMotion(def) : null;
      JsonObject style = def.json().getAsJsonObject("practiceProp");
      this.mountedScale = style == null ? 1.0 : style.get("mountedScale").getAsDouble();
      this.originBelowHit = style == null ? 0.0 : style.get("originBelowHit").getAsDouble();
      this.openHoldFrom = style == null ? 0.0 : style.get("openHoldFrom").getAsDouble();
      this.soil = new boolean[def.layers().size()];
      this.hiddenCaster = new boolean[def.layers().size()];

      for (CloverMoveDef.Layer l : def.layers()) {
         if (style != null) {
            this.soil[l.index()] = style.getAsJsonArray("soilLayers").asList().stream().anyMatch(s -> l.id().equals(s.getAsString()));
         }

         JsonObject views = def.json().getAsJsonArray("layers").get(l.index()).getAsJsonObject().getAsJsonObject("views");
         this.hiddenCaster[l.index()] = views != null && views.has("caster") && !views.get("caster").getAsBoolean();
         List<CloverMimosaSource.Drive> row = new ArrayList<>();
         if (l.kit() != null && l.kit().has("drive")) {
            for (JsonElement item : l.kit().getAsJsonArray("drive")) {
               JsonObject d = item.getAsJsonObject();
               row.add(
                  new CloverMimosaSource.Drive(
                     str(d, "by"),
                     str(d, "to"),
                     str(d, "clip"),
                     d.has("mix") && d.get("mix").getAsBoolean(),
                     d.has("least") && d.get("least").getAsBoolean(),
                     d.has("smooth") ? d.get("smooth").getAsInt() : 0,
                     CloverMoveDef.Track.parse(d.get("keys"))
                  )
               );
            }
         }

         this.drives.add(row);
      }
   }

   private static String str(JsonObject o, String name) {
      return o != null && o.has(name) ? o.get(name).getAsString() : "";
   }

   private double at(CloverMimosaEventPayload e) {
      return e == null ? Double.NaN : e.tick() - this.cast.startTick();
   }

   private boolean has(String name) {
      return this.history.last(name) != null;
   }

   boolean finished(long now) {
      ClientMimosaEffects.Events h = ClientMimosaEffects.events(this.cast.entityId(), this.cast.startTick(), this.def.id());
      CloverMimosaEventPayload end = h.ended();
      if (this.flowerfield) {
         return now - this.cast.startTick() > this.def.lastTick() + 1.0
            || end != null && this.at(end) < this.def.beat("dissipate") && now >= end.tick() + 6L + 1L;
      } else if (end == null) {
         return now - this.cast.startTick()
            > (this.robe ? 72000.0 : (this.basket ? 660.0 : (this.guide ? 340.0 : Math.max(210.0, this.def.lastTick() + 40.0))));
      } else {
         CloverMimosaEventPayload pulse = h.last("pulse");
         return now > Math.max(end.tick() + 64L, this.guide && pulse != null ? pulse.tick() + 165L : 0L);
      }
   }

   private boolean hiddenByView(CloverMoveDef.Layer l) {
      if (this.ownerView && !l.viewsCaster()) {
         return true;
      } else if (!this.ownerView && !l.viewsOthers()) {
         return true;
      } else {
         boolean casterFp = this.ownerView && this.rig.firstPerson();
         return casterFp && !l.firstPerson() ? true : !casterFp && !l.thirdPerson();
      }
   }

   private static int safeEntityId(Entity entity) {
      if (entity == null) {
         return Integer.MIN_VALUE;
      } else {
         try {
            return entity.getId();
         } catch (IllegalStateException var2) {
            return Integer.MIN_VALUE;
         }
      }
   }

   private boolean isTouchSelfCast() {
      CloverMimosaEventPayload heal = this.history.last("heal");
      return heal != null && heal.targetId() == this.cast.entityId();
   }

   private int skillExtendTicks(CloverMoveDef.Layer l) {
      return CloverMoveCore.skillExtendTicks(l, this.build);
   }

   @Override
   public void evaluate(double now, CloverVfxSource.Sink sink) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.level != null) {
         this.rig.beginFrame();
         this.age = now;
         this.partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
         SkillBuild castBuild = ClientSkills.ofCast(this.cast.entityId(), CloverSkills.castId(this.cast.startTick()));
         this.build = castBuild.isEmpty() ? ClientSkills.ofPlayer(this.cast.entityId()) : castBuild;
         this.activeSproutBriar = false;
         this.activeSproutTreeHit = false;
         this.history = ClientMimosaEffects.events(this.cast.entityId(), this.cast.startTick(), this.def.id());
         this.terminal = this.history.ended();
         this.plant = this.history.last("plant");
         this.shelter = this.history.last("shelter");
         if (this.flowerfield) {
            CloverMimosaEventPayload opened = this.history.last("field_open");
            if (opened == null) {
               return;
            }

            double earlyEnd = this.earlyFlowerfieldEnd();
            if (Double.isFinite(earlyEnd) && this.age >= earlyEnd + 6.0) {
               return;
            }

            this.fieldReleaseOffset = opened.tick() - this.cast.startTick();
            if (this.fieldSurface == null) {
               this.fieldSurface = new CloverFlowerfieldSurface(mc.level, this.rig.space(), this.cast.entityId(), opened);
            } else {
               this.fieldSurface.space(this.rig.space());
            }

            boolean fieldLive = this.terminal == null && this.age - this.fieldReleaseOffset < CloverMimosaKit.page("mimosa_flowerbud_shot").duration();
            this.fieldClock = ClientWarnings.now();
            if (mc.player == null || mc.player.getId() != this.cast.entityId()) {
               double shown = ClientWarnings.renderTick(this.cast.entityId(), opened.tick(), "tell", this.fieldClock) - opened.tick();
               double step = Math.max(0.0, this.fieldClock - this.fieldDrawnClock);
               if (Double.isFinite(this.fieldDrawnAge)) {
                  double free = this.fieldDrawnAge + step * 1.1;
                  this.fieldDrawnAge = Double.isFinite(shown) ? Math.max(this.fieldDrawnAge, Math.min(shown, free)) : this.fieldDrawnAge + step;
               } else if (Double.isFinite(shown)) {
                  this.fieldDrawnAge = shown;
               }

               this.fieldDrawnClock = this.fieldClock;
               if (Double.isFinite(this.fieldDrawnAge)) {
                  this.fieldLag = this.age - this.fieldReleaseOffset - this.fieldDrawnAge;
               }
            }

            this.fieldSurface.sync(this.history.all("field_steer"), this.age - this.fieldReleaseOffset, this.fieldLag, (float)this.partial, fieldLive);
            this.fieldScratch.beginFrame();
         }

         if (this.truth) {
            this.updatePropAttachment(mc);
         }

         this.placed = this.has("place");
         this.auto = this.has("heal") && this.history.last("heal").value() == 1;
         Entity viewer = (Entity)(mc.getCameraEntity() != null ? mc.getCameraEntity() : mc.player);
         int viewerId = safeEntityId(viewer);
         this.ownerView = viewerId == this.cast.entityId();
         this.firstPersonViewerId = mc.options.getCameraType().isFirstPerson() ? viewerId : Integer.MIN_VALUE;
         this.bodyFrames.clear();
         this.liveBody = null;
         this.livePose = null;
         if ((this.robe || this.touch) && mc.level.getEntity(this.cast.entityId()) instanceof AbstractClientPlayer player) {
            this.livePose = ClientSwordLocomotion.sampleForRender(player, (float)this.partial);
            if (this.livePose != null) {
               Vec3 feet = player.getPosition((float)this.partial);
               this.liveBody = new Matrix4d()
                  .translation(feet.x, feet.y, feet.z)
                  .rotateY(Math.toRadians(180.0F - this.livePose.bodyYaw()))
                  .scale(player.getScale() / 16.0);
            }
         }

         this.room = 2048;
         if (this.truthArea != null) {
            this.drawTruth(sink);
         } else {
            double endAt = this.at(this.terminal);

            for (CloverMoveDef.Layer l : this.def.layers()) {
               if (!l.isSkillCueLayer() && l.activeFor(this.build) && !this.hiddenByView(l)) {
                  this.propBody = this.propBase != null && !this.soil[l.index()];
                  this.spawnEnd = l.end() + this.skillExtendTicks(l);
                  this.hitOut = 0.0;
                  if (!this.ownerView || !this.hiddenCaster[l.index()] && (!this.truth || !l.id().startsWith("tell") && !l.id().equals("sprouts"))) {
                     JsonObject k = l.kit();
                     if ((!this.placed || k != null && (k.has("place") || str(k, "each").equals("hits")))
                        && (this.placed || k == null || !k.has("place"))
                        && (k == null || this.conditions(k.getAsJsonObject("when")))
                        && (
                           !this.truth
                              || this.terminal == null
                              || !(this.age >= endAt)
                              || this.has("bloom")
                              || k != null && str(k, "from").contains("brokenTick")
                        )
                        && (!this.guide || this.terminal == null || this.has("pulse") || k != null && str(k, "from").contains("brokenTick"))) {
                        if (k != null && k.has("each")) {
                           this.instances(l, k, sink);
                        } else {
                           this.target = this.truth ? this.history.last(this.has("bind") ? "bind" : "tell") : null;
                           double t = this.truth && this.propBase != null ? this.propTick(now) : now;
                           double until = k != null && k.has("until") ? this.eventTick(str(k, "until")) : Double.NaN;
                           if (this.def.mode() != null) {
                              t = CloverModeClock.tick(
                                 CloverModeClock.kindOf(l, this.def.mode()), this.def.mode(), now, this.terminal == null ? Double.NaN : now - endAt
                              );
                           }

                           if (k != null && k.has("from")) {
                              double from = this.eventTick(str(k, "from"));
                              if (!Double.isFinite(from) || now < from) {
                                 continue;
                              }

                              t = l.start() + now - from;
                              if (k.has("loop")) {
                                 double a = k.getAsJsonArray("loop").get(0).getAsDouble();
                                 double b = k.getAsJsonArray("loop").get(1).getAsDouble();
                                 double stop = Double.isFinite(until) ? Math.min(now, until) : now;
                                 double held = l.start() + stop - from;
                                 t = (held >= b ? a + (held - b) % (b - a) : held) + now - stop;
                              }
                           }

                           if (k != null && k.has("stay") && this.plant != null) {
                              JsonArray loop = k.getAsJsonObject("stay").getAsJsonArray("loop");
                              double a = loop.get(0).getAsDouble();
                              double b = loop.get(1).getAsDouble();
                              double expiry = this.at(this.plant) + CloverMimosaKit.page("mimosa_magic_flower_guidepost").ticks();
                              if (l.start() >= b) {
                                 if (this.terminal == null) {
                                    continue;
                                 }

                                 t = b + now - endAt;
                              } else if (l.isEmitter()) {
                                 if (l.end() >= b) {
                                    this.spawnEnd = (this.terminal == null ? expiry : endAt) + l.end() - b;
                                 }
                              } else if (this.terminal != null) {
                                 t = b + now - endAt;
                              } else if (now > a) {
                                 double turns = Math.max(1L, Math.round((expiry - a) / (b - a)));
                                 t = a + (now - a) * turns * (b - a) / (expiry - a) % (b - a);
                              }
                           }

                           if (Double.isFinite(until)) {
                              if (l.isEmitter()) {
                                 this.spawnEnd = Math.min(this.spawnEnd, t + until - now);
                              } else if (now >= until) {
                                 continue;
                              }
                           }

                           this.turn = 0.0;
                           this.shift = null;
                           if (this.robe && l.anchor().equals("world") && mc.level.getEntity(this.cast.entityId()) instanceof LivingEntity wearer) {
                              this.shift = this.rig.toLab(wearer.getPosition((float)this.partial));
                           }

                           if (this.placed && this.plant != null && k != null && str(k, "place").equals("basket")) {
                              this.shift = this.rig.toLab(this.plant.pos());
                              this.turn = Math.toRadians(this.plant.value() + this.rig.yaw() - 180.0);
                           }

                           if (this.guide && this.plant != null && l.anchor().equals("world")) {
                              this.shift = this.rig.toLab(this.plant.pos());
                              this.shift[0] = this.shift[0] - 0.6;
                              this.shift[1] = this.shift[1] - this.feetY();
                              this.shift[2] = this.shift[2] + 2.1;
                           }

                           this.draw(l, t, sink);
                        }
                     }
                  }
               }
            }
         }
      }
   }

   private double sproutEvent(String name, int targetId) {
      for (CloverMimosaEventPayload event : this.history.all(name)) {
         if (event.targetId() == targetId) {
            return this.at(event);
         }
      }

      return Double.NaN;
   }

   private int sproutEventValue(String name, int targetId) {
      for (CloverMimosaEventPayload event : this.history.all(name)) {
         if (event.targetId() == targetId) {
            return event.value();
         }
      }

      return 0;
   }

   private void drawTruth(CloverVfxSource.Sink sink) {
      CloverMimosaEventPayload tell = this.history.last("tell");
      double tellAt = tell == null ? this.truthArea.tellTick : this.at(tell);
      this.truthFieldTick = this.age - tellAt + this.truthArea.tellTick;
      List<CloverMimosaSource.BoundFlower> flowers = new ArrayList<>(3);

      for (CloverMimosaEventPayload root : this.history.all("sprout_bind")) {
         int id = root.targetId();
         flowers.add(
            new CloverMimosaSource.BoundFlower(
               root,
               new CloverTruthAreaMotion.Sprout(
                  this.at(root),
                  this.at(root) + root.value(),
                  this.sproutEvent("sprout_bloom", id),
                  this.sproutEvent("sprout_break", id),
                  this.sproutEvent("sprout_end", id)
               ),
               this.sproutEventValue("sprout_bloom", id)
            )
         );
      }

      CloverMimosaEventPayload bound = this.history.last("bind");
      if (bound != null) {
         CloverMimosaEventPayload bloomEv = this.history.last("bloom");
         flowers.add(
            new CloverMimosaSource.BoundFlower(
               bound,
               new CloverTruthAreaMotion.Sprout(
                  this.at(bound), this.at(bound) + bound.value(), this.at(bloomEv), this.at(this.history.last("break")), this.at(this.terminal)
               ),
               bloomEv == null ? 0 : bloomEv.value()
            )
         );
      }

      double finish = this.truthArea.bindTick + tellAt - this.truthArea.tellTick;
      if (this.terminal != null) {
         finish = this.at(this.terminal);
      } else {
         for (CloverMimosaSource.BoundFlower flower : flowers) {
            CloverTruthAreaMotion.Sprout s = flower.times;
            finish = Math.max(finish, Double.isFinite(s.end()) ? s.end() : (Double.isFinite(s.broken()) ? s.broken() : s.bindEnd()));
         }
      }

      this.truthBorder = this.truthArea.border(finish, flowers.stream().map(CloverMimosaSource.BoundFlower::times).toList());
      this.propBody = false;
      this.shift = null;
      this.turn = 0.0;
      this.target = null;
      if (tell == null) {
         double[] feet = this.rig.frame("target_feet", Math.min(this.age, this.truthArea.lockTick)).at();
         double[] world = this.rig.space().toWorld(feet);
         this.truthAnchor = new Vec3(world[0], world[1], world[2]);
      } else {
         this.truthAnchor = tell.pos();
      }

      if (this.propMounted) {
         double soil = CloverMoveVfxRenderer.solidGroundAt(this.truthAnchor.x, this.truthAnchor.z, this.truthAnchor.y);
         if (Double.isFinite(soil)) {
            this.truthAnchor = new Vec3(this.truthAnchor.x, soil, this.truthAnchor.z);
         }
      }

      for (CloverMoveDef.Layer l : this.def.layers()) {
         if (!l.isSkillCueLayer() && this.truthArea.isField(l.id()) && l.activeFor(this.build) && !this.hiddenByView(l)) {
            boolean privateAim = l.id().startsWith("aim_");
            if ((!privateAim || this.ownerView)
               && (!this.hiddenCaster[l.index()] || !this.ownerView)
               && (privateAim || tell != null && !(finish < this.truthArea.bindTick + tellAt - this.truthArea.tellTick))) {
               this.spawnEnd = l.end() + this.skillExtendTicks(l);
               double t = l.kit() != null && l.kit().has("from") ? l.start() + this.age - tellAt : this.truthFieldTick;
               this.draw(l, t, sink);
            }
         }
      }

      for (CloverMimosaSource.BoundFlower flower : flowers) {
         CloverTruthAreaMotion.Sprout s = flower.times;
         if (!(this.age < s.bind())) {
            boolean bloomed = Double.isFinite(s.bloom()) && this.age >= s.bloom();
            this.activeSproutTreeHit = bloomed && (flower.bloomFlags & 1) != 0;
            this.activeSproutBriar = bloomed && (flower.bloomFlags & 2) != 0;
            double art = this.truthArea.bodyTick(s, this.age);

            for (CloverMoveDef.Layer lx : this.def.layers()) {
               if (!lx.isSkillCueLayer() && !this.truthArea.isField(lx.id()) && lx.activeFor(this.build) && !this.hiddenByView(lx)) {
                  this.target = flower.root;
                  this.truthAnchor = this.target.pos();
                  this.shift = null;
                  this.turn = 0.0;
                  this.hitOut = 0.0;
                  this.spawnEnd = lx.end() + this.skillExtendTicks(lx);
                  this.propBody = this.propBase != null && !this.soil[lx.index()];
                  if (this.propBase != null) {
                     this.truthAnchor = this.propBody ? this.propBase : this.propContact;
                  }

                  JsonObject k = lx.kit();
                  if (k == null || this.conditions(k.getAsJsonObject("when"))) {
                     double t = art;
                     if (k != null && k.has("each")) {
                        for (CloverMimosaEventPayload hit : this.history.all("shield")) {
                           if (this.propBase != null ? hit.pos().distanceToSqr(flower.root.pos()) < 0.001 : hit.value() == flower.root.targetId()) {
                              this.target = hit;
                              this.hitOut = k.has("out") ? k.get("out").getAsDouble() : 0.0;
                              this.draw(lx, lx.start() + this.age - this.at(hit), sink);
                           }
                        }
                     } else {
                        if (k != null && k.has("from")) {
                           double from = str(k, "from").equals("truth.bloomTick") ? s.bloom() : s.broken();
                           if (!Double.isFinite(from) || this.age < from) {
                              continue;
                           }

                           t = lx.start() + this.age - from;
                        }

                        if ((k != null && k.has("until") || "flower_briar".equals(lx.id())) && Double.isFinite(s.broken())) {
                           if (lx.isEmitter()) {
                              this.spawnEnd = Math.min(lx.end(), t + s.broken() - this.age);
                           } else if (this.age >= s.broken()) {
                              continue;
                           }
                        }

                        this.draw(lx, t, sink);
                     }
                  }
               }
            }
         }
      }

      this.activeSproutTreeHit = false;
      this.activeSproutBriar = false;
   }

   private void updatePropAttachment(Minecraft mc) {
      CloverMimosaEventPayload event = this.history.last("prop");
      if (event == null) {
         event = this.history.last("tell");
      }

      if (event != null && event.targetId() >= 0) {
         Entity entity = mc.level.getEntity(event.targetId());
         if (entity instanceof DrillProp || event.event().equals("prop")) {
            if (entity instanceof DrillProp prop) {
               this.propMounted = prop.kind() != DrillProp.Kind.DUMMY;
               this.propContact = event.pos();
               if (prop.kind() == DrillProp.Kind.SWING) {
                  double a = DrillRules.swing(event.tick(), prop.spot());
                  double b = DrillRules.swing(this.cast.startTick() + this.age, prop.spot());
                  this.propContact = prop.position().add(event.pos().subtract(prop.position()).xRot((float)(a - b)));
               }

               this.propBase = this.propMounted ? this.propContact.subtract(0.0, this.originBelowHit, 0.0) : prop.position();
            } else if (this.propBase == null) {
               this.propMounted = event.value() != DrillProp.Kind.DUMMY.ordinal();
               this.propContact = event.pos();
               this.propBase = this.propMounted ? this.propContact.subtract(0.0, this.originBelowHit, 0.0) : this.propContact;
            }

            this.propLabBase = this.rig.toLab(this.propBase);
         }
      }
   }

   private double propTick(double now) {
      CloverMimosaEventPayload bind = this.history.last("bind");
      if (bind != null && !(now <= this.openHoldFrom)) {
         double close = this.def.beat("dissipate");
         double release = this.at(bind) + bind.value();
         if (release <= close) {
            return now;
         } else {
            return now >= release
               ? close + now - release
               : this.openHoldFrom + (now - this.openHoldFrom) * (close - this.openHoldFrom) / (release - this.openHoldFrom);
         }
      } else {
         return now;
      }
   }

   private void instances(CloverMoveDef.Layer l, JsonObject k, CloverVfxSource.Sink sink) {
      String list = str(k, "each");

      String key = switch (list) {
         case "marked" -> "mark";
         case "outlined" -> "outline";
         case "hits" -> "shield";
         case "bound" -> "bind";
         case "heals" -> this.touch ? "heal" : (this.basket ? "shelter" : (this.robe ? "wear" : "regen"));
         case "flowerfieldHits" -> "field_hit";
         case "flowerfieldHeals" -> "field_heal";
         default -> "";
      };
      List<CloverMimosaEventPayload> spans = this.history.all(key);
      int count = 0;
      int limit = k.has("max") ? k.get("max").getAsInt() : 8;

      for (int i = 0; i < spans.size(); i++) {
         CloverMimosaEventPayload e = spans.get(i);
         double start = this.at(e);
         double stop = this.at(this.terminal);
         if (this.touch && !this.auto && i + 1 < spans.size()) {
            stop = this.at(spans.get(i + 1));
         }

         if (key.equals("mark") || key.equals("outline")) {
            stop = start + e.value();
         }

         if (key.equals("regen")) {
            for (CloverMimosaEventPayload e2 : this.history.all("unregen")) {
               if (e2.targetId() == e.targetId() && e2.tick() >= e.tick()) {
                  stop = this.at(e2);
                  break;
               }
            }
         }

         boolean leave = str(k, "on").equals("leave");
         if (leave) {
            if (!Double.isFinite(stop)) {
               continue;
            }

            start = stop;
         }

         if (k.has("after")) {
            start += k.get("after").getAsDouble();
         }

         if (!(this.age < start)) {
            double t = l.start() + this.age - start;
            double end = l.end();
            if (!leave && !list.equals("hits") && Double.isFinite(stop)) {
               end = Math.min(end, l.start() + stop - start);
            }

            if (!(t >= end + (l.isEmitter() ? l.lifetime() + l.lifetimeJitter() : 0.0))) {
               if (++count > limit) {
                  break;
               }

               this.spawnEnd = end;
               this.target = e;
               this.turn = 0.0;
               this.shift = null;
               if (list.equals("hits") && k.has("out")) {
                  this.hitOut = k.get("out").getAsDouble();
               }

               if (k.has("at") && l.anchor().equals("world")) {
                  this.shift = this.frame("target_feet", t).at();
               }

               if (k.has("turn") && Minecraft.getInstance().level.getEntity(e.targetId()) instanceof LivingEntity living) {
                  this.turn = (this.rig.yaw() - Mth.rotLerp((float)this.partial, living.yBodyRotO, living.yBodyRot) - 180.0) * Math.PI / 180.0;
               }

               this.draw(l, t, sink);
            }
         }
      }
   }

   private double eventTick(String path) {
      String key = switch (path) {
         case "flowerbud.startTick" -> "field_open";
         case "flowerbud.endTick" -> null;
         case "placed.startTick", "guidepost.startTick" -> "plant";
         case "placed.openTick" -> "plant";
         case "placed.enterTick", "basket.startTick" -> "shelter";
         case "touch.startTick" -> "heal";
         case "truth.startTick" -> "tell";
         case "truth.bindTick" -> "bind";
         case "truth.bloomTick" -> "bloom";
         case "guidepost.pulseTick" -> "pulse";
         default -> path.endsWith("brokenTick") ? "break" : null;
      };
      return key == null
         ? this.at(this.terminal)
         : this.at(this.history.last(key)) + (path.equals("placed.openTick") ? CloverMimosaKit.placed().growTicks() : 0);
   }

   private String reason() {
      if (this.terminal == null) {
         return "";
      } else {
         return switch (this.terminal.value()) {
            case 1 -> "broken";
            case 2 -> "died";
            case 3 -> "sight";
            case 4 -> "mana";
            default -> this.terminal.event().equals("break") ? "broken" : (this.placed && this.shelter == null ? "expired" : "done");
         };
      }
   }

   private boolean conditions(JsonObject conditions) {
      if (conditions == null) {
         return true;
      } else {
         for (Entry<String, JsonElement> entry : conditions.entrySet()) {
            String want = entry.getKey();

            String actual = switch (want) {
               case "placed.state" -> this.terminal != null
                  ? "ended"
                  : (this.shelter != null ? "occupied" : (this.age < this.at(this.plant) + CloverMimosaKit.placed().growTicks() ? "growing" : "open"));
               case "placed.occupied" -> Boolean.toString(this.shelter != null);
               case "touch.auto" -> Boolean.toString(this.auto);
               case "touch.target" -> this.has("heal") && this.history.last("heal").targetId() != this.cast.entityId()
                  ? Integer.toString(this.history.last("heal").targetId())
                  : "null";
               case "truth.briar" -> this.activeSproutBriar ? "true" : "null";
               case "truth.treeHit" -> this.activeSproutTreeHit ? "true" : "null";
               case "guidepost.pulsed" -> Boolean.toString(this.has("pulse"));
               default -> this.reason();
            };
            JsonElement want = entry.getValue();
            if (want.isJsonArray()) {
               if (want.getAsJsonArray().asList().stream().noneMatch(v -> actual.equals(v.isJsonNull() ? "null" : v.getAsString()))) {
                  return false;
               }
            } else if (!want.getAsString().equals(actual)) {
               return false;
            }
         }

         return true;
      }
   }

   private void draw(CloverMoveDef.Layer l, double t, CloverVfxSource.Sink sink) {
      if (Double.isFinite(t)
         && !(t < l.start())
         && !(t >= (l.isEmitter() ? this.spawnEnd + l.lifetime() + l.lifetimeJitter() : l.end() + this.skillExtendTicks(l)))) {
         this.anchorBias = this.age - t;
         CloverMoveCore.LayerState state = CloverMoveCore.evaluateLayer(this.def, l, t, this, this.motion, this.room);
         if (this.truthArea != null && this.truthArea.isField(l.id())) {
            state = this.truthArea.borderLayer(state, this.truthFieldTick, this.age, this.truthBorder);
            if (state == null) {
               return;
            }
         }

         if (state.visible()) {
            this.room = this.room - state.count();
            double[] center = this.turn == 0.0 ? null : (this.placed && this.shift != null ? new double[3] : this.frame("target_chest", t).at());
            if (state.pos() != null) {
               this.transform(state.pos(), center);
            }

            if (state.particles() != null) {
               for (CloverMoveCore.Particle particle : state.particles()) {
                  this.transform(particle.pos(), center);
               }
            }

            double recFade = state.recipientEyeFade() > 0.0 ? state.recipientEyeFade() : l.recipientEyeFade();
            boolean inRecipient = this.target != null && this.target.targetId() == this.firstPersonViewerId;
            if (inRecipient && this.touch && recFade <= 0.0) {
               if ("path:piece".equals(l.anchor()) || "path:rider".equals(l.anchor())) {
                  recFade = 1.55;
               } else if ("end_petals".equals(l.id())) {
                  recFade = 0.85;
               }
            }

            if (recFade > 0.0) {
               sink.viewerHint(recFade, inRecipient);
            }

            try {
               if (l.kind().equals("model")) {
                  int frame = state.frame();
                  int shiftVal = state.shift();
                  double dissolve = state.dissolve();
                  double scale = state.scale() * (this.propBody && this.propMounted ? this.mountedScale : 1.0);
                  this.overlay = null;

                  for (CloverMimosaSource.Drive d : this.drives.get(l.index())) {
                     double share = this.share(d.by(), d.smooth());
                     if (Double.isFinite(share)) {
                        double value = CloverMoveCore.sampleNum(d.keys(), share, 0.0);
                        if (d.to().equals("frame")) {
                           frame = d.least() ? Math.max(frame, (int)value) : (int)value;
                        } else if (d.to().equals("scale")) {
                           scale *= value;
                        } else if (d.to().equals("shift")) {
                           shiftVal += (int)Math.round(value);
                        } else if (d.to().equals("alpha")) {
                           dissolve = CloverMoveCore.round6(1.0 - (1.0 - dissolve) * Math.clamp(value, 0.0, 1.0));
                        } else if (d.to().equals("clip")) {
                           this.overlay = d.clip();
                           this.overlayTime = value / 20.0;
                           this.mixOverlay = d.mix();
                        }
                     }
                  }

                  if (state.blend() != null && frame == state.frame()) {
                     sink.frameBlend(state.blend().nextFrame(), state.blend().amount());
                  }

                  double[] p = state.pos();
                  double[] r = state.rotation();
                  double[] f = state.facing();
                  sink.model(
                     l.index(),
                     p[0],
                     p[1],
                     p[2],
                     r[0],
                     r[1],
                     r[2],
                     f != null || this.turn != 0.0,
                     (f == null ? 0.0 : f[0]) + Math.toDegrees(this.turn),
                     f == null ? 0.0 : f[1],
                     f == null ? 0.0 : f[2],
                     scale,
                     state.clip(),
                     state.clipTime(),
                     frame,
                     state.palA(),
                     state.palB(),
                     state.mix(),
                     shiftVal,
                     dissolve
                  );
                  this.overlay = null;
               } else if (l.kind().equals("sprite")) {
                  int frame = state.frame();
                  int shiftVal = state.shift();
                  double dissolve = state.dissolve();

                  for (CloverMimosaSource.Drive dx : this.drives.get(l.index())) {
                     double share = this.share(dx.by(), dx.smooth());
                     if (Double.isFinite(share)) {
                        double value = CloverMoveCore.sampleNum(dx.keys(), share, 0.0);
                        if (dx.to().equals("frame")) {
                           frame = dx.least() ? Math.max(frame, (int)value) : (int)value;
                        } else if (dx.to().equals("shift")) {
                           shiftVal += (int)Math.round(value);
                        } else if (dx.to().equals("alpha")) {
                           dissolve = CloverMoveCore.round6(1.0 - (1.0 - dissolve) * Math.clamp(value, 0.0, 1.0));
                        }
                     }
                  }

                  boolean span = state.span() != null;
                  sink.sprite(
                     l.index(),
                     state.pos()[0],
                     state.pos()[1],
                     state.pos()[2],
                     (int)Math.round(state.sizePx()[0]),
                     (int)Math.round(state.sizePx()[1]),
                     frame,
                     state.palA(),
                     state.palB(),
                     state.mix(),
                     shiftVal,
                     dissolve,
                     span,
                     span ? state.span()[0] : 0.0,
                     span ? state.span()[1] : 0.0,
                     span ? state.span()[2] : 0.0,
                     Double.isNaN(state.revealed()) ? 1.0 : state.revealed()
                  );
               } else if (l.kind().equals("emitter")) {
                  double alphaMul = 1.0;
                  int shiftDelta = 0;

                  for (CloverMimosaSource.Drive dxx : this.drives.get(l.index())) {
                     double share = this.share(dxx.by(), dxx.smooth());
                     if (Double.isFinite(share)) {
                        double value = CloverMoveCore.sampleNum(dxx.keys(), share, 0.0);
                        if (dxx.to().equals("alpha")) {
                           alphaMul *= Math.clamp(value, 0.0, 1.0);
                        } else if (dxx.to().equals("shift")) {
                           shiftDelta += (int)Math.round(value);
                        }
                     }
                  }

                  for (CloverMoveCore.Particle q : state.particles()) {
                     double dissolve = alphaMul < 1.0 ? CloverMoveCore.round6(1.0 - (1.0 - q.dissolve()) * alphaMul) : q.dissolve();
                     sink.particle(
                        l.index(),
                        q.pos()[0],
                        q.pos()[1],
                        q.pos()[2],
                        q.sizePx(),
                        q.frame(),
                        q.palA(),
                        q.palB(),
                        q.mix(),
                        q.shift() + shiftDelta,
                        dissolve,
                        q.seed(),
                        Math.max(0, q.rot()),
                        q.span()
                     );
                  }
               } else {
                  CloverMoveCoreVfxSource.walkOne(state, l.index(), sink);
               }
            } finally {
               if (recFade > 0.0) {
                  sink.viewerHint(0.0, false);
               }
            }
         }
      }
   }

   private double earlyFlowerfieldEnd() {
      if (this.flowerfield && this.terminal != null) {
         double endAt = this.at(this.terminal);
         return endAt < this.def.beat("dissipate") ? endAt : Double.NaN;
      } else {
         return Double.NaN;
      }
   }

   private double share(String by, int smooth) {
      if (by.equals("flowerbud.fade") && this.flowerfield) {
         double earlyEnd = this.earlyFlowerfieldEnd();
         if (Double.isFinite(earlyEnd) && !(this.age < earlyEnd)) {
            double u = Math.clamp((earlyEnd + 6.0 - this.age) / 6.0, 0.0, 1.0);
            return u * u * (3.0 - 2.0 * u);
         } else {
            return Double.NaN;
         }
      } else {
         String signal = !by.endsWith(".shield") && !by.endsWith(".health") ? (by.endsWith(".heal") ? "petals" : null) : "shield";
         if (signal == null) {
            if (by.equals("touch.selfGlow") && this.touch && !this.auto && this.isTouchSelfCast()) {
               double selfShare = MimosaSkillRules.touchSelfShare(this.build);
               return selfShare < 0.999999 ? selfShare : Double.NaN;
            } else if (by.equals("caster.mana") && Minecraft.getInstance().level.getEntity(this.cast.entityId()) instanceof Player player) {
               return CloverMana.current(player) / Math.max(1.0, CloverMana.max(player));
            } else {
               return by.endsWith(".reach") ? this.reachScale() : Double.NaN;
            }
         } else {
            double end = this.cast.startTick() + this.age;
            double begin = end - smooth;
            double share = 1.0;
            double sum = 0.0;
            double last = begin;

            for (CloverMimosaEventPayload e : this.history.all(signal)) {
               if (e.tick() > end) {
                  break;
               }

               double edge = Math.max(begin, (double)e.tick());
               sum += (edge - last) * share;
               last = edge;
               share = e.value() * 0.01;
            }

            return smooth == 0 ? share : (sum + (end - last) * share) / smooth;
         }
      }
   }

   private void transform(double[] p, double[] center) {
      if (this.propBody && this.propMounted) {
         for (int i = 0; i < 3; i++) {
            p[i] = this.propLabBase[i] + (p[i] - this.propLabBase[i]) * this.mountedScale;
         }
      }

      if (this.turn != 0.0 && center != null) {
         double x = p[0] - center[0];
         double z = p[2] - center[2];
         double c = Math.cos(this.turn);
         double s = Math.sin(this.turn);
         p[0] = center[0] + x * c + z * s;
         p[2] = center[2] + z * c - x * s;
      }

      if (this.shift != null) {
         for (int i = 0; i < 3; i++) {
            p[i] += this.shift[i];
         }
      }
   }

   @Override
   public CloverMoveCore.Frame frame(String name, double tick) {
      if (this.truthArea != null && this.truthAnchor != null && name.startsWith("target_")) {
         double h = name.equals("target_chest") ? 1.2 : (name.equals("target_head") ? 1.75 : 0.0);
         Vec3 base = this.truthAnchor;
         if (this.hitOut > 0.0 && this.target != null && this.target.event().equals("shield")) {
            Entity attacker = Minecraft.getInstance().level.getEntity(this.target.targetId());
            if (attacker != null) {
               base = base.add(attacker.position().subtract(base).multiply(1.0, 0.0, 1.0).normalize().scale(this.hitOut));
            }
         }

         return new CloverMoveCore.Frame(
            this.rig.toLab(base.add(0.0, h, 0.0)), new double[]{1.0, 0.0, 0.0}, new double[]{0.0, 1.0, 0.0}, new double[]{0.0, 0.0, -1.0}
         );
      } else if (name.startsWith("target_") && this.target != null) {
         Entity entity = Minecraft.getInstance().level.getEntity(this.target.targetId());
         boolean hit = this.target.event().equals("shield");
         Vec3 base = !this.truth && !this.flowerfield && !hit && entity != null ? entity.getPosition((float)this.partial) : this.target.pos();
         if (this.truth && this.propBase != null) {
            base = this.propMounted && !this.propBody ? this.propContact : this.propBase;
         }

         if (hit && entity != null && this.hitOut > 0.0) {
            Vec3 direction = entity.position().subtract(base).multiply(1.0, 0.0, 1.0).normalize();
            base = base.add(direction.scale(this.hitOut));
         }

         double h = name.equals("target_chest") ? 1.2 : (name.equals("target_head") ? 1.75 : 0.0);
         if (!this.truth && !hit && entity != null) {
            h *= entity.getBbHeight() / 1.8;
         }

         return new CloverMoveCore.Frame(
            this.rig.toLab(base.add(0.0, h, 0.0)), new double[]{1.0, 0.0, 0.0}, new double[]{0.0, 1.0, 0.0}, new double[]{0.0, 0.0, -1.0}
         );
      } else {
         return this.liveBody == null || CloverUnrealMove.socket(name) == null || this.touch && this.rig.firstPerson() && name.endsWith("_hand")
            ? this.rig.frame(name, ClientMimosaEffects.poseTick(this.cast, tick + this.anchorBias))
            : this.bodyFrames.computeIfAbsent(name, this::liveFrame).copy();
      }
   }

   private CloverMoveCore.Frame liveFrame(String name) {
      CloverUnrealMove.Point p = CloverUnrealMove.socket(name);
      Matrix4f bone = this.livePose.pose().boneMatrix(CloverUnrealMove.BONES.get(p.bone()), (float)p.y(), new Matrix4f());
      Matrix4d m = new Matrix4d(this.liveBody).mul(new Matrix4d(bone)).translate(p.x(), p.y(), p.z());
      Vec3 base = new Vec3(m.m30(), m.m31(), m.m32());
      double[] pos = this.rig.toLab(base);
      double[][] axes = new double[][]{{1.0, 0.0, 0.0}, {0.0, 1.0, 0.0}, {0.0, 0.0, -1.0}};

      for (int n = 0; n < 3; n++) {
         Vector3d v = m.transformDirection(new Vector3d(axes[n][0], axes[n][1], axes[n][2])).normalize();
         axes[n] = this.rig.toLab(base.add(v.x, v.y, v.z));

         for (int i = 0; i < 3; i++) {
            axes[n][i] = axes[n][i] - pos[i];
         }
      }

      return new CloverMoveCore.Frame(pos, axes[0], axes[1], axes[2]);
   }

   @Override
   public SkillBuild skills() {
      return this.build;
   }

   @Override
   public double reachScale() {
      return this.has("pulse") ? Math.max(0.01, this.history.last("pulse").value() * 0.01) : 1.0;
   }

   @Override
   public double guideDistance(double[] p) {
      if (this.plant == null) {
         return CloverMoveCore.Env.super.guideDistance(p);
      } else {
         double[] center = this.rig.toLab(this.plant.pos());
         return Math.hypot(p[0] - center[0], p[2] - center[2]);
      }
   }

   @Override
   public double emitterEnd(CloverMoveDef.Layer l) {
      return this.spawnEnd;
   }

   @Override
   public double vineFloor(double x, double y, double z) {
      double ground = this.rig.groundY(x, z, y);
      return Double.isFinite(ground) ? ground : Double.NEGATIVE_INFINITY;
   }

   @Override
   public int emitterSeed(CloverMoveDef.Layer l) {
      return this.target != null && l.kit() != null && l.kit().has("each")
         ? (int)CloverMoveCore.hash32((int)l.seed(), this.target.targetId(), 0)
         : (int)l.seed();
   }

   @Override
   public double radiusScale(CloverMoveDef.Layer l) {
      return this.guide && l.id().equals("pulse_petals") ? this.reachScale() : 1.0;
   }

   double groundBase(double fallback) {
      if (this.flowerfield && this.fieldSurface != null && this.fieldSurface.centerLabInto(this.age - this.fieldReleaseOffset, this.fieldBaseScratch, 0)) {
         return this.rig.space().groundY() + this.fieldBaseScratch[1];
      } else if (this.propBody) {
         return Double.NaN;
      } else if (this.truthArea != null && this.truthAnchor != null) {
         return this.truthAnchor.y;
      } else if (this.truth && this.propBase != null) {
         return (this.propMounted ? this.propContact : this.propBase).y;
      } else if (this.truth && this.target != null) {
         return this.target.pos().y;
      } else if (this.plant == null || !this.placed && !this.guide) {
         if (this.robe && Minecraft.getInstance().level.getEntity(this.cast.entityId()) instanceof LivingEntity wearer) {
            return wearer.getY();
         } else {
            return this.target != null && Minecraft.getInstance().level.getEntity(this.target.targetId()) instanceof LivingEntity e ? e.getY() : fallback;
         }
      } else {
         return this.plant.pos().y;
      }
   }

   boolean terrainRoots(String layer) {
      return this.truthArea != null
         ? this.truthArea.isField(layer)
         : this.truth && (layer.equals("roots") || layer.equals("roots_shrivel") || layer.equals("sprouts"));
   }

   boolean truthWash(String layer) {
      return this.truthArea != null && this.truthArea.isField(layer);
   }

   @Nullable
   Vec3 auditFlowerfieldWorldCenter(double castAge) {
      if (this.flowerfield && this.fieldSurface != null) {
         double[] lab = this.fieldCenter(castAge - this.fieldReleaseOffset);
         if (lab == null) {
            return null;
         } else {
            double[] w = this.rig.space().toWorld(lab);
            return new Vec3(w[0], w[1], w[2]);
         }
      } else {
         return null;
      }
   }

   @Nullable
   double[] auditFlowerfieldDrawn() {
      if (this.flowerfield && this.fieldSurface != null) {
         Vec3 c = this.fieldSurface.drawnWorld();
         return new double[]{this.fieldClock, this.cast.startTick() + this.fieldReleaseOffset + this.fieldSurface.drawnAge(), c.x, c.y, c.z};
      } else {
         return null;
      }
   }

   @Override
   public double[] fieldCenter(double age) {
      return this.fieldSurface == null ? null : this.fieldSurface.centerLab(age);
   }

   @Override
   public boolean fieldCenterInto(double age, double[] out, int at) {
      return this.fieldSurface != null && this.fieldSurface.centerLabInto(age, out, at);
   }

   @Override
   public double[] fieldHeading() {
      return this.fieldSurface == null ? new double[]{0.0, 0.0, -1.0} : this.fieldSurface.labHeading();
   }

   @Override
   public double earlyEndAge() {
      double earlyEnd = this.earlyFlowerfieldEnd();
      return Double.isFinite(earlyEnd) ? Math.max(0.0, earlyEnd - this.fieldReleaseOffset) : Double.NaN;
   }

   @Override
   public double soil(double x, double z, double hint) {
      return this.fieldSurface.floor(x, z, hint);
   }

   @Override
   public MimosaFlowerfieldVisualMotion.Scratch fieldScratch() {
      return this.fieldScratch;
   }

   @Override
   public double[][] bookRim(double tick) {
      return this.rig.bookRim(tick + this.anchorBias);
   }

   @Override
   public double feetY() {
      return this.rig.feetY();
   }

   @Override
   public double standY(double y) {
      return this.rig.standY(y);
   }

   @Override
   public double groundY(double x, double z, double y) {
      return this.rig.groundY(x, z, y);
   }

   @Override
   public long castSeed() {
      return this.rig.castSeed();
   }

   private record BoundFlower(CloverMimosaEventPayload root, CloverTruthAreaMotion.Sprout times, int bloomFlags) {
   }

   private record Drive(String by, String to, String clip, boolean mix, boolean least, int smooth, CloverMoveDef.Track keys) {
   }
}
