package net.arna.jcraft.common.entity.stand;

import lombok.NonNull;
import mod.azure.azurelib.animation.dispatch.command.AzCommand;
import mod.azure.azurelib.animation.play_behavior.AzPlayBehaviors;
import net.arna.jcraft.api.Attacks;
import net.arna.jcraft.api.attack.MoveMap;
import net.arna.jcraft.api.attack.MoveSet;
import net.arna.jcraft.api.attack.MoveSetManager;
import net.arna.jcraft.api.attack.enums.MoveClass;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.api.registry.JStandTypeRegistry;
import net.arna.jcraft.api.stand.StandData;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.api.stand.StandInfo;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.common.attack.moves.shared.SimpleAttack;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.common.util.StandAnimationState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;

public class CinderellaEntity extends StandEntity<CinderellaEntity, CinderellaEntity.State> {
   public static final MoveSet<CinderellaEntity, CinderellaEntity.State> MOVE_SET = MoveSetManager.create(
      JStandTypeRegistry.CINDERELLA, CinderellaEntity::registerMoves, CinderellaEntity.class, CinderellaEntity.State.class
   );
   public static final StandData DATA = StandData.of(StandInfo.of(Component.translatable("entity.jcraft.cinderella"))).withObtainable(false);
   public static final SimpleAttack<CinderellaEntity> LIGHT = (SimpleAttack<CinderellaEntity>)((SimpleAttack<CinderellaEntity>)SimpleAttack.lightAttack(
            7, 11, 0.75F, 4.0F, 11, 0.15F, 0.2F
         )
         .withImpactSound(JSoundRegistry.IMPACT_2))
      .withInfo(Component.literal("Punch"), Component.literal("quick combo starter"));

   public CinderellaEntity(Level world) {
      super((StandType)JStandTypeRegistry.CINDERELLA.get(), world);
   }

   private static void registerMoves(MoveMap<CinderellaEntity, CinderellaEntity.State> moves) {
      moves.registerImmediate(MoveClass.LIGHT, LIGHT, CinderellaEntity.State.LIGHT);
   }

   @Override
   public void tick() {
      super.tick();
      if (!this.hasUser() || JUtils.getStand(this.getUserOrThrow()) != this || this.getUserOrThrow().getFirstPassenger() != this) {
         this.discard();
      }
   }

   @NonNull
   public CinderellaEntity getThis() {
      return this;
   }

   protected CinderellaEntity.State[] getStateValues() {
      return CinderellaEntity.State.values();
   }

   public CinderellaEntity.State getBlockState() {
      return CinderellaEntity.State.BLOCK;
   }

   public static enum State implements StandAnimationState<CinderellaEntity> {
      IDLE(AzCommand.create("base_controller", "animation.cinderella.idle", AzPlayBehaviors.LOOP)),
      LIGHT(Attacks.createAnimationCommand("base_controller", "animation.cinderella.light", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      BLOCK(AzCommand.create("base_controller", "animation.cinderella.block", AzPlayBehaviors.LOOP));

      private final AzCommand animator;

      private State(AzCommand animator) {
         this.animator = animator;
      }

      public void playAnimation(CinderellaEntity attacker) {
         this.animator.sendForEntity(attacker);
      }
   }
}
