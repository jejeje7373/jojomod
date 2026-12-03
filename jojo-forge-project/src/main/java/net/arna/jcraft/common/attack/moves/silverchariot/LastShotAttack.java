package net.arna.jcraft.common.attack.moves.silverchariot;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.common.entity.projectile.RapierProjectile;
import net.arna.jcraft.common.entity.stand.SilverChariotEntity;
import net.minecraft.world.entity.LivingEntity;

public final class LastShotAttack extends AbstractMove<LastShotAttack, SilverChariotEntity> {
   public LastShotAttack(int cooldown, int windup, int duration, float moveDistance) {
      super(cooldown, windup, duration, moveDistance);
      this.ranged = true;
   }

   @NonNull
   @Override
   public MoveType<LastShotAttack> getMoveType() {
      return LastShotAttack.Type.INSTANCE;
   }

   @NonNull
   public Set<LivingEntity> perform(SilverChariotEntity attacker, LivingEntity user) {
      if (!attacker.hasRapier()) {
         return Set.of();
      } else {
         RapierProjectile rapier = new RapierProjectile(attacker.level(), user, attacker);
         rapier.shootFromRotation(attacker, user.getXRot(), user.getYRot(), 0.0F, 2.0F, 1.0F);
         rapier.setSkin(attacker.getMode() != SilverChariotEntity.Mode.ARMORLESS ? -attacker.getMode().ordinal() : attacker.getSkin());
         attacker.level().addFreshEntity(rapier);
         attacker.setHasRapier(false);
         return Set.of();
      }
   }

   @NonNull
   protected LastShotAttack getThis() {
      return this;
   }

   @NonNull
   public LastShotAttack copy() {
      return this.copyExtras(new LastShotAttack(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance()));
   }

   public static class Type extends AbstractMove.Type<LastShotAttack> {
      public static final LastShotAttack.Type INSTANCE = new LastShotAttack.Type();

      @NonNull
      @Override
      protected App<Mu<LastShotAttack>, LastShotAttack> buildCodec(Instance<LastShotAttack> instance) {
         return this.baseDefault(instance, LastShotAttack::new);
      }
   }
}
