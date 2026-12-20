package com.blockclover.npc;

import com.blockclover.appearance.AppearanceCatalog;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

final class NpcCommands {
   private static final SuggestionProvider<CommandSourceStack> PEOPLE = (context, builder) -> SharedSuggestionProvider.suggest(
      Stream.concat(NpcLooks.npcIds().stream(), AppearanceCatalog.get().portraits().keySet().stream()).distinct(), builder
   );

   private NpcCommands() {
   }

   static void register(RegisterCommandsEvent event) {
      event.getDispatcher()
         .register(
            (LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal("clover")
                  .then(
                     ((LiteralArgumentBuilder)Commands.literal("npc").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)))
                        .then(Commands.literal("spawn").then(Commands.argument("npc", StringArgumentType.word()).suggests(PEOPLE).executes(context -> {
                           String id = StringArgumentType.getString(context, "npc");
                           CommandSourceStack source = (CommandSourceStack)context.getSource();
                           if (!NpcLooks.has(id)) {
                              source.sendFailure(Component.translatable("blockclover.command.npc.unknown", new Object[]{id}));
                              return 0;
                           } else {
                              return done(source, id, CloverNpcs.spawnPerson(source.getLevel(), id, source.getPosition(), source.getRotation().y, false));
                           }
                        })))
                  ))
               .then(
                  ((LiteralArgumentBuilder)Commands.literal("beast").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)))
                     .then(
                        Commands.literal("spawn")
                           .then(
                              Commands.argument("beast", StringArgumentType.word())
                                 .suggests((context, builder) -> SharedSuggestionProvider.suggest(List.of("boar", "wolf", "bobcat"), builder))
                                 .executes(context -> {
                                    String id = StringArgumentType.getString(context, "beast");
                                    CommandSourceStack source = (CommandSourceStack)context.getSource();

                                    EntityType<CloverBeast> type = switch (id) {
                                       case "boar" -> (EntityType)CloverNpcs.BOAR.get();
                                       case "wolf" -> (EntityType)CloverNpcs.WOLF.get();
                                       case "bobcat" -> (EntityType)CloverNpcs.BOBCAT.get();
                                       default -> null;
                                    };
                                    if (type == null) {
                                       source.sendFailure(Component.translatable("blockclover.command.npc.unknown", new Object[]{id}));
                                       return 0;
                                    } else {
                                       return done(
                                          source, id, CloverNpcs.spawnBeast(source.getLevel(), type, source.getPosition(), source.getRotation().y, false)
                                       );
                                    }
                                 })
                           )
                     )
               )
         );
   }

   private static int done(CommandSourceStack source, String id, Entity spawned) {
      if (spawned == null) {
         source.sendFailure(Component.translatable("blockclover.command.npc.failed", new Object[]{id}));
         return 0;
      } else {
         source.sendSuccess(() -> Component.translatable("blockclover.command.npc.spawned", new Object[]{id}), true);
         return 1;
      }
   }
}
