package net.arna.jcraft.common.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.Collection;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.common.command.permissions.JPerms;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

public class StandBlockCommand {
   public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
      dispatcher.register(
         (LiteralArgumentBuilder)Commands.literal("stand")
            .then(
               ((LiteralArgumentBuilder)Commands.literal("block").requires(JPerms.STAND_BLOCK.require()))
                  .then(
                     Commands.argument("targets", EntityArgument.entities())
                        .then(Commands.argument("block", BoolArgumentType.bool()).executes(ctx -> run(ctx, (Boolean)ctx.getArgument("block", Boolean.class))))
                  )
            )
      );
   }

   public static int run(CommandContext<CommandSourceStack> ctx, boolean block) throws CommandSyntaxException {
      Collection<? extends Entity> targets = EntityArgument.getEntities(ctx, "targets");
      if (targets.isEmpty()) {
         return 0;
      } else {
         JPerms.checkTargets((CommandSourceStack)ctx.getSource(), targets, JPerms.STAND_BLOCK_OTHERS);

         for (Entity entity : targets) {
            if (entity instanceof LivingEntity) {
               LivingEntity livingEntity = (LivingEntity)entity;
               StandEntity<?, ?> stand = JComponentPlatformUtils.getStandComponent(livingEntity).getStand();
               if (stand != null) {
                  if (block) {
                     if (stand.getMoveStun() < 1) {
                        stand.tryBlock();
                     }
                  } else {
                     stand.tryUnblock();
                  }

                  stand.wantToBlock = block;
               }
            }
         }

         return 1;
      }
   }
}
