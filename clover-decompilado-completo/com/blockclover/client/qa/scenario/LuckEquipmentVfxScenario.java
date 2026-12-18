package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.aim.CloverAimMath;
import com.blockclover.client.magic.ClientLuckEffects;
import com.blockclover.client.magic.ClientModes;
import com.blockclover.client.magic.book.CloverBookAura;
import com.blockclover.client.magic.book.CloverBookAuraPose;
import com.blockclover.client.magic.vfx.CloverLuckWorldVisuals;
import com.blockclover.client.magic.vfx.CloverScreenFlash;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.combat.CloverLuckStatus;
import com.blockclover.magic.CloverGrimoireItem;
import com.blockclover.magic.CloverLuckKit;
import com.blockclover.network.CloverLuckEventPayload;
import com.blockclover.stats.CloverMana;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class LuckEquipmentVfxScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final int SITE = 1560;
   private int enemyId;
   private Vec3 origin;
   private Vec3 moveStart;
   private long pressed;
   private double previousHealth;
   private long bootsDrawnBefore;
   private long glovesDrawnBefore;
   private final List<ItemStack> savedSlots = new ArrayList<>();
   private CameraType oldView;
   private boolean oldBattle;
   private ResourceKey<Level> homeDimension;
   private Vec3 home;
   private float yaw;
   private float pitch;
   private float health;
   private int selected;
   private int food;
   private double mana;
   private GameType mode;
   private Difficulty oldDifficulty;
   private boolean oldSpawns;

   @Override
   public String description() {
      return "Luck Boots, Gloves, and Full Charge: zero screen flashes, persistent lightning book aura, retained local VFX across idle, movement, and attacks";
   }

   @Override
   public void build(ClientAudit.Script s) {
      HageQa.allPages(s);
      s.waitFor("load_saved_player", ClientAudit.AnyScreen.class, 0.0F, 90.0F, mc -> mc.level != null && mc.player != null);
      s.action("respawn_saved_player", ClientAudit.AnyScreen.class, 0.2F, (mc, a) -> {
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
      s.action("save_and_stage", GAME, 0.0F, (mc, a) -> {
         this.oldView = mc.options.getCameraType();
         this.oldBattle = BattleMode.on();
         HageQa.onServer(mc, p -> {
            this.homeDimension = p.level().dimension();
            this.home = p.position();
            this.yaw = p.getYRot();
            this.pitch = p.getXRot();
            this.mode = p.gameMode();
            MinecraftServer server = p.level().getServer();
            this.oldDifficulty = server.getWorldData().getDifficulty();
            server.setDifficulty(Difficulty.NORMAL, true);
            GameRules rules = server.overworld().getGameRules();
            this.oldSpawns = (Boolean)rules.get(GameRules.SPAWN_MOBS);
            rules.set(GameRules.SPAWN_MOBS, false, server);
            this.health = p.getHealth();
            this.food = p.getFoodData().getFoodLevel();
            this.mana = CloverMana.current(p);
            Inventory inv = p.getInventory();
            this.selected = inv.getSelectedSlot();

            for (int i = 0; i < inv.getContainerSize(); i++) {
               this.savedSlots.add(inv.getItem(i).copy());
            }

            return null;
         });
      });
      s.command("tp_arena", GAME, 0.0F, "execute in minecraft:overworld run tp @a 1560.5 -60 1560.5");
      s.command("unfreeze", GAME, 0.0F, "tick unfreeze");
      s.command("noon", GAME, 0.0F, "time set noon");
      s.command("clear_old", GAME, 0.0F, "kill @e[tag=clover_qa_luck_vfx]");
      s.action("equip_luck", GAME, 0.3F, (mc, a) -> {
         CloverGrimoireItem item = (CloverGrimoireItem)BuiltInRegistries.ITEM.getValue(BlockClover.id("luck_grimoire"));
         this.origin = HageQa.onServer(mc, p -> {
            p.setGameMode(GameType.SURVIVAL);
            p.getInventory().clearContent();
            p.getInventory().setSelectedSlot(0);
            p.getInventory().setItem(0, new ItemStack(item));
            p.setHealth(p.getMaxHealth());
            p.getFoodData().setFoodLevel(20);
            CloverMana.fill(p);
            ServerLevel level = p.level();
            int y = level.getChunk(97, 97).getHeight(Types.MOTION_BLOCKING, 1560, 1560) + 1;
            p.teleportTo(level, 1560.5, y, 1560.5, Set.of(), 0.0F, 0.0F, true);

            for (Mob nearby : level.getEntitiesOfClass(Mob.class, new AABB(p.position(), p.position()).inflate(45.0), mob -> mob instanceof Enemy)) {
               nearby.setNoAi(true);
               if (nearby.distanceToSqr(p) < 576.0) {
                  nearby.snapTo(1592.5, y, 1586.5, 0.0F, 0.0F);
               }
            }

            Husk mob = (Husk)EntityTypes.HUSK.create(level, EntitySpawnReason.COMMAND);
            mob.setNoAi(true);
            mob.setPersistenceRequired();
            mob.addTag("clover_qa_luck_vfx");
            mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(400.0);
            mob.getAttribute(Attributes.ARMOR).setBaseValue(0.0);
            mob.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1.0);
            mob.setHealth(400.0F);
            mob.snapTo(p.getX(), y, p.getZ() + 18.0, 180.0F, 0.0F);
            level.addFreshEntity(mob);
            this.enemyId = mob.getId();
            return p.position();
         });
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
      });
      HageQa.drawBook(s, "luck_book", "luck");
      LuckEquipmentVfxScenario.Probe bootsProbe = new LuckEquipmentVfxScenario.Probe();
      s.action("cast_boots", GAME, 0.0F, (mc, a) -> {
         bootsProbe.reset();
         this.bootsDrawnBefore = CloverLuckWorldVisuals.drawn("luck_thunder_god_boots");
         this.pressed = mc.level.getGameTime();
         HageQa.castPage(mc, "luck_thunder_god_boots");
      });
      s.waitFor(
         "boots_active_past_onset",
         GAME,
         0.0F,
         10.0F,
         mc -> {
            bootsProbe.sample(mc);
            CloverLuckEventPayload ev = ClientLuckEffects.latest(mc.player.getId(), "luck_thunder_god_boots");
            return ev != null
               && ev.start() >= this.pressed - 5L
               && status(mc).boots()
               && mc.level.getGameTime() - ev.start() >= 14L
               && CloverLuckWorldVisuals.drawn("luck_thunder_god_boots") > this.bootsDrawnBefore;
         }
      );
      s.action("boots_reset_held_probe", GAME, 0.0F, (mc, a) -> {
         HageQa.result(a, "boots_onset_no_flash", bootsProbe.maxFlash == 0.0, bootsProbe.summary());
         bootsProbe.reset();
         this.bootsDrawnBefore = CloverLuckWorldVisuals.drawn("luck_thunder_god_boots");
      });
      long[] holdStart = new long[]{0L};
      s.action("boots_mark_idle_start", GAME, 0.0F, (mc, a) -> holdStart[0] = mc.level.getGameTime());
      s.waitFor("boots_prolonged_idle_110_ticks", GAME, 0.0F, 12.0F, mc -> {
         bootsProbe.sample(mc);
         return mc.level.getGameTime() - holdStart[0] >= 110L;
      });
      s.capture("boots_held_idle_aura", GAME, 0.0F);
      s.action("boots_idle_report", GAME, 0.0F, (mc, a) -> {
         long vfxDelta = CloverLuckWorldVisuals.drawn("luck_thunder_god_boots") - this.bootsDrawnBefore;
         HageQa.result(a, "boots_idle_zero_flash", bootsProbe.maxFlash == 0.0, bootsProbe.summary());
         HageQa.result(a, "boots_idle_persistent_aura", bootsProbe.ticks > 80 && bootsProbe.auraTicks == bootsProbe.ticks, bootsProbe.summary());
         HageQa.result(a, "boots_idle_local_vfx", vfxDelta > 50L, "vfxDelta=" + vfxDelta);
         bootsProbe.reset();
         this.bootsDrawnBefore = CloverLuckWorldVisuals.drawn("luck_thunder_god_boots");
         this.moveStart = mc.player.position();
         holdStart[0] = mc.level.getGameTime();
         mc.options.keyUp.setDown(true);
         mc.options.keySprint.setDown(true);
      });
      s.waitFor("boots_movement_40_ticks", GAME, 0.0F, 8.0F, mc -> {
         bootsProbe.sample(mc);
         return mc.level.getGameTime() - holdStart[0] >= 40L;
      });
      s.action(
         "boots_stop_move_and_check",
         GAME,
         0.0F,
         (mc, a) -> {
            mc.options.keyUp.setDown(false);
            mc.options.keySprint.setDown(false);
            double dist = mc.player.position().subtract(this.moveStart).horizontalDistance();
            long vfxDelta = CloverLuckWorldVisuals.drawn("luck_thunder_god_boots") - this.bootsDrawnBefore;
            HageQa.result(
               a,
               "boots_move_zero_flash_and_aura",
               bootsProbe.maxFlash == 0.0 && bootsProbe.auraTicks == bootsProbe.ticks && dist >= 6.0 && vfxDelta > 20L,
               String.format(Locale.ROOT, "dist=%.2f vfx=%d %s", dist, vfxDelta, bootsProbe.summary())
            );
         }
      );
      s.action("boots_attack_stage", GAME, 0.0F, (mc, a) -> {
         bootsProbe.reset();
         HageQa.onServer(mc, p -> {
            CloverMana.fill(p);
            p.teleportTo(p.level(), this.origin.x, this.origin.y, this.origin.z, Set.of(), 0.0F, 0.0F, true);
            p.setDeltaMovement(Vec3.ZERO);
            Mob foe = (Mob)p.level().getEntity(this.enemyId);
            foe.snapTo(this.origin.x, this.origin.y, this.origin.z + 1.8, 180.0F, 0.0F);
            this.previousHealth = foe.getHealth();
            return null;
         });
      });
      this.aimAtEnemy(s, "boots_atk");
      s.action("boots_attack_clicks", GAME, 0.0F, (mc, a) -> {
         holdStart[0] = mc.level.getGameTime();
         KeyMapping.click(mc.options.keyAttack.getKey());
      });
      s.waitFor("boots_attack_sample", GAME, 0.0F, 6.0F, mc -> {
         bootsProbe.sample(mc);
         long dt = mc.level.getGameTime() - holdStart[0];
         if (dt == 8L || dt == 17L) {
            KeyMapping.click(mc.options.keyAttack.getKey());
         }

         return dt >= 35L && this.enemy(mc).getHealth() < this.previousHealth;
      });
      s.action("boots_attack_report_and_dismiss", GAME, 0.0F, (mc, a) -> {
         HageQa.result(a, "boots_attack_zero_flash_and_aura", bootsProbe.maxFlash == 0.0 && bootsProbe.auraTicks == bootsProbe.ticks, bootsProbe.summary());
         HageQa.castPage(mc, "luck_thunder_god_boots");
      });
      s.waitFor("boots_dismissed_and_aura_cleared", GAME, 0.0F, 8.0F, mc -> {
         if (CloverScreenFlash.weight() > 0.0) {
            bootsProbe.maxFlash = Math.max(bootsProbe.maxFlash, CloverScreenFlash.weight());
         }

         return !status(mc).boots() && CloverBookAura.lastDrawn(mc.player.getId()) == null;
      });
      s.action(
         "boots_dismiss_report",
         GAME,
         0.0F,
         (mc, a) -> HageQa.result(
            a, "boots_dismiss_clean", bootsProbe.maxFlash == 0.0 && CloverBookAura.lastDrawn(mc.player.getId()) == null, "maxFlash=" + bootsProbe.maxFlash
         )
      );
      LuckEquipmentVfxScenario.Probe glovesProbe = new LuckEquipmentVfxScenario.Probe();
      s.action("cast_gloves", GAME, 0.0F, (mc, a) -> {
         glovesProbe.reset();
         this.glovesDrawnBefore = CloverLuckWorldVisuals.drawn("luck_thunder_god_gloves");
         this.pressed = mc.level.getGameTime();
         HageQa.onServer(mc, p -> {
            CloverMana.fill(p);
            return null;
         });
         HageQa.castPage(mc, "luck_thunder_god_gloves");
      });
      s.waitFor(
         "gloves_active_past_onset",
         GAME,
         0.0F,
         10.0F,
         mc -> {
            glovesProbe.sample(mc);
            CloverLuckEventPayload ev = ClientLuckEffects.latest(mc.player.getId(), "luck_thunder_god_gloves");
            return ev != null
               && ev.start() >= this.pressed - 5L
               && status(mc).gloves()
               && mc.level.getGameTime() - ev.start() >= 14L
               && CloverLuckWorldVisuals.drawn("luck_thunder_god_gloves") > this.glovesDrawnBefore;
         }
      );
      s.action("gloves_mark_idle_start", GAME, 0.0F, (mc, a) -> {
         HageQa.result(a, "gloves_onset_no_flash", glovesProbe.maxFlash == 0.0, glovesProbe.summary());
         glovesProbe.reset();
         this.glovesDrawnBefore = CloverLuckWorldVisuals.drawn("luck_thunder_god_gloves");
         holdStart[0] = mc.level.getGameTime();
      });
      s.waitFor("gloves_prolonged_idle_110_ticks", GAME, 0.0F, 12.0F, mc -> {
         glovesProbe.sample(mc);
         return mc.level.getGameTime() - holdStart[0] >= 110L;
      });
      s.capture("gloves_held_idle_aura", GAME, 0.0F);
      s.action("gloves_idle_report_and_attack", GAME, 0.0F, (mc, a) -> {
         long vfxDelta = CloverLuckWorldVisuals.drawn("luck_thunder_god_gloves") - this.glovesDrawnBefore;
         HageQa.result(a, "gloves_idle_zero_flash", glovesProbe.maxFlash == 0.0, glovesProbe.summary());
         HageQa.result(a, "gloves_idle_persistent_aura", glovesProbe.ticks > 80 && glovesProbe.auraTicks == glovesProbe.ticks, glovesProbe.summary());
         HageQa.result(a, "gloves_idle_local_vfx", vfxDelta > 50L, "vfxDelta=" + vfxDelta);
         glovesProbe.reset();
         this.previousHealth = this.enemy(mc).getHealth();
         holdStart[0] = mc.level.getGameTime();
         KeyMapping.click(mc.options.keyAttack.getKey());
      });
      s.waitFor("gloves_attack_sample", GAME, 0.0F, 6.0F, mc -> {
         glovesProbe.sample(mc);
         long dt = mc.level.getGameTime() - holdStart[0];
         if (dt == 10L || dt == 21L) {
            KeyMapping.click(mc.options.keyAttack.getKey());
         }

         return dt >= 36L && this.enemy(mc).getHealth() < this.previousHealth;
      });
      s.action(
         "gloves_attack_report",
         GAME,
         0.0F,
         (mc, a) -> HageQa.result(
            a, "gloves_attack_zero_flash_and_aura", glovesProbe.maxFlash == 0.0 && glovesProbe.auraTicks == glovesProbe.ticks, glovesProbe.summary()
         )
      );
      LuckEquipmentVfxScenario.Probe bothProbe = new LuckEquipmentVfxScenario.Probe();
      s.waitFor("boots_ready_for_full_charge", GAME, 0.0F, 10.0F, mc -> CloverLuckKit.cooldownLeft(mc.player, "luck_thunder_god_boots", 0.0F) <= 0.0F);
      s.action("press_g_full_charge", GAME, 0.0F, (mc, a) -> {
         bothProbe.reset();
         this.bootsDrawnBefore = CloverLuckWorldVisuals.drawn("luck_thunder_god_boots");
         this.glovesDrawnBefore = CloverLuckWorldVisuals.drawn("luck_thunder_god_gloves");
         HageQa.onServer(mc, p -> {
            CloverMana.fill(p);
            p.teleportTo(p.level(), this.origin.x, this.origin.y, this.origin.z, Set.of(), 0.0F, 0.0F, true);
            p.setDeltaMovement(Vec3.ZERO);
            Mob foe = (Mob)p.level().getEntity(this.enemyId);
            foe.snapTo(this.origin.x, this.origin.y, this.origin.z + 10.0, 180.0F, 0.0F);
            return null;
         });
         KeyMapping.click(ClientModes.SPIRIT_DIVE.getKey());
      });
      s.waitFor(
         "full_charge_active",
         GAME,
         0.0F,
         8.0F,
         mc -> {
            bothProbe.sample(mc);
            return status(mc).fullCharge()
               && CloverLuckWorldVisuals.drawn("luck_thunder_god_boots") > this.bootsDrawnBefore
               && CloverLuckWorldVisuals.drawn("luck_thunder_god_gloves") > this.glovesDrawnBefore;
         }
      );
      s.action("full_charge_mark_idle", GAME, 0.0F, (mc, a) -> {
         HageQa.result(a, "full_charge_onset_no_flash", bothProbe.maxFlash == 0.0, bothProbe.summary());
         bothProbe.reset();
         this.bootsDrawnBefore = CloverLuckWorldVisuals.drawn("luck_thunder_god_boots");
         this.glovesDrawnBefore = CloverLuckWorldVisuals.drawn("luck_thunder_god_gloves");
         holdStart[0] = mc.level.getGameTime();
      });
      s.waitFor("full_charge_prolonged_idle_115_ticks", GAME, 0.0F, 12.0F, mc -> {
         bothProbe.sample(mc);
         return mc.level.getGameTime() - holdStart[0] >= 115L;
      });
      s.capture("full_charge_held_idle_aura", GAME, 0.0F);
      s.action("full_charge_side_view", GAME, 0.0F, (mc, a) -> {
         Vec3 center = mc.player.position().add(0.0, 1.0, 0.0);
         this.observe(mc, center, center.add(2.7, 0.5, 1.5));
      });
      s.capture("full_charge_held_side_vfx", GAME, 0.1F);
      s.action("full_charge_return_cam_and_report", GAME, 0.0F, (mc, a) -> {
         mc.setCameraEntity(mc.player);
         long bDelta = CloverLuckWorldVisuals.drawn("luck_thunder_god_boots") - this.bootsDrawnBefore;
         long gDelta = CloverLuckWorldVisuals.drawn("luck_thunder_god_gloves") - this.glovesDrawnBefore;
         HageQa.result(a, "full_charge_idle_zero_flash", bothProbe.maxFlash == 0.0, bothProbe.summary());
         HageQa.result(a, "full_charge_idle_persistent_aura", bothProbe.ticks > 85 && bothProbe.auraTicks == bothProbe.ticks, bothProbe.summary());
         HageQa.result(a, "full_charge_both_local_vfx", bDelta > 40L && gDelta > 40L, "boots=" + bDelta + " gloves=" + gDelta);
         bothProbe.reset();
         HageQa.onServer(mc, p -> {
            CloverMana.fill(p);
            p.teleportTo(p.level(), this.origin.x, this.origin.y, this.origin.z, Set.of(), 0.0F, 0.0F, true);
            p.setDeltaMovement(Vec3.ZERO);
            Mob foe = (Mob)p.level().getEntity(this.enemyId);
            foe.snapTo(this.origin.x, this.origin.y, this.origin.z + 1.8, 180.0F, 0.0F);
            this.previousHealth = foe.getHealth();
            return null;
         });
      });
      this.aimAtEnemy(s, "full_charge_atk");
      s.action("full_charge_attack_clicks", GAME, 0.0F, (mc, a) -> {
         bothProbe.reset();
         holdStart[0] = mc.level.getGameTime();
         KeyMapping.click(mc.options.keyAttack.getKey());
      });
      s.waitFor("full_charge_attack_sample", GAME, 0.0F, 6.0F, mc -> {
         bothProbe.sample(mc);
         long dt = mc.level.getGameTime() - holdStart[0];
         if (dt == 10L || dt == 18L) {
            KeyMapping.click(mc.options.keyAttack.getKey());
         }

         return dt >= 34L && this.enemy(mc).getHealth() < this.previousHealth;
      });
      s.action("partial_dismiss_boots_keep_gloves", GAME, 0.0F, (mc, a) -> {
         HageQa.result(a, "full_charge_attack_zero_flash_and_aura", bothProbe.maxFlash == 0.0 && bothProbe.auraTicks == bothProbe.ticks, bothProbe.summary());
         bothProbe.reset();
         HageQa.castPage(mc, "luck_thunder_god_boots");
         holdStart[0] = mc.level.getGameTime();
      });
      s.waitFor("partial_dismiss_aura_stays_visible", GAME, 0.0F, 8.0F, mc -> {
         bothProbe.sample(mc);
         return !status(mc).boots() && status(mc).gloves() && mc.level.getGameTime() - holdStart[0] >= 45L;
      });
      s.action("dismiss_remaining_gloves", GAME, 0.0F, (mc, a) -> {
         HageQa.result(a, "partial_dismiss_keeps_aura", bothProbe.maxFlash == 0.0 && bothProbe.auraTicks == bothProbe.ticks, bothProbe.summary());
         HageQa.castPage(mc, "luck_thunder_god_gloves");
      });
      s.waitFor(
         "full_dismiss_clears_aura", GAME, 0.0F, 8.0F, mc -> !status(mc).boots() && !status(mc).gloves() && CloverBookAura.lastDrawn(mc.player.getId()) == null
      );
      s.action(
         "final_clear_report",
         GAME,
         0.0F,
         (mc, a) -> HageQa.result(
            a,
            "full_dismiss_clears_aura",
            CloverBookAura.lastDrawn(mc.player.getId()) == null && CloverScreenFlash.weight() == 0.0,
            "aura=null flash=" + CloverScreenFlash.weight()
         )
      );
      s.action("restore", GAME, 0.0F, (mc, a) -> {
         mc.options.keyUp.setDown(false);
         mc.options.keySprint.setDown(false);
         mc.setCameraEntity(mc.player);
         if (BattleMode.on() != this.oldBattle) {
            KeyMapping.click(BattleMode.KEY.getKey());
         }

         mc.options.setCameraType(this.oldView);
         HageQa.onServer(mc, p -> {
            if (p.level().getEntity(this.enemyId) instanceof Mob m) {
               m.discard();
            }

            for (int i = 0; i < this.savedSlots.size(); i++) {
               p.getInventory().setItem(i, this.savedSlots.get(i));
            }

            p.getInventory().setSelectedSlot(this.selected);
            MinecraftServer server = p.level().getServer();
            server.overworld().getGameRules().set(GameRules.SPAWN_MOBS, this.oldSpawns, server);
            server.setDifficulty(this.oldDifficulty, true);
            p.setGameMode(this.mode);
            p.setHealth(this.health);
            p.getFoodData().setFoodLevel(this.food);
            CloverMana.set(p, this.mana);
            return p.teleportTo(server.getLevel(this.homeDimension), this.home.x, this.home.y, this.home.z, Set.of(), this.yaw, this.pitch, true);
         });
      });
      s.done(ClientAudit.AnyScreen.class, 0.1F);
   }

   private static CloverLuckStatus status(Minecraft mc) {
      return CloverLuckStatus.of(mc.player);
   }

   private Mob enemy(Minecraft mc) {
      return (Mob)mc.level.getEntity(this.enemyId);
   }

   private void aimAtEnemy(ClientAudit.Script s, String name) {
      int[] ready = new int[]{0};
      s.waitFor(
         name + "_aim", GAME, 0.0F, 10.0F, mc -> this.enemy(mc) != null && MagnaGrimoireScenario.aimAt(mc, this.enemy(mc).getBoundingBox().getCenter(), ready)
      );
   }

   private void observe(Minecraft mc, Vec3 center, Vec3 eye) {
      ArmorStand camera = new ArmorStand(mc.level, eye.x, eye.y, eye.z);
      float[] look = CloverAimMath.rotation(center.subtract(camera.getEyePosition()));
      camera.snapTo(eye.x, eye.y, eye.z, look[0], look[1]);
      camera.setYHeadRot(look[0]);
      mc.setCameraEntity(camera);
   }

   private static final class Probe {
      int ticks;
      double maxFlash;
      int auraTicks;
      double minAura = Double.POSITIVE_INFINITY;
      double maxAura;

      void reset() {
         this.ticks = 0;
         this.maxFlash = 0.0;
         this.auraTicks = 0;
         this.minAura = Double.POSITIVE_INFINITY;
         this.maxAura = 0.0;
      }

      void sample(Minecraft mc) {
         this.ticks++;
         this.maxFlash = Math.max(this.maxFlash, CloverScreenFlash.weight());
         CloverBookAuraPose drawn = CloverBookAura.lastDrawn(mc.player.getId());
         if (drawn != null && "lightning".equals(drawn.element()) && drawn.strength() >= 0.45F) {
            this.auraTicks++;
            this.minAura = Math.min(this.minAura, (double)drawn.strength());
            this.maxAura = Math.max(this.maxAura, (double)drawn.strength());
         }
      }

      String summary() {
         return String.format(
            Locale.ROOT,
            "ticks=%d maxFlash=%.4f aura=%d/%d strength=[%.2f..%.2f]",
            this.ticks,
            this.maxFlash,
            this.auraTicks,
            this.ticks,
            Double.isFinite(this.minAura) ? this.minAura : 0.0,
            this.maxAura
         );
      }
   }
}
