package com.blockclover.client.qa.scenario;

import com.blockclover.client.camera.CloverTaskCamera;
import com.blockclover.client.farming.ClientFarming;
import com.blockclover.client.farming.KitchenInput;
import com.blockclover.client.farming.kitchen.KitchenCooks;
import com.blockclover.client.magic.unlock.UnlockMoment;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.farming.CloverFarming;
import com.blockclover.farming.FarmBasket;
import com.blockclover.farming.FarmGoods;
import com.blockclover.farming.kitchen.KitchenParts;
import com.blockclover.registry.CloverAttachments;
import java.util.List;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

public final class StoveStayScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final String DISH = "boiled_tatoes";
   private ResourceKey<Level> originalDimension;
   private Vec3 originalPos;
   private GameType originalMode;
   private float originalYaw;
   private float originalPitch;
   private FarmBasket originalBasket = FarmBasket.EMPTY;
   private CameraType originalCamera;
   private Difficulty originalDifficulty;
   private int carriedTato;

   @Override
   public String description() {
      return "Stove view stays after claiming a dish; a second dish without re-entry; sneak leaves";
   }

   @Override
   public long timeoutSeconds() {
      return 240L;
   }

   @Override
   public void build(ClientAudit.Script script) {
      script.waitFor("in_world", ANY, 1.0F, 90.0F, mc -> mc.level != null && mc.player != null);
      script.action("respawn_if_dead", ANY, 0.5F, (mc, s) -> {
         if (mc.gui.screen() instanceof DeathScreen) {
            mc.player.respawn();
         }
      });
      script.waitFor("no_unlock_moment", ANY, 0.1F, 40.0F, mc -> {
         if (!UnlockMoment.active()) {
            return mc.gui.screen() == null;
         } else {
            try {
               ClientAudit.Script.tapKey(mc, 257);
               return false;
            } catch (ReflectiveOperationException var2x) {
               throw new IllegalStateException(var2x);
            }
         }
      });
      script.command("noon", GAME, 0.0F, "time set noon");
      script.action("stage_start", GAME, 0.2F, (mc, s) -> {
         this.originalCamera = mc.options.getCameraType();
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         HageQa.onServer(mc, p -> {
            this.originalDimension = p.level().dimension();
            this.originalPos = p.position();
            this.originalMode = p.gameMode();
            this.originalYaw = p.getYRot();
            this.originalPitch = p.getXRot();
            this.originalBasket = (FarmBasket)p.getData(CloverAttachments.FARM_BASKET);
            this.carriedTato = FarmGoods.inventoryCount(p, "tato");
            MinecraftServer server = p.level().getServer();
            this.originalDifficulty = server.getWorldData().getDifficulty();
            server.setDifficulty(Difficulty.PEACEFUL, true);
            p.setData(CloverAttachments.FARM_BASKET, new FarmBasket(1, List.of(new FarmBasket.Slot("tato", 3)), 0));
            PacketDistributor.sendToPlayer(p, CloverFarming.snapshot(p), new CustomPacketPayload[0]);
            return null;
         });
         HageQa.teleport(mc, KitchenParts.STAND.x, KitchenParts.STAND.y, KitchenParts.STAND.z, 180.0F, 22.0F, GameType.ADVENTURE);
      });
      script.waitFor("stove_chunks_ready", GAME, 0.2F, 85.0F, HageQa.settled(KitchenParts.STAND.x, KitchenParts.STAND.z, 2));
      script.waitFor(
         "staged",
         GAME,
         0.0F,
         5.0F,
         mc -> ClientFarming.state() != null && ClientFarming.state().slots().size() == 1 && KitchenCooks.own() == null && !KitchenInput.list()
      );
      int[] drops = new int[]{0};
      this.cookAndClaim(script, "first", drops, false);
      this.expect(script, "first_claim_packed", 2, 1);
      script.check("first_view_stays", GAME, 0.0F, mc -> stays());
      int[] held = new int[]{0};
      script.waitFor("first_view_holds_2s", GAME, 0.0F, 5.0F, mc -> {
         if (!stays()) {
            drops[0]++;
         }

         return ++held[0] >= 40;
      });
      script.check("first_view_held_no_drop", GAME, 0.0F, mc -> drops[0] == 0 && stays());
      this.cookAndClaim(script, "second", drops, true);
      this.expect(script, "second_claim_packed", 1, 2);
      script.check("second_view_stays_no_drop", GAME, 0.0F, mc -> drops[0] == 0 && stays());
      script.action("server_still_in_task", GAME, 0.1F, (mc, s) -> HageQa.onServer(mc, p -> {
         HageQa.result(s, "server_still_in_task", CloverFarming.inKitchenTask(p), "inKitchenTask=" + CloverFarming.inKitchenTask(p));
         return null;
      }));
      script.action("sneak_exit", GAME, 0.2F, (mc, s) -> mc.options.keyShift.setDown(true));
      script.waitFor("list_closed", GAME, 0.0F, 3.0F, mc -> !KitchenInput.list() && !CloverTaskCamera.inTask());
      script.action("sneak_release", GAME, 0.1F, (mc, s) -> mc.options.keyShift.setDown(false));
      script.waitFor("view_left", GAME, 0.0F, 4.0F, mc -> CloverTaskCamera.state()[1] < 0.001 && CloverTaskCamera.state()[2] == 0.0);
      script.action("server_left_task", GAME, 0.2F, (mc, s) -> HageQa.onServer(mc, p -> {
         HageQa.result(s, "server_left_task", !CloverFarming.inKitchenTask(p), "inKitchenTask=" + CloverFarming.inKitchenTask(p));
         return null;
      }));
      this.expect(script, "exit_keeps_dishes", 1, 2);
      script.action("restore", GAME, 0.3F, (mc, s) -> this.restore(mc));
      script.done(GAME, 0.8F);
   }

   private static boolean stays() {
      double[] cam = CloverTaskCamera.state();
      return KitchenInput.list() && KitchenCooks.own() == null && CloverTaskCamera.inTask() && cam[2] == 1.0 && cam[1] > 0.999;
   }

   private void cookAndClaim(ClientAudit.Script script, String name, int[] drops, boolean fromList) {
      KitchenBot bot = new KitchenBot();
      boolean[] started = new boolean[]{false};
      if (fromList) {
         script.check(name + "_list_open_before_start", GAME, 0.0F, mc -> KitchenInput.list() && KitchenCooks.own() == null);
      }

      script.waitFor(name + "_cooked", GAME, 0.2F, 80.0F, mc -> {
         if (KitchenCooks.own() != null) {
            started[0] = true;
         }

         if (started[0] && KitchenCooks.own() == null) {
            KitchenBot.release(mc);
            return true;
         } else {
            if (fromList && !CloverTaskCamera.inTask()) {
               drops[0]++;
            }

            bot.tick(mc, "boiled_tatoes");
            return false;
         }
      });
      script.waitFor(name + "_cooked_notice", GAME, 0.0F, 3.0F, mc -> ClientFarming.notice().equals("cooked") && KitchenInput.list());
   }

   private void expect(ClientAudit.Script script, String name, int tato, int dishes) {
      script.action(
         name,
         GAME,
         0.1F,
         (mc, s) -> HageQa.onServer(
            mc,
            p -> {
               FarmBasket b = (FarmBasket)p.getData(CloverAttachments.FARM_BASKET);
               int carried = FarmGoods.inventoryCount(p, "tato");
               HageQa.result(
                  s,
                  name,
                  b.countOf("tato") == tato && b.countOf("boiled_tatoes") == dishes && b.pending().isEmpty() && carried == this.carriedTato,
                  "basket=" + b.slots() + " pending=" + b.pending() + " carriedTato=" + carried + "/" + this.carriedTato
               );
               return null;
            }
         )
      );
   }

   private void restore(Minecraft mc) throws Exception {
      KitchenBot.release(mc);
      mc.options.keyShift.setDown(false);
      if (KitchenInput.list()) {
         ClientFarming.send("close", "", -1);
      }

      if (this.originalCamera != null) {
         mc.options.setCameraType(this.originalCamera);
      }

      HageQa.onServer(
         mc,
         p -> {
            p.setData(CloverAttachments.FARM_BASKET, this.originalBasket);
            PacketDistributor.sendToPlayer(p, CloverFarming.snapshot(p), new CustomPacketPayload[0]);
            if (this.originalDifficulty != null) {
               p.level().getServer().setDifficulty(this.originalDifficulty, true);
            }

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
}
