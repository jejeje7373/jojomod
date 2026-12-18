package com.blockclover.relic.spell;

import com.blockclover.combat.BanditRockWalls;
import com.blockclover.combat.CloverLotusCombat;
import com.blockclover.combat.Combat;
import com.blockclover.combat.ai.McBrain;
import com.blockclover.encounter.SoftWalls;
import com.blockclover.magic.CloverMoveSounds;
import com.blockclover.npc.CloverFighter;
import com.blockclover.registry.CloverEntities;
import com.blockclover.relic.EndReason;
import com.blockclover.relic.RelicCast;
import com.blockclover.relic.RelicSpell;
import com.blockclover.relic.RelicSwitch;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import org.jspecify.annotations.Nullable;

public final class MirrorMasqueradeSpell implements RelicSpell {
   private static final double COPY_HALF_W = 0.29;
   private static final double COPY_HEIGHT = 1.78;
   private static final double NPC_SENSE_RADIUS = 20.0;
   private static final double VANILLA_MELEE_REACH_SQR = 5.522500000000001;
   private static final int VANILLA_SWING_COOLDOWN = 16;
   private static boolean registered;
   private static final Map<UUID, MirrorMasqueradeSpell.Live> ACTIVE = new HashMap<>();

   @Override
   public String moveId() {
      return "scroll_mirror_masquerade";
   }

   @Override
   public void onRegister() {
      register();
   }

   public static void register() {
      if (!registered) {
         registered = true;
         NeoForge.EVENT_BUS.addListener(e -> {
            if (!ACTIVE.isEmpty()) {
               tickAll();
            }
         });
         NeoForge.EVENT_BUS.addListener(LivingChangeTargetEvent.class, e -> {
            if (!ACTIVE.isEmpty() && !e.getEntity().level().isClientSide()) {
               LivingEntity target = e.getNewAboutToBeSetTarget();
               if (target != null && isUntargetable(target)) {
                  e.setCanceled(true);
               }
            }
         });
         NeoForge.EVENT_BUS.addListener(e -> {
            if (!ACTIVE.isEmpty() && !e.getProjectile().level().isClientSide()) {
               if (e.getRayTraceResult() instanceof EntityHitResult hit && hit.getEntity() instanceof MirrorMasqueradeCopyEntity copy) {
                  LivingEntity var7 = copy.caster();
                  Entity owner = e.getProjectile().getOwner();
                  if (var7 != null && owner instanceof LivingEntity shooter && !foe(var7, shooter)) {
                     e.setCanceled(true);
                  } else {
                     if (onDirectHit(copy, owner instanceof LivingEntity shooter ? shooter : null)) {
                        e.setCanceled(true);
                        e.getProjectile().discard();
                     }
                  }
               }
            }
         });
         NeoForge.EVENT_BUS.addListener(e -> {
            if (!e.getEntity().level().isClientSide()) {
               drop(e.getEntity().getUUID());
            }
         });
         NeoForge.EVENT_BUS.addListener(e -> drop(e.getEntity().getUUID()));
         NeoForge.EVENT_BUS.addListener(e -> drop(e.getEntity().getUUID()));
         NeoForge.EVENT_BUS.addListener(e -> clearAll());
      }
   }

   public static boolean foe(LivingEntity caster, LivingEntity other) {
      return other != caster && !CloverLotusCombat.ally(caster, other) && Combat.canHarm(caster, other);
   }

   @Override
   public boolean canStart(LivingEntity caster) {
      return caster.level() instanceof ServerLevel level && RelicSwitch.on(level.getServer());
   }

   @Override
   public void release(RelicCast cast) {
      LivingEntity caster = cast.caster();
      if (caster.level() instanceof ServerLevel level && RelicSwitch.on(level.getServer())) {
         drop(caster.getUUID());
         MirrorMasqueradeRules.Body casterBody = new MirrorMasqueradeRules.Body(caster.getUUID().toString(), arr(caster.position()), null, true);
         MirrorMasqueradeRules.World world = world(level, caster, caster.position());
         MirrorMasqueradeRules.CastState state = MirrorMasqueradeRules.createCast(casterBody, yawRad(caster), 0, world);
         MirrorMasqueradeSpell.Live live = new MirrorMasqueradeSpell.Live(caster, level, cast.start(), state);
         ACTIVE.put(caster.getUUID(), live);
         clearHostileMobTargets(live);
      }
   }

