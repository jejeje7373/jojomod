package com.blockclover.mixin;

import com.mojang.serialization.Lifecycle;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.resources.ResourceKey;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin({MappedRegistry.class})
public abstract class MappedRegistryMixin {
   @ModifyVariable(
      method = {"register(ILnet/minecraft/resources/ResourceKey;Ljava/lang/Object;Lnet/minecraft/core/RegistrationInfo;)Lnet/minecraft/core/Holder$Reference;"},
      at = @At("HEAD"),
      argsOnly = true
   )
   private RegistrationInfo blockclover$stableOwnEntries(RegistrationInfo info, int id, ResourceKey<?> key, Object value, RegistrationInfo original) {
      return info.lifecycle() != Lifecycle.stable()
            && "blockclover".equals(key.identifier().getNamespace())
            && info.knownPackInfo().filter(pack -> "neoforge".equals(pack.namespace())).isPresent()
         ? new RegistrationInfo(info.knownPackInfo(), Lifecycle.stable())
         : info;
   }
}
