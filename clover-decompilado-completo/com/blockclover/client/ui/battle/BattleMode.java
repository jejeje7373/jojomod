package com.blockclover.client.ui.battle;

import com.blockclover.BlockClover;
import com.blockclover.client.BlockCloverClient;
import com.blockclover.client.camera.CloverShoulderAim;
import com.blockclover.client.camera.CloverTaskCamera;
import com.blockclover.client.combat.ClientControlLock;
import com.blockclover.client.combat.ClientHiltWindup;
import com.blockclover.client.combat.ClientMeleeLocomotion;
import com.blockclover.client.farming.ClientFarming;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.ClientMarsDefense;
import com.blockclover.client.magic.ClientMimosaEffects;
import com.blockclover.client.magic.ClientModes;
import com.blockclover.client.magic.ClientPageCast;
import com.blockclover.client.magic.unlock.ClientUnlocks;
import com.blockclover.client.magic.unlock.UnlockMoment;
import com.blockclover.client.quest.QuestHud;
import com.blockclover.client.skill.ClientSkills;
import com.blockclover.client.ui.CloverTexelFrame;
import com.blockclover.client.ui.CloverUiTexture;
import com.blockclover.client.ui.hud.CloverHudLayers;
import com.blockclover.client.ui.paint.CloverTexelSurface;
import com.blockclover.client.ui.paint.CloverUiThemes;
import com.blockclover.client.ui.skilltree.SkillTreeBackend;
import com.blockclover.combat.CloverLuckStatus;
import com.blockclover.combat.CloverMarsStatus;
import com.blockclover.combat.CloverMimosaStatus;
import com.blockclover.magic.CloverCastRules;
import com.blockclover.magic.CloverGrimoireItem;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverHeathKit;
import com.blockclover.magic.CloverLotusKit;
import com.blockclover.magic.CloverLuckKit;
import com.blockclover.magic.CloverMagnaKit;
import com.blockclover.magic.CloverMarsKit;
import com.blockclover.magic.CloverMeleeCombo;
import com.blockclover.magic.CloverMimosaKit;
import com.blockclover.magic.CloverNoelleKit;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.CloverSekkeKit;
import com.blockclover.magic.GrimoireUnlockRules;
import com.blockclover.magic.MovePicks;
import com.blockclover.mixin.HudContextualBarAccessor;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.MarsDefensePayload;
import com.blockclover.network.ModeTogglePayload;
import com.blockclover.network.PickMovePayload;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.registry.CloverItems;
import com.blockclover.skill.SkillBuild;
import com.blockclover.skill.SkillSlotRules;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.PlayerMana;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.platform.InputConstants.Type;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.contextualbar.ContextualBar;
import net.minecraft.client.gui.contextualbar.ExperienceBar;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent.Pre;
import net.neoforged.neoforge.client.event.InputEvent.MouseScrollingEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent.Post;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

public final class BattleMode {
   public static final KeyMapping KEY = new KeyMapping("key.blockclover.battle_mode", 66, BlockCloverClient.KEYS);
   public static final KeyMapping[] SLOTS = createSlotKeys();
   private static final Identifier LAYER = BlockClover.id("move_bar");
   static final int NAME_STEPS = 20;
   private static final int REFUSE_STEPS = 12;
   private static final int REFUSE_GAP = 10;
   private static final int SEND_GAP = 3;
   private static final int RESEND = 10;
   private static final int GIVE_UP = 40;
   private static final CloverUiTexture TEXTURE = new CloverUiTexture("hud_move_bar");
   private static final CloverUiTexture NEEDS_TEXTURE = new CloverUiTexture("hud_move_needs");
   private static final CloverUiTexture DODGE_TEXTURE = new CloverUiTexture("hud_move_dodge");
   @Nullable
   private static MoveBarPaint.Dodge builtDodge;
   @Nullable
   private static MoveBarPaint.Dodge dodgeCandidate;
   @Nullable
   private static MoveBarPaint.Dodge paintedDodge;
   private static boolean dodgeCooling;
   private static boolean dodgeActiveCooldown;
   private static long dodgeFreedAt = Long.MIN_VALUE;
   private static long dodgeModelTick = Long.MIN_VALUE;
   private static long dodgeModelGameTime;
   private static String dodgeKey = "-";
   private static boolean dodgeHintTriggered;
   @Nullable
   private static UnlockBarPaint.Needs needs;
   private static long needsAt = Long.MIN_VALUE;
   @Nullable
   private static UnlockBarPaint.Needs builtNeeds;
   @Nullable
   private static UnlockBarPaint.Needs paintedNeeds;
   private static int awaySlot;
   private static long awayAt = Long.MIN_VALUE;
   private static boolean on;
   private static final int BOUND = -2;
   private static int bookSlot = -1;
   private static int handSlot = -1;
   private static int oldSlot = -1;
   private static boolean closing;
   private static int pages;
   private static int gained;
   private static long gainedAt = Long.MIN_VALUE;
   private static int pendingPage = -1;
   @Nullable
   private static CloverGrimoires.Book pendingBook;
   private static long pendingAt;
   private static int sentPage = -1;
   private static long sentAt = Long.MIN_VALUE;
   private static int lockedPage;
   private static long lockedAt = Long.MIN_VALUE;
   private static boolean lifted;
   private static long noManaAt = Long.MIN_VALUE;
   private static long missingFacetsAt = Long.MIN_VALUE;
   private static CloverCastRules.Refusal noMana = CloverCastRules.Refusal.NONE;
   private static boolean keyWasDown;
   private static final boolean[] slotWasDown = new boolean[9];
   private static boolean modeWasOn;
   private static long ticks;
   private static long switchedAt = Long.MIN_VALUE;
   private static boolean opening;
   private static double motionFrom;
   private static long motionNanos;
   private static double drawnOpening;
   private static boolean fromBelt;
   private static int drawnBeltDrop;
   private static double drawnBookFade;
   private static double paintedOpening = -1.0;
   private static int bookPaints;
   private static long pickedAt = Long.MIN_VALUE;
   private static long modeAt = Long.MIN_VALUE;
   private static long refusedAt = Long.MIN_VALUE;
   @Nullable
   private static MoveBarPaint.Bar painted;
   @Nullable
   private static MoveBarPaint.Bar built;
   private static long modelTick = Long.MIN_VALUE;
   private static long modelGameTime;
   private static final CloverUiThemes.Palette PALETTE = CloverUiThemes.grimoire();
   private static final String[] slotKeys = new String[]{"1", "2", "3", "4", "5", "6", "7", "8", "9"};
   private static final String[] hotbarKeys = new String[]{"1", "2", "3", "4", "5", "6", "7", "8", "9"};
   private static int lastPressedSlot = -1;
   private static long lastPressedTick = Long.MIN_VALUE;
   private static String battleKey = "B";
   private static String modeKey = "G";
   @Nullable
   private static CloverGrimoires.Book shownBook;
   private static ItemStack shownStack = ItemStack.EMPTY;
   private static int selectedTreeSlot = -1;
   @Nullable
   private static String selectedTreeBook;
   @Nullable
   private static String selectedTreeMove;
   @Nullable
   private static String queuedTreeMove;
   @Nullable
   private static LocalPlayer queuedTreePlayer;
   private static int treeCastRequest;
   private static int queuedTreeRequest;
   private static int treeSlotsMask;
   private static int gainedTree;

   private BattleMode() {
   }

   private static KeyMapping[] createSlotKeys() {
      KeyMapping[] keys = new KeyMapping[9];

      for (int i = 0; i < keys.length; i++) {
         keys[i] = new KeyMapping("key.blockclover.battle_slot_" + (i + 1), KeyConflictContext.IN_GAME, Type.KEYSYM, 49 + i, BlockCloverClient.KEYS);
      }

      return keys;
   }

