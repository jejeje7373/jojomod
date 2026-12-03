package net.arna.jcraft.common.entity.stand;

import java.util.Collection;
import lombok.NonNull;
import mod.azure.azurelib.animation.dispatch.command.AzCommand;
import mod.azure.azurelib.animation.play_behavior.AzPlayBehaviors;
import net.arna.jcraft.api.Attacks;
import net.arna.jcraft.api.attack.MoveMap;
import net.arna.jcraft.api.attack.MoveSet;
import net.arna.jcraft.api.attack.MoveSetManager;
import net.arna.jcraft.api.attack.enums.MoveClass;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.component.living.CommonHitPropertyComponent;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.api.registry.JStandTypeRegistry;
import net.arna.jcraft.api.stand.StandData;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.api.stand.StandInfo;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.api.stand.SummonData;
import net.arna.jcraft.common.attack.actions.PlaySoundAction;
import net.arna.jcraft.common.attack.moves.magiciansred.CrossfireAttack;
import net.arna.jcraft.common.attack.moves.magiciansred.CrossfireHurricaneAttack;
import net.arna.jcraft.common.attack.moves.magiciansred.CrossfireVariationAttack;
import net.arna.jcraft.common.attack.moves.magiciansred.FlamethrowerAttack;
import net.arna.jcraft.common.attack.moves.magiciansred.LifeDetectorAttack;
import net.arna.jcraft.common.attack.moves.magiciansred.MagiciansRedTossMove;
import net.arna.jcraft.common.attack.moves.magiciansred.RedBindAttack;
import net.arna.jcraft.common.attack.moves.magiciansred.RedirectAttack;
import net.arna.jcraft.common.attack.moves.shared.KnockdownAttack;
import net.arna.jcraft.common.attack.moves.shared.SimpleAttack;
import net.arna.jcraft.common.attack.moves.shared.TossChargeMove;
import net.arna.jcraft.common.util.JParticleType;
import net.arna.jcraft.common.util.StandAnimationState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.IceBlock;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

