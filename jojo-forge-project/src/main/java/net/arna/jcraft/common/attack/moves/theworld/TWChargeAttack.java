package net.arna.jcraft.common.attack.moves.theworld;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import lombok.NonNull;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractChargeAttack;
import net.arna.jcraft.api.attack.moves.AbstractSimpleAttack;
import net.arna.jcraft.common.entity.stand.TheWorldEntity;

public final class TWChargeAttack extends AbstractChargeAttack<TWChargeAttack, TheWorldEntity, TheWorldEntity.State> {
   public TWChargeAttack(int cooldown, int windup, int duration, float moveDistance, float damage, int stun, float hitboxSize, float knockback, float offset) {
      super(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset, TheWorldEntity.State.CHARGE_HIT);
   }

   @NonNull
   @Override
   public MoveType<TWChargeAttack> getMoveType() {
      return TWChargeAttack.Type.INSTANCE;
   }

   @NonNull
   protected TWChargeAttack getThis() {
      return this;
   }

   @Override
   public void activeTick(TheWorldEntity attacker, int moveStun) {
      super.activeTick(attacker, moveStun);
      if (moveStun == 1) {
         attacker.setCurrentMove(null);
         attacker.setMoveStun(10);
         attacker.setState(TheWorldEntity.State.CHARGE_MISS);
      }
   }

   @NonNull
   public TWChargeAttack copy() {
      return this.copyExtras(
         new TWChargeAttack(
            this.getCooldown(),
            this.getWindup(),
            this.getDuration(),
            this.getMoveDistance(),
            this.getDamage(),
            this.getStun(),
            this.getHitboxSize(),
            this.getKnockback(),
            this.getOffset()
         )
      );
   }

   public static class Type extends AbstractSimpleAttack.Type<TWChargeAttack> {
      public static final TWChargeAttack.Type INSTANCE = new TWChargeAttack.Type();

      @NonNull
      @Override
      protected App<Mu<TWChargeAttack>, TWChargeAttack> buildCodec(Instance<TWChargeAttack> instance) {
         return this.attackDefault(instance, TWChargeAttack::new);
      }
   }
}
