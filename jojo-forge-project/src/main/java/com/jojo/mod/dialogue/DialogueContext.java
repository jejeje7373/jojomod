package com.jojo.mod.dialogue;

import com.jojo.mod.entity.ai.AbstractSmartNpcEntity;
import com.jojo.mod.entity.ai.HabitantSbrPersona;
import com.jojo.mod.entity.ai.sensor.NpcEnvironmentSensor;
import com.jojo.mod.mob.HabitantEntity;
import com.jojo.mod.mob.SbrRaceManager;
import com.jojo.mod.mob.StandMobSupport;
import com.jojo.mod.quest.NpcQuestManager;
import com.jojo.mod.stand.StandManager;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.item.Item;

/**
 * Immutable server-side snapshot of the world, race, weather, lore flags, and reputation state for evaluating dialogue nodes.
 */
public record DialogueContext(
   ServerPlayer player,
   AbstractSmartNpcEntity npc,
   ServerLevel level,
   String playerName,
   String npcName,
   int reputation,
   String reputationLabel,
   boolean raceActive,
   String raceLeader,
   String checkpointLabel,
   String weatherLabel,
   boolean isNight,
   boolean playerHasStand,
   boolean playerLowHealth,
   boolean playerRidingHorse,
   float playerHealthRatio,
   DialogueSpeaker speaker,
   Set<String> unlockedLoreFlags,
   @Nullable HabitantSbrPersona persona,
   int conversationCount,
   int loreStage
) {
   public static DialogueContext of(ServerPlayer player, AbstractSmartNpcEntity npc) {
      ServerLevel level = player.serverLevel();
      int rep = npc.getReputation(player.getUUID());
      String repLabel = npc.getReputationTierLabel(player.getUUID());
      boolean raceActive = SbrRaceManager.isPlayerRacing(player)
         || SbrRaceManager.isAnyRaceActiveNearby(level, npc.position(), 256.0);
      String leader = SbrRaceManager.getRaceLeaderDisplayName(player);
      String checkpoint = SbrRaceManager.getPlayerCheckpointName(player);
      boolean thundering = NpcEnvironmentSensor.hasVisibleStorm(level, npc.blockPosition());
      boolean raining = NpcEnvironmentSensor.hasVisibleRain(level, npc.blockPosition());
      String weather = thundering ? "tormenta eléctrica" : (raining ? "lluvia" : "cielo despejado");
      long dayTime = level.getDayTime() % 24000L;
      boolean night = dayTime >= 12500L && dayTime <= 23500L;
      boolean hasStand = StandManager.getStandType(player).isPresent() || StandMobSupport.hasJCraftStand(player);
      float healthRatio = player.getHealth() / Math.max(1.0F, player.getMaxHealth());
      boolean lowHealth = healthRatio <= 0.55F;
      boolean ridingHorse = player.getVehicle() instanceof AbstractHorse;
      DialogueSpeaker speaker = DialogueSpeaker.forNpc(npc);
      Set<String> loreFlags = LoreFlagManager.getUnlockedPlayerFlags(player);
      HabitantSbrPersona persona = (npc instanceof HabitantEntity hab && !hab.isSecretEnemy()) ? hab.getSbrPersona() : null;
      int conversationCount = npc.getConversationCount(player.getUUID());
      int loreStage = npc.getLoreStage(player.getUUID());

      return new DialogueContext(
         player,
         npc,
         level,
         player.getName().getString(),
         npc.getNpcSpeakerName(),
         rep,
         repLabel,
         raceActive,
         leader,
         checkpoint,
         weather,
         night,
         hasStand,
         lowHealth,
         ridingHorse,
         healthRatio,
         speaker,
         loreFlags,
         persona,
         conversationCount,
         loreStage
      );
   }

   public boolean hasFlag(String flag) {
      return LoreFlagManager.hasFlag(this.player, flag);
   }

   public boolean hasItem(Item item, int count) {
      return this.countItem(item) >= count;
   }

   public int countItem(Item item) {
      return NpcQuestManager.countItem(this.player.getInventory(), item);
   }

   public String format(String template) {
      return DialogueTextFormatter.format(template, this);
   }
}
