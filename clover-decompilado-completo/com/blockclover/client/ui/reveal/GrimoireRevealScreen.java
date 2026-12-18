package com.blockclover.client.ui.reveal;

import com.blockclover.BlockClover;
import com.blockclover.client.ceremony.ClientCeremony;
import com.blockclover.client.cutscene.ClientRevchiCutscene;
import com.blockclover.client.magic.unlock.ClientUnlocks;
import com.blockclover.client.magic.unlock.UnlockMoment;
import com.blockclover.client.quest.QuestHud;
import com.blockclover.client.ui.CloverTexelFrame;
import com.blockclover.client.ui.CloverUiTexture;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.client.ui.paint.CloverTexelSurface;
import com.blockclover.client.ui.paint.StatSheetLayout;
import com.blockclover.client.ui.roll.GrimoireRollScreen;
import com.blockclover.client.ui.roll.RaceStatusRollScreen;
import com.blockclover.client.ui.sound.StatSheetSounds;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.GrimoireUnlockRules;
import com.blockclover.magic.PageLocks;
import com.blockclover.network.GrimoireRevealPayload;
import com.mojang.blaze3d.platform.cursor.CursorTypes;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.neoforged.neoforge.client.event.ClientTickEvent.Post;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent.Pre;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

public final class GrimoireRevealScreen extends Screen {
   private static final String K = "blockclover.screen.grimoire_received.";
   private static final List<Integer> KEYS = List.of(257, 335, 32, 256);
   private static final double FRAME = 0.016666666666666666;
   private static final double MAX_STEP = 0.1;
   private static final double CHAIN_IDLE_FRAME = 0.05;
   private static final CloverUiTexture VIGNETTE = new CloverUiTexture("grimoire_reveal_vignette");
   private static final CloverUiTexture STAGE = new CloverUiTexture("grimoire_reveal_stage");
   private static final CloverUiTexture UI = new CloverUiTexture("grimoire_reveal_ui");
   private static final Deque<GrimoireRevealPayload> DUE = new ArrayDeque<>();
   @Nullable
   private static GrimoireRevealScreen open;
   private static double qaHold = -1.0;
   private final GrimoireRevealPaint.Book book;
   private final GrimoireRevealPaint.Text text;
   private final double done;
   private final double burstAt;
   private boolean sounded;
   private final Set<Integer> held = new HashSet<>();
   @Nullable
   private GrimoireRevealPaint.Layers layers;
   private int cols;
   private int rows;
   private int dirty;
   private long last = -1L;
   private double t;
   private double out = -1.0;
   private double painted = -1.0;
   private boolean hover;

   private GrimoireRevealScreen(GrimoireRevealPaint.Book book) {
      super(Component.translatable("blockclover.screen.grimoire_received.title"));
      this.book = book;
      this.text = new GrimoireRevealPaint.Text(
         say("title"),
         say("clover"),
         say("leaf.3"),
         say("leaf.4"),
         say("leaf.5"),
         say("chance"),
         say("spells"),
         say("mode"),
         say("locked"),
         say("hint.before"),
         say("hint.after"),
         say("close"),
         List.of(say("key.enter"), say("key.space"), say("key.esc")),
         say("skip"),
         say("rarity.4"),
         say("rarity.5"),
         id -> I18n.get("blockclover.screen.grimoire.rarity." + id, new Object[0]).toUpperCase(Locale.ROOT)
      );
      GrimoireRevealPaint.Plan plan = GrimoireRevealPaint.plan(book, QuestHud.reducedMotion());
      this.done = plan.done();
      this.burstAt = plan.burst();
   }

   private static String say(String key) {
      return I18n.get("blockclover.screen.grimoire_received." + key, new Object[0]);
   }

