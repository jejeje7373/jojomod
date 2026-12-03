package net.arna.jcraft.common.attack.moves.magiciansred;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import lombok.NonNull;
import net.arna.jcraft.api.Attacks;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.component.living.CommonHitPropertyComponent;
import net.arna.jcraft.api.registry.JStatusRegistry;
import net.arna.jcraft.api.splatter.JSplatterManager;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.common.entity.damage.JDamageSources;
import net.arna.jcraft.common.network.s2c.ServerChannelFeedbackPacket;
import net.arna.jcraft.common.splatter.GasolineSplatter;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class CrossfireHurricaneAttack<A extends StandEntity<? extends A, ?>> extends AbstractMove<CrossfireHurricaneAttack<A>, A> {
   private int hurricaneTime = 0;
   private Vec3 hurricanePos = Vec3.ZERO;

   public CrossfireHurricaneAttack(int cooldown, int windup, int duration, float moveDistance) {
      super(cooldown, windup, duration, moveDistance);
   }

   @NonNull
   @Override
   public MoveType<CrossfireHurricaneAttack<A>> getMoveType() {
      return CrossfireHurricaneAttack.Type.INSTANCE.cast();
   }

   public void tick(A attacker) {
      this.tickHurricane(attacker);
   }

   @NonNull
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      this.hurricaneTime = 50;
      this.hurricanePos = attacker.position();
      return Set.of();
   }

   public void tickHurricane(A stand) {
      LivingEntity user = stand.getUserOrThrow();
      Entity vehicle = user.getVehicle();
      Level world = stand.level();
      if (stand.tickCount % 4 == 0 && this.hurricaneTime > 0) {
         this.hurricaneTime--;
         Predicate<Entity> selector = EntitySelector.NO_CREATIVE_OR_SPECTATOR.and(e -> e != vehicle && e != stand && e != user);
         List<LivingEntity> nearbyEnts = world.getEntitiesOfClass(
            LivingEntity.class, new AABB(this.hurricanePos.add(32.0, 32.0, 32.0), this.hurricanePos.subtract(32.0, 32.0, 32.0)), selector
         );
         if (!nearbyEnts.isEmpty()) {
            Vec3 avgPos = Vec3.ZERO;

            for (LivingEntity livingEntity : nearbyEnts) {
               avgPos = avgPos.add(livingEntity.getEyePosition());
            }

            avgPos = avgPos.scale(1.0 / (double)nearbyEnts.size());
            this.hurricanePos = this.hurricanePos.add(avgPos.subtract(this.hurricanePos).normalize().scale(0.5));
         }

         if (!world.isClientSide()) {
            JSplatterManager.get(world).getHit(this.hurricanePos, s -> s instanceof GasolineSplatter).forEach(s -> ((GasolineSplatter)s).lightOnFire());
         }

         for (LivingEntity living : world.getEntitiesOfClass(
            LivingEntity.class, new AABB(this.hurricanePos.add(2.5, 1.0, 2.5), this.hurricanePos.subtract(2.5, 1.0, 2.5)), selector
         )) {
            LivingEntity target = JUtils.getUserIfStand(living);
            if (this.hurricaneTime > 1) {
               Attacks.damageLogic(
                  world,
                  target,
                  new Vec3(Math.sin((double)stand.tickCount / 10.0) * 3.0, 0.0, Math.cos((double)stand.tickCount / 10.0) * 3.0),
                  10,
                  1,
                  false,
                  0.5F,
                  true,
                  5,
                  JDamageSources.stand(stand),
                  user,
                  CommonHitPropertyComponent.HitAnimation.MID
               );
               if (this.hurricaneTime > 15) {
                  this.hurricaneTime = 15;
               }
            } else {
               target.addEffect(new MobEffectInstance((MobEffect)JStatusRegistry.KNOCKDOWN.get(), 20, 0));
            }
         }

         FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
         buf.writeShort(10);
         buf.writeDouble(this.hurricanePos.x);
         buf.writeDouble(this.hurricanePos.y);
         buf.writeDouble(this.hurricanePos.z);
         ServerChannelFeedbackPacket.send(JUtils.around((ServerLevel)world, this.hurricanePos, 128.0), buf);
      }
   }

   @NonNull
   protected CrossfireHurricaneAttack<A> getThis() {
      return this;
   }

   @NonNull
   public CrossfireHurricaneAttack<A> copy() {
      return this.copyExtras(new CrossfireHurricaneAttack<>(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance()));
   }

   public static class Type extends AbstractMove.Type<CrossfireHurricaneAttack<?>> {
      public static final CrossfireHurricaneAttack.Type INSTANCE = new CrossfireHurricaneAttack.Type();

      @NonNull
      @Override
      protected App<Mu<CrossfireHurricaneAttack<?>>, CrossfireHurricaneAttack<?>> buildCodec(Instance<CrossfireHurricaneAttack<?>> instance) {
         return this.baseDefault(instance, CrossfireHurricaneAttack::new);
      }
   }
}
