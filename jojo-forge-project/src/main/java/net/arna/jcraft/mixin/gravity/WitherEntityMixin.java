package net.arna.jcraft.mixin.gravity;

import java.util.function.Predicate;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.gravity.util.RotationUtil;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({WitherBoss.class})
public abstract class WitherEntityMixin {
   @Shadow
   public static Predicate<LivingEntity> LIVING_ENTITY_SELECTOR;

   @Redirect(
      method = {"performRangedAttack(ILnet/minecraft/world/entity/LivingEntity;)V"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/entity/LivingEntity;getX()D"
      )
   )
   private double redirect_shootSkullAt_getX_0(LivingEntity target) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(target);
      return gravityDirection == Direction.DOWN
         ? target.getX()
         : target.position().add(RotationUtil.vecPlayerToWorld(0.0, (double)target.getEyeHeight() * 0.5, 0.0, gravityDirection)).x;
   }

   @Redirect(
      method = {"performRangedAttack(ILnet/minecraft/world/entity/LivingEntity;)V"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/entity/LivingEntity;getY()D",
         ordinal = 0
      )
   )
   private double redirect_shootSkullAt_getY_0(LivingEntity target) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(target);
      return gravityDirection == Direction.DOWN
         ? target.getY()
         : target.position().add(RotationUtil.vecPlayerToWorld(0.0, (double)target.getEyeHeight() * 0.5, 0.0, gravityDirection)).y
            - (double)target.getEyeHeight() * 0.5;
   }

   @Redirect(
      method = {"performRangedAttack(ILnet/minecraft/world/entity/LivingEntity;)V"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/entity/LivingEntity;getZ()D",
         ordinal = 0
      )
   )
   private double redirect_shootSkullAt_getZ_0(LivingEntity target) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(target);
      return gravityDirection == Direction.DOWN
         ? target.getZ()
         : target.position().add(RotationUtil.vecPlayerToWorld(0.0, (double)target.getEyeHeight() * 0.5, 0.0, gravityDirection)).z;
   }

   @Redirect(
      method = {"aiStep"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/entity/Entity;getEyeY()D"
      )
   )
   private double redirect_tickMovement_getEyeY_0(Entity entity) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(entity);
      return gravityDirection == Direction.DOWN ? entity.getEyeY() : entity.getEyePosition().y;
   }

   @Redirect(
      method = {"aiStep"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/entity/Entity;getX()D"
      )
   )
   private double redirect_tickMovement_getX_0(Entity entity) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(entity);
      return gravityDirection == Direction.DOWN ? entity.getX() : entity.getEyePosition().x;
   }

   @Redirect(
      method = {"aiStep"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/entity/Entity;getZ()D",
         ordinal = 0
      )
   )
   private double redirect_tickMovement_getZ_0(Entity entity) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(entity);
      return gravityDirection == Direction.DOWN ? entity.getZ() : entity.getEyePosition().z;
   }

   @Inject(
      at = {@At("TAIL")},
      method = {"<clinit>"}
   )
   private static void dont_attack_player_stands_in_creative(CallbackInfo ci) {
      Predicate<LivingEntity> oldSelector = LIVING_ENTITY_SELECTOR;
      LIVING_ENTITY_SELECTOR = oldSelector.and(arg -> {
         LivingEntity maybeUser = JUtils.getUserIfStand(arg);
         if (!(maybeUser instanceof Player player)) {
            return maybeUser != arg ? oldSelector.test(maybeUser) : true;
         } else {
            return !player.isCreative() && !player.isSpectator();
         }
      });
      WitherBoss.TARGETING_CONDITIONS.selector(LIVING_ENTITY_SELECTOR);
   }
}
