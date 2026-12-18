package com.blockclover.client.magic;

import com.blockclover.client.magic.vfx.CloverMoveVfx;
import com.blockclover.client.magic.vfx.CloverMoveVfxRenderer;
import com.blockclover.magic.CloverMimosaKit;
import com.blockclover.magic.CloverModeClock;
import com.blockclover.magic.CloverMoveDef;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.CloverMimosaEventPayload;
import com.google.common.reflect.TypeToken;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.client.renderstate.RegisterRenderStateModifiersEvent;

public final class ClientMimosaEffects {
   private static final ClientMimosaEffects.Events EMPTY = new ClientMimosaEffects.Events();
   private static final LinkedHashMap<ClientMimosaEffects.Key, ClientMimosaEffects.Events> CASTS = new LinkedHashMap<>();
   private static final Map<Integer, Long> OUTLINES = new HashMap<>();
   private static ClientLevel level;

   private ClientMimosaEffects() {
   }

   static void conceal(int owner) {
      CASTS.keySet().removeIf(key -> key.caster == owner);
      OUTLINES.remove(owner);
   }

   public static void clear() {
      CASTS.clear();
      OUTLINES.clear();
      level = null;
   }

   public static ClientMimosaEffects.Events events(int caster, long start, String move) {
      return CASTS.getOrDefault(new ClientMimosaEffects.Key(caster, start, move), EMPTY);
   }

   public static boolean placed(int caster, long start) {
      return events(caster, start, "mimosa_dream_healing_flower_basket").last("place") != null;
   }

   public static long outlineUntil(int entityId) {
      return OUTLINES.getOrDefault(entityId, 0L);
   }

   public static boolean ownsLive(LocalPlayer player, String move) {
      if (player != null && level == player.level()) {
         long now = level.getGameTime();
         CloverMimosaKit.Page page = CloverMimosaKit.page(move);
         long basketExtra = "mimosa_dream_healing_flower_basket".equals(move) ? CloverMimosaKit.placed().growTicks() + CloverMimosaKit.placed().ticks() : 0L;
         long activeTicks = page == null ? 0L : Math.max((long)Math.max(page.ticks(), page.duration()), page.tellTicks() + page.bindTicks() + 20L);
         long maxAge = page == null ? 600L : activeTicks + page.castAt() + basketExtra + 20L;

         for (Entry<ClientMimosaEffects.Key, ClientMimosaEffects.Events> entry : CASTS.entrySet()) {
            ClientMimosaEffects.Key key = entry.getKey();
            if (key.caster() == player.getId()
               && key.move().equals(move)
               && entry.getValue().ended() == null
               && ("mimosa_princess_healing_flower_robe".equals(move) || now - key.start() <= maxAge)) {
               return true;
            }
         }

         return false;
      } else {
         return false;
      }
   }

   public static double poseTick(CastStartPayload cast, double age) {
      if (!cast.moveId().equals("mimosa_healing_flower_touch") && !cast.moveId().equals("mimosa_dream_healing_flower_basket")) {
         return age;
      } else {
         CloverMoveDef def = CloverMoveVfxRenderer.def(cast.moveId());
         if (def != null && def.mode() != null && !placed(cast.entityId(), cast.startTick())) {
            CloverMimosaEventPayload end = events(cast.entityId(), cast.startTick(), cast.moveId()).ended();
            double release = end == null ? Double.NaN : Math.max((long)def.mode().hold(), end.tick() - cast.startTick());
            return CloverModeClock.held(def.mode(), age, age >= release ? age - release : Double.NaN);
         } else {
            return age;
         }
      }
   }

   public static void accept(CloverMimosaEventPayload event) {
      ClientLevel current = Minecraft.getInstance().level;
      if (level != current) {
         clear();
         level = current;
      }

      if (current != null && event.move().startsWith("mimosa_") && event.tick() >= event.start()) {
         ClientMimosaEffects.Key key = new ClientMimosaEffects.Key(event.casterId(), event.start(), event.move());
         ClientMimosaEffects.Events state = CASTS.computeIfAbsent(key, unused -> new ClientMimosaEffects.Events());
         if (CASTS.size() > 192) {
            CASTS.pollFirstEntry();
         }

         List<CloverMimosaEventPayload> entries = state.byName.computeIfAbsent(event.event(), unused -> new ArrayList<>());
         if (!entries.contains(event)) {
            int index = entries.size();

            while (index > 0 && entries.get(index - 1).tick() > event.tick()) {
               index--;
            }

            entries.add(index, event);
            if (entries.size() > 128) {
               entries.removeFirst();
            }

            if (event.event().equals("outline")) {
               long now = level.getGameTime();
               OUTLINES.values().removeIf(end -> end <= now);
               if (event.tick() + event.value() > now) {
                  OUTLINES.merge(event.targetId(), event.tick() + event.value(), Math::max);
               }
            }

            CloverMoveVfx.resumeMimosa(event);
         }
      }
   }

   public static void register(RegisterRenderStateModifiersEvent event) {
      event.registerEntityModifier(new TypeToken<EntityRenderer<Entity, EntityRenderState>>() {}, (entity, state) -> {
         if (entity.isAddedToLevel()) {
            long now = entity.level().getGameTime();
            if (!OUTLINES.isEmpty()) {
               Long until = OUTLINES.get(entity.getId());
               if (until != null) {
                  if (now < until) {
                     state.outlineColor = -12464;
                     return;
                  }

                  OUTLINES.remove(entity.getId());
               }
            }
         }
      });
   }

   public static final class Events {
      private final Map<String, List<CloverMimosaEventPayload>> byName = new HashMap<>();

      public List<CloverMimosaEventPayload> all(String name) {
         return this.byName.getOrDefault(name, List.of());
      }

      public CloverMimosaEventPayload last(String name) {
         List<CloverMimosaEventPayload> events = this.all(name);
         return events.isEmpty() ? null : events.getLast();
      }

      public CloverMimosaEventPayload ended() {
         for (String name : List.of("break", "miss", "end")) {
            if (this.last(name) != null) {
               return this.last(name);
            }
         }

         return null;
      }
   }

   private record Key(int caster, long start, String move) {
   }
}
