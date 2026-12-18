package com.blockclover.combat;

import com.blockclover.aim.SpellClip;
import com.blockclover.combat.clash.ClashContacts;
import com.blockclover.combat.clash.ClashIndex;
import com.blockclover.combat.clash.ClashRules;
import com.blockclover.combat.clash.ClashTraits;
import com.blockclover.loot.RoadTrinkets;
import com.blockclover.magic.CloverCastRigCore;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverMagnaKit;
import com.blockclover.magic.CloverMoveDef;
import com.blockclover.magic.CloverMoveMotion;
import com.blockclover.magic.CloverMoveSpace;
import com.blockclover.magic.MagnaSkillRules;
import com.blockclover.network.CastAimPayload;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.CloverMagnaScorchPayload;
import com.blockclover.quest.site.DrillProp;
import com.blockclover.quest.site.QuestTargets;
import com.blockclover.skill.CloverSkills;
import com.blockclover.skill.SkillBuild;
import com.blockclover.skill.SkillCue;
import com.blockclover.stats.CloverStats;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

final class CloverMagnaFlight {
   final LivingEntity caster;
   final ServerLevel level;
   final CloverMagnaKit.Page page;
   final long start;
   final Vec3 from;
   final Vec3 direction;
   final double power;
   final SkillBuild rawBuild;
   final MagnaSkillRules.Build build;
   final boolean windCharged;
   private double stokedHp;
   @Nullable
   final MagnaSkillRules.FireballShape fireballShape;
   Vec3 target;
   private Vec3 burst;
   private int burstTick;
   private int last;
   private boolean cancelled;
   private boolean finished;
   @Nullable
   private LivingEntity directMet;
   private boolean burstOnCover;
   private boolean windPaid;
   private boolean crossfireChecked;
   private int spread;
   private final List<ClashIndex.Piece> pieces = new ArrayList<>();
   private ClashRules.Union cannon;
   private final List<CloverMoveMotion.Context> pelletTracks = new ArrayList<>();
   private MoveEnv pelletEnv;
   private CloverMoveMotion pelletMotion;
   private LivingEntity cannonBolt;
   private long cannonBoltStart;
   private LivingEntity rope;
   private DrillProp ropedProp;
   private final Map<LivingEntity, Integer> hits = new HashMap<>();
   private final Map<CloverMimosaCombat.PlantKey, Integer> plants = new HashMap<>();

