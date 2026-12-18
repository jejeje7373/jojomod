package com.blockclover.worldgen;

import com.blockclover.release.ReleaseGate;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock;

public final class CloverFirstDungeonGate {
   private CloverFirstDungeonGate() {
   }

   static void use(RightClickBlock event) {
      Level level = event.getLevel();
      Player player = event.getEntity();
      if (level.dimension() == HageWorld.LEVEL && !player.isSpectator() && !player.isPassenger() && event.getHand() == InteractionHand.MAIN_HAND) {
         BlockPos pos = event.getPos();
         BlockPos min = CloverFirstDungeon.GATE_MIN;
         BlockPos max = CloverFirstDungeon.GATE_MAX;
         if (pos.getX() >= min.getX()
            && pos.getX() <= max.getX()
            && pos.getY() >= min.getY()
            && pos.getY() <= max.getY()
            && pos.getZ() >= min.getZ()
            && pos.getZ() <= max.getZ()) {
            Identifier id = BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock());
            if (id.getNamespace().equals("blockclover") && id.getPath().startsWith("dungeon_gate_") && !id.getPath().startsWith("dungeon_gate_frame")) {
               boolean towardsTreasury = player.getX() < min.getX() + 1;
               if ((towardsTreasury || !(player.getX() < max.getX())) && (towardsTreasury ? pos.getX() <= min.getX() + 1 : pos.getX() >= max.getX() - 1)) {
                  HitResult sight = player.pick(player.blockInteractionRange(), 1.0F, false);
                  if (sight instanceof BlockHitResult hit && sight.getType() == Type.BLOCK && hit.getBlockPos().equals(pos)) {
                     if (level instanceof ServerLevel server && player instanceof ServerPlayer traveler) {
                        HageBaked baked = HageWorldgen.baked().getNow(null);
                        if (!(server.getChunkSource().getGenerator() instanceof HageChunkGenerator)
                           || baked == null
                           || baked.firstDungeon.stateAt(pos.getX(), pos.getY(), pos.getZ()) != server.getBlockState(pos)) {
                           return;
                        }

                        BlockPos base = towardsTreasury ? CloverFirstDungeon.GATE_INSIDE : CloverFirstDungeon.GATE_OUTSIDE;
                        boolean crossed = false;

                        for (int offset : new int[]{0, 1, -1, 2}) {
                           BlockPos landing = base.offset(0, 0, offset);
                           if (ReleaseGate.allows(traveler, landing.getX() + 0.5, landing.getZ() + 0.5)
                              && server.hasChunksAt(landing.offset(-1, -1, -1), landing.offset(1, 2, 1))
                              && server.getBlockState(landing.below()).isFaceSturdy(server, landing.below(), Direction.UP)
                              && server.getFluidState(landing).isEmpty()
                              && server.getFluidState(landing.above()).isEmpty()) {
                              Vec3 feet = Vec3.atBottomCenterOf(landing);
                              AABB body = traveler.getBoundingBox().move(feet.subtract(traveler.position()));
                              if (server.noCollision(traveler, body)) {
                                 crossed = traveler.teleportTo(server, feet.x, feet.y, feet.z, Set.of(), traveler.getYRot(), traveler.getXRot(), false);
                                 if (crossed) {
                                    traveler.resetFallDistance();
                                    break;
                                 }
                              }
                           }
                        }

                        event.setCancellationResult((InteractionResult)(crossed ? InteractionResult.SUCCESS : InteractionResult.FAIL));
                     } else {
                        event.setCancellationResult(InteractionResult.SUCCESS);
                     }

                     event.setCanceled(true);
                  }
               }
            }
         }
      }
   }
}
