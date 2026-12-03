package net.arna.jcraft.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityType.EntityFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin({EntityType.class})
public interface EntityTypeAccessor<T extends Entity> {
   @Accessor
   EntityFactory<T> getFactory();
}
