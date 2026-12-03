package net.arna.jcraft.common.entity.stand;

import it.unimi.dsi.fastutil.ints.IntSet;
import lombok.NonNull;
import mod.azure.azurelib.animation.dispatch.command.AzCommand;
import mod.azure.azurelib.animation.play_behavior.AzPlayBehaviors;
import net.arna.jcraft.api.Attacks;
import net.arna.jcraft.api.attack.MoveMap;
import net.arna.jcraft.api.attack.MoveSet;
import net.arna.jcraft.api.attack.MoveSetManager;
import net.arna.jcraft.api.attack.enums.MoveClass;
import net.arna.jcraft.api.attack.enums.MoveInputType;
import net.arna.jcraft.api.attack.enums.StunType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.component.living.CommonHitPropertyComponent;
import net.arna.jcraft.api.registry.JItemRegistry;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.api.registry.JStandTypeRegistry;
import net.arna.jcraft.api.stand.StandData;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.api.stand.StandInfo;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.api.stand.SummonData;
import net.arna.jcraft.common.attack.actions.LungeAction;
import net.arna.jcraft.common.attack.actions.PlaySoundAction;
import net.arna.jcraft.common.attack.moves.dirtydeedsdonedirtcheap.CloneSpawnMove;
import net.arna.jcraft.common.attack.moves.dirtydeedsdonedirtcheap.D4CCounterAttack;
import net.arna.jcraft.common.attack.moves.dirtydeedsdonedirtcheap.D4CGrabAttack;
import net.arna.jcraft.common.attack.moves.dirtydeedsdonedirtcheap.DimensionalHopMove;
import net.arna.jcraft.common.attack.moves.dirtydeedsdonedirtcheap.FlagMove;
import net.arna.jcraft.common.attack.moves.dirtydeedsdonedirtcheap.GiveGunMove;
import net.arna.jcraft.common.attack.moves.dirtydeedsdonedirtcheap.ItemPlaceMove;
import net.arna.jcraft.common.attack.moves.shared.MainBarrageAttack;
import net.arna.jcraft.common.attack.moves.shared.SimpleAttack;
import net.arna.jcraft.common.attack.moves.shared.SimpleMultiHitAttack;
import net.arna.jcraft.common.attack.moves.shared.TossChargeMove;
import net.arna.jcraft.common.attack.moves.shared.TossMove;
import net.arna.jcraft.common.util.JParticleType;
import net.arna.jcraft.common.util.StandAnimationState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