   CloverMagnaFlight(LivingEntity caster, CastStartPayload locked) {
      this.caster = caster;
      this.level = (ServerLevel)caster.level();
      this.page = CloverMagnaKit.page(locked.moveId());
      this.start = locked.startTick();
      this.from = locked.origin();
      this.target = targetFeet(locked);
      Vec3 offset = this.target.subtract(this.from).multiply(1.0, 0.0, 1.0);
      this.direction = offset.horizontalDistanceSqr() > 1.0E-8 ? offset.normalize() : caster.getLookAngle().multiply(1.0, 0.0, 1.0).normalize();
      this.power = CloverMagnaCombat.power(caster);
      CloverMagnaCombat.CastContext ctx = CloverMagnaCombat.takeCastContext(caster, this.start);
      this.rawBuild = ctx.build();
      this.build = MagnaSkillRules.of(this.rawBuild);
      this.windCharged = ctx.windCharged();
      this.stokedHp = ctx.stokedHp();
      if ("magna_exploding_fireball".equals(this.page.move())) {
         double baseScorch = this.page.scorch().isEmpty() ? 1.95 : this.page.scorch().getFirst().get(2);
         this.fireballShape = MagnaSkillRules.fireballShape(this.page.hit().radius(), baseScorch, this.page.hit().ticks(), this.build);
      } else {
         this.fireballShape = null;
      }

      this.last = this.page.beat("travel") - 1;
      String var10 = this.page.move();
      switch (var10) {
         case "magna_exploding_fireball":
         case "magna_grand_slam":
            this.pieces
               .add(
                  new ClashIndex.Piece(caster, this.page.move(), this.start, 0, this.power) {
                     {
                        Objects.requireNonNull(CloverMagnaFlight.this);
                     }

                     @Override
                     protected Vec3[] segment(long tick) {
                        int travel = CloverMagnaFlight.this.page.beat("travel");
                        int impact = CloverMagnaFlight.this.page.beat("impact");
                        int t = (int)(tick - CloverMagnaFlight.this.start);
                        return !CloverMagnaFlight.this.finished
                              && !CloverMagnaFlight.this.cancelled
                              && CloverMagnaFlight.this.burst == null
                              && t > travel
                              && t <= impact
                           ? new Vec3[]{
                              CloverMagnaFlight.this.from.lerp(CloverMagnaFlight.this.target, (double)(t - 1 - travel) / (impact - travel)).add(0.0, 1.0, 0.0),
                              CloverMagnaFlight.this.from.lerp(CloverMagnaFlight.this.target, (double)(t - travel) / (impact - travel)).add(0.0, 1.0, 0.0)
                           }
                           : null;
                     }

                     @Override
                     protected boolean gone(long tick) {
                        return CloverMagnaFlight.this.finished || CloverMagnaFlight.this.cancelled || CloverMagnaFlight.this.burst != null;
                     }

                     @Override
                     protected void stop(Vec3 at) {
                        CloverMagnaFlight.this.stopCast();
                     }

                     @Override
                     protected boolean union(ClashIndex.Piece bolt, ClashRules.Union union) {
                        if (!CloverMagnaFlight.this.finished
                           && !CloverMagnaFlight.this.cancelled
                           && CloverMagnaFlight.this.burst == null
                           && CloverMagnaFlight.this.cannon == null) {
                           CloverMagnaFlight.this.cannon = union;
                           CloverMagnaFlight.this.cannonBolt = bolt.owner;
                           CloverMagnaFlight.this.cannonBoltStart = bolt.key.start();
                           return true;
                        } else {
                           return false;
                        }
                     }
                  }
               );
            break;
         case "magna_exploding_buckshot":
            CloverMoveDef def = Objects.requireNonNull(MoveHits.def(this.page.move()));
            this.pelletEnv = MoveEnv.of(this.page.move(), locked);
            this.pelletMotion = CloverMoveMotion.forMove(def);

            for (CloverMoveDef.Layer layer : def.layers()) {
               if ("path:shot".equals(layer.anchor())) {
                  this.pelletTracks.add(new CloverMoveMotion.Context(layer.start(), layer.end(), def, layer.params(), this.pelletEnv, layer.index()));
               }
            }

            for (int i = 0; i < this.page.pops().size(); i++) {
               final List<Double> pop = this.page.pops().get(i);
               this.pieces
                  .add(
                     new ClashIndex.Piece(caster, this.page.move(), this.start, i, this.power) {
                        {
                           Objects.requireNonNull(CloverMagnaFlight.this);
                        }

                        @Override
                        protected Vec3[] segment(long tick) {
                           if (!CloverMagnaFlight.this.finished
                              && !CloverMagnaFlight.this.cancelled
                              && tick - CloverMagnaFlight.this.start == CloverMagnaFlight.this.page.beat("impact") + pop.get(2).intValue()) {
                              Vec3 at = CloverMagnaFlight.this.popAt(pop).add(0.0, 1.0, 0.0);
                              return new Vec3[]{at, at};
                           } else {
                              return null;
                           }
                        }

                        @Override
                        protected boolean gone(long tick) {
                           return CloverMagnaFlight.this.finished
                              || CloverMagnaFlight.this.cancelled
                              || tick - CloverMagnaFlight.this.start > CloverMagnaFlight.this.page.beat("impact") + pop.get(2).intValue();
                        }

                        @Override
                        protected void stop(Vec3 at) {
                        }
                     }
                  );
            }
      }

      this.pieces.forEach(ClashIndex::add);
   }

   private void stopCast() {
      this.cancelled = true;
      PacketDistributor.sendToPlayersTrackingEntityAndSelf(this.caster, CastAimPayload.cancel(this.caster.getId(), this.start), new CustomPacketPayload[0]);
   }

   private Vec3 popAt(List<Double> pop) {
      double spread = Math.clamp(CloverMagnaCombat.flat(this.from, this.target) / this.page.spread().per(), this.page.spread().min(), this.page.spread().max());
      return this.offset(this.target, pop.get(0) * spread, pop.get(1) * spread);
   }

