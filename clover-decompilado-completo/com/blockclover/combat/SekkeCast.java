package com.blockclover.combat;

import com.blockclover.BlockClover;
import com.blockclover.aim.SpellClip;
import com.blockclover.combat.clash.ClashContacts;
import com.blockclover.encounter.SoftWalls;
import com.blockclover.loot.RoadTrinkets;
import com.blockclover.magic.CloverSekkeKit;
import com.blockclover.magic.CloverSekkePaths;
import com.blockclover.magic.CloverSwordGuard;
import com.blockclover.magic.SekkeSkillRules;
import com.blockclover.magic.motion.SekkeLizardTrack;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.CloverSekkeEventPayload;
import com.blockclover.quest.site.DrillProp;
import com.blockclover.quest.site.QuestTargets;
import com.blockclover.skill.CloverSkills;
import com.blockclover.skill.SkillBuild;
import com.blockclover.skill.SkillCue;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

final class SekkeCast {
   final LivingEntity owner;
   final ServerLevel level;
   final CloverSekkeKit.Page page;
   final CastStartPayload opening;
   final Supplier<Vec3> aim;
   final long start;
   final int end;
   final int castId;
   final SkillBuild castBuild;
   final List<CloverSekkeEventPayload> outcomes = new ArrayList<>();
   final List<SekkeVolley> balls = new ArrayList<>();
   final Map<Integer, Integer> assigned = new HashMap<>();
   final Map<Integer, Double> damage = new HashMap<>();
   final Set<Integer> struck = new HashSet<>();
   final Set<Integer> tested = new HashSet<>();
   final Set<Integer> blockedNeedles = new HashSet<>();
   final Set<Integer> terrainBlockedNeedles = new HashSet<>();
   @Nullable
   private Vec3 terrainStopPos;
   int last = -1;
   int extra;
   int releaseAt = Integer.MAX_VALUE;
   boolean stopped;
   boolean wardClosed;
   boolean blastDone;
   boolean lizardDone;
   boolean landed;
   boolean braking;
   boolean cutFired;
   double ward;
   Vec3 feet;
   Vec3 direction;
   Vec3 heading;
   Vec3 tip;
   Vec3 from;
   Vec3 point;
   Vec3 lizardGoal;
   Vec3 lastFeet;
   Entity prey;
   private boolean lashAimedAtFace;
   List<Vec3> familiar = List.of();
   private int familiarStart;
   private SekkeLizardTrack.State lizardState;
   private double blastRange;
   private int blastTargetCap;
   private int blastHostileHits;
   private boolean blastFirstUnguardedPaid;
   private boolean blastCuffArmed;
   @Nullable
   private Vec3 blastFirstHostilePos;
   @Nullable
   private Vec3 blastLastHostilePos;
   private Vec3 blastHorizontalDir = new Vec3(0.0, 0.0, -1.0);
   private double lizardRunRange;
   private double lizardMaxStep = 0.8;
   private boolean splitTongueTellSent;
   @Nullable
   private Vec3 lizardOrigin;
   @Nullable
   private Vec3 lizardTakeoffPos;
   @Nullable
   private Vec3 lizardLastSeenPos;
   @Nullable
   private Vec3 lizardCornerWaypoint;
   private final ArrayDeque<Vec3> lizardPreyTrail = new ArrayDeque<>();
   private Vec3 lizardObservedVel = Vec3.ZERO;
   private int lizardObservedEntityId = -1;
   @Nullable
   private Vec3 lizardLockedGoal;
   private Vec3 lizardLockedVel = Vec3.ZERO;
   private boolean lizardLocked;
   private boolean lizardWallStopped;
   private boolean lizardWallStopEmitted;
   private boolean lizardWallBlockedLeap;
   @Nullable
   private Vec3 lizardBurstOverride;
   private long lizardWarnStart = -1L;
   private int lizardWarnDuration;
   @Nullable
   private Vec3 lizardWarnPos;
   boolean lizardQuickScalesResolved;
   boolean lizardShedResolved;
   private static final boolean LIZARD_TRACE = Boolean.parseBoolean(System.getenv("CLOVER_QA_SEKKE_LIZARD_PVP"));
   private static final double[][] TERRAIN_DIRS = new double[][]{
      {0.0, 0.0, 0.0}, {0.0, -1.0, 0.0}, {1.0, 0.0, 0.0}, {-1.0, 0.0, 0.0}, {0.0, 0.0, 1.0}, {0.0, 0.0, -1.0}, {0.0, 1.0, 0.0}
   };

   SekkeCast(LivingEntity owner, CastStartPayload opening, Supplier<Vec3> aim, int end) {
      this.owner = owner;
      this.level = (ServerLevel)owner.level();
      this.opening = opening;
      this.page = CloverSekkeKit.page(opening.moveId());
      this.aim = aim;
      this.start = opening.startTick();
      this.end = end;
      this.castId = CloverSkills.castId(opening.startTick());
      SkillBuild snap = CloverSkills.ofCast(owner, this.castId);
      this.castBuild = snap.isEmpty() ? CloverSkills.of(owner) : snap;
      this.blastRange = this.page.move().equals("sekke_mana_blast") ? SekkeSkillRules.blastRange(this.page.range(), this.castBuild) : this.page.range();
      this.blastTargetCap = this.page.hit() != null && this.page.move().equals("sekke_mana_blast")
         ? SekkeSkillRules.blastTargetCap(this.page.hit().targetCap(), this.castBuild)
         : (this.page.hit() != null ? this.page.hit().targetCap() : 0);
      if (this.page.move().equals("sekke_poison_lizard") && this.page.tracking() != null) {
         double baseRange = this.page.tracking().range();
         this.lizardRunRange = SekkeSkillRules.lizardRange(baseRange, this.castBuild);
         this.lizardMaxStep = this.lizardRunRange > baseRange + 1.0E-8 ? 0.8 * (this.lizardRunRange / baseRange) : 0.8;
      }

      if (!(owner instanceof ServerPlayer)) {
         this.releaseAt = 0;
      }
   }

   int age() {
      return (int)(this.level.getGameTime() - this.start);
   }

   void emit(String event, int index, Vec3 pos, Vec3 vector, Entity target, List<Vec3> path) {
      CloverSekkeEventPayload message = new CloverSekkeEventPayload(
         this.owner.getId(), this.page.move(), this.start, event, target == null ? -1 : target.getId(), index, pos, vector, this.level.getGameTime(), path
      );
      this.outcomes.add(message);
      PacketDistributor.sendToPlayersTrackingEntityAndSelf(this.owner, message, new CustomPacketPayload[0]);
   }

   void emit(String event, int index, Vec3 pos, Vec3 vector, Entity target) {
      this.emit(event, index, pos, vector, target, List.of());
   }

   boolean enemy(LivingEntity other) {
      return other.isAlive() && !other.isSpectator() && !CloverLotusCombat.ally(this.owner, other) && Combat.canHarm(this.owner, other);
   }

   Vec3 looking(Vec3 origin) {
      Vec3 d = this.aim.get().subtract(origin);
      return d.lengthSqr() < 1.0E-8 ? this.owner.getLookAngle() : d.normalize();
   }

   static Vec3 horizontal(Vec3 vec, LivingEntity fallback) {
      Vec3 flat = vec.multiply(1.0, 0.0, 1.0);
      if (flat.lengthSqr() > 1.0E-8) {
         return flat.normalize();
      } else {
         double yaw = Math.toRadians(fallback.getYRot());
         return new Vec3(-Math.sin(yaw), 0.0, Math.cos(yaw));
      }
   }

   private Vec3 world(double[] local, Vec3 forward) {
      return this.owner.position().add(-forward.z * local[0] - forward.x * local[2], local[1], forward.x * local[0] - forward.z * local[2]);
   }

   private Vec3 palm(int age, Vec3 forward) {
      return this.world(CloverSekkePaths.sample(this.page.move(), -1, "hand", age, false), forward);
   }

   boolean loaded(Vec3 at) {
      return this.level.isLoaded(BlockPos.containing(at));
   }

   private boolean willGuard(LivingEntity target) {
      CombatState state = CombatState.peek(target);
      double dx = this.owner.getX() - target.getX();
      double dz = this.owner.getZ() - target.getZ();
      boolean shield = state != null && HitStun.shielded(target) && CombatRules.faces(target.getYHeadRot(), dx, dz, state.shieldArc);
      boolean front = CombatRules.faces(target.getYHeadRot(), dx, dz, CombatTable.get().guard().arc());
      boolean sword = false;
      if (front && target instanceof ServerPlayer sp) {
         DamageSource probe = new DamageSource(
            this.level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(Combat.MOVE), this.owner, this.owner
         );
         sword = CloverSwordGuard.canDefend(sp, probe);
      }

      return shield || sword || front && HitStun.guarding(target);
   }

