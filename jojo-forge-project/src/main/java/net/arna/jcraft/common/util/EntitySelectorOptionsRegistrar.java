package net.arna.jcraft.common.util;

import java.util.function.Predicate;
import net.minecraft.commands.arguments.selector.EntitySelectorParser;
import net.minecraft.commands.arguments.selector.options.EntitySelectorOptions.Modifier;
import net.minecraft.network.chat.Component;

public interface EntitySelectorOptionsRegistrar {
   void register(String var1, Modifier var2, Predicate<EntitySelectorParser> var3, Component var4);
}
