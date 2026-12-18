package com.blockclover.mixin;

import java.util.List;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin({GuiRenderState.class})
public interface NameplateStrata {
   @Accessor("strata")
   List<Object> blockclover$strata();
}
