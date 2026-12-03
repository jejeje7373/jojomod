package net.arna.jcraft.api.pose.modifier;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableList.Builder;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.arna.jcraft.api.pose.ModelPartGetter;
import net.arna.jcraft.api.pose.ModelPartProperty;
import net.arna.jcraft.api.pose.ModelType;
import net.arna.jcraft.api.pose.ModifierCondition;
import net.arna.jcraft.api.pose.ModifierOperation;
import net.minecraft.client.model.Model;
import net.minecraft.world.entity.LivingEntity;

public record CustomPoseModifier(List<ModifierCondition> conditions, ModifierOperation operation, ModelPartGetter part, ModelPartProperty property, float value)
   implements IPoseModifier {
   public static final String ID = "custom";
   public static final Codec<CustomPoseModifier> CODEC = RecordCodecBuilder.create(
      instance -> instance.group(
               ModifierCondition.CODEC.listOf().optionalFieldOf("conditions", List.of()).forGetter(CustomPoseModifier::conditions),
               ModifierOperation.CODEC.fieldOf("operation").forGetter(CustomPoseModifier::operation),
               ModelPartGetter.CODEC.fieldOf("part").forGetter(CustomPoseModifier::part),
               ModelPartProperty.CODEC.fieldOf("property").forGetter(CustomPoseModifier::property),
               Codec.FLOAT.fieldOf("value").forGetter(CustomPoseModifier::value)
            )
            .apply(instance, CustomPoseModifier::new)
   );

   @Override
   public String getId() {
      return "custom";
   }

   @Override
   public boolean isModelSupported(ModelType<?> modelType) {
      return modelType.hasPart(this.part.partName());
   }

   @Override
   public void apply(Model model, LivingEntity user, float age) {
      if (!ModifierCondition.anyFails(this.conditions, model, user)) {
         this.operation.apply(this.part.getPart(model), this.property, this.value);
      }
   }

   public static CustomPoseModifier.CustomPoseModifierBuilder builder() {
      return new CustomPoseModifier.CustomPoseModifierBuilder();
   }

   public static class CustomPoseModifierBuilder {
      private Builder<ModifierCondition> conditions;
      private ModifierOperation operation;
      private ModelPartGetter part;
      private ModelPartProperty property;
      private float value;

      CustomPoseModifierBuilder() {
      }

      public CustomPoseModifier.CustomPoseModifierBuilder condition(ModifierCondition condition) {
         if (this.conditions == null) {
            this.conditions = ImmutableList.builder();
         }

         this.conditions.add(condition);
         return this;
      }

      public CustomPoseModifier.CustomPoseModifierBuilder conditions(Iterable<? extends ModifierCondition> conditions) {
         if (conditions == null) {
            throw new NullPointerException("conditions cannot be null");
         } else {
            if (this.conditions == null) {
               this.conditions = ImmutableList.builder();
            }

            this.conditions.addAll(conditions);
            return this;
         }
      }

      public CustomPoseModifier.CustomPoseModifierBuilder clearConditions() {
         this.conditions = null;
         return this;
      }

      public CustomPoseModifier.CustomPoseModifierBuilder operation(ModifierOperation operation) {
         this.operation = operation;
         return this;
      }

      public CustomPoseModifier.CustomPoseModifierBuilder part(ModelPartGetter part) {
         this.part = part;
         return this;
      }

      public CustomPoseModifier.CustomPoseModifierBuilder property(ModelPartProperty property) {
         this.property = property;
         return this;
      }

      public CustomPoseModifier.CustomPoseModifierBuilder value(float value) {
         this.value = value;
         return this;
      }

      public CustomPoseModifier build() {
         List<ModifierCondition> conditions = this.conditions == null ? ImmutableList.of() : this.conditions.build();
         return new CustomPoseModifier(conditions, this.operation, this.part, this.property, this.value);
      }

      @Override
      public String toString() {
         return "CustomPoseModifier.CustomPoseModifierBuilder(conditions="
            + this.conditions
            + ", operation="
            + this.operation
            + ", part="
            + this.part
            + ", property="
            + this.property
            + ", value="
            + this.value
            + ")";
      }
   }
}