public class D4CEntity extends StandEntity<D4CEntity, D4CEntity.State> {
   public static final MoveSet<D4CEntity, D4CEntity.State> MOVE_SET = MoveSetManager.create(
      JStandTypeRegistry.D4C, D4CEntity::registerMoves, D4CEntity.class, D4CEntity.State.class
   );
   public static final StandData DATA = StandData.builder()
      .idleRotation(-45.0F)
      .info(
         StandInfo.builder()
            .name(Component.translatable("entity.jcraft.d4c"))
            .proCount(4)
            .conCount(2)
            .freeSpace(
               Component.literal(
                  "BNBs: (outdated)\n    -the lazy zoner\n    Light>Barrage>Light>Grab/Charge\n\n    -the western\n    Light>Summon Gun>Barrage>Light~stand.OFF>M2>M2>M2>~s.ON+Light>Charge"
               )
            )
            .skinName(Component.literal("Jojoveller"))
            .skinName(Component.literal("Teaser"))
            .skinName(Component.literal("Spangled"))
            .build()
      )
      .summonData(SummonData.of(JSoundRegistry.D4C_SUMMON))
      .build();
   public static final ItemPlaceMove<D4CEntity> ITEM_PLACE = (ItemPlaceMove<D4CEntity>)((ItemPlaceMove<D4CEntity>)new ItemPlaceMove<>(20, 8, 12, 0.75F)
         .withAnim(D4CEntity.State.ITEM_PLACE))
      .withInfo(
         Component.literal("Item Place"),
         Component.literal("Places an item from an Alternate Universe on the ground, which attracts other such items and explodes on contact with them.")
      );
   public static final SimpleAttack<D4CEntity> CHARGE = ((SimpleAttack<D4CEntity>)new SimpleAttack<>(100, 14, 25, 1.0F, 8.0F, 12, 2.0F, 1.5F, -0.2F)
         .withAnim(D4CEntity.State.HEAVY))
      .withInitAction(LungeAction.lunge(0.75F, 0.15F).onGround())
      .withSound(JSoundRegistry.D4C_HEAVY)
      .withImpactSound(JSoundRegistry.IMPACT_2)
      .withHitSpark(JParticleType.HIT_SPARK_3)
      .withHyperArmor()
      .withLaunch()
      .withInfo(Component.literal("Charge"), Component.literal("User & stand charge forward, uninterruptible launcher."));
   public static final SimpleAttack<D4CEntity> CHOP_FOLLOWUP = (SimpleAttack<D4CEntity>)((SimpleAttack<D4CEntity>)((SimpleAttack<D4CEntity>)((SimpleAttack<D4CEntity>)((SimpleAttack<D4CEntity>)((SimpleAttack<D4CEntity>)((SimpleAttack<D4CEntity>)((SimpleAttack<D4CEntity>)new SimpleAttack<>(
                              0, 9, 14, 0.75F, 7.0F, 8, 1.75F, 1.25F, -0.1F
                           )
                           .withAnim(D4CEntity.State.MEDIUM_FOLLOWUP))
                        .withSound(JSoundRegistry.D4C_LIGHT))
                     .withImpactSound(JSoundRegistry.IMPACT_1))
                  .withLaunch())
               .withBlockStun(4))
            .withExtraHitBox(0.0, 0.0, 1.0))
         .withHitSpark(JParticleType.HIT_SPARK_2))
      .withInfo(Component.literal("Deadly Blow"), Component.literal("Combo finisher."));
   public static final SimpleAttack<D4CEntity> CHOP = ((SimpleAttack<D4CEntity>)new SimpleAttack<>(0, 9, 16, 0.75F, 6.0F, 20, 1.66F, 0.4F, -0.1F).withFollowupFrame(7))
      .withFollowup(CHOP_FOLLOWUP)
      .withCrouchingVariant(CHARGE)
      .withImpactSound(JSoundRegistry.IMPACT_2)
      .withHitAnimation(CommonHitPropertyComponent.HitAnimation.CRUSH)
      .withInfo(Component.literal("Heavy Chop"), Component.literal("Slow combo starter. High stun."));
   public static final SimpleAttack<D4CEntity> LIGHT_FOLLOWUP = (SimpleAttack<D4CEntity>)((SimpleAttack<D4CEntity>)((SimpleAttack<D4CEntity>)((SimpleAttack<D4CEntity>)new SimpleAttack<>(
                  0, 7, 12, 0.75F, 5.0F, 7, 1.5F, 1.0F, 0.0F
               )
               .withAnim(D4CEntity.State.LIGHT_FOLLOWUP))
            .withImpactSound(JSoundRegistry.IMPACT_1))
         .withHitAnimation(CommonHitPropertyComponent.HitAnimation.MID))
      .withInfo(Component.literal("Elbow Strike"), Component.literal("Brief combo finisher. Doesn't launch, unlike most Light followups."));
   public static final SimpleAttack<D4CEntity> LIGHT = ((SimpleAttack<D4CEntity>)new SimpleAttack<>(20, 7, 12, 0.75F, 4.5F, 14, 1.5F, 0.25F, -0.1F).noLoopPrevention())
      .withFollowup(LIGHT_FOLLOWUP)
      .withCrouchingVariant(ITEM_PLACE)
      .withImpactSound(JSoundRegistry.IMPACT_9)
      .withHitAnimation(CommonHitPropertyComponent.HitAnimation.HIGH)
      .withInfo(Component.literal("Chop"), Component.literal("Fast combo starter."));
   public static final MainBarrageAttack<D4CEntity> BARRAGE = (MainBarrageAttack<D4CEntity>)((MainBarrageAttack<D4CEntity>)((MainBarrageAttack<D4CEntity>)new MainBarrageAttack<>(
               240, 0, 40, 0.75F, 0.8F, 30, 2.0F, 0.25F, 0.0F, 3, Blocks.DEEPSLATE.defaultDestroyTime()
            )
            .withSound(JSoundRegistry.D4C_BARRAGE))
         .withImpactSound(JSoundRegistry.IMPACT_2))
      .withInfo(Component.literal("Barrage"), Component.literal("Fast, reliable combo starter/extender, high stun."));
   public static final DimensionalHopMove<D4CEntity> DIM_HOP = (DimensionalHopMove<D4CEntity>)((DimensionalHopMove<D4CEntity>)new DimensionalHopMove<>(
            1200, 40, 60, 1.0F, 0.0F, 0, 1.75F, 0.0F, 0.0F, 300
         )
         .withSound(JSoundRegistry.D4C_DIMHOP))
      .withInfo(Component.literal("Dimensional Hop"), Component.literal("Travels to the Alternate Universe at your current exact coordinates."));
   public static final GiveGunMove GIVE_GUN = new GiveGunMove(280, 10, 14, 0.75F)
      .withSound(JSoundRegistry.D4C_THROW)
      .withInfo(Component.literal("Summon Gun"), Component.literal("Gives the user a temporary Revolver."));
   public static final SimpleAttack<D4CEntity> GRAB_HIT_FINAL = (SimpleAttack<D4CEntity>)((SimpleAttack<D4CEntity>)((SimpleAttack<D4CEntity>)((SimpleAttack<D4CEntity>)new SimpleAttack<>(
                  0, 26, 34, 0.75F, 4.0F, 9, 2.0F, 1.2F, 0.0F
               )
               .withImpactSound(JSoundRegistry.IMPACT_1))
            .withHitSpark(JParticleType.HIT_SPARK_2))
         .withLaunch())
      .withInfo(Component.literal("Grab (Final Hit)"), Component.empty());
   public static final SimpleMultiHitAttack<D4CEntity> GRAB_HIT = ((SimpleMultiHitAttack<D4CEntity>)new SimpleMultiHitAttack<>(
            0, 34, 0.75F, 4.0F, 10, 2.0F, 0.0F, 0.0F, IntSet.of(11, 17, 26)
         )
         .withImpactSound(JSoundRegistry.IMPACT_1))
      .withAction(PlaySoundAction.playSound(JSoundRegistry.REVOLVER_FIRE))
      .withStunType(StunType.UNBURSTABLE)
      .withFinisher(17, GRAB_HIT_FINAL)
      .withInfo(Component.literal("Grab (Hit)"), Component.empty());
   public static final D4CGrabAttack GRAB = new D4CGrabAttack(280, 12, 21, 0.75F, 0.0F, 40, 1.5F, 0.0F, 0.0F, GRAB_HIT, 25, 1.0)
      .withCrouchingVariant(GIVE_GUN)
      .withSound(JSoundRegistry.D4C_THROW)
      .withInfo(Component.literal("Grab"), Component.literal("Unblockable, combo finisher."));
   public static final D4CCounterAttack COUNTER = new D4CCounterAttack(300, 5, 35, 0.75F)
      .withInfo(Component.literal("Counter"), Component.literal("0.25s startup, 1.5s duration, high damage, knocks back when hit."));
   public static final CloneSpawnMove<D4CEntity> CLONE_SPAWN = (CloneSpawnMove<D4CEntity>)((CloneSpawnMove<D4CEntity>)new CloneSpawnMove<>(300, 40, 50, 1.0F)
         .withSound(JSoundRegistry.D4C_DIMHOP))
      .withInfo(
         Component.literal("Dimensional Clone"),
         Component.literal(
            "summons an unlimited number of servants, crouch and interact to give/take items, press a special button to change their weapon\nServant types:\nDEFAULT - Iron Sword\nSPECIAL 1 - Wooden Axe\nSPECIAL 2 - Bow\nSPECIAL 3 - None"
         )
      );
   public static final FlagMove<D4CEntity> FLAG = (FlagMove<D4CEntity>)((FlagMove<D4CEntity>)new FlagMove<>(200, 10, 60, 0.0F).withSound(JSoundRegistry.D4C_UTILITY))
      .withInfo(Component.literal("Dimensional Phase"), Component.literal("Hides in a flag in an un-stunnable, floating state."));
   public static final TossMove<D4CEntity> TOSS = (TossMove<D4CEntity>)new TossMove<>(0, 1, 1, 0.75F, 0.13F).withAnim(D4CEntity.State.ITEM_TOSS);
   public static final TossChargeMove<D4CEntity> TOSS_CHARGE = new TossChargeMove<D4CEntity>(70, 21, 40, 1.0F, 10).withFollowup(TOSS);

