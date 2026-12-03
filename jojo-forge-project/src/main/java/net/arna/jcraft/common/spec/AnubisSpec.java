package net.arna.jcraft.common.spec;

import it.unimi.dsi.fastutil.ints.IntSet;
import java.util.Set;
import net.arna.jcraft.api.attack.MoveMap;
import net.arna.jcraft.api.attack.MoveSet;
import net.arna.jcraft.api.attack.MoveSetManager;
import net.arna.jcraft.api.attack.enums.MoveClass;
import net.arna.jcraft.api.registry.JItemRegistry;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.api.registry.JSpecTypeRegistry;
import net.arna.jcraft.api.spec.JSpec;
import net.arna.jcraft.api.spec.SpecData;
import net.arna.jcraft.api.spec.SpecType;
import net.arna.jcraft.common.attack.actions.AnubisBloodLustMoveAction;
import net.arna.jcraft.common.attack.conditions.HoldingAnubisCondition;
import net.arna.jcraft.common.attack.moves.anubis.Rekka3Attack;
import net.arna.jcraft.common.attack.moves.anubis.SimpleAnubisMultiHitAttack;
import net.arna.jcraft.common.attack.moves.anubis.UnsheathingAttack;
import net.arna.jcraft.common.attack.moves.shared.KnockdownMultiHitAttack;
import net.arna.jcraft.common.attack.moves.shared.SimpleAttack;
import net.arna.jcraft.common.attack.moves.shared.SimpleUppercutAttack;
import net.arna.jcraft.common.util.CooldownType;
import net.arna.jcraft.common.util.JParticleType;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.common.util.SpecAnimationState;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import org.jetbrains.annotations.Nullable;

