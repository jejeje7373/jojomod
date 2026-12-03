package net.arna.jcraft.common.attack.moves.shadowtheworld;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.AttackData;
import net.arna.jcraft.api.Attacks;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.component.living.CommonHitPropertyComponent;
import net.arna.jcraft.api.component.world.CommonShockwaveHandlerComponent;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.api.registry.JStatusRegistry;
import net.arna.jcraft.common.entity.stand.ShadowTheWorldEntity;
import net.arna.jcraft.common.util.JParticleType;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public class ImpalingThrustAttack extends AbstractMove<ImpalingThrustAttack, ShadowTheWorldEntity> {
   public ImpalingThrustAttack(int cooldown, int windup, int duration, float moveDistance) {
      super(cooldown, windup, duration, moveDistance);
   }

   @NonNull
   @Override
   public MoveType<ImpalingThrustAttack> getMoveType() {
      return ImpalingThrustAttack.Type.INSTANCE;
   }

   @NonNull
   public Set<LivingEntity> perform(ShadowTheWorldEntity attacker, LivingEntity user) {
      ServerLevel world = (ServerLevel)attacker.level();
      CommonShockwaveHandlerComponent shockwaveHandler = JComponentPlatformUtils.getShockwaveHandler(world);
      boolean unblockable = this.getChargeTime() >= 30;
      Vec3 start = user.getEyePosition();
      Vec3 end = user.getEyePosition().add(user.getLookAngle().scale(8.0));
      HitResult hitResult = world.clip(new ClipContext(start, end, Block.COLLIDER, Fluid.NONE, user));
      Vec3 pos2 = hitResult.getLocation();
      Vec3 towardsVec = pos2.subtract(start);
      DamageSource playerSource = world.damageSources().mobAttack(user);
      user.teleportToWithTicket(pos2.x, pos2.y, pos2.z);
      double count = (double)Math.round(start.distanceTo(pos2));
      boolean hitAny = false;
      Set<LivingEntity> processed = new HashSet<>();

      for (int i = 0; (double)i < count; i++) {
         Vec3 curPos = start.add(towardsVec.scale((double)i / count));
         if (i % 3 == 0) {
            shockwaveHandler.addShockwave(curPos, towardsVec, 2.25F);
         }

         Vec3 vec1 = curPos.add(-1.0, -1.0, -1.0);
         Vec3 vec2 = curPos.add(1.0, 1.0, 1.0);
         JUtils.displayHitbox(world, vec1, vec2);
         List<LivingEntity> hurt = world.getEntitiesOfClass(LivingEntity.class, new AABB(vec1, vec2), EntitySelector.NO_CREATIVE_OR_SPECTATOR.and(e -> e != attacker && e != user));
         hurt.removeIf(processed::contains);
         if (processed.addAll(hurt)) {
            hitAny = true;
            JCraft.createParticle(
               world,
               curPos.x + attacker.getRandom().nextGaussian(),
               curPos.y + attacker.getRandom().nextGaussian(),
               curPos.z + attacker.getRandom().nextGaussian(),
               JParticleType.HIT_SPARK_2
            );

            for (LivingEntity ent : hurt) {
               LivingEntity target = JUtils.getUserIfStand(ent);
               AttackData attackData = new AttackData(
                  target.position().subtract(curPos).normalize(),
                  10 + attacker.getDesummonTime(),
                  3,
                  unblockable,
                  8.0F,
                  true,
                  12,
                  playerSource,
                  user,
                  CommonHitPropertyComponent.HitAnimation.LAUNCH,
                  null,
                  true,
                  unblockable,
                  true
               );
               Attacks.damageLogic(world, target, attackData);
               target.addEffect(new MobEffectInstance((MobEffect)JStatusRegistry.KNOCKDOWN.get(), 35, 0, true, false));
            }
         }
      }

      if (hitAny) {
         attacker.playSound((SoundEvent)JSoundRegistry.IMPACT_1.get(), 1.0F, 1.0F);
      }

      attacker.playSound((SoundEvent)JSoundRegistry.TIME_SKIP.get(), 1.0F, 1.0F);
      attacker.playSound((SoundEvent)JSoundRegistry.STW_ZAP.get(), 1.0F, 1.0F);
      return Set.of();
   }

   @NonNull
   protected ImpalingThrustAttack getThis() {
      return this;
   }

   @NonNull
   public ImpalingThrustAttack copy() {
      return this.copyExtras(new ImpalingThrustAttack(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance()));
   }

   public static class Type extends AbstractMove.Type<ImpalingThrustAttack> {
      public static final ImpalingThrustAttack.Type INSTANCE = new ImpalingThrustAttack.Type();

      @NonNull
      @Override
      protected App<Mu<ImpalingThrustAttack>, ImpalingThrustAttack> buildCodec(Instance<ImpalingThrustAttack> instance) {
         return this.baseDefault(instance, ImpalingThrustAttack::new);
      }
   }
}
