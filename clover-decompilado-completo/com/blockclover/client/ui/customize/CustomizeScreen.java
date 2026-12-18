package com.blockclover.client.ui.customize;

import com.blockclover.appearance.AppearanceCatalog;
import com.blockclover.appearance.CharacterStyle;
import com.blockclover.appearance.CloverAppearance;
import com.blockclover.appearance.CloverAppearanceRules;
import com.blockclover.appearance.Customization;
import com.blockclover.appearance.RaceLookRules;
import com.blockclover.client.appearance.AppearanceTextures;
import com.blockclover.client.appearance.ClientAppearances;
import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.economy.ClientShop;
import com.blockclover.client.ui.CloverStatSheetScreen;
import com.blockclover.client.ui.CloverTexelFrame;
import com.blockclover.client.ui.CloverUiTexture;
import com.blockclover.client.ui.StoreLink;
import com.blockclover.client.ui.paint.CloverTexelSurface;
import com.blockclover.client.ui.paint.StatSheetLayout;
import com.blockclover.client.ui.sound.CreationSoundRules;
import com.blockclover.client.ui.sound.StatSheetSounds;
import com.blockclover.economy.OutfitShop;
import com.blockclover.economy.ShopPayloads;
import com.blockclover.network.AppearanceAnswerPayload;
import com.blockclover.network.SetAppearancePayload;
import com.blockclover.network.SquadRobeTogglePayload;
import com.blockclover.squad.PlayerSquad;
import com.mojang.blaze3d.platform.Window;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.util.Util;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.joml.Matrix3x2fStack;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWGamepadState;
import org.lwjgl.system.MemoryStack;

public final class CustomizeScreen extends Screen {
   private static final double ANSWER_SECONDS = 5.0;
   private static final int DIM = -1475803387;
   private static final String OUTFITS_TAB = "outfits_tab";
   private static final int COMPOSING = 4;
   private final CustomizeView view;
   @Nullable
   private final String returnTab;
   private final CreationSoundRules.Gate soundGate = new CreationSoundRules.Gate();
   private final Map<String, CloverUiTexture> textures = new HashMap<>();
   private final Map<String, CloverAppearance> shown = new HashMap<>();
   private final Map<String, CloverAppearance> missing = new LinkedHashMap<>();
   @Nullable
   private CloverAppearance live;
   @Nullable
   private CharacterStyle palette;
   private CloverAppearance liveWanted;
   private long last = Util.getNanos();
   private final long opened = this.last;
   private double sentAt = Double.NaN;
   private double sentBuyAt = Double.NaN;
   private double lastShopRequestAt = Double.NEGATIVE_INFINITY;
   private int lastStateVersion;
   private int lastAnswerVersion;
   private double dragX = Double.NaN;
   private double dragYaw;
   private int activationKey = -1;
   private int padDevice = -1;
   private int lastButtons;
   private int lastDirection;
   private long repeatAt;

   private CustomizeScreen(String mode, CloverAppearance saved) {
      this(mode, saved, null, null);
   }

   private CustomizeScreen(String mode, CloverAppearance saved, @Nullable String initialTab, @Nullable String returnTab) {
      super(Component.translatable("blockclover.screen.customize.title"));
      this.returnTab = returnTab;
      this.view = new CustomizeView(mode, saved, (key, args) -> Component.translatable(key, args).getString(), this::ramp);
      this.syncRaceContext();
      if (initialTab != null && !initialTab.isEmpty()) {
         this.view.setTab(initialTab);
      }

      this.view.setSoundSink(this::emitCue);
      if (mode.equals("edit")) {
         if (this.view.inShop()) {
            ClientShop.markVisitedToday();
         }

         this.lastStateVersion = ClientShop.stateVersion();
         this.lastAnswerVersion = ClientShop.answerVersion();
         if (ClientShop.state() != null) {
            this.view.setShopState(ClientShop.state(), ClientShop.secondsLeft());
         }

         ClientShop.request();
         this.lastShopRequestAt = 0.0;
      }

      this.liveWanted = raceLook(this.view.liveLook(), this.view.hasExplicitLiveMark());
      CharacterRenderer.request(this.liveWanted);
   }

   public static void register(IEventBus modBus) {
      CustomizeFigure.register(modBus);
      modBus.addListener(e -> e.register(AppearanceAnswerPayload.TYPE, (p, ctx) -> {
         if (Minecraft.getInstance().gui.screen() instanceof CustomizeScreen screen) {
            screen.answer(p.answer());
         }
      }));
   }

