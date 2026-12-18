package com.blockclover.client.party;

import com.blockclover.client.BlockCloverClient;
import com.blockclover.client.CloverPressGate;
import com.blockclover.client.ui.CloverStatSheetScreen;
import com.blockclover.client.ui.CloverTexelFrame;
import com.blockclover.client.ui.CloverUiTexture;
import com.blockclover.client.ui.paint.CloverTexelSurface;
import com.blockclover.client.ui.paint.PartyPage;
import com.blockclover.party.PartyPayloads;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.language.I18n;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

public final class PartyInviteCard {
   public static final KeyMapping ACCEPT = new KeyMapping("key.blockclover.party_accept", 89, BlockCloverClient.KEYS);
   private static final int TOP = 8;
   private static final CloverUiTexture TEXTURE = new CloverUiTexture("party_invite");
   private static final CloverTexelSurface SURFACE = new CloverTexelSurface(320, 52);
   @Nullable
   private static PartyHudPaint.Card card;
   @Nullable
   private static PartyHudPaint.Card painted;
   private static int faceX;
   @Nullable
   private static volatile PartyPayloads.Action lastKeyAction;

   private PartyInviteCard() {
   }

   static void clear() {
      card = null;
      painted = null;
      lastKeyAction = null;
   }

   @Nullable
   public static PartyPayloads.Action lastKeyAction() {
      return lastKeyAction;
   }

   public static void clearLastKeyAction() {
      lastKeyAction = null;
   }

   static void register(IEventBus modBus) {
      modBus.addListener(e -> e.register(ACCEPT));
      NeoForge.EVENT_BUS.addListener(e -> {
         tick();
         PartyFrames.tick(Minecraft.getInstance());
      });
   }

   private static String keyName() {
      return ACCEPT.getTranslatedKeyMessage().getString().toUpperCase(Locale.ROOT);
   }

   private static void tick() {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player == null) {
         card = null;
      } else {
         List<PartyPage.Invite> in = ClientParties.openInvites()
            .stream()
            .filter(PartyPage.Invite::incoming)
            .sorted(Comparator.comparingDouble(PartyPage.Invite::left))
            .toList();
         PartyPage.Invite first = in.isEmpty() ? null : in.getFirst();
         card = first == null
            ? null
            : new PartyHudPaint.Card(UUID.fromString(first.id()), first.name(), Math.ceil(first.left() * 4.0) / 4.0, in.size() - 1, keyName());
         boolean pressed = CloverPressGate.fresh(ACCEPT);
         if (pressed && mc.gui.screen() == null && card != null) {
            boolean deny = mc.player.isShiftKeyDown() || mc.options.keyShift.isDown();
            PartyPayloads.Action action = deny ? PartyPayloads.Action.DECLINE : PartyPayloads.Action.ACCEPT;
            lastKeyAction = action;
            ClientParties.send(action, card.id());
         }
      }
   }

   private static boolean shown() {
      return card != null && !(Minecraft.getInstance().gui.screen() instanceof CloverStatSheetScreen sheet && sheet.tab().equals("party"));
   }

   public static int bottom() {
      return shown() ? 58 : 0;
   }

   public static int draw(GuiGraphicsExtractor g, CloverTexelFrame f) {
      PartyHudPaint.Card m = card;
      if (m != null && shown()) {
         if (TEXTURE.id() == null || !m.equals(painted)) {
            faceX = PartyHudPaint.card(SURFACE, I18n::get, m);
            TEXTURE.upload(SURFACE);
            painted = m;
         }

         f.push(g.pose(), f.centreX(320), 8 * f.t());
         TEXTURE.draw(g, 0, 0);
         PartyFaces.draw(g, m.id(), faceX, 7, false);
         g.pose().popMatrix();
         return 63;
      } else {
         return 8;
      }
   }
}
