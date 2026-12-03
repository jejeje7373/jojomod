package net.samuel.softandwet.mixin;

import net.arna.jcraft.api.attack.enums.MoveClass;
import net.arna.jcraft.api.attack.enums.MoveInputType;
import net.arna.jcraft.common.network.c2s.PlayerInputPacket;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.server.level.ServerPlayer;
import net.samuel.softandwet.common.entity.SoftAndWetBubbleEntity;
import net.samuel.softandwet.common.stand.SoftAndWetStandEntity;
import net.samuel.softandwet.util.PlunderPlayerState;
import net.samuel.softandwet.util.SpinSoftAndWetSwapHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(
   value = {PlayerInputPacket.class},
   remap = false
)
public abstract class PlayerInputPacketMixin {
   @Inject(
      method = {"initStandOrSpecMove"},
      at = {@At("HEAD")},
      cancellable = true,
      remap = false
   )
   private static void saw$unSummonedPlunder(ServerPlayer player, MoveInputType type, CallbackInfoReturnable<Boolean> cir) {
      if (type == MoveInputType.SPECIAL1
         && player.isShiftKeyDown()
         && SpinSoftAndWetSwapHandler.isSoftAndWetType(JComponentPlatformUtils.getStandComponent(player).getType())) {
         if (JUtils.getStand(player) instanceof SoftAndWetStandEntity stand) {
            stand.initMove(MoveClass.SPECIAL1);
         } else {
            if (!PlunderPlayerState.handlesUnSummoned(player)) {
               return;
            }

            SoftAndWetStandEntity.popAllBubbles(player);
         }

         cir.setReturnValue(true);
      } else {
         if (type == MoveInputType.SPECIAL1 && PlunderPlayerState.handlesUnSummoned(player)) {
            cir.setReturnValue(SoftAndWetBubbleEntity.releaseSelfBubble(player) || PlunderPlayerState.castWithoutStand(player));
         }
      }
   }
}
