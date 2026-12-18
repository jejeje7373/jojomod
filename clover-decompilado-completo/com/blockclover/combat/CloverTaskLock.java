package com.blockclover.combat;

import com.blockclover.ceremony.CloverCeremony;
import com.blockclover.cutscene.HageOverlookCutscene;
import com.blockclover.cutscene.RevchiAmbushCutscene;
import com.blockclover.farming.CloverFarming;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverComboService;
import com.blockclover.magic.CloverSwordGuard;
import com.blockclover.magic.CloverUnrealSword;
import com.blockclover.magic.PagePresentation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteract;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.LeftClickBlock;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickItem;

public final class CloverTaskLock {
   private CloverTaskLock() {
   }

   public static void register() {
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, LivingIncomingDamageEvent.class, e -> {
         if (e.getSource().getEntity() instanceof ServerPlayer owner && sceneActive(owner)) {
            e.setCanceled(true);
         }
      });
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, AttackEntityEvent.class, e -> {
         if (e.getEntity() instanceof ServerPlayer p && active(p)) {
            e.setCanceled(true);
         }
      });
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, LeftClickBlock.class, e -> {
         if (e.getEntity() instanceof ServerPlayer p && active(p)) {
            e.setCanceled(true);
         }
      });
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, RightClickItem.class, e -> {
         if (e.getEntity() instanceof ServerPlayer p && active(p)) {
            e.setCanceled(true);
         }
      });
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, EntityInteract.class, e -> {
         if (e.getEntity() instanceof ServerPlayer p && active(p)) {
            e.setCanceled(true);
         }
      });
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, RightClickBlock.class, e -> {
         if (e.getEntity() instanceof ServerPlayer p && sceneActive(p)) {
            e.setCanceled(true);
         }
      });
      NeoForge.EVENT_BUS.addListener(EventPriority.LOW, RightClickBlock.class, e -> {
         if (e.getEntity() instanceof ServerPlayer p && active(p)) {
            e.setCanceled(true);
         }
      });
   }

   public static boolean active(ServerPlayer player) {
      return sceneActive(player) || CloverFarming.inKitchenTask(player);
   }

   public static boolean sceneActive(ServerPlayer player) {
      return CloverCeremony.storyActive(player)
         || PagePresentation.active(player)
         || RevchiAmbushCutscene.active(player)
         || HageOverlookCutscene.active(player);
   }

   public static void enter(ServerPlayer player) {
      if (sceneActive(player)) {
         player.stopUsingItem();
         CloverCastService.cancel(player);
      }

      CloverComboService.stop(player);
      CloverUnrealSword.stopSwing(player);
      CloverSwordGuard.cancel(player);
      CloverMarsCombat.defend(player, 0, 0, 0);
      CloverLuckCombat.defend(player, 0, 0, 0);
      CloverHeathCombat.defend(player, 0, 0, 0);
   }
}
