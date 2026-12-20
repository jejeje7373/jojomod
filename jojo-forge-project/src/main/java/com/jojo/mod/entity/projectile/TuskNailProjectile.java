package com.jojo.mod.entity.projectile;

import com.jojo.mod.combat.CombatTargetRules;
import com.jojo.mod.entity.TuskRotationHoleEntity;
import com.jojo.mod.registry.ModEntities;
import com.jojo.mod.registry.ModItems;
import com.jojo.mod.spin.SpinData;
import com.jojo.mod.stand.entity.AbstractStandEntity;
import com.jojo.mod.stand.tusk.TuskCombatHandler;
import com.jojo.mod.stand.tusk.TuskDamageSources;
import com.jojo.mod.stand.tusk.TuskData;
import com.jojo.mod.stand.tusk.TuskSoundManager;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import java.util.Comparator;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.entity.PartEntity;

public final class TuskNailProjectile extends ThrowableItemProjectile {
   public static final int MODE_NORMAL = 0;
   public static final int MODE_GOLDEN = 1;
   public static final int MODE_GUIDED = 2;
   public static final int MODE_RUSH_MARKER = 3;
   public static final int MODE_INFINITE = 4;
   public static final int MODE_ACT4_V_RUSH_MARKER = 5;
   public static final int VISUAL_DEFAULT = 0;
   public static final int VISUAL_MANGA_SHOT = 1;
   public static final float MANGA_SHOT_SPEED = 9.0F;
   private UUID guidedTargetUuid;
   private static final EntityDataAccessor<Integer> ACT = SynchedEntityData.defineId(TuskNailProjectile.class, EntityDataSerializers.INT);
   private static final EntityDataAccessor<Integer> MODE = SynchedEntityData.defineId(TuskNailProjectile.class, EntityDataSerializers.INT);
   private static final EntityDataAccessor<Float> DAMAGE = SynchedEntityData.defineId(TuskNailProjectile.class, EntityDataSerializers.FLOAT);
   private static final EntityDataAccessor<Boolean> BYPASS_HURT_INVULNERABILITY = SynchedEntityData.defineId(
      TuskNailProjectile.class, EntityDataSerializers.BOOLEAN
   );
   private static final EntityDataAccessor<Boolean> FIRING_RIGHT = SynchedEntityData.defineId(TuskNailProjectile.class, EntityDataSerializers.BOOLEAN);
   private static final EntityDataAccessor<Boolean> ACT2_Z_EVOLUTION_TRIGGER = SynchedEntityData.defineId(
      TuskNailProjectile.class, EntityDataSerializers.BOOLEAN
   );
   private static final EntityDataAccessor<Integer> VISUAL_STYLE = SynchedEntityData.defineId(TuskNailProjectile.class, EntityDataSerializers.INT);
   private static final EntityDataAccessor<Boolean> HAS_VISUAL_ORIGIN = SynchedEntityData.defineId(TuskNailProjectile.class, EntityDataSerializers.BOOLEAN);
   private static final EntityDataAccessor<Long> VISUAL_ORIGIN_X_BITS = SynchedEntityData.defineId(TuskNailProjectile.class, EntityDataSerializers.LONG);
   private static final EntityDataAccessor<Long> VISUAL_ORIGIN_Y_BITS = SynchedEntityData.defineId(TuskNailProjectile.class, EntityDataSerializers.LONG);
   private static final EntityDataAccessor<Long> VISUAL_ORIGIN_Z_BITS = SynchedEntityData.defineId(TuskNailProjectile.class, EntityDataSerializers.LONG);
   private static final EntityDataAccessor<Float> LAUNCH_DIR_X = SynchedEntityData.defineId(TuskNailProjectile.class, EntityDataSerializers.FLOAT);
   private static final EntityDataAccessor<Float> LAUNCH_DIR_Y = SynchedEntityData.defineId(TuskNailProjectile.class, EntityDataSerializers.FLOAT);
   private static final EntityDataAccessor<Float> LAUNCH_DIR_Z = SynchedEntityData.defineId(TuskNailProjectile.class, EntityDataSerializers.FLOAT);
   private static final EntityDataAccessor<Float> LAUNCH_SPEED = SynchedEntityData.defineId(TuskNailProjectile.class, EntityDataSerializers.FLOAT);

   public TuskNailProjectile(EntityType<? extends TuskNailProjectile> type, Level level) {
      super(type, level);
   }

