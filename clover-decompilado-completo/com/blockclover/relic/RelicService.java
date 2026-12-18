package com.blockclover.relic;

import com.blockclover.BlockClover;
import com.blockclover.admin.AdminAnalytics;
import com.blockclover.combat.Binds;
import com.blockclover.combat.CloverTaskLock;
import com.blockclover.combat.HitStun;
import com.blockclover.loot.RoadTrinkets;
import com.blockclover.magic.CloverCastService;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.relic.net.RelicCastPayload;
import com.blockclover.relic.net.RelicCastStatePayload;
import com.blockclover.relic.net.RelicEnterPayload;
import com.blockclover.relic.net.RelicEquipPayload;
import com.blockclover.relic.net.RelicPickOfferPayload;
import com.blockclover.relic.net.RelicPickPayload;
import com.blockclover.relic.net.RelicRateLimit;
import com.blockclover.relic.net.RelicRefusalPayload;
import com.blockclover.relic.net.RelicStatePayload;
import com.blockclover.relic.place.PlaceService;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jspecify.annotations.Nullable;

public final class RelicService {
   private static final RelicRateLimit RATE = RelicRateLimit.standard();

   private RelicService() {
   }

   public static void register() {
      RelicData.register();
      RelicSpells.registerAll();
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getEntity() instanceof ServerPlayer p) {
            loggedIn(p);
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getEntity() instanceof ServerPlayer p) {
            sync(p);
            castEnded(p);
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getEntity() instanceof ServerPlayer p) {
            sync(p);
            castEnded(p);
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getEntity() instanceof ServerPlayer p) {
            loggedOut(p);
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getPlayer() == null) {
            e.getPlayerList().getPlayers().forEach(RelicService::sync);
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> started(e.getServer()));
      RelicRunService.register();
   }

   public static RelicState get(ServerPlayer player) {
      return (RelicState)player.getData(CloverAttachments.RELIC);
   }

   public static void set(ServerPlayer player, RelicState next) {
      if (!next.equals(get(player))) {
         player.setData(CloverAttachments.RELIC, next);
         sync(player);
      }
   }

   public static boolean grant(ServerPlayer player, String id, int count) {
      return id != null && grant(player, Map.of(id, count));
   }

   public static boolean grant(ServerPlayer player, Map<String, Integer> amounts) {
      if (!RelicSwitch.on(player.level().getServer())) {
         return false;
      } else {
         RelicDefs defs = RelicData.defs();
         if (defs == null) {
            return false;
         } else {
            Optional<RelicState> next = RelicRules.grant(get(player), defs, amounts);
            if (next.isEmpty()) {
               return false;
            } else {
               set(player, next.get());
               amounts.forEach((id, count) -> RelicNotices.stored(player, id, count));
               return true;
            }
         }
      }
   }

   public static void sync(ServerPlayer player) {
      if (RelicSwitch.on(player.level().getServer())) {
         RelicState state = get(player);
         PacketDistributor.sendToPlayer(
            player, new RelicStatePayload(state, now(player.level().getServer()), System.currentTimeMillis()), new CustomPacketPayload[0]
         );
         state.picks().forEach(pick -> PacketDistributor.sendToPlayer(player, RelicPickOfferPayload.of(pick), new CustomPacketPayload[0]));
      }
   }

   private static void loggedIn(ServerPlayer player) {
      MinecraftServer server = player.level().getServer();
      if (RelicSwitch.on(server)) {
         long nowMs = System.currentTimeMillis();
         RelicDefs defs = RelicData.defs();
         if (defs != null) {
            RelicRunData runs = RelicRunData.of(server);
            RelicRuns before = runs.runs();
            if (RelicRunService.canRejoin(player, before)) {
               RelicRunRules.Relog relog = RelicRunRules.relogged(before, player.getUUID(), nowMs, defs.rules().relogGraceMs());
               runs.set(server, relog.runs());
               RelicRunService.endFailedByRelog(server, before, relog.runs());
               if (relog.entrance()) {
                  toRunEntrance(player);
               }
            }
         }

         RelicState state = get(player);
         RelicState next = state.expireLockouts(nowMs);
         if (!next.equals(state)) {
            player.setData(CloverAttachments.RELIC, next);
         }

         sync(player);
         PlaceService.syncChoiceFor(player);
      }
   }

   static void toRunEntrance(ServerPlayer player) {
      RelicRunService.toEntrance(player);
   }

   private static void loggedOut(ServerPlayer player) {
      RATE.forget(player.getUUID());
      RelicRunService.forget(player.getUUID());
      MinecraftServer server = player.level().getServer();
      if (RelicSwitch.on(server)) {
         RelicRunData runs = RelicRunData.of(server);
         runs.set(server, RelicRunRules.left(runs.runs(), player.getUUID(), System.currentTimeMillis()));
      }
   }

   private static void started(MinecraftServer server) {
      if (RelicSwitch.on(server)) {
         for (RelicRun run : RelicRunData.of(server).takeFailedOnLoad()) {
            for (UUID member : run.members()) {
               AdminAnalytics.count(server, member, "dungeon.loss." + run.dungeonId(), 1L);
            }

            BlockClover.LOGGER.info("Relics: run {} in {} was running at shutdown, marked failed", run.runId(), run.dungeonId());
         }
      }
   }

   public static void cast(RelicCastPayload payload, IPayloadContext context) {
      ServerPlayer player = admit(context);
      if (player != null) {
         Optional<Slot> slot = payload.validate();
         RelicDefs defs = RelicData.defs();
         if (!slot.isEmpty() && defs != null) {
            RelicRules.Facts facts = facts(player, slot.get(), defs);
            if (RelicRules.isPress(slot.get(), facts)) {
               press(player, slot.get());
            } else {
               Optional<RelicRules.Refusal> refusal = RelicRules.canStart(slot.get(), facts);
               if (refusal.isPresent()) {
                  refuse(player, "cast", slot.get(), refusal.get());
               } else {
                  start(player, slot.get(), facts.state().equipped(slot.get()), defs);
               }
            }
         }
      }
   }

   static void start(ServerPlayer player, Slot slot, String relicId, RelicDefs defs) {
      String move = slot == Slot.TOME ? defs.tomes().get(relicId).move() : defs.scrolls().get(relicId).move();
      if (RelicData.moveBeats(move) != null && RelicSpells.get(move) != null) {
         CloverCastService.startRelic(player, slot, move).ifPresent(reason -> refuse(player, "cast", slot, reason));
      } else {
         refuse(player, "cast", slot, RelicRules.Refusal.UNREADABLE);
      }
   }

   public static void castStarted(ServerPlayer player, Slot slot, String relicId, long startTick, long endTick) {
      MinecraftServer server = player.level().getServer();
      if (RelicSwitch.on(server) && server.getPlayerList().getPlayer(player.getUUID()) == player) {
         if (slot == Slot.SCROLL) {
            AdminAnalytics.count(player, "scroll.used." + relicId, 1L);
         }

         PacketDistributor.sendToPlayer(player, RelicCastStatePayload.started(slot, relicId, startTick, endTick), new CustomPacketPayload[0]);
      }
   }

   public static void castEnded(ServerPlayer player) {
      MinecraftServer server = player.level().getServer();
      if (RelicSwitch.on(server) && server.getPlayerList().getPlayer(player.getUUID()) == player) {
         PacketDistributor.sendToPlayer(player, RelicCastStatePayload.IDLE, new CustomPacketPayload[0]);
      }
   }

   public static void enter(RelicEnterPayload payload, IPayloadContext context) {
      ServerPlayer player = admit(context);
      if (player != null && payload.validate()) {
         RelicRunService.handleEnter(player, payload.placeId(), payload.enter());
      }
   }

   static void press(ServerPlayer player, Slot slot) {
      CloverCastService.pressRelic(player, slot);
   }

   public static boolean release(ServerPlayer player, Slot slot, String relicId) {
      if (!RelicSwitch.on(player.level().getServer())) {
         return false;
      } else {
         RelicDefs defs = RelicData.defs();
         TomeDef tome = defs == null ? null : defs.tomes().get(relicId);
         if (defs != null && (slot != Slot.TOME || tome != null) && (slot != Slot.SCROLL || defs.scrolls().containsKey(relicId))) {
            int cooldown = tome != null ? tome.cooldownTicks() : defs.rules().scrollSlotCooldownTicks();
            Optional<RelicState> next = RelicRules.release(get(player), slot, relicId, now(player.level().getServer()), cooldown);
            next.ifPresent(state -> set(player, state));
            return next.isPresent();
         } else {
            return false;
         }
      }
   }

   public static void equip(RelicEquipPayload payload, IPayloadContext context) {
      ServerPlayer player = admit(context);
      if (player != null) {
         Optional<Slot> slot = payload.validate();
         RelicDefs defs = RelicData.defs();
         if (!slot.isEmpty() && defs != null) {
            String id = payload.id();
            boolean known = slot.get() == Slot.TOME ? defs.tomes().containsKey(id) : defs.scrolls().containsKey(id);
            RelicState state = get(player);
            Optional<RelicRules.Refusal> refusal = RelicRules.checkEquip(slot.get(), id, state, known, castingSlot(player));
            if (refusal.isPresent()) {
               refuse(player, "equip", slot.get(), refusal.get());
            } else {
               set(player, state.equip(slot.get(), id));
            }
         }
      }
   }

   public static void pick(RelicPickPayload payload, IPayloadContext context) {
      ServerPlayer player = admit(context);
      if (player != null && payload.validate()) {
         RelicDefs defs = RelicData.defs();
         if (defs != null) {
            HashSet<String> known = new HashSet<>(defs.tomes().keySet());
            known.addAll(defs.scrolls().keySet());
            RelicRules.PickResult result = RelicRules.pick(get(player), payload.pickId(), payload.index(), known);
            if (result.consumed()) {
               set(player, result.state());
               PlaceService.onPickTaken(player, payload.pickId());
               notice(player, "blockclover.relic.pick.fallback");
            } else if (result.refusal() != null) {
               String key = RelicNotices.refusedKey(null, result.refusal());
               if (result.refusal() == RelicRules.Refusal.FULL) {
                  notice(player, key);
               }

               PacketDistributor.sendToPlayer(player, new RelicRefusalPayload("pick", result.refusal().name(), key, 0L, ""), new CustomPacketPayload[0]);
            } else {
               set(player, result.state());
               PlaceService.onPickTaken(player, payload.pickId());
               if (result.relicId() != null) {
                  RelicNotices.stored(player, result.relicId(), 1);
               }
            }
         }
      }
   }

   @Nullable
   private static ServerPlayer admit(IPayloadContext context) {
      if (context.player() instanceof ServerPlayer player) {
         MinecraftServer server = player.level().getServer();
         if (!RelicSwitch.on(server)) {
            return null;
         } else {
            return RATE.allow(player.getUUID(), server.overworld().getGameTime()) ? player : null;
         }
      } else {
         return null;
      }
   }

   static RelicRules.Facts facts(ServerPlayer player, Slot slot, RelicDefs defs) {
      RelicState state = get(player);
      String id = state.equipped(slot);
      boolean known = slot == Slot.TOME ? defs.tomes().containsKey(id) : defs.scrolls().containsKey(id);
      return new RelicRules.Facts(
         player.isAlive(),
         player.isSpectator(),
         CloverTaskLock.sceneActive(player),
         HitStun.isStunned(player) || Binds.isBound(player),
         castingSlot(player),
         now(player.level().getServer()),
         state,
         known
      );
   }

   @Nullable
   private static Slot castingSlot(ServerPlayer player) {
      CloverCastService.Running running = CloverCastService.casting(player);
      return running == null ? null : running.slot();
   }

   static long now(MinecraftServer server) {
      return server.overworld().getGameTime();
   }

   private static void refuse(ServerPlayer player, String kind, @Nullable Slot slot, RelicRules.Refusal refusal) {
      String key = RelicNotices.refusedKey(slot, refusal);
      notice(player, key);
      PacketDistributor.sendToPlayer(
         player, new RelicRefusalPayload(kind, refusal.name(), key, 0L, slot == null ? "" : slot.name()), new CustomPacketPayload[0]
      );
   }

   private static void notice(ServerPlayer player, String key) {
      RoadTrinkets.notice(player, "blocked", key);
   }
}
