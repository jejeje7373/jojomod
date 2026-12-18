package com.blockclover.client.ui.raceroll;

import com.blockclover.client.ui.CloverTexelFrame;
import com.blockclover.client.ui.CloverUiTexture;
import com.blockclover.client.ui.customize.CustomizeScreen;
import com.blockclover.client.ui.paint.CloverTexelSurface;
import com.blockclover.client.ui.sound.CreationSoundRules;
import com.blockclover.client.ui.sound.StatSheetSounds;
import com.blockclover.network.RaceRollActionPayload;
import com.blockclover.network.RaceRollStatePayload;
import com.blockclover.stats.CloverStats;
import com.mojang.blaze3d.platform.Window;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.util.Util;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.neoforged.neoforge.client.event.ClientTickEvent.Post;
import net.neoforged.neoforge.client.event.RenderFrameEvent.Pre;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

public final class RaceRollScreen extends Screen {
   private static final String K = "blockclover.screen.race_roll.";
   private static final double ANSWER_SECONDS = 3.0;
   private static final int DIM = -1475803387;
   private static final Map<String, CloverUiTexture> TEXTURES = new HashMap<>();
   @Nullable
   private static Screen open;
   private static int stage = 3;
   private final RaceRollView view = new RaceRollView(CloverStats.table(), RaceRollScreen::lang);
   private final CreationSoundRules.Gate soundGate = new CreationSoundRules.Gate();
   private final long opened = Util.getNanos();
   private final Map<String, CloverTexelSurface> uploaded = new HashMap<>();
   private double sentAt = Double.NaN;
   private boolean entering;

   private RaceRollScreen() {
      super(Component.translatable("blockclover.screen.race_roll.title"));
   }

   private static String lang(String key, Object... args) {
      return Component.translatable(key, args).getString();
   }

