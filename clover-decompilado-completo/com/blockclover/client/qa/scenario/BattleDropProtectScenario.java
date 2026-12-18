package com.blockclover.client.qa.scenario;

import com.blockclover.aim.CloverAimMath;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.quest.site.ClientLogCarry;
import com.blockclover.client.ui.battle.BaseBar;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.network.CastStartPayload;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.site.DrillProp;
import com.blockclover.quest.site.Drills;
import com.blockclover.quest.site.SiteGround;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverMana;
import com.blockclover.worldgen.HageWorld;
import com.mojang.blaze3d.platform.InputConstants.Key;
import com.mojang.blaze3d.platform.InputConstants.Type;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ScreenEvent.KeyPressed.Pre;
import net.neoforged.neoforge.client.settings.KeyModifier;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

public final class BattleDropProtectScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final int INITIAL_BREAD = 16;
   @Nullable
   private Key savedDropKey;
   private KeyModifier savedDropMod = KeyModifier.NONE;
   @Nullable
   private Key savedSlot0Key;
   private KeyModifier savedSlot0Mod = KeyModifier.NONE;
   private Vec3 logPickup = Vec3.ZERO;
   private int logId = -1;

   @Override
   public String description() {
      return "Battle mode protects normal inventory from Q, Ctrl+Q, rebound Drop key, and container throws, honors Q combat binds & log drop, and restores vanilla drops on toggle off";
   }

   @Override
   public void build(ClientAudit.Script script) {
      HageQa.allPages(script);
      int[] clear = new int[]{0};
      script.waitFor("screens_clear", ANY, 0.2F, 15.0F, mc -> {
         if (mc.gui.screen() instanceof QuestMonthScreen month) {
            month.onClose();
         }

         clear[0] = mc.gui.screen() == null ? clear[0] + 1 : 0;
         return clear[0] >= 20;
      });
      script.command("peaceful_noon", GAME, 0.0F, "time set 4000");
      script.command("easy", GAME, 0.0F, "difficulty easy");
      script.action("stage_survival_bread_and_magna", GAME, 0.2F, (mc, s) -> {
         this.savedDropKey = mc.options.keyDrop.getKey();
         this.savedDropMod = mc.options.keyDrop.getKeyModifier();
         this.savedSlot0Key = BattleMode.SLOTS[0].getKey();
         this.savedSlot0Mod = BattleMode.SLOTS[0].getKeyModifier();
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         if (BattleMode.on()) {
            ClientAudit.Script.tapKey(mc, BattleMode.KEY);
         }

         HageQa.onServer(mc, p -> {
            p.setGameMode(GameType.SURVIVAL);
            HageQa.pastChurch(p, 3);
            CloverPlayerGrimoire.bind(p, CloverGrimoires.book("magna"));
            QuestQa.start(p, "prelude/m4");

            for (int i = 0; i < 12 && !Drills.wanted(p).contains("log_carry"); i++) {
               QuestQa.step(p, "prelude/m4");
            }

            Drills.dropByPlayer(p);
            ServerLevel hage = HageQa.hage(p);
            Vec3 yard = SiteGround.place(hage, "yard");
            Vec3 pick = SiteGround.anchor("yard", "log_pickup");
            if (pick == null) {
               pick = yard == null ? new Vec3(0.5, 73.0, 0.5) : yard.add(0.0, 0.0, 8.0);
            }

            this.logPickup = pick;
            Vec3 stand = standNearEntity(hage, pick, 2.2);
            p.getInventory().clearContent();
            p.getInventory().setItem(0, new ItemStack(Items.BREAD, 16));
            p.getInventory().setItem(1, new ItemStack(Items.IRON_SWORD));
            p.getInventory().setSelectedSlot(0);
            p.getFoodData().setFoodLevel(20);
            p.getFoodData().setSaturation(20.0F);
            CloverMana.fill(p);
            clearGroundBread(p);
            p.teleportTo(hage, stand.x, stand.y, stand.z, Set.of(), yawToward(stand, pick), 12.0F, true);
            return null;
         });
         mc.player.getInventory().setSelectedSlot(0);
      });
      HageQa.putAwayReveal(script, "drop_stage");
      script.waitFor(
         "survival_yard_ready",
         ANY,
         0.2F,
         25.0F,
         mc -> mc.gui.screen() == null
            && mc.level != null
            && mc.level.dimension() == HageWorld.LEVEL
            && HageQa.missingChunks(mc, mc.player.chunkPosition().x(), mc.player.chunkPosition().z(), 2) == 0
            && mc.levelRenderer.hasRenderedAllSections()
            && !BattleMode.on()
            && serverBreadCount(mc) == 16
            && groundBreadCount(mc) == 0
            && findStandingLog(mc) != null
      );
      script.action("enter_battle_with_magna", GAME, 0.1F, (mc, s) -> {
         mc.player.getInventory().setSelectedSlot(0);
         if (!BattleMode.on()) {
            ClientAudit.Script.tapKey(mc, BattleMode.KEY);
         }
      });
      script.waitFor(
         "battle_magna_open",
         GAME,
         0.0F,
         6.0F,
         mc -> BattleMode.on() && BattleMode.bookDrawn(mc.player) && BattleMode.bar() != null && BattleMode.bar().open() >= 6
      );
      script.action("press_Q_and_CtrlQ_in_battle_book", GAME, 0.1F, (mc, s) -> {
         tapKeyWithMods(mc, 81, 0);
         tapKeyWithMods(mc, 81, 2);
         boolean directSingle = mc.player.drop(false);
         boolean directFull = mc.player.drop(true);
         HageQa.result(s, "direct_drop_refused_in_battle", !directSingle && !directFull, "single=" + directSingle + " full=" + directFull);
      });
      script.action(
         "verify_Q_and_CtrlQ_blocked_in_battle_book",
         GAME,
         0.35F,
         (mc, s) -> {
            int srv = serverBreadCount(mc);
            int cli = clientBreadCount(mc);
            int gnd = groundBreadCount(mc);
            HageQa.result(
               s,
               "battle_book_Q_and_CtrlQ_keep_all_16_bread",
               srv == 16 && cli == 16 && gnd == 0 && BattleMode.on(),
               "serverBread=" + srv + " clientBread=" + cli + " groundBread=" + gnd + " battle=" + BattleMode.on()
            );
         }
      );
      script.capture("battle_drop_protected_book", GAME, 0.1F);
      double[] manaBeforeQCast = new double[]{0.0};
      script.action("bind_battle_slot_1_to_Q_and_cast", GAME, 0.1F, (mc, s) -> {
         BattleMode.SLOTS[0].setKeyModifierAndCode(KeyModifier.NONE, Type.KEYSYM.getOrCreate(81));
         KeyMapping.resetMapping();
         HageQa.onServer(mc, p -> {
            CloverMana.fill(p);
            return null;
         });
         manaBeforeQCast[0] = CloverMana.current(mc.player);
         tapKeyWithMods(mc, 81, 0);
      });
      script.waitFor(
         "shared_Q_casts_fireball_without_drop",
         GAME,
         0.0F,
         6.0F,
         mc -> {
            CastStartPayload active = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
            return active != null
               && "magna_exploding_fireball".equals(active.moveId())
               && CloverMana.current(mc.player) < manaBeforeQCast[0]
               && serverBreadCount(mc) == 16
               && groundBreadCount(mc) == 0;
         }
      );
      script.action(
         "restore_battle_slot_1_after_shared_Q",
         GAME,
         0.15F,
         (mc, s) -> {
            BattleMode.SLOTS[0].setKeyModifierAndCode(this.savedSlot0Mod, this.savedSlot0Key);
            KeyMapping.resetMapping();
            HageQa.result(
               s,
               "shared_Q_cast_kept_all_16_bread",
               serverBreadCount(mc) == 16 && groundBreadCount(mc) == 0,
               "serverBread=" + serverBreadCount(mc) + " groundBread=" + groundBreadCount(mc)
            );
         }
      );
      script.waitFor("wait_shared_Q_cast_done", GAME, 0.1F, 10.0F, mc -> ClientCasts.active(mc.player.getId(), mc.level.getGameTime()) == null);
      script.action("rebind_drop_to_H_and_press_in_battle", GAME, 0.1F, (mc, s) -> {
         mc.options.keyDrop.setKeyModifierAndCode(KeyModifier.NONE, Type.KEYSYM.getOrCreate(72));
         KeyMapping.resetMapping();
         tapKeyWithMods(mc, 72, 0);
         tapKeyWithMods(mc, 72, 2);
      });
      script.action("verify_rebound_H_blocked_in_battle", GAME, 0.35F, (mc, s) -> {
         int srv = serverBreadCount(mc);
         int gnd = groundBreadCount(mc);
         HageQa.result(s, "rebound_drop_H_blocked_in_battle", srv == 16 && gnd == 0 && BattleMode.on(), "serverBread=" + srv + " groundBread=" + gnd);
      });
      script.action("stage_belt_battle_without_grimoire", GAME, 0.1F, (mc, s) -> {
         if (BattleMode.on()) {
            ClientAudit.Script.tapKey(mc, BattleMode.KEY);
         }

         HageQa.onServer(mc, p -> {
            p.setData(CloverAttachments.BOUND_GRIMOIRES, CloverPlayerGrimoire.NONE);
            p.getInventory().setItem(0, new ItemStack(Items.BREAD, 16));
            p.getInventory().setSelectedSlot(0);
            return null;
         });
         mc.player.getInventory().setSelectedSlot(0);
      });
      script.waitFor("belt_closed_no_book", GAME, 0.0F, 6.0F, mc -> !BattleMode.on() && BaseBar.shown() && CloverPlayerGrimoire.equipped(mc.player) == null);
      script.action("enter_belt_battle_mode", GAME, 0.1F, (mc, s) -> ClientAudit.Script.tapKey(mc, BattleMode.KEY));
      script.waitFor("belt_battle_open", GAME, 0.0F, 6.0F, mc -> BattleMode.on() && BaseBar.shown());
      script.action("press_rebound_H_and_Q_on_belt_battle", GAME, 0.1F, (mc, s) -> {
         tapKeyWithMods(mc, 72, 0);
         mc.options.keyDrop.setKeyModifierAndCode(KeyModifier.NONE, Type.KEYSYM.getOrCreate(81));
         KeyMapping.resetMapping();
         tapKeyWithMods(mc, 81, 0);
         tapKeyWithMods(mc, 81, 2);
      });
      script.action(
         "verify_belt_battle_drop_blocked",
         GAME,
         0.35F,
         (mc, s) -> {
            int srv = serverBreadCount(mc);
            int gnd = groundBreadCount(mc);
            HageQa.result(
               s,
               "belt_battle_blocks_drop_keys",
               srv == 16 && gnd == 0 && BattleMode.on(),
               "serverBread=" + srv + " groundBread=" + gnd + " battle=" + BattleMode.on()
            );
         }
      );
      script.action("rebind_magna_for_container_and_log", GAME, 0.1F, (mc, s) -> {
         if (BattleMode.on()) {
            ClientAudit.Script.tapKey(mc, BattleMode.KEY);
         }

         HageQa.onServer(mc, p -> {
            CloverPlayerGrimoire.bind(p, CloverGrimoires.book("magna"));
            return null;
         });
      });
      HageQa.putAwayReveal(script, "rebind_magna");
      script.waitFor("rebind_magna_ready", GAME, 0.1F, 8.0F, mc -> mc.gui.screen() == null && !BattleMode.on() && CloverPlayerGrimoire.is(mc.player, "magna"));
      script.action("enter_battle_for_container_throw_test", GAME, 0.1F, (mc, s) -> ClientAudit.Script.tapKey(mc, BattleMode.KEY));
      script.waitFor(
         "battle_open_for_container_throw_test", GAME, 0.0F, 6.0F, mc -> BattleMode.on() && BattleMode.bar() != null && BattleMode.bar().open() >= 6
      );
      script.action(
         "inventory_screen_Q_and_CtrlQ_while_battle_on",
         GAME,
         0.1F,
         (mc, s) -> {
            InventoryScreen screen = new InventoryScreen(mc.player);
            mc.gui.setScreen(screen);
            Slot breadSlot = findBreadInventorySlot(screen);
            if (breadSlot == null) {
               HageQa.result(s, "inventory_screen_container_drop_blocked_in_battle", false, "no bread inventory slot found");
               screen.onClose();
            } else {
               setHoveredSlot(screen, breadSlot);
               boolean qCanceled = pressScreenKey(mc, screen, 81, 0);
               boolean ctrlQCanceled = pressScreenKey(mc, screen, 81, 2);
               screen.onClose();
               HageQa.result(
                  s,
                  "inventory_screen_container_drop_blocked_in_battle",
                  qCanceled && ctrlQCanceled,
                  "qCanceled=" + qCanceled + " ctrlQCanceled=" + ctrlQCanceled
               );
            }
         }
      );
      script.action("verify_container_throw_kept_16_bread", GAME, 0.35F, (mc, s) -> {
         int srv = serverBreadCount(mc);
         int gnd = groundBreadCount(mc);
         HageQa.result(s, "container_throw_in_battle_kept_all_16_bread", srv == 16 && gnd == 0, "serverBread=" + srv + " groundBread=" + gnd);
      });
      script.waitFor("aim_log_for_battle_drop_check", GAME, 0.0F, 12.0F, mc -> {
         DrillProp log = findStandingLog(mc);
         if (log == null) {
            return false;
         } else {
            this.logId = log.getId();
            steerCrosshair(mc, log.getBoundingBox().getCenter());
            return mc.hitResult instanceof EntityHitResult hit && hit.getEntity().getId() == this.logId;
         }
      });
      script.action("pickup_log_and_enter_battle", GAME, 0.1F, (mc, s) -> {
         KeyMapping.click(mc.options.keyUse.getKey());
         if (!BattleMode.on()) {
            ClientAudit.Script.tapKey(mc, BattleMode.KEY);
         }
      });
      script.waitFor("carrying_log_in_battle", GAME, 0.0F, 6.0F, mc -> BattleMode.on() && Drills.carrying(mc.player) && ClientLogCarry.promptShown());
      script.action("press_Q_drops_log_not_bread", GAME, 0.1F, (mc, s) -> tapKeyWithMods(mc, 81, 0));
      script.waitFor(
         "log_dropped_bread_untouched",
         GAME,
         0.0F,
         6.0F,
         mc -> !Drills.carrying(mc.player) && !ClientLogCarry.promptShown() && BattleMode.on() && serverBreadCount(mc) == 16 && groundBreadCount(mc) == 0
      );
      script.action("same_tick_Q_and_toggle_battle_off", GAME, 0.1F, (mc, s) -> {
         tapKeyWithMods(mc, 81, 0);
         ClientAudit.Script.tapKey(mc, BattleMode.KEY);
      });
      script.waitFor("battle_toggled_off", GAME, 0.0F, 5.0F, mc -> !BattleMode.on());
      script.action(
         "verify_no_queued_drop_on_toggle_off",
         GAME,
         0.35F,
         (mc, s) -> {
            int srv = serverBreadCount(mc);
            int gnd = groundBreadCount(mc);
            HageQa.result(
               s,
               "no_queued_drop_on_battle_toggle_off",
               srv == 16 && gnd == 0 && !BattleMode.on(),
               "serverBread=" + srv + " groundBread=" + gnd + " battle=" + BattleMode.on()
            );
         }
      );
      script.action("vanilla_Q_drop_after_battle_off", GAME, 0.1F, (mc, s) -> {
         mc.player.setXRot(0.0F);
         mc.player.xRotO = 0.0F;
         mc.player.getInventory().setSelectedSlot(0);
         tapKeyWithMods(mc, 81, 0);
      });
      script.waitFor("vanilla_Q_dropped_one_bread", GAME, 0.0F, 6.0F, mc -> serverBreadCount(mc) == 15 && groundBreadCount(mc) == 1);
      script.action("vanilla_rebound_H_drop_after_battle_off", GAME, 0.15F, (mc, s) -> {
         mc.options.keyDrop.setKeyModifierAndCode(KeyModifier.NONE, Type.KEYSYM.getOrCreate(72));
         KeyMapping.resetMapping();
         tapKeyWithMods(mc, 72, 0);
      });
      script.waitFor("vanilla_rebound_H_dropped_second_bread", GAME, 0.0F, 6.0F, mc -> serverBreadCount(mc) == 14 && groundBreadCount(mc) == 2);
      script.action("vanilla_CtrlQ_full_stack_drop_after_battle_off", GAME, 0.15F, (mc, s) -> {
         mc.options.keyDrop.setKeyModifierAndCode(KeyModifier.NONE, Type.KEYSYM.getOrCreate(81));
         KeyMapping.resetMapping();
         InventoryScreen screen = new InventoryScreen(mc.player);
         mc.gui.setScreen(screen);
         Slot breadSlot = findBreadInventorySlot(screen);
         if (breadSlot == null) {
            HageQa.result(s, "vanilla_ctrlQ_drop_outside_battle", false, "no bread inventory slot found");
            screen.onClose();
         } else {
            setHoveredSlot(screen, breadSlot);
            boolean canceled = pressScreenKey(mc, screen, 81, 2);
            screen.onClose();
            HageQa.result(s, "vanilla_ctrlQ_not_canceled_outside_battle", !canceled, "canceled=" + canceled);
         }
      });
      script.waitFor("vanilla_CtrlQ_dropped_remaining_stack", GAME, 0.0F, 6.0F, mc -> serverBreadCount(mc) == 0 && groundBreadCount(mc) == 16);
      script.capture("drop_restored_after_battle", GAME, 0.1F);
      script.action("clean_up", GAME, 0.1F, (mc, s) -> {
         if (this.savedDropKey != null) {
            mc.options.keyDrop.setKeyModifierAndCode(this.savedDropMod, this.savedDropKey);
         }

         if (this.savedSlot0Key != null) {
            BattleMode.SLOTS[0].setKeyModifierAndCode(this.savedSlot0Mod, this.savedSlot0Key);
         }

         KeyMapping.resetMapping();
         mc.options.save();
         HageQa.onServer(mc, p -> {
            clearGroundBread(p);
            return null;
         });
      });
      script.done(GAME, 0.3F);
   }

   private static void tapKeyWithMods(Minecraft mc, int key, int mods) throws ReflectiveOperationException {
      Method keyPress = KeyboardHandler.class.getDeclaredMethod("keyPress", long.class, int.class, KeyEvent.class);
      keyPress.setAccessible(true);
      keyPress.invoke(mc.keyboardHandler, mc.getWindow().handle(), 1, new KeyEvent(key, 0, mods));
      keyPress.invoke(mc.keyboardHandler, mc.getWindow().handle(), 0, new KeyEvent(key, 0, mods));
   }

   private static boolean pressScreenKey(Minecraft mc, Screen screen, int key, int mods) {
      KeyEvent event = new KeyEvent(key, 0, mods);
      boolean canceled = ((Pre)NeoForge.EVENT_BUS.post(new Pre(screen, event))).isCanceled();
      if (!canceled) {
         screen.keyPressed(event);
      }

      if (mc.gui.screen() == screen) {
         screen.keyReleased(event);
      }

      return canceled;
   }

   @Nullable
   private static Slot findBreadInventorySlot(AbstractContainerScreen<?> screen) {
      for (Slot slot : screen.getMenu().slots) {
         if (slot.container instanceof Inventory && slot.getItem().is(Items.BREAD)) {
            return slot;
         }
      }

      return null;
   }

   private static void setHoveredSlot(AbstractContainerScreen<?> screen, Slot slot) throws ReflectiveOperationException {
      Field field = AbstractContainerScreen.class.getDeclaredField("hoveredSlot");
      field.setAccessible(true);
      field.set(screen, slot);
   }

   private static int clientBreadCount(Minecraft mc) {
      return mc.player == null ? -1 : countBread(mc.player.getInventory());
   }

   private static int serverBreadCount(Minecraft mc) {
      try {
         Integer n = HageQa.onServer(mc, p -> countBread(p.getInventory()));
         return n == null ? -1 : n;
      } catch (Exception var2) {
         return -1;
      }
   }

   private static int countBread(Inventory inv) {
      int total = 0;

      for (int i = 0; i < inv.getContainerSize(); i++) {
         ItemStack st = inv.getItem(i);
         if (st.is(Items.BREAD)) {
            total += st.getCount();
         }
      }

      return total;
   }

   private static int groundBreadCount(Minecraft mc) {
      try {
         Integer n = HageQa.onServer(
            mc,
            p -> p.level()
               .getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(16.0), ex -> !ex.isRemoved() && ex.getItem().is(Items.BREAD))
               .stream()
               .mapToInt(ex -> ex.getItem().getCount())
               .sum()
         );
         return n == null ? -1 : n;
      } catch (Exception var2) {
         return -1;
      }
   }

   private static void clearGroundBread(ServerPlayer p) {
      for (ItemEntity e : p.level().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(24.0), item -> item.getItem().is(Items.BREAD))) {
         e.discard();
      }
   }

   private static boolean serverCheck(Minecraft mc, Predicate<ServerPlayer> check) {
      try {
         return Boolean.TRUE.equals(HageQa.onServer(mc, check::test));
      } catch (Exception var3) {
         return false;
      }
   }

   private static void steerCrosshair(Minecraft mc, Vec3 target) {
      if (mc.player != null) {
         Camera camera = mc.gameRenderer.mainCamera();
         if (camera.isInitialized()) {
            Vector3fc f = camera.forwardVector();
            float[] cur = CloverAimMath.rotation(new Vec3(f.x(), f.y(), f.z()));
            float[] want = CloverAimMath.rotation(target.subtract(camera.position()));
            float dyaw = Mth.wrapDegrees(want[0] - cur[0]);
            float dpitch = want[1] - cur[1];
            float nextYaw = mc.player.getYRot() + Math.clamp(dyaw * 0.45F, -18.0F, 18.0F);
            float nextPitch = Math.clamp(mc.player.getXRot() + Math.clamp(dpitch * 0.45F, -15.0F, 15.0F), -80.0F, 80.0F);
            mc.player.setYRot(nextYaw);
            mc.player.setXRot(nextPitch);
            mc.player.yRotO = nextYaw;
            mc.player.xRotO = nextPitch;
         }
      }
   }

   private static Vec3 standNearEntity(ServerLevel level, Vec3 at, double distance) {
      Vec3 fallback = null;

      for (Direction dir : List.of(Direction.SOUTH, Direction.NORTH, Direction.EAST, Direction.WEST)) {
         Vec3 c = at.add(dir.getStepX() * distance, 0.0, dir.getStepZ() * distance);
         BlockPos feet = BlockPos.containing(c);
         if (!level.getBlockState(feet.below()).getCollisionShape(level, feet.below()).isEmpty()
            && level.noCollision(new AABB(c.x - 0.3, c.y + 0.05, c.z - 0.3, c.x + 0.3, c.y + 1.85, c.z + 0.3))) {
            Vec3 camBack = c.add(dir.getStepX() * 2.0, 1.5, dir.getStepZ() * 2.0);
            if (level.getBlockState(BlockPos.containing(camBack)).isAir()) {
               return c;
            }

            if (fallback == null) {
               fallback = c;
            }
         }
      }

      return fallback != null ? fallback : at.add(distance, 0.0, 0.0);
   }

   @Nullable
   private static DrillProp findStandingLog(Minecraft mc) {
      return mc.level != null && mc.player != null
         ? mc.level
            .getEntitiesOfClass(
               DrillProp.class, mc.player.getBoundingBox().inflate(24.0), p -> p.kind() == DrillProp.Kind.LOG && p.isPickable() && p.carrier() == null
            )
            .stream()
            .min(Comparator.comparingDouble(p -> p.distanceToSqr(mc.player)))
            .orElse(null)
         : null;
   }

   private static float yawToward(Vec3 from, Vec3 to) {
      double dx = to.x - from.x;
      double dz = to.z - from.z;
      return (float)Math.toDegrees(Math.atan2(-dx, dz));
   }
}
