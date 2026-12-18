package com.blockclover.loot;

import com.blockclover.BlockClover;
import com.blockclover.network.LootRevealPayload;
import com.blockclover.quest.QuestNoticesPayload;
import com.blockclover.quest.QuestState;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.registry.CloverItems;
import com.blockclover.trade.TradeService;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

public final class TrinketTrade {
   static final String PIECE = "blockclover_trinket";
   static final String SEAL = "blockclover_seal";
   static final String TAMPERED = "blockclover.loot.unwrap.tampered";
   static final String SPENT = "blockclover.loot.unwrap.spent";
   static final String REFUSED = "blockclover.loot.unwrap.refused";

   private TrinketTrade() {
   }

   public static void register() {
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getEntity() instanceof ServerPlayer player) {
            returnOnLogin(player);
         }
      });
   }

   public static TrinketTrade.Ledger ledger(MinecraftServer server) {
      return (TrinketTrade.Ledger)server.overworld().getDataStorage().computeIfAbsent(TrinketTrade.Ledger.TYPE);
   }

   @Nullable
   static String refusal(
      byte[] key, Set<String> inFlight, RoadTrinkets.Collection holder, LootRules.Data d, @Nullable RoadTrinkets.Owned piece, @Nullable String seal
   ) {
      if (piece == null || !TrinketSeal.valid(key, piece, seal)) {
         return "blockclover.loot.unwrap.tampered";
      } else if (!inFlight.contains(piece.id())) {
         return "blockclover.loot.unwrap.spent";
      } else {
         return holder.canUnwrap(d, piece) == RoadTrinkets.Unwrap.OK ? null : "blockclover.loot.unwrap.refused";
      }
   }

   public static boolean unwrap(ServerPlayer player, ItemStack stack) {
      if (player.isAlive() && !player.isSpectator() && !TradeService.isCommitting(player.getUUID())) {
         RoadTrinkets.Owned piece = piece(stack).orElse(null);
         String refused = redeem(player, stack);
         if (refused != null) {
            RoadTrinkets.notice(player, "blocked", refused);
            return false;
         } else {
            PacketDistributor.sendToPlayer(player, LootRevealPayload.of(false, "wrapped", "", List.of(piece)), new CustomPacketPayload[0]);
            return true;
         }
      } else {
         return false;
      }
   }

   public static void returnOnLogin(ServerPlayer player) {
      Inventory inventory = player.getInventory();
      List<RoadTrinkets.Owned> returned = new ArrayList<>();

      for (int i = 0; i < inventory.getContainerSize(); i++) {
         ItemStack stack = inventory.getItem(i);
         if (stack.is((Item)CloverItems.WRAPPED_TRINKET.get())) {
            RoadTrinkets.Owned piece = piece(stack).orElse(null);
            if (redeem(player, stack) == null) {
               returned.add(piece);
            }
         }
      }

      if (!returned.isEmpty()) {
         PacketDistributor.sendToPlayer(
            player,
            new QuestNoticesPayload(returned.stream().map(o -> new QuestState.Notice("trinket_returned", o.base(), null, null, null, null, 0L, 0)).toList()),
            new CustomPacketPayload[0]
         );
      }
   }

   @Nullable
   private static String redeem(ServerPlayer player, ItemStack stack) {
      if (!stack.is((Item)CloverItems.WRAPPED_TRINKET.get())) {
         return "blockclover.loot.unwrap.tampered";
      } else {
         TrinketTrade.Ledger ledger = ledger(player.level().getServer());
         RoadTrinkets.Owned piece = piece(stack).orElse(null);
         String refused = refusal(ledger.key(), ledger.inFlight, RoadTrinkets.of(player), LootRules.data(), piece, seal(stack));
         if (refused != null) {
            return refused;
         } else {
            player.setData(CloverAttachments.ROAD_TRINKETS, RoadTrinkets.of(player).plus(piece));
            ledger.inFlight.remove(piece.id());
            ledger.setDirty();
            stack.shrink(1);
            BlockClover.LOGGER.info("Loot: {} got back wrapped {} {} ({})", new Object[]{player.getPlainTextName(), piece.rarity(), piece.base(), piece.id()});
            return null;
         }
      }
   }

   public static Optional<RoadTrinkets.Owned> piece(ItemStack stack) {
      CustomData data = (CustomData)stack.get(DataComponents.CUSTOM_DATA);
      return data == null ? Optional.empty() : data.copyTag().read("blockclover_trinket", RoadTrinkets.Owned.CODEC);
   }

   @Nullable
   static String seal(ItemStack stack) {
      CustomData data = (CustomData)stack.get(DataComponents.CUSTOM_DATA);
      return data == null ? null : data.copyTag().getStringOr("blockclover_seal", "");
   }

   public static ItemStack legacyItem(MinecraftServer server, RoadTrinkets.Owned piece) {
      TrinketTrade.Ledger ledger = ledger(server);
      ledger.inFlight.add(piece.id());
      ledger.setDirty();
      return stack(piece, TrinketSeal.sign(ledger.key(), piece));
   }

   static ItemStack stack(RoadTrinkets.Owned piece, String seal) {
      ItemStack stack = new ItemStack((ItemLike)CloverItems.WRAPPED_TRINKET.get());
      CompoundTag tag = new CompoundTag();
      tag.store("blockclover_trinket", RoadTrinkets.Owned.CODEC, piece);
      tag.putString("blockclover_seal", seal);
      stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
      LootRules.Data d = LootRules.data();
      LootRules.Rarity rarity = LootRules.findRarity(d, piece.rarity());
      int tone = rarity == null ? 16777215 : rarity.tone("l");
      Component name = Component.translatable(LootPopupRules.nameKey(d, piece.base()));
      stack.set(DataComponents.ITEM_NAME, Component.translatable("blockclover.loot.wrapped.name", new Object[]{name}).withColor(tone));
      LootRules.Base base = LootRules.findBase(d, piece.base());
      List<Component> lore = new ArrayList<>();
      Component slot = base == null ? Component.empty() : Component.translatable("blockclover.loot.slot." + base.slot());
      lore.add(
         Component.translatable("blockclover.loot.wrapped.lore", new Object[]{Component.translatable("blockclover.loot.rarity." + piece.rarity()), slot})
            .withColor(tone)
      );
      Component fit = base != null && (base.race() != null || base.element() != null)
         ? (
            base.race() != null
               ? Component.translatable("blockclover.loot.fit.race_only", new Object[]{Component.translatable("blockclover.loot.race_plural." + base.race())})
               : Component.translatable(
                  "blockclover.loot.fit.element_needs", new Object[]{Component.translatable("blockclover.loot.element." + base.element())}
               )
         )
         : Component.translatable("blockclover.loot.fit.anyone");
      lore.add(fit.copy().withColor(13221279));
      lore.add(Component.translatable("blockclover.loot.wrapped.hint").withColor(10326394));
      stack.set(DataComponents.LORE, new ItemLore(lore));
      return stack;
   }

   public static final class Ledger extends SavedData {
      static final Codec<TrinketTrade.Ledger> CODEC = RecordCodecBuilder.create(
         i -> i.group(
               Codec.STRING.fieldOf("secret").forGetter(l -> l.secret),
               Codec.STRING.listOf().optionalFieldOf("in_flight", List.of()).forGetter(l -> List.copyOf(l.inFlight))
            )
            .apply(i, TrinketTrade.Ledger::new)
      );
      static final SavedDataType<TrinketTrade.Ledger> TYPE = new SavedDataType(BlockClover.id("trinket_trade"), TrinketTrade.Ledger::new, CODEC);
      private final String secret;
      private final Set<String> inFlight;

      Ledger() {
         byte[] key = new byte[32];
         new SecureRandom().nextBytes(key);
         this.secret = Base64.getEncoder().encodeToString(key);
         this.inFlight = new LinkedHashSet<>();
         this.setDirty();
      }

      Ledger(String secret, List<String> inFlight) {
         this.secret = secret;
         this.inFlight = new LinkedHashSet<>(inFlight);
      }

      byte[] key() {
         return Base64.getDecoder().decode(this.secret);
      }

      public boolean inFlight(String id) {
         return this.inFlight.contains(id);
      }
   }
}
