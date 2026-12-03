package net.arna.jcraft.mixin.gravity;

import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.ai.goal.BegGoal;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin({BegGoal.class})
public abstract class WolfBegGoalMixin {
   @Redirect(
      method = {"tick"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/entity/player/Player;getEyeY()D"
      )
   )
   private double redirect_tick_getEyeY_0(Player playerEntity) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(playerEntity);
      return gravityDirection == Direction.DOWN ? playerEntity.getEyeY() : playerEntity.getEyePosition().y;
   }

   @Redirect(
      method = {"tick"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/entity/player/Player;getX()D"
      )
   )
   private double redirect_tick_getX_0(Player playerEntity) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(playerEntity);
      return gravityDirection == Direction.DOWN ? playerEntity.getX() : playerEntity.getEyePosition().x;
   }

   @Redirect(
      method = {"tick"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/entity/player/Player;getZ()D",
         ordinal = 0
      )
   )
   private double redirect_tick_getZ_0(Player playerEntity) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(playerEntity);
      return gravityDirection == Direction.DOWN ? playerEntity.getZ() : playerEntity.getEyePosition().z;
   }
}
