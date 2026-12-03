package net.arna.jcraft.common.command.permissions;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import java.util.function.Predicate;
import net.arna.jcraft.platform.JPermsPlatform;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;

public record JPerm(String name, Predicate<CommandSourceStack> fallback) {
   private static final DynamicCommandExceptionType NO_PERMISSION = new DynamicCommandExceptionType(
      node -> Component.translatable("jcraft.commands.error.no_permission", new Object[]{node})
   );

   public JPerm(String name, Predicate<CommandSourceStack> fallback) {
      JPerms.PERMS_MUT.put(name, this);
      this.name = name;
      this.fallback = fallback;
   }

   public JPerm(String name) {
      this(name, JPermDefaults.OP);
   }

   public boolean sourceHas(CommandSourceStack source) {
      return this.sourceHas(source, this.fallback.test(source));
   }

   public boolean sourceHas(CommandSourceStack source, boolean defaultValue) {
      return !source.isPlayer() ? defaultValue : JPermsPlatform.hasPerm(source.getPlayer(), this.name, defaultValue);
   }

   public Predicate<CommandSourceStack> require() {
      return this::sourceHas;
   }

   public Predicate<CommandSourceStack> require(boolean defaultValue) {
      return source -> this.sourceHas(source, defaultValue);
   }

   public void check(CommandSourceStack source) throws CommandSyntaxException {
      if (!this.sourceHas(source)) {
         throw NO_PERMISSION.create(this.name);
      }
   }
}