   public static CustomizeScreen start() {
      return new CustomizeScreen("start", Customization.get().startingLook());
   }

   public static void openEdit() {
      openEdit(null);
   }

   public static void openEdit(@Nullable String returnTab) {
      Minecraft mc = Minecraft.getInstance();
      CloverAppearance saved = mc.player == null ? null : ClientAppearances.stored(mc.player.getUUID());
      if (saved != null) {
         mc.gui.setScreen(new CustomizeScreen("edit", saved, null, returnTab));
      }
   }

   public static void openOutfits() {
      openOutfits(null);
   }

   public static void openOutfits(@Nullable String returnTab) {
      Minecraft mc = Minecraft.getInstance();
      CloverAppearance saved = mc.player == null ? null : ClientAppearances.stored(mc.player.getUUID());
      if (saved != null) {
         ClientShop.markVisitedToday();
         mc.gui.setScreen(new CustomizeScreen("edit", saved, "outfits", returnTab));
      }
   }

   public CustomizeView view() {
      return this.view;
   }

   public boolean drawn() {
      return this.palette != null && this.missing.isEmpty() && this.liveWanted.equals(this.live);
   }

   private List<String> ramp(String field, String option) {
      if (this.palette == null) {
         return List.of();
      } else {
         AppearanceCatalog catalog = AppearanceCatalog.get();
         Map<String, List<String>> ramps = null;

         for (AppearanceCatalog.Field f : catalog.fields()) {
            if (f.id().equals(field) && f.channel() != null) {
               ramps = this.palette.channels().get(f.channel());
            }
         }

         return ramps == null ? List.of("#ff00ff") : ramps.getOrDefault(option, List.of("#ff00ff"));
      }
   }

   private boolean edit() {
      return this.view.mode.equals("edit");
   }

   private void emitCue(@Nullable CreationSoundRules.Cue cue) {
      StatSheetSounds.play(this.soundGate.trigger(cue, Util.getMillis(), ThreadLocalRandom.current().nextDouble()));
   }

   private void answer(Customization.Answer answer) {
      if (this.view.waiting()) {
         if (this.edit()) {
            this.emitCue(CreationSoundRules.appearanceAnswerCue(answer));
         }

         if (answer != Customization.Answer.OK) {
            this.sentAt = Double.NaN;
            this.view.setWait(answer.name().toLowerCase(Locale.ROOT));
         } else if (this.edit()) {
            CloverStatSheetScreen.openQuiet(this.returnTab);
         }
      }
   }

   public void confirm() {
      if (this.view.canConfirm()) {
         this.view.setWait("waiting");
         this.sentAt = this.time();
         ClientPacketDistributor.sendToServer(new SetAppearancePayload(this.view.picks()), new CustomPacketPayload[0]);
      }
   }

   private double time() {
      return (Util.getNanos() - this.opened) / 1.0E9;
   }

   private void syncShop() {
      if (this.edit()) {
         if (this.view.inShop()) {
            ClientShop.markVisitedToday();
         }

         int sv = ClientShop.stateVersion();
         if (sv != this.lastStateVersion) {
            this.lastStateVersion = sv;
            if (ClientShop.state() != null) {
               this.view.setShopState(ClientShop.state(), ClientShop.secondsLeft());
            }
         }

         if (ClientShop.state() != null) {
            long left = ClientShop.secondsLeft();
            this.view.setShopSecondsLeft(left);
            if (left == 0L && this.time() - this.lastShopRequestAt >= 1.5) {
               this.lastShopRequestAt = this.time();
               ClientShop.request();
            }
         }

         int av = ClientShop.answerVersion();
         if (av != this.lastAnswerVersion) {
            this.lastAnswerVersion = av;
            ShopPayloads.Answer ans = ClientShop.answer();
            if (ans != null && this.view.shopWaiting() && ans.id().equals(this.view.shopSelected())) {
               this.sentBuyAt = Double.NaN;
               this.view.shopAnswer(ans.result().name().toLowerCase(Locale.ROOT));
            }
         }

         if (this.time() - this.sentBuyAt >= 5.0) {
            this.sentBuyAt = Double.NaN;
            this.view.shopAnswer("no_answer");
         }
      }
   }

