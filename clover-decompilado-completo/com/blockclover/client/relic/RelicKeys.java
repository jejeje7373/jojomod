package com.blockclover.client.relic;

import com.blockclover.BlockClover;
import com.blockclover.client.CloverPressGate;
import com.blockclover.client.ui.CloverStatSheetScreen;
import com.blockclover.relic.RelicSwitch;
import com.blockclover.relic.Slot;
import com.blockclover.relic.net.RelicCastPayload;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.KeyMapping.Category;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.common.NeoForge;

public final class RelicKeys {
   public static final Category CATEGORY = new Category(BlockClover.id("relics"));
   public static final KeyMapping TOME = new KeyMapping("key.blockclover.tome", 86, CATEGORY);
   public static final KeyMapping SCROLL = new KeyMapping("key.blockclover.scroll", 67, CATEGORY);
   public static final KeyMapping MENU = new KeyMapping("key.blockclover.relic_menu", -1, CATEGORY);
   private static final RelicKeyRules.ScrollPress SCROLL_PRESS = new RelicKeyRules.ScrollPress();
   private static int sent;

   private RelicKeys() {
   }

   public static void register(IEventBus modBus) {
      modBus.addListener(e -> {
         e.registerCategory(CATEGORY);
         e.register(TOME);
         e.register(SCROLL);
         e.register(MENU);
      });
      NeoForge.EVENT_BUS.addListener(e -> checkToolbar(e.getAction()));
      NeoForge.EVENT_BUS.addListener(e -> checkToolbar(e.getAction()));
      NeoForge.EVENT_BUS.addListener(e -> tick());
   }

   private static void checkToolbar(int action) {
      if (action == 1 && SCROLL.isDown()) {
         Minecraft mc = Minecraft.getInstance();
         if (mc.player != null && mc.player.hasInfiniteMaterials() && mc.options.keySaveHotbarActivator.isDown()) {
            for (KeyMapping slot : mc.options.keyHotbarSlots) {
               if (slot.isDown()) {
                  SCROLL_PRESS.usedForToolbar();
                  return;
               }
            }
         }
      }
   }

   private static void tick() {
      Minecraft mc = Minecraft.getInstance();
      boolean tome = CloverPressGate.fresh(TOME);
      boolean scroll = CloverPressGate.fresh(SCROLL);
      boolean menu = CloverPressGate.fresh(MENU);
      boolean on = RelicSwitch.onHere();
      boolean inWorld = mc.player != null && mc.gui.screen() == null;
      KeyMapping save = mc.options.keySaveHotbarActivator;
      boolean shared = on
         && inWorld
         && mc.player.hasInfiniteMaterials()
         && SCROLL.getKey().equals(save.getKey())
         && SCROLL.getKeyModifier() == save.getKeyModifier();
      scroll = SCROLL_PRESS.poll(shared, scroll, SCROLL.isDown());
      if (menu && on && inWorld) {
         CloverStatSheetScreen.openRelics();
      }

      if (tome) {
         send(Slot.TOME, on, inWorld);
      }

      if (scroll) {
         send(Slot.SCROLL, on, inWorld);
      }
   }

   private static void send(Slot slot, boolean on, boolean inWorld) {
      if (RelicKeyRules.sends(slot, on, inWorld, RelicClientState.state())) {
         ClientPacketDistributor.sendToServer(new RelicCastPayload(slot.ordinal()), new CustomPacketPayload[0]);
         sent++;
      }
   }

   public static int sent() {
      return sent;
   }
}
