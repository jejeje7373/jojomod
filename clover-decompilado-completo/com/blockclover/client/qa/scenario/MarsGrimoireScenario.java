package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.aim.CloverAimMath;
import com.blockclover.aim.SpellClip;
import com.blockclover.client.magic.ClientMarsDefense;
import com.blockclover.client.magic.ClientMarsEffects;
import com.blockclover.client.magic.ClientMarsSound;
import com.blockclover.client.magic.ClientModes;
import com.blockclover.client.magic.anim.CloverPlayerAnimations;
import com.blockclover.client.magic.book.CloverBookAura;
import com.blockclover.client.magic.book.CloverBookAuraPose;
import com.blockclover.client.magic.vfx.CloverMarsWorldVisuals;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.client.ui.battle.MoveBarPaint;
import com.blockclover.client.ui.hud.CombatStatusMarks;
import com.blockclover.client.ui.paint.CloverUiIcons;
import com.blockclover.combat.CloverLotusCombat;
import com.blockclover.combat.CloverMarsStatus;
import com.blockclover.magic.CloverGrimoireItem;
import com.blockclover.magic.CloverMarsScore;
import com.blockclover.magic.GrimoirePathRules;
import com.blockclover.network.CloverMarsEventPayload;
import com.blockclover.stats.CloverMana;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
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
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.ServerScoreboard;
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
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class MarsGrimoireScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final String HARPE = "mars_harpe";
   private static final String ARMOR = "mars_nemean_armor";
   private static final String TALOS = "mars_talos_puppet_cluster";
   private static final String SWORD = "mars_laevateinn";
   private static final String TITAN = "mars_heavy_armored_titan";
   private static final List<String> PAGES = GrimoirePathRules.order(
      "mars", List.of("mars_harpe", "mars_nemean_armor", "mars_talos_puppet_cluster", "mars_laevateinn")
   );
   private static final int SITE = 1392;
   private int enemyId;
   private int allyId;
   private Vec3 origin;
   private Vec3 mountedAt;
   private long start;
   private long pressed;
   private long punch;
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
   private String team;
   private boolean oldSpawns;
   private final List<MarsGrimoireScenario.Parked> parked = new ArrayList<>();
   private final EnumMap<SoundSource, Double> volumes = new EnumMap<>(SoundSource.class);
   private final HashMap<BlockPos, BlockState> dodgeWalls = new HashMap<>();
   private Vec3 dodgeStart;
   private Vec3 dodgeEnd;
   private long dodgeTick;

   @Override
   public String description() {
      return "Mars's mineral grimoire, independent spell commands, armor cover, live threat, mounted attacks, effects and recordings";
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
            this.team = p.getTeam() == null ? null : p.getTeam().getName();
            Inventory inventory = p.getInventory();
            this.selected = inventory.getSelectedSlot();

            for (int ix = 0; ix < inventory.getContainerSize(); ix++) {
               this.savedSlots.add(inventory.getItem(ix).copy());
            }

            return null;
         });
      });
      s.command("load_mars_site", GAME, 0.0F, "execute in minecraft:overworld run tp @a 1392.5 -60 1392.5");
      s.command("unfreeze", GAME, 0.0F, "tick unfreeze");
      s.command("daylight", GAME, 0.0F, "time set noon");
      s.command("clear_old_cast", GAME, 0.0F, "kill @e[tag=clover_qa_mars]");
      s.action(
         "equip_mineral_edition",
         GAME,
         0.3F,
         (mc, a) -> {
            CloverGrimoireItem item = (CloverGrimoireItem)BuiltInRegistries.ITEM.getValue(BlockClover.id("mars_grimoire"));
            HageQa.result(
               a,
               "four_pages_and_transformation",
               item.book().moves().stream().map(p -> p.id()).toList().equals(PAGES) && "mars_heavy_armored_titan".equals(item.book().mode()),
               item.book().toString()
            );

            for (String asset : List.of(
               "textures/grimoire/mars.png",
               "textures/grimoire/mars_glow.png",
               "textures/item/mars_grimoire.png",
               "geckolib/models/grimoire/mars.geo.json",
               "geckolib/animations/grimoire/mars.animation.json"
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
                  int y = level.getChunk(87, 87).getHeight(Types.MOTION_BLOCKING, 1392, 1392) + 1;
                  p.teleportTo(level, 1392.5, y, 1392.5, Set.of(), 0.0F, 0.0F, true);

                  for (Mob nearby : level.getEntitiesOfClass(Mob.class, new AABB(p.position(), p.position()).inflate(45.0), mobx -> mobx instanceof Enemy)) {
                     this.parked
                        .add(
                           new MarsGrimoireScenario.Parked(
                              nearby, nearby.position(), nearby.getDeltaMovement(), nearby.getYRot(), nearby.getXRot(), nearby.isNoAi()
                           )
                        );
                     nearby.setNoAi(true);
                     if (nearby.distanceToSqr(p) < 576.0) {
                        nearby.snapTo(1422.5, y, 1417.5, 0.0F, 0.0F);
                     }

                     nearby.setDeltaMovement(Vec3.ZERO);
                  }

                  a.log("Disabled natural spawning and parked " + this.parked.size() + " nearby wild enemies");

                  for (int ix = 0; ix < 2; ix++) {
                     Husk mob = (Husk)EntityTypes.HUSK.create(level, EntitySpawnReason.COMMAND);
                     mob.setNoAi(true);
                     mob.setPersistenceRequired();
                     mob.addTag("clover_qa_mars");
                     mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(180.0);
                     mob.getAttribute(Attributes.ARMOR).setBaseValue(0.0);
                     mob.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1.0);
                     mob.setHealth(180.0F);
                     mob.snapTo(p.getX(), y, p.getZ() + (ix == 0 ? 8 : -2), 180.0F, 0.0F);
                     level.addFreshEntity(mob);
                     if (ix == 0) {
                        this.enemyId = mob.getId();
                     } else {
                        this.allyId = mob.getId();
                        mob.addTag("clover_qa_mars_ally");
                     }
                  }

                  return p.position();
               }
            );
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         }
      );
      s.command("team_create", GAME, 0.0F, "team add cloverQaMineral");
      s.command("team_wearer", GAME, 0.0F, "team join cloverQaMineral @a[limit=1]");
      s.command("team_covered_ally", GAME, 0.0F, "team join cloverQaMineral @e[tag=clover_qa_mars_ally]");
      s.waitFor(
         "book_equipped",
         GAME,
         0.2F,
         12.0F,
         mc -> mc.player.getMainHandItem().getItem() instanceof CloverGrimoireItem book && book.book().id().equals("mars") && this.enemy(mc) != null
      );
      s.action("inventory_item", GAME, 0.0F, (mc, a) -> mc.gui.setScreen(new InventoryScreen(mc.player)));
      s.capture("mars_edition_in_inventory", InventoryScreen.class, 0.2F);
      s.key("close_inventory", InventoryScreen.class, 0.2F, 256);
      HageQa.drawBook(s, "mars_book", "mars");
      s.waitFor("mineral_pages_and_icons", GAME, 0.2F, 10.0F, mc -> {
         MoveBarPaint.Bar bar = BattleMode.bar();
         if (bar != null && bar.open() >= 6) {
            HashSet<String> icons = new HashSet<>();

            for (int ix = 0; ix < PAGES.size(); ix++) {
               String id = PAGES.get(ix);
               String[] art = CloverUiIcons.get("moves", id);
               if (!id.equals(bar.slots().get(ix).icon()) || art == null || art.length != 16 || !icons.add(String.join("", art))) {
                  return false;
               }
            }

            return bar.slots().stream().filter(MoveBarPaint.Slot::move).count() == PAGES.size();
         } else {
            return false;
         }
      });
      s.capture("mars_book_and_battle_pages", GAME, 0.0F);
      s.action(
         "decode_studio_recordings",
         GAME,
         0.0F,
         (mc, a) -> {
            int count = 0;

            for (String key : CloverMarsScore.BANK.clips().keySet()) {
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
               "five_audible_scores",
               CloverMarsScore.BANK
                     .scores()
                     .keySet()
                     .containsAll(List.of("mars_harpe", "mars_nemean_armor", "mars_talos_puppet_cluster", "mars_laevateinn", "mars_heavy_armored_titan"))
                  && count == CloverMarsScore.BANK.clips().size()
                  && count > 0,
               count + " actual mono buffers"
            );
         }
      );
      s.action("ally_draws_enemy_first", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         Mob foe = (Mob)p.level().getEntity(this.enemyId);
         Mob ally = (Mob)p.level().getEntity(this.allyId);
         foe.hurtServer(p.level(), p.damageSources().mobAttack(ally), 3.0F);
         foe.setTarget(ally);
         HageQa.result(a, "enemy_pursuing_ally", foe.getTarget() == ally, "target=" + foe.getTarget());
         this.previousHealth = foe.getHealth();
         return null;
      }));
      this.aim(s, "first_person", false);
      this.cast(s, "mars_harpe");
      s.waitFor("mineral_foil_on_casting_book", GAME, 0.0F, 7.0F, mc -> {
         CloverBookAuraPose drawn = CloverBookAura.lastDrawn(mc.player.getId());
         return drawn != null && drawn.element().equals("mineral") && drawn.strength() > 0.1;
      });
      s.capture("harpe_forming_first_person", GAME, 0.2F);
      s.waitFor(
         "ten_blades_earn_one_facet",
         GAME,
         0.0F,
         8.0F,
         mc -> {
            List<CloverMarsEventPayload> volley = this.events(mc);
            return volley.stream().filter(e -> e.event().equals("release") && e.step() >= 0).count() != 10L
               ? false
               : this.enemy(mc).getHealth() < this.previousHealth
                  && status(mc).facets() == 1
                  && volley.stream()
                     .filter(e -> e.event().equals("hit") && e.targetId() == this.enemyId)
                     .flatMap(e -> CloverMarsScore.BANK.scores().get("mars_harpe").get("hit/" + e.step()).stream())
                     .filter(c -> c.offset() == 0.0)
                     .anyMatch(c -> ClientMarsSound.decoded(mc.player.getId(), "mars_harpe", this.start, c.sound()));
         }
      );
      s.action("volley_threat_readback", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         Mob mob = (Mob)p.level().getEntity(this.enemyId);
         HageQa.result(a, "enemy_drawn_to_mars", mob.getTarget() == p, "target=" + mob.getTarget());
         return null;
      }));
      s.waitFor(
         "threat_target_shown_to_tank",
         GAME,
         0.0F,
         4.0F,
         mc -> CloverMarsStatus.of(this.enemy(mc)).focusId() == mc.player.getId()
            && CloverMarsStatus.of(this.enemy(mc)).focusThreat() > 0.0F
            && !CombatStatusMarks.row(this.enemy(mc)).mineral().isEmpty()
      );
      this.cast(s, "mars_nemean_armor");
      s.waitFor(
         "frontal_guard_formed",
         GAME,
         0.0F,
         8.0F,
         mc -> status(mc).armorHp() == 18.0F && ClientMarsSound.looping(mc.player.getId(), "mars_nemean_armor", this.start)
      );
      s.action(
         "strike_covered_ally",
         GAME,
         0.0F,
         (mc, a) -> HageQa.onServer(
            mc,
            p -> {
               Mob ally = (Mob)p.level().getEntity(this.allyId);
               Mob attacker = (Mob)p.level().getEntity(this.enemyId);
               ally.snapTo(p.getX(), p.getY(), p.getZ() - 1.6, 180.0F, 0.0F);
               attacker.snapTo(p.getX(), p.getY(), p.getZ() + 7.0, 180.0F, 0.0F);
               ally.setDeltaMovement(Vec3.ZERO);
               attacker.setDeltaMovement(Vec3.ZERO);
               p.setYRot(0.0F);
               p.setYHeadRot(0.0F);
               boolean allied = CloverLotusCombat.ally(p, ally);
               boolean visible = SpellClip.sees(p, ally);
               HageQa.result(
                  a,
                  "ally_in_clear_guard_lane",
                  allied && visible && CloverMarsStatus.of(p).armorHp() == 18.0F,
                  "caster="
                     + p.position()
                     + ", ally="
                     + ally.position()
                     + ", attacker="
                     + attacker.position()
                     + ", armor="
                     + CloverMarsStatus.of(p)
                     + ", allied="
                     + allied
                     + ", visible="
                     + visible
                     + ", yaw="
                     + p.getYHeadRot()
               );
               ally.invulnerableTime = 0;
               float before = ally.getHealth();
               ally.hurtServer(p.level(), p.damageSources().mobAttack(attacker), 8.0F);
               HageQa.result(
                  a, "ally_keeps_half_the_blow", Math.abs(before - ally.getHealth() - 4.0F) < 0.06, "lost " + (before - ally.getHealth()) + " of 8 health"
               );
               return null;
            }
         )
      );
      s.waitFor("cover_granted_facet", GAME, 0.0F, 6.0F, mc -> status(mc).facets() == 2 && Math.abs(status(mc).armorHp() - 14.0F) < 0.02);
      s.action("strike_the_armor", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         Mob attacker = (Mob)p.level().getEntity(this.enemyId);
         p.invulnerableTime = 0;
         p.hurtServer(p.level(), p.damageSources().mobAttack(attacker), 8.0F);
         return null;
      }));
      s.waitFor(
         "three_facets_and_status_marks",
         GAME,
         0.0F,
         5.0F,
         mc -> status(mc).facets() == 3
            && Math.abs(status(mc).armorHp() - 8.8) < 0.03
            && CombatStatusMarks.row(mc.player).cells().size() >= 2
            && !CombatStatusMarks.row(mc.player).mineral().isEmpty()
      );
      s.capture("nemean_guard_and_facets", GAME, 0.0F);
      s.action("enter_puppet_striking_distance", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         Mob foe = (Mob)p.level().getEntity(this.enemyId);
         foe.snapTo(p.getX(), p.getY(), p.getZ() + 8.0, 180.0F, 0.0F);
         a.log("Talos target is " + p.distanceTo(foe) + " blocks ahead; " + CloverMarsStatus.of(p).facets() + " Facets");
         return null;
      }));
      this.aim(s, "talos_third_person", true);
      this.cast(s, "mars_talos_puppet_cluster");
      s.capture("talos_charge", GAME, 1.65F);
      int[] seenTalos = new int[]{0};
      s.waitFor(
         "puppet_fist_and_sound",
         GAME,
         0.0F,
         8.0F,
         mc -> {
            List<CloverMarsEventPayload> history = this.events(mc);

            for (int ix = seenTalos[0]; ix < history.size(); ix++) {
               s.log("Talos " + history.get(ix));
            }

            seenTalos[0] = history.size();
            return history.stream().anyMatch(e -> e.move().equals("mars_talos_puppet_cluster") && e.event().equals("hit") && e.targetId() == this.enemyId)
               && (this.heard(mc, "mars_talos_puppet_cluster", "mars_talos_hammer") || this.heard(mc, "mars_talos_puppet_cluster", "mars_talos_hook"));
         }
      );
      this.aim(s, "sword", false);
      this.cast(s, "mars_laevateinn");
      s.waitFor("sword_hovers_for_input", GAME, 0.0F, 9.0F, mc -> status(mc).swordEnd() > mc.level.getGameTime() && status(mc).swordNext() == 0);
      s.check("hover_does_not_swing", GAME, 0.3F, mc -> !this.has(mc, "mars_laevateinn", "swing", 0));

      for (int i = 0; i < 3; i++) {
         this.swing(s, "mars_laevateinn", i);
      }

      s.waitFor("empowered_chop_costs_one", GAME, 0.0F, 7.0F, mc -> status(mc).facets() == 2 && this.has(mc, "mars_laevateinn", "ground", 2));
      s.action("release_sneak", GAME, 0.0F, (mc, a) -> mc.options.keyShift.setDown(false));
      s.waitFor("sword_ended", GAME, 0.0F, 8.0F, mc -> status(mc).swordEnd() <= mc.level.getGameTime());
      s.action("mount_setup", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         Mob mob = (Mob)p.level().getEntity(this.enemyId);
         mob.snapTo(p.getX(), p.getY(), p.getZ() + 7.0, 180.0F, 0.0F);
         Mob ally = (Mob)p.level().getEntity(this.allyId);
         ally.snapTo(p.getX() - 6.0, p.getY(), p.getZ(), 90.0F, 0.0F);
         return null;
      }));
      this.aim(s, "titan", false);
      MarsAccessQa.beforeMount(s);
      this.cast(s, "mars_heavy_armored_titan");
      s.waitFor(
         "earned_titan_mode",
         GAME,
         0.0F,
         9.0F,
         mc -> status(mc).facets() == 0 && status(mc).titanHp() == 30.0F && ClientMarsSound.looping(mc.player.getId(), "mars_heavy_armored_titan", this.start)
      );
      MarsAccessQa.mounted(s, () -> this.enemyId);
      s.action("steer", GAME, 0.0F, (mc, a) -> {
         this.mountedAt = mc.player.position();
         mc.options.keyUp.setDown(true);
      });
      s.waitFor("steering_moved_caster", GAME, 0.0F, 6.0F, mc -> mc.player.position().subtract(this.mountedAt).horizontalDistance() > 0.65);
      s.action("release_steer", GAME, 0.0F, (mc, a) -> mc.options.keyUp.setDown(false));

      for (int i = 0; i < 3; i++) {
         this.swing(s, "mars_heavy_armored_titan", i);
      }

      s.action("titan_observer", GAME, 0.0F, (mc, a) -> {
         Vec3 center = mc.player.position().add(0.0, 3.1, 1.3);
         this.observe(mc, center, center.add(17.0, 6.0, 9.0));
      });
      s.capture("titan_full_armor", GAME, 0.12F);
      s.action("dismount", GAME, 0.0F, (mc, a) -> KeyMapping.click(ClientModes.SPIRIT_DIVE.getKey()));
      s.waitFor(
         "dismounted_and_loop_stopped",
         GAME,
         0.0F,
         8.0F,
         mc -> status(mc).titanHp() == 0.0F && !ClientMarsSound.looping(mc.player.getId(), "mars_heavy_armored_titan", this.start)
      );
      s.waitFor(
         "titan_dust_and_rubble",
         GAME,
         0.0F,
         4.0F,
         mc -> this.events(mc)
            .stream()
            .anyMatch(e -> e.move().equals("mars_heavy_armored_titan") && e.event().equals("off") && mc.level.getGameTime() - e.tick() >= 16L)
      );
      s.capture("titan_crumbling", GAME, 0.0F);
      s.action("return_to_wearer", GAME, 0.0F, (mc, a) -> mc.setCameraEntity(mc.player));
      this.defense(s);
      s.action("retire_targets", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         for (int id : new int[]{this.enemyId, this.allyId}) {
            if (p.level().getEntity(id) instanceof Mob m) {
               m.discard();
            }
         }

         return null;
      }));
      s.command("remove_test_team", GAME, 0.0F, "team remove cloverQaMineral");
      s.action(
         "restore_player",
         GAME,
         0.0F,
         (mc, a) -> {
            if (BattleMode.on() != this.oldBattle) {
               KeyMapping.click(BattleMode.KEY.getKey());
            }

            mc.setCameraEntity(mc.player);
            mc.options.setCameraType(this.oldView);
            this.volumes.forEach((bus, value) -> mc.options.getSoundSourceOptionInstance(bus).set(value));
            HageQa.onServer(
               mc,
               p -> {
                  for (int ix = 0; ix < this.savedSlots.size(); ix++) {
                     p.getInventory().setItem(ix, this.savedSlots.get(ix));
                  }

                  p.getInventory().setSelectedSlot(this.selected);

                  for (MarsGrimoireScenario.Parked old : this.parked) {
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
                  p.level().getServer().setDifficulty(this.oldDifficulty, true);
                  p.setGameMode(this.mode);
                  p.setHealth(this.health);
                  p.getFoodData().setFoodLevel(this.food);
                  CloverMana.set(p, this.mana);
                  ServerScoreboard board = p.level().getScoreboard();
                  if (this.team != null && board.getPlayerTeam(this.team) != null) {
                     board.addPlayerToTeam(p.getScoreboardName(), board.getPlayerTeam(this.team));
                  }

                  return p.teleportTo(
                     p.level().getServer().getLevel(this.homeDimension), this.home.x, this.home.y, this.home.z, Set.of(), this.yaw, this.pitch, true
                  );
               }
            );
         }
      );
      s.done(GAME, 0.0F);
   }

   private static CloverMarsStatus status(Minecraft mc) {
      return CloverMarsStatus.of(mc.player);
   }

   private void defense(ClientAudit.Script s) {
      s.waitFor("land_after_titan", GAME, 0.0F, 6.0F, mc -> status(mc).speed() >= 1.0F && mc.player.onGround());
      this.aim(s, "guard_against_enemy", false);
      s.action("hold_use", GAME, 0.0F, (mc, a) -> mc.options.keyUse.setDown(true));
      s.waitFor("physical_guard_active", GAME, 0.0F, 5.0F, mc -> status(mc).guarding());
      s.action(
         "guard_front_hit",
         GAME,
         0.0F,
         (mc, a) -> HageQa.onServer(
            mc,
            p -> {
               Mob attacker = (Mob)p.level().getEntity(this.enemyId);
               p.invulnerableTime = 0;
               float before = p.getHealth();
               p.hurtServer(p.level(), p.damageSources().mobAttack(attacker), 8.0F);
               HageQa.result(
                  a,
                  "front_guard_mitigated",
                  Math.abs(before - p.getHealth() - 2.0F) < 0.05,
                  "8 incoming, " + (before - p.getHealth()) + " taken with no armor"
               );
               return null;
            }
         )
      );
      s.action("guard_release", GAME, 0.0F, (mc, a) -> mc.options.keyUse.setDown(false));
      s.waitFor("physical_guard_released", GAME, 0.0F, 5.0F, mc -> !status(mc).guarding());
      s.action("dodge_lane", GAME, 0.2F, (mc, a) -> this.dodgeStart = HageQa.onServer(mc, p -> {
         Vec3 feet = this.origin.add(10.0, 0.0, 0.0);
         p.teleportTo(p.level(), feet.x, feet.y, feet.z, Set.of(), 0.0F, 0.0F, true);
         p.setDeltaMovement(Vec3.ZERO);
         return feet;
      }));
      s.waitFor("at_dodge_lane", GAME, 0.0F, 5.0F, mc -> mc.player.position().distanceToSqr(this.dodgeStart) < 0.03);
      s.action("dodge_open_ground", GAME, 0.0F, (mc, a) -> {
         this.dodgeTick = mc.level.getGameTime();
         KeyMapping.click(ClientMarsDefense.DODGE.getKey());
      });
      s.waitFor("dodge_crossed_two_blocks", GAME, 0.0F, 6.0F, mc -> mc.player.position().subtract(this.dodgeStart).horizontalDistance() > 1.9);
      s.action("dodge_pressed_on_cooldown", GAME, 0.05F, (mc, a) -> {
         this.dodgeEnd = mc.player.position();
         KeyMapping.click(ClientMarsDefense.DODGE.getKey());
      });
      s.check("second_dodge_rejected", GAME, 0.38F, mc -> mc.player.position().subtract(this.dodgeEnd).horizontalDistance() < 0.55);
      s.action("wall_for_physical_dodge", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         p.teleportTo(p.level(), this.dodgeStart.x, this.dodgeStart.y, this.dodgeStart.z, Set.of(), 0.0F, 0.0F, true);
         p.setDeltaMovement(Vec3.ZERO);
         BlockPos center = BlockPos.containing(this.dodgeStart);

         for (int dx : new int[]{-2, 2}) {
            for (int y = 0; y < 2; y++) {
               BlockPos pos = center.offset(dx, y, 0);
               this.dodgeWalls.put(pos, p.level().getBlockState(pos));
               p.level().setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
            }
         }

         return null;
      }));
      s.waitFor(
         "dodge_ready_again",
         GAME,
         0.0F,
         5.0F,
         mc -> mc.level.getGameTime() >= this.dodgeTick + 25L && mc.player.position().distanceToSqr(this.dodgeStart) < 0.04
      );
      s.action("dodge_into_wall", GAME, 0.0F, (mc, a) -> KeyMapping.click(ClientMarsDefense.DODGE.getKey()));
      s.check("physical_wall_stopped_dodge", GAME, 0.45F, mc -> {
         double distance = mc.player.position().subtract(this.dodgeStart).horizontalDistance();
         return distance > 0.6 && distance < 1.45;
      });
      s.action("restore_dodge_site", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         this.dodgeWalls.forEach((pos, block) -> p.level().setBlockAndUpdate(pos, block));
         return null;
      }));
   }

   private Mob enemy(Minecraft mc) {
      return (Mob)mc.level.getEntity(this.enemyId);
   }

   private void observe(Minecraft mc, Vec3 center, Vec3 eye) {
      ArmorStand camera = new ArmorStand(mc.level, eye.x, eye.y, eye.z);
      float[] look = CloverAimMath.rotation(center.subtract(camera.getEyePosition()));
      camera.snapTo(eye.x, eye.y, eye.z, look[0], look[1]);
      camera.setYHeadRot(look[0]);
      mc.setCameraEntity(camera);
   }

   private List<CloverMarsEventPayload> events(Minecraft mc) {
      return ClientMarsEffects.events(mc.player.getId(), this.start);
   }

   private int audio(Minecraft mc, String move) {
      return ClientMarsSound.decoded(mc.player.getId(), move, this.start);
   }

   private boolean heard(Minecraft mc, String move, String sound) {
      return ClientMarsSound.decoded(mc.player.getId(), move, this.start, "mars/" + sound);
   }

   private boolean has(Minecraft mc, String move, String event, int step) {
      return this.events(mc).stream().anyMatch(e -> e.move().equals(move) && e.event().equals(event) && e.step() == step);
   }

   private void aim(ClientAudit.Script s, String name, boolean third) {
      s.action(name + "_camera", GAME, 0.0F, (mc, a) -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
      int[] ready = new int[]{0};
      s.waitFor(
         name + "_aim", GAME, 0.0F, 12.0F, mc -> this.enemy(mc) != null && MagnaGrimoireScenario.aimAt(mc, this.enemy(mc).getBoundingBox().getCenter(), ready)
      );
   }

   private void cast(ClientAudit.Script s, String move) {
      s.action(move + "_key", GAME, 0.0F, (mc, a) -> {
         this.pressed = mc.level.getGameTime();
         this.start = -1L;
         if ("mars_heavy_armored_titan".equals(move)) {
            KeyMapping.click(ClientModes.SPIRIT_DIVE.getKey());
         } else {
            HageQa.castPage(mc, move);
         }
      });
      s.waitFor(move + "_cast", GAME, 0.0F, 9.0F, mc -> {
         CloverMarsEventPayload event = ClientMarsEffects.latest(mc.player.getId(), move);
         if (event != null && event.start() >= this.pressed - 5L) {
            this.start = event.start();
            return true;
         } else {
            return false;
         }
      });
      int[] observed = new int[]{-1};
      s.waitFor(move + "_drawn", GAME, 0.0F, 10.0F, mc -> {
         int marks = 0;
         long submitted = CloverMarsWorldVisuals.drawn(move);
         double pose = ClientMarsEffects.poseTick(mc.player.getId(), move, mc.level.getGameTime());
         boolean rig = CloverPlayerAnimations.rig(move) != null;
         int decoded = this.audio(mc, move);
         if (submitted > 0L) {
            marks |= 1;
         }

         if (pose > 0.0) {
            marks |= 2;
         }

         if (rig) {
            marks |= 4;
         }

         if (decoded > 0) {
            marks |= 8;
         }

         if (marks != observed[0]) {
            s.log(move + " age=" + (mc.level.getGameTime() - this.start) + " submitted=" + submitted + " pose=" + pose + " rig=" + rig + " decoded=" + decoded);
            observed[0] = marks;
         }

         return marks == 15;
      });
   }

   private void swing(ClientAudit.Script s, String move, int i) {
      String name = move + "_swing_" + (i + 1);
      if (i > 0) {
         s.waitFor(name + "_ready", GAME, 0.0F, 8.0F, mc -> (move.equals("mars_heavy_armored_titan") ? status(mc).titanNext() : status(mc).swordNext()) == i);
      }

      if (move.equals("mars_laevateinn") && i == 2) {
         s.action("offer_crystal", GAME, 0.0F, (mc, a) -> mc.options.keyShift.setDown(true));
         s.waitFor("crouch", GAME, 0.15F, 4.0F, mc -> mc.player.isShiftKeyDown());
         s.action(
            "finisher_ready_on_server",
            GAME,
            0.0F,
            (mc, a) -> HageQa.onServer(
               mc,
               p -> {
                  CloverMarsStatus state = CloverMarsStatus.of(p);
                  HageQa.result(
                     a,
                     "three_facets_offered",
                     p.isShiftKeyDown() && state.facets() == 3,
                     "sneak=" + p.isShiftKeyDown() + ", facets=" + state.facets() + ", expire in " + (state.facetEnd() - p.level().getGameTime())
                  );
                  return null;
               }
            )
         );
      }

      s.action(name + "_command", GAME, 0.0F, (mc, a) -> {
         this.punch = mc.level.getGameTime();
         this.previousHealth = this.enemy(mc).getHealth();
         a.log(name + " starting with " + status(mc).facets() + " Facets; defender " + this.previousHealth + " hp, sneak=" + mc.player.isShiftKeyDown());
         if (move.equals("mars_heavy_armored_titan")) {
            KeyMapping.click(mc.options.keyAttack.getKey());
         } else {
            HageQa.castPage(mc, move);
         }
      });
      String heard = move.equals("mars_heavy_armored_titan")
         ? List.of("mars_titan_jab_weight", "mars_titan_hook_weight", "mars_titan_slam_weight").get(i)
         : List.of("mars_laev_hit_l", "mars_laev_hit_r", "mars_laev_hit_end").get(i);
      int[] lastSize = new int[]{-1};
      s.waitFor(
         name + "_connected",
         GAME,
         0.0F,
         9.0F,
         mc -> {
            List<CloverMarsEventPayload> history = this.events(mc);
            if (lastSize[0] != history.size()) {
               lastSize[0] = history.size();
               if (!history.isEmpty()) {
                  s.log(name + " " + history.getLast() + " defender=" + this.enemy(mc).getHealth() + " sound=" + this.heard(mc, move, heard));
               }
            }

            return this.has(mc, move, "hit", i)
               && this.enemy(mc).getHealth() < this.previousHealth
               && mc.level.getGameTime() >= this.punch
               && this.heard(mc, move, heard);
         }
      );
      s.action(
         name + "_result",
         GAME,
         0.0F,
         (mc, a) -> a.log(name + " spent/retained Facets: " + status(mc).facets() + "; actual damage " + (this.previousHealth - this.enemy(mc).getHealth()))
      );
      if (i == 2 || move.equals("mars_heavy_armored_titan") && i == 0) {
         s.action(name + "_observer", GAME, 0.0F, (mc, a) -> {
            Vec3 center = this.origin.add(0.0, 1.9, 3.1);
            this.observe(mc, center, center.add(10.0, 1.5, 2.0));
         });
         s.capture(name + "_side", GAME, 0.1F);
         s.action(name + "_player", GAME, 0.0F, (mc, a) -> mc.setCameraEntity(mc.player));
      }
   }

   private record Parked(Mob mob, Vec3 position, Vec3 motion, float yaw, float pitch, boolean noAi) {
   }
}
