package net.arna.jcraft.common.attack.moves.hamon;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractSimpleAttack;
import net.arna.jcraft.api.component.living.CommonHamonComponent;
import net.arna.jcraft.api.registry.JAdvancementTriggerRegistry;
import net.arna.jcraft.common.spec.HamonSpec;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;

public final class ZoomPunchAttack extends AbstractSimpleAttack<ZoomPunchAttack, HamonSpec> {
   public static final float CHARGE_COST = 6.7F;

   public ZoomPunchAttack(int cooldown, int windup, int duration, float moveDistance, float damage, int stun, float hitboxSize, float knockback, float offset) {
      super(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset);
   }

   @NonNull
   @Override
   public MoveType<ZoomPunchAttack> getMoveType() {
      return ZoomPunchAttack.Type.INSTANCE;
   }

   public void onInitiate(HamonSpec attacker) {
      super.onInitiate(attacker);
      attacker.drainCharge(6.7F);
      attacker.setUseHamonNext(false);
      float pitch = attacker.user.getXRot();
      if (pitch <= -20.0F) {
         this.withOffset(-0.5F);
         attacker.setAnimation("hm.zp.hi", 24, 1.0F);
      } else if (pitch >= 20.0F) {
         this.withOffset(0.5F);
         attacker.setAnimation("hm.zp.lo", 24, 1.0F);
      } else {
         this.withOffset(0.0F);
         attacker.setAnimation("hm.zp.mi", 24, 1.0F);
      }
   }

   public void tick(HamonSpec attacker) {
      super.tick(attacker);
      if (attacker.getCurrentMove() instanceof ZoomPunchAttack) {
         int moveStun = attacker.getMoveStun();
         if (moveStun == 13 || moveStun == 12) {
            JUtils.addVelocity(attacker.user, attacker.user.getLookAngle().scale(0.2));
         }
      }
   }

   @NonNull
   public Set<LivingEntity> perform(HamonSpec attacker, LivingEntity user) {
      Set<LivingEntity> targets = super.perform(attacker, user);
      if (JUtils.getSpec(user) instanceof HamonSpec hamonSpec) {
         for (LivingEntity target : targets) {
            hamonSpec.processTarget(target);
            if (user instanceof ServerPlayer) {
               ServerPlayer player = (ServerPlayer)user;
               if (target instanceof Enemy) {
                  JAdvancementTriggerRegistry.HAMON3.trigger(player);
                  CommonHamonComponent hamon = JComponentPlatformUtils.getHamon(player);
                  if (player.getServer() != null) {
                     hamon.setLastZoomPunched(target.getUUID());
                  }
               }
            }
         }
      }

      return targets;
   }

   @NonNull
   protected ZoomPunchAttack getThis() {
      return this;
   }

   @NonNull
   public ZoomPunchAttack copy() {
      return this.copyExtras(
         new ZoomPunchAttack(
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

   public static class Type extends AbstractSimpleAttack.Type<ZoomPunchAttack> {
      public static final ZoomPunchAttack.Type INSTANCE = new ZoomPunchAttack.Type();

      @NonNull
      @Override
      protected App<Mu<ZoomPunchAttack>, ZoomPunchAttack> buildCodec(Instance<ZoomPunchAttack> instance) {
         return this.attackDefault(instance, ZoomPunchAttack::new);
      }
   }
}
