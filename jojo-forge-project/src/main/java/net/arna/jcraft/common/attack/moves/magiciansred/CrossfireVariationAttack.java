package net.arna.jcraft.common.attack.moves.magiciansred;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.common.entity.projectile.AnkhProjectile;
import net.minecraft.world.entity.LivingEntity;

public final class CrossfireVariationAttack<A extends IAttacker<? extends A, ?>> extends AbstractMove<CrossfireVariationAttack<A>, A> {
   private static final int variationAnkhs = 6;

   public CrossfireVariationAttack(int cooldown, int windup, int moveStunTicks, float moveDistance) {
      super(cooldown, windup, moveStunTicks, moveDistance);
      this.ranged = true;
   }

   @NonNull
   @Override
   public MoveType<CrossfireVariationAttack<A>> getMoveType() {
      return CrossfireVariationAttack.Type.INSTANCE.cast();
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      LivingEntity baseEntity = attacker.getBaseEntity();
      int orbitRange = user.isShiftKeyDown() ? 7 : 5;

      for (int i = 0; i < 6; i++) {
         AnkhProjectile ankh = new AnkhProjectile(baseEntity.level(), user);
         ankh.setDeltaMovement(0.0, 1.0, 0.0);
         ankh.setPos(this.getOffsetHeightPos(attacker).add(0.0, 1.0, 0.0));
         ankh.setVariation(true);
         ankh.setOrbitRange((double)orbitRange);
         ankh.setOrbitOffset((double)(60.0F * (float)i));
         baseEntity.level().addFreshEntity(ankh);
      }

      return Set.of();
   }

   @NonNull
   protected CrossfireVariationAttack<A> getThis() {
      return this;
   }

   @NonNull
   public CrossfireVariationAttack<A> copy() {
      return this.copyExtras(new CrossfireVariationAttack<>(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance()));
   }

   public static class Type extends AbstractMove.Type<CrossfireVariationAttack<?>> {
      public static final CrossfireVariationAttack.Type INSTANCE = new CrossfireVariationAttack.Type();

      @NonNull
      @Override
      protected App<Mu<CrossfireVariationAttack<?>>, CrossfireVariationAttack<?>> buildCodec(Instance<CrossfireVariationAttack<?>> instance) {
         return this.baseDefault(instance, CrossfireVariationAttack::new);
      }
   }
}
