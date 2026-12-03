package net.samuel.softandwet.util;

import java.util.Comparator;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.attack.enums.StunType;
import net.arna.jcraft.api.registry.JStatusRegistry;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.samuel.softandwet.common.entity.SoftAndWetBubbleEntity;

public final class LoveTrainCompat {
   private static boolean warned;

   private LoveTrainCompat() {
   }

   public static boolean matchesBeam(String namespace, String path, int mode) {
      return "jcraft_d4clt".equals(namespace) && "lt_beams".equals(path) && (mode == 1 || mode == 2);
   }

   public static boolean isLoveTrainBeam(Entity entity) {
      ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
      return "jcraft_d4clt".equals(id.getNamespace()) && "lt_beams".equals(id.getPath()) && !entity.isRemoved()
         ? matchesBeam(id.getNamespace(), id.getPath(), entity.saveWithoutId(new CompoundTag()).getInt("AnimationMode"))
         : false;
   }

   public static void guideTowardsBeams(SoftAndWetBubbleEntity bubble) {
      if (bubble.level() instanceof ServerLevel server && bubble.getBeamTarget() != null) {
         Entity locked = server.getEntity(bubble.getBeamTarget());
         if (locked != null && isLoveTrainBeam(locked) && bubble.distanceToSqr(locked) <= 2304.0) {
            steer(bubble, locked);
            return;
         }

         bubble.setBeamTarget(null);
      }

      Vec3 forward = bubble.getOwner() == null ? bubble.getDeltaMovement().normalize() : bubble.getOwner().getLookAngle();
      bubble.level()
         .getEntities(bubble, bubble.getBoundingBox().inflate(32.0), LoveTrainCompat::isLoveTrainBeam)
         .stream()
         .filter(beam -> beam.position().subtract(bubble.position()).dot(forward) >= 0.0)
         .filter(
            beam -> bubble.level().clip(new ClipContext(bubble.position(), beam.getBoundingBox().getCenter(), Block.COLLIDER, Fluid.NONE, bubble)).getType()
                  == Type.MISS
         )
         .min(Comparator.comparingDouble(bubble::distanceToSqr))
         .ifPresent(beam -> {
            bubble.setBeamTarget(beam.getUUID());
            steer(bubble, beam);
         });
   }

   private static void steer(SoftAndWetBubbleEntity bubble, Entity beam) {
      bubble.setDeltaMovement(beam.getBoundingBox().getCenter().subtract(bubble.position()).normalize().scale(1.4));
   }

   public static void breakBeams(Entity beam) {
      CompoundTag state = beam.saveWithoutId(new CompoundTag());
      if (beam.level() instanceof ServerLevel level
         && state.hasUUID("FollowTarget")
         && level.getEntity(state.getUUID("FollowTarget")) instanceof LivingEntity target) {
         StandEntity stand = JUtils.getStand(target);
         if (stand != null && stand.getClass().getName().startsWith("net.arna.jcraft_d4clt.")) {
            try {
               stand.cancelMove();
               stand.getClass().getMethod("cancelLoveTrain").invoke(stand);
               stand.getClass().getMethod("cancelLoveTrainStartupBeams").invoke(stand);
            } catch (ReflectiveOperationException var6) {
               if (!warned) {
                  JCraft.LOGGER.warn("Unable to end Love Train protection after Go Beyond hit", var6);
                  warned = true;
               }
            }
         }

         JUtils.cancelMoves(target);
         JCraft.stun(target, 40, StunType.UNBURSTABLE.ordinal(), beam);
         target.addEffect(new MobEffectInstance((MobEffect)JStatusRegistry.STANDLESS.get(), 100, 0, false, true, true));
      }

      beam.discard();
   }
}
