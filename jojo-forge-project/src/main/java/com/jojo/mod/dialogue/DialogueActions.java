package com.jojo.mod.dialogue;

import com.jojo.mod.entity.ai.AbstractSmartNpcEntity;
import com.jojo.mod.entity.ai.social.VillageSocialNetwork;
import com.jojo.mod.mob.FukoEntity;
import com.jojo.mod.mob.HabitantEntity;
import com.jojo.mod.mob.YefriEntity;
import com.jojo.mod.mob.lore.HabitantLoreProfile;
import com.jojo.mod.mob.lore.HabitantPersonality;
import com.jojo.mod.quest.CompanionQuestStateManager;
import com.jojo.mod.quest.NpcQuestManager;
import java.util.function.Consumer;
import java.util.function.Function;
import javax.annotation.Nullable;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.MerchantOffers;

/**
 * Reusable server-side DialogueAction factories for reputation changes, item rewards/trades,
 * healing, opening Minecraft Merchant trade screens, SBL follow/anger/flee triggers, and custom events.
 */
public final class DialogueActions {
   private DialogueActions() {
   }

   public static DialogueAction setFlag(String flag) {
      return ctx -> {
         LoreFlagManager.setFlag(ctx.player(), flag);
         return DialogueActionResult.none();
      };
   }

   public static DialogueAction removeFlag(String flag) {
      return ctx -> {
         LoreFlagManager.removeFlag(ctx.player(), flag);
         return DialogueActionResult.none();
      };
   }

   public static DialogueAction advanceLoreStage() {
      return advanceLoreStage(-1);
   }

   public static DialogueAction advanceLoreStage(int targetStage) {
      return ctx -> {
         if (targetStage > 0) {
            ctx.npc().advanceLoreStageTo(ctx.player().getUUID(), targetStage);
         } else {
            ctx.npc().advanceLoreStage(ctx.player().getUUID());
         }
         return DialogueActionResult.none();
      };
   }

   public static DialogueAction healHorse(float healAmount, int repDelta, String message) {
      return ctx -> {
         if (ctx.player().getVehicle() instanceof AbstractHorse horse) {
            horse.heal(Math.max(0.0F, healAmount));
            ctx.level().sendParticles(ParticleTypes.HEART, horse.getX(), horse.getY() + 1.2, horse.getZ(), 8, 0.35, 0.4, 0.35, 0.02);
         }
         if (repDelta != 0) {
            DialogueSessionManager.applyReputationChange(ctx.player(), ctx.npc(), repDelta);
         }
         return DialogueActionResult.message(message);
      };
   }

   public static DialogueAction modifyReputation(int delta) {
      return ctx -> {
         DialogueSessionManager.applyReputationChange(ctx.player(), ctx.npc(), delta);
         return DialogueActionResult.none();
      };
   }

