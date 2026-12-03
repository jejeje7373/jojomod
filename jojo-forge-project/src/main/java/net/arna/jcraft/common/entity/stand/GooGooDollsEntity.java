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

public class GooGooDollsEntity extends StandEntity<GooGooDollsEntity, GooGooDollsEntity.State> {
   public static final MoveSet<GooGooDollsEntity, GooGooDollsEntity.State> MOVE_SET = MoveSetManager.create(
      JStandTypeRegistry.GOO_GOO_DOLLS, GooGooDollsEntity::registerMoves, GooGooDollsEntity.class, GooGooDollsEntity.State.class
   );
   public static final StandData DATA = StandData.of(StandInfo.of(Component.translatable("entity.jcraft.goo_goo_dolls"))).withObtainable(false);

   public GooGooDollsEntity(Level world) {
      super((StandType)JStandTypeRegistry.GOO_GOO_DOLLS.get(), world);
   }

   private static void registerMoves(MoveMap<GooGooDollsEntity, GooGooDollsEntity.State> moves) {
   }

   @NonNull
   public GooGooDollsEntity getThis() {
      return this;
   }

   protected GooGooDollsEntity.State[] getStateValues() {
      return GooGooDollsEntity.State.values();
   }

   public GooGooDollsEntity.State getBlockState() {
      return GooGooDollsEntity.State.BLOCK;
   }

   public static enum State implements StandAnimationState<GooGooDollsEntity> {
      IDLE,
      BLOCK;

      public void playAnimation(GooGooDollsEntity attacker) {
      }
   }
}
