package com.blockclover.client.qa.scenario;

import com.blockclover.client.farming.ClientFarming;
import com.blockclover.client.farming.KitchenInput;
import com.blockclover.client.farming.kitchen.KitchenCooks;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.farming.CloverFarming;
import com.blockclover.farming.FarmBasket;
import com.blockclover.farming.FarmGoods;
import com.blockclover.farming.FarmSites;
import com.blockclover.farming.kitchen.KitchenParts;
import com.blockclover.farming.kitchen.KitchenPlan;
import com.blockclover.network.KitchenActPayload;
import com.blockclover.registry.CloverAttachments;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.network.PacketDistributor;

public final class StoveFullBasketScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final String DISH = "boiled_tatoes";
   private static final List<FarmBasket.Slot> STOCK = List.of(
      new FarmBasket.Slot("wheat", 3),
      new FarmBasket.Slot("carrot", 3),
      new FarmBasket.Slot("moguro", 3),
      new FarmBasket.Slot("hearth_flatbread", 3),
      new FarmBasket.Slot("moguro_juice", 3),
      new FarmBasket.Slot("moguro_juice", 3),
      new FarmBasket.Slot("stewed_tatoes", 3),
      new FarmBasket.Slot("stewed_tatoes", 3)
   );
   private ResourceKey<Level> originalDimension;
   private Vec3 originalPos;
   private GameType originalMode;
   private float originalYaw;
   private float originalPitch;
   private FarmBasket originalBasket = FarmBasket.EMPTY;
   private CameraType originalCamera;
   private int carriedTato;

   @Override
   public String description() {
      return "Stove cooking: new food slot, merge, waiting dish, claim once";
   }

   @Override
   public long timeoutSeconds() {
      return 300L;
   }

   private static List<FarmBasket.Slot> slots(FarmBasket.Slot... extra) {
      List<FarmBasket.Slot> out = new ArrayList<>(STOCK);
      out.addAll(List.of(extra));
      return out;
   }

   @Override
   public void build(ClientAudit.Script script) {
      script.command("noon", GAME, 0.0F, "time set noon");
      script.action("stage_start", GAME, 0.2F, (mc, s) -> {
         this.originalCamera = mc.options.getCameraType();
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         HageQa.onServer(mc, p -> {
            this.originalDimension = p.level().dimension();
            this.originalPos = p.position();
            this.originalMode = p.gameMode();
            this.originalYaw = p.getYRot();
            this.originalPitch = p.getXRot();
            this.originalBasket = (FarmBasket)p.getData(CloverAttachments.FARM_BASKET);
            this.carriedTato = FarmGoods.inventoryCount(p, "tato");
            return null;
         });
         HageQa.teleport(mc, KitchenParts.STAND.x, KitchenParts.STAND.y, KitchenParts.STAND.z, 180.0F, 22.0F, GameType.ADVENTURE);
      });
      script.waitFor("stove_chunks_ready", GAME, 0.2F, 85.0F, HageQa.settled(KitchenParts.STAND.x, KitchenParts.STAND.z, 2));
      this.cook(script, "freed_slot", slots(new FarmBasket.Slot("tato", 1)), slots(new FarmBasket.Slot("boiled_tatoes", 1)));
      this.cook(
         script,
         "merge_partial_stack",
         slots(new FarmBasket.Slot("tato", 2), new FarmBasket.Slot("boiled_tatoes", 2)),
         slots(new FarmBasket.Slot("tato", 1), new FarmBasket.Slot("boiled_tatoes", 3))
      );
      List<FarmBasket.Slot> full = slots(new FarmBasket.Slot("tato", 3), new FarmBasket.Slot("tato_tempura", 3));
      List<FarmBasket.Slot> spent = slots(new FarmBasket.Slot("tato", 2), new FarmBasket.Slot("tato_tempura", 3));
      script.action("full_stage", GAME, 0.3F, (mc, s) -> stage(mc, full));
      script.waitFor("full_staged", GAME, 0.0F, 5.0F, mc -> full.equals(ClientFarming.state().slots()));
      KitchenBot bot = new KitchenBot();
      script.waitFor("full_cooks_to_waiting_dish", GAME, 0.2F, 70.0F, mc -> {
         bot.tick(mc, "boiled_tatoes");
         return ClientFarming.notice().equals("dish_waiting") && KitchenCooks.own() != null;
      });
      this.expect(script, "full_dish_waits_ingredients_spent", spent, "boiled_tatoes");
      script.check(
         "full_session_stays_at_pick",
         GAME,
         0.0F,
         mc -> KitchenCooks.own() != null && KitchenPlan.plans().get("boiled_tatoes").steps().get(KitchenCooks.own().index()).kind() == KitchenPlan.Kind.PICK
      );
      int[] ticks = new int[]{0};
      script.waitFor("full_pick_again_still_waits", GAME, 0.0F, 15.0F, mc -> {
         bot.tick(mc, "boiled_tatoes");
         return ++ticks[0] >= 60 && KitchenCooks.own() != null;
      });
      this.expect(script, "full_pick_again_no_duplicate", spent, "boiled_tatoes");
      script.action("full_cancel", GAME, 0.2F, (mc, s) -> {
         KitchenBot.release(mc);
         ClientPacketDistributor.sendToServer(new KitchenActPayload((byte)3, "", KitchenCooks.own().index()), new CustomPacketPayload[0]);
      });
      script.waitFor("full_cancelled", GAME, 0.0F, 5.0F, mc -> KitchenCooks.own() == null && ClientFarming.notice().equals("dish_waiting"));
      this.expect(script, "full_cancel_keeps_waiting_dish", spent, "boiled_tatoes");
      script.action("relog_disconnect", GAME, 0.3F, (mc, s) -> mc.disconnectFromWorld(Component.empty()));
      script.waitFor("relog_title", ANY, 0.0F, 60.0F, mc -> mc.level == null && mc.getSingleplayerServer() == null);
      script.action(
         "relog_reopen",
         ANY,
         1.5F,
         (mc, s) -> mc.createWorldOpenFlows().openWorld(System.getProperty("blockclover.clientAuditWorld", "CloverQaFlat"), () -> {})
      );
      script.waitFor("relog_back_at_stove", GAME, 0.5F, 120.0F, HageQa.settled(KitchenParts.STAND.x, KitchenParts.STAND.z, 2));
      script.check("relog_login_notice", GAME, 0.0F, mc -> ClientFarming.notice().equals("dish_waiting"));
      this.expect(script, "relog_keeps_one_waiting_dish", spent, "boiled_tatoes");
      useStove(script, "use_stove_still_full");
      script.waitFor("still_full_repeats_notice", GAME, 0.3F, 5.0F, mc -> ClientFarming.notice().equals("dish_waiting") && !KitchenInput.list());
      this.expect(script, "still_full_no_dish_no_list", spent, "boiled_tatoes");
      script.action("make_room", GAME, 0.2F, (mc, s) -> HageQa.onServer(mc, p -> {
         p.setData(CloverAttachments.FARM_BASKET, ((FarmBasket)p.getData(CloverAttachments.FARM_BASKET)).takeById("tato_tempura", 3));
         PacketDistributor.sendToPlayer(p, CloverFarming.snapshot(p), new CustomPacketPayload[0]);
         return null;
      }));
      List<FarmBasket.Slot> claimed = slots(new FarmBasket.Slot("tato", 2), new FarmBasket.Slot("boiled_tatoes", 1));
      useStove(script, "use_stove_claims");
      script.waitFor("claimed_notice_list_open", GAME, 0.3F, 5.0F, mc -> ClientFarming.notice().equals("cooked") && KitchenInput.list());
      this.expect(script, "claim_packs_exactly_one_dish", claimed, "");
      script.action(
         "restore",
         GAME,
         0.3F,
         (mc, s) -> {
            KitchenBot.release(mc);
            if (KitchenInput.list()) {
               ClientFarming.send("close", "", -1);
            }

            mc.options.setCameraType(this.originalCamera);
            HageQa.onServer(
               mc,
               p -> {
                  p.setData(CloverAttachments.FARM_BASKET, this.originalBasket);
                  PacketDistributor.sendToPlayer(p, CloverFarming.snapshot(p), new CustomPacketPayload[0]);
                  p.setGameMode(this.originalMode);
                  return p.teleportTo(
                     p.level().getServer().getLevel(this.originalDimension),
                     this.originalPos.x,
                     this.originalPos.y,
                     this.originalPos.z,
                     Set.of(),
                     this.originalYaw,
                     this.originalPitch,
                     true
                  );
               }
            );
         }
      );
      script.done(GAME, 0.8F);
   }

   private void cook(ClientAudit.Script script, String name, List<FarmBasket.Slot> before, List<FarmBasket.Slot> after) {
      script.action(name + "_stage", GAME, 0.3F, (mc, s) -> stage(mc, before));
      script.waitFor(name + "_staged", GAME, 0.0F, 5.0F, mc -> before.equals(ClientFarming.state().slots()));
      KitchenBot bot = new KitchenBot();
      script.waitFor(name + "_cooked", GAME, 0.2F, 70.0F, mc -> {
         bot.tick(mc, "boiled_tatoes");
         return KitchenCooks.own() == null && after.equals(ClientFarming.state().slots());
      });
      script.action(name + "_release", GAME, 0.1F, (mc, s) -> KitchenBot.release(mc));
      this.expect(script, name + "_server_basket", after, "");
   }

   private void expect(ClientAudit.Script script, String name, List<FarmBasket.Slot> slots, String pending) {
      script.action(
         name,
         GAME,
         0.1F,
         (mc, s) -> HageQa.onServer(
            mc,
            p -> {
               FarmBasket b = (FarmBasket)p.getData(CloverAttachments.FARM_BASKET);
               int tato = FarmGoods.inventoryCount(p, "tato");
               HageQa.result(
                  s,
                  name,
                  b.slots().equals(slots) && b.pending().equals(pending) && tato == this.carriedTato,
                  "basket=" + b.slots() + " pending=" + b.pending() + " carriedTato=" + tato + "/" + this.carriedTato
               );
               return null;
            }
         )
      );
   }

   private static void stage(Minecraft mc, List<FarmBasket.Slot> slots) throws Exception {
      HageQa.onServer(mc, p -> {
         p.setData(CloverAttachments.FARM_BASKET, new FarmBasket(1, slots, 0));
         PacketDistributor.sendToPlayer(p, CloverFarming.snapshot(p), new CustomPacketPayload[0]);
         return null;
      });
   }

   private static void useStove(ClientAudit.Script script, String name) {
      script.waitFor(name + "_aim", GAME, 0.0F, 8.0F, mc -> {
         KitchenBot.look(mc, KitchenBot.STOVE);
         FarmSites.Target hit = ClientFarming.aim(mc.player);
         return hit != null && hit.kind().equals("stove");
      });
      script.action(name, GAME, 0.1F, (mc, s) -> {
         KitchenBot.look(mc, KitchenBot.STOVE);
         KeyMapping.click(mc.options.keyUse.getKey());
      });
   }
}
