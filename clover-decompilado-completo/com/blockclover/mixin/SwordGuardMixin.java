package com.blockclover.mixin;

import com.blockclover.magic.CloverSwordGuard;
import com.blockclover.quest.site.Drills;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin({LivingEntity.class})
public abstract class SwordGuardMixin {
   @ModifyVariable(
      method = {"setSprinting"},
      at = @At("HEAD"),
      argsOnly = true
   )
   private boolean blockclover$walkWhileGuarding(boolean sprint) {
      return sprint && !(this instanceof Player player && (CloverSwordGuard.blocksAttack(player) || Drills.blocksSprint(player)));
   }

   @Redirect(
      method = {"knockback(DDDLnet/minecraft/world/damagesource/DamageSource;FZ)V"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/entity/LivingEntity;onGround()Z"
      )
   )
   private boolean blockclover$groundedRecoil(LivingEntity target, double power, double x, double z, DamageSource damage, float amount, boolean fromEffect) {
      return target.onGround() && !(target instanceof ServerPlayer player && CloverSwordGuard.bracedImpact(player, damage));
   }
}
