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

public class OsirisEntity extends StandEntity<OsirisEntity, OsirisEntity.State> {
   public static final MoveSet<OsirisEntity, OsirisEntity.State> MOVE_SET = MoveSetManager.create(
      JStandTypeRegistry.OSIRIS, OsirisEntity::registerMoves, OsirisEntity.class, OsirisEntity.State.class
   );
   public static final StandData DATA = StandData.of(StandInfo.of(Component.translatable("entity.jcraft.osiris"))).withObtainable(false);

   public OsirisEntity(Level world) {
      super((StandType)JStandTypeRegistry.OSIRIS.get(), world);
   }

   private static void registerMoves(MoveMap<OsirisEntity, OsirisEntity.State> moves) {
   }

   @NonNull
   public OsirisEntity getThis() {
      return this;
   }

   protected OsirisEntity.State[] getStateValues() {
      return OsirisEntity.State.values();
   }

   public OsirisEntity.State getBlockState() {
      return OsirisEntity.State.BLOCK;
   }

   public static enum State implements StandAnimationState<OsirisEntity> {
      IDLE,
      BLOCK;

      public void playAnimation(OsirisEntity attacker) {
      }
   }
}
