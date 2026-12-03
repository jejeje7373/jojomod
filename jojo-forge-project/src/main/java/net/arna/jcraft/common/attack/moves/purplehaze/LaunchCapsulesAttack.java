package net.arna.jcraft.common.attack.moves.purplehaze;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.common.entity.stand.AbstractPurpleHazeEntity;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.LivingEntity;

public class LaunchCapsulesAttack<A extends AbstractPurpleHazeEntity<? extends A, ?>> extends AbstractMove<LaunchCapsulesAttack<A>, A> {
   public LaunchCapsulesAttack(int cooldown, int windup, int duration, float moveDistance) {
      super(cooldown, windup, duration, moveDistance);
      this.ranged = true;
   }

   @NonNull
   @Override
   public MoveType<LaunchCapsulesAttack<A>> getMoveType() {
      return LaunchCapsulesAttack.Type.INSTANCE.cast();
   }

   @NonNull
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      LivingEntity shooter = (LivingEntity)(attacker.isRemote() && !attacker.remoteControllable() ? attacker : user);
      Direction gravity = GravityChangerAPI.getGravityDirection(shooter);

      for (int i = 0; i < 3; i++) {
         LaunchCapsuleAttack.launchCapsule(attacker, shooter, gravity, 0.4F, shooter.getYRot() - 45.0F + (float)i * 45.0F);
      }

      return Set.of();
   }

   @NonNull
   protected LaunchCapsulesAttack<A> getThis() {
      return this;
   }

   @NonNull
   public LaunchCapsulesAttack<A> copy() {
      return this.copyExtras(new LaunchCapsulesAttack<>(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance()));
   }

   public static class Type extends AbstractMove.Type<LaunchCapsulesAttack<?>> {
      public static final LaunchCapsulesAttack.Type INSTANCE = new LaunchCapsulesAttack.Type();

      @NonNull
      @Override
      protected App<Mu<LaunchCapsulesAttack<?>>, LaunchCapsulesAttack<?>> buildCodec(Instance<LaunchCapsulesAttack<?>> instance) {
         return this.baseDefault(instance, LaunchCapsulesAttack::new);
      }
   }
}
