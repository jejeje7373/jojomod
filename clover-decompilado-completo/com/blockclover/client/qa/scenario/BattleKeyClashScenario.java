package com.blockclover.client.qa.scenario;

import com.blockclover.client.BattleKeyClash;
import com.blockclover.client.BattleKeyClashRules;
import com.blockclover.client.farming.ClientFarming;
import com.blockclover.client.farming.FarmScreen;
import com.blockclover.client.magic.ClientMarsDefense;
import com.blockclover.client.magic.ClientModes;
import com.blockclover.client.party.PartyInviteCard;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestHud;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.client.ui.customize.CustomizeScreen;
import com.blockclover.client.worldevent.FieldDispatchHud;
import com.mojang.blaze3d.platform.InputConstants.Key;
import com.mojang.blaze3d.platform.InputConstants.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyModifier;
import org.jspecify.annotations.Nullable;

public final class BattleKeyClashScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final String XAERO_NEW_WAYPOINT = "gui.xaero_new_waypoint";
   private static final String XAERO_SETTINGS = "gui.xaero_minimap_settings";
   private static final String XAERO_WAYPOINTS = "gui.xaero_waypoints_key";
   private static final String XAERO_ENLARGE = "gui.xaero_enlarge_map";
   private static final String IRIS_RELOAD = "iris.keybind.reload";
   private final String phase = System.getProperty("blockclover.qa.battleKeyPhase", "fresh");
   private int waitTicks;

   @Override
   public String description() {
      return "Protected key clash auto-free verification (" + this.phase + ")";
   }

   @Override
   public long timeoutSeconds() {
      return 180L;
   }

   @Override
   public void build(ClientAudit.Script script) {
      script.waitFor("battle_clash_checked", ANY, 0.0F, 30.0F, mc -> BattleKeyClash.checked());
      script.waitFor("in_game_ready", ANY, 0.0F, 60.0F, mc -> {
         if (mc.gui.screen() instanceof CustomizeScreen) {
            mc.gui.setScreen(null);
         }

         return mc.player != null && mc.level != null && mc.gui.screen() == null && mc.player.tickCount >= 5;
      });
      script.action(
         "verify_bindings_and_files",
         GAME,
         0.0F,
         (mc, audit) -> {
            HageQa.onServer(mc, p -> p.setGameMode(GameType.SURVIVAL));
            KeyMapping xaeroNew = findKey(mc, "gui.xaero_new_waypoint");
            KeyMapping xaeroSettings = findKey(mc, "gui.xaero_minimap_settings");
            KeyMapping xaeroWaypoints = findKey(mc, "gui.xaero_waypoints_key");
            KeyMapping xaeroEnlarge = findKey(mc, "gui.xaero_enlarge_map");
            if (xaeroNew != null && xaeroSettings != null && xaeroWaypoints != null && xaeroEnlarge != null) {
               Key b = Type.KEYSYM.getOrCreate(66);
               Key z = Type.KEYSYM.getOrCreate(90);
               audit.log(
                  "phase="
                     + this.phase
                     + " battle="
                     + BattleMode.KEY.saveString()
                     + " xaeroB="
                     + xaeroNew.saveString()
                     + " xaeroY="
                     + xaeroSettings.saveString()
                     + " xaeroU="
                     + xaeroWaypoints.saveString()
                     + " xaeroZ="
                     + xaeroEnlarge.saveString()
                     + " debugHitboxes="
                     + mc.options.keyDebugShowHitboxes.saveString()
                     + " freedThisLaunch="
                     + BattleKeyClash.freedThisLaunch()
                     + " lastNotice="
                     + BattleKeyClash.lastNotice()
               );
               assertKey(audit, BattleMode.KEY, 66, "battle_mode");
               assertKey(audit, PartyInviteCard.ACCEPT, 89, "party_accept");
               assertKey(audit, FieldDispatchHud.JOIN, 85, "worldevent_join");
               assertKey(audit, ClientFarming.BASKET, 90, "farm_basket");
               assertKey(audit, QuestHud.JOURNAL, 74, "quest_journal");
               assertKey(audit, ClientModes.SPIRIT_DIVE, 71, "spirit_dive");
               assertKey(audit, ClientFarming.QUICK, 82, "farm_quick");
               assertKey(audit, ClientMarsDefense.DODGE, 342, "mars_dodge");
               assertKey(audit, mc.options.keyQuickActions, 71, "key.quickActions");
               assertKey(audit, mc.options.keyDebugShowChunkBorders, 71, "key.debug.showChunkBorders");
               assertKey(audit, mc.options.keyDebugShowHitboxes, 66, "key.debug.showHitboxes");
               Set<KeyMapping> vanilla = BattleKeyClash.vanillaMappings(mc.options);

               for (KeyMapping mapping : mc.options.keyMappings) {
                  if (mapping != null && vanilla.contains(mapping) && BattleKeyClash.freedThisLaunch().contains(mapping.getName())) {
                     audit.fail("Vanilla mapping was freed: " + mapping.getName());
                  }
               }

               List<String> leftovers = leftoverClashes(mc, vanilla);
               audit.log("vanillaMappings=" + vanilla.size() + " leftoverClashes=" + leftovers);
               if (!"rebind".equals(this.phase) && !leftovers.isEmpty()) {
                  audit.fail("Other mods still share a protected key: " + leftovers);
               }

               KeyMapping irisReload = findKey(mc, "iris.keybind.reload");
               if (irisReload != null) {
                  assertKey(audit, irisReload, 82, "iris.keybind.reload");
               }

               KeyMapping irisToggle = findKey(mc, "iris.keybind.toggleShaders");
               if (irisToggle != null) {
                  assertKey(audit, irisToggle, 75, "iris.keybind.toggleShaders");
               }

               Path optsPath = mc.gameDirectory.toPath().resolve("options.txt");
               Path cfgPath = mc.gameDirectory.toPath().resolve("config").resolve("blockclover-client.toml");
               String optsText = Files.exists(optsPath) ? Files.readString(optsPath) : "";
               String cfgText = Files.exists(cfgPath) ? Files.readString(cfgPath) : "";
               String s0$ = this.phase;
               switch (s0$) {
                  case "fresh":
                     for (KeyMapping k : List.of(xaeroNew, xaeroSettings, xaeroWaypoints, xaeroEnlarge)) {
                        if (!k.isUnbound()) {
                           audit.fail("Expected " + k.getName() + " unbound on fresh launch, got " + k.saveString());
                        }

                        if (!optsText.contains("key_" + k.getName() + ":key.keyboard.unknown")) {
                           audit.fail("options.txt missing unbound " + k.getName());
                        }

                        if (!cfgText.contains(k.getName())) {
                           audit.fail("blockclover-client.toml missing freedClashingKeys entry " + k.getName());
                        }
                     }

                     List<String> expectedFreed = List.of(
                        "gui.xaero_new_waypoint", "gui.xaero_minimap_settings", "gui.xaero_waypoints_key", "gui.xaero_enlarge_map"
                     );
                     if (!BattleKeyClash.freedThisLaunch().equals(expectedFreed)) {
                        audit.fail("Expected freedThisLaunch=" + expectedFreed + ", got " + BattleKeyClash.freedThisLaunch());
                     }

                     String expectedNotice = "B, Y, U, and Z freed for Clover Kingdom: Rebirth. Unbound in Xaero's Minimap: New Waypoint, Minimap Settings, Open Waypoint Screen, and Enlarge Minimap. Rebind in Controls.";
                     if (!expectedNotice.equals(BattleKeyClash.lastNotice())) {
                        audit.fail("Unexpected fresh notice text: " + BattleKeyClash.lastNotice());
                     }
                     break;
                  case "existing":
                     for (KeyMapping k : List.of(xaeroNew, xaeroSettings, xaeroWaypoints, xaeroEnlarge)) {
                        if (!k.isUnbound()) {
                           audit.fail("Expected " + k.getName() + " unbound after existing launch, got " + k.saveString());
                        }
                     }

                     if (!BattleKeyClash.freedThisLaunch().isEmpty() || BattleKeyClash.lastNotice() != null) {
                        audit.fail("Existing launch should free nothing; freed=" + BattleKeyClash.freedThisLaunch() + " notice=" + BattleKeyClash.lastNotice());
                     }

                     assertKey(audit, findKey(mc, "key.blockclover.swap_shoulder"), 73, "swap_shoulder");
                     KeyMapping irisSelect = findKey(mc, "iris.keybind.shaderPackSelection");
                     if (irisSelect != null) {
                        assertKey(audit, irisSelect, 73, "iris.keybind.shaderPackSelection");
                     }
                     break;
                  case "second":
                     for (KeyMapping kx : List.of(xaeroNew, xaeroSettings, xaeroWaypoints, xaeroEnlarge)) {
                        if (!kx.isUnbound()) {
                           audit.fail("Expected " + kx.getName() + " to stay unbound on second launch, got " + kx.saveString());
                        }
                     }

                     if (!BattleKeyClash.freedThisLaunch().isEmpty() || BattleKeyClash.lastNotice() != null) {
                        audit.fail("Second launch should change nothing; freed=" + BattleKeyClash.freedThisLaunch() + " notice=" + BattleKeyClash.lastNotice());
                     }
                     break;
                  case "rebind":
                     if (!xaeroNew.getKey().equals(b) || !xaeroEnlarge.getKey().equals(z)) {
                        audit.fail(
                           "Expected player's manual rebinds on B/Z to stay; xaeroNew=" + xaeroNew.saveString() + " xaeroEnlarge=" + xaeroEnlarge.saveString()
                        );
                     }

                     if (!xaeroSettings.isUnbound() || !xaeroWaypoints.isUnbound()) {
                        audit.fail("Non-rebound Y/U keys changed unexpectedly");
                     }

                     if (!BattleKeyClash.freedThisLaunch().isEmpty() || BattleKeyClash.lastNotice() != null) {
                        audit.fail("Rebind launch should change nothing; freed=" + BattleKeyClash.freedThisLaunch() + " notice=" + BattleKeyClash.lastNotice());
                     }
                     break;
                  default:
                     audit.fail("Unknown battleKeyPhase: " + this.phase);
               }
            } else {
               audit.fail("Expected all four Xaero's Minimap keys to be registered in this test");
            }
         }
      );
      script.waitFor("survival_active", GAME, 0.0F, 10.0F, mc -> mc.gameMode != null && mc.gameMode.canHurtPlayer());
      if ("fresh".equals(this.phase)) {
         script.waitFor("quiet_notice_visible", GAME, 0.0F, 12.0F, mc -> BattleKeyClash.noticePosted() && QuestHud.hasLiveToastKind("controls"));
         script.waitFor("quiet_notice_settled", GAME, 0.0F, 3.0F, mc -> ++this.waitTicks >= 8);
         script.capture("battle_key_" + this.phase + "_notice", GAME, 0.0F);
      } else if ("existing".equals(this.phase)) {
         script.waitFor("existing_no_notice_wait", GAME, 0.0F, 3.0F, mc -> ++this.waitTicks >= 20);
         script.check("existing_no_notice_posted", GAME, 0.0F, mc -> !BattleKeyClash.noticePosted() && !QuestHud.hasLiveToastKind("controls"));
      }

      if (!"rebind".equals(this.phase)) {
         script.action("press_b_first_time", GAME, 0.0F, (mc, audit) -> {
            if (BattleMode.on()) {
               audit.fail("Battle Mode was already on before pressing B");
            } else {
               ClientAudit.Script.tapKey(mc, 66);
            }
         });
         script.waitFor("battle_mode_opened_on_first_press", GAME, 0.0F, 5.0F, mc -> BattleMode.on());
         script.check("no_xaero_screen_opened", GAME, 0.0F, mc -> mc.gui.screen() == null && BattleMode.on());
         script.capture("battle_key_" + this.phase + "_opened", GAME, 0.2F);
         script.action("close_battle_and_press_z", GAME, 0.0F, (mc, audit) -> ClientAudit.Script.tapKey(mc, 66));
         script.waitFor("battle_mode_closed", GAME, 0.0F, 5.0F, mc -> !BattleMode.on());
         script.action("press_z_field_basket", GAME, 0.1F, (mc, audit) -> ClientAudit.Script.tapKey(mc, 90));
         script.waitFor("field_basket_opened_on_first_press", ANY, 0.0F, 5.0F, mc -> mc.gui.screen() instanceof FarmScreen);
         script.action("close_basket", ANY, 0.1F, (mc, audit) -> mc.gui.setScreen(null));
      } else {
         script.waitFor("rebind_no_notice_wait", GAME, 0.0F, 3.0F, mc -> ++this.waitTicks >= 20);
         script.check("rebind_no_notice_posted", GAME, 0.0F, mc -> !BattleKeyClash.noticePosted() && !QuestHud.hasLiveToastKind("controls"));
      }

      script.done(ANY, 0.1F);
   }

   private static List<String> leftoverClashes(Minecraft mc, Set<KeyMapping> vanilla) {
      List<String> out = new ArrayList<>();

      for (KeyMapping action : BattleKeyClash.protectedActions()) {
         for (KeyMapping other : mc.options.keyMappings) {
            if (other != null
               && other != action
               && !vanilla.contains(other)
               && !other.isUnbound()
               && !BattleKeyClashRules.F3_STYLE_MOD_KEYS.contains(other.getName())
               && !other.getName().contains(".blockclover.")
               && other.getKey().equals(action.getKey())
               && other.getKeyModifier() == KeyModifier.NONE
               && (KeyConflictContext.IN_GAME.conflicts(other.getKeyConflictContext()) || other.getKeyConflictContext().conflicts(KeyConflictContext.IN_GAME))) {
               out.add(other.getName() + "@" + action.getName());
            }
         }
      }

      return out;
   }

   @Nullable
   private static KeyMapping findKey(Minecraft mc, String name) {
      for (KeyMapping mapping : mc.options.keyMappings) {
         if (mapping != null && name.equals(mapping.getName())) {
            return mapping;
         }
      }

      return null;
   }

   private static void assertKey(ClientAudit.Script audit, @Nullable KeyMapping mapping, int expectedGlfw, String label) {
      if (mapping == null) {
         audit.fail("Expected key mapping missing: " + label);
      } else {
         Key expected = Type.KEYSYM.getOrCreate(expectedGlfw);
         if (!mapping.getKey().equals(expected)) {
            audit.fail("Key " + label + " changed unexpectedly to " + mapping.saveString());
         }
      }
   }
}
