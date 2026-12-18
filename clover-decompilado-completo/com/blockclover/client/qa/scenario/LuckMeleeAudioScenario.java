package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.client.magic.ClientLuckSound;
import com.blockclover.client.magic.ClientModes;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.combat.CloverLuckStatus;
import com.blockclover.magic.CloverGrimoireItem;
import com.blockclover.magic.CloverLuckKit;
import com.blockclover.stats.CloverMana;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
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

public final class LuckMeleeAudioScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final int SITE = 1580;
   private int enemyId;
   private Vec3 origin;
   private double previousHealth;
   private final List<ItemStack> savedSlots = new ArrayList<>();
   private final EnumMap<SoundSource, Double> volumes = new EnumMap<>(SoundSource.class);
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
      return "Luck Boots, Gloves, Combined Full Charge, and Sprint Strike melee impact SFX: contact-bound, audible, zero miss sound, zero duplicates";
   }

   @Override
   public void build(ClientAudit.Script s) {
      this.buildArena(s, false);
      this.meleeTrials(s);
      this.restore(s);
   }

   void buildArena(ClientAudit.Script s, boolean record) {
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
      s.action("save_and_audio_bus", GAME, 0.0F, (mc, a) -> {
         this.oldView = mc.options.getCameraType();
         this.oldBattle = BattleMode.on();
         if (record) {
            LuckEquipmentAudioScenario.requireWaveDevice(mc, a);
         }

         for (SoundSource bus : List.of(SoundSource.MASTER, SoundSource.PLAYERS)) {
            OptionInstance<Double> knob = mc.options.getSoundSourceOptionInstance(bus);
            this.volumes.put(bus, (Double)knob.get());
            knob.set(bus == SoundSource.MASTER ? (record ? 0.65 : 1.0E-6) : 1.0);
         }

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
      s.command("tp_arena", GAME, 0.0F, "execute in minecraft:overworld run tp @a 1580.5 -60 1580.5");
      s.command("unfreeze", GAME, 0.0F, "tick unfreeze");
      s.command("noon", GAME, 0.0F, "time set noon");
      s.command("clear_weather", GAME, 0.0F, "weather clear");
      s.command("clear_old", GAME, 0.0F, "kill @e[tag=clover_qa_luck_sfx]");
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
            int y = level.getChunk(98, 98).getHeight(Types.MOTION_BLOCKING, 1580, 1580) + 1;
            p.teleportTo(level, 1580.5, y, 1580.5, Set.of(), 0.0F, 0.0F, true);

            for (Mob nearby : level.getEntitiesOfClass(Mob.class, new AABB(p.position(), p.position()).inflate(96.0), mob -> mob instanceof Enemy)) {
               nearby.discard();
            }

            Husk mob = (Husk)EntityTypes.HUSK.create(level, EntitySpawnReason.COMMAND);
            mob.setNoAi(true);
            mob.setPersistenceRequired();
            mob.addTag("clover_qa_luck_sfx");
            mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(500.0);
            mob.getAttribute(Attributes.ARMOR).setBaseValue(0.0);
            mob.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1.0);
            mob.setHealth(500.0F);
            mob.snapTo(p.getX(), y, p.getZ() + 1.8, 180.0F, 0.0F);
            level.addFreshEntity(mob);
            this.enemyId = mob.getId();
            return p.position();
         });
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
      });
      HageQa.drawBook(s, "luck_book", "luck");
   }

   private void meleeTrials(ClientAudit.Script s) {
      s.action("equip_boots", GAME, 0.0F, (mc, a) -> HageQa.castPage(mc, "luck_thunder_god_boots"));
      s.waitFor("boots_ready", GAME, 0.0F, 6.0F, mc -> status(mc).boots());
      this.verifyMiss(s, "boots", 2);
      this.verifySingleAndChain(s, "boots", 2, "brawl_kick_hit", "luck/luck_u_blitz_impact", new int[]{7, 15, 22});
      s.capture("boots_melee_contact", GAME, 0.0F);
      s.action("dismiss_boots", GAME, 0.2F, (mc, a) -> HageQa.castPage(mc, "luck_thunder_god_boots"));
      s.waitFor("boots_off", GAME, 0.0F, 6.0F, mc -> !status(mc).boots());
      s.action("equip_gloves", GAME, 0.0F, (mc, a) -> {
         HageQa.onServer(mc, p -> {
            CloverMana.fill(p);
            return null;
         });
         HageQa.castPage(mc, "luck_thunder_god_gloves");
      });
      s.waitFor("gloves_ready", GAME, 0.0F, 6.0F, mc -> status(mc).gloves());
      this.verifyMiss(s, "gloves", 1);
      this.verifySingleAndChain(s, "gloves", 1, "melee_punch_snap", "luck/luck_u_orb_hit_last", new int[]{9, 20, 30});
      s.capture("gloves_melee_contact", GAME, 0.0F);
      s.waitFor("boots_off_cd", GAME, 0.0F, 10.0F, mc -> CloverLuckKit.cooldownLeft(mc.player, "luck_thunder_god_boots", 0.0F) <= 0.0F);
      s.action("equip_full_charge", GAME, 0.0F, (mc, a) -> {
         HageQa.onServer(mc, p -> {
            CloverMana.fill(p);
            return null;
         });
         KeyMapping.click(ClientModes.SPIRIT_DIVE.getKey());
      });
      s.waitFor("full_charge_ready", GAME, 0.0F, 6.0F, mc -> status(mc).fullCharge());
      this.verifyMiss(s, "combined", 3);
      this.verifySingleAndChain(s, "combined", 3, "brawl_kick_hit", "luck/luck_u_blitz_impact", new int[]{9, 15, 26});
      s.capture("combined_melee_contact", GAME, 0.0F);
      long[] t0 = new long[]{0L};
      boolean[] sawSprintForm = new boolean[]{false};
      s.action("sprint_miss_setup", GAME, 0.4F, (mc, a) -> {
         HageQa.onServer(mc, p -> {
            CloverMana.fill(p);
            p.teleportTo(p.level(), this.origin.x, this.origin.y, this.origin.z, Set.of(), 180.0F, 0.0F, true);
            p.setDeltaMovement(Vec3.ZERO);
            Mob foe = (Mob)p.level().getEntity(this.enemyId);
            foe.snapTo(this.origin.x, this.origin.y, this.origin.z + 5.0, 180.0F, 0.0F);
            this.previousHealth = foe.getHealth();
            return null;
         });
         ClientLuckSound.clearMeleeTelemetry(mc.player.getId());
         sawSprintForm[0] = false;
         mc.options.keyUp.setDown(true);
         mc.options.keySprint.setDown(true);
         t0[0] = mc.level.getGameTime();
      });
      s.waitFor("sprint_miss_trigger", GAME, 0.0F, 5.0F, mc -> mc.player.isSprinting() && mc.level.getGameTime() - t0[0] >= 6L);
      s.action("sprint_miss_click", GAME, 0.0F, (mc, a) -> {
         KeyMapping.click(mc.options.keyAttack.getKey());
         mc.options.keyUp.setDown(false);
         mc.options.keySprint.setDown(false);
         t0[0] = mc.level.getGameTime();
      });
      s.waitFor("sprint_miss_done", GAME, 0.0F, 5.0F, mc -> {
         if (status(mc).meleeForm() == 4) {
            sawSprintForm[0] = true;
         }

         return mc.level.getGameTime() - t0[0] >= 22L;
      });
      s.action(
         "sprint_miss_report",
         GAME,
         0.0F,
         (mc, a) -> {
            int id = mc.player.getId();
            HageQa.result(
               a,
               "sprint_miss_zero_hit_sfx",
               sawSprintForm[0]
                  && this.enemy(mc).getHealth() == this.previousHealth
                  && ClientLuckSound.meleeHitCount(id) == 0
                  && ClientLuckSound.meleeHitDecoded(id) == 0,
               "sawSprint=" + sawSprintForm[0] + " count=" + ClientLuckSound.meleeHitCount(id) + " decoded=" + ClientLuckSound.meleeHitDecoded(id)
            );
         }
      );
      s.action("sprint_hit_setup", GAME, 0.2F, (mc, a) -> {
         HageQa.onServer(mc, p -> {
            CloverMana.fill(p);
            p.teleportTo(p.level(), this.origin.x, this.origin.y, this.origin.z, Set.of(), 0.0F, 0.0F, true);
            p.setDeltaMovement(Vec3.ZERO);
            Mob foe = (Mob)p.level().getEntity(this.enemyId);
            foe.snapTo(this.origin.x, this.origin.y, this.origin.z + 4.8, 180.0F, 0.0F);
            this.previousHealth = foe.getHealth();
            return null;
         });
         ClientLuckSound.clearMeleeTelemetry(mc.player.getId());
         sawSprintForm[0] = false;
         mc.options.keyUp.setDown(true);
         mc.options.keySprint.setDown(true);
         t0[0] = mc.level.getGameTime();
      });
      s.waitFor("sprint_hit_approach", GAME, 0.0F, 5.0F, mc -> mc.player.isSprinting() && mc.player.position().distanceTo(this.enemy(mc).position()) <= 3.1);
      s.action("sprint_hit_click", GAME, 0.0F, (mc, a) -> {
         KeyMapping.click(mc.options.keyAttack.getKey());
         mc.options.keyUp.setDown(false);
         mc.options.keySprint.setDown(false);
         t0[0] = mc.level.getGameTime();
      });
      s.waitFor("sprint_hit_done", GAME, 0.0F, 5.0F, mc -> {
         if (status(mc).meleeForm() == 4) {
            sawSprintForm[0] = true;
         }

         return mc.level.getGameTime() - t0[0] >= 22L && this.enemy(mc).getHealth() < this.previousHealth;
      });
      s.capture("sprint_melee_contact", GAME, 0.0F);
      s.action(
         "sprint_hit_report",
         GAME,
         0.0F,
         (mc, a) -> {
            int id = mc.player.getId();
            Set<String> sounds = ClientLuckSound.meleeHitSounds(id);
            boolean ok = sawSprintForm[0]
               && this.enemy(mc).getHealth() < this.previousHealth
               && ClientLuckSound.meleeHitCount(id) == 1
               && ClientLuckSound.meleeHitDecoded(id) >= 2
               && sounds.contains("melee_punch_heavy")
               && sounds.contains("luck/luck_u_blitz_impact");
            HageQa.result(
               a,
               "sprint_hit_contact_sfx",
               ok,
               "sawSprint="
                  + sawSprintForm[0]
                  + " count="
                  + ClientLuckSound.meleeHitCount(id)
                  + " decoded="
                  + ClientLuckSound.meleeHitDecoded(id)
                  + " sounds="
                  + sounds
            );
         }
      );
   }

   void restore(ClientAudit.Script s) {
      s.action("restore", GAME, 0.0F, (mc, a) -> {
         mc.options.keyUp.setDown(false);
         mc.options.keySprint.setDown(false);
         if (BattleMode.on() != this.oldBattle) {
            KeyMapping.click(BattleMode.KEY.getKey());
         }

         mc.options.setCameraType(this.oldView);
         this.volumes.forEach((bus, value) -> mc.options.getSoundSourceOptionInstance(bus).set(value));
         HageQa.onServer(mc, p -> {
            if (p.level().getEntity(this.enemyId) instanceof Mob m && m.entityTags().contains("clover_qa_luck_sfx")) {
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

   private void verifyMiss(ClientAudit.Script s, String name, int expectedForm) {
      long[] t0 = new long[]{0L};
      boolean[] sawForm = new boolean[]{false};
      s.action(name + "_miss_setup", GAME, 0.3F, (mc, a) -> {
         HageQa.onServer(mc, p -> {
            CloverMana.fill(p);
            p.teleportTo(p.level(), this.origin.x, this.origin.y, this.origin.z, Set.of(), 180.0F, 0.0F, true);
            p.setDeltaMovement(Vec3.ZERO);
            Mob foe = (Mob)p.level().getEntity(this.enemyId);
            foe.snapTo(this.origin.x, this.origin.y, this.origin.z + 5.0, 180.0F, 0.0F);
            this.previousHealth = foe.getHealth();
            return null;
         });
         ClientLuckSound.clearMeleeTelemetry(mc.player.getId());
         sawForm[0] = false;
         t0[0] = mc.level.getGameTime();
         KeyMapping.click(mc.options.keyAttack.getKey());
      });
      s.waitFor(name + "_miss_complete", GAME, 0.0F, 5.0F, mc -> {
         if (status(mc).meleeForm() == expectedForm) {
            sawForm[0] = true;
         }

         return mc.level.getGameTime() - t0[0] >= 22L;
      });
      s.action(
         name + "_miss_report",
         GAME,
         0.0F,
         (mc, a) -> {
            int id = mc.player.getId();
            HageQa.result(
               a,
               name + "_miss_zero_hit_sfx",
               sawForm[0]
                  && this.enemy(mc).getHealth() == this.previousHealth
                  && ClientLuckSound.meleeHitCount(id) == 0
                  && ClientLuckSound.meleeHitDecoded(id) == 0,
               "sawForm="
                  + sawForm[0]
                  + " hpUnchanged="
                  + (this.enemy(mc).getHealth() == this.previousHealth)
                  + " count="
                  + ClientLuckSound.meleeHitCount(id)
                  + " decoded="
                  + ClientLuckSound.meleeHitDecoded(id)
            );
         }
      );
   }

   private void verifySingleAndChain(
      ClientAudit.Script s, String name, int expectedForm, String expectedPhysical, String expectedFinisherClip, int[] chainOffsets
   ) {
      long[] t0 = new long[]{0L};
      boolean[] sawForm = new boolean[]{false};
      int[] maxStep = new int[]{-1};
      s.action(name + "_single_setup", GAME, 0.3F, (mc, a) -> {
         HageQa.onServer(mc, p -> {
            CloverMana.fill(p);
            p.teleportTo(p.level(), this.origin.x, this.origin.y, this.origin.z, Set.of(), 0.0F, 0.0F, true);
            p.setDeltaMovement(Vec3.ZERO);
            Mob foe = (Mob)p.level().getEntity(this.enemyId);
            foe.snapTo(this.origin.x, this.origin.y, this.origin.z + 1.8, 180.0F, 0.0F);
            this.previousHealth = foe.getHealth();
            return null;
         });
         ClientLuckSound.clearMeleeTelemetry(mc.player.getId());
         sawForm[0] = false;
      });
      int[] aimReady = new int[]{0};
      s.waitFor(
         name + "_single_aim",
         GAME,
         0.0F,
         10.0F,
         mc -> this.enemy(mc) != null && MagnaGrimoireScenario.aimAt(mc, this.enemy(mc).getBoundingBox().getCenter(), aimReady)
      );
      s.action(name + "_single_click", GAME, 0.0F, (mc, a) -> {
         ClientLuckSound.clearMeleeTelemetry(mc.player.getId());
         t0[0] = mc.level.getGameTime();
         KeyMapping.click(mc.options.keyAttack.getKey());
      });
      s.waitFor(name + "_single_done", GAME, 0.0F, 5.0F, mc -> {
         if (status(mc).meleeForm() == expectedForm) {
            sawForm[0] = true;
         }

         return mc.level.getGameTime() - t0[0] >= 24L && this.enemy(mc).getHealth() < this.previousHealth;
      });
      s.action(
         name + "_single_report",
         GAME,
         0.0F,
         (mc, a) -> {
            int id = mc.player.getId();
            Set<String> sounds = ClientLuckSound.meleeHitSounds(id);
            boolean ok = sawForm[0]
               && ClientLuckSound.meleeHitCount(id) == 1
               && ClientLuckSound.meleeHitDecoded(id) == 2
               && sounds.contains(expectedPhysical)
               && sounds.stream().anyMatch(k -> k.startsWith("luck/"));
            HageQa.result(
               a,
               name + "_single_hit_no_duplicate",
               ok,
               "count=" + ClientLuckSound.meleeHitCount(id) + " decoded=" + ClientLuckSound.meleeHitDecoded(id) + " sounds=" + sounds
            );
         }
      );
      boolean[] sent = new boolean[]{false, false, false};
      s.action(name + "_chain_setup", GAME, 0.4F, (mc, a) -> {
         HageQa.onServer(mc, p -> {
            CloverMana.fill(p);
            p.teleportTo(p.level(), this.origin.x, this.origin.y, this.origin.z, Set.of(), 0.0F, 0.0F, true);
            p.setDeltaMovement(Vec3.ZERO);
            Mob foe = (Mob)p.level().getEntity(this.enemyId);
            foe.snapTo(this.origin.x, this.origin.y, this.origin.z + 1.8, 180.0F, 0.0F);
            this.previousHealth = foe.getHealth();
            return null;
         });
         ClientLuckSound.clearMeleeTelemetry(mc.player.getId());
         maxStep[0] = -1;
         sent[0] = sent[1] = sent[2] = false;
      });
      int[] chainAimReady = new int[]{0};
      s.waitFor(
         name + "_chain_aim",
         GAME,
         0.0F,
         10.0F,
         mc -> this.enemy(mc) != null && MagnaGrimoireScenario.aimAt(mc, this.enemy(mc).getBoundingBox().getCenter(), chainAimReady)
      );
      s.action(name + "_chain_click0", GAME, 0.0F, (mc, a) -> {
         ClientLuckSound.clearMeleeTelemetry(mc.player.getId());
         t0[0] = mc.level.getGameTime();
         KeyMapping.click(mc.options.keyAttack.getKey());
      });
      s.waitFor(name + "_chain_complete", GAME, 0.0F, 8.0F, mc -> {
         CloverLuckStatus st = status(mc);
         if (st.meleeForm() == expectedForm) {
            maxStep[0] = Math.max(maxStep[0], st.meleeStep());
         }

         long dt = mc.level.getGameTime() - t0[0];

         for (int i = 0; i < chainOffsets.length; i++) {
            if (!sent[i] && dt >= chainOffsets[i]) {
               sent[i] = true;
               KeyMapping.click(mc.options.keyAttack.getKey());
            }
         }

         return dt >= chainOffsets[chainOffsets.length - 1] + 26;
      });
      s.action(
         name + "_chain_report",
         GAME,
         0.0F,
         (mc, a) -> {
            int id = mc.player.getId();
            Set<String> sounds = ClientLuckSound.meleeHitSounds(id);
            boolean ok = maxStep[0] == 3
               && ClientLuckSound.meleeHitCount(id) == 4
               && ClientLuckSound.meleeHitDecoded(id) >= 8
               && sounds.contains(expectedFinisherClip);
            HageQa.result(
               a,
               name + "_four_step_chain_sfx",
               ok,
               "maxStep="
                  + maxStep[0]
                  + " count="
                  + ClientLuckSound.meleeHitCount(id)
                  + " decoded="
                  + ClientLuckSound.meleeHitDecoded(id)
                  + " sounds="
                  + sounds
            );
         }
      );
   }

   private static CloverLuckStatus status(Minecraft mc) {
      return CloverLuckStatus.of(mc.player);
   }

   Mob enemy(Minecraft mc) {
      return (Mob)mc.level.getEntity(this.enemyId);
   }
}
