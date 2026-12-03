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

public class ChariotRequiemEntity extends StandEntity<ChariotRequiemEntity, ChariotRequiemEntity.State> {
   public static final MoveSet<ChariotRequiemEntity, ChariotRequiemEntity.State> MOVE_SET = MoveSetManager.create(
      JStandTypeRegistry.CHARIOT_REQUIEM, ChariotRequiemEntity::registerMoves, ChariotRequiemEntity.class, ChariotRequiemEntity.State.class
   );
   public static final StandData DATA = StandData.of(StandInfo.of(Component.translatable("entity.jcraft.chariot_requiem"))).withObtainable(false);

   public ChariotRequiemEntity(Level world) {
      super((StandType)JStandTypeRegistry.CHARIOT_REQUIEM.get(), world);
   }

   private static void registerMoves(MoveMap<ChariotRequiemEntity, ChariotRequiemEntity.State> moves) {
   }

   @NonNull
   public ChariotRequiemEntity getThis() {
      return this;
   }

   protected ChariotRequiemEntity.State[] getStateValues() {
      return ChariotRequiemEntity.State.values();
   }

   public ChariotRequiemEntity.State getBlockState() {
      return ChariotRequiemEntity.State.BLOCK;
   }

   public static enum State implements StandAnimationState<ChariotRequiemEntity> {
      IDLE,
      BLOCK;

      public void playAnimation(ChariotRequiemEntity attacker) {
      }
   }
}
