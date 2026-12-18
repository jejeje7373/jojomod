package com.blockclover.client.combat;

import com.blockclover.client.camera.CloverShoulderAim;
import com.blockclover.client.magic.ClientModes;
import com.blockclover.combat.SwordInputRules;
import com.blockclover.magic.CloverUnrealSword;
import com.blockclover.network.TestSwordSwingPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

public final class ClientSwordPress {
   @Nullable
   private static ClientSwordPress.Pending pending;
   private static boolean wasDown;
   private static boolean edgeTaken;

   private ClientSwordPress() {
   }

   public static void register() {
      NeoForge.EVENT_BUS.addListener(e -> {
         tick();
         wasDown = Minecraft.getInstance().options.keyAttack.isDown();
         edgeTaken = false;
      });
      NeoForge.EVENT_BUS.addListener(e -> pending = null);
   }

   public static boolean sprintReady(LocalPlayer p) {
      return p.isSprinting() && p.onGround() && p.input.keyPresses.forward() && !p.isInWater() && !p.getAbilities().flying && !p.isFallFlying();
   }

   public static boolean freshDown() {
      return !edgeTaken && !wasDown && Minecraft.getInstance().options.keyAttack.isDown();
   }

   public static void press(LocalPlayer player, @Nullable CloverShoulderAim.StrikeAim aim) {
      edgeTaken = true;
      if (pending == null) {
         long now = player.level().getGameTime();
         CloverUnrealSword.Start start = ClientComboOne.start(player);
         pending = new ClientSwordPress.Pending(now, start.strike() < 0 && sprintReady(player), aim);
         tick();
      }
   }

   private static void tick() {
      Minecraft mc = Minecraft.getInstance();
      ClientSwordPress.Pending p = pending;
      if (p != null) {
         LocalPlayer player = mc.player;
         if (player != null && mc.level != null && ClientModes.swordOwnsAttackInput(player) && !player.isSpectator()) {
            long now = mc.level.getGameTime();
            CloverUnrealSword.Start start = ClientComboOne.start(player);
            if (!start.runAttackBlocksPress(now)) {
               if (start.queued() && now < start.handoffTick()) {
                  pending = null;
               } else {
                  int held = (int)(now - p.pressed);
                  boolean down = mc.options.keyAttack.isDown() && mc.gui.screen() == null;
                  if (!p.charging || !down || SwordInputRules.lungeHold(held)) {
                     boolean lunge = p.charging && down && sprintReady(player);
                     CloverShoulderAim.StrikeAim aim = !lunge && p.aim != null ? p.aim : CloverShoulderAim.strikeAim(player);
                     pending = null;
                     ClientPacketDistributor.sendToServer(
                        new TestSwordSwingPayload(
                           aim.yaw(), player.getInventory().getSelectedSlot(), ClientComboOne.equipmentEpoch(player), aim.targetId(), lunge ? held : 0
                        ),
                        new CustomPacketPayload[0]
                     );
                  }
               }
            }
         } else {
            pending = null;
         }
      }
   }

   public static boolean pending() {
      return pending != null;
   }

   private record Pending(long pressed, boolean charging, @Nullable CloverShoulderAim.StrikeAim aim) {
   }
}
