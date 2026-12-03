package net.arna.jcraft.common.attack.moves.thefool;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractSimpleAttack;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.common.entity.stand.TheFoolEntity;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

public final class SlamAttack extends AbstractSimpleAttack<SlamAttack, TheFoolEntity> {
   private int variant = 0;

   public SlamAttack(int cooldown, int windup, int duration, float moveDistance, float damage, int stun, float hitboxSize, float knockback, float offset) {
      super(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset);
   }

   @NonNull
   @Override
   public MoveType<SlamAttack> getMoveType() {
      return SlamAttack.Type.INSTANCE;
   }

   public void activeTick(TheFoolEntity attacker, int moveStun) {
      super.activeTick(attacker, moveStun);
      if (this.variant != 1) {
         attacker.setQueuedMove(null);
      }
   }

   @NonNull
   public Set<LivingEntity> perform(TheFoolEntity attacker, LivingEntity user) {
      Set<LivingEntity> targets = super.perform(attacker, user);
      attacker.playSound((SoundEvent)JSoundRegistry.IMPACT_11.get(), 1.0F, 1.0F);
      switch (this.variant) {
         case 2:
            Vec3 leftVec = user.getLookAngle().yRot(1.75F);

            for (int i = 0; i < 8; i++) {
               leftVec = leftVec.yRot(-0.392699F).normalize();
               TheFoolEntity.createFoolishSand(
                  attacker.level(), attacker, attacker.blockPosition(), new Vec3(leftVec.x / 4.0, 0.25, leftVec.z / 4.0)
               );
            }
            break;
         case 3:
            Vec3 rotVec = user.getLookAngle();

            for (double i = 0.0; i < 7.0; i++) {
               for (double y = 0.0; y < i; y++) {
                  double hDiv = 4.5 * (1.0 + y / i);
                  TheFoolEntity.createFoolishSand(
                     attacker.level(),
                     attacker,
                     attacker.blockPosition(),
                     new Vec3(rotVec.x * Math.sqrt(i) / hDiv, y / 4.3, rotVec.z * Math.sqrt(i) / hDiv)
                  );
               }
            }
      }

      return targets;
   }

   @NonNull
   protected SlamAttack getThis() {
      return this;
   }

   @NonNull
   public SlamAttack copy() {
      return this.copyExtras(
         new SlamAttack(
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

   public void setVariant(int variant) {
      this.variant = variant;
   }

   public static class Type extends AbstractSimpleAttack.Type<SlamAttack> {
      public static final SlamAttack.Type INSTANCE = new SlamAttack.Type();

      @NonNull
      @Override
      protected App<Mu<SlamAttack>, SlamAttack> buildCodec(Instance<SlamAttack> instance) {
         return this.attackDefault(instance, SlamAttack::new);
      }
   }
}
