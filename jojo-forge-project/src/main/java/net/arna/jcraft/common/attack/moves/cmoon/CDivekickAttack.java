package net.arna.jcraft.common.attack.moves.cmoon;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import lombok.NonNull;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractChargeAttack;
import net.arna.jcraft.api.attack.moves.AbstractSimpleAttack;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.common.entity.stand.CMoonEntity;
import net.minecraft.world.phys.Vec3;

public final class CDivekickAttack extends AbstractChargeAttack<CDivekickAttack, CMoonEntity, CMoonEntity.State> {
   private Vec3 chargeDir;
   float originalHitboxSize;

   public CDivekickAttack(int cooldown, int windup, int duration, float moveDistance, float damage, int stun, float hitboxSize, float knockback, float offset) {
      super(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset, CMoonEntity.State.DIVEKICK_HIT);
      this.originalHitboxSize = hitboxSize;
   }

   @NonNull
   @Override
   public MoveType<CDivekickAttack> getMoveType() {
      return CDivekickAttack.Type.INSTANCE;
   }

   public void onInitiate(CMoonEntity attacker) {
      // $VF: Couldn't be decompiled
      // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
      // java.lang.StackOverflowError
      //   at org.jetbrains.java.decompiler.struct.gen.generics.GenericType.remap(GenericType.java:350)
      //   at org.jetbrains.java.decompiler.struct.gen.generics.GenericType.remap(GenericType.java:372)
      //   at org.jetbrains.java.decompiler.struct.gen.generics.GenericType.getGenericSuperType(GenericType.java:693)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.InvocationExprent.lambda$isMappingInBounds$18(InvocationExprent.java:1608)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.InvocationExprent.lambda$isMappingInBounds$19(InvocationExprent.java:1648)
      //
      // Bytecode:
      // 00: aload 0
      // 01: aload 1
      // 02: invokespecial net/arna/jcraft/api/attack/moves/AbstractChargeAttack.onInitiate (Lnet/arna/jcraft/api/attack/IAttacker;)V
      // 05: aload 0
      // 06: aload 0
      // 07: getfield net/arna/jcraft/common/attack/moves/cmoon/CDivekickAttack.originalHitboxSize F
      // 0a: invokevirtual net/arna/jcraft/common/attack/moves/cmoon/CDivekickAttack.withHitboxSize (F)Lnet/arna/jcraft/api/attack/moves/AbstractSimpleAttack;
      // 0d: pop
      // 0e: aload 1
      // 0f: invokevirtual net/arna/jcraft/common/entity/stand/CMoonEntity.getUserOrThrow ()Lnet/minecraft/world/entity/LivingEntity;
      // 12: new net/minecraft/world/effect/MobEffectInstance
      // 15: dup
      // 16: getstatic net/minecraft/world/effect/MobEffects.LEVITATION Lnet/minecraft/world/effect/MobEffect;
      // 19: bipush 10
      // 1b: bipush 2
      // 1c: bipush 1
      // 1d: bipush 0
      // 1e: invokespecial net/minecraft/world/effect/MobEffectInstance.<init> (Lnet/minecraft/world/effect/MobEffect;IIZZ)V
      // 21: invokevirtual net/minecraft/world/entity/LivingEntity.addEffect (Lnet/minecraft/world/effect/MobEffectInstance;)Z
      // 24: pop
      // 25: return
   }

