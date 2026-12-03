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
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.gravity.util.RotationUtil;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec2;

public final class ChargedSpewAttack<A extends IAttacker<? extends A, ?>> extends AbstractSimpleAttack<ChargedSpewAttack<A>, A> {
   public ChargedSpewAttack(int cooldown, int windup, int duration, float moveDistance, float damage, int stun, float hitboxSize, float knockback, float offset) {
      super(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset);
      this.ranged = true;
   }

   @NonNull
   @Override
   public MoveType<ChargedSpewAttack<A>> getMoveType() {
      return ChargedSpewAttack.Type.INSTANCE.cast();
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      Set<LivingEntity> targets = super.perform(attacker, user);
      LivingEntity baseEntity = attacker.getBaseEntity();
      Direction gravity = GravityChangerAPI.getGravityDirection(user);

      for (int i = 0; i < 5; i++) {
         WSAcidProjectile acidProjectile = new WSAcidProjectile(baseEntity.level(), user);
         Vec2 corrected = RotationUtil.rotPlayerToWorld(user.getYRot() - 75.0F + (float)i * 37.5F, user.getXRot(), gravity);
         JUtils.shoot(acidProjectile, user, corrected.y, corrected.x, 0.0F, 0.66F, 0.0F);
         acidProjectile.setPos(baseEntity.getEyePosition());
         baseEntity.level().addFreshEntity(acidProjectile);
      }

      return targets;
   }

   @NonNull
   protected ChargedSpewAttack<A> getThis() {
      return this;
   }

   @NonNull
   public ChargedSpewAttack<A> copy() {
      return this.copyExtras(
         new ChargedSpewAttack<>(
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

   public static class Type extends AbstractSimpleAttack.Type<ChargedSpewAttack<?>> {
      public static final ChargedSpewAttack.Type INSTANCE = new ChargedSpewAttack.Type();

      @NonNull
      @Override
      protected App<Mu<ChargedSpewAttack<?>>, ChargedSpewAttack<?>> buildCodec(Instance<ChargedSpewAttack<?>> instance) {
         return this.attackDefault(instance, ChargedSpewAttack::new);
      }
   }
}