   public static void register(IEventBus modBus) {
      modBus.addListener(e -> e.register(GrimoireRevealPayload.TYPE, (p, ctx) -> {
         if (p.roll()) {
            GrimoireRollScreen.offer(p.book());
         } else {
            DUE.add(p);
         }
      }));
      GrimoireRollScreen.register();
      RaceStatusRollScreen.register();
      NeoForge.EVENT_BUS.addListener(Post.class, e -> show());
      NeoForge.EVENT_BUS.addListener(Pre.class, e -> {
         if (showing()) {
            e.setCanceled(true);
         }
      });
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, RenderHandEvent.class, e -> {
         if (showing()) {
            e.setCanceled(true);
         }
      });
      NeoForge.EVENT_BUS.addListener(LoggingOut.class, e -> {
         DUE.clear();
         open = null;
         release();
      });
   }

   public static boolean due() {
      return !DUE.isEmpty() || GrimoireRollScreen.due();
   }

   public static boolean showing() {
      return open != null && Minecraft.getInstance().gui.screen() == open;
   }

   private static void show() {
      Minecraft mc = Minecraft.getInstance();
      LocalPlayer player = mc.player;
      if (!DUE.isEmpty()
         && player != null
         && player.isAlive()
         && mc.gui.screen() == null
         && !ClientCeremony.active()
         && !ClientRevchiCutscene.active()
         && !QuestHud.talking()
         && !UnlockMoment.active()
         && !GrimoireRollScreen.due()) {
         if (open == null) {
            GrimoireRevealPaint.Book book = book(DUE.peek());
            if (book == null) {
               BlockClover.LOGGER.warn("No reveal for the grimoire {}", DUE.poll().book());
               return;
            }

            open = new GrimoireRevealScreen(book);
         }

         mc.gui.setScreen(open);
      }
   }

   @Nullable
   private static GrimoireRevealPaint.Book book(GrimoireRevealPayload p) {
      CloverGrimoires.Book owned = CloverGrimoires.book(p.book());
      if (owned == null) {
         return null;
      } else {
         PageLocks pages = p.pages();
         List<GrimoireUnlockRules.StepState> steps = ClientUnlocks.steps(pages, p.level());
         List<GrimoireRevealPaint.Move> spells = new ArrayList<>();
         boolean slotMode = owned.mode() != null && GrimoireUnlockRules.MODE_SLOT.contains(owned.id());
         if (slotMode) {
            spells.add(move(pages, owned.mode(), steps));
         }

         owned.moves().forEach(m -> spells.add(move(pages, m.id(), steps)));
         return GrimoireRevealPaint.book(p.book(), p.chance(), spells, owned.mode() != null && !slotMode ? move(pages, owned.mode(), steps) : null);
      }
   }

   private static GrimoireRevealPaint.Move move(PageLocks pages, String id, List<GrimoireUnlockRules.StepState> steps) {
      String mode = "blockclover.hud.mode." + id;
      String name = I18n.get(Language.getInstance().has(mode) ? mode : "blockclover.hud.move." + id, new Object[0]);
      boolean locked = pages.moves().contains(id);
      GrimoireUnlockRules.StepState st = locked ? GrimoireUnlockRules.of(steps, id) : null;
      List<GrimoireRevealPaint.Need> needs = st == null
         ? null
         : List.of(
            new GrimoireRevealPaint.Need(st.levelDone(), I18n.get("blockclover.hud.unlock.need.level", new Object[]{st.step().level()})),
            new GrimoireRevealPaint.Need(
               st.questDone(), st.later() ? I18n.get("blockclover.hud.unlock.need.later", new Object[0]) : ClientUnlocks.questTitle(st.step().quest())
            )
         );
      return new GrimoireRevealPaint.Move(id, name.toUpperCase(Locale.ROOT), locked, needs);
   }

   private boolean revealed() {
      return this.t >= this.done;
   }

   private void advance() {
      if (!this.revealed()) {
         this.t = this.done;
      } else {
         this.onClose();
      }
   }

   private double frameGap() {
      return this.book.element().equals("chain") && this.t >= this.done && this.out < 0.0 ? 0.05 : 0.016666666666666666;
   }

   public void added() {
      super.added();
      this.held.clear();
      long window = Minecraft.getInstance().getWindow().handle();
      KEYS.stream().filter(key -> GLFW.glfwGetKey(window, key) == 1).forEach(this.held::add);
   }

   public void onClose() {
      if (this.out < 0.0) {
         this.out = 0.0;
      }
   }

   public void removed() {
      release();
      this.layers = null;
      this.last = -1L;
   }

   private static void release() {
      VIGNETTE.retire();
      STAGE.retire();
      UI.retire();
      GrimoireRevealPaint.release();
   }

   public boolean isPauseScreen() {
      return false;
   }

   private static String receivedCue(int leaves) {
      return leaves == 5 ? "received_five_leaf" : (leaves == 4 ? "received_four_leaf" : "received");
   }

   public static double seconds() {
      return open == null ? -1.0 : open.t;
   }

   public static boolean allShown() {
      return open != null && open.revealed();
   }

   @Nullable
   public static GrimoireRevealPaint.Book shown() {
      return open == null ? null : open.book;
   }

   public static void qaHold(double seconds) {
      qaHold = seconds;
   }

   public static int[] grid() {
      return open == null ? new int[2] : new int[]{open.cols, open.rows};
   }

   public static int uiTexel(int x, int y) {
      GrimoireRevealPaint.Layers l = open == null ? null : open.layers;
      return l != null && x >= 0 && y >= 0 && x < l.ui.w && y < l.ui.h ? l.ui.data[y * l.ui.w + x] : 0;
   }

   public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
   }

   public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
      long now = Util.getNanos();
      double step = this.last < 0L ? 0.0 : Math.min(0.1, (now - this.last) / 1.0E9);
      this.last = now;
      this.t = qaHold >= 0.0 ? qaHold : this.t + step;
      if (!this.sounded && (this.t >= this.burstAt || this.out >= 0.0)) {
         this.sounded = true;
         StatSheetSounds.play(receivedCue(this.book.leaves()));
      }

      if (this.out >= 0.0) {
         this.out += step;
         if (this.out >= 0.35) {
            DUE.poll();
            open = null;
            this.minecraft.gui.setScreen(null);
            return;
         }
      }

      CloverTexelFrame f = CloverTexelFrame.menu(this.minecraft.getWindow());
      int c = Math.ceilDiv(f.width(), f.t());
      int r = Math.ceilDiv(f.height(), f.t());
      if (this.layers == null || c != this.cols || r != this.rows) {
         this.cols = c;
         this.rows = r;
         this.layers = new GrimoireRevealPaint.Layers(c, r);
         this.painted = -1.0;
      }

      boolean lost = STAGE.id() == null || UI.id() == null;
      if (lost || this.painted < 0.0 || this.t - this.painted >= this.frameGap() || this.t < this.painted) {
         this.painted = this.t;
         this.dirty = this.dirty
            | this.layers
               .update(
                  this.book,
                  StatSheetLayout.pal(),
                  this.text,
                  new GrimoireRevealPaint.Options(
                     this.t,
                     this.out,
                     BattleMode.KEY.getTranslatedKeyMessage().getString().toUpperCase(Locale.ROOT),
                     this.book.chance(),
                     this.hover,
                     QuestHud.reducedMotion()
                  )
               );
      }

      if (lost) {
         this.dirty |= 7;
      }

      this.upload(2, STAGE, this.layers.stage);
      this.upload(4, UI, this.layers.ui);
      f.push(g.pose(), 0, 0);
      if (!this.layers.full()) {
         if (VIGNETTE.id() == null) {
            this.dirty |= 1;
         }

         this.upload(1, VIGNETTE, this.layers.vignette);
         int x = this.layers.x;
         int y = this.layers.y;
         int right = x + this.layers.stage.w;
         int bottom = y + this.layers.stage.h;
         around(g, 0, 0, this.cols, y);
         around(g, 0, bottom, this.cols, this.rows - bottom);
         around(g, 0, y, x, this.layers.stage.h);
         around(g, right, y, this.cols - right, this.layers.stage.h);
      }

      STAGE.draw(g, this.layers.x, this.layers.y);
      UI.draw(g, 0, 0);
      g.pose().popMatrix();
      if (this.hover) {
         g.requestCursor(CursorTypes.POINTING_HAND);
      }
   }

   private void upload(int layer, CloverUiTexture texture, CloverTexelSurface surface) {
      if ((this.dirty & layer) != 0) {
         texture.upload(surface);
         this.dirty &= ~layer;
      }
   }

   private static void around(GuiGraphicsExtractor g, int x, int y, int w, int h) {
      if (w > 0 && h > 0) {
         VIGNETTE.draw(g, x, y, x, y, w, h, -1);
      }
   }

   private boolean onButton(double mouseX, double mouseY) {
      if (this.revealed() && !(this.out >= 0.0) && this.cols != 0) {
         CloverTexelFrame f = CloverTexelFrame.menu(this.minecraft.getWindow());
         int x = f.mouseTexel(mouseX, 0);
         int y = f.mouseTexel(mouseY, 0);
         int[] b = GrimoireRevealPaint.layout(this.cols, this.rows, this.book).button();
         return x >= b[0] && y >= b[1] && x < b[0] + b[2] && y < b[1] + b[3];
      } else {
         return false;
      }
   }

   public void mouseMoved(double mouseX, double mouseY) {
      boolean next = this.onButton(mouseX, mouseY);
      if (next && !this.hover) {
         StatSheetSounds.hover(null, "continue");
      }

      this.hover = next;
   }

   public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
      if (event.button() == 0 && !doubleClick && !(this.out >= 0.0)) {
         if (!this.revealed() || this.onButton(event.x(), event.y())) {
            this.advance();
         }

         return true;
      } else {
         return true;
      }
   }

   public boolean keyPressed(KeyEvent event) {
      int key = event.key();
      if (!KEYS.contains(key)) {
         return false;
      } else if (this.held.add(key) && !(this.out >= 0.0)) {
         if (key == 256) {
            this.onClose();
         } else {
            this.advance();
         }

         return true;
      } else {
         return true;
      }
   }

   public boolean keyReleased(KeyEvent event) {
      this.held.remove(event.key());
      return super.keyReleased(event);
   }
}
