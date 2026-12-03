package net.arna.jcraft.api.pose;

import com.google.common.collect.ImmutableMap;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Map.Entry;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;

public class ModelType<T extends Model> {
   private static final Map<String, ModelType<?>> FROM_NAME = new HashMap<>();
   private static final Map<Class<? extends Model>, ModelType<?>> FROM_CLASS = new HashMap<>();
   public static final ModelType<HumanoidModel<?>> HUMANOID = new ModelType<>(
      "humanoid",
      castClass(HumanoidModel.class),
      Map.of(
         "head",
         m -> m.head,
         "hat",
         m -> m.hat,
         "body",
         m -> m.body,
         "rightArm",
         m -> m.rightArm,
         "leftArm",
         m -> m.leftArm,
         "rightLeg",
         m -> m.rightLeg,
         "leftLeg",
         m -> m.leftLeg
      )
   );
   public static final Codec<ModelType<?>> CODEC = Codec.STRING.comapFlatMap(name -> {
      ModelType<?> modelType = FROM_NAME.get(name);
      return modelType != null ? DataResult.success(modelType) : DataResult.error(() -> "Model type " + name + " not found");
   }, ModelType::getName);
   private final String name;
   private final Class<T> modelClass;
   private final Map<String, Function<T, ModelPart>> parts;

   private ModelType(String name, Class<T> modelClass, Map<String, Function<T, ModelPart>> parts) {
      FROM_NAME.put(name.toLowerCase(Locale.ROOT), this);
      FROM_CLASS.put(modelClass, this);
      this.name = name;
      this.modelClass = modelClass;
      this.parts = ImmutableMap.copyOf(parts);
   }

   private static <T extends Model> Class<T> castClass(Class<?> clazz) {
      return (Class<T>)clazz;
   }

   public static boolean isSupported(LivingEntity entity) {
      if (Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(entity) instanceof LivingEntityRenderer<?, ?> livingRenderer) {
         ModelType<?> modelType = fromClassRaw(livingRenderer.getModel().getClass());
         return modelType != null;
      } else {
         return false;
      }
   }

   public static Map<String, ModelType<?>> getAllModelTypes() {
      return ImmutableMap.copyOf(FROM_NAME);
   }

   @Nullable
   public static ModelType<?> fromName(String name) {
      return FROM_NAME.get(name.toLowerCase(Locale.ROOT));
   }

   private static <T extends Model> ModelType<T> fromClassRaw(Class<? extends T> modelClass) {
      ModelType<?> modelType = FROM_CLASS.get(modelClass);
      if (modelType != null) {
         return (ModelType<T>)modelType;
      } else {
         for (Entry<Class<? extends Model>, ModelType<?>> entry : FROM_CLASS.entrySet()) {
            if (entry.getKey().isAssignableFrom(modelClass)) {
               FROM_CLASS.put(modelClass, entry.getValue());
               return (ModelType<T>)entry.getValue();
            }
         }

         return null;
      }
   }

   public static <T extends Model> ModelType<T> fromClass(Class<? extends T> modelClass) {
      ModelType<T> modelType = fromClassRaw(modelClass);
      if (modelType == null) {
         throw new IllegalArgumentException("Model type for class " + modelClass.getSimpleName() + " not found");
      } else {
         return modelType;
      }
   }

   public boolean hasPart(String partName) {
      return this.parts.containsKey(partName);
   }

   public ModelPart getPart(T model, String partName) {
      Function<T, ModelPart> partFunction = this.parts.get(partName);
      if (partFunction != null) {
         return partFunction.apply(model);
      } else {
         throw new IllegalArgumentException("Part " + partName + " not found in model " + this.modelClass.getSimpleName());
      }
   }

   public String getName() {
      return this.name;
   }

   public Class<T> getModelClass() {
      return this.modelClass;
   }
}
