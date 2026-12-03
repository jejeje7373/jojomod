package net.arna.jcraft.common.advancements;

import com.google.gson.JsonObject;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.advancements.critereon.AbstractCriterionTriggerInstance;
import net.minecraft.advancements.critereon.ContextAwarePredicate;
import net.minecraft.advancements.critereon.DeserializationContext;
import net.minecraft.advancements.critereon.SimpleCriterionTrigger;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

public class Hamon6Trigger extends SimpleCriterionTrigger<Hamon6Trigger.TriggerInstance> {
   public static final ResourceLocation ID = JCraft.id("hamon6");

   public ResourceLocation getId() {
      return ID;
   }

   protected Hamon6Trigger.TriggerInstance createInstance(JsonObject json, ContextAwarePredicate predicate, DeserializationContext deserializationContext) {
      return new Hamon6Trigger.TriggerInstance(predicate);
   }

   public void trigger(ServerPlayer player) {
      this.trigger(player, ti -> JUtils.hasAdvancement(player, Hamon5Trigger.ID));
   }

   public static class TriggerInstance extends AbstractCriterionTriggerInstance {
      public TriggerInstance(ContextAwarePredicate player) {
         super(Hamon6Trigger.ID, player);
      }

      public static Hamon6Trigger.TriggerInstance trigger() {
         return new Hamon6Trigger.TriggerInstance(ContextAwarePredicate.ANY);
      }
   }
}
