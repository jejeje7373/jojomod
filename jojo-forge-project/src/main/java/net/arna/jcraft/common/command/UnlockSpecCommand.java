package net.arna.jcraft.common.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.Collection;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.component.living.CommonHamonComponent;
import net.arna.jcraft.api.registry.JSpecTypeRegistry;
import net.arna.jcraft.api.spec.SpecType;
import net.arna.jcraft.common.advancements.Hamon1Trigger;
import net.arna.jcraft.common.advancements.Hamon2Trigger;
import net.arna.jcraft.common.advancements.Hamon3Trigger;
import net.arna.jcraft.common.advancements.Hamon4Trigger;
import net.arna.jcraft.common.advancements.Hamon5Trigger;
import net.arna.jcraft.common.advancements.Hamon6Trigger;
import net.arna.jcraft.common.command.permissions.JPerms;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.advancements.Advancement;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

public class UnlockSpecCommand {
   public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
      dispatcher.register(
         (LiteralArgumentBuilder)Commands.literal("spec")
            .then(
               ((LiteralArgumentBuilder)Commands.literal("unlock").requires(JPerms.SPEC_UNLOCK.require()))
                  .then(Commands.argument("entities", EntityArgument.entities()).executes(UnlockSpecCommand::run))
            )
      );
   }

   public static int run(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
      Collection<? extends Entity> targets = EntityArgument.getEntities(context, "entities");
      if (targets.isEmpty()) {
         return 0;
      } else {
         JPerms.checkTargets((CommandSourceStack)context.getSource(), targets, JPerms.SPEC_UNLOCK_OTHERS);

         try {
            for (Entity entity : targets) {
               if (entity instanceof LivingEntity) {
                  LivingEntity living = (LivingEntity)entity;
                  SpecType specType = JComponentPlatformUtils.getSpecData(living).getType();
                  if (specType == JSpecTypeRegistry.HAMON.get()) {
                     CommonHamonComponent hamon = JComponentPlatformUtils.getHamon(living);
                     if (living instanceof ServerPlayer player) {
                        JUtils.awardAdvancement(player, Hamon1Trigger.ID);
                        JUtils.awardAdvancement(player, Hamon2Trigger.ID);
                        JUtils.awardAdvancement(player, Hamon3Trigger.ID);
                        JUtils.awardAdvancement(player, Hamon4Trigger.ID);
                        JUtils.awardAdvancement(player, Hamon5Trigger.ID);
                        JUtils.awardAdvancement(player, Hamon6Trigger.ID);
                     }

                     hamon.setActiveLesson(0);
                  }
               }
            }

            return 1;
         } catch (Exception var8) {
            JCraft.LOGGER.error("Failed to unlock spec!", var8);
            return 0;
         }
      }
   }

   private static void revoke(ServerPlayer player, ResourceLocation advancementLoc) {
      if (player.getServer() != null) {
         Advancement advancement = player.getServer().getAdvancements().getAdvancement(advancementLoc);
         if (advancement != null) {
            AdvancementProgress progress = player.getAdvancements().getOrStartProgress(advancement);
            if (progress.hasProgress()) {
               for (String crit : progress.getCompletedCriteria()) {
                  player.getAdvancements().revoke(advancement, crit);
               }
            }
         }
      }
   }
}
