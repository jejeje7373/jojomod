package com.blockclover.client.qa.scenario;

import com.blockclover.aim.CloverAimMath;
import com.blockclover.client.BlockCloverClient;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.quest.site.ClientLogCarry;
import com.blockclover.client.ui.battle.BaseBar;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.client.ui.battle.MoveBarPaint;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverMagnaKit;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.network.CastStartPayload;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.quest.site.DrillProp;
import com.blockclover.quest.site.Drills;
import com.blockclover.quest.site.SiteGround;
import com.blockclover.stats.CloverMana;
import com.blockclover.worldgen.HageWorld;
import com.mojang.blaze3d.platform.InputConstants.Key;
import com.mojang.blaze3d.platform.InputConstants.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.settings.KeyModifier;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

public final class BattleSlotsAndLogDropScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private boolean savedToggleSprint;
   private final Key[] savedBattleKeys = new Key[9];
   private final KeyModifier[] savedBattleMods = new KeyModifier[9];
   private final Key[] savedHotbarKeys = new Key[9];
   private final KeyModifier[] savedHotbarMods = new KeyModifier[9];
   private int logId = -1;
   private Vec3 logPickup = Vec3.ZERO;
   private Vec3 logDrop = Vec3.ZERO;
   private Vec3 sprintOrigin = Vec3.ZERO;

   @Override
   public String description() {
      return "Independent Battle Slot 1-9 Controls + rebind/restart persistence and server-gated quest log pickup + discoverable Drop log recovery";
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
      script.command("easy", GAME, 0.0F, "difficulty easy");
      script.command("noon", GAME, 0.0F, "time set 4000");
      script.action("stage_yard_and_magna", GAME, 0.2F, (mc, s) -> {
         this.savedToggleSprint = (Boolean)mc.options.toggleSprint().get();
         mc.options.toggleSprint().set(false);

         for (int i = 0; i < 9; i++) {
            this.savedBattleKeys[i] = BattleMode.SLOTS[i].getKey();
            this.savedBattleMods[i] = BattleMode.SLOTS[i].getKeyModifier();
            this.savedHotbarKeys[i] = mc.options.keyHotbarSlots[i].getKey();
            this.savedHotbarMods[i] = mc.options.keyHotbarSlots[i].getKeyModifier();
         }

         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         if (BattleMode.on()) {
            ClientAudit.Script.tapKey(mc, BattleMode.KEY);
         }

         HageQa.onServer(mc, p -> {
            p.setGameMode(GameType.SURVIVAL);
            HageQa.pastChurch(p, 3);
            CloverPlayerGrimoire.bind(p, CloverGrimoires.book("magna"));
            QuestQa.start(p, "prelude/m4");
            Drills.dropByPlayer(p);
            ServerLevel hage = HageQa.hage(p);
            Vec3 yard = SiteGround.place(hage, "yard");
            Vec3 pick = SiteGround.anchor("yard", "log_pickup");
            Vec3 drop = SiteGround.anchor("yard", "log_drop");
            if (pick == null) {
               pick = yard == null ? new Vec3(0.5, 73.0, 0.5) : yard.add(0.0, 0.0, 8.0);
            }

            if (drop == null) {
               drop = yard == null ? pick.add(16.0, 0.0, 0.0) : yard.add(16.0, 0.0, 0.0);
            }

            this.logPickup = pick;
            this.logDrop = drop;
            Vec3 stand = standNearEntity(hage, pick, 2.2);
            float yaw = yawToward(stand, pick);
            p.getInventory().setItem(0, new ItemStack(Items.IRON_SWORD));
            p.getInventory().setItem(1, new ItemStack(Items.BREAD, 4));
            p.getInventory().setItem(2, new ItemStack(Items.APPLE, 4));
            p.getInventory().setItem(4, new ItemStack(Items.WOODEN_SHOVEL));
            p.getInventory().setSelectedSlot(0);
            p.getFoodData().setFoodLevel(20);
            p.getFoodData().setSaturation(20.0F);
            CloverMana.fill(p);
            p.teleportTo(hage, stand.x, stand.y, stand.z, Set.of(), yaw, 10.0F, true);
            return null;
         });
      });
      HageQa.putAwayReveal(script, "magna_stage");
      script.waitFor(
         "yard_ready_without_log_mission",
         ANY,
         0.2F,
         25.0F,
         mc -> mc.gui.screen() == null
            && mc.level != null
            && mc.level.dimension() == HageWorld.LEVEL
            && HageQa.missingChunks(mc, mc.player.chunkPosition().x(), mc.player.chunkPosition().z(), 2) == 0
            && mc.levelRenderer.hasRenderedAllSections()
            && !BattleMode.on()
            && findStandingLog(mc) != null
      );
      script.action(
         "verify_nine_battle_slot_mappings",
         GAME,
         0.1F,
         (mc, s) -> {
            List<KeyMapping> all = Arrays.asList(mc.options.keyMappings);
            boolean distinct = BattleMode.SLOTS.length == 9;
            StringBuilder detail = new StringBuilder();

            for (int i = 0; i < 9; i++) {
               KeyMapping slot = BattleMode.SLOTS[i];
               KeyMapping hotbar = mc.options.keyHotbarSlots[i];
               boolean ok = slot != hotbar
                  && all.contains(slot)
                  && slot.getCategory() == BlockCloverClient.KEYS
                  && slot.getName().equals("key.blockclover.battle_slot_" + (i + 1))
                  && slot.getDefaultKey().getValue() == 49 + i
                  && slot.getKey().getValue() == 49 + i
                  && !slot.getDisplayName().getString().equals(slot.getName());
               if (!ok) {
                  distinct = false;
                  detail.append("slot")
                     .append(i + 1)
                     .append("=(")
                     .append(slot.getName())
                     .append(",inOpts=")
                     .append(all.contains(slot))
                     .append(",key=")
                     .append(slot.getKey().getName())
                     .append(",label=")
                     .append(slot.getDisplayName().getString())
                     .append(") ");
               }
            }

            HageQa.result(
               s,
               "battle_slots_registered_distinct_defaults",
               distinct,
               distinct ? "9 distinct Block Clover Battle slot 1-9 mappings registered (defaults 1-9)" : detail.toString()
            );
         }
      );
      long[] tickBeforeOutside = new long[]{Long.MIN_VALUE};
      script.action("record_outside_battle_tick", GAME, 0.0F, (mc, s) -> tickBeforeOutside[0] = BattleMode.lastPressedTick());

      for (int idx : new int[]{0, 3, 6, 8, 2}) {
         script.action("outside_hotbar_tap_" + (idx + 1), GAME, 0.1F, (mc, s) -> ClientAudit.Script.tapKey(mc, mc.options.keyHotbarSlots[idx]));
         script.waitFor(
            "outside_hotbar_selected_" + (idx + 1),
            GAME,
            0.0F,
            3.0F,
            mc -> mc.player.getInventory().getSelectedSlot() == idx
               && !BattleMode.on()
               && BattleMode.lastPressedTick() == tickBeforeOutside[0]
               && ClientCasts.active(mc.player.getId(), mc.level.getGameTime()) == null
         );
      }

      script.action("enter_battle_defaults", GAME, 0.1F, (mc, s) -> {
         if (!BattleMode.on()) {
            ClientAudit.Script.tapKey(mc, BattleMode.KEY);
         }
      });
      script.waitFor(
         "battle_defaults_open",
         GAME,
         0.0F,
         6.0F,
         mc -> BattleMode.on()
            && BattleMode.bookDrawn(mc.player)
            && CloverPlayerGrimoire.is(mc.player, "magna")
            && BattleMode.bar() != null
            && BattleMode.bar().open() >= 6
      );
      long[] prevSlotTick = new long[]{Long.MIN_VALUE};

      for (int idx = 8; idx >= 0; idx--) {
         int slotIdx = idx;
         script.action("default_battle_slot_tap_" + (slotIdx + 1), GAME, 0.12F, (mc, s) -> {
            prevSlotTick[0] = BattleMode.lastPressedTick();
            HageQa.onServer(mc, p -> {
               CloverMana.fill(p);
               return null;
            });
            ClientAudit.Script.tapKey(mc, BattleMode.slotKey(slotIdx));
         });
         script.waitFor(
            "default_battle_slot_handled_" + (slotIdx + 1),
            GAME,
            0.0F,
            4.0F,
            mc -> BattleMode.lastPressedSlot() == slotIdx && BattleMode.lastPressedTick() > prevSlotTick[0] && mc.player.getInventory().getSelectedSlot() == 2
         );
      }

      script.action(
         "confirm_all_nine_defaults_no_hotbar_change",
         GAME,
         0.1F,
         (mc, s) -> {
            int hand = mc.player.getInventory().getSelectedSlot();
            HageQa.result(
               s,
               "all_nine_battle_slots_no_double_action",
               hand == 2 && BattleMode.on(),
               "vanilla hotbar stayed at slot " + hand + " across all 9 overlapping 1-9 battle presses"
            );
         }
      );
      script.waitFor(
         "wait_default_cast_clear",
         GAME,
         0.1F,
         12.0F,
         mc -> ClientCasts.active(mc.player.getId(), mc.level.getGameTime()) == null
            && CloverMagnaKit.cooldownLeft(mc.player, "magna_exploding_fireball", 0.0F) == 0.0F
      );
      script.action(
         "rebind_custom_keys_and_persist",
         GAME,
         0.1F,
         (mc, s) -> {
            BattleMode.SLOTS[0].setKeyModifierAndCode(KeyModifier.NONE, Type.KEYSYM.getOrCreate(86));
            BattleMode.SLOTS[1].setKeyModifierAndCode(KeyModifier.NONE, Type.KEYSYM.getOrCreate(295));
            BattleMode.SLOTS[2].setKeyModifierAndCode(KeyModifier.NONE, Type.MOUSE.getOrCreate(3));
            mc.options.keyHotbarSlots[0].setKeyModifierAndCode(KeyModifier.NONE, Type.KEYSYM.getOrCreate(49));
            mc.options.keyHotbarSlots[1].setKeyModifierAndCode(KeyModifier.NONE, Type.KEYSYM.getOrCreate(88));
            KeyMapping.resetMapping();
            mc.options.save();
            Path optionsFile = mc.gameDirectory.toPath().resolve("options.txt");
            String savedText = "";

            try {
               savedText = Files.readString(optionsFile);
            } catch (Exception var6) {
               HageQa.result(s, "custom_keys_saved_to_options", false, "failed reading options.txt: " + var6);
               return;
            }

            boolean written = savedText.contains("key_key.blockclover.battle_slot_1:key.keyboard.v")
               && savedText.contains("key_key.blockclover.battle_slot_2:key.keyboard.f6")
               && savedText.contains("key_key.blockclover.battle_slot_3:key.mouse.4");
            HageQa.result(
               s,
               "custom_keys_saved_to_options",
               written,
               written ? "options.txt persisted V, F6, and Mouse 4 battle slot binds" : "missing expected battle_slot entries in options.txt"
            );
            BattleMode.SLOTS[0].setToDefault();
            BattleMode.SLOTS[1].setToDefault();
            BattleMode.SLOTS[2].setToDefault();
            mc.options.keyHotbarSlots[1].setToDefault();
            mc.options.load();
            KeyMapping.resetMapping();
            boolean reloaded = BattleMode.SLOTS[0].getKey().getValue() == 86
               && BattleMode.SLOTS[1].getKey().getValue() == 295
               && BattleMode.SLOTS[2].getKey().getType() == Type.MOUSE
               && BattleMode.SLOTS[2].getKey().getValue() == 3
               && mc.options.keyHotbarSlots[0].getKey().getValue() == 49
               && mc.options.keyHotbarSlots[1].getKey().getValue() == 88;
            HageQa.result(
               s,
               "custom_keys_persist_across_restart_reload",
               reloaded,
               "reloaded battle=[1:"
                  + BattleMode.slotKeyName(0)
                  + ",2:"
                  + BattleMode.slotKeyName(1)
                  + ",3:"
                  + BattleMode.slotKeyName(2)
                  + "] hotbar=[1:"
                  + BattleMode.keyName(mc.options.keyHotbarSlots[0])
                  + ",2:"
                  + BattleMode.keyName(mc.options.keyHotbarSlots[1])
                  + "]"
            );
         }
      );
      script.action("reopen_battle_for_custom_hints", GAME, 0.1F, (mc, s) -> {
         if (BattleMode.on()) {
            ClientAudit.Script.tapKey(mc, BattleMode.KEY);
         }
      });
      script.waitFor(
         "battle_closed_check_base_bar",
         GAME,
         0.0F,
         6.0F,
         mc -> !BattleMode.on()
            && BaseBar.shown()
            && BaseBar.bar() != null
            && "1".equals(BaseBar.bar().keys().get(0))
            && "X".equals(BaseBar.bar().keys().get(1))
      );
      script.action("enter_battle_custom_hints", GAME, 0.1F, (mc, s) -> {
         mc.player.getInventory().setSelectedSlot(4);
         HageQa.onServer(mc, p -> {
            p.getInventory().setSelectedSlot(4);
            CloverMana.fill(p);
            return null;
         });
         ClientAudit.Script.tapKey(mc, BattleMode.KEY);
      });
      script.waitFor(
         "battle_custom_hints_visible",
         GAME,
         0.0F,
         6.0F,
         mc -> {
            MoveBarPaint.Bar bar = BattleMode.bar();
            return BattleMode.on() && bar != null && bar.open() >= 6 && bar.slots().size() >= 9
               ? "V".equals(bar.slots().get(0).key())
                  && "F6".equals(bar.slots().get(1).key())
                  && "M4".equals(bar.slots().get(2).key())
                  && "4".equals(bar.slots().get(3).key())
                  && bar.tag() != null
                  && "Press V to cast".equals(bar.tag().text())
               : false;
         }
      );
      script.capture("battle_slots_custom_keys", GAME, 0.1F);
      long[] tickBeforeVanilla1 = new long[]{Long.MIN_VALUE};
      script.action("press_vanilla_1_in_battle_must_not_cast", GAME, 0.1F, (mc, s) -> {
         tickBeforeVanilla1[0] = BattleMode.lastPressedTick();
         ClientAudit.Script.tapKey(mc, 49);
      });
      script.action(
         "check_vanilla_1_did_not_cast",
         GAME,
         0.25F,
         (mc, s) -> {
            CastStartPayload active = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
            boolean ok = active == null && BattleMode.lastPressedTick() == tickBeforeVanilla1[0] && mc.player.getInventory().getSelectedSlot() == 4;
            HageQa.result(
               s,
               "vanilla_key_1_does_not_cast_rebound_slot_1",
               ok,
               "activeCast="
                  + (active == null ? "none" : active.moveId())
                  + " lastTickChanged="
                  + (BattleMode.lastPressedTick() != tickBeforeVanilla1[0])
                  + " hand="
                  + mc.player.getInventory().getSelectedSlot()
            );
         }
      );
      double[] manaBeforeCustomCast = new double[]{0.0};
      script.action("cast_page_1_from_custom_V", GAME, 0.1F, (mc, s) -> {
         manaBeforeCustomCast[0] = CloverMana.current(mc.player);
         ClientAudit.Script.tapKey(mc, 86);
      });
      script.waitFor(
         "custom_V_casts_real_unlocked_page",
         GAME,
         0.0F,
         6.0F,
         mc -> {
            CastStartPayload active = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
            return active != null
               && "magna_exploding_fireball".equals(active.moveId())
               && BattleMode.lastPressedSlot() == 0
               && CloverMana.current(mc.player) < manaBeforeCustomCast[0]
               && mc.player.getInventory().getSelectedSlot() == 4;
         }
      );
      script.waitFor(
         "wait_before_custom_F6_cast",
         GAME,
         0.1F,
         12.0F,
         mc -> ClientCasts.active(mc.player.getId(), mc.level.getGameTime()) == null
            && !mc.player.getCooldowns().isOnCooldown(CloverPlayerGrimoire.stack(mc.player))
            && CloverMagnaKit.cooldownLeft(mc.player, "magna_exploding_buckshot", 0.0F) == 0.0F
      );
      script.action("cast_page_2_from_custom_F6", GAME, 0.1F, (mc, s) -> {
         HageQa.onServer(mc, p -> {
            CloverMana.fill(p);
            return null;
         });
         ClientAudit.Script.tapKey(mc, 295);
      });
      script.waitFor(
         "custom_F6_casts_page_2",
         GAME,
         0.0F,
         6.0F,
         mc -> {
            CastStartPayload active = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
            return active != null
               && "magna_exploding_buckshot".equals(active.moveId())
               && BattleMode.lastPressedSlot() == 1
               && mc.player.getInventory().getSelectedSlot() == 4;
         }
      );
      script.waitFor("wait_F6_cast_done", GAME, 0.1F, 10.0F, mc -> ClientCasts.active(mc.player.getId(), mc.level.getGameTime()) == null);
      script.action("leave_battle_test_custom_outside", GAME, 0.1F, (mc, s) -> {
         if (BattleMode.on()) {
            ClientAudit.Script.tapKey(mc, BattleMode.KEY);
         }
      });
      script.waitFor("outside_battle_custom_ready", GAME, 0.0F, 5.0F, mc -> !BattleMode.on());
      script.action("tap_V_outside_battle", GAME, 0.1F, (mc, s) -> ClientAudit.Script.tapKey(mc, 86));
      script.action("check_V_outside_battle_silent", GAME, 0.2F, (mc, s) -> {
         boolean ok = ClientCasts.active(mc.player.getId(), mc.level.getGameTime()) == null && mc.player.getInventory().getSelectedSlot() == 4;
         HageQa.result(s, "custom_battle_key_silent_outside_battle", ok, "hand=" + mc.player.getInventory().getSelectedSlot());
      });
      script.action("tap_vanilla_1_outside", GAME, 0.1F, (mc, s) -> ClientAudit.Script.tapKey(mc, 49));
      script.waitFor("vanilla_1_selects_slot_0", GAME, 0.0F, 3.0F, mc -> mc.player.getInventory().getSelectedSlot() == 0);
      script.action("tap_vanilla_X_outside", GAME, 0.1F, (mc, s) -> ClientAudit.Script.tapKey(mc, 88));
      script.waitFor("vanilla_X_selects_slot_1", GAME, 0.0F, 3.0F, mc -> mc.player.getInventory().getSelectedSlot() == 1);
      script.action("restore_keybinds_after_part_a", GAME, 0.1F, (mc, s) -> this.restoreKeybinds(mc));
      script.action("stage_unauthorized_log_pickup", GAME, 0.2F, (mc, s) -> HageQa.onServer(mc, p -> {
         ServerLevel hage = HageQa.hage(p);
         Vec3 stand = standNearEntity(hage, this.logPickup, 1.9);
         float yaw = yawToward(stand, this.logPickup);
         p.teleportTo(hage, stand.x, stand.y, stand.z, Set.of(), yaw, 18.0F, true);
         p.getInventory().setSelectedSlot(0);
         HageQa.result(s, "log_carry_inactive_before_unauthorized_test", !Drills.wanted(p).contains("log_carry"), "wanted=" + Drills.wanted(p));
         return null;
      }));
      script.waitFor("aim_log_unauthorized", GAME, 0.0F, 12.0F, mc -> {
         DrillProp log = findStandingLog(mc);
         if (log == null) {
            return false;
         } else {
            this.logId = log.getId();
            steerCrosshair(mc, log.getBoundingBox().getCenter());
            return mc.hitResult instanceof EntityHitResult hit && hit.getEntity().getId() == this.logId;
         }
      });
      script.action("try_unauthorized_log_use_and_attack", GAME, 0.1F, (mc, s) -> {
         KeyMapping.click(mc.options.keyUse.getKey());
         KeyMapping.click(mc.options.keyAttack.getKey());
      });
      script.action("verify_unauthorized_pickup_refused", GAME, 0.5F, (mc, s) -> {
         boolean ok = HageQa.onServer(mc, p -> !Drills.carrying(p) && !Drills.qaHasCarryModifier(p) && Drills.qaCarriedLogCount(p) == 0);
         boolean clientOk = !Drills.carrying(mc.player) && !ClientLogCarry.promptShown();
         HageQa.result(s, "unauthorized_log_pickup_refused", ok && clientOk, "serverClean=" + ok + " clientClean=" + clientOk);
      });
      script.action("activate_log_carry_mission", GAME, 0.1F, (mc, s) -> HageQa.onServer(mc, p -> {
         for (int i = 0; i < 12 && !Drills.wanted(p).contains("log_carry"); i++) {
            QuestQa.step(p, "prelude/m4");
         }

         QuestState st = QuestService.state(p);
         if (st != null) {
            st.drillHits.remove("log_carry");
         }

         HageQa.result(s, "log_carry_mission_active", Drills.wanted(p).contains("log_carry"), "wanted=" + Drills.wanted(p));
         return null;
      }));
      script.waitFor("aim_log_legitimate", GAME, 0.0F, 12.0F, mc -> {
         DrillProp log = findStandingLog(mc);
         if (log == null) {
            return false;
         } else {
            this.logId = log.getId();
            steerCrosshair(mc, log.getBoundingBox().getCenter());
            return mc.hitResult instanceof EntityHitResult hit && hit.getEntity().getId() == this.logId;
         }
      });
      script.action("legitimate_log_pickup_use", GAME, 0.1F, (mc, s) -> KeyMapping.click(mc.options.keyUse.getKey()));
      script.waitFor(
         "legitimate_log_carried_and_prompt_shown",
         GAME,
         0.0F,
         6.0F,
         mc -> Drills.carrying(mc.player)
            && ClientLogCarry.promptShown()
            && "Q".equals(ClientLogCarry.promptKey())
            && "Drop log".equals(ClientLogCarry.promptLabel())
            && serverCheck(mc, p -> Drills.carrying(p) && Drills.qaHasCarryModifier(p) && Drills.qaCarriedLogCount(p) == 1)
      );
      script.capture("log_carry_drop_prompt", GAME, 0.15F);
      script.action("enter_battle_with_carried_log", GAME, 0.1F, (mc, s) -> {
         HageQa.onServer(mc, p -> {
            p.getInventory().setItem(0, new ItemStack(Items.IRON_SWORD));
            p.getInventory().setSelectedSlot(0);
            return null;
         });
         if (!BattleMode.on()) {
            ClientAudit.Script.tapKey(mc, BattleMode.KEY);
         }
      });
      script.waitFor(
         "battle_mode_drop_prompt_visible",
         GAME,
         0.0F,
         6.0F,
         mc -> BattleMode.on() && BattleMode.bar() != null && BattleMode.bar().open() >= 6 && ClientLogCarry.promptShown() && Drills.carrying(mc.player)
      );
      script.capture("log_carry_drop_prompt_battle", GAME, 0.15F);
      script.action("drop_log_with_Q_in_battle_mode", GAME, 0.1F, (mc, s) -> ClientAudit.Script.tapKey(mc, mc.options.keyDrop));
      script.waitFor(
         "log_dropped_in_battle_mode",
         GAME,
         0.0F,
         6.0F,
         mc -> !Drills.carrying(mc.player)
            && !ClientLogCarry.promptShown()
            && serverCheck(mc, p -> !Drills.carrying(p) && !Drills.qaHasCarryModifier(p) && Drills.qaCarriedLogCount(p) == 0)
      );
      script.action(
         "verify_drop_preserves_item_no_credit_no_duplicate",
         GAME,
         0.2F,
         (mc, s) -> {
            int progress = logCarryHits(mc);
            int groundLogs = groundLogCount(mc);
            boolean keptSword = mc.player.getInventory().getItem(0).is(Items.IRON_SWORD);
            HageQa.result(
               s,
               "drop_log_no_credit_no_duplicate_keeps_held_item",
               progress == 0 && groundLogs == 1 && keptSword,
               "progress=" + progress + " groundLogs=" + groundLogs + " keptSword=" + keptSword
            );
         }
      );
      script.action("leave_battle_and_sprint_after_drop", GAME, 0.1F, (mc, s) -> {
         if (BattleMode.on()) {
            ClientAudit.Script.tapKey(mc, BattleMode.KEY);
         }

         this.sprintOrigin = mc.player.position();
         mc.options.keyUp.setDown(true);
         mc.options.keySprint.setDown(true);
      });
      script.waitFor("sprint_restored_after_drop", GAME, 0.0F, 6.0F, mc -> serverCheck(mc, p -> p.isSprinting() && !Drills.carrying(p)));
      script.action("stop_sprint_after_drop", GAME, 0.05F, (mc, s) -> {
         mc.options.keyUp.setDown(false);
         mc.options.keySprint.setDown(false);
      });
      script.action("reposition_for_repickup", GAME, 0.15F, (mc, s) -> HageQa.onServer(mc, p -> {
         ServerLevel hage = HageQa.hage(p);
         Vec3 stand = standNearEntity(hage, this.logPickup, 1.9);
         p.teleportTo(hage, stand.x, stand.y, stand.z, Set.of(), yawToward(stand, this.logPickup), 18.0F, true);
         return null;
      }));
      script.waitFor("aim_log_for_repickup", GAME, 0.0F, 12.0F, mc -> {
         DrillProp log = findStandingLog(mc);
         if (log == null) {
            return false;
         } else {
            this.logId = log.getId();
            steerCrosshair(mc, log.getBoundingBox().getCenter());
            return mc.hitResult instanceof EntityHitResult hit && hit.getEntity().getId() == this.logId;
         }
      });
      script.action("repickup_log_use", GAME, 0.1F, (mc, s) -> KeyMapping.click(mc.options.keyUse.getKey()));
      script.waitFor("repickup_succeeded", GAME, 0.0F, 6.0F, mc -> Drills.carrying(mc.player) && serverCheck(mc, Drills::carrying));
      script.action("deliver_repicked_log_to_rack", GAME, 0.15F, (mc, s) -> HageQa.onServer(mc, p -> {
         ServerLevel hage = HageQa.hage(p);
         p.teleportTo(hage, this.logDrop.x, this.logDrop.y, this.logDrop.z, Set.of(), p.getYRot(), p.getXRot(), true);
         return null;
      }));
      script.waitFor(
         "mission_delivery_awards_progress", GAME, 0.0F, 6.0F, mc -> !Drills.carrying(mc.player) && logCarryHits(mc) >= 1 && groundLogCount(mc) == 1
      );
      int[] hitsBeforeStray = new int[]{0};
      script.action("stage_stray_entity_outside_quest", GAME, 0.2F, (mc, s) -> HageQa.onServer(mc, p -> {
         for (int i = 0; i < 6 && Drills.wanted(p).contains("log_carry"); i++) {
            QuestQa.step(p, "prelude/m4");
         }

         ServerLevel hage = HageQa.hage(p);
         Vec3 stand = standNearEntity(hage, this.logPickup, 2.5);
         p.teleportTo(hage, stand.x, stand.y, stand.z, Set.of(), yawToward(stand, this.logPickup), 5.0F, true);
         hitsBeforeStray[0] = logCarryHitsServer(p);
         Drills.qaStageStrayCarriedLog(p, true);
         HageQa.result(s, "quest_inactive_for_stray_recovery", !Drills.wanted(p).contains("log_carry"), "wanted=" + Drills.wanted(p));
         return null;
      }));
      script.waitFor(
         "stray_entity_adopted_and_prompt_shown",
         GAME,
         0.0F,
         6.0F,
         mc -> Drills.carrying(mc.player)
            && ClientLogCarry.promptShown()
            && serverCheck(mc, p -> Drills.carrying(p) && Drills.qaHasCarryModifier(p) && Drills.qaCarriedLogCount(p) == 1)
      );
      script.capture("stray_log_recovery_prompt", GAME, 0.15F);
      script.action("drop_stray_entity_with_Q", GAME, 0.1F, (mc, s) -> ClientAudit.Script.tapKey(mc, mc.options.keyDrop));
      script.waitFor(
         "stray_entity_recovered",
         GAME,
         0.0F,
         6.0F,
         mc -> !Drills.carrying(mc.player)
            && !ClientLogCarry.promptShown()
            && serverCheck(mc, p -> !Drills.carrying(p) && !Drills.qaHasCarryModifier(p) && Drills.qaCarriedLogCount(p) == 0)
            && groundLogCount(mc) == 1
            && logCarryHits(mc) == hitsBeforeStray[0]
      );
      script.action("stage_saved_old_carry_state_outside_quest", GAME, 0.15F, (mc, s) -> HageQa.onServer(mc, p -> {
         Drills.qaStageStrayCarriedLog(p, false);
         return null;
      }));
      script.waitFor(
         "saved_carry_reattached_and_prompt_shown",
         GAME,
         0.0F,
         6.0F,
         mc -> Drills.carrying(mc.player)
            && ClientLogCarry.promptShown()
            && serverCheck(mc, p -> Drills.carrying(p) && Drills.qaHasCarryModifier(p) && Drills.qaCarriedLogCount(p) == 1)
      );
      script.action("drop_saved_carry_with_Q", GAME, 0.1F, (mc, s) -> ClientAudit.Script.tapKey(mc, mc.options.keyDrop));
      script.waitFor(
         "saved_carry_recovered_cleanly",
         GAME,
         0.0F,
         6.0F,
         mc -> !Drills.carrying(mc.player)
            && !ClientLogCarry.promptShown()
            && serverCheck(mc, p -> !Drills.carrying(p) && !Drills.qaHasCarryModifier(p) && Drills.qaCarriedLogCount(p) == 0)
            && groundLogCount(mc) == 1
      );
      script.action("sprint_after_stray_recovery", GAME, 0.1F, (mc, s) -> {
         mc.options.keyUp.setDown(true);
         mc.options.keySprint.setDown(true);
      });
      script.waitFor("sprint_unlocked_after_stray_recovery", GAME, 0.0F, 6.0F, mc -> serverCheck(mc, p -> p.isSprinting() && !Drills.qaHasCarryModifier(p)));
      script.action("clean_up", GAME, 0.1F, (mc, s) -> {
         mc.options.keyUp.setDown(false);
         mc.options.keySprint.setDown(false);
         mc.options.toggleSprint().set(this.savedToggleSprint);
         this.restoreKeybinds(mc);
         if (BattleMode.on()) {
            ClientAudit.Script.tapKey(mc, BattleMode.KEY);
         }
      });
      script.done(GAME, 0.3F);
   }

   private void restoreKeybinds(Minecraft mc) {
      for (int i = 0; i < 9; i++) {
         if (this.savedBattleKeys[i] != null) {
            BattleMode.SLOTS[i].setKeyModifierAndCode(this.savedBattleMods[i], this.savedBattleKeys[i]);
         }

         if (this.savedHotbarKeys[i] != null) {
            mc.options.keyHotbarSlots[i].setKeyModifierAndCode(this.savedHotbarMods[i], this.savedHotbarKeys[i]);
         }
      }

      KeyMapping.resetMapping();
      mc.options.save();
   }

   private static boolean serverCheck(Minecraft mc, Predicate<ServerPlayer> check) {
      try {
         return Boolean.TRUE.equals(HageQa.onServer(mc, check::test));
      } catch (Exception var3) {
         return false;
      }
   }

   private static int logCarryHits(Minecraft mc) {
      try {
         Integer n = HageQa.onServer(mc, BattleSlotsAndLogDropScenario::logCarryHitsServer);
         return n == null ? 0 : n;
      } catch (Exception var2) {
         return -1;
      }
   }

   private static int logCarryHitsServer(ServerPlayer p) {
      QuestState st = QuestService.state(p);
      return st == null ? 0 : st.drillHits.getOrDefault("log_carry", Map.of()).values().stream().mapToInt(Integer::intValue).sum();
   }

   private static int groundLogCount(Minecraft mc) {
      try {
         Integer n = HageQa.onServer(
            mc,
            p -> p.level()
               .getEntitiesOfClass(
                  DrillProp.class, p.getBoundingBox().inflate(32.0), prop -> prop.kind() == DrillProp.Kind.LOG && !prop.isRemoved() && prop.carrier() == null
               )
               .size()
         );
         return n == null ? -1 : n;
      } catch (Exception var2) {
         return -1;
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

   private static String fmt(Vec3 v) {
      return String.format(Locale.ROOT, "(%.2f, %.2f, %.2f)", v.x, v.y, v.z);
   }
}
