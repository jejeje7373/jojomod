package com.blockclover.combat;

import com.blockclover.aim.SpellClip;
import com.blockclover.combat.clash.ClashContacts;
import com.blockclover.combat.clash.ClashIndex;
import com.blockclover.combat.clash.ClashTraits;
import com.blockclover.loot.RoadTrinkets;
import com.blockclover.magic.CloverNoelleKit;
import com.blockclover.magic.NoelleSkillRules;
import com.blockclover.network.CastAimPayload;
import com.blockclover.network.CastStartPayload;
import com.blockclover.quest.site.QuestTargets;
import com.blockclover.skill.CloverSkills;
import com.blockclover.skill.SkillBuild;
import com.blockclover.skill.SkillCue;
import com.blockclover.stats.CloverMana;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import net.minecraft.core.Direction;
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

final class NoelleWaterball {
   private final LivingEntity owner;
   private final ServerLevel level;
   private final long start;
   private final Vec3 from;
   private final Vec3 to;
   private final CloverNoelleKit.Page page = CloverNoelleKit.page("noelle_sea_dragons_waterball");
   private final SkillBuild build;
   private final double speedMul;
   private final double flightTicks;
   private final int maxAge;
   private int last;
   private boolean done;
   private final ClashIndex.Piece piece;
   private final Map<CloverMimosaCombat.PlantKey, Integer> plants = new HashMap<>();
   private final Set<ClashContacts.Key> skimmed = new HashSet<>();

   NoelleWaterball(LivingEntity owner, CastStartPayload lock) {
      this.owner = owner;
      this.level = (ServerLevel)owner.level();
      this.start = lock.startTick();
      this.from = lock.origin();
      this.to = CloverMagnaFlight.targetFeet(lock);
      this.build = CloverNoelleCombat.castBuild(owner, this.start);
      final int travel = this.page.beat("travel");
      int impact = this.page.beat("impact");
      this.speedMul = NoelleSkillRules.waterballSpeedMultiplier(this.build);
      this.flightTicks = (impact - travel) / this.speedMul;
      this.maxAge = travel + (int)Math.ceil(this.flightTicks - 1.0E-9);
      this.last = travel;
      this.piece = new ClashIndex.Piece(owner, this.page.move(), this.start, 0, CloverMagnaCombat.power(owner)) {
         {
            Objects.requireNonNull(NoelleWaterball.this);
         }

         @Override
         protected Vec3[] segment(long tick) {
            int age = (int)(tick - NoelleWaterball.this.start);
            if (!NoelleWaterball.this.done && age > travel && age <= NoelleWaterball.this.maxAge) {
               double u0 = Math.min(1.0, (age - 1 - travel) / NoelleWaterball.this.flightTicks);
               double u1 = Math.min(1.0, (age - travel) / NoelleWaterball.this.flightTicks);
               return new Vec3[]{
                  NoelleWaterball.this.from.lerp(NoelleWaterball.this.to, u0).add(0.0, 1.0, 0.0),
                  NoelleWaterball.this.from.lerp(NoelleWaterball.this.to, u1).add(0.0, 1.0, 0.0)
               };
            } else {
               return null;
            }
         }

         @Override
         protected boolean gone(long tick) {
            return NoelleWaterball.this.done;
         }

         @Override
         protected void stop(Vec3 at) {
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(
               this.owner, CastAimPayload.cancel(this.owner.getId(), NoelleWaterball.this.start), new CustomPacketPayload[0]
            );
         }
      };
      ClashIndex.add(this.piece);
   }

   boolean tick() {
      return this.done = this.done || this.step();
   }

   boolean ownedBy(LivingEntity entity) {
      return this.owner == entity;
   }

   void abort() {
      this.done = true;
      this.piece.end(this.from);
   }

