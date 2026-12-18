package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.combat.CloverMarsCombat;
import com.blockclover.combat.CloverMarsStatus;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverModeService;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.MovePicks;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverMana;
import java.util.function.IntSupplier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.neoforged.neoforge.common.CommonHooks;

final class MarsAccessQa {
   private MarsAccessQa() {
   }

   static void beforeMount(ClientAudit.Script script) {
      script.action(
         "mars_input_access",
         ClientAudit.InGame.class,
         0.0F,
         (mc, audit) -> HageQa.onServer(
            mc,
            player -> {
               QuestState quest = QuestService.state(player);
               if (quest == null) {
                  throw new IllegalStateException("Quest service unavailable for dialogue gate");
               } else {
                  QuestState.Session savedSession = quest.session;
                  boolean guarding = CloverMarsCombat.defend(player, 1, 0, 0);

                  try {
                     quest.session = new QuestState.Session();
                     boolean released = CloverMarsCombat.defend(player, 0, 0, 0);
                     boolean dodged = CloverMarsCombat.defend(player, 2, 1, 0);
                     boolean entered = CloverMarsCombat.defend(player, 1, 0, 0);
                     HageQa.result(
                        audit,
                        "dialogue_allows_guard_release_and_blocks_dodge",
                        guarding && released && !dodged && !entered,
                        "guard=" + guarding + ", released=" + released + ", dodge=" + dodged + ", new guard=" + entered
                     );
                  } finally {
                     quest.session = savedSession;
                  }

                  ItemStack var18 = player.getMainHandItem();
                  MovePicks var19 = (MovePicks)player.getData(CloverAttachments.MOVE_PICKS);
                  double var20 = CloverMana.current(player);
                  int facets = CloverMarsStatus.of(player).facets();
                  boolean started = false;

                  try {
                     player.setItemInHand(
                        InteractionHand.MAIN_HAND, new ItemStack((ItemLike)BuiltInRegistries.ITEM.getValue(BlockClover.id("noelle_grimoire")))
                     );
                     CloverMana.fill(player);
                     started = CloverPages.cast(player, 0);
                     player.setItemInHand(InteractionHand.MAIN_HAND, var18);
                     CloverModeService.keyToggle(player);
                     HageQa.result(
                        audit,
                        "another_grimoire_cast_blocks_titan",
                        started && facets == 2 && CloverMarsStatus.of(player).facets() == facets && !CloverMarsCombat.busy(player),
                        "water cast=" + started + ", remaining Facets=" + CloverMarsStatus.of(player).facets()
                     );
                  } finally {
                     if (started) {
                        CloverCastService.cancel(player);
                        player.getCooldowns().removeCooldown(BlockClover.id("noelle_sea_dragons_waterball"));
                     }

                     player.setItemInHand(InteractionHand.MAIN_HAND, var18);
                     player.setData(CloverAttachments.MOVE_PICKS, var19);
                     CloverMana.set(player, var20);
                  }

                  return null;
               }
            }
         )
      );
   }

   static void mounted(ClientAudit.Script script, IntSupplier enemyId) {
      script.action(
         "titan_vanilla_melee_gate",
         ClientAudit.InGame.class,
         0.0F,
         (mc, audit) -> HageQa.onServer(
            mc,
            player -> {
               LivingEntity target = (LivingEntity)player.level().getEntity(enemyId.getAsInt());
               float health = target.getHealth();
               boolean allowed = CommonHooks.onPlayerAttackTarget(player, target);
               player.attack(target);
               HageQa.result(
                  audit,
                  "mounted_vanilla_attack_suppressed",
                  !allowed && health == target.getHealth(),
                  "vanilla allowed=" + allowed + ", damage=" + (health - target.getHealth())
               );
               return null;
            }
         )
      );
   }
}
