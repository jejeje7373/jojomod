package net.arna.jcraft.common.attack.moves.purplehaze;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractSimpleAttack;
import net.arna.jcraft.common.util.JUtils;

public class PHRekkaAttack<A extends IAttacker<? extends A, ?>> extends AbstractSimpleAttack<PHRekkaAttack<A>, A> {
   public PHRekkaAttack(int cooldown, int windup, int duration, float moveDistance, float damage, int stun, float hitboxSize, float knockback, float offset) {
      super(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset);
   }

   @NonNull
   @Override
   public MoveType<PHRekkaAttack<A>> getMoveType() {
      return PHRekkaAttack.Type.INSTANCE.cast();
   }

   @Override
   public void onInitiate(A attacker) {
      super.onInitiate(attacker);
      if (!attacker.isRemote()) {
         JUtils.addVelocity(attacker.getUser(), attacker.getBaseEntity().getLookAngle().scale(0.6));
      }
   }

   @NonNull
   protected PHRekkaAttack<A> getThis() {
      return this;
   }

   @NonNull
   public PHRekkaAttack<A> copy() {
      return this.copyExtras(
         new PHRekkaAttack<>(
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

   public static class Type extends AbstractSimpleAttack.Type<PHRekkaAttack<?>> {
      public static final PHRekkaAttack.Type INSTANCE = new PHRekkaAttack.Type();

      @NonNull
      @Override
      protected App<Mu<PHRekkaAttack<?>>, PHRekkaAttack<?>> buildCodec(Instance<PHRekkaAttack<?>> instance) {
         return this.attackDefault(instance, PHRekkaAttack::new);
      }
   }
}