   public void activeTick(CMoonEntity attacker, int moveStun) {
      // $VF: Couldn't be decompiled
      // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
      // java.lang.StackOverflowError
      //   at org.jetbrains.java.decompiler.struct.StructContext.getClass(StructContext.java:77)
      //   at org.jetbrains.java.decompiler.struct.StructContext.instanceOf(StructContext.java:282)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.InvocationExprent.lambda$isMappingInBounds$18(InvocationExprent.java:1598)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.InvocationExprent.lambda$isMappingInBounds$19(InvocationExprent.java:1648)
      //
      // Bytecode:
      // 00: aload 0
      // 01: aload 1
      // 02: iload 2
      // 03: invokespecial net/arna/jcraft/api/attack/moves/AbstractChargeAttack.activeTick (Lnet/arna/jcraft/api/stand/StandEntity;I)V
      // 06: aload 0
      // 07: invokevirtual net/arna/jcraft/common/attack/moves/cmoon/CDivekickAttack.getHitboxSize ()F
      // 0a: fconst_0
      // 0b: fcmpl
      // 0c: ifle 13
      // 0f: bipush 1
      // 10: goto 14
      // 13: bipush 0
      // 14: istore 3
      // 15: iload 3
      // 16: ifeq 58
      // 19: aload 1
      // 1a: invokestatic net/arna/jcraft/common/gravity/api/GravityChangerAPI.getGravityDirection (Lnet/minecraft/world/entity/Entity;)Lnet/minecraft/core/Direction;
      // 1d: astore 4
      // 1f: aload 0
      // 20: new net/minecraft/world/phys/Vec3
      // 23: dup
      // 24: aload 4
      // 26: invokevirtual net/minecraft/core/Direction.step ()Lorg/joml/Vector3f;
      // 29: invokespecial net/minecraft/world/phys/Vec3.<init> (Lorg/joml/Vector3f;)V
      // 2c: putfield net/arna/jcraft/common/attack/moves/cmoon/CDivekickAttack.chargeDir Lnet/minecraft/world/phys/Vec3;
      // 2f: iload 2
      // 30: aload 0
      // 31: invokevirtual net/arna/jcraft/common/attack/moves/cmoon/CDivekickAttack.getWindupPoint ()I
      // 34: if_icmpgt 58
      // 37: aload 0
      // 38: invokevirtual net/arna/jcraft/common/attack/moves/cmoon/CDivekickAttack.getDuration ()I
      // 3b: iload 2
      // 3c: isub
      // 3d: bipush 3
      // 3e: irem
      // 3f: ifne 58
      // 42: aload 1
      // 43: invokevirtual net/arna/jcraft/common/entity/stand/CMoonEntity.level ()Lnet/minecraft/world/level/Level;
      // 46: invokestatic net/arna/jcraft/platform/JComponentPlatformUtils.getShockwaveHandler (Lnet/minecraft/world/level/Level;)Lnet/arna/jcraft/api/component/world/CommonShockwaveHandlerComponent;
      // 49: aload 1
      // 4a: invokevirtual net/arna/jcraft/common/entity/stand/CMoonEntity.position ()Lnet/minecraft/world/phys/Vec3;
      // 4d: aload 0
      // 4e: getfield net/arna/jcraft/common/attack/moves/cmoon/CDivekickAttack.chargeDir Lnet/minecraft/world/phys/Vec3;
      // 51: ldc 3.0
      // 53: invokeinterface net/arna/jcraft/api/component/world/CommonShockwaveHandlerComponent.addShockwave (Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;F)V 4
      // 58: return
   }

   protected void endCharge(CMoonEntity attacker) {
      this.withHitboxSize(0.0F);
      this.chargeDir = this.chargeDir.scale(0.25);
      attacker.setMoveStun(10);
      attacker.setState(this.hitAnimState);
   }

   @Override
   protected Vec3 advanceChargePos(StandEntity<?, ?> attacker, float moveDistance, int windupPoint) {
      return attacker.position().add(this.chargeDir.scale((double)(moveDistance / (float)windupPoint)));
   }

   @NonNull
   protected CDivekickAttack getThis() {
      return this;
   }

   @NonNull
   public CDivekickAttack copy() {
      return this.copyExtras(
         new CDivekickAttack(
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

   public Vec3 getChargeDir() {
      return this.chargeDir;
   }

   public void setChargeDir(Vec3 chargeDir) {
      this.chargeDir = chargeDir;
   }

   public static class Type extends AbstractSimpleAttack.Type<CDivekickAttack> {
      public static final CDivekickAttack.Type INSTANCE = new CDivekickAttack.Type();

      @NonNull
      @Override
      protected App<Mu<CDivekickAttack>, CDivekickAttack> buildCodec(Instance<CDivekickAttack> instance) {
         return this.attackDefault(instance, CDivekickAttack::new);
      }
   }
}