   public static DialogueAction giveItem(Item item, int count) {
      return ctx -> {
         NpcQuestManager.giveItem(ctx.player(), new ItemStack(item, Math.max(1, count)));
         ctx.level().playSound(null, ctx.npc().getX(), ctx.npc().getY(), ctx.npc().getZ(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.7F, 1.15F);
         return DialogueActionResult.none();
      };
   }

   public static DialogueAction consumeItem(Item item, int count) {
      return ctx -> {
         NpcQuestManager.consumeItem(ctx.player().getInventory(), item, Math.max(1, count));
         return DialogueActionResult.none();
      };
   }

   public static DialogueAction startQuest(String questId) {
      return ctx -> {
         CompanionQuestStateManager.startQuest(ctx.player(), questId);
         return DialogueActionResult.none();
      };
   }

   public static DialogueAction advanceQuest(String questId, int targetStep) {
      return ctx -> {
         CompanionQuestStateManager.advanceQuest(ctx.player(), questId, targetStep);
         return DialogueActionResult.none();
      };
   }

   public static DialogueAction completeQuest(String questId) {
      return ctx -> {
         CompanionQuestStateManager.completeQuest(ctx.player(), questId);
         return DialogueActionResult.none();
      };
   }

   public static DialogueAction tradeItem(
      Item costItem,
      int costCount,
      Item rewardItem,
      int rewardCount,
      int repBonus,
      String successMsg,
      String failMsg
   ) {
      return ctx -> {
         if (NpcQuestManager.consumeItem(ctx.player().getInventory(), costItem, costCount)) {
            NpcQuestManager.giveItem(ctx.player(), new ItemStack(rewardItem, Math.max(1, rewardCount)));
            if (repBonus != 0) {
               DialogueSessionManager.applyReputationChange(ctx.player(), ctx.npc(), repBonus);
            }
            ctx.level().playSound(null, ctx.npc().getX(), ctx.npc().getY(), ctx.npc().getZ(), SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 1.0F, 1.05F);
            return DialogueActionResult.message(successMsg);
         }
         return DialogueActionResult.message(failMsg);
      };
   }

   public static DialogueAction healPlayer(
      float healAmount,
      int foodLevel,
      float saturation,
      int repDelta,
      String message
   ) {
      return ctx -> {
         ctx.player().heal(Math.max(0.0F, healAmount));
         if (foodLevel > 0) {
            ctx.player().getFoodData().eat(foodLevel, saturation);
         }
         if (repDelta != 0) {
            DialogueSessionManager.applyReputationChange(ctx.player(), ctx.npc(), repDelta);
         }
         ctx.level().sendParticles(ParticleTypes.HEART, ctx.player().getX(), ctx.player().getY() + 1.2, ctx.player().getZ(), 8, 0.35, 0.4, 0.35, 0.02);
         return DialogueActionResult.message(message);
      };
   }

   public static DialogueAction openTrade(String title, Function<DialogueContext, MerchantOffers> offersFactory) {
      return ctx -> {
         AbstractSmartNpcEntity npc = ctx.npc();
         MerchantOffers offers = offersFactory.apply(ctx);
         return DialogueActionResult.closeAndRun(player -> new DialogueMerchantSession(npc, offers).openFor(player, title));
      };
   }

   public static DialogueAction setFollowPlayer(boolean follow, String followMsg, String waitMsg) {
      return ctx -> {
         AbstractSmartNpcEntity npc = ctx.npc();
         if (npc instanceof YefriEntity yefri) {
            yefri.allyUuid = ctx.player().getUUID();
            yefri.allyFollowing = follow;
         } else if (npc instanceof FukoEntity fuko) {
            fuko.allyUuid = ctx.player().getUUID();
            fuko.allyFollowing = follow;
         } else if (npc instanceof HabitantEntity hab && hab.isSecretEnemy() && !hab.isBetrayed()) {
            hab.companionOwnerUuid = ctx.player().getUUID();
            hab.companionFollowing = follow;
         } else {
            npc.setTemporaryFollow(follow ? ctx.player().getUUID() : null, follow ? 1200 : 0);
         }
         return DialogueActionResult.message(follow ? followMsg : waitMsg);
      };
   }

   public static DialogueAction makeNpcAngry(int ticks, @Nullable String bubble) {
      return ctx -> {
         AbstractSmartNpcEntity npc = ctx.npc();
         if (npc instanceof YefriEntity yefri) {
            yefri.setViolent(true);
            yefri.setViolentTicks(Math.max(200, ticks));
            yefri.setTarget(ctx.player());
         } else if (npc instanceof HabitantEntity hab) {
            if (hab.isSecretEnemy()) {
               hab.triggerBetrayal(ctx.player());
            } else if (hab.canDefendInCombat()) {
               hab.setTarget(ctx.player());
            } else {
               hab.triggerDialogueFlee(ctx.player(), Math.max(120, ticks));
            }
         }
         return DialogueActionResult.closeWithBubble(bubble);
      };
   }

   public static DialogueAction makeNpcFlee(int ticks, @Nullable String bubble) {
      return ctx -> {
         ctx.npc().triggerDialogueFlee(ctx.player(), Math.max(100, ticks));
         return DialogueActionResult.closeWithBubble(bubble);
      };
   }

   public static DialogueAction insultHabitant(boolean severe) {
      return insultHabitant(severe, null);
   }

   public static DialogueAction insultHabitant(boolean severe, @Nullable String customProvokedLine) {
      return ctx -> {
         if (!(ctx.npc() instanceof HabitantEntity hab) || hab.isSecretEnemy()) {
            return DialogueActionResult.none();
         }
         HabitantLoreProfile profile = hab.getLoreProfile();
         HabitantPersonality personality = hab.hasLoreProfile() ? profile.personality() : HabitantPersonality.NEUTRAL;
         int delta = severe ? -18 : (personality == HabitantPersonality.ANTIPATICO ? -18 : -12);
         int updatedRep = hab.modifyReputation(ctx.player().getUUID(), delta);
         int strikes = hab.recordInsultStrike(ctx.player().getUUID());
         boolean hasCustom = customProvokedLine != null && !customProvokedLine.isBlank();

         if (personality == HabitantPersonality.AMIGABLE) {
            if (severe || updatedRep <= -25) {
               if (hab.level() instanceof net.minecraft.server.level.ServerLevel sl) {
                  VillageSocialNetwork.get(sl).recordPlayerHurtOrProvoked(sl, hab, ctx.player());
               }
               return DialogueActionResult.closeWithBubble(
                  "«¡No quiero volver a escuchar esas palabras cerca de mi casa, {player}! Qué decepción.»"
               );
            }
            return DialogueActionResult.redirect(
               "provoked",
               hasCustom
                  ? customProvokedLine
                  : "«¿Por qué me hablas así, {player}? No esperaba ese trato de tu parte...»"
            );
         }

         if (personality == HabitantPersonality.ANTIPATICO) {
            if (severe || strikes >= profile.tolerance() || updatedRep <= -15) {
               if (hab.level() instanceof net.minecraft.server.level.ServerLevel sl) {
                  VillageSocialNetwork.get(sl).recordPlayerHurtOrProvoked(sl, hab, ctx.player());
               }
               hab.startProvokedBrawl(ctx.player(), 480);
               return DialogueActionResult.closeWithBubble(profile.angryLine());
            }
            return DialogueActionResult.redirect(
               "provoked",
               hasCustom
                  ? customProvokedLine
                  : "«Mide tus palabras, {player}, porque tengo poca paciencia.»"
            );
         }

         // NEUTRAL
         if ((severe && updatedRep <= -25) || strikes >= profile.tolerance() + 1) {
            if (hab.level() instanceof net.minecraft.server.level.ServerLevel sl) {
               VillageSocialNetwork.get(sl).recordPlayerHurtOrProvoked(sl, hab, ctx.player());
            }
            hab.startProvokedBrawl(ctx.player(), 420);
            return DialogueActionResult.closeWithBubble(profile.angryLine());
         }
         if (severe) {
            if (hab.level() instanceof net.minecraft.server.level.ServerLevel sl) {
               VillageSocialNetwork.get(sl).recordPlayerHurtOrProvoked(sl, hab, ctx.player());
            }
            return DialogueActionResult.closeWithBubble("«¡Lárgate de mi vista antes de que pierda los estribos, {player}!»");
         }
         return hasCustom
            ? DialogueActionResult.redirect("provoked", customProvokedLine)
            : DialogueActionResult.none();
      };
   }

   public static DialogueAction triggerEvent(Consumer<DialogueContext> eventCallback, DialogueActionResult result) {
      return ctx -> {
         if (eventCallback != null) {
            eventCallback.accept(ctx);
         }
         return result == null ? DialogueActionResult.none() : result;
      };
   }

   public static DialogueAction compose(DialogueAction... actions) {
      return ctx -> {
         DialogueActionResult last = DialogueActionResult.none();
         if (actions != null) {
            for (DialogueAction action : actions) {
               if (action != null) {
                  DialogueActionResult res = action.execute(ctx);
                  if (res != null && (res.forceClose() || res.overrideText() != null || res.overrideNextNodeId() != null || res.postCloseCallback() != null)) {
                     last = res;
                     if (res.forceClose()) {
                        break;
                     }
                  }
               }
            }
         }
         return last;
      };
   }
}
