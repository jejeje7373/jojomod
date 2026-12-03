package net.arna.jcraft.common.entity.stand;

import it.unimi.dsi.fastutil.ints.IntSet;
import java.util.function.Supplier;
import lombok.NonNull;
import mod.azure.azurelib.animation.dispatch.command.AzCommand;
import mod.azure.azurelib.animation.play_behavior.AzPlayBehaviors;
import mod.azure.azurelib.util.client.RenderUtils;
import net.arna.jcraft.api.Attacks;
import net.arna.jcraft.api.attack.MoveMap;
import net.arna.jcraft.api.attack.MoveSet;
import net.arna.jcraft.api.attack.MoveSetManager;
import net.arna.jcraft.api.attack.StateContainer;
import net.arna.jcraft.api.attack.enums.BlockableType;
import net.arna.jcraft.api.attack.enums.MoveClass;
import net.arna.jcraft.api.attack.enums.StunType;
import net.arna.jcraft.api.registry.JMarkerExtractorRegistry;
import net.arna.jcraft.api.registry.JMarkerInjectorRegistry;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.api.registry.JStandTypeRegistry;
import net.arna.jcraft.api.stand.StandData;
import net.arna.jcraft.api.stand.StandInfo;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.api.stand.SummonData;
import net.arna.jcraft.common.attack.moves.killerqueen.KQTossMove;
import net.arna.jcraft.common.attack.moves.killerqueen.bitesthedust.BTDDetonateAttack;
import net.arna.jcraft.common.attack.moves.killerqueen.bitesthedust.BTDGrabHitAttack;
import net.arna.jcraft.common.attack.moves.killerqueen.bitesthedust.BTDPlantAttack;
import net.arna.jcraft.common.attack.moves.killerqueen.bitesthedust.BubbleAttack;
import net.arna.jcraft.common.attack.moves.killerqueen.bitesthedust.BubbleCounterAttack;
import net.arna.jcraft.common.attack.moves.killerqueen.bitesthedust.ElbowAttack;
import net.arna.jcraft.common.attack.moves.shared.GrabAttack;
import net.arna.jcraft.common.attack.moves.shared.SimpleAttack;
import net.arna.jcraft.common.attack.moves.shared.TossChargeMove;
import net.arna.jcraft.common.util.CooldownType;
import net.arna.jcraft.common.util.JParticleType;
import net.arna.jcraft.common.util.StandAnimationState;
import net.arna.jcraft.common.util.TriConsumer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import org.joml.Vector3f;

