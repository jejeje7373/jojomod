package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.aim.CloverAimMath;
import com.blockclover.ceremony.GrimoirePoolRules;
import com.blockclover.client.magic.ClientLuckEffects;
import com.blockclover.client.magic.ClientLuckSound;
import com.blockclover.client.magic.ClientMarsDefense;
import com.blockclover.client.magic.ClientModes;
import com.blockclover.client.magic.book.CloverBookAura;
import com.blockclover.client.magic.book.CloverBookAuraPose;
import com.blockclover.client.magic.vfx.CloverLuckWorldVisuals;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.client.ui.battle.MoveBarPaint;
import com.blockclover.client.ui.hud.CombatStatusMarks;
import com.blockclover.client.ui.paint.CloverUiIcons;
import com.blockclover.combat.CloverLuckStatus;
import com.blockclover.magic.CloverGrimoireItem;
import com.blockclover.magic.CloverLuckKit;
import com.blockclover.magic.CloverLuckScore;
import com.blockclover.magic.GrimoirePathRules;
import com.blockclover.network.CloverLuckEventPayload;
import com.blockclover.stats.CloverMana;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.sounds.JOrbisAudioStream;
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

public final class LuckGrimoireScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final List<String> ORDERED = GrimoirePathRules.order("luck", CloverLuckKit.PAGES);
   private static final int SITE = 1520;
   private int enemyId;
   private int secondEnemyId;
   private Vec3 origin;
   private Vec3 dodgeStart;
   private long pressed;
   private long bootsStart;
   private long glovesStart;
   private long actionStart;
   private double previousHealth;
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
   private final List<LuckGrimoireScenario.Parked> parked = new ArrayList<>();
   private final EnumMap<SoundSource, Double> volumes = new EnumMap<>(SoundSource.class);

   @Override
   public String description() {
      return "Luck Voltia's Lightning Magic grimoire: pool, 5 pages, Boots, Gloves, Full Charge, Static, adaptive M1, Blitz, Flicker counter, Overcharged Orb, guard, dodge, and Unreal SFX";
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
      s.action("save_player", GAME, 0.0F, (mc, a) -> {
         this.oldView = mc.options.getCameraType();
         this.oldBattle = BattleMode.on();

         for (SoundSource bus : List.of(SoundSource.MASTER, SoundSource.PLAYERS)) {
            OptionInstance<Double> knob = mc.options.getSoundSourceOptionInstance(bus);
            this.volumes.put(bus, (Double)knob.get());
            knob.set(bus == SoundSource.MASTER ? 1.0E-6 : 1.0);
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
            Inventory inventory = p.getInventory();
            this.selected = inventory.getSelectedSlot();

            for (int i = 0; i < inventory.getContainerSize(); i++) {
               this.savedSlots.add(inventory.getItem(i).copy());
            }

            return null;
         });
      });
      s.command("load_luck_site", GAME, 0.0F, "execute in minecraft:overworld run tp @a 1520.5 -60 1520.5");
      s.command("unfreeze", GAME, 0.0F, "tick unfreeze");
      s.command("daylight", GAME, 0.0F, "time set noon");
      s.command("clear_old_luck", GAME, 0.0F, "kill @e[tag=clover_qa_luck]");
      s.action(
         "equip_lightning_edition",
         GAME,
         0.3F,
         (mc, a) -> {
            CloverGrimoireItem item = (CloverGrimoireItem)BuiltInRegistries.ITEM.getValue(BlockClover.id("luck_grimoire"));
            HageQa.result(
               a,
               "pool_and_five_pages",
               GrimoirePoolRules.entry("luck") != null && item.book().moves().stream().map(m -> m.id()).toList().equals(ORDERED) && item.book().mode() == null,
               item.book().toString()
            );

            for (String asset : List.of(
               "textures/grimoire/luck.png",
               "textures/grimoire/luck_glow.png",
               "textures/item/luck_grimoire.png",
               "ui/grimoire_covers/luck.png",
               "textures/gui/luck_status.png",
               "geckolib/models/grimoire/luck.geo.json",
               "geckolib/animations/grimoire/luck.animation.json"
            )) {
               HageQa.result(a, "edition_resource", mc.getResourceManager().getResource(BlockClover.id(asset)).isPresent(), asset);
            }

            this.origin = HageQa.onServer(
               mc,
               p -> {
                  p.setGameMode(GameType.SURVIVAL);
                  p.getInventory().clearContent();
                  p.getInventory().setSelectedSlot(0);
                  p.getInventory().setItem(0, new ItemStack(item));
                  p.setHealth(p.getMaxHealth());
                  p.getFoodData().setFoodLevel(20);
                  CloverMana.fill(p);
                  ServerLevel level = p.level();
                  int y = level.getChunk(95, 95).getHeight(Types.MOTION_BLOCKING, 1520, 1520) + 1;
                  p.teleportTo(level, 1520.5, y, 1520.5, Set.of(), 0.0F, 0.0F, true);

                  for (Mob nearby : level.getEntitiesOfClass(Mob.class, new AABB(p.position(), p.position()).inflate(45.0), mobx -> mobx instanceof Enemy)) {
                     this.parked
                        .add(
                           new LuckGrimoireScenario.Parked(
                              nearby, nearby.position(), nearby.getDeltaMovement(), nearby.getYRot(), nearby.getXRot(), nearby.isNoAi()
                           )
                        );
                     nearby.setNoAi(true);
                     if (nearby.distanceToSqr(p) < 576.0) {
                        nearby.snapTo(1550.5, y, 1545.5, 0.0F, 0.0F);
                     }

                     nearby.setDeltaMovement(Vec3.ZERO);
                  }

                  for (int i = 0; i < 2; i++) {
                     Husk mob = (Husk)EntityTypes.HUSK.create(level, EntitySpawnReason.COMMAND);
                     mob.setNoAi(true);
                     mob.setPersistenceRequired();
                     mob.addTag("clover_qa_luck");
                     mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(240.0);
                     mob.getAttribute(Attributes.ARMOR).setBaseValue(0.0);
                     mob.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1.0);
                     mob.setHealth(240.0F);
                     mob.snapTo(p.getX() + (i == 0 ? 0.0 : 1.1), y, p.getZ() + (i == 0 ? 8.0 : 8.5), 180.0F, 0.0F);
                     level.addFreshEntity(mob);
                     if (i == 0) {
                        this.enemyId = mob.getId();
                     } else {
                        this.secondEnemyId = mob.getId();
                     }
                  }

                  return p.position();
               }
            );
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         }
      );
      s.waitFor(
         "book_equipped",
         GAME,
         0.2F,
         12.0F,
         mc -> mc.player.getMainHandItem().getItem() instanceof CloverGrimoireItem book && book.book().id().equals("luck") && this.enemy(mc) != null
      );
      s.action("inventory_item", GAME, 0.0F, (mc, a) -> mc.gui.setScreen(new InventoryScreen(mc.player)));
      s.capture("luck_edition_in_inventory", InventoryScreen.class, 0.2F);
      s.key("close_inventory", InventoryScreen.class, 0.2F, 256);
      HageQa.drawBook(s, "luck_book", "luck");
      s.waitFor(
         "lightning_pages_icons_and_full_charge_medallion",
         GAME,
         0.2F,
         10.0F,
         mc -> {
            MoveBarPaint.Bar bar = BattleMode.bar();
            if (bar != null && bar.open() >= 6) {
               HashSet<String> icons = new HashSet<>();

               for (int i = 0; i < ORDERED.size(); i++) {
                  String id = ORDERED.get(i);
                  String[] art = CloverUiIcons.get("moves", id);
                  if (!id.equals(bar.slots().get(i).icon()) || art == null || art.length != 16 || !icons.add(String.join("", art))) {
                     return false;
                  }
               }

               return bar.slots().stream().filter(MoveBarPaint.Slot::move).count() == ORDERED.size()
                  && bar.mode() != null
                  && "luck_full_charge".equals(bar.mode().icon());
            } else {
               return false;
            }
         }
      );
      s.capture("luck_book_and_battle_pages", GAME, 0.0F);
      s.action(
         "decode_unreal_lightning_recordings",
         GAME,
         0.0F,
         (mc, a) -> {
            int count = 0;

            for (String key : CloverLuckScore.BANK.clips().keySet()) {
               try (InputStream in = mc.getResourceManager().open(BlockClover.id("sounds/" + key + ".ogg"))) {
                  JOrbisAudioStream file = new JOrbisAudioStream(in);

                  try {
                     float[] peak = new float[]{0.0F};

                     while (file.readChunk(value -> peak[0] = Math.max(peak[0], Math.abs(value)))) {
                     }

                     if (file.getFormat().getChannels() == 1 && peak[0] > 0.001F) {
                        count++;
                     }
                  } catch (Throwable var11) {
                     try {
                        file.close();
                     } catch (Throwable var10) {
                        var11.addSuppressed(var10);
                     }

                     throw var11;
                  }

                  file.close();
               }
            }

            HageQa.result(
               a,
               "all_36_unreal_mono_clips",
               count == CloverLuckScore.BANK.clips().size() && count >= 36,
               count + " of " + CloverLuckScore.BANK.clips().size() + " audible mono buffers"
            );
         }
      );
      s.action("cast_boots", GAME, 0.0F, (mc, a) -> {
         this.pressed = mc.level.getGameTime();
         HageQa.castPage(mc, "luck_thunder_god_boots");
      });
      s.waitFor(
         "boots_active_with_vfx_and_loop",
         GAME,
         0.0F,
         8.0F,
         mc -> {
            CloverLuckEventPayload ev = ClientLuckEffects.latest(mc.player.getId(), "luck_thunder_god_boots");
            if (ev != null && ev.start() >= this.pressed - 5L) {
               this.bootsStart = ev.start();
               CloverLuckStatus st = status(mc);
               return st.boots()
                  && st.speed() >= 1.29F
                  && CloverLuckWorldVisuals.drawn("luck_thunder_god_boots") > 0L
                  && ClientLuckSound.looping(mc.player.getId(), "luck_thunder_god_boots", this.bootsStart)
                  && !CombatStatusMarks.row(mc.player).cells().isEmpty();
            } else {
               return false;
            }
         }
      );
      s.capture("luck_boots_third_person", GAME, 0.25F);
      s.action("boots_side_observer", GAME, 0.0F, (mc, a) -> {
         Vec3 center = mc.player.position().add(0.0, 0.95, 0.0);
         this.observe(mc, center, center.add(2.6, 0.45, 1.4));
      });
      s.capture("luck_boots_side_detail", GAME, 0.12F);
      s.action("boots_return_camera", GAME, 0.0F, (mc, a) -> mc.setCameraEntity(mc.player));
      s.action("boots_dodge_press", GAME, 0.0F, (mc, a) -> {
         this.dodgeStart = mc.player.position();
         KeyMapping.click(ClientMarsDefense.DODGE.getKey());
      });
      s.waitFor("boots_dodge_distance", GAME, 0.0F, 5.0F, mc -> mc.player.position().subtract(this.dodgeStart).horizontalDistance() > 2.3);
      s.action("position_for_kicks", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         p.teleportTo(p.level(), this.origin.x, this.origin.y, this.origin.z, Set.of(), 0.0F, 0.0F, true);
         p.setDeltaMovement(Vec3.ZERO);
         Mob foe = (Mob)p.level().getEntity(this.enemyId);
         foe.snapTo(this.origin.x, this.origin.y, this.origin.z + 1.8, 180.0F, 0.0F);
         this.previousHealth = foe.getHealth();
         return null;
      }));
      this.aimAtEnemy(s, "kicks");
      s.action("press_kicks_m1", GAME, 0.0F, (mc, a) -> KeyMapping.click(mc.options.keyAttack.getKey()));
      s.waitFor("boots_kicks_connected", GAME, 0.0F, 5.0F, mc -> this.enemy(mc).getHealth() < this.previousHealth);
      s.action("dismiss_boots", GAME, 0.1F, (mc, a) -> HageQa.castPage(mc, "luck_thunder_god_boots"));
      s.waitFor(
         "boots_dismissed",
         GAME,
         0.0F,
         5.0F,
         mc -> !status(mc).boots() && !ClientLuckSound.looping(mc.player.getId(), "luck_thunder_god_boots", this.bootsStart)
      );
      s.action("setup_for_gloves_and_orb", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         CloverMana.fill(p);
         Mob foe = (Mob)p.level().getEntity(this.enemyId);
         foe.snapTo(this.origin.x, this.origin.y, this.origin.z + 8.0, 180.0F, 0.0F);
         Mob second = (Mob)p.level().getEntity(this.secondEnemyId);
         second.snapTo(this.origin.x + 1.1, this.origin.y, this.origin.z + 8.4, 180.0F, 0.0F);
         this.previousHealth = foe.getHealth();
         return null;
      }));
      s.action("cast_gloves", GAME, 0.0F, (mc, a) -> {
         this.pressed = mc.level.getGameTime();
         HageQa.castPage(mc, "luck_thunder_god_gloves");
      });
      s.waitFor(
         "gloves_active_with_vfx_and_loop",
         GAME,
         0.0F,
         8.0F,
         mc -> {
            CloverLuckEventPayload ev = ClientLuckEffects.latest(mc.player.getId(), "luck_thunder_god_gloves");
            if (ev != null && ev.start() >= this.pressed - 5L) {
               this.glovesStart = ev.start();
               return status(mc).gloves()
                  && CloverLuckWorldVisuals.drawn("luck_thunder_god_gloves") > 0L
                  && ClientLuckSound.looping(mc.player.getId(), "luck_thunder_god_gloves", this.glovesStart);
            } else {
               return false;
            }
         }
      );
      s.action("position_for_gloves_m1", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         p.teleportTo(p.level(), this.origin.x, this.origin.y, this.origin.z, Set.of(), 0.0F, 0.0F, true);
         p.setDeltaMovement(Vec3.ZERO);
         Mob foe = (Mob)p.level().getEntity(this.enemyId);
         foe.snapTo(this.origin.x, this.origin.y, this.origin.z + 1.8, 180.0F, 0.0F);
         this.previousHealth = foe.getHealth();
         return null;
      }));
      this.aimAtEnemy(s, "gloves_m1");
      s.action("press_gloves_m1", GAME, 0.0F, (mc, a) -> KeyMapping.click(mc.options.keyAttack.getKey()));
      s.waitFor("gloves_m1_connected", GAME, 0.0F, 5.0F, mc -> this.enemy(mc).getHealth() < this.previousHealth);
      s.action("reposition_for_gloved_orb", GAME, 0.25F, (mc, a) -> HageQa.onServer(mc, p -> {
         p.teleportTo(p.level(), this.origin.x, this.origin.y, this.origin.z, Set.of(), 0.0F, 0.0F, true);
         p.setDeltaMovement(Vec3.ZERO);
         Mob foe = (Mob)p.level().getEntity(this.enemyId);
         foe.snapTo(this.origin.x, this.origin.y, this.origin.z + 8.0, 180.0F, 0.0F);
         this.previousHealth = foe.getHealth();
         return null;
      }));
      this.aimAtEnemy(s, "orb_gloved");
      s.action("cast_gloved_orb", GAME, 0.0F, (mc, a) -> {
         this.pressed = mc.level.getGameTime();
         this.actionStart = -1L;
         this.previousHealth = this.enemy(mc).getHealth();
         HageQa.castPage(mc, "luck_thunderclap_crumbling_orb");
      });
      s.waitFor(
         "orb_lightning_foil_and_hits",
         GAME,
         0.0F,
         8.0F,
         mc -> {
            CloverLuckEventPayload ev = ClientLuckEffects.latest(mc.player.getId(), "luck_thunderclap_crumbling_orb");
            if (ev != null && ev.start() >= this.pressed - 5L) {
               this.actionStart = ev.start();
               CloverBookAuraPose drawn = CloverBookAura.lastDrawn(mc.player.getId());
               boolean foil = drawn != null && "lightning".equals(drawn.element()) && drawn.strength() > 0.1;
               List<CloverLuckEventPayload> history = ClientLuckEffects.events(mc.player.getId(), this.actionStart, "luck_thunderclap_crumbling_orb");
               long fired = history.stream().filter(e -> e.event().equals("fire")).count();
               return foil
                  && fired == 3L
                  && this.enemy(mc).getHealth() < this.previousHealth
                  && CloverLuckWorldVisuals.drawn("luck_thunderclap_crumbling_orb") > 0L
                  && ClientLuckSound.decoded(mc.player.getId(), "luck_thunderclap_crumbling_orb", this.actionStart) > 0;
            } else {
               return false;
            }
         }
      );
      s.capture("luck_gloved_orb_volley", GAME, 0.0F);
      s.action("clear_cooldowns_for_full_charge", GAME, 0.3F, (mc, a) -> HageQa.onServer(mc, p -> {
         CloverMana.fill(p);
         return null;
      }));
      s.waitFor("boots_off_cooldown", GAME, 0.0F, 8.0F, mc -> CloverLuckKit.cooldownLeft(mc.player, "luck_thunder_god_boots", 0.0F) <= 0.0F);
      s.action("press_g_full_charge", GAME, 0.0F, (mc, a) -> {
         this.pressed = mc.level.getGameTime();
         KeyMapping.click(ClientModes.SPIRIT_DIVE.getKey());
      });
      s.waitFor(
         "full_charge_both_worn_and_hud",
         GAME,
         0.0F,
         8.0F,
         mc -> {
            CloverLuckStatus st = status(mc);
            MoveBarPaint.Bar bar = BattleMode.bar();
            CombatStatusMarks.Row row = CombatStatusMarks.row(mc.player);
            return st.fullCharge()
               && st.speed() >= 1.39F
               && bar != null
               && bar.mode() != null
               && bar.mode().on()
               && row.cells().size() >= 2
               && !row.mineral().isEmpty();
         }
      );
      s.capture("luck_full_charge_third_person", GAME, 0.25F);
      s.action("full_charge_side_observer", GAME, 0.0F, (mc, a) -> {
         Vec3 center = mc.player.position().add(0.0, 1.0, 0.0);
         this.observe(mc, center, center.add(2.7, 0.5, 1.5));
      });
      s.capture("luck_full_charge_side_rig", GAME, 0.12F);
      s.action("full_charge_return_camera", GAME, 0.0F, (mc, a) -> mc.setCameraEntity(mc.player));
      s.action("position_for_flicker", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         CloverMana.fill(p);
         p.setHealth(p.getMaxHealth());
         p.teleportTo(p.level(), this.origin.x, this.origin.y, this.origin.z, Set.of(), 0.0F, 0.0F, true);
         Mob foe = (Mob)p.level().getEntity(this.enemyId);
         foe.snapTo(this.origin.x, this.origin.y, this.origin.z + 2.4, 180.0F, 0.0F);
         this.previousHealth = foe.getHealth();
         return null;
      }));
      this.aimAtEnemy(s, "flicker");
      s.action("cast_flicker", GAME, 0.0F, (mc, a) -> {
         this.pressed = mc.level.getGameTime();
         this.actionStart = -1L;
         HageQa.castPage(mc, "luck_mana_sense_flicker");
      });
      s.waitFor("flicker_stance_open", GAME, 0.0F, 5.0F, mc -> {
         CloverLuckEventPayload ev = ClientLuckEffects.latest(mc.player.getId(), "luck_mana_sense_flicker");
         if (ev != null && ev.start() >= this.pressed - 5L) {
            this.actionStart = ev.start();
            return status(mc).flickerUntil() > mc.level.getGameTime() && CloverLuckWorldVisuals.drawn("luck_mana_sense_flicker") > 0L;
         } else {
            return false;
         }
      });
      s.action("trigger_melee_into_flicker", GAME, 0.1F, (mc, a) -> HageQa.onServer(mc, p -> {
         Mob attacker = (Mob)p.level().getEntity(this.enemyId);
         float hpBefore = p.getHealth();
         p.invulnerableTime = 0;
         p.hurtServer(p.level(), p.damageSources().mobAttack(attacker), 8.0F);
         HageQa.result(a, "flicker_evaded_melee", Math.abs(hpBefore - p.getHealth()) < 0.01F, "hpBefore=" + hpBefore + " hpAfter=" + p.getHealth());
         return null;
      }));
      s.waitFor(
         "flicker_counter_hit_and_static_gain",
         GAME,
         0.0F,
         6.0F,
         mc -> {
            List<CloverLuckEventPayload> history = ClientLuckEffects.events(mc.player.getId(), this.actionStart, "luck_mana_sense_flicker");
            boolean countered = history.stream().anyMatch(e -> e.event().equals("counter") && e.step() == 0);
            return countered
               && this.enemy(mc).getHealth() < this.previousHealth
               && status(mc).staticStacks() >= 2
               && ClientLuckSound.decoded(mc.player.getId(), "luck_mana_sense_flicker", this.actionStart, "luck/luck_u_flicker_blink_bolt");
         }
      );
      s.capture("luck_flicker_volt_counter", GAME, 0.1F);
      s.action("position_for_third_static", GAME, 0.3F, (mc, a) -> HageQa.onServer(mc, p -> {
         Mob foe = (Mob)p.level().getEntity(this.enemyId);
         p.teleportTo(p.level(), this.origin.x, this.origin.y, this.origin.z, Set.of(), 0.0F, 0.0F, true);
         foe.snapTo(this.origin.x, this.origin.y, this.origin.z + 1.8, 180.0F, 0.0F);
         return null;
      }));
      this.aimAtEnemy(s, "static_m1");
      s.action("m1_for_static_3", GAME, 0.0F, (mc, a) -> KeyMapping.click(mc.options.keyAttack.getKey()));
      s.waitFor("three_static_reached", GAME, 0.0F, 5.0F, mc -> status(mc).staticStacks() == 3);
      s.action("position_for_overcharged_blitz", GAME, 0.2F, (mc, a) -> HageQa.onServer(mc, p -> {
         CloverMana.fill(p);
         p.teleportTo(p.level(), this.origin.x, this.origin.y, this.origin.z, Set.of(), 0.0F, 0.0F, true);
         Mob foe = (Mob)p.level().getEntity(this.enemyId);
         foe.snapTo(this.origin.x, this.origin.y, this.origin.z + 6.5, 180.0F, 0.0F);
         this.previousHealth = foe.getHealth();
         return null;
      }));
      this.aimAtEnemy(s, "blitz");
      s.action("cast_overcharged_blitz", GAME, 0.0F, (mc, a) -> {
         this.pressed = mc.level.getGameTime();
         this.actionStart = -1L;
         HageQa.castPage(mc, "luck_lightning_blitz");
      });
      s.waitFor(
         "overcharged_blitz_hit_bridge_and_audio",
         GAME,
         0.0F,
         8.0F,
         mc -> {
            CloverLuckEventPayload ev = ClientLuckEffects.latest(mc.player.getId(), "luck_lightning_blitz");
            if (ev != null && ev.start() >= this.pressed - 5L) {
               this.actionStart = ev.start();
               List<CloverLuckEventPayload> history = ClientLuckEffects.events(mc.player.getId(), this.actionStart, "luck_lightning_blitz");
               boolean hit = history.stream().anyMatch(e -> e.event().equals("hit") && e.targetId() == this.enemyId);
               return hit
                  && this.enemy(mc).getHealth() < this.previousHealth
                  && status(mc).staticStacks() == 0
                  && status(mc).comboBridgeUntil() > mc.level.getGameTime()
                  && CloverLuckWorldVisuals.drawn("luck_lightning_blitz") > 0L
                  && ClientLuckSound.decoded(mc.player.getId(), "luck_lightning_blitz", this.actionStart, "luck/luck_u_blitz_launch")
                  && ClientLuckSound.decoded(mc.player.getId(), "luck_lightning_blitz", this.actionStart, "luck/luck_u_blitz_impact");
            } else {
               return false;
            }
         }
      );
      s.capture("luck_overcharged_blitz_strike", GAME, 0.05F);
      s.action("dismiss_full_charge", GAME, 0.4F, (mc, a) -> KeyMapping.click(ClientModes.SPIRIT_DIVE.getKey()));
      s.waitFor("full_charge_dismissed", GAME, 0.0F, 6.0F, mc -> !status(mc).boots() && !status(mc).gloves());
      s.action("position_for_guard", GAME, 0.2F, (mc, a) -> HageQa.onServer(mc, p -> {
         p.setHealth(p.getMaxHealth());
         p.teleportTo(p.level(), this.origin.x, this.origin.y, this.origin.z, Set.of(), 0.0F, 0.0F, true);
         Mob foe = (Mob)p.level().getEntity(this.enemyId);
         foe.snapTo(this.origin.x, this.origin.y, this.origin.z + 3.0, 180.0F, 0.0F);
         return null;
      }));
      this.aimAtEnemy(s, "guard");
      s.action("hold_rmb_guard", GAME, 0.0F, (mc, a) -> mc.options.keyUse.setDown(true));
      s.waitFor("luck_guard_active", GAME, 0.0F, 5.0F, mc -> status(mc).guarding());
      s.action("strike_luck_guard", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         Mob attacker = (Mob)p.level().getEntity(this.enemyId);
         p.invulnerableTime = 0;
         float before = p.getHealth();
         p.hurtServer(p.level(), p.damageSources().mobAttack(attacker), 8.0F);
         HageQa.result(a, "luck_front_guard_mitigated", Math.abs(before - p.getHealth() - 2.0F) < 0.05F, "8 incoming, " + (before - p.getHealth()) + " taken");
         return null;
      }));
      s.action("release_rmb_guard", GAME, 0.0F, (mc, a) -> mc.options.keyUse.setDown(false));
      s.waitFor("luck_guard_released", GAME, 0.0F, 5.0F, mc -> !status(mc).guarding());
      s.action("retire_targets", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         for (int id : new int[]{this.enemyId, this.secondEnemyId}) {
            if (p.level().getEntity(id) instanceof Mob m) {
               m.discard();
            }
         }

         return null;
      }));
      s.action("restore_player", GAME, 0.0F, (mc, a) -> {
         if (BattleMode.on() != this.oldBattle) {
            KeyMapping.click(BattleMode.KEY.getKey());
         }

         mc.setCameraEntity(mc.player);
         mc.options.setCameraType(this.oldView);
         this.volumes.forEach((bus, value) -> mc.options.getSoundSourceOptionInstance(bus).set(value));
         HageQa.onServer(mc, p -> {
            for (int i = 0; i < this.savedSlots.size(); i++) {
               p.getInventory().setItem(i, this.savedSlots.get(i));
            }

            p.getInventory().setSelectedSlot(this.selected);

            for (LuckGrimoireScenario.Parked old : this.parked) {
               if (old.mob().isAlive()) {
                  Mob mob = old.mob();
                  Vec3 pos = old.position();
                  mob.snapTo(pos.x, pos.y, pos.z, old.yaw(), old.pitch());
                  mob.setDeltaMovement(old.motion());
                  mob.setNoAi(old.noAi());
               }
            }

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
      s.done(GAME, 0.0F);
   }

   private static CloverLuckStatus status(Minecraft mc) {
      return CloverLuckStatus.of(mc.player);
   }

   private Mob enemy(Minecraft mc) {
      return (Mob)mc.level.getEntity(this.enemyId);
   }

   private void aimAtEnemy(ClientAudit.Script s, String name) {
      s.action(name + "_camera", GAME, 0.0F, (mc, a) -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
      int[] ready = new int[]{0};
      s.waitFor(
         name + "_aim", GAME, 0.0F, 12.0F, mc -> this.enemy(mc) != null && MagnaGrimoireScenario.aimAt(mc, this.enemy(mc).getBoundingBox().getCenter(), ready)
      );
   }

   private void observe(Minecraft mc, Vec3 center, Vec3 eye) {
      ArmorStand camera = new ArmorStand(mc.level, eye.x, eye.y, eye.z);
      float[] look = CloverAimMath.rotation(center.subtract(camera.getEyePosition()));
      camera.snapTo(eye.x, eye.y, eye.z, look[0], look[1]);
      camera.setYHeadRot(look[0]);
      mc.setCameraEntity(camera);
   }

   private record Parked(Mob mob, Vec3 position, Vec3 motion, float yaw, float pitch, boolean noAi) {
   }
}