   SekkeCast.Touch terrain(Vec3 a, Vec3 b, double radius) {
      Vec3 point = null;
      double closest = Double.POSITIVE_INFINITY;
      if (this.loaded(a) && this.loaded(b)) {
         int count = radius == 0.0 ? 1 : TERRAIN_DIRS.length;

         for (int i = 0; i < count; i++) {
            double ox = TERRAIN_DIRS[i][0] * radius;
            double oy = TERRAIN_DIRS[i][1] * radius;
            double oz = TERRAIN_DIRS[i][2] * radius;
            Vec3 off = i == 0 ? a : a.add(ox, oy, oz);
            Vec3 end = i == 0 ? b : b.add(ox, oy, oz);
            BlockHitResult hit = SpellClip.clip(this.level, off, end, this.owner);
            if (hit.getType() == Type.BLOCK) {
               double distance = off.distanceToSqr(hit.getLocation());
               if (distance < closest) {
                  closest = distance;
                  point = hit.getLocation();
               }
            }
         }

         return point == null ? null : new SekkeCast.Touch(null, point, closest);
      } else {
         return new SekkeCast.Touch(null, a, 0.0);
      }
   }

   List<SekkeCast.Touch> contacts(Vec3 a, Vec3 b, double radius) {
      List<SekkeCast.Touch> hits = new ArrayList<>();
      AABB segment = new AABB(a, b);
      ArrayList<Entity> candidates = new ArrayList<>(this.level.getEntitiesOfClass(LivingEntity.class, segment.inflate(radius + 0.05), this::enemy));
      if (this.owner instanceof ServerPlayer player) {
         candidates.addAll(QuestTargets.candidates(player, segment.inflate(QuestTargets.personalReach(radius))));
      }

      for (Entity e : candidates) {
         double reach = e instanceof DrillProp prop && QuestTargets.airborneDrill(prop) ? QuestTargets.personalReach(radius) : radius;
         AABB box = e.getBoundingBox().inflate(reach);
         Vec3 hit = box.contains(a) ? a : (Vec3)box.clip(a, b).orElse(null);
         if (hit != null && !(e instanceof DrillProp propx && !propx.visibleFrom(this.owner, a))) {
            hits.add(new SekkeCast.Touch(e, hit, a.distanceToSqr(hit)));
         }
      }

      hits.sort(Comparator.comparingDouble(SekkeCast.Touch::distance).thenComparingInt(t -> t.body.getId()));
      return hits;
   }

   SekkeCast.Touch first(Vec3 a, Vec3 b, double radius) {
      SekkeCast.Touch wall = this.terrain(a, b, radius);
      List<SekkeCast.Touch> hits = this.contacts(a, b, radius);
      return hits.isEmpty() || wall != null && !(hits.getFirst().distance < wall.distance) ? wall : hits.getFirst();
   }

   boolean strike(Entity entity, double base, Vec3 source, double knock) {
      return this.strikeDetailed(entity, base, 0.0, source, knock).unguarded();
   }

   private SekkeCast.StrikeOutcome strikeDetailed(Entity entity, double base, double flatBonus, Vec3 source, double knock) {
      if (entity instanceof DrillProp prop && this.owner instanceof ServerPlayer player) {
         boolean hit = QuestTargets.onSpellContact(player, prop);
         return new SekkeCast.StrikeOutcome(hit, hit, false);
      } else if (entity instanceof LivingEntity target) {
         if (!this.enemy(target)) {
            return SekkeCast.StrikeOutcome.MISS;
         } else {
            double scaledBase = base * CloverMagnaCombat.power(this.owner);
            double focusMult = 1.0;
            if (flatBonus != 0.0 && this.owner instanceof ServerPlayer player) {
               String element = RoadTrinkets.moveElement(this.page.move());
               if (!element.isEmpty()) {
                  focusMult = RoadTrinkets.elementMultiplier(RoadTrinkets.of(player), RoadTrinkets.wearer(player), element);
               }
            }

            double adjusted = Math.max(0.0, scaledBase + (focusMult > 1.0E-6 ? flatBonus / focusMult : flatBonus));
            if (adjusted <= 0.0) {
               return SekkeCast.StrikeOutcome.MISS;
            } else {
               float before = target.getHealth() + target.getAbsorptionAmount();
               long guardsBefore = CombatState.guardedBlows(target);
               boolean landed = Combat.strike(
                  this.owner, target, new Strike((float)adjusted, 0, 0.0, Strike.Kind.MOVE, 0.0, source), this.page.move(), this.start
               );
               boolean guarded = landed && CombatState.guardedBlows(target) > guardsBefore;
               boolean unguarded = landed && !guarded && target.getHealth() + target.getAbsorptionAmount() < before;
               if (unguarded && knock > 0.0 && !HitStun.armoured(target) && !CloverNoelleCombat.boss(target)) {
                  CloverMagnaCombat.push(target, target.position().subtract(source), knock, 5);
               }

               return new SekkeCast.StrikeOutcome(landed, unguarded, guarded);
            }
         }
      } else {
         return SekkeCast.StrikeOutcome.MISS;
      }
   }

   void tick() {
      int age = this.age();
      if (this.last != age) {
         this.last = age;
         if (!this.stopped) {
            String var2 = this.page.move();
            switch (var2) {
               case "sekke_mana_blast":
                  this.blast(age);
                  break;
               case "sekke_mana_whip":
                  this.whip(age);
                  break;
               case "sekke_poison_lizard":
                  this.lizard(age);
                  break;
               case "sekke_magnum_cannonball":
                  this.cannon(age);
                  break;
               case "sekke_shooting_star":
                  this.star(age);
                  break;
               default:
                  throw new IllegalStateException(this.page.move());
            }
         }

         for (SekkeVolley ball : List.copyOf(this.balls)) {
            if (ball.step()) {
               this.balls.remove(ball);
            }
         }
      }
   }

