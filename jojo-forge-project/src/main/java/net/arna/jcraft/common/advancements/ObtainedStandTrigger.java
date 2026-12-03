package net.arna.jcraft.common.advancements;

import com.google.gson.JsonObject;
import com.google.gson.JsonSyntaxException;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.JRegistries;
import net.arna.jcraft.api.stand.StandType;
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

public class ObtainedStandTrigger extends SimpleCriterionTrigger<ObtainedStandTrigger.TriggerInstance> {
   public static final ResourceLocation ID = JCraft.id("obtained_stand");

   public ResourceLocation getId() {
      return ID;
   }

   protected ObtainedStandTrigger.TriggerInstance createInstance(
      JsonObject json, ContextAwarePredicate predicate, DeserializationContext deserializationContext
   ) {
      StandType type = null;
      if (json.has("stand")) {
         ResourceLocation resourceLocation = new ResourceLocation(GsonHelper.getAsString(json, "stand"));
         type = (StandType)JRegistries.STAND_TYPE_REGISTRY.get(resourceLocation);
         if (type == null) {
            throw new JsonSyntaxException("Unknown stand '" + resourceLocation + "'");
         }
      }

      return new ObtainedStandTrigger.TriggerInstance(predicate, type);
   }

   public void trigger(ServerPlayer player, @NotNull StandType type) {
      this.trigger(player, trigger -> trigger.matches(type));
   }

   public static class TriggerInstance extends AbstractCriterionTriggerInstance {
      @Nullable
      private final StandType type;

      public TriggerInstance(ContextAwarePredicate player, @Nullable StandType type) {
         super(ObtainedStandTrigger.ID, player);
         this.type = type;
      }

      public static ObtainedStandTrigger.TriggerInstance obtainedStand(@Nullable StandType type) {
         return new ObtainedStandTrigger.TriggerInstance(ContextAwarePredicate.ANY, type);
      }

      public static ObtainedStandTrigger.TriggerInstance obtainedStand() {
         return obtainedStand(null);
      }

      public boolean matches(@Nullable StandType type) {
         return this.type == null || this.type == type;
      }

      @NotNull
      public JsonObject serializeToJson(@NotNull SerializationContext context) {
         JsonObject jsonObject = super.serializeToJson(context);
         if (this.type != null) {
            jsonObject.addProperty("stand", JRegistries.STAND_TYPE_REGISTRY.getId(this.type).toString());
         }

         return jsonObject;
      }
   }
}