public class MagiciansRedEntity extends StandEntity<MagiciansRedEntity, MagiciansRedEntity.State> {
   public static final MoveSet<MagiciansRedEntity, MagiciansRedEntity.State> MOVE_SET = MoveSetManager.create(
      JStandTypeRegistry.MAGICIANS_RED, MagiciansRedEntity::registerMoves, MagiciansRedEntity.class, MagiciansRedEntity.State.class
   );
   public static final StandData DATA = StandData.builder()
      .idleRotation(225.0F)
      .info(
         StandInfo.builder()
            .name(Component.translatable("entity.jcraft.mr"))
            .proCount(3)
            .conCount(3)
            .freeSpace(
               Component.literal(
                  "PASSIVE: Fire Resistance\n\nBNBs:\n    -the \"this move is fire\"\n    Light>Crossfire\n\n    -the happy camper\n    Light>Low Kick>Variation/Life Detector\n\n    -the \"omg i have setups????\"\n    Light>Hammerfist>dash>Light>Red Bind>\n    ...Life Detector/Variation>any physical hit\n    ...Hurricane"
               )
            )
            .skinName(Component.literal("Purple"))
            .skinName(Component.literal("OVA"))
            .skinName(Component.literal("Neon"))
            .build()
      )
      .summonData(SummonData.of(JSoundRegistry.MR_SUMMON))
      .build();
   public static final RedirectAttack<MagiciansRedEntity> REDIRECT = (RedirectAttack<MagiciansRedEntity>)((RedirectAttack<MagiciansRedEntity>)((RedirectAttack<MagiciansRedEntity>)new RedirectAttack<>(
               0, 7, 10, 0.75F
            )
            .withAnim(MagiciansRedEntity.State.REDIRECT))
         .withSound(JSoundRegistry.MR_REDIRECT))
      .withInfo(Component.literal("Redirect"), Component.literal("redirects all the users ankhs to where they're looking"));
   public static final SimpleAttack<MagiciansRedEntity> LIGHT_FOLLOWUP = (SimpleAttack<MagiciansRedEntity>)((SimpleAttack<MagiciansRedEntity>)((SimpleAttack<MagiciansRedEntity>)((SimpleAttack<MagiciansRedEntity>)((SimpleAttack<MagiciansRedEntity>)((SimpleAttack<MagiciansRedEntity>)new SimpleAttack<>(
                        0, 6, 14, 0.65F, 6.0F, 12, 1.5F, 1.2F, -0.1F
                     )
                     .withAnim(MagiciansRedEntity.State.LIGHT_FOLLOWUP))
                  .withImpactSound(JSoundRegistry.IMPACT_1))
               .withLaunch())
            .withBlockStun(4))
         .withHitSpark(JParticleType.HIT_SPARK_2))
      .withInfo(Component.literal("Punch"), Component.literal("quick combo finisher"));
   public static final SimpleAttack<MagiciansRedEntity> LIGHT = new SimpleAttack<MagiciansRedEntity>(20, 5, 8, 0.75F, 5.0F, 16, 1.5F, 0.2F, -0.1F)
      .withFollowup(LIGHT_FOLLOWUP)
      .withCrouchingVariant(REDIRECT)
      .withImpactSound(JSoundRegistry.IMPACT_1)
      .withInfo(Component.literal("Punch"), Component.literal("quick combo starter"));
   public static final KnockdownAttack<MagiciansRedEntity> HEAVY = (KnockdownAttack<MagiciansRedEntity>)((KnockdownAttack<MagiciansRedEntity>)((KnockdownAttack<MagiciansRedEntity>)((KnockdownAttack<MagiciansRedEntity>)new KnockdownAttack<>(
                  0, 12, 22, 1.0F, 7.0F, 10, 1.75F, 0.5F, 0.6F, 40
               )
               .withAnim(MagiciansRedEntity.State.HEAVY))
            .withSound(JSoundRegistry.MR_HEAVY))
         .withImpactSound(JSoundRegistry.TW_KICK_HIT))
      .withInfo(Component.literal("Low Kick"), Component.literal("medium windup knockdown"));
   public static final SimpleAttack<MagiciansRedEntity> HAMMERFIST_FLARE = ((SimpleAttack<MagiciansRedEntity>)((SimpleAttack<MagiciansRedEntity>)new SimpleAttack<>(
               0, 1, 5, 1.0F, 6.0F, 10, 1.75F, 1.5F, -0.2F
            )
            .withLaunch())
         .withHitSpark(JParticleType.HIT_SPARK_3))
      .withAction(PlaySoundAction.playSound(SoundEvents.FIRECHARGE_USE))
      .withInfo(Component.literal("Hammerfist Flare"), Component.literal("launcher"));
   public static final SimpleAttack<MagiciansRedEntity> HAMMERFIST = ((SimpleAttack<MagiciansRedEntity>)new SimpleAttack<>(0, 10, 20, 1.0F, 3.0F, 13, 1.75F, 0.2F, 0.0F)
         .withSound(JSoundRegistry.MR_CROSSFIRE))
      .withFinisher(15, HAMMERFIST_FLARE)
      .withCrouchingVariant(HEAVY)
      .withImpactSound(JSoundRegistry.IMPACT_1)
      .withHitAnimation(CommonHitPropertyComponent.HitAnimation.CRUSH)
      .withInfo(Component.literal("Hammerfist"), Component.literal("two-hit launcher"));
   public static final FlamethrowerAttack<MagiciansRedEntity> FLAMETHROWER = (FlamethrowerAttack<MagiciansRedEntity>)((FlamethrowerAttack<MagiciansRedEntity>)((FlamethrowerAttack<MagiciansRedEntity>)new FlamethrowerAttack<>(
               200, 0, 40, 0.75F, 0.4F, 0, 2.0F, 0.25F, 0.0F, 3
            )
            .withArmor(1))
         .withSound(JSoundRegistry.MR_BARRAGE))
      .withInfo(Component.literal("Flamethrower"), Component.literal("fast reliable damage cash-out tool, no stun, burns for 3 seconds"));
   public static final CrossfireAttack<MagiciansRedEntity> CROSSFIRE = (CrossfireAttack<MagiciansRedEntity>)((CrossfireAttack<MagiciansRedEntity>)new CrossfireAttack<>(
            100, 8, 10, 0.75F
         )
         .withSound(JSoundRegistry.MR_CROSSFIRE))
      .withInfo(Component.literal("Crossfire"), Component.literal("fires 3 stunning ankhs"));
   public static final CrossfireVariationAttack<MagiciansRedEntity> CROSSFIRE_VARIATION = (CrossfireVariationAttack<MagiciansRedEntity>)((CrossfireVariationAttack<MagiciansRedEntity>)new CrossfireVariationAttack<>(
            600, 12, 17, 0.75F
         )
         .withSound(JSoundRegistry.MR_CROSSFIRE))
      .withInfo(
         Component.literal("Crossfire Variation"),
         Component.literal("summons 6 ankhs that orbit around the user, crouch as they come out to increase orbit distance")
      );
   public static final CrossfireHurricaneAttack<MagiciansRedEntity> CROSSFIRE_HURRICANE = (CrossfireHurricaneAttack<MagiciansRedEntity>)((CrossfireHurricaneAttack<MagiciansRedEntity>)new CrossfireHurricaneAttack<>(
            800, 18, 22, 0.75F
         )
         .withSound(JSoundRegistry.MR_ULT))
      .withInfo(
         Component.literal("Crossfire Hurricane"),
         Component.literal("summons slow, homing fire hurricane that knocks down, lasts for 3 seconds after hitting anything")
      );
   public static final RedBindAttack<MagiciansRedEntity> RED_BIND = (RedBindAttack<MagiciansRedEntity>)((RedBindAttack<MagiciansRedEntity>)((RedBindAttack<MagiciansRedEntity>)new RedBindAttack<>(
               100, 12, 22, 0.75F, 3.0F, 15, 1.5F, 0.0F, 0.0F
            )
            .withSound(JSoundRegistry.MR_REDBIND))
         .withImpactSound(JSoundRegistry.IMPACT_3))
      .withInfo(Component.literal("Red Bind"), Component.literal("on hit, wraps opponent in fiery rings that launch them in the direction they are hit"));
   public static final LifeDetectorAttack<MagiciansRedEntity> LIFE_DETECTOR = (LifeDetectorAttack<MagiciansRedEntity>)((LifeDetectorAttack<MagiciansRedEntity>)new LifeDetectorAttack<>(
            200, 13, 20, 0.75F
         )
         .withSound(JSoundRegistry.MR_DETECTOR))
      .withInfo(Component.literal("Life Detector"), Component.literal("tracks down nearby life, lasts 15s"));
   public static final MagiciansRedTossMove<MagiciansRedEntity> TOSS = (MagiciansRedTossMove<MagiciansRedEntity>)new MagiciansRedTossMove<>(0, 1, 1, 0.75F)
      .withAnim(MagiciansRedEntity.State.ITEM_TOSS);
   public static final TossChargeMove<MagiciansRedEntity> TOSS_CHARGE = new TossChargeMove<MagiciansRedEntity>(70, 61, 60, 1.0F, 10).withFollowup(TOSS);

