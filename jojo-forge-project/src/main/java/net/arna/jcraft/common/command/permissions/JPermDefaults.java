package net.arna.jcraft.common.command.permissions;

import java.util.function.Predicate;
import net.minecraft.commands.CommandSourceStack;

public final class JPermDefaults {
   public static final Predicate<CommandSourceStack> ALL = source -> true;
   public static final Predicate<CommandSourceStack> OP = source -> source.hasPermission(2);
   public static final Predicate<CommandSourceStack> NONE = source -> false;
   public static final Predicate<CommandSourceStack> OP_OR_SINGLEPLAYER = source -> source.hasPermission(2)
         || source.getServer() != null && source.getServer().isSingleplayer();

   private JPermDefaults() {
   }
}
