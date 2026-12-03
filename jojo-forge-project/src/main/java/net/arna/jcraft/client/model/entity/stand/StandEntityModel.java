package net.arna.jcraft.client.model.entity.stand;

import java.util.List;
import java.util.stream.IntStream;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.api.stand.StandType;
import net.minecraft.resources.ResourceLocation;

public class StandEntityModel<E extends StandEntity<?, ?>> {
   private final StandType type;
   private final ResourceLocation model;
   private final List<ResourceLocation> skins;
   private final ResourceLocation animation;
   private final float torsoPitchOffset;
   private final float headPitchOffset;
   private final float velInfluence;

   public StandEntityModel(StandType type) {
      this(type, 0.0F, 0.0F);
   }

   public StandEntityModel(StandType type, float torsoPitchOffset, float headPitchOffset) {
      this(type, torsoPitchOffset, headPitchOffset, 90.0F);
   }

   public StandEntityModel(StandType type, float torsoPitchOffset, float headPitchOffset, float velInfluence) {
      this.type = type;
      this.model = type.getId().withPath(path -> "geo/" + path + ".geo.json");
      this.skins = IntStream.rangeClosed(0, 3)
         .mapToObj(i -> type.getId().withPath(path -> String.format("textures/entity/stands/%s/%s.png", path, i == 0 ? "default" : "skin" + i)))
         .toList();
      this.animation = type.getId().withPath(path -> "animations/" + path + ".animation.json");
      this.torsoPitchOffset = torsoPitchOffset;
      this.headPitchOffset = headPitchOffset;
      this.velInfluence = velInfluence;
   }

   protected boolean skipCustomAnimations() {
      return false;
   }
}