   public MagiciansRedEntity(Level worldIn) {
      super((StandType)JStandTypeRegistry.MAGICIANS_RED.get(), worldIn);
      this.auraColors = new Vector3f[]{
         new Vector3f(0.9F, 0.6F, 0.3F), new Vector3f(0.8F, 0.3F, 1.0F), new Vector3f(1.0F, 0.0F, 0.0F), new Vector3f(1.0F, 0.2F, 0.4F)
      };
   }

   private static void registerMoves(MoveMap<MagiciansRedEntity, MagiciansRedEntity.State> moves) {
      moves.registerImmediate(MoveClass.LIGHT, LIGHT, MagiciansRedEntity.State.LIGHT);
      moves.registerImmediate(MoveClass.HEAVY, HAMMERFIST, MagiciansRedEntity.State.HAMMER);
      moves.register(MoveClass.BARRAGE, FLAMETHROWER, MagiciansRedEntity.State.BARRAGE);
      moves.register(MoveClass.SPECIAL1, CROSSFIRE, MagiciansRedEntity.State.CROSSFIRE);
      moves.register(MoveClass.SPECIAL2, CROSSFIRE_VARIATION, MagiciansRedEntity.State.CROSSFIRE_VARIATION);
      moves.register(MoveClass.SPECIAL3, RED_BIND, MagiciansRedEntity.State.RED_BIND);
      moves.register(MoveClass.ULTIMATE, CROSSFIRE_HURRICANE, MagiciansRedEntity.State.CROSSFIRE_HURRICANE);
      moves.register(MoveClass.UTILITY, LIFE_DETECTOR, MagiciansRedEntity.State.DETECTOR);
      moves.register(MoveClass.TOSS, TOSS_CHARGE, MagiciansRedEntity.State.ITEM_TOSS_CHARGE).withFollowup(MagiciansRedEntity.State.ITEM_TOSS);
   }

   @Override
   public boolean initMove(MoveClass moveClass) {
      if (moveClass == MoveClass.LIGHT
         && this.getCurrentMove() != null
         && this.getCurrentMove().getMoveClass() == MoveClass.LIGHT
         && this.getMoveStun() < this.getCurrentMove().getWindupPoint()) {
         AbstractMove<?, ? super MagiciansRedEntity> followup = this.getCurrentMove().getFollowup();
         if (followup != null) {
            this.setMove(followup, (MagiciansRedEntity.State)followup.getAnimation());
         }

         return true;
      } else {
         return super.initMove(moveClass);
      }
   }

