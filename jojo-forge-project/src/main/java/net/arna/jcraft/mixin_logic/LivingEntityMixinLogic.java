package net.arna.jcraft.mixin_logic;

import lombok.NonNull;
import net.arna.jcraft.api.registry.JStatusRegistry;
import net.arna.jcraft.common.effects.AbstractFluidWalkingEffect;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.gravity.util.RotationUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;

public class LivingEntityMixinLogic {
   public static double redirect_travel_getY_0(LivingEntity livingEntity) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(livingEntity);
      return gravityDirection == Direction.DOWN ? livingEntity.getY() : RotationUtil.vecWorldToPlayer(livingEntity.position(), gravityDirection).y;
   }

   public static Vec3 modify_travel_Vec3d_2(Entity entity, Vec3 vec3d) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(entity);
      return gravityDirection == Direction.DOWN ? vec3d : RotationUtil.vecWorldToPlayer(vec3d, gravityDirection);
   }

   public static BlockPos modify_playBlockFallSound_getBlockState_0(Entity entity, BlockPos blockPos, Vec3 thisVec3d) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(entity);
      return gravityDirection == Direction.DOWN
         ? blockPos
         : BlockPos.containing(thisVec3d.add(RotationUtil.vecPlayerToWorld(0.0, -0.20000000298023224, 0.0, gravityDirection)));
   }

   public static Vec3 redirect_canSee_new_0(Entity entity, double x, double y, double z, Vec3 eyePos) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(entity);
      return gravityDirection == Direction.DOWN ? new Vec3(x, y, z) : eyePos;
   }

   public static boolean canWalkOnLiquid(@NonNull Level level, @NonNull LivingEntity living) {
      if (level == null) {
         throw new NullPointerException("level is marked non-null but is null");
      } else if (living == null) {
         throw new NullPointerException("living is marked non-null but is null");
      } else {
         BlockPos below = living.blockPosition().below();
         BlockPos[] toCheck = new BlockPos[]{below};
         if (!level.getFluidState(living.blockPosition().above()).isEmpty()) {
            return false;
         } else {
            for (BlockPos pos : toCheck) {
               FluidState state = level.getFluidState(living.blockPosition().below());
               AbstractFluidWalkingEffect[] walkingEffects = new AbstractFluidWalkingEffect[]{(AbstractFluidWalkingEffect)JStatusRegistry.WATER_WALKING.get()};

               for (AbstractFluidWalkingEffect walkingEffect : walkingEffects) {
                  if (living.hasEffect(walkingEffect) && !state.isEmpty() && walkingEffect.supports(state.getType())) {
                     return true;
                  }
               }
            }

            return false;
         }
      }
   }
}
