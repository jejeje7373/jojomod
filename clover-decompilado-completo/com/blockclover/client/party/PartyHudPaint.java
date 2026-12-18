package com.blockclover.client.party;

import com.blockclover.client.ui.battle.MoveBarPieces;
import com.blockclover.client.ui.paint.CloverTexelSurface;
import com.blockclover.client.ui.paint.CloverUiThemes;
import com.blockclover.client.ui.paint.PartyPage;
import com.blockclover.client.ui.paint.StatSheetLayout;
import com.blockclover.client.ui.paint.StatSheetPaint;
import java.util.Arrays;
import java.util.UUID;

final class PartyHudPaint {
   static final int CARD_W = 320;
   static final int CARD_H = 52;
   static final int CARD_BODY = 50;
   static final int CARD_FACE_Y = 7;
   static final int FRAME_W = 134;
   static final int FRAME_H = 29;
   static final int FRAME_STEP = 32;
   static final int DOWNED = 1;
   static final int OFFLINE = 2;
   static final int FAR = 4;
   private static final String CARD = "blockclover.party.card.";
   private static final String FRAME = "blockclover.party.frame.";
   private static final StatSheetPaint.Pal P = StatSheetLayout.pal();
   private static final CloverTexelSurface.Text MICRO = CloverTexelSurface.Text.of("micro").tracking(1);

   private PartyHudPaint() {
   }

   private static int micro(String text) {
      return CloverTexelSurface.measure(text, "micro", 1, 1);
   }

   private static int keycap(CloverTexelSurface s, int x, int y, String key) {
      return key.equals("Z") ? MoveBarPieces.hudKeycap(s, x, y, key, CloverUiThemes.grimoire()) : StatSheetPaint.keycap(s, x, y, key, P);
   }

   static int card(CloverTexelSurface s, StatSheetLayout.Lang L, PartyHudPaint.Card m) {
      Arrays.fill(s.data, 0);
      String sneak = L.tr("blockclover.party.card.sneak");
      String deny = L.tr("blockclover.party.card.deny");
      String accept = L.tr("blockclover.party.card.accept");
      int kw = Math.max(9, CloverTexelSurface.measure(m.key(), "micro", null, 1) + 6);
      int denyW = micro(sneak) + 2 + kw + 4 + micro(deny);
      String text = L.tr("blockclover.party.card.line", m.name());
      int tw = Math.max(Math.max(CloverTexelSurface.measure(text, "text", null, 1), kw + 4 + micro(accept) + 10 + denyW), 132);
      int w = tw + 43;
      int x = 320 - w >> 1;
      int tx = x + 34;
      boolean low = m.left() <= 15.0;
      StatSheetPaint.panel(s, x, 0, w, 50, P, "page", P.tip, false, 61, 2, true);
      MoveBarPieces.clearCorners(s, x, 0, w, 50, 2);
      PartyPage.paintFaceFrame(s, x + 9, 7, P);
      s.type(L.tr("blockclover.party.card.label"), tx, 6, MICRO.colour(P.head));
      if (m.more() > 0) {
         s.type(L.tr("blockclover.party.card.more", m.more()), tx + tw, 6, MICRO.colour(P.textDim).align(CloverTexelSurface.Align.RIGHT));
      }

      s.type(text, tx, 15, CloverTexelSurface.Text.of("text").colour(P.hi).shadow(P.textShadow));
      StatSheetPaint.bar(s, tx, 27, tw - 22, 5, m.left() / 60.0, low ? P.bad : P.xp, P, 0, 1, false, 0.0, null);
      s.type(
         L.tr("blockclover.party.card.left", (int)Math.ceil(m.left())),
         tx + tw,
         27,
         MICRO.colour(low ? P.down : P.textDim).align(CloverTexelSurface.Align.RIGHT)
      );
      keycap(s, tx, 36, m.key());
      s.type(accept, tx + kw + 4, 38, MICRO.colour(P.hi).shadow(P.ink));
      int dx = tx + tw - denyW;
      keycap(s, dx + s.type(sneak, dx, 38, MICRO.colour(P.text).shadow(P.ink)) + 2, 36, m.key());
      s.type(deny, tx + tw, 38, MICRO.colour(P.text).shadow(P.ink).align(CloverTexelSurface.Align.RIGHT));
      return x + 9;
   }

   static void frame(CloverTexelSurface s, int x, int y, StatSheetLayout.Lang L, PartyHudPaint.Member f) {
      boolean off = f.offline();
      boolean down = !off && (f.flags() & 1) != 0;
      boolean far = !off && !down && (f.flags() & 4) != 0;
      StatSheetPaint.panel(s, x, y, 134, 29, P, "page", P.tip, false, 61, 2, true);
      MoveBarPieces.clearCorners(s, x, y, 134, 29, 2);
      PartyPage.paintFaceFrame(s, x + 4, y + 5, P);
      int nx = x + 25;
      if (f.leader()) {
         PartyPage.paintCrown(s, nx, y + 5, P);
         nx += 10;
      }

      s.type(f.name(), nx, y + 4, CloverTexelSurface.Text.of("text").colour(off ? P.textMute : P.hi).shadow(P.textShadow).maxWidth(x + 134 - 4 - nx));
      String mark = off ? "offline" : (down ? "downed" : (far ? "far" : null));
      int right = x + 134 - 5;
      int lw = f.level() <= 0
         ? 0
         : s.type(L.tr("blockclover.party.frame.level", f.level()), right, y + 18, MICRO.colour(P.textDim).align(CloverTexelSurface.Align.RIGHT)) + 4;
      int mw = mark == null ? 0 : micro(L.tr("blockclover.party.frame." + mark)) + 4;
      int bw = 104 - lw - mw;
      StatSheetPaint.bar(
         s, x + 25, y + 15, bw, 6, !off && !down && !(f.maxHealth() <= 0.0F) ? (double)f.health() / f.maxHealth() : 0.0, P.health, P, 0, 1, false, 0.0, null
      );
      StatSheetPaint.bar(s, x + 25, y + 20, bw, 5, !off && !(f.maxMana() <= 0.0F) ? (double)f.mana() / f.maxMana() : 0.0, P.mana, P, 0, 1, false, 0.0, null);
      if (mark != null) {
         s.type(
            L.tr("blockclover.party.frame." + mark),
            right - lw,
            y + 18,
            MICRO.colour(off ? P.textMute : (down ? P.down : P.head)).align(CloverTexelSurface.Align.RIGHT).shadow(P.ink)
         );
      }
   }

   static void moreAt(CloverTexelSurface s, StatSheetLayout.Lang L, int n, int rightX, int y) {
      s.type(L.tr("blockclover.party.card.more", n), rightX, y, MICRO.colour(P.hi).shadow(P.ink).align(CloverTexelSurface.Align.RIGHT));
   }

   record Card(UUID id, String name, double left, int more, String key) {
   }

   record Member(UUID id, String name, int level, float health, float maxHealth, float mana, float maxMana, int flags, boolean leader) {
      boolean offline() {
         return (this.flags & 2) != 0;
      }
   }
}
