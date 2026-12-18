package com.blockclover.combat;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

final class FightCommands {
   private FightCommands() {
   }

   static void register(RegisterCommandsEvent event) {
      RequiredArgumentBuilder<CommandSourceStack, Integer> level = (RequiredArgumentBuilder<CommandSourceStack, Integer>)((RequiredArgumentBuilder)Commands.argument(
               "level", IntegerArgumentType.integer(1, 100)
            )
            .executes(context -> fight(context, 1)))
         .then(
            Commands.argument("count", IntegerArgumentType.integer(1, 8)).executes(context -> fight(context, IntegerArgumentType.getInteger(context, "count")))
         );
      event.getDispatcher()
         .register(
            (LiteralArgumentBuilder)Commands.literal("clover")
               .then(
                  ((LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal("fight").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)))
                        .then(Commands.literal("clear").executes(FightCommands::clear)))
                     .then(
                        Commands.argument("kit", StringArgumentType.word())
                           .suggests((context, builder) -> SharedSuggestionProvider.suggest(CombatTable.get().kits().keySet(), builder))
                           .then(level)
                     )
               )
         );
   }

   private static int fight(CommandContext<CommandSourceStack> context, int count) throws CommandSyntaxException {
      CommandSourceStack source = (CommandSourceStack)context.getSource();
      ServerPlayer player = source.getPlayerOrException();
      ServerLevel level = source.getLevel();
      String kit = StringArgumentType.getString(context, "kit");
      int at = IntegerArgumentType.getInteger(context, "level");
      double yaw = Math.toRadians(player.getYRot());
      int spawned = 0;

      for (int i = 0; i < count && CombatTable.get().kit(kit) != null; i++) {
         double side = (i - (count - 1) / 2.0) * 2.0;
         Vec3 spot = ground(
            level, player.getX() - Math.sin(yaw) * 6.0 + Math.cos(yaw) * side, player.getY(), player.getZ() + Math.cos(yaw) * 6.0 + Math.sin(yaw) * side
         );
         Mob mob = FighterKits.spawn(level, kit, spot, player.getYRot() + 180.0F);
         if (mob == null) {
            break;
         }

         if (!FighterKits.attach(mob, kit, at, player.getUUID())) {
            mob.discard();
            break;
         }

         spawned++;
      }

      if (spawned == 0) {
         source.sendFailure(Component.translatable("blockclover_combat.fight.unknown", new Object[]{kit}));
         return 0;
      } else {
         int done = spawned;
         source.sendSuccess(() -> Component.translatable("blockclover_combat.fight.spawned", new Object[]{done, kit, at}), false);
         return done;
      }
   }

   private static Vec3 ground(ServerLevel level, double x, double y, double z) {
      for (int dy = 4; dy >= -4; dy--) {
         BlockPos pos = BlockPos.containing(x, y + dy, z);
         if (!level.getBlockState(pos.below()).getCollisionShape(level, pos.below()).isEmpty()
            && level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()) {
            return new Vec3(x, pos.getY(), z);
         }
      }

      return new Vec3(x, y, z);
   }

   private static int clear(CommandContext<CommandSourceStack> context) {
      List<Entity> fighters = new ArrayList<>();

      for (Entity entity : ((CommandSourceStack)context.getSource()).getLevel().getAllEntities()) {
         if (Combat.claimOf(entity).present()) {
            fighters.add(entity);
         }
      }

      fighters.forEach(Entity::discard);
      ((CommandSourceStack)context.getSource())
         .sendSuccess(() -> Component.translatable("blockclover_combat.fight.cleared", new Object[]{fighters.size()}), false);
      return fighters.size();
   }
}