   public void tick() {
      this.syncShop();
      this.syncRaceContext();
      this.pollGamepad();
      LocalPlayer player = this.minecraft.player;
      PlayerSquad squad = player == null ? PlayerSquad.NONE : ClientAppearances.squad(player.getUUID());
      this.view.setSquad(this.edit() ? squad : PlayerSquad.NONE);
      if (this.time() - this.sentAt >= 5.0) {
         this.sentAt = Double.NaN;
         this.view.setWait("no_answer");
      }
   }

   public void onClose() {
      if (this.edit()) {
         CloverStatSheetScreen.openQuiet(this.returnTab);
      }
   }

   public void removed() {
      this.textures.values().forEach(CloverUiTexture::dispose);
      this.textures.clear();
      this.shown.clear();
      this.missing.clear();
      this.live = null;
      if (!"shop.store".equals(this.view.focusedControl()) && !"shop.web".equals(this.view.focusedControl())) {
         this.view.setHover(null);
      }

      this.dragX = Double.NaN;
      this.activationKey = -1;
      this.padDevice = -1;
   }

   public boolean isPauseScreen() {
      return false;
   }

   private CustomizeScreen.Placement frameOf() {
      Window window = this.minecraft.getWindow();
      int w = window.getWidth();
      int h = window.getHeight();
      int texel = CloverTexelFrame.menu(window).t();
      double scale = Math.min((double)texel, Math.min((double)w / Math.max(1, this.view.sheetW()), (double)h / Math.max(1, this.view.sheetH())));
      return new CustomizeScreen.Placement(
         scale,
         scale / texel,
         (int)Math.floor((w - this.view.sheetW() * scale) / 2.0),
         (int)Math.floor((h - this.view.sheetH() * scale) / 2.0),
         window.getGuiScale()
      );
   }

