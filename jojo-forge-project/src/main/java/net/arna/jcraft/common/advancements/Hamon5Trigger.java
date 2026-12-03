package net.arna.jcraft.common.advancements;

import com.google.gson.JsonObject;
import com.google.gson.JsonSyntaxException;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.advancements.critereon.AbstractCriterionTriggerInstance;
import net.minecraft.advancements.critereon.ContextAwarePredicate;
import net.minecraft.advancements.critereon.DeserializationContext;
import net.minecraft.advancements.critereon.SerializationContext;
import net.minecraft.advancements.critereon.SimpleCriterionTrigger;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.GsonHelper;
import org.jetbrains.annotations.NotNull;

public class Hamon5Trigger extends SimpleCriterionTrigger<Hamon5Trigger.TriggerInstance> {
   public static final ResourceLocation ID = JCraft.id("hamon5");

   public ResourceLocation getId() {
      return ID;
   }

   protected Hamon5Trigger.TriggerInstance createInstance(JsonObject json, ContextAwarePredicate predicate, DeserializationContext deserializationContext) {
      if (json.has("amount")) {
         int amount = GsonHelper.getAsInt(json, "amount");
         return new Hamon5Trigger.TriggerInstance(predicate, amount);
      } else {
         throw new JsonSyntaxException("Unknown amount of enemies to hit at least!");
      }
   }

   public void trigger(ServerPlayer player, int amount) {
      this.trigger(player, trigger -> JUtils.hasAdvancement(player, Hamon4Trigger.ID) && trigger.matches(amount));
   }

   public static class TriggerInstance extends AbstractCriterionTriggerInstance {
      private final int amount;

      public TriggerInstance(ContextAwarePredicate player, int amount) {
         super(Hamon5Trigger.ID, player);
         this.amount = amount;
      }

      public static Hamon5Trigger.TriggerInstance hitAtLeastEnemies(int amount) {
         return new Hamon5Trigger.TriggerInstance(ContextAwarePredicate.ANY, amount);
      }

      public boolean matches(int amount) {
         return amount >= this.amount;
      }

      @NotNull
      public JsonObject serializeToJson(@NotNull SerializationContext context) {
         JsonObject jsonObject = super.serializeToJson(context);
         jsonObject.addProperty("amount", this.amount);
         return jsonObject;
      }
   }
}