   static Vec3 targetFeet(CastStartPayload lock) {
      CloverMoveSpace space = new CloverMoveSpace(lock.origin().x, lock.groundY(), lock.origin().z, lock.yaw());
      double[] aim = space.toLab(new double[]{lock.aim().x, lock.aim().y, lock.aim().z});
      CloverCastRigCore.Target target = CloverCastRigCore.target(CloverGrimoires.move(lock.moveId()).aimPoint(), aim);
      double[] at = space.toWorld(new double[]{target.x(), target.height(), -target.distance()});
      return new Vec3(at[0], at[1], at[2]);
   }

   boolean tick() {
      boolean done = this.step();
      if (!done && !this.finished) {
         if (this.burst != null && this.last >= this.burstTick + this.page.hit().ticks()) {
            CloverStats.recordSpell(this.caster);
         } else {
            CloverStats.recordFlight(this.caster);
         }
      }

      if (done && !this.finished && this.caster instanceof ServerPlayer player && CloverSkills.enabled()) {
         CloverSkills.endCast(player, CloverSkills.castId(this.start));
      }

      return this.finished = this.finished || done;
   }

   private boolean step() {
      int age = (int)(this.level.getGameTime() - this.start);
      if (this.caster.level() == this.level
         && (!this.caster.isRemoved() || this.caster.isDeadOrDying())
         && (
            this.caster.isAlive()
               || !this.page.move().equals("magna_flame_rope_binding")
                  && (!this.page.move().equals("magna_prison_kill_buckshot") || this.last >= this.page.shut())
         )) {
         while (!this.cancelled && this.last < age && this.last < this.page.beat("end")) {
            int t = ++this.last;
            String var3 = this.page.move();
            switch (var3) {
               case "magna_exploding_fireball":
               case "magna_grand_slam":
                  this.projectile(t);
                  break;
               case "magna_exploding_buckshot":
                  this.buckshot(t);
                  break;
               case "magna_flame_rope_binding":
                  this.rope(t);
                  break;
               case "magna_prison_kill_buckshot":
                  this.cage(t);
                  break;
               default:
                  throw new IllegalStateException("Unknown Magna page " + this.page.move());
            }
         }

         return this.cancelled || this.last >= this.page.beat("end");
      } else {
         this.endRope(true);
         return true;
      }
   }

   private Vec3 offset(Vec3 at, double x, double z) {
      return at.add(-this.direction.z * x - this.direction.x * z, 0.0, this.direction.x * x - this.direction.z * z);
   }

   private void scorch(Vec3 at) {
      double add = this.fireballShape != null ? this.fireballShape.scorchAdd() : 0.0;

      for (List<Double> mark : this.page.scorch()) {
         CloverMagnaCombat.patch(this, this.offset(at, mark.get(0), mark.get(1)), mark.get(2) + add);
      }
   }

   void trackContact(ServerPlayer tracker) {
      if (this.burst != null) {
         CloverMagnaScorchPayload.impactTo(tracker, this.caster, this.burst, this.start, this.burstTick);
      }
   }

   private List<LivingEntity> targets(Vec3 a, Vec3 b, double radius, double height, boolean feetOnly) {
      return this.level
         .getEntitiesOfClass(
            LivingEntity.class,
            new AABB(a, b).inflate(radius + 1.0, height, radius + 1.0),
            e -> CloverMagnaCombat.enemy(this.caster, e)
               && Math.abs(e.getY() - a.y) <= height
               && segmentDistance(e.position(), a, b) <= radius + (feetOnly ? 0.0F : e.getBbWidth() / 2.0F)
               && CloverMagnaCombat.visible(this.caster, a, e)
         );
   }

   private static double segmentDistance(Vec3 point, Vec3 a, Vec3 b) {
      double dx = b.x - a.x;
      double dz = b.z - a.z;
      double len = dx * dx + dz * dz;
      double u = len == 0.0 ? 0.0 : Math.clamp(((point.x - a.x) * dx + (point.z - a.z) * dz) / len, 0.0, 1.0);
      return Math.hypot(point.x - a.x - u * dx, point.z - a.z - u * dz);
   }

   private boolean hit(LivingEntity e, double damage, int stun) {
      return this.hitRaw(e, damage * this.power, stun);
   }

   private boolean hitRaw(LivingEntity e, double scaledDamage, int stun) {
      return Combat.strike(
         this.caster, e, new Strike((float)scaledDamage, stun > 0 ? stun : -1, 0.0, Strike.Kind.MOVE, 0.0, null), this.page.move(), this.start
      );
   }

