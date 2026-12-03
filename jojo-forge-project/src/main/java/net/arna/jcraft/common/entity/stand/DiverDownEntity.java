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

public class DiverDownEntity extends StandEntity<DiverDownEntity, DiverDownEntity.State> {
   public static final MoveSet<DiverDownEntity, DiverDownEntity.State> MOVE_SET = MoveSetManager.create(
      JStandTypeRegistry.DIVER_DOWN, DiverDownEntity::registerMoves, DiverDownEntity.class, DiverDownEntity.State.class
   );
   public static final StandData DATA = StandData.of(StandInfo.of(Component.translatable("entity.jcraft.diver_down"))).withObtainable(false);

   public DiverDownEntity(Level world) {
      super((StandType)JStandTypeRegistry.DIVER_DOWN.get(), world);
   }

   private static void registerMoves(MoveMap<DiverDownEntity, DiverDownEntity.State> moves) {
   }

   @NonNull
   public DiverDownEntity getThis() {
      return this;
   }

   protected DiverDownEntity.State[] getStateValues() {
      return DiverDownEntity.State.values();
   }

   public DiverDownEntity.State getBlockState() {
      return DiverDownEntity.State.BLOCK;
   }

   public static enum State implements StandAnimationState<DiverDownEntity> {
      IDLE,
      BLOCK;

      public void playAnimation(DiverDownEntity attacker) {
      }
   }
}
