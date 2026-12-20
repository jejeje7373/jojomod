package com.jojo.mod.dialogue;

import com.jojo.mod.entity.ai.HabitantSbrPersona;
import com.jojo.mod.mob.HabitantEntity;
import com.jojo.mod.mob.HabitantRole;
import com.jojo.mod.mob.SbrRaceManager;
import com.jojo.mod.quest.CompanionAffinityManager;
import com.jojo.mod.quest.CompanionQuestStateManager;
import com.jojo.mod.quest.NpcQuestManager;
import java.util.Objects;
import java.util.function.Predicate;
import net.minecraft.world.item.Item;

/**
 * Server-side predicate checks evaluated before exposing a dialogue node or option to the client.
 */
@FunctionalInterface
public interface DialogueCondition extends Predicate<DialogueContext> {
   @Override
   boolean test(DialogueContext context);

   default DialogueCondition and(DialogueCondition other) {
      Objects.requireNonNull(other);
      return ctx -> this.test(ctx) && other.test(ctx);
   }

   default DialogueCondition or(DialogueCondition other) {
      Objects.requireNonNull(other);
      return ctx -> this.test(ctx) || other.test(ctx);
   }

   default DialogueCondition negateCondition() {
      return ctx -> !this.test(ctx);
   }

   static DialogueCondition always() {
      return ctx -> true;
   }

   static DialogueCondition minReputation(int min) {
      return ctx -> ctx.reputation() >= min;
   }

   static DialogueCondition maxReputation(int max) {
      return ctx -> ctx.reputation() <= max;
   }

   static DialogueCondition minAffinity(CompanionAffinityManager.Companion comp, int minScore) {
      return ctx -> CompanionAffinityManager.getScore(ctx.player(), comp) >= minScore;
   }

   static DialogueCondition hasItem(Item item, int count) {
      return ctx -> ctx.hasItem(item, count);
   }

   static DialogueCondition hasRedFlowers(int count) {
      return ctx -> NpcQuestManager.countRedFlowers(ctx.player().getInventory()) >= count;
   }

   static DialogueCondition playerLowHealth() {
      return DialogueContext::playerLowHealth;
   }

   static DialogueCondition playerLowHealth(float maxRatio) {
      return ctx -> ctx.playerHealthRatio() <= maxRatio;
   }

   static DialogueCondition playerRidingHorse() {
      return DialogueContext::playerRidingHorse;
   }

   static DialogueCondition raceActive() {
      return DialogueContext::raceActive;
   }

   static DialogueCondition raceInactive() {
      return ctx -> !ctx.raceActive();
   }

   static DialogueCondition playerHasStand() {
      return DialogueContext::playerHasStand;
   }

   static DialogueCondition isNight() {
      return DialogueContext::isNight;
   }

   static DialogueCondition hasPersona(HabitantSbrPersona persona) {
      return ctx -> ctx.persona() == persona;
   }

   static DialogueCondition hasRole(HabitantRole role) {
      return ctx -> ctx.npc() instanceof HabitantEntity hab && hab.getRole() == role;
   }

   static DialogueCondition hasFlag(String flag) {
      return ctx -> ctx.hasFlag(flag);
   }

   static DialogueCondition notHasFlag(String flag) {
      return ctx -> !ctx.hasFlag(flag);
   }

   static DialogueCondition silasStageLt(int maxExclusive) {
      return ctx -> NpcQuestManager.getQuestData(ctx.player()).getInt(NpcQuestManager.KEY_SILAS_STAGE) < maxExclusive;
   }

   static DialogueCondition silasStageGte(int minInclusive) {
      return ctx -> NpcQuestManager.getQuestData(ctx.player()).getInt(NpcQuestManager.KEY_SILAS_STAGE) >= minInclusive;
   }

   static DialogueCondition checkpointReached(String checkpointId) {
      return ctx -> SbrRaceManager.hasReachedCheckpoint(ctx.player(), checkpointId);
   }

   static DialogueCondition atCheckpoint(String checkpointId) {
      return ctx -> SbrRaceManager.isAtCheckpoint(ctx.player(), checkpointId);
   }

   static DialogueCondition questState(String questId, CompanionQuestStateManager.QuestState expected) {
      return ctx -> CompanionQuestStateManager.isState(ctx.player(), questId, expected);
   }

   static DialogueCondition questStepMin(String questId, int minStep) {
      return ctx -> CompanionQuestStateManager.isStepAtLeast(ctx.player(), questId, minStep);
   }

   static DialogueCondition minLoreStage(int min) {
      return ctx -> ctx.loreStage() >= min;
   }

   static DialogueCondition maxLoreStage(int max) {
      return ctx -> ctx.loreStage() <= max;
   }

   static DialogueCondition minConversations(int min) {
      return ctx -> ctx.conversationCount() >= min;
   }
}
