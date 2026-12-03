package net.arna.jcraft.common.entity.stand;

import lombok.NonNull;
import mod.azure.azurelib.animation.dispatch.command.AzCommand;
import mod.azure.azurelib.animation.play_behavior.AzPlayBehaviors;
import net.arna.jcraft.api.Attacks;
import net.arna.jcraft.api.attack.MoveMap;
import net.arna.jcraft.api.attack.MoveSet;
import net.arna.jcraft.api.attack.MoveSetManager;
import net.arna.jcraft.api.attack.enums.MoveClass;
import net.arna.jcraft.api.attack.enums.MoveInputType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.registry.JMarkerExtractorRegistry;
import net.arna.jcraft.api.registry.JMarkerInjectorRegistry;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.api.registry.JStandTypeRegistry;
import net.arna.jcraft.api.spec.JSpec;
import net.arna.jcraft.api.stand.StandData;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.api.stand.StandInfo;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.api.stand.SummonData;
import net.arna.jcraft.common.attack.moves.mandom.CountdownMove;
import net.arna.jcraft.common.attack.moves.mandom.RewindMove;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.common.util.StandAnimationState;
import net.arna.jcraft.common.util.TriConsumer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.joml.Vector3f;

public class MandomEntity extends StandEntity<MandomEntity, MandomEntity.State> {
   public static final MoveSet<MandomEntity, MandomEntity.State> MOVE_SET = MoveSetManager.create(
      JStandTypeRegistry.MANDOM, MandomEntity::registerMoves, MandomEntity.class, MandomEntity.State.class
   );
   public static final StandData DATA = StandData.builder()
      .idleDistance(0.0F)
      .idleRotation(0.0F)
      .blockDistance(0.0F)
      .info(
         StandInfo.builder()
            .freeSpace(Component.literal("Mandom is a non-combat stand. its purpose\nis to trap and reset things\nthat happen or maybe what will happen"))
            .name(Component.translatable("entity.jcraft.mandom"))
            .proCount(2)
            .conCount(4)
            .skinName(Component.literal("Phase-Shift"))
            .skinName(Component.literal("Aperture"))
            .skinName(Component.literal("Abstract"))
            .build()
      )
      .summonData(SummonData.builder().sound(JSoundRegistry.MANDOM_SUMMON).build())
      .build();
   public static final CountdownMove<MandomEntity> COUNTDOWN = (CountdownMove<MandomEntity>)((CountdownMove<MandomEntity>)new CountdownMove<>(
            6,
            10,
            120,
            0.0F,
            64,
            600,
            CountdownMove.ENTITY_STUFF_TO_SAVE,
            (TriConsumer<ResourceLocation, Entity, CompoundTag>)JMarkerExtractorRegistry.ALL.get(),
            (TriConsumer<ResourceLocation, Entity, CompoundTag>)JMarkerInjectorRegistry.ALL.get()
         )
         .withSound(JSoundRegistry.MANDOM_COUNTDOWN))
      .withInfo(
         Component.literal("Countdown"),
         Component.literal("Saves position data of all entities in a 64 block radius for 30 seconds. Must be active to use Rewind.")
      );
   public static final RewindMove<MandomEntity> REWIND = (RewindMove<MandomEntity>)((RewindMove<MandomEntity>)new RewindMove<>(6, 5, 10, 0.0F, 200)
         .withSound(JSoundRegistry.MANDOM_REWIND))
      .withInfo(Component.literal("Rewind"), Component.literal("Returns all entities to their saved positions. Requires Countdown to be active."));

   public MandomEntity(Level worldIn) {
      super((StandType)JStandTypeRegistry.MANDOM.get(), worldIn);
      this.auraColors = new Vector3f[]{
         new Vector3f(1.0F, 0.2F, 0.6F), new Vector3f(0.6F, 0.2F, 1.0F), new Vector3f(0.7F, 0.7F, 0.7F), new Vector3f(1.0F, 1.0F, 0.2F)
      };
   }

   private static void registerMoves(MoveMap<MandomEntity, MandomEntity.State> moves) {
      moves.register(MoveClass.ULTIMATE, REWIND, MandomEntity.State.REWIND);
      moves.register(MoveClass.UTILITY, COUNTDOWN, MandomEntity.State.COUNTDOWN);
   }

   @Override
   public boolean canAttack() {
      if (this.wantToBlock) {
         this.wantToBlock = false;
      }

      return super.canAttack();
   }

   @Override
   public void tryBlock() {
   }

   @Override
   public void onUserMoveInput(AbstractMove<?, ? super MandomEntity> currentMove, MoveInputType type, boolean pressed, boolean moveInitiated) {
      if (pressed) {
         MoveClass moveClass = type.getMoveClass();
         if (moveClass != null) {
            if (moveClass == MoveClass.ULTIMATE) {
               CountdownMove countdownMove = this.getMove(CountdownMove.class);
               if (countdownMove == null || !countdownMove.isCountdownActive()) {
                  return;
               }
            }

            if (moveClass != MoveClass.ULTIMATE && moveClass != MoveClass.UTILITY) {
               if (this.hasUser() && this.getUser() instanceof Player player) {
                  JSpec<?, ?> spec = JUtils.getSpec(player);
                  if (spec != null && spec.canAttack() && !spec.initMove(moveClass) && spec.moveStun > 0 && spec.moveStun < 11) {
                     spec.queuedMove = type;
                  }
               }
            } else {
               if (this.canAttack()) {
                  this.initMove(moveClass);
               } else if (this.getMoveStun() > 0 && this.getMoveStun() < 7) {
                  this.queueMove(type);
               }
            }
         }
      }
   }

   @Override
   public AbstractMove<?, ? super MandomEntity> getFallbackMove() {
      return null;
   }

   @Override
   public boolean initMove(MoveClass moveClass) {
      if (moveClass == MoveClass.ULTIMATE) {
         CountdownMove countdownMove = this.getMove(CountdownMove.class);
         if (countdownMove == null || !countdownMove.isCountdownActive()) {
            return false;
         }
      }

      return super.initMove(moveClass);
   }

   @Override
   public boolean allowMoveHandling() {
      return true;
   }

   @NonNull
   public MandomEntity getThis() {
      return this;
   }

   protected MandomEntity.State[] getStateValues() {
      return MandomEntity.State.values();
   }

   public MandomEntity.State getBlockState() {
      return MandomEntity.State.IDLE;
   }

   public static enum State implements StandAnimationState<MandomEntity> {
      IDLE(AzCommand.create("base_controller", "summon", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      COUNTDOWN(Attacks.createAnimationCommand("base_controller", "timer", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      REWIND(Attacks.createAnimationCommand("base_controller", "rewind", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      BLOCK(AzCommand.create("base_controller", "idle", AzPlayBehaviors.LOOP));

      private final AzCommand animator;

      private State(AzCommand animator) {
         this.animator = animator;
      }

      public void playAnimation(MandomEntity attacker) {
         this.animator.sendForEntity(attacker);
      }
   }
}
