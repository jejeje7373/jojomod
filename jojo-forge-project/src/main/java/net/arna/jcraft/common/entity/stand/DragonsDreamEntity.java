package net.arna.jcraft.common.entity.stand;

import lombok.NonNull;
import net.arna.jcraft.api.attack.MoveMap;
import net.arna.jcraft.api.attack.MoveSet;
import net.arna.jcraft.api.attack.MoveSetManager;
import net.arna.jcraft.api.registry.JStandTypeRegistry;
import net.arna.jcraft.api.stand.StandData;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.api.stand.StandInfo;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.common.util.StandAnimationState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;

public class DragonsDreamEntity extends StandEntity<DragonsDreamEntity, DragonsDreamEntity.State> {
   public static final MoveSet<DragonsDreamEntity, DragonsDreamEntity.State> MOVE_SET = MoveSetManager.create(
      JStandTypeRegistry.DRAGONS_DREAM, DragonsDreamEntity::registerMoves, DragonsDreamEntity.class, DragonsDreamEntity.State.class
   );
   public static final StandData DATA = StandData.of(StandInfo.of(Component.translatable("entity.jcraft.dragons_dream"))).withObtainable(false);

   public DragonsDreamEntity(Level world) {
      super((StandType)JStandTypeRegistry.DRAGONS_DREAM.get(), world);
   }

   private static void registerMoves(MoveMap<DragonsDreamEntity, DragonsDreamEntity.State> moves) {
   }

   @NonNull
   public DragonsDreamEntity getThis() {
      return this;
   }

   protected DragonsDreamEntity.State[] getStateValues() {
      return DragonsDreamEntity.State.values();
   }

   public DragonsDreamEntity.State getBlockState() {
      return DragonsDreamEntity.State.BLOCK;
   }

   public static enum State implements StandAnimationState<DragonsDreamEntity> {
      IDLE,
      BLOCK;

      public void playAnimation(DragonsDreamEntity attacker) {
      }
   }
}