   private void blast(int age) {
      if (age == this.page.commit()) {
         Vec3 target = this.aim.get();
         this.blastHorizontalDir = horizontal(target.subtract(this.owner.position()), this.owner);
         this.from = this.world(CloverSekkePaths.sample(this.page.move(), 0, "palm", age, false), this.blastHorizontalDir);
         this.direction = target.subtract(this.from).normalize();
         this.emit("fire", 0, this.from, this.direction, null);
         long now = this.level.getGameTime();
         CloverSekkeCombat.armBrassSoles(this.owner, now, this.castBuild);
         CloverSekkeCombat.loadBronzeRetort(this.owner, this.castId, now);
         CloverSekkeCombat.tryStartBrassRecoil(this, this.blastHorizontalDir);
         if (this.owner instanceof ServerPlayer player && this.blastRange > this.page.range() + 1.0E-8) {
            SekkeCast.Touch wall = this.terrain(this.from, this.from.add(this.direction.scale(this.blastRange)), 0.0);
            double clipped = wall == null ? this.blastRange : Math.min(this.blastRange, wall.pos.subtract(this.owner.position()).horizontalDistance());
            float shotYaw = (float)Math.toDegrees(Math.atan2(-this.blastHorizontalDir.x, this.blastHorizontalDir.z));
            CloverSkills.cue(
               player,
               "true_bore_lane",
               player,
               new SkillCue(
                  14,
                  this.owner.position(),
                  shotYaw,
                  false,
                  Map.of(
                     "castId",
                     String.valueOf(this.castId),
                     "dirX",
                     String.valueOf(this.blastHorizontalDir.x),
                     "dirZ",
                     String.valueOf(this.blastHorizontalDir.z),
                     "baseRange",
                     String.valueOf(this.page.range()),
                     "range",
                     String.valueOf(clipped),
                     "sound",
                     "sekke_st_true_bore",
                     "soundGain",
                     "0.58",
                     "soundHeight",
                     "1.25",
                     "soundDelay",
                     "1"
                  )
               )
            );
         }
      }

      if (this.from != null && !this.blastDone && age > this.page.commit()) {
         double distance = SekkeSkillRules.blastTravel(this.blastRange, age - this.page.commit());
         double previous = SekkeSkillRules.blastTravel(this.blastRange, age - this.page.commit() - 1);
         Vec3 right = horizontal(this.direction, this.owner).yRot((float) (-Math.PI / 2));
         Vec3 up = this.direction.cross(right).normalize();
         double fan = SekkeSkillRules.blastFanScale(this.castBuild);
         double spread = 0.046 * fan;
         double needle = 0.1 * fan;
         Vec3 endpoint = null;
         List<SekkeCast.Touch> crossed = new ArrayList<>();

         for (int n = 0; n < 9; n++) {
            if (!this.blockedNeedles.contains(n)) {
               double angle = n * Math.PI / 4.0;
               Vec3 lane = n == 0
                  ? this.direction
                  : this.direction.add(right.scale(spread * Math.cos(angle))).add(up.scale(spread * Math.sin(angle))).normalize();
               Vec3 a = this.from.add(lane.scale(previous));
               Vec3 b = this.from.add(lane.scale(distance));
               SekkeCast.Touch wall = this.terrain(a, b, 0.0);
               Vec3 end = wall == null ? b : wall.pos;
               if (wall != null) {
                  this.blockedNeedles.add(n);
                  this.terrainBlockedNeedles.add(n);
                  if (n == 0 || this.terrainStopPos == null) {
                     this.terrainStopPos = wall.pos;
                  }
               }

               ClashContacts.Key key = new ClashContacts.Key(this.owner.getId(), this.page.move(), this.start, n);
               SpellCancel.Contact contact = SpellCancel.missile(
                  this.owner, key, a, end, needle, this.page.hit().damage() * CloverMagnaCombat.power(this.owner), distance - previous, !this.cutFired
               );
               if (contact != null) {
                  this.blockedNeedles.add(n);
                  if (!contact.reflected()) {
                     this.cutFired = true;
                  }

                  if (endpoint == null) {
                     endpoint = contact.at();
                  }

                  for (SekkeCast.Touch hit : this.contacts(a, contact.at(), needle)) {
                     if (hit.body() != contact.holder()) {
                        double along = (hit.pos().x - this.from.x) * this.blastHorizontalDir.x + (hit.pos().z - this.from.z) * this.blastHorizontalDir.z;
                        crossed.add(new SekkeCast.Touch(hit.body(), hit.pos(), along));
                     }
                  }
               } else {
                  if (endpoint == null || this.from.distanceToSqr(end) > this.from.distanceToSqr(endpoint)) {
                     endpoint = end;
                  }

                  for (SekkeCast.Touch hitx : this.contacts(a, end, needle)) {
                     double along = (hitx.pos.x - this.from.x) * this.blastHorizontalDir.x + (hitx.pos.z - this.from.z) * this.blastHorizontalDir.z;
                     crossed.add(new SekkeCast.Touch(hitx.body, hitx.pos, along));
                  }
               }
            }
         }

         crossed.sort(
            (ax, bx) -> Math.abs(ax.distance - bx.distance) <= 1.0E-6
               ? Integer.compare(ax.body.getId(), bx.body.getId())
               : Double.compare(ax.distance, bx.distance)
         );
         long now = this.level.getGameTime();
         float shotYaw = (float)Math.toDegrees(Math.atan2(-this.blastHorizontalDir.x, this.blastHorizontalDir.z));

         for (SekkeCast.Touch hitx : crossed) {
            if (this.tested.add(hitx.body.getId())) {
               boolean hitLanded;
               if (hitx.body instanceof LivingEntity living && this.enemy(living)) {
                  int hitOrder = this.blastHostileHits;
                  double palmDist = SekkeSkillRules.flatDistance(living.getX(), living.getZ(), this.from.x, this.from.z);
                  boolean expectedGuard = this.willGuard(living);
                  boolean nickPrimed = CloverSekkeCombat.isNickPrimed(living, this.owner, now);
                  SekkeSkillRules.BlastHitResult skillRes = SekkeSkillRules.evaluateStreamingBlastHit(
                     this.castBuild,
                     this.page.hit().targetCap(),
                     hitOrder,
                     palmDist,
                     expectedGuard,
                     nickPrimed,
                     this.blastFirstUnguardedPaid,
                     this.blastCuffArmed,
                     CloverSekkeCombat.retortLoadedFor(this.owner, this.castId)
                  );
                  SekkeCast.StrikeOutcome outcome = this.strikeDetailed(living, this.page.hit().damage(), skillRes.flatBonus(), this.from, 0.0);
                  hitLanded = outcome.landed();
                  if (hitLanded) {
                     this.struck.add(hitx.body.getId());
                     this.blastHostileHits++;
                     if (this.blastFirstHostilePos == null) {
                        this.blastFirstHostilePos = living.position();
                     }

                     this.blastLastHostilePos = living.position();
                     if (!outcome.guarded() && skillRes.firstUnguardedPaid()) {
                        this.blastFirstUnguardedPaid = true;
                     }

                     if (skillRes.consumedNick()) {
                        CloverSekkeCombat.consumeNick(living, this.owner);
                     }

                     if (skillRes.paidRetort()) {
                        CloverSekkeCombat.payBronzeRetort(this.owner, this.castId);
                     }

                     if (!living.isAlive()) {
                        CloverSekkeCombat.onBlastKill(this, living);
                     }

                     if (!outcome.guarded() && !this.blastCuffArmed && SekkeSkillRules.has(this.castBuild, "sekke_turned_cuff", "turned_cuff")) {
                        this.blastCuffArmed = true;
                        int win = SekkeSkillRules.wholeParam(this.castBuild, "sekke_turned_cuff", "turned_cuff", "window_ticks", 60);
                        double red = SekkeSkillRules.param(this.castBuild, "sekke_turned_cuff", "turned_cuff", "reduce_hp", 1.0);
                        CloverSekkeCombat.armTurnedCuff(this.owner, now, win, red);
                     }

                     if (this.owner instanceof ServerPlayer player) {
                        for (String tag : skillRes.tags()) {
                           if (!outcome.guarded() || !"hairline_point".equals(tag)) {
                              String sound = switch (tag) {
                                 case "needle_eye", "hairline_point", "bronze_retort" -> "sekke_st_needle_ping";
                                 case "split_hem", "three_rivets" -> "sekke_st_rivet_snap";
                                 case "nick_the_scales" -> "sekke_st_nick_snip";
                                 default -> "";
                              };

                              String gain = switch (tag) {
                                 case "needle_eye", "hairline_point", "bronze_retort" -> "0.62";
                                 case "split_hem", "three_rivets" -> "0.64";
                                 case "nick_the_scales" -> "0.66";
                                 default -> "0";
                              };
                              CloverSkills.cue(
                                 player,
                                 tag,
                                 living,
                                 new SkillCue(
                                    10,
                                    living.position(),
                                    shotYaw,
                                    false,
                                    Map.of(
                                       "fixed",
                                       "true",
                                       "fixedYaw",
                                       "true",
                                       "castId",
                                       String.valueOf(this.castId),
                                       "dirX",
                                       String.valueOf(this.blastHorizontalDir.x),
                                       "dirZ",
                                       String.valueOf(this.blastHorizontalDir.z),
                                       "sound",
                                       sound,
                                       "soundGain",
                                       gain,
                                       "soundHeight",
                                       "1.2"
                                    )
                                 )
                              );
                           }
                        }
                     }
                  }
               } else {
                  hitLanded = this.strike(hitx.body, this.page.hit().damage(), this.from, 0.0);
                  if (hitLanded) {
                     this.struck.add(hitx.body.getId());
                  }
               }

               if (hitLanded) {
                  this.emit("hit", this.struck.size() - 1, hitx.pos, this.direction, hitx.body);
                  if (this.blastHostileHits >= this.blastTargetCap || this.blastHostileHits == 0 && this.struck.size() >= this.blastTargetCap) {
                     if (this.owner instanceof ServerPlayer player
                        && SekkeSkillRules.hairlineStopped(this.castBuild, this.page.hit().targetCap(), this.blastHostileHits)
                        && this.blastFirstHostilePos != null
                        && hitx.body instanceof LivingEntity lastBody) {
                        CloverSkills.cue(
                           player,
                           "hairline_stop",
                           lastBody,
                           new SkillCue(
                              10,
                              lastBody.position(),
                              shotYaw,
                              false,
                              Map.of(
                                 "fixed",
                                 "true",
                                 "fixedYaw",
                                 "true",
                                 "castId",
                                 String.valueOf(this.castId),
                                 "fromX",
                                 String.valueOf(this.blastFirstHostilePos.x),
                                 "fromY",
                                 String.valueOf(this.blastFirstHostilePos.y),
                                 "fromZ",
                                 String.valueOf(this.blastFirstHostilePos.z),
                                 "dirX",
                                 String.valueOf(this.blastHorizontalDir.x),
                                 "dirZ",
                                 String.valueOf(this.blastHorizontalDir.z)
                              )
                           )
                        );
                     }

                     this.finishBlast(hitx.pos, false);
                     return;
                  }
               }
            }
         }

         if (this.blockedNeedles.size() == 9 || distance >= this.blastRange) {
            boolean coverStopped = this.terrainBlockedNeedles.contains(0) || this.terrainBlockedNeedles.size() == 9;
            Vec3 endPos = coverStopped && this.terrainStopPos != null
               ? this.terrainStopPos
               : (endpoint != null ? endpoint : this.from.add(this.direction.scale(this.blastRange)));
            this.finishBlast(endPos, coverStopped);
         }
      }
   }

