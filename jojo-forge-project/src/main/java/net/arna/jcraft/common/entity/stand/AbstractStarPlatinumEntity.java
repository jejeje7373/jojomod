package net.arna.jcraft.common.entity.stand;

import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.common.attack.moves.shared.SimpleAttack;
import net.arna.jcraft.common.attack.moves.starplatinum.BlockBreakingAttack;
import net.arna.jcraft.common.util.JParticleType;
import net.arna.jcraft.common.util.StandAnimationState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;

public abstract sealed class AbstractStarPlatinumEntity<E extends AbstractStarPlatinumEntity<E, S>, S extends Enum<S> & StandAnimationState<E>>
   extends StandEntity<E, S>
   permits StarPlatinumEntity,
   SPTWEntity {
   public static final BlockBreakingAttack<AbstractStarPlatinumEntity<?, ?>> GROUND_BREAKER = (BlockBreakingAttack<AbstractStarPlatinumEntity<?, ?>>)((BlockBreakingAttack)((BlockBreakingAttack)((BlockBreakingAttack)((BlockBreakingAttack)((BlockBreakingAttack)((BlockBreakingAttack)((BlockBreakingAttack)new BlockBreakingAttack(
                              0, 20, 30, 1.0F, 10.0F, 12, 2.0F, 1.5F, 0.5F
                           )
                           .withSound(JSoundRegistry.STAR_BREAKER))
                        .withImpactSound(JSoundRegistry.IMPACT_8))
                     .withHitSpark(JParticleType.HIT_SPARK_3))
                  .withExtraHitBox(1.5))
               .withBlockStun(9))
            .withHyperArmor())
         .withLaunch())
      .withInfo(Component.translatable("jcraft.starplatinum.crhvy"), Component.literal("slow, uninterruptible launcher, breaks the ground"));
   public static final SimpleAttack<AbstractStarPlatinumEntity<?, ?>> STAR_BREAKER = ((SimpleAttack<AbstractStarPlatinumEntity<?, ?>>)((SimpleAttack<AbstractStarPlatinumEntity<?, ?>>)((SimpleAttack<AbstractStarPlatinumEntity<?, ?>>)((SimpleAttack<AbstractStarPlatinumEntity<?, ?>>)((SimpleAttack<AbstractStarPlatinumEntity<?, ?>>)((SimpleAttack<AbstractStarPlatinumEntity<?, ?>>)((SimpleAttack<AbstractStarPlatinumEntity<?, ?>>)new SimpleAttack<>(
                              0, 20, 30, 1.0F, 10.0F, 14, 2.0F, 1.5F, 0.0F
                           )
                           .withSound(JSoundRegistry.STAR_BREAKER))
                        .withImpactSound(JSoundRegistry.IMPACT_8))
                     .withHitSpark(JParticleType.HIT_SPARK_3))
                  .withExtraHitBox(1.5))
               .withBlockStun(9))
            .withHyperArmor())
         .withLaunch())
      .withCrouchingVariant(GROUND_BREAKER)
      .withInfo(Component.translatable("jcraft.starplatinum.hvy"), Component.literal("slow, uninterruptible launcher"));

   protected AbstractStarPlatinumEntity(StandType type, Level worldIn) {
      super(type, worldIn);
   }

   @Override
   public void desummon() {
      if (this.tsTime <= 0) {
         super.desummon();
      }
   }
}
