package net.arna.jcraft.mixin;

import java.util.List;
import net.arna.jcraft.common.events.JBlockEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({Block.class})
public class BlockMixin {
   @Inject(
      method = {"getDrops(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/entity/BlockEntity;)Ljava/util/List;"},
      at = {@At("RETURN")},
      cancellable = true
   )
   private static void jcraft$getDrops(BlockState state, ServerLevel level, BlockPos pos, BlockEntity blockEntity, CallbackInfoReturnable<List<ItemStack>> cir) {
      List<ItemStack> loot = (List<ItemStack>)cir.getReturnValue();
      if (!((JBlockEvents.BeforeBlockLoot)JBlockEvents.BEFORE_BLOCK_LOOT.invoker())
         .processBlockLoot(loot, state, level, pos, blockEntity)
         .interruptsFurtherEvaluation()) {
         cir.setReturnValue(loot);
      }
   }

   @Inject(
      method = {"getDrops(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/item/ItemStack;)Ljava/util/List;"},
      at = {@At("RETURN")},
      cancellable = true
   )
   private static void jcraft$getDrops(
      BlockState state, ServerLevel level, BlockPos pos, BlockEntity blockEntity, Entity entity, ItemStack tool, CallbackInfoReturnable<List<ItemStack>> cir
   ) {
      List<ItemStack> loot = (List<ItemStack>)cir.getReturnValue();
      if (!((JBlockEvents.BeforeBlockLoot)JBlockEvents.BEFORE_BLOCK_LOOT.invoker())
         .processBlockLoot(loot, state, level, pos, blockEntity)
         .interruptsFurtherEvaluation()) {
         cir.setReturnValue(loot);
      }
   }

   @Inject(
      method = {"Lnet/minecraft/world/level/block/Block;wasExploded(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/Explosion;)V"},
      at = {@At("RETURN")}
   )
   public void jcraft$wasExploded(Level level, BlockPos pos, Explosion explosion, CallbackInfo ci) {
      ((JBlockEvents.AfterExplosion)JBlockEvents.AFTER_EXPLOSION.invoker()).exploded(level, pos, explosion);
   }
}