   public D4CEntity(Level worldIn) {
      super((StandType)JStandTypeRegistry.D4C.get(), worldIn);
      this.auraColors = new Vector3f[]{
         new Vector3f(0.9F, 0.5F, 0.7F), new Vector3f(0.5F, 0.8F, 0.9F), new Vector3f(0.4F, 0.4F, 1.0F), new Vector3f(1.0F, 0.5F, 0.2F)
      };
   }

   private static void registerMoves(MoveMap<D4CEntity, D4CEntity.State> moves) {
      moves.registerImmediate(MoveClass.LIGHT, LIGHT, D4CEntity.State.LIGHT);
      moves.registerImmediate(MoveClass.HEAVY, CHOP, D4CEntity.State.MEDIUM);
      moves.register(MoveClass.BARRAGE, BARRAGE, D4CEntity.State.BARRAGE);
      moves.register(MoveClass.SPECIAL1, CLONE_SPAWN, D4CEntity.State.DIM_HOP);
      moves.register(MoveClass.SPECIAL2, GRAB, D4CEntity.State.THROW).withCrouchingVariant(D4CEntity.State.GIVE_GUN);
      moves.register(MoveClass.SPECIAL3, COUNTER, D4CEntity.State.COUNTER);
      moves.register(MoveClass.ULTIMATE, DIM_HOP, D4CEntity.State.DIM_HOP);
      moves.register(MoveClass.UTILITY, FLAG, D4CEntity.State.FLAG);
      moves.register(MoveClass.TOSS, TOSS_CHARGE, D4CEntity.State.ITEM_TOSS_CHARGE).withFollowup(D4CEntity.State.ITEM_TOSS);
   }