   private boolean mayPush(LivingEntity e, long guardedBlowsBefore) {
      return e.isAlive() && !HitStun.armoured(e) && CombatState.guardedBlows(e) == guardedBlowsBefore;
   }

   private boolean cutBind(Vec3 at, double radius, boolean zone) {
      ClashContacts.Key key = new ClashContacts.Key(this.caster.getId(), this.page.move(), this.start, 0);
      return SpellCancel.field(this.caster, key, at, at, radius, zone, true) != null;
   }

   private double projectileDamage() {
      if (this.cannon == null) {
         return RoadTrinkets.spellHit(this.caster, this.page.move(), (float)(this.page.hit().damage() * this.power));
      } else if (this.cannonBolt != null && this.cannonBolt.isAlive() && this.cannonBolt.level() == this.level) {
         double own = this.cannon.alone() * ClashTraits.get().tuning().unionBonus();
         return RoadTrinkets.spellHit(this.caster, this.page.move(), (float)own)
            + RoadTrinkets.spellHit(this.cannonBolt, "luck_thunderclap_crumbling_orb", (float)(this.cannon.damage() - own));
      } else {
         return RoadTrinkets.spellHit(this.caster, this.page.move(), (float)this.cannon.damage());
      }
   }

   private void projectile(int t) {
      CloverMagnaKit.Hit h = this.page.hit();
      int travel = this.page.beat("travel");
      int impact = this.page.beat("impact");
      if (t > travel) {
         if (this.burst == null) {
            Vec3 a = this.from.lerp(this.target, (double)(t - 1 - travel) / (impact - travel));
            Vec3 next = this.from.lerp(this.target, (double)(t - travel) / (impact - travel));
            Vec3 eye = a.add(0.0, 1.0, 0.0);
            BlockHitResult wall = SpellClip.clip(this.level, eye, next.add(0.0, 1.0, 0.0), this.caster);
            boolean blocked = wall.getType() == Type.BLOCK;
            Vec3 b = blocked ? wall.getLocation().subtract(0.0, 1.0, 0.0) : next;
            Optional<LivingEntity> first = this.targets(a, b, h.pathRadius(), h.height(), false)
               .stream()
               .min(Comparator.comparingDouble(ex -> HitShapes.firstDisc(a, b, ex.position(), h.pathRadius() + ex.getBbWidth() / 2.0F)));
            Vec3 bodyEnd = first.<Vec3>map(ex -> a.lerp(b, Math.min(1.0, HitShapes.firstDisc(a, b, ex.position(), h.pathRadius() + ex.getBbWidth() / 2.0F))))
               .orElse(b)
               .add(0.0, 1.0, 0.0);
            QuestTargets.PathContact face = this.caster instanceof ServerPlayer p ? QuestTargets.firstPathContact(p, eye, bodyEnd, h.pathRadius()) : null;
            Vec3 flightEnd = face == null ? bodyEnd : face.point();
            if (CloverNoelleCombat.intercept(
                  this.caster, eye, flightEnd, this.page.move().equals("magna_grand_slam") ? "heavy" : "spell", this.pieces.getFirst().key
               )
               != null) {
               this.stopCast();
               return;
            }

            SpellCancel.Contact contact = SpellCancel.missile(
               this.caster, this.pieces.getFirst().key, eye, flightEnd, h.pathRadius(), this::projectileDamage, a.distanceTo(b), true
            );
            if (contact != null) {
               this.pieces.getFirst().end(contact.at());
               return;
            }

            boolean plant = CloverMimosaCombat.spellPlants(
               this.caster,
               eye,
               box -> HitShapes.swept(eye, flightEnd, h.pathRadius(), box),
               h.damage() * this.power,
               this.plants,
               t,
               0,
               true,
               this.page.move(),
               this.start
            );
            if (first.isEmpty() && face == null && !blocked && !plant && t < impact) {
               return;
            }

            if (face != null && !plant && this.caster instanceof ServerPlayer px) {
               QuestTargets.onSpellContact(px, face.prop());
            }

            if (face != null || plant) {
               this.burst = flightEnd.subtract(0.0, 1.0, 0.0);
               this.directMet = null;
               this.burstOnCover = false;
            } else if (first.isPresent()) {
               this.directMet = first.get();
               this.burst = this.directMet.position();
               this.burstOnCover = false;
            } else {
               this.burst = b;
               this.directMet = null;
               boolean hitCoverWall = blocked;
               if (!blocked && t >= impact && this.direction.horizontalDistanceSqr() > 1.0E-8) {
                  BlockHitResult faceProbe = SpellClip.clip(this.level, eye, next.add(0.0, 1.0, 0.0).add(this.direction.scale(0.35)), this.caster);
                  if (faceProbe.getType() == Type.BLOCK && Math.abs(faceProbe.getDirection().getUnitVec3().y) < 0.5) {
                     hitCoverWall = true;
                  }
               }

               this.burstOnCover = hitCoverWall;
            }

            this.burstTick = t;
            this.spread = MagnaSkillRules.catchingBlazeSpread(
               this.directMet != null, this.directMet == null ? 0 : CloverMagnaCombat.burnStacks(this.directMet), this.build
            );
            CloverMagnaScorchPayload.impact(this.caster, this.burst, this.start, t);
            this.scorch(this.burst);
            if (this.page.move().equals("magna_exploding_fireball")) {
               CloverHeathCombat.melt(this.caster, this.pieces.getFirst().key, this.burst);
            }
         }

         if (this.page.move().equals("magna_grand_slam")) {
            if (t != this.burstTick) {
               return;
            }

            Vec3 far = this.offset(this.burst, 0.0, -h.length());
            YardSpellContacts.hitFootprint(this.caster, this.burst, far, h.radius(), h.height());
            CloverMimosaCombat.spellPlants(
               this.caster,
               this.burst.add(0.0, 0.7, 0.0),
               box -> HitShapes.swept(this.burst, far, h.radius(), box),
               h.damage() * this.power,
               this.plants,
               t,
               0,
               false,
               this.page.move(),
               this.start
            );

            for (LivingEntity e : this.targets(this.burst, far, h.radius(), h.height(), false)) {
               int stacks = CloverMagnaCombat.spendBurn(e);
               if (stacks > 0) {
                  CloverMagnaScorchPayload.flare(this.caster, e, stacks, this.level.getGameTime());
               }

               long guardedBefore = CombatState.guardedBlows(e);
               if (this.hit(e, h.damage() + stacks * h.flare(), h.stun()) && this.mayPush(e, guardedBefore)) {
                  CloverMagnaCombat.push(e, this.direction, h.knock(), h.knockTicks());
               }
            }
         } else if (t < this.burstTick + h.ticks()) {
            double radius;
            if (this.cannon != null) {
               radius = this.cannon.radius();
            } else if (CloverSkills.enabled() && this.fireballShape != null) {
               radius = MagnaSkillRules.fireballRadiusAt(h.radius(), this.fireballShape, t - this.burstTick);
            } else {
               radius = h.radius();
            }

            YardSpellContacts.hitFootprint(this.caster, this.burst, this.burst, radius, h.height());
            CloverMimosaCombat.spellPlants(
               this.caster,
               this.burst.add(0.0, 0.7, 0.0),
               box -> HitShapes.sphere(this.burst, radius, box),
               h.damage() * this.power,
               this.plants,
               t,
               0,
               false,
               this.page.move(),
               this.start
            );
            double focus = CloverMagnaCombat.fireFocus(this.caster);
            List<LivingEntity> victims = this.targets(this.burst, this.burst, radius, h.height(), false);
            if (this.directMet != null && victims.size() > 1) {
               int idx = victims.indexOf(this.directMet);
               if (idx > 0) {
                  victims = new ArrayList<>(victims);
                  victims.addFirst(victims.remove(idx));
               }
            }

            for (LivingEntity e : victims) {
               if (!this.hits.containsKey(e)) {
                  int priorBurn = CloverMagnaCombat.burnStacks(e);
                  boolean direct = e == this.directMet;
                  MagnaSkillRules.FireballDamage dmg = MagnaSkillRules.fireballDamage(
                     h.damage(), this.power, focus, this.windCharged, this.windPaid, direct, priorBurn, this.build
                  );
                  boolean union = this.cannon != null && ClashIndex.unionHit(e);
                  double stoked = union ? 0.0 : this.stokedHp;
                  double preFocus = focus > 0.0 ? (dmg.totalDamage() + stoked) / focus : dmg.totalDamage() + stoked;
                  long guardedBefore = CombatState.guardedBlows(e);
                  if (union ? this.cannonHit(e, h.stun()) : this.hitRaw(e, preFocus, h.stun())) {
                     this.hits.put(e, 1);
                     if (stoked > 0.0) {
                        this.stokedHp = 0.0;
                     }

                     int extra = !union && !direct ? this.spread : 0;
                     if (!union) {
                        if (dmg.windConsumed()) {
                           this.windPaid = true;
                        }

                        if (this.caster instanceof ServerPlayer sp) {
                           if (extra > 0) {
                              contactCue(sp, e, "catching_blaze_spread", 68, this.from);
                           }

                           if (dmg.stitchBonus() > 0.0) {
                              contactCue(sp, e, "hot_stitch_hit", 53, this.from);
                           }

                           if (dmg.fuelBonus() > 0.0) {
                              contactCue(sp, e, "hot_count_flare", 68, this.from);
                           }
                        }
                     }

                     if (this.mayPush(e, guardedBefore)) {
                        CloverMagnaCombat.push(e, e.position().subtract(this.from), h.knock(), 5);
                     }

                     CloverMagnaCombat.burn(this.caster, e, this.page.stacks() + extra + (union ? 1 : 0));
                     if (!union && CloverMagnaCombat.rekindleBurn(e, MagnaSkillRules.rekindlingBurnTicks(this.build)) && this.caster instanceof ServerPlayer sp
                        )
                      {
                        contactCue(sp, e, "packed_inferno_renew", 68, this.from);
                     }

                     if (union && e.isAlive()) {
                        CloverLuckCombat.applyShocked(e, this.level.getGameTime());
                     }
                  }
               }
            }
         }
      }
   }

