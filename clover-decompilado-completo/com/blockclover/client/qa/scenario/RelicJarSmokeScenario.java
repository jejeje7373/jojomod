package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.relic.RelicClientState;
import com.blockclover.client.relic.RelicKeys;
import com.blockclover.client.ui.CloverStatSheetScreen;
import com.blockclover.config.CloverServerConfig;
import com.blockclover.magic.CloverCastService;
import com.blockclover.relic.LegacyRelicItem;
import com.blockclover.relic.RelicData;
import com.blockclover.relic.RelicRunData;
import com.blockclover.relic.RelicRuns;
import com.blockclover.relic.RelicService;
import com.blockclover.relic.RelicState;
import com.blockclover.relic.RelicSwitch;
import com.blockclover.relic.Slot;
import com.blockclover.relic.net.RelicEquipPayload;
import com.blockclover.relic.place.PlaceService;
import com.blockclover.worldgen.HageWorld;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

public final class RelicJarSmokeScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final String VAULT = "vault_three_vows";
   private static final String SCROLL = "scroll_crimson_meteor";
   private long revBeforeGate;
   private int sentBefore;

   @Override
   public String description() {
      return "Built-jar relic smoke: relics config on, walk to Vault door, open RELICS tab, equip and cast one scroll";
   }

   @Override
   public long timeoutSeconds() {
      return 240L;
   }

   private static boolean relicsTab(Minecraft mc) {
      return mc.gui.screen() instanceof CloverStatSheetScreen sheet && "relics".equals(sheet.tab());
   }

   private static boolean gateScreen(Minecraft mc) {
      return mc.gui.screen() != null && mc.gui.screen().getClass().getSimpleName().equals("RelicChoiceScreen");
   }

   private static boolean scrollsInStoreOnly(Minecraft mc, int expected) {
      if (RelicClientState.scrollCount("scroll_crimson_meteor") != expected) {
         return false;
      } else {
         try {
            return HageQa.onServer(mc, p -> {
               if (RelicService.get(p).count("scroll_crimson_meteor") != expected) {
                  return false;
               } else {
                  for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
                     Item item = p.getInventory().getItem(i).getItem();
                     if (item instanceof LegacyRelicItem) {
                        return false;
                     }
                  }

                  return true;
               }
            });
         } catch (Exception var3) {
            throw new IllegalStateException(var3);
         }
      }
   }

   private static boolean castingScroll(Minecraft mc) {
      try {
         return HageQa.onServer(mc, p -> {
            CloverCastService.Running running = CloverCastService.casting(p);
            return running != null && running.slot() == Slot.SCROLL;
         });
      } catch (Exception var2) {
         throw new IllegalStateException(var2);
      }
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("in_world", ANY, 0.0F, 90.0F, mc -> {
         if (gateScreen(mc)) {
            mc.gui.setScreen(null);
         }

         return mc.player != null && mc.gui.screen() == null && mc.player.tickCount >= 20;
      });
      s.action("check_relic_switch", GAME, 0.0F, (mc, audit) -> {
         boolean cfg = CloverServerConfig.relicsEnabled();
         boolean sw = RelicSwitch.onHere();
         audit.log("relicsEnabled=" + cfg + " switchOn=" + sw);
         HageQa.result(audit, "relics_config_and_switch_on", cfg && sw, "relicsEnabled=" + cfg + " switchOn=" + sw);
      });
      s.action("stage_vault_approach", GAME, 0.2F, (mc, audit) -> {
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         if (mc.gui.hud.isHidden()) {
            mc.gui.hud.toggle();
         }

         HageQa.onServer(mc, p -> {
            RelicRunData.of(p.level().getServer()).set(RelicRuns.EMPTY);
            PlaceService.clear();
            RelicService.set(p, RelicState.EMPTY);
            p.getInventory().clearContent();
            p.setGameMode(GameType.SURVIVAL);
            p.setInvulnerable(true);
            p.setHealth(p.getMaxHealth());
            p.teleportTo(HageQa.hage(p), -19.5, 111.0, -252.0, Set.of(), 180.0F, 6.0F, true);
            p.setDeltaMovement(0.0, 0.0, 0.0);
            return null;
         });
      });
      s.waitFor(
         "hage_portico_loaded",
         GAME,
         0.4F,
         25.0F,
         mc -> mc.level != null
            && mc.level.dimension() == HageWorld.LEVEL
            && Math.abs(mc.player.getX() - -19.5) < 4.0
            && Math.abs(mc.player.getZ() - -252.0) < 4.0
      );
      s.waitFor(
         "vault_blocks_ready",
         GAME,
         0.0F,
         35.0F,
         mc -> {
            try {
               return HageQa.onServer(
                  mc,
                  p -> {
                     if (RelicData.places() != null && RelicData.places().places().containsKey("vault_three_vows")) {
                        ServerLevel level = HageQa.hage(p);
                        BlockPos threshold = new BlockPos(-20, 97, -270);
                        BlockPos antechamber = new BlockPos(-20, 95, -278);
                        return !level.getBlockState(threshold).getCollisionShape(level, threshold).isEmpty()
                           && !level.getBlockState(antechamber).getCollisionShape(level, antechamber).isEmpty();
                     } else {
                        return false;
                     }
                  }
               );
            } catch (Exception var2) {
               return false;
            }
         }
      );
      s.action("walk_to_vault_door", GAME, 0.2F, (mc, audit) -> {
         this.revBeforeGate = RelicClientState.partyRevision();
         mc.player.setYRot(180.0F);
         mc.player.yRotO = 180.0F;
         mc.player.setXRot(8.0F);
         mc.player.xRotO = 8.0F;
         mc.options.keyUp.setDown(true);
      });
      s.waitFor("vault_door_panel_opened", ANY, 0.0F, 15.0F, RelicJarSmokeScenario::gateScreen);
      s.action("stop_walking_at_door", ANY, 0.0F, (mc, audit) -> mc.options.keyUp.setDown(false));
      s.waitFor("vault_door_party_synced", ANY, 0.0F, 8.0F, mc -> RelicClientState.partyRevision() > this.revBeforeGate);
      s.capture("wip8_vault_door", ANY, 0.3F);
      s.action("close_vault_door_panel", ANY, 0.1F, (mc, audit) -> mc.gui.setScreen(null));
      s.waitFor("vault_door_panel_closed", ANY, 0.0F, 5.0F, mc -> mc.gui.screen() == null);
      s.action("stage_scroll_forecourt", GAME, 0.2F, (mc, audit) -> HageQa.onServer(mc, p -> {
         p.teleportTo(HageQa.hage(p), -19.5, 111.0, -242.0, Set.of(), 0.0F, 22.0F, true);
         p.setDeltaMovement(0.0, 0.0, 0.0);
         p.getInventory().clearContent();
         RelicService.set(p, RelicState.EMPTY);
         if (!RelicService.grant(p, "scroll_crimson_meteor", 2)) {
            throw new IllegalStateException("Couldn't credit the relic store");
         } else {
            return null;
         }
      }));
      s.waitFor("client_has_scrolls", GAME, 0.3F, 10.0F, mc -> scrollsInStoreOnly(mc, 2));
      s.action("open_relics_tab", GAME, 0.2F, (mc, audit) -> CloverStatSheetScreen.openRelics());
      s.waitFor("relics_tab_open", ANY, 0.0F, 6.0F, RelicJarSmokeScenario::relicsTab);
      s.action(
         "equip_scroll",
         ANY,
         0.1F,
         (mc, audit) -> ClientPacketDistributor.sendToServer(new RelicEquipPayload(Slot.SCROLL.ordinal(), "scroll_crimson_meteor"), new CustomPacketPayload[0])
      );
      s.waitFor("scroll_equip_synced", ANY, 0.0F, 6.0F, mc -> "scroll_crimson_meteor".equals(RelicClientState.equippedScroll()));
      s.action(
         "server_scroll_equip_agrees",
         ANY,
         0.1F,
         (mc, audit) -> HageQa.result(
            audit,
            "server_scroll_equip_agrees",
            HageQa.onServer(mc, p -> "scroll_crimson_meteor".equals(RelicService.get(p).equipped(Slot.SCROLL))),
            "equipped scroll on server"
         )
      );
      s.capture("wip8_relics_tab", ANY, 0.4F);
      s.action("close_relics_tab", ANY, 0.1F, (mc, audit) -> mc.gui.setScreen(null));
      s.waitFor("relics_tab_closed", ANY, 0.0F, 5.0F, mc -> mc.gui.screen() == null);
      s.action("tap_scroll_key", GAME, 0.3F, (mc, audit) -> {
         this.sentBefore = RelicKeys.sent();
         ClientAudit.Script.tapKey(mc, RelicKeys.SCROLL);
      });
      s.waitForTicks("scroll_cast_started", GAME, 0.0F, 40, 6.0F, mc -> RelicKeys.sent() > this.sentBefore && castingScroll(mc));
      s.waitForTicks("scroll_spent_and_cooling", GAME, 0.0F, 80, 8.0F, mc -> scrollsInStoreOnly(mc, 1) && RelicClientState.cooldownLeft(Slot.SCROLL) > 0L);
      s.capture("wip8_scroll_cast", GAME, 0.3F);
      s.waitForTicks("scroll_cast_finished", GAME, 0.0F, 140, 12.0F, mc -> !castingScroll(mc));
      s.action("cleanup", GAME, 0.2F, (mc, audit) -> this.cleanup(mc));
      s.done(GAME, 0.3F);
   }

   @Override
   public void cleanup(Minecraft mc) {
      mc.options.keyUp.setDown(false);
      if (mc.getSingleplayerServer() != null) {
         mc.getSingleplayerServer().execute(() -> {
            IntegratedServer srv = mc.getSingleplayerServer();

            for (ServerPlayer p : srv.getPlayerList().getPlayers()) {
               p.setInvulnerable(false);
               RelicService.set(p, RelicState.EMPTY);
            }

            RelicRunData.of(srv).set(RelicRuns.EMPTY);
            PlaceService.clear();
         });
      }
   }
}
