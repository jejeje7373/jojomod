package com.blockclover.client.magic;

import com.blockclover.client.camera.CloverShoulderAim;
import com.blockclover.client.camera.CloverTaskCamera;
import com.blockclover.client.combat.ClientControlLock;
import com.blockclover.client.combat.ClientHiltWindup;
import com.blockclover.client.farming.ClientFarming;
import com.blockclover.client.quest.QuestHud;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.combat.CloverLuckStatus;
import com.blockclover.combat.CloverMarsStatus;
import com.blockclover.combat.CloverMimosaStatus;
import com.blockclover.magic.CloverCastRules;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverLotusKit;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.GrimoireUnlockRules;
import com.blockclover.network.CastPagePayload;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.MimosaActionPayload;
import com.blockclover.network.SekkeInputPayload;
import com.blockclover.stats.CloverMana;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.client.event.ClientTickEvent.Post;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.common.NeoForge;

public final class ClientPageCast {
   private static final int NONE = -1;
   private static int queued = -1;
   private static int request;
   private static String requestedMove;
   private static LocalPlayer requester;
   private static long requestedAt;
   private static int healingKey = -1;
   private static int rideKey = -1;
   private static long rideStart = -1L;
   private static boolean rideReleased;
   private static boolean sprintWasDown;

   private ClientPageCast() {
   }

   public static void register() {
      NeoForge.EVENT_BUS.addListener(ClientPageCast::onTick);
      ClientCasts.addListener(ClientPageCast::onCast);
      NeoForge.EVENT_BUS.addListener(e -> {
         rideKey = -1;
         healingKey = -1;
         queued = -1;
         requester = null;
         requestedMove = null;
         rideStart = -1L;
         sprintWasDown = false;
         rideReleased = false;
      });
   }

   private static void onCast(CastStartPayload cast) {
      LocalPlayer player = Minecraft.getInstance().player;
      if (player != null && cast.entityId() == player.getId()) {
         if ("sekke_shooting_star".equals(cast.moveId())) {
            rideStart = cast.startTick();
            if (rideKey == -1) {
               rideReleased = true;
            }
         } else {
            rideKey = -1;
            rideStart = -1;
            rideReleased = false;
         }
      }
   }

   public static boolean ask(Minecraft mc, LocalPlayer player, int page, String move) {
      if (mc.gameMode != null
         && mc.gui.screen() == null
         && !player.isSpectator()
         && !player.isHandsBusy()
         && !player.isUsingItem()
         && !mc.gameMode.isDestroying()
         && !ClientControlLock.locked()
         && !CloverMimosaStatus.of(player).sheltered()
         && ClientFarming.motion(player.getId()) == null
         && !QuestHud.talking()
         && !CloverTaskCamera.blocksCombat()) {
         CloverShoulderAim.used(player);
         boolean swordSwing = heldMarsSword(player, move);
         boolean luckToggleOff = activeLuckEquipment(player, move);
         if (swordSwing || luckToggleOff || CloverMana.refusal(player, move) == CloverCastRules.Refusal.NONE) {
            queued = page;
            request = request + 1 & 2147483647;
            requester = player;
            requestedAt = player.level().getGameTime();
            boolean releasingDome = "lotus_degenerate_kings_smoke_prison".equals(move) && CloverLotusKit.cooldownLeft(player, move, 0.0F) > 0.0F;
            requestedMove = !swordSwing && !luckToggleOff && !releasingDome ? move : null;
            CloverGrimoires.Book book = CloverPlayerGrimoire.equipped(player);
            int slot = book == null ? page : GrimoireUnlockRules.slotOfPage(book.id(), page);
            if ("mimosa_healing_flower_touch".equals(move) && !CloverMimosaStatus.of(player).worn()) {
               healingKey = slot;
            }

            if ("sekke_shooting_star".equals(move)) {
               rideKey = slot;
               rideReleased = false;
            }
         }

         return true;
      } else {
         return false;
      }
   }

   public static boolean heldMarsSword(LocalPlayer player, String move) {
      return "mars_laevateinn".equals(move) && CloverMarsStatus.of(player).swordEnd() > player.level().getGameTime();
   }

   public static boolean activeLuckEquipment(LocalPlayer player, String move) {
      CloverLuckStatus status = CloverLuckStatus.of(player);
      return "luck_thunder_god_boots".equals(move) && status.boots() || "luck_thunder_god_gloves".equals(move) && status.gloves();
   }

   static void answered(int id) {
      ClientHiltWindup.answered(id);
      if (id == request) {
         requester = null;
         requestedMove = null;
      }
   }

   public static String pendingMove(LocalPlayer player) {
      return requester == player && player.isAlive() ? requestedMove : null;
   }

   public static long requestedAt() {
      return requestedAt;
   }

   private static void onTick(Post event) {
      int page = queued;
      queued = -1;
      Minecraft mc = Minecraft.getInstance();
      LocalPlayer player = mc.player;
      if (player != null) {
         updateSekkeKeys(mc, player);
      }

      if (page != -1 && player != null && player == requester && player.isAlive()) {
         CloverShoulderAim.resend(player);
         ClientPacketDistributor.sendToServer(new CastPagePayload(page, request), new CustomPacketPayload[0]);
      }

      if (healingKey != -1
         && player != null
         && (!BattleMode.slotKey(healingKey).isDown() || !BattleMode.on() || mc.gui.screen() != null || !player.isAlive() || CloverTaskCamera.blocksCombat())) {
         ClientPacketDistributor.sendToServer(new MimosaActionPayload(MimosaActionPayload.Action.RELEASE), new CustomPacketPayload[0]);
         healingKey = -1;
      }
   }

   private static void updateSekkeKeys(Minecraft mc, LocalPlayer player) {
      boolean sprint = mc.options.keySprint.isDown();
      if (sprint && !sprintWasDown && BattleMode.on() && mc.gui.screen() == null && !CloverTaskCamera.blocksCombat()) {
         CastStartPayload cast = ClientCasts.active(player.getId(), player.level().getGameTime());
         if (cast != null && "sekke_mana_whip".equals(cast.moveId())) {
            ClientPacketDistributor.sendToServer(new SekkeInputPayload("sprint", cast.startTick()), new CustomPacketPayload[0]);
         }
      }

      sprintWasDown = sprint;
      if (rideKey != -1
         && (!BattleMode.on() || !BattleMode.slotKey(rideKey).isDown() || mc.gui.screen() != null || !player.isAlive() || CloverTaskCamera.blocksCombat())) {
         rideReleased = true;
      }

      if (rideReleased && rideStart != -1L) {
         ClientPacketDistributor.sendToServer(new SekkeInputPayload("release", rideStart), new CustomPacketPayload[0]);
         rideKey = -1;
         rideStart = -1;
         rideReleased = false;
      }
   }
}