   public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
      g.fill(0, 0, this.width, this.height, -1475803387);
   }

   private static String key(CustomizeView.Layer l) {
      return l.field().toLowerCase(Locale.ROOT) + "_" + l.page();
   }

   private void upload(String key, CloverTexelSurface surface) {
      this.textures.computeIfAbsent(key, k -> new CloverUiTexture("customize/" + k)).upload(surface);
   }

   private void repainted() {
      Set<String> used = new HashSet<>(Set.of("sheet"));
      this.upload("sheet", this.view.sheet());
      if (this.view.outfitsTab != null) {
         used.add("outfits_tab");
      }

      for (CustomizeView.Layer l : this.view.layers()) {
         used.add(key(l));
         this.upload(key(l), l.surface());
      }

      for (String old : Set.copyOf(this.textures.keySet())) {
         if (!used.contains(old)) {
            this.textures.remove(old).dispose();
         }
      }

      this.liveWanted = raceLook(this.view.liveLook(), this.view.hasExplicitLiveMark());
      this.missing.clear();
      Set<String> wanted = new HashSet<>();

      for (CustomizeView.Want want : this.view.wants()) {
         String id = want.cell().id();
         CloverAppearance look = raceLook(want.look(), "racePreview".equals(want.cell().field()));
         wanted.add(id);
         if (!look.equals(this.shown.get(id))) {
            this.missing.put(id, look);
         }
      }

      this.shown.keySet().retainAll(wanted);
   }

   private void compose() {
      if (!this.liveWanted.equals(this.live) && CharacterRenderer.request(this.liveWanted)) {
         this.live = this.liveWanted;
      } else {
         if (this.live != null) {
            AppearanceTextures.request(AppearanceCatalog.get().defaultVariant(), this.live);
         }

         int started = 0;

         for (Entry<String, CloverAppearance> want : this.missing.entrySet()) {
            if (CharacterRenderer.request(want.getValue())) {
               this.shown.put(want.getKey(), want.getValue());
               this.missing.remove(want.getKey());
               return;
            }

            if (++started == 4) {
               return;
            }
         }
      }
   }

   public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
      long now = Util.getNanos();
      double dt = Math.min(0.1, (now - this.last) / 1.0E9);
      this.last = now;
      this.syncShop();
      Window window = this.minecraft.getWindow();
      this.view.resize(window.getWidth(), window.getHeight());
      CharacterStyle loaded = AppearanceTextures.loadedStyle(AppearanceCatalog.get().defaultVariant());
      if (this.palette != loaded) {
         this.palette = loaded;
         this.view.paletteChanged();
      }

      boolean painted = this.view.step(dt);
      CloverUiTexture sheet = this.textures.get("sheet");
      if (painted || sheet == null || sheet.id() == null) {
         this.repainted();
         sheet = this.textures.get("sheet");
      }

      this.compose();
      CustomizeScreen.Placement f = this.frameOf();
      int gs = f.guiScale();
      f.push(g.pose());
      sheet.draw(g, 0, 0);
      CustomizeView.OutfitsTab tab = this.view.outfitsTab;
      if (tab != null) {
         CloverUiTexture texture = this.textures.get("outfits_tab");
         if (this.view.paintOutfitsTab(texture == null || texture.id() == null)) {
            this.upload("outfits_tab", tab.surface());
         }

         this.textures.get("outfits_tab").draw(g, tab.x(), tab.y());
      }

      g.pose().popMatrix();
      int[] m = this.view.modelBox();
      if (this.live != null) {
         CustomizeFigure.draw(g, "live", this.live, f.fit(this.view.liveView(this.live.raceMark())), this.time(), f.x(m[0]), f.y(m[1]), gs);
      }

      g.nextStratum();
      f.push(g.pose());
      if (this.view.zoom > 0.01) {
         double y0 = m[3] * 0.62;

         for (int y = (int)y0; y < m[3]; y++) {
            double a = this.view.zoom * Math.clamp((y + 0.5 - y0) / ((m[3] - y0) * 0.85), 0.0, 1.0);
            sheet.draw(g, m[0], m[1] + y, m[0], m[1] + y, m[2], 1, (int)Math.round(a * 255.0) << 24 | 16777215);
         }
      }

      for (CustomizeView.Layer l : this.view.layers()) {
         int off = this.view.slideOf(l);
         int x0 = Math.max(l.x(), l.x() + off);
         int x1 = Math.min(l.x() + l.w(), l.x() + l.w() + off);
         if (x1 > x0) {
            this.textures.get(key(l)).draw(g, x0, l.y(), x0 - off, l.y(), x1 - x0, l.h(), -1);
         }
      }

      g.pose().popMatrix();

      for (CustomizeView.Layer lx : this.view.layers()) {
         int off = this.view.slideOf(lx);
         g.enableScissor(
            Math.floorDiv(f.x(lx.x()), gs), Math.floorDiv(f.y(lx.y()), gs), Math.ceilDiv(f.x(lx.x() + lx.w()), gs), Math.ceilDiv(f.y(lx.y() + lx.h()), gs)
         );

         for (CustomizeView.Cell c : lx.cells()) {
            CloverAppearance look = this.shown.get(c.id());
            if (look != null) {
               CustomizeFigure.draw(g, c.id(), look, f.fit(this.view.cellView(c, look.raceMark())), -1.0, f.x(c.x() + off), f.y(c.y()), gs);
            }
         }

         g.disableScissor();
      }

      StatSheetLayout.Region focus = this.view.focusedRegion();
      if (focus != null) {
         g.nextStratum();
         f.push(g.pose());
         int x = focus.x() + 1;
         int y = focus.y() + 1;
         int x1 = focus.x() + focus.w() - 1;
         int y1 = focus.y() + focus.h() - 1;
         int colour = this.view.focusColour();
         g.fill(x, y, x1, y + 1, colour);
         g.fill(x, y1 - 1, x1, y1, colour);
         g.fill(x, y + 1, x + 1, y1 - 1, colour);
         g.fill(x1 - 1, y + 1, x1, y1 - 1, colour);
         g.pose().popMatrix();
      }
   }

   private int[] texelAt(double mouseX, double mouseY) {
      CustomizeScreen.Placement f = this.frameOf();
      return new int[]{(int)Math.floor((mouseX * f.guiScale() - f.ox()) / f.scale()), (int)Math.floor((mouseY * f.guiScale() - f.oy()) / f.scale())};
   }

   @Nullable
   private String hitAt(double mouseX, double mouseY) {
      int[] at = this.texelAt(mouseX, mouseY);
      return this.view.hit(at[0], at[1]);
   }

   public void mouseMoved(double mouseX, double mouseY) {
      if (Double.isNaN(this.dragX)) {
         this.view.setHover(this.hitAt(mouseX, mouseY));
      }
   }

   public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
      if (event.button() == 0 && !this.view.busy()) {
         String id = this.hitAt(event.x(), event.y());
         if (id == null) {
            return true;
         } else {
            this.view.setHover(id);
            if (id.equals("model")) {
               this.dragX = event.x();
               this.dragYaw = this.view.yawTo;
            } else {
               this.activate(id);
            }

            return true;
         }
      } else {
         return true;
      }
   }

   private void activate(String id) {
      if (id.startsWith("shop.")) {
         this.syncShop();
      }

      switch (id) {
         case "confirm":
            this.confirm();
            break;
         case "cancel":
            this.onClose();
            break;
         case "shop.web":
         case "shop.store":
            if (this.view.canOpenStore(id)) {
               this.emitCue(CreationSoundRules.Cue.PICK);
               StoreLink.open(this);
            }
            break;
         case "random":
            this.view.random(ThreadLocalRandom.current().nextInt(Integer.MAX_VALUE));
            break;
         case "squad_robe":
            LocalPlayer player = this.minecraft.player;
            if (player != null) {
               this.emitCue(CreationSoundRules.Cue.PICK);
               ClientPacketDistributor.sendToServer(
                  new SquadRobeTogglePayload(!ClientAppearances.squad(player.getUUID()).showRobe()), new CustomPacketPayload[0]
               );
            }
            break;
         default:
            OutfitShop.Item buy = this.view.click(id);
            if (buy != null) {
               this.sentBuyAt = this.time();
               ClientShop.buy(buy.id(), buy.price());
            }
      }
   }

   private void activateFocus() {
      String control = this.view.focusedControl();
      if (("tab." + this.view.tab()).equals(control)) {
         this.view.setKeyFocus(this.view.styleField());
      } else {
         this.activate(control == null ? "confirm" : control);
      }
   }

   public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
      if (!Double.isNaN(this.dragX)) {
         this.view.yawTo = this.dragYaw + (event.x() - this.dragX) * this.minecraft.getWindow().getGuiScale() * 0.012;
      }

      return true;
   }

   public boolean mouseReleased(MouseButtonEvent event) {
      this.dragX = Double.NaN;
      return true;
   }

   public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
      int[] at = this.texelAt(mouseX, mouseY);
      return !this.view.busy() && this.view.wheel(at[0], at[1], (int)(-Math.signum(scrollY)));
   }

   private void pollGamepad() {
      if (GLFW.glfwGetWindowAttrib(this.minecraft.getWindow().handle(), 131073) == 0) {
         this.padDevice = -1;
      } else {
         int device = this.padDevice;
         if (device < 0 || !GLFW.glfwJoystickIsGamepad(device)) {
            device = 0;

            while (device <= 15 && !GLFW.glfwJoystickIsGamepad(device)) {
               device++;
            }

            if (device > 15) {
               this.padDevice = -1;
               return;
            }
         }

         MemoryStack stack = MemoryStack.stackPush();

         label106: {
            try {
               GLFWGamepadState state = GLFWGamepadState.calloc(stack);
               if (!GLFW.glfwGetGamepadState(device, state)) {
                  this.padDevice = -1;
                  break label106;
               }

               int mask = 0;

               for (int i = 0; i <= 14; i++) {
                  if (state.buttons(i) == 1) {
                     mask |= 1 << i;
                  }
               }

               float x = state.axes(0);
               float y = state.axes(1);
               if (x < -0.55F) {
                  mask |= 16384;
               }

               if (x > 0.55F) {
                  mask |= 4096;
               }

               if (y < -0.55F) {
                  mask |= 2048;
               }

               if (y > 0.55F) {
                  mask |= 8192;
               }

               if (device != this.padDevice) {
                  this.padDevice = device;
                  this.lastButtons = mask;
                  this.lastDirection = direction(mask);
                  this.repeatAt = Util.getMillis() + 350L;
               } else {
                  this.gamepadButtons(mask);
               }
            } catch (Throwable var8) {
               if (stack != null) {
                  try {
                     stack.close();
                  } catch (Throwable var7) {
                     var8.addSuppressed(var7);
                  }
               }

               throw var8;
            }

            if (stack != null) {
               stack.close();
            }

            return;
         }

         if (stack != null) {
            stack.close();
         }
      }
   }

   private static boolean pressed(int mask, int button) {
      return (mask & 1 << button) != 0;
   }

   private static int direction(int mask) {
      if (pressed(mask, 11)) {
         return 11;
      } else if (pressed(mask, 13)) {
         return 13;
      } else if (pressed(mask, 14)) {
         return 14;
      } else {
         return pressed(mask, 12) ? 12 : -1;
      }
   }

   public void gamepadButtons(int buttons) {
      int edges = buttons & ~this.lastButtons;
      this.lastButtons = buttons;
      int dir = direction(buttons);
      boolean changedDirection = dir != this.lastDirection;
      this.lastDirection = dir;
      if (!this.view.busy()) {
         if (pressed(edges, 0)) {
            if (this.view.focusedControl() == null) {
               this.view.setKeyFocus("tab");
            } else {
               this.activateFocus();
            }
         } else if (pressed(edges, 1) && this.view.inShop() && "ask".equals(this.view.shopStep())) {
            this.activate("shop.back");
         } else if (pressed(edges, 1) && this.edit()) {
            this.onClose();
         } else if (pressed(edges, 4) || pressed(edges, 5)) {
            this.view.cycleTab(pressed(edges, 4) ? -1 : 1);
            this.view.setKeyFocus("tab");
         } else if (dir >= 0 && (changedDirection || Util.getMillis() >= this.repeatAt)) {
            switch (dir) {
               case 11:
                  this.view.arrow(0, -1);
                  break;
               case 12:
                  this.view.arrow(1, 0);
                  break;
               case 13:
                  this.view.arrow(0, 1);
                  break;
               case 14:
                  this.view.arrow(-1, 0);
            }

            this.repeatAt = Util.getMillis() + (changedDirection ? 350 : 110);
         }
      }
   }

   public boolean keyPressed(KeyEvent event) {
      if (!event.isEscape()) {
         if (this.view.busy()) {
            return true;
         } else {
            switch (event.key()) {
               case 32:
               case 257:
               case 335:
                  if (this.activationKey != event.key()) {
                     this.activationKey = event.key();
                     this.activateFocus();
                  }
                  break;
               case 65:
                  this.view.turn(-1, Math.PI / 8);
                  break;
               case 68:
                  this.view.turn(1, Math.PI / 8);
                  break;
               case 258:
                  this.view.cycleFocus(event.hasShiftDown() ? -1 : 1);
                  break;
               case 262:
                  this.view.arrow(1, 0);
                  break;
               case 263:
                  this.view.arrow(-1, 0);
                  break;
               case 264:
                  this.view.arrow(0, 1);
                  break;
               case 265:
                  this.view.arrow(0, -1);
                  break;
               case 266:
                  this.view.turnPage(this.view.openGrid(), -1);
                  break;
               case 267:
                  this.view.turnPage(this.view.openGrid(), 1);
                  break;
               default:
                  return false;
            }

            return true;
         }
      } else {
         if (!this.edit()) {
            this.minecraft.gui.setScreen(new PauseScreen(true));
         } else {
            if (this.view.busy()) {
               return true;
            }

            if (this.view.inShop() && "ask".equals(this.view.shopStep())) {
               this.activate("shop.back");
            } else {
               this.onClose();
            }
         }

         return true;
      }
   }

   public boolean keyReleased(KeyEvent event) {
      if (event.key() == this.activationKey) {
         this.activationKey = -1;
         return true;
      } else {
         return super.keyReleased(event);
      }
   }

   private void syncRaceContext() {
      LocalPlayer player = Minecraft.getInstance().player;
      if (this.edit() && player != null) {
         String race = ClientAppearances.race(player.getUUID());
         String baseMark = RaceLookRules.mark(RaceLookRules.get(), race, player.getUUID());
         this.view.setRaceContext(race, baseMark);
      } else {
         this.view.setRaceContext("", "none");
      }
   }

   private static CloverAppearance raceLook(CloverAppearance look, boolean keepExplicitMark) {
      LocalPlayer player = Minecraft.getInstance().player;
      CloverAppearance base = player == null
         ? ClientAppearances.playerOutfit(CloverAppearanceRules.effective(look))
         : ClientAppearances.withRaceLook(look, player.getUUID());
      return !keepExplicitMark ? base : ClientAppearances.playerOutfit(CloverAppearanceRules.effective(base.with("raceMark", look.raceMark())));
   }

   private record Placement(double scale, double modelScale, int ox, int oy, int guiScale) {
      int x(int texel) {
         return this.ox + (int)Math.round(texel * this.scale);
      }

      int y(int texel) {
         return this.oy + (int)Math.round(texel * this.scale);
      }

      void push(Matrix3x2fStack pose) {
         pose.pushMatrix().scale(1.0F / this.guiScale).translate(this.ox, this.oy).scale((float)this.scale);
      }

      CustomizeView.Framing fit(CustomizeView.Framing view) {
         return this.modelScale == 1.0
            ? view
            : new CustomizeView.Framing(
               Math.max(1, (int)Math.round(view.w() * this.modelScale)),
               Math.max(1, (int)Math.round(view.h() * this.modelScale)),
               view.ppb() * this.modelScale,
               view.cy(),
               view.yaw()
            );
      }
   }
}