   public TuskNailProjectile(Level level, LivingEntity owner) {
      super((EntityType)ModEntities.TUSK_NAIL_PROJECTILE.get(), owner, level);
   }

   protected void defineSynchedData() {
      super.defineSynchedData();
      this.entityData.define(ACT, 1);
      this.entityData.define(MODE, 0);
      this.entityData.define(DAMAGE, 4.0F);
      this.entityData.define(BYPASS_HURT_INVULNERABILITY, false);
      this.entityData.define(FIRING_RIGHT, true);
      this.entityData.define(ACT2_Z_EVOLUTION_TRIGGER, false);
      this.entityData.define(VISUAL_STYLE, 0);
      this.entityData.define(HAS_VISUAL_ORIGIN, false);
      this.entityData.define(VISUAL_ORIGIN_X_BITS, Double.doubleToRawLongBits(0.0));
      this.entityData.define(VISUAL_ORIGIN_Y_BITS, Double.doubleToRawLongBits(0.0));
      this.entityData.define(VISUAL_ORIGIN_Z_BITS, Double.doubleToRawLongBits(0.0));
      this.entityData.define(LAUNCH_DIR_X, 0.0F);
      this.entityData.define(LAUNCH_DIR_Y, 0.0F);
      this.entityData.define(LAUNCH_DIR_Z, 0.0F);
      this.entityData.define(LAUNCH_SPEED, 0.0F);
   }

   @Override
   public void shoot(double x, double y, double z, float velocity, float inaccuracy) {
      super.shoot(x, y, z, velocity, inaccuracy);
      Vec3 motion = this.getDeltaMovement();
      double len = motion.length();
      if (len > 1.0E-6) {
         this.entityData.set(LAUNCH_DIR_X, (float)(motion.x / len));
         this.entityData.set(LAUNCH_DIR_Y, (float)(motion.y / len));
         this.entityData.set(LAUNCH_DIR_Z, (float)(motion.z / len));
         this.entityData.set(LAUNCH_SPEED, (float)len);
      }
   }

   @Override
   public void lerpMotion(double x, double y, double z) {
      if (this.level().isClientSide() && (Integer)this.entityData.get(VISUAL_STYLE) == 1 && (Integer)this.entityData.get(MODE) != 2) {
         float speed = (Float)this.entityData.get(LAUNCH_SPEED);
         if (speed > 0.01F) {
            super.lerpMotion(
               (double)(Float)this.entityData.get(LAUNCH_DIR_X) * (double)speed,
               (double)(Float)this.entityData.get(LAUNCH_DIR_Y) * (double)speed,
               (double)(Float)this.entityData.get(LAUNCH_DIR_Z) * (double)speed
            );
            return;
         }
      }
      super.lerpMotion(x, y, z);
   }

   public void configure(int act, int mode, float damage) {
      this.configure(act, mode, damage, false);
   }

   public void configure(int act, int mode, float damage, boolean bypassHurtInvulnerability) {
      this.entityData.set(ACT, Math.max(1, Math.min(4, act)));
      this.entityData.set(MODE, Math.max(0, Math.min(5, mode)));
      this.entityData.set(DAMAGE, Math.max(0.0F, damage));
      this.entityData.set(BYPASS_HURT_INVULNERABILITY, bypassHurtInvulnerability);
   }

   public int getMode() {
      return (Integer)this.entityData.get(MODE);
   }

   public int getAct() {
      return (Integer)this.entityData.get(ACT);
   }

   public void setGuidedTarget(LivingEntity target) {
      this.guidedTargetUuid = target == null ? null : target.getUUID();
   }

   public void setFiringRight(boolean firingRight) {
      this.entityData.set(FIRING_RIGHT, firingRight);
   }

   public boolean isFiringRight() {
      return (Boolean)this.entityData.get(FIRING_RIGHT);
   }

   public void setAct2ZEvolutionTrigger(boolean evolutionTrigger) {
      this.entityData.set(ACT2_Z_EVOLUTION_TRIGGER, evolutionTrigger);
   }

   public boolean isAct2ZEvolutionTrigger() {
      return (Boolean)this.entityData.get(ACT2_Z_EVOLUTION_TRIGGER);
   }

   public int getVisualStyle() {
      return (Integer)this.entityData.get(VISUAL_STYLE);
   }

   public void setVisualStyle(int visualStyle) {
      this.entityData.set(VISUAL_STYLE, visualStyle == 1 ? 1 : 0);
   }

