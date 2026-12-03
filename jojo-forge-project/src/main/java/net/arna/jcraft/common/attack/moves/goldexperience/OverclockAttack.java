package net.arna.jcraft.common.attack.moves.goldexperience;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractSimpleAttack;
import net.arna.jcraft.api.registry.JStatusRegistry;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;

public final class OverclockAttack<A extends IAttacker<? extends A, ?>> extends AbstractSimpleAttack<OverclockAttack<A>, A> {
   int effectDuration;

   public OverclockAttack(
      int cooldown, int windup, int duration, float moveDistance, float damage, int stun, float hitboxSize, float knockback, float offset, int effectDuration
   ) {
      super(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset);
      this.effectDuration = effectDuration;
   }

   @NotNull
   @Override
   public MoveType<OverclockAttack<A>> getMoveType() {
      return OverclockAttack.Type.INSTANCE.cast();
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      Set<LivingEntity> targets = super.perform(attacker, user);
      Level level = attacker.getEntityWorld();

      for (LivingEntity target : targets) {
         if (this.getBlockableType().isNonBlockableEffects() || !JUtils.isBlocking(target)) {
            target.addEffect(new MobEffectInstance((MobEffect)JStatusRegistry.OUT_OF_BODY.get(), 60, 0, false, true));
            if (this.getDamage() <= 0.0F) {
               AABB aabb = target.getBoundingBox();
               Vec3 pos = aabb.getCenter();
               ClientboundLevelParticlesPacket packet = new ClientboundLevelParticlesPacket(
                  ParticleTypes.HAPPY_VILLAGER,
                  false,
                  pos.x,
                  pos.y,
                  pos.z,
                  (float)aabb.getXsize(),
                  (float)aabb.getYsize(),
                  (float)aabb.getZsize(),
                  0.1F,
                  32
               );

               for (ServerPlayer p : JUtils.around((ServerLevel)level, target.position(), 256.0)) {
                  p.connection.send(packet);
               }
            }
         }
      }

      return targets;
   }

   @NonNull
   protected OverclockAttack<A> getThis() {
      return this;
   }

   @NonNull
   public OverclockAttack<A> copy() {
      return this.copyExtras(
         new OverclockAttack<>(
            this.getCooldown(),
            this.getWindup(),
            this.getDuration(),
            this.getMoveDistance(),
            this.getDamage(),
            this.getStun(),
            this.getHitboxSize(),
            this.getKnockback(),
            this.getOffset(),
            this.getEffectDuration()
         )
      );
   }

   public int getEffectDuration() {
      return this.effectDuration;
   }

   public static class Type extends AbstractSimpleAttack.Type<OverclockAttack<?>> {
      public static final OverclockAttack.Type INSTANCE = new OverclockAttack.Type();

      protected RecordCodecBuilder<OverclockAttack<?>, Integer> effectDuration() {
         return Codec.INT.fieldOf("effectDuration").forGetter(OverclockAttack::getEffectDuration);
      }

      @NotNull
      @Override
      protected App<Mu<OverclockAttack<?>>, OverclockAttack<?>> buildCodec(Instance<OverclockAttack<?>> instance) {
         return instance.group(
               this.extras(),
               this.attackExtras(),
               this.cooldown(),
               this.windup(),
               this.duration(),
               this.moveDistance(),
               this.damage(),
               this.stun(),
               this.hitboxSize(),
               this.knockback(),
               this.offset(),
               this.effectDuration()
            )
            .apply(instance, this.applyAttackExtras(OverclockAttack::new));
      }
   }
}
