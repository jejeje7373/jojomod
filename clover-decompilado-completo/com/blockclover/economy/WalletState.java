package com.blockclover.economy;

import com.blockclover.BlockClover;
import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.MapLike;
import com.mojang.serialization.RecordBuilder;
import com.mojang.serialization.MapCodec.ResultFunction;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.attachment.IAttachmentHolder;
import net.neoforged.neoforge.attachment.IAttachmentSerializer;

public record WalletState(long premium, long yule, List<String> owned, List<WalletState.Entry> history, List<String> references, List<StoreGrant.Credit> credits) {
   public static final int HISTORY = 50;
   public static final WalletState EMPTY = new WalletState(0L, 0L, List.of(), List.of(), List.of());
   static final MapCodec<WalletState> CODEC = RecordCodecBuilder.mapCodec(
      i -> i.group(
            quoting("premium", Codec.LONG).optionalFieldOf("premium", 0L).forGetter(WalletState::premium),
            quoting("yule", Codec.LONG).optionalFieldOf("yule", 0L).forGetter(WalletState::yule),
            quoting("owned", Codec.STRING).listOf().optionalFieldOf("owned", List.of()).forGetter(WalletState::owned),
            quoting("history", WalletState.Entry.CODEC).listOf().optionalFieldOf("history", List.of()).forGetter(WalletState::history),
            quoting("references", Codec.STRING).listOf().optionalFieldOf("references", List.of()).forGetter(WalletState::references),
            quoting("store_credits", StoreGrant.Credit.CODEC).listOf().optionalFieldOf("store_credits", List.of()).forGetter(WalletState::credits)
         )
         .apply(i, WalletState::new)
   );
   public static final IAttachmentSerializer<WalletState> SAVED = new IAttachmentSerializer<WalletState>() {
      public WalletState read(IAttachmentHolder holder, ValueInput input) {
         return input.read(WalletState.reading(holder instanceof Player player ? Wallet.who(player) : holder.toString())).orElse(WalletState.EMPTY);
      }

      public boolean write(WalletState wallet, ValueOutput output) {
         output.store(WalletState.CODEC, wallet);
         return true;
      }
   };
   public static final StreamCodec<ByteBuf, WalletState> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.VAR_LONG,
      WalletState::premium,
      ByteBufCodecs.VAR_LONG,
      WalletState::yule,
      ByteBufCodecs.stringUtf8(64).apply(ByteBufCodecs.list(1024)),
      WalletState::owned,
      WalletState.Entry.STREAM_CODEC.apply(ByteBufCodecs.list(50)),
      WalletState::history,
      (premium, yule, owned, history) -> new WalletState(premium, yule, owned, history, List.of())
   );

   public WalletState(long premium, long yule, List<String> owned, List<WalletState.Entry> history, List<String> references) {
      this(premium, yule, owned, history, references, List.of());
   }

   public WalletState(long premium, long yule, List<String> owned, List<WalletState.Entry> history, List<String> references, List<StoreGrant.Credit> credits) {
      premium = Math.max(0L, premium);
      yule = Math.max(0L, yule);
      owned = List.copyOf(owned);
      history = List.copyOf(history.size() > 50 ? history.subList(history.size() - 50, history.size()) : history);
      references = List.copyOf(references);
      credits = List.copyOf(credits);
      this.premium = premium;
      this.yule = yule;
      this.owned = owned;
      this.history = history;
      this.references = references;
      this.credits = credits;
   }

   static MapCodec<WalletState> reading(final String owner) {
      return CODEC.mapResult(new ResultFunction<WalletState>() {
         public <T> DataResult<WalletState> apply(DynamicOps<T> ops, MapLike<T> input, DataResult<WalletState> read) {
            return read.promotePartial(lost -> BlockClover.LOGGER.error("Mana Essence: lost from the damaged wallet of {}: {}", owner, lost));
         }

         public <T> RecordBuilder<T> coApply(DynamicOps<T> ops, WalletState wallet, RecordBuilder<T> written) {
            return written;
         }
      });
   }

   static <A> Codec<A> quoting(final String name, Codec<A> codec) {
      return codec.mapResult(new com.mojang.serialization.Codec.ResultFunction<A>() {
         public <T> DataResult<Pair<A, T>> apply(DynamicOps<T> ops, T input, DataResult<Pair<A, T>> read) {
            return read.mapError(error -> name + " " + input + " (" + error + ")");
         }

         public <T> DataResult<T> coApply(DynamicOps<T> ops, A value, DataResult<T> written) {
            return written;
         }
      });
   }

   public boolean owns(String id) {
      return this.owned.contains(id);
   }

   public boolean applied(String reference) {
      return !reference.isEmpty() && this.references.contains(reference);
   }

   WalletState with(WalletState.Entry entry) {
      long balance = this.premium + entry.amount();
      if (entry.amount() > 0L && balance < 0L) {
         balance = Long.MAX_VALUE;
      }

      return new WalletState(
         balance,
         this.yule,
         this.owned,
         append(this.history, entry),
         entry.reference().isEmpty() ? this.references : append(this.references, entry.reference()),
         StoreGrant.spent(this.credits, Math.max(0L, this.premium - Math.max(0L, balance)), 0, 0, 0)
      );
   }

   WalletState spentRolls(int grimoire, int race, int status) {
      List<StoreGrant.Credit> next = StoreGrant.spent(this.credits, 0L, grimoire, race, status);
      return next.equals(this.credits) ? this : new WalletState(this.premium, this.yule, this.owned, this.history, this.references, next);
   }

   StoreGrant remaining(String id) {
      return this.credits.stream().filter(c -> c.order().equals(id)).findFirst().map(StoreGrant.Credit::left).orElse(StoreGrant.EMPTY);
   }

   WalletState record(StoreOrder order, StoreGrant actual, long time) {
      boolean refund = order.revoked() != 0L;
      String reference = refund ? order.reversal() : order.reference();
      List<String> wardrobe = this.owned;
      if (!actual.outfit().isEmpty()) {
         wardrobe = refund ? this.owned.stream().filter(id -> !id.equals(actual.outfit())).toList() : append(this.owned, actual.outfit());
      }

      List<StoreGrant.Credit> next = refund
         ? this.credits.stream().filter(c -> !c.order().equals(order.id())).toList()
         : append(this.credits, new StoreGrant.Credit(order.id(), actual));
      long delta = refund ? -actual.essence() : actual.essence();
      List<WalletState.Entry> log = delta == 0L
         ? this.history
         : append(this.history, new WalletState.Entry(time, refund ? "take" : "grant", delta, "store", reference));
      return new WalletState(this.premium + delta, this.yule, wardrobe, log, append(this.references, reference), next);
   }

   public WalletState charged(String id, long price, long time) {
      if (price > 0L && price <= this.premium) {
         return this.with(new WalletState.Entry(time, "purchase", -price, id, ""));
      } else {
         throw new IllegalArgumentException("Invalid purchase amount " + price);
      }
   }

   WalletState bought(String id, long price, long time) {
      WalletState paid = this.charged(id, price, time);
      return new WalletState(paid.premium, this.yule, append(this.owned, id), paid.history, this.references, paid.credits);
   }

   private static <T> List<T> append(List<T> list, T value) {
      List<T> out = new ArrayList<>(list);
      out.add(value);
      return out;
   }

   public record Entry(long time, String kind, long amount, String subject, String reference) {
      public static final Codec<WalletState.Entry> CODEC = RecordCodecBuilder.create(
         i -> i.group(
               Codec.LONG.optionalFieldOf("time", 0L).forGetter(WalletState.Entry::time),
               Codec.STRING.optionalFieldOf("kind", "").forGetter(WalletState.Entry::kind),
               Codec.LONG.optionalFieldOf("amount", 0L).forGetter(WalletState.Entry::amount),
               Codec.STRING.optionalFieldOf("subject", "").forGetter(WalletState.Entry::subject),
               Codec.STRING.optionalFieldOf("reference", "").forGetter(WalletState.Entry::reference)
            )
            .apply(i, WalletState.Entry::new)
      );
      public static final StreamCodec<ByteBuf, WalletState.Entry> STREAM_CODEC = StreamCodec.composite(
         ByteBufCodecs.VAR_LONG,
         WalletState.Entry::time,
         ByteBufCodecs.stringUtf8(16),
         WalletState.Entry::kind,
         ByteBufCodecs.VAR_LONG,
         WalletState.Entry::amount,
         ByteBufCodecs.stringUtf8(128),
         WalletState.Entry::subject,
         (time, kind, amount, subject) -> new WalletState.Entry(time, kind, amount, subject, "")
      );
   }
}