   public void setVisualOrigin(Vec3 origin) {
      if (origin != null && Double.isFinite(origin.x) && Double.isFinite(origin.y) && Double.isFinite(origin.z)) {
         this.entityData.set(VISUAL_ORIGIN_X_BITS, Double.doubleToRawLongBits(origin.x));
         this.entityData.set(VISUAL_ORIGIN_Y_BITS, Double.doubleToRawLongBits(origin.y));
         this.entityData.set(VISUAL_ORIGIN_Z_BITS, Double.doubleToRawLongBits(origin.z));
         this.entityData.set(HAS_VISUAL_ORIGIN, true);
      } else {
         this.entityData.set(HAS_VISUAL_ORIGIN, false);
      }
   }

   public boolean hasVisualOrigin() {
      return (Boolean)this.entityData.get(HAS_VISUAL_ORIGIN);
   }

   public Vec3 getVisualOrigin() {
      return new Vec3(
         Double.longBitsToDouble((Long)this.entityData.get(VISUAL_ORIGIN_X_BITS)),
         Double.longBitsToDouble((Long)this.entityData.get(VISUAL_ORIGIN_Y_BITS)),
         Double.longBitsToDouble((Long)this.entityData.get(VISUAL_ORIGIN_Z_BITS))
      );
   }

   protected Item getDefaultItem() {
      return (Item)ModItems.TUSK_NAIL.get();
   }

   protected float getGravity() {
      return 0.0F;
   }

   protected boolean canHitEntity(Entity target) {
      LivingEntity resolved = resolveLivingTarget(target);
      if (resolved == null || resolved == this.getOwner() || resolved instanceof AbstractStandEntity) {
         return false;
      } else {
         if (resolved instanceof AbstractHorse horse && horse.isTamed()) {
            return false;
         }

         if (this.getOwner() instanceof ServerPlayer owner && (owner.isAlliedTo(resolved) || !CombatTargetRules.canReceiveJojoAttack(owner, resolved))) {
            return false;
         }

         return this.getAct() < 2 ? super.canHitEntity(target) : target.isAlive() && !target.isSpectator() && target.isPickable();
      }
   }

   public void tick() {
      if (this.level().isClientSide() && (Integer)this.entityData.get(VISUAL_STYLE) == 1 && (Integer)this.entityData.get(MODE) != 2) {
         float speed = (Float)this.entityData.get(LAUNCH_SPEED);
         if (speed > 0.01F) {
            this.setDeltaMovement(
               (double)(Float)this.entityData.get(LAUNCH_DIR_X) * (double)speed,
               (double)(Float)this.entityData.get(LAUNCH_DIR_Y) * (double)speed,
               (double)(Float)this.entityData.get(LAUNCH_DIR_Z) * (double)speed
            );
         }
      }
      if (!this.level().isClientSide() && ((Integer)this.entityData.get(MODE) == 2 || this.guidedTargetUuid != null)) {
         LivingEntity closest = this.resolveLockedGuidedTarget();
         boolean lockedGuidance = closest != null;
         if (closest == null && (Integer)this.entityData.get(MODE) == 2) {
            closest = this.level()
               .getEntitiesOfClass(LivingEntity.class, this.getBoundingBox().inflate(8.0), living -> living != this.getOwner() && living.isAlive())
               .stream()
               .min(Comparator.comparingDouble(this::distanceToSqr))
               .orElse(null);
         }

         if (closest != null) {
            Vec3 desired = closest.getEyePosition().subtract(this.position());
            if (desired.lengthSqr() > 1.0E-8) {
               desired = desired.normalize();
               double guidedSpeed = this.entityData.get(VISUAL_STYLE) == 1 ? 9.0 : 1.75;
               Vec3 guidedDirection = lockedGuidance ? desired : this.getDeltaMovement().scale(0.78).add(desired.scale(0.38)).normalize();
               this.setDeltaMovement(guidedDirection.scale(guidedSpeed));
            }
         }
      }

      if (this.level().isClientSide() || this.getAct() < 2 || !this.hitAct2PlusEntityWithoutProjectileImpact()) {
         super.tick();
         if ((Integer)this.entityData.get(VISUAL_STYLE) == 1 && !this.isRemoved() && this.getDeltaMovement().lengthSqr() > 1.0E-8) {
            this.setDeltaMovement(this.getDeltaMovement().normalize().scale(9.0));
         }

         int maxTicks = (Integer)this.entityData.get(VISUAL_STYLE) == 1 ? 24 : 100;
         if (!this.level().isClientSide() && this.tickCount > maxTicks) {
            this.discard();
         }
      }
   }