   private void finishBlast(Vec3 endpoint, boolean coverStopped) {
      this.blastDone = true;
      if (this.owner instanceof ServerPlayer player) {
         double threadRefund = SekkeSkillRules.blastCompleteRefund(this.castBuild, this.blastHostileHits);
         if (threadRefund > 0.0) {
            CloverSekkeCombat.refundMana(player, threadRefund, "thread_the_gap", this.blastLastHostilePos != null ? this.blastLastHostilePos : endpoint);
         }
      }

      if (this.struck.isEmpty()) {
         this.emit("ground", 0, endpoint, this.direction, null);
      }

      this.emit("flight_end", 0, endpoint, this.direction, null);
   }

   private void whip(int age) {
      for (int i = 0; i < this.page.lashes().size(); i++) {
         CloverSekkeKit.Lash lash = this.page.lashes().get(i);
         if (age == lash.windup()) {
            Vec3 aimPoint = this.aim.get();
            this.heading = horizontal(aimPoint.subtract(this.owner.position()), this.owner);
            this.from = this.palm(age, this.heading);
            this.direction = aimPoint.subtract(this.from).normalize();
            if (this.direction.lengthSqr() < 1.0E-8) {
               this.direction = this.owner.getLookAngle();
            }

            this.tip = aimPoint;
            DrillProp face = this.owner instanceof ServerPlayer player ? QuestTargets.practiceTarget(player, aimPoint) : null;
            this.lashAimedAtFace = face != null;
            this.emit("lash", i, this.tip, this.direction, face);
         }

         if (age == lash.contact() && this.tip != null) {
            this.struck.clear();
            AABB reach = this.owner.getBoundingBox().inflate(this.page.range() + 1.5);
            ArrayList<Entity> near = new ArrayList<>(this.level.getEntitiesOfClass(LivingEntity.class, reach, this::enemy));
            if (this.owner instanceof ServerPlayer player) {
               near.addAll(QuestTargets.candidates(player, reach));
            }

            if (!near.isEmpty()) {
               for (double sample = age - 1; sample <= age + 0.5; sample += 0.5) {
                  this.lashContact(i, lash, sample, near);
               }
            }
         }
      }
   }

   private void lashContact(int index, CloverSekkeKit.Lash lash, double sample, List<Entity> near) {
      double[] bakedHand = CloverSekkePaths.sample(this.page.move(), -1, "hand", sample, false);
      double[] bakedTarget = this.lashAimedAtFace
         ? CloverSekkePaths.whipFaceAnchor(index)
         : CloverSekkePaths.sample(this.page.move(), -1, "target", 37.0, false);
      Vec3 hand = this.world(bakedHand, this.heading);
      Vec3 previous = hand;
      double[] origin = new double[]{hand.x, hand.y, hand.z};
      double[] target = new double[]{this.tip.x, this.tip.y, this.tip.z};

      for (int k = 1; k <= 32; k++) {
         double[] raw = CloverSekkePaths.sample(this.page.move(), -1, "line" + k, sample, false);
         if (raw == null) {
            return;
         }

         double[] xyz = CloverSekkePaths.retarget(raw, bakedHand, bakedTarget, origin, target, false, this.page.range());
         Vec3 next = new Vec3(xyz[0], xyz[1], xyz[2]);
         SekkeCast.Touch wall = this.terrain(previous, next, 0.0);
         Vec3 end = wall == null ? next : wall.pos;

         for (Entity e : near) {
            if (!this.struck.contains(e.getId())) {
               AABB box = e.getBoundingBox().inflate(0.14);
               Vec3 touch = box.contains(previous) ? previous : (Vec3)box.clip(previous, end).orElse(null);
               if (touch != null
                  && !(touch.distanceToSqr(hand) > this.page.range() * this.page.range())
                  && !(e instanceof DrillProp prop && !prop.visibleFrom(this.owner, previous))) {
                  this.struck.add(e.getId());
                  if (index == this.page.lashes().size() - 1) {
                     HitFeelKey.lastContact(this.owner);
                  }

                  this.strike(e, lash.damage(), hand, lash.knock());
                  this.emit("hit", index, touch, next.subtract(previous).normalize(), e);
               }
            }
         }

         if (wall != null) {
            return;
         }

         previous = next;
      }
   }