   @Override
   public void end(RelicCast cast, EndReason reason) {
      if (reason == EndReason.CASTER_GONE) {
         drop(cast.caster().getUUID());
      }
   }

   private static void tickAll() {
      for (MirrorMasqueradeSpell.Live live : List.copyOf(ACTIVE.values())) {
         LivingEntity c = live.caster;
         if (RelicSwitch.on(live.level.getServer()) && !c.isRemoved() && c.isAlive() && c.level() == live.level) {
            stepLive(live);
         } else {
            remove(live);
         }
      }
   }

   private static void stepLive(MirrorMasqueradeSpell.Live live) {
      LivingEntity c = live.caster;
      ServerLevel level = live.level;
      int age = live.age();
      if (age > live.lastAge) {
         live.lastAge = age;
         if (MirrorMasqueradeRules.isCasterUntargetable(live.state, age)) {
            clearHostileMobTargets(live);
         } else if (!live.postFlashReset) {
            live.postFlashReset = true;
            live.npcChoice.clear();
         }

         if (!live.copiesSpawned && age >= live.state.tl.copiesStart()) {
            spawnCopies(live);
            live.copiesSpawned = true;
         }

         MirrorMasqueradeRules.World world = world(level, c, c.position());
         MirrorMasqueradeRules.StepResult step = MirrorMasqueradeRules.stepCast(live.state, arr(c.position()), yawRad(c), age, world);
         if (!step.events().isEmpty()) {
            Vec3 at = new Vec3(step.events().getFirst().pos()[0], step.events().getFirst().pos()[1] + 0.9, step.events().getFirst().pos()[2]);
            CloverMoveSounds.cueAt(c, "scroll_mirror_masquerade", "road/mirror_expiry_shatter", at);
            CloverMoveSounds.cueAt(c, "scroll_mirror_masquerade", "road/mirror_expiry_chime", at);
         }

         for (int i = 0; i < 3 && i < live.state.copies.size(); i++) {
            MirrorMasqueradeRules.CopyState cs = live.state.copies.get(i);
            MirrorMasqueradeCopyEntity entity = live.entities[i];
            if (cs.alive && entity != null && !entity.isRemoved()) {
               entity.setPos(cs.pos[0], cs.pos[1], cs.pos[2]);
               entity.setYRot(c.getYRot());
               entity.setXRot(0.0F);
            } else if (!cs.alive && entity != null) {
               discardCopy(live, i);
            }
         }

         if (!live.state.active) {
            remove(live);
         } else {
            if (live.copiesSpawned && !MirrorMasqueradeRules.isCasterUntargetable(live.state, age)) {
               steerVanillaMobs(live, age);
            }
         }
      }
   }

   private static void spawnCopies(MirrorMasqueradeSpell.Live live) {
      ServerLevel level = live.level;
      LivingEntity caster = live.caster;

      for (int i = 0; i < 3 && i < live.state.copies.size(); i++) {
         MirrorMasqueradeRules.CopyState cs = live.state.copies.get(i);
         if (cs.alive) {
            MirrorMasqueradeCopyEntity entity = new MirrorMasqueradeCopyEntity(CloverEntities.MIRROR_MASQUERADE_COPY.get(), level);
            entity.configure(caster, i);
            entity.snapTo(cs.pos[0], cs.pos[1], cs.pos[2], caster.getYRot(), 0.0F);
            level.addFreshEntity(entity);
            live.entities[i] = entity;
            MirrorMasqueradeSpell.CopyBarrier barrier = new MirrorMasqueradeSpell.CopyBarrier(live, i);
            live.barriers[i] = barrier;
            BanditRockWalls.add(barrier);
         }
      }
   }

