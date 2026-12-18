package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.aim.CloverAimMath;
import com.blockclover.appearance.CloverAppearance;
import com.blockclover.appearance.CloverAppearances;
import com.blockclover.client.appearance.ClientAppearances;
import com.blockclover.client.camera.CloverShoulderCamera;
import com.blockclover.client.camera.CloverTaskCamera;
import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.combat.ClientDodgePose;
import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.ClientLuckEffects;
import com.blockclover.client.magic.CloverEffectClock;
import com.blockclover.client.magic.anim.CloverModeBones;
import com.blockclover.client.magic.vfx.CloverLuckWorldVisuals;
import com.blockclover.client.magic.vfx.CloverMoveVfxRenderer;
import com.blockclover.client.magic.vfx.CloverVfxHalo;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.combat.CloverLuckCombat;
import com.blockclover.combat.CloverLuckStatus;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
import com.google.gson.GsonBuilder;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.ServerTickRateManager;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;

public final class LuckGlovesAuditScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final int SITE = 1520;
   private static final Identifier QA_SCALE_MOD = BlockClover.id("qa_gloves_scale");
   private static final List<String> OUTFITS = List.of(
      "commoner",
      "asta_black_bulls",
      "luck_black_bulls",
      "torn_shawl",
      "old_woman",
      "seihi",
      "hage_field_blue",
      "hage_field_russet",
      "hage_field_sage",
      "hage_madder_tunic",
      "hage_ochre_jerkin",
      "hage_linen_apron",
      "hage_slate_shawl"
   );
   private static final List<String> ROBES = List.of(
      "black_bulls", "golden_dawn", "aqua_deer", "crimson_lion", "silver_eagles", "blue_rose", "green_mantis", "coral_peacock", "purple_orca"
   );
   private static boolean listening;
   private static LuckGlovesAuditScenario live;
   private final Map<String, Map<String, Object>> metrics = new LinkedHashMap<>();
   private ArmorStand observer;
   private double viewAngle = Double.NaN;
   private double viewDist = 1.95;
   private boolean fullMatrix = !"true".equalsIgnoreCase(System.getenv("CLOVER_QA_GLOVES_SHORT")) && !Boolean.getBoolean("blockclover.qa.glovesShort");
   private CameraType savedCam;
   private int savedFov;
   private boolean savedHud;
   private CloverAppearance savedLook;
   private CloverPlayerGrimoire savedBooks;
   private Vec3 home;
   private ServerLevel homeLevel;
   private float homeYaw;
   private float homePitch;
   private GameType savedMode;
   private long stepGoal;

   @Override
   public String description() {
      return "Wave 2 Point 9: Thunder God's Gloves visibility across FP, TP, outfits, robes, races/scales, actions, dimension change, and Solas";
   }

   @Override
   public long timeoutSeconds() {
      return 420L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      if (!listening) {
         listening = true;
         NeoForge.EVENT_BUS.addListener(e -> {
            if (live != null) {
               live.frame();
            }
         });
      }

      live = this;
      HageQa.allPages(s);
      s.waitFor("load_world", ClientAudit.AnyScreen.class, 0.0F, 90.0F, mc -> mc.level != null && mc.player != null);
      s.action("respawn_if_dead", ClientAudit.AnyScreen.class, 0.2F, (mc, a) -> {
         if (mc.player.isDeadOrDying() || mc.gui.screen() instanceof DeathScreen) {
            mc.player.respawn();
         }
      });
      s.waitFor("enter_world", ClientAudit.AnyScreen.class, 0.2F, 20.0F, mc -> {
         if (mc.gui.screen() instanceof QuestMonthScreen month) {
            month.onClose();
         }

         return mc.level != null && mc.gui.screen() == null;
      });
      s.command("unfreeze", GAME, 0.0F, "tick unfreeze");
      s.command("noon", GAME, 0.0F, "time set noon");
      s.command("clear_weather", GAME, 0.0F, "weather clear");
      s.command("no_spawns", GAME, 0.0F, "gamerule spawn_mobs false");
      s.action("stage_luck_gloves", GAME, 0.2F, (mc, a) -> {
         this.savedCam = mc.options.getCameraType();
         this.savedFov = (Integer)mc.options.fov().get();
         this.savedHud = mc.gui.hud.isHidden();
         if (mc.gui.hud.isHidden()) {
            mc.gui.hud.toggle();
         }

         CloverClientConfig.previewFraming(CloverClientConfig.savedFraming());
         CloverTaskCamera.setQaAllowFirstPerson(true);
         CloverShoulderCamera.setQaDisableShoulder(true);
         mc.options.fov().set(70);
         Item item = (Item)BuiltInRegistries.ITEM.getValue(BlockClover.id("luck_grimoire"));
         HageQa.onServer(mc, p -> {
            this.home = p.position();
            this.homeLevel = p.level();
            this.homeYaw = p.getYRot();
            this.homePitch = p.getXRot();
            this.savedMode = p.gameMode();
            this.savedLook = CloverAppearances.stored(p);
            this.savedBooks = CloverPlayerGrimoire.of(p);
            p.setGameMode(GameType.CREATIVE);
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
            p.getInventory().clearContent();
            p.getInventory().setSelectedSlot(0);
            p.getInventory().setItem(0, new ItemStack(item));
            CloverPlayerGrimoire.bind(p, CloverGrimoires.book("luck"));
            CloverPages.refresh(p);
            CloverMana.fill(p);
            CloverStats.setRace(p, "human", "commoner");
            AttributeInstance scaleAttr = p.getAttribute(Attributes.SCALE);
            if (scaleAttr != null) {
               scaleAttr.removeModifier(QA_SCALE_MOD);
            }

            ServerLevel level = p.level().getServer().overworld();
            int y = level.getChunk(95, 95).getHeight(Types.MOTION_BLOCKING, 1520, 1520) + 1;
            p.teleportTo(level, 1520.5, y, 1520.5, Set.of(), 0.0F, 0.0F, true);
            CloverLuckCombat.resetForQa(p);
            CloverLuckCombat.qaPreEquip(p, "luck_thunder_god_gloves");
            return null;
         });
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
      });
      s.waitFor(
         "gloves_active",
         GAME,
         0.1F,
         15.0F,
         mc -> CloverLuckStatus.of(mc.player).gloves()
            && Math.abs(mc.player.getX() - 1520.5) < 2.0
            && mc.level.hasChunk(95, 95)
            && !ClientLuckEffects.activeEquipment(mc.player.getId(), mc.level.getGameTime()).isEmpty()
      );
      s.action("settle_pose", GAME, 1.0F, (mc, a) -> {
         mc.player.setYRot(0.0F);
         mc.player.setXRot(8.0F);
         mc.player.yBodyRot = 0.0F;
         mc.player.yHeadRot = 0.0F;
      });
      clearMobs(s, "clear");

      for (String o : this.fullMatrix ? OUTFITS : List.of("commoner", "asta_black_bulls", "luck_black_bulls", "torn_shawl", "old_woman", "seihi")) {
         this.setOutfit(s, o);
         this.captureCase(s, "outfit_" + o, true, true, true);
      }

      this.setOutfit(s, "commoner");

      for (String r : this.fullMatrix ? ROBES : List.of("black_bulls", "golden_dawn", "aqua_deer", "crimson_lion")) {
         this.setSquadRobe(s, r);
         this.captureCase(s, "robe_" + r, true, true, true);
      }

      this.setSquadRobe(s, "none");
      this.setOutfit(s, "commoner");
      this.setRaceAndScale(s, "dwarf", "dwarf", 1.0);
      this.captureCase(s, "race_dwarf_0p9", true, true, true);
      this.setRaceAndScale(s, "witch", "witch", 1.0);
      this.captureCase(s, "race_witch", false, true, false);
      this.setRaceAndScale(s, "devil", "devil", 1.0);
      this.captureCase(s, "race_devil", false, true, false);
      this.setRaceAndScale(s, "large_1p15", "human", 1.15);
      this.captureCase(s, "scale_1p15", true, true, true);
      this.setRaceAndScale(s, "human_reset", "human", 1.0);
      s.action("walk_start", GAME, 0.0F, (mc, a) -> {
         mc.player.setYRot(0.0F);
         mc.player.setXRot(8.0F);
         this.setCloseView(mc, 35.0, 2.2);
         mc.options.keyUp.setDown(true);
      });
      s.capture("action_walk_tp", GAME, 0.35F);
      s.action("walk_fp", GAME, 0.0F, (mc, a) -> this.setFirstPerson(mc));
      s.capture("action_walk_fp", GAME, 0.25F);
      s.action("walk_stop", GAME, 0.0F, (mc, a) -> {
         mc.options.keyUp.setDown(false);
         this.record(mc, "action_walk");
      });
      s.action("punch_stage", GAME, 0.1F, (mc, a) -> {
         if (!BattleMode.on()) {
            KeyMapping.click(BattleMode.KEY.getKey());
         }

         mc.player.setYRot(0.0F);
         mc.player.setXRot(8.0F);
         this.setCloseView(mc, 45.0, 2.2);
         HageQa.onServer(mc, p -> {
            CloverLuckCombat.qaClearBusy(p);
            CloverLuckCombat.melee(p, 0.0F, -1);
            return null;
         });
      });
      s.capture("action_punch_tp", GAME, 0.16F);
      s.action("punch_fp", GAME, 0.25F, (mc, a) -> {
         this.setFirstPerson(mc);
         HageQa.onServer(mc, p -> {
            CloverLuckCombat.qaClearBusy(p);
            CloverLuckCombat.melee(p, 0.0F, -1);
            return null;
         });
      });
      s.capture("action_punch_fp", GAME, 0.16F);
      s.action("punch_record", GAME, 0.0F, (mc, a) -> this.record(mc, "action_punch"));
      s.action("cast_orb_tp", GAME, 0.3F, (mc, a) -> {
         this.setCloseView(mc, 35.0, 2.4);
         HageQa.onServer(mc, p -> {
            CloverMana.fill(p);
            CloverLuckCombat.qaClearBusy(p);
            CloverLuckCombat.cast(p, "luck_thunderclap_crumbling_orb");
            return null;
         });
      });
      s.capture("action_cast_orb_tp", GAME, 0.25F);
      s.action("cast_orb_fp", GAME, 1.5F, (mc, a) -> {
         this.setFirstPerson(mc);
         HageQa.onServer(mc, p -> {
            CloverMana.fill(p);
            CloverLuckCombat.qaClearBusy(p);
            p.getCooldowns().removeCooldown(BlockClover.id("luck_thunderclap_crumbling_orb"));
            CloverLuckCombat.cast(p, "luck_thunderclap_crumbling_orb");
            return null;
         });
      });
      s.capture("action_cast_orb_fp", GAME, 0.25F);
      s.action("cast_record", GAME, 0.2F, (mc, a) -> this.record(mc, "action_cast_orb"));
      s.waitFor("orb_cast_done", GAME, 0.1F, 8.0F, mc -> ClientCasts.active(mc.player.getId(), mc.level.getGameTime()) == null);
      this.reachFrames(s);
      s.action("exit_battle_for_items", GAME, 0.1F, (mc, a) -> {
         if (BattleMode.on()) {
            KeyMapping.click(BattleMode.KEY.getKey());
         }
      });
      s.waitFor("battle_off_for_items", GAME, 0.35F, 10.0F, mc -> !BattleMode.on());
      s.action("hold_sword_main", GAME, 0.45F, (mc, a) -> {
         HageQa.onServer(mc, p -> {
            p.getInventory().setItem(1, new ItemStack(Items.IRON_SWORD));
            p.getInventory().setSelectedSlot(1);
            return null;
         });
         mc.player.getInventory().setSelectedSlot(1);
         if (mc.getConnection() != null) {
            mc.getConnection().send(new ServerboundSetCarriedItemPacket(1));
         }

         this.setFirstPerson(mc);
      });
      s.capture("action_hold_sword_fp", GAME, 0.1F);
      s.action("hold_sword_record", GAME, 0.0F, (mc, a) -> this.record(mc, "action_hold_sword_fp"));
      s.action("hold_shield_offhand", GAME, 0.45F, (mc, a) -> {
         HageQa.onServer(mc, p -> {
            p.getInventory().setSelectedSlot(0);
            p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.SHIELD));
            return null;
         });
         mc.player.getInventory().setSelectedSlot(0);
         if (mc.getConnection() != null) {
            mc.getConnection().send(new ServerboundSetCarriedItemPacket(0));
         }

         this.setFirstPerson(mc);
      });
      s.capture("action_hold_offhand_fp", GAME, 0.1F);
      s.action("hold_offhand_record", GAME, 0.0F, (mc, a) -> {
         this.record(mc, "action_hold_offhand_fp");
         HageQa.onServer(mc, p -> {
            p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            return null;
         });
      });
      s.action("dim_to_hage", GAME, 0.2F, (mc, a) -> HageQa.onServer(mc, p -> {
         ServerLevel hage = HageQa.hage(p);
         int y = hage.getChunk(0, 0).getHeight(Types.MOTION_BLOCKING, 8, 8) + 1;
         p.teleportTo(hage, 8.5, Math.max(80, y), 8.5, Set.of(), 0.0F, 0.0F, true);
         return null;
      }));
      s.waitFor("in_hage_dim", GAME, 0.2F, 20.0F, mc -> mc.level != null && mc.level.dimension().identifier().getPath().equals("hage"));
      s.action("dim_hage_cleared_record", GAME, 0.3F, (mc, a) -> this.record(mc, "after_dim_cleared"));
      s.action("dim_hage_reequip", GAME, 0.1F, (mc, a) -> {
         HageQa.onServer(mc, p -> {
            CloverMana.fill(p);
            CloverLuckCombat.qaPreEquip(p, "luck_thunder_god_gloves");
            return null;
         });
         this.setCloseView(mc, 25.0, 2.0);
      });
      s.waitFor("dim_hage_gloves_on", GAME, 0.1F, 15.0F, mc -> CloverLuckStatus.of(mc.player).gloves());
      s.capture("after_dim_hage_tp", GAME, 0.35F);
      s.action("dim_hage_fp", GAME, 0.0F, (mc, a) -> {
         this.record(mc, "after_dim_hage_tp");
         this.setFirstPerson(mc);
      });
      s.capture("after_dim_hage_fp", GAME, 0.4F);
      s.action("dim_hage_fp_record", GAME, 0.0F, (mc, a) -> this.record(mc, "after_dim_hage"));
      s.action(
         "write_report_and_restore",
         GAME,
         0.1F,
         (mc, a) -> {
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("packInUse", CloverMoveVfxRenderer.packInUse());
            out.put("haloFrames", CloverVfxHalo.INSTANCE.frames());
            out.put("handStats", CloverMoveVfxRenderer.handStats());
            out.put("cases", this.metrics);
            Files.writeString(a.output().resolve("luck-gloves-audit.json"), new GsonBuilder().setPrettyPrinting().create().toJson(out));
            a.log(
               "LuckGlovesAudit complete: pack="
                  + CloverMoveVfxRenderer.packInUse()
                  + " cases="
                  + this.metrics.size()
                  + " handStats="
                  + CloverMoveVfxRenderer.handStats()
            );
            this.cleanupState(mc);
         }
      );
      s.command("spawns_back", GAME, 0.0F, "gamerule spawn_mobs true");
      s.done(GAME, 0.2F);
   }

   private void reachFrames(ClientAudit.Script s) {
      s.action("reach_stage", GAME, 0.0F, (mc, a) -> this.setFirstPerson(mc));
      clearMobs(s, "reach");
      s.command("reach_freeze", GAME, 0.1F, "tick freeze");
      pause(s, "reach_frozen", 0.3F);
      s.action("bob_walk", GAME, 0.0F, (mc, a) -> mc.options.keyUp.setDown(true));
      pause(s, "bob_a", 0.45F);
      s.capture("reach_walk_bob_a_fp", GAME, 0.0F);
      pause(s, "bob_b", 0.2F);
      s.capture("reach_walk_bob_b_fp", GAME, 0.0F);
      s.action("bob_stop", GAME, 0.0F, (mc, a) -> mc.options.keyUp.setDown(false));
      pause(s, "bob_stopped", 0.4F);
      int[][] gloves = new int[][]{{7, 9}, {8, 11}, {7, 10}, {3, 9}};
      int[][] both = new int[][]{{7, 9}, {4, 6}, {9, 11}, {11, 17}};
      this.strikes(s, "gloves", gloves, false);
      this.strikes(s, "gloves_walk", gloves, true);
      this.cast(s, "luck_thunder_god_gloves", "reach_equip_gloves", true, 25);
      this.cast(s, "luck_thunder_god_boots", "reach_equip_boots", false, 20, 27);
      this.strikes(s, "both", both, false);
      this.cast(s, "luck_lightning_blitz", "reach_blitz", false, 6, 12);
      this.cast(s, "luck_thunderclap_crumbling_orb", "reach_orb", false, 21, 28);
      this.cast(s, "luck_mana_sense_flicker", "reach_flicker", false, 5, 18);
      s.command("reach_unfreeze", GAME, 0.0F, "tick unfreeze");
      s.action("reach_restore", GAME, 0.1F, (mc, a) -> HageQa.onServer(mc, p -> {
         CloverLuckCombat.resetForQa(p);
         CloverMana.fill(p);
         CloverLuckCombat.qaPreEquip(p, "luck_thunder_god_gloves");
         return null;
      }));
      s.waitFor("reach_restored", GAME, 0.5F, 15.0F, mc -> CloverLuckStatus.of(mc.player).gloves() && !CloverLuckStatus.of(mc.player).boots());
   }

   private void strikes(ClientAudit.Script s, String form, int[][] steps, boolean walking) {
      if (walking) {
         s.action(form + "_walk", GAME, 0.0F, (mc, a) -> mc.options.keyUp.setDown(true));
      }

      for (int k = 0; k < steps.length; k++) {
         int hit = steps[k][0];
         int chain = steps[k][1];
         String tag = "reach_" + form + "_m1_" + (k + 1) + "_fp";
         s.action(tag + "_swing", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
            CloverLuckCombat.qaClearBusy(p);
            CloverLuckCombat.melee(p, p.getYRot(), -1);
            return null;
         }));
         this.stepTicks(s, tag, hit);
         s.capture(tag, GAME, 0.0F);
         s.action(tag + "_record", GAME, 0.0F, (mc, a) -> this.record(mc, tag));
         this.stepTicks(s, tag + "_chain", chain - hit);
      }

      if (walking) {
         s.action(form + "_walk_stop", GAME, 0.0F, (mc, a) -> mc.options.keyUp.setDown(false));
      }

      this.stepTicks(s, form + "_done", 24);
   }

   private void cast(ClientAudit.Script s, String id, String tag, boolean fresh, int... at) {
      s.action(tag + "_cast", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         if (fresh) {
            CloverLuckCombat.resetForQa(p);
         }

         CloverMana.fill(p);
         CloverLuckCombat.qaClearBusy(p);
         p.getCooldowns().removeCooldown(BlockClover.id(id));
         a.log(tag + " cast=" + CloverLuckCombat.cast(p, id));
         return null;
      }));
      int done = 0;

      for (int t : at) {
         this.stepTicks(s, tag + "_" + t, t - done);
         s.capture(tag + "_t" + t + "_fp", GAME, 0.0F);
         String row = tag + "_t" + t;
         s.action(row + "_record", GAME, 0.0F, (mc, a) -> this.record(mc, row));
         done = t;
      }

      this.stepTicks(s, tag + "_done", 70);
   }

   private void stepTicks(ClientAudit.Script s, String name, int ticks) {
      s.action(name + "_step", GAME, 0.0F, (mc, a) -> {
         this.stepGoal = mc.level.getGameTime() + ticks;
         HageQa.onServer(mc, p -> p.level().getServer().tickRateManager().stepGameIfPaused(ticks));
      });
      s.waitFor(name + "_stepped", GAME, 0.0F, 40.0F, mc -> {
         if (mc.level.getGameTime() >= this.stepGoal) {
            return true;
         } else {
            try {
               HageQa.onServer(mc, p -> {
                  ServerTickRateManager clock = p.level().getServer().tickRateManager();
                  int rest = (int)(this.stepGoal - p.level().getGameTime());
                  return rest > 0 && !clock.isSteppingForward() && clock.stepGameIfPaused(rest);
               });
               return false;
            } catch (Exception var3x) {
               throw new IllegalStateException(var3x);
            }
         }
      });
      pause(s, name + "_drawn", 0.25F);
   }

   private static void clearMobs(ClientAudit.Script s, String prefix) {
      for (String mob : List.of("slime", "cow", "pig", "sheep", "chicken", "horse", "donkey")) {
         s.command(prefix + "_" + mob, GAME, 0.0F, "execute at @p as @e[type=minecraft:" + mob + ",distance=..64] at @s run tp @s ~ -300 ~");
      }

      s.command(prefix + "_drops", GAME, 0.0F, "execute at @p run kill @e[type=minecraft:item,distance=..64]");
   }

   private static void pause(ClientAudit.Script s, String name, float seconds) {
      s.waitFor(name, GAME, seconds, 1.0F, mc -> true);
   }

   private void setOutfit(ClientAudit.Script s, String outfit) {
      s.command("outfit_" + outfit, GAME, 0.0F, "clover appearance outfit " + outfit + " @a");
      s.waitFor("outfit_ready_" + outfit, GAME, 0.05F, 15.0F, mc -> {
         CloverAppearance look = ClientAppearances.effective(mc.player.getUUID());
         return outfit.equals(look.outfit()) && CharacterRenderer.request(look);
      });
   }

   private void setSquadRobe(ClientAudit.Script s, String squad) {
      s.command("robe_" + squad, GAME, 0.0F, "clover squad set @p " + squad);
      String expected = "none".equals(squad) ? "none" : "squad_" + squad;
      s.waitFor("robe_ready_" + squad, GAME, 0.05F, 15.0F, mc -> {
         CloverAppearance look = ClientAppearances.effective(mc.player.getUUID());
         return expected.equals(look.squadRobe()) && CharacterRenderer.request(look);
      });
   }

   private void setRaceAndScale(ClientAudit.Script s, String tag, String race, double extraScale) {
      s.action("race_" + tag, GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         CloverStats.setRace(p, race, "commoner");
         AttributeInstance attr = p.getAttribute(Attributes.SCALE);
         if (attr != null) {
            attr.removeModifier(QA_SCALE_MOD);
            if (Math.abs(extraScale - 1.0) > 1.0E-4) {
               attr.addOrUpdateTransientModifier(new AttributeModifier(QA_SCALE_MOD, extraScale - 1.0, Operation.ADD_MULTIPLIED_TOTAL));
            }
         }

         return null;
      }));
      s.waitFor("race_ready_" + tag, GAME, 0.1F, 10.0F, mc -> race.equals(CloverStats.stats(mc.player).race()));
   }

   private void captureCase(ClientAudit.Script s, String tag, boolean fp, boolean front, boolean side) {
      if (front) {
         s.action(tag + "_tp_front_cam", GAME, 0.0F, (mc, a) -> {
            mc.player.setYRot(0.0F);
            mc.player.setXRot(8.0F);
            this.setCloseView(mc, 25.0, 1.95);
         });
         s.capture(tag + "_tp_front", GAME, 0.2F);
      }

      if (side) {
         s.action(tag + "_tp_side_cam", GAME, 0.0F, (mc, a) -> this.setCloseView(mc, 90.0, 2.0));
         s.capture(tag + "_tp_side", GAME, 0.2F);
      }

      if (fp) {
         s.action(tag + "_fp_cam", GAME, 0.0F, (mc, a) -> this.setFirstPerson(mc));
         s.capture(tag + "_fp", GAME, 0.35F);
      }

      s.action(tag + "_record", GAME, 0.0F, (mc, a) -> this.record(mc, tag));
   }

   private void setFirstPerson(Minecraft mc) {
      this.viewAngle = Double.NaN;
      mc.setCameraEntity(mc.player);
      if (mc.gui.hud.isHidden()) {
         mc.gui.hud.toggle();
      }

      mc.options.setCameraType(CameraType.FIRST_PERSON);
   }

   private void setCloseView(Minecraft mc, double angle, double dist) {
      this.viewAngle = angle;
      this.viewDist = dist;
      if (!mc.gui.hud.isHidden()) {
         mc.gui.hud.toggle();
      }

      mc.options.setCameraType(CameraType.FIRST_PERSON);
      this.placeObserver(mc);
      mc.setCameraEntity(this.observer);
   }

   private void placeObserver(Minecraft mc) {
      LocalPlayer p = mc.player;
      float part = CloverEffectClock.partial();
      double yaw = Math.toRadians(p.getYRot() + this.viewAngle);
      Vec3 feet = ClientDodgePose.renderFeet(p, part, p.getPosition(part));
      double scale = p.getScale();
      Vec3 chest = feet.add(0.0, 1.05 * scale, 0.0);
      Vec3 eye = chest.add(-Math.sin(yaw) * this.viewDist, 0.08, Math.cos(yaw) * this.viewDist);
      if (this.observer == null || this.observer.level() != mc.level) {
         this.observer = new ArmorStand(mc.level, eye.x, eye.y, eye.z);
      }

      float[] look = CloverAimMath.rotation(chest.subtract(eye));
      this.observer.snapTo(eye.x, eye.y - this.observer.getEyeHeight(), eye.z, look[0], look[1]);
      this.observer.setYHeadRot(look[0]);
   }

   private void frame() {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player != null && mc.level != null && !Double.isNaN(this.viewAngle) && mc.getCameraEntity() == this.observer) {
         this.placeObserver(mc);
      }
   }

   private void record(Minecraft mc, String tag) {
      LocalPlayer p = mc.player;
      double now = (double)mc.level.getGameTime() + mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
      CloverLuckStatus status = CloverLuckStatus.of(p);
      List<ClientLuckEffects.Run> runs = ClientLuckEffects.activeEquipment(p.getId(), now);
      Map<String, Object> row = new LinkedHashMap<>();
      row.put("statusGloves", status.gloves());
      row.put("activeRuns", runs.size());
      row.put("glovesDrawn", CloverLuckWorldVisuals.drawn("luck_thunder_god_gloves"));
      row.put("bonesPresent", CloverModeBones.get(p.getId()) != null);
      row.put("fpRightArm", CloverModeBones.firstPersonArmDrawn(HumanoidArm.RIGHT));
      row.put("fpLeftArm", CloverModeBones.firstPersonArmDrawn(HumanoidArm.LEFT));
      row.put("fpClawQuads", CloverMoveVfxRenderer.lastHandQuads("claws.png"));
      row.put("glovesCoverArms", ClientLuckEffects.glovesCoverArms(p.getId()));
      row.put("playerScale", Double.parseDouble(String.format(Locale.ROOT, "%.3f", p.getScale())));
      row.put("handStats", CloverMoveVfxRenderer.handStats());
      row.put("haloFrames", CloverVfxHalo.INSTANCE.frames());
      this.metrics.put(tag, row);
   }

   private void cleanupState(Minecraft mc) throws Exception {
      this.viewAngle = Double.NaN;
      live = null;
      mc.options.keyUp.setDown(false);
      mc.setCameraEntity(mc.player);
      CloverClientConfig.clearFramingPreview();
      CloverTaskCamera.setQaAllowFirstPerson(false);
      CloverShoulderCamera.setQaDisableShoulder(false);
      if (this.savedFov > 0) {
         mc.options.fov().set(this.savedFov);
      }

      if (mc.gui.hud.isHidden() != this.savedHud) {
         mc.gui.hud.toggle();
      }

      if (this.savedCam != null) {
         mc.options.setCameraType(this.savedCam);
      }

      HageQa.onServer(mc, p -> {
         AttributeInstance attr = p.getAttribute(Attributes.SCALE);
         if (attr != null) {
            attr.removeModifier(QA_SCALE_MOD);
         }

         CloverLuckCombat.resetForQa(p);
         if (this.savedLook != null) {
            CloverAppearances.set(p, this.savedLook);
         }

         if (this.savedBooks != null) {
            p.setData(CloverAttachments.BOUND_GRIMOIRES, this.savedBooks);
         }

         if (this.savedMode != null) {
            p.setGameMode(this.savedMode);
         }

         if (this.homeLevel != null && this.home != null) {
            p.teleportTo(this.homeLevel, this.home.x, this.home.y, this.home.z, Set.of(), this.homeYaw, this.homePitch, true);
         }

         return null;
      });
   }
}
