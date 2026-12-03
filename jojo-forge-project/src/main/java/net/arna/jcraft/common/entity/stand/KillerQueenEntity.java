package net.arna.jcraft.common.entity.stand;

import java.util.function.Supplier;
import lombok.NonNull;
import mod.azure.azurelib.animation.dispatch.command.AzCommand;
import mod.azure.azurelib.animation.play_behavior.AzPlayBehaviors;
import net.arna.jcraft.api.Attacks;
import net.arna.jcraft.api.attack.MoveMap;
import net.arna.jcraft.api.attack.MoveSet;
import net.arna.jcraft.api.attack.MoveSetManager;
import net.arna.jcraft.api.attack.enums.MoveClass;
import net.arna.jcraft.api.pose.modifier.IPoseModifier;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.api.registry.JStandTypeRegistry;
import net.arna.jcraft.api.stand.StandData;
import net.arna.jcraft.api.stand.StandInfo;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.api.stand.SummonData;
import net.arna.jcraft.common.attack.moves.killerqueen.CoinTossMove;
import net.arna.jcraft.common.attack.moves.killerqueen.KQGrabAttack;
import net.arna.jcraft.common.attack.moves.killerqueen.KQGrabHitAttack;
import net.arna.jcraft.common.attack.moves.killerqueen.KQTossMove;
import net.arna.jcraft.common.attack.moves.killerqueen.SheerHeartAttackAttack;
import net.arna.jcraft.common.attack.moves.shared.SimpleAttack;
import net.arna.jcraft.common.attack.moves.shared.TossChargeMove;
import net.arna.jcraft.common.util.JParticleType;
import net.arna.jcraft.common.util.StandAnimationState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import org.joml.Vector3f;

public final class KillerQueenEntity extends AbstractKillerQueenEntity<KillerQueenEntity, KillerQueenEntity.State> {
   public static final MoveSet<KillerQueenEntity, KillerQueenEntity.State> MOVE_SET = MoveSetManager.create(
      JStandTypeRegistry.KILLER_QUEEN, KillerQueenEntity::registerMoves, KillerQueenEntity.class, KillerQueenEntity.State.class
   );
   public static final StandData DATA = StandData.builder()
      .idleRotation(-30.0F)
      .info(
         StandInfo.builder()
            .name(Component.translatable("entity.jcraft.killerqueen"))
            .proCount(4)
            .conCount(3)
            .freeSpace(
               Component.literal(
                  "BNBs:\n    -Standard bomb plant confirm and SHA setup\n    Light~Light>Barrage>Bomb plant>Detonate(>Sheer Heart Attack)\n\n    -Confirm while bomb plant is on cd\n    Light~Light>Barrage>Heavy(>Sheer Heart Attack)"
               )
            )
            .skinName(Component.literal("Gunpowder"))
            .skinName(Component.literal("Deadly"))
            .skinName(Component.literal("1999"))
            .build()
      )
      .summonData(SummonData.of(JSoundRegistry.KQ_SUMMON))
      .build();
   public static final Supplier<IPoseModifier> POSE = AbstractKillerQueenEntity.POSE;
   public static final SimpleAttack<KillerQueenEntity> HEAVY = (SimpleAttack<KillerQueenEntity>)((SimpleAttack<KillerQueenEntity>)((SimpleAttack<KillerQueenEntity>)((SimpleAttack<KillerQueenEntity>)((SimpleAttack<KillerQueenEntity>)((SimpleAttack<KillerQueenEntity>)((SimpleAttack<KillerQueenEntity>)new SimpleAttack<>(
                           0, 16, 24, 0.75F, 9.0F, 10, 2.0F, 1.75F, 0.0F
                        )
                        .withHitSpark(JParticleType.HIT_SPARK_3))
                     .withSound(JSoundRegistry.KQ_UPPERCUT))
                  .withSound(JSoundRegistry.KQ_HEAVY))
               .withImpactSound(JSoundRegistry.IMPACT_4))
            .withHyperArmor())
         .withLaunch())
      .withInfo(Component.literal("Haymaker"), Component.literal("slow, uninterruptible launcher"));
   public static final SheerHeartAttackAttack<KillerQueenEntity> SHEER_HEART_ATTACK = (SheerHeartAttackAttack<KillerQueenEntity>)new SheerHeartAttackAttack<>(
         1000, 16, 20, 1.0F
      )
      .withInfo(
         Component.literal("Sheer Heart Attack"),
         Component.literal("creates an automatic, heat-seeking sub-stand that explodes on contact, reflects 25% damage back to owner")
      );
   public static final KQGrabHitAttack<KillerQueenEntity> GRAB_HIT = (KQGrabHitAttack<KillerQueenEntity>)new KQGrabHitAttack<>(0, 13, 20, 1.0F, 8)
      .withInfo(Component.literal("Grab (hit)"), Component.empty());
   public static final KQGrabAttack GRAB = new KQGrabAttack(300, 12, 20, 0.75F, 0.0F, 20, 1.75F, 0.1F, 0.0F, GRAB_HIT)
      .withInfo(Component.literal("Grab"), Component.literal("grabs opponent by the face, then detonates them, launching them upwards"));
   public static final CoinTossMove<KillerQueenEntity> COIN_TOSS = (CoinTossMove<KillerQueenEntity>)new CoinTossMove<>(240)
      .withInfo(Component.literal("Coin Toss"), Component.literal("Instantly tosses a coin in an arch that becomes your primary bomb."));
   public static final KQTossMove<KillerQueenEntity> TOSS = (KQTossMove<KillerQueenEntity>)new KQTossMove<>(0, 1, 1, 0.75F)
      .withAnim(KillerQueenEntity.State.ITEM_TOSS);
   public static final TossChargeMove<KillerQueenEntity> TOSS_CHARGE = new TossChargeMove<KillerQueenEntity>(70, 61, 60, 1.0F, 10).withFollowup(TOSS);
   public static final SimpleAttack<AbstractKillerQueenEntity<?, ?>> LOW = AbstractKillerQueenEntity.LOW.copy().withAnim(KQBTDEntity.State.LOW);
   public static final SimpleAttack<AbstractKillerQueenEntity<?, ?>> LIGHT_FOLLOWUP = AbstractKillerQueenEntity.LIGHT_FOLLOWUP
      .copy()
      .withAnim(KQBTDEntity.State.LIGHT_FOLLOWUP)
      .withFollowup(LOW);
   public static final SimpleAttack<AbstractKillerQueenEntity<?, ?>> LIGHT = AbstractKillerQueenEntity.LIGHT.copy().withFollowup(LIGHT_FOLLOWUP);

