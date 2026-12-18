package com.blockclover.client.ui.roll;

import com.blockclover.BlockClover;
import com.blockclover.client.ceremony.ClientCeremony;
import com.blockclover.client.cutscene.ClientRevchiCutscene;
import com.blockclover.client.magic.unlock.UnlockMoment;
import com.blockclover.client.quest.QuestHud;
import com.blockclover.client.ui.CloverTexelFrame;
import com.blockclover.client.ui.CloverUiTexture;
import com.blockclover.client.ui.ManaPurchase;
import com.blockclover.client.ui.paint.CloverTexelSurface;
import com.blockclover.client.ui.paint.GrimoireBagData;
import com.blockclover.client.ui.paint.StatSheetLayout;
import com.blockclover.client.ui.reveal.GrimoireRevealPaint;
import com.blockclover.client.ui.sound.StatSheetSounds;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.GrimoireUnlockRules;
import com.blockclover.network.NewBookMomentPayload;
import com.blockclover.network.RerollActionPayload;
import com.blockclover.registry.CloverSounds;
import com.blockclover.rerolls.CloverRerolls;
import com.blockclover.rerolls.RerollRules;
import com.blockclover.rerolls.RerollState;
import com.mojang.blaze3d.platform.cursor.CursorTypes;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance.Attenuation;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Util;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.neoforged.neoforge.client.event.ClientTickEvent.Post;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent.Pre;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

public final class GrimoireRollScreen extends Screen {
   private static final String K = "blockclover.screen.grimoire_roll.";
   private static final List<Integer> KEYS = List.of(257, 335, 32, 256, 49, 50, 51, 52, 53, 54, 263, 262, 82);
   private static final double ANSWER_WAIT = 3.0;
   public static final double CONFIRM_HOLD = 0.6;
   private static final double FRAME = 0.016666666666666666;
   private static final double MAX_STEP = 0.1;
   private static final float[] LEAF_PITCH = new float[]{1.0F, 1.12F, 1.26F, 1.42F};
   private static final CloverUiTexture WINDOW = new CloverUiTexture("grimoire_roll");
   @Nullable
   private static String due;
   private static boolean fresh;
   @Nullable
   private static GrimoireRollScreen open;
   private static String refusal = "";
   @Nullable
   private static String dupBook;
   private static int dupHeld;
   private static final Set<GrimoireRollRules.Phase> SEEN = EnumSet.noneOf(GrimoireRollRules.Phase.class);
   private static final List<double[]> ORBIT_FRAMES = new ArrayList<>();
   private static final List<RerollRules.Action> SENT = new ArrayList<>();
   private static boolean hold;
   private final GrimoireRollPaint.Catalog cat;
   private GrimoireRollRules.Plan plan;
   private final Set<Integer> held = new HashSet<>();
   @Nullable
   private CloverTexelSurface surface;
   private List<GrimoireRollPaint.Region> regions = List.of();
   private final ManaPurchase purchase = new ManaPurchase(this);
   private double receiptUntil = -1.0;
   @Nullable
   private String hover;
   @Nullable
   private GrimoireRollScreen.Bed bed;
   private boolean bedWanted;
   private String note;
   private long last = -1L;
   private double rt;
   private double t;
   private double heard;
   private double painted = -1.0;
   @Nullable
   private GrimoireRollPaint.Result result;
   private boolean answered;
   private double asked = -1.0;
   @Nullable
   private String accepting;
   @Nullable
   private String accepted;
   private int duplicate = -2;
   @Nullable
   private RerollRules.Action asking;
   private String askedLost = "";
   private double askedAt;
   private int picking = -1;
   private double holdFrom = -1.0;
   private boolean mouseHold;
   @Nullable
   private static String lastClosed;

   private GrimoireRollScreen(GrimoireRollPaint.Catalog cat, GrimoireRollPaint.Book book, boolean ceremony) {
      super(Component.translatable("blockclover.screen.grimoire_roll.title"));
      this.cat = cat;
      this.begin(book, ceremony);
   }

