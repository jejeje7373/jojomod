package net.arna.jcraft.common.attack.moves.horus;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import lombok.NonNull;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.enums.MobilityType;
import net.arna.jcraft.api.attack.moves.AbstractChargeAttack;
import net.arna.jcraft.api.attack.moves.AbstractSimpleAttack;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.common.entity.stand.HorusEntity;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;

public final class HorusDivekickAttack extends AbstractChargeAttack<HorusDivekickAttack, HorusEntity, HorusEntity.State> {
   private static final MobEffectInstance LEVITATE = new MobEffectInstance(MobEffects.SLOW_FALLING, 9, 4, true, false);
   private Vec3 lookDir = Vec3.ZERO;

   public HorusDivekickAttack(
      int cooldown, int windup, int duration, float moveDistance, float damage, int stun, float hitboxSize, float knockback, float offset
   ) {
      super(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset, HorusEntity.State.DIVEKICK_HIT);
      this.withMobilityType(MobilityType.FLIGHT);
   }

   @NotNull
   @Override
   public MoveType<HorusDivekickAttack> getMoveType() {
      return HorusDivekickAttack.Type.INSTANCE;
   }

   public void onInitiate(HorusEntity attacker) {
      // $VF: Couldn't be decompiled
      // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
      // java.lang.StackOverflowError
      //   at java.base/java.util.Collections$2.tryAdvance(Collections.java:5182)
      //   at java.base/java.util.stream.ReferencePipeline.forEachWithCancel(ReferencePipeline.java:147)
      //   at java.base/java.util.stream.AbstractPipeline.copyIntoWithCancel(AbstractPipeline.java:588)
      //   at java.base/java.util.stream.AbstractPipeline.copyInto(AbstractPipeline.java:574)
      //   at java.base/java.util.stream.AbstractPipeline.wrapAndCopyInto(AbstractPipeline.java:560)
      //   at java.base/java.util.stream.MatchOps$MatchOp.evaluateSequential(MatchOps.java:230)
      //   at java.base/java.util.stream.MatchOps$MatchOp.evaluateSequential(MatchOps.java:196)
      //   at java.base/java.util.stream.AbstractPipeline.evaluate(AbstractPipeline.java:265)
      //   at java.base/java.util.stream.ReferencePipeline.anyMatch(ReferencePipeline.java:668)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.InvocationExprent.lambda$isMappingInBounds$20(InvocationExprent.java:1648)
      //
      // Bytecode:
      // 00: aload 0
      // 01: aload 1
      // 02: invokespecial net/arna/jcraft/api/attack/moves/AbstractChargeAttack.onInitiate (Lnet/arna/jcraft/api/attack/IAttacker;)V
      // 05: aload 1
      // 06: invokevirtual net/arna/jcraft/common/entity/stand/HorusEntity.getUserOrThrow ()Lnet/minecraft/world/entity/LivingEntity;
      // 09: astore 2
      // 0a: aload 1
      // 0b: invokevirtual net/arna/jcraft/common/entity/stand/HorusEntity.isFree ()Z
      // 0e: ifeq 16
      // 11: aload 1
      // 12: bipush 0
      // 13: invokevirtual net/arna/jcraft/common/entity/stand/HorusEntity.setFree (Z)V
      // 16: aload 0
      // 17: aload 2
      // 18: invokevirtual net/minecraft/world/entity/LivingEntity.getLookAngle ()Lnet/minecraft/world/phys/Vec3;
      // 1b: ldc2_w 0.95
      // 1e: invokevirtual net/minecraft/world/phys/Vec3.scale (D)Lnet/minecraft/world/phys/Vec3;
      // 21: putfield net/arna/jcraft/common/attack/moves/horus/HorusDivekickAttack.lookDir Lnet/minecraft/world/phys/Vec3;
      // 24: bipush 20
      // 26: aload 2
      // 27: invokevirtual net/minecraft/world/entity/LivingEntity.getXRot ()F
      // 2a: f2i
      // 2b: iadd
      // 2c: istore 3
      // 2d: iload 3
      // 2e: aload 0
      // 2f: invokevirtual net/arna/jcraft/common/attack/moves/horus/HorusDivekickAttack.getWindup ()I
      // 32: if_icmpge 3a
      // 35: aload 0
      // 36: invokevirtual net/arna/jcraft/common/attack/moves/horus/HorusDivekickAttack.getWindup ()I
      // 39: istore 3
      // 3a: aload 0
      // 3b: iload 3
      // 3c: invokevirtual net/arna/jcraft/common/attack/moves/horus/HorusDivekickAttack.withDuration (I)Lnet/arna/jcraft/api/attack/moves/AbstractMove;
      // 3f: pop
      // 40: aload 2
      // 41: new net/minecraft/world/effect/MobEffectInstance
      // 44: dup
      // 45: getstatic net/arna/jcraft/common/attack/moves/horus/HorusDivekickAttack.LEVITATE Lnet/minecraft/world/effect/MobEffectInstance;
      // 48: invokespecial net/minecraft/world/effect/MobEffectInstance.<init> (Lnet/minecraft/world/effect/MobEffectInstance;)V
      // 4b: invokevirtual net/minecraft/world/entity/LivingEntity.addEffect (Lnet/minecraft/world/effect/MobEffectInstance;)Z
      // 4e: pop
      // 4f: return
   }