   private static void clearHostileMobTargets(MirrorMasqueradeSpell.Live live) {
      LivingEntity c = live.caster;
      AABB box = c.getBoundingBox().inflate(20.0);

      for (Mob mob : live.level.getEntitiesOfClass(Mob.class, box, m -> m != c && m.isAlive())) {
         if (mob.getTarget() == c) {
            mob.setTarget(null);
         }
      }
   }

   private static void steerVanillaMobs(MirrorMasqueradeSpell.Live live, int age) {
      LivingEntity c = live.caster;
      long now = live.level.getGameTime();
      AABB box = c.getBoundingBox().inflate(20.0);

      for (Mob mob : live.level.getEntitiesOfClass(Mob.class, box, m -> m != c && m.isAlive() && !m.isNoAi())) {
         if (!(mob instanceof CloverFighter f && f.brain() instanceof McBrain) && foe(c, mob)) {
            boolean alreadyPicked = live.npcChoice.containsKey(mob.getUUID());
            if ((alreadyPicked || mob.getTarget() == c) && pickTargetEntity(live, mob, age) instanceof MirrorMasqueradeCopyEntity copy) {
               if (mob.getTarget() == c) {
                  mob.setTarget(null);
               }

               mob.getNavigation().moveTo(copy.getX(), copy.getY(), copy.getZ(), 1.1);
               mob.getLookControl().setLookAt(copy, 30.0F, 30.0F);
               if (mob.distanceToSqr(copy) <= 5.522500000000001 && now >= live.vanillaSwingAt.getOrDefault(mob.getUUID(), 0L)) {
                  mob.swing(InteractionHand.MAIN_HAND);
                  live.vanillaSwingAt.put(mob.getUUID(), now + 16L);
                  shatterCopy(live, copy.copyIndex());
               }
            }
         }
      }
   }

   static boolean onEntityHurt(MirrorMasqueradeCopyEntity copy, DamageSource source) {
      return onDirectHit(copy, source.getEntity() instanceof LivingEntity living ? living : null);
   }

   public static boolean onDirectHit(MirrorMasqueradeCopyEntity copy, @Nullable LivingEntity attacker) {
      MirrorMasqueradeSpell.Live live = ownerOf(copy);
      if (live == null) {
         return false;
      } else {
         return attacker != null && !foe(live.caster, attacker) ? false : shatterCopy(live, copy.copyIndex());
      }
   }

   private static boolean shatterCopy(MirrorMasqueradeSpell.Live live, int index) {
      if (index >= 0 && index < 3 && index < live.state.copies.size()) {
         MirrorMasqueradeRules.CopyState cs = live.state.copies.get(index);
         if (!cs.alive) {
            return false;
         } else {
            MirrorMasqueradeRules.HitResult result = MirrorMasqueradeRules.hitCopy(live.state, cs.id, live.age());
            if (!result.shattered()) {
               return false;
            } else {
               live.shatteredCount++;
               MirrorMasqueradeCopyEntity entity = live.entities[index];
               UUID deadUuid = entity != null ? entity.getUUID() : null;
               discardCopy(live, index);
               if (deadUuid != null) {
                  live.npcChoice.values().removeIf(deadUuid::equals);
               }

               if (result.pos() != null) {
                  Vec3 at = new Vec3(result.pos()[0], result.pos()[1] + 0.9, result.pos()[2]);
                  CloverMoveSounds.cueAt(live.caster, "scroll_mirror_masquerade", "road/mirror_copy_hit_crack", at);
                  CloverMoveSounds.cueAt(live.caster, "scroll_mirror_masquerade", "road/mirror_copy_hit_cascade", at);
               }

               if (!live.state.active) {
                  remove(live);
               }

               return true;
            }
         }
      } else {
         return false;
      }
   }

