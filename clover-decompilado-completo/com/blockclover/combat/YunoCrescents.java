package com.blockclover.combat;

import com.blockclover.aim.SpellClip;
import com.blockclover.combat.clash.ClashContacts;
import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.YunoSkillRules;
import com.blockclover.magic.motion.YunoCrescentKamaitachiMotion;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.YunoKnifePayload;
import com.blockclover.quest.site.QuestTargets;
import com.blockclover.skill.CloverSkills;
import com.blockclover.skill.SkillCue;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

public final class YunoCrescents {
   public static final int AIMED = 4;
   public static final String CUE_FOLD_GATHERING = "yw_fold_gathering";
   private final LivingEntity caster;
   private final CastStartPayload opening;
   private final int travel;
   private final YunoSkillRules.Resolved resolved;
   private final YunoSkillRules.CastState castState = new YunoSkillRules.CastState();
   private final List<CombatTable.ShapeRow> rows;
   private final YunoKnifePayload.Knife[] shots = new YunoKnifePayload.Knife[6];
   private final double[] aimed = new double[5];
   private final double[] maxRanges = new double[5];
   private final double[] warningReach = new double[6];
   private final boolean[] stopped = new boolean[5];
   @Nullable
   private String gatheringOutcome;
   @Nullable
   private LivingEntity gatheringTarget;
   private boolean pairResolved;
   @Nullable
   private YunoKnifePayload.Knife pairHitResult;
   @Nullable
   private YunoSkillRules.PairCommit returnLine;
   private int returnLaunch = -1;
   private int lastProcessedAge = Integer.MIN_VALUE;

   YunoCrescents(LivingEntity caster, CastStartPayload opening, int travel, YunoSkillRules.Resolved resolved) {
      this.caster = caster;
      this.opening = opening;
      this.travel = travel;
      this.resolved = resolved;
      this.rows = CombatTable.get().moves().get("yuno_crescent_kamaitachi");
   }

   public void tick(int age, @Nullable Vec3 aim) {
      if (age > this.lastProcessedAge) {
         this.lastProcessedAge = age;
         ArrayList<YunoKnifePayload.Knife> changes = new ArrayList<>();

         for (int n = 0; n < 5; n++) {
            int tau = age - this.travel - YunoCrescentKamaitachiMotion.launchOf(n);
            if (tau == 0) {
               this.shots[n] = this.launch(n, Objects.requireNonNull(aim), age);
               changes.add(this.shots[n]);
            } else if (tau > 0 && tau <= 7 && this.shots[n] != null && !this.stopped[n]) {
               YunoKnifePayload.Knife next = n == 4 && this.pairResolved ? null : this.intercepted(n, tau, age);
               if (n == 3 && tau == 7 && next == null) {
                  next = this.intercepted(4, tau, age);
               }

               if (next != null && n >= 3) {
                  for (int i = 3; i <= 4; i++) {
                     this.shots[i] = this.shots[i].stopped(next.end(), next.contact(), age);
                     changes.add(this.shots[i]);
                  }
                  break;
               }

               if (next == null && tau == 7) {
                  next = this.cut(n, age);
               }

               if (next != null && !next.equals(this.shots[n])) {
                  this.shots[n] = next;
                  changes.add(next);
               }
            }
         }

         int gatherAt = this.travel + YunoCrescentKamaitachiMotion.launchOf(2) + 7;
         int pairHitAge = this.travel + YunoCrescentKamaitachiMotion.launchOf(3) + 7;
         if (age >= gatherAt && age < pairHitAge && this.resolved.aSingleFeather()) {
            this.updateGatheringPreview(age, pairHitAge);
         } else if (age >= pairHitAge && this.gatheringTarget != null) {
            this.clearGatheringPreview();
         }

         this.castState.suspended = !this.isPresent();
         if (YunoSkillRules.tryLaunchReturn(this.castState, this.resolved, age)) {
            changes.add(this.launchReturn(age));
         }

         if (this.returnLine != null && age == this.returnLaunch + 7) {
            changes.add(this.cutReturn(age));
         }

         if (!changes.isEmpty()) {
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(this.caster, this.packet(changes), new CustomPacketPayload[0]);
         }
      }
   }

