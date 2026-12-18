package com.blockclover.client.qa.scenario;

import com.blockclover.appearance.AppearanceCatalog;
import com.blockclover.appearance.CharacterStyle;
import com.blockclover.appearance.CloverAppearance;
import com.blockclover.appearance.CloverAppearances;
import com.blockclover.appearance.Customization;
import com.blockclover.client.appearance.AppearanceTextures;
import com.blockclover.client.appearance.ClientAppearances;
import com.blockclover.client.economy.ClientShop;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.ui.CloverStatSheetScreen;
import com.blockclover.client.ui.CloverTexelFrame;
import com.blockclover.client.ui.customize.CustomizeScreen;
import com.blockclover.client.ui.customize.CustomizeView;
import com.blockclover.client.ui.paint.StatSheetLayout;
import com.blockclover.client.ui.relic.RelicChoiceScreen;
import com.blockclover.economy.OutfitShop;
import com.blockclover.economy.RotationRules;
import com.blockclover.economy.ShopPayloads;
import com.blockclover.economy.ShopShelfQa;
import com.blockclover.economy.Wallet;
import com.blockclover.economy.WalletState;
import com.blockclover.registry.CloverAttachments;
import com.mojang.blaze3d.platform.Window;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Util;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.lwjgl.glfw.GLFW;

