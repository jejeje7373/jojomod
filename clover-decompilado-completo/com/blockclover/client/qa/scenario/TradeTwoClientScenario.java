package com.blockclover.client.qa.scenario;

import com.blockclover.client.farming.ClientFarming;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.trade.ClientTrades;
import com.blockclover.client.ui.CloverStatSheetScreen;
import com.blockclover.client.ui.paint.StatSheetLayout;
import com.blockclover.client.ui.paint.TradePage;
import com.blockclover.farming.FarmBasket;
import com.blockclover.loot.RoadTrinkets;
import com.blockclover.network.FarmStatePayload;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.trade.TradePayloads;
import com.google.gson.Gson;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.AccessDeniedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerData.Type;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import org.lwjgl.glfw.GLFW;

public final class TradeTwoClientScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private final String role = System.getProperty("blockclover.qa.role", "A");
   private final Path dir = Path.of(System.getProperty("blockclover.qa.coordDir", "coord"));
   private final List<String> capturesDone = new ArrayList<>();
   private int done;
   private String written = "";
   private boolean wantTradeSheet;
   private boolean sized;
   private long disconnectAtMs;

   @Override
   public boolean needsWorld() {
      return false;
   }

   @Override
   public long timeoutSeconds() {
      return 900L;
   }

   @Override
   public String description() {
      return "Two-client real dedicated-server trading QA, client " + this.role;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("title", ANY, 0.0F, 180.0F, mc -> mc.gui.overlay() == null && mc.gui.screen() instanceof TitleScreen);
      s.action("signal_loaded", ANY, 0.0F, (mc, audit) -> {
         Files.createDirectories(this.dir.resolve("screenshots"));
         Files.writeString(this.dir.resolve("loading" + this.role), "ok");
      });
      s.waitFor("serve_trading_audit", ANY, 0.0F, 850.0F, this::pump);
      s.done(ANY, 0.2F);
   }

   private boolean pump(Minecraft mc) {
      try {
         boolean connected = mc.player != null && mc.level != null && !mc.hasSingleplayerServer();
         if (connected && !this.sized) {
            GLFW.glfwSetWindowSize(mc.getWindow().handle(), 1280, 720);
            mc.options.guiScale().set(2);
            this.sized = true;
         }

         if (this.disconnectAtMs > 0L && Util.getMillis() >= this.disconnectAtMs) {
            this.disconnectAtMs = 0L;
            this.wantTradeSheet = false;
            if (connected) {
               mc.disconnectFromWorld(Component.empty());
            }

            connected = false;
         }

         if (connected && this.wantTradeSheet) {
            if (mc.gui.screen() instanceof CloverStatSheetScreen sheet) {
               if (!"trade".equals(sheet.tab())) {
                  sheet.setTab("trade");
               } else {
                  this.wantTradeSheet = false;
               }
            } else if (mc.gui.screen() != null) {
               mc.gui.setScreen(null);
            } else {
               tap(mc, 69);
            }
         }

         Path commands = this.dir.resolve("cmd_" + this.role + ".txt");
         List<String> lines = Files.exists(commands) ? Files.readAllLines(commands) : List.of();

         while (this.done < lines.size()) {
            String line = lines.get(this.done++).trim();
            if (!line.isEmpty()) {
               this.run(mc, line.split(" "));
            }
         }

         Map<String, Object> view = this.buildView(mc, connected);
         String json = new Gson().toJson(view);
         if (!json.equals(this.written)) {
            Path temp = this.dir.resolve("view_" + this.role + ".tmp");
            Files.writeString(temp, json);
            Files.move(temp, this.dir.resolve("view_" + this.role + ".json"), StandardCopyOption.REPLACE_EXISTING);
            this.written = json;
         }

         return Files.exists(this.dir.resolve("done"));
      } catch (AccessDeniedException var8) {
         return false;
      } catch (IOException var9) {
         throw new UncheckedIOException(var9);
      }
   }

   private void run(Minecraft mc, String[] c) {
      String var3 = c[0];
      switch (var3) {
         case "connect":
            this.wantTradeSheet = false;
            this.disconnectAtMs = 0L;
            ClientTrades.dismiss();
            String host = System.getProperty("blockclover.qa.server");
            ConnectScreen.startConnecting(new TitleScreen(), mc, ServerAddress.parseString(host), new ServerData("Trading QA", host, Type.OTHER), false, null);
            break;
         case "disconnect":
            this.wantTradeSheet = false;
            this.disconnectAtMs = 0L;
            if (mc.level != null) {
               mc.disconnectFromWorld(Component.empty());
            }
            break;
         case "open_trade":
            this.wantTradeSheet = true;
            break;
         case "click":
            clickRegion(mc, c[1], 1);
            break;
         case "click_times":
            clickRegion(mc, c[1], Integer.parseInt(c[2]));
            break;
         case "key_esc":
            if (mc.gui.screen() instanceof CloverStatSheetScreen sheet) {
               sheet.keyPressed(new KeyEvent(256, 0, 0));
            }
            break;
         case "accept_and_disconnect":
            clickRegion(mc, "trade.accept", 1);
            this.disconnectAtMs = Util.getMillis() + 60L;
            break;
         case "capture":
            String name = c[1];
            Screenshot.grab(this.dir.toFile(), name + ".png", mc.gameRenderer.mainRenderTarget(), 1, msg -> mc.execute(() -> {
               if (!this.capturesDone.contains(name)) {
                  this.capturesDone.add(name);
               }
            }));
            break;
         default:
            throw new IllegalArgumentException("Unknown command: " + String.join(" ", c));
      }
   }

   private static void clickRegion(Minecraft mc, String id, int times) {
      if (mc.gui.screen() instanceof CloverStatSheetScreen sheet) {
         StatSheetLayout.Region r = sheet.paintedRegions().stream().filter(x -> x.id().equals(id)).findFirst().orElse(null);
         if (r != null) {
            int[] o = sheet.drawn();
            double scale = mc.getWindow().getGuiScale();
            double gx = (o[0] + (r.x() + r.w() / 2.0) * o[2]) / scale;
            double gy = (o[1] + (r.y() + r.h() / 2.0) * o[2]) / scale;

            for (int i = 0; i < times && mc.gui.screen() == sheet; i++) {
               sheet.mouseMoved(gx, gy);
               MouseButtonEvent ev = new MouseButtonEvent(gx, gy, new MouseButtonInfo(0, 0));
               sheet.mouseClicked(ev, false);
               if (mc.gui.screen() == sheet) {
                  sheet.mouseReleased(ev);
               }
            }
         }
      }
   }

   private Map<String, Object> buildView(Minecraft mc, boolean connected) {
      Map<String, Object> out = new LinkedHashMap<>();
      out.put("done", this.done);
      out.put("connected", connected);
      String screen = "none";
      if (mc.gui.screen() instanceof CloverStatSheetScreen s) {
         screen = "trade".equals(s.tab()) ? "trade" : "sheet:" + s.tab();
      } else if (mc.gui.screen() != null) {
         screen = mc.gui.screen().getClass().getSimpleName();
      }

      out.put("screen", screen);
      out.put("captures", List.copyOf(this.capturesDone));
      if (connected && mc.player != null) {
         List<String> trinkets = new ArrayList<>();

         for (RoadTrinkets.Owned o : RoadTrinkets.of(mc.player).pieces()) {
            trinkets.add(o.id());
         }

         trinkets.sort(String::compareTo);
         out.put("trinkets", trinkets);
         Map<String, Integer> food = new TreeMap<>();
         FarmStatePayload fsp = ClientFarming.state();
         FarmBasket basket = fsp != null ? fsp.asBasket() : (FarmBasket)mc.player.getData(CloverAttachments.FARM_BASKET);

         for (FarmBasket.Slot slot : basket.slots()) {
            food.merge(slot.item(), slot.count(), Integer::sum);
         }

         out.put("food", food);
         TradePayloads.NoticePayload outcome = ClientTrades.outcome();
         out.put("outcomeKind", outcome != null ? outcome.kind() : "");
         out.put("outcomeReason", outcome != null ? outcome.reason() : "");
         if (mc.gui.screen() instanceof CloverStatSheetScreen sheet && "trade".equals(sheet.tab())) {
            TradePage.View v = sheet.trade().lastView();
            if (v == null) {
               out.put("mode", "PAINTING");
            } else {
               out.put("mode", v.mode().name());
               out.put("phase", v.phase().name());
               out.put("cooldown", v.cooldown());
               out.put("armed", v.armed());
               out.put("leaveOpen", v.leave());
               out.put("mineLocked", v.mine() != null && v.mine().locked());
               out.put("theirsLocked", v.theirs() != null && v.theirs().locked());
               out.put("mineAccepted", v.mine() != null && v.mine().accepted());
               out.put("theirsAccepted", v.theirs() != null && v.theirs().accepted());
               List<String> marksDown = new ArrayList<>();
               List<String> marksRemoved = new ArrayList<>();
               List<String> foodDown = new ArrayList<>();
               boolean hasAnyMark = false;
               if (v.mode() == TradePage.Mode.TRADE && v.theirs() != null) {
                  for (TradePage.TrinketRow r : v.theirs().trinkets()) {
                     if (r.mark() != TradePage.MarkKind.NONE) {
                        hasAnyMark = true;
                     }

                     if (r.mark() == TradePage.MarkKind.DOWN) {
                        marksDown.add(r.id() + ":" + r.was());
                     }

                     if (r.mark() == TradePage.MarkKind.REMOVED) {
                        marksRemoved.add(r.id());
                     }
                  }

                  for (TradePage.FoodRow f : v.theirs().food()) {
                     if (f.mark() != TradePage.MarkKind.NONE) {
                        hasAnyMark = true;
                     }

                     if (f.mark() == TradePage.MarkKind.DOWN) {
                        foodDown.add(f.item() + ":" + f.was());
                     }
                  }
               }

               out.put("mustCheck", v.mode() == TradePage.Mode.TRADE && v.mine() != null && !v.mine().locked() && hasAnyMark);
               out.put("marksDown", marksDown);
               out.put("marksRemoved", marksRemoved);
               out.put("foodDown", foodDown);
            }

            List<String> regs = new ArrayList<>();

            for (StatSheetLayout.Region r : sheet.paintedRegions()) {
               if (r.id().startsWith("trade.")) {
                  regs.add(r.id());
               }
            }

            out.put("regions", regs);
         } else {
            TradePayloads.TradeView tr = ClientTrades.trade();
            String closedMode = tr != null
               ? "TRADE"
               : (outcome != null && "done".equals(outcome.kind()) ? "DONE" : (outcome != null && "cancel".equals(outcome.kind()) ? "CANCELLED" : "IDLE"));
            out.put("mode", closedMode);
            out.put("regions", List.of());
         }

         return out;
      } else {
         out.put("mode", "OFFLINE");
         return out;
      }
   }

   private static void tap(Minecraft mc, int key) {
      try {
         ClientAudit.Script.tapKey(mc, key);
      } catch (ReflectiveOperationException var3) {
         throw new IllegalStateException(var3);
      }
   }
}
