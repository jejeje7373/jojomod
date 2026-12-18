package com.blockclover.client.ui.paint;

import com.blockclover.client.relic.RelicCatalog;
import com.blockclover.client.relic.RelicView;
import com.blockclover.client.ui.relic.RelicPageRules;
import java.util.List;
import java.util.Locale;
import org.jspecify.annotations.Nullable;

public final class RelicPagePaint {
   static final int X = 318;
   static final int W = 500;
   private static final int CELL_W = 37;
   private static final int CELL_H = 44;
   private static final int CELL_PX = 39;
   private static final int CELL_PY = 46;
   private static final int ROW_H = 64;
   private static final int ROW_P = 67;
   private static final int LIST_W = 192;
   private static final String K = "blockclover.screen.relics.";

   private RelicPagePaint() {
   }

   private static CloverTexelSurface.Text tx(StatSheetPaint.Pal P, int colour) {
      return CloverTexelSurface.Text.of("text").colour(colour).shadow(P.textShadow);
   }

   private static CloverTexelSurface.Text mc(int colour) {
      return CloverTexelSurface.Text.of("micro").colour(colour).tracking(1);
   }

   private static List<String> wrap(String text, int maxWidth) {
      return StatSheetPaint.wrapWords(text, "text", maxWidth, null);
   }

   private static String upper(String s) {
      return s.toUpperCase(Locale.ROOT);
   }

   private static int title(CloverTexelSurface s, StatSheetPaint.Pal P, String name, int colour, int tx, int tw, int top) {
      if (CloverTexelSurface.measure(name, "display", 1, 1) <= tw) {
         s.type(name, tx, top + 12, CloverTexelSurface.Text.of("display").colour(colour).tracking(1).shadow(P.ink));
         return top + 28;
      } else {
         List<String> lines = wrap(name, tw);
         lines = lines.subList(0, Math.min(2, lines.size()));

         for (int i = 0; i < lines.size(); i++) {
            s.type(lines.get(i), tx, top + 10 + i * 10, tx(P, colour));
         }

         return top + 14 + lines.size() * 10;
      }
   }