   private void lizard(int age) {
      if (!this.lizardDone) {
         CloverSekkeKit.Tracking tracking = this.page.tracking();
         double activeRange = this.lizardRunRange > 0.0 ? this.lizardRunRange : tracking.range();
         boolean splitTongue = activeRange > tracking.range() + 1.0E-8;
         if (age == this.page.commit()) {
            this.lizardOrigin = this.owner.position();
            Vec3 requested = this.aim.get();
            Vec3 forward = horizontal(requested.subtract(this.lizardOrigin), this.owner);
            this.from = this.world(CloverSekkePaths.sample(this.page.move(), 0, "lizard", age, false), forward);
            double distance = Math.min(activeRange, requested.subtract(this.lizardOrigin).horizontalDistance());
            this.lizardGoal = this.lizardOrigin.add(forward.scale(distance));
            this.prey = this.acquireLizardPrey(requested, activeRange);
            this.updateLizardObservedVel();
            if (this.prey instanceof LivingEntity body && this.enemy(body)) {
               this.lizardLastSeenPos = body.position();
            } else if (this.prey instanceof DrillProp prop && prop.isPickable()) {
               this.lizardLastSeenPos = prop.position();
            }

            Vec3 authoredTakeoff = this.world(CloverSekkePaths.sample(this.page.move(), 0, "lizard", 28.0, false), forward);
            double authoredDrop = authoredTakeoff.subtract(this.lizardOrigin).horizontalDistance();
            double preyDist = this.prey != null ? this.prey.position().subtract(this.lizardOrigin).horizontalDistance() : Double.POSITIVE_INFINITY;
            double hopDist = SekkeLizardTrack.hopDropDistance(authoredDrop, preyDist);
            List<Vec3> landings = new ArrayList<>();
            if (hopDist >= authoredDrop - 1.0E-4) {
               landings.add(authoredTakeoff);
            }

            for (double d : new double[]{hopDist, Math.max(0.35, hopDist * 0.6), 0.35}) {
               landings.add(new Vec3(this.lizardOrigin.x + forward.x * d, this.lizardOrigin.y, this.lizardOrigin.z + forward.z * d));
            }

            List<Vec3> points = null;

            for (Vec3 landing : landings) {
               points = this.lizardHop(age, landing);
               if (points != null) {
                  break;
               }
            }

            boolean reachedGround = points != null;
            if (points == null) {
               points = new ArrayList<>(List.of(this.from));
            }

            if (reachedGround) {
               Vec3 groundStart = points.getLast();
               Vec3 goalAt = this.lizardTargetPos();
               Vec3 startDir = horizontal(goalAt.subtract(groundStart), this.owner);
               this.lizardState = new SekkeLizardTrack.State(groundStart, startDir);
               this.appendGroundedPrediction(points, this.lizardState, goalAt, 28, tracking, activeRange);
            } else {
               this.lizardState = null;
            }

            this.familiar = List.copyOf(points);
            this.familiarStart = age;
            this.emit("release", 0, this.from, forward, this.prey, this.familiar);
            if (LIZARD_TRACE) {
               this.trace(
                  age,
                  "commit requested="
                     + fmt(requested)
                     + " prey="
                     + (this.prey == null ? "none" : fmt(this.prey.position()))
                     + " ground="
                     + reachedGround
                     + " path="
                     + this.familiar.stream().map(SekkeCast::fmt).toList()
               );
            }

            if (splitTongue && this.owner instanceof ServerPlayer player) {
               Vec3 scurryAt = this.prey != null ? this.prey.position() : this.lizardGoal;
               CloverSkills.cue(
                  player,
                  "split_tongue_scurry",
                  (Entity)(this.prey != null ? this.prey : player),
                  new SkillCue(
                     16,
                     scurryAt,
                     0.0F,
                     false,
                     Map.of(
                        "castId",
                        String.valueOf(this.castId),
                        "sound",
                        "sekke_st_lizard_scurry",
                        "soundGain",
                        "0.56",
                        "soundHeight",
                        "0.15",
                        "soundDelay",
                        "10"
                     )
                  )
               );
            }
         } else if (!this.familiar.isEmpty() && age > this.page.commit()) {
            if (age < 28) {
               this.updateLizardObservedVel();
               if (age - this.familiarStart >= this.familiar.size()) {
                  this.fizzleLizard(this.familiar.getLast());
               }
            } else {
               int lockAge = this.page.leap() - tracking.freezeTicks();
               if (age < this.page.leap()) {
                  if (this.lizardState == null) {
                     this.fizzleLizard(this.familiar.getLast());
                  } else {
                     this.refreshLizardPrey();
                     this.updateLizardObservedVel();
                     boolean seesPrey = false;
                     if (this.prey instanceof LivingEntity body && this.enemy(body)) {
                        seesPrey = this.lizardSees(this.lizardState.pos(), body);
                        if (seesPrey) {
                           this.lizardLastSeenPos = body.position();
                           this.lizardCornerWaypoint = null;
                        } else if (this.lizardLastSeenPos != null && this.lizardCornerWaypoint == null) {
                           Vec3 away = SekkeLizardTrack.flatUnit(this.lizardLastSeenPos.subtract(this.lizardState.pos()), this.lizardState.dir());
                           this.lizardCornerWaypoint = this.lizardLastSeenPos.add(away.scale(0.55));
                        }
                     } else if (this.prey instanceof DrillProp prop && prop.isPickable()) {
                        this.lizardLastSeenPos = prop.position();
                        this.lizardCornerWaypoint = null;
                        seesPrey = true;
                     }

                     if (age == lockAge && !this.lizardLocked) {
                        this.lizardLocked = true;
                        if (this.prey instanceof LivingEntity bodyx
                           && this.enemy(bodyx)
                           && (seesPrey || SekkeLizardTrack.flatDist(this.lizardState.pos(), bodyx.position()) <= 4.1)) {
                           this.lizardLockedGoal = bodyx.position().add(0.0, bodyx.getBbHeight() * 2.0 / 3.0, 0.0);
                           this.lizardLockedVel = this.lizardObservedVel;
                        } else if (this.prey instanceof DrillProp prop && prop.isPickable() && prop.visibleFrom(this.owner)) {
                           this.lizardLockedGoal = prop.getBoundingBox().getCenter();
                           this.lizardLockedVel = Vec3.ZERO;
                        } else if (this.lizardLastSeenPos != null) {
                           this.lizardLockedGoal = this.lizardLastSeenPos.add(0.0, 1.2, 0.0);
                           this.lizardLockedVel = Vec3.ZERO;
                        } else {
                           this.lizardLockedGoal = this.lizardGoal.add(0.0, 1.2, 0.0);
                           this.lizardLockedVel = Vec3.ZERO;
                        }
                     }

                     Vec3 chasePos = this.lizardGoal;
                     if (this.lizardLocked && this.lizardLockedGoal != null) {
                        chasePos = new Vec3(this.lizardLockedGoal.x, this.lizardState.pos().y, this.lizardLockedGoal.z);
                     } else if (this.prey != null) {
                        if (seesPrey) {
                           chasePos = this.lizardTargetPos();
                        } else if (this.lizardCornerWaypoint != null && SekkeLizardTrack.flatDist(this.lizardState.pos(), this.lizardCornerWaypoint) > 0.75) {
                           chasePos = this.lizardCornerWaypoint;
                        } else {
                           chasePos = this.lizardTargetPos();
                        }
                     }

                     Vec3 origin = this.lizardOrigin != null ? this.lizardOrigin : this.owner.position();
                     Vec3 prevPos = this.lizardState.pos();
                     Vec3 nextPos = prevPos;
                     if (!this.lizardWallStopped) {
                        SekkeLizardTrack.StepResult stepped = SekkeLizardTrack.stepWithTerrain(
                           this.lizardState, chasePos, age, this.page.leap(), tracking, this.lizardMaxStep, origin, activeRange, this::probeLizardGround
                        );
                        if (stepped.blocked()) {
                           this.lizardWallStopped = true;
                        } else {
                           nextPos = stepped.pos();
                           this.lizardState = new SekkeLizardTrack.State(nextPos, stepped.dir());
                        }
                     }

                     SekkeLizardTrack.State predictedEnd = null;
                     if (this.lizardWallStopped) {
                        if (!this.lizardWallStopEmitted) {
                           this.lizardWallStopEmitted = true;
                           this.familiar = List.of(prevPos, prevPos);
                           this.familiarStart = age;
                           this.emit("steer", age, prevPos, this.lizardState.dir(), this.prey, this.familiar);
                        }

                        predictedEnd = this.lizardState;
                     } else {
                        int expectedIdx = age + 1 - this.familiarStart;
                        boolean drifted = expectedIdx < 0
                           || expectedIdx >= this.familiar.size()
                           || this.familiar.get(expectedIdx).distanceToSqr(nextPos) > 0.0064;
                        if (drifted) {
                           ArrayList<Vec3> replan = new ArrayList<>();
                           replan.add(prevPos);
                           replan.add(nextPos);
                           predictedEnd = this.appendGroundedPrediction(replan, this.lizardState, chasePos, age + 1, tracking, activeRange);
                           this.familiar = List.copyOf(replan);
                           this.familiarStart = age;
                           this.emit("steer", age, prevPos, this.lizardState.dir(), this.prey, this.familiar);
                        }
                     }

                     int leadWindow = Math.max(1, this.page.impact() - lockAge);
                     int leapSpan = Math.max(1, this.page.impact() - this.page.leap());
                     if (age == lockAge) {
                        SekkeLizardTrack.State endState = predictedEnd;
                        if (predictedEnd == null) {
                           ArrayList<Vec3> predOut = new ArrayList<>();
                           predOut.add(nextPos);
                           endState = SekkeLizardTrack.predictWithTerrain(
                              predOut,
                              this.lizardState,
                              chasePos,
                              age + 1,
                              this.page.leap(),
                              tracking,
                              this.lizardMaxStep,
                              origin,
                              activeRange,
                              this::probeLizardGround
                           );
                        }

                        Vec3 rawTip = SekkeLizardTrack.computeLeapTip(
                           endState.pos(),
                           endState.dir(),
                           this.lizardLockedGoal != null ? this.lizardLockedGoal : this.lizardGoal.add(0.0, 1.2, 0.0),
                           this.lizardLockedVel,
                           leadWindow
                        );
                        SekkeLizardTrack.LeapClip clipped = SekkeLizardTrack.clipLeapAgainstTerrain(
                           endState.pos(), rawTip, leapSpan, (a, b, r) -> this.terrain(a, b, r) != null
                        );
                        this.tip = clipped.tip();
                        this.lizardWallBlockedLeap = clipped.wallBlocked();
                        if (clipped.wallBlocked()) {
                           this.lizardBurstOverride = clipped.tip();
                        }

                        this.publishLizardWarning(age, this.snapBurstGround(this.tip), true);
                     } else if (!this.lizardLocked) {
                        SekkeLizardTrack.State endStatex = predictedEnd;
                        if (predictedEnd == null) {
                           ArrayList<Vec3> predOut = new ArrayList<>();
                           predOut.add(nextPos);
                           endStatex = SekkeLizardTrack.predictWithTerrain(
                              predOut,
                              this.lizardState,
                              chasePos,
                              age + 1,
                              this.page.leap(),
                              tracking,
                              this.lizardMaxStep,
                              origin,
                              activeRange,
                              this::probeLizardGround
                           );
                        }

                        Vec3 chestGoal = this.lizardTargetChest();
                        Vec3 rawPredTip = SekkeLizardTrack.computeLeapTip(endStatex.pos(), endStatex.dir(), chestGoal, this.lizardObservedVel, leadWindow);
                        SekkeLizardTrack.LeapClip predClip = SekkeLizardTrack.clipLeapAgainstTerrain(
                           endStatex.pos(), rawPredTip, leapSpan, (a, b, r) -> this.terrain(a, b, r) != null
                        );
                        this.publishLizardWarning(age, this.snapBurstGround(predClip.tip()), false);
                     }

                     if (LIZARD_TRACE) {
                        this.trace(
                           age,
                           "run pos="
                              + fmt(this.lizardState.pos())
                              + " chase="
                              + fmt(chasePos)
                              + " prey="
                              + (this.prey == null ? "none" : fmt(this.prey.position()))
                              + " sees="
                              + seesPrey
                              + " wall="
                              + this.lizardWallStopped
                              + " vel="
                              + fmt(this.lizardObservedVel)
                              + " warn="
                              + (this.lizardWarnPos == null ? "none" : fmt(this.lizardWarnPos))
                              + (age == lockAge ? " LOCK tip=" + fmt(this.tip) + " leapBlocked=" + this.lizardWallBlockedLeap : "")
                        );
                     }

                     if (splitTongue && !this.splitTongueTellSent && age >= this.page.impact() - 7 && this.owner instanceof ServerPlayer player) {
                        this.splitTongueTellSent = true;
                        Vec3 predictedTakeoff = predictedEnd != null ? predictedEnd.pos() : (this.familiar.isEmpty() ? nextPos : this.familiar.getLast());
                        CloverSkills.cue(
                           player, "split_tongue_takeoff", null, new SkillCue(7, predictedTakeoff, 0.0F, false, Map.of("castId", String.valueOf(this.castId)))
                        );
                     }
                  }
               } else {
                  if (age == this.page.leap()) {
                     if (this.lizardState == null) {
                        this.fizzleLizard(this.familiar.getLast());
                        return;
                     }

                     this.from = this.lizardState.pos();
                     this.lizardTakeoffPos = this.from;
                     if (this.tip == null) {
                        Vec3 goal = this.lizardLockedGoal != null ? this.lizardLockedGoal : this.lizardTargetChest();
                        int leadWindowx = Math.max(1, this.page.impact() - lockAge);
                        int leapSpanx = Math.max(1, this.page.impact() - this.page.leap());
                        Vec3 rawTip = SekkeLizardTrack.computeLeapTip(this.from, this.lizardState.dir(), goal, this.lizardLockedVel, leadWindowx);
                        SekkeLizardTrack.LeapClip clipped = SekkeLizardTrack.clipLeapAgainstTerrain(
                           this.from, rawTip, leapSpanx, (a, b, r) -> this.terrain(a, b, r) != null
                        );
                        this.tip = clipped.tip();
                        this.lizardWallBlockedLeap = clipped.wallBlocked();
                        if (clipped.wallBlocked()) {
                           this.lizardBurstOverride = clipped.tip();
                        }
                     }

                     Vec3 delta = this.tip.subtract(this.from);
                     this.direction = delta.lengthSqr() > 1.0E-8 ? delta.normalize() : this.lizardState.dir();
                     this.point = this.from;
                     List<Vec3> leap = new ArrayList<>();

                     for (int t = this.page.leap(); t <= this.page.impact(); t++) {
                        double u = (double)(t - this.page.leap()) / (this.page.impact() - this.page.leap());
                        leap.add(SekkeLizardTrack.leapArc(this.from, this.tip, u));
                     }

                     this.emit("leap", 0, this.from, this.direction, this.prey, List.copyOf(leap));
                     if (LIZARD_TRACE) {
                        this.trace(
                           age,
                           "leap from="
                              + fmt(this.from)
                              + " tip="
                              + fmt(this.tip)
                              + " blocked="
                              + this.lizardWallBlockedLeap
                              + " prey="
                              + (this.prey == null ? "none" : fmt(this.prey.position()))
                        );
                     }
                  } else if (age > this.page.leap() && this.tip != null) {
                     double u = Math.min(1.0, (double)(age - this.page.leap()) / (this.page.impact() - this.page.leap()));
                     Vec3 next = SekkeLizardTrack.leapArc(this.from, this.tip, u);
                     if (!this.lizardWallBlockedLeap) {
                        Vec3 segA = this.point.add(0.0, 0.18, 0.0);
                        Vec3 segB = next.add(0.0, 0.18, 0.0);
                        if (this.terrain(segA, segB, 0.12) != null) {
                           this.lizardWallBlockedLeap = true;
                           this.lizardBurstOverride = this.point;
                           if (LIZARD_TRACE) {
                              this.trace(age, "flight blocked at=" + fmt(this.point));
                           }
                        }
                     }

                     this.point = next;
                     if (u >= 1.0) {
                        this.finishLizardBurst(this.lizardBurstOverride != null ? this.lizardBurstOverride : next, null);
                     }
                  }
               }
            }
         }
      }
   }