   private static void discardCopy(MirrorMasqueradeSpell.Live live, int index) {
      if (live.barriers[index] != null) {
         BanditRockWalls.remove(live.barriers[index]);
         live.barriers[index] = null;
      }

      if (live.entities[index] != null) {
         live.entities[index].discard();
         live.entities[index] = null;
      }
   }

   static boolean owns(MirrorMasqueradeCopyEntity entity) {
      return ownerOf(entity) != null;
   }

   @Nullable
   private static MirrorMasqueradeSpell.Live ownerOf(MirrorMasqueradeCopyEntity entity) {
      for (MirrorMasqueradeSpell.Live live : ACTIVE.values()) {
         for (MirrorMasqueradeCopyEntity e : live.entities) {
            if (e == entity) {
               return live;
            }
         }
      }

      return null;
   }

   public static boolean anyActive() {
      return !ACTIVE.isEmpty();
   }

   public static boolean isUntargetable(LivingEntity target) {
      if (ACTIVE.isEmpty()) {
         return false;
      } else {
         MirrorMasqueradeSpell.Live live = ACTIVE.get(target.getUUID());
         return live != null && live.caster == target && MirrorMasqueradeRules.isCasterUntargetable(live.state, live.age());
      }
   }

   public static List<MirrorMasqueradeCopyEntity> copiesNear(ServerLevel level, Vec3 centre, double radius) {
      if (ACTIVE.isEmpty()) {
         return List.of();
      } else {
         double r2 = radius * radius;
         List<MirrorMasqueradeCopyEntity> out = new ArrayList<>();

         for (MirrorMasqueradeSpell.Live live : ACTIVE.values()) {
            if (live.level == level && live.copiesSpawned) {
               for (MirrorMasqueradeCopyEntity e : live.entities) {
                  if (e != null && !e.isRemoved() && e.position().distanceToSqr(centre) <= r2) {
                     out.add(e);
                  }
               }
            }
         }

         return out;
      }
   }

   @Nullable
   public static MirrorMasqueradeCopyEntity findCopy(ServerLevel level, UUID id) {
      if (ACTIVE.isEmpty()) {
         return null;
      } else {
         for (MirrorMasqueradeSpell.Live live : ACTIVE.values()) {
            if (live.level == level) {
               MirrorMasqueradeCopyEntity found = live.entityByUuid(id);
               if (found != null) {
                  return found;
               }
            }
         }

         return null;
      }
   }

   @Nullable
   public static UUID preferredTargetFor(LivingEntity fighter) {
      if (!ACTIVE.isEmpty() && fighter.level() instanceof ServerLevel level) {
         MirrorMasqueradeSpell.Live var9 = null;
         double bestDist = 400.0;

         for (MirrorMasqueradeSpell.Live live : ACTIVE.values()) {
            if (live.level == level && live.copiesSpawned && live.caster.isAlive() && foe(live.caster, fighter)) {
               double d = live.caster.distanceToSqr(fighter);
               if (d <= bestDist) {
                  bestDist = d;
                  var9 = live;
               }
            }
         }

         if (var9 == null) {
            return null;
         } else {
            int age = var9.age();
            if (MirrorMasqueradeRules.isCasterUntargetable(var9.state, age)) {
               return null;
            } else {
               Entity chosen = pickTargetEntity(var9, fighter, age);
               return chosen == null ? null : chosen.getUUID();
            }
         }
      } else {
         return null;
      }
   }

   @Nullable
   public static Entity pickTargetForNpc(LivingEntity attacker, LivingEntity caster) {
      MirrorMasqueradeSpell.Live live = ACTIVE.get(caster.getUUID());
      return (Entity)(live != null && live.caster == caster ? pickTargetEntity(live, attacker, live.age()) : caster);
   }