public final class OutfitShopScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final Class<?> IN_GAME = ClientAudit.InGame.class;
   private static final Class<?> SCREEN = CustomizeScreen.class;
   private static final Class<?> SHEET = CloverStatSheetScreen.class;
   private static final String SHOP_STAGE = "execute in minecraft:overworld run tp @a 16.5 -60 16.5 0 10";
   private ShopShelfQa shelf;
   private Difficulty savedDifficulty;
   private WalletState beforeHeldRequest;
   private WalletState beforeRace;
   private OutfitShop.Item royalOffer;
   private OutfitShop.Item rareOffer;
   private OutfitShop.Item epicOffer;
   private String initialOutfit;
   private int windowW;
   private int windowH;
   private int markTick;
   private int markAnswer;
   private long markNanos;

   @Override
   public String description() {
      return "Outfit shop: 20,000 simulated days, three offers, five purchases over two days, refusals, wardrobe, death & spectator";
   }

   @Override
   public long timeoutSeconds() {
      return 300L;
   }

   @Override
   public void cleanup(Minecraft mc) {
      CloverTexelFrame.clearQaMonitorHeight();
      if ((this.shelf != null || this.savedDifficulty != null) && mc.getSingleplayerServer() != null) {
         try {
            HageQa.onServer(mc, player -> {
               if (this.savedDifficulty != null) {
                  player.level().getServer().setDifficulty(this.savedDifficulty, true);
               }

               if (this.shelf != null) {
                  this.shelf.restore();
               }

               return null;
            });
         } catch (Exception var3) {
            throw new IllegalStateException("Could not restore the QA shop shelf and difficulty", var3);
         }
      }
   }

   private static boolean serverCheck(Minecraft mc, Predicate<ServerPlayer> check) {
      try {
         return HageQa.onServer(mc, check::test);
      } catch (Exception var3) {
         throw new RuntimeException(var3);
      }
   }

   private static int serverTick(Minecraft mc) {
      return mc.getSingleplayerServer().getTickCount();
   }

   private static CustomizeScreen screen(Minecraft mc) {
      return (CustomizeScreen)mc.gui.screen();
   }

   private static boolean drawn(Minecraft mc) {
      return mc.gui.screen() instanceof CustomizeScreen screen && screen.drawn();
   }

   private static CloverAppearance stored(Minecraft mc) {
      return ClientAppearances.stored(mc.player.getUUID());
   }

   private static OutfitShop.Item offer(String rarity) {
      return ClientShop.state().offers().stream().filter(item -> item.rarity().equals(rarity)).findFirst().orElseThrow();
   }

   private static boolean paid(WalletState wallet, OutfitShop.Item item, long balance) {
      if (wallet.premium() == balance && wallet.owns(item.id()) && !wallet.history().isEmpty()) {
         WalletState.Entry receipt = wallet.history().getLast();
         return receipt.kind().equals("purchase") && receipt.subject().equals(item.id()) && receipt.amount() == -item.price();
      } else {
         return false;
      }
   }

   private static void checkReceipt(ClientAudit.Script script, String rarity, long balance) {
      script.action(
         "receipt_" + rarity,
         SCREEN,
         0.0F,
         (mc, s) -> {
            OutfitShop.Item item = offer(rarity);
            WalletState wallet = HageQa.onServer(mc, Wallet::state);
            HageQa.result(
               s,
               "purchase_" + rarity,
               paid(wallet, item, balance) && paid(ClientShop.state().wallet(), item, balance),
               "id=" + item.id() + " price=" + item.price() + " remaining=" + wallet.premium()
            );
         }
      );
   }

   private static void buyTier(ClientAudit.Script script, String rarity, long balance) {
      script.action("try_on_" + rarity, SCREEN, 0.0F, (mc, s) -> CustomizeScenario.click(mc, "offer." + offer(rarity).id()));
      script.waitFor("selected_" + rarity, SCREEN, 0.0F, 15.0F, mc -> drawn(mc) && offer(rarity).id().equals(screen(mc).view().liveLook().get("outfit")));
      script.action("ask_" + rarity, SCREEN, 0.0F, (mc, s) -> CustomizeScenario.click(mc, "shop.buy"));
      script.waitFor("ready_" + rarity, SCREEN, 0.0F, 10.0F, mc -> screen(mc).view().shopBuyReady() && drawn(mc));
      if ("mythical".equals(rarity)) {
         script.capture("outfit_shop_mythical_ask", SCREEN, 0.0F);
      }

      script.action("confirm_" + rarity, SCREEN, 0.0F, (mc, s) -> CustomizeScenario.click(mc, "shop.yes"));
      script.waitFor(
         "bought_" + rarity,
         SCREEN,
         0.0F,
         15.0F,
         mc -> "ok".equals(screen(mc).view().shopStep()) && ClientShop.state().wallet().owns(offer(rarity).id()) && drawn(mc)
      );
      checkReceipt(script, rarity, balance);
      script.capture("outfit_shop_bought_" + rarity, SCREEN, 0.0F);
   }

   private void checkHeldOutfit(ClientAudit.Script script, String label, String id, String rarity, int price) {
      script.action(
         "stale_" + label + "_request",
         IN_GAME,
         0.0F,
         (mc, s) -> {
            OutfitShop shop = OutfitShop.get();
            OutfitShop.Item item = shop.item(id);
            this.beforeHeldRequest = HageQa.onServer(mc, Wallet::state);
            HageQa.result(
               s,
               "held_" + label + "_keeps_" + rarity,
               !shop.ids().contains(id)
                  && item != null
                  && rarity.equals(item.rarity())
                  && item.price() == price
                  && shop.offers(List.of(id)).isEmpty()
                  && shop.check(this.beforeHeldRequest, List.of(id), id, price) == OutfitShop.Result.OFF_SHELF,
               "held=" + item
            );
            this.markAnswer = ClientShop.answerVersion();
            this.markTick = serverTick(mc);
            ClientShop.buy(id, price);
         }
      );
      script.waitFor("after_stale_" + label, IN_GAME, 0.0F, 10.0F, mc -> ClientShop.answerVersion() > this.markAnswer && serverTick(mc) >= this.markTick + 15);
      script.action(
         "check_stale_" + label,
         IN_GAME,
         0.0F,
         (mc, s) -> {
            ShopPayloads.Answer answer = ClientShop.answer();
            WalletState wallet = HageQa.onServer(mc, Wallet::state);
            HageQa.result(
               s,
               "stale_" + label + "_refused_uncharged",
               answer != null
                  && id.equals(answer.id())
                  && answer.result() == OutfitShop.Result.OFF_SHELF
                  && this.beforeHeldRequest.premium() == 5000L
                  && this.beforeHeldRequest.equals(wallet)
                  && !wallet.owns(id)
                  && ClientShop.state().wallet().premium() == 5000L
                  && !ClientShop.state().wallet().owns(id),
               "answer=" + answer + " balance=" + wallet.premium() + " owned=" + wallet.owned()
            );
         }
      );
   }

   private static void checkRotation(ClientAudit.Script script) {
      OutfitShop shop = OutfitShop.get();
      HashSet<String> pool = new HashSet<>(shop.ids());
      HashSet<String> seen = new HashSet<>();
      List<Map<String, Integer>> counts = List.of(new TreeMap<>(), new TreeMap<>(), new TreeMap<>());
      List<Map<String, Integer>> targets = List.of(
         Map.of("common", 50, "rare", 50), Map.of("rare", 50, "epic", 50), Map.of("epic", 75, "mythical", 22, "royal", 3)
      );
      int days = 20000;
      long firstDay = 20796L;
      RotationRules.State state = RotationRules.State.before(1876, firstDay);

      for (long day = firstDay; day < firstDay + days; day++) {
         state = RotationRules.advance(state, day, shop);
         List<String> ids = state.shelf();
         if (ids.size() != 3 || new HashSet<>(ids).size() != 3 || !pool.containsAll(ids)) {
            script.fail("Missing, duplicate or unavailable offer on day " + day + " " + ids);
            return;
         }

         seen.addAll(ids);

         for (int slot = 0; slot < ids.size(); slot++) {
            counts.get(slot).merge(shop.item(ids.get(slot)).rarity(), 1, Integer::sum);
         }
      }

      HageQa.result(
         script, "rotation_coverage", seen.equals(pool) && seen.size() == 39, "seed=1876 firstDay=" + firstDay + " days=" + days + " unique=" + seen.size()
      );

      for (int slot = 0; slot < counts.size(); slot++) {
         Map<String, Integer> actual = counts.get(slot);
         Map<String, Integer> expected = targets.get(slot);
         boolean ok = actual.keySet().equals(expected.keySet())
            && expected.entrySet()
               .stream()
               .allMatch(
                  entry -> Math.abs(actual.get(entry.getKey()).intValue() * 100.0 / days - entry.getValue().intValue()) <= (entry.getValue() == 3 ? 0.6 : 1.5)
               );
         HageQa.result(script, "rotation_slot_" + (slot + 1), ok, "days=" + days + " counts=" + actual);
      }
   }

   private static boolean wardrobePage(Minecraft mc, int page) {
      CustomizeView view = screen(mc).view();
      if (drawn(mc) && "wardrobe".equals(view.shopView()) && view.layers().size() == 1) {
         List<String> expected = OutfitShop.get().ids().stream().filter(ClientShop.state().wallet()::owns).toList();
         List<String> visible = view.layers().getFirst().cells().stream().map(c -> c.option()).toList();
         return expected.size() == 5 && visible.equals(page == 1 ? expected.subList(0, 4) : expected.subList(4, 5));
      } else {
         return false;
      }
   }

   @Override
   public void build(ClientAudit.Script script) {
      script.waitFor("shop_arrival", ANY, 0.0F, 35.0F, mc -> {
         Screen screen = mc.gui.screen();
         if (screen instanceof DeathScreen) {
            return true;
         } else {
            if (screen instanceof RelicChoiceScreen || screen instanceof QuestMonthScreen) {
               screen.onClose();
            }

            return screen == null && mc.player != null && mc.player.isAlive() && mc.player.tickCount >= 20;
         }
      });
      script.action("shop_peaceful", IN_GAME, 0.0F, (mc, s) -> HageQa.onServer(mc, player -> {
         MinecraftServer server = player.level().getServer();
         this.savedDifficulty = server.getWorldData().getDifficulty();
         server.setDifficulty(Difficulty.PEACEFUL, true);
         return null;
      }));
      script.command("shop_flat_ground", IN_GAME, 0.1F, "execute in minecraft:overworld run tp @a 16.5 -60 16.5 0 10");
      script.action("simulate_weighted_days", IN_GAME, 0.0F, (mc, s) -> checkRotation(s));
      script.command("seals_reset", IN_GAME, 0.8F, "clover seals set @p 0");
      script.waitFor("seals_reset_applied", IN_GAME, 0.0F, 10.0F, mc -> serverCheck(mc, sp -> Wallet.premium(sp) == 0L));
      script.command("seals_grant", IN_GAME, 0.0F, "clover seals grant @p 5000");
      script.waitFor("seals_grant_applied", IN_GAME, 0.0F, 10.0F, mc -> serverCheck(mc, sp -> Wallet.premium(sp) == 5000L));
      script.command("seals_take", IN_GAME, 0.0F, "clover seals take @p 1000");
      script.waitFor("seals_take_applied", IN_GAME, 0.0F, 10.0F, mc -> serverCheck(mc, sp -> Wallet.premium(sp) == 4000L));
      script.command("seals_set", IN_GAME, 0.0F, "clover seals set @p 5000");
      script.waitFor("seals_set_applied", IN_GAME, 0.0F, 10.0F, mc -> serverCheck(mc, sp -> Wallet.premium(sp) == 5000L));
      script.command("seals_balance", IN_GAME, 0.0F, "clover seals balance @p");
      script.action("verify_wallet_and_reset_owned", IN_GAME, 0.2F, (mc, s) -> {
         this.shelf = HageQa.onServer(mc, ShopShelfQa::stage);
         String baseOutfit = Customization.get().startingLook().outfit();
         long bal = HageQa.onServer(mc, sp -> {
            long premium = Wallet.premium(sp);
            WalletState cur = Wallet.state(sp);
            if (!cur.owned().isEmpty()) {
               sp.setData(CloverAttachments.WALLET, new WalletState(5000L, 0L, List.of(), cur.history(), cur.references()));
            }

            CloverAppearance app = CloverAppearances.stored(sp);
            if (!baseOutfit.equals(app.outfit())) {
               CloverAppearances.set(sp, app.with("outfit", baseOutfit));
            }

            return premium;
         });
         HageQa.result(s, "seals_commands_set_balance_5000", bal == 5000L, "balance=" + bal);
         this.initialOutfit = baseOutfit;
         ClientShop.request();
      });
      script.waitFor(
         "shop_synced",
         IN_GAME,
         0.0F,
         15.0F,
         mc -> ClientShop.state() != null
            && ClientShop.state().offers().size() == OutfitShop.get().slots()
            && ClientShop.state().offers().stream().map(OutfitShop.Item::id).toList().equals(this.shelf.first())
            && ClientShop.state().wallet().premium() == 5000L
            && ClientShop.state().wallet().owned().isEmpty()
            && this.initialOutfit.equals(stored(mc).outfit())
      );
      script.action(
         "check_first_shelf",
         IN_GAME,
         0.0F,
         (mc, s) -> {
            this.royalOffer = offer("royal");
            this.rareOffer = offer("rare");
            this.epicOffer = offer("epic");
            HageQa.result(
               s,
               "outfit_prices",
               "julius".equals(this.royalOffer.id()) && this.royalOffer.price() == 3600 && this.rareOffer.price() == 800 && this.epicOffer.price() == 1200,
               ClientShop.state().offers().toString()
            );
            OutfitShop shop = OutfitShop.get();
            List<String> pool = shop.ids();
            List<OutfitShop.Item> daily = ClientShop.state().offers();
            OutfitShop.Item mars = shop.item("mars_diamond_kingdom");
            OutfitShop.Item vanessa = shop.item("vanessa_black_bulls");
            OutfitShop.Item sol = shop.item("sol_blue_rose");
            WalletState wallet = HageQa.onServer(mc, Wallet::state);
            HageQa.result(
               s,
               "sol_epic_price",
               sol != null
                  && pool.contains(sol.id())
                  && "epic".equals(sol.rarity())
                  && sol.price() == 1200
                  && shop.check(wallet, List.of(sol.id()), sol.id(), 800) == OutfitShop.Result.PRICE_CHANGED,
               "sol=" + sol
            );
            List<String> zombies = List.of("rades_zombie_olive", "rades_zombie_yoke");
            HageQa.result(
               s,
               "rades_zombies_unavailable",
               shop.offers(zombies).isEmpty() && zombies.stream().allMatch(id -> shop.check(wallet, zombies, id, 800) == OutfitShop.Result.UNKNOWN),
               zombies.toString()
            );
            HageQa.result(
               s,
               "active_outfit_pool",
               pool.size() == 39
                  && daily.size() == 3
                  && daily.stream().allMatch(item -> pool.contains(item.id()))
                  && pool.stream().noneMatch(id -> id.startsWith("rades_"))
                  && mars != null
                  && pool.contains(mars.id())
                  && "mythical".equals(mars.rarity())
                  && mars.price() == 2000
                  && vanessa != null
                  && pool.contains(vanessa.id())
                  && "mythical".equals(vanessa.rarity())
                  && vanessa.price() == 2000,
               "pool=" + pool.size() + " daily=" + daily.size() + " available=" + mars + ", " + vanessa
            );
         }
      );
      this.checkHeldOutfit(script, "wraith", "jimmy_wraith", "mythical", 2000);
      this.checkHeldOutfit(script, "rades", "rades_midnight_sun", "rare", 800);
      script.action("forged_unknown", IN_GAME, 0.0F, (mc, s) -> {
         this.markTick = serverTick(mc);
         ClientPacketDistributor.sendToServer(new ShopPayloads.Buy("unknown_qa_outfit", 400), new CustomPacketPayload[0]);
      });
      script.waitFor("after_forged_unknown", IN_GAME, 0.0F, 10.0F, mc -> serverTick(mc) >= this.markTick + 15);
      script.check("unknown_refused", IN_GAME, 0.0F, mc -> ClientShop.answer() != null && ClientShop.answer().result() == OutfitShop.Result.UNKNOWN);
      script.action("forged_wrong_price", IN_GAME, 0.0F, (mc, s) -> {
         this.markTick = serverTick(mc);
         ClientPacketDistributor.sendToServer(new ShopPayloads.Buy(this.royalOffer.id(), 1), new CustomPacketPayload[0]);
      });
      script.waitFor("after_forged_price", IN_GAME, 0.0F, 10.0F, mc -> serverTick(mc) >= this.markTick + 15);
      script.check(
         "forged_buys_refused",
         IN_GAME,
         0.0F,
         mc -> ClientShop.answer() != null
            && ClientShop.answer().result() == OutfitShop.Result.PRICE_CHANGED
            && serverCheck(mc, sp -> Wallet.premium(sp) == 5000L && Wallet.state(sp).owned().isEmpty())
      );
      script.action("open_edit", IN_GAME, 0.0F, (mc, s) -> CustomizeScreen.openEdit());
      script.waitFor("edit_drawn", SCREEN, 0.2F, 30.0F, OutfitShopScenario::drawn);
      script.action(
         "click_outfits_tab",
         SCREEN,
         0.0F,
         (mc, s) -> {
            HageQa.result(
               s,
               "edit_has_outfits_tab",
               screen(mc).view().regions().stream().anyMatch(r -> r.id().equals("tab.outfits")),
               screen(mc).view().regions().toString()
            );
            CustomizeScenario.click(mc, "tab.outfits");
         }
      );
      script.waitFor("shelf_drawn", SCREEN, 0.0F, 30.0F, mc -> drawn(mc) && screen(mc).view().inShop());
      script.action(
         "full_player_outfits",
         SCREEN,
         0.0F,
         (mc, s) -> {
            CharacterStyle style = AppearanceTextures.loadedStyle(AppearanceCatalog.get().defaultVariant());
            List<String> ids = OutfitShop.get().items().stream().filter(i -> i.kind().equals("outfit")).map(OutfitShop.Item::id).toList();
            List<String> incomplete = new ArrayList<>();

            for (String id : ids) {
               CloverAppearance look = ClientAppearances.withRaceLook(stored(mc).with("outfit", id), mc.player.getUUID());
               List<CharacterStyle.TextureDef> layers = style.textures(look.choices(), look.shopCut());
               if (!id.equals(look.outfit())
                  || look.shopCut()
                  || !layers.equals(style.textures(look.choices()))
                  || layers.stream().noneMatch(layer -> "outfit".equals(layer.id()) && !layer.geo().startsWith("shop/"))) {
                  incomplete.add(id);
               }
            }

            HageQa.result(s, "complete_player_outfits", ids.size() == 41 && incomplete.isEmpty(), "checked=" + ids.size() + " incomplete=" + incomplete);
         }
      );
      script.capture("outfit_shop_shelf", SCREEN, 0.0F);
      script.action("resize_1080", SCREEN, 0.0F, (mc, s) -> {
         Window w = mc.getWindow();
         this.windowW = w.getScreenWidth();
         this.windowH = w.getScreenHeight();
         this.markTick = serverTick(mc);
         CloverTexelFrame.setQaMonitorHeight(1080);
         GLFW.glfwSetWindowSize(w.handle(), 1920, 1080);
      });
      script.waitFor(
         "fit_1080",
         SCREEN,
         0.0F,
         10.0F,
         mc -> mc.getWindow().getWidth() == 1920 && mc.getWindow().getHeight() == 1080 && serverTick(mc) >= this.markTick + 4 && drawn(mc)
      );
      script.action("check_1080_texel_and_bounds", SCREEN, 0.0F, (mc, s) -> {
         Window w = mc.getWindow();
         CustomizeView v = screen(mc).view();
         int t = v.texel();
         s.log("1080p window=" + w.getWidth() + "x" + w.getHeight() + " texel=" + t + " sheet=" + v.sheetW() + "x" + v.sheetH());
         HageQa.result(s, "1080p_texel_2", t == 2, "texel=" + t);
         checkBounds(v, s, "1920x1080");
      });
      script.capture("outfit_shop_1080_shelf", SCREEN, 0.0F);
      script.action("try_on_1080", SCREEN, 0.0F, (mc, s) -> CustomizeScenario.click(mc, "offer." + this.royalOffer.id()));
      script.waitFor("try_on_1080_drawn", SCREEN, 0.0F, 15.0F, mc -> drawn(mc) && this.royalOffer.id().equals(screen(mc).view().liveLook().get("outfit")));
      script.capture("outfit_shop_1080_try_on", SCREEN, 0.0F);
      script.action("ask_1080", SCREEN, 0.0F, (mc, s) -> CustomizeScenario.click(mc, "shop.buy"));
      script.waitFor("ask_1080_ready", SCREEN, 0.0F, 10.0F, mc -> screen(mc).view().shopBuyReady() && drawn(mc));
      script.check(
         "outfit_ask_mana_essence",
         SCREEN,
         0.0F,
         mc -> "ask".equals(screen(mc).view().shopStep())
            && this.royalOffer.id().equals(screen(mc).view().shopSelected())
            && "Mana Essence".equals(I18n.get("blockclover.economy.premium", new Object[0]))
      );
      script.capture("outfit_shop_1080_ask", SCREEN, 0.0F);
      script.action("reset_after_1080", SCREEN, 0.0F, (mc, s) -> {
         screen(mc).keyPressed(new KeyEvent(256, 0, 0));
         CustomizeScenario.click(mc, "tab.clothing");
      });
      script.waitFor("clothing_after_1080", SCREEN, 0.0F, 10.0F, mc -> "clothing".equals(screen(mc).view().tab()) && drawn(mc));
      script.action("back_to_shelf_for_4k", SCREEN, 0.0F, (mc, s) -> CustomizeScenario.click(mc, "tab.outfits"));
      script.waitFor("shelf_for_4k", SCREEN, 0.0F, 10.0F, mc -> screen(mc).view().inShop() && screen(mc).view().shopSelected() == null && drawn(mc));
      script.action("resize_4k", SCREEN, 0.0F, (mc, s) -> {
         this.markTick = serverTick(mc);
         CloverTexelFrame.setQaMonitorHeight(2160);
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), 3840, 2160);
      });
      script.waitFor(
         "fit_4k",
         SCREEN,
         0.0F,
         10.0F,
         mc -> mc.getWindow().getWidth() >= 3800
            && mc.getWindow().getHeight() >= 2000
            && screen(mc).view().texel() == 4
            && serverTick(mc) >= this.markTick + 4
            && drawn(mc)
      );
      script.action("check_4k_texel_and_bounds", SCREEN, 0.0F, (mc, s) -> {
         Window w = mc.getWindow();
         CustomizeView v = screen(mc).view();
         int t = v.texel();
         s.log("4K window=" + w.getWidth() + "x" + w.getHeight() + " texel=" + t + " sheet=" + v.sheetW() + "x" + v.sheetH());
         HageQa.result(s, "4k_texel_4", t == 4, "window=" + w.getWidth() + "x" + w.getHeight() + " texel=" + t);
         checkBounds(v, s, "4K");
      });
      script.capture("outfit_shop_4k_shelf", SCREEN, 0.0F);
      script.action("try_on_4k", SCREEN, 0.0F, (mc, s) -> CustomizeScenario.click(mc, "offer." + this.royalOffer.id()));
      script.waitFor("try_on_4k_drawn", SCREEN, 0.0F, 15.0F, mc -> drawn(mc) && this.royalOffer.id().equals(screen(mc).view().liveLook().get("outfit")));
      script.capture("outfit_shop_4k_try_on", SCREEN, 0.0F);
      script.action("ask_4k", SCREEN, 0.0F, (mc, s) -> CustomizeScenario.click(mc, "shop.buy"));
      script.waitFor("ask_4k_ready", SCREEN, 0.0F, 10.0F, mc -> screen(mc).view().shopBuyReady() && drawn(mc));
      script.capture("outfit_shop_4k_ask", SCREEN, 0.0F);
      script.action("restore_after_4k", SCREEN, 0.0F, (mc, s) -> {
         screen(mc).keyPressed(new KeyEvent(256, 0, 0));
         CustomizeScenario.click(mc, "tab.clothing");
         this.markTick = serverTick(mc);
         CloverTexelFrame.clearQaMonitorHeight();
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), this.windowW, this.windowH);
      });
      script.waitFor(
         "restored_after_4k",
         SCREEN,
         0.0F,
         10.0F,
         mc -> mc.getWindow().getScreenWidth() == this.windowW
            && mc.getWindow().getScreenHeight() == this.windowH
            && serverTick(mc) >= this.markTick + 3
            && drawn(mc)
      );
      script.action("reopen_outfits_720", SCREEN, 0.0F, (mc, s) -> CustomizeScenario.click(mc, "tab.outfits"));
      script.waitFor("outfits_720_ready", SCREEN, 0.0F, 10.0F, mc -> screen(mc).view().inShop() && screen(mc).view().shopSelected() == null && drawn(mc));
      script.action("open_empty_wardrobe", SCREEN, 0.0F, (mc, s) -> CustomizeScenario.click(mc, "view.wardrobe"));
      script.waitFor(
         "empty_wardrobe_drawn",
         SCREEN,
         0.0F,
         15.0F,
         mc -> drawn(mc) && "wardrobe".equals(screen(mc).view().shopView()) && screen(mc).view().layers().isEmpty()
      );
      script.capture("outfit_shop_wardrobe_empty", SCREEN, 0.0F);
      script.action("return_to_shelf", SCREEN, 0.0F, (mc, s) -> CustomizeScenario.click(mc, "view.shop"));
      script.waitFor("shelf_returned", SCREEN, 0.0F, 15.0F, mc -> drawn(mc) && "shop".equals(screen(mc).view().shopView()));
      script.action("try_on_first", SCREEN, 0.0F, (mc, s) -> CustomizeScenario.click(mc, "offer." + this.royalOffer.id()));
      script.waitFor("try_on_drawn", SCREEN, 0.0F, 30.0F, mc -> drawn(mc) && this.royalOffer.id().equals(screen(mc).view().liveLook().get("outfit")));
      script.check("try_on_is_visual_only", SCREEN, 0.0F, mc -> {
         CustomizeView v = screen(mc).view();
         return this.royalOffer.id().equals(v.liveLook().get("outfit")) && this.initialOutfit.equals(v.look().get("outfit")) && !v.canConfirm();
      });
      script.capture("outfit_shop_try_on", SCREEN, 0.0F);
      script.action("turn_side", SCREEN, 0.0F, (mc, s) -> CustomizeScenario.click(mc, "turn.r"));
      script.waitFor("side_settled", SCREEN, 0.0F, 10.0F, mc -> {
         double yaw = screen(mc).view().liveView().yaw();
         return yaw > 1.2 && yaw < 1.27 && drawn(mc);
      });
      script.capture("outfit_shop_try_on_side", SCREEN, 0.0F);
      script.action("turn_royal_back", SCREEN, 0.0F, (mc, s) -> {
         CustomizeScenario.click(mc, "turn.r");
         CustomizeScenario.click(mc, "turn.r");
      });
      script.waitFor("back_settled", SCREEN, 0.0F, 10.0F, mc -> Math.abs(screen(mc).view().liveView().yaw() - 2.806194490192345) < 0.03 && drawn(mc));
      script.capture("outfit_shop_royal_back", SCREEN, 0.0F);
      script.action("turn_front", SCREEN, 0.0F, (mc, s) -> {
         for (int i = 0; i < 3; i++) {
            CustomizeScenario.click(mc, "turn.l");
         }
      });
      script.waitFor("front_settled", SCREEN, 0.0F, 10.0F, mc -> {
         double yaw = screen(mc).view().liveView().yaw();
         return yaw > 0.42 && yaw < 0.48 && drawn(mc);
      });
      script.action("open_ask", SCREEN, 0.0F, (mc, s) -> {
         this.markTick = serverTick(mc);
         CustomizeScenario.click(mc, "shop.buy");
      });
      script.waitFor(
         "ask_shown",
         SCREEN,
         0.0F,
         5.0F,
         mc -> "ask".equals(screen(mc).view().shopStep()) && screen(mc).view().regions().stream().anyMatch(r -> r.id().equals("shop.yes"))
      );
      script.action("early_burst_1", SCREEN, 0.0F, (mc, s) -> {
         this.markNanos = Util.getNanos();
         CustomizeScenario.click(mc, "shop.yes");
      });
      script.waitFor("wait_burst_500ms", SCREEN, 0.0F, 5.0F, mc -> Util.getNanos() - this.markNanos >= 520000000L);
      script.check("still_held_at_500ms", SCREEN, 0.0F, mc -> "ask".equals(screen(mc).view().shopStep()) && !screen(mc).view().shopBuyReady());
      script.action("early_burst_2", SCREEN, 0.0F, (mc, s) -> CustomizeScenario.click(mc, "shop.yes"));
      script.check(
         "burst_never_buys",
         SCREEN,
         0.0F,
         mc -> "ask".equals(screen(mc).view().shopStep())
            && !screen(mc).view().shopBuyReady()
            && serverCheck(mc, sp -> Wallet.premium(sp) == 5000L && !Wallet.state(sp).owns(this.royalOffer.id()))
      );
      script.capture("outfit_shop_ask_held", SCREEN, 0.0F);
      script.action("escape_ask", SCREEN, 0.0F, (mc, s) -> screen(mc).keyPressed(new KeyEvent(256, 0, 0)));
      script.check(
         "escape_returns_to_view",
         SCREEN,
         0.0F,
         mc -> mc.gui.screen() instanceof CustomizeScreen && "view".equals(screen(mc).view().shopStep()) && serverCheck(mc, sp -> Wallet.premium(sp) == 5000L)
      );
      script.action("open_ask_2", SCREEN, 0.0F, (mc, s) -> CustomizeScenario.click(mc, "shop.buy"));
      script.waitFor("ask_ready", SCREEN, 0.0F, 10.0F, mc -> screen(mc).view().shopBuyReady() && drawn(mc));
      script.capture("outfit_shop_ask_ready", SCREEN, 0.0F);
      script.action("confirm_buy", SCREEN, 0.0F, (mc, s) -> {
         this.markTick = serverTick(mc);
         CustomizeScenario.click(mc, "shop.yes");
      });
      script.waitFor(
         "purchase_complete",
         SCREEN,
         0.0F,
         15.0F,
         mc -> "ok".equals(screen(mc).view().shopStep())
            && ClientShop.state().wallet().owns(this.royalOffer.id())
            && serverCheck(mc, sp -> Wallet.state(sp).owns(this.royalOffer.id()) && Wallet.premium(sp) == 5000L - this.royalOffer.price())
            && drawn(mc)
      );
      checkReceipt(script, "royal", 1400L);
      script.capture("outfit_shop_bought", SCREEN, 0.0F);
      script.waitFor("cooldown_before_double_buy", SCREEN, 0.0F, 10.0F, mc -> serverTick(mc) >= this.markTick + 15);
      script.action("double_buy_packet", SCREEN, 0.0F, (mc, s) -> {
         this.markTick = serverTick(mc);
         ClientPacketDistributor.sendToServer(new ShopPayloads.Buy(this.royalOffer.id(), this.royalOffer.price()), new CustomPacketPayload[0]);
      });
      script.waitFor("after_double_buy", SCREEN, 0.0F, 10.0F, mc -> serverTick(mc) >= this.markTick + 15);
      script.check("no_double_charge", SCREEN, 0.0F, mc -> serverCheck(mc, sp -> Wallet.premium(sp) == 5000L - this.royalOffer.price()));
      script.action("equip_bought", SCREEN, 0.0F, (mc, s) -> CustomizeScenario.click(mc, "shop.equip"));
      script.waitFor(
         "equip_drawn",
         SCREEN,
         0.0F,
         15.0F,
         mc -> drawn(mc) && this.royalOffer.id().equals(screen(mc).view().look().get("outfit")) && screen(mc).view().canConfirm()
      );
      script.capture("outfit_shop_equipped", SCREEN, 0.0F);
      script.action("open_wardrobe", SCREEN, 0.0F, (mc, s) -> CustomizeScenario.click(mc, "view.wardrobe"));
      script.waitFor(
         "wardrobe_drawn",
         SCREEN,
         0.0F,
         15.0F,
         mc -> drawn(mc)
            && "wardrobe".equals(screen(mc).view().shopView())
            && screen(mc).view().layers().getFirst().cells().stream().anyMatch(c -> c.option().equals(this.royalOffer.id()))
      );
      script.capture("outfit_shop_wardrobe", SCREEN, 0.0F);
      script.action("open_clothing", SCREEN, 0.0F, (mc, s) -> CustomizeScenario.click(mc, "tab.clothing"));
      script.waitFor(
         "clothing_drawn",
         SCREEN,
         0.0F,
         15.0F,
         mc -> drawn(mc)
            && "clothing".equals(screen(mc).view().tab())
            && screen(mc).view().layers().getFirst().cells().stream().anyMatch(c -> c.option().equals(this.royalOffer.id()))
      );
      script.capture("outfit_shop_clothing_owned", SCREEN, 0.0F);
      script.action("back_to_shop_refusals", SCREEN, 0.0F, (mc, s) -> CustomizeScenario.click(mc, "tab.outfits"));
      script.waitFor("shop_for_refusals", SCREEN, 0.0F, 15.0F, mc -> drawn(mc) && screen(mc).view().inShop());
      script.action("select_second_for_busy", SCREEN, 0.0F, (mc, s) -> CustomizeScenario.click(mc, "offer." + this.rareOffer.id()));
      script.waitFor("second_selected", SCREEN, 0.0F, 15.0F, mc -> drawn(mc) && this.rareOffer.id().equals(screen(mc).view().shopSelected()));
      script.action("open_ask_busy", SCREEN, 0.0F, (mc, s) -> CustomizeScenario.click(mc, "shop.buy"));
      script.waitFor("ask_busy_ready", SCREEN, 0.0F, 10.0F, mc -> screen(mc).view().shopBuyReady() && drawn(mc));
      script.action("arm_server_cooldown", SCREEN, 0.0F, (mc, s) -> {
         this.markAnswer = ClientShop.answerVersion();
         ClientPacketDistributor.sendToServer(new ShopPayloads.Buy("unknown_qa_outfit", 1), new CustomPacketPayload[0]);
      });
      script.waitFor("cooldown_armed", SCREEN, 0.0F, 5.0F, mc -> ClientShop.answerVersion() > this.markAnswer);
      script.action("buy_while_busy", SCREEN, 0.0F, (mc, s) -> {
         this.markTick = serverTick(mc);
         CustomizeScenario.click(mc, "shop.yes");
      });
      script.waitFor("refused_busy_shown", SCREEN, 0.0F, 10.0F, mc -> "busy".equals(screen(mc).view().shopStep()) && drawn(mc));
      script.check(
         "refused_busy_uncharged",
         SCREEN,
         0.0F,
         mc -> serverCheck(mc, sp -> Wallet.premium(sp) == 5000L - this.royalOffer.price() && !Wallet.state(sp).owns(this.rareOffer.id()))
      );
      script.capture("outfit_shop_refused_busy", SCREEN, 0.0F);
      script.waitFor("cooldown_before_owned_refusal", SCREEN, 0.0F, 10.0F, mc -> serverTick(mc) >= this.markTick + 15);
      script.action("open_ask_owned", SCREEN, 0.0F, (mc, s) -> CustomizeScenario.click(mc, "shop.buy"));
      script.waitFor("ask_owned_ready", SCREEN, 0.0F, 10.0F, mc -> screen(mc).view().shopBuyReady() && drawn(mc));
      script.action("stage_owned_race_and_buy", SCREEN, 0.0F, (mc, s) -> {
         this.beforeRace = HageQa.onServer(mc, sp -> {
            WalletState cur = Wallet.state(sp);
            List<String> nextOwned = new ArrayList<>(cur.owned());
            if (!nextOwned.contains(this.rareOffer.id())) {
               nextOwned.add(this.rareOffer.id());
            }

            sp.setData(CloverAttachments.WALLET, new WalletState(cur.premium(), cur.yule(), nextOwned, cur.history(), cur.references()));
            return cur;
         });
         CustomizeScenario.click(mc, "shop.yes");
      });
      script.waitFor("refused_owned_shown", SCREEN, 0.0F, 10.0F, mc -> "owned".equals(screen(mc).view().shopStep()) && drawn(mc));
      script.check("refused_owned_uncharged", SCREEN, 0.0F, mc -> serverCheck(mc, sp -> Wallet.premium(sp) == 5000L - this.royalOffer.price()));
      script.capture("outfit_shop_refused_owned", SCREEN, 0.0F);
      script.action("clear_simulated_ownership", SCREEN, 0.0F, (mc, s) -> HageQa.onServer(mc, sp -> {
         sp.setData(CloverAttachments.WALLET, this.beforeRace);
         return null;
      }));
      script.command("set_low_seals", SCREEN, 0.0F, "clover seals set @p 100");
      script.waitFor("low_seals_synced", SCREEN, 0.0F, 10.0F, mc -> ClientShop.state() != null && ClientShop.state().wallet().premium() == 100L);
      script.action("select_unowned_poor", SCREEN, 0.0F, (mc, s) -> CustomizeScenario.click(mc, "offer." + this.epicOffer.id()));
      script.waitFor(
         "poor_drawn",
         SCREEN,
         0.0F,
         15.0F,
         mc -> drawn(mc)
            && this.epicOffer.id().equals(screen(mc).view().shopSelected())
            && screen(mc).view().regions().stream().anyMatch(r -> r.id().equals("shop.store"))
            && screen(mc).view().regions().stream().noneMatch(r -> r.id().equals("shop.buy") || r.id().equals("shop.yes"))
      );
      script.capture("outfit_shop_poor", SCREEN, 0.0F);
      script.action("resize_854", SCREEN, 0.0F, (mc, s) -> {
         this.markTick = serverTick(mc);
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), 854, 480);
      });
      script.waitFor(
         "fit_854",
         SCREEN,
         0.0F,
         10.0F,
         mc -> mc.getWindow().getWidth() == 854 && mc.getWindow().getHeight() == 480 && serverTick(mc) >= this.markTick + 3 && drawn(mc)
      );
      script.action("check_854_bounds", SCREEN, 0.0F, (mc, s) -> checkBounds(screen(mc).view(), s, "854x480"));
      script.capture("outfit_shop_854", SCREEN, 0.0F);
      script.action("restore_window", SCREEN, 0.0F, (mc, s) -> GLFW.glfwSetWindowSize(mc.getWindow().handle(), this.windowW, this.windowH));
      script.waitFor(
         "window_restored",
         SCREEN,
         0.0F,
         10.0F,
         mc -> mc.getWindow().getScreenWidth() == this.windowW && mc.getWindow().getScreenHeight() == this.windowH && drawn(mc)
      );
      script.action("confirm_equipped_outfit", SCREEN, 0.0F, (mc, s) -> CustomizeScenario.click(mc, "confirm"));
      script.waitFor("returned_to_sheet", ANY, 0.0F, 10.0F, mc -> mc.gui.screen() instanceof CloverStatSheetScreen);
      script.check("confirmed_shop_outfit_saved", SHEET, 0.3F, mc -> {
         CloverAppearance worn = ClientAppearances.effective(mc.player.getUUID());
         return this.royalOffer.id().equals(stored(mc).outfit()) && this.royalOffer.id().equals(worn.outfit()) && !worn.shopCut();
      });
      script.action("close_sheet", SHEET, 0.5F, (mc, s) -> mc.gui.setScreen(null));
      script.command("kill_player", IN_GAME, 0.4F, "kill @a");
      script.waitFor("dead_screen", ANY, 0.0F, 10.0F, mc -> mc.gui.screen() instanceof DeathScreen);
      script.action("respawn_player", DeathScreen.class, 0.4F, (mc, s) -> mc.player.respawn());
      script.waitFor("respawned", ANY, 0.0F, 20.0F, mc -> mc.player.isAlive() && !(mc.gui.screen() instanceof DeathScreen));
      script.command("shop_flat_ground_after_respawn", IN_GAME, 0.1F, "execute in minecraft:overworld run tp @a 16.5 -60 16.5 0 10");
      script.check(
         "wallet_and_outfit_survive_death",
         IN_GAME,
         0.6F,
         mc -> serverCheck(mc, sp -> Wallet.state(sp).owns(this.royalOffer.id()) && Wallet.premium(sp) == 100L)
            && this.royalOffer.id().equals(stored(mc).outfit())
      );
      script.command("grant_for_spectator_test", ANY, 0.0F, "clover seals set @p 5000");
      script.waitFor("spectator_seals_ready", ANY, 0.0F, 10.0F, mc -> serverCheck(mc, sp -> Wallet.premium(sp) == 5000L));
      script.command("enter_spectator", ANY, 0.0F, "gamemode spectator @a");
      script.waitFor("is_spectator", ANY, 0.0F, 10.0F, mc -> serverCheck(mc, Player::isSpectator));
      script.action("spectator_buy_attempt", ANY, 0.0F, (mc, s) -> {
         this.markTick = serverTick(mc);
         ClientPacketDistributor.sendToServer(new ShopPayloads.Buy(this.epicOffer.id(), this.epicOffer.price()), new CustomPacketPayload[0]);
      });
      script.waitFor("after_spectator_buy", ANY, 0.0F, 10.0F, mc -> serverTick(mc) >= this.markTick + 15);
      script.check("spectator_buy_refused", ANY, 0.0F, mc -> serverCheck(mc, sp -> Wallet.premium(sp) == 5000L && !Wallet.state(sp).owns(this.epicOffer.id())));
      script.command("restore_survival", ANY, 0.0F, "gamemode survival @a");
      script.waitFor("survival_restored", IN_GAME, 0.0F, 10.0F, mc -> serverCheck(mc, sp -> !sp.isSpectator()));
      script.command("remaining_exact_funds", IN_GAME, 0.0F, "clover seals set @p 4400");
      script.waitFor(
         "remaining_funds_synced",
         IN_GAME,
         0.0F,
         10.0F,
         mc -> ClientShop.state().wallet().premium() == 4400L && ClientShop.state().wallet().owned().equals(List.of(this.royalOffer.id()))
      );
      script.action("reopen_edit", IN_GAME, 0.0F, (mc, s) -> CustomizeScreen.openEdit());
      script.waitFor("reopened_edit_drawn", SCREEN, 0.0F, 30.0F, OutfitShopScenario::drawn);
      script.action("reopen_shop", SCREEN, 0.0F, (mc, s) -> CustomizeScenario.click(mc, "tab.outfits"));
      script.waitFor("reopened_shop_drawn", SCREEN, 0.0F, 30.0F, mc -> drawn(mc) && screen(mc).view().inShop());
      buyTier(script, "rare", 3600L);
      buyTier(script, "epic", 2400L);
      script.action("turn_daily_shelf", SCREEN, 0.0F, (mc, s) -> HageQa.onServer(mc, player -> {
         this.shelf.nextDay(player);
         return null;
      }));
      script.waitFor(
         "shelf_rolled",
         SCREEN,
         0.0F,
         15.0F,
         mc -> drawn(mc)
            && "rolled".equals(screen(mc).view().shopStep())
            && ClientShop.state().offers().size() == 3
            && ClientShop.state().offers().stream().allMatch(item -> screen(mc).view().regions().stream().anyMatch(r -> r.id().equals("offer." + item.id())))
      );
      script.action(
         "check_second_shelf",
         SCREEN,
         0.0F,
         (mc, s) -> {
            List<OutfitShop.Item> offers = ClientShop.state().offers();
            OutfitShop.Item common = offers.getFirst();
            OutfitShop.Item mythical = offers.getLast();
            HageQa.result(
               s,
               "rotated_prices",
               offers.size() == 3
                  && "common".equals(common.rarity())
                  && common.price() == 400
                  && "mythical".equals(mythical.rarity())
                  && mythical.price() == 2000
                  && offers.stream().noneMatch(item -> this.shelf.first().contains(item.id())),
               offers.toString()
            );
         }
      );
      script.capture("outfit_shop_day_two", SCREEN, 0.0F);
      buyTier(script, "mythical", 400L);
      buyTier(script, "common", 0L);
      script.check(
         "all_five_owned",
         SCREEN,
         0.0F,
         mc -> {
            List<String> owned = ClientShop.state().wallet().owned();
            return owned.size() == 5
               && owned.containsAll(this.shelf.first())
               && owned.contains(offer("common").id())
               && owned.contains(offer("mythical").id())
               && serverCheck(mc, sp -> Wallet.premium(sp) == 0L && Wallet.state(sp).owned().equals(owned));
         }
      );
      script.action("all_tiers_wardrobe", SCREEN, 0.0F, (mc, s) -> CustomizeScenario.click(mc, "view.wardrobe"));
      script.waitFor("wardrobe_page_1_drawn", SCREEN, 0.0F, 15.0F, mc -> wardrobePage(mc, 1));
      script.capture("outfit_shop_wardrobe_page_1", SCREEN, 0.0F);
      script.action("next_wardrobe_page", SCREEN, 0.0F, (mc, s) -> CustomizeScenario.click(mc, "page.wardrobe.1"));
      script.waitFor("wardrobe_page_2_drawn", SCREEN, 0.0F, 15.0F, mc -> wardrobePage(mc, 2));
      script.capture("outfit_shop_wardrobe_page_2", SCREEN, 0.0F);
      script.done(SCREEN, 0.0F);
   }

   private static void checkBounds(CustomizeView v, ClientAudit.Script s, String label) {
      List<StatSheetLayout.Region> cards = v.regions()
         .stream()
         .filter(rx -> rx.id().startsWith("offer."))
         .sorted(Comparator.comparingInt(StatSheetLayout.Region::x))
         .toList();
      List<String> expected = ClientShop.state().offers().stream().map(i -> "offer." + i.id()).toList();
      HageQa.result(
         s,
         "three_offer_cards_" + label,
         cards.size() == 3
            && cards.stream().map(StatSheetLayout.Region::id).toList().equals(expected)
            && cards.get(0).x() + cards.get(0).w() <= cards.get(1).x()
            && cards.get(1).x() + cards.get(1).w() <= cards.get(2).x(),
         cards.toString()
      );

      for (StatSheetLayout.Region r : v.regions()) {
         if (r.x() < 0 || r.y() < 0 || r.x() + r.w() > v.sheetW() || r.y() + r.h() > v.sheetH()) {
            s.fail(label + " shop region clipped: " + r);
         }
      }
   }
}
