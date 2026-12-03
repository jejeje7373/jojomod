package net.arna.jcraft.common.attack.moves.shadowtheworld;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import lombok.NonNull;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractChargeAttack;
import net.arna.jcraft.api.attack.moves.AbstractSimpleAttack;
import net.arna.jcraft.common.entity.stand.ShadowTheWorldEntity;

public final class STWChargeAttack extends AbstractChargeAttack<STWChargeAttack, ShadowTheWorldEntity, ShadowTheWorldEntity.State> {
   public STWChargeAttack(int cooldown, int windup, int duration, float moveDistance, float damage, int stun, float hitboxSize, float knockback, float offset) {
      super(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset, ShadowTheWorldEntity.State.CHARGE_HIT);
   }

   @NonNull
   @Override
   public MoveType<STWChargeAttack> getMoveType() {
      return STWChargeAttack.Type.INSTANCE;
   }

   @NonNull
   protected STWChargeAttack getThis() {
      return this;
   }

   @NonNull
   public STWChargeAttack copy() {
      return this.copyExtras(
         new STWChargeAttack(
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

   public static class Type extends AbstractSimpleAttack.Type<STWChargeAttack> {
      public static final STWChargeAttack.Type INSTANCE = new STWChargeAttack.Type();

      @NonNull
      @Override
      protected App<Mu<STWChargeAttack>, STWChargeAttack> buildCodec(Instance<STWChargeAttack> instance) {
         return this.attackDefault(instance, STWChargeAttack::new);
      }
   }
}
