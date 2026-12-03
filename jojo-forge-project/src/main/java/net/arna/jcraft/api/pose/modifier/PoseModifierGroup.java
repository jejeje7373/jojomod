package net.arna.jcraft.api.pose.modifier;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableList.Builder;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.arna.jcraft.api.pose.ModelType;
import net.arna.jcraft.api.pose.ModifierCondition;
import net.arna.jcraft.api.pose.PoseModifiers;
import net.minecraft.client.model.Model;
import net.minecraft.world.entity.LivingEntity;

public record PoseModifierGroup(List<ModifierCondition> conditions, List<IPoseModifier> modifiers) implements IPoseModifier {
   public static final String ID = "group";
   public static final Codec<PoseModifierGroup> CODEC = RecordCodecBuilder.create(
      instance -> instance.group(
               ModifierCondition.CODEC.listOf().optionalFieldOf("conditions", List.of()).forGetter(PoseModifierGroup::conditions),
               PoseModifiers.CODEC.listOf().fieldOf("modifiers").forGetter(PoseModifierGroup::modifiers)
            )
            .apply(instance, PoseModifierGroup::new)
   );

   @Override
   public String getId() {
      return "group";
   }

   @Override
   public boolean isModelSupported(ModelType<?> modelType) {
      return this.modifiers.stream().allMatch(modifier -> modifier.isModelSupported(modelType));
   }

   @Override
   public void apply(Model model, LivingEntity user, float age) {
      if (!ModifierCondition.anyFails(this.conditions, model, user)) {
         for (IPoseModifier modifier : this.modifiers) {
            modifier.apply(model, user, age);
         }
      }
   }

   public static PoseModifierGroup.PoseModifierGroupBuilder builder() {
      return new PoseModifierGroup.PoseModifierGroupBuilder();
   }

   public static class PoseModifierGroupBuilder {
      private Builder<ModifierCondition> conditions;
      private Builder<IPoseModifier> modifiers;

      PoseModifierGroupBuilder() {
      }

      public PoseModifierGroup.PoseModifierGroupBuilder condition(ModifierCondition condition) {
         if (this.conditions == null) {
            this.conditions = ImmutableList.builder();
         }

         this.conditions.add(condition);
         return this;
      }

      public PoseModifierGroup.PoseModifierGroupBuilder conditions(Iterable<? extends ModifierCondition> conditions) {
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

      public PoseModifierGroup.PoseModifierGroupBuilder clearConditions() {
         this.conditions = null;
         return this;
      }

      public PoseModifierGroup.PoseModifierGroupBuilder modifier(IPoseModifier modifier) {
         if (this.modifiers == null) {
            this.modifiers = ImmutableList.builder();
         }

         this.modifiers.add(modifier);
         return this;
      }

      public PoseModifierGroup.PoseModifierGroupBuilder modifiers(Iterable<? extends IPoseModifier> modifiers) {
         if (modifiers == null) {
            throw new NullPointerException("modifiers cannot be null");
         } else {
            if (this.modifiers == null) {
               this.modifiers = ImmutableList.builder();
            }

            this.modifiers.addAll(modifiers);
            return this;
         }
      }

      public PoseModifierGroup.PoseModifierGroupBuilder clearModifiers() {
         this.modifiers = null;
         return this;
      }

      public PoseModifierGroup build() {
         List<ModifierCondition> conditions = this.conditions == null ? ImmutableList.of() : this.conditions.build();
         List<IPoseModifier> modifiers = this.modifiers == null ? ImmutableList.of() : this.modifiers.build();
         return new PoseModifierGroup(conditions, modifiers);
      }

      @Override
      public String toString() {
         return "PoseModifierGroup.PoseModifierGroupBuilder(conditions=" + this.conditions + ", modifiers=" + this.modifiers + ")";
      }
   }
}