public final class KQBTDEntity extends AbstractKillerQueenEntity<KQBTDEntity, KQBTDEntity.State> {
   public static final MoveSet MOVE_SET = MoveSetManager.create(
      JStandTypeRegistry.KILLER_QUEEN_BITES_THE_DUST, KQBTDEntity::registerMoves, KQBTDEntity.class, KQBTDEntity.State.class
   );
   public static final StandData DATA = StandData.builder()
      .idleRotation(-30.0F)
      .evolution(true)
      .info(
         StandInfo.builder()
            .name(Component.translatable("entity.jcraft.kqbtd"))
            .proCount(4)
            .conCount(2)
            .freeSpace(
               Component.literal(
                  "BNBs:\n-the kitty cat\nLight~Low>Barrage>Bomb Plant/Bites the Dust Plant\n\n-the ol razzle dazzle\n(Already bomb planted) Light~Low>Barrage>Light>Elbow>Detonate"
               )
            )
            .skinName(Component.literal("Veiled"))
            .skinName(Component.literal("Back from the Dead"))
            .skinName(Component.literal("Garf"))
            .build()
      )
      .summonData(SummonData.of(JSoundRegistry.KQBTD_SUMMON))
      .build();
   public static final Supplier POSE = AbstractKillerQueenEntity.POSE;
   public static final ElbowAttack ELBOW = (ElbowAttack)((ElbowAttack)((ElbowAttack)((ElbowAttack)((ElbowAttack)new ElbowAttack(
                     0, 5, 9, 0.75F, 7.5F, 10, 1.0F, 1.1F, 0.0F
                  )
                  .withSound(JSoundRegistry.KQBTD_ELBOW))
               .withImpactSound(JSoundRegistry.IMPACT_4))
            .withHitSpark(JParticleType.HIT_SPARK_2))
         .withBlockStun(3))
      .withInfo(Component.literal("Elbow"), Component.literal("fast, short-range knockback, very low blockstun"));
   public static final BubbleCounterAttack BUBBLE_COUNTER = (BubbleCounterAttack)new BubbleCounterAttack(480, 5, 20, 1.0F)
      .withInfo(Component.literal("Stray Cat Counter"), Component.literal("0.25s windup counter, turns opponent into your primary bomb"));
   public static final BubbleAttack BUBBLE = (BubbleAttack)((BubbleAttack)((BubbleAttack)new BubbleAttack(120, 15, 18, 0.75F)
            .withCrouchingVariant(BUBBLE_COUNTER))
         .withSound(JSoundRegistry.KQBTD_BUBBLE))
      .withInfo(Component.literal("Stray Cat Bubble"), Component.literal("launches an explosive bubble guided by your view rotation"));
   public static final BTDDetonateAttack BTD_DETONATE = (BTDDetonateAttack)((BTDDetonateAttack)new BTDDetonateAttack(20, 5, 6, 0.75F, 200)
         .withSound(JSoundRegistry.KQ_DETONATE))
      .withInfo(Component.literal("Detonate"), Component.empty());
   public static final BTDPlantAttack BTD_PLANT = (BTDPlantAttack)((BTDPlantAttack)((BTDPlantAttack)new BTDPlantAttack(
               800,
               14,
               24,
               1.0F,
               10,
               1.5F,
               0.0F,
               BTDPlantAttack.ENTITY_STUFF_TO_SAVE,
               (TriConsumer)JMarkerExtractorRegistry.ALL.get(),
               (TriConsumer)JMarkerInjectorRegistry.ALL.get()
            )
            .withBlockableType(BlockableType.NON_BLOCKABLE_EFFECTS_ONLY))
         .withBlockStun(8))
      .withInfo(
         Component.literal("Bites the Dust Plant"),
         Component.literal("press the same button to detonate, sending the affected enemy back to their previous location")
      );
   public static final BTDGrabHitAttack GRAB_HIT = (BTDGrabHitAttack)((BTDGrabHitAttack)((BTDGrabHitAttack)new BTDGrabHitAttack(
               0, 42, 0.75F, 3.0F, 15, 2.0F, 0.0F, 0.5F, IntSet.of(8, 22, 32)
            )
            .withImpactSound(JSoundRegistry.IMPACT_1))
         .withStunType(StunType.UNBURSTABLE))
      .withInfo(Component.literal("Takedown (hit)"), Component.empty());
   public static final GrabAttack GRAB = (GrabAttack)new GrabAttack(
         220, 12, 28, 0.75F, 0.0F, 20, 1.75F, 0.1F, 0.0F, GRAB_HIT, StateContainer.of(KQBTDEntity.State.GRAB_HIT), 31, 1.0
      )
      .withInfo(Component.literal("Takedown"), Component.literal("high damage grab"));
   public static final KQTossMove TOSS = (KQTossMove)new KQTossMove(0, 1, 1, 0.75F).withAnim(KQBTDEntity.State.ITEM_TOSS);
   public static final TossChargeMove TOSS_CHARGE = (TossChargeMove)new TossChargeMove(70, 61, 60, 1.0F, 10).withFollowup(TOSS);
   public static final SimpleAttack LOW = (SimpleAttack)AbstractKillerQueenEntity.LOW.copy().withAnim(KQBTDEntity.State.LOW);
   public static final SimpleAttack LIGHT_FOLLOWUP = (SimpleAttack)((SimpleAttack)AbstractKillerQueenEntity.LIGHT_FOLLOWUP
         .copy()
         .withAnim(KQBTDEntity.State.LIGHT_FOLLOWUP))
      .withFollowup(LOW);
   public static final SimpleAttack LIGHT = (SimpleAttack)AbstractKillerQueenEntity.LIGHT.copy().withFollowup(LIGHT_FOLLOWUP);

   public KQBTDEntity(Level worldIn) {
      super((StandType)JStandTypeRegistry.KILLER_QUEEN_BITES_THE_DUST.get(), worldIn);
      this.auraColors = new Vector3f[]{
         new Vector3f(0.9F, 0.7F, 0.8F), new Vector3f(0.3F, 1.0F, 0.5F), new Vector3f(0.8F, 0.2F, 0.2F), new Vector3f(0.8F, 0.6F, 0.2F)
      };
   }

   public Vector3f getAuraColor() {
      int skin = this.getSkin();
      float deltaTick = (float)RenderUtils.getCurrentTick() * 50.0F % 2.0F;

      return switch (skin) {
         case 1 -> new Vector3f(this.auraColors[skin]).mul(1.0F, deltaTick, 1.0F);
         case 2 -> new Vector3f(this.auraColors[skin]).mul(deltaTick, 1.0F, 1.0F);
         case 3 -> new Vector3f(this.auraColors[skin]).mul(1.0F, deltaTick, deltaTick);
         default -> new Vector3f(this.auraColors[skin]).mul(deltaTick * 0.5F, deltaTick, 1.0F);
      };
   }

