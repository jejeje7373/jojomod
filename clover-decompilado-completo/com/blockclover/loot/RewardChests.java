package com.blockclover.loot;

import com.blockclover.BlockClover;
import com.blockclover.combat.CloverTaskLock;
import com.blockclover.network.LootRevealPayload;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.people.NpcExitRules;
import com.blockclover.quest.site.SiteGround;
import com.blockclover.registry.CloverEntities;
import com.blockclover.relic.reward.ScrollRewards;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.PlayerTickEvent.Post;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

public final class RewardChests {
   static final int POLL = 20;
   static final int RESTAND = 100;
   static final double LEASH = 48.0;
   static final double AHEAD = 2.0;
   private static final Map<UUID, RewardChests.Standing> STANDING = new HashMap<>();
   private static final List<RewardChestEntity> OPENED = new ArrayList<>();

   private RewardChests() {
   }

   public static void register() {
      WorldEventRewards.register();
      ScrollRewards.register();
      RewardChestEntity.setInteractHandler(RewardChests::open);
      NeoForge.EVENT_BUS.addListener(RewardChests::playerTick);
      NeoForge.EVENT_BUS.addListener(RewardChests::serverTick);
      NeoForge.EVENT_BUS.addListener(e -> {
         RewardChests.Standing s = STANDING.remove(e.getEntity().getUUID());
         if (s != null && !s.chest.isOpen()) {
            s.chest.discard();
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> {
         STANDING.clear();
         OPENED.clear();
      });
   }

   @Nullable
   public static RewardChestEntity standing(ServerPlayer player) {
      RewardChests.Standing s = STANDING.get(player.getUUID());
      return s == null ? null : s.chest;
   }

   public static List<RewardChestEntity> opened() {
      return List.copyOf(OPENED);
   }

   private static void playerTick(Post event) {
      if (event.getEntity() instanceof ServerPlayer player && (player.tickCount + player.getId()) % 20 == 0) {
         UUID id = player.getUUID();
         String token = RoadTrinkets.of(player).oldestChest();
         RewardChests.Standing s = STANDING.get(id);
         int now = player.level().getServer().getTickCount();
         if (s != null && !s.token.equals(token)) {
            STANDING.remove(id);
            if (!s.chest.isOpen()) {
               s.chest.discard();
            }

            s = null;
         }

         if (token != null) {
            if (s != null) {
               boolean lost = s.chest.isRemoved() || s.chest.level() != player.level() || s.chest.distanceToSqr(player) > 2304.0;
               if (!lost || now - s.stoodAt < 100) {
                  return;
               }

               s.chest.discard();
               STANDING.remove(id);
            }

            if (player.isAlive() && !player.isSpectator() && !CloverTaskLock.active(player) && !QuestService.dialogueOpen(player)) {
               Vec3 at = spot(player, RoadTrinkets.of(player).chests().get(token).eventLevel() > 0);
               if (at != null) {
                  float yaw = (float)Math.toDegrees(Math.atan2(-(player.getX() - at.x), player.getZ() - at.z));
                  RewardChestEntity chest = RewardChestEntity.spawn(player.level(), at, yaw, "common", id, true);
                  if (chest != null) {
                     STANDING.put(id, new RewardChests.Standing(token, chest, now));
                  }
               }
            }
         }
      }
   }

   @Nullable
   private static Vec3 spot(ServerPlayer player, boolean eventCrate) {
      EntityDimensions body = CloverEntities.REWARD_CHEST.get().getDimensions();

      for (float turn : new float[]{0.0F, -50.0F, 50.0F, -90.0F, 90.0F}) {
         float rad = (player.getYRot() + turn) * (float) (Math.PI / 180.0);
         Vec3 ahead = player.position().add(-Mth.sin(rad) * 2.0, 0.0, Mth.cos(rad) * 2.0);
         Vec3 at = eventCrate
            ? SiteGround.nearReachable(player.level(), ahead, 3, body, null, player.position())
            : SiteGround.near(player.level(), ahead, 3, body);
         if (at != null
            && at.distanceToSqr(player.position()) >= 1.0
            && player.level().getEntitiesOfClass(RewardChestEntity.class, new AABB(at, at).inflate(0.6), other -> other.broadcastToPlayer(player)).isEmpty()) {
            return at;
         }
      }

      return null;
   }

   private static InteractionResult open(ServerPlayer player, RewardChestEntity chest) {
      RewardChests.Standing s = STANDING.get(player.getUUID());
      if (s == null || s.chest != chest || !player.getUUID().equals(chest.owner())) {
         return InteractionResult.PASS;
      } else if (player.isWithinEntityInteractionRange(chest, 1.0)
         && player.isAlive()
         && !player.isSpectator()
         && !player.isRemoved()
         && !CloverTaskLock.active(player)
         && !QuestService.dialogueOpen(player)) {
         RoadTrinkets.PendingChest record = RoadTrinkets.of(player).chests().get(s.token);
         TrinketLoot.Claim claim = TrinketLoot.claim(player, s.token);
         List<RoadTrinkets.Owned> pieces = claim.pieces();
         STANDING.remove(player.getUUID());
         if (record != null && !pieces.isEmpty()) {
            LootRules.Data d = LootRules.data();
            String top = pieces.stream()
               .map(RoadTrinkets.Owned::rarity)
               .max((a, b) -> Integer.compare(LootRules.rarityOrder(d, a), LootRules.rarityOrder(d, b)))
               .orElse("common");
            chest.setRarity(top);
            chest.triggerOpen();
            OPENED.add(chest);
            BlockClover.LOGGER
               .info(
                  "Loot: {} opened a {} chest for {}: {}",
                  new Object[]{player.getPlainTextName(), record.pool(), record.quest(), pieces.stream().map(o -> o.rarity() + " " + o.base()).toList()}
               );
            PacketDistributor.sendToPlayer(
               player, LootRevealPayload.of(true, claim.revealPool(), record.quest(), pieces, claim.scrolls()), new CustomPacketPayload[0]
            );
            return InteractionResult.SUCCESS;
         } else {
            chest.discard();
            return InteractionResult.FAIL;
         }
      } else {
         return InteractionResult.FAIL;
      }
   }

   private static void serverTick(net.neoforged.neoforge.event.tick.ServerTickEvent.Post event) {
      if (!OPENED.isEmpty() && event.getServer().getTickCount() % 20 == 0) {
         NpcExitRules.Config cfg = NpcExitRules.Config.DEFAULT;
         OPENED.removeIf(chest -> {
            if (chest.isRemoved()) {
               return true;
            } else if (chest.ticksInState() < 20L) {
               return false;
            } else {
               List<NpcExitRules.Viewer> viewers = new ArrayList<>();
               if (chest.owner() != null && chest.level() instanceof ServerLevel level && level.getPlayerByUUID(chest.owner()) instanceof ServerPlayer owner) {
                  viewers.add(new NpcExitRules.Viewer(owner.getX(), owner.getZ(), owner.getYRot()));
               }

               if (!NpcExitRules.unseenBy(cfg, chest.getX(), chest.getZ(), viewers, cfg.nearRadius())) {
                  return false;
               } else {
                  chest.discard();
                  return true;
               }
            }
         });
      }
   }

   private record Standing(String token, RewardChestEntity chest, int stoodAt) {
   }
}