   @Nullable
   private static Entity pickTargetEntity(MirrorMasqueradeSpell.Live live, LivingEntity attacker, int age) {
      UUID saved = live.npcChoice.get(attacker.getUUID());
      if (saved != null) {
         if (saved.equals(live.caster.getUUID())) {
            if (!MirrorMasqueradeRules.isCasterUntargetable(live.state, age) && live.caster.isAlive()) {
               return live.caster;
            }

            live.npcChoice.remove(attacker.getUUID());
         } else {
            MirrorMasqueradeCopyEntity copy = live.entityByUuid(saved);
            if (copy != null) {
               return copy;
            }

            live.npcChoice.remove(attacker.getUUID());
         }
      }

      MirrorMasqueradeRules.Body casterBody = new MirrorMasqueradeRules.Body(
         live.caster.getUUID().toString(), arr(live.caster.position()), null, live.caster.isAlive()
      );
      MirrorMasqueradeRules.TargetPick pick = MirrorMasqueradeRules.chooseNpcTarget(live.state, casterBody, age, attacker.getRandom().nextDouble());
      if (pick == null) {
         return null;
      } else {
         Entity chosen = (Entity)(pick.kind() == MirrorMasqueradeRules.TargetKind.CASTER ? live.caster : live.entityByRuleId(pick.id()));
         if (chosen != null) {
            live.npcChoice.put(attacker.getUUID(), chosen.getUUID());
         }

         return chosen;
      }
   }

   private static MirrorMasqueradeRules.World world(final ServerLevel level, final LivingEntity caster, final Vec3 refPos) {
      return new MirrorMasqueradeRules.World() {
         @Override
         public boolean loaded(double x, double z) {
            return level.hasChunkAt(BlockPos.containing(x, refPos.y, z));
         }

         @Override
         public boolean free(double x, double y, double z) {
            if (!level.hasChunkAt(BlockPos.containing(x, y, z))) {
               return false;
            } else if (caster instanceof ServerPlayer sp && SoftWalls.blocksStep(sp, refPos, new Vec3(x, y, z), 0.33999999999999997, 0.5)) {
               return false;
            } else {
               AABB box = new AABB(x - 0.29, y + 0.02, z - 0.29, x + 0.29, y + 1.78, z + 0.29);
               return !level.getBlockCollisions(caster, box).iterator().hasNext();
            }
         }

         @Nullable
         @Override
         public Double floor(double x, double z, double y) {
            double gy = ScrollServer.ground(level, x, z, y, 3.55);
            return Double.isFinite(gy) ? gy : null;
         }

         @Override
         public boolean wet(double x, double y, double z) {
            BlockPos bp = BlockPos.containing(x, y + 0.1, z);
            return level.hasChunkAt(bp) && !level.getFluidState(bp).isEmpty();
         }
      };
   }

   private static double[] arr(Vec3 v) {
      return new double[]{v.x, v.y, v.z};
   }

   private static double yawRad(LivingEntity e) {
      return Math.toRadians(e.getYRot());
   }

   private static void remove(MirrorMasqueradeSpell.Live live) {
      ACTIVE.remove(live.caster.getUUID(), live);
      live.state.active = false;

      for (int i = 0; i < 3; i++) {
         discardCopy(live, i);
      }

      live.npcChoice.clear();
      live.vanillaSwingAt.clear();
   }

   public static void drop(UUID casterId) {
      MirrorMasqueradeSpell.Live live = ACTIVE.get(casterId);
      if (live != null) {
         remove(live);
      }
   }

   public static void dropFor(Collection<UUID> members) {
      for (UUID id : members) {
         drop(id);
      }
   }

   static void clearAll() {
      for (MirrorMasqueradeSpell.Live live : List.copyOf(ACTIVE.values())) {
         remove(live);
      }

      ACTIVE.clear();
   }

   @Nullable
   public static MirrorMasqueradeSpell.QaView qa(LivingEntity caster) {
      MirrorMasqueradeSpell.Live live = ACTIVE.get(caster.getUUID());
      if (live == null) {
         return null;
      } else {
         int age = live.age();
         return new MirrorMasqueradeSpell.QaView(
            live.state.active, MirrorMasqueradeRules.isCasterUntargetable(live.state, age), live.livingCopies(), live.shatteredCount, age
         );
      }
   }