   private static void contactCue(ServerPlayer sp, LivingEntity e, String kind, int ticks, Vec3 origin) {
      float yaw = MagnaSkillRules.contactCueYawDeg(e.getX(), e.getZ(), origin.x, origin.z);
      CloverSkills.cue(sp, kind, e, new SkillCue(ticks, e.position(), yaw, false, Map.of("fixedYaw", "1")));
   }

   private void buckshot(int t) {
      CloverMagnaKit.Hit h = this.page.hit();
      int maxLate = 0;
      double focus = CloverMagnaCombat.fireFocus(this.caster);

      for (int i = 0; i < this.page.pops().size(); i++) {
         List<Double> pop = this.page.pops().get(i);
         int late = pop.get(2).intValue();
         if (late > maxLate) {
            maxLate = late;
         }

         ClashIndex.Piece piece = this.pieces.get(i);
         if (!piece.ended()) {
            if (SpellCancel.missilesInPlay(this.caster) && t > this.page.beat("travel")) {
               CloverMoveMotion.Context ctx = this.pelletTracks.get(i);
               double first = ctx.start();
               double last = this.page.beat("impact") + ctx.params().num("late", 0.0);
               double[] a = this.pelletMotion.path("shot", t - 1 - first, ctx);
               double[] b = this.pelletMotion.path("shot", Math.min((double)t, last) - first, ctx);
               if (a != null && b != null && t - 1 < last) {
                  Vec3 fromShot = this.pelletEnv.world(a);
                  Vec3 toShot = this.pelletEnv.world(b);
                  SpellCancel.Contact contact = SpellCancel.missile(
                     this.caster,
                     piece.key,
                     fromShot,
                     toShot,
                     0.22,
                     h.damage() * this.power,
                     fromShot.distanceTo(toShot) / (Math.min((double)t, last) - (t - 1)),
                     true
                  );
                  if (contact != null) {
                     piece.end(contact.at());
                     continue;
                  }
               }
            }

            if (t == this.page.beat("impact") + late) {
               Vec3 at = this.popAt(pop);
               if (CloverNoelleCombat.intercept(this.caster, this.from.add(0.0, 1.0, 0.0), at.add(0.0, 1.0, 0.0), "light", this.pieces.get(i).key) == null) {
                  if (pop.get(3) != 0.0) {
                     this.scorch(at);
                  }

                  YardSpellContacts.hitFootprint(this.caster, at, at, h.radius(), h.height());
                  CloverHeathCombat.melt(this.caster, this.pieces.get(i).key, at);
                  CloverMimosaCombat.spellPlants(
                     this.caster,
                     at.add(0.0, 0.7, 0.0),
                     box -> HitShapes.sphere(at, h.radius(), box),
                     h.damage() * this.power,
                     this.plants,
                     t,
                     1,
                     false,
                     this.page.move(),
                     this.start
                  );

                  for (LivingEntity e : this.targets(at, at, h.radius(), h.height(), false)) {
                     int n = this.hits.getOrDefault(e, 0);
                     if (n < h.cap()) {
                        double crooked = MagnaSkillRules.buckshotPopBonus(n, this.build);
                        double blank = MagnaSkillRules.pointBlankBonus(CloverMagnaCombat.flat(e.position(), this.caster.position()), this.build);
                        double flatBonus = crooked + blank;
                        boolean landed = flatBonus > 0.0
                           ? this.hitRaw(e, h.damage() * this.power + (focus > 0.0 ? flatBonus / focus : flatBonus), n == 0 ? h.stun() : 0)
                           : this.hit(e, h.damage(), n == 0 ? h.stun() : 0);
                        if (landed) {
                           this.hits.put(e, n + 1);
                           if (this.caster instanceof ServerPlayer sp) {
                              if (crooked > 0.0) {
                                 contactCue(sp, e, "crooked_stitch_pop", 52, this.from);
                              }

                              if (blank > 0.0) {
                                 contactCue(sp, e, "point_blank_pop", 52, this.caster.position());
                              }
                           }

                           if (n == 0 || n + 1 == this.page.secondStackAt()) {
                              CloverMagnaCombat.burn(this.caster, e, this.page.stacks());
                           }
                        }
                     }
                  }
               }
            }
         }
      }

      if (!this.crossfireChecked && t == this.page.beat("impact") + maxLate) {
         this.crossfireChecked = true;
         if (this.caster instanceof ServerPlayer sp && sp.isAlive() && !sp.isRemoved()) {
            MagnaSkillRules.RefundOutcome refund = MagnaSkillRules.crossfireRefund(this.hits.size(), this.build);
            if (refund.triggered() && CloverMagnaCombat.refundMana(sp, refund.mana()) && refund.cueKind() != null) {
               CloverSkills.cue(sp, refund.cueKind(), sp, new SkillCue(21, sp.position(), 0.0F, false));
            }
         }
      }
   }