   private static void registerMoves(MoveMap moves) {
      moves.register(MoveClass.BARRAGE, BARRAGE, KQBTDEntity.State.BARRAGE);
      moves.register(MoveClass.UTILITY, EXPLOSIVE_DASH);
      moves.registerImmediate(MoveClass.LIGHT, LIGHT, KQBTDEntity.State.LIGHT);
      moves.register(MoveClass.HEAVY, ELBOW, KQBTDEntity.State.HEAVY);
      moves.register(MoveClass.SPECIAL1, BOMB_PLANT, KQBTDEntity.State.BOMB_PLANT);
      moves.register(MoveClass.SPECIAL2, BUBBLE, KQBTDEntity.State.BUBBLE).withCrouchingVariant(KQBTDEntity.State.BUBBLE_COUNTER);
      moves.register(MoveClass.SPECIAL3, GRAB, KQBTDEntity.State.GRAB);
      moves.register(MoveClass.ULTIMATE, BTD_PLANT, KQBTDEntity.State.BTD_PLANT);
      moves.register(MoveClass.TOSS, TOSS_CHARGE, KQBTDEntity.State.ITEM_TOSS_CHARGE).withFollowup(KQBTDEntity.State.ITEM_TOSS);
   }

   public boolean initMove(MoveClass moveClass) {
      if (moveClass == MoveClass.ULTIMATE) {
         BTDPlantAttack btdPlantAttack = (BTDPlantAttack)this.getMove(BTDPlantAttack.class);
         return btdPlantAttack != null && btdPlantAttack.getEntityMarker() != null
            ? this.handleMove(BTD_DETONATE, CooldownType.ULTIMATE, KQBTDEntity.State.DETONATE)
            : this.handleMove(MoveClass.ULTIMATE);
      } else {
         return super.initMove(moveClass);
      }
   }

   @NonNull
   public KQBTDEntity getThis() {
      return this;
   }

   protected KQBTDEntity.State[] getStateValues() {
      return KQBTDEntity.State.values();
   }

   public KQBTDEntity.State getBlockState() {
      return KQBTDEntity.State.BLOCK;
   }

   protected KQBTDEntity.State getDetonateState() {
      return KQBTDEntity.State.DETONATE;
   }

   public static enum State implements StandAnimationState<KQBTDEntity> {
      IDLE(AzCommand.create("base_controller", "animation.kqbtd.idle", AzPlayBehaviors.LOOP)),
      LIGHT(Attacks.createAnimationCommand("base_controller", "animation.kqbtd.light", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      BLOCK(AzCommand.create("base_controller", "animation.kqbtd.block", AzPlayBehaviors.LOOP)),
      HEAVY(Attacks.createAnimationCommand("base_controller", "animation.kqbtd.heavy", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      BARRAGE(Attacks.createAnimationCommand("base_controller", "animation.kqbtd.barrage", AzPlayBehaviors.LOOP)),
      DETONATE(Attacks.createAnimationCommand("base_controller", "animation.kqbtd.detonate", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      BOMB_PLANT(Attacks.createAnimationCommand("base_controller", "animation.kqbtd.bombplant", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      BUBBLE(Attacks.createAnimationCommand("base_controller", "animation.kqbtd.bubble", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      LIGHT_FOLLOWUP(Attacks.createAnimationCommand("base_controller", "animation.kqbtd.light_followup", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      LOW(Attacks.createAnimationCommand("base_controller", "animation.kqbtd.low", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      BUBBLE_COUNTER(Attacks.createAnimationCommand("base_controller", "animation.kqbtd.bubblecounter", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      COUNTER_MISS(Attacks.createAnimationCommand("base_controller", "animation.kqbtd.counter_miss", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      BTD_PLANT(Attacks.createAnimationCommand("base_controller", "animation.kqbtd.btdplant", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      GRAB(Attacks.createAnimationCommand("base_controller", "animation.kqbtd.grab", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      GRAB_HIT(Attacks.createAnimationCommand("base_controller", "animation.kqbtd.grab_hit", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      ITEM_TOSS_CHARGE(Attacks.createAnimationCommand("base_controller", "itemthrow_charge", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      ITEM_TOSS(Attacks.createAnimationCommand("base_controller", "itemthrow", AzPlayBehaviors.PLAY_ONCE));

      private final AzCommand animator;

      private State(AzCommand animator) {
         this.animator = animator;
      }

      public void playAnimation(KQBTDEntity attacker) {
         this.animator.sendForEntity(attacker);
      }
   }
}
