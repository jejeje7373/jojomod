package com.jojo.mod.stand.mining;

import java.util.List;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;

public final class StandBarrageMiningProfile {
   public static final StandBarrageMiningProfile DISABLED = new StandBarrageMiningProfile(StandBarrageMiningProfile.ToolTier.DISABLED, 1.0F);
   public static final StandBarrageMiningProfile HAND = new StandBarrageMiningProfile(StandBarrageMiningProfile.ToolTier.HAND, 1.0F);
   public static final StandBarrageMiningProfile WOOD = new StandBarrageMiningProfile(StandBarrageMiningProfile.ToolTier.WOOD, 1.0F);
   public static final StandBarrageMiningProfile STONE = new StandBarrageMiningProfile(StandBarrageMiningProfile.ToolTier.STONE, 1.0F);
   public static final StandBarrageMiningProfile IRON = new StandBarrageMiningProfile(StandBarrageMiningProfile.ToolTier.IRON, 1.0F);
   public static final StandBarrageMiningProfile DIAMOND = new StandBarrageMiningProfile(StandBarrageMiningProfile.ToolTier.DIAMOND, 1.0F);
   public static final StandBarrageMiningProfile NETHERITE = new StandBarrageMiningProfile(StandBarrageMiningProfile.ToolTier.NETHERITE, 1.0F);
   private final StandBarrageMiningProfile.ToolTier toolTier;
   private final float speedMultiplier;

   public StandBarrageMiningProfile(StandBarrageMiningProfile.ToolTier toolTier, float speedMultiplier) {
      this.toolTier = toolTier == null ? StandBarrageMiningProfile.ToolTier.DISABLED : toolTier;
      this.speedMultiplier = Math.max(0.05F, speedMultiplier);
   }

   public boolean enabled() {
      return this.toolTier != StandBarrageMiningProfile.ToolTier.DISABLED;
   }

   public StandBarrageMiningProfile.ToolTier toolTier() {
      return this.toolTier;
   }

   public float speedMultiplier() {
      return this.speedMultiplier;
   }

   public StandBarrageMiningProfile.ToolSelection selectTool(BlockState state) {
      if (state != null && this.enabled()) {
         if (this.toolTier.tools().isEmpty()) {
            return new StandBarrageMiningProfile.ToolSelection(ItemStack.EMPTY, this.speedMultiplier, !state.requiresCorrectToolForDrops());
         } else {
            ItemStack bestStack = ItemStack.EMPTY;
            float bestSpeed = 1.0F;
            boolean bestCanHarvest = !state.requiresCorrectToolForDrops();

            for (Item item : this.toolTier.tools()) {
               ItemStack candidate = new ItemStack(item);
               float candidateSpeed = Math.max(1.0F, candidate.getDestroySpeed(state));
               boolean candidateCanHarvest = !state.requiresCorrectToolForDrops() || candidate.isCorrectToolForDrops(state);
               if (candidateCanHarvest && !bestCanHarvest || candidateCanHarvest == bestCanHarvest && candidateSpeed > bestSpeed) {
                  bestStack = candidate;
                  bestSpeed = candidateSpeed;
                  bestCanHarvest = candidateCanHarvest;
               }
            }

            return new StandBarrageMiningProfile.ToolSelection(bestStack, Math.max(0.0F, bestSpeed * this.speedMultiplier), bestCanHarvest);
         }
      } else {
         return new StandBarrageMiningProfile.ToolSelection(ItemStack.EMPTY, 0.0F, false);
      }
   }

   public static record ToolSelection(ItemStack stack, float destroySpeed, boolean canHarvest) {
   }

   public static enum ToolTier {
      DISABLED(List.of()),
      HAND(List.of()),
      WOOD(List.of(Items.WOODEN_PICKAXE, Items.WOODEN_AXE, Items.WOODEN_SHOVEL, Items.WOODEN_HOE, Items.WOODEN_SWORD)),
      STONE(List.of(Items.STONE_PICKAXE, Items.STONE_AXE, Items.STONE_SHOVEL, Items.STONE_HOE, Items.STONE_SWORD)),
      IRON(List.of(Items.IRON_PICKAXE, Items.IRON_AXE, Items.IRON_SHOVEL, Items.IRON_HOE, Items.IRON_SWORD)),
      DIAMOND(List.of(Items.DIAMOND_PICKAXE, Items.DIAMOND_AXE, Items.DIAMOND_SHOVEL, Items.DIAMOND_HOE, Items.DIAMOND_SWORD)),
      NETHERITE(List.of(Items.NETHERITE_PICKAXE, Items.NETHERITE_AXE, Items.NETHERITE_SHOVEL, Items.NETHERITE_HOE, Items.NETHERITE_SWORD));

      private final List<Item> tools;

      private ToolTier(List<Item> tools) {
         this.tools = tools;
      }

      private List<Item> tools() {
         return this.tools;
      }
   }
}
