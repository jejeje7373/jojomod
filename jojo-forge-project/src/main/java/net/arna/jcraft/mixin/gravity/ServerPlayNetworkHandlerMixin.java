package net.arna.jcraft.mixin.gravity;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.gravity.util.RotationUtil;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin({ServerGamePacketListenerImpl.class})
public abstract class ServerPlayNetworkHandlerMixin {
   @Unique
   private static double onPlayerMove_playerMovementY;
   @Shadow
   public ServerPlayer player;
   @Shadow
   private double lastGoodX;
   @Shadow
   private double lastGoodY;
   @Shadow
   private double lastGoodZ;
   @Unique
   private double xx;
   @Unique
   private double yy;
   @Unique
   private double zz;

   @Shadow
   private static double clampHorizontal(double d) {
      return 0.0;
   }

   @Shadow
   private static double clampVertical(double d) {
      return 0.0;
   }

   @ModifyExpressionValue(
      method = {"handleMovePlayer"},
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/server/level/ServerPlayer;getY()D",
         ordinal = 3
      )},
      require = 0
   )
   private double modify_onPlayerMove_getY_3(double originalY, @Local(argsOnly = true,index = 1) ServerboundMovePlayerPacket packet) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(this.player);
      return gravityDirection == Direction.DOWN ? originalY : RotationUtil.vecWorldToPlayer(this.player.position(), gravityDirection).y;
   }

   @WrapOperation(
      method = {"handleMovePlayer"},
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/server/level/ServerPlayer;doCheckFallDamage(DDDZ)V"
      )}
   )
   private void jGravityAPI$doCheckFallDamage(
      ServerPlayer instance, double movementX, double movementY, double movementZ, boolean onGround, Operation<Void> original
   ) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(instance);
      if (gravityDirection == Direction.DOWN) {
         original.call(new Object[]{instance, movementX, movementY, movementZ, onGround});
      } else {
         Vec3 movement = RotationUtil.vecWorldToPlayer(new Vec3(movementX, movementY, movementZ), gravityDirection);
         original.call(new Object[]{instance, movement.x, movement.y, movement.z, onGround});
      }
   }

   @ModifyExpressionValue(
      method = {"handleMovePlayer"},
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/server/level/ServerPlayer;onGround()Z",
         ordinal = 0
      )}
   )
   private boolean modify_onPlayerMove_boolean_0(boolean value, ServerboundMovePlayerPacket packet) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(this.player);
      if (gravityDirection == Direction.DOWN) {
         return value;
      } else {
         onPlayerMove_playerMovementY = RotationUtil.vecWorldToPlayer(
               clampHorizontal(packet.getX(this.player.getX())) - this.lastGoodX,
               clampVertical(packet.getY(this.player.getY())) - this.lastGoodY,
               clampHorizontal(packet.getZ(this.player.getZ())) - this.lastGoodZ,
               gravityDirection
            )
            .y;
         return onPlayerMove_playerMovementY > 0.0;
      }
   }

   @ModifyVariable(
      method = {"handleMovePlayer"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/server/level/ServerPlayer;getX()D",
         ordinal = 5
      ),
      ordinal = 10
   )
   private double modify_onPlayerMove_double_12(double value) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(this.player);
      return gravityDirection == Direction.DOWN ? value : onPlayerMove_playerMovementY;
   }

   @ModifyArg(
      method = {"handleMovePlayer"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/server/level/ServerPlayer;move(Lnet/minecraft/world/entity/MoverType;Lnet/minecraft/world/phys/Vec3;)V",
         ordinal = 0
      ),
      index = 1
   )
   private Vec3 modify_onPlayerMove_move_0(Vec3 vec3d) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(this.player);
      return gravityDirection == Direction.DOWN ? vec3d : RotationUtil.vecWorldToPlayer(vec3d, gravityDirection);
   }

   @ModifyArg(
      method = {"handleMoveVehicle"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/entity/Entity;move(Lnet/minecraft/world/entity/MoverType;Lnet/minecraft/world/phys/Vec3;)V"
      ),
      index = 1
   )
   private Vec3 modify_onVehicleMove_move_0(Vec3 vec3d) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(this.player);
      return gravityDirection == Direction.DOWN ? vec3d : RotationUtil.vecWorldToPlayer(vec3d, gravityDirection);
   }

   @ModifyArg(
      method = {"noBlocksAround"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/phys/AABB;expandTowards(DDD)Lnet/minecraft/world/phys/AABB;"
      ),
      index = 0
   )
   private double modify_onVehicleMove_move_0(double x) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(this.player);
      this.xx = x;
      Vec3 argVec = new Vec3(this.xx, this.yy, this.zz);
      argVec = RotationUtil.vecWorldToPlayer(argVec, gravityDirection);
      return argVec.x;
   }

   @ModifyArg(
      method = {"noBlocksAround"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/phys/AABB;expandTowards(DDD)Lnet/minecraft/world/phys/AABB;"
      ),
      index = 0
   )
   private double modify_onVehicleMove_move_1(double y) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(this.player);
      this.yy = y;
      Vec3 argVec = new Vec3(this.xx, this.yy, this.zz);
      argVec = RotationUtil.vecWorldToPlayer(argVec, gravityDirection);
      return argVec.y;
   }

   @ModifyArg(
      method = {"noBlocksAround"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/phys/AABB;expandTowards(DDD)Lnet/minecraft/world/phys/AABB;"
      ),
      index = 0
   )
   private double modify_onVehicleMove_move_2(double z) {
      Direction gravityDirection = GravityChangerAPI.getGravityDirection(this.player);
      this.zz = z;
      Vec3 argVec = new Vec3(this.xx, this.yy, this.zz);
      argVec = RotationUtil.vecWorldToPlayer(argVec, gravityDirection);
      return argVec.z;
   }
}
