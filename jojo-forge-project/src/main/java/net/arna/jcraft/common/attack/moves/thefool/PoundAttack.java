package net.arna.jcraft.common.attack.moves.thefool;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.enums.MoveClass;
import net.arna.jcraft.api.attack.moves.AbstractSimpleAttack;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.common.entity.stand.TheFoolEntity;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

public final class PoundAttack extends AbstractSimpleAttack<PoundAttack, TheFoolEntity> {
   public PoundAttack(int cooldown, int windup, int duration, float moveDistance, float damage, int stun, float hitboxSize, float knockback, float offset) {
      super(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset);
   }

   @NonNull
   @Override
   public MoveType<PoundAttack> getMoveType() {
      return PoundAttack.Type.INSTANCE;
   }

   @NonNull
   public Set<LivingEntity> perform(TheFoolEntity attacker, LivingEntity user) {
      Set<LivingEntity> targets = super.perform(attacker, user);

      for (LivingEntity target : targets) {
         Vec3 vel = target.getDeltaMovement();
         target.setDeltaMovement(vel.x, attacker.getMoveStun() > 14 ? 0.5 : -1.0, vel.y);
         target.hurtMarked = true;
      }

      return targets;
   }

   public boolean onInitMove(TheFoolEntity attacker, MoveClass moveClass) {
      if (attacker.getMoveStun() > 11) {
         return false;
      } else {
         switch (moveClass) {
            case SPECIAL1:
               this.initSlam(attacker, 1);
               break;
            case SPECIAL2:
               this.initSlam(attacker, 2);
               break;
            case SPECIAL3:
               this.initSlam(attacker, 3);
               break;
            default:
               return false;
         }

         return true;
      }
   }

   private void initSlam(TheFoolEntity attacker, int type) {
      SlamAttack slam = TheFoolEntity.SLAM.copy();
      slam.setVariant(type);
      attacker.setMove(slam, TheFoolEntity.State.POUND_DOWN);
      attacker.playSound((SoundEvent)JSoundRegistry.FOOL_BARK1.get(), 1.0F, 1.0F);
   }

   @NonNull
   protected PoundAttack getThis() {
      return this;
   }

   @NonNull
   public PoundAttack copy() {
      return this.copyExtras(
         new PoundAttack(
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

   public static class Type extends AbstractSimpleAttack.Type<PoundAttack> {
      public static final PoundAttack.Type INSTANCE = new PoundAttack.Type();

      @NonNull
      @Override
      protected App<Mu<PoundAttack>, PoundAttack> buildCodec(Instance<PoundAttack> instance) {
         return this.attackDefault(instance, PoundAttack::new);
      }
   }
}
