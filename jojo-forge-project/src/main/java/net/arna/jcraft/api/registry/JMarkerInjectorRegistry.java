package net.arna.jcraft.api.registry;

import dev.architectury.registry.registries.DeferredRegister;
import dev.architectury.registry.registries.RegistrySupplier;
import net.arna.jcraft.api.JRegistries;
import net.arna.jcraft.common.marker.Injectors;
import net.arna.jcraft.common.util.TriConsumer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;

public interface JMarkerInjectorRegistry {
   DeferredRegister<TriConsumer<ResourceLocation, Entity, CompoundTag>> INJECTOR_REGISTRY = DeferredRegister.create("jcraft", JRegistries.INJECTOR_REGISTRY_KEY);
   RegistrySupplier<TriConsumer<ResourceLocation, Entity, CompoundTag>> ALL = register("all", Injectors.ALL);

   static RegistrySupplier<TriConsumer<ResourceLocation, Entity, CompoundTag>> register(
      String name, TriConsumer<ResourceLocation, Entity, CompoundTag> injector
   ) {
      return INJECTOR_REGISTRY.register(name, () -> injector);
   }
}