   private void trace(int age, String msg) {
      BlockClover.LOGGER.info("[LizardTrace] t{} {}", age, msg);
   }

   private static String fmt(@Nullable Vec3 v) {
      return v == null ? "null" : String.format(Locale.ROOT, "(%.2f,%.2f,%.2f)", v.x, v.y, v.z);
   }

   @Nullable
   private List<Vec3> lizardHop(int age, Vec3 landing) {
      Vec3 floor = this.probeLizardGround(this.lizardOrigin, landing.x, landing.z);
      if (floor == null) {
         Vec3 fallback = this.loaded(landing) ? LotusCart.ground(this.level, landing.add(0.0, 1.15, 0.0), 2.85, 0.14, 0.24) : null;
         if (fallback == null) {
            return null;
         }

         floor = fallback.add(0.0, 0.02, 0.0);
      }

      ArrayList<Vec3> points = new ArrayList<>();
      points.add(this.from);

      for (int t = age + 1; t <= 28; t++) {
         double hop = (double)(t - age) / (28 - age);
         Vec3 p = t == 28
            ? floor
            : new Vec3(
               this.from.x + (floor.x - this.from.x) * hop,
               this.from.y + (floor.y - this.from.y) * hop * hop + 0.48 * hop * (1.0 - hop),
               this.from.z + (floor.z - this.from.z) * hop
            );
         if (this.terrain(points.getLast().add(0.0, 0.14, 0.0), p.add(0.0, 0.14, 0.0), 0.04) != null) {
            return null;
         }

         points.add(p);
      }

      return points;
   }

   private void updateLizardObservedVel() {
      if (this.prey instanceof LivingEntity body && this.enemy(body)) {
         Vec3 cur = body.position();
         if (this.lizardObservedEntityId != body.getId()) {
            this.lizardObservedEntityId = body.getId();
            this.lizardPreyTrail.clear();
         }

         this.lizardPreyTrail.addLast(cur);
         if (this.lizardPreyTrail.size() > 4) {
            this.lizardPreyTrail.removeFirst();
         }

         this.lizardObservedVel = SekkeLizardTrack.observedVel(this.lizardPreyTrail.getFirst(), cur, this.lizardPreyTrail.size() - 1);
      } else {
         this.lizardObservedEntityId = -1;
         this.lizardPreyTrail.clear();
         this.lizardObservedVel = Vec3.ZERO;
      }
   }

   @Nullable
   private Vec3 probeLizardGround(Vec3 fromPos, double cx, double cz) {
      Vec3 top = new Vec3(cx, fromPos.y + 1.15, cz);
      Vec3 floor = LotusCart.ground(this.level, top, 2.85, 0.14, 0.24);
      if (floor == null) {
         floor = LotusCart.ground(this.level, top, 2.85, 0.08, 0.24);
         if (floor == null || this.level.getBlockCollisions(null, new AABB(floor.add(-0.14, 1.051, -0.14), floor.add(0.14, 1.29, 0.14))).iterator().hasNext()) {
            return null;
         }
      }

      double dy = floor.y - fromPos.y;
      if (dy > 1.05 || dy < -1.65) {
         return null;
      } else if (dy > 0.05 && this.terrain(fromPos.add(0.0, 0.14, 0.0), new Vec3(fromPos.x, floor.y + 0.3, fromPos.z), 0.06) != null) {
         return null;
      } else {
         double clearY = Math.max(fromPos.y, floor.y) + 0.14;
         return this.terrain(new Vec3(fromPos.x, clearY, fromPos.z), new Vec3(cx, clearY, cz), 0.06) != null ? null : floor.add(0.0, 0.02, 0.0);
      }
   }

   private boolean lizardSees(Vec3 lizardPos, LivingEntity target) {
      Vec3 fromEye = lizardPos.add(0.0, 0.35, 0.0);
      Vec3 targetCenter = target.getBoundingBox().getCenter();
      double maxDist = (this.lizardRunRange > 0.0 ? this.lizardRunRange : this.page.tracking().range()) + 8.0;
      if (fromEye.distanceToSqr(targetCenter) > maxDist * maxDist) {
         return false;
      } else {
         return this.loaded(fromEye) && this.loaded(targetCenter) ? SpellClip.clear(this.level, fromEye, targetCenter, this.owner) : false;
      }
   }

   private Vec3 snapBurstGround(Vec3 pos) {
      if (!this.loaded(pos)) {
         return pos;
      } else {
         BlockHitResult ground = SpellClip.ground(this.level, pos.add(0.0, 0.35, 0.0), pos.subtract(0.0, 4.0, 0.0));
         return ground.getType() == Type.BLOCK ? ground.getLocation() : pos;
      }
   }

   boolean ownsLizardWarning(long startTick) {
      return this.lizardWarnStart >= 0L && this.lizardWarnStart == startTick;
   }

   private void fizzleLizard(Vec3 at) {
      if (LIZARD_TRACE) {
         this.trace(this.age(), "fizzle at=" + fmt(at));
      }

      this.lizardDone = true;
      this.clearLizardWarning();
      this.emit("ground", 0, at, this.direction == null ? Vec3.ZERO : this.direction, null);
   }

   private void publishLizardWarning(int age, Vec3 groundPos, boolean forceLock) {
      TellShape shape = TellShape.circle(groundPos, 1.45);
      if (this.lizardWarnStart < 0L) {
         int duration = Math.max(1, this.page.impact() - age);
         this.lizardWarnStart = this.level.getGameTime();
         this.lizardWarnDuration = duration;
         this.lizardWarnPos = groundPos;
         Tells.show(this.owner, shape, duration, this.page.move());
      } else {
         TellPayload active = Tells.active(this.owner);
         if (active != null && active.startTick() == this.lizardWarnStart) {
            TellShape shown;
            if (forceLock) {
               shown = Tells.lock(this.owner, shape, this.lizardWarnStart);
               if (shown != shape) {
                  this.tip = shown.origin();
                  if (this.lizardBurstOverride != null) {
                     this.lizardBurstOverride = this.tip;
                  }
               }
            } else {
               long lockTick = this.level.getGameTime() - age + this.page.leap() - this.page.tracking().freezeTicks();
               shown = Tells.follow(this.owner, shape, this.lizardWarnStart, this.lizardWarnDuration, lockTick);
            }

            this.lizardWarnPos = shown.origin();
         }
      }
   }

