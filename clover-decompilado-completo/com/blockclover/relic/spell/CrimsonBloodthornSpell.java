package com.blockclover.relic.spell;

import com.blockclover.aim.CloverAimServer;
import com.blockclover.aim.SpellClip;
import com.blockclover.combat.CloverLotusCombat;
import com.blockclover.combat.Combat;
import com.blockclover.combat.TellPayload;
import com.blockclover.combat.TellShape;
import com.blockclover.combat.Tells;
import com.blockclover.encounter.FightGroups;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverMoveSounds;
import com.blockclover.network.CastStartPayload;
import com.blockclover.relic.EndReason;
import com.blockclover.relic.RelicCast;
import com.blockclover.relic.RelicSpell;
import com.blockclover.relic.RelicSwitch;
import com.blockclover.relic.net.CrimsonBloodthornPayload;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

public final class CrimsonBloodthornSpell implements RelicSpell {
   private static final double LIVE_SEND_EPS_SQ = 0.0036;
   private static final String SIDE_ALLY = "ally";
   private static final String SIDE_FOE = "foe";
   private static final Map<UUID, CrimsonBloodthornSpell.Live> CASTS = new HashMap<>();
   private static boolean registered;

   @Override
   public String moveId() {
      return "scroll_crimson_bloodthorn";
   }

   @Override
   public void onRegister() {
      if (!registered) {
         registered = true;
         ScrollServer.onTick(server -> {
            if (!CASTS.isEmpty()) {
               tickAll();
            }
         });
         ScrollServer.onDrop(CrimsonBloodthornSpell::dropFor);
         ScrollServer.onClear(CrimsonBloodthornSpell::clearAll);
         NeoForge.EVENT_BUS.addListener(e -> {
            CrimsonBloodthornSpell.Live live = e.getTarget() instanceof LivingEntity c ? CASTS.get(c.getUUID()) : null;
            if (live != null && live.caster == e.getTarget() && e.getEntity() instanceof ServerPlayer tracker) {
               PacketDistributor.sendToPlayer(tracker, live.payload(false), new CustomPacketPayload[0]);
            }
         });
      }
   }

   @Override
   public void onRunEntitiesDropped(Collection<UUID> ids) {
      dropFor(ids);
   }

   public static void dropFor(Collection<UUID> ids) {
      if (!ids.isEmpty() && !CASTS.isEmpty()) {
         for (UUID id : ids) {
            CrimsonBloodthornSpell.Live live = CASTS.get(id);
            if (live != null) {
               remove(live, true);
            }
         }
      }
   }

   private static void clearAll() {
      for (CrimsonBloodthornSpell.Live live : List.copyOf(CASTS.values())) {
         remove(live, false);
      }
   }

   @Override
   public void start(RelicCast cast) {
      LivingEntity caster = cast.caster();
      if (caster.level() instanceof ServerLevel level && RelicSwitch.on(level.getServer())) {
         CrimsonBloodthornSpell.Live prev = CASTS.get(caster.getUUID());
         if (prev != null) {
            remove(prev, true);
         }

         CrimsonBloodthornSpell.AimRay ray = initialAim(cast, level);
         double[] casterPos = new double[]{caster.getX(), caster.getY(), caster.getZ()};
         CrimsonBloodthornRules.Fighter casterFighter = new CrimsonBloodthornRules.Fighter(caster.getUUID().toString(), "ally", casterPos, false);
         List<CrimsonBloodthornRules.Fighter> candidates = gatherCandidates(level, caster);
         List<CrimsonBloodthornRules.Fighter> targets = CrimsonBloodthornRules.pickTargets(candidates, casterFighter, ray.eye, ray.dir);
         List<CrimsonBloodthornRules.Ring> raw = CrimsonBloodthornRules.startRings(targets, casterPos, ray.aimPoint);
         List<CrimsonBloodthornRules.Ring> grounded = new ArrayList<>(raw.size());

         for (CrimsonBloodthornRules.Ring r : raw) {
            grounded.add(snapRingToGround(level, caster, r));
         }

         CrimsonBloodthornSpell.Live live = new CrimsonBloodthornSpell.Live(caster, level, cast.start(), grounded);
         CASTS.put(caster.getUUID(), live);
         live.lastTicked = level.getGameTime();
         send(live, false);
         live.rememberSent();
      }
   }

