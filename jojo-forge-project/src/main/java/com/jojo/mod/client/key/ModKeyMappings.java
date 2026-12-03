package com.jojo.mod.client.key;

import com.mojang.blaze3d.platform.InputConstants.Type;
import net.minecraft.client.KeyMapping;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;

@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.MOD,
   value = {Dist.CLIENT}
)
public final class ModKeyMappings {
   public static final String CATEGORY = "key.categories.jojo";
   public static final KeyMapping STAND_TOGGLE = new KeyMapping("key.jojo.stand_toggle", Type.KEYSYM, 78, "key.categories.jojo");
   public static final KeyMapping STAND_GUARD = new KeyMapping("key.jojo.stand_guard", Type.KEYSYM, 70, "key.categories.jojo");
   public static final KeyMapping VAMPIRE_COMBAT_TOGGLE = new KeyMapping("key.jojo.vampire_combat_toggle", Type.KEYSYM, 82, "key.categories.jojo");
   public static final KeyMapping COMBAT_CAMERA_SIDE_TOGGLE = new KeyMapping("key.jojo.vampire_camera_side_toggle", Type.KEYSYM, 89, "key.categories.jojo");
   public static final KeyMapping POWER_SKILL_1 = new KeyMapping("key.jojo.vampire_skill_1", Type.KEYSYM, 90, "key.categories.jojo");
   public static final KeyMapping POWER_SKILL_2 = new KeyMapping("key.jojo.vampire_skill_2", Type.KEYSYM, 88, "key.categories.jojo");
   public static final KeyMapping POWER_SKILL_3 = new KeyMapping("key.jojo.vampire_skill_3", Type.KEYSYM, 67, "key.categories.jojo");
   public static final KeyMapping POWER_SKILL_4 = new KeyMapping("key.jojo.vampire_skill_4", Type.KEYSYM, 86, "key.categories.jojo");
   public static final KeyMapping POWER_SKILL_5 = new KeyMapping("key.jojo.vampire_skill_5", Type.KEYSYM, 71, "key.categories.jojo");
   public static final KeyMapping POWER_SPECIAL = new KeyMapping("key.jojo.power_special", Type.KEYSYM, 77, "key.categories.jojo");
   @Deprecated
   public static final KeyMapping VAMPIRE_SKILL_1 = POWER_SKILL_1;
   @Deprecated
   public static final KeyMapping VAMPIRE_SKILL_2 = POWER_SKILL_2;
   @Deprecated
   public static final KeyMapping VAMPIRE_SKILL_3 = POWER_SKILL_3;
   @Deprecated
   public static final KeyMapping VAMPIRE_SKILL_4 = POWER_SKILL_4;
   @Deprecated
   public static final KeyMapping VAMPIRE_SKILL_5 = POWER_SKILL_5;

   private ModKeyMappings() {
   }

   @SubscribeEvent
   public static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
      event.register(STAND_TOGGLE);
      event.register(STAND_GUARD);
      event.register(VAMPIRE_COMBAT_TOGGLE);
      event.register(COMBAT_CAMERA_SIDE_TOGGLE);
      event.register(POWER_SKILL_1);
      event.register(POWER_SKILL_2);
      event.register(POWER_SKILL_3);
      event.register(POWER_SKILL_4);
      event.register(POWER_SKILL_5);
      event.register(POWER_SPECIAL);
   }
}
