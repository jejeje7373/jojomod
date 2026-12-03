package net.arna.jcraft.api.pose.modifier;

import net.arna.jcraft.api.pose.ModelType;
import net.minecraft.client.model.Model;
import net.minecraft.world.entity.LivingEntity;

public interface IPoseModifier {
   IPoseModifier EMPTY = new IPoseModifier() {
      @Override
      public String getId() {
         return "empty";
      }

      @Override
      public void apply(Model model, LivingEntity user, float age) {
      }
   };

   String getId();

   default boolean isModelSupported(ModelType<?> modelType) {
      return true;
   }

   void apply(Model var1, LivingEntity var2, float var3);
}