   private void begin(GrimoireRollPaint.Book book, boolean ceremony) {
      boolean[] rare = new boolean[this.cat.ring().size()];

      for (int i = 0; i < rare.length; i++) {
         rare[i] = this.cat.ring().get(i).leaves() >= 4 || this.cat.ring().get(i).rareTier();
      }

      this.plan = GrimoireRollRules.plan(book.id(), book.leaves(), this.cat.ring().indexOf(book), rare, 0.0);
      this.rt = ceremony ? 0.0 : this.plan.decisionAt() + 0.35;
      this.heard = ceremony ? -0.01 : this.rt;
      this.bedWanted = ceremony;
      this.note = refusal;
      refusal = "";
      this.result = null;
      this.asked = -1.0;
      this.duplicate = book.id().equals(dupBook) ? dupHeld : -2;
      dupBook = null;
      this.asking = null;
      this.picking = -1;
      this.holdFrom = -1.0;
      this.hover = null;
      this.regions = List.of();
      this.painted = -1.0;
      if (ceremony) {
         SEEN.clear();
         ORBIT_FRAMES.clear();
      }
   }

   public static void register() {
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
         due = null;
         fresh = false;
         open = null;
         refusal = "";
         dupBook = null;
         release();
      });
   }

   public static void offer(String book) {
      if (due == null) {
         due = book;
         fresh = false;
      }
   }

   public static boolean rolled() {
      fresh = due != null && open == null && !QuestHud.reducedMotion();
      return fresh;
   }

   public static boolean duplicate(int held) {
      dupBook = due;
      dupHeld = Math.clamp((long)held, -1, 5);
      return rolled();
   }

   public static void qaForget() {
      due = null;
      open = null;
   }

   public static void refused(String line) {
      refusal = line;
   }

   public static boolean answered(@Nullable RerollRules.Action action, String answer, String reason, int held) {
      GrimoireRollScreen s = open;
      if (s != null && action == RerollRules.Action.BUY) {
         String receipt = s.purchase.answer(answer);
         if (receipt != null) {
            s.note = receipt;
            s.receiptUntil = s.t + 3.0;
            s.hover = null;
            s.painted = -1.0;
         }

         return true;
      } else if (s != null && s.result != null && action != null) {
         boolean ok = answer.equals("ok");
         switch (action) {
            case ACCEPT:
            case STORE:
            case DENY:
               s.answered = true;
               if (ok && action == RerollRules.Action.ACCEPT) {
                  s.accepted = s.accepting;
               } else if (!ok && action != RerollRules.Action.DENY && due != null && s.cat.find(due) != null) {
                  refusal = reason;
                  s.begin(s.cat.find(due), false);
               } else if (!ok) {
                  s.note = reason;
               }
               break;
            case ROLL_GRIMOIRE:
               s.asked = -1.0;
               GrimoireRollPaint.Book book = due == null ? null : s.cat.find(due);
               boolean dup = answer.equals("duplicate");
               if ((ok || dup || answer.equals("pending")) && book != null) {
                  if (dup) {
                     duplicate(held);
                  }

                  s.begin(book, (ok || dup) && !QuestHud.reducedMotion());
               } else {
                  s.note = reason;
                  StatSheetSounds.play("refused");
               }
               break;
            default:
               return false;
         }

         return true;
      } else {
         return false;
      }
   }

   public static boolean due() {
      return due != null;
   }

   public static boolean showing() {
      return open != null && Minecraft.getInstance().gui.screen() == open;
   }

   private static void show() {
      Minecraft mc = Minecraft.getInstance();
      LocalPlayer player = mc.player;
      boolean plate = open != null && open.result != null;
      if ((due != null || plate)
         && player != null
         && player.isAlive()
         && mc.gui.screen() == null
         && !ClientCeremony.active()
         && !ClientRevchiCutscene.active()
         && !QuestHud.talking()
         && !UnlockMoment.active()) {
         if (open == null) {
            GrimoireRollPaint.Catalog cat = GrimoireRollPaint.catalog(new GrimoireRollScreen.GameNames());
            GrimoireRollPaint.Book book = cat.find(due);
            if (book == null) {
               BlockClover.LOGGER
                  .error(
                     "The rolled grimoire {} is not on this client's roll ring (ui/grimoire_roll.json): no altar can be shown and the roll stays pending on the server. Match the client's mod version to the server's, or clear it with /clover rerolls reset.",
                     due
                  );
               due = null;
               return;
            }

            open = new GrimoireRollScreen(cat, book, fresh);
            fresh = false;
         }

         mc.gui.setScreen(open);
      }
   }

   private boolean atAltar() {
      return this.rt >= this.plan.decisionAt() && this.result == null;
   }

   @Nullable
   public static String resultShown() {
      return showing() && open.result != null ? open.result.kind() : null;
   }

   public static boolean resultReady() {
      return showing() && open.result != null && open.ready();
   }

   public static List<RerollRules.Action> sent() {
      List<RerollRules.Action> out = List.copyOf(SENT);
      SENT.clear();
      return out;
   }

   public static boolean deciding() {
      return showing() && open.atAltar();
   }

   private static RerollState bag() {
      LocalPlayer player = Minecraft.getInstance().player;
      return player == null ? RerollState.NONE : CloverRerolls.of(player);
   }

   private static String storedAt(int slot) {
      List<String> stored = bag().stored();
      return slot >= 0 && slot < stored.size() ? stored.get(slot) : "";
   }

   @Nullable
   private String askKind() {
      return this.asking == null ? null : (this.asking == RerollRules.Action.STORE ? "overwrite" : this.asking.name().toLowerCase(Locale.ROOT));
   }

   private GrimoireRollPaint.Altar altar() {
      LocalPlayer player = Minecraft.getInstance().player;
      RerollState s = bag();
      CloverGrimoires.Book current = player == null ? null : CloverPlayerGrimoire.owned(player);
      List<GrimoireRollPaint.Book> stored = new ArrayList<>();
      s.stored().forEach(id -> stored.add(id.isEmpty() ? null : this.cat.find(id)));
      return new GrimoireRollPaint.Altar(
         current == null ? null : this.cat.find(current.id()),
         s.bag(),
         RerollRules.used(s.stored()),
         s.slots(),
         stored,
         s.bag() ? "store" : "buy_bag",
         s.bag() ? RerollRules.freeSlot(s.stored()) : -1,
         6,
         s.grimoire(),
         I18n.get("blockclover.screen.grimoire_received.chance_roll", new Object[0]),
         this.note,
         this.result,
         this.asking == null
            ? null
            : new GrimoireRollPaint.Confirm(
               this.askKind(), this.askedAt, this.holdFrom < 0.0 ? 0.0 : Math.min(1.0, (this.t - this.holdFrom) / 0.6), this.picking
            ),
         this.picking < 0 ? null : new GrimoireRollPaint.Picker(this.picking)
      );
   }

   private void follow() {
      if (this.picking >= 0 && !bag().bag()) {
         this.picking = -1;
         this.asking = null;
         this.holdFrom = -1.0;
      } else if (this.asking == RerollRules.Action.STORE && (storedAt(this.picking).isEmpty() || this.cat.find(storedAt(this.picking)) == null)) {
         this.asking = null;
         this.holdFrom = -1.0;
      }
   }

   private void settle() {
      if (this.duplicate != -2 && this.result == null && this.rt >= this.plan.decisionAt()) {
         this.result = new GrimoireRollPaint.Result("duplicate", this.duplicate, this.plan.decisionAt());
         this.answered = true;
         this.hover = null;
         due = null;
      }
   }

   public static int duplicateHeld() {
      return open == null ? -2 : open.duplicate;
   }

   @Nullable
   public static String confirming() {
      return showing() && open.result == null ? open.askKind() : null;
   }

   public static int picking() {
      return showing() && open.result == null && open.asking == null ? open.picking : -1;
   }

   @Nullable
   public static double[] regionPoint(String id) {
      if (!showing()) {
         return null;
      } else {
         CloverTexelFrame f = CloverTexelFrame.menu(Minecraft.getInstance().getWindow());
         double k = (double)f.t() / f.guiScale();
         return open.regions
            .stream()
            .filter(r -> r.id().equals(id))
            .findFirst()
            .map(r -> new double[]{(r.x() + r.w() / 2.0) * k, (r.y() + r.h() / 2.0) * k})
            .orElse(null);
      }
   }

   public static double confirmSeconds() {
      return confirming() == null ? -1.0 : open.rt - open.askedAt;
   }

   private void ask(RerollRules.Action action) {
      this.asking = action;
      this.askedLost = action == RerollRules.Action.STORE ? storedAt(this.picking) : "";
      this.askedAt = this.rt;
      this.holdFrom = -1.0;
      this.note = "";
      this.hover = null;
      StatSheetSounds.play("page");
   }

   private void back() {
      if (this.asking == null) {
         this.picking = -1;
      }

      this.asking = null;
      this.holdFrom = -1.0;
      this.hover = null;
      this.note = "";
      StatSheetSounds.play("click");
   }

   private void pick(int slot) {
      RerollState s = bag();
      this.picking = slot;
      if (slot >= s.slots()) {
         this.picking = s.slots();
         this.buy("slot");
      } else if (s.stored().get(slot).isEmpty()) {
         this.decide(RerollRules.Action.STORE);
      } else if (this.cat.find(s.stored().get(slot)) != null) {
         this.ask(RerollRules.Action.STORE);
      }
   }

   private void move(int by) {
      int n = bag().slots();
      if (n > 0) {
         this.picking = Math.floorMod(Math.min(this.picking, n) + by, n);
         this.note = "";
         StatSheetSounds.play("click");
      }
   }

   private void press(boolean down, boolean mouse) {
      if (this.asking != null) {
         if (down) {
            if (this.holdFrom < 0.0) {
               this.holdFrom = this.t;
               this.mouseHold = mouse;
            }
         } else if (this.holdFrom >= 0.0 && mouse == this.mouseHold) {
            this.holdFrom = -1.0;
            StatSheetSounds.play("refused");
         }
      }
   }

   private void choose(int button) {
      if (button != 1) {
         this.ask(button == 0 ? RerollRules.Action.ACCEPT : RerollRules.Action.DENY);
      } else if (bag().bag()) {
         this.picking = Math.max(0, RerollRules.freeSlot(bag().stored()));
         this.note = "";
         this.hover = null;
         StatSheetSounds.play("page");
      } else {
         this.buy("bag");
      }
   }

   private void buy(String product) {
      this.purchase.show(product);
      this.note = "";
      this.hover = null;
      this.painted = -1.0;
   }

   private void decide(RerollRules.Action action) {
      boolean store = action == RerollRules.Action.STORE;
      String lost = !store ? "" : (this.asking == RerollRules.Action.STORE ? this.askedLost : storedAt(this.picking));
      StatSheetSounds.play(action == RerollRules.Action.ACCEPT ? "equip" : (store && lost.isEmpty() ? "store" : "drop"));
      send(action, store ? this.picking : -1, lost);
      this.result = new GrimoireRollPaint.Result(action.name().toLowerCase(Locale.ROOT), store ? this.picking : -1, this.rt, lost.isEmpty() ? null : lost);
      this.asking = null;
      this.picking = -1;
      this.holdFrom = -1.0;
      this.answered = false;
      this.accepting = action == RerollRules.Action.ACCEPT ? this.plan.resultId() : null;
      this.note = "";
      this.hover = null;
      due = null;
   }

   private static void send(RerollRules.Action action) {
      send(action, -1, "");
   }

   private static void send(RerollRules.Action action, int slot, String expect) {
      SENT.add(action);
      ClientPacketDistributor.sendToServer(new RerollActionPayload(action.ordinal(), slot, expect), new CustomPacketPayload[0]);
   }

   private boolean ready() {
      return this.result != null
         && this.rt - this.result.at() >= 0.35
         && (this.answered || this.rt - this.result.at() >= 3.0)
         && (this.asked < 0.0 || this.rt - this.asked >= 3.0);
   }

   private void again() {
      if (this.ready() && this.minecraft.player != null) {
         if (CloverRerolls.of(this.minecraft.player).grimoire() <= 0) {
            this.buy("grimoire_reroll");
         } else {
            this.note = "";
            this.asked = this.rt;
            send(RerollRules.Action.ROLL_GRIMOIRE);
         }
      }
   }

   private void done() {
      if (this.ready()) {
         StatSheetSounds.play("click");
         open = null;
         this.minecraft.gui.setScreen(null);
         lastClosed = this.accepted == null ? "" : this.accepted;
         onCeremonyClosed(this.accepted);
      }
   }

   private static void onCeremonyClosed(@Nullable String acceptedBook) {
      if (acceptedBook != null) {
         ClientPacketDistributor.sendToServer(new NewBookMomentPayload(), new CustomPacketPayload[0]);
      }
   }

   @Nullable
   public static String lastClosed() {
      return lastClosed;
   }

   private void skip() {
      this.rt = this.plan.decisionAt();
      this.quiet(0.15);
   }

   @Nullable
   private static SoundEvent event(String action) {
      List<String> ids = CloverSounds.UI_ACTIONS.get(action);
      return ids == null ? null : (SoundEvent)BuiltInRegistries.SOUND_EVENT.getValue(BlockClover.id(ids.get(ThreadLocalRandom.current().nextInt(ids.size()))));
   }

   static void cue(String action, double pitch, double volume) {
      SoundEvent event = event(action);
      if (event != null) {
         Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(event, (float)pitch, (float)volume));
      }
   }

   private void quiet(double seconds) {
      this.bedWanted = false;
      this.hush(seconds);
   }

   private void hush(double seconds) {
      if (this.bed != null) {
         this.bed.fade(seconds);
         this.bed = null;
      }
   }

   private void listen() {
      if (this.bedWanted && this.bed == null) {
         SoundEvent loop = event("roll_bed");
         if (loop != null) {
            this.bed = new GrimoireRollScreen.Bed(loop);
            this.minecraft.getSoundManager().play(this.bed);
         }
      }

      ThreadLocalRandom r = ThreadLocalRandom.current();

      for (GrimoireRollRules.Cue c : GrimoireRollRules.audioCues(this.plan, this.heard, this.rt)) {
         String var4 = c.kind();
         switch (var4) {
            case "summon":
               cue("roll_summon", 1.0, 1.0);
               break;
            case "shelf_tick":
               cue("roll_tick", 1.06 + r.nextDouble() * 0.16, 0.64);
               break;
            case "tick":
               cue(c.rare() ? "roll_tick_rare" : "roll_tick", 0.94 + (1.0 - c.speed()) * 0.24 + (r.nextDouble() - 0.5) * 0.06, 0.72 + (1.0 - c.speed()) * 0.28);
               break;
            case "converge":
               cue("roll_converge", 1.0, 1.0);
               break;
            case "leaf_ignite":
               cue("roll_tick_rare", LEAF_PITCH[(c.index() - 1) % 4], 0.92);
               break;
            case "twist_4leaf":
               cue("roll_twist_4leaf", 1.0, 1.0);
               break;
            case "twist_5leaf":
               this.quiet(0.15);
               cue("roll_twist_5leaf", 1.0, 1.0);
               break;
            default:
               GrimoireRollPaint.Book book = this.cat.find(this.plan.resultId());
               this.quiet(0.5);
               cue(GrimoireRollRules.revealAction(GrimoireBagData.rarity(book.id())), 1.0, 1.0);
               cue("roll_elem_" + book.element(), 1.0, 0.78);
         }
      }

      this.heard = this.rt;
   }

   public void added() {
      super.added();
      this.held.clear();
      long window = Minecraft.getInstance().getWindow().handle();
      KEYS.stream().filter(key -> GLFW.glfwGetKey(window, key) == 1).forEach(this.held::add);
      this.holdFrom = -1.0;
   }

   public void onClose() {
   }

   public void removed() {
      this.hush(0.08);
      release();
      this.surface = null;
      this.last = -1L;
   }

   private static void release() {
      WINDOW.retire();
      GrimoireRollPaint.release();
   }

   public boolean isPauseScreen() {
      return false;
   }

   public static Set<GrimoireRollRules.Phase> seen() {
      return Set.copyOf(SEEN);
   }

   public static double seconds() {
      return open == null ? -1.0 : open.rt;
   }

   @Nullable
   public static GrimoireRollRules.Plan plan() {
      return open == null ? null : open.plan;
   }

   public static List<double[]> orbitFrames() {
      return List.copyOf(ORBIT_FRAMES);
   }

   public static void hold(boolean on) {
      hold = on;
   }

   public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
   }

   public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
      long now = Util.getNanos();
      double step = this.last < 0L ? 0.0 : Math.min(0.1, (now - this.last) / 1.0E9);
      double gap = this.last < 0L ? 0.0 : (now - this.last) / 1000000.0;
      this.last = now;
      if (!hold) {
         this.rt += step;
         this.t += step;
      }

      this.settle();
      this.follow();
      if (this.purchase.timedOut()) {
         this.note = I18n.get("blockclover.screen.stats.reroll.check_balance", new Object[0]);
         this.receiptUntil = this.t + 3.0;
      }

      if (this.receiptUntil >= 0.0 && this.t >= this.receiptUntil) {
         this.note = "";
         this.receiptUntil = -1.0;
      }

      if (this.asking != null && this.holdFrom >= 0.0 && this.t - this.holdFrom >= 0.6) {
         this.decide(this.asking);
      }

      this.listen();
      CloverTexelFrame f = CloverTexelFrame.menu(this.minecraft.getWindow());
      int cols = Math.ceilDiv(f.width(), f.t());
      int rows = Math.ceilDiv(f.height(), f.t());
      boolean lost = WINDOW.id() == null;
      if (this.surface == null || this.surface.w != cols || this.surface.h != rows) {
         this.surface = new CloverTexelSurface(cols, rows);
         lost = true;
      }

      if (lost || this.t - this.painted >= 0.016666666666666666 || hold && this.painted != this.t) {
         this.painted = this.t;
         GrimoireRollRules.Phase phase = GrimoireRollRules.phase(this.plan, this.rt);
         this.regions = GrimoireRollPaint.paint(
            this.surface,
            this.cat,
            StatSheetLayout.pal(),
            (key, args) -> I18n.get("blockclover.screen.grimoire_roll." + key, args),
            new GrimoireRollPaint.Options(this.plan, this.rt, this.t, this.altar(), this.hover)
         );
         ManaPurchase.Panel panel = this.purchase.view();
         if (panel != null) {
            this.regions = this.purchase
               .paint(this.surface, panel, this.hover, true)
               .stream()
               .map(r -> new GrimoireRollPaint.Region(r.id(), r.x(), r.y(), r.w(), r.h()))
               .toList();
         }

         WINDOW.upload(this.surface);
         SEEN.add(phase);
         if (phase == GrimoireRollRules.Phase.ORBIT) {
            ORBIT_FRAMES.add(new double[]{(Util.getNanos() - now) / 1000000.0, gap});
         }
      }

      g.fill(0, 0, this.width, this.height, -16054009);
      f.push(g.pose(), 0, 0);
      WINDOW.draw(g, 0, 0);
      g.pose().popMatrix();
      if (this.hover != null) {
         g.requestCursor(CursorTypes.POINTING_HAND);
      }
   }

   @Nullable
   private String regionAt(double mouseX, double mouseY) {
      if (this.rt < this.plan.decisionAt()) {
         return null;
      } else {
         CloverTexelFrame f = CloverTexelFrame.menu(this.minecraft.getWindow());
         int x = f.mouseTexel(mouseX, 0);
         int y = f.mouseTexel(mouseY, 0);
         return this.regions
            .stream()
            .filter(r -> x >= r.x() && y >= r.y() && x < r.x() + r.w() && y < r.y() + r.h())
            .map(GrimoireRollPaint.Region::id)
            .findFirst()
            .orElse(null);
      }
   }

   public void mouseMoved(double mouseX, double mouseY) {
      String next = this.regionAt(mouseX, mouseY);
      StatSheetSounds.hover(this.hover, next);
      this.hover = next;
      if (picking() >= 0 && this.hover != null && this.hover.startsWith("roll.slot.")) {
         this.picking = Integer.parseInt(this.hover.substring(10));
      }

      if (!"roll.confirm".equals(this.hover)) {
         this.press(false, true);
      }
   }

   public boolean mouseReleased(MouseButtonEvent event) {
      if (event.button() == 0) {
         this.press(false, true);
      }

      return true;
   }

   public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
      if (this.purchase.open()) {
         if (!doubleClick && event.button() == 0) {
            this.purchase.click(this.regionAt(event.x(), event.y()));
         }

         this.painted = -1.0;
         this.hover = null;
         return true;
      } else {
         this.settle();
         if (event.button() == 0 && (!doubleClick || this.asking != null && this.result == null)) {
            if (this.rt < this.plan.decisionAt()) {
               this.skip();
               return true;
            } else {
               String id = this.regionAt(event.x(), event.y());
               if (id == null) {
                  return true;
               } else {
                  if (this.result != null) {
                     if (id.equals("roll.done")) {
                        this.done();
                     } else if (id.equals("roll.again") || id.equals("roll.buy_rerolls")) {
                        this.again();
                     }
                  } else if (this.asking != null) {
                     if (id.equals("roll.back")) {
                        this.back();
                     } else if (id.equals("roll.confirm")) {
                        this.press(true, true);
                     }
                  } else if (this.picking >= 0) {
                     if (id.equals("roll.back")) {
                        this.back();
                     } else if (id.startsWith("roll.slot.")) {
                        this.pick(Integer.parseInt(id.substring(10)));
                     }
                  } else if (id.equals("roll.buy_slot")) {
                     if (this.altar().offerSlot()) {
                        this.buy("slot");
                     }
                  } else {
                     this.choose(id.equals("roll.accept") ? 0 : (id.equals("roll.deny") ? 2 : 1));
                  }

                  return true;
               }
            }
         } else {
            return true;
         }
      }
   }

   public boolean keyPressed(KeyEvent event) {
      int key = event.key();
      if (!KEYS.contains(key)) {
         return false;
      } else if (!this.held.add(key)) {
         return true;
      } else {
         boolean digit = key >= 49 && key <= 54;
         boolean arrow = key == 263 || key == 262;
         boolean enter = key == 257 || key == 335;
         if (this.purchase.open()) {
            this.purchase.key(key == 256, enter);
            this.hover = null;
            this.painted = -1.0;
            return true;
         } else {
            this.settle();
            if (this.result != null) {
               if (key == 256) {
                  this.done();
               } else if (key == 82 || enter && !this.result.kind().equals("duplicate")) {
                  this.again();
               }
            } else {
               if (key == 82) {
                  return true;
               }

               if (!this.atAltar()) {
                  if (!digit && !arrow) {
                     this.skip();
                  }
               } else if (this.asking != null) {
                  if (enter) {
                     this.press(true, false);
                  } else if (key == 256) {
                     this.back();
                  }
               } else if (this.picking >= 0) {
                  if (digit) {
                     this.pick(key - 49);
                  } else if (arrow) {
                     this.move(key == 263 ? -1 : 1);
                  } else if (enter) {
                     this.pick(this.picking);
                  } else if (key == 256) {
                     this.back();
                  }
               } else if (key <= 51 && digit) {
                  this.choose(key - 49);
               } else if (key == 52 && this.altar().offerSlot()) {
                  this.buy("slot");
               } else if (key == 256) {
                  this.choose(2);
               } else if (enter) {
                  this.choose(0);
               }
            }

            return true;
         }
      }
   }

   public boolean keyReleased(KeyEvent event) {
      if (event.key() == 257 || event.key() == 335) {
         this.press(false, false);
      }

      this.held.remove(event.key());
      return super.keyReleased(event);
   }

   private static final class Bed extends AbstractTickableSoundInstance {
      private float step = 0.071428575F;
      private boolean out;

      Bed(SoundEvent event) {
         super(event, SoundSource.UI, SoundInstance.createUnseededRandom());
         this.looping = true;
         this.relative = true;
         this.attenuation = Attenuation.NONE;
         this.volume = 0.001F;
      }

      void fade(double seconds) {
         this.out = true;
         this.step = (float)(this.volume / Math.max(1.0, seconds * 20.0));
      }

      public void tick() {
         this.volume = this.out ? this.volume - this.step : Math.min(0.5F, this.volume + this.step);
         if (this.out && this.volume <= 0.001F) {
            this.stop();
         }
      }
   }

   private static final class GameNames implements GrimoireRollPaint.Names {
      @Override
      public String name(String id) {
         return I18n.get("blockclover.screen.stats.edition." + id, new Object[0]);
      }

      @Override
      public String magic(String id) {
         GrimoireRevealPaint.Book look = GrimoireRevealPaint.book(id, 0.0, List.of(), null);
         return look == null ? "" : look.magic();
      }

      @Override
      public String moves(String id) {
         CloverGrimoires.Book owned = CloverGrimoires.book(id);
         if (owned == null) {
            return "";
         } else {
            List<String> ids = new ArrayList<>();
            if (owned.mode() != null && GrimoireUnlockRules.MODE_SLOT.contains(id)) {
               ids.add(owned.mode());
            }

            owned.moves().forEach(m -> ids.add(m.id()));
            return String.join(", ", ids.stream().map(m -> {
               String mode = "blockclover.hud.mode." + m;
               return sentence(I18n.get(Language.getInstance().has(mode) ? mode : "blockclover.hud.move." + m, new Object[0]));
            }).toList());
         }
      }

      private static String sentence(String name) {
         if (!name.equals(name.toUpperCase(Locale.ROOT))) {
            return name;
         } else {
            StringBuilder out = new StringBuilder(name.toLowerCase(Locale.ROOT));

            for (int i = 0; i < out.length(); i++) {
               if (i == 0 || out.charAt(i - 1) == ' ' || out.charAt(i - 1) == '-') {
                  out.setCharAt(i, Character.toUpperCase(out.charAt(i)));
               }
            }

            return out.toString();
         }
      }

      @Override
      public String rarity(String rarityId) {
         return I18n.get("blockclover.screen.grimoire.rarity." + rarityId, new Object[0]);
      }
   }
}
