package net.arna.jcraft.common.advancements;

import com.google.gson.JsonObject;
import net.arna.jcraft.JCraft;
import net.minecraft.advancements.critereon.AbstractCriterionTriggerInstance;
import net.minecraft.advancements.critereon.ContextAwarePredicate;
import net.minecraft.advancements.critereon.DeserializationContext;
import net.minecraft.advancements.critereon.SimpleCriterionTrigger;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

public class Hamon1Trigger extends SimpleCriterionTrigger<Hamon1Trigger.TriggerInstance> {
   public static final ResourceLocation ID = JCraft.id("hamon1");

   public ResourceLocation getId() {
      return ID;
   }

   protected Hamon1Trigger.TriggerInstance createInstance(JsonObject json, ContextAwarePredicate predicate, DeserializationContext deserializationContext) {
      return new Hamon1Trigger.TriggerInstance(predicate);
   }

   public void trigger(ServerPlayer player) {
      this.trigger(player, obj -> true);
   }

   public static class TriggerInstance extends AbstractCriterionTriggerInstance {
      public TriggerInstance(ContextAwarePredicate player) {
         super(Hamon1Trigger.ID, player);
      }

      public static Hamon1Trigger.TriggerInstance trigger() {
         return new Hamon1Trigger.TriggerInstance(ContextAwarePredicate.ANY);
      }
   }
}
