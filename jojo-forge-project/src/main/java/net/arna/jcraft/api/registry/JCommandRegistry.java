package net.arna.jcraft.api.registry;

import com.mojang.brigadier.CommandDispatcher;
import net.arna.jcraft.common.command.AboutSpecCommand;
import net.arna.jcraft.common.command.AboutStandCommand;
import net.arna.jcraft.common.command.ClearSpecCommand;
import net.arna.jcraft.common.command.ClearStandCommand;
import net.arna.jcraft.common.command.CooldownCancelCommand;
import net.arna.jcraft.common.command.FrameDataCommand;
import net.arna.jcraft.common.command.GravityCommand;
import net.arna.jcraft.common.command.InduceAttackCommand;
import net.arna.jcraft.common.command.JConfigCommand;
import net.arna.jcraft.common.command.JCraftChangesCommand;
import net.arna.jcraft.common.command.JCraftHelpCommand;
import net.arna.jcraft.common.command.ResetSpecCommand;
import net.arna.jcraft.common.command.SetSpecCommand;
import net.arna.jcraft.common.command.SetStandCommand;
import net.arna.jcraft.common.command.StandBlockCommand;
import net.arna.jcraft.common.command.StandSkinCommand;
import net.arna.jcraft.common.command.UnlockSpecCommand;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands.CommandSelection;

public interface JCommandRegistry {
   static void registerCommands(CommandDispatcher<CommandSourceStack> dispatcher, CommandBuildContext registryAccess, CommandSelection environment) {
      InduceAttackCommand.register(dispatcher);
      AboutStandCommand.register(dispatcher);
      AboutSpecCommand.register(dispatcher);
      SetStandCommand.register(dispatcher);
      ClearStandCommand.register(dispatcher);
      SetSpecCommand.register(dispatcher);
      ResetSpecCommand.register(dispatcher);
      UnlockSpecCommand.register(dispatcher);
      ClearSpecCommand.register(dispatcher);
      FrameDataCommand.register(dispatcher);
      StandSkinCommand.register(dispatcher);
      StandBlockCommand.register(dispatcher);
      GravityCommand.register(dispatcher);
      JConfigCommand.register(dispatcher);
      JCraftHelpCommand.register(dispatcher);
      JCraftChangesCommand.register(dispatcher);
      CooldownCancelCommand.register(dispatcher);
   }
}
