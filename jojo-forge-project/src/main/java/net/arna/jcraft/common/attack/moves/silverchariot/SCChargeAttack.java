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

   public void onInitiate(SilverChariotEntity attacker) {
      // $VF: Couldn't be decompiled
      // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
      // java.lang.StackOverflowError
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.InvocationExprent.lambda$isMappingInBounds$19(InvocationExprent.java:1648)
      //
      // Bytecode:
      // 00: aload 0
      // 01: aload 1
      // 02: invokespecial net/arna/jcraft/api/attack/moves/AbstractChargeAttack.onInitiate (Lnet/arna/jcraft/api/attack/IAttacker;)V
      // 05: aload 0
      // 06: aload 1
      // 07: invokevirtual net/arna/jcraft/common/entity/stand/SilverChariotEntity.getUserOrThrow ()Lnet/minecraft/world/entity/LivingEntity;
      // 0a: invokevirtual net/minecraft/world/entity/LivingEntity.getLookAngle ()Lnet/minecraft/world/phys/Vec3;
      // 0d: putfield net/arna/jcraft/common/attack/moves/silverchariot/SCChargeAttack.lookDir Lnet/minecraft/world/phys/Vec3;
      // 10: return
   }

   @Override
   protected Vec3 advanceChargePos(StandEntity<?, ?> attacker, float moveDistance, int windupPoint) {
      return attacker.position().add(this.lookDir.scale((double)(moveDistance / (float)windupPoint)));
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