   private boolean step() {
      if (!this.piece.ended() && !this.owner.isRemoved() && this.owner.level() == this.level) {
         int travel = this.page.beat("travel");

         while (this.last < Math.min((long)this.maxAge, this.level.getGameTime() - this.start)) {
            double u0 = Math.min(1.0, (this.last - travel) / this.flightTicks);
            double u1 = Math.min(1.0, (++this.last - travel) / this.flightTicks);
            Vec3 a = this.from.lerp(this.to, u0);
            Vec3 b = this.from.lerp(this.to, u1);
            Vec3 eye = a.add(0.0, 1.0, 0.0);
            Vec3 end = b.add(0.0, 1.0, 0.0);
            BlockHitResult wall = SpellClip.clip(this.level, eye, end, this.owner);
            boolean blocked = wall.getType() == Type.BLOCK;
            if (blocked) {
               end = wall.getLocation();
               b = wall.getDirection() == Direction.UP ? end : end.subtract(0.0, 1.0, 0.0);
            }

            Vec3 segmentEnd = b;
            double radius = this.page.hit().pathRadius();
            double height = this.page.hit().height();
            LivingEntity target = this.level
               .getEntitiesOfClass(
                  LivingEntity.class,
                  new AABB(a, b).inflate(radius + 1.0, height, radius + 1.0),
                  e -> CloverNoelleCombat.enemy(this.owner, e)
                     && Math.abs(e.getY() - a.y) <= height
                     && segment(e.position(), a, segmentEnd) <= radius + e.getBbWidth() / 2.0F
                     && CloverMagnaCombat.visible(this.owner, a, e)
               )
               .stream()
               .min(Comparator.comparingDouble(e -> HitShapes.firstDisc(a, segmentEnd, e.position(), radius + e.getBbWidth() / 2.0F)))
               .orElse(null);
            Vec3 bodyEnd = target == null
               ? end
               : eye.lerp(end, Math.min(1.0, HitShapes.firstDisc(a, b, target.position(), radius + target.getBbWidth() / 2.0F)));
            QuestTargets.PathContact face = this.owner instanceof ServerPlayer player ? QuestTargets.firstPathContact(player, eye, bodyEnd, radius) : null;
            Vec3 clipEnd = face == null ? bodyEnd : face.point();
            if (SpellCancel.missile(
                  this.owner,
                  this.piece.key,
                  eye,
                  clipEnd,
                  this.page.hit().pathRadius(),
                  this.page.hit().damage() * CloverMagnaCombat.power(this.owner),
                  this.from.distanceTo(this.to) / this.flightTicks,
                  true
               )
               != null) {
               if (this.owner.isAlive() && !this.owner.isRemoved()) {
                  CloverNoelleCombat.clearDirectSequence(this.owner);
               }

               this.piece.end(clipEnd);
               return true;
            }

            ClashTraits.Piece traits = ClashTraits.get().pieces().get(this.page.move());
            if (CloverMagnaCombat.skim(this.owner, this.piece.key, this.skimmed, eye, clipEnd, traits.radius(), this.to, traits.burst())) {
               if (this.owner.isAlive() && !this.owner.isRemoved()) {
                  CloverNoelleCombat.clearDirectSequence(this.owner);
               }

               this.piece.end(eye);
               return true;
            }

            Vec3 stop = CloverNoelleCombat.intercept(this.owner, eye, clipEnd, "spell", this.piece.key);
            if (stop != null) {
               CloverNoelleCombat.clearDirectSequence(this.owner);
               this.signal(null, stop.subtract(0.0, 1.0, 0.0));
               return true;
            }

            double power = CloverMagnaCombat.power(this.owner);
            boolean plant = CloverMimosaCombat.spellPlants(
               this.owner,
               eye,
               box -> HitShapes.swept(eye, clipEnd, radius, box),
               this.page.hit().damage() * power,
               this.plants,
               this.last,
               0,
               true,
               this.page.move(),
               this.start
            );
            boolean reachedEnd = this.last - travel >= this.flightTicks - 1.0E-9;
            if (target != null || face != null || plant || blocked || reachedEnd) {
               Vec3 at = target == null ? b : target.position();
               boolean nonTerrainContact = face != null || plant;
               if (nonTerrainContact) {
                  target = null;
                  at = clipEnd.subtract(0.0, 1.0, 0.0);
                  if (face != null && !plant && this.owner instanceof ServerPlayer p) {
                     QuestTargets.onSpellContact(p, face.prop());
                  }
               }

               long now = this.level.getGameTime();
               boolean ownerAlive = this.owner.isAlive() && !this.owner.isRemoved();
               float impactYaw = NoelleSkillRules.bearingYaw(at.x, at.z, this.owner.getX(), this.owner.getZ());
               if (ownerAlive && this.owner instanceof ServerPlayer sp && NoelleSkillRules.active(this.build, "sharp_centre")) {
                  CloverSkills.cue(
                     sp,
                     "sharp_contact",
                     (Entity)(target != null ? target : sp),
                     new SkillCue(40, at, impactYaw, false, Map.of("move", "noelle_sea_dragons_waterball", "fixed", "true"))
                  );
               }

               if (ownerAlive) {
                  this.signal(target, at);
               }

               YardSpellContacts.hitFootprint(this.owner, at, at, this.page.splash().radius(), height);
               double focus = Math.max(1.0E-6, (double)RoadTrinkets.spellHit(this.owner, this.page.move(), 1.0F));
               if (target != null) {
                  double flightDist = NoelleSkillRules.distance3d(this.from.x, this.from.y, this.from.z, at.x, at.y, at.z);
                  boolean distantHit = NoelleSkillRules.isDistantHit(flightDist, this.build);
                  boolean secondHit = ownerAlive && CloverNoelleCombat.isSecondDrop(this.owner, target.getUUID(), now, this.build);
                  boolean avengedAlly = ownerAlive && CloverNoelleCombat.hurtTeammateRecently(this.owner, target, now, this.build);
                  boolean wasSoaked = CloverNoelleCombat.isSoaked(target);
                  double directDamage = NoelleSkillRules.waterballDirectDamage(
                        this.page.hit().damage() * power * focus, distantHit, secondHit, avengedAlly, this.build
                     )
                     / focus;
                  double directKnock = this.page.hit().knock();
                  int directSoak = NoelleSkillRules.directSoakTicks(CloverNoelleKit.soak().ticks(), this.build);
                  if (this.damage(target, directDamage, true, target.getBoundingBox().getCenter(), directKnock, directSoak)) {
                     if (ownerAlive) {
                        CloverNoelleCombat.recordDirectHit(this.owner, target.getUUID(), now, this.build);
                        if (this.owner instanceof ServerPlayer sp) {
                           int tier = NoelleSkillRules.precisionTier(distantHit, secondHit, this.build);
                           String tierCue = NoelleSkillRules.precisionCueKind(tier);
                           if (tierCue != null) {
                              CloverSkills.cue(
                                 sp, tierCue, target, new SkillCue(16, at, impactYaw, false, Map.of("move", "noelle_sea_dragons_waterball", "fixed", "true"))
                              );
                           }

                           if (target.isAlive() && NoelleSkillRules.active(this.build, "catch_the_crown")) {
                              CloverSkills.cue(
                                 sp,
                                 "catch_the_crown",
                                 target,
                                 new SkillCue(
                                    16, at, impactYaw, false, Map.of("move", "noelle_sea_dragons_waterball", "fixed", "true", "hideRecipientEyes", "true")
                                 )
                              );
                           }

                           if (avengedAlly && target.isAlive()) {
                              CloverSkills.cue(
                                 sp,
                                 "retribution",
                                 target,
                                 new SkillCue(24, target.position(), impactYaw, false, Map.of("move", "noelle_sea_dragons_waterball"))
                              );
                           }

                           double refund = NoelleSkillRules.royalReservoirRefund(wasSoaked, this.build);
                           if (refund > 0.0) {
                              CloverMana.restore(sp, CloverMana.current(sp) + refund);
                              CloverSkills.cue(
                                 sp, "reservoir", sp, new SkillCue(16, sp.position(), impactYaw, false, Map.of("move", "noelle_sea_dragons_waterball"))
                              );
                              CloverNoelleCombat.sendPrivateEvent(sp, this.owner, sp, this.start, "skill_royal_reservoir", sp.position());
                           }
                        }

                        if (NoelleSkillRules.active(this.build, "sheltering_spray")) {
                           LivingEntity ally = CloverNoelleCombat.lastStruckTeammate(this.owner, target, now);
                           if (ally != null) {
                              CloverNoelleCombat.applyShelteringSpray(this.owner, ally, this.start, now, this.build);
                           }
                        }
                     }
                  } else if (ownerAlive) {
                     CloverNoelleCombat.clearDirectSequence(this.owner);
                  }
               } else if (ownerAlive) {
                  CloverNoelleCombat.clearDirectSequence(this.owner);
               }

               Vec3 heart = at.add(0.0, 0.7, 0.0);
               double plantSplash = NoelleSkillRules.waterballSplashDamage(this.page.splash().damage() * power, this.build);
               if (plantSplash > 0.0) {
                  CloverMimosaCombat.spellPlants(
                     this.owner,
                     heart,
                     box -> HitShapes.sphere(heart, this.page.splash().full(), box),
                     plantSplash,
                     this.plants,
                     this.last,
                     0,
                     false,
                     this.page.move(),
                     this.start
                  );
               }

               int baseSoak = CloverNoelleKit.soak().ticks();
               double splashRadius = this.page.splash().radius();
               double drenchRadius = NoelleSkillRules.drenchSoakRadius(this.build);
               int drenchTicks = NoelleSkillRules.drenchSoakTicks(this.build);
               double queryRadius = Math.max(splashRadius, drenchRadius);

               for (LivingEntity e : this.level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(queryRadius + 1.0, height, queryRadius + 1.0))) {
                  if (e != target && CloverNoelleCombat.enemy(this.owner, e) && CloverMagnaCombat.visible(this.owner, at, e)) {
                     double dist = CloverMagnaCombat.flat(e.position(), at);
                     double bodyR = e.getBbWidth() / 2.0F;
                     if (dist <= splashRadius + bodyR) {
                        double sp = NoelleSkillRules.waterballSplashDamage(this.page.splash().at(dist - bodyR) * power * focus, this.build) / focus;
                        if (sp > 0.0) {
                           this.damage(e, sp, false, at.add(0.0, 1.0, 0.0), 0.0, baseSoak);
                        } else if (Combat.canHarm(this.owner, e) && !CloverNoelleCombat.blockDamage(this.owner, e, "spell")) {
                           CloverNoelleCombat.soak(e, baseSoak);
                        }
                     } else if (drenchRadius > 0.0 && drenchTicks > 0 && dist <= drenchRadius + bodyR) {
                        double outer = NoelleSkillRules.drenchOuterDamage(this.build);
                        if (outer > 0.0) {
                           if (!this.damage(e, outer / focus, false, at.add(0.0, 1.0, 0.0), 0.0, drenchTicks)) {
                              continue;
                           }
                        } else {
                           if (!Combat.canHarm(this.owner, e) || CloverNoelleCombat.blockDamage(this.owner, e, "spell")) {
                              continue;
                           }

                           CloverNoelleCombat.soak(e, drenchTicks);
                        }

                        if (ownerAlive && this.owner instanceof ServerPlayer sp && e.isAlive()) {
                           float yaw = NoelleSkillRules.bearingYaw(e.getX(), e.getZ(), at.x, at.z);
                           CloverSkills.cue(sp, "drench_soak", e, new SkillCue(16, e.position(), yaw, false, Map.of("move", "noelle_sea_dragons_waterball")));
                        }
                     }
                  }
               }

               if (drenchRadius > 0.0 && ownerAlive && this.owner instanceof ServerPlayer sp) {
                  CloverSkills.cue(
                     sp,
                     "drench_crown",
                     sp,
                     new SkillCue(
                        16, at, impactYaw, false, Map.of("move", "noelle_sea_dragons_waterball", "fixed", "true", "radius", String.valueOf(drenchRadius))
                     )
                  );
               }

               CloverMagnaCombat.douse(this.owner, this.piece.key, at, traits.burst(), 0.0);
               return true;
            }
         }

         return false;
      } else {
         if (this.piece.ended() && this.owner.isAlive() && !this.owner.isRemoved()) {
            CloverNoelleCombat.clearDirectSequence(this.owner);
         }

         return true;
      }
   }

   private void signal(LivingEntity target, Vec3 at) {
      CloverNoelleCombat.event(this.owner, target, this.start, "waterball_impact", at);
   }

   private boolean damage(LivingEntity target, double damage, boolean direct, Vec3 contact, double directKnock, int soakTicks) {
      if (!Combat.strike(this.owner, target, new Strike((float)damage, -1, 0.0, Strike.Kind.MOVE, 0.0, contact), this.page.move(), this.start)) {
         return false;
      } else {
         CloverNoelleCombat.soak(target, soakTicks);
         if (direct) {
            CloverMagnaCombat.push(target, this.to.subtract(this.from), directKnock, this.page.hit().knockTicks());
         }

         return true;
      }
   }

   static double segment(Vec3 p, Vec3 a, Vec3 b) {
      double x = b.x - a.x;
      double z = b.z - a.z;
      double len = x * x + z * z;
      double t = len == 0.0 ? 0.0 : Math.clamp(((p.x - a.x) * x + (p.z - a.z) * z) / len, 0.0, 1.0);
      return Math.hypot(p.x - a.x - t * x, p.z - a.z - t * z);
   }
}
