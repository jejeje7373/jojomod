package net.arna.jcraft.common.spec;

import it.unimi.dsi.fastutil.ints.IntSet;
import net.arna.jcraft.api.attack.MoveMap;
import net.arna.jcraft.api.attack.MoveSet;
import net.arna.jcraft.api.attack.MoveSetManager;
import net.arna.jcraft.api.attack.enums.MoveClass;
import net.arna.jcraft.api.component.living.CommonHitPropertyComponent;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.api.registry.JSpecTypeRegistry;
import net.arna.jcraft.api.spec.JSpec;
import net.arna.jcraft.api.spec.SpecData;
import net.arna.jcraft.api.spec.SpecType;
import net.arna.jcraft.common.attack.moves.shared.KnockdownAttack;
import net.arna.jcraft.common.attack.moves.shared.SimpleAttack;
import net.arna.jcraft.common.attack.moves.shared.SimpleMultiHitAttack;
import net.arna.jcraft.common.attack.moves.shared.SimpleUppercutAttack;
import net.arna.jcraft.common.util.CooldownType;
import net.arna.jcraft.common.util.JParticleType;
import net.arna.jcraft.common.util.SpecAnimationState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;

public class BrawlerSpec extends JSpec<BrawlerSpec, BrawlerSpec.State> {
   public static final MoveSet<BrawlerSpec, BrawlerSpec.State> MOVE_SET = MoveSetManager.create(
      JSpecTypeRegistry.BRAWLER, BrawlerSpec::registerMoves, BrawlerSpec.class, BrawlerSpec.State.class
   );
   public static final SpecData DATA = SpecData.builder()
      .name(Component.translatable("spec.jcraft.brawler"))
      .description(Component.literal("Close-range pressure and combo extension tool"))
      .details(Component.literal("Important hitconfirm: (any stand move)~stand.OFF>Combo>stand.ON+(any stand move)"))
      .build();
   public static final SimpleUppercutAttack<BrawlerSpec> HEAVY = (SimpleUppercutAttack<BrawlerSpec>)((SimpleUppercutAttack<BrawlerSpec>)((SimpleUppercutAttack<BrawlerSpec>)new SimpleUppercutAttack<>(
               0, 10, 21, 1.0F, 6.0F, 15, 1.5F, 0.3F, 0.0F, 0.3F
            )
            .withImpactSound(JSoundRegistry.IMPACT_3))
         .withHitSpark(JParticleType.HIT_SPARK_2))
      .withInfo(Component.literal("Uppercut"), Component.literal("Medium speed, good stun, launches up on hit."));
   public static final SimpleAttack<BrawlerSpec> TORNADO = new SimpleAttack<BrawlerSpec>(200, 12, 20, 1.0F, 7.0F, 20, 1.6F, 0.85F, -0.1F)
      .withCrouchingVariant(HEAVY)
      .withImpactSound(JSoundRegistry.IMPACT_3)
      .withHitSpark(JParticleType.HIT_SPARK_2)
      .withHitAnimation(CommonHitPropertyComponent.HitAnimation.CRUSH)
      .withArmor(3)
      .withLaunch()
      .withInfo(Component.literal("Tornado Kick"), Component.literal("3 points of armor, high stun, launches away on hit."));
   public static final SimpleMultiHitAttack<BrawlerSpec> COMBO = (SimpleMultiHitAttack<BrawlerSpec>)((SimpleMultiHitAttack<BrawlerSpec>)((SimpleMultiHitAttack<BrawlerSpec>)new SimpleMultiHitAttack<>(
               360, 26, 1.0F, 4.0F, 15, 1.5F, 0.2F, -0.1F, IntSet.of(5, 10, 19)
            )
            .withImpactSound(JSoundRegistry.IMPACT_2))
         .withBlockStun(5))
      .withInfo(Component.literal("Combo"), Component.literal("Hits 3 times, vital combo starter/extender."));
   public static final SimpleAttack<BrawlerSpec> GUT = (SimpleAttack<BrawlerSpec>)((SimpleAttack<BrawlerSpec>)((SimpleAttack<BrawlerSpec>)((SimpleAttack<BrawlerSpec>)new SimpleAttack<>(
                  0, 11, 18, 1.0F, 6.0F, 13, 1.5F, 0.9F, 0.0F
               )
               .withImpactSound(JSoundRegistry.IMPACT_3))
            .withHitSpark(JParticleType.HIT_SPARK_2))
         .withHitAnimation(CommonHitPropertyComponent.HitAnimation.CRUSH))
      .withInfo(Component.literal("Gut Punch"), Component.literal("Good stun, slow startup."));
   public static final KnockdownAttack<BrawlerSpec> SWEEP = (KnockdownAttack<BrawlerSpec>)((KnockdownAttack<BrawlerSpec>)((KnockdownAttack<BrawlerSpec>)new KnockdownAttack<>(
               0, 9, 16, 1.0F, 5.0F, 16, 1.5F, 0.6F, 0.85F, 25
            )
            .withImpactSound(JSoundRegistry.IMPACT_2))
         .withStaticY())
      .withInfo(Component.literal("Sweep"), Component.literal("Knocks down."));
   public static final SimpleAttack<BrawlerSpec> LOW_KICK = new SimpleAttack<BrawlerSpec>(0, 6, 11, 1.0F, 4.0F, 10, 1.25F, 0.15F, 0.35F)
      .withCrouchingVariant(SWEEP)
      .withImpactSound(JSoundRegistry.IMPACT_6)
      .withExtraHitBox(0.25, 0.0, 1.0)
      .withStaticY()
      .withHitAnimation(CommonHitPropertyComponent.HitAnimation.LOW)
      .withInfo(Component.literal("Right Low Kick"), Component.literal("Fast, short-ranged jab."));

   public BrawlerSpec(LivingEntity livingEntity) {
      super((SpecType)JSpecTypeRegistry.BRAWLER.get(), livingEntity);
   }

   private static void registerMoves(MoveMap<BrawlerSpec, BrawlerSpec.State> moves) {
      moves.register(MoveClass.HEAVY, TORNADO, CooldownType.HEAVY, BrawlerSpec.State.TORNADO).withCrouchingVariant(BrawlerSpec.State.HEAVY);
      moves.register(MoveClass.BARRAGE, COMBO, CooldownType.BARRAGE, BrawlerSpec.State.COMBO);
      moves.register(MoveClass.SPECIAL1, LOW_KICK, CooldownType.SPECIAL1, BrawlerSpec.State.LOW_KICK).withCrouchingVariant(BrawlerSpec.State.SWEEP);
      moves.register(MoveClass.SPECIAL2, GUT, CooldownType.SPECIAL2, BrawlerSpec.State.GUT);
   }

   public BrawlerSpec getThis() {
      return this;
   }

   public static enum State implements SpecAnimationState<BrawlerSpec> {
      HEAVY("br.upct"),
      TORNADO("br.kck"),
      COMBO("br.3hit"),
      GUT("br.gut"),
      SWEEP("br.low"),
      LOW_KICK("br.lkk");

      private final String key;

      private State(String key) {
         this.key = key;
      }

      public String getKey(BrawlerSpec spec) {
         return this.key;
      }
   }
}