   private boolean isPresent() {
      return !(this.caster instanceof ServerPlayer player && !"yuno".equals(CloverSkills.equippedBookId(player)));
   }

   private CombatTable.ShapeRow row(int n) {
      return this.rows.get(Math.min(n, this.rows.size() - 1));
   }

   private double hitRadius(int n) {
      return n >= 3 ? YunoSkillRules.crescentRadius(this.resolved, this.isPresent(), 3) : this.row(n).radius();
   }

   private float baseClashDamage(int n) {
      return (float)(this.row(n).damage() * Combat.moveScale(this.caster) / (n >= 3 ? 2 : 1));
   }

   private Vec3 origin(int n, Vec3 aim, int age) {
      return origin(this.opening, this.caster.position(), n, aim, age);
   }

   static Vec3 origin(CastStartPayload opening, Vec3 feet, int n, Vec3 aim, int age) {
      float yaw = (float)Math.toDegrees(Math.atan2(-(aim.x - feet.x), aim.z - feet.z));
      CastStartPayload now = new CastStartPayload(opening.entityId(), opening.moveId(), opening.startTick(), feet, yaw, 0.0F, aim, feet.y, opening.seed());
      MoveEnv env = MoveEnv.of(opening.moveId(), now);
      double[] hand = env.frame(CloverMoveCore.rigName(YunoCrescentKamaitachiMotion.handOf(n)), age).at();
      return env.world(YunoCrescentKamaitachiMotion.origin(hand, 0.0));
   }

   private YunoKnifePayload.Knife launch(int n, Vec3 aim, int age) {
      ServerLevel level = (ServerLevel)this.caster.level();
      int packet = Math.min(n, 3);
      double maxRange = YunoSkillRules.crescentRange(this.resolved, this.isPresent(), packet);
      this.maxRanges[n] = maxRange;
      Vec3 p = this.origin(n, aim, age);
      Vec3 eye = this.caster.getEyePosition();
      BlockHitResult inside = SpellClip.clip(level, eye, p, this.caster);
      if (inside.getType() == Type.BLOCK) {
         p = inside.getLocation().subtract(p.subtract(eye).normalize().scale(0.02));
      }

      Vec3 d = aim.subtract(p);
      double far = d.length();
      d = far < 1.0E-6 ? this.caster.getLookAngle() : d.scale(1.0 / far);
      BlockHitResult block = SpellClip.clip(level, p, p.add(d.scale(maxRange)), this.caster);
      double floor = block.getType() == Type.BLOCK ? p.distanceTo(block.getLocation()) : Double.POSITIVE_INFINITY;
      this.aimed[n] = Math.min(far, maxRange);
      double intended = Math.min(this.aimed[n] + 1.0, maxRange);
      double searchReach = Math.min(intended, floor);
      this.warningReach[n] = searchReach;
      YunoCrescents.Met met = this.first(p, d, searchReach, this.hitRadius(n));
      int hit = age + 7;
      YunoKnifePayload.Knife shot;
      if (met != null && p.distanceTo(met.at()) <= floor) {
         shot = new YunoKnifePayload.Knife(n, p, met.at(), 4, hit, p.distanceTo(met.at()));
      } else if (floor <= this.aimed[n] + 0.001) {
         shot = new YunoKnifePayload.Knife(n, p, block.getLocation(), block.getDirection() == Direction.UP ? 2 : 3, hit, floor);
      } else {
         shot = new YunoKnifePayload.Knife(n, p, p.add(d.scale(this.aimed[n])), 0, -1, this.aimed[n]);
      }

      if (n != 4) {
         Vec3 ground = new Vec3(p.x, this.caster.getY(), p.z);
         Vec3 tellEnd = p.add(d.scale(searchReach));
         Tells.show(this.caster, TellShape.line(ground, new Vec3(tellEnd.x, ground.y, tellEnd.z), this.hitRadius(n)), 7, this.opening.moveId());
      }

      if (n == 3) {
         YunoSkillRules.commitCrossedPair(this.castState, new double[]{p.x, p.y, p.z}, new double[]{d.x, d.y, d.z}, intended, this.hitRadius(3), age);
      }

      return shot;
   }

