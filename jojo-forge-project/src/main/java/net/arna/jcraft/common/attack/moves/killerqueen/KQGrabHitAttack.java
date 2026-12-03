package net.arna.jcraft.common.attack.moves.killerqueen;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.Attacks;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.component.living.CommonBombTrackerComponent;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.api.registry.JStatusRegistry;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.common.entity.damage.JDamageSources;
import net.arna.jcraft.common.util.JParticleType;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;

public final class KQGrabHitAttack<A extends StandEntity<? extends A, ?>> extends AbstractMove<KQGrabHitAttack<A>, A> {
   private final int stun;

   public KQGrabHitAttack(int cooldown, int windup, int duration, float moveDistance, int stun) {
      super(cooldown, windup, duration, moveDistance);
      this.stun = stun;
   }

   @NotNull
   @Override
   public MoveType<KQGrabHitAttack<A>> getMoveType() {
      return KQGrabHitAttack.Type.INSTANCE.cast();
   }

   @NonNull
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      attacker.playSound((SoundEvent)JSoundRegistry.KQ_DETONATE.get(), 1.0F, 1.0F);
      CommonBombTrackerComponent.BombData bombData = JComponentPlatformUtils.getBombTracker(user).getMainBomb();
      if (bombData.bombEntity instanceof LivingEntity livingEntity) {
         ServerLevel world = (ServerLevel)attacker.level();
         Vec3 pos = livingEntity.position();
         JCraft.createParticle(world, pos.x, pos.y, pos.z, JParticleType.BOOM);
         JUtils.serverPlaySound((SoundEvent)JSoundRegistry.KQ_NUKE.get(), world, pos, 96.0);
         DamageSource damageSource = JDamageSources.stand(attacker);
         Attacks.damageLogic(world, livingEntity, new Vec3(0.0, 1.0, 0.0), this.stun, 3, true, 11.0F, false, 4, damageSource, user, null);
         livingEntity.addEffect(new MobEffectInstance((MobEffect)JStatusRegistry.KNOCKDOWN.get(), 35, 0, true, false));
      }

      bombData.reset();
      return Set.of();
   }

   @NonNull
   protected KQGrabHitAttack<A> getThis() {
      return this;
   }

   @NonNull
   public KQGrabHitAttack<A> copy() {
      return this.copyExtras(new KQGrabHitAttack<>(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance(), this.getStun()));
   }

   public int getStun() {
      return this.stun;
   }

   public static class Type extends AbstractMove.Type<KQGrabHitAttack<?>> {
      public static final KQGrabHitAttack.Type INSTANCE = new KQGrabHitAttack.Type();

      @NonNull
      @Override
      protected App<Mu<KQGrabHitAttack<?>>, KQGrabHitAttack<?>> buildCodec(Instance<KQGrabHitAttack<?>> instance) {
         return this.baseDefault(instance)
            .and(Codec.INT.fieldOf("stun").forGetter(KQGrabHitAttack::getStun))
            .apply(instance, this.applyExtras(KQGrabHitAttack::new));
      }
   }
}