   @Override
   public void lock(RelicCast cast) {
      LivingEntity caster = cast.caster();
      CrimsonBloodthornSpell.Live live = CASTS.get(caster.getUUID());
      if (live != null && live.castStart == cast.start()) {
         if (caster.level() instanceof ServerLevel level && RelicSwitch.on(level.getServer())) {
            lockNow(live, level);
         }
      }
   }

   @Override
   public void release(RelicCast cast) {
      LivingEntity caster = cast.caster();
      CrimsonBloodthornSpell.Live live = CASTS.get(caster.getUUID());
      if (live != null && live.castStart == cast.start()) {
         if (caster.level() instanceof ServerLevel level && RelicSwitch.on(level.getServer())) {
            live.released = true;
            if (!live.locked) {
               lockNow(live, level);
            }
         }
      }
   }

   @Override
   public void tick(RelicCast cast, int age) {
      LivingEntity caster = cast.caster();
      CrimsonBloodthornSpell.Live live = CASTS.get(caster.getUUID());
      if (live != null && live.castStart == cast.start()) {
         if (caster.level() instanceof ServerLevel level && level == live.level && caster.isAlive() && !caster.isRemoved() && RelicSwitch.on(level.getServer())
            )
          {
            step(live);
         } else {
            remove(live, true);
         }
      }
   }

   @Override
   public void end(RelicCast cast, EndReason reason) {
      CrimsonBloodthornSpell.Live live = CASTS.get(cast.caster().getUUID());
      if (live != null && live.castStart == cast.start()) {
         if (!live.released || reason == EndReason.CASTER_GONE) {
            remove(live, true);
         }
      }
   }

   private static void tickAll() {
      for (CrimsonBloodthornSpell.Live live : List.copyOf(CASTS.values())) {
         if (!live.caster.isRemoved() && live.caster.isAlive() && live.caster.level() == live.level && RelicSwitch.on(live.level.getServer())) {
            step(live);
         } else {
            remove(live, true);
         }
      }
   }

   private static void step(CrimsonBloodthornSpell.Live live) {
      long now = live.level.getGameTime();
      if (now != live.lastTicked) {
         live.lastTicked = now;
         int age = live.age();
         if (!live.locked) {
            double[] casterPos = new double[]{live.caster.getX(), live.caster.getY(), live.caster.getZ()};

            for (int i = 0; i < live.rings.length; i++) {
               CrimsonBloodthornRules.Ring r = live.rings[i];
               double[] foePos = liveFoePos(live, i);
               CrimsonBloodthornRules.Ring stepped = CrimsonBloodthornRules.stepRing(r, foePos, casterPos, age);
               live.rings[i] = snapRingToGround(live.level, live.caster, stepped);
            }

            if (age >= 20) {
               lockNow(live, live.level);
            } else if (age >= 14) {
               Vec3 primary = live.ringVec(0);
               if (!live.tellShown) {
                  live.tellShown = true;
                  live.tellStart = now;
                  Tells.show(
                     live.caster,
                     TellShape.circle(primary, 1.4),
                     18,
                     "scroll_crimson_bloodthorn",
                     new TellPayload.Authored("scroll_crimson_bloodthorn", live.castStart)
                  );
                  send(live, false);
                  live.rememberSent();
               } else {
                  Tells.follow(live.caster, TellShape.circle(primary, 1.4), live.tellStart, 18, live.castStart + 20L);
                  if (live.movedEnoughToSend()) {
                     send(live, false);
                     live.rememberSent();
                  }
               }
            }
         }

         if (live.released && !live.erupted && age >= 32) {
            live.erupted = true;
            if (!live.locked) {
               lockNow(live, live.level);
            }

            doErupt(live);
         }

         if (age > 100) {
            CASTS.remove(live.caster.getUUID(), live);
         }
      }
   }

