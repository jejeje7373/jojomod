package com.blockclover.mixin;

import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.NaturalSpawner.SpawnState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin({SpawnState.class})
public interface NaturalSpawnerSpawnStateAccessor {
   @Invoker("canSpawnForCategoryLocal")
   boolean blockclover$canSpawnForCategoryLocal(MobCategory var1, ChunkPos var2);
}
