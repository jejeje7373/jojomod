package com.blockclover.client.block;

import com.blockclover.registry.CloverBlockList;
import com.blockclover.registry.CloverBlocks;
import java.util.List;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent.BlockTintSources;

public final class CloverBlockColors {
   private CloverBlockColors() {
   }

   public static void register(BlockTintSources event) {
      for (CloverBlockList.Entry e : CloverBlockList.ALL) {
         BlockTintSource var10000;
         if (e.kind() == CloverBlockList.Kind.GRASS) {
            var10000 = net.minecraft.client.color.block.BlockTintSources.grassBlock();
         } else {
            switch (e.tint()) {
               case GRASS:
                  var10000 = net.minecraft.client.color.block.BlockTintSources.grass();
                  break;
               case FOLIAGE:
                  var10000 = net.minecraft.client.color.block.BlockTintSources.foliage();
                  break;
               case NONE:
                  var10000 = null;
                  break;
               default:
                  throw new MatchException(null, null);
            }
         }

         BlockTintSource tint = var10000;
         if (tint != null) {
            event.register(List.of(tint), new Block[]{(Block)CloverBlocks.BY_ID.get(e.id()).get()});
         }
      }
   }
}