   private static void lockNow(CrimsonBloodthornSpell.Live live, ServerLevel level) {
      if (!live.locked) {
         live.locked = true;

         for (int i = 0; i < live.rings.length; i++) {
            CrimsonBloodthornRules.Ring r = live.rings[i];
            if (!r.locked()) {
               live.rings[i] = new CrimsonBloodthornRules.Ring(r.id(), (double[])r.at().clone(), r.vel(), r.last(), true);
            }
         }

         Vec3 primary = live.ringVec(0);
         if (!live.tellShown) {
            live.tellShown = true;
            live.tellStart = level.getGameTime();
            Tells.show(
               live.caster,
               TellShape.circle(primary, 1.4),
               Math.max(1, 32 - live.age()),
               "scroll_crimson_bloodthorn",
               new TellPayload.Authored("scroll_crimson_bloodthorn", live.castStart)
            );
         }

         Tells.lock(live.caster, TellShape.circle(primary, 1.4), live.tellStart);
         send(live, false);
         live.rememberSent();
      }
   }

   private static void doErupt(CrimsonBloodthornSpell.Live live) {
      LivingEntity caster = live.caster;
      ServerLevel level = live.level;
      if (live.rings.length != 0) {
         double minX = Double.POSITIVE_INFINITY;
         double minY = Double.POSITIVE_INFINITY;
         double minZ = Double.POSITIVE_INFINITY;
         double maxX = Double.NEGATIVE_INFINITY;
         double maxY = Double.NEGATIVE_INFINITY;
         double maxZ = Double.NEGATIVE_INFINITY;

         for (CrimsonBloodthornRules.Ring r : live.rings) {
            double[] p = r.at();
            minX = Math.min(minX, p[0]);
            minY = Math.min(minY, p[1]);
            minZ = Math.min(minZ, p[2]);
            maxX = Math.max(maxX, p[0]);
            maxY = Math.max(maxY, p[1]);
            maxZ = Math.max(maxZ, p[2]);
         }

         double pad = 2.4;
         AABB search = new AABB(minX - pad, minY - 1.0 - 1.0, minZ - pad, maxX + pad, maxY + 2.8 + 1.0, maxZ + pad);
         double totalDealt = 0.0;
         int hitMask = 0;
         boolean anyLanded = false;
         Vec3 firstHitPos = null;
         Set<UUID> hitAlready = new HashSet<>();

         for (LivingEntity e : ScrollServer.near(caster, search)) {
            if (isFoe(caster, e) && hitAlready.add(e.getUUID())) {
               int ringsContaining = 0;
               int nearestIdx = -1;
               double bestDistSq = Double.POSITIVE_INFINITY;

               for (int i = 0; i < live.rings.length; i++) {
                  CrimsonBloodthornRules.Ring r = live.rings[i];
                  if (CrimsonBloodthornRules.inRingColumn(r, e.getX(), e.getY(), e.getZ(), e.getBbHeight())) {
                     ringsContaining |= 1 << i;
                     double dx = r.at()[0] - e.getX();
                     double dz = r.at()[2] - e.getZ();
                     double d2 = dx * dx + dz * dz;
                     if (d2 < bestDistSq) {
                        bestDistSq = d2;
                        nearestIdx = i;
                     }
                  }
               }

               if (ringsContaining != 0) {
                  Vec3 origin = live.ringVec(nearestIdx);
                  double hpBefore = e.getHealth() + e.getAbsorptionAmount();
                  boolean landed = ScrollServer.hit(caster, e, "scroll_crimson_bloodthorn", 12.0F, origin, true);
                  double hpAfter = e.isAlive() ? e.getHealth() + e.getAbsorptionAmount() : 0.0;
                  double dealt = landed ? Math.max(0.0, hpBefore - hpAfter) : 0.0;
                  totalDealt += dealt;
                  if (dealt > 0.0) {
                     hitMask |= ringsContaining;
                  }

                  if (landed) {
                     anyLanded = true;
                     if (firstHitPos == null) {
                        firstHitPos = e.getBoundingBox().getCenter();
                     }
                  }
               }
            }
         }

         live.hitMask = hitMask;
         live.totalDealt = totalDealt;
         if (anyLanded && firstHitPos != null) {
            CloverMoveSounds.contact(caster, "scroll_crimson_bloodthorn", firstHitPos);
         }

         double heal = CrimsonBloodthornRules.healFor(totalDealt);
         if (heal > 0.0 && caster.isAlive()) {
            float before = caster.getHealth();
            caster.heal((float)heal);
            live.actualHeal = Math.max(0.0, (double)(caster.getHealth() - before));
         }

         send(live, false);
      }
   }

