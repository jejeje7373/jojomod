package com.blockclover.performance;

import java.util.Locale;

record TickSample(TickSample.System system, String frame) {
   static TickSample classify(StackTraceElement[] stack) {
      TickSample.System owner = TickSample.System.OTHER_SERVER;
      String leaf = null;
      String mod = null;

      for (StackTraceElement frame : stack) {
         String type = frame.getClassName();
         String method = frame.getMethodName();
         int lambda = type.indexOf("$$Lambda");
         if (lambda >= 0) {
            type = type.substring(0, lambda);
         }

         if (!type.equals("com.blockclover.encounter.FightCueOrigin") || !method.equals("run")) {
            if (leaf == null && (type.startsWith("net.minecraft.") || type.startsWith("com.blockclover."))) {
               leaf = type + "." + method;
            }

            if (type.startsWith("com.blockclover.")
               && mod == null
               && !type.startsWith("com.blockclover.qa.")
               && !type.startsWith("com.blockclover.performance.")) {
               mod = type + "." + method;
               if (owner == TickSample.System.OTHER_SERVER) {
                  owner = modSystem(type);
               }
            }

            if (type.startsWith("net.minecraft.") && (owner == TickSample.System.OTHER_SERVER || owner == TickSample.System.OTHER_MOD)) {
               if (type.contains(".levelgen.")) {
                  owner = TickSample.System.WORLDGEN;
               } else if (type.contains(".storage.") || method.equals("autoSave") || method.equals("saveEverything")) {
                  owner = TickSample.System.SAVES;
               } else if (type.contains("ServerChunkCache") || type.contains("ChunkMap") || type.contains("ChunkHolder")) {
                  owner = TickSample.System.CHUNKS;
               } else if (type.contains(".network.") && !method.equals("processQueuedPackets")) {
                  owner = TickSample.System.NETWORK;
               }
            }
         }
      }

      String site = leaf == null ? "unresolved" : leaf;
      if (mod != null && !site.equals(mod)) {
         site = site + " via " + mod;
      }

      return new TickSample(owner, site);
   }

   private static TickSample.System modSystem(String type) {
      String name = type.substring("com.blockclover.".length()).toLowerCase(Locale.ROOT);
      if (name.startsWith("quest.questsave") || name.contains("mapchunkbackup")) {
         return TickSample.System.SAVES;
      } else if (name.startsWith("party.")) {
         return TickSample.System.PARTIES;
      } else if (name.startsWith("trade.")) {
         return TickSample.System.TRADING;
      } else if (name.startsWith("economy.")) {
         return TickSample.System.SHOP;
      } else if (name.startsWith("scaling.")) {
         return TickSample.System.GROUP_SCALING;
      } else if (name.startsWith("worldevent.")) {
         return TickSample.System.WORLD_EVENTS;
      } else if (name.startsWith("stats.") || name.startsWith("squad.") || name.equals("network.resetstatspayload")) {
         return TickSample.System.STATS;
      } else if (name.startsWith("encounter.") || name.contains("dynamicencounter")) {
         return TickSample.System.ENCOUNTERS;
      } else if (name.startsWith("quest.people.") || name.startsWith("npc.") || name.startsWith("combat.ai.")) {
         return TickSample.System.NPC_BRAINS;
      } else if (name.startsWith("quest.") || name.startsWith("ceremony.")) {
         return TickSample.System.QUESTS;
      } else if (name.startsWith("skill.")) {
         return TickSample.System.SKILLS;
      } else if (name.startsWith("farming.")) {
         return TickSample.System.FARMING;
      } else if (name.startsWith("worldgen.")) {
         return TickSample.System.WORLDGEN;
      } else if (name.startsWith("network.")) {
         return TickSample.System.NETWORK;
      } else if (!name.startsWith("magic.")
         && !name.startsWith("combat.clash.")
         && !name.startsWith("combat.magic.")
         && !name.startsWith("combat.bandit")
         && !name.equals("combat.movehits")
         && (!name.startsWith("combat.clover") || name.indexOf("combat", "combat.clover".length()) < 0)) {
         return name.startsWith("combat.") ? TickSample.System.COMBAT : TickSample.System.OTHER_MOD;
      } else {
         return TickSample.System.SPELLS;
      }
   }

   static enum System {
      QUESTS,
      ENCOUNTERS,
      NPC_BRAINS,
      COMBAT,
      SKILLS,
      SPELLS,
      FARMING,
      WORLDGEN,
      SAVES,
      NETWORK,
      CHUNKS,
      PARTIES,
      TRADING,
      SHOP,
      STATS,
      GROUP_SCALING,
      WORLD_EVENTS,
      OTHER_MOD,
      OTHER_SERVER;
   }
}