   void clearLizardWarning() {
      if (this.lizardWarnStart >= 0L) {
         TellPayload active = Tells.active(this.owner);
         if (active != null && active.startTick() == this.lizardWarnStart) {
            Tells.drop(this.owner);
         }

         this.lizardWarnStart = -1L;
      }
   }

   private Entity acquireLizardPrey(Vec3 requested, double maxRange) {
      AABB search = new AABB(this.owner.position(), this.lizardGoal).inflate(2.4);
      double acquireSq = 5.76;
      double corridorSq = 4.0;
      Entity chosen = this.level
         .getEntitiesOfClass(LivingEntity.class, search, this::enemy)
         .stream()
         .filter(
            e -> e.position().subtract(this.owner.position()).horizontalDistance() <= maxRange + e.getBbWidth() * 0.5
               && SpellClip.sees(this.owner, e)
               && (
                  e.getBoundingBox().getCenter().distanceToSqr(requested) <= acquireSq
                     || SekkeLizardTrack.horizontalSegmentDistSq(e.position(), this.owner.position(), this.lizardGoal) <= corridorSq
               )
         )
         .min(
            Comparator.comparingDouble(
               e -> Math.min(
                  e.getBoundingBox().getCenter().distanceToSqr(requested),
                  SekkeLizardTrack.horizontalSegmentDistSq(e.position(), this.owner.position(), this.lizardGoal)
               )
            )
         )
         .orElse(null);
      if (this.owner instanceof ServerPlayer player) {
         DrillProp face = QuestTargets.candidates(player, search)
            .stream()
            .filter(prop -> prop.visibleFrom(this.owner) && prop.getBoundingBox().getCenter().subtract(this.owner.position()).horizontalDistance() <= maxRange)
            .min(Comparator.comparingDouble(prop -> prop.getBoundingBox().distanceToSqr(requested)))
            .orElse(null);
         if (face != null && (chosen == null || face.getBoundingBox().distanceToSqr(requested) < chosen.getBoundingBox().distanceToSqr(requested))) {
            chosen = face;
         }
      }

      return chosen;
   }

   private void refreshLizardPrey() {
      Vec3 origin = this.lizardOrigin != null ? this.lizardOrigin : this.owner.position();
      double activeRange = this.lizardRunRange > 0.0 ? this.lizardRunRange : this.page.tracking().range();
      double maxFollowDist = activeRange + 8.0;
      if (!(
         this.prey instanceof LivingEntity body
            && this.enemy(body)
            && body.position().distanceToSqr(origin) <= maxFollowDist * maxFollowDist
            && this.loaded(body.position())
      )) {
         if (!(this.prey instanceof DrillProp prop && prop.isPickable() && prop.visibleFrom(this.owner))) {
            Entity previous = this.prey;
            this.prey = null;
            if (previous != null) {
               this.lizardLastSeenPos = null;
               this.lizardCornerWaypoint = null;
            }

            if (this.lizardState != null) {
               Vec3 pos = this.lizardState.pos();
               Vec3 dir = this.lizardState.dir();
               double range = 5.5;
               AABB search = new AABB(pos, pos).inflate(range, 2.5, range);
               this.prey = this.level.getEntitiesOfClass(LivingEntity.class, search, this::enemy).stream().filter(e -> {
                  if (e.position().subtract(origin).horizontalDistance() > activeRange + e.getBbWidth() * 0.5) {
                     return false;
                  } else {
                     Vec3 flat = e.position().subtract(pos).multiply(1.0, 0.0, 1.0);
                     double dist = flat.length();
                     if (dist > range) {
                        return false;
                     } else {
                        boolean inCone = dist < 2.2 || flat.scale(1.0 / dist).dot(dir) >= SekkeLizardTrack.REACQUIRE_COS;
                        return inCone && (SpellClip.sees(this.owner, e) || this.lizardSees(pos, e));
                     }
                  }
               }).min(Comparator.comparingDouble(e -> e.position().distanceToSqr(pos))).orElse(null);
               if (this.prey instanceof LivingEntity acquired && this.lizardSees(pos, acquired)) {
                  this.lizardLastSeenPos = acquired.position();
               }
            }
         }
      }
   }

   private Vec3 lizardTargetPos() {
      if (this.prey instanceof LivingEntity body && this.enemy(body)) {
         return body.position();
      } else {
         return this.prey instanceof DrillProp prop && prop.isPickable() && prop.visibleFrom(this.owner) ? prop.position() : this.lizardGoal;
      }
   }

   private Vec3 lizardTargetChest() {
      if (this.prey instanceof LivingEntity body && this.enemy(body)) {
         return body.position().add(0.0, body.getBbHeight() * 2.0 / 3.0, 0.0);
      } else {
         return this.prey instanceof DrillProp prop && prop.isPickable() && prop.visibleFrom(this.owner)
            ? prop.getBoundingBox().getCenter()
            : this.lizardGoal.add(0.0, 1.2, 0.0);
      }
   }

   private SekkeLizardTrack.State appendGroundedPrediction(
      List<Vec3> out, SekkeLizardTrack.State startState, Vec3 goalAt, int fromAge, CloverSekkeKit.Tracking tracking, double activeRange
   ) {
      Vec3 origin = this.lizardOrigin != null ? this.lizardOrigin : this.owner.position();
      return SekkeLizardTrack.predictWithTerrain(
         out, startState, goalAt, fromAge, this.page.leap(), tracking, this.lizardMaxStep, origin, activeRange, this::probeLizardGround
      );
   }

   private void finishLizardBurst(Vec3 pos, @Nullable Entity directTarget) {
      this.lizardDone = true;
      this.clearLizardWarning();
      Vec3 burstFeet = this.snapBurstGround(pos);
      Vec3 burstEye = burstFeet.add(0.0, 0.5, 0.0);
      double burstR = 1.45;
      AABB burstBox = new AABB(burstFeet, burstFeet).inflate(burstR + 0.6, 2.5, burstR + 0.6);
      ArrayList<Entity> candidates = new ArrayList<>(this.level.getEntitiesOfClass(LivingEntity.class, burstBox, this::enemy));
      if (this.owner instanceof ServerPlayer player) {
         candidates.addAll(QuestTargets.candidates(player, burstBox));
      }

      if (directTarget != null && !candidates.contains(directTarget)) {
         candidates.add(directTarget);
      }

      ArrayList<Entity> victims = new ArrayList<>();

      for (Entity candidate : candidates) {
         boolean isDirect = candidate == directTarget;
         if (isDirect || SekkeLizardTrack.burstHitsBox(burstFeet, candidate.getBoundingBox(), burstR)) {
            if (candidate instanceof DrillProp prop) {
               if (!prop.isPickable() || !isDirect && !prop.visibleFrom(this.owner, burstEye)) {
                  continue;
               }
            } else {
               if (!(candidate instanceof LivingEntity living) || !this.enemy(living)) {
                  continue;
               }

               Vec3 center = living.getBoundingBox().getCenter();
               if (!isDirect && (!this.loaded(burstEye) || !this.loaded(center) || !SpellClip.clear(this.level, burstEye, center, this.owner))
                  || this.lizardWallBlockedLeap
                     && this.lizardTakeoffPos != null
                     && this.terrain(this.lizardTakeoffPos.add(0.0, 0.35, 0.0), center, 0.06) != null) {
                  continue;
               }
            }

            victims.add(candidate);
         }
      }

      if (LIZARD_TRACE) {
         this.trace(
            this.page.impact(),
            "burst feet="
               + fmt(burstFeet)
               + " override="
               + (this.lizardBurstOverride != null)
               + " candidates="
               + candidates.stream().map(c -> fmt(c.position())).toList()
               + " victims="
               + victims.size()
         );
      }

      victims.sort((a, b) -> {
         int aPri = a == directTarget ? 0 : (a == this.prey ? 1 : 2);
         int bPri = b == directTarget ? 0 : (b == this.prey ? 1 : 2);
         if (aPri != bPri) {
            return Integer.compare(aPri, bPri);
         } else {
            double da = a.position().distanceToSqr(burstFeet);
            double db = b.position().distanceToSqr(burstFeet);
            return Math.abs(da - db) > 1.0E-6 ? Double.compare(da, db) : Integer.compare(a.getId(), b.getId());
         }
      });
      Entity primaryHit = null;
      Vec3 primaryHitPos = pos;
      Entity primaryBlocked = null;
      Vec3 primaryBlockedPos = pos;
      Vec3 strikeFrom = this.lizardTakeoffPos != null ? this.lizardTakeoffPos : burstEye;

      for (Entity victim : victims) {
         boolean expectedGuard = victim instanceof LivingEntity body && this.willGuard(body);
         double shedCost = expectedGuard ? 0.0 : SekkeSkillRules.lizardBiteDamageCost(this.castBuild);
         double surge = !expectedGuard && victim instanceof LivingEntity bodyx
            ? SekkeSkillRules.venomSurgeBonus(this.castBuild, CloverSekkeCombat.venomStacks(bodyx, this.owner, this.level.getGameTime()))
            : 0.0;
         Vec3 chestPos = victim == directTarget ? pos : victim.getBoundingBox().getCenter();
         SekkeCast.StrikeOutcome outcome = this.strikeDetailed(victim, this.page.hit().damage(), surge - shedCost, strikeFrom, 0.0);
         if (outcome.unguarded()) {
            if (victim instanceof LivingEntity bodyxx) {
               CloverSekkeCombat.bite(this, bodyxx);
            }

            if (primaryHit == null) {
               primaryHit = victim;
               primaryHitPos = chestPos;
            }
         } else if (outcome.guarded() && victim instanceof LivingEntity bodyxx && bodyxx.isAlive() && primaryBlocked == null) {
            primaryBlocked = bodyxx;
            primaryBlockedPos = chestPos;
         }
      }

      Vec3 emitDir = this.direction == null ? Vec3.ZERO : this.direction;
      if (primaryHit != null) {
         this.emit("hit", 0, primaryHitPos, emitDir, primaryHit);
      } else if (primaryBlocked != null) {
         this.emit("blocked", 0, primaryBlockedPos, emitDir, primaryBlocked);
      } else {
         this.emit("ground", 0, burstFeet, emitDir, null);
      }
   }