   private static void remove(CrimsonBloodthornSpell.Live live, boolean notify) {
      CASTS.remove(live.caster.getUUID(), live);
      if (!live.erupted && live.tellShown) {
         Tells.drop(live.caster);
      }

      if (notify) {
         send(live, true);
      }
   }

   private static void send(CrimsonBloodthornSpell.Live live, boolean gone) {
      PacketDistributor.sendToPlayersTrackingEntityAndSelf(live.caster, live.payload(gone), new CustomPacketPayload[0]);
   }

   private static CrimsonBloodthornSpell.AimRay initialAim(RelicCast cast, ServerLevel level) {
      LivingEntity caster = cast.caster();
      Vec3 eye;
      Vec3 aimPoint;
      Vec3 dir;
      if (caster instanceof ServerPlayer player) {
         eye = CloverAimServer.rayStart(player);
         CloverCastService.Aimed aimed = CloverCastService.aimed(player, level, "scroll_crimson_bloodthorn", true);
         aimPoint = aimed.goal();
         Vec3 delta = aimPoint.subtract(eye);
         dir = delta.lengthSqr() > 1.0E-8 ? delta : player.getLookAngle();
      } else {
         eye = caster.getEyePosition();
         if (caster instanceof Mob mob && mob.getTarget() != null && mob.getTarget().isAlive()) {
            aimPoint = mob.getTarget().position();
            dir = mob.getTarget().getBoundingBox().getCenter().subtract(eye);
         } else {
            CastStartPayload placed = CloverCastService.placed(caster);
            aimPoint = placed != null ? placed.aim() : ScrollServer.aim(cast, 16.0);
            dir = aimPoint.subtract(eye);
         }

         if (dir.lengthSqr() <= 1.0E-8) {
            dir = caster.getLookAngle();
         }
      }

      return new CrimsonBloodthornSpell.AimRay(
         new double[]{eye.x, eye.y, eye.z}, new double[]{dir.x, dir.y, dir.z}, new double[]{aimPoint.x, aimPoint.y, aimPoint.z}
      );
   }

   private static List<CrimsonBloodthornRules.Fighter> gatherCandidates(ServerLevel level, LivingEntity caster) {
      double boxRadius = 23.0;
      AABB box = caster.getBoundingBox().inflate(boxRadius, boxRadius, boxRadius);
      List<LivingEntity> nearby = level.getEntitiesOfClass(
         LivingEntity.class, box, ex -> ex != caster && ex.isAlive() && !ex.isRemoved() && !ex.isSpectator() && ex.isPickable()
      );
      List<CrimsonBloodthornRules.Fighter> out = new ArrayList<>(nearby.size());

      for (LivingEntity e : nearby) {
         boolean ally = !isFoe(caster, e) || caster instanceof ServerPlayer sp && !FightGroups.canTrack(sp, e);
         boolean hidden = e.isInvisible() || !SpellClip.sees(caster, e);
         out.add(new CrimsonBloodthornRules.Fighter(e.getUUID().toString(), ally ? "ally" : "foe", new double[]{e.getX(), e.getY(), e.getZ()}, hidden));
      }

      return out;
   }

   @Nullable
   private static double[] liveFoePos(CrimsonBloodthornSpell.Live live, int index) {
      UUID id = live.targetIds[index];
      if (id == null) {
         return null;
      } else {
         return live.level.getEntity(id) instanceof LivingEntity foe
               && foe.isAlive()
               && !foe.isRemoved()
               && foe.level() == live.level
               && isFoe(live.caster, foe)
            ? new double[]{foe.getX(), foe.getY(), foe.getZ()}
            : null;
      }
   }

