package net.arna.jcraft.common.attack.moves.purplehaze;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractSimpleAttack;
import net.arna.jcraft.common.entity.PurpleHazeCloudEntity;
import net.arna.jcraft.common.entity.stand.AbstractPurpleHazeEntity;
import net.minecraft.world.entity.LivingEntity;

public class PHGroundSlamAttack<A extends AbstractPurpleHazeEntity<? extends A, ?>> extends AbstractSimpleAttack<PHGroundSlamAttack<A>, A> {
   public PHGroundSlamAttack(
      int cooldown, int windup, int duration, float moveDistance, float damage, int stun, float hitboxSize, float knockback, float offset
   ) {
      super(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset);
   }

   @NonNull
   @Override
   public MoveType<PHGroundSlamAttack<A>> getMoveType() {
      return PHGroundSlamAttack.Type.INSTANCE.cast();
   }

   @NonNull
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      Set<LivingEntity> targets = super.perform(attacker, user);
      PurpleHazeCloudEntity cloud = new PurpleHazeCloudEntity(attacker.level(), 3.0F, attacker.getPoisonType());
      cloud.copyPosition(attacker);
      cloud.setOwner(user);
      attacker.level().addFreshEntity(cloud);
      return targets;
   }

   @NonNull
   protected PHGroundSlamAttack<A> getThis() {
      return this;
   }

   @NonNull
   public PHGroundSlamAttack<A> copy() {
      return this.copyExtras(
         new PHGroundSlamAttack<>(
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

   public static class Type extends AbstractSimpleAttack.Type<PHGroundSlamAttack<?>> {
      public static final PHGroundSlamAttack.Type INSTANCE = new PHGroundSlamAttack.Type();

      @NonNull
      @Override
      protected App<Mu<PHGroundSlamAttack<?>>, PHGroundSlamAttack<?>> buildCodec(Instance<PHGroundSlamAttack<?>> instance) {
         return this.attackDefault(instance, PHGroundSlamAttack::new);
      }
   }
}
