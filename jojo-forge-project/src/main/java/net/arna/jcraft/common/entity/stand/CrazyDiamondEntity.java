package net.arna.jcraft.common.entity.stand;

import lombok.NonNull;
import mod.azure.azurelib.animation.dispatch.command.AzCommand;
import mod.azure.azurelib.animation.play_behavior.AzPlayBehaviors;
import net.arna.jcraft.api.Attacks;
import net.arna.jcraft.api.attack.MoveMap;
import net.arna.jcraft.api.attack.MoveSet;
import net.arna.jcraft.api.attack.MoveSetManager;
import net.arna.jcraft.api.attack.enums.MoveClass;
import net.arna.jcraft.api.registry.JStandTypeRegistry;
import net.arna.jcraft.api.stand.StandData;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.api.stand.StandInfo;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.common.attack.moves.shared.RestorationAttack;
import net.arna.jcraft.common.attack.moves.shared.TossChargeMove;
import net.arna.jcraft.common.attack.moves.shared.TossMove;
import net.arna.jcraft.common.util.StandAnimationState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;

public class CrazyDiamondEntity extends StandEntity<CrazyDiamondEntity, CrazyDiamondEntity.State> {
   public static final MoveSet<CrazyDiamondEntity, CrazyDiamondEntity.State> MOVE_SET = MoveSetManager.create(
      JStandTypeRegistry.CRAZY_DIAMOND, CrazyDiamondEntity::registerDefaultMoves, CrazyDiamondEntity.class, CrazyDiamondEntity.State.class
   );
   public static final RestorationAttack<CrazyDiamondEntity> PUNCH = RestorationAttack.lightAttack(6, 14, 0.75F, 5.0F, 20, 0.3F, -0.1F);
   public static final TossMove<CrazyDiamondEntity> TOSS = (TossMove<CrazyDiamondEntity>)new TossMove<>(0, 1, 1, 0.75F, 0.13F)
      .withAnim(CrazyDiamondEntity.State.ITEM_TOSS);
   public static final TossChargeMove<CrazyDiamondEntity> TOSS_CHARGE = new TossChargeMove<CrazyDiamondEntity>(70, 21, 40, 1.0F, 10).withFollowup(TOSS);
   public static final StandData DATA = StandData.builder()
      .info(StandInfo.builder().name(Component.translatable("entity.jcraft.crazydiamond")).build())
      .build()
      .withObtainable(false);

   public CrazyDiamondEntity(Level world) {
      super((StandType)JStandTypeRegistry.CRAZY_DIAMOND.get(), world);
   }

   @NonNull
   public CrazyDiamondEntity getThis() {
      return this;
   }

   private static void registerDefaultMoves(@NonNull MoveMap<CrazyDiamondEntity, CrazyDiamondEntity.State> moves) {
      if (moves == null) {
         throw new NullPointerException("moves is marked non-null but is null");
      } else {
         moves.registerImmediate(MoveClass.LIGHT, PUNCH, CrazyDiamondEntity.State.LIGHT);
      }
   }

   protected CrazyDiamondEntity.State[] getStateValues() {
      return CrazyDiamondEntity.State.values();
   }

   public CrazyDiamondEntity.State getBlockState() {
      return CrazyDiamondEntity.State.BLOCK;
   }

   public static enum State implements StandAnimationState<CrazyDiamondEntity> {
      IDLE(AzCommand.create("base_controller", "idle", AzPlayBehaviors.LOOP)),
      LIGHT(AzCommand.create("base_controller", "light", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      BLOCK(AzCommand.create("base_controller", "block", AzPlayBehaviors.LOOP)),
      ITEM_TOSS_CHARGE(Attacks.createAnimationCommand("base_controller", "itemthrow_charge", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      ITEM_TOSS(Attacks.createAnimationCommand("base_controller", "itemthrow", AzPlayBehaviors.PLAY_ONCE));

      private final AzCommand animator;

      private State(@NonNull final AzCommand animator) {
         if (animator == null) {
            throw new NullPointerException("animator is marked non-null but is null");
         } else {
            this.animator = animator;
         }
      }

      public void playAnimation(@NonNull CrazyDiamondEntity attacker) {
         if (attacker == null) {
            throw new NullPointerException("attacker is marked non-null but is null");
         } else {
            this.animator.sendForEntity(attacker);
         }
      }
   }
}