   public static List<MirrorMasqueradeCopyEntity> qaCopies(LivingEntity caster) {
      MirrorMasqueradeSpell.Live live = ACTIVE.get(caster.getUUID());
      if (live == null) {
         return List.of();
      } else {
         List<MirrorMasqueradeCopyEntity> out = new ArrayList<>();

         for (MirrorMasqueradeCopyEntity e : live.entities) {
            if (e != null && !e.isRemoved()) {
               out.add(e);
            }
         }

         return out;
      }
   }

   private static final class CopyBarrier implements BanditRockWalls.Barrier {
      final MirrorMasqueradeSpell.Live live;
      final int index;

      CopyBarrier(MirrorMasqueradeSpell.Live live, int index) {
         this.live = live;
         this.index = index;
      }

      @Override
      public LivingEntity owner() {
         return this.live.caster;
      }

      @Override
      public double contact(Vec3 from, Vec3 to, double radius) {
         MirrorMasqueradeCopyEntity entity = this.live.entities[this.index];
         if (entity != null && !entity.isRemoved() && this.live.caster.level() == this.live.level) {
            AABB box = entity.getBoundingBox().inflate(radius);
            return box.contains(from) ? 0.0 : box.clip(from, to).map(hit -> {
               double len = from.distanceTo(to);
               return len < 1.0E-6 ? 0.0 : Math.clamp(from.distanceTo(hit) / len, 0.0, 1.0);
            }).orElse(Double.POSITIVE_INFINITY);
         } else {
            return Double.POSITIVE_INFINITY;
         }
      }

      @Override
      public boolean absorb(LivingEntity attacker, @Nullable Object impact, float damage) {
         MirrorMasqueradeCopyEntity entity = this.live.entities[this.index];
         return entity != null && !entity.isRemoved() && MirrorMasqueradeSpell.foe(this.live.caster, attacker)
            ? MirrorMasqueradeSpell.shatterCopy(this.live, this.index)
            : false;
      }
   }

   private static final class Live {
      final LivingEntity caster;
      final ServerLevel level;
      final long castStart;
      final MirrorMasqueradeRules.CastState state;
      final MirrorMasqueradeCopyEntity[] entities = new MirrorMasqueradeCopyEntity[3];
      final MirrorMasqueradeSpell.CopyBarrier[] barriers = new MirrorMasqueradeSpell.CopyBarrier[3];
      final Map<UUID, UUID> npcChoice = new HashMap<>();
      final Map<UUID, Long> vanillaSwingAt = new HashMap<>();
      boolean copiesSpawned;
      boolean postFlashReset;
      int lastAge = -1;
      int shatteredCount;

      Live(LivingEntity caster, ServerLevel level, long castStart, MirrorMasqueradeRules.CastState state) {
         this.caster = caster;
         this.level = level;
         this.castStart = castStart;
         this.state = state;
      }

      int age() {
         return (int)(this.level.getGameTime() - this.castStart);
      }

      int livingCopies() {
         int n = 0;

         for (int i = 0; i < 3; i++) {
            if (this.entities[i] != null && !this.entities[i].isRemoved() && i < this.state.copies.size() && this.state.copies.get(i).alive) {
               n++;
            }
         }

         return n;
      }

      @Nullable
      MirrorMasqueradeCopyEntity entityByRuleId(String ruleId) {
         for (int i = 0; i < this.state.copies.size() && i < 3; i++) {
            if (this.state.copies.get(i).id.equals(ruleId)) {
               MirrorMasqueradeCopyEntity e = this.entities[i];
               return e != null && !e.isRemoved() ? e : null;
            }
         }

         return null;
      }

      @Nullable
      MirrorMasqueradeCopyEntity entityByUuid(UUID uuid) {
         for (MirrorMasqueradeCopyEntity e : this.entities) {
            if (e != null && !e.isRemoved() && e.getUUID().equals(uuid)) {
               return e;
            }
         }

         return null;
      }
   }

   public record QaView(boolean active, boolean untargetable, int livingCopies, int shatteredCount, int age) {
   }
}
