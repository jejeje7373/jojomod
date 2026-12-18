package com.blockclover.client.magic.unlock;

import com.blockclover.BlockClover;
import com.blockclover.client.magic.ClientModes;
import com.blockclover.client.quest.QuestHud;
import com.blockclover.client.ui.CloverTexelFrame;
import com.blockclover.client.ui.CloverUiTexture;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.client.ui.battle.MoveBarPaint;
import com.blockclover.client.ui.battle.UnlockCaptionPaint;
import com.blockclover.client.ui.paint.CloverTexelSurface;
import com.blockclover.client.ui.paint.CloverUiThemes;
import com.blockclover.client.ui.paint.GrimoirePanelPieces;
import com.blockclover.client.ui.reveal.GrimoireRevealPaint;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.GrimoireUnlockRules;
import com.blockclover.stats.CloverStats;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.locale.Language;
import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.IEventBus;
import org.jspecify.annotations.Nullable;

public final class UnlockCaption {
   public static final Identifier LAYER = BlockClover.id("unlock_moment");
   private static final CloverUiThemes.Palette PALETTE = CloverUiThemes.grimoire();
   private static final CloverUiTexture TEXTURE = new CloverUiTexture("unlock_caption");
   @Nullable
   private static UnlockCaption.Painted painted;
   @Nullable
   private static UnlockCaptionPaint.Model model;
   private static int modelPage = -1;
   private static List<String> modelMoves = List.of();

   private UnlockCaption() {
   }

   public static void register(IEventBus modBus) {
      modBus.addListener(e -> e.registerAboveAll(LAYER, UnlockCaption::render));
   }

   @Nullable
   public static UnlockCaptionPaint.Model shown() {
      UnlockMoment.View v = UnlockMoment.current();
      return v != null && v.frame().captionPage() >= 0 ? model : null;
   }

   private static String say(String key, Object... args) {
      return I18n.get("blockclover.screen.unlock." + key, args);
   }

   private static String name(String id) {
      String mode = "blockclover.hud.mode." + id;
      return I18n.get(Language.getInstance().has(mode) ? mode : "blockclover.hud.move." + id, new Object[0]).toUpperCase(Locale.ROOT);
   }

   @Nullable
   static UnlockCaptionPaint.Model model(LocalPlayer player, String bookId, List<String> moves, int i) {
      CloverGrimoires.Book book = CloverGrimoires.book(bookId);
      MoveBarPaint.Look look = MoveBarPaint.look(bookId);
      List<GrimoireUnlockRules.StepState> steps = ClientUnlocks.steps(player, bookId);
      if (book != null && look != null && !steps.isEmpty() && i >= 0 && i < moves.size()) {
         String id = moves.get(i);
         String mode = book.mode();
         List<String> ids = steps.stream().map(GrimoireUnlockRules.StepState::move).toList();
         boolean modeSlot = mode != null && ids.contains(mode) && GrimoireUnlockRules.MODE_SLOT.contains(bookId);
         boolean isMode = id.equals(mode);
         List<String> slots = modeSlot ? ids : ids.stream().filter(m -> !m.equals(mode)).toList();
         int slot = slots.indexOf(id);
         String key = slot >= 0 && slot < 9 ? BattleMode.slotKeyName(slot) : BattleMode.keyName(ClientModes.SPIRIT_DIVE);
         boolean last = i == moves.size() - 1;
         GrimoireUnlockRules.StepState next = ClientUnlocks.next(player, bookId);
         GrimoireRevealPaint.Book reveal = GrimoireRevealPaint.book(bookId, 0.0, List.of(), null);
         int[] six = look.tones();
         CloverUiThemes.Tones glow = reveal != null ? reveal.glow() : new CloverUiThemes.Tones(six[1], six[2], six[3], six[4]);
         return new UnlockCaptionPaint.Model(
            id,
            name(id),
            key,
            List.of(
               new GrimoirePanelPieces.Part(say("press"), false),
               new GrimoirePanelPieces.Part(key, true),
               new GrimoirePanelPieces.Part(say(!isMode ? "to_cast" : (modeSlot ? "to_draw" : "to_use")), false)
            ),
            ClientUnlocks.line(id),
            moves.size() > 1 ? say("count", i + 1, moves.size()) : null,
            say(UnlockMoment.newBook() ? "title_book" : (last && next == null ? "title_last" : "title")),
            say("next"),
            say("close_key"),
            say(UnlockMoment.newBook() ? "skip" : "close"),
            look,
            glow,
            last && next != null ? new UnlockCaptionPaint.Next(name(next.move()), ClientUnlocks.needs(next, CloverStats.stats(player).level())) : null
         );
      } else {
         return null;
      }
   }

   private static void render(GuiGraphicsExtractor g, DeltaTracker delta) {
      UnlockMoment.View v = UnlockMoment.current();
      LocalPlayer player = Minecraft.getInstance().player;
      if (v != null && player != null && v.frame().captionPage() >= 0) {
         int page = v.frame().captionPage();
         if (model == null || page != modelPage || UnlockMoment.moves() != modelMoves) {
            model = model(player, v.book(), UnlockMoment.moves(), page);
            modelPage = page;
            modelMoves = UnlockMoment.moves();
         }

         UnlockCaptionPaint.Model m = model;
         if (m != null) {
            CloverTexelFrame f = QuestHud.frame();
            int ox = f.cols() - 500 >> 1;
            int oy = UnlockCaptionPaint.top(f.rows());
            double alpha = v.frame().captionAlpha();
            UnlockCaption.Painted now = new UnlockCaption.Painted(m, alpha >= 1.0 ? 4 : (int)Math.ceil(alpha * 4.0), v.frame().captionReady(), ox & 3, oy & 3);
            if (!now.equals(painted) || TEXTURE.id() == null) {
               CloverTexelSurface s = new CloverTexelSurface(500, 98);
               UnlockCaptionPaint.paint(s, PALETTE, m, alpha, now.ready(), ox, oy);
               TEXTURE.upload(s);
               painted = now;
            }

            f.push(g.pose(), ox * f.t(), oy * f.t());
            TEXTURE.draw(g, 0, 0);
            g.pose().popMatrix();
         }
      }
   }

   private record Painted(UnlockCaptionPaint.Model model, int step, boolean ready, int gx, int gy) {
   }
}
