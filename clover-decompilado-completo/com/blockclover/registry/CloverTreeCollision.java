package com.blockclover.registry;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

enum CloverTreeCollision {
   NONE,
   WOOD,
   CROWN;

   private static final VoxelShape CORE = Block.box(5.0, 0.0, 5.0, 11.0, 16.0, 11.0);

   static CloverTreeCollision[] sections(CloverBlockList.Entry entry, int count) {
      CloverTreeCollision[] parts = new CloverTreeCollision[count];

      for (int i = 0; i < count; i++) {
         parts[i] = entry.noCollision() ? NONE : forSection(entry.id(), i);
      }

      return parts;
   }

   static CloverTreeCollision forSection(String id, int section) {
      return switch (id) {
         case "hage_oak_wood", "hage_birch_wood", "hage_spruce_wood", "saussy_oak_tree", "saussy_bare_tree" -> WOOD;
         case "pass_deadwood" -> section < 52 ? WOOD : NONE;
         case "hage_oak_crown", "hage_birch_crown", "hage_spruce_crown", "saussy_oak_crown", "copperwood_foliage" -> CROWN;
         default -> id.startsWith("squad_") && id.endsWith("_wood") ? WOOD : (id.startsWith("squad_") && id.endsWith("_crown") ? CROWN : NONE);
      };
   }

   VoxelShape playerShape(CollisionContext context, BlockPos pos) {
      return switch (this) {
         case NONE -> throw new IllegalStateException("Use the block's normal collision");
         case WOOD -> CORE;
         case CROWN -> context.isAbove(Shapes.block(), pos, false) ? Shapes.block() : Shapes.empty();
      };
   }
}
