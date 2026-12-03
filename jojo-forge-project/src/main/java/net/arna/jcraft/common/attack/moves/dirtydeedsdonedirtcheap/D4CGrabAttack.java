package net.arna.jcraft.common.attack.moves.dirtydeedsdonedirtcheap;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.StateContainer;
import net.arna.jcraft.api.attack.moves.AbstractGrabAttack;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.common.entity.stand.D4CEntity;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.NotNull;

public class D4CGrabAttack extends AbstractGrabAttack<D4CGrabAttack, D4CEntity, D4CEntity.State> {
   public D4CGrabAttack(
      int cooldown,
      int windup,
      int duration,
      float moveDistance,
      float damage,
      int stun,
      float hitboxSize,
      float knockback,
      float offset,
      AbstractMove<?, ? super D4CEntity> hitMove,
      int grabDuration,
      double grabOffset
   ) {
      super(
         cooldown,
         windup,
         duration,
         moveDistance,
         damage,
         stun,
         hitboxSize,
         knockback,
         offset,
         hitMove,
         StateContainer.of(D4CEntity.State.THROW_HIT),
         grabDuration,
         grabOffset
      );
   }

   @NotNull
   @Override
   public MoveType<D4CGrabAttack> getMoveType() {
      return D4CGrabAttack.Type.INSTANCE;
   }

   public void onInitiate(D4CEntity attacker) {
      super.onInitiate(attacker);
      attacker.equipRevolver();
   }

   @NonNull
   public Set<LivingEntity> perform(D4CEntity attacker, LivingEntity user) {
      Set<LivingEntity> targets = super.perform(attacker, user);
      if (targets.isEmpty()) {
         attacker.getMainHandItem().shrink(1);
      }

      return targets;
   }

   @NonNull
   protected D4CGrabAttack getThis() {
      return this;
   }

   @NonNull
   public D4CGrabAttack copy() {
      return this.copyExtras(
         new D4CGrabAttack(
            this.getCooldown(),
            this.getWindup(),
            this.getDuration(),
            this.getMoveDistance(),
            this.getDamage(),
            this.getStun(),
            this.getHitboxSize(),
            this.getKnockback(),
            this.getOffset(),
            this.getHitMove(),
            this.getGrabDuration(),
            this.getGrabOffset()
         )
      );
   }

   public static class Type extends AbstractGrabAttack.Type<D4CGrabAttack> {
      public static final D4CGrabAttack.Type INSTANCE = new D4CGrabAttack.Type();

      @NotNull
      @Override
      protected App<Mu<D4CGrabAttack>, D4CGrabAttack> buildCodec(Instance<D4CGrabAttack> instance) {
         return instance.group(
               this.extras(),
               this.attackExtras(),
               this.cooldown(),
               this.windup(),
               this.duration(),
               this.moveDistance(),
               this.damage(),
               this.stun(),
               this.hitboxSize(),
               this.knockback(),
               this.offset(),
               this.<D4CEntity>hitMove(),
               this.grabDuration(),
               this.grabOffset()
            )
            .apply(instance, this.applyAttackExtras(D4CGrabAttack::new));
      }
   }
}
