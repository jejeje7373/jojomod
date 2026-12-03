package net.arna.jcraft.client.animlayer;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonConfiguration;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.api.layered.ModifierLayer;
import dev.kosmx.playerAnim.core.util.Vec3f;
import lombok.NonNull;

public class PlayerModifierLayer<T extends IAnimation> extends ModifierLayer<T> implements IAnimation {
   private static final FirstPersonConfiguration config = new FirstPersonConfiguration(true, true, true, true);

   @NonNull
   public Vec3f get3DTransform(@NonNull String modelName, @NonNull TransformType type, float tickDelta, @NonNull Vec3f value0) {
      if (modelName == null) {
         throw new NullPointerException("modelName is marked non-null but is null");
      } else if (type == null) {
         throw new NullPointerException("type is marked non-null but is null");
      } else if (value0 == null) {
         throw new NullPointerException("value0 is marked non-null but is null");
      } else {
         return super.get3DTransform(modelName, type, tickDelta, value0);
      }
   }

   public void setupAnim(float tickDelta) {
      super.setupAnim(tickDelta);
   }

   @NonNull
   public FirstPersonMode getFirstPersonMode(float tickDelta) {
      return FirstPersonMode.THIRD_PERSON_MODEL;
   }

   @NonNull
   public FirstPersonConfiguration getFirstPersonConfiguration(float tickDelta) {
      return config;
   }
}
