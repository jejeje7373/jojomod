package net.samuel.softandwet.mixin;

import com.mojang.brigadier.context.CommandContext;
import net.arna.jcraft.api.component.living.CommonStandComponent;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.common.command.SetStandCommand;
import net.minecraft.util.RandomSource;
import net.samuel.softandwet.util.SpinSoftAndWetSwapHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Desc;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(
   value = {SetStandCommand.class},
   remap = false
)
public abstract class SetStandCommandMixin {
   @Redirect(
      target = {@Desc(
         owner = SetStandCommand.class,
         value = "executeSet",
         args = {CommandContext.class, StandType.class, int.class, RandomSource.class},
         ret = int.class
      )},
      at = @At(
         value = "INVOKE",
         target = "Lnet/arna/jcraft/api/component/living/CommonStandComponent;setTypeAndSkin(Lnet/arna/jcraft/api/stand/StandType;IZ)V"
      ),
      remap = false
   )
   private static void saw$setFromCommand(CommonStandComponent component, StandType type, int skin, boolean loading) {
      SpinSoftAndWetSwapHandler.withCommandAssignment(() -> component.setTypeAndSkin(type, skin, loading));
   }

   @Redirect(
      target = {@Desc(
         owner = SetStandCommand.class,
         value = "executeSet",
         args = {CommandContext.class, StandType.class, int.class, RandomSource.class},
         ret = int.class
      )},
      at = @At(
         value = "INVOKE",
         target = "Lnet/arna/jcraft/api/component/living/CommonStandComponent;setType(Lnet/arna/jcraft/api/stand/StandType;)V"
      ),
      remap = false
   )
   private static void saw$randomFromCommand(CommonStandComponent component, StandType type) {
      SpinSoftAndWetSwapHandler.withCommandAssignment(() -> component.setType(type));
   }
}
