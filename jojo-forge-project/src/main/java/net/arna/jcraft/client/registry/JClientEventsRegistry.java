package net.arna.jcraft.client.registry;

import dev.architectury.event.events.client.ClientCommandRegistrationEvent;
import dev.architectury.event.events.client.ClientGuiEvent;
import dev.architectury.event.events.client.ClientPlayerEvent;
import dev.architectury.event.events.client.ClientTickEvent;
import dev.architectury.event.events.client.ClientTickEvent.ClientLevel;
import dev.architectury.event.events.common.EntityEvent;
import dev.architectury.registry.menu.MenuRegistry;
import net.arna.jcraft.api.registry.JMenuRegistry;
import net.arna.jcraft.client.events.JClientEvents;
import net.arna.jcraft.client.gui.screen.MainMenuScreen;
import net.arna.jcraft.client.rendering.skybox.SkyBoxManager;
import net.minecraft.world.inventory.MenuType;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public interface JClientEventsRegistry {
   static void registerClientEvents() {
      ClientPlayerEvent.CLIENT_PLAYER_JOIN.register(JClientEvents::clientPlayerJoin);
      ClientTickEvent.CLIENT_POST.register(JClientEvents::tickClient);
      ClientTickEvent.CLIENT_LEVEL_POST.register((ClientLevel)level -> new SkyBoxManager());
      ClientGuiEvent.RENDER_HUD.register(JClientEvents::renderHud);
      EntityEvent.ADD.register(JClientEvents::onEntityAdd);
      MenuRegistry.registerScreenFactory((MenuType)JMenuRegistry.MAIN_MENU_TYPE.get(), MainMenuScreen::new);
      ClientCommandRegistrationEvent.EVENT.register((ClientCommandRegistrationEvent)(dispatcher, ctx) -> JClientCommandRegistry.registerCommands(dispatcher));
   }
}