   private boolean cannonHit(LivingEntity e, int stun) {
      double own = this.cannon.alone() * ClashTraits.get().tuning().unionBonus();
      boolean bolt = this.cannonBolt != null && this.cannonBolt.isAlive() && this.cannonBolt.level() == this.level;
      boolean landed = Combat.strike(
         this.caster,
         e,
         new Strike((float)(bolt ? own : this.cannon.damage()), stun > 0 ? stun : -1, 0.0, Strike.Kind.MOVE, 0.0, null),
         this.page.move(),
         this.start
      );
      if (landed && bolt && e.isAlive()) {
         Combat.strike(
            this.cannonBolt,
            e,
            new Strike((float)(this.cannon.damage() - own), -1, 0.0, Strike.Kind.MOVE, 0.0, null),
            "luck_thunderclap_crumbling_orb",
            this.cannonBoltStart
         );
      }

      return landed;
   }

   private void rope(int t) {
      if (t == this.page.catchTick()) {
         if (CloverNoelleCombat.intercept(this.caster, this.from.add(0.0, 1.0, 0.0), this.target.add(0.0, 1.0, 0.0), "spell") != null) {
            this.cancelled = true;
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(
               this.caster, CastAimPayload.cancel(this.caster.getId(), this.start), new CustomPacketPayload[0]
            );
            return;
         }

         this.rope = this.targets(this.target, this.target, this.page.catchRadius(), this.page.height(), false)
            .stream()
            .filter(e -> CloverMagnaCombat.flat(e.position(), this.caster.position()) <= this.page.snapRange() && SpellClip.sees(this.caster, e))
            .min(Comparator.comparingDouble(e -> e.distanceToSqr(this.target)))
            .orElse(null);
         if (this.rope == null && this.caster instanceof ServerPlayer player) {
            this.ropedProp = YardSpellContacts.footprint(this.caster, this.target, this.target, this.page.catchRadius(), this.page.height())
               .stream()
               .filter(prop -> CloverMagnaCombat.flat(this.caster.position(), prop.getBoundingBox().getCenter()) <= this.page.snapRange())
               .min(Comparator.comparingDouble(prop -> prop.getBoundingBox().distanceToSqr(this.target)))
               .orElse(null);
            if (this.ropedProp != null) {
               QuestTargets.onSpellContact(player, this.ropedProp);
            }
         }

         CloverMagnaCombat.ropeContact(this, (Entity)(this.rope != null ? this.rope : this.ropedProp));
      }

      if (this.ropedProp != null) {
         AABB face = this.ropedProp.getBoundingBox();
         if (!this.ropedProp.isPickable()
            || !this.ropedProp.visibleFrom(this.caster)
            || this.cutBind(face.getCenter(), Math.max(face.getXsize(), face.getZsize()) / 2.0 + 0.2, false)
            || CloverMagnaCombat.flat(this.caster.position(), face.getCenter()) > this.page.snapRange()
            || t > this.page.beat("impact") && this.caster instanceof ServerPlayer p && p.getLastClientInput().sprint()) {
            this.endRope(true);
         } else if (t >= this.page.letGo()) {
            this.endRope(false);
         }
      } else if (this.rope != null) {
         if (this.cutBind(this.rope.getBoundingBox().getCenter(), this.rope.getBbWidth() / 2.0F + 0.2, false)) {
            this.endRope(true);
         } else if (this.rope.isAlive()
            && CloverMagnaCombat.enemy(this.caster, this.rope)
            && SpellClip.sees(this.caster, this.rope)
            && !(CloverMagnaCombat.flat(this.caster.position(), this.rope.position()) > this.page.snapRange())
            && (t <= this.page.beat("impact") || !(this.caster instanceof ServerPlayer p && p.getLastClientInput().sprint()))) {
            if (t == this.page.beat("impact") && this.hit(this.rope, this.page.hit().damage(), 0)) {
               CloverMagnaCombat.burn(this.caster, this.rope, this.page.stacks());
               if (!CloverMagnaCombat.isCaged(this.rope)) {
                  CloverMagnaCombat.slow(this, this.rope, this.page.slowTicks());
               }
            }

            if (t == this.page.lastTug()) {
               CloverMagnaCombat.burn(this.caster, this.rope, this.page.stacks());
            }

            if (t >= this.page.letGo()) {
               this.endRope(false);
            }
         } else {
            this.endRope(true);
         }
      }
   }