   public static void register(IEventBus modBus) {
      modBus.addListener(e -> e.register(RaceRollStatePayload.TYPE, (p, ctx) -> receive(p)));
      NeoForge.EVENT_BUS.addListener(Post.class, e -> reopen());
      NeoForge.EVENT_BUS.addListener(PlaySoundEvent.class, e -> RaceRollSounds.engine = e.getEngine());
      NeoForge.EVENT_BUS.addListener(Pre.class, e -> RaceRollSounds.fade());
      NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.RenderGuiLayerEvent.Pre.class, e -> {
         if (open != null && Minecraft.getInstance().gui.screen() == open) {
            e.setCanceled(true);
         }
      });
      NeoForge.EVENT_BUS.addListener(RenderHandEvent.class, e -> {
         if (open != null) {
            e.setCanceled(true);
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> {
         LocalPlayer viewer = Minecraft.getInstance().player;
         if (open != null && viewer != null && viewer.getId() == ((AvatarRenderState)e.getRenderState()).id) {
            e.setCanceled(true);
            ((AvatarRenderState)e.getRenderState()).shadowPieces.clear();
         }
      });
      NeoForge.EVENT_BUS.addListener(LoggingOut.class, e -> {
         stage = 3;
         RaceRollSounds.stop(false);
         open = null;
         RaceRollSounds.forget();
         disposeTextures();
      });
   }

   private static void receive(RaceRollStatePayload p) {
      Minecraft mc = Minecraft.getInstance();
      stage = p.stage();
      if (stage >= 3) {
         if (open != null && mc.gui.screen() == open) {
            mc.gui.setScreen(null);
         }

         open = null;
         RaceRollSounds.forget();
         disposeTextures();
      } else {
         boolean customize = stage == -1;
         Screen was = open;
         if (customize && !(open instanceof CustomizeScreen)) {
            open = CustomizeScreen.start();
         } else if (!customize && !(open instanceof RaceRollScreen)) {
            open = new RaceRollScreen();
         }

         if (open instanceof RaceRollScreen roll) {
            if (was instanceof CustomizeScreen creation && mc.gui.screen() == was && creation.view().waiting()) {
               roll.emitCue(CreationSoundRules.Cue.CONFIRM);
            }

            roll.answer(p);
         }

         if (was != null && was != open && mc.gui.screen() == was) {
            mc.gui.setScreen(open);
         }

         reopen();
      }
   }

   private static void reopen() {
      Minecraft mc = Minecraft.getInstance();
      if (open != null && stage < 3 && mc.player != null && mc.gui.screen() == null) {
         mc.gui.setScreen(open);
      }
   }

   public RaceRollView view() {
      return this.view;
   }

   private static void send(int action) {
      ClientPacketDistributor.sendToServer(new RaceRollActionPayload((byte)action), new CustomPacketPayload[0]);
   }

   private void answer(RaceRollStatePayload p) {
      String race = p.race().isEmpty() ? null : p.race();
      String cls = p.cls().isEmpty() ? null : p.cls();
      this.view.t = this.time();
      if (this.view.waiting()) {
         boolean classRoll = this.view.roll.wheel.race != null;
         boolean landed = classRoll ? p.stage() >= 2 && cls != null : p.stage() >= 1 && race != null;
         if (landed) {
            this.view.answer(race, cls);
         } else {
            this.view.cancelRoll(lang("blockclover.screen.race_roll.no_answer"));
         }

         this.sentAt = Double.NaN;
      } else {
         if (this.entering) {
            this.entering = false;
            this.sentAt = Double.NaN;
         }

         if (!this.view.phase.equals("rolling")) {
            this.view.sync(race, p.stage() >= 2 ? cls : null);
         }
      }
   }

   private double time() {
      return (Util.getNanos() - this.opened) / 1.0E9;
   }

   private void emitCue(@Nullable CreationSoundRules.Cue cue) {
      StatSheetSounds.play(this.soundGate.trigger(cue, Util.getMillis(), ThreadLocalRandom.current().nextDouble()));
   }

   private void roll() {
      if (!this.entering) {
         this.view.t = this.time();
         String r = this.view.startRoll();
         if (!"".equals(r)) {
            this.sentAt = this.view.t;
            RaceRollSounds.start();
            send(r == null ? 0 : 1);
         }
      }
   }

   private void enter() {
      if (this.view.stepNow() == 3 && !this.entering && this.view.phase.equals("result")) {
         this.entering = true;
         this.sentAt = this.view.t;
         this.view.notice = null;
         this.view.markDirty();
         RaceRollSounds.enter();
         send(2);
      }
   }

   public void removed() {
      RaceRollSounds.stop(stage >= 3);
   }

   public static int[] ticks() {
      return RaceRollSounds.ticks();
   }

   public void tick() {
      double t = this.time();
      if (!Double.isNaN(this.sentAt) && !(t - this.sentAt < 3.0)) {
         this.view.t = t;
         if (this.view.waiting()) {
            this.view.cancelRoll(lang("blockclover.screen.race_roll.no_answer"));
         } else if (this.entering) {
            this.entering = false;
            RaceRollSounds.stopSwell();
            this.view.notice = lang("blockclover.screen.race_roll.no_answer");
            this.view.markDirty();
         }

         this.sentAt = Double.NaN;
      }
   }

   protected void init() {
      Window window = this.minecraft.getWindow();
      if (this.view.resize(window.getWidth(), window.getHeight())) {
         disposeTextures();
         this.uploaded.clear();
      }

      this.view.refresh();
   }

   public boolean isPauseScreen() {
      return false;
   }

   public boolean shouldCloseOnEsc() {
      return false;
   }

   private CloverTexelFrame frameOf() {
      return CloverTexelFrame.menu(this.minecraft.getWindow());
   }

   public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
      g.fill(0, 0, this.width, this.height, -1475803387);
   }

   public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
      Window window = this.minecraft.getWindow();
      if (this.view.resize(window.getWidth(), window.getHeight())) {
         disposeTextures();
         this.uploaded.clear();
      }

