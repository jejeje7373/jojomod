package net.samuel.softandwet.common.attack;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.minecraft.world.entity.LivingEntity;
import net.samuel.softandwet.common.stand.SoftAndWetStandEntity;
import net.samuel.softandwet.registry.SoftAndWetRegistries;
import net.samuel.softandwet.util.PositionalSounds;
import org.jetbrains.annotations.NotNull;

public final class BubbleBeatdownMove extends AbstractMove<BubbleBeatdownMove, SoftAndWetStandEntity> {
   private static final int INITIAL_HIT_FRAME = 20;
   private static final int MISS_END_FRAME = 35;
   private static final int SECOND_HIT_FRAME = 32;
   private static final int FINAL_HIT_FRAME = 47;

   public BubbleBeatdownMove(int cooldown, int windup, int duration, float moveDistance) {
      super(cooldown, windup, duration, moveDistance);
      this.multiHit = true;
   }

   public void onInitiate(SoftAndWetStandEntity attacker) {
      super.onInitiate(attacker);
      attacker.resetBeatdown();
   }

   public void activeTick(SoftAndWetStandEntity attacker, int moveStun) {
      if (!attacker.hasUser()) {
         attacker.cancelMove();
      } else {
         int frame = this.getDuration() - moveStun;
         LivingEntity user = attacker.getUserOrThrow();
         if (frame >= 20 && !attacker.isBeatdownInitialChecked()) {
            attacker.markBeatdownInitialChecked();
            LivingEntity target = attacker.findBeatdownTarget(user);
            if (target != null) {
               attacker.rememberBeatdownTarget(target);
               attacker.damageBeatdownTarget(target, user, 4.0F);
               attacker.setState(SoftAndWetStandEntity.State.BUBBLE_BEATDOWN);
               PositionalSounds.play(attacker, SoftAndWetRegistries.BUBBLE_BEATDOWN_SOUND);
            }
         }

         if (!attacker.isBeatdownConnected()) {
            if (frame >= 35) {
               attacker.cancelMove();
            }
         } else {
            LivingEntity target = attacker.getBeatdownTarget();
            if (target != null && target.isAlive()) {
               if (frame >= 32 && attacker.markBeatdownFrame(32)) {
                  attacker.damageBeatdownTarget(target, user, 5.0F);
                  PositionalSounds.play(attacker, SoftAndWetRegistries.BUBBLE_BEATDOWN_HIT1);
               }

               if (frame >= 47 && attacker.markBeatdownFrame(47)) {
                  attacker.damageBeatdownTarget(target, user, 5.0F);
                  PositionalSounds.play(attacker, SoftAndWetRegistries.BUBBLE_BEATDOWN_HIT2);
               }
            } else {
               attacker.cancelMove();
            }
         }
      }
   }

   @NotNull
   @Override
   public MoveType<BubbleBeatdownMove> getMoveType() {
      return BubbleBeatdownMove.Type.INSTANCE;
   }

   @NotNull
   public Set<LivingEntity> perform(SoftAndWetStandEntity attacker, LivingEntity user) {
      LivingEntity target = attacker.getBeatdownTarget();
      return target == null ? Set.of() : Set.of(target);
   }

   @NotNull
   protected BubbleBeatdownMove getThis() {
      return this;
   }

   @NotNull
   public BubbleBeatdownMove copy() {
      return this.copyExtras(new BubbleBeatdownMove(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance()));
   }

   public static class Type extends AbstractMove.Type<BubbleBeatdownMove> {
      public static final BubbleBeatdownMove.Type INSTANCE = new BubbleBeatdownMove.Type();

      @NotNull
      @Override
      protected App<Mu<BubbleBeatdownMove>, BubbleBeatdownMove> buildCodec(Instance<BubbleBeatdownMove> instance) {
         return this.baseDefault(instance, BubbleBeatdownMove::new);
      }
   }
}
