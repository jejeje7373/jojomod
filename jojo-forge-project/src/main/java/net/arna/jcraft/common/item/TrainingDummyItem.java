package net.arna.jcraft.common.item;

import java.util.List;
import net.arna.jcraft.common.entity.TrainingDummyEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Item.Properties;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

public class TrainingDummyItem extends Item {
   public TrainingDummyItem(Properties properties) {
      super(properties);
   }

   public InteractionResult useOn(UseOnContext context) {
      Level level = context.getLevel();
      if (level.isClientSide) {
         return InteractionResult.SUCCESS;
      } else {
         BlockPos blockPos = context.getClickedPos();
         Direction direction = context.getClickedFace();
         BlockState blockState = level.getBlockState(blockPos);
         BlockPos spawnPos;
         if (!blockState.getCollisionShape(level, blockPos).isEmpty()) {
            spawnPos = blockPos.relative(direction);
         } else {
            spawnPos = blockPos;
         }

         AABB checkArea = new AABB(spawnPos).inflate(1.0);
         List<TrainingDummyEntity> existingDummies = level.getEntitiesOfClass(TrainingDummyEntity.class, checkArea);
         if (!existingDummies.isEmpty()) {
            return InteractionResult.FAIL;
         } else {
            TrainingDummyEntity trainingDummy = new TrainingDummyEntity(
               level, (double)spawnPos.getX() + 0.5, (double)spawnPos.getY(), (double)spawnPos.getZ() + 0.5
            );
            if (context.getPlayer() != null) {
               trainingDummy.setYRot(context.getPlayer().getYRot() + 180.0F);
            }

            if (level.addFreshEntity(trainingDummy)) {
               level.playSound(null, spawnPos, SoundEvents.ARMOR_STAND_PLACE, SoundSource.BLOCKS, 0.75F, 0.8F);
               if (context.getPlayer() != null && !context.getPlayer().isCreative()) {
                  context.getItemInHand().shrink(1);
               }

               return InteractionResult.CONSUME;
            } else {
               return InteractionResult.FAIL;
            }
         }
      }
   }
}
