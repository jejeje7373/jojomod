package net.arna.jcraft.api.registry;

import dev.architectury.registry.registries.DeferredRegister;
import dev.architectury.registry.registries.RegistrySupplier;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.common.block.tile.CoffinTileEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.BlockEntityType.Builder;

public interface JBlockEntityTypeRegistry {
   DeferredRegister<BlockEntityType<?>> BLOCK_ENTITY_TYPE_REGISTRY = DeferredRegister.create("jcraft", Registries.BLOCK_ENTITY_TYPE);
   RegistrySupplier<BlockEntityType<CoffinTileEntity>> COFFIN_TILE = BLOCK_ENTITY_TYPE_REGISTRY.register(
      JCraft.id("coffin_block_entity"), () -> Builder.of(CoffinTileEntity::new, new Block[]{(Block)JBlockRegistry.COFFIN_BLOCK.get()}).build(null)
   );

   static void init() {
   }
}
