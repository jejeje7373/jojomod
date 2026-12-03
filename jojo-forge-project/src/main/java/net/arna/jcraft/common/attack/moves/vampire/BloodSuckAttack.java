package net.arna.jcraft.common.attack.moves.vampire;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import java.lang.ref.WeakReference;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.JRegistries;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.attack.moves.AbstractSpecGrabAttack;
import net.arna.jcraft.api.registry.JStatRegistry;
import net.arna.jcraft.common.spec.VampireSpec;
import net.arna.jcraft.common.spec.VampireSpec.State;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;

public final class BloodSuckAttack extends AbstractSpecGrabAttack<BloodSuckAttack, VampireSpec, State> {
   private final boolean alternative;

   public BloodSuckAttack(
      int cooldown,
      int windup,
      int duration,
      float moveDistance,
      float damage,
      int stun,
      float hitboxSize,
      float knockback,
      float offset,
      AbstractMove hitMove,
      int grabDuration,
      double grabOffset,
      boolean alternative
   ) {
      super(
         cooldown,
         windup,
         duration,
         moveDistance,
         damage,
         stun,
         hitboxSize,
         knockback,
         offset,
         hitMove,
         alternative ? State.FEEDING_BLOODSUCK_HIT : State.BLOODSUCK_HIT,
         grabDuration,
         grabOffset
      );
      this.alternative = alternative;
   }

   @NotNull
   public MoveType getMoveType() {
      return BloodSuckAttack.Type.INSTANCE;
   }

   public void performHook(VampireSpec attacker, Set targets, Set boxes, DamageSource damageSource, Vec3 forwardPos, Vec3 rotationVector) {
      if (!targets.isEmpty()) {
         if (this.getHitMove() instanceof BloodSuckHitsAttack bloodSuckHitsAttack) {
            bloodSuckHitsAttack.setTarget(new WeakReference((LivingEntity)targets.stream().findFirst().get()));
         }

         if (attacker != null && attacker.getUser() instanceof Player player && !player.level().isClientSide()) {
            player.awardStat((ResourceLocation)JStatRegistry.BLOOD_SUCKED.get());
         }
      }
   }

   @NonNull
   protected BloodSuckAttack getThis() {
      return this;
   }

   @NonNull
   public BloodSuckAttack copy() {
      return (BloodSuckAttack)this.copyExtras(
         new BloodSuckAttack(
            this.getCooldown(),
            this.getWindup(),
            this.getDuration(),
            this.getMoveDistance(),
            this.getDamage(),
            this.getStun(),
            this.getHitboxSize(),
            this.getKnockback(),
            this.getOffset(),
            this.getHitMove(),
            this.getGrabDuration(),
            this.getGrabOffset(),
            this.isAlternative()
         )
      );
   }

   public boolean isAlternative() {
      return this.alternative;
   }

   public static class Type extends AbstractSpecGrabAttack.Type<BloodSuckAttack> {
      public static final BloodSuckAttack.Type INSTANCE = new BloodSuckAttack.Type();

      protected RecordCodecBuilder<BloodSuckAttack, AbstractMove<?, VampireSpec>> hitMove() {
         return JRegistries.MOVE_CODEC.fieldOf("hit_move").<AbstractMove<?, VampireSpec>>xmap(m -> (AbstractMove<?, VampireSpec>)m, m -> (AbstractMove<?, ?>)m).forGetter(m -> (AbstractMove<?, VampireSpec>)m.getHitMove());
      }

      protected RecordCodecBuilder<BloodSuckAttack, Boolean> alternative() {
         return Codec.BOOL.fieldOf("is_alternative").forGetter(BloodSuckAttack::isAlternative);
      }

      @NotNull
      protected App<com.mojang.serialization.codecs.RecordCodecBuilder.Mu<BloodSuckAttack>, BloodSuckAttack> buildCodec(Instance<BloodSuckAttack> instance) {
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
               this.hitMove(),
               this.grabDuration(),
               this.grabOffset(),
               this.alternative()
            )
            .apply(instance, this.applyAttackExtras(BloodSuckAttack::new));
      }
   }
}