   private boolean hitAct2PlusEntityWithoutProjectileImpact() {
      Vec3 start = this.position();
      Vec3 movement = this.getDeltaMovement();
      if (movement.lengthSqr() <= 1.0E-10) {
         return false;
      } else {
         Vec3 end = start.add(movement);
         BlockHitResult blockHit = this.level().clip(new ClipContext(start, end, Block.COLLIDER, Fluid.NONE, this));
         double maximumDistanceSqr = start.distanceToSqr(blockHit.getLocation());
         EntityHitResult entityHit = ProjectileUtil.getEntityHitResult(
            this, start, end, this.getBoundingBox().expandTowards(movement).inflate(1.0), this::canHitEntity, maximumDistanceSqr
         );
         if (entityHit != null && !(start.distanceToSqr(entityHit.getLocation()) > maximumDistanceSqr)) {
            this.onHitEntity(entityHit);
            return this.isRemoved();
         } else {
            return false;
         }
      }
   }

   private LivingEntity resolveLockedGuidedTarget() {
      if (this.guidedTargetUuid != null && this.level() instanceof ServerLevel serverLevel) {
         Entity entity = serverLevel.getEntity(this.guidedTargetUuid);
         LivingEntity target = resolveLivingTarget(entity);
         return target != null && target.isAlive() && !target.isRemoved() && this.canHitEntity(target) ? target : null;
      } else {
         return null;
      }
   }

   protected void onHitEntity(EntityHitResult result) {
      if (!this.level().isClientSide()) {
         LivingEntity target = resolveLivingTarget(result.getEntity());
         if (this.getOwner() instanceof ServerPlayer owner && target != null) {
            int mode = (Integer)this.entityData.get(MODE);
            int act = (Integer)this.entityData.get(ACT);
            AABB collisionBox = result.getEntity().getBoundingBox();
            Vec3 impactPosition = this.resolveActualImpactPosition(collisionBox);
            TuskSoundManager.playNailHit(owner, impactPosition);
            if (mode != 4) {
               if ((Boolean)this.entityData.get(BYPASS_HURT_INVULNERABILITY)) {
                  target.invulnerableTime = 0;
               }

               target.hurt(this.resolveImpactDamageSource(owner, act), (Float)this.entityData.get(DAMAGE));
            }

            if (mode == 3 || mode == 5) {
               Vec3 surfaceNormal = resolveImpactSurfaceNormal(collisionBox, impactPosition, this.getDeltaMovement().scale(-1.0));
               int surfaceColor = this.findGroundSurfaceColor(target.position());
               TuskRotationHoleEntity hole = this.spawnHole(owner, target, impactPosition, surfaceNormal, 0, surfaceColor);
               if (mode == 5) {
                  hole.setAct4VRushMarker(true);
                  TuskCombatHandler.registerAct4VRemoteRushHole(owner, hole);
                  TuskCombatHandler.beginAct4VRemoteRushFromProjectile(owner, target, hole);
               } else {
                  TuskCombatHandler.registerAct4RemoteRushHole(owner, hole);
                  TuskCombatHandler.beginRemoteRushFromProjectile(owner, target, hole);
               }
            } else if (act >= 2) {
               Vec3 surfaceNormal = resolveImpactSurfaceNormal(collisionBox, impactPosition, this.getDeltaMovement().scale(-1.0));
               int surfaceColor = this.findGroundSurfaceColor(target.position());
               this.spawnHole(owner, target, impactPosition, surfaceNormal, 0, surfaceColor);
            }

            this.discard();
            return;
         }

         this.discard();
      }
   }

   private DamageSource resolveImpactDamageSource(ServerPlayer owner, int act) {
      return act >= 2 ? TuskDamageSources.act2PlusNail(owner.level(), owner) : owner.damageSources().thrown(this, owner);
   }

   public boolean bypassesProjectileDefenses() {
      return this.getAct() >= 2;
   }