   protected void endCharge(HorusEntity attacker) {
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
      // 02: invokespecial net/arna/jcraft/api/attack/moves/AbstractChargeAttack.endCharge (Lnet/arna/jcraft/api/stand/StandEntity;)V
      // 05: aload 0
      // 06: aload 1
      // 07: aload 0
      // 08: invokevirtual net/arna/jcraft/common/attack/moves/horus/HorusDivekickAttack.getMoveDistance ()F
      // 0b: aload 0
      // 0c: invokevirtual net/arna/jcraft/common/attack/moves/horus/HorusDivekickAttack.getWindupPoint ()I
      // 0f: invokevirtual net/arna/jcraft/common/attack/moves/horus/HorusDivekickAttack.advanceChargePos (Lnet/arna/jcraft/api/stand/StandEntity;FI)Lnet/minecraft/world/phys/Vec3;
      // 12: astore 2
      // 13: aload 1
      // 14: new org/joml/Vector3f
      // 17: dup
      // 18: aload 2
      // 19: getfield net/minecraft/world/phys/Vec3.x D
      // 1c: d2f
      // 1d: aload 2
      // 1e: getfield net/minecraft/world/phys/Vec3.y D
      // 21: d2f
      // 22: aload 2
      // 23: getfield net/minecraft/world/phys/Vec3.z D
      // 26: d2f
      // 27: invokespecial org/joml/Vector3f.<init> (FFF)V
      // 2a: invokevirtual net/arna/jcraft/common/entity/stand/HorusEntity.setFreePos (Lorg/joml/Vector3f;)V
      // 2d: return
   }

   @Override
   protected Vec3 advanceChargePos(StandEntity<?, ?> attacker, float moveDistance, int windupPoint) {
      return attacker.position().add(this.lookDir);
   }

   @Override
   protected void tickChargeAttack(StandEntity<HorusEntity, HorusEntity.State> attacker, boolean shouldPerform, float moveDistance, int windupPoint) {
      // $VF: Couldn't be decompiled
      // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
      // java.lang.StackOverflowError
      //   at java.base/java.util.concurrent.ConcurrentHashMap.computeIfAbsent(ConcurrentHashMap.java:1710)
      //   at org.jetbrains.java.decompiler.struct.StructContext.getClass(StructContext.java:77)
      //   at org.jetbrains.java.decompiler.struct.gen.generics.GenericType.getGenericSuperType(GenericType.java:667)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.InvocationExprent.lambda$isMappingInBounds$18(InvocationExprent.java:1608)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.InvocationExprent.lambda$isMappingInBounds$19(InvocationExprent.java:1648)
      //
      // Bytecode:
      // 00: aload 0
      // 01: aload 1
      // 02: iload 2
      // 03: fload 3
      // 04: iload 4
      // 06: invokespecial net/arna/jcraft/api/attack/moves/AbstractChargeAttack.tickChargeAttack (Lnet/arna/jcraft/api/stand/StandEntity;ZFI)V
      // 09: aload 1
      // 0a: invokevirtual net/arna/jcraft/api/stand/StandEntity.getMoveStun ()I
      // 0d: iload 4
      // 0f: if_icmpge 40
      // 12: aload 1
      // 13: invokevirtual net/arna/jcraft/api/stand/StandEntity.getBlockStateOn ()Lnet/minecraft/world/level/block/state/BlockState;
      // 16: invokevirtual net/minecraft/world/level/block/state/BlockState.canOcclude ()Z
      // 19: ifeq 27
      // 1c: aload 0
      // 1d: aload 1
      // 1e: checkcast net/arna/jcraft/common/entity/stand/HorusEntity
      // 21: invokevirtual net/arna/jcraft/common/attack/moves/horus/HorusDivekickAttack.endCharge (Lnet/arna/jcraft/common/entity/stand/HorusEntity;)V
      // 24: goto 40
      // 27: aload 1
      // 28: invokevirtual net/arna/jcraft/api/stand/StandEntity.getUserOrThrow ()Lnet/minecraft/world/entity/LivingEntity;
      // 2b: astore 5
      // 2d: aload 5
      // 2f: aload 0
      // 30: getfield net/arna/jcraft/common/attack/moves/horus/HorusDivekickAttack.lookDir Lnet/minecraft/world/phys/Vec3;
      // 33: invokestatic net/arna/jcraft/common/gravity/api/GravityChangerAPI.setWorldVelocity (Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;)V
      // 36: aload 5
      // 38: invokestatic net/arna/jcraft/common/util/JUtils.syncVelocityUpdate (Lnet/minecraft/world/entity/Entity;)V
      // 3b: aload 5
      // 3d: invokevirtual net/minecraft/world/entity/LivingEntity.resetFallDistance ()V
      // 40: return
   }

   @NonNull
   protected HorusDivekickAttack getThis() {
      return this;
   }

   @NonNull
   public HorusDivekickAttack copy() {
      return this.copyExtras(
         new HorusDivekickAttack(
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

   public static class Type extends AbstractSimpleAttack.Type<HorusDivekickAttack> {
      public static final HorusDivekickAttack.Type INSTANCE = new HorusDivekickAttack.Type();

      @NotNull
      @Override
      protected App<Mu<HorusDivekickAttack>, HorusDivekickAttack> buildCodec(Instance<HorusDivekickAttack> instance) {
         return this.attackDefault(instance, HorusDivekickAttack::new);
      }
   }
}
