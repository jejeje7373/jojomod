package net.samuel.softandwet.forge.mixin;

import net.arna.jcraft.api.Attacks;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(
   value = {Attacks.class},
   remap = false
)
public interface LegacyCombatMixin {
}
