package net.arna.jcraft.common.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.arna.jcraft.api.attack.MoveMap;
import net.arna.jcraft.api.attack.enums.MoveClass;
import net.arna.jcraft.api.stand.StandData;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.api.stand.StandInfo;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.common.command.permissions.JPerms;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentContents;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;

public class AboutStandCommand {
   public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
      dispatcher.register(
         (LiteralArgumentBuilder)Commands.literal("stand")
            .then(((LiteralArgumentBuilder)Commands.literal("about").requires(JPerms.STAND_ABOUT.require())).executes(AboutStandCommand::run))
      );
   }

   public static int run(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
      ServerPlayer player = ((CommandSourceStack)context.getSource()).getPlayerOrException();
      StandEntity<?, ?> stand = JUtils.getStand(player);
      if (stand == null) {
         ((CommandSourceStack)context.getSource()).sendSuccess(() -> Component.translatable("jcraft.commands.error.nostand"), false);
         return 0;
      } else {
         StandType type = stand.getStandType();
         StandData data = stand.getStandData();
         StandInfo info = data.getInfo();
         MutableComponent resp = Component.empty();
         resp.append(
            Component.empty()
               .append(Component.literal("Name: "))
               .append(stand.getName().copy().withStyle(ChatFormatting.YELLOW))
               .append(Component.literal("\n"))
         );
         resp.append(
               Component.translatable(
                     String.format("%s%s.info.desc", info.getNameKey(), stand.getModeOrdinal() == 0 ? "" : Integer.toString(stand.getModeOrdinal()))
                  )
                  .withStyle(ChatFormatting.GREEN)
            )
            .append(Component.literal("\n"));
         MutableComponent pros = Component.empty()
            .append(Component.literal("PROS:").withStyle(ChatFormatting.DARK_AQUA))
            .append(Component.literal("\n"));

         for (int p = 1; p <= info.getProCount(); p++) {
            pros.append(Component.literal("● ").withStyle(ChatFormatting.DARK_AQUA))
               .append(Component.translatable(String.format("%s.info.pro%d", info.getNameKey(), p)))
               .append(Component.literal("\n"));
         }

         resp.append(pros);
         MutableComponent cons = Component.empty()
            .append(Component.literal("CONS:").withStyle(ChatFormatting.DARK_RED))
            .append(Component.literal("\n"));

         for (int c = 1; c <= info.getConCount(); c++) {
            cons.append(Component.literal("● ").withStyle(ChatFormatting.DARK_RED))
               .append(Component.translatable(String.format("%s.info.con%d", info.getNameKey(), c)))
               .append(Component.literal("\n"));
         }

         resp.append(cons);
         resp.append(Component.literal("\n"));
         MutableComponent moves = Component.empty()
            .append(Component.literal("MOVES:").withStyle(ChatFormatting.DARK_GREEN))
            .append(Component.literal("\n"));
         MoveMap<?, ?> moveMap = stand.getMoveMap();

         for (MoveClass moveClass : MoveClass.values()) {
            for (MoveMap.Entry<?, ?> entry : moveMap.getEntries(moveClass)) {
               appendMove(entry, moves, Component.literal("● ").withStyle(ChatFormatting.GREEN), false);
               if (entry.getCrouchingVariant() != null) {
                  appendMove(entry.getCrouchingVariant(), moves, Component.literal("  ● CROUCHING ").withStyle(ChatFormatting.DARK_AQUA), true);
               }

               if (entry.getAerialVariant() != null) {
                  appendMove(entry.getAerialVariant(), moves, Component.literal("  ● AERIAL ").withStyle(ChatFormatting.GOLD), true);
               }
            }
         }

         resp.append(moves);
         if (info.getFreeSpace().getContents() != ComponentContents.EMPTY) {
            resp.append(Component.literal("\n"));
            resp.append(info.getFreeSpace());
         }

         ((CommandSourceStack)context.getSource()).sendSuccess(() -> resp, false);
         return 1;
      }
   }

   public static void appendMove(MoveMap.Entry<?, ?> entry, MutableComponent moves, MutableComponent base, boolean isVariant) {
      moves.append(
            base.append(
               isVariant
                  ? Component.empty()
                  : Component.empty()
                     .append(entry.getMoveClass().getFriendlyName())
                     .append(
                        Component.empty()
                           .append(Component.literal(" ("))
                           .append(entry.getMoveClass().getKey().copy().withStyle(ChatFormatting.AQUA))
                           .append(Component.literal(")"))
                     )
            )
         )
         .append(Component.literal(" - "))
         .append(entry.getMove().getName().copy().withStyle(ChatFormatting.DARK_PURPLE))
         .append(Component.literal(" - "))
         .append(entry.getMove().getDescription())
         .append(Component.literal("\n"));
   }
}
