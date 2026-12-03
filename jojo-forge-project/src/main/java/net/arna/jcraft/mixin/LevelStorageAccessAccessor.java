package net.arna.jcraft.mixin;

import net.minecraft.world.level.storage.LevelStorageSource.LevelDirectory;
import net.minecraft.world.level.storage.LevelStorageSource.LevelStorageAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin({LevelStorageAccess.class})
public interface LevelStorageAccessAccessor {
   @Accessor
   LevelDirectory getLevelDirectory();
}