   private void updateGatheringPreview(int age, int impactTick) {
      if (this.caster instanceof ServerPlayer player) {
         if (this.isPresent() && this.shots[3] != null && !this.stopped[3]) {
            YunoKnifePayload.Knife k = this.shots[3];
            Vec3 p = k.origin();
            Vec3 d = k.end().subtract(p);
            double len = d.length();
            if (len < 1.0E-6) {
               this.clearGatheringPreview();
            } else {
               d = d.scale(1.0 / len);
               double maxRange = this.maxRanges[3] > 0.0 ? this.maxRanges[3] : 14.0;
               double reach = k.contact() != 2 && k.contact() != 3 ? Math.min(this.aimed[3] + 1.0, maxRange) : k.flightRange();
               BlockHitResult wall = SpellClip.clip(this.caster.level(), p, p.add(d.scale(reach)), this.caster);
               if (wall.getType() == Type.BLOCK) {
                  reach = Math.min(reach, p.distanceTo(wall.getLocation()));
               }

               YunoCrescents.Met ahead = this.first(p, d, reach, this.hitRadius(3));
               this.castState.suspended = !this.isPresent();
               String outcome = YunoSkillRules.gatheringOutcome(this.castState, this.resolved, ahead == null ? null : ahead.victim().getUUID().toString());
               if (outcome != null && ahead != null) {
                  if (!outcome.equals(this.gatheringOutcome) || this.gatheringTarget != ahead.victim()) {
                     this.clearGatheringPreview();
                     int launchTick = this.travel + YunoCrescentKamaitachiMotion.launchOf(3);
                     int remain = Math.max(1, impactTick - age);
                     Map<String, String> data = new LinkedHashMap<>();
                     data.put("outcome", outcome);
                     data.put("cast_start", Long.toString(this.opening.startTick()));
                     data.put("launch", Integer.toString(launchTick));
                     data.put("impact", Integer.toString(impactTick));
                     data.put("from_x", CloverYunoCombat.fmt(p.x));
                     data.put("from_y", CloverYunoCombat.fmt(p.y));
                     data.put("from_z", CloverYunoCombat.fmt(p.z));
                     data.put("to_x", CloverYunoCombat.fmt(ahead.at().x));
                     data.put("to_y", CloverYunoCombat.fmt(ahead.at().y));
                     data.put("to_z", CloverYunoCombat.fmt(ahead.at().z));
                     data.put("dx", CloverYunoCombat.fmt(d.x));
                     data.put("dy", CloverYunoCombat.fmt(d.y));
                     data.put("dz", CloverYunoCombat.fmt(d.z));
                     this.gatheringOutcome = outcome;
                     this.gatheringTarget = ahead.victim();
                     CloverSkills.cue(player, "yw_fold_gathering", ahead.victim(), new SkillCue(remain, ahead.at(), 0.0F, false, data));
                  }
               } else {
                  this.clearGatheringPreview();
               }
            }
         } else {
            this.clearGatheringPreview();
         }
      }
   }

   private void clearGatheringPreview() {
      if (this.gatheringTarget != null && this.caster instanceof ServerPlayer player) {
         CloverSkills.endCue(player, "yw_fold_gathering", this.gatheringTarget);
      }

      this.gatheringOutcome = null;
      this.gatheringTarget = null;
   }

