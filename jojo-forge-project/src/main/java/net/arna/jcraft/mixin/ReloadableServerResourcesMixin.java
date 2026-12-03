package net.arna.jcraft.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import java.util.ArrayList;
import java.util.List;
import net.arna.jcraft.api.registry.JServerReloadListenerRegistry;
import net.minecraft.server.ReloadableServerResources;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(
   value = {ReloadableServerResources.class},
   priority = 100
)
public class ReloadableServerResourcesMixin {
   @ModifyReturnValue(
      method = {"listeners"},
      at = {@At("RETURN")}
   )
   private List<PreparableReloadListener> addListeners(List<PreparableReloadListener> original) {
      List<PreparableReloadListener> listeners = new ArrayList<>(original);
      JServerReloadListenerRegistry.register(listeners::add);
      return listeners;
   }
}