      this.view.t = this.time();
      RaceRollSounds.frame(this.view);
      this.view.advance();
      this.view.refresh();
      this.view.warmOne();
      CloverTexelFrame f = this.frameOf();
      double a = this.view.rollerAlpha();
      List<RaceRollView.Op> ops = this.view.frame();
      f.push(g.pose(), f.centreX(this.view.sheetW()), f.centreY(this.view.sheetH()));
      this.draw(g, ops, "sheet", 1.0 - a);
      g.pose().popMatrix();
      if (a > 0.004) {
         f.push(g.pose(), 0, 0);
         this.draw(g, ops, "roller", a);
         g.pose().popMatrix();
      }
   }

   private void draw(GuiGraphicsExtractor g, List<RaceRollView.Op> ops, String target, double fade) {
      int[] pg = this.view.pageRect();

      for (RaceRollView.Op op : ops) {
         if (op.target().equals(target)) {
            int alpha = (int)Math.round(Math.max(0.0, Math.min(1.0, op.alpha() * fade)) * 255.0);
            if (alpha > 0) {
               if (op.key().equals("fill")) {
                  g.fill(op.x(), op.y(), op.x() + op.w(), op.y() + op.h(), alpha << 24 | op.colour() & 16777215);
               } else {
                  CloverUiTexture tex = this.texture(op.key());
                  int tint = alpha << 24 | 16777215;
                  if (op.key().equals("page")) {
                     tex.draw(g, pg[0], pg[1], pg[0], pg[1], pg[2], pg[3], tint);
                  } else {
                     tex.draw(g, op.x(), op.y(), 0, 0, op.w(), op.h(), tint);
                  }
               }
            }
         }
      }
   }

   private CloverUiTexture texture(String key) {
      CloverUiTexture tex = TEXTURES.computeIfAbsent(key, k -> new CloverUiTexture("race_roll/" + k));
      CloverTexelSurface s = this.view.surface(key);
      if (this.uploaded.get(key) != s || tex.id() == null) {
         tex.upload(s);
         this.uploaded.put(key, s);
      }

      return tex;
   }

   private static void disposeTextures() {
      TEXTURES.values().forEach(CloverUiTexture::dispose);
      TEXTURES.clear();
      if (open instanceof RaceRollScreen roll) {
         roll.uploaded.clear();
      }
   }

   private boolean busy() {
      return this.view.phase.equals("rolling") || this.entering;
   }

   private void click(@Nullable String id) {
      if (id != null && !this.busy()) {
         if (id.equals("roll")) {
            this.roll();
         } else if (id.equals("enter")) {
            this.enter();
         } else if (this.view.setTab(id.substring(id.indexOf(46) + 1))) {
            this.emitCue(CreationSoundRules.Cue.PICK);
         }
      }
   }

   @Nullable
   private String hitAt(double mouseX, double mouseY) {
      CloverTexelFrame f = this.frameOf();
      int x = f.mouseTexel(mouseX, f.centreX(this.view.sheetW()));
      int y = f.mouseTexel(mouseY, f.centreY(this.view.sheetH()));
      return x >= 0 && y >= 0 && x < this.view.sheetW() && y < this.view.sheetH() && !this.busy() ? this.view.hit(x, y) : null;
   }

   public void mouseMoved(double mouseX, double mouseY) {
      this.view.setHover(this.hitAt(mouseX, mouseY));
   }

   public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
      if (event.button() == 0) {
         this.click(this.hitAt(event.x(), event.y()));
      }

      return true;
   }

   public boolean keyPressed(KeyEvent event) {
      if (event.isEscape()) {
         this.minecraft.gui.setScreen(new PauseScreen(true));
         return true;
      } else if (this.busy()) {
         return true;
      } else {
         int key = event.key();
         List<String> ids = this.view.tabList();
         if (key == 257 || key == 335 || key == 32) {
            if (this.view.stepNow() == 3) {
               this.enter();
            } else {
               this.roll();
            }
         } else if (key == 258) {
            this.view.cycleTab(event.hasShiftDown() ? -1 : 1);
         } else if (key == 262 || key == 68) {
            this.view.cycleTab(1);
         } else if (key != 263 && key != 65) {
            if (key < 49 || key >= 49 + ids.size()) {
               return false;
            }

            if (this.view.setTab(ids.get(key - 49))) {
               this.emitCue(CreationSoundRules.Cue.PICK);
            }
         } else {
            this.view.cycleTab(-1);
         }

         return true;
      }
   }
}
