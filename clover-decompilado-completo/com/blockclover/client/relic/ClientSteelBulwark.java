package com.blockclover.client.relic;

import com.blockclover.client.magic.vfx.SteelBulwarkSource;
import com.blockclover.client.party.ClientParties;
import com.blockclover.combat.CloverLotusCombat;
import com.blockclover.registry.CloverEntities;
import com.blockclover.relic.net.SteelBulwarkPayload;
import com.blockclover.relic.spell.SteelBulwarkPlate;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

public final class ClientSteelBulwark {
   private static final long FORGET_AFTER = 600L;
   private static final Map<ClientSteelBulwark.Key, SteelBulwarkPayload> STATES = new HashMap<>();

   private ClientSteelBulwark() {
   }

   public static void register(IEventBus modBus) {
      modBus.addListener(e -> e.register(SteelBulwarkPayload.TYPE, (p, ctx) -> receive(p)));
      modBus.addListener(e -> e.registerEntityRenderer(CloverEntities.STEEL_BULWARK_PLATE.get(), NoopRenderer::new));
      SteelBulwarkPlate.clientPasses = (plate, other) -> {
         LivingEntity caster = plate.caster();
         return caster != null && (other == caster || other == Minecraft.getInstance().player && friendly(caster));
      };
      SteelBulwarkPlate.clientPickable = plate -> {
         LivingEntity caster = plate.caster();
         return caster == null || !friendly(caster);
      };
      NeoForge.EVENT_BUS.addListener(e -> tick());
      NeoForge.EVENT_BUS.addListener(e -> STATES.clear());
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getLevel().isClientSide()) {
            STATES.clear();
         }
      });
   }

   @Nullable
   public static SteelBulwarkPayload state(int caster, long castStart) {
      return STATES.get(new ClientSteelBulwark.Key(caster, castStart));
   }

   private static boolean friendly(LivingEntity caster) {
      LocalPlayer player = Minecraft.getInstance().player;
      return player != null && (player == caster || ClientParties.isMember(caster.getUUID()) || CloverLotusCombat.ally(caster, player));
   }

   private static void receive(SteelBulwarkPayload p) {
      ClientSteelBulwark.Key key = new ClientSteelBulwark.Key(p.caster(), p.castStart());
      if (p.gone()) {
         STATES.remove(key);
         SteelBulwarkSource.drop(p.caster(), p.castStart(), p.brokenAt());
      } else {
         STATES.put(key, p);
         SteelBulwarkSource.sync(p);
      }
   }

   private static void tick() {
      if (!STATES.isEmpty()) {
         ClientLevel level = Minecraft.getInstance().level;
         if (level != null) {
            long now = level.getGameTime();
            STATES.values().removeIf(p -> now - p.castStart() > 600L);
            STATES.values().forEach(SteelBulwarkSource::sync);
         }
      }
   }

   private record Key(int caster, long start) {
   }
}