   public static void ignite(Level world, BlockPos blockPos) {
      BlockState state = world.getBlockState(blockPos);
      Block block = state.getBlock();
      Collection<Property<?>> properties = state.getProperties();
      boolean cantIgnite = false;
      if (properties.contains(BlockStateProperties.WATERLOGGED)) {
         cantIgnite = (Boolean)state.getValue(BlockStateProperties.WATERLOGGED);
      }

      if (block != Blocks.REDSTONE_LAMP) {
         if (!cantIgnite) {
            if (properties.contains(BlockStateProperties.LIT)) {
               world.setBlockAndUpdate(blockPos, (BlockState)state.setValue(BlockStateProperties.LIT, true));
            }

            if (block == Blocks.WET_SPONGE) {
               world.setBlock(blockPos, Blocks.SPONGE.defaultBlockState(), 3);
               world.levelEvent(2009, blockPos, 0);
               world.playSound(null, blockPos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 1.0F, (1.0F + world.getRandom().nextFloat() * 0.2F) * 0.7F);
            }

            if (world.getBlockEntity(blockPos) instanceof AbstractFurnaceBlockEntity furnaceBlock) {
               furnaceBlock.litTime = 220;
            }

            if (block instanceof IceBlock iceBlock) {
               iceBlock.melt(state, world, blockPos);
            }
         }
      }
   }

   @Override
   public double getEngagementDistance() {
      return 32.0;
   }

   @Override
   public void tick() {
      super.tick();
      if (this.hasUser()) {
         if (this.level().isClientSide && this.getState() == MagiciansRedEntity.State.BARRAGE && FLAMETHROWER.hasWindupPassed(this)) {
            Vec3 rotVec = this.getLookAngle();
            Vec3 mouthPos = this.getEyePosition().add(rotVec);

            for (int i = 0; i < 16; i++) {
               Vec3 vel = this.getUserOrThrow()
                  .getDeltaMovement()
                  .add(
                     rotVec.xRot(this.random.nextFloat() - 0.5F)
                        .yRot(this.random.nextFloat() - 0.5F)
                        .zRot(this.random.nextFloat() - 0.5F)
                        .scale(0.2)
                  );
               this.level()
                  .addParticle(
                     this.random.nextInt(6) == 5 ? ParticleTypes.LAVA : ParticleTypes.FLAME,
                     mouthPos.x,
                     mouthPos.y,
                     mouthPos.z,
                     vel.x,
                     vel.y,
                     vel.z
                  );
            }
         }

         this.getUserOrThrow().addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 20, 0, true, false));
      }
   }

   @NonNull
   public MagiciansRedEntity getThis() {
      return this;
   }

   protected MagiciansRedEntity.State[] getStateValues() {
      return MagiciansRedEntity.State.values();
   }

   public MagiciansRedEntity.State getBlockState() {
      return MagiciansRedEntity.State.BLOCK;
   }

   public static enum State implements StandAnimationState<MagiciansRedEntity> {
      IDLE(AzCommand.create("base_controller", "animation.mr.idle", AzPlayBehaviors.LOOP)),
      LIGHT(Attacks.createAnimationCommand("base_controller", "animation.mr.light", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      BLOCK(AzCommand.create("base_controller", "animation.mr.block", AzPlayBehaviors.LOOP)),
      HEAVY(Attacks.createAnimationCommand("base_controller", "animation.mr.heavy", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      BARRAGE(Attacks.createAnimationCommand("base_controller", "animation.mr.barrage", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      CROSSFIRE(Attacks.createAnimationCommand("base_controller", "animation.mr.crossfire", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      CROSSFIRE_HURRICANE(Attacks.createAnimationCommand("base_controller", "animation.mr.crossfirehurricane", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      CROSSFIRE_VARIATION(Attacks.createAnimationCommand("base_controller", "animation.mr.crossfirevariation", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      REDIRECT(Attacks.createAnimationCommand("base_controller", "animation.mr.redirect", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      RED_BIND(Attacks.createAnimationCommand("base_controller", "animation.mr.redbind", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      DETECTOR(Attacks.createAnimationCommand("base_controller", "animation.mr.detector", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      LIGHT_FOLLOWUP(Attacks.createAnimationCommand("base_controller", "animation.mr.light_followup", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      HAMMER(Attacks.createAnimationCommand("base_controller", "animation.mr.hammer", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      ITEM_TOSS_CHARGE(Attacks.createAnimationCommand("base_controller", "itemthrow_charge", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      ITEM_TOSS(Attacks.createAnimationCommand("base_controller", "itemthrow", AzPlayBehaviors.PLAY_ONCE));

      private final AzCommand animator;

      private State(AzCommand animator) {
         this.animator = animator;
      }

      public void playAnimation(MagiciansRedEntity attacker) {
         this.animator.sendForEntity(attacker);
      }
   }
}
