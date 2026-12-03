package net.arna.jcraft.common.advancements;

import com.google.gson.JsonObject;
import com.google.gson.JsonSyntaxException;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.JRegistries;
import net.arna.jcraft.api.spec.SpecType;
import net.minecraft.advancements.critereon.AbstractCriterionTriggerInstance;
import net.minecraft.advancements.critereon.ContextAwarePredicate;
import net.minecraft.advancements.critereon.DeserializationContext;
import net.minecraft.advancements.critereon.SerializationContext;
import net.minecraft.advancements.critereon.SimpleCriterionTrigger;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.GsonHelper;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class ObtainedSpecTrigger extends SimpleCriterionTrigger<ObtainedSpecTrigger.TriggerInstance> {
   public static final ResourceLocation ID = JCraft.id("obtained_spec");

   public ResourceLocation getId() {
      return ID;
   }

   protected ObtainedSpecTrigger.TriggerInstance createInstance(JsonObject json, ContextAwarePredicate predicate, DeserializationContext deserializationContext) {
      SpecType type = null;
      if (json.has("spec")) {
         ResourceLocation resourceLocation = new ResourceLocation(GsonHelper.getAsString(json, "spec"));
         type = (SpecType)JRegistries.SPEC_TYPE_REGISTRY.get(resourceLocation);
         if (type == null) {
            throw new JsonSyntaxException("Unknown spec '" + resourceLocation + "'");
         }
      }

      return new ObtainedSpecTrigger.TriggerInstance(predicate, type);
   }

   public void trigger(ServerPlayer player, @NotNull SpecType type) {
      this.trigger(player, trigger -> trigger.matches(type));
   }

   public static class TriggerInstance extends AbstractCriterionTriggerInstance {
      @Nullable
      private final SpecType type;

      public TriggerInstance(ContextAwarePredicate player, @Nullable SpecType type) {
         super(ObtainedSpecTrigger.ID, player);
         this.type = type;
      }

      public static ObtainedSpecTrigger.TriggerInstance obtainedSpec(@Nullable SpecType type) {
         return new ObtainedSpecTrigger.TriggerInstance(ContextAwarePredicate.ANY, type);
      }

      public static ObtainedSpecTrigger.TriggerInstance obtainedSpec() {
         return obtainedSpec(null);
      }

      public boolean matches(@Nullable SpecType type) {
         return this.type == null || this.type == type;
      }

      @NotNull
      public JsonObject serializeToJson(@NotNull SerializationContext context) {
         JsonObject jsonObject = super.serializeToJson(context);
         if (this.type != null) {
            jsonObject.addProperty("spec", JRegistries.SPEC_TYPE_REGISTRY.getId(this.type).toString());
         }

         return jsonObject;
      }
   }
}
