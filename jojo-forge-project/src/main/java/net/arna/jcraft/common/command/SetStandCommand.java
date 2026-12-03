package net.arna.jcraft.common.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import java.util.Collection;
import java.util.List;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.component.living.CommonStandComponent;
import net.arna.jcraft.api.registry.JTagRegistry;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.api.stand.StandTypeUtil;
import net.arna.jcraft.common.argumenttype.StandArgumentType;
import net.arna.jcraft.common.command.permissions.JPerms;
import net.arna.jcraft.common.config.JServerConfig;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

public class SetStandCommand {
   private static final DynamicCommandExceptionType INVALID_SKIN = new DynamicCommandExceptionType(
      s -> Component.literal("The given stand only has " + s + " skins.")
   );
   private static final SimpleCommandExceptionType EXCLUSIVE_STANDS_MULTIPLE_PLAYERS = new SimpleCommandExceptionType(
      Component.literal("Cannot give multiple players the same stand as 'Exclusive Stands' is enabled.")
   );
   private static final SimpleCommandExceptionType EXCLUSIVE_STANDS_STAND_TAKEN = new SimpleCommandExceptionType(
      Component.literal("That stand is already used by another player.")
   );

   public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
      RandomSource rng = RandomSource.create();
      dispatcher.register(
         (LiteralArgumentBuilder)Commands.literal("stand")
            .then(
               ((LiteralArgumentBuilder)Commands.literal("set").requires(JPerms.STAND_SET.require()))
                  .then(
                     ((RequiredArgumentBuilder)Commands.argument("targets", EntityArgument.entities())
                           .then(
                              ((RequiredArgumentBuilder)Commands.argument("stand", StandArgumentType.stand())
                                    .executes(ctx -> executeSet(ctx, (StandType)ctx.getArgument("stand", StandType.class), 0)))
                                 .then(
                                    ((RequiredArgumentBuilder)Commands.argument("skin", IntegerArgumentType.integer(0, 3))
                                          .requires(JPerms.STAND_SET_SKIN.require()))
                                       .executes(
                                          ctx -> executeSet(
                                                ctx, (StandType)ctx.getArgument("stand", StandType.class), (Integer)ctx.getArgument("skin", Integer.class)
                                             )
                                       )
                                 )
                           ))
                        .then(
                           ((LiteralArgumentBuilder)Commands.literal("random").requires(JPerms.STAND_SET_RANDOM.require()))
                              .executes(ctx -> executeSet(ctx, 0, rng))
                        )
                  )
            )
      );
   }

   private static int executeSet(CommandContext<CommandSourceStack> ctx, int skin, RandomSource rng) throws CommandSyntaxException {
      return executeSet(ctx, null, skin, rng);
   }

   private static int executeSet(CommandContext<CommandSourceStack> ctx, StandType type, int skin) throws CommandSyntaxException {
      return executeSet(ctx, type, skin, null);
   }

   private static int executeSet(CommandContext<CommandSourceStack> ctx, StandType type, int skin, RandomSource rng) throws CommandSyntaxException {
      Collection<? extends Entity> targets = EntityArgument.getEntities(ctx, "targets");
      if (!targets.isEmpty() && (type != null || rng != null)) {
         JPerms.checkTargets((CommandSourceStack)ctx.getSource(), targets, JPerms.STAND_SET_OTHERS);
         if (type != null && skin >= type.getData().getInfo().getSkinCount()) {
            throw INVALID_SKIN.create(type.getData().getInfo().getSkinCount());
         } else {
            if (JServerConfig.EXCLUSIVE_STANDS.getValue()) {
               List<Player> playerTargets = targets.stream().filter(e -> e instanceof Player).map(e -> (Player)e).toList();
               int playerTargetCount = playerTargets.size();
               if (playerTargetCount > 0) {
                  if (playerTargetCount > 1) {
                     throw EXCLUSIVE_STANDS_MULTIPLE_PLAYERS.create();
                  }

                  CommonStandComponent firstPlayerStandComp = JComponentPlatformUtils.getStandComponent((LivingEntity)playerTargets.get(0));
                  if (firstPlayerStandComp.getType() != type && JCraft.getExclusiveStandsData().isStandUsed(type)) {
                     throw EXCLUSIVE_STANDS_STAND_TAKEN.create();
                  }
               }
            }

            for (Entity entity : targets) {
               if (entity instanceof LivingEntity) {
                  LivingEntity livingEntity = (LivingEntity)entity;
                  if (!livingEntity.getType().is(JTagRegistry.CAN_NEVER_HAVE_STAND)) {
                     CommonStandComponent standData = JComponentPlatformUtils.getStandComponent(livingEntity);
                     if (type != null) {
                        standData.setTypeAndSkin(type, skin, false);
                     } else {
                        standData.setType(StandTypeUtil.getRandom(rng));
                     }

                     livingEntity.unRide();
                     JCraft.summon(entity.level(), livingEntity);
                  }
               }
            }

            return 1;
         }
      } else {
         return 0;
      }
   }
}
