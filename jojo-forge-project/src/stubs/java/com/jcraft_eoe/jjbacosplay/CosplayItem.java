package com.jcraft_eoe.jjbacosplay;

import dev.architectury.registry.registries.RegistrySupplier;
import java.util.Collection;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;

public class CosplayItem<T extends ArmorItem> {
    public static Collection<CosplayItem<?>> all() { return null; }
    public ArmorItem.Type getSlot() { return null; }
    public RegistrySupplier<T> get(ArmorMaterial material) { return null; }
    public Collection<RegistrySupplier<T>> getAll() { return null; }
}
