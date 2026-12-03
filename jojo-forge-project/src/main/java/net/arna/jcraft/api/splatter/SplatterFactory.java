package net.arna.jcraft.api.splatter;

import net.minecraft.core.Direction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

@FunctionalInterface
public interface SplatterFactory {
   @NotNull
   Splatter create(Level var1, Vec3 var2, Direction var3, float var4, float var5, int var6, @Nullable LivingEntity var7);
}