public class AnubisSpec extends JSpec<AnubisSpec, AnubisSpec.State> {
   public static final MoveSet<AnubisSpec, AnubisSpec.State> MOVE_SET = MoveSetManager.create(
      JSpecTypeRegistry.ANUBIS, AnubisSpec::registerMoves, AnubisSpec.class, AnubisSpec.State.class
   );
   public static final SpecData DATA = SpecData.builder()
      .name(Component.translatable("spec.jcraft.anubis"))
      .description(Component.literal("Accelerating offense"))
      .details(
         Component.literal(
            "PASSIVE: Bloodlust\nLanding blows on opponents speeds up Anubis' attacks up to 2x, with +0.2x per hit.\nNot hitting opponents reduces Bloodlust by one stack every 4 seconds."
         )
      )
      .build();
   public static final SimpleAttack<AnubisSpec> AERIAL_CLEAVE = ((SimpleAttack<AnubisSpec>)((SimpleAttack<AnubisSpec>)((SimpleAttack<AnubisSpec>)((SimpleAttack<AnubisSpec>)new SimpleAttack<>(
                     0, 9, 15, 1.0F, 5.0F, 15, 1.75F, 0.4F, 0.3F
                  )
                  .withIpsId(1))
               .withSound(JSoundRegistry.ANUBIS_SLASH))
            .withImpactSound(SoundEvents.PLAYER_ATTACK_SWEEP))
         .withHitSpark(JParticleType.SWEEP_ATTACK))
      .withCondition(HoldingAnubisCondition.holdingAnubis())
      .withAction(AnubisBloodLustMoveAction.incrementBloodlust())
      .withInfo(Component.literal("Aerial Cleave"), Component.literal("Interruptible, faster recovery."));
   public static final SimpleAttack<AnubisSpec> SLASH = ((SimpleAttack<AnubisSpec>)new SimpleAttack<>(20, 9, 20, 1.0F, 5.0F, 15, 1.75F, 0.9F, 0.0F).withIpsId(2))
      .withAerialVariant(AERIAL_CLEAVE)
      .withSound(JSoundRegistry.ANUBIS_SLASH)
      .withImpactSound(SoundEvents.PLAYER_ATTACK_SWEEP)
      .withHitSpark(JParticleType.SWEEP_ATTACK)
      .withCondition(HoldingAnubisCondition.holdingAnubis())
      .withAction(AnubisBloodLustMoveAction.incrementBloodlust())
      .withInfo(Component.literal("Slash"), Component.literal("Uninterruptible get-off-me tool. Great stun."));
   public static final SimpleAttack<AnubisSpec> POMMEL = ((SimpleAttack<AnubisSpec>)((SimpleAttack<AnubisSpec>)((SimpleAttack<AnubisSpec>)new SimpleAttack<>(
                  20, 5, 8, 1.0F, 3.0F, 7, 1.25F, 0.2F, 0.0F
               )
               .withIpsId(3))
            .withSound(JSoundRegistry.ANUBIS_POMMEL))
         .withImpactSound(JSoundRegistry.IMPACT_3))
      .withAction(AnubisBloodLustMoveAction.incrementBloodlust())
      .withInfo(Component.literal("Pommel Strike"), Component.literal("Fast jab."));
   public static final SimpleAnubisMultiHitAttack REKKA2 = new SimpleAnubisMultiHitAttack(30, 26, 1.0F, 4.0F, 15, 1.75F, 0.2F, -0.1F, IntSet.of(8, 20), false)
      .withIpsId(4)
      .withSound(JSoundRegistry.ANUBIS_REKKA2)
      .withImpactSound(JSoundRegistry.IMPACT_9)
      .withInfo(Component.literal("Cleaving Strikes (2 Hits)"), Component.literal("Two-strike attack"));
   public static final KnockdownMultiHitAttack<AnubisSpec> REKKA_FINISHER = (KnockdownMultiHitAttack<AnubisSpec>)((KnockdownMultiHitAttack<AnubisSpec>)new KnockdownMultiHitAttack<>(
            0, 40, 1.0F, 6.0F, 15, 2.0F, 0.9F, 0.0F, IntSet.of(32), 35
         )
         .withIpsId(5))
      .withHitSpark(JParticleType.SWEEP_ATTACK);
   public static final Rekka3Attack REKKA3 = new Rekka3Attack(30, 40, 1.0F, 4.0F, 15, 1.75F, 0.6F, -0.1F, IntSet.of(8, 20, 32))
      .withIpsId(6)
      .withFollowup(REKKA_FINISHER)
      .withSound(JSoundRegistry.ANUBIS_REKKA3)
      .withImpactSound(JSoundRegistry.IMPACT_9)
      .withAction(AnubisBloodLustMoveAction.incrementBloodlust())
      .withInfo(Component.literal("Cleaving Strikes (3 Hits)"), Component.literal("Last hit knocks down if on 0 Bloodlust."));
   public static final SimpleUppercutAttack<AnubisSpec> LOW_KICK = ((SimpleUppercutAttack<AnubisSpec>)((SimpleUppercutAttack<AnubisSpec>)((SimpleUppercutAttack<AnubisSpec>)new SimpleUppercutAttack<>(
                  10, 10, 17, 1.5F, 4.0F, 15, 1.33F, 0.3F, 0.0F, 0.3F
               )
               .withIpsId(7))
            .withImpactSound(JSoundRegistry.IMPACT_3))
         .withStaticY())
      .withAction(AnubisBloodLustMoveAction.resetLastHitTicks())
      .withInfo(Component.literal("Low Kick"), Component.literal("Sheathed-only, launches slightly up."));
   public static final SimpleAnubisMultiHitAttack UNSHEATHING_SWEEP = new SimpleAnubisMultiHitAttack(
         5, 16, 1.0F, 3.0F, 10, 1.25F, 0.3F, 0.3F, IntSet.of(6, 10), true
      )
      .withIpsId(8)
      .withImpactSound(JSoundRegistry.IMPACT_3)
      .withArmor(1)
      .withInfo(Component.literal("Unsheathing Sweep"), Component.literal("2 hits, knocks down."));
   public static final UnsheathingAttack UNSHEATHING_ATTACK = new UnsheathingAttack(5, 6, 12, 1.0F, 5.0F, 13, 1.75F, 0.5F, 0.0F)
      .withIpsId(9)
      .withCrouchingVariant(UNSHEATHING_SWEEP)
      .withImpactSound(SoundEvents.PLAYER_ATTACK_SWEEP)
      .withHitSpark(JParticleType.SWEEP_ATTACK)
      .withArmor(1)
      .withInfo(Component.literal("Unsheathing Attack"), Component.literal("Unsheathes Anubis."));
   private int ticksSinceLastHit = 0;
   protected float attackSpeedMult = 1.0F;
   public static final float BLOODLUST_MAX = 2.0F;
   public static final float BLOODLUST_HIT_INCREMENT = 0.2F;
   public static final float BLOODLUST_USE_DECREMENT = 0.1F;

