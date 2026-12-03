package net.arna.jcraft.common.attack.moves.cream;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractSimpleAttack;
import net.arna.jcraft.common.entity.stand.CreamEntity;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.NotNull;

public final class ConsumeAttack extends AbstractSimpleAttack<ConsumeAttack, CreamEntity> {
   public ConsumeAttack(int cooldown, int windup, int duration, float moveDistance, float damage, int stun, float hitboxSize, float knockback, float offset) {
      super(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset);
      this.ranged = true;
   }

   @NotNull
   @Override
   public MoveType<ConsumeAttack> getMoveType() {
      return ConsumeAttack.Type.INSTANCE;
   }

   @NonNull
   public Set<LivingEntity> perform(CreamEntity attacker, LivingEntity user) {
      Set<LivingEntity> targets = super.perform(attacker, user);
      attacker.setVoidTime(120);
      attacker.setCharging(false);
      attacker.setCurrentMove(null);
      return targets;
   }

   @NonNull
   protected ConsumeAttack getThis() {
      return this;
   }

   @NonNull
   public ConsumeAttack copy() {
      return this.copyExtras(
         new ConsumeAttack(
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

   public static class Type extends AbstractSimpleAttack.Type<ConsumeAttack> {
      public static final ConsumeAttack.Type INSTANCE = new ConsumeAttack.Type();

      @NotNull
      @Override
      protected App<Mu<ConsumeAttack>, ConsumeAttack> buildCodec(Instance<ConsumeAttack> instance) {
         return this.attackDefault(instance, ConsumeAttack::new);
      }
   }
}
