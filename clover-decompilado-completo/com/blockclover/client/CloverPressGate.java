package com.blockclover.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.InputConstants.Key;
import com.mojang.blaze3d.platform.InputConstants.Type;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.input.KeyEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.InputEvent.MouseButton.Pre;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

public final class CloverPressGate {
   private static final PressGateRules<KeyMapping, Key> RULES = new PressGateRules<>();
   @Nullable
   private static KeyEvent event;
   private static int action = -1;

   private CloverPressGate() {
   }

   public static void register() {
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, true, Pre.class, e -> RULES.input(Type.MOUSE.getOrCreate(e.getButton()), e.getAction()));
   }

   public static void key(int glfwAction, KeyEvent keyEvent) {
      event = keyEvent;
      action = glfwAction;
      RULES.input(InputConstants.getKey(keyEvent), glfwAction);
   }

   public static boolean fresh(KeyMapping mapping) {
      boolean clicked = false;

      while (mapping.consumeClick()) {
         clicked = true;
      }

      return RULES.accept(mapping, mapping.getKey(), clicked);
   }

   public static boolean pressed(KeyMapping mapping, KeyEvent keyEvent) {
      return mapping.matches(keyEvent) && RULES.accept(mapping, mapping.getKey(), !repeating(keyEvent));
   }

   public static boolean repeating(KeyEvent keyEvent) {
      return keyEvent == event && action == 2;
   }
}
