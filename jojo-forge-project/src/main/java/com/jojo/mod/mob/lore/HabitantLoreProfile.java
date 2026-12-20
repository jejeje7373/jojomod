package com.jojo.mod.mob.lore;

import com.jojo.mod.entity.ai.HabitantSbrPersona;
import com.jojo.mod.mob.HabitantRole;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Immutable procedural lore, personality, profession, visual equipment, functional aid,
 * and provocation/calming profile for a village Habitante.
 */
public record HabitantLoreProfile(
   String id,
   String professionId,
   String professionName,
   String archetypeName,
   HabitantArchetype archetype,
   String motivation,
   String flaw,
   String speechStyle,
   HabitantPersonality personality,
   HabitantRole habitantRole,
   HabitantSbrPersona sbrPersona,
   String mainHandItemId,
   String offHandItemId,
   String lore,
   String greeting,
   String raceReactionLine,
   HabitantHelpType helpType,
   String helpLabel,
   int helpCooldownTicks,
   String helpCostItemId,
   int helpCostCount,
   int helpMinReputation,
   String helpSuccessText,
   int tolerance,
   float calmDifficulty,
   String angryLine,
   String calmSuccessLine,
   String calmFailLine,
   GreetingReplies greetingReplies,
   StoryReplies storyReplies
) {
   /**
    * Data-driven first-person player replies and multi-turn NPC responses for the opening greeting.
    */
   public record GreetingReplies(
      String positivePlayer,
      String positiveNpc,
      boolean positiveTriggersHelp,
      String positiveFollowupPlayer,
      String positiveFollowupNpc,
      String neutralPlayer,
      String neutralNpc,
      String neutralFollowupPlayer,
      String neutralFollowupNpc,
      String dismissivePlayer,
      String dismissiveNpc
   ) {
   }

   /**
    * Data-driven first-person player replies for the lore/profession story node.
    */
   public record StoryReplies(
      String empatheticPlayer,
      String empatheticNpc,
      String curiousPlayer,
      String curiousNpc
   ) {
   }

   public static GreetingReplies defaultGreetingReplies(HabitantArchetype archetype, String professionName) {
      String prof = (professionName == null || professionName.isBlank()) ? "vecino" : professionName;
      return new GreetingReplies(
         "«Me alegra cruzar palabra contigo, " + prof + "; la ruta se hace más llevadera con gente así.»",
         "«Se agradece el respeto, {player}. En estos caminos no sobran viajeros con buenos modales.»",
         false,
         "«Cuenta conmigo si hace falta echar una mano antes de volver a cabalgar.»",
         "«Eso no lo olvidaré, {player}. Cuando pases de nuevo por aquí, ya sabes dónde encontrarme.»",
         "«Solo estoy de paso rumbo a {checkpoint}. ¿Qué tal ves el movimiento por el pueblo?»",
         "«Bastante revuelto desde que abrió la Steel Ball Run, {player}, aunque aquí seguimos firmes en el oficio.»",
         "«Gracias por el dato; sigo atento al camino entonces.»",
         "«Haz bien en no fiarte demasiado de los desconocidos en la ruta, {player}.»",
         "«Ahorra el discurso; no vine aquí a perder el tiempo con un " + prof.toLowerCase() + ".»",
         "«Cuida ese tono frente a mí, {player}, que aquí nadie te debe pleitesía.»"
      );
   }

   public static StoryReplies defaultStoryReplies(String professionName) {
      String prof = (professionName == null || professionName.isBlank()) ? "oficio" : professionName.toLowerCase();
      return new StoryReplies(
         "«Pocas veces se valora lo que cuesta sostener un oficio de " + prof + " en esta frontera. Tienes mi respeto.»",
         "«Gracias, {player}... En tiempos de carreras millonarias, casi nadie recuerda quién sostiene el pueblo en pie.»",
         "«¿Y qué es lo más extraño que viste desde que empezó la Steel Ball Run?»",
         "«Gente dispuesta a todo por el premio y jinetes que esconden poderes imposibles tras una sonrisa tranquila, {player}.»"
      );
   }
   public ItemStack createMainHandStack() {
      return this.resolveStack(this.mainHandItemId);
   }

   public ItemStack createOffHandStack() {
      return this.resolveStack(this.offHandItemId);
   }

   @Nullable
   public Item resolveCostItem() {
      if (this.helpCostItemId == null || this.helpCostItemId.isBlank() || this.helpCostCount <= 0) {
         return null;
      }
      ResourceLocation rl = ResourceLocation.tryParse(this.helpCostItemId.trim());
      if (rl == null) {
         return null;
      }
      Item item = ForgeRegistries.ITEMS.getValue(rl);
      return (item == null || item == Items.AIR) ? null : item;
   }

   private ItemStack resolveStack(@Nullable String itemId) {
      if (itemId == null || itemId.isBlank()) {
         return ItemStack.EMPTY;
      }
      ResourceLocation rl = ResourceLocation.tryParse(itemId.trim());
      if (rl == null) {
         return ItemStack.EMPTY;
      }
      Item item = ForgeRegistries.ITEMS.getValue(rl);
      if (item == null || item == Items.AIR) {
         return ItemStack.EMPTY;
      }
      ItemStack stack = new ItemStack(item);
      if (item == Items.POTION) {
         if ("desert_water_carrier".equals(this.id)) {
            PotionUtils.setPotion(stack, Potions.WATER);
         } else {
            PotionUtils.setPotion(stack, Potions.HEALING);
         }
      }
      return stack;
   }
}
