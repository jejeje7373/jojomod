package net.arna.jcraft.common.attack.moves.killerqueen;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.common.entity.SheerHeartAttackEntity;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.NotNull;

public final class SheerHeartAttackAttack<A extends IAttacker<? extends A, ?>> extends AbstractMove<SheerHeartAttackAttack<A>, A> {
   public SheerHeartAttackAttack(int cooldown, int windup, int duration, float moveDistance) {
      super(cooldown, windup, duration, moveDistance);
      this.ranged = true;
   }

   @NotNull
   @Override
   public MoveType<SheerHeartAttackAttack<A>> getMoveType() {
      return SheerHeartAttackAttack.Type.INSTANCE.cast();
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      LivingEntity baseEntity = attacker.getBaseEntity();
      SheerHeartAttackEntity sha = new SheerHeartAttackEntity(baseEntity.level());
      sha.setMaster(user);
      sha.moveTo(baseEntity.getX(), baseEntity.getY() + 0.5, baseEntity.getZ(), baseEntity.getYRot(), baseEntity.getXRot());
      baseEntity.level().addFreshEntity(sha);
      return Set.of();
   }

   @NonNull
   protected SheerHeartAttackAttack<A> getThis() {
      return this;
   }

   @NonNull
   public SheerHeartAttackAttack<A> copy() {
      return this.copyExtras(new SheerHeartAttackAttack<>(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance()));
   }

   public static class Type extends AbstractMove.Type<SheerHeartAttackAttack<?>> {
      public static final SheerHeartAttackAttack.Type INSTANCE = new SheerHeartAttackAttack.Type();

      @NonNull
      @Override
      protected App<Mu<SheerHeartAttackAttack<?>>, SheerHeartAttackAttack<?>> buildCodec(Instance<SheerHeartAttackAttack<?>> instance) {
         return this.baseDefault(instance, SheerHeartAttackAttack::new);
      }
   }
}
