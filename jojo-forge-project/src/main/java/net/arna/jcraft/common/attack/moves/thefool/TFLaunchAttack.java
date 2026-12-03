package net.arna.jcraft.common.attack.moves.thefool;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import lombok.NonNull;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractSimpleAttack;
import net.arna.jcraft.common.entity.stand.TheFoolEntity;

public class TFLaunchAttack extends AbstractSimpleAttack<TFLaunchAttack, TheFoolEntity> {
   public TFLaunchAttack(int cooldown, int windup, int duration, float moveDistance, float damage, int stun, float hitboxSize, float knockback, float offset) {
      super(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset);
   }

   @NonNull
   @Override
   public MoveType<TFLaunchAttack> getMoveType() {
      return TFLaunchAttack.Type.INSTANCE;
   }

   public void onInitiate(TheFoolEntity attacker) {
      super.onInitiate(attacker);
      attacker.setSand(true);
   }

   @NonNull
   protected TFLaunchAttack getThis() {
      return this;
   }

   @NonNull
   public TFLaunchAttack copy() {
      return this.copyExtras(
         new TFLaunchAttack(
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

   public static class Type extends AbstractSimpleAttack.Type<TFLaunchAttack> {
      public static final TFLaunchAttack.Type INSTANCE = new TFLaunchAttack.Type();

      @NonNull
      @Override
      protected App<Mu<TFLaunchAttack>, TFLaunchAttack> buildCodec(Instance<TFLaunchAttack> instance) {
         return this.attackDefault(instance, TFLaunchAttack::new);
      }
   }
}