   @Nullable
   private YunoCrescents.Met first(Vec3 p, Vec3 d, double reach, double graze) {
      Vec3 to = p.add(d.scale(reach));
      YunoCrescents.Met best = null;
      double nearest = Double.POSITIVE_INFINITY;

      for (LivingEntity e : this.caster.level().getEntitiesOfClass(LivingEntity.class, new AABB(p, to).inflate(graze + 1.0))) {
         if (e.isAlive() && !CloverYunoCombat.isAlly(this.caster, e) && Combat.canHarm(this.caster, e)) {
            double side = Math.max(0.0, graze - e.getBbWidth() / 2.0F);
            AABB box = e.getBoundingBox().inflate(side, 0.3, side);
            Vec3 at = box.contains(p) ? p : (Vec3)box.clip(p, to).orElse(null);
            if (at != null && p.distanceToSqr(at) < nearest) {
               nearest = p.distanceToSqr(at);
               best = new YunoCrescents.Met(e, at);
            }
         }
      }

      return best;
   }

   private Vec3 along(YunoKnifePayload.Knife k, double s) {
      Vec3 d = k.end().subtract(k.origin());
      double l = d.length();
      return l < 1.0E-9 ? k.origin() : k.origin().add(d.scale(s / l));
   }

   private ClashContacts.Key key(int n) {
      return new ClashContacts.Key(this.caster.getId(), "yuno_crescent_kamaitachi", this.opening.startTick(), n);
   }

   @Nullable
   private YunoKnifePayload.Knife intercepted(int n, int tau, int age) {
      YunoKnifePayload.Knife k = this.shots[n];
      double step = k.flightRange() / 7.0;
      Vec3 from = this.along(k, step * (tau - 1));
      Vec3 to = this.along(k, step * tau);
      Vec3 ward = CloverNoelleCombat.intercept(this.caster, from, to, "spell", this.key(n));
      if (ward != null) {
         this.stopBlade(n);
         return k.stopped(ward, 3, age);
      } else {
         SpellCancel.Contact cut = SpellCancel.missile(this.caster, this.key(n), from, to, 0.9, this.baseClashDamage(n), step, true);
         if (cut == null) {
            return null;
         } else {
            this.stopBlade(n);
            return k.stopped(cut.at(), 3, age);
         }
      }
   }

   private void stopBlade(int n) {
      this.stopped[n] = true;
      if (n < 3) {
         YunoSkillRules.recordCrescentMiss(this.castState, n);
      } else {
         this.stopped[3] = true;
         this.stopped[4] = true;
         this.pairResolved = true;
         this.pairHitResult = null;
         this.clearGatheringPreview();
      }
   }

