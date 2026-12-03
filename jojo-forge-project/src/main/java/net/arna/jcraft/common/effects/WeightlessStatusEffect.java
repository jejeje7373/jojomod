package net.arna.jcraft.common.effects;

import java.util.Random;
import net.arna.jcraft.api.component.living.CommonMiscComponent;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.gravity.util.Gravity;
import net.arna.jcraft.common.gravity.util.RotationUtil;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeMap;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;

public class WeightlessStatusEffect extends MobEffect {
   private static final Random random = new Random();

   public WeightlessStatusEffect() {
      super(MobEffectCategory.NEUTRAL, 17);
   }

   public boolean isDurationEffectTick(int duration, int amplifier) {
      return amplifier == 1;
   }

   public void applyEffectTick(LivingEntity entity, int amplifier) {
      Level world = entity.level();
      Vec3 pos = entity.position();
      Vec3 downPos = pos.add(RotationUtil.vecPlayerToWorld(0.0, -5.0, 0.0, GravityChangerAPI.getGravityDirection(entity)));
      if (entity.level().isClientSide) {
         world.addParticle(
            ParticleTypes.REVERSE_PORTAL,
            pos.x + random.nextDouble() - 0.5,
            pos.y + random.nextDouble() - 0.5,
            pos.z + random.nextDouble() - 0.5,
            0.0,
            0.0,
            0.0
         );
      } else {
         CommonMiscComponent misc = JComponentPlatformUtils.getMiscData(entity);
         if (!entity.isAlive()) {
            entity.removeEffect(this);
            return;
         }

         HitResult hitResult = world.clip(new ClipContext(pos, downPos, Block.COLLIDER, Fluid.NONE, entity));
         if (hitResult.getType() == Type.BLOCK) {
            misc.setHoverTime(0);
         } else {
            int newHoverTime = misc.getHoverTime() + 1;
            misc.setHoverTime(newHoverTime);
            if (newHoverTime > 10) {
               entity.removeEffect(this);
            }
         }
      }
   }

   public void addAttributeModifiers(LivingEntity entity, AttributeMap attributes, int amplifier) {
      super.addAttributeModifiers(entity, attributes, amplifier);
      if (!entity.level().isClientSide) {
         CommonMiscComponent misc = JComponentPlatformUtils.getMiscData(entity);
         misc.setPrevNoGrav(entity.isNoGravity());
         misc.setHoverTime(0);
         if (!entity.isDeadOrDying()) {
            Direction lookDir = JUtils.getLookDirection(entity);
            if (amplifier == 1) {
               if (lookDir != GravityChangerAPI.getGravityDirection(entity)) {
                  GravityChangerAPI.addGravity(entity, new Gravity(lookDir, 1, 200, "effect"));
               }
            } else {
               entity.setNoGravity(true);
            }
         }
      }
   }

   public void removeAttributeModifiers(LivingEntity entity, AttributeMap attributes, int amplifier) {
      super.removeAttributeModifiers(entity, attributes, amplifier);
      if (!entity.level().isClientSide) {
         GravityChangerAPI.clearGravity(entity);
         if (!JComponentPlatformUtils.getMiscData(entity).getPrevNoGrav()) {
            entity.setNoGravity(false);
         }
      }
   }
}
