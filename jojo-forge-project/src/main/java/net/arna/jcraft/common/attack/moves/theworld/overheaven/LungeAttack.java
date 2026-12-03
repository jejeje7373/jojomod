package net.arna.jcraft.common.attack.moves.theworld.overheaven;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import lombok.NonNull;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractSimpleAttack;
import net.arna.jcraft.api.stand.StandEntity;

public final class LungeAttack<A extends StandEntity<? extends A, ?>> extends AbstractSimpleAttack<LungeAttack<A>, A> {
   private final float originalMoveDistance;
   private final int beginMoveStun;
   private final int endMoveStun;

   public LungeAttack(
      int cooldown,
      int windup,
      int duration,
      float moveDistance,
      float damage,
      int stun,
      float hitboxSize,
      float knockback,
      float offset,
      int beginMoveStun,
      int endMoveStun
   ) {
      super(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset);
      this.originalMoveDistance = moveDistance;
      this.beginMoveStun = beginMoveStun;
      this.endMoveStun = endMoveStun;
      if (endMoveStun >= beginMoveStun) {
         throw new IllegalStateException("End movestun must be smaller than starting!");
      } else {
         this.ranged = true;
      }
   }

   @NonNull
   @Override
   public MoveType<LungeAttack<A>> getMoveType() {
      return LungeAttack.Type.INSTANCE.cast();
   }

   public void onInitiate(A attacker) {
      super.onInitiate(attacker);
      this.withMoveDistance(this.originalMoveDistance);
   }

   public void activeTick(A attacker, int moveStun) {
      super.activeTick(attacker, moveStun);
      if (moveStun > this.endMoveStun && moveStun <= this.beginMoveStun) {
         this.withMoveDistance(this.getMoveDistance() + 0.15F);
      }
   }

   @NonNull
   protected LungeAttack<A> getThis() {
      return this;
   }

   @NonNull
   public LungeAttack<A> copy() {
      return this.copyExtras(
         new LungeAttack<>(
            this.getCooldown(),
            this.getWindup(),
            this.getDuration(),
            this.originalMoveDistance,
            this.getDamage(),
            this.getStun(),
            this.getHitboxSize(),
            this.getKnockback(),
            this.getOffset(),
            this.beginMoveStun,
            this.endMoveStun
         )
      );
   }

   public int getBeginMoveStun() {
      return this.beginMoveStun;
   }

   public int getEndMoveStun() {
      return this.endMoveStun;
   }

   public static class Type extends AbstractSimpleAttack.Type<LungeAttack<?>> {
      public static final LungeAttack.Type INSTANCE = new LungeAttack.Type();

      @NonNull
      @Override
      protected App<Mu<LungeAttack<?>>, LungeAttack<?>> buildCodec(Instance<LungeAttack<?>> instance) {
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
               Codec.INT.fieldOf("begin_move_stun").forGetter(LungeAttack::getBeginMoveStun),
               Codec.INT.fieldOf("end_move_stun").forGetter(LungeAttack::getEndMoveStun)
            )
            .apply(instance, this.applyAttackExtras(LungeAttack::new));
      }
   }
}
