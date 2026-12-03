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

public class FooFightersEntity extends StandEntity<FooFightersEntity, FooFightersEntity.State> {
   public static final MoveSet<FooFightersEntity, FooFightersEntity.State> MOVE_SET = MoveSetManager.create(
      JStandTypeRegistry.FOO_FIGHTERS, FooFightersEntity::registerMoves, FooFightersEntity.class, FooFightersEntity.State.class
   );
   public static final StandData DATA = StandData.of(StandInfo.of(Component.translatable("entity.jcraft.foo_fighters"))).withObtainable(false);

   public FooFightersEntity(Level world) {
      super((StandType)JStandTypeRegistry.FOO_FIGHTERS.get(), world);
   }

   private static void registerMoves(MoveMap<FooFightersEntity, FooFightersEntity.State> moves) {
   }

   @NonNull
   public FooFightersEntity getThis() {
      return this;
   }

   protected FooFightersEntity.State[] getStateValues() {
      return FooFightersEntity.State.values();
   }

   public FooFightersEntity.State getBlockState() {
      return FooFightersEntity.State.BLOCK;
   }

   public static enum State implements StandAnimationState<FooFightersEntity> {
      IDLE,
      BLOCK;

      public void playAnimation(FooFightersEntity attacker) {
      }
   }
}
