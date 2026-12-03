package net.arna.jcraft.common.attack.moves.theworld;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import lombok.NonNull;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractChargeAttack;
import net.arna.jcraft.api.attack.moves.AbstractSimpleAttack;
import net.arna.jcraft.common.entity.stand.TheWorldEntity;

public final class TWChargeAttack extends AbstractChargeAttack<TWChargeAttack, TheWorldEntity, TheWorldEntity.State> {
   public TWChargeAttack(int cooldown, int windup, int duration, float moveDistance, float damage, int stun, float hitboxSize, float knockback, float offset) {
      super(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset, TheWorldEntity.State.CHARGE_HIT);
   }

   @NonNull
   @Override
   public MoveType<TWChargeAttack> getMoveType() {
      return TWChargeAttack.Type.INSTANCE;
   }

   @NonNull
   protected TWChargeAttack getThis() {
      return this;
   }

   public void activeTick(TheWorldEntity attacker, int moveStun) {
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
      // 02: iload 2
      // 03: invokespecial net/arna/jcraft/api/attack/moves/AbstractChargeAttack.activeTick (Lnet/arna/jcraft/api/stand/StandEntity;I)V
      // 06: iload 2
      // 07: bipush 1
      // 08: if_icmpne 1d
      // 0b: aload 1
      // 0c: aconst_null
      // 0d: invokevirtual net/arna/jcraft/common/entity/stand/TheWorldEntity.setCurrentMove (Lnet/arna/jcraft/api/attack/moves/AbstractMove;)V
      // 10: aload 1
      // 11: bipush 10
      // 13: invokevirtual net/arna/jcraft/common/entity/stand/TheWorldEntity.setMoveStun (I)V
      // 16: aload 1
      // 17: getstatic net/arna/jcraft/common/entity/stand/TheWorldEntity$State.CHARGE_MISS Lnet/arna/jcraft/common/entity/stand/TheWorldEntity$State;
      // 1a: invokevirtual net/arna/jcraft/common/entity/stand/TheWorldEntity.setState (Ljava/lang/Enum;)V
      // 1d: return
   }

   @NonNull
   public TWChargeAttack copy() {
      return this.copyExtras(
         new TWChargeAttack(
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

   public static class Type extends AbstractSimpleAttack.Type<TWChargeAttack> {
      public static final TWChargeAttack.Type INSTANCE = new TWChargeAttack.Type();

      @NonNull
      @Override
      protected App<Mu<TWChargeAttack>, TWChargeAttack> buildCodec(Instance<TWChargeAttack> instance) {
         return this.attackDefault(instance, TWChargeAttack::new);
      }
   }
}
