package net.arna.jcraft.common.attack.moves.starplatinum.theworld;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.List;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractSimpleAttack;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.common.attack.moves.shared.TimeSkipMove;
import net.minecraft.commands.arguments.EntityAnchorArgument.Anchor;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

public class TimeStrikeAttack<A extends IAttacker<? extends A, ?>> extends AbstractSimpleAttack<TimeStrikeAttack<A>, A> {
   private boolean turnAround = false;

   public TimeStrikeAttack(int cooldown, int windup, int duration, float moveDistance, float damage, int stun, float hitboxSize, float knockback, float offset) {
      super(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset);
   }

   @NonNull
   @Override
   public MoveType<TimeStrikeAttack<A>> getMoveType() {
      return TimeStrikeAttack.Type.INSTANCE.cast();
   }

   @Override
   public void onInitiate(A attacker) {
      super.onInitiate(attacker);
      LivingEntity user = attacker.getUser();
      if (user != null) {
         this.turnAround = user.isShiftKeyDown();
      }
   }

   @Override
   public void activeTick(A attacker, int moveStun) {
      super.activeTick(attacker, moveStun);
      if (moveStun == 7) {
         LivingEntity user = attacker.getUserOrThrow();
         Vec3 prevPos = user.getEyePosition();
         TimeSkipMove.doTimeSkip(attacker, user, 2.5, List.of((SoundEvent)JSoundRegistry.STAR_PLATINUM_TIMESKIP.get()));
         if (this.turnAround) {
            user.lookAt(Anchor.EYES, prevPos);
         }
      }
   }

   @NonNull
   protected TimeStrikeAttack<A> getThis() {
      return this;
   }

   @NonNull
   public TimeStrikeAttack<A> copy() {
      return this.copyExtras(
         new TimeStrikeAttack<>(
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

   public static class Type extends AbstractSimpleAttack.Type<TimeStrikeAttack<?>> {
      public static final TimeStrikeAttack.Type INSTANCE = new TimeStrikeAttack.Type();

      @NonNull
      @Override
      protected App<Mu<TimeStrikeAttack<?>>, TimeStrikeAttack<?>> buildCodec(Instance<TimeStrikeAttack<?>> instance) {
         return this.attackDefault(instance, TimeStrikeAttack::new);
      }
   }
}
