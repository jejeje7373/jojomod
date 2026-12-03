package net.arna.jcraft.mixin_logic;

import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.gravity.api.RotationParameters;
import net.arna.jcraft.common.util.IJInputStateManagerHolder;
import net.arna.jcraft.common.util.InputStateManager;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

public class ServerPlayerEntityMixinLogic {
   public static void inject_moveToWorld_sendPacket_1(ServerPlayer serverPlayer) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(serverPlayer);
      if (gravityDirection != GravityChangerAPI.getDefaultGravityDirection(serverPlayer) && JCraft.gravityConfig.resetGravityOnDimensionChange) {
         GravityChangerAPI.setDefaultGravityDirection(serverPlayer, Direction.DOWN, new RotationParameters().rotationTime(0));
      } else {
         GravityChangerAPI.setDefaultGravityDirection(
            serverPlayer, GravityChangerAPI.getDefaultGravityDirection(serverPlayer), new RotationParameters().rotationTime(0)
         );
      }
   }

   public static void resummonStandAfterWorldMove(ServerPlayer serverPlayer, boolean hadStand, ServerLevel destination, CallbackInfoReturnable<Entity> cir) {
      if (hadStand) {
         StandEntity<?, ?> stand = JCraft.summon(destination, serverPlayer);
         if (stand != null) {
            stand.setPlaySummonSound(false);
         }
      }
   }

   public static void doNotPlayDesummonSoundWhenMovingWorld(ServerPlayer serverPlayer, ServerLevel destination, CallbackInfoReturnable<Entity> cir) {
      StandEntity<?, ?> stand = JUtils.getStand(serverPlayer);
      if (stand != null) {
         stand.setPlayDesummonSound(false);
      }
   }

   public static void copyInputStateManagerUponCopy(InputStateManager thisManager, ServerPlayer oldPlayer, boolean alive, CallbackInfo ci) {
      if (alive) {
         InputStateManager old = ((IJInputStateManagerHolder)oldPlayer).jcraft$getJInputStateManager();
         thisManager.copyFrom(old);
      }
   }

   public static void jcraft$dropItem(
      ServerPlayer serverPlayer, ItemStack stack, boolean throwRandomly, boolean retainOwnership, CallbackInfoReturnable<ItemEntity> cir
   ) {
      if (!JUtils.canAct(serverPlayer) && serverPlayer.isAlive()) {
         cir.cancel();
      }
   }
}
