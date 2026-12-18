package com.blockclover.client.qa.scenario;

import com.blockclover.appearance.CloverAppearance;
import com.blockclover.appearance.CloverAppearances;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.economy.Wallet;
import com.blockclover.economy.WalletState;
import com.blockclover.magic.CloverGrimoireItem;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.PackedReceipts;
import com.blockclover.magic.SoulboundItems;
import com.blockclover.qa.TradeQaPeer;
import com.blockclover.registry.CloverItems;
import com.blockclover.relic.LegacyRelicItem;
import com.blockclover.relic.RelicService;
import com.blockclover.relic.RelicState;
import com.blockclover.rerolls.CloverRerolls;
import com.blockclover.rerolls.RerollState;
import java.util.List;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.ServerboundClientCommandPacket;
import net.minecraft.network.protocol.game.ServerboundSetCreativeModeSlotPacket;
import net.minecraft.network.protocol.game.ServerboundClientCommandPacket.Action;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.HopperMenu;
import net.minecraft.world.inventory.PlayerEnderChestContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec3;

public final class OwnershipScenario implements ClientQaScenario {
   private static final String SCROLL = "scroll_judgment_pillars";
   private static final String TOME = "tome_binding";
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;

   @Override
   public String description() {
      return "Player-bound purchases, books and relics across transfers and death";
   }

   @Override
   public long timeoutSeconds() {
      return 120L;
   }

   @Override
   public void build(ClientAudit.Script script) {
      script.waitFor("in_level", ANY, 0.0F, 60.0F, mc -> mc.player != null && mc.level != null && mc.getSingleplayerServer() != null);
      script.action(
         "ownership",
         ANY,
         0.0F,
         (mc, audit) -> HageQa.onServer(
            mc,
            near -> {
               try {
                  try (
                     TradeQaPeer first = TradeQaPeer.spawn(near, UUID.randomUUID(), "Owner_QA", "commoner", 2.0);
                     TradeQaPeer second = TradeQaPeer.spawn(near, UUID.randomUUID(), "Partner_QA", "commoner", 3.0);
                  ) {
                     ServerPlayer owner = first.player();
                     ServerPlayer other = second.player();
                     CloverPlayerGrimoire peerBooks = CloverPlayerGrimoire.of(other);
                     RelicState peerRelics = RelicService.get(other);
                     grants(owner, audit);
                     OwnershipTradeQa.check(owner, other, audit);
                     ItemStack tower = CloverPlayerGrimoire.stack(CloverGrimoires.book("magna"));
                     ItemStack scrolls = new ItemStack((ItemLike)CloverItems.RELIC_ITEMS.get("scroll_judgment_pillars").get(), 2);
                     transfers(owner, tower, "tower", audit);
                     transfers(owner, new ItemStack(tower.getItem()), "edition", audit);
                     transfers(owner, scrolls, "scroll", audit);
                     transfers(owner, new ItemStack((ItemLike)CloverItems.RELIC_ITEMS.get("tome_binding").get()), "tome", audit);
                     ItemStack box = packed(tower, scrolls);
                     creative(other, List.of(tower, scrolls, new ItemStack((ItemLike)CloverItems.RELIC_ITEMS.get("tome_binding").get()), box), audit);
                     death(first, tower, scrolls, audit);
                     recover(first.player(), box, audit);
                     HageQa.result(
                        audit,
                        "partner_received_nothing",
                        peerBooks.equals(CloverPlayerGrimoire.of(other))
                           && peerRelics.equals(RelicService.get(other))
                           && !other.getInventory().contains(OwnershipScenario::bound),
                        "partner books=" + CloverPlayerGrimoire.of(other) + " relics=" + RelicService.get(other).counts()
                     );
                  }

                  return null;
               } catch (Exception var15) {
                  throw new IllegalStateException("Ownership checks failed", var15);
               }
            }
         )
      );
      script.done(ANY, 0.3F);
   }

