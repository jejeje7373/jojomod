package net.samuel.softandwet.fabric.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.InputConstants.Key;
import com.mojang.blaze3d.platform.InputConstants.Type;
import dev.architectury.networking.NetworkManager;
import io.netty.buffer.Unpooled;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.InteractionHand;
import net.samuel.softandwet.common.BubbleKind;
import net.samuel.softandwet.common.entity.SoftAndWetBubbleEntity;
import net.samuel.softandwet.common.stand.SoftAndWetStandEntity;
import net.samuel.softandwet.util.PlunderPlayerData;
import net.samuel.softandwet.util.PlunderPlayerState;
import net.samuel.softandwet.util.SoftAndWetNetworking;
import net.samuel.softandwet.util.SpinSoftAndWetSwapHandler;
import org.lwjgl.glfw.GLFW;

public final class SoftAndWetClientControls {
   private static boolean utilityHoldHandled;
   private static boolean attackWasDown;

   private SoftAndWetClientControls() {
   }

   public static void tick(Minecraft client) {
      SoftAndWetPlayerAnimations.tick(client);
      SoftAndWetClientNetworking.tick(client);
      tickCollectEscape(client);
      if (!isUtilityDown(client)) {
         utilityHoldHandled = false;
      } else if (!utilityHoldHandled && client.player != null && client.screen == null) {
         StandEntity active = JUtils.getStand(client.player);
         if (active instanceof SoftAndWetStandEntity
            || active == null
               && SoftAndWetClientConfig.get().plunderWithoutStand
               && SpinSoftAndWetSwapHandler.isSoftAndWetType(JComponentPlatformUtils.getStandComponent(client.player).getType())) {
            BubbleKind selected = active instanceof SoftAndWetStandEntity stand ? stand.getSelectedBubbleKind() : PlunderPlayerState.selected(client.player);
            utilityHoldHandled = true;
            if (SoftAndWetClientConfig.get().plunderMenuMode == SoftAndWetClientConfig.PlunderMenuMode.CYCLE) {
               BubbleKind kind = client.player.isShiftKeyDown() ? selected.previous() : selected.next();
               if (active instanceof SoftAndWetStandEntity standx) {
                  standx.setSelectedBubbleKind(kind);
               }

               ((PlunderPlayerData)client.player).saw$setBubbleKind(kind.ordinal());
               NetworkManager.sendToServer(SoftAndWetNetworking.C2S_SET_PLUNDER_KIND, SoftAndWetNetworking.writePlunderKind(kind));
            } else {
               client.setScreen(new PlunderSwitcherScreen(selected));
            }
         }
      }
   }

   private static boolean isUtilityDown(Minecraft client) {
      for (KeyMapping binding : client.options.keyMappings) {
         if ("key.jcraft.utility".equals(binding.getName())) {
            return isBindingDown(client, binding);
         }
      }

      return false;
   }

   private static void tickCollectEscape(Minecraft client) {
      boolean down = isBindingDown(client, client.options.keyAttack);
      boolean pressed = down && !attackWasDown;
      attackWasDown = down;
      if (pressed
         && client.screen == null
         && client.player != null
         && client.getConnection() != null
         && SoftAndWetBubbleEntity.isCollectCaptured(client.player)) {
         NetworkManager.sendToServer(SoftAndWetNetworking.C2S_PUNCH_COLLECT_SHELL, new FriendlyByteBuf(Unpooled.buffer()));
         client.player.swing(InteractionHand.MAIN_HAND);
         client.player.resetAttackStrengthTicker();
      }
   }

   private static boolean isBindingDown(Minecraft client, KeyMapping binding) {
      Key key = InputConstants.getKey(binding.saveString());
      long window = client.getWindow().getWindow();
      if (key.getType() == Type.MOUSE) {
         return GLFW.glfwGetMouseButton(window, key.getValue()) == 1;
      } else {
         return key.getType() != Type.KEYSYM ? binding.isDown() : key.getValue() != -1 && InputConstants.isKeyDown(window, key.getValue());
      }
   }
}
