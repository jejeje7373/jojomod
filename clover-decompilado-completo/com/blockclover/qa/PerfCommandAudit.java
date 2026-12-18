package com.blockclover.qa;

import com.mojang.brigadier.tree.CommandNode;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.server.permissions.PermissionSet;
import net.neoforged.neoforge.common.NeoForge;

final class PerfCommandAudit {
   private PerfCommandAudit() {
   }

   static boolean operatorGate(MinecraftServer server) {
      CommandNode<CommandSourceStack> perf = server.getCommands().getDispatcher().getRoot().getChild("clover").getChild("perf");
      CommandSourceStack console = server.createCommandSourceStack();
      if (perf.canUse(console)
         && perf.canUse(console.withPermission(LevelBasedPermissionSet.ADMIN))
         && !perf.canUse(console.withPermission(LevelBasedPermissionSet.GAMEMASTER))
         && !perf.canUse(console.withPermission(PermissionSet.NO_PERMISSIONS))) {
         return true;
      } else {
         throw new IllegalStateException("Performance command permissions failed on the merged command tree");
      }
   }

   static void register() {
      if (Boolean.parseBoolean(System.getenv("CLOVER_QA_PERF_COMMAND"))) {
         NeoForge.EVENT_BUS.addListener(event -> {
            MinecraftServer server = event.getServer();
            if (server.getTickCount() == 15) {
               PerfTrafficAudit.exerciseCodecs(server);
            }
            String command = switch (server.getTickCount()) {
               case 4 -> "clover perf on";
               case 60 -> "clover perf report 1";
               case 90 -> "clover perf off";
               default -> null;
            };
            if (command != null) {
               server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command);
            }
         });
      }
   }
}
