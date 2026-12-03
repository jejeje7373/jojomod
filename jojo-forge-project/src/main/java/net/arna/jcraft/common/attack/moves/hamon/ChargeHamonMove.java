package net.arna.jcraft.common.attack.moves.hamon;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.MoveSelectionResult;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.enums.MoveInputType;
import net.arna.jcraft.api.attack.moves.AbstractBarrageAttack;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.common.spec.HamonSpec;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

public class ChargeHamonMove extends AbstractBarrageAttack<ChargeHamonMove, HamonSpec> {
   private static final int SOUND_COOLDOWN = 15;
   private int lastUseTimestamp = 0;

   public ChargeHamonMove(int duration, float moveDistance, int interval) {
      super(0, 0, duration, moveDistance, 0.0F, 0, 0.0F, 0.0F, 0.0F, interval);
      this.withHoldable();
   }

   @NonNull
   @Override
   public MoveType<ChargeHamonMove> getMoveType() {
      return ChargeHamonMove.Type.INSTANCE;
   }

   public void onInitiate(HamonSpec attacker) {
      super.onInitiate(attacker);
      attacker.flashClientHamonBar();
      if (!(attacker.getCharge() >= 20.0F)) {
         int currentTimestamp = attacker.getBaseEntity().tickCount;
         if (currentTimestamp - this.lastUseTimestamp >= 15) {
            attacker.playAttackerSound((SoundEvent)JSoundRegistry.HAMON_BREATHE.get(), 1.0F, 1.0F, true, false);
            this.lastUseTimestamp = currentTimestamp;
         }
      }
   }

   public void onUserMoveInput(HamonSpec attacker, MoveInputType type, boolean pressed, boolean moveInitiated) {
      super.onUserMoveInput(attacker, type, pressed, moveInitiated);
      if (type.getMoveClass() == this.getMoveClass() && !pressed) {
         attacker.cancelMove();
         attacker.updateClientHamonBar();
      }
   }

   public void activeTick(HamonSpec attacker, int moveStun) {
      super.activeTick(attacker, moveStun);
      LivingEntity user = attacker.getUser();
      if (!(user instanceof Player)) {
         float charge = attacker.getCharge();
         if (charge >= 20.0F || (double)charge >= 10.0 && user.getRandom().nextFloat() > 0.1F) {
            attacker.cancelMove();
         }
      }
   }

   @NonNull
   public Set<LivingEntity> perform(HamonSpec attacker, LivingEntity user) {
      float add = 0.2F;
      float healthRatio = user.getHealth() / user.getMaxHealth();
      add *= healthRatio;
      attacker.drainCharge(-0.2F - add);
      return Set.of();
   }

   public MoveSelectionResult specificMoveSelectionCriterion(
      HamonSpec attacker,
      LivingEntity mob,
      LivingEntity target,
      int stunTicks,
      int enemyMoveStun,
      double distance,
      StandEntity<?, ?> enemyStand,
      AbstractMove<?, ?> enemyAttack
   ) {
      return attacker.getCharge() >= 20.0F ? MoveSelectionResult.STOP : MoveSelectionResult.PASS;
   }

   @NonNull
   protected ChargeHamonMove getThis() {
      return this;
   }

   @NonNull
   public ChargeHamonMove copy() {
      return this.copyExtras(new ChargeHamonMove(this.getDuration(), this.getMoveDistance(), this.getInterval()));
   }

   public static class Type extends AbstractBarrageAttack.Type<ChargeHamonMove> {
      public static final ChargeHamonMove.Type INSTANCE = new ChargeHamonMove.Type();

      @NonNull
      @Override
      protected App<Mu<ChargeHamonMove>, ChargeHamonMove> buildCodec(Instance<ChargeHamonMove> instance) {
         return instance.group(this.extras(), this.attackExtras(), this.duration(), this.moveDistance(), this.interval())
            .apply(instance, this.applyAttackExtras(ChargeHamonMove::new));
      }
   }
}
