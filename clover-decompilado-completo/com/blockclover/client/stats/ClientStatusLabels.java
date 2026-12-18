package com.blockclover.client.stats;

import com.blockclover.BlockClover;
import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.encounter.ClientFightGroups;
import com.blockclover.client.ui.hud.TabListOverlapRules;
import com.blockclover.stats.StatusLabelText;
import com.blockclover.stats.StatusLabels;
import net.minecraft.client.entity.ClientAvatarEntity;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RenderNameTagEvent.DoRender;
import net.neoforged.neoforge.client.renderstate.AvatarRenderStateModifier;
import net.neoforged.neoforge.common.NeoForge;

public final class ClientStatusLabels {
   private static final ContextKey<Component> HEAD_LABEL = new ContextKey(BlockClover.id("status_label"));

   private ClientStatusLabels() {
   }

   public static void register(IEventBus modBus) {
      SocialNameplates.register(modBus);
      ClientTabListStatuses.register(modBus);
      modBus.addListener(event -> event.registerAvatarEntityModifier(new AvatarRenderStateModifier() {
         public <T extends Avatar & ClientAvatarEntity> void accept(T avatar, AvatarRenderState state) {
            if (avatar instanceof Player player) {
               if (ClientFightGroups.hasGhost(player.getId())) {
                  state.nameTag = null;
                  state.scoreText = null;
               } else if (state.nameTag != null || state.scoreText != null) {
                  if (state.nameTag != null) {
                     state.nameTag = StatusLabels.strip(state.nameTag);
                  }

                  state.setRenderData(SocialNameplates.PLAYER, player);
                  if (state.nameTag != null && ClientStatusLabels.enabled() && !player.isShiftKeyDown() && !player.isCrouching()) {
                     state.setRenderData(ClientStatusLabels.HEAD_LABEL, StatusLabels.glyph(StatusLabels.id(player)));
                  }
               }
            }
         }
      }));
      NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, ClientLabelNames::rememberSender);
      NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, ClientStatusLabels::doRender);
   }

   public static boolean enabled() {
      return CloverClientConfig.statusLabels();
   }

   public static Component fitTabName(Component name, int slotWidth, boolean showHead, int scoreWidth, Font font) {
      int available = TabListOverlapRules.availableTabNameWidth(slotWidth, showHead, scoreWidth);
      return StatusLabelText.hasRenderedPrefix(name) && font.width(name) > available ? StatusLabels.strip(name) : name;
   }

   private static void doRender(DoRender event) {
      if (event.getEntityRenderState() instanceof AvatarRenderState avatar) {
         if (ClientFightGroups.hasGhost(avatar.id)) {
            event.setCanceled(true);
         } else if (event.getContent() == avatar.scoreText) {
            if (SocialNameplates.collectScore(avatar, event.getContent())) {
               event.setCanceled(true);
            }
         } else if (event.getContent() == avatar.nameTag) {
            Component label = (Component)avatar.getRenderData(HEAD_LABEL);
            if (SocialNameplates.collect(avatar, event.getContent(), label)) {
               event.setCanceled(true);
            }
         }
      }
   }
}
