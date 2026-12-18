package com.blockclover;

import com.blockclover.admin.AdminAnalytics;
import com.blockclover.aim.CloverAimServer;
import com.blockclover.appearance.AppearanceEvents;
import com.blockclover.appearance.PlayerPortraits;
import com.blockclover.ceremony.CloverCeremony;
import com.blockclover.combat.CloverCombat;
import com.blockclover.combat.CloverMagnaCombat;
import com.blockclover.combat.ComboOneMotion;
import com.blockclover.combat.HitFeelSend;
import com.blockclover.command.CloverCommands;
import com.blockclover.config.CloverServerConfig;
import com.blockclover.config.CloverWorldDefaults;
import com.blockclover.cutscene.SceneCamera;
import com.blockclover.economy.ShopService;
import com.blockclover.encounter.FightGroups;
import com.blockclover.encounter.FightTracking;
import com.blockclover.farming.CloverFarming;
import com.blockclover.loot.RewardChests;
import com.blockclover.loot.TrinketTrade;
import com.blockclover.magic.CloverCastReadySync;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverModeService;
import com.blockclover.magic.SoulboundItems;
import com.blockclover.network.CloverNetwork;
import com.blockclover.npc.CloverNpcs;
import com.blockclover.party.PartyService;
import com.blockclover.performance.CloverPerformance;
import com.blockclover.qa.ServerSmokeAudit;
import com.blockclover.quest.CloverQuests;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.registry.CloverBlocks;
import com.blockclover.registry.CloverEntities;
import com.blockclover.registry.CloverItems;
import com.blockclover.registry.CloverSounds;
import com.blockclover.release.ReleaseGate;
import com.blockclover.relic.RelicMigration;
import com.blockclover.relic.RelicService;
import com.blockclover.rerolls.CloverRerolls;
import com.blockclover.skill.CloverSkills;
import com.blockclover.stats.StatsEvents;
import com.blockclover.trade.TradeService;
import com.blockclover.worldevent.WorldEvents;
import com.blockclover.worldgen.HageWorldgen;
import com.mojang.logging.LogUtils;
import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig.Type;
import net.neoforged.fml.loading.FMLLoader;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;

@Mod("blockclover")
public final class BlockClover {
   public static final String MOD_ID = "blockclover";
   public static final Logger LOGGER = LogUtils.getLogger();

   public BlockClover(IEventBus modBus, ModContainer container) {
      CloverItems.ITEMS.register(modBus);
      CloverBlocks.register(modBus);
      CloverEntities.ENTITY_TYPES.register(modBus);
      CloverSounds.SOUNDS.register(modBus);
      FightGroups.register();
      CloverAttachments.ATTACHMENT_TYPES.register(modBus);
      SceneCamera.TICKET_TYPES.register(modBus);
      HageWorldgen.register(modBus);
      modBus.addListener(CloverNetwork::register);
      container.registerConfig(Type.SERVER, CloverServerConfig.SPEC, "blockclover-server.toml");
      NeoForge.EVENT_BUS.addListener(CloverAttachments::onPlayerClone);
      NeoForge.EVENT_BUS.addListener(CloverCommands::register);
      StatsEvents.register();
      FightTracking.register();
      ComboOneMotion.preload();
      AppearanceEvents.register();
      PlayerPortraits.register();
      CloverCastService.register();
      HitFeelSend.register();
      CloverCastReadySync.register();
      CloverAimServer.register();
      CloverModeService.register();
      CloverFarming.register();
      CloverCeremony.register();
      CloverRerolls.register();
      PartyService.register();
      RelicService.register();
      RelicMigration.register();
      SoulboundItems.register();
      TradeService.register();
      ShopService.register();
      CloverNpcs.register(modBus);
      ReleaseGate.register();
      CloverQuests.register(modBus);
      CloverWorldDefaults.register();
      CloverCombat.register(modBus);
      CloverSkills.register(modBus);
      CloverMagnaCombat.register();
      RewardChests.register();
      WorldEvents.register();
      TrinketTrade.register();
      modBus.addListener(CloverItems::addToCreativeTabs);
      CloverPerformance.register();
      AdminAnalytics.register();
      ServerSmokeAudit.register();
      LOGGER.info("Booting Clover Kingdom: Rebirth on {}", FMLLoader.getCurrent().getDist());
   }

   public static Identifier id(String path) {
      return Identifier.fromNamespaceAndPath("blockclover", path);
   }
}
