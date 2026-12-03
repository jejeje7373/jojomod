package net.arna.jcraft.common.attack.moves.killerqueen;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level.ExplosionInteraction;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;

public final class ExplosiveDashAttack<A extends IAttacker<? extends A, ?>> extends AbstractMove<ExplosiveDashAttack<A>, A> {
   public ExplosiveDashAttack(int cooldown) {
      super(cooldown, 0, 0, 0.0F);
      this.dash = true;
   }

   @NotNull
   @Override
   public MoveType<ExplosiveDashAttack<A>> getMoveType() {
      return ExplosiveDashAttack.Type.INSTANCE.cast();
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      Vec3 lookVec = user.getLookAngle().scale(0.9);
      attacker.getBaseEntity()
         .level()
         .explode(
            user,
            user.getX() - lookVec.x,
            user.getY() + (double)(user.getBbHeight() / 2.0F) - lookVec.y,
            user.getZ() - lookVec.z,
            1.0F,
            ExplosionInteraction.NONE
         );
      user.setDeltaMovement(user.getDeltaMovement().add(lookVec));
      user.hurtMarked = true;
      attacker.getBaseEntity().playSound((SoundEvent)JSoundRegistry.KQ_DETONATE.get(), 1.0F, 1.0F);
      return Set.of();
   }

   @NonNull
   protected ExplosiveDashAttack<A> getThis() {
      return this;
   }

   @NonNull
   public ExplosiveDashAttack<A> copy() {
      return this.copyExtras(new ExplosiveDashAttack<>(this.getCooldown()));
   }

   public static class Type extends AbstractMove.Type<ExplosiveDashAttack<?>> {
      public static final ExplosiveDashAttack.Type INSTANCE = new ExplosiveDashAttack.Type();

      @NonNull
      @Override
      protected App<Mu<ExplosiveDashAttack<?>>, ExplosiveDashAttack<?>> buildCodec(Instance<ExplosiveDashAttack<?>> instance) {
         return instance.group(this.extras(), this.cooldown()).apply(instance, this.applyExtras(ExplosiveDashAttack::new));
      }
   }
}