   private void cannon(int age) {
      if (age == 10) {
         this.feet = this.owner.position();
      }

      if (age == this.page.ward().start()) {
         this.ward = this.page.ward().hitPoints();
      }

      if (age == this.page.fire().getFirst()) {
         this.direction = horizontal(this.looking(this.owner.getEyePosition()), this.owner);
      }

      int shot = this.page.fire().indexOf(age);
      if (shot >= 0 && !this.wardClosed) {
         SekkeVolley ball = SekkeVolley.launch(this, shot);
         if (ball != null) {
            this.balls.add(ball);
         }
      }

      if (this.ward > 0.0 && (age >= this.page.ward().end() || this.feet.distanceToSqr(this.owner.position()) > 1.7424000000000002)) {
         this.ward = 0.0;
         this.wardClosed = true;
         this.emit("ward_end", age >= this.page.ward().end() ? 0 : -1, this.feet, Vec3.ZERO, null);
      }
   }

   private void star(int age) {
      CloverSekkeKit.Ride ride = this.page.ride();
      if (age >= ride.launch() && !this.landed) {
         if (age == ride.launch()) {
            this.feet = this.owner.position();
            this.lastFeet = this.feet;
            this.direction = horizontal(this.looking(this.owner.getEyePosition()), this.owner);
            this.emit("ride", 0, this.feet, this.direction, null);
            CombatState state = CombatState.peek(this.owner);
            if (state != null && state.clock.bound(this.level.getGameTime()) || this.rideFloor(this.feet) == null) {
               this.endRide();
               return;
            }
         }

         if (this.feet != null) {
            if (age >= ride.brake() && age < ride.brake() + ride.maxExtraCruise() && this.releaseAt > age) {
               this.extra++;
            }

            if (age >= ride.brake() + this.extra && !this.braking) {
               this.braking = true;
               this.emit("brake", this.extra, this.lastFeet, this.direction, null);
            }

            if (age > ride.launch() && age <= ride.stop() + this.extra) {
               Vec3 at = this.feet.add(this.direction.scale(ride.distance(age, this.extra)));
               Vec3 floor = this.rideFloor(new Vec3(at.x, this.lastFeet.y, at.z));
               if (floor == null
                  || Math.abs(floor.y - this.lastFeet.y) > 0.65
                  || this.owner instanceof ServerPlayer player && SoftWalls.clipDestination(player, floor) != floor) {
                  this.endRide();
                  return;
               }

               SekkeCast.Touch hit = this.bikeContact(this.lastFeet, floor);
               if (hit != null) {
                  if (hit.body != null) {
                     this.strike(hit.body, this.page.hit().damage(), this.lastFeet, this.page.hit().knock());
                     this.emit("ram", this.extra, hit.pos, this.direction, hit.body);
                  }

                  this.endRide();
                  return;
               }

               this.relocate(floor);
               this.lastFeet = floor;
            }

            if (age >= ride.land() + this.extra) {
               this.endRide();
            }
         }
      }
   }

   private Vec3 rideFloor(Vec3 at) {
      Vec3 centre = LotusCart.ground(this.level, at.add(0.0, 0.45, 0.0), 1.15, this.owner.getBbWidth() * 0.5, this.owner.getBbHeight());
      if (centre == null) {
         return null;
      } else {
         for (double wheel : new double[]{-1.25, 1.25}) {
            Vec3 probe = centre.add(this.direction.scale(wheel)).add(0.0, 0.45, 0.0);
            Vec3 support = LotusCart.ground(this.level, probe, 1.15, 0.13, 0.3);
            if (support == null || Math.abs(support.y - centre.y) > 0.65) {
               return null;
            }
         }

         return centre;
      }
   }

   private SekkeCast.Touch bikeContact(Vec3 a, Vec3 b) {
      double halfWidth = 0.45;
      double halfLength = 1.8 + b.subtract(a).horizontalDistance() * 0.5;
      Vec3 centre = a.lerp(b, 0.5);
      double x = Math.abs(this.direction.z) * halfWidth + Math.abs(this.direction.x) * halfLength;
      double z = Math.abs(this.direction.x) * halfWidth + Math.abs(this.direction.z) * halfLength;
      AABB box = new AABB(centre.x - x, Math.min(a.y, b.y) + 0.02, centre.z - z, centre.x + x, Math.max(a.y, b.y) + 1.15, centre.z + z);
      if (LotusCart.loaded(this.level, box)
         && this.level.getWorldBorder().isWithinBounds(BlockPos.containing(box.minX, centre.y, box.minZ))
         && this.level.getWorldBorder().isWithinBounds(BlockPos.containing(box.maxX, centre.y, box.maxZ))) {
         for (VoxelShape shape : this.level.getBlockCollisions(this.owner, box)) {
            for (AABB solid : shape.toAabbs()) {
               if (LotusCart.hullMeets(solid, box, centre, this.direction, halfWidth, halfLength)) {
                  return new SekkeCast.Touch(null, a, 0.0);
               }
            }
         }

         LivingEntity first = null;
         double closest = Double.POSITIVE_INFINITY;

         for (LivingEntity e : this.level.getEntitiesOfClass(LivingEntity.class, box, this::enemy)) {
            AABB body = e.getBoundingBox();
            if (LotusCart.hullMeets(body, box, centre, this.direction, halfWidth, halfLength)) {
               double dist = body.getCenter().subtract(a).dot(this.direction);
               if (dist < closest || dist == closest && first != null && e.getId() < first.getId()) {
                  first = e;
                  closest = dist;
               }
            }
         }

         return first == null ? null : new SekkeCast.Touch(first, first.getBoundingBox().getCenter(), closest);
      } else {
         return new SekkeCast.Touch(null, a, 0.0);
      }
   }

   void endRide() {
      if (!this.landed) {
         this.landed = true;
         if (this.lastFeet != null) {
            if (!this.braking) {
               this.braking = true;
               this.emit("brake", this.extra, this.lastFeet, this.direction, null);
            }

            Vec3 supported = LotusCart.ground(this.level, this.lastFeet.add(0.0, 0.45, 0.0), 1.15, this.owner.getBbWidth() * 0.5, this.owner.getBbHeight());
            if (supported != null) {
               this.relocate(supported);
            }

            this.emit("land", this.extra, this.owner.position(), this.direction, null);
         }

         CloverSekkeCombat.releaseRecovery(this);
      }
   }

   private void relocate(Vec3 at) {
      if (!(this.owner.position().distanceToSqr(at) < 1.0E-5)) {
         this.owner.setDeltaMovement(Vec3.ZERO);
         if (this.owner instanceof ServerPlayer p) {
            p.connection.teleport(new PositionMoveRotation(at, Vec3.ZERO, 0.0F, 0.0F), Set.of(Relative.Y_ROT, Relative.X_ROT));
         } else {
            this.owner.setPos(at);
         }
      }
   }

   private record StrikeOutcome(boolean landed, boolean unguarded, boolean guarded) {
      static final SekkeCast.StrikeOutcome MISS = new SekkeCast.StrikeOutcome(false, false, false);
   }

   record Touch(Entity body, Vec3 pos, double distance) {
   }
}