   private Vec3 resolveActualImpactPosition(AABB collisionBox) {
      Vec3 start = this.position();
      Vec3 movement = this.getDeltaMovement();
      Vec3 end = start.add(movement);
      Optional<Vec3> exactImpact = collisionBox.clip(start, end);
      if (exactImpact.isPresent()) {
         return exactImpact.get();
      } else {
         if (movement.lengthSqr() > 1.0E-8) {
            Vec3 extendedEnd = end.add(movement.normalize().scale(0.75));
            exactImpact = collisionBox.clip(start, extendedEnd);
            if (exactImpact.isPresent()) {
               return exactImpact.get();
            }
         }

         return new Vec3(
            Math.max(collisionBox.minX, Math.min(collisionBox.maxX, end.x)),
            Math.max(collisionBox.minY, Math.min(collisionBox.maxY, end.y)),
            Math.max(collisionBox.minZ, Math.min(collisionBox.maxZ, end.z))
         );
      }
   }

   private static Vec3 resolveImpactSurfaceNormal(AABB box, Vec3 impact, Vec3 fallback) {
      double[] distances = new double[]{
         Math.abs(impact.x - box.minX),
         Math.abs(impact.x - box.maxX),
         Math.abs(impact.y - box.minY),
         Math.abs(impact.y - box.maxY),
         Math.abs(impact.z - box.minZ),
         Math.abs(impact.z - box.maxZ)
      };
      Vec3[] normals = new Vec3[]{
         new Vec3(-1.0, 0.0, 0.0),
         new Vec3(1.0, 0.0, 0.0),
         new Vec3(0.0, -1.0, 0.0),
         new Vec3(0.0, 1.0, 0.0),
         new Vec3(0.0, 0.0, -1.0),
         new Vec3(0.0, 0.0, 1.0)
      };
      int nearestFace = 0;

      for (int i = 1; i < distances.length; i++) {
         if (distances[i] < distances[nearestFace]) {
            nearestFace = i;
         }
      }

      if (Double.isFinite(distances[nearestFace])) {
         return normals[nearestFace];
      } else {
         return fallback.lengthSqr() > 1.0E-8 ? fallback.normalize() : new Vec3(0.0, 1.0, 0.0);
      }
   }

   private static LivingEntity resolveLivingTarget(Entity entity) {
      if (entity instanceof LivingEntity) {
         return (LivingEntity)entity;
      } else {
         if (entity instanceof PartEntity<?> part) {
            Entity var3 = part.getParent();
            if (var3 instanceof LivingEntity) {
               return (LivingEntity)var3;
            }
         }

         return null;
      }
   }

   protected void onHitBlock(BlockHitResult result) {
      if (!this.level().isClientSide()) {
         if (this.getOwner() instanceof ServerPlayer owner) {
            TuskSoundManager.playNailHit(owner, result.getLocation());
            int act = (Integer)this.entityData.get(ACT);
            boolean evolutionWormholeStarted = false;
            if (act == 2
               && this.isAct2ZEvolutionTrigger()
               && TuskData.getUnlockedAct(owner) < 3
               && result.getDirection().getStepY() > 0
               && owner.isCrouching()
               && owner.distanceToSqr(result.getLocation()) <= 16.0) {
               if (!SpinData.hasCompletedLesson(owner, 4)) {
                  owner.displayClientMessage(
                     Component.literal("¡Completa primero el Pass Condition de la Lección 4 en Gyro's Lesson Note!")
                        .withStyle(ChatFormatting.GOLD),
                     true
                  );
               } else if (owner.getHealth() > owner.getMaxHealth() * 0.3F) {
                  owner.displayClientMessage(
                     Component.literal("¡Pass Condition de Tusk ACT 3: necesitas 30% de vida o menos para dispararte a ti mismo!")
                        .withStyle(ChatFormatting.LIGHT_PURPLE),
                     true
                  );
               } else if (owner.isPassenger() || !owner.onGround()) {
                  owner.displayClientMessage(
                     Component.literal("¡Pass Condition de Tusk ACT 3: baja del caballo y pisa suelo firme!")
                        .withStyle(ChatFormatting.LIGHT_PURPLE),
                     true
                  );
               } else {
                  evolutionWormholeStarted = TuskCombatHandler.beginAct3Evolution(owner, result.getLocation(), this.isFiringRight());
               }
            }

            if (act >= 2 && !evolutionWormholeStarted) {
               Vec3 surfaceNormal = Vec3.atLowerCornerOf(result.getDirection().getNormal());
               int surfaceColor = this.surfaceColorAt(result.getBlockPos());
               this.spawnHole(owner, null, result.getLocation(), surfaceNormal, 1, surfaceColor);
               TuskRotationHoleEntity mobileHole = this.spawnHole(owner, null, result.getLocation(), surfaceNormal, 0, surfaceColor);
               if ((Integer)this.entityData.get(MODE) == 3) {
                  TuskCombatHandler.registerAct4RemoteRushHole(owner, mobileHole);
               } else if ((Integer)this.entityData.get(MODE) == 5) {
                  mobileHole.setAct4VRushMarker(true);
                  TuskCombatHandler.registerAct4VRemoteRushHole(owner, mobileHole);
               }
            }
         }

         this.discard();
      }
   }