   public void equipRevolver() {
      this.setItemSlot(EquipmentSlot.MAINHAND, ((Item)JItemRegistry.FV_REVOLVER.get()).getDefaultInstance());
   }

   @Override
   public void queueMove(@Nullable MoveInputType type) {
      AbstractMove<?, ? super D4CEntity> move = this.getCurrentMove();
      if (move == null || move.getMoveClass() != MoveClass.HEAVY || type != MoveInputType.HEAVY) {
         super.queueMove(type);
      }
   }

   @Override
   public boolean initMove(MoveClass moveClass) {
      switch (moveClass) {
         case ULTIMATE:
            if (this.getCurrentMove() instanceof DimensionalHopMove) {
               this.setMoveStun(0);
               this.setCurrentMove(null);
            }
            break;
         case LIGHT:
            if (this.tryFollowUp(moveClass, MoveClass.LIGHT)) {
               return true;
            }
      }

      return super.initMove(moveClass);
   }

   @NonNull
   protected AABB makeBoundingBox() {
      if (this.getState() == D4CEntity.State.FLAG) {
         double x = this.getX();
         double y = this.getY();
         double z = this.getZ();
         return new AABB(x + 0.5, y + 0.5, z + 0.5, x - 0.5, y, z - 0.5);
      } else {
         return super.makeBoundingBox();
      }
   }

   @NonNull
   public D4CEntity getThis() {
      return this;
   }

   protected D4CEntity.State[] getStateValues() {
      return D4CEntity.State.values();
   }

   public D4CEntity.State getBlockState() {
      return D4CEntity.State.BLOCK;
   }

   public static enum State implements StandAnimationState<D4CEntity> {
      IDLE(AzCommand.create("base_controller", "animation.d4c.idle", AzPlayBehaviors.LOOP)),
      BLOCK(AzCommand.create("base_controller", "animation.d4c.block", AzPlayBehaviors.LOOP)),
      LIGHT(Attacks.createAnimationCommand("base_controller", "animation.d4c.light", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      LIGHT_FOLLOWUP(Attacks.createAnimationCommand("base_controller", "animation.d4c.light_followup", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      MEDIUM(Attacks.createAnimationCommand("base_controller", "animation.d4c.medium", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      MEDIUM_FOLLOWUP(Attacks.createAnimationCommand("base_controller", "animation.d4c.medium_followup", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      HEAVY(Attacks.createAnimationCommand("base_controller", "animation.d4c.heavy", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      BARRAGE(Attacks.createAnimationCommand("base_controller", "animation.d4c.barrage", AzPlayBehaviors.LOOP)),
      DIM_HOP(Attacks.createAnimationCommand("base_controller", "animation.d4c.dimhop", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      THROW(Attacks.createAnimationCommand("base_controller", "animation.d4c.throw", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      THROW_HIT(Attacks.createAnimationCommand("base_controller", "animation.d4c.throwhit", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      COUNTER(Attacks.createAnimationCommand("base_controller", "animation.d4c.counter", AzPlayBehaviors.LOOP)),
      COUNTER_MISS(Attacks.createAnimationCommand("base_controller", "animation.d4c.counter_miss", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      GIVE_GUN(Attacks.createAnimationCommand("base_controller", "animation.d4c.givegun", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      FLAG(Attacks.createAnimationCommand("base_controller", "animation.d4c.flag", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      ITEM_PLACE(Attacks.createAnimationCommand("base_controller", "animation.d4c.itemplace", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      ITEM_TOSS_CHARGE(Attacks.createAnimationCommand("base_controller", "itemthrow_charge", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      ITEM_TOSS(Attacks.createAnimationCommand("base_controller", "itemthrow", AzPlayBehaviors.PLAY_ONCE));

      private final AzCommand animator;

      private State(AzCommand animator) {
         this.animator = animator;
      }

      public void playAnimation(D4CEntity attacker) {
         this.animator.sendForEntity(attacker);
      }
   }
}
