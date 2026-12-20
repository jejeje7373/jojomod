package net.arna.jcraft.common.attack.moves.silverchariot;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import lombok.NonNull;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractChargeAttack;
import net.arna.jcraft.api.attack.moves.AbstractSimpleAttack;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.common.entity.stand.SilverChariotEntity;
import net.minecraft.world.phys.Vec3;

public final class SCChargeAttack extends AbstractChargeAttack<SCChargeAttack, SilverChariotEntity, SilverChariotEntity.State> {
   private Vec3 lookDir;

   public SCChargeAttack(int cooldown, int windup, int duration, float moveDistance, float damage, int stun, float hitboxSize, float knockback, float offset) {
      super(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset, SilverChariotEntity.State.P_CHARGE_HIT);
   }

   @NonNull
   @Override
   public MoveType<SCChargeAttack> getMoveType() {
      return SCChargeAttack.Type.INSTANCE;
   }

   @Override
   public void onInitiate(SilverChariotEntity attacker) {
      super.onInitiate(attacker);
      if (attacker != null && attacker.hasUser()) {
         this.lookDir = attacker.getUserOrThrow().getLookAngle();
      } else if (attacker != null) {
         this.lookDir = getRotVec(attacker);
      }
   }

   @Override
   protected Vec3 advanceChargePos(StandEntity<?, ?> attacker, float moveDistance, int windupPoint) {
      Vec3 dir = this.lookDir;
      if (dir == null) {
         dir = attacker.hasUser() ? attacker.getUserOrThrow().getLookAngle() : getRotVec(attacker);
         this.lookDir = dir;
      }
      int safeWindup = Math.max(1, windupPoint);
      return attacker.position().add(dir.scale((double)(moveDistance / (float)safeWindup)));
   }

   @NonNull
   protected SCChargeAttack getThis() {
      return this;
   }

   @NonNull
   public SCChargeAttack copy() {
      return this.copyExtras(
         new SCChargeAttack(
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

   public Vec3 getLookDir() {
      return this.lookDir;
   }

   public void setLookDir(Vec3 lookDir) {
      this.lookDir = lookDir;
   }

   public static class Type extends AbstractSimpleAttack.Type<SCChargeAttack> {
      public static final SCChargeAttack.Type INSTANCE = new SCChargeAttack.Type();

      @NonNull
      @Override
      protected App<Mu<SCChargeAttack>, SCChargeAttack> buildCodec(Instance<SCChargeAttack> instance) {
         return this.attackDefault(instance, SCChargeAttack::new);
      }
   }
}
