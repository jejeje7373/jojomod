package net.arna.jcraft.api.attack.core;

import com.google.common.base.MoreObjects;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.common.util.JUtils;

public abstract class MoveCondition<C extends MoveCondition<C, A>, A extends IAttacker<? extends A, ?>> {
   private Class<? extends A> attackerClass;

   public abstract boolean test(A var1);

   @NonNull
   public abstract MoveConditionType<C> getType();

   public Class<? extends A> getAttackerClass() {
      if (this.attackerClass == null) {
         Class<?> resolvedClass = JUtils.resolveAttackerClass(MoveCondition.class, this);
         this.attackerClass = (Class<? extends A>)MoreObjects.firstNonNull(resolvedClass, IAttacker.class);
      }

      return this.attackerClass;
   }
}
