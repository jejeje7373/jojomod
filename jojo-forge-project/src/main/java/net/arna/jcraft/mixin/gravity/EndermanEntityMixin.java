package net.arna.jcraft.mixin.gravity;

import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin({EnderMan.class})
public abstract class EndermanEntityMixin {
   @Redirect(
      method = {"isLookingAtMe"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/entity/player/Player;getEyeY()D"
      )
   )
   private double redirect_isPlayerStaring_getEyeY_0(Player playerEntity) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(playerEntity);
      return gravityDirection == Direction.DOWN ? playerEntity.getEyeY() : playerEntity.getEyePosition().y;
   }

   @Redirect(
      method = {"isLookingAtMe"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/entity/player/Player;getX()D"
      )
   )
   private double redirect_isPlayerStaring_getX_0(Player playerEntity) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(playerEntity);
      return gravityDirection == Direction.DOWN ? playerEntity.getX() : playerEntity.getEyePosition().x;
   }

   @Redirect(
      method = {"isLookingAtMe"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/entity/player/Player;getZ()D",
         ordinal = 0
      )
   )
   private double redirect_isPlayerStaring_getZ_0(Player playerEntity) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(playerEntity);
      return gravityDirection == Direction.DOWN ? playerEntity.getZ() : playerEntity.getEyePosition().z;
   }

   @Redirect(
      method = {"teleportTowards"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/entity/Entity;getEyeY()D"
      )
   )
   private double redirect_teleportTo_getEyeY_0(Entity entity) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(entity);
      return gravityDirection == Direction.DOWN ? entity.getEyeY() : entity.getEyePosition().y;
   }

   @Redirect(
      method = {"teleportTowards"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/entity/Entity;getX()D"
      )
   )
   private double redirect_teleportTo_getX_0(Entity entity) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(entity);
      return gravityDirection == Direction.DOWN ? entity.getX() : entity.getEyePosition().x;
   }

   @Redirect(
      method = {"teleportTowards"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/entity/Entity;getZ()D",
         ordinal = 0
      )
   )
   private double redirect_teleportTo_getZ_0(Entity entity) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(entity);
      return gravityDirection == Direction.DOWN ? entity.getZ() : entity.getEyePosition().z;
   }
}