   private TuskRotationHoleEntity spawnHole(ServerPlayer owner, LivingEntity target, Vec3 position, Vec3 surfaceNormal, int role, int surfaceColor) {
      TuskRotationHoleEntity hole = new TuskRotationHoleEntity(this.level(), owner, position, target, surfaceNormal, role, surfaceColor);
      this.level().addFreshEntity(hole);
      return hole;
   }

   private int findGroundSurfaceColor(Vec3 around) {
      BlockPos start = BlockPos.containing(around.x, around.y + 0.2, around.z);

      for (int offset = 0; offset <= 4; offset++) {
         BlockPos candidate = start.below(offset);
         BlockState state = this.level().getBlockState(candidate);
         if (!state.isAir() || !state.getFluidState().isEmpty()) {
            return this.surfaceColorAt(candidate);
         }
      }

      return 7892834;
   }

   private int surfaceColorAt(BlockPos blockPos) {
      BlockState state = this.level().getBlockState(blockPos);
      int color = state.getMapColor(this.level(), blockPos).col & 16777215;
      return color == 0 ? 7892834 : color;
   }

   public void addAdditionalSaveData(CompoundTag tag) {
      super.addAdditionalSaveData(tag);
      tag.putInt("Act", (Integer)this.entityData.get(ACT));
      tag.putInt("Mode", (Integer)this.entityData.get(MODE));
      tag.putFloat("Damage", (Float)this.entityData.get(DAMAGE));
      tag.putBoolean("BypassHurtInvulnerability", (Boolean)this.entityData.get(BYPASS_HURT_INVULNERABILITY));
      tag.putBoolean("FiringRight", (Boolean)this.entityData.get(FIRING_RIGHT));
      tag.putBoolean("Act2ZEvolutionTrigger", (Boolean)this.entityData.get(ACT2_Z_EVOLUTION_TRIGGER));
      tag.putInt("VisualStyle", (Integer)this.entityData.get(VISUAL_STYLE));
      if (this.guidedTargetUuid != null) {
         tag.putUUID("GuidedTarget", this.guidedTargetUuid);
      }

      tag.putBoolean("HasVisualOrigin", (Boolean)this.entityData.get(HAS_VISUAL_ORIGIN));
      if ((Boolean)this.entityData.get(HAS_VISUAL_ORIGIN)) {
         Vec3 visualOrigin = this.getVisualOrigin();
         tag.putDouble("VisualOriginX", visualOrigin.x);
         tag.putDouble("VisualOriginY", visualOrigin.y);
         tag.putDouble("VisualOriginZ", visualOrigin.z);
      }
   }

   public void readAdditionalSaveData(CompoundTag tag) {
      super.readAdditionalSaveData(tag);
      this.entityData.set(ACT, tag.getInt("Act"));
      this.entityData.set(MODE, tag.getInt("Mode"));
      this.entityData.set(DAMAGE, tag.getFloat("Damage"));
      this.entityData.set(BYPASS_HURT_INVULNERABILITY, tag.getBoolean("BypassHurtInvulnerability"));
      this.entityData.set(FIRING_RIGHT, !tag.contains("FiringRight") || tag.getBoolean("FiringRight"));
      this.entityData.set(ACT2_Z_EVOLUTION_TRIGGER, tag.getBoolean("Act2ZEvolutionTrigger"));
      this.setVisualStyle(tag.getInt("VisualStyle"));
      this.guidedTargetUuid = tag.hasUUID("GuidedTarget") ? tag.getUUID("GuidedTarget") : null;
      if (tag.getBoolean("HasVisualOrigin")) {
         this.setVisualOrigin(new Vec3(tag.getDouble("VisualOriginX"), tag.getDouble("VisualOriginY"), tag.getDouble("VisualOriginZ")));
      } else {
         this.entityData.set(HAS_VISUAL_ORIGIN, false);
      }
   }
}
