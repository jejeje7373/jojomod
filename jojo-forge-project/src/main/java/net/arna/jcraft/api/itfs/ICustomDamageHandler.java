package net.arna.jcraft.api.itfs;

import net.arna.jcraft.api.MoveUsage;
import net.arna.jcraft.api.component.living.CommonHitPropertyComponent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

public interface ICustomDamageHandler {
   boolean reflectsDamage();

   boolean handleDamage(
      Vec3 var1,
      int var2,
      int var3,
      boolean var4,
      float var5,
      boolean var6,
      int var7,
      DamageSource var8,
      Entity var9,
      CommonHitPropertyComponent.HitAnimation var10,
      MoveUsage var11,
      boolean var12,
      boolean var13,
      boolean var14
   );
}
