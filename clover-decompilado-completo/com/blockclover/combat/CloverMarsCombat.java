package com.blockclover.combat;

import com.blockclover.BlockClover;
import com.blockclover.aim.CloverAimServer;
import com.blockclover.aim.SpellClip;
import com.blockclover.combat.clash.ClashContacts;
import com.blockclover.loot.RoadTrinkets;
import com.blockclover.magic.CloverCastRules;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverComboService;
import com.blockclover.magic.CloverMarsGeometry;
import com.blockclover.magic.CloverMarsKit;
import com.blockclover.magic.CloverModeService;
import com.blockclover.magic.CloverModeSyncRules;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.CloverSwordGuard;
import com.blockclover.magic.MarsAimStickRules;
import com.blockclover.magic.MarsSkillRules;
import com.blockclover.network.CloverDodgePayload;
import com.blockclover.network.CloverMarsEventPayload;
import com.blockclover.quest.site.DrillProp;
import com.blockclover.quest.site.QuestTargets;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.scaling.PartyLevel;
import com.blockclover.scaling.PartyLevelRules;
import com.blockclover.skill.CloverSkills;
import com.blockclover.skill.SkillBuild;
import com.blockclover.skill.SkillCue;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.XpAwards;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.neoforged.neoforge.event.entity.EntityEvent.Size;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.StartTracking;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

public final class CloverMarsCombat {
   private static final Identifier SPEED = BlockClover.id("mineral_cast_speed");
   private static final Identifier NO_JUMP = BlockClover.id("mineral_cast_no_jump");
   private static final Map<LivingEntity, CloverMarsCombat.State> STATES = new HashMap<>();
   private static final Map<LivingEntity, DamageSource> PROTECTED = new HashMap<>();
   private static final float SHELL_WIDTH = 6.2F;
   private static final float SHELL_HEIGHT = 5.4F;

   private CloverMarsCombat() {
   }

   private static long now(LivingEntity f) {
      return f.level().getGameTime();
   }

   private static CloverMarsCombat.State state(LivingEntity f) {
      return STATES.computeIfAbsent(f, CloverMarsCombat.State::new);
   }

   private static boolean inCastMotionWindow(@Nullable CloverMarsCombat.State s, long t) {
      if (s == null) {
         return false;
      } else {
         for (CloverMarsCombat.Cast c : s.casts) {
            if (!c.ended) {
               if (c.off >= 0L) {
                  if (c.id.equals("mars_heavy_armored_titan") && t < c.off + 18L) {
                     return true;
                  }
               } else {
                  if (!c.committed && !c.page.motion().isEmpty()) {
                     return true;
                  }

                  if (c.windup >= t) {
                     return true;
                  }
               }
            }
         }

         return false;
      }
   }

   public static boolean holds(LivingEntity e) {
      return CloverPlayerGrimoire.is(e, "mars");
   }

   public static boolean busy(LivingEntity e) {
      CloverMarsCombat.State s = STATES.get(e);
      return s != null && (now(e) < s.busy || s.titan != null);
   }

   public static long busyUntil(LivingEntity e) {
      CloverMarsCombat.State s = STATES.get(e);
      return s == null ? Long.MIN_VALUE : (s.titan != null ? Long.MAX_VALUE : s.busy);
   }

   public static long dodgeReadyAt(LivingEntity e) {
      CloverMarsCombat.State s = STATES.get(e);
      return s == null ? Long.MIN_VALUE : s.dodgeReady;
   }

   public static boolean dodgeHeld(ServerPlayer player) {
      CloverMarsCombat.State s = STATES.get(player);
      return !holds(player)
         || !player.isAlive()
         || player.isSpectator()
         || player.isPassenger()
         || !CloverPages.freeOfLocks(player)
         || CloverNoelleCombat.cannotCast(player)
         || CloverMagnaCombat.isCaged(player)
         || CloverMarsStatus.of(player).speed() != 1.0F
         || inCastMotionWindow(s, now(player))
         || s != null && s.titan != null;
   }

   private static boolean enemy(LivingEntity a, LivingEntity b) {
      return b != a && b.isAlive() && !CloverLotusCombat.ally(a, b) && Combat.canHarm(a, b) && CloverLotusCombat.canTarget(a, b);
   }

   private static boolean visible(LivingEntity a, Vec3 from, Vec3 to) {
      return a.level().isLoaded(BlockPos.containing(to)) && SpellClip.clear(a.level(), from, to, a);
   }

   private static void refreshAim(CloverMarsCombat.Cast c) {
      LivingEntity f = c.state.owner;
      Vec3 raw = rawAim(c);
      double dx = raw.x - f.getX();
      double dz = raw.z - f.getZ();
      double dist = Math.hypot(dx, dz);
      boolean firstOrigin = c.origin == null;
      c.origin = f.position();
      if (dist >= 0.05) {
         c.yaw = (float)Math.toDegrees(Math.atan2(-dx, dz));
      } else if (firstOrigin) {
         c.yaw = f.getYRot();
      }

      c.aim = aimAt(c, raw);
   }

   private static Vec3 rawAim(CloverMarsCombat.Cast c) {
      LivingEntity f = c.state.owner;
      Vec3 raw = c.directedAim != null
         ? c.directedAim.get()
         : (
            f instanceof ServerPlayer p
               ? (c.id.equals("mars_harpe") ? steadyAim(c, p) : CloverCastService.aim(p, p.level(), c.id))
               : (f instanceof Mob m && m.getTarget() != null ? m.getTarget().position() : f.position().add(f.getLookAngle().scale(8.0)))
         );
      if (raw == null || !Double.isFinite(raw.x + raw.y + raw.z)) {
         raw = f.position().add(f.getLookAngle().scale(8.0));
      }

      return raw;
   }

   private static Vec3 steadyAim(CloverMarsCombat.Cast c, ServerPlayer p) {
      long t = now(p);
      if (c.stick != null && c.stickTick == t) {
         return c.stick.point();
      } else {
         CloverCastService.Aimed aimed = CloverCastService.aimed(p, p.level(), c.id, true);
         LivingEntity on = aimed.target();
         LivingEntity was = c.stick != null && c.stick.target() >= 0 ? c.stickBody : null;
         if (was != null && (was.isRemoved() || !enemy(p, was) || !visible(p, p.getEyePosition(), was.getBoundingBox().getCenter()))) {
            was = null;
         }

         Vec3[] ray = CloverAimServer.ray(p);
         Vec3 from = ray != null ? ray[0] : p.getEyePosition();
         Vec3 to = ray != null ? ray[1] : from.add(p.getLookAngle());
         c.stick = MarsAimStickRules.step(c.stick, stickBody(on), aimed.goal(), stickBody(was), from, to);
         c.stickBody = c.stick.target() < 0 ? null : (on != null ? on : was);
         c.stickTick = t;
         return c.stick.point();
      }
   }

   @Nullable
   private static MarsAimStickRules.Body stickBody(@Nullable LivingEntity e) {
      return e == null ? null : new MarsAimStickRules.Body(e.getId(), e.position(), e.getBoundingBox());
   }

   private static double castRange(CloverMarsCombat.Cast c) {
      if (c.id.equals("mars_harpe")) {
         return MarsSkillRules.harpeRange(c.page.range(), c.build);
      } else {
         return c.page.range() > 0.0 ? c.page.range() : 8.0;
      }
   }

   private static Vec3 harpeAnchor(LivingEntity v) {
      return v.getBbHeight() < 1.5 ? v.position().add(0.0, v.getBbHeight() * 0.5 - 1.0, 0.0) : v.position();
   }

