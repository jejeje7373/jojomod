package net.arna.jcraft.common.attack.actions;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.core.MoveAction;
import net.arna.jcraft.api.attack.core.MoveActionType;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.LivingEntity;

public class RunCommandAction extends MoveAction<RunCommandAction, IAttacker<?, ?>> {
   private final String command;

   @Override
   public void perform(IAttacker<?, ?> attacker, LivingEntity user, Set<LivingEntity> targets) {
      MinecraftServer server = attacker.getEntityWorld().getServer();
      if (server != null) {
         CommandSourceStack source = server.createCommandSourceStack();
         if (user != null) {
            source = source.withEntity(user).withPosition(user.position());
         }

         try {
            server.getCommands().getDispatcher().execute(this.command, source);
         } catch (CommandSyntaxException var7) {
            if (user != null) {
               user.sendSystemMessage(
                  Component.literal("An unknown error occurred while executing a 'Run Command' action. Check the console for details.")
                     .withStyle(ChatFormatting.RED)
               );
            }

            JCraft.LOGGER.error("An error occurred while executing command '{}' for a RunCommand action.", this.command, var7);
         }
      }
   }

   @NonNull
   @Override
   public MoveActionType<RunCommandAction> getType() {
      return RunCommandAction.Type.INSTANCE;
   }

   public String getCommand() {
      return this.command;
   }

   private RunCommandAction(String command) {
      this.command = command;
   }

   public static RunCommandAction run(String command) {
      return new RunCommandAction(command);
   }

   public static class Type extends MoveActionType<RunCommandAction> {
      public static final RunCommandAction.Type INSTANCE = new RunCommandAction.Type();

      @Override
      public Codec<RunCommandAction> getCodec() {
         return RecordCodecBuilder.create(
            instance -> instance.group(this.runMoment(), Codec.STRING.fieldOf("command").forGetter(RunCommandAction::getCommand))
                  .apply(instance, this.apply(RunCommandAction::run))
         );
      }
   }
}