   public KillerQueenEntity(Level worldIn) {
      super((StandType)JStandTypeRegistry.KILLER_QUEEN.get(), worldIn);
      this.auraColors = new Vector3f[]{
         new Vector3f(0.9F, 0.7F, 0.8F), new Vector3f(1.0F, 1.0F, 1.0F), new Vector3f(0.5F, 0.2F, 0.6F), new Vector3f(0.4F, 0.7F, 1.0F)
      };
   }

   private static void registerMoves(MoveMap<KillerQueenEntity, KillerQueenEntity.State> moves) {
      moves.register(MoveClass.BARRAGE, BARRAGE, KillerQueenEntity.State.BARRAGE);
      moves.register(MoveClass.UTILITY, EXPLOSIVE_DASH);
      moves.registerImmediate(MoveClass.LIGHT, LIGHT, KillerQueenEntity.State.LIGHT);
      moves.register(MoveClass.HEAVY, HEAVY, KillerQueenEntity.State.HEAVY);
      moves.register(MoveClass.SPECIAL1, BOMB_PLANT, KillerQueenEntity.State.BOMB_PLANT);
      moves.register(MoveClass.SPECIAL2, GRAB, KillerQueenEntity.State.GRAB);
      moves.register(MoveClass.SPECIAL3, COIN_TOSS);
      moves.register(MoveClass.ULTIMATE, SHEER_HEART_ATTACK, KillerQueenEntity.State.SHA);
      moves.register(MoveClass.TOSS, TOSS_CHARGE, KillerQueenEntity.State.ITEM_TOSS_CHARGE).withFollowup(KillerQueenEntity.State.ITEM_TOSS);
   }

   @Override
   public boolean initMove(MoveClass moveClass) {
      if (moveClass == MoveClass.SPECIAL1 && this.coin != null) {
         this.coin.discard();
      }

      return super.initMove(moveClass);
   }

   @NonNull
   public KillerQueenEntity getThis() {
      return this;
   }

   protected KillerQueenEntity.State[] getStateValues() {
      return KillerQueenEntity.State.values();
   }

   public KillerQueenEntity.State getBlockState() {
      return KillerQueenEntity.State.BLOCK;
   }

   protected KillerQueenEntity.State getDetonateState() {
      return KillerQueenEntity.State.DETONATE;
   }

   public static enum State implements StandAnimationState<KillerQueenEntity> {
      IDLE(AzCommand.create("base_controller", "animation.killerqueen.idle", AzPlayBehaviors.LOOP)),
      LIGHT(Attacks.createAnimationCommand("base_controller", "animation.killerqueen.light", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      BLOCK(AzCommand.create("base_controller", "animation.killerqueen.block", AzPlayBehaviors.LOOP)),
      HEAVY(Attacks.createAnimationCommand("base_controller", "animation.killerqueen.heavy", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      BARRAGE(Attacks.createAnimationCommand("base_controller", "animation.killerqueen.barrage", AzPlayBehaviors.LOOP)),
      DETONATE(Attacks.createAnimationCommand("base_controller", "animation.killerqueen.detonate", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      BOMB_PLANT(Attacks.createAnimationCommand("base_controller", "animation.killerqueen.bombplant", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      SHA(Attacks.createAnimationCommand("base_controller", "animation.killerqueen.sha", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      LIGHT_FOLLOWUP(Attacks.createAnimationCommand("base_controller", "animation.killerqueen.light_followup", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      LOW(Attacks.createAnimationCommand("base_controller", "animation.killerqueen.low", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      GRAB(Attacks.createAnimationCommand("base_controller", "animation.killerqueen.grab", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      GRAB_HIT(Attacks.createAnimationCommand("base_controller", "animation.killerqueen.grab_hit", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      ITEM_TOSS_CHARGE(Attacks.createAnimationCommand("base_controller", "itemthrow_charge", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      ITEM_TOSS(Attacks.createAnimationCommand("base_controller", "itemthrow", AzPlayBehaviors.PLAY_ONCE));

      private final AzCommand animator;

      private State(AzCommand animator) {
         this.animator = animator;
      }

      public void playAnimation(KillerQueenEntity attacker) {
         this.animator.sendForEntity(attacker);
      }
   }
}
