package net.arna.jcraft.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.arna.jcraft.common.attack.moves.ranger.RangerFocusMove;
import net.arna.jcraft.common.spec.RangerSpec;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin({Entity.class})
public abstract class EntityMixin {
   @ModifyReturnValue(
      method = {"getTeamColor"},
      at = {@At("RETURN")}
   )
   private int jcraft$rangerFocusOutlineColor(int original) {
      LocalPlayer player = Minecraft.getInstance().player;
      return player != null
            && JUtils.getSpec(player) instanceof RangerSpec
            && JComponentPlatformUtils.getGunslinger(player).isFocusActive()
            && RangerFocusMove.selectOutlineTarget(player) == (Entity)(Object)this
         ? -43691
         : original;
   }
}
