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

public class AtumEntity extends StandEntity<AtumEntity, AtumEntity.State> {
   public static final MoveSet<AtumEntity, AtumEntity.State> MOVE_SET = MoveSetManager.create(
      JStandTypeRegistry.ATUM, AtumEntity::registerMoves, AtumEntity.class, AtumEntity.State.class
   );
   public static final StandData DATA = StandData.of(StandInfo.of(Component.translatable("entity.jcraft.atum"))).withObtainable(false);

   public AtumEntity(Level world) {
      super((StandType)JStandTypeRegistry.ATUM.get(), world);
   }

   private static void registerMoves(MoveMap<AtumEntity, AtumEntity.State> moves) {
   }

   @NonNull
   public AtumEntity getThis() {
      return this;
   }

   protected AtumEntity.State[] getStateValues() {
      return AtumEntity.State.values();
   }

   public AtumEntity.State getBlockState() {
      return AtumEntity.State.BLOCK;
   }

   public static enum State implements StandAnimationState<AtumEntity> {
      IDLE,
      BLOCK;

      public void playAnimation(AtumEntity attacker) {
      }
   }
}
