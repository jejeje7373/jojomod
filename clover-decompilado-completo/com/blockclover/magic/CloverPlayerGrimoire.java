package com.blockclover.magic;

import com.blockclover.BlockClover;
import com.blockclover.ceremony.CeremonyBookAppearance;
import com.blockclover.combat.CloverLuckCombat;
import com.blockclover.combat.CloverMarsCombat;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverStats;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import org.jspecify.annotations.Nullable;

public record CloverPlayerGrimoire(List<String> books) {
   public static final CloverPlayerGrimoire NONE = new CloverPlayerGrimoire(List.of());
   public static final MapCodec<CloverPlayerGrimoire> CODEC = Codec.STRING
      .listOf()
      .fieldOf("books")
      .xmap(CloverPlayerGrimoire::new, CloverPlayerGrimoire::books);
   public static final StreamCodec<ByteBuf, CloverPlayerGrimoire> STREAM_CODEC = ByteBufCodecs.stringUtf8(64)
      .apply(ByteBufCodecs.list(64))
      .map(CloverPlayerGrimoire::new, CloverPlayerGrimoire::books);
   private static final Map<String, CloverGrimoires.Book> EDITIONS = CloverGrimoires.books()
      .stream()
      .collect(Collectors.toUnmodifiableMap(CloverGrimoires.Book::id, Function.identity()));

   public CloverPlayerGrimoire(List<String> books) {
      books = List.copyOf(books);
      this.books = books;
   }

   public static CloverPlayerGrimoire of(Player player) {
      return (CloverPlayerGrimoire)player.getData(CloverAttachments.BOUND_GRIMOIRES);
   }

   @Nullable
   public static CloverGrimoires.Book owned(Player player) {
      List<String> books = of(player).books;
      return books.isEmpty() ? null : EDITIONS.get(books.getFirst());
   }

   @Nullable
   public static CloverGrimoires.Book equipped(LivingEntity entity) {
      if (entity instanceof Player player && PagePresentation.presentingBound(player)) {
         return owned(player);
      } else if (entity.getMainHandItem().getItem() instanceof CloverGrimoireItem item) {
         return item.book();
      } else {
         return entity instanceof Player player ? owned(player) : null;
      }
   }

   public static boolean is(LivingEntity entity, String id) {
      CloverGrimoires.Book book = equipped(entity);
      return book != null && book.id().equals(id);
   }

   public static ItemStack stack(LivingEntity entity) {
      ItemStack held = entity.getMainHandItem();
      if (held.getItem() instanceof CloverGrimoireItem) {
         return held;
      } else {
         CloverGrimoires.Book book = equipped(entity);
         return book == null ? ItemStack.EMPTY : stack(book);
      }
   }

   public static ItemStack stack(CloverGrimoires.Book book) {
      return CeremonyBookAppearance.mark(new ItemStack((ItemLike)BuiltInRegistries.ITEM.getOptional(BlockClover.id(book.item())).orElseThrow()));
   }

   public static void acquire(ServerPlayer player, CloverGrimoires.Book book) {
      if (!of(player).books.contains(book.id())) {
         bind(player, book);
      }
   }

   public static void bind(ServerPlayer player, CloverGrimoires.Book book) {
      List<String> current = of(player).books;
      if (current.isEmpty() || !book.id().equals(current.getFirst())) {
         ArrayList<String> books = new ArrayList<>(current);
         int existing = books.indexOf(book.id());
         if (existing < 0) {
            books.addFirst(book.id());
         } else {
            Collections.rotate(books, -existing);
         }

         player.setData(CloverAttachments.BOUND_GRIMOIRES, new CloverPlayerGrimoire(books));
         CloverLuckCombat.clearEquipment(player);
         CloverMarsCombat.clearModes(player);
         CloverModeService.forceStop(player);
         CloverPages.refresh(player);
         CloverStats.grimoireChanged(player);
      }
   }
}
