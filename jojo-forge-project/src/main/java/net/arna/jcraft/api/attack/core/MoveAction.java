package net.arna.jcraft.api.attack.core;

import com.google.common.base.MoreObjects;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.world.entity.LivingEntity;

public abstract class MoveAction<T extends MoveAction<? extends T, A>, A extends IAttacker<? extends A, ?>> {
   private RunMoment runMoment = RunMoment.ON_STRIKE;
   private Class<? extends A> attackerClass;

   protected MoveAction() {
   }

   public abstract void perform(A var1, LivingEntity var2, Set<LivingEntity> var3);

   @NonNull
   public abstract MoveActionType<T> getType();

   public Class<? extends A> getAttackerClass() {
      if (this.attackerClass == null) {
         Class<?> resolvedClass = JUtils.resolveAttackerClass(MoveAction.class, this);
         this.attackerClass = (Class<? extends A>)MoreObjects.firstNonNull(resolvedClass, IAttacker.class);
      }

      return this.attackerClass;
   }

   protected T copyRunMoment(T target) {
      target.setRunMoment(this.runMoment);
      return target;
   }

   public RunMoment getRunMoment() {
      return this.runMoment;
   }

   public void setRunMoment(RunMoment runMoment) {
      this.runMoment = runMoment;
   }
}