   public static void register(IEventBus modBus) {
      ClientMoveLocks.register();
      modBus.addListener(e -> {
         e.register(KEY);

         for (KeyMapping slot : SLOTS) {
            e.register(slot);
         }
      });
      modBus.addListener(e -> e.registerAbove(VanillaGuiLayers.HOTBAR, LAYER, BattleMode::draw));
      NeoForge.EVENT_BUS.addListener(BattleMode::onTick);
      NeoForge.EVENT_BUS.addListener(BattleMode::onTickPost);
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, BattleMode::onScreenKey);
      NeoForge.EVENT_BUS.addListener(BattleMode::onScroll);
      ClientPageCast.register();
      NeoForge.EVENT_BUS.addListener(BattleMode::onLayer);
      NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, BattleMode::lift);
      NeoForge.EVENT_BUS.addListener(BattleMode::drop);
      NeoForge.EVENT_BUS.addListener(e -> reset());
   }

   public static boolean on() {
      return on;
   }

   public static boolean blocksInventoryDrop() {
      return on;
   }

   public static boolean bookDrawn(AbstractClientPlayer player) {
      return player != Minecraft.getInstance().player ? CloverMeleeCombo.bookBattle(player) : on && shownBook != null;
   }

   public static boolean refusing() {
      return age(refusedAt) < 12;
   }

   private static void reset() {
      closing = false;
      on = false;
      fromBelt = false;
      opening = false;
      drawnOpening = 0.0;
      motionFrom = 0.0;
      paintedOpening = -1.0;
      oldSlot = -1;
      handSlot = -1;
      bookSlot = -1;
      gained = 0;
      pages = 0;
      sentPage = -1;
      pendingPage = -1;
      pendingBook = null;
      modeWasOn = false;
      ticks = 0L;
      lastPressedSlot = -1;
      lastPressedTick = Long.MIN_VALUE;
      awayAt = Long.MIN_VALUE;
      needsAt = Long.MIN_VALUE;
      noManaAt = Long.MIN_VALUE;
      sentAt = Long.MIN_VALUE;
      lockedAt = Long.MIN_VALUE;
      refusedAt = Long.MIN_VALUE;
      modeAt = Long.MIN_VALUE;
      pickedAt = Long.MIN_VALUE;
      switchedAt = Long.MIN_VALUE;
      gainedAt = Long.MIN_VALUE;
      built = null;
      painted = null;
      paintedDodge = null;
      dodgeCandidate = null;
      builtDodge = null;
      dodgeHintTriggered = false;
      dodgeActiveCooldown = false;
      dodgeCooling = false;
      dodgeModelTick = Long.MIN_VALUE;
      dodgeFreedAt = Long.MIN_VALUE;
      paintedNeeds = null;
      builtNeeds = null;
      needs = null;
      modelTick = Long.MIN_VALUE;
      shownBook = null;
      shownStack = ItemStack.EMPTY;
      clearTreeSelection();
      queuedTreeMove = null;
      queuedTreePlayer = null;
      gainedTree = 0;
      treeSlotsMask = 0;
      BaseBar.reset();
   }

   static int age(long at) {
      return at == Long.MIN_VALUE ? Integer.MAX_VALUE : BattleModeRules.steps(ticks - at);
   }

   @Nullable
   static CloverGrimoires.Book barBook(ItemStack stack) {
      return stack.getItem() instanceof CloverGrimoireItem item && !item.book().moves().isEmpty() && MoveBarPaint.look(item.book().id()) != null
         ? item.book()
         : null;
   }

   @Nullable
   private static CloverGrimoires.Book openBook(LocalPlayer player) {
      return closing ? null : shownBook;
   }

   private static int written(CloverGrimoires.Book book) {
      return Math.min(book.moves().size(), 9 - shift(book));
   }

   private static int shift(@Nullable CloverGrimoires.Book book) {
      return book != null && book.mode() != null && GrimoireUnlockRules.MODE_SLOT.contains(book.id()) ? 1 : 0;
   }

   private static boolean away(LocalPlayer player, CloverGrimoires.Book book) {
      return shift(book) == 1 && !modeOn(player);
   }

   private static boolean needsTag(LocalPlayer player, CloverGrimoires.Book book, String move, int at) {
      return needsTag(player, book, move, move, at);
   }

   private static boolean needsTag(LocalPlayer player, CloverGrimoires.Book book, String title, String move, int at) {
      List<ClientUnlocks.Need> rows = ClientUnlocks.needs(player, book.id(), move);
      if (rows.isEmpty()) {
         return false;
      } else {
         needs = new UnlockBarPaint.Needs(at, say("unlock.locked", name(title)), rows);
         needsAt = ticks;
         return true;
      }
   }

   @Nullable
   private static String lockedMode(LocalPlayer player, CloverGrimoires.Book book) {
      if (book.mode() != null) {
         return CloverPages.unlocked(player, book.mode()) ? null : book.mode();
      } else {
         return !"luck".equals(book.id()) || CloverPages.unlocked(player, "luck_thunder_god_boots") && CloverPages.unlocked(player, "luck_thunder_god_gloves")
            ? null
            : "luck_full_charge";
      }
   }

   private static String name(String move) {
      String mode = "blockclover.hud.mode." + move;
      return (Language.getInstance().has(mode) ? say("mode." + move) : say("move." + move)).toUpperCase(Locale.ROOT);
   }

   private static void slotMode(LocalPlayer player, CloverGrimoires.Book book) {
      if (CloverPlayerGrimoire.equipped(player) == book) {
         if (!CloverPages.unlocked(player, book.mode())) {
            needsTag(player, book, book.mode(), 0);
         } else {
            needsAt = Long.MIN_VALUE;
            claim(player);
            ClientPacketDistributor.sendToServer(ModeTogglePayload.SLOT, new CustomPacketPayload[0]);
         }
      }
   }

   @Nullable
   public static UnlockBarPaint.Needs needsShown() {
      return builtNeeds;
   }

   private static boolean unlocked(LocalPlayer player, CloverGrimoires.Book book, int page) {
      return CloverPages.unlocked(player, book.moves().get(page).id());
   }

   private static int selected(LocalPlayer player, CloverGrimoires.Book book) {
      return pendingPage >= 0 && pendingBook == book ? pendingPage : CloverPages.page(player, book);
   }

   private static void onTick(Pre event) {
      Minecraft mc = Minecraft.getInstance();
      LocalPlayer player = mc.player;
      boolean pressed = false;

      while (KEY.consumeClick()) {
         pressed = true;
      }

      boolean edge = pressed && !keyWasDown;
      keyWasDown = KEY.isDown();
      if (player != null) {
         ticks++;
         boolean wasOn = on;
         Inventory inventory = player.getInventory();
         BaseBar.tick(mc, player, ClientModes.SPIRIT_DIVE.isDown());
         boolean hotbarScreen = mc.gui.screen() instanceof AbstractContainerScreen;
         if (on) {
            int slot = bookSlot(player);
            BattleModeRules.Shown next = BattleModeRules.shown(slot != -1, BaseBar.opens());
            if (BattleModeRules.mustLeave(
               player.isAlive(), player.isSpectator(), inventory.getSelectedSlot(), handSlot, next != BattleModeRules.Shown.NONE, hotbarScreen
            )) {
               leave(inventory);
            } else {
               follow(player, next, slot);
            }
         }

         boolean taskLocked = CloverTaskCamera.blocksCombat() || QuestHud.talking();
         if (edge && !taskLocked) {
            if (on) {
               leave(inventory);
            } else if (BattleModeRules.mayEnter(player.isAlive(), player.isSpectator(), mc.gui.screen() != null)) {
               enter(player);
            }
         }

         boolean bookBarOwns = BattleModeRules.bookBarOwnsSlotInput(on, onBelt());
         CloverGrimoires.Book open = bookBarOwns && !taskLocked ? openBook(player) : null;
         List<SkillSlotRules.Slot> openSlots = open == null ? null : barSlots(player, open);
         repairTreeSelection(open, openSlots);

         for (int i = 0; i < 9; i++) {
            KeyMapping battleSlot = SLOTS[i];
            boolean click = false;

            while (battleSlot.consumeClick()) {
               click = true;
            }

            if (bookBarOwns) {
               while (mc.options.keyHotbarSlots[i].consumeClick()) {
               }
            }

            boolean triggered = BattleModeRules.consumesBattleSlot(on, onBelt(), taskLocked, click, slotWasDown[i]);
            slotWasDown[i] = battleSlot.isDown();
            if (triggered) {
               lastPressedSlot = i;
               lastPressedTick = ticks;
               if (openSlots != null && open != null) {
                  SkillSlotRules.Slot entry = openSlots.get(i);
                  if (entry.kind() == SkillSlotRules.Kind.PAGE) {
                     if (entry.pageIndex() < 0) {
                        slotMode(player, open);
                     } else {
                        clearTreeSelection();
                        pick(player, open, entry.pageIndex());
                        cast(mc, player, open, entry.pageIndex());
                     }
                  } else if (entry.kind() == SkillSlotRules.Kind.TREE && entry.open() && entry.moveId() != null) {
                     pickTreeSlot(player, open, i, entry.moveId());
                     castTreeMove(mc, player, open, i, entry);
                  }
               } else {
                  int slot = BattleModeRules.keyPick(i, open == null ? 0 : written(open) + shift(open));
                  if (slot >= 0) {
                     int page = slot - shift(open);
                     if (page < 0) {
                        slotMode(player, open);
                     } else {
                        clearTreeSelection();
                        pick(player, open, page);
                        cast(mc, player, open, page);
                     }
                  }
               }
            }
         }

         if (BattleModeRules.blocksInventoryDrop(wasOn, on)) {
            while (mc.options.keyDrop.consumeClick()) {
            }
         }

         sendPick(player);
         if (on) {
            boolean modeOn = modeOn(player);
            if (modeOn != modeWasOn) {
               modeAt = ticks;
               modeWasOn = modeOn;
            }
         }

         for (int i = 0; i < 9; i++) {
            slotKeys[i] = keyName(SLOTS[i]);
            hotbarKeys[i] = keyName(mc.options.keyHotbarSlots[i]);
         }

         battleKey = keyName(KEY);
         modeKey = keyName(ClientModes.SPIRIT_DIVE);
         dodgeKey = keyName(ClientMarsDefense.DODGE);
         maybeShowDodgeHint(mc, player);
      }
   }

   private static void maybeShowDodgeHint(Minecraft mc, LocalPlayer player) {
      if (on
         && !dodgeHintTriggered
         && mc.gui.screen() == null
         && mc.getConnection() != null
         && !(Boolean)player.getData(CloverAttachments.DODGE_HINT_SEEN)
         && !QuestHud.talking()
         && !UnlockMoment.active()
         && !CloverTaskCamera.blocksCombat()) {
         dodgeHintTriggered = true;
         boolean enhanced = ClientMarsDefense.hasDodge(CloverPlayerGrimoire.equipped(player));
         String keyLabel = ClientMarsDefense.DODGE.getTranslatedKeyMessage().getString();
         QuestHud.showDodgeHint(say("dodge_hint.title"), say(enhanced ? "dodge_hint.enhanced" : "dodge_hint.default", keyLabel));
         ClientPacketDistributor.sendToServer(new MarsDefensePayload(3, 0, 0), new CustomPacketPayload[0]);
      }
   }

   private static void enter(LocalPlayer player) {
      Inventory inventory = player.getInventory();
      int slot = bookSlot(player);
      BattleModeRules.Shown next = BattleModeRules.shown(slot != -1, BaseBar.opens());
      if (next == BattleModeRules.Shown.NONE) {
         refusedAt = ticks;
      } else {
         on = true;
         fromBelt = true;
         refusedAt = Long.MIN_VALUE;
         if (next == BattleModeRules.Shown.BOOK && slot >= 0) {
            hold(inventory, slot);
         }

         show(player, next, slot);
         pages = pages(player);
      }
   }

   public static void resumeBook(LocalPlayer player) {
      if (!on && player.isAlive() && !player.isSpectator() && bookSlot(player) != -1) {
         enter(player);
      }
   }

   private static int bookSlot(LocalPlayer player) {
      Inventory inventory = player.getInventory();
      CloverGrimoires.Book owned = CloverPlayerGrimoire.owned(player);
      if (owned != null && !owned.moves().isEmpty() && MoveBarPaint.look(owned.id()) != null) {
         int selected = inventory.getSelectedSlot();
         return barBook(inventory.getItem(selected)) != null ? selected : -2;
      } else {
         return bookSlot >= 0 && barBook(inventory.getItem(bookSlot)) == shownBook
            ? bookSlot
            : BattleModeRules.bookSlot(inventory.getSelectedSlot(), i -> barBook(inventory.getItem(i)) != null);
      }
   }

   private static BattleModeRules.Shown shown() {
      return shownBook == null ? BattleModeRules.Shown.BELT : BattleModeRules.Shown.BOOK;
   }

   private static void follow(LocalPlayer player, BattleModeRules.Shown next, int slot) {
      Inventory inventory = player.getInventory();
      if (closing) {
         if (step() < 0) {
            boolean gain = BattleModeRules.gained(shown(), next);
            show(player, next, slot);
            pages = gain ? 0 : pages(player);
         }
      } else if (next != shown()
         || next == BattleModeRules.Shown.BOOK && (slot == -2 ? CloverPlayerGrimoire.owned(player) : barBook(inventory.getItem(slot))) != shownBook) {
         closing = true;
         fromBelt = shownBook == null;
         moveToward(false);
      } else if (next == BattleModeRules.Shown.BOOK) {
         bookSlot = slot;
         if (slot >= 0) {
            shownStack = inventory.getItem(slot);
         }
      }

      if (!closing) {
         int now = pages(player);
         int fresh = now & ~pages;
         pages = now;
         gained &= now;
         if (fresh != 0) {
            gained = fresh;
            gainedAt = ticks + Math.max(0L, 15L - (ticks - switchedAt));
            lockedAt = Long.MIN_VALUE;
         }

         List<SkillSlotRules.Slot> map = shownBook == null ? null : barSlots(player, shownBook);
         repairTreeSelection(shownBook, map);
         int nowTree = BattleSlotMap.treeSlotMask(map);
         int freshTree = nowTree & ~treeSlotsMask;
         treeSlotsMask = nowTree;
         gainedTree &= nowTree;
         if (freshTree != 0) {
            gainedTree = freshTree;
            gainedAt = ticks + Math.max(0L, 15L - (ticks - switchedAt));
            modelTick = Long.MIN_VALUE;
         }
      }
   }

   private static int pages(LocalPlayer player) {
      int bits = 0;

      for (int i = 0; shownBook != null && i < written(shownBook); i++) {
         bits |= unlocked(player, shownBook, i) ? 1 << i : 0;
      }

      return bits;
   }

   private static void show(LocalPlayer player, BattleModeRules.Shown next, int slot) {
      Inventory inventory = player.getInventory();
      closing = false;
      moveToward(true);
      gainedTree = 0;
      gained = 0;
      clearTreeSelection();
      missingFacetsAt = Long.MIN_VALUE;
      noManaAt = Long.MIN_VALUE;
      lockedAt = Long.MIN_VALUE;
      bookSlot = next == BattleModeRules.Shown.BOOK ? slot : -1;
      if (bookSlot == -2) {
         release(inventory);
         shownBook = CloverPlayerGrimoire.owned(player);
         shownStack = CloverPlayerGrimoire.stack(player);
      } else if (bookSlot >= 0) {
         shownBook = barBook(inventory.getItem(slot));
         shownStack = inventory.getItem(slot);
      } else {
         shownBook = null;
         shownStack = ItemStack.EMPTY;
         release(inventory);
      }

      treeSlotsMask = shownBook == null ? 0 : BattleSlotMap.treeSlotMask(barSlots(player, shownBook));
      ClientMeleeLocomotion.bookBattle(shownBook != null);
      modeWasOn = modeOn(player);
   }

   private static void hold(Inventory inventory, int slot) {
      int hand = inventory.getSelectedSlot();
      if (handSlot < 0 || hand != handSlot) {
         oldSlot = hand;
      }

      handSlot = slot < 0 ? hand : slot;
      inventory.setSelectedSlot(handSlot);
   }

   private static void release(Inventory inventory) {
      if (handSlot >= 0 && inventory.getSelectedSlot() == handSlot) {
         inventory.setSelectedSlot(BattleModeRules.restoreSlot(oldSlot, handSlot));
      }

      oldSlot = -1;
      handSlot = -1;
   }

   private static void claim(LocalPlayer player) {
      Inventory inventory = player.getInventory();
      if (bookSlot >= 0 && inventory.getSelectedSlot() != bookSlot && barBook(inventory.getItem(bookSlot)) == shownBook) {
         hold(inventory, bookSlot);
         player.connection.send(new ServerboundSetCarriedItemPacket(bookSlot));
         modeWasOn = modeOn(player);
      }
   }

   private static void leave(Inventory inventory) {
      ClientMeleeLocomotion.bookBattle(false);
      release(inventory);
      closing = false;
      on = false;
      bookSlot = -1;
      gainedTree = 0;
      gained = 0;
      clearTreeSelection();
      moveToward(false);
   }

   private static void pick(LocalPlayer player, @Nullable CloverGrimoires.Book book, int page) {
      if (book != null && page >= 0) {
         if (unlocked(player, book, page)) {
            claim(player);
            pendingPage = page;
            pendingBook = book;
            pendingAt = pickedAt = ticks;
            needsAt = Long.MIN_VALUE;
            lockedAt = Long.MIN_VALUE;
         } else {
            lockedPage = page;
            lockedAt = ticks;
            if (!needsTag(player, book, book.moves().get(page).id(), page + shift(book))) {
               needsAt = Long.MIN_VALUE;
            }
         }

         modelTick = Long.MIN_VALUE;
      }
   }

   private static void cast(Minecraft mc, LocalPlayer player, CloverGrimoires.Book book, int page) {
      if (CloverPlayerGrimoire.equipped(player) == book && unlocked(player, book, page) && !player.getCooldowns().isOnCooldown(shownStack)) {
         String move = book.moves().get(page).id();
         if (away(player, book)) {
            awaySlot = page + shift(book);
            awayAt = ticks;
         } else if ((!CloverMarsKit.isPage(move) || ClientPageCast.heldMarsSword(player, move) || !(CloverMarsKit.cooldownLeft(player, move, 0.0F) > 0.0F))
            && (!CloverLuckKit.isPage(move) || ClientPageCast.activeLuckEquipment(player, move) || !(CloverLuckKit.cooldownLeft(player, move, 0.0F) > 0.0F))
            && (!CloverMagnaKit.isPage(move) || !(CloverMagnaKit.cooldownLeft(player, move, 0.0F) > 0.0F))
            && (!CloverHeathKit.isPage(move) || !(CloverHeathKit.cooldownLeft(player, move, 0.0F) > 0.0F))
            && (!CloverMimosaKit.isPage(move) || !(CloverMimosaKit.cooldownLeft(player, move, 0.0F) > 0.0F))
            && (!CloverNoelleKit.isPage(move) || !(CloverNoelleKit.cooldownLeft(player, move, 0.0F) > 0.0F))
            && (!CloverSekkeKit.isPage(move) || !(CloverSekkeKit.cooldownLeft(player, move, 0.0F) > 0.0F))
            && (!CloverLotusKit.isPage(move) || !(CloverLotusKit.cooldownLeft(player, move, 0.0F) > 0.0F) || move.equals("lotus_degenerate_kings_smoke_prison"))
            )
          {
            if (ClientPageCast.ask(mc, player, page, move)) {
               refuse(player, move);
               sentPage = page;
               sentAt = ticks;
            }
         }
      }
   }

   private static void sendPick(LocalPlayer player) {
      if (pendingPage >= 0) {
         if (CloverPlayerGrimoire.equipped(player) != pendingBook
            || pendingPage < pendingBook.moves().size() && !unlocked(player, pendingBook, pendingPage)
            || ((MovePicks)player.getData(CloverAttachments.MOVE_PICKS)).page(pendingBook.id()) == pendingPage
            || ticks - pendingAt > 40L) {
            sentPage = -1;
            pendingPage = -1;
         } else if (sentAt == Long.MIN_VALUE || ticks - sentAt >= (pendingPage == sentPage ? 10 : 3)) {
            ClientPacketDistributor.sendToServer(new PickMovePayload(pendingPage), new CustomPacketPayload[0]);
            sentPage = pendingPage;
            sentAt = ticks;
         }
      }
   }

   private static void onScreenKey(net.neoforged.neoforge.client.event.ScreenEvent.KeyPressed.Pre event) {
      Minecraft mc = Minecraft.getInstance();
      if (event.getScreen() instanceof AbstractContainerScreen<?> screen && mc.options.keyDrop.matches(event.getKeyEvent())) {
         Slot hovered = screen.getHoveredSlot();
         if (BattleModeRules.blocksContainerDrop(on, hovered != null && hovered.container instanceof Inventory)) {
            event.setCanceled(true);
         }
      }
   }

   private static void onScroll(MouseScrollingEvent event) {
      Minecraft mc = Minecraft.getInstance();
      LocalPlayer player = mc.player;
      if (on && !onBelt() && player != null && !player.isSpectator() && mc.gui.screen() == null && !CloverTaskCamera.blocksCombat()) {
         event.setCanceled(true);
         CloverGrimoires.Book book = openBook(player);
         int wheel = event.getAccumulatedScrollY() != 0 ? event.getAccumulatedScrollY() : -event.getAccumulatedScrollX();
         if (wheel != 0) {
            if (book != null) {
               List<SkillSlotRules.Slot> map = barSlots(player, book);
               if (map != null) {
                  repairTreeSelection(book, map);
                  int curSlot = selectedTreeSlot >= 0 ? selectedTreeSlot : BattleSlotMap.slotOfPage(map, selected(player, book));
                  int nextSlot = BattleSlotMap.wheelPick(map, curSlot, wheel);
                  if (nextSlot >= 0) {
                     SkillSlotRules.Slot entry = map.get(nextSlot);
                     if (entry.kind() == SkillSlotRules.Kind.TREE && entry.moveId() != null) {
                        pickTreeSlot(player, book, nextSlot, entry.moveId());
                     } else if (entry.kind() == SkillSlotRules.Kind.PAGE && entry.pageIndex() >= 0) {
                        clearTreeSelection();
                        pick(player, book, entry.pageIndex());
                     }
                  }
               } else {
                  int sel = selected(player, book);
                  pick(player, book, BattleModeRules.wheelPick(Math.max(0, sel), wheel, written(book), i -> unlocked(player, book, i)));
               }
            }
         }
      }
   }

   private static void refuse(LocalPlayer player, String move) {
      if (!ClientPageCast.heldMarsSword(player, move) && !ClientPageCast.activeLuckEquipment(player, move)) {
         CloverCastRules.Refusal why = CloverMana.refusal(player, move);
         if (why != CloverCastRules.Refusal.NONE && (noManaAt == Long.MIN_VALUE || ticks - noManaAt >= 10L)) {
            noManaAt = ticks;
            noMana = why;
            CloverHudLayers.refuseCast();
         }
      }
   }

   public static void onModePress(LocalPlayer player) {
      String locked = on && shownBook != null && shift(shownBook) == 0 ? lockedMode(player, shownBook) : null;
      if (locked != null) {
         String gate = "luck_full_charge".equals(locked)
            ? (CloverPages.unlocked(player, "luck_thunder_god_boots") ? "luck_thunder_god_gloves" : "luck_thunder_god_boots")
            : locked;
         needsTag(player, shownBook, locked, gate, -2);
      }

      if (on
         && shownBook != null
         && "mars_heavy_armored_titan".equals(shownBook.mode())
         && !modeOn(player)
         && CloverMarsStatus.of(player).facets() < CloverMarsKit.page("mars_heavy_armored_titan").facets()) {
         missingFacetsAt = ticks;
      }
   }

   private static void onLayer(net.neoforged.neoforge.client.event.RenderGuiLayerEvent.Pre event) {
      Minecraft mc = Minecraft.getInstance();
      boolean bar = bookBar();
      if (event.getName().equals(VanillaGuiLayers.HOTBAR)) {
         if (BattleModeRules.hotbarHidden(BaseBar.belt(), bar)) {
            event.setCanceled(true);
         }
      } else if (event.getName().equals(VanillaGuiLayers.SELECTED_ITEM_NAME)) {
         if (bar || BaseBar.shown() && BaseBar.namesHeld()) {
            event.setCanceled(true);
         }
      } else if (event.getName().equals(VanillaGuiLayers.VEHICLE_HEALTH) && (bar || BaseBar.shown())) {
         mc.gui.hud.rightHeight = Math.max(mc.gui.hud.rightHeight, BattleModeRules.stackHeight(strip(mc), !(contextual(mc) instanceof ExperienceBar)));
      }
   }

   private static boolean isContextual(RenderGuiLayerEvent event) {
      return event.getName().equals(VanillaGuiLayers.CONTEXTUAL_INFO_BAR) || event.getName().equals(VanillaGuiLayers.CONTEXTUAL_INFO_BAR_BACKGROUND);
   }

   private static void lift(net.neoforged.neoforge.client.event.RenderGuiLayerEvent.Pre event) {
      if (isContextual(event) && (bookBar() || BaseBar.shown())) {
         event.getGuiGraphics().pose().pushMatrix();
         event.getGuiGraphics().pose().translate(0.0F, -BattleModeRules.barLift(strip(Minecraft.getInstance())));
         lifted = true;
      }
   }

   private static void drop(Post event) {
      if (lifted && isContextual(event)) {
         event.getGuiGraphics().pose().popMatrix();
         lifted = false;
      }
   }

   private static ContextualBar contextual(Minecraft mc) {
      return (ContextualBar)((HudContextualBarAccessor)mc.gui.hud).blockclover$contextualInfoBar().getSecond();
   }

   private static int strip(Minecraft mc) {
      Window w = mc.getWindow();
      CloverTexelFrame f = CloverTexelFrame.of(w);
      int top = noticing() && BaseBar.shown() ? BattleModeRules.beltNoticeY(f.rows()) : f.rows() - 6 - 55;
      return Math.ceilDiv(w.getHeight() - top * f.t(), w.getGuiScale());
   }

   private static boolean noticing() {
      return step() < 0 && refusing();
   }

   public static boolean bookBar() {
      return step() >= 0 && shownBook != null;
   }

   private static boolean onBelt() {
      return on && shownBook == null;
   }

   static long ticks() {
      return ticks;
   }

   static int sinceSwitch() {
      return age(switchedAt);
   }

   static String battleKey() {
      return battleKey;
   }

   static List<String> hotbarSlotKeys() {
      return List.of(hotbarKeys);
   }

   public static KeyMapping slotKey(int slot) {
      return SLOTS[Math.max(0, Math.min(SLOTS.length - 1, slot))];
   }

   public static String slotKeyName(int slot) {
      return keyName(slotKey(slot));
   }

   public static List<String> slotKeyNames() {
      List<String> names = new ArrayList<>(SLOTS.length);

      for (KeyMapping slot : SLOTS) {
         names.add(keyName(slot));
      }

      return List.copyOf(names);
   }

   public static int lastPressedSlot() {
      return lastPressedSlot;
   }

   public static long lastPressedTick() {
      return lastPressedTick;
   }

   static int step() {
      double p = openingAt(System.nanoTime());
      return !opening && p == 0.0 ? -1 : (int)p;
   }

   private static void moveToward(boolean target) {
      long now = System.nanoTime();
      motionFrom = openingAt(now);
      motionNanos = now;
      opening = target;
      switchedAt = ticks - (target ? Math.round(motionFrom * 2.5) : 0L);
   }

   private static double openingAt(long now) {
      return BattleModeRules.opening(opening, motionFrom, (now - motionNanos) / 1.0E9, 6);
   }

   @Nullable
   public static MoveBarPaint.Bar bar() {
      return built;
   }

   public static double drawnOpening() {
      return drawnOpening;
   }

   public static int barPaints() {
      return bookPaints + BaseBar.beltPaints();
   }

   private static boolean modeOn(LocalPlayer player) {
      CloverGrimoires.Book book = CloverPlayerGrimoire.equipped(player);
      if (book == null) {
         return false;
      } else if ("luck".equals(book.id())) {
         return CloverLuckStatus.of(player).fullCharge();
      } else if (book.mode() == null) {
         return false;
      } else if ("mars_heavy_armored_titan".equals(book.mode())) {
         return CloverMarsStatus.of(player).titanEnd() > player.level().getGameTime();
      } else {
         ClientModes.Mode mode = ClientModes.get(player.getId(), player.level().getGameTime());
         return mode != null && mode.state().moveId().equals(book.mode()) && Double.isNaN(mode.e(player.level().getGameTime()));
      }
   }

   public static String keyName(KeyMapping key) {
      return BattleModeRules.compactKeyName(key.getTranslatedKeyMessage().getString());
   }

   static String say(String key, Object... args) {
      return Component.translatable("blockclover.hud." + key, args).getString();
   }

   @Nullable
   private static MoveBarPaint.Bar model(LocalPlayer player) {
      CloverUiThemes.Palette pal = PALETTE;
      int p = step();
      if (p < 0) {
         return refusing() ? MoveBarPaint.Bar.notice(say("battle.no_grimoire"), pal.c("down")) : null;
      } else {
         CloverGrimoires.Book book = shownBook;
         if (book == null) {
            return null;
         } else {
            MoveBarPaint.Look look = MoveBarPaint.look(book.id());
            boolean exhausted = ((PlayerMana)player.getData(CloverAttachments.PLAYER_MANA)).exhausted();
            long now = player.level().getGameTime();
            List<SkillSlotRules.Slot> map = barSlots(player, book);
            repairTreeSelection(book, map);
            int written = written(book);
            int sel = selected(player, book);
            int shift = shift(book);
            boolean treeSelected = selectedTreeSlot >= 0 && selectedTreeMove != null;
            int activeSlot = treeSelected ? selectedTreeSlot : (sel < 0 ? -1 : sel + shift);
            String activeMove = treeSelected ? selectedTreeMove : (sel < 0 ? null : book.moves().get(sel).id());
            CastStartPayload cast = ClientCasts.active(player.getId(), now);
            CloverGrimoires.Move casting = cast == null ? null : book.page(cast.moveId());
            int castAge = cast != null ? BattleModeRules.steps(now - cast.startTick()) : -1;
            int ca = casting != null ? castAge : -1;
            long clock = ClientMoveLocks.now();
            MoveCooldownRules.Lock shared = ClientMoveLocks.group(CloverItems.GRIMOIRE_COOLDOWN.get());
            MoveCooldownRules.Lock hands = ClientMoveLocks.hands();
            MoveBarPaint.Slot[] slots = new MoveBarPaint.Slot[9];
            boolean away = away(player, book);
            boolean stepLit = (BattleModeRules.steps(ticks) >> 2 & 1) != 0;

            for (int s = 0; s < 9; s++) {
               String key = slotKeys[s];
               if (map != null && map.get(s).kind() == SkillSlotRules.Kind.TREE && map.get(s).open() && map.get(s).moveId() != null) {
                  SkillSlotRules.Slot entry = map.get(s);
                  String treeMove = entry.moveId();
                  boolean treeAway = entry.requiresMode() != null && !modeOn(player);
                  boolean pulsing = cast != null && treeMove.equals(cast.moveId()) && castAge >= 0 && castAge < 6;
                  Double done = pageSweep(player, treeMove, shared, hands, clock);
                  slots[s] = new MoveBarPaint.Slot(
                     true,
                     treeMove,
                     look.element(),
                     key,
                     MoveBarPaint.Cap.KEY,
                     exhausted ? MoveBarPaint.Tint.SEAL : MoveBarPaint.Tint.LIT,
                     s == activeSlot,
                     pulsing ? ((castAge & 2) == 0 ? 2 : 1) : ((gainedTree >> s & 1) != 0 ? BattleModeRules.gainGlow(age(gainedAt)) : 0),
                     pulsing ? null : done,
                     new MoveBarPaint.Unlock(false, false, false, treeAway)
                  );
               } else {
                  int i = s - shift;
                  if (i < 0) {
                     boolean open = CloverPages.unlocked(player, book.mode());
                     slots[s] = new MoveBarPaint.Slot(
                        true,
                        book.mode(),
                        look.element(),
                        key,
                        open ? MoveBarPaint.Cap.KEY : MoveBarPaint.Cap.NUM,
                        open ? MoveBarPaint.Tint.LIT : MoveBarPaint.Tint.LOCKED,
                        false,
                        0,
                        null,
                        new MoveBarPaint.Unlock(ClientUnlocks.isNew(player, book.mode()), modeWasOn, stepLit, false)
                     );
                  } else if (i >= written) {
                     slots[s] = MoveBarPaint.Slot.blank(key);
                  } else {
                     CloverGrimoires.Move page = book.moves().get(i);
                     if (!unlocked(player, book, i)) {
                        slots[s] = new MoveBarPaint.Slot(true, page.id(), look.element(), key, MoveBarPaint.Cap.NUM, MoveBarPaint.Tint.LOCKED, false, 0, null);
                     } else {
                        boolean pulsing = page == casting && ca < Math.round(page.releaseTick() * 0.4F);
                        Double done = pageSweep(player, page.id(), shared, hands, clock);
                        slots[s] = new MoveBarPaint.Slot(
                           true,
                           page.id(),
                           look.element(),
                           key,
                           MoveBarPaint.Cap.KEY,
                           exhausted && !ClientPageCast.heldMarsSword(player, page.id()) && !ClientPageCast.activeLuckEquipment(player, page.id())
                              ? MoveBarPaint.Tint.SEAL
                              : MoveBarPaint.Tint.LIT,
                           !treeSelected && i == sel,
                           pulsing ? ((ca & 2) == 0 ? 2 : 1) : ((gained >> i & 1) != 0 ? BattleModeRules.gainGlow(age(gainedAt)) : 0),
                           pulsing ? null : done,
                           new MoveBarPaint.Unlock(ClientUnlocks.isNew(player, page.id()), false, false, away)
                        );
                     }
                  }
               }
            }

            boolean modeOn = modeWasOn;
            String modeId = shift == 1 ? null : (book.mode() != null ? book.mode() : ("luck".equals(book.id()) ? "luck_full_charge" : null));
            String lockedMode = modeId == null ? null : lockedMode(player, book);
            int modeAtSlot = shift == 1 ? 0 : -2;
            int ba = age(switchedAt) - 6;
            MoveBarPaint.Tag tag = null;
            Integer cost = activeMove != null && !ClientPageCast.heldMarsSword(player, activeMove) && !ClientPageCast.activeLuckEquipment(player, activeMove)
               ? shownMoveCost(player, activeMove)
               : null;
            int na = age(needsAt);
            builtNeeds = needs != null && na < 32 && na <= age(pickedAt) && na <= age(modeAt) && na <= age(awayAt) && p == 6 ? needs : null;
            if (builtNeeds != null) {
               tag = null;
            } else if ("mars_heavy_armored_titan".equals(book.mode()) && age(missingFacetsAt) < 12) {
               tag = new MoveBarPaint.Tag(
                  -2, modeKey, say("mode.mars_facets", CloverMarsKit.page("mars_heavy_armored_titan").facets()), pal.c("down"), null, null
               );
            } else if (away(player, book) && age(awayAt) < 20 && age(awayAt) <= age(pickedAt)) {
               tag = new MoveBarPaint.Tag(awaySlot, slotKeys[0], say("unlock.draw_first"), pal.c("down"), null, null);
            } else if (activeMove != null && activeSlot >= 0 && age(noManaAt) < 12) {
               tag = new MoveBarPaint.Tag(
                  activeSlot,
                  null,
                  say(noMana == CloverCastRules.Refusal.EXHAUSTED ? "move.exhausted" : "move.out_of_mana"),
                  pal.c("down"),
                  cost,
                  pal.c("down")
               );
            } else if ((modeId != null || shift == 1) && age(modeAt) < 20) {
               String shownMode = modeId != null ? modeId : book.mode();
               tag = new MoveBarPaint.Tag(
                  modeAtSlot, null, say(modeOn ? "mode.on" : "mode.off", say("mode." + shownMode)), pal.c(modeOn ? "hi" : "textDim"), null, null
               );
            } else if (age(lockedAt) < 12 && lockedPage < written) {
               tag = new MoveBarPaint.Tag(
                  lockedPage + shift, null, say("move.locked", say("move." + book.moves().get(lockedPage).id())), pal.c("down"), null, null
               );
            } else if (gainedTree != 0 && map != null && age(gainedAt) < 40 && age(pickedAt) > age(gainedAt)) {
               int at = Integer.numberOfTrailingZeros(gainedTree);
               String treeMove = at < map.size() ? map.get(at).moveId() : null;
               if (treeMove != null) {
                  tag = age(gainedAt) < 20
                     ? new MoveBarPaint.Tag(at, null, say("move." + treeMove), pal.c("hi"), shownMoveCost(player, treeMove), null)
                     : new MoveBarPaint.Tag(at, slotKeys[at], say("cast_prompt"), pal.c("hi"), null, null);
               }
            } else if (gained != 0 && age(gainedAt) < 40 && age(pickedAt) > age(gainedAt)) {
               int at = Integer.numberOfTrailingZeros(gained);
               String name = book.moves().get(at).id();
               tag = age(gainedAt) < 20
                  ? new MoveBarPaint.Tag(at + shift, null, say("move." + name), pal.c("hi"), CloverMana.shownCost(player, name), null)
                  : new MoveBarPaint.Tag(at + shift, slotKeys[at + shift], say("cast_prompt"), pal.c("hi"), null, null);
            } else if (on && activeMove != null && activeSlot >= 0 && ba >= 0 && ba < 20 && age(pickedAt) > ba + 6) {
               tag = new MoveBarPaint.Tag(activeSlot, slotKeys[activeSlot], say("cast_prompt"), pal.c("hi"), null, null);
            } else if (on && ba >= 0 && ba < (activeMove == null ? 1 : 2) * 20 && age(pickedAt) > ba + 6) {
               tag = new MoveBarPaint.Tag(-1, battleKey, say("battle.leave"), pal.c("head"), null, null);
            } else if (activeMove != null && activeSlot >= 0 && age(pickedAt) < 20) {
               tag = new MoveBarPaint.Tag(activeSlot, null, say("move." + activeMove), pal.c("hi"), cost, null);
            }

            MoveBarPaint.Mode mode = modeId == null
               ? null
               : new MoveBarPaint.Mode(
                  modeId,
                  modeOn && lockedMode == null,
                  modeOn && lockedMode == null ? stepLit ? 0.5 : 0.25 : null,
                  modeKey,
                  lockedMode != null,
                  lockedMode == null && ClientUnlocks.isNew(player, modeId)
               );
            return new MoveBarPaint.Bar(look, exhausted, List.of(slots), modeOn, p, battleKey, mode, tag, null);
         }
      }
   }

   @Nullable
   private static Double pageSweep(LocalPlayer player, String move, @Nullable MoveCooldownRules.Lock shared, @Nullable MoveCooldownRules.Lock hands, long clock) {
      if (ClientPageCast.activeLuckEquipment(player, move)) {
         return null;
      } else {
         MoveCooldownRules.Lock own = ClientPageCast.heldMarsSword(player, move) ? null : ClientMoveLocks.group(BlockClover.id(move));
         MoveCooldownRules.Lock live = ClientMimosaEffects.ownsLive(player, move) ? new MoveCooldownRules.Lock(clock, Long.MAX_VALUE) : null;
         return MoveCooldownRules.done(MoveCooldownRules.latest(clock, own, shared, hands, live), clock);
      }
   }

   private static void refreshDodge(LocalPlayer player) {
      long gameTime = player.level().getGameTime();
      if (ticks != dodgeModelTick || gameTime != dodgeModelGameTime || dodgeCandidate == null) {
         dodgeModelTick = ticks;
         dodgeModelGameTime = gameTime;
         boolean held = ClientMoveLocks.dodgeHeld();
         Double done = MoveCooldownRules.done(ClientMoveLocks.dodge(), ClientMoveLocks.now());
         if (done == null && dodgeCooling && !held) {
            dodgeFreedAt = ticks;
         }

         dodgeCooling = done != null;
         int a = age(dodgeFreedAt);
         boolean glowing = !held && done == null && a < 4;
         dodgeActiveCooldown = done != null || glowing;
         CloverGrimoires.Book activeBook = shownBook != null ? shownBook : CloverPlayerGrimoire.equipped(player);
         boolean enhanced = ClientMarsDefense.hasDodge(activeBook);
         MoveBarPaint.Look look = enhanced && activeBook != null ? MoveBarPaint.look(activeBook.id()) : null;
         int[] tones = look != null ? look.tones() : BaseBarPaint.TONES;
         dodgeCandidate = new MoveBarPaint.Dodge(tones, dodgeKey, held ? null : done, held, glowing ? a / 4.0 : null, !enhanced);
      }
   }

   @Nullable
   static MoveBarPaint.Dodge beltDodge(double beltOpening, boolean handingOff) {
      if (dodgeCandidate == null) {
         return null;
      } else if (handingOff) {
         return dodgeActiveCooldown ? dodgeCandidate : null;
      } else {
         boolean show = on && beltOpening >= 2.0 || dodgeActiveCooldown;
         return show ? dodgeCandidate : null;
      }
   }

   static void drawDodgeCharm(GuiGraphicsExtractor g, MoveBarPaint.Dodge dodge, int x) {
      if (!dodge.equals(paintedDodge) || DODGE_TEXTURE.id() == null) {
         CloverTexelSurface s = new CloverTexelSurface(53, 55);
         MoveBarPaint.paintDodge(s, PALETTE, dodge);
         DODGE_TEXTURE.upload(s);
         paintedDodge = dodge;
      }

      DODGE_TEXTURE.draw(g, x, 0);
   }

   @Nullable
   public static MoveBarPaint.Dodge qaDodge() {
      return builtDodge;
   }

   @Nullable
   public static Double qaSweep(LocalPlayer player, String move) {
      long clock = ClientMoveLocks.now();
      return pageSweep(player, move, ClientMoveLocks.group(CloverItems.GRIMOIRE_COOLDOWN.get()), ClientMoveLocks.hands(), clock);
   }

   private static void draw(GuiGraphicsExtractor g, DeltaTracker delta) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player != null && !mc.gui.hud.isHidden() && !CloverHudLayers.covered()) {
         CloverHudLayers.DRAWS[1]++;
         Window w = mc.getWindow();
         CloverTexelFrame f = CloverTexelFrame.of(w);
         drawnOpening = openingAt(System.nanoTime());
         refreshDodge(mc.player);
         boolean belt = BaseBar.shown();
         double k = !bookBar() || !BaseBar.belt() || CloverHudLayers.hidden() || on && !fromBelt ? 1.0 : BattleModeRules.handoff(drawnOpening);
         drawnBeltDrop = belt ? 0 : (BaseBar.belt() ? BattleModeRules.beltDrop(k) : 61);
         drawnBookFade = bookBar() ? k : 0.0;
         if (belt) {
            builtDodge = beltDodge(drawnOpening, false);
            RelicSlab.draw(g, mc, f, 1.0);
            BaseBar.draw(g, delta, mc, mc.player, f, drawnOpening, 0);
            if (!noticing()) {
               return;
            }
         }

         long gameTime = mc.player.level().getGameTime();
         if (ticks != modelTick || gameTime != modelGameTime || built != null && built.open() != step()) {
            built = model(mc.player);
            modelTick = ticks;
            modelGameTime = gameTime;
         }

         MoveBarPaint.Bar bar = built;
         if (bar == null) {
            if (!belt) {
               builtDodge = null;
            }
         } else {
            if (!bar.equals(painted) || drawnOpening != paintedOpening || TEXTURE.id() == null) {
               CloverTexelSurface s = new CloverTexelSurface(334, 55);
               MoveBarPaint.paint(s, PALETTE, bar, drawnOpening);
               if (TEXTURE.upload(s)) {
                  bookPaints++;
               }

               painted = bar;
               paintedOpening = drawnOpening;
            }

            boolean handoffBelt = k < 1.0 && bar.look() != null;
            if (!belt && bar.look() != null) {
               RelicSlab.draw(g, mc, f, BaseBar.belt() ? 1.0 : k);
            }

            if (handoffBelt) {
               BaseBar.draw(g, delta, mc, mc.player, f, 0.0, drawnBeltDrop);
            }

            int top = belt
               ? BattleModeRules.beltNoticeY(f.rows())
               : (bar.look() == null ? BattleModeRules.noticeY(w.getGuiScaledHeight(), w.getGuiScale(), f.t()) : f.rows() - 6 - 55);
            f.push(g.pose(), (f.cols() - 334 >> 1) * f.t(), top * f.t());
            UnlockBarPaint.Needs tag = builtNeeds;
            if (tag != null && bar.look() != null) {
               int[] wh = UnlockBarPaint.size(tag);
               if (!tag.equals(paintedNeeds) || NEEDS_TEXTURE.id() == null) {
                  CloverTexelSurface s = new CloverTexelSurface(wh[0] + 2, wh[1] + 2);
                  UnlockBarPaint.needsTag(s, 0, 0, PALETTE, tag);
                  NEEDS_TEXTURE.upload(s);
                  paintedNeeds = tag;
               }

               int mid = tag.at() == -2 ? 313 : MoveBarPaint.pageX(tag.at()) + 13;
               NEEDS_TEXTURE.draw(g, Math.max(8, Math.min(326 - wh[0], mid - (wh[0] >> 1))), 13 - wh[1]);
            }

            MoveBarPaint.Dodge bookDodge = bar.look() != null && drawnOpening >= 2.0 ? dodgeCandidate : null;
            if (!belt) {
               builtDodge = bookDodge != null ? bookDodge : (handoffBelt ? beltDodge(0.0, true) : null);
            }

            if (bookDodge != null) {
               drawDodgeCharm(g, bookDodge, 305);
            }

            TEXTURE.draw(g, 0, 0, 0, 0, 334, 55, k < 1.0 ? (int)Math.round(k * 255.0) << 24 | 16777215 : -1);
            g.pose().popMatrix();
         }
      }
   }

   public static int beltDrop() {
      return drawnBeltDrop;
   }

   public static double bookFade() {
      return drawnBookFade;
   }

   @Nullable
   private static List<SkillSlotRules.Slot> barSlots(LocalPlayer player, CloverGrimoires.Book book) {
      if (SkillTreeBackend.isAvailable(player) && SkillSlotRules.RESERVED_CANON_SLOTS.containsKey(book.id())) {
         SkillBuild build = SkillTreeBackend.fixture() != null
            ? new SkillBuild(book.id(), SkillTreeBackend.activeNodes(book.id()))
            : ClientSkills.ofBook(book.id());
         return BattleSlotMap.slots(book.id(), build, id -> CloverPages.unlocked(player, id));
      } else {
         return null;
      }
   }

   private static void clearTreeSelection() {
      selectedTreeSlot = -1;
      selectedTreeBook = null;
      selectedTreeMove = null;
   }

   private static void repairTreeSelection(@Nullable CloverGrimoires.Book book, @Nullable List<SkillSlotRules.Slot> map) {
      if (selectedTreeSlot >= 0) {
         if (book != null && map != null && book.id().equals(selectedTreeBook) && selectedTreeSlot < map.size()) {
            SkillSlotRules.Slot at = map.get(selectedTreeSlot);
            if (at.kind() != SkillSlotRules.Kind.TREE || !at.open() || !Objects.equals(at.moveId(), selectedTreeMove)) {
               clearTreeSelection();
               modelTick = Long.MIN_VALUE;
            }
         } else {
            clearTreeSelection();
            modelTick = Long.MIN_VALUE;
         }
      }
   }

   private static void pickTreeSlot(LocalPlayer player, CloverGrimoires.Book book, int slot, String moveId) {
      claim(player);
      selectedTreeSlot = slot;
      selectedTreeBook = book.id();
      selectedTreeMove = moveId;
      pickedAt = ticks;
      needsAt = Long.MIN_VALUE;
      lockedAt = Long.MIN_VALUE;
      modelTick = Long.MIN_VALUE;
   }

   private static void castTreeMove(Minecraft mc, LocalPlayer player, CloverGrimoires.Book book, int slot, SkillSlotRules.Slot entry) {
      String move = entry.moveId();
      if (move != null && CloverPlayerGrimoire.equipped(player) == book && !player.getCooldowns().isOnCooldown(shownStack)) {
         if (entry.requiresMode() != null && !modeOn(player)) {
            awaySlot = slot;
            awayAt = ticks;
         } else if (MoveCooldownRules.done(ClientMoveLocks.group(BlockClover.id(move)), ClientMoveLocks.now()) == null) {
            if (mc.gameMode != null
               && mc.gui.screen() == null
               && !player.isSpectator()
               && !player.isHandsBusy()
               && !player.isUsingItem()
               && !mc.gameMode.isDestroying()
               && !ClientControlLock.locked()
               && !CloverMimosaStatus.of(player).sheltered()
               && ClientFarming.motion(player.getId()) == null
               && !QuestHud.talking()
               && !CloverTaskCamera.blocksCombat()) {
               CloverShoulderAim.used(player);
               CloverCastRules.Refusal manaRefusal = moveManaRefusal(player, move);
               if (manaRefusal != CloverCastRules.Refusal.NONE) {
                  noMana = manaRefusal;
                  noManaAt = ticks;
               } else {
                  if (queuedTreeMove != null) {
                     ClientHiltWindup.answered(queuedTreeRequest);
                  }

                  queuedTreeMove = move;
                  queuedTreePlayer = player;
                  treeCastRequest = treeCastRequest + 1 & 2147483647;
                  int token = treeCastRequest | -2147483648;
                  queuedTreeRequest = "asta_hilt_check".equals(move) ? ClientHiltWindup.request(token) : token;
               }
            }
         }
      }
   }

   private static double moveCost(LocalPlayer player, String move) {
      double cost = CloverMana.cost(player, move);
      if (!(cost > 0.0) && !player.isCreative()) {
         double treeMana = ClientSkills.own().param(move, "mana");
         return treeMana > 0.0 ? CloverCastRules.manaCost(treeMana, CloverStats.derived(player).manaCost()) : 0.0;
      } else {
         return cost;
      }
   }

   @Nullable
   private static Integer shownMoveCost(LocalPlayer player, String move) {
      double cost = moveCost(player, move);
      return cost <= 0.0 ? null : (int)Math.max(1L, Math.round(cost));
   }

   private static CloverCastRules.Refusal moveManaRefusal(LocalPlayer player, String move) {
      PlayerMana mana = CloverMana.of(player);
      double cost = moveCost(player, move);
      return cost <= 0.0 && mana.exhausted() && "revchi_loose_end".equals(move)
         ? CloverCastRules.Refusal.EXHAUSTED
         : CloverCastRules.checkMana(cost, mana.exhausted(), mana.current());
   }

   private static void onTickPost(net.neoforged.neoforge.client.event.ClientTickEvent.Post event) {
      String move = queuedTreeMove;
      LocalPlayer requester = queuedTreePlayer;
      queuedTreeMove = null;
      queuedTreePlayer = null;
      if (move != null && requester != null) {
         LocalPlayer player = Minecraft.getInstance().player;
         if (player != null && player == requester && player.isAlive()) {
            CloverShoulderAim.resend(player);
            ClientSkills.castMove(move, queuedTreeRequest);
         } else {
            ClientHiltWindup.answered(queuedTreeRequest);
         }
      }
   }

   public static int qaSelectedSlot(LocalPlayer player) {
      if (shownBook == null) {
         return -1;
      } else {
         List<SkillSlotRules.Slot> map = barSlots(player, shownBook);
         repairTreeSelection(shownBook, map);
         if (selectedTreeSlot >= 0) {
            return selectedTreeSlot;
         } else {
            int sel = selected(player, shownBook);
            return sel < 0 ? -1 : sel + shift(shownBook);
         }
      }
   }

   @Nullable
   public static String qaSelectedMove(LocalPlayer player) {
      if (shownBook == null) {
         return null;
      } else {
         List<SkillSlotRules.Slot> map = barSlots(player, shownBook);
         repairTreeSelection(shownBook, map);
         if (selectedTreeSlot >= 0 && selectedTreeMove != null) {
            return selectedTreeMove;
         } else {
            int sel = selected(player, shownBook);
            return sel >= 0 && sel < shownBook.moves().size() ? shownBook.moves().get(sel).id() : null;
         }
      }
   }
}
