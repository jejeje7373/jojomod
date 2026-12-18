package com.blockclover.mixin;

import com.blockclover.combat.CloverLotusCombat;
import com.blockclover.combat.CloverLuckCombat;
import com.blockclover.combat.CloverTaskLock;
import com.blockclover.combat.CloverYunoCast;
import com.blockclover.magic.CloverMeleeApproach;
import com.blockclover.magic.CloverMeleeCombo;
import com.blockclover.magic.CloverSwordBrake;
import com.blockclover.magic.CloverUnrealSword;
import java.util.Set;
import net.minecraft.network.protocol.game.ServerboundClientTickEndPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerInputPacket;
import net.minecraft.network.protocol.game.ServerboundSwingPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({ServerGamePacketListenerImpl.class})
public abstract class ServerPlayerComboTravelMixin {
   @Shadow
   public ServerPlayer player;
   @Unique
   private double blockclover$recoveryZ;
   @Unique
   private boolean blockclover$luckTravel;
   @Unique
   private static final Set<Relative> BLOCKCLOVER$KEEP_CLIENT_LOOK = Set.of(Relative.Y_ROT, Relative.X_ROT);

   @Inject(
      method = {"handleAnimate"},
      at = {@At("TAIL")}
   )
   private void blockclover$smokeMelee(ServerboundSwingPacket packet, CallbackInfo ci) {
      if (packet.getHand() == InteractionHand.MAIN_HAND) {
         CloverLotusCombat.swing(this.player);
      }
   }

   @Inject(
      method = {"handlePlayerInput"},
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/server/level/ServerPlayer;setLastClientInput(Lnet/minecraft/world/entity/player/Input;)V"
      )}
   )
   private void blockclover$sprintRelease(ServerboundPlayerInputPacket packet, CallbackInfo ci) {
      CloverSwordBrake.input(this.player, packet.input());
   }

   @Inject(
      method = {"handleClientTickEnd"},
      at = {@At("TAIL")}
   )
   private void blockclover$endSprintStep(ServerboundClientTickEndPacket packet, CallbackInfo ci) {
      CloverSwordBrake.endClientTick(this.player);
   }

   @Inject(
      method = {"handleMovePlayer"},
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/server/level/ServerPlayer;jumpFromGround()V"
      )},
      cancellable = true
   )
   private void blockclover$windCastTakeoff(ServerboundMovePlayerPacket packet, CallbackInfo ci) {
      Vec3 target = new Vec3(packet.getX(this.player.getX()), packet.getY(this.player.getY()), packet.getZ(this.player.getZ()));
      if (CloverYunoCast.rejectPredictedJump(this.player, target)) {
         this.blockclover$preserveLookTeleport(
            this.player.connection,
            this.player.getX(),
            this.player.getY(),
            this.player.getZ(),
            packet.getYRot(this.player.getYRot()),
            packet.getXRot(this.player.getXRot())
         );
         ci.cancel();
      }
   }

   @Redirect(
      method = {"handleMovePlayer"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/server/network/ServerGamePacketListenerImpl;teleport(DDDFF)V"
      )
   )
   private void blockclover$preserveLookOnMoveCorrection(ServerGamePacketListenerImpl listener, double x, double y, double z, float yRot, float xRot) {
      this.blockclover$preserveLookTeleport(listener, x, y, z, yRot, xRot);
   }

   @Redirect(
      method = {"updateAwaitingTeleport"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/server/network/ServerGamePacketListenerImpl;teleport(DDDFF)V"
      )
   )
   private void blockclover$preserveLookOnAwaitingResend(ServerGamePacketListenerImpl listener, double x, double y, double z, float yRot, float xRot) {
      this.blockclover$preserveLookTeleport(listener, x, y, z, yRot, xRot);
   }

   @Unique
   private void blockclover$preserveLookTeleport(ServerGamePacketListenerImpl listener, double x, double y, double z, float yRot, float xRot) {
      this.player.absSnapRotationTo(yRot, xRot);
      listener.teleport(new PositionMoveRotation(new Vec3(x, y, z), Vec3.ZERO, 0.0F, 0.0F), BLOCKCLOVER$KEEP_CLIENT_LOOK);
   }

   @Redirect(
      method = {"handleMovePlayer"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/network/protocol/game/ServerboundMovePlayerPacket;getX(D)D",
         ordinal = 1
      )
   )
   private double blockclover$comboX(ServerboundMovePlayerPacket packet, double currentX) {
      this.blockclover$luckTravel = false;
      if (CloverTaskLock.sceneActive(this.player)) {
         return currentX;
      } else {
         CloverSwordBrake.advance(this.player);
         if (CloverSwordBrake.controlsTravel(this.player)) {
            if (packet.hasPosition()) {
               CloverSwordBrake.recordPrediction(this.player, packet.getX(currentX), packet.getZ(this.player.getZ()));
            }

            return this.player.getX();
         } else {
            this.blockclover$luckTravel = CloverLuckCombat.controlsTravel(this.player);
            if (this.blockclover$luckTravel) {
               if (packet.hasPosition()) {
                  CloverLuckCombat.recordTravelPrediction(this.player, packet.getX(currentX), packet.getZ(this.player.getZ()));
               }

               return currentX;
            } else if (!CloverUnrealSword.controlsTravel(this.player) && !CloverMeleeCombo.controlsTravel(this.player)) {
               double x = packet.getX(currentX);
               double z = packet.getZ(this.player.getZ());
               this.blockclover$recoveryZ = z;
               Vec3 delta = new Vec3(x - currentX, 0.0, z - this.player.getZ());
               Vec3 allowed = CloverMeleeApproach.recovery(this.player, delta);
               this.blockclover$recoveryZ = allowed == delta ? z : this.player.getZ() + allowed.z;
               return allowed == delta ? x : currentX + allowed.x;
            } else {
               return currentX;
            }
         }
      }
   }

   @Redirect(
      method = {"handleMovePlayer"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/network/protocol/game/ServerboundMovePlayerPacket;getZ(D)D",
         ordinal = 1
      )
   )
   private double blockclover$comboZ(ServerboundMovePlayerPacket packet, double currentZ) {
      return !CloverTaskLock.sceneActive(this.player)
            && !CloverUnrealSword.controlsTravel(this.player)
            && !CloverSwordBrake.controlsTravel(this.player)
            && !CloverMeleeCombo.controlsTravel(this.player)
            && !this.blockclover$luckTravel
         ? this.blockclover$recoveryZ
         : currentZ;
   }

   @Redirect(
      method = {"handleMovePlayer"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/network/protocol/game/ServerboundMovePlayerPacket;getY(D)D",
         ordinal = 1
      )
   )
   private double blockclover$sceneY(ServerboundMovePlayerPacket packet, double currentY) {
      return !CloverTaskLock.sceneActive(this.player) && !CloverUnrealSword.controlsHeight(this.player) ? packet.getY(currentY) : currentY;
   }
}