   private YunoKnifePayload.Knife cut(int n, int age) {
      YunoKnifePayload.Knife k = this.shots[n];
      if (n != 4 || !this.pairResolved) {
         Vec3 p = k.origin();
         Vec3 d = k.end().subtract(p).normalize();
         double maxRange = this.maxRanges[n] > 0.0 ? this.maxRanges[n] : 14.0;
         double reach = k.contact() != 2 && k.contact() != 3 ? Math.min(this.aimed[n] + 1.0, maxRange) : k.flightRange();
         BlockHitResult wall = SpellClip.clip(this.caster.level(), p, p.add(d.scale(reach)), this.caster);
         if (wall.getType() == Type.BLOCK) {
            reach = Math.min(reach, p.distanceTo(wall.getLocation()));
         }

         YunoCrescents.Met met = this.first(p, d, reach, this.hitRadius(n));
         QuestTargets.PathContact plate = this.caster instanceof ServerPlayer player
            ? QuestTargets.firstPathContact(player, p, p.add(d.scale(reach)), this.hitRadius(n))
            : null;
         if (plate == null || met != null && !(p.distanceToSqr(plate.point()) < p.distanceToSqr(met.at()))) {
            if (met != null) {
               int packet = Math.min(n, 3);
               LivingEntity victim = met.victim();
               String victimId = victim.getUUID().toString();
               this.castState.suspended = !this.isPresent();
               long now = this.caster.level().getGameTime();
               long lastTornado = CloverYunoCombat.lastTornadoHitTick(this.caster, victim.getUUID());
               if (lastTornado != Long.MIN_VALUE && now - lastTornado >= 0L && now - lastTornado <= this.resolved.draftWindowTicks()) {
                  this.castState.tornadoHits.put(victimId, age - (int)(now - lastTornado));
               } else {
                  this.castState.tornadoHits.remove(victimId);
               }

               int prevVolleyHits = this.castState.volleyHits;
               boolean prevDraft = this.castState.draft;
               String prevSolo = packet < 3 ? this.castState.solo[packet] : null;
               Integer prevHoning = this.castState.honingHits.get(victimId);
               double travelDist = p.distanceTo(met.at());
               YunoSkillRules.CrescentHitResult res = YunoSkillRules.resolveCrescentHit(
                  this.castState, this.resolved, packet, victimId, travelDist, age, CloverYunoCombat.hunted(this.caster, victim)
               );
               CombatTable.ShapeRow row = this.row(packet);
               float dmg = CloverYunoCombat.strikeDamage(this.caster, this.opening.moveId(), res.baseDamage(), res.totalDamage(), Combat.moveScale(this.caster));
               Vec3 victimFeetBefore = victim.position();
               double victimHeight = victim.getBbHeight();
               double var10004 = victimFeetBefore.y + 0.25 * victimHeight;
               Vec3 horizonPos = new Vec3(
                  victimFeetBefore.x, YunoSkillRules.clamp(met.at().y, var10004, victimFeetBefore.y + 0.8 * victimHeight), victimFeetBefore.z
               );
               var10004 = victimFeetBefore.y + 0.25 * victimHeight;
               Vec3 convergePos = new Vec3(
                  victimFeetBefore.x, YunoSkillRules.clamp(met.at().y, var10004, victimFeetBefore.y + 0.82 * victimHeight), victimFeetBefore.z
               );
               double honing = honingBonus(res);
               if (packet == 3 || YunoSkillRules.honingAtCap(this.resolved, honing) && honing > 0.0) {
                  HitFeelKey.lastContact(this.caster);
               }

               boolean landed = Combat.strike(
                  this.caster,
                  victim,
                  new Strike(dmg, row.stun(), row.knockback(), Strike.Kind.MOVE, 0.0, p),
                  "yuno_crescent_kamaitachi",
                  this.opening.startTick()
               );
               if (!landed) {
                  this.castState.volleyHits = prevVolleyHits;
                  this.castState.draft = prevDraft;
                  this.restoreHoning(victimId, prevHoning);
                  if (packet < 3) {
                     this.castState.solo[packet] = prevSolo;
                     YunoSkillRules.recordCrescentMiss(this.castState, packet);
                  }
               } else {
                  if (honing > 0.0 && this.caster instanceof ServerPlayer playerx) {
                     CloverYunoCombat.recordCrescentQaHoning(playerx, honing);
                  }

                  if (res.convergenceKind() != null && this.caster instanceof ServerPlayer playerx) {
                     CloverYunoCombat.recordCrescentQaOutcome(playerx, res.convergenceKind(), res.horizonContact());
                     int cueTicks = "focused_cut".equals(res.convergenceKind()) ? 17 : 11;
                     this.emitContactCue(playerx, res.convergenceKind(), victim, convergePos, victimFeetBefore.y, d, cueTicks);
                  } else if (res.horizonContact() && this.caster instanceof ServerPlayer playerx) {
                     CloverYunoCombat.recordCrescentQaOutcome(playerx, null, true);
                     this.emitContactCue(playerx, "extended_contact", victim, horizonPos, victimFeetBefore.y, d, 12);
                  }
               }

               YunoKnifePayload.Knife hitShot = new YunoKnifePayload.Knife(n, p, met.at(), landed ? 1 : 3, age, travelDist);
               if (n >= 3) {
                  this.pairResolved = true;
                  this.pairHitResult = hitShot;
               }

               return hitShot;
            } else {
               if (n < 3) {
                  YunoSkillRules.recordCrescentMiss(this.castState, n);
               } else {
                  this.pairResolved = true;
                  this.pairHitResult = null;
               }

               if (wall.getType() == Type.BLOCK && reach <= (k.contact() == 4 ? this.aimed[n] : k.flightRange())) {
                  YunoKnifePayload.Knife blocked = new YunoKnifePayload.Knife(n, p, wall.getLocation(), wall.getDirection() == Direction.UP ? 2 : 3, age, reach);
                  if (n == 3) {
                     this.pairHitResult = blocked;
                  }

                  return blocked;
               } else {
                  return k.contact() == 4 ? new YunoKnifePayload.Knife(n, p, p.add(d.scale(this.aimed[n])), 0, -1, this.aimed[n]) : k;
               }
            }
         } else {
            QuestTargets.onSpellContact((ServerPlayer)this.caster, plate.prop());
            if (n < 3) {
               YunoSkillRules.recordCrescentMiss(this.castState, n);
            }

            YunoKnifePayload.Knife propShot = new YunoKnifePayload.Knife(n, p, plate.point(), 1, age, p.distanceTo(plate.point()));
            if (n >= 3) {
               this.pairResolved = true;
               this.pairHitResult = propShot;
            }

            return propShot;
         }
      } else if (this.pairHitResult != null) {
         return new YunoKnifePayload.Knife(
            4,
            k.origin(),
            this.pairHitResult.end(),
            this.pairHitResult.contact(),
            this.pairHitResult.impactAge(),
            k.origin().distanceTo(this.pairHitResult.end())
         );
      } else {
         Vec3 p4 = k.origin();
         Vec3 d4 = k.end().subtract(p4).normalize();
         return k.contact() == 4 ? new YunoKnifePayload.Knife(4, p4, p4.add(d4.scale(this.aimed[4])), 0, -1, this.aimed[4]) : k;
      }
   }