   public static void paint(CloverTexelSurface s, StatSheetLayout.Lang L, StatSheetPaint.Pal P, RelicPagePaint.View c, List<StatSheetLayout.Region> regions) {
      RelicCatalog cat = RelicCatalog.get();
      RelicView v = c.view();
      RelicPageRules.Page rel = c.page();
      int x = 318;
      int w = 500;
      int tomesOwned = v.ownedTomes().size();
      long scrollsHeld = cat.scrolls.stream().mapToLong(sc -> v.count(sc.id())).sum();
      RelicCatalog.Tome tome = cat.tome(v.equippedTome());
      RelicCatalog.Scroll scroll = cat.scroll(v.equippedScroll());
      StatSheetPaint.rule(
         s,
         x + 2,
         50,
         w - 4,
         L.tr("blockclover.screen.relics.loadout"),
         P,
         L.tr("blockclover.screen.relics." + (scrollsHeld == 1L ? "owned.single" : "owned"), tomesOwned, cat.tomes.size(), scrollsHeld),
         null
      );
      RelicPaint.paintTomeCard(
         s,
         x,
         62,
         P,
         L,
         new RelicPaint.TomeCard(
            tome,
            cardState(c, "relic.slot.tome", "tomes"),
            false,
            tome != null,
            tome != null ? v.ownedTomes().getOrDefault(tome.id(), 1) : 1,
            Math.max(0.0, v.tomeLeft()),
            c.tomeKey(),
            tome != null && tome.fits(c.book()),
            tomesOwned
         )
      );
      regions.add(new StatSheetLayout.Region("relic.slot.tome", x, 62, 248, 88));
      RelicPaint.paintScrollCard(
         s,
         x + 252,
         62,
         P,
         L,
         new RelicPaint.ScrollCard(
            scroll,
            cardState(c, "relic.slot.scroll", "scrolls"),
            false,
            scroll != null,
            scroll != null ? v.count(scroll.id()) : 0,
            Math.max(0.0, v.scrollLeft()),
            c.scrollKey(),
            scrollsHeld
         ),
         cat.rules.scrollSlotCooldownSeconds()
      );
      regions.add(new StatSheetLayout.Region("relic.slot.scroll", x + 252, 62, 248, 88));
      int dx = x + 192 + 8;
      int dw = w - 192 - 8;
      int top = 174;
      StatSheetPaint.rule(s, dx + 2, 160, dw - 4, L.tr("blockclover.screen.relics.details"), P, null, null);
      int pad = 10;
      int tx = dx + pad + 52 + 8;
      int tw = dx + dw - pad - tx;
      StatSheetPaint.band(s, dx, top, dw, 212, P, true);
      RelicPagePaint.Pen pen = new RelicPagePaint.Pen(s, P, dx, dw, pad, top + 90);
      RelicPageRules.Gate gate;
      if (rel.section().equals("tomes")) {
         StatSheetPaint.rule(
            s, x + 2, 160, 188, L.tr("blockclover.screen.relics.section.tomes"), P, L.tr("blockclover.screen.relics.found", tomesOwned, cat.tomes.size()), null
         );
         RelicCatalog.Tome sel = RelicPageRules.pickedTome(rel, v);

         for (int i = 0; i < cat.tomes.size(); i++) {
            RelicCatalog.Tome row = cat.tomes.get(i);
            String id = "relic.tome." + row.id();
            int ry = top + i * 67;
            boolean has = v.owned(row.id());
            boolean on = row.equals(sel);
            boolean hov = id.equals(c.hover());
            StatSheetPaint.band(s, x, ry, 192, 64, P, on);
            if (hov) {
               s.rect(x + 1, ry + 2, 190, 60, P.rowHover);
            }

            if (on) {
               s.rect(x + 1, ry + 3, 2, 58, P.gold.l());
            }

            RelicPaint.paintTomeCover(s, x + 8, ry + 4, row, P, has ? "lit" : "dim", false);
            s.type(RelicPaint.name(L, row.id()), x + 56, ry + 10, tx(P, !has ? P.textMute : (!on && !hov ? P.text : P.hi)).maxWidth(120));
            if (has) {
               int cw = RelicPaint.chip(
                  s,
                  L.tr("blockclover.screen.relics.tier", RelicPaint.numeral(L, v.ownedTomes().get(row.id()))),
                  x + 56,
                  ry + 28,
                  RelicPaint.tomeGlow(row.tint())
               );
               s.type(L.tr("blockclover.screen.relics.seconds", row.cooldown()), x + 56 + cw + 6, ry + 28, mc(P.textDim));
               int copies = v.count(row.id());
               if (copies > 1) {
                  s.type(L.tr("blockclover.screen.relics.count", copies), x + 192 - 9, ry + 44, mc(P.textDim).align(CloverTexelSurface.Align.RIGHT));
               }

               if (row.id().equals(v.equippedTome())) {
                  s.type(L.tr("blockclover.screen.relics.equipped"), x + 56, ry + 44, mc(P.head));
               }
            } else {
               s.type(L.tr("blockclover.screen.relics.not_won"), x + 56, ry + 28, mc(P.textMute));
            }

            if (row.id().equals(v.equippedTome())) {
               StatSheetPaint.diamond(s, x + 192 - 12, ry + 10, P, true);
            }

            regions.add(new StatSheetLayout.Region(id, x, ry, 192, 64));
         }

         int hy = top + 201 + 3;
         if (v.pendingPick()) {
            s.type(upper(L.tr("blockclover.screen.relics.pick.hint")), x + 2, hy, mc(P.head).maxWidth(188));
            StatSheetPaint.button(
               s, x, hy + 10, 192, 23, P, "relic.pick".equals(c.hover()) ? "primaryHover" : "primary", L.tr("blockclover.screen.relics.pick"), "micro"
            );
            regions.add(new StatSheetLayout.Region("relic.pick", x, hy + 10, 192, 23));
         } else {
            List<String> lines = wrap(L.tr("blockclover.screen.relics.tiers_hint"), 180);

            for (int i = 0; i < lines.size(); i++) {
               s.type(lines.get(i), x + 6, hy + 8 + i * 10, tx(P, P.textMute));
            }
         }

         boolean hasx = v.owned(sel.id());
         CloverUiThemes.Tones T = RelicPaint.tomeGlow(sel.tint());
         RelicPaint.paintNiche(s, dx + pad, top + 8, 52, 72, P, 1, hasx ? T.b() : null);
         RelicPaint.paintTomeCover(s, dx + pad + 6, top + 16, sel, P, hasx ? "lit" : "dim", true);
         int ny = title(s, P, upper(RelicPaint.name(L, sel.id())), hasx ? P.head : P.textDim, tx, tw, top);
         int cx = tx + RelicPaint.chip(s, L.tr("blockclover.screen.relics.tier", RelicPaint.numeral(L, 1)), tx, ny + 2, hasx ? T : P.goldDim) + 6;
         if (sel.fits(c.book())) {
            cx += RelicPaint.chip(s, L.tr("blockclover.screen.relics.fits"), cx, ny + 2, P.leaf) + 6;
         }

         s.type(L.tr("blockclover.screen.relics.cooldown"), tx, ny + 20, mc(P.textMute));
         s.type(
            L.tr("blockclover.screen.relics.seconds", sel.cooldown()),
            tx + CloverTexelSurface.measure(L.tr("blockclover.screen.relics.cooldown"), "micro", 1, 1) + 6,
            ny + 19,
            tx(P, P.hi)
         );
         if (sel.cooldownNote() != null) {
            s.type(L.tr(sel.cooldownNote()), tx, ny + 32, mc(P.textMute));
         }

         if (!hasx) {
            s.type(L.tr("blockclover.screen.relics.not_won"), tx, ny + 44, mc(P.down));
         } else if (!sel.id().equals(v.equippedTome()) && Math.max(0.0, v.tomeLeft()) > 0.0) {
            s.type(upper(L.tr("blockclover.screen.relics.cooldown_stays")), tx, ny + 44, mc(P.textMute).maxWidth(tw));
         }

         String tk = "relic.blockclover." + sel.id();
         pen.para(L.tr(tk + ".does"), P.text, 3);
         pen.headline(L.tr("blockclover.screen.relics.suits"));
         String note = c.book() == null ? null : sel.note().get(c.book());
         pen.para(note != null ? L.tr(note) : L.tr(tk + ".suits"), P.textDim, 3);
         if (hasx) {
            pen.headline(L.tr("blockclover.screen.relics.tier", RelicPaint.numeral(L, 2)) + "  " + L.tr("blockclover.screen.relics.word_lost"));
            pen.para(L.tr(tk + ".word.2"), P.textMute, 2);
         } else {
            pen.headline(L.tr("blockclover.screen.relics.where"));
            pen.para(L.tr(RelicCatalog.sourceKey(sel.source())), P.textDim, 2);
         }

         gate = RelicPageRules.equipGate(v, "tome", sel.id());
      } else {
         int found = (int)cat.scrolls.stream().filter(r -> v.seen(r.id())).count();
         StatSheetPaint.rule(
            s, x + 2, 160, 188, L.tr("blockclover.screen.relics.section.scrolls"), P, L.tr("blockclover.screen.relics.found", found, cat.scrolls.size()), null
         );
         RelicCatalog.Scroll sel = RelicPageRules.pickedScroll(rel, v);

         for (int i = 0; i < cat.scrolls.size(); i++) {
            RelicCatalog.Scroll rowx = cat.scrolls.get(i);
            String idx = "relic.scroll." + rowx.id();
            int cxx = x + i % 5 * 39;
            int ryx = top + i / 5 * 46;
            boolean known = v.seen(rowx.id());
            boolean onx = rowx.equals(sel);
            boolean hovx = idx.equals(c.hover());
            int n = v.count(rowx.id());
            CloverUiThemes.Tones E = RelicPaint.element(rowx.element());
            StatSheetPaint.band(s, cxx, ryx, 37, 44, P, false);
            if (hovx) {
               s.rect(cxx + 1, ryx + 2, 35, 40, P.rowHover);
            }

            if (onx) {
               StatSheetPaint.rim(s, cxx, ryx, 37, 44, P, 2, P.gold, true);
            } else if (known && n > 0) {
               s.hline(cxx + 3, ryx + 44 - 2, 31, E.d());
            }

            RelicPaint.paintScrollIcon(s, cxx + 2, ryx + 3, rowx, P, !known ? "unknown" : (n > 0 ? "lit" : "dim"), 2);
            if (!known) {
               s.type("?", cxx + 37 - 8, ryx + 34, mc(P.textMute));
            } else {
               RelicPaint.inkText(
                  s,
                  L.tr("blockclover.screen.relics.count", n > 9999 ? "9999+" : n),
                  cxx + 37 - 4,
                  ryx + 34,
                  P,
                  CloverTexelSurface.Text.of("micro").colour(n > 0 ? P.hi : P.down).align(CloverTexelSurface.Align.RIGHT).tracking(1)
               );
            }

            if (rowx.id().equals(v.equippedScroll())) {
               StatSheetPaint.diamond(s, cxx + 3, ryx + 3, P, true);
            }

            regions.add(new StatSheetLayout.Region(idx, cxx, ryx, 37, 44));
         }

         int hyx = top + (cat.scrolls.size() + 5 - 1) / 5 * 46 + 6;
         List<String> hint = wrap(L.tr("blockclover.screen.relics." + (found < cat.scrolls.size() ? "scrolls_hint" : "any_element")), 180);

         for (int i = 0; i < hint.size(); i++) {
            s.type(hint.get(i), x + 6, hyx + i * 10, tx(P, P.textMute));
         }

         boolean knownx = v.seen(sel.id());
         int nx = v.count(sel.id());
         CloverUiThemes.Tones Ex = RelicPaint.element(sel.element());
         RelicPaint.paintNiche(s, dx + pad, top + 8, 52, 72, P, 2, knownx && nx > 0 ? Ex.b() : null);
         RelicPaint.paintScrollOpen(s, dx + pad + 6, top + 18, sel, P, !knownx ? "unknown" : (nx > 0 ? "lit" : "dim"), true);
         String sources = L.tr(RelicCatalog.sourceKey(sel.source()));
         if (!knownx) {
            RelicPaint.inkText(
               s, "?", dx + pad + 26.0, top + 38, P, CloverTexelSurface.Text.of("display").colour(P.textMute).align(CloverTexelSurface.Align.CENTRE)
            );
            title(s, P, L.tr("blockclover.screen.relics.unknown.scroll"), P.textDim, tx, tw, top);
            pen.para(L.tr("blockclover.screen.relics.unknown.scroll.hint"), P.textMute, 3);
            pen.headline(L.tr("blockclover.screen.relics.where"));
            pen.para(sources, P.text, 2);
         } else {
            int nyx = title(s, P, upper(RelicPaint.name(L, sel.id())), P.head, tx, tw, top);
            int cwx = RelicPaint.chip(s, RelicPaint.elementWord(L, sel.element()), tx, nyx + 2, Ex);
            s.type(RelicPaint.roleWord(L, sel), tx + cwx + 6, nyx + 2, mc(P.textDim));
            s.type(L.tr("blockclover.screen.relics.held"), tx, nyx + 20, mc(P.textMute));
            s.type(
               L.tr("blockclover.screen.relics.count", nx),
               tx + CloverTexelSurface.measure(L.tr("blockclover.screen.relics.held"), "micro", 1, 1) + 6,
               nyx + 19,
               tx(P, nx > 0 ? P.hi : P.down)
            );
            pen.para(L.tr("relic.blockclover." + sel.id() + ".does"), P.text, 3);
            pen.headline(L.tr("blockclover.screen.relics.where"));
            pen.para(sources, P.textDim, 2);
            pen.cy += 3;
            pen.para(L.tr("blockclover.screen.relics.single_use") + " " + L.tr("blockclover.screen.relics.any_element"), P.textMute, 2);
            s.type(
               L.tr("blockclover.screen.relics.slot_cooldown") + "  " + L.tr("blockclover.screen.relics.seconds", cat.rules.scrollSlotCooldownSeconds()),
               dx + pad,
               top + 198,
               mc(P.textMute)
            );
         }

         gate = RelicPageRules.equipGate(v, "scroll", sel.id());
      }

      boolean hovxx = "relic.act".equals(c.hover());
      StatSheetPaint.button(s, dx, 392, dw, 23, P, gate.off() ? "off" : (hovxx ? "primaryHover" : "primary"), L.tr(gate.label()), "micro");
      regions.add(new StatSheetLayout.Region("relic.act", dx, 392, dw, 23));
   }