   private static Vec3 aimAt(CloverMarsCombat.Cast c, Vec3 raw) {
      LivingEntity f = c.state.owner;
      double range = castRange(c);
      if (!c.id.equals("mars_harpe")) {
         double dx = raw.x - f.getX();
         double dz = raw.z - f.getZ();
         double dist = Math.hypot(dx, dz);
         double u = Math.min(1.0, range / Math.max(1.0E-5, dist));
         double y = f.getY() + Math.clamp(raw.y - f.getY(), -range, range) * u;
         Vec3 probe = new Vec3(f.getX() + dx * u, y + 0.02, f.getZ() + dz * u);
         Vec3 aim = new Vec3(probe.x, CloverCastService.ground(f.level(), probe), probe.z);

         for (LivingEntity target : f.level().getEntitiesOfClass(LivingEntity.class, new AABB(raw, raw).inflate(0.12), v -> enemy(f, v))) {
            if (dist <= range + 0.5) {
               return target.position();
            }
         }

         return aim;
      } else {
         double d3 = raw.distanceTo(f.position());
         if (f instanceof ServerPlayer player && d3 <= range + 0.5) {
            DrillProp prop = QuestTargets.practiceTarget(player, raw);
            if (prop != null) {
               return CloverMarsGeometry.aimed3d(f.position(), prop.getBoundingBox().getCenter().subtract(0.0, 1.0, 0.0), range);
            }
         }

         Vec3 eye = f.getEyePosition();
         Vec3[] ray = f instanceof ServerPlayer playerx ? CloverAimServer.ray(playerx) : null;
         Vec3 from = ray != null ? ray[0] : eye;
         Vec3[] starts = from.equals(eye) ? new Vec3[]{eye} : new Vec3[]{eye, from};
         double maxSeg = range + 1.5;
         Vec3[] clipped = new Vec3[starts.length];
         AABB lanes = null;

         for (int k = 0; k < starts.length; k++) {
            Vec3 segEnd = starts[k].distanceTo(raw) > maxSeg ? starts[k].add(raw.subtract(starts[k]).normalize().scale(maxSeg)) : raw;
            BlockHitResult hit = SpellClip.clip(f.level(), starts[k], segEnd, f);
            clipped[k] = hit.getType() == Type.MISS ? segEnd : hit.getLocation();
            AABB box = new AABB(starts[k], clipped[k]);
            lanes = lanes == null ? box : lanes.minmax(box);
         }

         double pull = 0.85;
         List<LivingEntity> candidates = f.level().getEntitiesOfClass(LivingEntity.class, lanes.inflate(pull), e -> enemy(f, e));
         LivingEntity first = null;
         double nearest = Double.POSITIVE_INFINITY;

         for (LivingEntity v : candidates) {
            if (!(v.position().distanceTo(f.position()) > range + 0.5)) {
               Vec3 center = v.getBoundingBox().getCenter();

               for (int k = 0; k < starts.length; k++) {
                  Vec3 at = CloverMarsGeometry.bladeEntry(starts[k], clipped[k], v.getBoundingBox());
                  if (at != null && eye.distanceToSqr(at) < nearest && visible(f, starts[k], center)) {
                     first = v;
                     nearest = eye.distanceToSqr(at);
                  }
               }
            }
         }

         if (first != null) {
            c.caughtBody = first;
            c.caughtHoldTicks = 3;
            return CloverMarsGeometry.aimed3d(f.position(), harpeAnchor(first), range);
         } else {
            LivingEntity best = null;
            double bestMiss = Double.POSITIVE_INFINITY;
            double bestEye = Double.POSITIVE_INFINITY;

            for (LivingEntity vx : candidates) {
               if (!(vx.position().distanceTo(f.position()) > range + 0.5)) {
                  boolean airOrElevated = !vx.onGround() || Math.abs(vx.getY() - f.getY()) > 0.5;
                  if (airOrElevated) {
                     Vec3 center = vx.getBoundingBox().getCenter();

                     for (int kx = 0; kx < starts.length; kx++) {
                        Vec3 at = CloverMarsGeometry.bodyEntry(starts[kx], clipped[kx], vx.getBoundingBox(), pull);
                        if (at != null && visible(f, starts[kx], center)) {
                           double miss = CloverMarsGeometry.segDistSq(starts[kx], clipped[kx], center);
                           double ed = eye.distanceTo(center);
                           if (miss < bestMiss - 1.0E-6 || Math.abs(miss - bestMiss) <= 1.0E-6 && ed < bestEye) {
                              best = vx;
                              bestMiss = miss;
                              bestEye = ed;
                           }
                        }
                     }
                  }
               }
            }

            if (best != null) {
               c.caughtBody = best;
               c.caughtHoldTicks = 3;
               return CloverMarsGeometry.aimed3d(f.position(), harpeAnchor(best), range);
            } else {
               if (c.caughtBody != null && c.caughtHoldTicks > 0) {
                  LivingEntity held = c.caughtBody;
                  boolean nearRay = false;
                  if (!held.isRemoved() && held.level() == f.level() && enemy(f, held) && held.position().distanceTo(f.position()) <= range + 0.5) {
                     Vec3 center = held.getBoundingBox().getCenter();

                     for (int kxx = 0; kxx < starts.length; kxx++) {
                        if (CloverMarsGeometry.bodyEntry(starts[kxx], clipped[kxx], held.getBoundingBox(), 0.75) != null && visible(f, starts[kxx], center)) {
                           nearRay = true;
                           break;
                        }
                     }
                  }

                  if (nearRay) {
                     c.caughtHoldTicks--;
                     return CloverMarsGeometry.aimed3d(f.position(), harpeAnchor(held), range);
                  }

                  c.caughtBody = null;
                  c.caughtHoldTicks = 0;
               }

               Vec3 rawInRange = eye.distanceTo(raw) > range ? eye.add(raw.subtract(eye).normalize().scale(range)) : raw;
               double groundY = CloverCastService.ground(f.level(), rawInRange.add(0.0, 0.05, 0.0));
               BlockPos below = BlockPos.containing(rawInRange.x, rawInRange.y - 0.1, rawInRange.z);
               BlockPos above = BlockPos.containing(rawInRange.x, rawInRange.y + 0.1, rawInRange.z);
               boolean onFloor = f.level().isLoaded(below)
                  && f.level().isLoaded(above)
                  && Math.abs(rawInRange.y - groundY) <= 0.08
                  && !f.level().getBlockState(below).getCollisionShape(f.level(), below).isEmpty()
                  && f.level().getBlockState(above).getCollisionShape(f.level(), above).isEmpty();
               Vec3 anchor = onFloor ? rawInRange : rawInRange.subtract(0.0, 1.0, 0.0);
               return CloverMarsGeometry.aimed3d(f.position(), anchor, range);
            }
         }
      }
   }

