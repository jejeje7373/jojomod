package net.arna.jcraft.mixin;

import java.util.function.Predicate;
import net.arna.jcraft.JCraft;
import net.minecraft.commands.arguments.selector.EntitySelectorParser;
import net.minecraft.commands.arguments.selector.options.EntitySelectorOptions;
import net.minecraft.commands.arguments.selector.options.EntitySelectorOptions.Modifier;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({EntitySelectorOptions.class})
public abstract class EntitySelectorOptionsMixin {
   @Shadow
   private static void register(String id, Modifier handler, Predicate<EntitySelectorParser> predicate, Component tooltip) {
   }

   @Inject(
      method = {"bootStrap"},
      at = {@At("RETURN")}
   )
   private static void registerJCraftOptions(CallbackInfo ci) {
      JCraft.registerEntitySelectorOptions((id, handler, predicate, tooltip) -> register(id, handler, predicate, tooltip));
   }
}
