package net.arna.jcraft.api.registry;

import dev.architectury.event.events.common.EntityEvent;
import dev.architectury.event.events.common.InteractionEvent;
import dev.architectury.event.events.common.LifecycleEvent;
import dev.architectury.event.events.common.PlayerEvent;
import dev.architectury.event.events.common.TickEvent;
import dev.architectury.event.events.common.PlayerEvent.PlayerJoin;
import java.util.List;
import net.arna.jcraft.api.serverconfig.ConfigOption;
import net.arna.jcraft.common.config.JServerConfig;
import net.arna.jcraft.common.events.JBlockEvents;
import net.arna.jcraft.common.events.JEntityEvents;
import net.arna.jcraft.common.events.JServerEvents;
import net.arna.jcraft.common.network.c2s.ConfigUpdatePacket;
import net.arna.jcraft.common.network.s2c.AttackerDataPacket;
import net.arna.jcraft.common.worldgen.VillageStructureInjector;

public interface JEventsRegistry {
   static void registerEvents() {
      EntityEvent.LIVING_HURT.register(JServerEvents::hurt);
      JEntityEvents.POST_ADD.register(JServerEvents::entityLoad);
      PlayerEvent.PLAYER_RESPAWN.register(JServerEvents::playerRespawn);
      EntityEvent.LIVING_DEATH.register(JServerEvents::death);
      TickEvent.SERVER_POST.register(JServerEvents::serverPostTick);
      TickEvent.SERVER_LEVEL_POST.register(JServerEvents::serverLevelPostTick);
      JBlockEvents.BEFORE_SET.register(JServerEvents::beforeBlockSet);
      JBlockEvents.BEFORE_BLOCK_LOOT.register(JServerEvents::processBlockLoot);
      InteractionEvent.RIGHT_CLICK_ITEM.register(JServerEvents::rightClick);
      InteractionEvent.LEFT_CLICK_BLOCK.register(JServerEvents::leftClickBlock);
      InteractionEvent.RIGHT_CLICK_BLOCK.register(JServerEvents::rightClickBlock);
      PlayerEvent.PLAYER_JOIN.register((PlayerJoin)player -> {
         ConfigUpdatePacket.sendOptionsToClient(player, ConfigOption.getOptions().values());
         AttackerDataPacket.send(List.of(player));
      });
      LifecycleEvent.SERVER_BEFORE_START.register(JServerConfig::load);
      LifecycleEvent.SERVER_BEFORE_START.register(VillageStructureInjector::onServerBeforeStart);
      LifecycleEvent.SERVER_STARTED.register(JServerEvents::finishLoading);
      LifecycleEvent.SERVER_STOPPED.register(JServerEvents::saveExclusives);
   }
}
