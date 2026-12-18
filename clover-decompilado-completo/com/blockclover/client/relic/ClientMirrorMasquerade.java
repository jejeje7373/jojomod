package com.blockclover.client.relic;

import com.blockclover.client.party.ClientParties;
import com.blockclover.combat.CloverLotusCombat;
import com.blockclover.registry.CloverEntities;
import com.blockclover.relic.spell.MirrorMasqueradeCopyEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.IEventBus;

public final class ClientMirrorMasquerade {
   private ClientMirrorMasquerade() {
   }

   public static void register(IEventBus modBus) {
      modBus.addListener(e -> e.registerEntityRenderer(CloverEntities.MIRROR_MASQUERADE_COPY.get(), MirrorMasqueradeCopyRenderer::new));
      modBus.addListener(e -> e.registerEntityModifier(MirrorMasqueradeCopyRenderer.class, MirrorMasqueradeCopyRenderer::modify));
      MirrorMasqueradeCopyEntity.clientPickable = copy -> {
         LivingEntity caster = copy.caster();
         LocalPlayer player = Minecraft.getInstance().player;
         return caster == null || player == null || player != caster && !ClientParties.isMember(caster.getUUID()) && !CloverLotusCombat.ally(caster, player);
      };
   }
}
