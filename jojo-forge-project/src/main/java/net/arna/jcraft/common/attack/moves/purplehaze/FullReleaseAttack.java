package net.arna.jcraft.common.attack.moves.purplehaze;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import it.unimi.dsi.fastutil.ints.IntCollection;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMultiHitAttack;
import net.arna.jcraft.common.entity.stand.AbstractPurpleHazeEntity;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.LivingEntity;

public class FullReleaseAttack<A extends AbstractPurpleHazeEntity<? extends A, ?>> extends AbstractMultiHitAttack<FullReleaseAttack<A>, A> {
   public FullReleaseAttack(
      int cooldown,
      int duration,
      float moveDistance,
      float damage,
      int stun,
      float hitboxSize,
      float knockback,
      float offset,
      @NonNull IntCollection hitMoments
   ) {
      super(cooldown, duration, moveDistance, damage, stun, hitboxSize, knockback, offset, hitMoments);
      if (hitMoments == null) {
         throw new NullPointerException("hitMoments is marked non-null but is null");
      }
   }

   @NonNull
   @Override
   public MoveType<FullReleaseAttack<A>> getMoveType() {
      return FullReleaseAttack.Type.INSTANCE.cast();
   }

   @NonNull
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      Set<LivingEntity> targets = super.perform(attacker, user);
      float baseYaw = user.getYRot();
      Direction gravity = GravityChangerAPI.getGravityDirection(attacker);
      if (attacker.getMoveStun() == 6) {
         baseYaw += 60.0F;
      }

      for (int i = 0; i < 3; i++) {
         LaunchCapsuleAttack.launchCapsule(attacker, user, gravity, 0.6F, baseYaw + (float)i * 120.0F);
      }

      return targets;
   }

   @NonNull
   protected FullReleaseAttack<A> getThis() {
      return this;
   }

   @NonNull
   public FullReleaseAttack<A> copy() {
      return this.copyExtras(
         new FullReleaseAttack<>(
            this.getCooldown(),
            this.getDuration(),
            this.getMoveDistance(),
            this.getDamage(),
            this.getStun(),
            this.getHitboxSize(),
            this.getKnockback(),
            this.getOffset(),
            this.getHitMoments()
         )
      );
   }

   public static class Type extends AbstractMultiHitAttack.Type<FullReleaseAttack<?>> {
      public static final FullReleaseAttack.Type INSTANCE = new FullReleaseAttack.Type();

      @NonNull
      @Override
      protected App<Mu<FullReleaseAttack<?>>, FullReleaseAttack<?>> buildCodec(Instance<FullReleaseAttack<?>> instance) {
         return this.multiHitDefault(instance, FullReleaseAttack::new);
      }
   }
}