   public AnubisSpec(LivingEntity livingEntity) {
      super((SpecType)JSpecTypeRegistry.ANUBIS.get(), livingEntity);
   }

   public void tryIncrementBloodlust(Set<LivingEntity> targets) {
      if (!targets.isEmpty()) {
         boolean hit = true;

         for (LivingEntity target : targets) {
            if (JUtils.isBlocking(target)) {
               hit = false;
               break;
            }
         }

         if (hit) {
            AnubisSpec anubisSpec = (AnubisSpec)JUtils.getSpec(this.user);
            anubisSpec.setTicksSinceLastHit(0);
            if (anubisSpec.attackSpeedMult < 2.0F) {
               anubisSpec.attackSpeedMult += 0.2F;
               JComponentPlatformUtils.getMiscData(this.user).setAttackSpeedMult(anubisSpec.attackSpeedMult);
            }
         }
      }
   }

   public void unsheatheAttack(@Nullable Set<LivingEntity> targets) {
      if (this.user.level() instanceof ServerLevel serverWorld) {
         if (this.user.getMainHandItem().is((Item)JItemRegistry.ANUBIS_SHEATHED.get())) {
            JUtils.serverPlaySound((SoundEvent)JSoundRegistry.ANUBIS_UNSHEATHE.get(), serverWorld, this.user.position());
            this.user.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack((ItemLike)JItemRegistry.ANUBIS.get()));
         }

         if (this.user.getOffhandItem().is((Item)JItemRegistry.ANUBIS_SHEATHED.get())) {
            JUtils.serverPlaySound((SoundEvent)JSoundRegistry.ANUBIS_UNSHEATHE.get(), serverWorld, this.user.position());
            this.user.setItemInHand(InteractionHand.OFF_HAND, new ItemStack((ItemLike)JItemRegistry.ANUBIS.get()));
         }
      }
   }

   private static void registerMoves(MoveMap<AnubisSpec, AnubisSpec.State> moves) {
      moves.register(MoveClass.HEAVY, POMMEL, CooldownType.HEAVY, AnubisSpec.State.POMMEL);
      moves.register(MoveClass.SPECIAL1, SLASH, CooldownType.SPECIAL1, AnubisSpec.State.SLASH).withAerialVariant(AnubisSpec.State.AERIAL_CLEAVE);
      moves.register(MoveClass.SPECIAL1, UNSHEATHING_ATTACK, CooldownType.SPECIAL1, AnubisSpec.State.UNSHEATHING_ATTACK)
         .withCrouchingVariant(AnubisSpec.State.UNSHEATHING_SWEEP);
      moves.register(MoveClass.SPECIAL2, REKKA2, CooldownType.SPECIAL2, AnubisSpec.State.REKKA2);
      moves.register(MoveClass.SPECIAL3, REKKA3, CooldownType.SPECIAL2, AnubisSpec.State.REKKA3);
      moves.register(MoveClass.SPECIAL3, LOW_KICK, CooldownType.SPECIAL3, AnubisSpec.State.SWEEP);
   }

   private static boolean isHoldingSheathedAnubis(AnubisSpec spec) {
      return spec.user.isHolding((Item)JItemRegistry.ANUBIS_SHEATHED.get());
   }

   public boolean isHoldingSheathedAnubis() {
      return isHoldingSheathedAnubis(this);
   }

   public static boolean isHoldingAnubis(AnubisSpec spec) {
      return spec.user.isHolding((Item)JItemRegistry.ANUBIS.get());
   }

   public boolean isHoldingAnubis() {
      return isHoldingAnubis(this);
   }

   public AnubisSpec getThis() {
      return this;
   }

   @Override
   public boolean initMove(MoveClass moveClass) {
      switch (moveClass) {
         case HEAVY:
            boolean sxx = this.handleMove(
               POMMEL, CooldownType.HEAVY, this.isHoldingAnubis() ? AnubisSpec.State.POMMEL : AnubisSpec.State.POMMEL_IN, this.attackSpeedMult
            );
            if (sxx) {
               this.attackSpeedMult -= 0.1F;
               if (this.attackSpeedMult < 1.0F) {
                  this.attackSpeedMult = 1.0F;
               }

               JComponentPlatformUtils.getMiscData(this.user).setAttackSpeedMult(this.attackSpeedMult);
            }

            return sxx;
         case SPECIAL1:
            boolean sx;
            if (this.isHoldingAnubis()) {
               sx = this.getUserOrThrow().onGround()
                  ? this.handleMove(SLASH, CooldownType.SPECIAL1, AnubisSpec.State.SLASH, this.attackSpeedMult)
                  : this.handleMove(AERIAL_CLEAVE, CooldownType.SPECIAL1, AnubisSpec.State.AERIAL_CLEAVE, this.attackSpeedMult);
            } else {
               if (!this.isHoldingSheathedAnubis()) {
                  return false;
               }

               sx = this.getUserOrThrow().isShiftKeyDown()
                  ? this.handleMove(UNSHEATHING_SWEEP, CooldownType.SPECIAL1, AnubisSpec.State.UNSHEATHING_SWEEP, this.attackSpeedMult)
                  : this.handleMove(UNSHEATHING_ATTACK, CooldownType.SPECIAL1, AnubisSpec.State.UNSHEATHING_ATTACK, this.attackSpeedMult);
            }

            if (sx) {
               this.attackSpeedMult -= 0.1F;
               if (this.attackSpeedMult < 1.0F) {
                  this.attackSpeedMult = 1.0F;
               }

               JComponentPlatformUtils.getMiscData(this.user).setAttackSpeedMult(this.attackSpeedMult);
            }

            return sx;
         case SPECIAL3:
            boolean s;
            if (this.isHoldingAnubis()) {
               s = this.handleMove(REKKA3, CooldownType.SPECIAL2, AnubisSpec.State.REKKA3, this.attackSpeedMult);
            } else {
               s = this.handleMove(LOW_KICK, CooldownType.SPECIAL3, AnubisSpec.State.SWEEP, this.attackSpeedMult);
               this.user.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, LOW_KICK.getDuration(), 2, true, false));
            }

            if (s) {
               this.attackSpeedMult -= 0.1F;
               if (this.attackSpeedMult < 1.0F) {
                  this.attackSpeedMult = 1.0F;
               }

               JComponentPlatformUtils.getMiscData(this.user).setAttackSpeedMult(this.attackSpeedMult);
            }

            return s;
         default:
            boolean sDefault = this.handleMove(moveClass, this.attackSpeedMult);
            if (sDefault) {
               this.attackSpeedMult -= 0.1F;
               if (this.attackSpeedMult < 1.0F) {
                  this.attackSpeedMult = 1.0F;
               }

               JComponentPlatformUtils.getMiscData(this.user).setAttackSpeedMult(this.attackSpeedMult);
            }

            return sDefault;
      }
   }

   @Override
   public void tickSpec() {
      super.tickSpec();
      if (this.user == null || !this.user.isSpectator()) {
         if (++this.ticksSinceLastHit > 80 && this.attackSpeedMult > 1.0F) {
            this.ticksSinceLastHit = 0;
            this.attackSpeedMult -= 0.2F;
            JComponentPlatformUtils.getMiscData(this.user).setAttackSpeedMult(this.attackSpeedMult);
         }
      }
   }

   public void setTicksSinceLastHit(int ticksSinceLastHit) {
      this.ticksSinceLastHit = ticksSinceLastHit;
   }

   public float getAttackSpeedMult() {
      return this.attackSpeedMult;
   }

   public static enum State implements SpecAnimationState<AnubisSpec> {
      SLASH("an.slsh"),
      POMMEL("an.pom"),
      POMMEL_IN("an.pmi"),
      REKKA2("an.2hit"),
      REKKA3("an.3hit"),
      SWEEP("an.swp"),
      AERIAL_CLEAVE("an.acl"),
      UNSHEATHING_ATTACK("an.usa"),
      UNSHEATHING_SWEEP("an.uss");

      private final String key;

      private State(String key) {
         this.key = key;
      }

      public String getKey(AnubisSpec spec) {
         return this.key;
      }
   }
}
