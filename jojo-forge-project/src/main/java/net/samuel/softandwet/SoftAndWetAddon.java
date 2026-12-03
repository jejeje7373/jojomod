package net.samuel.softandwet;

import net.minecraft.resources.ResourceLocation;
import net.samuel.softandwet.registry.SoftAndWetRegistries;
import net.samuel.softandwet.util.PlunderPlayerState;
import net.samuel.softandwet.util.SoftAndWetEffectTracker;
import net.samuel.softandwet.util.SoftAndWetNetworking;
import net.samuel.softandwet.util.SpinSoftAndWetSwapHandler;

public final class SoftAndWetAddon {
   public static final String MOD_ID = "jcraft_soft_and_wet_addon";
   public static final String JCRAFT_ID = "jcraft_saw";

   private SoftAndWetAddon() {
   }

   public static void init() {
      SoftAndWetServerConfig.init();
      SoftAndWetRegistries.register();
      SoftAndWetNetworking.register();
      SoftAndWetEffectTracker.init();
      SpinSoftAndWetSwapHandler.init();
      PlunderPlayerState.init();
   }

   public static ResourceLocation id(String path) {
      return new ResourceLocation("jcraft_soft_and_wet_addon", path);
   }

   public static ResourceLocation jcraftId(String path) {
      return new ResourceLocation("jcraft_saw", path);
   }
}
