package com.blockclover.loot;

import com.blockclover.BlockClover;
import com.blockclover.admin.AdminEvents;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.relic.reward.ScrollRewards;
import com.blockclover.rerolls.CloverRerolls;
import com.blockclover.rerolls.RerollRules;
import com.blockclover.rerolls.RerollState;
import com.blockclover.trade.TradeService;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.neoforged.neoforge.common.NeoForge;

public final class WorldEventRewards {
   private static final Set<UUID> DEFERRED = new HashSet<>();

   private WorldEventRewards() {
   }

   private static WorldEventRewards.Mailbox mailbox(MinecraftServer server) {
      return (WorldEventRewards.Mailbox)server.overworld().getDataStorage().computeIfAbsent(WorldEventRewards.Mailbox.TYPE);
   }

   public static void register() {
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getServer().isDedicatedServer()) {
            mailbox(e.getServer());
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> DEFERRED.clear());
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getEntity() instanceof ServerPlayer p && p.level().getServer().isDedicatedServer()) {
            DEFERRED.remove(p.getUUID());
            deliver(p, mailbox(p.level().getServer()), true);
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getEntity() instanceof ServerPlayer p) {
            DEFERRED.remove(p.getUUID());
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> {
         if (!DEFERRED.isEmpty() && e.getServer().isDedicatedServer()) {
            WorldEventRewards.Mailbox box = mailbox(e.getServer());
            Iterator<UUID> it = DEFERRED.iterator();

            while (it.hasNext()) {
               UUID id = it.next();
               ServerPlayer player = e.getServer().getPlayerList().getPlayer(id);
               if (player == null) {
                  it.remove();
               } else if (!TradeService.isCommitting(id)) {
                  it.remove();
                  deliver(player, box, false);
               }
            }
         }
      });
   }

   public static void award(MinecraftServer server, long occurrence, String eventId, Map<UUID, Integer> contributorLevels) {
      if (server.isDedicatedServer()) {
         WorldEventRewards.Mailbox box = mailbox(server);
         if (box.award(occurrence, eventId, contributorLevels, server.overworld().getGameTime())) {
            server.overworld().getDataStorage().scheduleSave();

            for (UUID id : contributorLevels.keySet()) {
               ServerPlayer player = server.getPlayerList().getPlayer(id);
               if (player != null) {
                  deliver(player, box, false);
               }
            }
         }
      }
   }

   private static void deliver(ServerPlayer player, WorldEventRewards.Mailbox box, boolean login) {
      if (!login && TradeService.isCommitting(player.getUUID())) {
         DEFERRED.add(player.getUUID());
      } else {
         WorldEventRewards.Receipt receipt = (WorldEventRewards.Receipt)player.getData(CloverAttachments.EVENT_REWARD_RECEIPT);
         List<WorldEventRewards.Ticket> tickets = box.available(player.getUUID(), receipt.received(), login);
         if (!tickets.isEmpty()) {
            RoadTrinkets.Collection gear = RoadTrinkets.of(player);

            for (WorldEventRewards.Ticket t : tickets) {
               gear = gear.awardEvent(Long.toString(t.occurrence), t.event, t.level, t.created);
            }

            player.setData(CloverAttachments.ROAD_TRINKETS, gear);
            player.setData(CloverAttachments.EVENT_REWARD_RECEIPT, receipt.received(tickets.getLast().occurrence));
         }
      }
   }

   static TrinketLoot.Claim open(ServerPlayer p, String token, RoadTrinkets.PendingChest chest) {
      WorldEventRewards.Mailbox box = mailbox(p.level().getServer());
      WorldEventLoot.Draw draw = WorldEventLoot.draw(chest.quest(), chest.eventLevel(), box.seed(p.getUUID(), Long.parseLong(token)));
      RoadTrinkets.Collection before = RoadTrinkets.of(p);
      LootRules.Chest rolled = LootRules.rollChest(
         LootRules.data(), draw.pool(), RoadTrinkets.wearer(p), LootRules.Counters.ZERO, new LootRules.Rng(draw.gearSeed())
      );
      List<RoadTrinkets.Owned> pieces = new ArrayList<>();
      String source = "event/" + chest.quest();

      for (LootRules.Rolled piece : rolled.pieces()) {
         pieces.add(new RoadTrinkets.Owned(UUID.randomUUID().toString(), piece.base(), piece.rarity(), false, source));
      }

      if (draw.variant() != null) {
         pieces.add(new RoadTrinkets.Owned(UUID.randomUUID().toString(), draw.variant(), draw.rarity(), false, source));
      }

      RoadTrinkets.Opened opened = before.redeem(token, pieces, before.pity());
      p.setData(CloverAttachments.ROAD_TRINKETS, opened.next());
      String scroll = ScrollRewards.event(p, chest.quest(), box.seed(p.getUUID(), Long.parseLong(token)));
      RerollRules.Kind kind = draw.reroll();
      if (kind != null) {
         WorldEventRewards.Receipt receipt = (WorldEventRewards.Receipt)p.getData(CloverAttachments.EVENT_REWARD_RECEIPT);
         p.setData(CloverAttachments.EVENT_REWARD_RECEIPT, receipt.reserve(kind));
         CloverRerolls.set(p, CloverRerolls.of(p));
         AdminEvents.drop(p, kind);
      }

      return new TrinketLoot.Claim(opened.pieces(), kind == null ? "event" : "event_" + kind.name().toLowerCase(Locale.ROOT), ScrollRewards.reveal(p, scroll));
   }

   public static RerollState refill(ServerPlayer p, RerollState wallet) {
      if (!p.hasData(CloverAttachments.EVENT_REWARD_RECEIPT)) {
         return wallet;
      } else {
         WorldEventRewards.Receipt held = (WorldEventRewards.Receipt)p.getData(CloverAttachments.EVENT_REWARD_RECEIPT);
         if (held.grimoire == 0 && held.race == 0 && held.status == 0) {
            return wallet;
         } else {
            WorldEventRewards.Transfer transfer = fill(held, wallet);
            if (transfer.receipt() != held) {
               p.setData(CloverAttachments.EVENT_REWARD_RECEIPT, transfer.receipt());
            }

            return transfer.wallet();
         }
      }
   }

   static WorldEventRewards.Transfer fill(WorldEventRewards.Receipt held, RerollState wallet) {
      int grimoire = Math.min(held.grimoire, 999 - wallet.grimoire());
      int race = Math.min(held.race, 999 - wallet.race());
      int status = Math.min(held.status, 999 - wallet.status());
      return grimoire + race + status == 0
         ? new WorldEventRewards.Transfer(held, wallet)
         : new WorldEventRewards.Transfer(
            new WorldEventRewards.Receipt(held.received, held.grimoire - grimoire, held.race - race, held.status - status),
            new RerollState(
               wallet.grimoire() + grimoire, wallet.race() + race, wallet.status() + status, wallet.bag(), wallet.slots(), wallet.stored(), wallet.pending()
            )
         );
   }

   static final class Mailbox extends SavedData {
      static final Codec<WorldEventRewards.Mailbox> CODEC = RecordCodecBuilder.create(
         i -> i.group(
               Codec.STRING.fieldOf("key").forGetter(m -> Base64.getEncoder().encodeToString(m.key)),
               Codec.LONG.optionalFieldOf("latest", 0L).forGetter(m -> m.latest),
               Codec.unboundedMap(Codec.STRING, WorldEventRewards.Ticket.CODEC.listOf()).optionalFieldOf("mail", Map.of()).forGetter(m -> m.mail)
            )
            .apply(i, WorldEventRewards.Mailbox::new)
      );
      static final SavedDataType<WorldEventRewards.Mailbox> TYPE = new SavedDataType(
         BlockClover.id("world_event_rewards"), WorldEventRewards.Mailbox::new, CODEC
      );
      private final byte[] key;
      private long latest;
      private final Map<String, List<WorldEventRewards.Ticket>> mail;

      Mailbox() {
         this.key = new byte[32];
         new SecureRandom().nextBytes(this.key);
         this.mail = new HashMap<>();
         this.setDirty();
      }

      Mailbox(String key, long latest, Map<String, List<WorldEventRewards.Ticket>> mail) {
         this.key = Base64.getDecoder().decode(key);
         this.latest = latest;
         this.mail = new HashMap<>();
         mail.forEach((id, tickets) -> this.mail.put(id, new ArrayList<>(tickets)));
      }

      boolean award(long occurrence, String event, Map<UUID, Integer> levels, long created) {
         if (occurrence <= this.latest) {
            return false;
         } else {
            WorldEventLoot.variant(event);
            levels.forEach(
               (owner, level) -> this.mail
                  .computeIfAbsent(owner.toString(), unused -> new ArrayList<>())
                  .add(new WorldEventRewards.Ticket(occurrence, event, Math.max(1, level), created))
            );
            this.latest = occurrence;
            this.setDirty();
            return true;
         }
      }

      List<WorldEventRewards.Ticket> available(UUID owner, long received, boolean confirmedOnDisk) {
         String id = owner.toString();
         List<WorldEventRewards.Ticket> mine = this.mail.get(id);
         if (mine == null) {
            return List.of();
         } else {
            if (confirmedOnDisk && mine.removeIf(t -> t.occurrence <= received)) {
               if (mine.isEmpty()) {
                  this.mail.remove(id);
               }

               this.setDirty();
            }

            return mine.stream().filter(t -> t.occurrence > received).toList();
         }
      }

      long seed(UUID owner, long occurrence) {
         try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(this.key, "HmacSHA256"));
            byte[] input = ByteBuffer.allocate(24).putLong(owner.getMostSignificantBits()).putLong(owner.getLeastSignificantBits()).putLong(occurrence).array();
            return ByteBuffer.wrap(mac.doFinal(input)).getLong();
         } catch (GeneralSecurityException var6) {
            throw new IllegalStateException(var6);
         }
      }
   }

   public record Receipt(long received, int grimoire, int race, int status) {
      public static final WorldEventRewards.Receipt EMPTY = new WorldEventRewards.Receipt(0L, 0, 0, 0);
      public static final MapCodec<WorldEventRewards.Receipt> CODEC = RecordCodecBuilder.mapCodec(
         i -> i.group(
               Codec.LONG.optionalFieldOf("received", 0L).forGetter(WorldEventRewards.Receipt::received),
               Codec.intRange(0, Integer.MAX_VALUE).optionalFieldOf("grimoire", 0).forGetter(WorldEventRewards.Receipt::grimoire),
               Codec.intRange(0, Integer.MAX_VALUE).optionalFieldOf("race", 0).forGetter(WorldEventRewards.Receipt::race),
               Codec.intRange(0, Integer.MAX_VALUE).optionalFieldOf("status", 0).forGetter(WorldEventRewards.Receipt::status)
            )
            .apply(i, WorldEventRewards.Receipt::new)
      );

      WorldEventRewards.Receipt received(long occurrence) {
         return new WorldEventRewards.Receipt(occurrence, this.grimoire, this.race, this.status);
      }

      WorldEventRewards.Receipt reserve(RerollRules.Kind kind) {
         return switch (kind) {
            case GRIMOIRE -> new WorldEventRewards.Receipt(this.received, this.grimoire + 1, this.race, this.status);
            case RACE -> new WorldEventRewards.Receipt(this.received, this.grimoire, this.race + 1, this.status);
            case STATUS -> new WorldEventRewards.Receipt(this.received, this.grimoire, this.race, this.status + 1);
         };
      }
   }

   record Ticket(long occurrence, String event, int level, long created) {
      static final Codec<WorldEventRewards.Ticket> CODEC = RecordCodecBuilder.create(
         i -> i.group(
               Codec.LONG.fieldOf("occurrence").forGetter(WorldEventRewards.Ticket::occurrence),
               Codec.STRING.fieldOf("event").forGetter(WorldEventRewards.Ticket::event),
               Codec.intRange(1, Integer.MAX_VALUE).fieldOf("level").forGetter(WorldEventRewards.Ticket::level),
               Codec.LONG.fieldOf("created").forGetter(WorldEventRewards.Ticket::created)
            )
            .apply(i, WorldEventRewards.Ticket::new)
      );
   }

   record Transfer(WorldEventRewards.Receipt receipt, RerollState wallet) {
   }
}
