package com.blockclover.client.camera;

import com.blockclover.aim.CloverDoorUse;
import com.blockclover.client.combat.ClientWorldInteract;
import com.blockclover.client.farming.ClientFarming;
import com.blockclover.client.quest.QuestHud;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.jspecify.annotations.Nullable;

public final class CloverDoorPick {
   private static final double NEAR = 1.5;
   private static final double SIDE = 0.48;

   private CloverDoorPick() {
   }

   @Nullable
   public static HitResult forUse(Minecraft mc, @Nullable HitResult original) {
      LocalPlayer player = mc.player;
      if (player != null
         && mc.level != null
         && mc.getCameraEntity() == player
         && original != null
         && !player.isSpectator()
         && player.isAlive()
         && mc.gui.screen() == null
         && !CloverTaskCamera.blocksCombat()
         && !QuestHud.talking()) {
         if (original instanceof BlockHitResult block && block.getType() == Type.BLOCK && CloverDoorUse.isDoor(mc.level.getBlockState(block.getBlockPos()))) {
            if (CloverDoorUse.visibleHit(player, block.getBlockPos(), block.getLocation()) != null) {
               return original;
            }

            original = BlockHitResult.miss(block.getLocation(), block.getDirection(), block.getBlockPos());
         } else if (original instanceof EntityHitResult entity) {
            Vec3 eye = player.getEyePosition();
            BlockHitResult sight = mc.level.clip(new ClipContext(eye, entity.getLocation(), Block.OUTLINE, Fluid.NONE, player));
            if (sight.getType() != Type.BLOCK || !CloverDoorUse.isDoor(mc.level.getBlockState(sight.getBlockPos()))) {
               return original;
            }

            original = BlockHitResult.miss(sight.getLocation(), sight.getDirection(), sight.getBlockPos());
         }

         if (!ClientWorldInteract.isInteractableHit(mc.level, player, original) && !ClientFarming.claimsUse(mc)) {
            Vec3 eye = player.getEyePosition();
            Vec3 forward = Vec3.directionFromRotation(0.0F, player.getYRot());
            BlockHitResult best = null;
            double bestScore = Double.POSITIVE_INFINITY;
            BlockPos low = BlockPos.containing(eye.x - 1.5, player.getY(), eye.z - 1.5);
            BlockPos high = BlockPos.containing(eye.x + 1.5, eye.y, eye.z + 1.5);
            CollisionContext context = CollisionContext.of(player);
            boolean secondaryItemUse = player.isSecondaryUseActive() && (!player.getMainHandItem().isEmpty() || !player.getOffhandItem().isEmpty());

            for (BlockPos pos : BlockPos.betweenClosed(low, high)) {
               BlockState state = mc.level.getBlockState(pos);
               if (CloverDoorUse.opensByHand(state)
                  && (
                     !secondaryItemUse
                        || player.getMainHandItem().doesSneakBypassUse(mc.level, pos, player)
                           && player.getOffhandItem().doesSneakBypassUse(mc.level, pos, player)
                  )) {
                  for (AABB box : state.getShape(mc.level, pos, context).toAabbs()) {
                     AABB world = box.move(pos);
                     double ahead = world.getCenter().subtract(eye).dot(forward);
                     Vec3 line = eye.add(forward.scale(Math.clamp(ahead, 0.0, 1.5)));
                     Vec3 point = new Vec3(
                        inside(line.x, world.minX, world.maxX), inside(eye.y, world.minY, world.maxY), inside(line.z, world.minZ, world.maxZ)
                     );
                     Vec3 delta = point.subtract(eye);
                     ahead = delta.dot(forward);
                     double side = Math.abs(delta.x * forward.z - delta.z * forward.x);
                     if (!(ahead <= 0.0) && !(side > 0.48) && !(side > ahead) && !(delta.horizontalDistanceSqr() > 2.25)) {
                        double score = delta.lengthSqr() + 4.0 * side * side;
                        if (!(score >= bestScore)) {
                           BlockHitResult hit = CloverDoorUse.visibleHit(player, pos, point);
                           if (hit != null) {
                              best = hit;
                              bestScore = score;
                           }
                        }
                     }
                  }
               }
            }

            return (HitResult)(best == null ? original : best);
         } else {
            return original;
         }
      } else {
         return original;
      }
   }

   private static double inside(double value, double min, double max) {
      double inset = Math.min(0.01, (max - min) / 2.0);
      return Math.clamp(value, min + inset, max - inset);
   }
}
