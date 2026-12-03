package net.arna.jcraft.common.attack.moves.whitesnake;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractSimpleAttack;
import net.arna.jcraft.common.entity.projectile.WSAcidProjectile;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.world.entity.LivingEntity;

public final class MeltYourHeartAttack<A extends IAttacker<? extends A, ?>> extends AbstractSimpleAttack<MeltYourHeartAttack<A>, A> {
   public MeltYourHeartAttack(
      int cooldown, int windup, int duration, float moveDistance, float damage, int stun, float hitboxSize, float knockback, float offset
   ) {
      super(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset);
   }

   @NonNull
   @Override
   public MoveType<MeltYourHeartAttack<A>> getMoveType() {
      return MeltYourHeartAttack.Type.INSTANCE.cast();
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      Set<LivingEntity> targets = super.perform(attacker, user);
      LivingEntity baseEntity = attacker.getBaseEntity();

      for (int i = 0; i < 10; i++) {
         float yaw = (float)i * 36.0F - 180.0F + (float)i * 3.6F;

         for (int j = 0; j < 10; j++) {
            WSAcidProjectile acidProjectile = new WSAcidProjectile(baseEntity.level(), user);
            acidProjectile.markMeltYourHeart();
            JUtils.shoot(acidProjectile, user, (float)j * 36.0F - 180.0F, yaw, 0.0F, 0.66F, 0.0F);
            acidProjectile.setPos(baseEntity.getEyePosition());
            baseEntity.level().addFreshEntity(acidProjectile);
         }
      }

      return targets;
   }

   @NonNull
   protected MeltYourHeartAttack<A> getThis() {
      return this;
   }

   @NonNull
   public MeltYourHeartAttack<A> copy() {
      return this.copyExtras(
         new MeltYourHeartAttack<>(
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

   public static class Type extends AbstractSimpleAttack.Type<MeltYourHeartAttack<?>> {
      public static final MeltYourHeartAttack.Type INSTANCE = new MeltYourHeartAttack.Type();

      @NonNull
      @Override
      protected App<Mu<MeltYourHeartAttack<?>>, MeltYourHeartAttack<?>> buildCodec(Instance<MeltYourHeartAttack<?>> instance) {
         return this.attackDefault(instance, MeltYourHeartAttack::new);
      }
   }
}
