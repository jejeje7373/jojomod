package com.blockclover.client.magic;

import com.blockclover.client.BlockCloverClient;
import com.blockclover.client.CloverPressGate;
import com.blockclover.client.camera.CloverTaskCamera;
import com.blockclover.client.combat.ClientControlLock;
import com.blockclover.client.combat.ClientDodge;
import com.blockclover.client.combat.ClientWorldInteract;
import com.blockclover.client.farming.ClientFarming;
import com.blockclover.client.quest.QuestHud;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.combat.CloverHeathStatus;
import com.blockclover.combat.WorldInteractRules;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.network.MarsDefensePayload;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent.Post;
import net.neoforged.neoforge.client.event.InputEvent.InteractionKeyMappingTriggered;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

public final class ClientMarsDefense {
   public static final KeyMapping DODGE = new KeyMapping("key.blockclover.mars_dodge", 342, BlockCloverClient.KEYS);
   private static String guardingBook = "";
   private static boolean yieldedUse;

   private ClientMarsDefense() {
   }

   public static void register(IEventBus bus) {
      ClientDodge.register(bus);
      bus.addListener(event -> event.register(DODGE));
      NeoForge.EVENT_BUS.addListener(ClientMarsDefense::tick);
      NeoForge.EVENT_BUS.addListener(ClientMarsDefense::use);
      NeoForge.EVENT_BUS.addListener(e -> {
         guardingBook = "";
         yieldedUse = false;
      });
   }

   private static boolean canDodge(Minecraft mc) {
      LocalPlayer player = mc.player;
      return player != null
         && player.isAlive()
         && !player.isSpectator()
         && !player.isPassenger()
         && BattleMode.on()
         && mc.gui.screen() == null
         && !QuestHud.talking()
         && !CloverTaskCamera.blocksCombat()
         && !ClientFarming.claimsUse(mc);
   }

   private static boolean canGuard(Minecraft mc) {
      return canDodge(mc) && hasDodge(CloverPlayerGrimoire.equipped(mc.player));
   }

   public static boolean hasDodge(@Nullable CloverGrimoires.Book book) {
      return book != null && (book.id().equals("mars") || book.id().equals("heath") || book.id().equals("luck"));
   }

   private static void use(InteractionKeyMappingTriggered event) {
      Minecraft mc = Minecraft.getInstance();
      if (event.isUseItem() && canGuard(mc)) {
         if (!yieldedUse && !ClientWorldInteract.claimsUse(mc)) {
            event.setSwingHand(false);
            event.setCanceled(true);
         } else {
            yieldedUse = true;
         }
      }
   }

   private static void tick(Post event) {
      Minecraft mc = Minecraft.getInstance();
      if (!mc.options.keyUse.isDown()) {
         yieldedUse = false;
      }

      boolean connected = mc.getConnection() != null;
      boolean guardEnabled = canGuard(mc) && connected;
      String heldBook = "";
      boolean interactable = guardEnabled && ClientWorldInteract.claimsUse(mc);
      if (WorldInteractRules.allowsGuardTick(guardEnabled, mc.options.keyUse.isDown(), yieldedUse, !guardingBook.isEmpty(), interactable)
         && !mc.player.isUsingItem()
         && !ClientControlLock.locked()) {
         CloverHeathStatus ice = CloverHeathStatus.of(mc.player);
         boolean lifted = ice.speed() == 0.0F && ice.castSpeed() > 0.0F;
         if (!lifted) {
            heldBook = CloverPlayerGrimoire.equipped(mc.player).id();
         }
      }

      if (!heldBook.equals(guardingBook)) {
         if (connected) {
            if (!guardingBook.isEmpty()) {
               ClientPacketDistributor.sendToServer(new MarsDefensePayload(0, 0, 0), new CustomPacketPayload[0]);
            }

            if (!heldBook.isEmpty()) {
               ClientPacketDistributor.sendToServer(new MarsDefensePayload(1, 0, 0), new CustomPacketPayload[0]);
            }
         }

         guardingBook = heldBook;
      }

      boolean dodgeEnabled = canDodge(mc) && connected;
      boolean dodge = CloverPressGate.fresh(DODGE);
      if (dodgeEnabled && dodge) {
         int strafe = Boolean.compare(mc.options.keyRight.isDown(), mc.options.keyLeft.isDown());
         int forward = Boolean.compare(mc.options.keyUp.isDown(), mc.options.keyDown.isDown());
         ClientPacketDistributor.sendToServer(new MarsDefensePayload(2, strafe, forward, mc.player.getYRot()), new CustomPacketPayload[0]);
      }
   }
}