   private static double honingBonus(YunoSkillRules.CrescentHitResult res) {
      for (YunoSkillRules.Bonus b : res.bonuses()) {
         if ("honing_wind".equals(b.leaf())) {
            return b.amount();
         }
      }

      return 0.0;
   }

   private void restoreHoning(String victimId, @Nullable Integer previous) {
      if (previous == null) {
         this.castState.honingHits.remove(victimId);
      } else {
         this.castState.honingHits.put(victimId, previous);
      }
   }

   private YunoKnifePayload.Knife launchReturn(int age) {
      YunoSkillRules.PairCommit pair = Objects.requireNonNull(this.castState.pairCommit);
      this.returnLine = pair;
      this.returnLaunch = age;
      Vec3 from = new Vec3(pair.from()[0], pair.from()[1], pair.from()[2]);
      Vec3 dir = new Vec3(pair.dir()[0], pair.dir()[1], pair.dir()[2]);
      double limit = this.returnReach(from, dir, pair.intended());
      Vec3 end = from.add(dir.scale(limit));
      Vec3 ground = new Vec3(from.x, this.caster.getY(), from.z);
      Tells.show(this.caster, TellShape.line(ground, new Vec3(end.x, ground.y, end.z), pair.radius()), 7, this.opening.moveId());
      if (this.caster instanceof ServerPlayer player) {
         CloverYunoCombat.recordCrescentQaReturn(player);
      }

      int k = 5;
      this.warningReach[k] = limit;
      this.shots[k] = new YunoKnifePayload.Knife(k, from, end, 0, -1, limit);
      return this.shots[k];
   }

   private double returnReach(Vec3 from, Vec3 dir, double intended) {
      BlockHitResult wall = SpellClip.clip(this.caster.level(), from, from.add(dir.scale(intended)), this.caster);
      return wall.getType() == Type.BLOCK ? Math.min(intended, from.distanceTo(wall.getLocation())) : intended;
   }

