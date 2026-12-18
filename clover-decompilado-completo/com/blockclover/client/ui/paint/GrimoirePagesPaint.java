package com.blockclover.client.ui.paint;

import com.blockclover.client.magic.unlock.ClientUnlocks;
import com.blockclover.client.ui.battle.MoveBarPaint;
import com.blockclover.client.ui.battle.UnlockBarPaint;
import com.blockclover.magic.GrimoireUnlockRules;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

public final class GrimoirePagesPaint {
   private static final CloverTexelSurface.Text TEXT = CloverTexelSurface.Text.of("text");
   private static final CloverTexelSurface.Text MICRO = CloverTexelSurface.Text.of("micro").tracking(1);
   private static final int NEED_GAP = 12;
   private static final int EFFECT_STEP = 14;

   private GrimoirePagesPaint() {
   }

   public static GrimoirePagesPaint.Pages pages(
      String book,
      @Nullable String mode,
      List<GrimoireUnlockRules.StepState> steps,
      Collection<String> fresh,
      List<String> keys,
      String modeKey,
      Function<String, String> name,
      Function<String, String> desc,
      Function<GrimoireUnlockRules.StepState, List<ClientUnlocks.Need>> needs
   ) {
      return pages(book, mode, steps, fresh, keys, modeKey, name, desc, needs, id -> List.of());
   }

   public static GrimoirePagesPaint.Pages pages(
      String book,
      @Nullable String mode,
      List<GrimoireUnlockRules.StepState> steps,
      Collection<String> fresh,
      List<String> keys,
      String modeKey,
      Function<String, String> name,
      Function<String, String> desc,
      Function<GrimoireUnlockRules.StepState, List<ClientUnlocks.Need>> needs,
      Function<String, List<GrimoirePagesPaint.Effect>> effects
   ) {
      List<String> ids = steps.stream().map(GrimoireUnlockRules.StepState::move).toList();
      boolean onPath = mode != null && ids.contains(mode);
      List<String> slots = onPath && GrimoireUnlockRules.MODE_SLOT.contains(book) ? ids : ids.stream().filter(idx -> !idx.equals(mode)).toList();
      GrimoireUnlockRules.StepState next = GrimoireUnlockRules.nextStep(steps);
      List<GrimoirePagesPaint.Row> rows = new ArrayList<>(steps.size());
      int written = 0;

      for (GrimoireUnlockRules.StepState st : steps) {
         String id = st.move();
         int i = slots.indexOf(id);
         String key = i >= 0 ? keys.get(i) : (onPath && id.equals(mode) ? modeKey : null);
         rows.add(
            new GrimoirePagesPaint.Row(
               id,
               name.apply(id),
               desc.apply(id),
               key,
               id.equals(mode),
               st.open(),
               st == next,
               fresh.contains(id),
               st.open() ? List.of() : needs.apply(st),
               effects.apply(id)
            )
         );
         written += st.open() ? 1 : 0;
      }

      return new GrimoirePagesPaint.Pages(book, written, steps.size(), List.copyOf(rows));
   }

   public static int pagesRow(int n, int h) {
      return Math.min(42, Math.floorDiv(h, n));
   }

   public static void paint(CloverTexelSurface s, int x, int y, int w, int h, StatSheetPaint.Pal P, GrimoirePagesPaint.Words text, GrimoirePagesPaint.Pages m) {
      paint(s, x, y, w, h, P, text, m, null);
   }

