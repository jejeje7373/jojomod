package net.arna.jcraft.mixin;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin({LivingEntity.class})
public interface LivingEntityInvoker {
   @Invoker("getDamageAfterArmorAbsorb")
   float invokeApplyArmorToDamage(DamageSource var1, float var2);

   @Invoker("getDamageAfterMagicAbsorb")
   float invokeModifyAppliedDamage(DamageSource var1, float var2);

   @Accessor("lastHurt")
   void setLastDamageTaken(float var1);

   @Accessor("lastDamageSource")
   void setLastDamageSource(DamageSource var1);

   @Accessor("lastDamageStamp")
   void setLastDamageTime(long var1);

   @Accessor("lastHurtByPlayerTime")
   void setLastHurtByPlayerTime(int var1);

   @Invoker
   void callPlayHurtSound(DamageSource var1);
}
