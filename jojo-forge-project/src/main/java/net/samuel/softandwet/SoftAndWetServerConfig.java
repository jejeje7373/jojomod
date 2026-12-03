package net.samuel.softandwet;

import net.arna.jcraft.api.serverconfig.BooleanOption;
import net.arna.jcraft.common.config.JServerConfig;
import net.minecraft.resources.ResourceLocation;

public final class SoftAndWetServerConfig {
   private static final ResourceLocation CATEGORY = SoftAndWetAddon.jcraftId("soft_and_wet");
   public static final BooleanOption DISABLE_GB = new BooleanOption(SoftAndWetAddon.jcraftId("disable_gb"), CATEGORY, false);
   public static final BooleanOption REQUIRE_SPIN_FOR_GB = new BooleanOption(SoftAndWetAddon.jcraftId("require_spin_for_gb"), CATEGORY, true);

   private SoftAndWetServerConfig() {
   }

   public static void init() {
   }

   static {
      JServerConfig.init();
   }
}
