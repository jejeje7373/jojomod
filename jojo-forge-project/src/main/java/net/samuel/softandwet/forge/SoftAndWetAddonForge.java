package net.samuel.softandwet.forge;

import dev.architectury.platform.forge.EventBuses;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock;
import net.minecraftforge.eventbus.api.Event.Result;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.samuel.softandwet.SoftAndWetAddon;
import net.samuel.softandwet.util.PlunderBlockInteractions;

@Mod("jcraft_soft_and_wet_addon")
public final class SoftAndWetAddonForge {
   public SoftAndWetAddonForge() {
      EventBuses.registerModEventBus("jcraft_soft_and_wet_addon", FMLJavaModLoadingContext.get().getModEventBus());
      SoftAndWetAddon.init();
      PlunderBlockInteractions.setUseHook((player, level, hit) -> {
         RightClickBlock event = ForgeHooks.onRightClickBlock(player, InteractionHand.MAIN_HAND, hit.getBlockPos(), hit);
         return !event.isCanceled() && event.getUseBlock() != Result.DENY ? InteractionResult.PASS : InteractionResult.FAIL;
      });
   }
}