   private static CrimsonBloodthornRules.Ring snapRingToGround(ServerLevel level, LivingEntity caster, CrimsonBloodthornRules.Ring r) {
      double[] p = r.at();
      Vec3 g = ScrollServer.onGround(level, caster, new Vec3(p[0], p[1], p[2]));
      return new CrimsonBloodthornRules.Ring(r.id(), new double[]{g.x, g.y, g.z}, r.vel(), r.last(), r.locked());
   }

   private static boolean isFoe(LivingEntity caster, LivingEntity body) {
      return body != caster && !CloverLotusCombat.ally(caster, body) && Combat.canHarm(caster, body);
   }

   @Nullable
   public static CrimsonBloodthornSpell.QaView qa(LivingEntity caster) {
      CrimsonBloodthornSpell.Live live = CASTS.get(caster.getUUID());
      if (live == null) {
         return null;
      } else {
         List<Vec3> positions = new ArrayList<>(live.rings.length);

         for (int i = 0; i < live.rings.length; i++) {
            positions.add(live.ringVec(i));
         }

         return new CrimsonBloodthornSpell.QaView(
            live.rings.length, List.copyOf(positions), live.locked, live.released, live.erupted, live.hitMask, live.totalDealt, live.actualHeal, live.age()
         );
      }
   }

   private record AimRay(double[] eye, double[] dir, double[] aimPoint) {
   }

   private static final class Live {
      final LivingEntity caster;
      final ServerLevel level;
      final long castStart;
      final CrimsonBloodthornRules.Ring[] rings;
      final UUID[] targetIds;
      boolean tellShown;
      long tellStart = Long.MIN_VALUE;
      boolean locked;
      boolean released;
      boolean erupted;
      int hitMask;
      double totalDealt;
      double actualHeal;
      long lastTicked = Long.MIN_VALUE;
      final Vec3[] lastSent;

      Live(LivingEntity caster, ServerLevel level, long castStart, List<CrimsonBloodthornRules.Ring> initial) {
         this.caster = caster;
         this.level = level;
         this.castStart = castStart;
         int n = Math.min(3, initial.size());
         this.rings = new CrimsonBloodthornRules.Ring[n];
         this.targetIds = new UUID[n];
         this.lastSent = new Vec3[n];

         for (int i = 0; i < n; i++) {
            CrimsonBloodthornRules.Ring r = initial.get(i);
            this.rings[i] = r;
            this.targetIds[i] = r.id() == null ? null : UUID.fromString(r.id());
         }
      }

      int age() {
         return (int)(this.level.getGameTime() - this.castStart);
      }

      Vec3 ringVec(int index) {
         double[] p = this.rings[index].at();
         return new Vec3(p[0], p[1], p[2]);
      }

      CrimsonBloodthornPayload payload(boolean gone) {
         int n = gone ? 0 : this.rings.length;
         double[] xs = new double[n];
         double[] ys = new double[n];
         double[] zs = new double[n];

         for (int i = 0; i < n; i++) {
            double[] p = this.rings[i].at();
            xs[i] = p[0];
            ys[i] = p[1];
            zs[i] = p[2];
         }

         return new CrimsonBloodthornPayload(this.caster.getId(), this.castStart, n, xs, ys, zs, this.locked, this.hitMask, gone);
      }

      void rememberSent() {
         for (int i = 0; i < this.rings.length; i++) {
            this.lastSent[i] = this.ringVec(i);
         }
      }

      boolean movedEnoughToSend() {
         for (int i = 0; i < this.rings.length; i++) {
            Vec3 prev = this.lastSent[i];
            if (prev == null || prev.distanceToSqr(this.ringVec(i)) >= 0.0036) {
               return true;
            }
         }

         return false;
      }
   }

   public record QaView(
      int count, List<Vec3> rings, boolean locked, boolean released, boolean erupted, int hitMask, double totalDealt, double actualHeal, int age
   ) {
   }
}
