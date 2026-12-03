package net.arna.jcraft.common.attack.moves.hamon;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectIterator;
import it.unimi.dsi.fastutil.objects.ObjectSet;
import it.unimi.dsi.fastutil.objects.Object2IntMap.Entry;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.AttackData;
import net.arna.jcraft.api.Attacks;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.enums.StunType;
import net.arna.jcraft.api.attack.moves.AbstractSimpleAttack;
import net.arna.jcraft.api.component.living.CommonHamonComponent;
import net.arna.jcraft.api.component.living.CommonHitPropertyComponent;
import net.arna.jcraft.api.registry.JParticleTypeRegistry;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.api.registry.JStatusRegistry;
import net.arna.jcraft.common.spec.HamonSpec;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.Vec3;

public class SendoAttack extends AbstractSimpleAttack<SendoAttack, HamonSpec> {
   public static final float CHARGE_COST = 6.7F;
   private static final int AFTERSHOCK_DELAY = 30;
   private final Object2IntMap<LivingEntity> aftershockTimers = new Object2IntOpenHashMap(4);

   public SendoAttack(int cooldown, int windup, int duration, float moveDistance, float damage, int stun, float hitboxSize, float knockback, float offset) {
      super(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset);
   }

   @NonNull
   @Override
   public MoveType<SendoAttack> getMoveType() {
      return SendoAttack.Type.INSTANCE;
   }

   public void onInitiate(HamonSpec attacker) {
      super.onInitiate(attacker);
      attacker.drainCharge(6.7F);
      attacker.setUseHamonNext(false);
   }

   public void tick(HamonSpec attacker) {
      super.tick(attacker);
      ObjectSet<Entry<LivingEntity>> entrySet = this.aftershockTimers.object2IntEntrySet();
      ObjectIterator var3 = entrySet.iterator();

      while (var3.hasNext()) {
         Entry<LivingEntity> entry = (Entry<LivingEntity>)var3.next();
         LivingEntity entity = (LivingEntity)entry.getKey();
         int time = entry.getIntValue() - 1;
         this.aftershockTimers.replace(entity, time);
         if (time == 0) {
            ServerLevel level = (ServerLevel)entity.level();
            entity.removeEffect((MobEffect)JStatusRegistry.KNOCKDOWN.get());
            Attacks.damageLogic(
               level,
               entity,
               new AttackData(
                  Vec3.ZERO,
                  10,
                  StunType.BURSTABLE.ordinal(),
                  false,
                  3.0F,
                  true,
                  3,
                  level.damageSources().indirectMagic(attacker.user, null),
                  attacker.user,
                  CommonHitPropertyComponent.HitAnimation.CRUSH,
                  null,
                  false,
                  false
               )
            );
            ClientboundLevelParticlesPacket packet = new ClientboundLevelParticlesPacket(
               (SimpleParticleType)JParticleTypeRegistry.HAMON_SPARK.get(),
               false,
               entity.getX(),
               entity.getY(),
               entity.getZ(),
               1.0F,
               1.0F,
               1.0F,
               0.2F,
               10
            );

            for (ServerPlayer tracker : JUtils.tracking(entity)) {
               tracker.connection.send(packet);
            }
         }
      }

      entrySet.removeIf(entryx -> entryx.getIntValue() <= 0);
   }

   @NonNull
   public Set<LivingEntity> perform(HamonSpec attacker, LivingEntity user) {
      Set<LivingEntity> targets = super.perform(attacker, user);

      for (LivingEntity target : targets) {
         this.aftershockTimers.put(target, 30);
         target.addEffect(new MobEffectInstance((MobEffect)JStatusRegistry.KNOCKDOWN.get(), 40, 0, true, false));
         target.playSound((SoundEvent)JSoundRegistry.HAMON_CRACKLES.get(), 1.0F, 1.0F);
      }

      if (JUtils.getSpec(user) instanceof HamonSpec hamonSpec) {
         for (LivingEntity target : targets) {
            hamonSpec.processTarget(target);
            if (user instanceof ServerPlayer) {
               ServerPlayer player = (ServerPlayer)user;
               if (target instanceof Enemy) {
                  CommonHamonComponent hamon = JComponentPlatformUtils.getHamon(player);
                  if (!this.isAerialVariant() && !this.isCrouchingVariant()) {
                     hamon.setLastSendoed(target.getUUID());
                  } else if (this.isAerialVariant()) {
                     hamon.setLastSendoAired(target.getUUID());
                  }
               }
            }
         }
      }

      return targets;
   }

   @NonNull
   protected SendoAttack getThis() {
      return this;
   }

   @NonNull
   public SendoAttack copy() {
      return this.copyExtras(
         new SendoAttack(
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

   public static class Type extends AbstractSimpleAttack.Type<SendoAttack> {
      public static final SendoAttack.Type INSTANCE = new SendoAttack.Type();

      @NonNull
      @Override
      protected App<Mu<SendoAttack>, SendoAttack> buildCodec(Instance<SendoAttack> instance) {
         return this.attackDefault(instance, SendoAttack::new);
      }
   }
}
