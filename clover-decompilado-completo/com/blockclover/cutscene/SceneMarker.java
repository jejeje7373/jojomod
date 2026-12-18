package com.blockclover.cutscene;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

public record SceneMarker(String scene, String questStep, boolean finished) {
   public static final SceneMarker NONE = new SceneMarker("", "", true);
   public static final MapCodec<SceneMarker> CODEC = RecordCodecBuilder.mapCodec(
      i -> i.group(
            Codec.STRING.fieldOf("scene").forGetter(SceneMarker::scene),
            Codec.STRING.optionalFieldOf("quest_step", "").forGetter(SceneMarker::questStep),
            Codec.BOOL.optionalFieldOf("finished", false).forGetter(SceneMarker::finished)
         )
         .apply(i, SceneMarker::new)
   );

   public boolean isNone() {
      return this.scene.isEmpty();
   }

   public SceneMarker finish() {
      return new SceneMarker(this.scene, this.questStep, true);
   }
}
