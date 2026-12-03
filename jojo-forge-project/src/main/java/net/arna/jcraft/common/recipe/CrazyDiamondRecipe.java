package net.arna.jcraft.common.recipe;

import lombok.NonNull;
import net.arna.jcraft.api.registry.JRecipeRegistry;
import net.arna.jcraft.api.registry.JStandTypeRegistry;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.common.item.StandDiscItem;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleItemRecipe;
import net.minecraft.world.level.Level;

public class CrazyDiamondRecipe extends SingleItemRecipe {
   private static final ItemStack TOAST = StandDiscItem.createDiscStack((StandType)JStandTypeRegistry.CRAZY_DIAMOND.get(), 0);

   public CrazyDiamondRecipe(@NonNull ResourceLocation id, String group, @NonNull Ingredient ingredient, @NonNull ItemStack result) {
      super((RecipeType)JRecipeRegistry.CD_TYPE.get(), (RecipeSerializer)JRecipeRegistry.CD_SERIALIZER.get(), id, group, ingredient, result);
      if (id == null) {
         throw new NullPointerException("id is marked non-null but is null");
      } else if (ingredient == null) {
         throw new NullPointerException("ingredient is marked non-null but is null");
      } else if (result == null) {
         throw new NullPointerException("result is marked non-null but is null");
      }
   }

   public boolean matches(@NonNull Container container, @NonNull Level level) {
      if (container == null) {
         throw new NullPointerException("container is marked non-null but is null");
      } else if (level == null) {
         throw new NullPointerException("level is marked non-null but is null");
      } else {
         return level.isClientSide() ? false : this.ingredient.test(container.getItem(0));
      }
   }

   @NonNull
   public ItemStack getToastSymbol() {
      return TOAST;
   }

   public static class Serializer extends net.minecraft.world.item.crafting.SingleItemRecipe.Serializer<CrazyDiamondRecipe> {
      public Serializer() {
         super(CrazyDiamondRecipe::new);
      }
   }
}
