package com.blockclover.client.npc;

import com.blockclover.client.magic.ClientLotusEffects;
import com.blockclover.npc.CloverBeast;
import com.blockclover.npc.CreatureData;
import com.geckolib.constant.dataticket.DataTicket;
import com.geckolib.model.DefaultedEntityGeoModel;
import com.geckolib.renderer.GeoEntityRenderer;
import com.geckolib.renderer.base.BoneSnapshots;
import com.geckolib.renderer.base.GeoRenderState;
import com.geckolib.renderer.base.GeoRenderer;
import com.geckolib.renderer.base.RenderPassInfo;
import com.geckolib.renderer.layer.builtin.AutoGlowingGeoLayer;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.TreeMap;
import java.util.Map.Entry;
import java.util.function.DoubleUnaryOperator;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;
import org.jspecify.annotations.Nullable;

final class BeastRenderer<R extends LivingEntityRenderState & GeoRenderState> extends GeoEntityRenderer<CloverBeast, R> {
   private static final DataTicket<Float> COUGH_JAW = DataTicket.create("blockclover_cough_jaw", Float.class);
   @Nullable
   private final DoubleUnaryOperator jawSampler;

   BeastRenderer(Context context, EntityType<CloverBeast> type) {
      this(context, BuiltInRegistries.ENTITY_TYPE.getKey(type));
   }

   private BeastRenderer(Context context, Identifier id) {
      super(context, new DefaultedEntityGeoModel(id));
      CreatureData data = CreatureData.get(id.getPath());
      this.withScale(data.scale());
      this.shadowRadius = data.width() * 0.6F;
      this.jawSampler = loadJawSampler(id);
      String glowPath = "textures/entity/" + id.getPath() + "_glowmask.png";
      if (BeastRenderer.class.getResource("/assets/" + id.getNamespace() + "/" + glowPath) != null) {
         this.withRenderLayer(new BeastRenderer.CreatureGlowLayer(this, Identifier.fromNamespaceAndPath(id.getNamespace(), glowPath)));
      }
   }

   public void addRenderData(CloverBeast animatable, @Nullable Void relatedObject, R renderState, float partialTick) {
      super.addRenderData(animatable, relatedObject, renderState, partialTick);
      if (this.jawSampler != null && animatable.level() != null) {
         double now = (double)animatable.level().getGameTime() + partialTick;
         double deg = ClientLotusEffects.beastCoughJaw(animatable, now, this.jawSampler);
         if (deg != 0.0) {
            renderState.addGeckolibData(COUGH_JAW, (float)Math.toRadians(deg));
         }
      }
   }

   public void adjustModelBonesForRender(RenderPassInfo<R> renderPassInfo, BoneSnapshots snapshots) {
      super.adjustModelBonesForRender(renderPassInfo, snapshots);
      Float jawRad = (Float)((GeoRenderState)((LivingEntityRenderState)renderPassInfo.renderState())).getGeckolibData(COUGH_JAW);
      if (jawRad != null && jawRad != 0.0F) {
         snapshots.ifPresent("jaw", snap -> snap.setRotX(snap.getRotX() + jawRad));
      }
   }

   public boolean shouldShowName(CloverBeast beast, double distance) {
      return false;
   }

   @Nullable
   private static DoubleUnaryOperator loadJawSampler(Identifier id) {
      String path = id.getPath();

      String clip = switch (path) {
         case "boar", "saussy_boar" -> "hit";
         case "wolf", "wild_wolf" -> "pounce";
         default -> null;
      };
      if (clip == null) {
         return null;
      } else {
         String resource = "/assets/" + id.getNamespace() + "/geckolib/animations/entity/" + path + ".animation.json";

         try {
            Object bones;
            try (InputStream in = BeastRenderer.class.getResourceAsStream(resource)) {
               if (in == null) {
                  return null;
               }

               JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
               JsonObject anims = root.getAsJsonObject("animations");
               if (anims != null && anims.has(clip)) {
                  JsonObject bonesx = anims.getAsJsonObject(clip).getAsJsonObject("bones");
                  if (bonesx != null && bonesx.has("jaw")) {
                     JsonObject rot = bonesx.getAsJsonObject("jaw").getAsJsonObject("rotation");
                     if (rot == null) {
                        return null;
                     }

                     TreeMap<Double, Double> keys = new TreeMap<>();

                     for (Entry<String, JsonElement> e : rot.entrySet()) {
                        double t = Double.parseDouble(e.getKey());
                        JsonElement v = e.getValue();
                        double deg = v.isJsonObject() && v.getAsJsonObject().has("vector")
                           ? v.getAsJsonObject().getAsJsonArray("vector").get(0).getAsDouble()
                           : (v.isJsonArray() ? v.getAsJsonArray().get(0).getAsDouble() : 0.0);
                        keys.put(t, -deg);
                     }

                     if (keys.isEmpty()) {
                        return null;
                     }

                     double[] ts = new double[keys.size()];
                     double[] vs = new double[keys.size()];
                     int i = 0;

                     for (Entry<Double, Double> e : keys.entrySet()) {
                        ts[i] = e.getKey();
                        vs[i] = e.getValue();
                        i++;
                     }

                     return sec -> {
                        if (sec <= ts[0]) {
                           return vs[0];
                        } else {
                           int last = ts.length - 1;
                           if (sec >= ts[last]) {
                              return vs[last];
                           } else {
                              int hi = 1;

                              while (hi < last && ts[hi] < sec) {
                                 hi++;
                              }

                              int lo = hi - 1;
                              double span = ts[hi] - ts[lo];
                              double f = span > 1.0E-9 ? (sec - ts[lo]) / span : 0.0;
                              return vs[lo] + (vs[hi] - vs[lo]) * f;
                           }
                        }
                     };
                  }

                  return null;
               }

               bones = null;
            }

            return (DoubleUnaryOperator)bones;
         } catch (Exception var19) {
            return null;
         }
      }
   }

   private static final class CreatureGlowLayer<R extends LivingEntityRenderState & GeoRenderState> extends AutoGlowingGeoLayer<CloverBeast, Void, R> {
      private final Identifier glowTexture;

      CreatureGlowLayer(GeoRenderer<CloverBeast, Void, R> renderer, Identifier glowTexture) {
         super(renderer);
         this.glowTexture = glowTexture;
      }

      protected Identifier getTextureResource(R renderState) {
         return this.glowTexture;
      }

      protected boolean shouldAddZOffset(R renderState) {
         return true;
      }
   }
}