   private YunoKnifePayload.Knife cutReturn(int age) {
      YunoSkillRules.PairCommit pair = Objects.requireNonNull(this.returnLine);
      this.returnLine = null;
      int k = 5;
      Vec3 from = new Vec3(pair.from()[0], pair.from()[1], pair.from()[2]);
      Vec3 dir = new Vec3(pair.dir()[0], pair.dir()[1], pair.dir()[2]);
      double reach = this.returnReach(from, dir, pair.intended());
      Vec3 ward = CloverNoelleCombat.intercept(this.caster, from, from.add(dir.scale(reach)), "spell", this.key(k));
      if (ward != null) {
         return this.shots[k] = this.shots[k].stopped(ward, 3, age);
      } else {
         YunoCrescents.Met met = this.first(from, dir, reach, pair.radius());
         if (met == null) {
            boolean wall = reach < pair.intended() - 1.0E-6;
            return this.shots[k] = new YunoKnifePayload.Knife(k, from, from.add(dir.scale(reach)), wall ? 3 : 0, wall ? age : -1, reach);
         } else {
            LivingEntity victim = met.victim();
            String victimId = victim.getUUID().toString();
            this.castState.suspended = !this.isPresent();
            Integer prevHoning = this.castState.honingHits.get(victimId);
            int prevVolleyHits = this.castState.volleyHits;
            YunoSkillRules.CrescentHitResult res = YunoSkillRules.resolveCrescentHit(
               this.castState, this.resolved, 4, victimId, from.distanceTo(met.at()), age, CloverYunoCombat.hunted(this.caster, victim)
            );
            float dmg = CloverYunoCombat.strikeDamage(this.caster, this.opening.moveId(), res.baseDamage(), res.totalDamage(), Combat.moveScale(this.caster));
            double honing = honingBonus(res);
            if (honing > 0.0 && YunoSkillRules.honingAtCap(this.resolved, honing)) {
               HitFeelKey.lastContact(this.caster);
            }

            boolean landed = Combat.strike(
               this.caster, victim, new Strike(dmg, 0, 0.0, Strike.Kind.MOVE, 0.0, from), "yuno_crescent_kamaitachi", this.opening.startTick()
            );
            if (landed) {
               if (honing > 0.0 && this.caster instanceof ServerPlayer player) {
                  CloverYunoCombat.recordCrescentQaHoning(player, honing);
               }
            } else {
               this.castState.volleyHits = prevVolleyHits;
               this.restoreHoning(victimId, prevHoning);
            }

            return this.shots[k] = new YunoKnifePayload.Knife(k, from, met.at(), landed ? 1 : 3, age, from.distanceTo(met.at()));
         }
      }
   }

   private void emitContactCue(ServerPlayer player, String kind, LivingEntity victim, Vec3 contact, double victimFeetY, Vec3 dir, int ticks) {
      float dirYaw = (float)Math.toDegrees(Math.atan2(-dir.x, dir.z));
      Map<String, String> data = new LinkedHashMap<>();
      data.put("move", "yuno_crescent_kamaitachi");
      data.put("dx", CloverYunoCombat.fmt(dir.x));
      data.put("dy", CloverYunoCombat.fmt(dir.y));
      data.put("dz", CloverYunoCombat.fmt(dir.z));
      data.put("feet_y", CloverYunoCombat.fmt(victimFeetY));
      data.put("cast_start", Long.toString(this.opening.startTick()));
      data.put("fixed", "1");
      CloverSkills.cue(player, kind, victim, new SkillCue(ticks, contact, dirYaw, false, data));
   }

   private YunoKnifePayload packet(List<YunoKnifePayload.Knife> knives) {
      ArrayList<YunoKnifePayload.Knife> tracked = new ArrayList<>(knives.size());

      for (YunoKnifePayload.Knife blade : knives) {
         double range = this.warningReach[blade.index()];
         if (blade.contact() == 2 || blade.contact() == 3) {
            range = Math.min(range, blade.origin().distanceTo(blade.end()));
         }

         tracked.add(new YunoKnifePayload.Knife(blade.index(), blade.origin(), blade.end(), blade.contact(), blade.impactAge(), range));
      }

      return new YunoKnifePayload(this.caster.getId(), this.opening.startTick(), tracked);
   }

   public void track(ServerPlayer player) {
      List<YunoKnifePayload.Knife> latest = Arrays.stream(this.shots).filter(Objects::nonNull).toList();
      if (!latest.isEmpty()) {
         PacketDistributor.sendToPlayer(player, this.packet(latest), new CustomPacketPayload[0]);
      }
   }

   private record Met(LivingEntity victim, Vec3 at) {
   }
}
