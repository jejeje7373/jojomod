package com.blockclover.client.qa.scenario;

import com.blockclover.client.camera.CloverTaskCamera;
import com.blockclover.client.farming.KitchenGuidance;
import com.blockclover.client.farming.KitchenInput;
import com.blockclover.client.farming.kitchen.KitchenCooks;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.farming.FarmBasket;
import com.blockclover.farming.kitchen.KitchenParts;
import com.blockclover.network.KitchenCookPayload;
import com.blockclover.registry.CloverAttachments;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

public final class CookingGuidanceScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final int INSET = 12;
   private static final String DISH = "boiled_tatoes";
   private FarmBasket basket;
   private CameraType view;
   private ServerLevel home;
   private Vec3 homePosition;
   private float homeYaw;
   private float homePitch;
   private GameType homeMode;
   private final KitchenBot bot = new KitchenBot();

   @Override
   public String description() {
      return "Cooking directions in the live Hage stove camera";
   }

   @Override
   public void build(ClientAudit.Script s) {
      HageQa.allPages(s);
      s.waitFor("enter_world", ClientAudit.AnyScreen.class, 0.1F, 15.0F, mc -> {
         if (mc.gui.screen() instanceof QuestMonthScreen month) {
            month.onClose();
         }

         return mc.player != null && mc.gui.screen() == null;
      });
      s.action("stage", GAME, 0.0F, (mc, log) -> {
         this.view = mc.options.getCameraType();
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         this.basket = HageQa.onServer(mc, p -> {
            this.home = p.level();
            this.homePosition = p.position();
            this.homeYaw = p.getYRot();
            this.homePitch = p.getXRot();
            this.homeMode = p.gameMode();
            FarmBasket old = (FarmBasket)p.getData(CloverAttachments.FARM_BASKET);
            p.setData(CloverAttachments.FARM_BASKET, FarmBasket.packed(1, List.of("tato", "tato", "wheat")));
            return old;
         });
         Vec3 stand = KitchenParts.STAND;
         HageQa.teleport(mc, stand.x, stand.y, stand.z, 180.0F, 22.0F, GameType.SURVIVAL);
      });
      s.waitFor("church_loaded", GAME, 0.0F, 85.0F, HageQa.settled(KitchenParts.STAND.x, KitchenParts.STAND.z, 2));
      int[] stable = new int[]{0};
      s.waitFor("shoulder_on_stove", GAME, 0.0F, 12.0F, mc -> StoveCameraScenario.aimAt(mc, KitchenBot.STOVE, stable));
      s.check("no_recipe_no_direction", GAME, 0.0F, mc -> guide(mc) == null);
      s.action("use_stove", GAME, 0.1F, (mc, log) -> click(mc));
      s.waitFor(
         "first_person_dish_list",
         GAME,
         0.0F,
         8.0F,
         mc -> KitchenInput.list() && mc.options.getCameraType().isFirstPerson() && CloverTaskCamera.ownsCustomFirstPerson()
      );
      s.waitFor("select_dish", GAME, 0.0F, 5.0F, mc -> {
         if (!"boiled_tatoes".equals(KitchenInput.selected())) {
            KitchenBot.wheel(mc, -1.0);
         }

         return "boiled_tatoes".equals(KitchenInput.selected());
      });
      s.action("start_dish", GAME, 0.3F, (mc, log) -> click(mc));
      s.waitFor("jug_requested", GAME, 0.0F, 5.0F, mc -> KitchenCooks.own() != null && KitchenCooks.own().index() == 0);
      camera(s, "jug_center", 0.0F, 0.0F, KitchenGuidance.Placement.ON_SCREEN, 0, 0);
      s.capture("jug_under_crosshair", GAME, 0.2F);
      camera(s, "jug_right_edge", -78.0F, 0.0F, KitchenGuidance.Placement.EDGE, 1, 0);
      camera(s, "jug_behind_right", -126.0F, 0.0F, KitchenGuidance.Placement.BEHIND, 1, 0);
      s.capture("jug_behind_right_turn", GAME, 0.2F);
      camera(s, "jug_behind_left", 126.0F, 0.0F, KitchenGuidance.Placement.BEHIND, -1, 0);
      camera(s, "jug_left_edge", 78.0F, 0.0F, KitchenGuidance.Placement.EDGE, -1, 0);
      camera(s, "jug_above", 0.0F, 73.0F, KitchenGuidance.Placement.EDGE, 0, -1);
      camera(s, "jug_below", 0.0F, -75.0F, KitchenGuidance.Placement.EDGE, 0, 1);
      camera(s, "return_to_jug", 0.0F, 0.0F, KitchenGuidance.Placement.ON_SCREEN, 0, 0);
      this.advance(s, 1, "vessel");
      s.capture("vessel_after_jug_pickup", GAME, 0.2F);
      s.waitFor(
         "follow_direction_to_pot",
         GAME,
         0.1F,
         5.0F,
         mc -> {
            KitchenBot.look(mc, KitchenBot.part("vessel"));
            KitchenGuidance.Guide g = guide(mc);
            return g != null
               && g.part().equals("vessel")
               && g.placement() == KitchenGuidance.Placement.ON_SCREEN
               && Math.abs(g.x() - mc.getWindow().getGuiScaledWidth() * 0.5) < 3.0
               && Math.abs(g.y() - mc.getWindow().getGuiScaledHeight() * 0.5) < 3.0
               && KitchenCooks.aimed().equals("vessel");
         }
      );
      s.capture("pot_under_crosshair", GAME, 0.2F);
      this.advance(s, 2, "ing0");
      s.action("hold_cancel", GAME, 0.1F, (mc, log) -> mc.options.keyShift.setDown(true));
      s.waitFor("closed", GAME, 0.1F, 8.0F, mc -> KitchenCooks.own() == null && guide(mc) == null);
      s.action("restore", GAME, 0.0F, (mc, log) -> {
         mc.options.keyShift.setDown(false);
         KitchenBot.release(mc);
         mc.options.setCameraType(this.view);
         HageQa.onServer(mc, p -> {
            p.setData(CloverAttachments.FARM_BASKET, this.basket);
            p.setGameMode(this.homeMode);
            return p.teleportTo(this.home, this.homePosition.x, this.homePosition.y, this.homePosition.z, Set.of(), this.homeYaw, this.homePitch, true);
         });
      });
      s.done(GAME, 0.8F);
   }

   private static void click(Minecraft mc) {
      KeyMapping.click(mc.options.keyUse.getKey());
   }

   private static KitchenGuidance.Guide guide(Minecraft mc) {
      return KitchenGuidance.current(mc, mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight(), 12);
   }

   private static void camera(ClientAudit.Script s, String name, float yaw, float pitch, KitchenGuidance.Placement placement, int side, int vertical) {
      float[] wanted = new float[2];
      s.action(name + "_turn", GAME, 0.0F, (mc, log) -> {
         KitchenBot.look(mc, KitchenBot.part("jug"));
         wanted[0] = mc.player.getYRot() + yaw;
         wanted[1] = Math.clamp(mc.player.getXRot() + pitch, -89.0F, 89.0F);
         mc.player.setYRot(wanted[0]);
         mc.player.setXRot(wanted[1]);
      });
      s.waitFor(name + "_settled", GAME, 0.15F, 3.0F, mc -> {
         Camera cam = mc.gameRenderer.mainCamera();
         return Math.abs(Mth.wrapDegrees(cam.yRot() - wanted[0])) < 0.3 && Math.abs(cam.xRot() - wanted[1]) < 0.3;
      });
      s.action(
         name,
         GAME,
         0.15F,
         (mc, log) -> {
            Camera cam = mc.gameRenderer.mainCamera();
            KitchenGuidance.Guide g = guide(mc);
            int width = mc.getWindow().getGuiScaledWidth();
            int height = mc.getWindow().getGuiScaledHeight();
            boolean ok = g != null
               && g.part().equals("jug")
               && g.index() == 0
               && g.world().distanceTo(KitchenBot.part("jug")) < 0.001
               && g.placement() == placement;
            if (ok && side == 0 && vertical == 0) {
               ok = Math.abs(g.x() - width / 2.0) < 4.0 && Math.abs(g.y() - height / 2.0) < 4.0;
            } else if (ok) {
               double boundary = side < 0 ? g.x() - 12.0F : (side > 0 ? width - 12 - g.x() : (vertical < 0 ? g.y() - 12.0F : height - 12 - g.y()));
               ok = g.dx() * side + g.dy() * vertical > 0.65 && Math.abs(boundary) < 2.0 && Math.abs(Math.hypot(g.dx(), g.dy()) - 1.0) < 0.001;
            }

            HageQa.result(
               log, name, ok, String.format(Locale.ROOT, "camera=(%.2f,%.2f) viewport=%dx%d inset=%d guide=%s", cam.yRot(), cam.xRot(), width, height, 12, g)
            );
         }
      );
   }

   private void advance(ClientAudit.Script s, int index, String part) {
      s.waitFor("use_to_" + part, GAME, 0.0F, 18.0F, mc -> {
         KitchenCookPayload own = KitchenCooks.own();
         if (own == null) {
            return false;
         } else if (own.index() >= index) {
            return true;
         } else {
            this.bot.tick(mc, "boiled_tatoes");
            return false;
         }
      });
      s.action(
         "advanced_to_" + part,
         GAME,
         0.1F,
         (mc, log) -> {
            KitchenGuidance.Guide g = guide(mc);
            HageQa.result(
               log,
               "step_" + index,
               g != null && g.index() == index && part.equals(g.part()) && g.world().distanceTo(KitchenBot.part(part)) < 0.001,
               String.valueOf(g)
            );
         }
      );
   }
}
