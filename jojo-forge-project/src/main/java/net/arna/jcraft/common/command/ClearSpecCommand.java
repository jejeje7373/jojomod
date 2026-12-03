package net.arna.jcraft.common.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.Collection;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.registry.JSpecTypeRegistry;
import net.arna.jcraft.api.spec.SpecType;
import net.arna.jcraft.common.command.permissions.JPerms;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

public class ClearSpecCommand {
   public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
      dispatcher.register(
         (LiteralArgumentBuilder)Commands.literal("spec")
            .then(
               ((LiteralArgumentBuilder)Commands.literal("clear").requires(JPerms.SPEC_CLEAR.require()))
                  .then(Commands.argument("entities", EntityArgument.entities()).executes(ClearSpecCommand::run))
            )
      );
   }

   public static int run(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
      Collection<? extends Entity> targets = EntityArgument.getEntities(context, "entities");
      if (targets.isEmpty()) {
         return 0;
      } else {
         JPerms.checkTargets((CommandSourceStack)context.getSource(), targets, JPerms.SPEC_CLEAR_OTHERS);

         try {
            for (Entity entity : targets) {
               if (entity instanceof LivingEntity) {
                  LivingEntity living = (LivingEntity)entity;
                  SpecType specType = JComponentPlatformUtils.getSpecData(living).getType();
                  if (specType == JSpecTypeRegistry.HAMON.get()) {
                     JComponentPlatformUtils.getHamon(living).resetHamonCharge();
                  }

                  JComponentPlatformUtils.getSpecData(living).setType(null);
               }
            }

            return 1;
         } catch (Exception var6) {
            JCraft.LOGGER.error("Failed to clear spec!", var6);
            return 0;
         }
      }
   }
}
