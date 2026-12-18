package com.blockclover.client.qa.scenario;

import com.blockclover.appearance.CloverAppearance;
import com.blockclover.appearance.OutfitHeadwear;
import com.blockclover.client.appearance.ClientAppearances;
import com.blockclover.client.camera.CloverTaskCamera;
import com.blockclover.client.economy.ClientShop;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.ui.CloverStatSheetScreen;
import com.blockclover.client.ui.customize.CustomizeScreen;
import com.blockclover.client.ui.customize.CustomizeView;
import com.blockclover.economy.OutfitHeadwearPairAudit;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerData.Type;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import org.lwjgl.glfw.GLFW;

public final class OutfitHeadwearPairScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final Class<?> SCREEN = CustomizeScreen.class;
   private static final String BUY = "vanessa_black_bulls";
   private static final String OWNED = "lily_hage_sister";
   private final Path dir = Path.of(System.getProperty("blockclover.qa.coordDir"));

   @Override
   public boolean needsWorld() {
      return false;
   }

   @Override
   public long timeoutSeconds() {
      return 480L;
   }

   @Override
   public String description() {
      return "Outfit headwear purchase, Edit, death, relog and Wardrobe with a second player";
   }

   @Override
   public void cleanup(Minecraft mc) {
      CloverTaskCamera.setQaAllowFirstPerson(false);
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("title", ANY, 0.0F, 120.0F, mc -> mc.gui.screen() instanceof TitleScreen && mc.gui.overlay() == null);
      s.action("connect", ANY, 0.0F, (mc, x) -> {
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), 1920, 1080);
         connect(mc);
      });
      s.waitFor("both_ready", ANY, 0.0F, 180.0F, mc -> Files.exists(this.dir.resolve("ready")) && loaded(mc));
      if ("A".equals(System.getProperty("blockclover.qa.role"))) {
         this.shop(s);
      } else {
         this.observe(s);
      }

      s.waitFor("fits_done", ANY, 0.0F, 90.0F, mc -> Files.exists(this.dir.resolve("fits_done")));
      s.done(ANY, 0.1F);
   }

   private static void connect(Minecraft mc) {
      String host = System.getProperty("blockclover.qa.server");
      ConnectScreen.startConnecting(new TitleScreen(), mc, ServerAddress.parseString(host), new ServerData("Outfit QA", host, Type.OTHER), false, null);
   }

   private static boolean loaded(Minecraft mc) {
      if (mc.level != null
         && mc.player != null
         && mc.player.tickCount >= 20
         && mc.player.isAlive()
         && ClientAppearances.stored(mc.player.getUUID()) != null
         && ClientShop.state() != null) {
         if (mc.gui.screen() != null) {
            mc.gui.screen().onClose();
         }

         return mc.gui.screen() == null;
      } else {
         return false;
      }
   }

   private void shop(ClientAudit.Script s) {
      s.action("open_outfits", ANY, 0.0F, (mc, x) -> CustomizeScreen.openOutfits());
      view(s, "offers", v -> v.inShop() && ClientShop.state().wallet().owns("lily_hage_sister") && !ClientShop.state().wallet().owns("vanessa_black_bulls"));
      click(s, "offer.lily_hage_sister");
      view(s, "pre_owned_veil", v -> "lily_hage_sister".equals(v.liveLook().outfit()) && "lily_veil".equals(v.liveLook().headpiece()));
      s.capture("pre_owned_veil", SCREEN, 0.45F);
      click(s, "offer.vanessa_black_bulls");
      view(s, "try_with_hat", v -> "vanessa_black_bulls".equals(v.liveLook().outfit()) && "vanessa_hat".equals(v.liveLook().headpiece()));
      s.capture("shop_with_hat", SCREEN, 0.45F);
      click(s, "headwear");
      view(s, "preview_only", v -> "none".equals(v.liveLook().headpiece()) && !"vanessa_black_bulls".equals(v.look().outfit()));
      s.capture("shop_without_hat", SCREEN, 0.45F);
      click(s, "headwear");
      view(s, "preview_restored", v -> "vanessa_hat".equals(v.liveLook().headpiece()));
      click(s, "shop.buy");
      view(s, "buy_ready", CustomizeView::shopBuyReady);
      click(s, "shop.yes");
      view(s, "bought", v -> "ok".equals(v.shopStep()) && ClientShop.state().wallet().owns("vanessa_black_bulls"));
      s.capture("purchased", SCREEN, 0.45F);
      click(s, "shop.equip");
      this.confirm(s, "default");
      s.action("open_edit", ANY, 0.0F, (mc, x) -> CustomizeScreen.openEdit());
      view(s, "edit_drawn", v -> "vanessa_black_bulls".equals(v.look().outfit()));
      click(s, "tab.clothing");
      view(s, "clothing", v -> "clothing".equals(v.tab()) && "vanessa_hat".equals(v.look().headpiece()));
      s.capture("edit_with_hat", SCREEN, 0.45F);
      click(s, "headwear");
      this.confirm(s, "hidden");
      s.waitFor("after_death", ANY, 0.0F, 45.0F, mc -> {
         if (mc.player != null && mc.gui.screen() instanceof DeathScreen) {
            mc.player.respawn();
         }

         return Files.exists(this.dir.resolve("respawned")) && loaded(mc);
      });
      this.local(s, "respawn");
      s.action("disconnect", ANY, 0.0F, (mc, x) -> mc.disconnect(new TitleScreen(), false));
      s.waitFor(
         "fully_disconnected",
         ANY,
         0.0F,
         40.0F,
         mc -> mc.level == null
            && mc.gui.screen() instanceof TitleScreen
            && Files.exists(this.dir.resolve("logged_out"))
            && Files.exists(this.dir.resolve("observer_lost_subject"))
      );
      s.action("reconnect", ANY, 0.0F, (mc, x) -> connect(mc));
      s.waitFor("loaded_save", ANY, 0.0F, 60.0F, OutfitHeadwearPairScenario::loaded);
      this.local(s, "rejoin");
      s.action("reopen_outfits", ANY, 6.0F, (mc, x) -> CustomizeScreen.openOutfits());
      view(s, "reopened_hidden", v -> v.inShop() && "none".equals(v.look().headpiece()));
      click(s, "view.wardrobe");
      view(s, "wardrobe", v -> "wardrobe".equals(v.shopView()) && "vanessa_black_bulls".equals(v.look().outfit()));
      s.capture("wardrobe_without_hat", SCREEN, 0.45F);
      click(s, "headwear");
      this.confirm(s, "shown");
   }

   private static void click(ClientAudit.Script s, String id) {
      s.action("click_" + id, SCREEN, 0.0F, (mc, x) -> CustomizeScenario.click(mc, id));
   }

   private static void view(ClientAudit.Script s, String name, Predicate<CustomizeView> check) {
      s.waitFor(name, SCREEN, 0.0F, 15.0F, mc -> mc.gui.screen() instanceof CustomizeScreen screen && screen.drawn() && check.test(screen.view()));
   }

   private void confirm(ClientAudit.Script s, String stage) {
      view(
         s,
         "draft_" + stage,
         v -> v.canConfirm() && "vanessa_black_bulls".equals(v.look().outfit()) && OutfitHeadwearPairAudit.expected(stage).equals(v.look().headpiece())
      );
      s.capture("draft_" + stage, SCREEN, 0.45F);
      click(s, "confirm");
      s.waitFor("saved_" + stage, ANY, 0.0F, 15.0F, mc -> mc.gui.screen() instanceof CloverStatSheetScreen);
      s.action("close_sheet_" + stage, CloverStatSheetScreen.class, 0.25F, (mc, x) -> mc.gui.setScreen(null));
      this.local(s, stage);
   }

   private static boolean synced(UUID id, String stage) {
      CloverAppearance saved = ClientAppearances.stored(id);
      CloverAppearance drawn = ClientAppearances.effective(id);
      return saved != null
         && "vanessa_black_bulls".equals(saved.outfit())
         && "vanessa_black_bulls".equals(drawn.outfit())
         && "hamon".equals(saved.hairStyle())
         && OutfitHeadwearPairAudit.expected(stage).equals(saved.headpiece())
         && saved.headpiece().equals(drawn.headpiece());
   }

   private void local(ClientAudit.Script s, String stage) {
      s.waitFor(
         "local_" + stage,
         ANY,
         0.0F,
         20.0F,
         mc -> mc.player != null
            && synced(mc.player.getUUID(), stage)
            && ClientShop.state() != null
            && ClientShop.state().wallet().owns("vanessa_black_bulls")
            && ClientShop.state().wallet().owns("lily_hage_sister")
      );
      this.signal(s, "worn_" + stage);
      this.checked(s, stage);
   }

   private void observe(ClientAudit.Script s) {
      for (String stage : OutfitHeadwearPairAudit.STAGES) {
         if ("rejoin".equals(stage)) {
            s.waitFor(
               "left_tracking",
               ANY,
               0.0F,
               45.0F,
               mc -> mc.level != null && mc.level.players().stream().noneMatch(p -> "CloverQaA".equals(p.getScoreboardName()))
            );
            this.signal(s, "observer_lost_subject");
         }

         s.waitFor(
            "tracking_" + stage,
            ANY,
            0.0F,
            120.0F,
            mc -> Files.exists(this.dir.resolve("worn_" + stage))
               && mc.level != null
               && mc.level
                  .players()
                  .stream()
                  .anyMatch(
                     p -> "CloverQaA".equals(p.getScoreboardName()) && p.isAlive() && p.distanceToSqr(0.5, 150.0, 0.5) < 0.5 && synced(p.getUUID(), stage)
                  )
         );
         s.action("frame_" + stage, ANY, 0.0F, (mc, x) -> {
            CloverTaskCamera.setQaAllowFirstPerson(true);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.options.fov().set(44);
            if (!mc.gui.hud.isHidden()) {
               mc.gui.hud.toggle();
            }

            mc.player.setYRot(180.0F);
            mc.player.setXRot(6.0F);
         });
         s.capture("remote_" + stage, ANY, 0.8F);
         this.signal(s, "seen_" + stage);
         this.checked(s, stage);
      }

      this.captureFits(s, false);
      this.captureFits(s, true);
   }

   private void captureFits(ClientAudit.Script s, boolean rear) {
      for (OutfitHeadwearPairAudit.Fit fit : OutfitHeadwearPairAudit.FITS) {
         String id = (rear ? "rear_" : "front_") + fit.id();
         s.waitFor(
            "tracking_" + id,
            ANY,
            0.0F,
            15.0F,
            mc -> mc.level != null
               && mc.player != null
               && Math.abs(mc.player.getZ() - (rear ? -2.25 : 3.25)) < 0.15
               && mc.level
                  .players()
                  .stream()
                  .anyMatch(
                     p -> {
                        if (!"CloverQaA".equals(p.getScoreboardName())) {
                           return false;
                        } else {
                           CloverAppearance look = ClientAppearances.effective(p.getUUID());
                           return fit.outfit().equals(look.outfit())
                              && fit.hair().equals(look.hairStyle())
                              && OutfitHeadwear.forOutfit(fit.outfit()).id().equals(look.headpiece());
                        }
                     }
                  )
         );
         s.action("frame_" + id, ANY, 0.0F, (mc, x) -> {
            mc.player.setYRot(rear ? 0.0F : 180.0F);
            mc.player.setXRot(3.0F);
            mc.options.fov().set(36);
         });
         s.capture(id, ANY, 0.7F);
         this.signal(s, id);
      }
   }

   private void checked(ClientAudit.Script s, String stage) {
      s.waitFor("server_checked_" + stage, ANY, 0.0F, 45.0F, mc -> Files.exists(this.dir.resolve("checked_" + stage)));
   }

   private void signal(ClientAudit.Script s, String name) {
      s.action(name, ANY, 0.0F, (mc, x) -> Files.writeString(this.dir.resolve(name), "ok"));
   }
}
