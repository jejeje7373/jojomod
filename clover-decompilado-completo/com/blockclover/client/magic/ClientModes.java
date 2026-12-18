package com.blockclover.client.magic;

import com.blockclover.client.BlockCloverClient;
import com.blockclover.client.camera.CloverTaskCamera;
import com.blockclover.client.encounter.ClientFightGroups;
import com.blockclover.client.magic.vfx.CloverMoveVfx;
import com.blockclover.client.magic.vfx.CloverMoveVfxRenderer;
import com.blockclover.client.quest.QuestHud;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverModeClock;
import com.blockclover.magic.CloverModeRules;
import com.blockclover.magic.CloverMoveDef;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.CloverUnrealSword;
import com.blockclover.magic.GrimoireUnlockRules;
import com.blockclover.network.ModeStatePayload;
import com.blockclover.network.ModeTogglePayload;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Map.Entry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.neoforged.neoforge.client.event.ClientTickEvent.Post;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.level.LevelEvent.Unload;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jspecify.annotations.Nullable;

public final class ClientModes {
   private static final int MAX_MODES = 32;
   private static final Map<Integer, ClientModes.Mode> MODES = new HashMap<>();
   private static final Map<Integer, ClientModes.Mode> VIEW = Collections.unmodifiableMap(MODES);
   private static final Map<Integer, ClientModes.Pending> PENDING = new HashMap<>();
   public static final KeyMapping SPIRIT_DIVE = new KeyMapping("key.blockclover.spirit_dive", 71, BlockCloverClient.KEYS);
   private static boolean keyWasDown;
   private static final int STANCE_SYNC_TICKS = 3;

   private ClientModes() {
   }

   public static void register(IEventBus modBus) {
      modBus.addListener(ClientModes::registerHandlers);
      modBus.addListener(e -> e.register(SPIRIT_DIVE));
      NeoForge.EVENT_BUS.addListener(ClientModes::onClientTick);
      NeoForge.EVENT_BUS.addListener(ClientModes::onLoggingOut);
      NeoForge.EVENT_BUS.addListener(ClientModes::onEntityLeave);
      NeoForge.EVENT_BUS.addListener(ClientModes::onLevelUnload);
      CloverUnrealSword.clientHeld(player -> {
         ClientModes.Mode mode = heldSwordMode(player);
         if (mode == null) {
            return false;
         } else {
            long heldAt = mode.state().startTick() + mode.def().mode().hold();
            return player.level().getGameTime() >= heldAt + 3L || CloverUnrealSword.start(player).strikeTick() >= heldAt;
         }
      });
   }

   public static boolean swordOwnsAttackInput(Player player) {
      CloverGrimoires.Book book = CloverPlayerGrimoire.equipped(player);
      if (book != null && "asta_demon_slayer_sword".equals(book.mode())) {
         ClientModes.Mode mode = get(player.getId(), player.level().getGameTime());
         return mode != null && "asta_demon_slayer_sword".equals(mode.state().moveId()) && mode.state().held();
      } else {
         return false;
      }
   }

   @Nullable
   private static ClientModes.Mode heldSwordMode(Player player) {
      long now = player.level().getGameTime();
      ClientModes.Mode mode = get(player.getId(), now);
      return mode != null && "asta_demon_slayer_sword".equals(mode.state().moveId()) && mode.phase(now) == ClientModes.Phase.HELD ? mode : null;
   }

   private static void registerHandlers(RegisterClientPayloadHandlersEvent event) {
      event.register(ModeStatePayload.TYPE, ClientModes::onModeState);
   }

   private static void onClientTick(Post event) {
      boolean pressed = false;

      while (SPIRIT_DIVE.consumeClick()) {
         pressed = true;
      }

      Minecraft mc = Minecraft.getInstance();
      ClientLevel level = mc.level;
      if (level != null) {
         long now = level.getGameTime();
         if (!PENDING.isEmpty()) {
            Iterator<Entry<Integer, ClientModes.Pending>> it = PENDING.entrySet().iterator();

            while (it.hasNext()) {
               Entry<Integer, ClientModes.Pending> entry = it.next();
               ClientModes.Pending pend = entry.getValue();
               if (now - pend.receivedTick() > 40L) {
                  it.remove();
               } else if (level.getEntity(entry.getKey()) != null) {
                  it.remove();
                  accept(pend.payload());
               }
            }
         }

         if (!MODES.isEmpty()) {
            Iterator<Entry<Integer, ClientModes.Mode>> it = MODES.entrySet().iterator();

            while (it.hasNext()) {
               int id = it.next().getKey();
               Entity ent = level.getEntity(id);
               if (ent == null || !ent.isAlive() || ent.isSpectator() || ClientFightGroups.hasGhost(id)) {
                  it.remove();
               }
            }
         }
      }

      CloverGrimoires.Book equipped = mc.player == null ? null : CloverPlayerGrimoire.equipped(mc.player);
      if (pressed
         && !keyWasDown
         && mc.player != null
         && mc.getConnection() != null
         && mc.gui.screen() == null
         && !QuestHud.talking()
         && !CloverTaskCamera.blocksCombat()
         && (equipped == null || !GrimoireUnlockRules.MODE_SLOT.contains(equipped.id()))) {
         BattleMode.onModePress(mc.player);
         ClientPacketDistributor.sendToServer(ModeTogglePayload.INSTANCE, new CustomPacketPayload[0]);
      }

      keyWasDown = SPIRIT_DIVE.isDown();
   }

