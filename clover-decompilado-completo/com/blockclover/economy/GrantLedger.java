package com.blockclover.economy;

import com.blockclover.BlockClover;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

public final class GrantLedger extends SavedData {
   static final Codec<GrantLedger> CODEC = RecordCodecBuilder.create(
      i -> i.group(
            GrantLedger.Waiting.CODEC.listOf().optionalFieldOf("grants", List.of()).forGetter(l -> List.copyOf(l.grants)),
            StoreOrder.CODEC.listOf().optionalFieldOf("store_orders", List.of()).forGetter(l -> List.copyOf(l.orders.values()))
         )
         .apply(i, GrantLedger::new)
   );
   static final SavedDataType<GrantLedger> TYPE = new SavedDataType(BlockClover.id("seal_grants"), GrantLedger::new, CODEC);
   private final List<GrantLedger.Waiting> grants;
   private final Map<String, StoreOrder> orders = new LinkedHashMap<>();
   private final Map<UUID, List<String>> pending = new HashMap<>();

   GrantLedger() {
      this(List.of(), List.of());
   }

   private GrantLedger(List<GrantLedger.Waiting> grants, List<StoreOrder> orders) {
      this.grants = new ArrayList<>(grants);

      for (StoreOrder order : orders) {
         this.index(order);
      }
   }

   private void index(StoreOrder order) {
      this.orders.put(order.id(), order);
      List<String> ids = this.pending.computeIfAbsent(order.player(), ignored -> new ArrayList<>());
      ids.add(order.id());
   }

   StoreOrder order(String id) {
      return this.orders.get(id);
   }

   boolean submit(StoreOrder order) {
      if (this.orders.containsKey(order.id())) {
         return false;
      } else {
         this.index(order);
         this.setDirty();
         return true;
      }
   }

   StoreOrder reverse(String id, long time) {
      StoreOrder original = this.orders.get(id);
      if (original != null && original.revoked() == 0L) {
         StoreOrder refund = original.revoke(time);
         this.orders.put(id, refund);
         List<String> ids = this.pending.computeIfAbsent(refund.player(), ignored -> new ArrayList<>());
         if (!ids.contains(id)) {
            ids.add(id);
         }

         this.setDirty();
         return refund;
      } else {
         return null;
      }
   }

   List<StoreOrder> pending(UUID player) {
      return this.pending.getOrDefault(player, List.of()).stream().map(this.orders::get).toList();
   }

   void delivered(StoreOrder order) {
      List<String> ids = this.pending.get(order.player());
      if (ids != null) {
         ids.remove(order.id());
         if (ids.isEmpty()) {
            this.pending.remove(order.player());
         }
      }
   }

   static GrantLedger of(MinecraftServer server) {
      return (GrantLedger)server.overworld().getDataStorage().computeIfAbsent(TYPE);
   }

   boolean waiting(UUID player, String reference) {
      return this.grants.stream().anyMatch(g -> g.player().equals(player) && g.entry().reference().equals(reference));
   }

   void add(UUID player, WalletState.Entry entry) {
      this.grants.add(new GrantLedger.Waiting(player, entry));
      this.setDirty();
   }

   WalletState settle(UUID player, WalletState loaded) {
      if (this.grants.removeIf(g -> g.player().equals(player) && loaded.applied(g.entry().reference()))) {
         this.setDirty();
      }

      WalletState wallet = loaded;

      for (GrantLedger.Waiting grant : this.grants) {
         if (grant.player().equals(player)) {
            wallet = wallet.with(grant.entry());
         }
      }

      return wallet;
   }

   boolean revoke(UUID player, long amount) {
      if (amount <= 0L) {
         return false;
      } else {
         long left = amount;
         boolean changed = false;

         for (int i = this.grants.size() - 1; i >= 0 && left > 0L; i--) {
            GrantLedger.Waiting g = this.grants.get(i);
            if (g.player().equals(player)) {
               long had = g.entry().amount();
               if (had <= left) {
                  this.grants.remove(i);
                  left -= had;
               } else {
                  WalletState.Entry e = g.entry();
                  this.grants.set(i, new GrantLedger.Waiting(player, new WalletState.Entry(e.time(), e.kind(), had - left, e.subject(), e.reference())));
                  left = 0L;
               }

               changed = true;
            }
         }

         if (changed) {
            this.setDirty();
         }

         return changed;
      }
   }

   private record Waiting(UUID player, WalletState.Entry entry) {
      static final Codec<GrantLedger.Waiting> CODEC = WalletState.quoting(
         "grant",
         RecordCodecBuilder.create(
               i -> i.group(
                     UUIDUtil.CODEC.fieldOf("player").forGetter(GrantLedger.Waiting::player),
                     WalletState.Entry.CODEC.fieldOf("entry").forGetter(GrantLedger.Waiting::entry)
                  )
                  .apply(i, GrantLedger.Waiting::new)
            )
            .validate(
               g -> g.entry().amount() >= 1L && !g.entry().reference().isEmpty() ? DataResult.success(g) : DataResult.error(() -> "no amount or no reference")
            )
      );
   }
}
