package com.blockclover.registry;

import com.blockclover.worldgen.KikkaMarketBrick;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.SnowyBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.TransparentBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.WoodType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredRegister.Blocks;
import net.neoforged.neoforge.registries.DeferredRegister.Items;

public final class CloverBlocks {
   public static final Blocks BLOCKS = DeferredRegister.createBlocks("blockclover");
   public static final Items ITEMS = DeferredRegister.createItems("blockclover");
   public static final Map<String, DeferredBlock<Block>> BY_ID = new LinkedHashMap<>();

   private CloverBlocks() {
   }

   public static void register(IEventBus modBus) {
      BLOCKS.register(modBus);
      ITEMS.register(modBus);
   }

   private static Function<Properties, Block> factory(CloverBlockList.Entry e) {
      if (e.id().equals("dungeon_scroll_table")) {
         return CloverTreasuryScrollBlock::new;
      } else {
         return switch (e.kind()) {
            case BLOCK -> e.id().equals("kikka_alley_brick") ? KikkaMarketBrick::new : Block::new;
            case TRANSPARENT_CUBE -> TransparentBlock::new;
            case PILLAR -> RotatedPillarBlock::new;
            case GRASS -> SnowyBlock::new;
            case PATH -> CloverPathBlock::new;
            case STAIRS -> p -> new StairBlock(((Block)BY_ID.get(e.base()).get()).defaultBlockState(), p);
            case SLAB -> SlabBlock::new;
            case WALL -> WallBlock::new;
            case FENCE -> FenceBlock::new;
            case FENCE_GATE -> p -> new FenceGateBlock(WoodType.SPRUCE, p);
            case MODEL, GLAZED_MODEL, HEARTH, FOLIAGE -> p -> new CloverModelBlock(e, p);
            case WIDE_DOOR -> p -> new CloverWideDoorBlock(e, p);
            case FIXED_MODEL -> p -> new CloverFixedModelBlock(e.id(), p);
            case PLANT -> p -> new CloverMeadowPlantBlock(p, e.plantHeight());
            case FIELD_CROP -> p -> new CloverFieldCropBlock(p, e.plantHeight());
         };
      }
   }

   private static Properties properties(CloverBlockList.Entry e) {
      Properties p = Properties.of().mapColor(e.mapColor()).strength(e.hardness(), e.resistance()).sound(e.sound());
      if (e.requiresTool()) {
         p.requiresCorrectToolForDrops();
      }

      if (e.kind() == CloverBlockList.Kind.TRANSPARENT_CUBE || e.kind() == CloverBlockList.Kind.FENCE || e.kind() == CloverBlockList.Kind.FENCE_GATE) {
         p.noOcclusion();
      }

      if (e.kind() == CloverBlockList.Kind.HEARTH) {
         p.noOcclusion().lightLevel(state -> state.getValue(BlockStateProperties.LIT) ? 12 : e.emission());
      } else if (e.emission() > 0) {
         p.lightLevel(state -> e.emission());
      }

      if (e.sound() == SoundType.WOOD || e.kind() == CloverBlockList.Kind.FOLIAGE) {
         p.ignitedByLava();
      }

      if (e.kind() == CloverBlockList.Kind.FOLIAGE || e.kind() == CloverBlockList.Kind.GLAZED_MODEL || e.kind() == CloverBlockList.Kind.WIDE_DOOR) {
         p.noOcclusion().isSuffocating((state, level, pos) -> false).isViewBlocking((state, level, pos) -> false);
      }

      if (e.kind() == CloverBlockList.Kind.PLANT || e.kind() == CloverBlockList.Kind.FIELD_CROP) {
         p.noCollision().replaceable().ignitedByLava();
      } else if (e.noCollision()) {
         p.noCollision();
      }

      if (e.kind() == CloverBlockList.Kind.WALL) {
         p.forceSolidOn();
      }

      if (e.kind() == CloverBlockList.Kind.PATH) {
         p.isViewBlocking((state, level, pos) -> true).isSuffocating((state, level, pos) -> true);
      }

      return p;
   }

   static {
      for (CloverBlockList.Entry e : CloverBlockList.ALL) {
         DeferredBlock<Block> block = BLOCKS.registerBlock(e.id(), factory(e), () -> properties(e));
         ITEMS.registerSimpleBlockItem(block);
         BY_ID.put(e.id(), block);
      }
   }
}
