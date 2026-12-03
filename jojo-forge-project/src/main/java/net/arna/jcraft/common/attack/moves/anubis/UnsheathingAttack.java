package net.arna.jcraft.common.attack.moves.anubis;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractSimpleAttack;
import net.arna.jcraft.common.spec.AnubisSpec;
import net.minecraft.world.entity.LivingEntity;

public class UnsheathingAttack extends AbstractSimpleAttack<UnsheathingAttack, AnubisSpec> {
   public UnsheathingAttack(int cooldown, int windup, int duration, float moveDistance, float damage, int stun, float hitboxSize, float knockback, float offset) {
      super(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset);
   }

   @NonNull
   @Override
   public MoveType<UnsheathingAttack> getMoveType() {
      return UnsheathingAttack.Type.INSTANCE;
   }

   public boolean conditionsMet(AnubisSpec attacker) {
      return super.conditionsMet(attacker) && attacker.isHoldingSheathedAnubis();
   }

   @NonNull
   public Set<LivingEntity> perform(AnubisSpec attacker, LivingEntity user) {
      Set<LivingEntity> targets = super.perform(attacker, user);
      attacker.tryIncrementBloodlust(targets);
      attacker.unsheatheAttack(targets);
      return targets;
   }

   @NonNull
   protected UnsheathingAttack getThis() {
      return this;
   }

   @NonNull
   public UnsheathingAttack copy() {
      return this.copyExtras(
         new UnsheathingAttack(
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

   public static class Type extends AbstractSimpleAttack.Type<UnsheathingAttack> {
      public static final UnsheathingAttack.Type INSTANCE = new UnsheathingAttack.Type();

      @NonNull
      @Override
      protected App<Mu<UnsheathingAttack>, UnsheathingAttack> buildCodec(Instance<UnsheathingAttack> instance) {
         return this.attackDefault(instance, UnsheathingAttack::new);
      }
   }
}
