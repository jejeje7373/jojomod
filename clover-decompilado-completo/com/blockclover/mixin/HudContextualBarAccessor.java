package com.blockclover.mixin;

import com.mojang.datafixers.util.Pair;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.contextualbar.ContextualBar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin({Hud.class})
public interface HudContextualBarAccessor {
   @Accessor("contextualInfoBar")
   Pair<?, ContextualBar> blockclover$contextualInfoBar();
}
