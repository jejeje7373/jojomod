package net.arna.jcraft.common.attack.moves.killerqueen;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.Attacks;
import net.arna.jcraft.api.MoveSelectionResult;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.attack.moves.AbstractSimpleAttack;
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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;

public final class KQDetonateAttack<A extends StandEntity<? extends A, ?>> extends AbstractMove<KQDetonateAttack<A>, A> {
   public KQDetonateAttack(int cooldown, int windup, int duration, float moveDistance) {
      super(cooldown, windup, duration, moveDistance);
   }

   @NotNull
   @Override
   public MoveType<KQDetonateAttack<A>> getMoveType() {
      return KQDetonateAttack.Type.INSTANCE.cast();
   }

   @NonNull
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      CommonBombTrackerComponent.BombData bombData = JComponentPlatformUtils.getBombTracker(user).getMainBomb();
      Entity bombEntity = bombData.bombEntity;
      Vec3 bombPos = bombData.getBombPos();
      if (bombPos != null) {
         if (bombEntity != null && !(bombEntity instanceof LivingEntity)) {
            bombEntity.discard();
         }

         explode(attacker, user, bombPos);
      }

      bombData.reset();
      return Set.of();
   }

   public MoveSelectionResult specificMoveSelectionCriterion(
      A attacker,
      LivingEntity mob,
      LivingEntity target,
      int stunTicks,
      int enemyMoveStun,
      double distance,
      StandEntity<?, ?> enemyStand,
      AbstractMove<?, ?> enemyAttack
   ) {
      Vec3 bombPos = JComponentPlatformUtils.getBombTracker(mob).getMainBomb().getBombPos();
      return bombPos != null && target.distanceToSqr(bombPos) < 9.0 ? MoveSelectionResult.USE : MoveSelectionResult.STOP;
   }

   @NonNull
   protected KQDetonateAttack<A> getThis() {
      return this;
   }

   @NonNull
   public KQDetonateAttack<A> copy() {
      return this.copyExtras(new KQDetonateAttack<>(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance()));
   }

   public static void explode(StandEntity<?, ?> stand, Entity user, Vec3 pos) {
      explode(stand, user, pos, 11.0F, 4.4);
   }

   public static void explode(StandEntity<?, ?> stand, Entity user, Vec3 pos, float damage, double hitboxSize) {
      ServerLevel serverWorld = (ServerLevel)stand.level();
      JCraft.createParticle(serverWorld, pos.x, pos.y, pos.z, JParticleType.BOOM);
      JUtils.serverPlaySound((SoundEvent)JSoundRegistry.KQ_EXPLODE.get(), serverWorld, pos, 96.0);
      DamageSource damageSource = JDamageSources.stand(stand);

      for (LivingEntity living : AbstractSimpleAttack.findHits(stand, pos, hitboxSize, damageSource)) {
         Vec3 kbVec = living.getEyePosition().subtract(pos).normalize();
         Attacks.damageLogic(stand.level(), living, kbVec, 2, 3, true, damage, false, 4, damageSource, user, null);
         living.addEffect(new MobEffectInstance((MobEffect)JStatusRegistry.KNOCKDOWN.get(), 35, 0, true, false));
      }
   }

   public static class Type extends AbstractMove.Type<KQDetonateAttack<?>> {
      public static final KQDetonateAttack.Type INSTANCE = new KQDetonateAttack.Type();

      @NonNull
      @Override
      protected App<Mu<KQDetonateAttack<?>>, KQDetonateAttack<?>> buildCodec(Instance<KQDetonateAttack<?>> instance) {
         return this.baseDefault(instance, KQDetonateAttack::new);
      }
   }
}