   private static ItemStack packed(ItemStack tower, ItemStack scrolls) {
      ItemStack bundle = new ItemStack(Items.BUNDLE);
      bundle.set(DataComponents.BUNDLE_CONTENTS, new BundleContents(List.of(ItemStackTemplate.fromNonEmptyStack(scrolls))));
      ItemStack box = new ItemStack(Items.SHULKER_BOX);
      box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(tower, bundle, new ItemStack(Items.DIRT, 6))));
      return box;
   }

   private static void recover(ServerPlayer p, ItemStack box, ClientAudit.Script audit) {
      CloverPlayerGrimoire books = CloverPlayerGrimoire.of(p);
      PlayerEnderChestContainer ender = p.getEnderChestInventory();
      ender.setItem(0, box.copy());
      PackedReceipts.recover(p);
      PackedReceipts.recover(p);
      ItemContainerContents contents = (ItemContainerContents)ender.getItem(0).get(DataComponents.CONTAINER);
      HageQa.result(
         audit,
         "packed_receipts_once",
         books.equals(CloverPlayerGrimoire.of(p))
            && RelicService.get(p).count("scroll_judgment_pillars") == 7
            && contents != null
            && contents.getStackInSlot(0).isEmpty()
            && contents.getStackInSlot(1).is(Items.BUNDLE)
            && !SoulboundItems.containsBound(ender.getItem(0))
            && contents.getStackInSlot(2).is(Items.DIRT)
            && contents.getStackInSlot(2).getCount() == 6,
         "after two recoveries=" + RelicService.get(p).counts()
      );
   }

   private static void grants(ServerPlayer p, ClientAudit.Script audit) {
      MinecraftServer server = p.level().getServer();
      Inventory inv = p.getInventory();

      for (int slot = 0; slot < 36; slot++) {
         inv.setItem(slot, new ItemStack(Items.PAPER, 64));
      }

      CommandSourceStack source = server.createCommandSourceStack().withEntity(p).withSuppressedOutput();

      for (String item : List.of("heath_grimoire", "scroll_judgment_pillars 3", "tome_binding")) {
         server.getCommands().performPrefixedCommand(source, "give @s blockclover:" + item);
      }

      RelicState relics = RelicService.get(p);
      HageQa.result(
         audit,
         "full_inventory_grants_once",
         inv.getFreeSlot() < 0
            && !inv.contains(OwnershipScenario::bound)
            && CloverPlayerGrimoire.of(p).books().equals(List.of("heath"))
            && relics.count("scroll_judgment_pillars") == 3
            && relics.count("tome_binding") == 1
            && noDrops(p),
         "books=" + CloverPlayerGrimoire.of(p) + " relics=" + relics.counts() + " no drops=" + noDrops(p)
      );
      inv.clearContent();
      inv.setSelectedSlot(0);
      SimpleContainer chest = new SimpleContainer(27);
      ChestMenu menu = ChestMenu.threeRows(1, inv, chest);
      inv.setItem(0, new ItemStack(Items.STONE));
      menu.clicked(menu.findSlot(inv, 0).orElseThrow(), 0, ContainerInput.QUICK_MOVE, p);
      HageQa.result(audit, "ordinary_storage_allowed", inv.getItem(0).isEmpty() && chest.getItem(0).is(Items.STONE), "shift-clicked stone into chest");
   }

   private static void transfers(ServerPlayer p, ItemStack sample, String name, ClientAudit.Script audit) {
      Inventory inv = p.getInventory();
      inv.setItem(0, sample.copy());
      p.drop(false);
      p.drop(true);
      HageQa.result(audit, name + "_drop", ItemStack.matches(sample, p.getMainHandItem()) && noDrops(p), "after Q and Ctrl-Q=" + p.getMainHandItem());
      SimpleContainer chest = new SimpleContainer(27);
      SimpleContainer hopper = new SimpleContainer(5);
      PlayerEnderChestContainer ender = p.getEnderChestInventory();
      storage(p, sample, ChestMenu.threeRows(2, inv, chest), chest, name + "_chest", audit);
      storage(p, sample, new HopperMenu(3, inv, hopper), hopper, name + "_hopper", audit);
      storage(p, sample, ChestMenu.threeRows(4, inv, ender), ender, name + "_ender", audit);
      ItemFrame frame = new ItemFrame(p.level(), p.blockPosition(), Direction.NORTH);
      ArmorStand stand = new ArmorStand(p.level(), p.getX(), p.getY(), p.getZ());
      stand.setShowArms(true);
      p.interactOn(frame, InteractionHand.MAIN_HAND, Vec3.ZERO);
      p.interactOn(stand, InteractionHand.MAIN_HAND, Vec3.ZERO);
      HageQa.result(
         audit,
         name + "_display",
         frame.getItem().isEmpty() && stand.getMainHandItem().isEmpty() && ItemStack.matches(sample, p.getMainHandItem()),
         "frame=" + frame.getItem() + " stand=" + stand.getMainHandItem()
      );
      inv.setItem(0, ItemStack.EMPTY);
   }

   private static void storage(ServerPlayer p, ItemStack sample, AbstractContainerMenu menu, Container target, String name, ClientAudit.Script audit) {
      Inventory inv = p.getInventory();
      int slot = menu.findSlot(inv, 0).orElseThrow();
      menu.clicked(slot, 0, ContainerInput.QUICK_MOVE, p);
      menu.clicked(0, 0, ContainerInput.SWAP, p);
      menu.clicked(slot, 1, ContainerInput.THROW, p);
      boolean kept = ItemStack.matches(sample, inv.getItem(0)) && menu.getCarried().isEmpty() && target.isEmpty();
      menu.setCarried(inv.removeItemNoUpdate(0));
      menu.clicked(0, 0, ContainerInput.PICKUP, p);
      menu.clicked(-999, 0, ContainerInput.PICKUP, p);
      HageQa.result(
         audit,
         name,
         kept && target.isEmpty() && ItemStack.matches(sample, menu.getCarried()) && noDrops(p),
         "shift, hotbar, throw kept=" + kept + " cursor=" + menu.getCarried() + " destination=" + target.getItem(0)
      );
      inv.setItem(0, menu.getCarried());
      menu.setCarried(ItemStack.EMPTY);
   }

   private static void creative(ServerPlayer p, List<ItemStack> samples, ClientAudit.Script audit) {
      for (GameType mode : List.of(GameType.SURVIVAL, GameType.CREATIVE)) {
         p.setGameMode(mode);

         for (ItemStack sample : samples) {
            p.connection.handleSetCreativeModeSlot(new ServerboundSetCreativeModeSlotPacket(36, sample.copy()));
            p.connection.handleSetCreativeModeSlot(new ServerboundSetCreativeModeSlotPacket(-1, sample.copy()));
         }

         HageQa.result(
            audit,
            "copy_" + mode.getName(),
            !p.getInventory().contains(SoulboundItems::containsBound) && noDrops(p),
            "slot and throw requests, no drops=" + noDrops(p)
         );
      }

      p.setGameMode(GameType.SURVIVAL);
   }

   private static void death(TradeQaPeer first, ItemStack tower, ItemStack scrolls, ClientAudit.Script audit) {
      ServerPlayer p = first.player();
      ServerLevel level = p.level();
      GameRules rules = level.getGameRules();
      boolean keep = (Boolean)rules.get(GameRules.KEEP_INVENTORY);
      WalletState wallet = Wallet.state(p);
      CloverAppearance look = CloverAppearances.stored(p);
      RerollState rolls = CloverRerolls.of(p);

      try {
         rules.set(GameRules.KEEP_INVENTORY, false, level.getServer());
         p.getInventory().setItem(0, tower.copy());
         p.getInventory().setItem(1, scrolls.copy());
         p.setInvulnerable(false);
         p.kill(level);
         HageQa.result(audit, "death_no_bound_drops", p.isDeadOrDying() && noDrops(p), "keepInventory=false");
         p.connection.handleClientCommand(new ServerboundClientCommandPacket(Action.PERFORM_RESPAWN));
         ServerPlayer revived = first.player();
         CloverPlayerGrimoire books = CloverPlayerGrimoire.of(revived);
         RelicState relics = RelicService.get(revived);
         HageQa.result(
            audit,
            "respawn_single_credit",
            revived != p
               && revived.isAlive()
               && books.books().equals(List.of("magna", "heath"))
               && relics.count("scroll_judgment_pillars") == 5
               && relics.count("tome_binding") == 1
               && !revived.getInventory().contains(OwnershipScenario::bound)
               && noDrops(p),
            "books=" + books + " relics=" + relics.counts()
         );
         HageQa.result(
            audit,
            "respawn_paid_state",
            wallet.equals(Wallet.state(revived)) && look.equals(CloverAppearances.stored(revived)) && rolls.equals(CloverRerolls.of(revived)),
            "wallet=" + Wallet.state(revived) + " rerolls and bag=" + CloverRerolls.of(revived)
         );
      } finally {
         rules.set(GameRules.KEEP_INVENTORY, keep, level.getServer());
      }
   }

   private static boolean bound(ItemStack stack) {
      return stack.getItem() instanceof CloverGrimoireItem || stack.getItem() instanceof LegacyRelicItem;
   }

   private static boolean noDrops(ServerPlayer p) {
      return p.level().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(6.0), e -> SoulboundItems.containsBound(e.getItem())).isEmpty();
   }
}