   private static void onModeState(ModeStatePayload payload, IPayloadContext context) {
      accept(payload);
   }

   public static void accept(ModeStatePayload payload) {
      if (ClientFightGroups.hasGhost(payload.entityId())) {
         conceal(payload.entityId());
      } else {
         ClientMimosaSound.mode(payload);
         CloverMoveVfx.robeMode(payload);
         if (payload.stopped()) {
            PENDING.remove(payload.entityId());
            MODES.remove(payload.entityId());
         } else {
            ClientLevel level = Minecraft.getInstance().level;
            CloverMoveDef def = CloverMoveVfxRenderer.def(payload.moveId());
            if (level != null && def != null && def.mode() != null && def.mode().loop() > 0) {
               Entity entity = level.getEntity(payload.entityId());
               if (entity == null) {
                  if (PENDING.size() < 32) {
                     PENDING.put(payload.entityId(), new ClientModes.Pending(payload, level.getGameTime()));
                  }
               } else {
                  PENDING.remove(payload.entityId());
                  ModeStatePayload p = new ModeStatePayload(
                     payload.entityId(),
                     payload.moveId(),
                     payload.startTick(),
                     payload.endTick(),
                     CloverModeRules.clampOrigin(entity.position(), payload.origin()),
                     payload.yaw(),
                     payload.groundY(),
                     CloverModeRules.clampOrigin(entity.position(), payload.endOrigin()),
                     payload.endYaw(),
                     payload.endGroundY(),
                     payload.seed()
                  );
                  ClientModes.Mode mode = new ClientModes.Mode(p, def);
                  if (mode.over(level.getGameTime())) {
                     MODES.remove(p.entityId());
                  } else {
                     if (MODES.size() >= 32 && !MODES.containsKey(p.entityId())) {
                        MODES.values().removeIf(m -> m.over(level.getGameTime()));
                        if (MODES.size() >= 32) {
                           return;
                        }
                     }

                     MODES.put(p.entityId(), mode);
                  }
               }
            }
         }
      }
   }

   @Nullable
   public static ClientModes.Mode get(int entityId, double now) {
      ClientModes.Mode mode = MODES.get(entityId);
      if (mode != null && mode.over(now)) {
         MODES.remove(entityId);
         return null;
      } else {
         return mode;
      }
   }

   public static boolean has(int entityId) {
      return !MODES.isEmpty() && MODES.containsKey(entityId);
   }

   public static double poseTick(int entityId, double now) {
      ClientModes.Mode mode = get(entityId, now);
      return mode == null ? Double.NaN : mode.poseTick(now);
   }

   public static double tick(int entityId, CloverModeClock.Kind kind, double now) {
      ClientModes.Mode mode = get(entityId, now);
      return mode == null ? Double.NaN : mode.tick(kind, now);
   }

   public static Map<Integer, ClientModes.Mode> all() {
      return VIEW;
   }

   public static boolean isEmpty() {
      return MODES.isEmpty();
   }

   static void conceal(int entityId) {
      PENDING.remove(entityId);
      MODES.remove(entityId);
   }

   private static void onLoggingOut(LoggingOut event) {
      PENDING.clear();
      MODES.clear();
   }

   private static void onEntityLeave(EntityLeaveLevelEvent event) {
      if (event.getLevel().isClientSide()) {
         int id = event.getEntity().getId();
         PENDING.remove(id);
         MODES.remove(id);
      }
   }

   private static void onLevelUnload(Unload event) {
      if (event.getLevel().isClientSide()) {
         PENDING.clear();
         MODES.clear();
      }
   }

   public record Mode(ModeStatePayload state, CloverMoveDef def) {
      public double s(double now) {
         return Math.max(0.0, now - this.state.startTick());
      }

      public double e(double now) {
         return !this.state.held() && !(now < this.state.endTick()) ? now - this.state.endTick() : Double.NaN;
      }

      public double poseTick(double now) {
         return CloverModeClock.held(this.def.mode(), this.s(now), this.e(now));
      }

      public double tick(CloverModeClock.Kind kind, double now) {
         return CloverModeClock.tick(kind, this.def.mode(), this.s(now), this.e(now));
      }

      public ClientModes.Phase phase(double now) {
         if (!Double.isNaN(this.e(now))) {
            return ClientModes.Phase.END;
         } else {
            return this.s(now) < this.def.mode().hold() ? ClientModes.Phase.ACTIVATION : ClientModes.Phase.HELD;
         }
      }

      public String key(double now) {
         return this.state.moveId() + "@" + this.state.startTick() + (Double.isNaN(this.e(now)) ? "" : "/end");
      }

      boolean over(double now) {
         double e = this.e(now);
         return !Double.isNaN(e) && e >= CloverModeRules.endTicks(this.def);
      }
   }

   private record Pending(ModeStatePayload payload, long receivedTick) {
   }

   public static enum Phase {
      ACTIVATION,
      HELD,
      END;
   }
}