   private static String cardState(RelicPagePaint.View c, String id, String section) {
      return c.page().section().equals(section) ? "selected" : (id.equals(c.hover()) ? "hover" : "idle");
   }

   private static final class Pen {
      final CloverTexelSurface s;
      final StatSheetPaint.Pal P;
      final int dx;
      final int dw;
      final int pad;
      int cy;

      Pen(CloverTexelSurface s, StatSheetPaint.Pal P, int dx, int dw, int pad, int cy) {
         this.s = s;
         this.P = P;
         this.dx = dx;
         this.dw = dw;
         this.pad = pad;
         this.cy = cy;
      }

      void para(String text, int colour, int max) {
         List<String> lines = RelicPagePaint.wrap(text, this.dw - 2 * this.pad);

         for (String line : lines.subList(0, Math.min(max, lines.size()))) {
            this.s.type(line, this.dx + this.pad, this.cy, RelicPagePaint.tx(this.P, colour));
            this.cy += 11;
         }
      }

      void headline(String label) {
         this.cy += 3;
         this.s.type(RelicPagePaint.upper(label), this.dx + this.pad, this.cy, RelicPagePaint.mc(this.P.head));
         this.cy += 10;
      }
   }

   public record View(RelicPageRules.Page page, RelicView view, @Nullable String hover, @Nullable String book, String tomeKey, String scrollKey) {
   }
}
