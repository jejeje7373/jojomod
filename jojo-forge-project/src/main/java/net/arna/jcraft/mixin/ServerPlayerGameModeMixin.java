package net.arna.jcraft.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.arna.jcraft.api.misc.JBlockBreaker;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket.Action;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.level.GameType;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({ServerPlayerGameMode.class})
public class ServerPlayerGameModeMixin {
   @Shadow
   @Final
   protected ServerPlayer player;
   @Shadow
   protected ServerLevel level;
   @Unique
   private float breakageAtStart;

   @Inject(
      method = {"changeGameModeForPlayer(Lnet/minecraft/world/level/GameType;)Z"},
      at = {@At("TAIL")}
   )
   public void jcraft$changeGameModeForPlayer(GameType gameModeForPlayer, CallbackInfoReturnable<Boolean> cir) {
      if ((Boolean)cir.getReturnValue() && gameModeForPlayer == GameType.SPECTATOR) {
         StandEntity stand = JUtils.getStand(this.player);
         if (stand != null) {
            stand.desummon();
         }
      }
   }

   @ModifyReturnValue(
      method = {"incrementDestroyProgress"},
      at = {@At("RETURN")}
   )
   private float addProgressFromBlockBreaker(float original, @Local(argsOnly = true) BlockPos pos) {
      return original + this.breakageAtStart;
   }

   @Inject(
      method = {"handleBlockBreakAction"},
      at = {@At(
         value = "FIELD",
         target = "Lnet/minecraft/server/level/ServerPlayerGameMode;lastSentState:I",
         opcode = 181
      )}
   )
   private void getBreakageAtBreakStart(BlockPos pos, Action action, Direction face, int maxBuildHeight, int sequence, CallbackInfo ci) {
      this.breakageAtStart = JBlockBreaker.getBreakage(this.level, pos);
   }
}
