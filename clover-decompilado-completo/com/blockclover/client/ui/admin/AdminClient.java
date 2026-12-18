package com.blockclover.client.ui.admin;

import com.blockclover.client.BlockCloverClient;
import com.blockclover.client.CloverPressGate;
import com.blockclover.network.AdminQueryPayload;
import com.blockclover.network.AdminReplyPayload;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.util.Util;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.common.NeoForge;

public final class AdminClient {
   public static final KeyMapping KEY = new KeyMapping("key.blockclover.admin_panel", 80, BlockCloverClient.KEYS);
   private static int sequence;
   private static boolean pending;
   private static long requestedAt;
   private static int records;
   private static int denials;
   private static int refusals;

   private AdminClient() {
   }

   public static void register(IEventBus modBus) {
      modBus.addListener(event -> event.register(KEY));
      modBus.addListener(event -> event.register(AdminReplyPayload.TYPE, (reply, context) -> receive(reply)));
      NeoForge.EVENT_BUS.addListener(event -> tick());
      NeoForge.EVENT_BUS.addListener(event -> dismiss(Minecraft.getInstance()));
   }

   private static boolean mayRequest(Minecraft mc) {
      return mc.player != null && mc.player.permissions().hasPermission(Permissions.COMMANDS_MODERATOR);
   }

   private static void tick() {
      Minecraft mc = Minecraft.getInstance();
      boolean pressed = CloverPressGate.fresh(KEY);
      if (!mayRequest(mc)) {
         if (pending || mc.gui.screen() instanceof AdminPanelScreen) {
            dismiss(mc);
         }
      } else {
         if (pending && Util.getMillis() - requestedAt > 30000L) {
            close();
            if (mc.gui.screen() instanceof AdminPanelScreen) {
               AdminPanelScreen.refused();
            }
         }

         if (mc.gui.screen() != null && !(mc.gui.screen() instanceof AdminPanelScreen)) {
            if (pending) {
               close();
            }
         } else if (mc.gui.screen() == null && (pressed || KEY.isDown())) {
            KeyMapping social = mc.options.keySocialInteractions;
            if (KEY.getKey().equals(social.getKey()) && KEY.getKeyModifier() == social.getKeyModifier()) {
               while (social.consumeClick()) {
               }
            }

            if (pressed && !pending) {
               request(0, 0, "", 0, false, "");
            }
         }
      }
   }

   public static void request(int page, int index, String query, int sort, boolean descending, String uuid) {
      Minecraft mc = Minecraft.getInstance();
      if (!mayRequest(mc)) {
         dismiss(mc);
      } else {
         pending = true;
         requestedAt = Util.getMillis();
         ClientPacketDistributor.sendToServer(
            new AdminQueryPayload(++sequence, page, index, query.substring(0, Math.min(16, query.length())), sort, descending, page == 5 ? uuid : ""),
            new CustomPacketPayload[0]
         );
      }
   }

   private static void receive(AdminReplyPayload reply) {
      if (!reply.json().isEmpty()) {
         records++;
      } else if (!reply.retry()) {
         denials++;
      } else {
         refusals++;
      }

      if (pending && reply.request() == sequence) {
         pending = false;
         Minecraft mc = Minecraft.getInstance();
         if (mayRequest(mc) && (!reply.json().isEmpty() || reply.retry())) {
            if (reply.retry()) {
               if (mc.gui.screen() instanceof AdminPanelScreen) {
                  AdminPanelScreen.refused();
               }
            } else if (mc.gui.screen() == null || mc.gui.screen() instanceof AdminPanelScreen) {
               AdminPanelScreen.show(reply.json());
            }
         } else {
            dismiss(mc);
         }
      }
   }

   public static boolean pending() {
      return pending;
   }

   public static void close() {
      pending = false;
   }

   private static void dismiss(Minecraft mc) {
      close();
      if (mc.gui.screen() instanceof AdminPanelScreen) {
         mc.gui.setScreen(null);
      }
   }

   public static int recordsReceived() {
      return records;
   }

   public static int denialsReceived() {
      return denials;
   }

   public static int refusalsReceived() {
      return refusals;
   }
}
