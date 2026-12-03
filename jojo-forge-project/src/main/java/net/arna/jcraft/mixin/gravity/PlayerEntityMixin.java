package net.arna.jcraft.mixin.gravity;

import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.gravity.util.RotationUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({Player.class})
public abstract class PlayerEntityMixin extends LivingEntity {
   @Shadow
   @Final
   private Abilities abilities;

   @Shadow
   public abstract EntityDimensions getDimensions(Pose var1);

   @Shadow
   protected abstract boolean isStayingOnGroundSurface();

   @Shadow
   protected abstract boolean isAboveGround();

   protected PlayerEntityMixin(EntityType<? extends LivingEntity> entityType, Level world) {
      super(entityType, world);
   }

   @Redirect(
      method = {"travel"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/entity/player/Player;getLookAngle()Lnet/minecraft/world/phys/Vec3;",
         ordinal = 0
      )
   )
   private Vec3 redirect_travel_getLookAngle_0(Player playerEntity) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(playerEntity);
      return gravityDirection == Direction.DOWN ? playerEntity.getLookAngle() : RotationUtil.vecWorldToPlayer(playerEntity.getLookAngle(), gravityDirection);
   }

   @ModifyArg(
      method = {"travel"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"
      )
   )
   private BlockPos modify_move_multiply_0(BlockPos pos) {
      Vec3 rotate = new Vec3(0.0, 0.9, 0.0);
      rotate = RotationUtil.vecPlayerToWorld(rotate, GravityChangerAPI.getGravityDirection(this));
      return BlockPos.containing(
         (double)pos.getX() - rotate.x, (double)pos.getY() - rotate.y + 0.9, (double)pos.getZ() - rotate.z
      );
   }

   @Redirect(
      method = {"drop(Lnet/minecraft/world/item/ItemStack;ZZ)Lnet/minecraft/world/entity/item/ItemEntity;"},
      at = @At(
         value = "NEW",
         target = "(Lnet/minecraft/world/level/Level;DDDLnet/minecraft/world/item/ItemStack;)Lnet/minecraft/world/entity/item/ItemEntity;"
      )
   )
   private ItemEntity redirect_dropItem_new_0(Level world, double x, double y, double z, ItemStack stack) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection((Entity)(Object)this);
      if (gravityDirection == Direction.DOWN) {
         return new ItemEntity(world, x, y, z, stack);
      } else {
         Vec3 vec3d = this.getEyePosition().subtract(RotationUtil.vecPlayerToWorld(0.0, 0.30000001192092896, 0.0, gravityDirection));
         return new ItemEntity(world, vec3d.x, vec3d.y, vec3d.z, stack);
      }
   }

   @Redirect(
      method = {"drop(Lnet/minecraft/world/item/ItemStack;ZZ)Lnet/minecraft/world/entity/item/ItemEntity;"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/entity/item/ItemEntity;setDeltaMovement(DDD)V"
      )
   )
   private void redirect_dropItem_setVelocity(ItemEntity itemEntity, double x, double y, double z) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection((Entity)(Object)this);
      if (gravityDirection == Direction.DOWN) {
         itemEntity.setDeltaMovement(x, y, z);
      } else {
         itemEntity.setDeltaMovement(RotationUtil.vecPlayerToWorld(x, y, z, gravityDirection));
      }
   }

   @Inject(
      method = {"maybeBackOffFromEdge"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void inject_adjustMovementForSneaking(Vec3 movement, MoverType type, CallbackInfoReturnable<Vec3> cir) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection((Entity)(Object)this);
      if (gravityDirection != Direction.DOWN) {
         Vec3 playerMovement = RotationUtil.vecWorldToPlayer(movement, gravityDirection);
         if (!this.abilities.flying && (type == MoverType.SELF || type == MoverType.PLAYER) && this.isStayingOnGroundSurface() && this.isAboveGround()) {
            double d = playerMovement.x;
            double e = playerMovement.z;
            double var7 = 0.05;

            while (
               d != 0.0
                  && this.level()
                     .noCollision(this, this.getBoundingBox().move(RotationUtil.vecPlayerToWorld(d, (double)(-this.maxUpStep()), 0.0, gravityDirection)))
            ) {
               if (d < 0.05 && d >= -0.05) {
                  d = 0.0;
               } else if (d > 0.0) {
                  d -= 0.05;
               } else {
                  d += 0.05;
               }
            }

            while (
               e != 0.0
                  && this.level()
                     .noCollision(this, this.getBoundingBox().move(RotationUtil.vecPlayerToWorld(0.0, (double)(-this.maxUpStep()), e, gravityDirection)))
            ) {
               if (e < 0.05 && e >= -0.05) {
                  e = 0.0;
               } else if (e > 0.0) {
                  e -= 0.05;
               } else {
                  e += 0.05;
               }
            }

            while (
               d != 0.0
                  && e != 0.0
                  && this.level()
                     .noCollision(this, this.getBoundingBox().move(RotationUtil.vecPlayerToWorld(d, (double)(-this.maxUpStep()), e, gravityDirection)))
            ) {
               if (d < 0.05 && d >= -0.05) {
                  d = 0.0;
               } else if (d > 0.0) {
                  d -= 0.05;
               } else {
                  d += 0.05;
               }

               if (e < 0.05 && e >= -0.05) {
                  e = 0.0;
               } else if (e > 0.0) {
                  e -= 0.05;
               } else {
                  e += 0.05;
               }
            }

            cir.setReturnValue(RotationUtil.vecPlayerToWorld(d, playerMovement.y, e, gravityDirection));
         } else {
            cir.setReturnValue(movement);
         }
      }
   }

   @Redirect(
      method = {"isAboveGround"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/phys/AABB;move(DDD)Lnet/minecraft/world/phys/AABB;",
         ordinal = 0
      )
   )
   private AABB redirect_isAboveGround_offset_0(AABB box, double x, double y, double z) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection((Entity)(Object)this);
      return gravityDirection == Direction.DOWN ? box.move(x, y, z) : box.move(RotationUtil.vecPlayerToWorld(x, y, z, gravityDirection));
   }

   @Redirect(
      method = {"attack"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/entity/player/Player;getYRot()F",
         ordinal = 0
      )
   )
   private float redirect_attack_getYaw_0(Player attacker, Entity target) {
      Direction targetGravityDirection = GravityChangerAPI.getGravityDirection(target);
      Direction attackerGravityDirection = GravityChangerAPI.getGravityDirection(attacker);
      return targetGravityDirection == attackerGravityDirection
         ? attacker.getYRot()
         : RotationUtil.rotWorldToPlayer(
               RotationUtil.rotPlayerToWorld(attacker.getYRot(), attacker.getXRot(), attackerGravityDirection), targetGravityDirection
            )
            .x;
   }

   @Redirect(
      method = {"attack"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/entity/player/Player;getYRot()F",
         ordinal = 1
      )
   )
   private float redirect_attack_getYaw_1(Player attacker, Entity target) {
      Direction targetGravityDirection = GravityChangerAPI.getGravityDirection(target);
      Direction attackerGravityDirection = GravityChangerAPI.getGravityDirection(attacker);
      return targetGravityDirection == attackerGravityDirection
         ? attacker.getYRot()
         : RotationUtil.rotWorldToPlayer(
               RotationUtil.rotPlayerToWorld(attacker.getYRot(), attacker.getXRot(), attackerGravityDirection), targetGravityDirection
            )
            .x;
   }

   @Redirect(
      method = {"attack"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/entity/player/Player;getYRot()F",
         ordinal = 2
      )
   )
   private float redirect_attack_getYaw_2(Player attacker) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(attacker);
      return gravityDirection == Direction.DOWN
         ? attacker.getYRot()
         : RotationUtil.rotPlayerToWorld(attacker.getYRot(), attacker.getXRot(), gravityDirection).x;
   }

   @Redirect(
      method = {"attack"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/entity/player/Player;getYRot()F",
         ordinal = 3
      )
   )
   private float redirect_attack_getYaw_3(Player attacker) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(attacker);
      return gravityDirection == Direction.DOWN
         ? attacker.getYRot()
         : RotationUtil.rotPlayerToWorld(attacker.getYRot(), attacker.getXRot(), gravityDirection).x;
   }

   @ModifyArg(
      method = {"addParticlesAroundSelf"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/level/Level;addParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V",
         ordinal = 0
      ),
      index = 1
   )
   private double modify_addDeathParticless_addParticle_0(double x) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection((Entity)(Object)this);
      if (gravityDirection == Direction.DOWN) {
         return x;
      } else {
         Vec3 vec3d = this.position()
            .subtract(RotationUtil.vecPlayerToWorld(this.position().subtract(this.getRandomX(1.0), this.getRandomY() + 1.0, this.getRandomZ(1.0)), gravityDirection));
         return vec3d.x;
      }
   }

   @ModifyArg(
      method = {"addParticlesAroundSelf"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/level/Level;addParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V",
         ordinal = 0
      ),
      index = 1
   )
   private double modify_addDeathParticless_addParticle_1(double y) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection((Entity)(Object)this);
      if (gravityDirection == Direction.DOWN) {
         return y;
      } else {
         Vec3 vec3d = this.position()
            .subtract(RotationUtil.vecPlayerToWorld(this.position().subtract(this.getRandomX(1.0), this.getRandomY() + 1.0, this.getRandomZ(1.0)), gravityDirection));
         return vec3d.y;
      }
   }

   @ModifyArg(
      method = {"addParticlesAroundSelf"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/level/Level;addParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V",
         ordinal = 0
      ),
      index = 1
   )
   private double modify_addDeathParticless_addParticle_2(double z) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection((Entity)(Object)this);
      if (gravityDirection == Direction.DOWN) {
         return z;
      } else {
         Vec3 vec3d = this.position()
            .subtract(RotationUtil.vecPlayerToWorld(this.position().subtract(this.getRandomX(1.0), this.getRandomY() + 1.0, this.getRandomZ(1.0)), gravityDirection));
         return vec3d.z;
      }
   }

   @ModifyArg(
      method = {"aiStep"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/phys/AABB;inflate(DDD)Lnet/minecraft/world/phys/AABB;",
         ordinal = 0
      ),
      index = 1
   )
   private double modify_tickMovement_expand_0(double x) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection((Entity)(Object)this);
      if (gravityDirection == Direction.DOWN) {
         return x;
      } else {
         Vec3 vec3d = RotationUtil.maskPlayerToWorld(1.0, 0.0, 1.0, gravityDirection);
         return vec3d.x;
      }
   }

   @ModifyArg(
      method = {"aiStep"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/phys/AABB;inflate(DDD)Lnet/minecraft/world/phys/AABB;",
         ordinal = 0
      ),
      index = 1
   )
   private double modify_tickMovement_expand_1(double y) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection((Entity)(Object)this);
      if (gravityDirection == Direction.DOWN) {
         return y;
      } else {
         Vec3 vec3d = RotationUtil.maskPlayerToWorld(1.0, 0.0, 1.0, gravityDirection);
         return vec3d.y;
      }
   }

   @ModifyArg(
      method = {"aiStep"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/phys/AABB;inflate(DDD)Lnet/minecraft/world/phys/AABB;",
         ordinal = 0
      ),
      index = 1
   )
   private double modify_tickMovement_expand_2(double z) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection((Entity)(Object)this);
      if (gravityDirection == Direction.DOWN) {
         return z;
      } else {
         Vec3 vec3d = RotationUtil.maskPlayerToWorld(1.0, 0.0, 1.0, gravityDirection);
         return vec3d.z;
      }
   }

   @ModifyArg(
      method = {"aiStep"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/phys/AABB;inflate(DDD)Lnet/minecraft/world/phys/AABB;",
         ordinal = 1
      ),
      index = 1
   )
   private double modify_tickMovement_expand_3(double x) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection((Entity)(Object)this);
      if (gravityDirection == Direction.DOWN) {
         return x;
      } else {
         Vec3 vec3d = RotationUtil.maskPlayerToWorld(1.0, 0.0, 1.0, gravityDirection);
         return vec3d.x;
      }
   }

   @ModifyArg(
      method = {"aiStep"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/phys/AABB;inflate(DDD)Lnet/minecraft/world/phys/AABB;",
         ordinal = 1
      ),
      index = 1
   )
   private double modify_tickMovement_expand_4(double y) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection((Entity)(Object)this);
      if (gravityDirection == Direction.DOWN) {
         return y;
      } else {
         Vec3 vec3d = RotationUtil.maskPlayerToWorld(1.0, 0.0, 1.0, gravityDirection);
         return vec3d.y;
      }
   }

   @ModifyArg(
      method = {"aiStep"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/phys/AABB;inflate(DDD)Lnet/minecraft/world/phys/AABB;",
         ordinal = 1
      ),
      index = 1
   )
   private double modify_tickMovement_expand_5(double z) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection((Entity)(Object)this);
      if (gravityDirection == Direction.DOWN) {
         return z;
      } else {
         Vec3 vec3d = RotationUtil.maskPlayerToWorld(1.0, 0.0, 1.0, gravityDirection);
         return vec3d.z;
      }
   }
}
