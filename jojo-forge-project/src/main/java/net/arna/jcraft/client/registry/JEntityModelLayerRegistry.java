package net.arna.jcraft.client.registry;

import java.util.HashMap;
import java.util.Map.Entry;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.arna.jcraft.client.model.entity.StandMeteorModel;
import net.arna.jcraft.client.renderer.entity.StandMeteorRenderer;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.builders.LayerDefinition;

public class JEntityModelLayerRegistry {
   private static final HashMap<ModelLayerLocation, Supplier<LayerDefinition>> modelLayers = new HashMap<>();

   public static void init(Consumer<Entry<ModelLayerLocation, Supplier<LayerDefinition>>> consumer) {
      modelLayers.entrySet().forEach(consumer);
   }

   static {
      modelLayers.put(StandMeteorRenderer.STAND_METEOR_LAYER, StandMeteorModel::createBodyLayer);
   }
}