   public static void paint(
      CloverTexelSurface s,
      int x,
      int y,
      int w,
      int h,
      StatSheetPaint.Pal P,
      GrimoirePagesPaint.Words text,
      GrimoirePagesPaint.Pages m,
      @Nullable GrimoirePagesPaint.Spots spots
   ) {
      CloverUiThemes.Palette Q = CloverUiThemes.grimoire();
      MoveBarPaint.Look look = MoveBarPaint.look(m.book());
      int n = m.rows().size();
      int rh = pagesRow(n, h);
      int pad = (rh - 37 >> 1) - 1;
      CloverUiThemes.Tones D = P.goldDim;
      CloverUiThemes.Tones lockTones = StatSheetPaint.tones(D.d(), D.b(), D.l(), D.l());

      for (int i = 0; i < n; i++) {
         GrimoirePagesPaint.Row r = m.rows().get(i);
         int ry = y + i * rh;
         int tx = x + 56;
         int cy = ry + pad;
         if (i % 2 == 0) {
            s.tint(x + 2, ry, w - 4, rh - 1, P.band, 0.35);
         }

         if (r.next()) {
            StatSheetPaint.rim(s, x + 2, ry, w - 4, rh - 1, P, 2, P.gold, true);
         }

         if (look != null) {
            miniSlot(s, x + 8, cy + 6, r.id(), look, P, !r.open());
         }

         if (r.key() != null) {
            StatSheetPaint.keycap(s, x + 35, cy + 13, r.key(), P, r.open() ? P.keycap : P.button.b(), r.open() ? P.keyInk : P.textMute);
         }

         if (r.fresh()) {
            UnlockBarPaint.newMark(s, x + 4, cy + 1, Q, text.fresh());
         }

         int nw = s.type(r.name(), tx, cy + 4, TEXT.colour(r.open() ? P.hi : P.text).shadow(P.ink));
         if (r.mode()) {
            s.type(text.modeWord(), tx + nw + 8, cy + 5, MICRO.colour(P.textMute));
         }

         String word = r.open() ? text.written() : (r.next() ? text.nextUp() : text.locked());
         int ww = CloverTexelSurface.measure(word, TEXT);
         int wx = x + w - 12 - ww;
         if (r.next()) {
            s.rect(wx - 5, cy + 1, ww + 10, 13, P.ink);
            s.rect(wx - 4, cy + 2, ww + 8, 11, P.gold.l());
            s.type(word, wx, cy + 4, TEXT.colour(P.ink));
         } else {
            s.type(word, wx, cy + 4, TEXT.colour(r.open() ? P.up : P.textMute).shadow(P.ink));
            if (r.open()) {
               UnlockBarPaint.checkbox(s, wx - 12, cy + 3, true, Q);
            } else {
               StatSheetPaint.iconAt(s, "lock", wx - 12, cy + 2, lockTones, P, true);
            }
         }

         int ex = (r.next() ? wx - 5 : wx - 12) - 6 - (r.effects().size() * 14 - 1);

         for (int k = 0; k < r.effects().size(); k++) {
            GrimoirePagesPaint.Effect e = r.effects().get(k);
            CloverStatusIcons.paint(s, e.atlas(), e.row(), ex, cy + 1);
            if (spots != null) {
               spots.spot("effect." + i + "." + k, ex, cy + 1, 13, 16);
            }

            ex += 14;
         }

         s.type(r.desc(), tx, cy + (r.open() ? 18 : 14), TEXT.colour(r.open() ? P.textDim : P.textMute).shadow(P.ink).maxWidth(w - 64));
         if (!r.open()) {
            int nx = tx;

            for (ClientUnlocks.Need need : r.needs()) {
               nx += UnlockBarPaint.needRow(s, nx, cy + 24, need, Q) + 12;
            }
         }
      }

      if (n * rh + 12 <= h) {
         s.type(text.footer(), x + 6, y + n * rh + 4, TEXT.colour(P.textMute).shadow(P.ink));
      }
   }

   private static void miniSlot(CloverTexelSurface s, int x, int y, String id, MoveBarPaint.Look book, StatSheetPaint.Pal P, boolean locked) {
      CloverUiThemes.Tones G = P.gold;
      CloverUiThemes.Tones D = P.goldDim;
      GrimoirePanelPieces.pageSlot(
         s, x, y, P, locked ? StatSheetPaint.tones(D.d(), D.d(), D.b()) : StatSheetPaint.tones(G.d(), G.b(), G.l()), book.tones(), id, book.element(), locked
      );
   }

   public record Effect(String mark, String atlas, int row, String name, String line) {
   }

   public record Pages(String book, int written, int of, List<GrimoirePagesPaint.Row> rows) {
   }

   public record Row(
      String id,
      String name,
      String desc,
      @Nullable String key,
      boolean mode,
      boolean open,
      boolean next,
      boolean fresh,
      List<ClientUnlocks.Need> needs,
      List<GrimoirePagesPaint.Effect> effects
   ) {
      public Row(
         String id, String name, String desc, @Nullable String key, boolean mode, boolean open, boolean next, boolean fresh, List<ClientUnlocks.Need> needs
      ) {
         this(id, name, desc, key, mode, open, next, fresh, needs, List.of());
      }
   }

   public interface Spots {
      void spot(String var1, int var2, int var3, int var4, int var5);
   }

   public record Words(String written, String nextUp, String locked, String modeWord, String fresh, String footer) {
   }
}
