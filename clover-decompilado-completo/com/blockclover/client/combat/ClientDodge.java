package com.blockclover.client.combat;

import com.blockclover.client.magic.ClientMarsDefense;
import com.blockclover.client.quest.QuestHud;
import com.blockclover.combat.ComboOneMotion;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.network.CloverDodgePayload;
import com.blockclover.registry.CloverSounds;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

public final class ClientDodge {
   private static final Map<Player, CloverDodgePayload> LAST = new WeakHashMap<>();
   private static final Map<Player, Long> RECEIVED_TICK = new WeakHashMap<>();
   private static long clientTick;

   private ClientDodge() {
   }

   public static void register(IEventBus modBus) {
      modBus.addListener(RegisterClientPayloadHandlersEvent.class, event -> event.register(CloverDodgePayload.TYPE, (payload, context) -> receive(payload)));
      NeoForge.EVENT_BUS.addListener(event -> {
         Minecraft mc = Minecraft.getInstance();
         if (mc.level != null && !mc.isPaused()) {
            clientTick++;
         }
      });
      NeoForge.EVENT_BUS.addListener(event -> {
         if (event.getLevel().isClientSide() && event.getEntity() instanceof Player player) {
            LAST.remove(player);
            RECEIVED_TICK.remove(player);
         }
      });
      NeoForge.EVENT_BUS.addListener(event -> {
         LAST.clear();
         RECEIVED_TICK.clear();
      });
   }

   @Nullable
   public static CloverDodgePayload accepted(Player player) {
      return player.isAlive() && !player.isRemoved() ? LAST.get(player) : null;
   }

   static double age(Player player, CloverDodgePayload dodge, float partial) {
      Long received = RECEIVED_TICK.get(player);
      return received != null ? monotonicAge(clientTick, received, partial) : (double)player.level().getGameTime() + partial - dodge.startTick();
   }

   static double monotonicAge(long currentClientTick, long receivedClientTick, float partial) {
      return Math.max(0.0, (double)(currentClientTick - receivedClientTick) + partial);
   }

   private static void receive(CloverDodgePayload dodge) {
      Minecraft minecraft = Minecraft.getInstance();
      ClientLevel level = minecraft.level;
      if (level != null && level.getEntity(dodge.entityId()) instanceof Player player && player.isAlive()) {
         CloverDodgePayload previous = LAST.get(player);
         if (previous == null || previous.startTick() < dodge.startTick()) {
            LAST.put(player, dodge);
            RECEIVED_TICK.put(player, clientTick);
            if (player == minecraft.player) {
               QuestHud.dismissDodgeHint();
            }

            Vec3 at = dodge.origin();
            boolean enhanced = ClientMarsDefense.hasDodge(CloverPlayerGrimoire.equipped(player));
            boolean inWater = !enhanced && level.getFluidState(BlockPos.containing(at)).is(FluidTags.WATER);
            SoundEvent sound = enhanced
               ? (SoundEvent)CloverSounds.DODGE.get()
               : (inWater ? (SoundEvent)CloverSounds.DODGE_WATER.get() : (SoundEvent)CloverSounds.DODGE_DEFAULT.get());
            SimpleSoundInstance cue = new SimpleSoundInstance(sound, SoundSource.PLAYERS, 0.75F, 1.0F, SoundInstance.createUnseededRandom(), at.x, at.y, at.z);
            int offset = ComboOneMotion.dodgeTake(dodge.strafe(), dodge.forward()).soundDelayTicks();
            int delay = Math.clamp(dodge.startTick() + offset - level.getGameTime(), 0, offset);
            if (delay == 0) {
               minecraft.getSoundManager().play(cue);
            } else {
               minecraft.getSoundManager().playDelayed(cue, delay);
            }

            if (!enhanced) {
               BoarDust.emitDefaultDodge(at, dodge.travel(), dodge.startTick(), inWater, dodge.entityId() ^ (int)dodge.startTick());
            }
         }
      }
   }
}
