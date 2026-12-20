package com.jojo.mod.dialogue;

import com.jojo.mod.entity.ai.social.VillageSocialNetwork;
import com.jojo.mod.mob.HabitantEntity;
import com.jojo.mod.mob.lore.HabitantLoreProfile;
import java.util.Objects;

/**
 * Replaces dynamic placeholders inside dialogue lines and option labels.
 */
public final class DialogueTextFormatter {
   private DialogueTextFormatter() {
   }

   public static String format(String template, DialogueContext ctx) {
      if (template == null || template.isEmpty() || ctx == null) {
         return template == null ? "" : template;
      }
      String leader = (ctx.raceLeader() == null || ctx.raceLeader().isEmpty())
         ? "ningún corredor en punta aún"
         : ctx.raceLeader();
      String checkpoint = (ctx.checkpointLabel() == null || ctx.checkpointLabel().isEmpty())
         ? "la ruta principal"
         : ctx.checkpointLabel();
      String persona = ctx.persona() != null ? ctx.persona().getDisplayName() : "Habitante";
      String health = Math.round(ctx.player().getHealth()) + "/" + Math.round(ctx.player().getMaxHealth());
      String loreFlagsCount = Integer.toString(ctx.unlockedLoreFlags() == null ? 0 : ctx.unlockedLoreFlags().size());
      String profession = "Vecino";
      String personality = "Neutral";
      if (ctx.npc() instanceof HabitantEntity hab && hab.hasLoreProfile()) {
         HabitantLoreProfile profile = hab.getLoreProfile();
         profession = profile.professionName();
         personality = profile.personality().displayName();
      }

      String relName = "un vecino";
      String rival = "un vecino";
      String protegido = "un vecino";
      String acreedor = "un vecino";
      String incomprendido = "un vecino";
      String amigo = "un vecino";
      if (ctx.npc() instanceof HabitantEntity hab && !hab.isSecretEnemy() && ctx.level() != null) {
         VillageSocialNetwork.PlaceholderNames names =
            VillageSocialNetwork.get(ctx.level()).resolvePlaceholders(ctx.level(), hab, ctx.player());
         relName = names.relName();
         rival = names.rival();
         protegido = names.protegido();
         acreedor = names.acreedor();
         incomprendido = names.incomprendido();
         amigo = names.amigo();
      }

      return template
         .replace("{player}", Objects.toString(ctx.playerName(), "viajero"))
         .replace("{npc}", Objects.toString(ctx.npcName(), "Habitante"))
         .replace("{rel_name}", relName)
         .replace("{rival}", rival)
         .replace("{protegido}", protegido)
         .replace("{acreedor}", acreedor)
         .replace("{incomprendido}", incomprendido)
         .replace("{amigo}", amigo)
         .replace("{race_leader}", leader)
         .replace("{leader}", leader)
         .replace("{checkpoint}", checkpoint)
         .replace("{weather}", Objects.toString(ctx.weatherLabel(), "despejado"))
         .replace("{persona}", persona)
         .replace("{profession}", profession)
         .replace("{personality}", personality)
         .replace("{reputation}", Integer.toString(ctx.reputation()))
         .replace("{health}", health)
         .replace("{lore_flags_count}", loreFlagsCount);
   }
}
