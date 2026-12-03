package net.arna.jcraft.common.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.Collection;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.component.living.CommonStandComponent;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.common.command.permissions.JPerms;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

public class StandSkinCommand {
   public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
      dispatcher.register(
         (LiteralArgumentBuilder)Commands.literal("stand")
            .then(
               ((LiteralArgumentBuilder)Commands.literal("skin").requires(JPerms.STAND_SKIN.require()))
                  .then(
                     Commands.argument("targets", EntityArgument.entities())
                        .then(
                           Commands.argument("skin", IntegerArgumentType.integer(0, 3))
                              .executes(ctx -> run(ctx, (Integer)ctx.getArgument("skin", Integer.class)))
                        )
                  )
            )
      );
   }

   public static int run(CommandContext<CommandSourceStack> ctx, int skin) throws CommandSyntaxException {
      Collection<? extends Entity> targets = EntityArgument.getEntities(ctx, "targets");
      if (targets.isEmpty()) {
         return 0;
      } else {
         JPerms.checkTargets((CommandSourceStack)ctx.getSource(), targets, JPerms.STAND_SKIN_OTHERS);

         for (Entity entity : targets) {
            if (entity instanceof LivingEntity) {
               LivingEntity livingEntity = (LivingEntity)entity;
               CommonStandComponent standData = JComponentPlatformUtils.getStandComponent(livingEntity);
               StandEntity<?, ?> stand = standData.getStand();
               if (stand != null) {
                  if (skin < stand.getStandData().getInfo().getSkinCount()) {
                     standData.setSkin(skin);
                  }

                  livingEntity.unRide();
                  JCraft.summon(entity.level(), livingEntity);
               }
            }
         }

         return 1;
      }
   }
}
