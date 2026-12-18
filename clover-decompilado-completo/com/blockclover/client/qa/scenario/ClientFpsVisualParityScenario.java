package com.blockclover.client.qa.scenario;

import com.blockclover.client.magic.vfx.CloverMoveVfxRenderer;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.ui.CloverStatSheetScreen;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.combat.FighterKits;
import com.blockclover.farming.kitchen.KitchenParts;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.quest.QuestQa;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.CameraType;
import net.minecraft.client.InactivityFpsLimit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

public final class ClientFpsVisualParityScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private final List<Mob> spawned = new ArrayList<>();

   @Override
   public String description() {
      return "Pinned day & night visual parity captures (street, kitchen, yard/outline, combat VFX, E menu)";
   }

   @Override
   public long timeoutSeconds() {
      return 420L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      HageQa.allPages(s);
      s.waitFor("world_ready", ANY, 0.0F, 120.0F, mc -> {
         if (mc.gui.screen() instanceof QuestMonthScreen m) {
            m.onClose();
         }

         return mc.player != null && mc.level != null && mc.getSingleplayerServer() != null;
      });
      s.action("prepare", ANY, 0.2F, (mc, log) -> {
         mc.options.inactivityFpsLimit().set(InactivityFpsLimit.MINIMIZED);
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         HageQa.onServer(mc, p -> {
            p.level().getServer().setDifficulty(Difficulty.PEACEFUL, true);
            HageQa.pastTower(p);
            QuestQa.month(p, "may");
            CloverGrimoires.Book magna = CloverGrimoires.book("magna");
            if (magna != null) {
               CloverPlayerGrimoire.bind(p, magna);
            }

            p.setGameMode(GameType.SURVIVAL);
            p.setHealth(p.getMaxHealth());
            p.getFoodData().setFoodLevel(20);
            return null;
         });
      });
      s.command("still_time", ANY, 0.05F, "gamerule advance_time false");
      s.command("clear_weather", ANY, 0.05F, "weather clear");

      for (String tod : List.of("day", "night")) {
         s.command("time_" + tod, ANY, 0.05F, "execute in blockclover:hage run time set " + (tod.equals("day") ? "6000" : "18000"));
         s.action("go_street_" + tod, ANY, 0.0F, (mc, log) -> {
            mc.gui.setScreen(null);
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            HageQa.teleport(mc, 56.5, 73.0, 37.5, 115.0F, 6.0F, GameType.SURVIVAL);
         });
         s.waitFor("settled_street_" + tod, ANY, 0.1F, 45.0F, HageQa.settled(56.5, 37.5, 6));
         s.capture("parity_street_" + tod, ANY, 0.4F);
         s.action("go_kitchen_" + tod, ANY, 0.0F, (mc, log) -> {
            Vec3 stand = KitchenParts.STAND;
            HageQa.teleport(mc, stand.x, stand.y, stand.z, 180.0F, 22.0F, GameType.SURVIVAL);
         });
         s.waitFor("settled_kitchen_" + tod, ANY, 0.1F, 30.0F, HageQa.settled(KitchenParts.STAND.x, KitchenParts.STAND.z, 2));
         s.capture("parity_kitchen_" + tod, ANY, 0.4F);
         s.action("go_yard_" + tod, ANY, 0.0F, (mc, log) -> {
            HageQa.teleport(mc, 118.5, 73.0, 56.5, -90.0F, 4.0F, GameType.SURVIVAL);
            if (!BattleMode.on()) {
               ClientAudit.Script.tapKey(mc, BattleMode.KEY);
            }
         });
         s.waitFor("settled_yard_" + tod, ANY, 0.1F, 30.0F, HageQa.settled(118.5, 56.5, 2));
         s.capture("parity_yard_outline_" + tod, ANY, 0.5F);
         s.action("go_vfx_" + tod, ANY, 0.0F, (mc, log) -> {
            HageQa.teleport(mc, 24.5, 74.0, -14.5, 0.0F, 5.0F, GameType.SURVIVAL);
            HageQa.onServer(mc, p -> {
               ServerLevel hage = HageQa.hage(p);
               this.clearSpawned();
               Mob b = FighterKits.spawn(hage, "bandit", new Vec3(24.5, 74.0, -7.5), 180.0F);
               if (b != null) {
                  FighterKits.attach(b, "bandit", 5, p.getUUID(), "", null, false);
                  b.setNoAi(true);
                  this.spawned.add(b);
               }

               CloverGrimoires.Book magna = CloverGrimoires.book("magna");
               if (magna != null) {
                  CloverPlayerGrimoire.bind(p, magna);
                  CloverCastService.tryCast(p, hage, InteractionHand.MAIN_HAND, magna);
               }

               return null;
            });
            CloverMoveVfxRenderer.qaExactTick(true);
         });
         s.capture("parity_combat_vfx_" + tod, ANY, 0.45F);
         s.action("end_vfx_" + tod, ANY, 0.0F, (mc, log) -> {
            CloverMoveVfxRenderer.qaExactTick(false);
            HageQa.onServer(mc, p -> {
               this.clearSpawned();
               return null;
            });
         });
      }

      s.command("time_emenu", ANY, 0.05F, "execute in blockclover:hage run time set 6000");
      s.action("open_emenu", ANY, 0.2F, (mc, log) -> mc.gui.setScreen(new CloverStatSheetScreen()));
      s.capture("parity_emenu_day", ANY, 0.5F);
      s.action("close_emenu", ANY, 0.0F, (mc, log) -> mc.gui.setScreen(null));
      s.done(ANY, 0.2F);
   }

   private void clearSpawned() {
      for (Mob m : this.spawned) {
         if (!m.isRemoved()) {
            m.discard();
         }
      }

      this.spawned.clear();
   }

   @Override
   public void cleanup(Minecraft mc) {
      CloverMoveVfxRenderer.qaExactTick(false);
      if (mc.gui.screen() != null) {
         mc.gui.setScreen(null);
      }

      IntegratedServer server = mc.getSingleplayerServer();
      if (server != null) {
         server.execute(this::clearSpawned);
      }
   }
}