   void endRope(boolean early) {
      if (this.rope != null || this.ropedProp != null) {
         CloverMagnaCombat.ropeEnded(this);
         if (early) {
            CloverMagnaCombat.release(this, this.rope);
            this.cancelled = true;
         }

         this.rope = null;
         this.ropedProp = null;
      }
   }

   private void cage(int t) {
      if (t >= this.page.shut() && t < this.page.shut() + this.page.ticks() && this.cutBind(this.target.add(0.0, 1.0, 0.0), this.page.radius(), true)) {
         for (LivingEntity e : this.targets(this.target, this.target, this.page.radius(), this.page.height(), true)) {
            CloverMagnaCombat.breakCage(this.caster, e, this.target);
         }

         this.stopCast();
      } else {
         if (this.page.hit().strikes().contains(t)) {
            if (CloverNoelleCombat.intercept(this.caster, this.from.add(0.0, 1.0, 0.0), this.target.add(0.0, 1.0, 0.0), "heavy") != null) {
               return;
            }

            YardSpellContacts.hitFootprint(this.caster, this.target, this.target, this.page.radius(), this.page.height());
            List<Integer> strikes = this.page.hit().strikes();
            boolean finalStrike = t == strikes.get(strikes.size() - 1);

            for (LivingEntity e : this.targets(this.target, this.target, this.page.radius(), this.page.height(), true)) {
               if ((!finalStrike || HitFeelKey.lastContact(this.caster)) && this.hit(e, this.page.hit().damage(), 0) && e.isAlive() && t == this.page.shut()) {
                  CloverMagnaCombat.cage(this, e);
               }
            }
         }

         if (t == this.page.shut() + this.page.ticks()) {
            this.scorch(this.target);
         }
      }
   }
}