   public static boolean cast(ServerPlayer p, String id) {
      if (holds(p)
         && CloverMarsKit.isPage(id)
         && CloverPages.unlocked(p, id)
         && p.isAlive()
         && !p.isSpectator()
         && !p.isPassenger()
         && !CloverMagnaCombat.isCaged(p)
         && !CloverNoelleCombat.cannotCast(p)
         && HitStun.canAct(p)) {
         CloverMarsCombat.State s = state(p);
         long t = now(p);
         settle(s, t);
         if (id.equals("mars_heavy_armored_titan") && s.titan != null) {
            end(s.titan, -1);
            sync(s);
            return true;
         } else if (t < s.busy || s.titan != null || CloverModeService.active(p.getUUID())) {
            return false;
         } else if (id.equals("mars_laevateinn") && s.sword != null) {
            return swing(s.sword, p.isShiftKeyDown());
         } else if (CloverMana.refusal(p, id) == CloverCastRules.Refusal.NONE
            && !(CloverMarsKit.cooldownLeft(p, id, 0.0F) > 0.0F)
            && s.cooldowns.getOrDefault(id, 0L) <= t
            && (!id.equals("mars_heavy_armored_titan") || s.facets >= CloverMarsKit.page(id).facets())) {
            if (!id.equals("mars_heavy_armored_titan") || CloverModeService.canBeginMode(p, InteractionHand.MAIN_HAND) && room(p)) {
               double cost = CloverMana.cost(p, id);
               if (cost > 0.0) {
                  CloverMana.drain(p, cost);
               }

               CloverComboService.stop(p);
               if (id.equals("mars_heavy_armored_titan")) {
                  s.facets = Math.max(0, s.facets - CloverMarsKit.page(id).facets());
                  if (s.facets == 0) {
                     s.skills.onFacetsExpired();
                  }
               }

               startCast(s, id, t, null);
               int cooldown = CloverMarsKit.cooldown(p, id);
               s.cooldowns.put(id, t + cooldown);
               p.getCooldowns().addCooldown(BlockClover.id(id), cooldown);
               return true;
            } else {
               return false;
            }
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   private static void startCast(CloverMarsCombat.State s, String id, long t, @Nullable Supplier<Vec3> directedAim) {
      CloverMarsCombat.Cast c = new CloverMarsCombat.Cast(s, id, t, directedAim);
      s.casts.add(c);
      s.busy = t + c.page.busyTo();
      c.emit("cast", -1, null, c.aim);
      sync(s);
   }

   public static boolean npcCast(LivingEntity owner, String id, Supplier<Vec3> aim) {
      if (!(owner instanceof Player)
         && owner.level() instanceof ServerLevel
         && CloverMarsKit.isPage(id)
         && owner.isAlive()
         && HitStun.canAct(owner)
         && !CloverMagnaCombat.isCaged(owner)
         && !CloverNoelleCombat.cannotCast(owner)) {
         CloverMarsCombat.State s = state(owner);
         long t = now(owner);
         settle(s, t);
         if (t < s.busy || s.titan != null) {
            return false;
         } else if (id.equals("mars_laevateinn") && s.sword != null) {
            s.sword.directedAim = aim;
            return swing(s.sword, false);
         } else if (t >= s.cooldowns.getOrDefault(id, 0L)
            && (!id.equals("mars_heavy_armored_titan") || s.facets >= CloverMarsKit.page(id).facets() && room(owner))) {
            if (id.equals("mars_heavy_armored_titan")) {
               s.facets = Math.max(0, s.facets - CloverMarsKit.page(id).facets());
               if (s.facets == 0) {
                  s.skills.onFacetsExpired();
               }
            }

            s.cooldowns.put(id, t + CloverMarsKit.page(id).cooldown());
            startCast(s, id, t, aim);
            return true;
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   public static boolean npcDismount(LivingEntity owner) {
      CloverMarsCombat.State s = STATES.get(owner);
      if (s != null && s.titan != null) {
         end(s.titan, -1);
         sync(s);
         return true;
      } else {
         return false;
      }
   }

   private static boolean room(LivingEntity e) {
      return !e.level().getBlockCollisions(e, AABB.ofSize(e.position().add(0.0, 2.7F, 0.0), 6.2F, 5.4F, 6.2F).deflate(0.01)).iterator().hasNext();
   }

   public static void dimensions(Size event) {
      if (event.getEntity() instanceof LivingEntity p && p.hasData(CloverAttachments.MARS_STATUS) && CloverMarsStatus.of(p).titanEnd() > 0L) {
         event.setNewSize(EntityDimensions.scalable(6.2F, 5.4F).withEyeHeight(event.getNewSize().eyeHeight()));
      }
   }

   public static boolean toggle(ServerPlayer p) {
      return cast(p, "mars_heavy_armored_titan");
   }

   public static boolean defend(ServerPlayer player, int action, int strafe, int forward) {
      return defend(player, action, strafe, forward, Float.NaN);
   }

   public static boolean defend(ServerPlayer player, int action, int strafe, int forward, float clientYaw) {
      if (action == 0) {
         CloverMarsCombat.State existing = STATES.get(player);
         if (existing != null && existing.guarding) {
            endGuard(existing);
            sync(existing);
            return true;
         } else {
            return false;
         }
      } else if ((action == 1 || action == 2)
         && Math.abs(strafe) <= 1
         && Math.abs(forward) <= 1
         && holds(player)
         && player.isAlive()
         && !player.isSpectator()
         && !player.isPassenger()
         && CloverPages.free(player)
         && !CloverNoelleCombat.cannotCast(player)
         && !CloverMagnaCombat.isCaged(player)) {
         CloverMarsCombat.State s = state(player);
         long t = now(player);
         if (action == 1) {
            if (!s.guarding && s.guardPressed != t) {
               s.guarding = true;
               s.guardPressed = t;
               HitStun.guard(player, t + 2L);
               sync(s);
               return true;
            } else {
               return false;
            }
         } else if (t >= s.dodgeReady && CloverMarsStatus.of(player).speed() == 1.0F && !inCastMotionWindow(s, t) && s.titan == null) {
            Vec3 dir = new Vec3(strafe == 0 && forward == 0 ? 1.0 : strafe, 0.0, -forward).normalize();
            float yaw = CloverDefaultDodge.travelYaw(player, clientYaw);
            s.dodge = CloverMarsGeometry.world(Vec3.ZERO, yaw, dir).scale(CloverMarsKit.DATA.combat().dodgeSpeed());
            int ticks = CloverMarsKit.DATA.combat().dodgeTicks();
            s.dodgeEnd = t + ticks;
            s.dodgeReady = t + CloverMarsKit.DATA.combat().dodgeCooldown();
            CloverDodgePayload.send(player, t, strafe, forward, ticks, s.dodge.scale(ticks), yaw);
            dodge(s, t);
            return true;
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   private static void endGuard(CloverMarsCombat.State s) {
      if (s.guarding) {
         s.guarding = false;
         HitStun.guard(s.owner, 0L);
      }
   }

   private static void dodge(CloverMarsCombat.State s, long t) {
      if (s.owner instanceof ServerPlayer p && t < s.dodgeEnd && s.dodge != Vec3.ZERO && s.lastDodgeStep != t) {
         s.lastDodgeStep = t;
         if (p.level().isLoaded(BlockPos.containing(p.position().add(s.dodge)))) {
            Vec3 from = p.position();
            p.move(MoverType.SELF, s.dodge);
            if (p.position().distanceToSqr(from) > 1.0E-7) {
               p.connection
                  .teleport(
                     new PositionMoveRotation(p.position(), new Vec3(0.0, p.getDeltaMovement().y, 0.0), 0.0F, 0.0F), Set.of(Relative.Y_ROT, Relative.X_ROT)
                  );
            }
         }
      }
   }

   public static boolean punch(LivingEntity p) {
      if ((!(p instanceof Player) || holds(p)) && p.isAlive() && !p.isSpectator() && HitStun.canAct(p)) {
         CloverMarsCombat.State s = STATES.get(p);
         if (s == null) {
            return false;
         } else {
            settle(s, now(p));
            return s.titan != null && now(p) >= s.busy && swing(s.titan, false);
         }
      } else {
         return false;
      }
   }

   public static boolean mounted(LivingEntity e) {
      CloverMarsCombat.State s = STATES.get(e);
      return s != null && s.titan != null;
   }

   @Nullable
   public static CloverMarsCombat.TitanCommand titanCommand(LivingEntity rider) {
      CloverMarsCombat.State state = STATES.get(rider);
      if (state != null && state.titan != null) {
         CloverMarsCombat.Cast titan = state.titan;
         long start = titan.windup < 0L ? -1L : titan.windup - titan.page.windup()[titan.step];
         return new CloverMarsCombat.TitanCommand(start < 0L ? -1 : titan.step, start, now(rider) >= state.busy && start < 0L);
      } else {
         return null;
      }
   }

   private static boolean swing(CloverMarsCombat.Cast c, boolean empower) {
      if (c.windup >= 0L) {
         return false;
      } else {
         refreshAim(c);
         c.step = c.next;
         c.offered = empower;
         c.windup = now(c.state.owner) + c.page.windup()[c.step];
         c.release = c.windup + c.page.recovery()[c.step];
         c.state.busy = c.release;
         if (c.id.equals("mars_laevateinn")) {
            c.expire = c.release + c.page.window();
         }

         c.emit("swing", c.step, null, c.aim);
         sync(c.state);
         return true;
      }
   }

   private static void commit(CloverMarsCombat.Cast c, long t) {
      CloverMarsCombat.State s = c.state;
      refreshAim(c);
      c.committed = true;
      if (c.id.equals("mars_nemean_armor")) {
         s.armor = c;
      }

      if (c.id.equals("mars_laevateinn")) {
         s.sword = c;
      }

      if (c.id.equals("mars_heavy_armored_titan")) {
         if (!room(s.owner)) {
            cancel(c);
            return;
         }

         if (s.sword != null) {
            end(s.sword, -1);
         }

         if (s.armor != null) {
            end(s.armor, -1);
         }

         s.titan = c;
         c.previousFeet = s.owner.position();
      }

      c.maxHp = c.id.equals("mars_nemean_armor")
         ? (float)PartyLevel.projectBonus(c.state.owner, c.page.hp(), MarsSkillRules.armorIntegrity((double)c.page.hp(), c.build))
         : c.page.hp();
      c.hp = c.maxHp;
      c.expire = t + (c.id.equals("mars_laevateinn") ? c.page.window() : c.page.duration());
      if (c.id.equals("mars_nemean_armor")) {
         double bank = s.skills.onArmorFormed(c.build, t);
         c.hp = c.hp + (float)(bank * PartyLevel.bonusStrength(s.owner));
         if (bank > 0.0 && s.owner instanceof ServerPlayer sp) {
            CloverSkills.cue(sp, "split_the_seam", sp, new SkillCue(20, sp.getBoundingBox().getCenter(), c.yaw, true, Map.of()));
         }
      }

      c.emit(c.id.equals("mars_harpe") ? "lock" : "release", -1, null, c.aim);
      if (c.id.equals("mars_talos_puppet_cluster")) {
         order(c);
      }
   }

   private static void end(CloverMarsCombat.Cast c, int reason) {
      if (c.off < 0L && !c.ended) {
         CloverMarsCombat.State s = c.state;
         c.off = now(s.owner);
         c.origin = s.owner.position();
         c.windup = -1L;
         c.release = -1L;
         if (s.titan == c) {
            s.titan = null;
            s.busy = c.off + 18L;
         } else if (s.sword == c) {
            s.sword = null;
            s.busy = Math.min(s.busy, c.off);
         } else if (s.armor == c) {
            s.armor = null;
         }

         c.emit("off", reason, null, c.origin);
      }
   }

   private static void cancel(CloverMarsCombat.Cast c) {
      CloverMarsCombat.State s = c.state;
      if (c.id.equals("mars_heavy_armored_titan")) {
         s.facets = Math.min(CloverMarsKit.DATA.facets().cap(), s.facets + c.page.facets());
      }

      if (s.owner instanceof ServerPlayer p) {
         int remaining = (int)Math.max(1L, c.start + CloverMarsKit.cooldown(p, c.id) / 2 - now(p));
         s.cooldowns.put(c.id, now(p) + remaining);
         p.getCooldowns().addCooldown(BlockClover.id(c.id), remaining);
      }

      c.emit("cancel", -1, null, s.owner.position());
      c.ended = true;
      s.busy = now(s.owner);
   }

   public static void interrupted(LivingEntity e) {
      CloverMarsCombat.State s = STATES.get(e);
      if (s != null) {
         endGuard(s);
         s.dodgeEnd = 0L;

         for (CloverMarsCombat.Cast c : List.copyOf(s.casts)) {
            if (!c.ended && c.off < 0L) {
               if (!c.committed && now(e) < c.start + c.page.commit()) {
                  cancel(c);
               } else if (c.id.equals("mars_laevateinn") && c.windup > now(e)) {
                  c.emit("interrupt", c.step, null, e.position());
                  c.windup = c.release = -1L;
                  s.busy = now(e);
               }
            }
         }

         sync(s);
      }
   }

   private static long facetEnd(CloverMarsCombat.State s) {
      return s.facets > 0 ? s.lastCombat + CloverMarsKit.DATA.facets().expire() : 0L;
   }

   private static boolean facet(CloverMarsCombat.State s) {
      s.lastCombat = now(s.owner);
      if (s.facets >= CloverMarsKit.DATA.facets().cap()) {
         if (s.owner instanceof ServerPlayer sp) {
            double refund = MarsSkillRules.overflowMana(CloverSkills.of(sp));
            if (refund > 0.0) {
               refundMana(sp, refund);
               CloverSkills.cue(sp, "crystal_debt_mana", sp, new SkillCue(10, sp.getBoundingBox().getCenter(), sp.getYRot(), true, Map.of()));
            }
         }

         return false;
      } else {
         s.facets++;
         return true;
      }
   }

   private static void refundMana(ServerPlayer p, double amount) {
      if (!(amount <= 0.0)) {
         CloverMana.restore(p, CloverMana.current(p) + amount);
      }
   }

   private static void releaseCast(CloverMarsCombat.Cast c) {
      c.state.skills.clearHarpeCast(c.start);
      if (c.state.owner instanceof ServerPlayer p) {
         CloverSkills.endCast(p, c.castId);
      }
   }

   private static void settle(CloverMarsCombat.State s, long t) {
      for (CloverMarsCombat.Cast c : List.copyOf(s.casts)) {
         if (c.off < 0L && !c.ended) {
            if (!c.committed && t >= c.start + c.page.commit()) {
               commit(c, t);
            }

            if (!c.ended && c.off < 0L) {
               if (c.release >= 0L && t >= c.release) {
                  c.windup = c.release = -1L;
                  if (c.id.equals("mars_laevateinn") && c.step == 2) {
                     end(c, -1);
                  } else {
                     c.next = (c.step + 1) % 3;
                  }
               }

               if ((s.armor == c || s.sword == c || s.titan == c) && t >= c.expire) {
                  end(c, -1);
               }
            }
         }
      }
   }

   static void tick() {
      PROTECTED.clear();

      for (CloverMarsCombat.State s : List.copyOf(STATES.values())) {
         LivingEntity owner = s.owner;
         if (owner.isAlive() && !owner.isRemoved() && (!(owner instanceof ServerPlayer p) || !p.isSpectator())) {
            if (owner instanceof ServerPlayer && !holds(owner)) {
               stow(s);
            }

            long t = now(owner);
            settle(s, t);
            if (s.guarding) {
               HitStun.guard(owner, t + 2L);
            }

            dodge(s, t);
            if (s.facets > 0 && t >= facetEnd(s)) {
               s.facets = 0;
               s.skills.onFacetsExpired();
            }

            for (CloverMarsCombat.Cast c : List.copyOf(s.casts)) {
               int age = (int)(t - c.start);
               if (!c.ended) {
                  CloverStats.recordSpell(owner);
                  if (c.off >= 0L) {
                     if (t - c.off >= c.page.beat("end") - c.page.beat("dissipate")) {
                        c.ended = true;
                     }
                  } else if (!c.id.equals("mars_harpe")) {
                     if (c.id.equals("mars_talos_puppet_cluster")) {
                        if (c.committed) {
                           puppets(c, age);
                        }

                        if (age == c.page.beat("dissipate")) {
                           end(c, -1);
                        }
                     } else if (c.windup >= 0L) {
                        if (t == c.windup - 12L) {
                           Vec3 tell = c.id.equals("mars_heavy_armored_titan") ? titanPoint(c) : c.aim;
                           c.emit("tell", c.step, null, c.id.equals("mars_heavy_armored_titan") ? onGround(c, tell) : tell);
                        }

                        if (t == c.windup) {
                           strike(c);
                        }
                     } else if (s.titan == c) {
                        Vec3 pos = owner.position();
                        double d = Math.hypot(pos.x - c.previousFeet.x, pos.z - c.previousFeet.z);
                        c.previousFeet = pos;
                        if (d < 1.5 && owner.onGround()) {
                           c.walked += d;
                        }

                        if (c.walked >= CloverMarsGeometry.stride()) {
                           c.walked = c.walked % CloverMarsGeometry.stride();
                           c.origin = pos;
                           c.yaw = owner.getYRot();
                           c.emit("plant", c.foot++ % 2, null, pos);
                        }
                     }
                  } else {
                     if (!c.committed) {
                        refreshAim(c);
                     }

                     if (c.committed) {
                        harpe(c, age);
                     }

                     int lastLaunch = c.page.commit() + c.bladeAim.length - 1;
                     if (age >= c.page.tell() && age <= lastLaunch) {
                        boolean changed = c.told == null || !c.told.equals(c.aim);
                        boolean lockNow = age == lastLaunch;
                        if (changed || c.toldMoving || lockNow) {
                           c.told = c.aim;
                           c.toldMoving = changed && !lockNow;
                           c.send("tell", -1, null, c.aim, t);
                        }
                     }

                     if (age >= c.page.beat("end")) {
                        c.ended = true;
                     }
                  }
               }
            }

            for (CloverMarsCombat.Cast cx : s.casts) {
               if (cx.ended) {
                  releaseCast(cx);
               }
            }

            s.casts.removeIf(cxx -> cxx.ended);
            s.cooldowns.values().removeIf(end -> end <= t);
            upkeepSkills(s, t);
            sync(s);
            if (!s.guarding
               && t >= s.dodgeReady
               && s.facets == 0
               && s.casts.isEmpty()
               && s.cooldowns.isEmpty()
               && s.busy <= t
               && !s.skills.hasReturnStroke(t)
               && !s.skills.hasStoneHeelCharge()) {
               STATES.remove(owner);
            }
         } else {
            forget(owner);
         }
      }

      MarsThreat.tick();
   }

   private static void stow(CloverMarsCombat.State s) {
      endGuard(s);
      s.dodgeEnd = 0L;

      for (CloverMarsCombat.Cast c : s.casts) {
         if (!c.ended && c.off < 0L) {
            if (!c.committed) {
               cancel(c);
            } else if (c == s.titan || c == s.armor || c == s.sword) {
               end(c, -1);
            }
         }
      }

      if (s.owner instanceof ServerPlayer sp && !"mars".equals(CloverSkills.of(sp).book())) {
         s.skills.clearBookSwap();
      }
   }

   private static Vec3 onGround(CloverMarsCombat.Cast c, Vec3 pos) {
      return new Vec3(pos.x, CloverCastService.ground(c.state.owner.level(), pos.add(0.0, 0.1, 0.0)), pos.z);
   }

   private static void upkeepSkills(CloverMarsCombat.State s, long t) {
      if (s.owner instanceof ServerPlayer sp) {
         SkillBuild liveBuild = CloverSkills.of(sp);
         boolean marsBook = "mars".equals(liveBuild.book());
         if (!marsBook && (s.skills.hasReturnStroke(t) || s.skills.hasStoneHeelCharge())) {
            s.skills.clearBookSwap();
         }

         CloverMarsCombat.Cast armor = s.armor;
         long suitId = armor != null ? armor.start : Long.MIN_VALUE;
         SkillBuild armorBuild = armor != null ? armor.build : liveBuild;
         MarsSkillRules.BuildView armorView = MarsSkillRules.BuildView.of(armorBuild);
         Set<String> covered = armor == null || !armorView.active("shoulder_to_shoulder") && !armorView.active("second_rank")
            ? Set.of()
            : cachedCover(s, suitId, t);
         MarsSkillRules.CoverPulseKind pulse = s.skills.stepCoverPulse(armorView, suitId, covered);
         if (armor != null && pulse != MarsSkillRules.CoverPulseKind.NONE) {
            String kind = pulse == MarsSkillRules.CoverPulseKind.LEAVE ? "cover_leave" : "cover_pulse";
            CloverSkills.cue(
               sp, kind, sp, new SkillCue(18, sp.position(), sp.getYRot(), false, Map.of("at", Long.toString(t), "cast", Long.toString(armor.start)))
            );
         }
      }
   }

   private static Set<String> cachedCover(CloverMarsCombat.State s, long suitId, long t) {
      if (MarsSkillRules.coverScanDue(t, s.coverScanAt, suitId, s.coverScanSuit)) {
         s.coverCache = coveredAllies(s);
         s.coverScanAt = t;
         s.coverScanSuit = suitId;
      }

      return s.coverCache;
   }

   private static Set<String> coveredAllies(CloverMarsCombat.State s) {
      LivingEntity f = s.owner;
      if (s.armor != null && f.isAlive()) {
         MarsSkillRules.CoverSpec cov = MarsSkillRules.coverGeometry(s.armor.page, s.armor.build);
         AABB allyBox = new AABB(f.position(), f.position()).inflate(cov.range() + 1.0, 2.5, cov.range() + 1.0);
         List<LivingEntity> allies = f.level().getEntitiesOfClass(LivingEntity.class, allyBox, v -> v != f && v.isAlive() && CloverLotusCombat.ally(f, v));
         if (allies.isEmpty()) {
            return Set.of();
         } else {
            AABB foeBox = new AABB(f.position(), f.position()).inflate(24.0, 8.0, 24.0);
            List<LivingEntity> foes = f.level().getEntitiesOfClass(LivingEntity.class, foeBox, e -> enemy(f, e));
            Set<String> out = new HashSet<>();

            for (LivingEntity ally : allies) {
               for (LivingEntity foe : foes) {
                  if (MarsThreat.targeting(foe, ally) && cover(s, ally, foe)) {
                     out.add(ally.getStringUUID());
                     break;
                  }
               }
            }

            return out;
         }
      } else {
         return Set.of();
      }
   }

   private static boolean isGuardingFrontally(LivingEntity victim, Vec3 from) {
      CombatState st = CombatState.peek(victim);
      long now = now(victim);
      if (st != null && WardRules.live(st.ward, now)) {
         return true;
      } else {
         double dx = from.x - victim.getX();
         double dz = from.z - victim.getZ();
         boolean shield = st != null && HitStun.shielded(victim) && CombatRules.faces(victim.getYHeadRot(), dx, dz, st.shieldArc);
         boolean front = CombatRules.faces(victim.getYHeadRot(), dx, dz, CombatTable.get().guard().arc());
         boolean sword = front && victim instanceof ServerPlayer p && CloverSwordGuard.state(p).defends(now);
         return shield || sword || front && HitStun.guarding(victim);
      }
   }

   private static boolean isHitFromBack(LivingEntity victim, LivingEntity attacker) {
      double yawRad = Math.toRadians(victim.yBodyRot);
      return MarsSkillRules.hitFromBack(victim.getX(), victim.getZ(), -Math.sin(yawRad), Math.cos(yawRad), attacker.getX(), attacker.getZ());
   }

   private static boolean hit(CloverMarsCombat.Cast c, LivingEntity target, double amount, int stun, int step, Vec3 pos) {
      return hit(c, target, amount, 0.0, stun, step, pos, 0);
   }

   private static boolean hit(CloverMarsCombat.Cast c, LivingEntity target, double amount, double flatBonus, int stun, int step, Vec3 pos, int harpeContact) {
      LivingEntity f = c.state.owner;
      float before = target.getHealth() + target.getAbsorptionAmount();
      long guarded = CombatState.guardedBlows(target);
      double base = amount * CloverMagnaCombat.power(f);
      float strikeDamage;
      if (flatBonus > 0.0) {
         float focus = RoadTrinkets.spellHit(f, c.id, 1.0F);
         strikeDamage = (float)(base + flatBonus / Math.max(1.0E-6F, focus));
      } else {
         strikeDamage = (float)base;
      }

      boolean landed = Combat.strike(f, target, new Strike(strikeDamage, stun, 0.0, Strike.Kind.MOVE, 0.0, c.origin), c.id, c.start);
      float after = target.getHealth() + target.getAbsorptionAmount();
      double dealt = Math.max(0.0, (double)(before - after));
      boolean unblocked = landed && CombatState.guardedBlows(target) == guarded && dealt > 0.0;
      c.emit(unblocked ? "hit" : "miss", step, target, pos);
      if (c.id.equals("mars_harpe")) {
         c.harpeTargets.put(target.getStringUUID(), target);
         boolean first = unblocked && c.earned == 0;
         boolean facetEarned = false;
         if (first) {
            facetEarned = facet(c.state);
            c.earned++;
         }

         MarsSkillRules.HarpeLandedResult post = c.state
            .skills
            .onHarpeLanded(c.build, now(f), c.start, target.getStringUUID(), harpeContact, unblocked, first, facetEarned, dealt);
         if (post.provokedTarget() != null && post.provocation() != null) {
            applyProvocation(c, target, post.provocation());
         }
      }

      return unblocked;
   }

   private static void applyProvocation(CloverMarsCombat.Cast c, LivingEntity target, MarsSkillRules.ProvocationSpec spec) {
      LivingEntity f = c.state.owner;
      int ticks = MarsThreat.provoke(target, f, spec.durationTicks(), spec.bossTicks(), spec.pvpReducePct());
      if (ticks > 0 && f instanceof ServerPlayer sp) {
         String castTag = Long.toString(c.start);
         boolean back = isHitFromBack(target, f);
         Map<String, String> data = back ? Map.of("back", "1", "cast", castTag) : Map.of("cast", castTag);
         CloverSkills.cue(sp, "crystal_provocation", target, new SkillCue(ticks, target.getBoundingBox().getCenter(), c.yaw, false, data));
      }
   }

   private static void aimBlade(CloverMarsCombat.Cast c, int i) {
      if (i == 0) {
         c.armoredLaunch = c.state.armor != null;
      }

      if (i > 0) {
         Vec3 want = aimAt(c, rawAim(c));
         double range = castRange(c);
         double turn = MarsSkillRules.harpeTurn(c.page.turn(), c.build);
         Vec3 next = CloverMarsGeometry.track(c.origin, c.yaw, c.aim, want, range, turn);
         if (WarningRules.takes(next.distanceTo(c.aim), c.page.commit() + i, c.page.commit() + c.bladeAim.length - 1)) {
            c.aim = next;
         }
      }

      c.bladeAim[i] = c.aim;
      c.emit("aim", i, null, c.aim);
   }

   private static void harpe(CloverMarsCombat.Cast c, int age) {
      LivingEntity f = c.state.owner;
      double reach = CloverMarsGeometry.bladeRadius();
      double ring = CloverMarsGeometry.hitRadius();

      for (int i = 0; i < 10; i++) {
         int launch = c.page.commit() + i;
         int contact = c.page.beat("impact") + i;
         if (!c.resolved[i] && age >= launch) {
            int at = Math.min(age, contact);
            if (c.bladeAim[i] == null) {
               aimBlade(c, i);
            }

            Vec3 aim = c.bladeAim[i];
            Vec3 p = CloverMarsGeometry.world(c.origin, c.yaw, CloverMarsGeometry.harpe(i, at, CloverMarsGeometry.local(c.origin, c.yaw, aim)));
            if (c.lastBlade[i] == null) {
               c.emit("release", i, null, p);
               c.lastBlade[i] = p;
            }

            Vec3 from = c.lastBlade[i];
            if (from != null) {
               BlockHitResult wall = SpellClip.clip(f.level(), from, p, f);
               boolean blocked = wall.getType() != Type.MISS;
               Vec3 stop = blocked ? wall.getLocation() : p;
               double nearest = blocked ? from.distanceToSqr(stop) : Double.POSITIVE_INFINITY;
               LivingEntity contactEntity = null;
               Vec3 contactPos = null;

               for (LivingEntity v : f.level()
                  .getEntitiesOfClass(LivingEntity.class, new AABB(from, stop).inflate(at == contact ? ring + reach : reach), e -> enemy(f, e))) {
                  AABB box = v.getBoundingBox().inflate(reach);
                  Vec3 crossing = CloverMarsGeometry.bladeEntry(from, stop, v.getBoundingBox());
                  if (crossing == null
                     && !blocked
                     && at == contact
                     && Math.hypot(v.getX() - aim.x, v.getZ() - aim.z) <= ring
                     && p.y >= box.minY
                     && p.y <= box.maxY
                     && visible(f, p, v.getBoundingBox().getCenter())) {
                     crossing = p;
                  }

                  if (crossing != null && from.distanceToSqr(crossing) < nearest) {
                     nearest = from.distanceToSqr(crossing);
                     contactEntity = v;
                     contactPos = crossing;
                  }
               }

               DrillProp propHit = null;
               boolean terminalContact = false;
               if (f instanceof ServerPlayer player) {
                  Vec3 end = contactPos == null ? stop : contactPos;
                  QuestTargets.PathContact plate = QuestTargets.firstPathContact(player, from, end, reach);
                  if (plate != null) {
                     propHit = plate.prop();
                     contactPos = plate.point();
                     contactEntity = null;
                  } else if (!blocked && at == contact && contactEntity == null) {
                     AABB area = new AABB(p, p).inflate(ring, reach, ring);

                     for (DrillProp prop : QuestTargets.candidates(player, area)) {
                        AABB boxx = prop.getBoundingBox().inflate(reach);
                        if (!(p.y < boxx.minY)
                           && !(p.y > boxx.maxY)
                           && HitShapes.disc(aim, ring, boxx)
                           && prop.visibleFrom(player, p)
                           && (propHit == null || boxx.distanceToSqr(p) < propHit.getBoundingBox().distanceToSqr(p))) {
                           propHit = prop;
                        }
                     }

                     if (propHit != null) {
                        contactPos = p;
                        terminalContact = true;
                     }
                  }
               }

               Vec3 end = contactPos == null ? stop : contactPos;
               Vec3 shield = CloverNoelleCombat.intercept(f, from, end, "light");
               if (shield != null) {
                  c.emit("miss", i, null, shield);
                  c.resolved[i] = true;
               } else if (SpellCancel.missilesInPlay(f) && interceptedBlade(c, i, from, end, from.distanceTo(p))) {
                  c.resolved[i] = true;
               } else {
                  c.lastBlade[i] = p;
                  if (propHit != null && f instanceof ServerPlayer playerx) {
                     if (QuestTargets.onSpellContact(playerx, propHit)) {
                        MoveHits.reportPractice(playerx, "mars_harpe", terminalContact ? "terminal" : "path", propHit);
                     }

                     c.emit("hit", i, null, contactPos);
                     c.resolved[i] = true;
                  } else if (contactEntity != null) {
                     int count = c.state.skills.nextHarpeContact(c.start, contactEntity.getStringUUID());
                     boolean unblockedPre = !isGuardingFrontally(contactEntity, f.position());
                     boolean back = isHitFromBack(contactEntity, f);
                     MarsSkillRules.HarpeHitResult pre = c.state
                        .skills
                        .onHarpeHit(
                           c.build,
                           c.start,
                           contactEntity.getStringUUID(),
                           count,
                           unblockedPre,
                           c.armoredLaunch,
                           new double[]{contactPos.x, contactPos.y, contactPos.z},
                           back
                        );
                     if (f instanceof ServerPlayer sp) {
                        String castTag = Long.toString(c.start);

                        for (MarsSkillRules.FacetMark mark : pre.marks()) {
                           Map<String, String> data = mark.back() ? Map.of("back", "1", "cast", castTag) : Map.of("cast", castTag);
                           CloverSkills.cue(sp, mark.node(), contactEntity, new SkillCue(mark.ticks(), contactPos, c.yaw, false, data));
                        }
                     }

                     if (i == c.resolved.length - 1) {
                        HitFeelKey.lastContact(c.state.owner);
                     }

                     hit(c, contactEntity, c.page.damage(0), pre.bonusHp(), CloverMarsKit.DATA.combat().stun(), i, contactPos, count);
                     c.resolved[i] = true;
                  } else if (blocked || at == contact) {
                     c.emit("miss", i, null, stop);
                     c.resolved[i] = true;
                  }
               }
            }
         }
      }

      if (!c.volleyEnded) {
         boolean allDone = true;

         for (boolean r : c.resolved) {
            if (!r) {
               allDone = false;
               break;
            }
         }

         if (allDone) {
            c.volleyEnded = true;
            long t = now(f);
            CloverMarsCombat.Cast suit = c.state.armor;
            MarsSkillRules.VolleyEndResult endRes = c.state.skills.onHarpeVolleyEnd(c.build, t, c.start, suit != null && suit.hp > 0.0F, id -> {
               LivingEntity e = c.harpeTargets.get(id);
               return e != null && e.isAlive() && !e.isRemoved() && e.level() == f.level() ? f.position().distanceTo(e.position()) : Double.POSITIVE_INFINITY;
            });
            if (endRes.harvested()) {
               boolean glint = true;
               if (endRes.mendIntegrity() > 0.0 && suit != null) {
                  double mend = endRes.mendIntegrity() * PartyLevel.bonusStrength(f);
                  float was = suit.hp;
                  suit.hp = Math.max(suit.hp, (float)Math.min((double)suit.maxHp, suit.hp + mend));
                  glint = suit.hp > was;
                  if (glint) {
                     sync(c.state);
                  }
               }

               if (glint && f instanceof ServerPlayer sp) {
                  CloverSkills.cue(sp, "split_the_seam", sp, new SkillCue(20, sp.getBoundingBox().getCenter(), c.yaw, true, Map.of()));
               }
            }

            if (endRes.cooldownCutTicks() > 0) {
               long curEnd = c.state.cooldowns.getOrDefault("mars_harpe", 0L);
               long nextEnd = Math.max(t, curEnd - endRes.cooldownCutTicks());
               if (nextEnd <= t) {
                  c.state.cooldowns.remove("mars_harpe");
               } else {
                  c.state.cooldowns.put("mars_harpe", nextEnd);
               }

               if (f instanceof ServerPlayer sp) {
                  int rem = (int)Math.max(0L, nextEnd - t);
                  sp.getCooldowns().removeCooldown(BlockClover.id("mars_harpe"));
                  if (rem > 0) {
                     sp.getCooldowns().addCooldown(BlockClover.id("mars_harpe"), rem);
                  }

                  CloverSkills.cue(
                     sp, "ceaseless_blades", sp, new SkillCue(10, sp.getBoundingBox().getCenter(), c.yaw, true, Map.of("cast", Long.toString(c.start)))
                  );
               }
            }

            if (endRes.sweepSpec() != null) {
               for (String targetId : endRes.sweepTargets()) {
                  LivingEntity target = c.harpeTargets.get(targetId);
                  if (target != null) {
                     applyProvocation(c, target, endRes.sweepSpec());
                  }
               }
            }
         }
      }
   }

   private static boolean interceptedBlade(CloverMarsCombat.Cast c, int step, Vec3 from, Vec3 to, double speed) {
      LivingEntity f = c.state.owner;
      ClashContacts.Key key = new ClashContacts.Key(f.getId(), c.id, c.start, step);
      SpellCancel.Contact contact = SpellCancel.missile(f, key, from, to, 0.18, c.page.damage(0) * CloverMagnaCombat.power(f), speed, true);
      if (contact == null) {
         return false;
      } else {
         c.emit("miss", step, contact.holder(), contact.at());
         return true;
      }
   }

   private static void order(CloverMarsCombat.Cast c) {
      LivingEntity f = c.state.owner;
      AABB region = new AABB(c.aim, c.aim).inflate(6.0);
      List<Entity> nearby = new ArrayList<>(
         f.level()
            .getEntitiesOfClass(
               LivingEntity.class,
               region,
               e -> enemy(f, e)
                  && f.distanceToSqr(e) <= c.page.range() * c.page.range()
                  && Math.abs(e.getY() - f.getY()) <= 2.5
                  && flat(e.position(), c.aim) <= 5.5
                  && SpellClip.sees(f, e)
            )
      );
      if (f instanceof ServerPlayer player) {
         for (DrillProp prop : QuestTargets.candidates(player, region)) {
            Vec3 face = prop.getBoundingBox().getCenter();
            if (f.distanceToSqr(face) <= c.page.range() * c.page.range() && flat(face, c.aim) <= 5.5 && prop.visibleFrom(player)) {
               nearby.add(prop);
            }
         }
      }

      nearby.sort(Comparator.<Entity>comparingDouble(e -> flat(e.getBoundingBox().getCenter(), c.aim)).thenComparing(Entity::getUUID));
      Vec3 aim = CloverMarsGeometry.local(c.origin, c.yaw, c.aim);

      for (int i = 0; i < 5; i++) {
         int slot = CloverMarsGeometry.puppetTarget(i);
         Entity target = slot < nearby.size() ? nearby.get(slot) : null;
         LivingEntity v = target instanceof LivingEntity living ? living : null;
         c.victims[i] = v;
         Vec3 local;
         if (target instanceof DrillProp propx) {
            AABB face = propx.getBoundingBox();
            Vec3 center = face.getCenter();
            local = CloverMarsGeometry.local(c.origin, c.yaw, center);
            Vec3 dir = CloverMarsGeometry.puppet(i, local).direction();
            Vec3 approach = CloverMarsGeometry.world(Vec3.ZERO, c.yaw, dir);
            double surface = Math.min(
               face.getXsize() * 0.5 / Math.max(1.0E-8, Math.abs(approach.x)), face.getZsize() * 0.5 / Math.max(1.0E-8, Math.abs(approach.z))
            );
            Vec3 front = center.subtract(approach.scale(surface + 0.02));
            double floor = onGround(c, front).y;
            double near = 0.3 / Math.max(Math.abs(dir.x), Math.abs(dir.z)) + 0.035;
            c.points[i] = new Vec3(center.x, floor, center.z).add(approach.scale(near - surface));
            local = CloverMarsGeometry.local(c.origin, c.yaw, c.points[i]);
         } else {
            local = v != null ? CloverMarsGeometry.local(c.origin, c.yaw, v.position()) : CloverMarsGeometry.fallbackSpot(aim, i);
            c.points[i] = v != null ? v.position() : onGround(c, CloverMarsGeometry.world(c.origin, c.yaw, local));
         }

         c.contacts[i] = CloverMarsGeometry.world(c.origin, c.yaw, CloverMarsGeometry.puppet(i, local).fist());
         c.contacts[i] = c.contacts[i].add(0.0, c.points[i].y - c.origin.y, 0.0);
         c.emit("order", i, v, c.points[i]);
      }
   }

   private static void puppets(CloverMarsCombat.Cast c, int age) {
      for (int i = 0; i < 5; i++) {
         int impact = CloverMarsGeometry.puppetHit(i);
         LivingEntity v = c.victims[i];
         Vec3 p = c.contacts[i];
         if (age == impact - 12) {
            c.emit("swing", i, v, p);
            c.emit("tell", i, v, onGround(c, p));
         }

         if (age == impact) {
            if (v != null
               && enemy(c.state.owner, v)
               && v.level() == c.state.owner.level()
               && !(v.getBoundingBox().distanceToSqr(p) > 0.015625)
               && c.punches.getOrDefault(v.getUUID(), 0) < c.page.targetCap()
               && visible(c.state.owner, c.origin.add(0.0, 1.0, 0.0), p)) {
               boolean disrupt = !c.interrupted
                  && v instanceof Mob
                  && !CloverNoelleCombat.boss(v)
                  && (CloverCastService.casting(v) != null || Tells.left(v) > 0 || CloverComboService.committed(v));
               int stun = !disrupt && !(v instanceof Player) ? -1 : CloverMarsKit.DATA.combat().stun();
               if (hit(c, v, c.page.damage(0), stun, i, p)) {
                  c.punches.merge(v.getUUID(), 1, Integer::sum);
                  c.interrupted |= disrupt;
               }
            } else if (!puppetPracticeImpact(c, i, p)) {
               c.emit("miss", i, null, p);
            }
         }
      }
   }

   private static boolean puppetPracticeImpact(CloverMarsCombat.Cast c, int puppet, Vec3 fist) {
      if (c.state.owner instanceof ServerPlayer player) {
         for (DrillProp prop : QuestTargets.candidates(player, new AABB(fist, fist).inflate(0.126))) {
            if (!(prop.getBoundingBox().distanceToSqr(fist) > 0.015625)
               && prop.visibleFrom(player, c.origin.add(0.0, 1.0, 0.0))
               && c.punches.getOrDefault(prop.getUUID(), 0) < c.page.targetCap()
               && QuestTargets.onSpellContact(player, prop)) {
               c.punches.merge(prop.getUUID(), 1, Integer::sum);
               c.emit("hit", puppet, null, fist);
               return true;
            }
         }

         return false;
      } else {
         return false;
      }
   }

   private static Vec3 titanPoint(CloverMarsCombat.Cast c) {
      return CloverMarsGeometry.world(c.origin, c.yaw, CloverMarsGeometry.titanCenter(c.step));
   }

   private static void strike(CloverMarsCombat.Cast c) {
      boolean titan = c.id.equals("mars_heavy_armored_titan");
      LivingEntity owner = c.state.owner;
      boolean offered = !titan && c.step == 2 && c.offered && c.state.facets > 0;
      boolean confirmed = false;
      boolean connected = false;
      Vec3 center = titan ? titanPoint(c) : c.aim;
      double radius = titan ? CloverMarsGeometry.titanRadius(c.step) : 17.0;
      AABB reach = titan ? new AABB(center, center).inflate(radius + 0.4) : new AABB(c.origin, c.origin).inflate(radius);
      Vec3 localAim = CloverMarsGeometry.local(c.origin, c.yaw, c.aim);

      for (LivingEntity v : owner.level().getEntitiesOfClass(LivingEntity.class, reach, e -> enemy(owner, e))) {
         if (visible(owner, c.origin.add(0.0, 1.0, 0.0), v.getBoundingBox().getCenter())
            && (
               titan
                  ? HitShapes.sphere(center, radius, v.getBoundingBox())
                  : CloverMarsGeometry.swordHits(c.step, c.origin, c.yaw, localAim, v.getBoundingBox())
            )) {
            connected = true;
            if (c.step == c.page.windup().length - 1) {
               HitFeelKey.lastContact(c.state.owner);
            }

            boolean landed = hit(
               c,
               v,
               c.page.damage(c.step) + (offered ? c.page.bonus() : 0),
               CloverMarsKit.DATA.combat().stun(),
               c.step,
               titan ? center : v.getBoundingBox().getCenter()
            );
            confirmed |= landed;
            if (landed && titan && c.step == 2 && !CloverNoelleCombat.boss(v)) {
               Vec3 d = v.position().subtract(c.origin).multiply(1.0, 0.0, 1.0).normalize().scale(c.page.push());
               v.move(MoverType.SELF, d);
               v.hurtMarked = true;
            }
         }
      }

      if (owner instanceof ServerPlayer player) {
         for (DrillProp prop : QuestTargets.candidates(player, reach)) {
            AABB box = prop.getBoundingBox();
            boolean hit = titan ? HitShapes.sphere(center, radius, box) : CloverMarsGeometry.swordHits(c.step, c.origin, c.yaw, localAim, box);
            if (hit
               && prop.visibleFrom(player, c.origin.add(0.0, 1.0, 0.0))
               && (titan ? QuestTargets.onMagicMeleeContact(player, prop) : QuestTargets.onSpellContact(player, prop))) {
               connected = true;
               c.emit("hit", c.step, null, box.getCenter());
            }
         }
      }

      if (!connected) {
         c.emit("miss", c.step, null, center);
      }

      if (confirmed && offered) {
         c.state.facets = Math.max(0, c.state.facets - 1);
         if (c.state.facets == 0) {
            c.state.skills.onFacetsExpired();
         }
      }

      if (c.step == 2) {
         c.emit("ground", c.step, null, onGround(c, center));
      }
   }

   private static double flat(Vec3 a, Vec3 b) {
      return Math.hypot(a.x - b.x, a.z - b.z);
   }

   private static boolean frontal(LivingEntity defender, LivingEntity from) {
      return CombatRules.faces(defender.getYHeadRot(), from.getX() - defender.getX(), from.getZ() - defender.getZ(), CloverMarsKit.DATA.combat().guardArc());
   }

   private static boolean cover(CloverMarsCombat.State s, LivingEntity victim, LivingEntity source) {
      LivingEntity f = s.owner;
      CloverMarsCombat.Cast a = s.armor;
      if (a != null && f.level() == victim.level() && CloverLotusCombat.ally(f, victim) && !(Math.abs(f.getY() - victim.getY()) > 1.8)) {
         MarsSkillRules.CoverSpec cov = MarsSkillRules.coverGeometry(a.page, a.build);
         double yawRad = Math.toRadians(f.getYHeadRot());
         return MarsSkillRules.coversAlly(
               f.getX(),
               f.getZ(),
               -Math.sin(yawRad),
               Math.cos(yawRad),
               victim.getX(),
               victim.getZ(),
               source.getX(),
               source.getZ(),
               CloverMarsKit.DATA.combat().guardArc(),
               cov
            )
            && SpellClip.sees(f, victim);
      } else {
         return false;
      }
   }

   private static boolean isDirectDamage(DamageSource source) {
      return !source.is(DamageTypes.THORNS)
         && !source.is(DamageTypes.INDIRECT_MAGIC)
         && !source.is(DamageTypes.MAGIC)
         && !source.is(DamageTypes.WITHER)
         && !source.is(DamageTypes.ON_FIRE)
         && !source.is(DamageTypes.IN_FIRE)
         && !source.is(DamageTypes.HOT_FLOOR)
         && !source.is(DamageTypes.DRAGON_BREATH)
         && !source.is(DamageTypes.FREEZE)
         && !source.is(DamageTypes.STARVE)
         && !source.is(DamageTypes.DROWN)
         && !source.is(DamageTypes.CRAMMING)
         && !source.is(CloverMagnaCombat.BURN)
         && !source.is(CloverNoelleCombat.DROWN)
         && !source.is(CloverSekkeCombat.VENOM)
         && !source.is(CloverLotusCombat.SMOKE)
         && !source.is(CloverRevchiCombat.REND);
   }

   public static void clearCooldowns(ServerPlayer player) {
      CloverMarsCombat.State s = STATES.get(player);
      if (s != null) {
         s.cooldowns.clear();
         s.dodgeReady = 0L;
      }

      for (String id : CloverMarsKit.ALL) {
         player.getCooldowns().removeCooldown(BlockClover.id(id));
      }
   }

   public static void clearForQa(LivingEntity... actors) {
      for (LivingEntity e : actors) {
         if (e != null) {
            forget(e);
         }
      }
   }

   public static void clearClaimForQa(LivingEntity actor) {
      if (actor != null) {
         actor.setData(CloverCombat.FIGHTER, FighterClaim.NONE);
      }
   }

   public static double threatScoreForQa(LivingEntity victim, LivingEntity source) {
      return MarsThreat.score(victim, source);
   }

   public static double harpeLargestLaunchTurnForQa(LivingEntity owner) {
      CloverMarsCombat.State state = STATES.get(owner);
      if (state == null) {
         return 0.0;
      } else {
         double largest = 0.0;

         for (CloverMarsCombat.Cast cast : state.casts) {
            if ("mars_harpe".equals(cast.id)) {
               for (int i = 1; i < cast.bladeAim.length && cast.bladeAim[i] != null; i++) {
                  Vec3 a = cast.bladeAim[i - 1].subtract(cast.origin);
                  Vec3 b = cast.bladeAim[i].subtract(cast.origin);
                  double cross = a.x * b.z - a.z * b.x;
                  double dot = a.x * b.x + a.z * b.z;
                  largest = Math.max(largest, Math.toDegrees(Math.atan2(Math.abs(cross), dot)));
               }
            }
         }

         return largest;
      }
   }

   public static List<CloverMarsEventPayload> harpeHistoryForQa(LivingEntity owner) {
      CloverMarsCombat.State state = STATES.get(owner);
      if (state == null) {
         return List.of();
      } else {
         CloverMarsCombat.Cast newest = null;

         for (CloverMarsCombat.Cast cast : state.casts) {
            if ("mars_harpe".equals(cast.id) && (newest == null || cast.start > newest.start)) {
               newest = cast;
            }
         }

         return newest == null ? List.of() : List.copyOf(newest.history);
      }
   }

   public static boolean isProvokedByForQa(LivingEntity victim, LivingEntity mars) {
      return MarsThreat.isProvokedBy(victim, mars);
   }

   public static long harpeCooldownTicksForQa(LivingEntity owner) {
      CloverMarsCombat.State s = STATES.get(owner);
      return s == null ? 0L : Math.max(0L, s.cooldowns.getOrDefault("mars_harpe", 0L) - now(owner));
   }

   public static void setFacetsForQa(LivingEntity owner, int count) {
      CloverMarsCombat.State s = state(owner);
      s.facets = Math.clamp((long)count, 0, CloverMarsKit.DATA.facets().cap());
      s.lastCombat = s.facets > 0 ? now(owner) : 0L;
      if (s.facets == 0) {
         s.skills.onFacetsExpired();
      }

      sync(s);
   }

   public static void setArmorHpForQa(LivingEntity owner, float hp) {
      CloverMarsCombat.State s = STATES.get(owner);
      if (s != null && s.armor != null) {
         s.armor.hp = hp;
         sync(s);
      }
   }

   static float absorb(LivingEntity victim, LivingEntity attacker, DamageSource source, float amount, boolean guarded) {
      PROTECTED.remove(victim);
      long nowTick = now(victim);
      CloverMarsCombat.State s = STATES.get(victim);
      if (!STATES.isEmpty() && !(amount <= 0.0F) && enemy(attacker, victim) && !source.is(DamageTypes.THORNS)) {
         if (Combat.ownHand(source) && !guarded) {
            CloverMarsCombat.State att = STATES.get(attacker);
            if (att != null) {
               double meleeBonus = att.skills.onMeleeHit(CloverSkills.of(attacker), nowTick, true);
               if (meleeBonus > 0.0) {
                  amount += (float)meleeBonus;
               }
            }
         }

         CloverMarsCombat.Cast c = s == null ? null : s.titan;
         if (c == null) {
            c = s != null && s.armor != null && frontal(victim, attacker) ? s.armor : null;
            if (c == null && !area(source)) {
               CloverMarsCombat.State nearest = null;
               double best = Double.POSITIVE_INFINITY;

               for (CloverMarsCombat.State candidate : STATES.values()) {
                  if (candidate.armor != null && cover(candidate, victim, attacker)) {
                     double d = flat(candidate.owner.position(), victim.position());
                     if (d < best - 1.0E-6
                        || Math.abs(d - best) <= 1.0E-6 && nearest != null && candidate.owner.getUUID().compareTo(nearest.owner.getUUID()) < 0) {
                        nearest = candidate;
                        best = d;
                     }
                  }
               }

               if (nearest != null) {
                  c = nearest.armor;
               }
            }
         }

         float soaked = 0.0F;
         boolean absorbedSelf = false;
         if (c != null && c.hp > 0.0F && PartyLevel.allowsSupport(c.state.owner, victim, attacker)) {
            CloverMarsCombat.State protector = c.state;
            boolean titan = c.id.equals("mars_heavy_armored_titan");
            MarsSkillRules.CoverSpec cov = titan ? null : MarsSkillRules.coverGeometry(c.page, c.build);
            double fraction = titan ? 1.0 : (protector.owner == victim ? cov.absorb() : cov.cover());
            if (!titan) {
               double strength = PartyLevel.bonusStrength(protector.owner);
               double baseFraction = protector.owner == victim ? c.page.absorb() : c.page.cover();
               fraction = PartyLevelRules.projectBonus(baseFraction, fraction, strength);
               double hp = PartyLevelRules.projectBonus(c.page.hp(), MarsSkillRules.armorIntegrity((double)c.page.hp(), c.build), strength);
               if (c.maxHp > hp && c.maxHp > 0.0F) {
                  c.hp = c.hp * (float)(hp / c.maxHp);
                  c.maxHp = (float)hp;
               }
            }

            soaked = (float)Math.min((double)c.hp, amount * fraction);
            XpAwards.absorbed(protector.owner, victim, attacker, soaked);
            c.hp = Math.max(0.0F, c.hp - soaked);
            if (!titan) {
               boolean forAlly = protector.owner != victim;
               boolean melee = Combat.ownHand(source);
               String attackKey = attacker.getStringUUID() + ":" + nowTick + ":" + Combat.currentMove;
               if (forAlly && soaked > 0.0F) {
                  c.allySoaked += soaked;
               }

               MarsSkillRules.ArmorAbsorbResult absorbRes = protector.skills
                  .onArmorAbsorb(c.build, c.start, forAlly, melee, attackKey, (double)soaked, c.allySoaked);
               Map<String, String> castData = Map.of("cast", Long.toString(c.start));
               if (protector.owner instanceof ServerPlayer sp) {
                  if (absorbRes.manaRefund() > 0.0) {
                     refundMana(sp, absorbRes.manaRefund());
                  }

                  if (absorbRes.shelterMark()) {
                     CloverSkills.cue(sp, "sheltering_shoulder", victim, new SkillCue(18, victim.getBoundingBox().getCenter(), c.yaw, false, castData));
                  }

                  if (absorbRes.debtMark()) {
                     CloverSkills.cue(sp, "crystal_debt", victim, new SkillCue(10, victim.getBoundingBox().getCenter(), c.yaw, false, castData));
                     CloverSkills.cue(
                        sp,
                        "crystal_debt_mana",
                        sp,
                        new SkillCue(10, sp.getBoundingBox().getCenter(), c.yaw, true, Map.of("cast", Long.toString(c.start), "silent", "1"))
                     );
                  }
               }

               if (absorbRes.reflectHp() > 0.0 && attacker.isAlive() && attacker.level() instanceof ServerLevel srv) {
                  float reflect = (float)(absorbRes.reflectHp() * PartyLevel.bonusStrength(protector.owner));
                  if (reflect > 0.0F) {
                     int prevInvuln = attacker.invulnerableTime;
                     attacker.invulnerableTime = 0;
                     attacker.hurtServer(srv, attacker.damageSources().thorns(protector.owner), reflect);
                     attacker.invulnerableTime = prevInvuln;
                  }

                  if (protector.owner instanceof ServerPlayer sp) {
                     CloverSkills.cue(sp, "spiked_plates", attacker, new SkillCue(10, attacker.getBoundingBox().getCenter(), c.yaw, false, castData));
                  }
               }

               if (c.earned < c.page.facetCap()) {
                  facet(protector);
                  c.earned++;
               }

               MarsThreat.guard(attacker, protector.owner, soaked);
            }

            PROTECTED.put(victim, source);
            if (protector.facets > 0) {
               protector.lastCombat = now(protector.owner);
            }

            c.origin = protector.owner.position();
            c.emit("absorb", -1, victim, protector.owner.getBoundingBox().getCenter());
            if (c.hp <= 0.0F) {
               end(c, -2);
            }

            sync(protector);
         }

         float left = amount - soaked;
         if (s != null) {
            SkillBuild liveVictimBuild = CloverSkills.of(victim);
            MarsSkillRules.HitTakenResult taken = s.skills.onHitTaken(liveVictimBuild, nowTick, isDirectDamage(source), guarded, s.facets);
            double strength = PartyLevel.bonusStrength(victim);
            if (taken.reduceHp() > 0.0) {
               left = Math.max(0.0F, left - (float)(taken.reduceHp() * strength));
            }

            if (taken.damageScale() < 1.0) {
               left *= (float)(1.0 - (1.0 - taken.damageScale()) * strength);
            }
         }

         return left;
      } else {
         return amount;
      }
   }

   static boolean suppressedStun(LivingEntity victim, DamageSource source) {
      return PROTECTED.remove(victim) == source;
   }

   private static boolean area(DamageSource source) {
      if (!source.is(DamageTypeTags.IS_EXPLOSION) && !Combat.currentMove.equals("mars_heavy_armored_titan") && !Combat.currentMove.equals("mars_laevateinn")) {
         List<CombatTable.ShapeRow> shapes = CombatTable.get().moves().get(Combat.currentMove);
         return shapes != null && shapes.stream().anyMatch(row -> row.kind().equals("sphere") || row.kind().equals("column"));
      } else {
         return true;
      }
   }

   static void damage(LivingEntity attacker, LivingEntity victim, float amount) {
      for (LivingEntity f : new LivingEntity[]{attacker, victim}) {
         CloverMarsCombat.State s = STATES.get(f);
         if (s != null && s.facets > 0) {
            s.lastCombat = now(f);
         }
      }

      MarsThreat.blow(attacker, victim, amount, Combat.currentMove);
   }

   private static void sync(CloverMarsCombat.State s) {
      LivingEntity f = s.owner;
      long t = now(f);
      double move = s.titan != null ? s.titan.page.walk() : 1.0;
      boolean inMotionWindow = false;

      for (CloverMarsCombat.Cast c : s.casts) {
         if (!c.ended) {
            if (c.off >= 0L) {
               if (c.id.equals("mars_heavy_armored_titan") && t < c.off + 18L) {
                  move = 0.0;
                  inMotionWindow = true;
               }
            } else {
               if (!c.committed && !c.page.motion().isEmpty()) {
                  inMotionWindow = true;
                  double factor = c.page.motion().getFirst().factor();
                  if (c.id.equals("mars_nemean_armor")) {
                     factor = MarsSkillRules.armorFormWalkFactor(factor, c.build);
                  }

                  move = Math.min(move, factor);
               }

               if (c.windup >= t) {
                  inMotionWindow = true;
                  move = Math.min(move, !c.id.equals("mars_heavy_armored_titan") && c.step != 2 ? c.page.swingWalk() : 0.0);
               }
            }
         }
      }

      CloverMarsStatus old = CloverMarsStatus.of(f);
      CloverMarsCombat.Cast a = s.armor;
      CloverMarsCombat.Cast sw = s.sword;
      CloverMarsCombat.Cast mount = s.titan;
      CloverMarsStatus next = new CloverMarsStatus(
         s.facets,
         facetEnd(s),
         a == null ? 0.0F : a.hp,
         a == null ? 0L : a.expire,
         mount == null ? 0.0F : mount.hp,
         mount == null ? 0L : mount.expire,
         sw == null ? -1 : sw.next,
         sw == null ? 0L : sw.expire,
         mount == null ? -1 : mount.next,
         (float)move,
         old.focusId(),
         old.focusThreat(),
         s.guarding,
         inMotionWindow
      );
      if (!old.equals(next)) {
         f.setData(CloverAttachments.MARS_STATUS, next);
         if (old.titanEnd() > 0L != next.titanEnd() > 0L) {
            f.refreshDimensions();
         }

         if (move != old.speed()) {
            speed(f, move);
         }
      }

      if (move < 1.0 || inMotionWindow) {
         f.setSprinting(false);
         f.setJumping(false);
      }

      jumpLock(f, move < 1.0 || inMotionWindow);
      if (move == 0.0) {
         if (s.planted == null) {
            s.planted = f.position();
         }

         CloverMagnaCombat.hold(f, s.planted, 0.0);
      } else {
         s.planted = null;
      }
   }

   private static void jumpLock(LivingEntity f, boolean lock) {
      AttributeInstance attr = f.getAttribute(Attributes.JUMP_STRENGTH);
      if (attr != null && attr.hasModifier(NO_JUMP) != lock) {
         if (lock) {
            attr.addTransientModifier(new AttributeModifier(NO_JUMP, -1.0, Operation.ADD_MULTIPLIED_TOTAL));
         } else {
            attr.removeModifier(NO_JUMP);
         }
      }
   }

   private static void speed(LivingEntity f, double factor) {
      AttributeInstance attr = f.getAttribute(Attributes.MOVEMENT_SPEED);
      if (attr != null) {
         if (factor == 1.0) {
            attr.removeModifier(SPEED);
         } else {
            attr.addOrUpdateTransientModifier(new AttributeModifier(SPEED, factor - 1.0, Operation.ADD_MULTIPLIED_TOTAL));
         }
      }
   }

   static void tracking(StartTracking e) {
      if (e.getEntity() instanceof ServerPlayer p) {
         CloverMarsCombat.State s = STATES.get(e.getTarget());
         if (s != null) {
            for (CloverMarsCombat.Cast c : s.casts) {
               if (CloverModeSyncRules.shouldReplayToTracker(c.ended, c.off)) {
                  for (CloverMarsEventPayload packet : c.history) {
                     PacketDistributor.sendToPlayer(p, packet, new CustomPacketPayload[0]);
                  }
               }
            }
         }
      }
   }

   public static void clearModes(LivingEntity e) {
      CloverMarsCombat.State s = STATES.get(e);
      if (s == null) {
         if (e.hasData(CloverAttachments.MARS_STATUS)) {
            CloverMarsStatus st = CloverMarsStatus.of(e);
            if (st.armorHp() > 0.0F || st.titanHp() > 0.0F) {
               boolean mounted = st.titanEnd() > 0L;
               speed(e, 1.0);
               jumpLock(e, false);
               e.setData(CloverAttachments.MARS_STATUS, CloverMarsStatus.NONE);
               if (mounted) {
                  e.refreshDimensions();
               }
            }
         }
      } else {
         boolean mounted = s.titan != null;
         boolean changed = false;

         for (CloverMarsCombat.Cast c : List.copyOf(s.casts)) {
            if (("mars_nemean_armor".equals(c.id) || "mars_heavy_armored_titan".equals(c.id) || "mars_laevateinn".equals(c.id)) && !c.ended) {
               c.emit("cancel", -1, null, e.position());
               releaseCast(c);
               changed = true;
            }
         }

         if (s.armor != null || s.titan != null || s.sword != null) {
            s.armor = null;
            s.titan = null;
            s.sword = null;
            changed = true;
         }

         s.casts.removeIf(cx -> cx.ended);
         if (changed) {
            sync(s);
            if (mounted) {
               e.refreshDimensions();
            }
         }
      }
   }

   public static void forget(LivingEntity e) {
      PROTECTED.remove(e);
      CloverMarsCombat.State s = STATES.remove(e);
      if (s != null) {
         endGuard(s);

         for (CloverMarsCombat.Cast c : s.casts) {
            if (!c.ended) {
               c.emit("cancel", -1, null, e.position());
            }

            releaseCast(c);
         }

         s.skills.reset();
         boolean mounted = s.titan != null;
         speed(e, 1.0);
         jumpLock(e, false);
         e.setData(CloverAttachments.MARS_STATUS, CloverMarsStatus.NONE);
         if (mounted) {
            e.refreshDimensions();
         }
      } else if (e.hasData(CloverAttachments.MARS_STATUS) && !CloverMarsStatus.NONE.equals(CloverMarsStatus.of(e))) {
         boolean mounted = CloverMarsStatus.of(e).titanEnd() > 0L;
         speed(e, 1.0);
         jumpLock(e, false);
         e.setData(CloverAttachments.MARS_STATUS, CloverMarsStatus.NONE);
         if (mounted) {
            e.refreshDimensions();
         }
      }

      MarsThreat.forget(e);
   }

   static void clear() {
      for (LivingEntity e : List.copyOf(STATES.keySet())) {
         forget(e);
      }

      PROTECTED.clear();
      MarsThreat.clear();
   }

   private static final class Cast {
      final CloverMarsCombat.State state;
      final CloverMarsKit.Page page;
      final String id;
      final long start;
      final int castId;
      final SkillBuild build;
      @Nullable
      Supplier<Vec3> directedAim;
      final List<CloverMarsEventPayload> history = new ArrayList<>();
      final Vec3[] lastBlade = new Vec3[CloverMarsGeometry.bladeCount()];
      final Vec3[] bladeAim = new Vec3[CloverMarsGeometry.bladeCount()];
      final Vec3[] points = new Vec3[5];
      final Vec3[] contacts = new Vec3[5];
      final boolean[] resolved = new boolean[10];
      final LivingEntity[] victims = new LivingEntity[5];
      final Map<UUID, Integer> punches = new HashMap<>();
      final Map<String, LivingEntity> harpeTargets = new HashMap<>();
      Vec3 origin;
      Vec3 aim;
      Vec3 previousFeet;
      Vec3 told;
      float yaw;
      float hp;
      float maxHp;
      long expire;
      long windup = -1L;
      long release = -1L;
      long off = -1L;
      int next;
      int step;
      int earned;
      int foot;
      int caughtHoldTicks;
      @Nullable
      LivingEntity caughtBody;
      @Nullable
      MarsAimStickRules.State stick;
      @Nullable
      LivingEntity stickBody;
      long stickTick = Long.MIN_VALUE;
      boolean committed;
      boolean interrupted;
      boolean offered;
      boolean ended;
      boolean armoredLaunch;
      boolean volleyEnded;
      boolean toldMoving;
      double walked;
      double allySoaked;

      Cast(CloverMarsCombat.State s, String id, long start, @Nullable Supplier<Vec3> directedAim) {
         this.state = s;
         this.id = id;
         this.page = CloverMarsKit.page(id);
         this.start = start;
         this.directedAim = directedAim;
         this.castId = CloverSkills.castId(start);
         if (s.owner instanceof ServerPlayer p) {
            CloverSkills.snapshotCast(p, this.castId, id);
            this.build = CloverSkills.ofCast(p, this.castId);
         } else {
            this.build = SkillBuild.EMPTY;
         }

         CloverMarsCombat.refreshAim(this);
         this.previousFeet = this.origin;
      }

      void emit(String event, int step, @Nullable LivingEntity target, Vec3 point) {
         this.send(event, step, target, point, CloverMarsCombat.now(this.state.owner));
      }

      void send(String event, int step, @Nullable LivingEntity target, Vec3 point, long at) {
         CloverMarsEventPayload p = new CloverMarsEventPayload(
            this.state.owner.getId(), this.id, this.start, event, step, target == null ? -1 : target.getId(), this.origin, point, this.yaw, at
         );
         if (this.id.equals("mars_harpe") && event.equals("tell")) {
            this.history.removeIf(previous -> previous.event().equals("tell"));
         }

         if (!event.equals("plant") && !event.equals("absorb")) {
            this.history.add(p);
            CloverModeSyncRules.trimHistoryPreservingFounders(this.history, 24, CloverMarsEventPayload::event);
         }

         PacketDistributor.sendToPlayersTrackingEntityAndSelf(this.state.owner, p, new CustomPacketPayload[0]);
      }
   }

   private static final class State {
      final LivingEntity owner;
      final List<CloverMarsCombat.Cast> casts = new ArrayList<>();
      final Map<String, Long> cooldowns = new HashMap<>();
      final MarsSkillRules.Tracker skills = new MarsSkillRules.Tracker();
      int facets;
      long lastCombat;
      long busy;
      Vec3 planted;
      boolean guarding;
      long guardPressed = -1L;
      long dodgeEnd;
      long dodgeReady;
      long lastDodgeStep = -1L;
      Vec3 dodge = Vec3.ZERO;
      CloverMarsCombat.Cast armor;
      CloverMarsCombat.Cast sword;
      CloverMarsCombat.Cast titan;
      long coverScanAt = Long.MIN_VALUE;
      long coverScanSuit = Long.MIN_VALUE;
      Set<String> coverCache = Set.of();

      State(LivingEntity owner) {
         this.owner = owner;
      }
   }

   public record TitanCommand(int step, long start, boolean ready) {
   }
}
