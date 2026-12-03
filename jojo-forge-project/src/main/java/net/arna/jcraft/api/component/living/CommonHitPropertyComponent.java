package net.arna.jcraft.api.component.living;

import com.mojang.serialization.Codec;
import net.arna.jcraft.api.component.JComponent;
import net.arna.jcraft.common.util.JCodecUtils;
import net.minecraft.world.phys.Vec3;

public interface CommonHitPropertyComponent extends JComponent {
   long endHitAnimTime();

   Vec3 getRandomRotation();

   CommonHitPropertyComponent.HitAnimation getHitAnimation();

   void setHitAnimation(CommonHitPropertyComponent.HitAnimation var1, int var2);

   public static enum HitAnimation {
      HIGH,
      MID,
      LOW,
      CRUSH,
      LAUNCH,
      ROLL;

      public static final Codec<CommonHitPropertyComponent.HitAnimation> CODEC = JCodecUtils.createEnumCodec(CommonHitPropertyComponent.HitAnimation.class);
   }
}
