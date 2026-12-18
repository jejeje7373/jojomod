package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.aim.CloverAimMath;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.ClientMimosaEffects;
import com.blockclover.client.magic.ClientMimosaSound;
import com.blockclover.client.magic.ClientModes;
import com.blockclover.client.magic.vfx.CloverMoveVfxRenderer;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.client.ui.battle.MoveBarPaint;
import com.blockclover.client.ui.hud.CombatStatusMarks;
import com.blockclover.client.ui.paint.CloverUiIcons;
import com.blockclover.combat.CloverLotusCombat;
import com.blockclover.combat.CloverMimosaCombat;
import com.blockclover.combat.CloverMimosaStatus;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverGrimoireItem;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverMimosaKit;
import com.blockclover.magic.GrimoirePathRules;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.CloverMimosaEventPayload;
import com.blockclover.stats.CloverMana;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.ArrowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class MimosaGrimoireScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final int SITE = 1550;
   private final Map<SoundSource, Double> volumes = new EnumMap<>(SoundSource.class);
   private Vec3 ground;
   private int enemy;
   private final int[] patients = new int[2];
   private long castStart;
   private float beforeHeal;
   private double mana;
   private Difficulty difficulty;

   @Override
   public String description() {
      return "Mimosa's five pages, robe, placed basket and continuous healing sounds";
   }

   @Override
   public void build(ClientAudit.Script s) {
      HageQa.allPages(s);
      s.waitFor("enter_world", ClientAudit.AnyScreen.class, 0.2F, 25.0F, mc -> {
         if (mc.gui.screen() instanceof QuestMonthScreen month) {
            month.onClose();
         }

         return mc.level != null && mc.gui.screen() == null;
      });
      s.command("load_site", GAME, 0.0F, "execute in minecraft:overworld run tp @a[limit=1] 1550.5 -60 1550.5");
      s.command("resume_ticks", GAME, 0.0F, "tick unfreeze");
      s.command("daylight", GAME, 0.0F, "time set noon");
      s.action(
         "equip_plant_grimoire",
         GAME,
         0.25F,
         (mc, a) -> {
            CloverGrimoireItem book = (CloverGrimoireItem)BuiltInRegistries.ITEM.getValue(BlockClover.id("mimosa_grimoire"));
            HageQa.result(
               a,
               "five_pages_and_robe",
               book.book().moves().stream().map(CloverGrimoires.Move::id).toList().equals(GrimoirePathRules.order("mimosa", CloverMimosaKit.PAGES))
                  && "mimosa_princess_healing_flower_robe".equals(book.book().mode())
                  && CloverGrimoires.move("mimosa_magic_cannon_flower") == null,
               book.book().toString()
            );

            for (SoundSource bus : Set.of(SoundSource.MASTER, SoundSource.PLAYERS)) {
               OptionInstance<Double> knob = mc.options.getSoundSourceOptionInstance(bus);
               this.volumes.put(bus, (Double)knob.get());
               knob.set(bus == SoundSource.MASTER ? 1.0E-6 : 1.0);
            }

            this.ground = HageQa.onServer(
               mc,
               p -> {
                  ServerLevel level = p.level();
                  this.difficulty = level.getDifficulty();
                  if (this.difficulty == Difficulty.PEACEFUL) {
                     level.getServer().setDifficulty(Difficulty.NORMAL, true);
                  }

                  int y = level.getChunk(96, 96).getHeight(Types.MOTION_BLOCKING, 1550, 1550) + 1;
                  AABB site = new AABB(1538.0, y - 4, 1538.0, 1562.0, y + 8, 1562.0);

                  for (Entity old : level.getEntities(
                     p,
                     site,
                     e -> e.entityTags().contains("clover_qa_mimosa")
                        || e.entityTags().contains("clover_qa_mimosa_ally")
                        || e instanceof ItemEntity item && item.getItem().is(Items.ROTTEN_FLESH)
                  )) {
                     old.discard();
                  }

                  p.setGameMode(GameType.SURVIVAL);
                  p.teleportTo(level, 1550.5, y, 1550.5, Set.of(), 0.0F, 0.0F, true);
                  p.getInventory().setSelectedSlot(0);
                  p.getInventory().setItem(0, new ItemStack(book));
                  p.getFoodData().setFoodLevel(8);
                  p.setHealth(p.getMaxHealth() * 0.4F);
                  this.beforeHeal = p.getHealth();
                  CloverMana.fill(p);
                  this.mana = CloverMana.current(p);
                  Husk foe = (Husk)EntityTypes.HUSK.create(level, EntitySpawnReason.COMMAND);
                  foe.setNoAi(true);
                  foe.setPersistenceRequired();
                  foe.addTag("clover_qa_mimosa");
                  foe.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100.0);
                  foe.setHealth(100.0F);
                  foe.snapTo(p.getX() + 4.0, y, p.getZ() + 3.0, 150.0F, 0.0F);
                  level.addFreshEntity(foe);
                  this.enemy = foe.getId();
                  return p.position();
               }
            );
            mc.player.getInventory().setSelectedSlot(0);
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         }
      );
      HageQa.drawBook(s, "mimosa_book", "mimosa");
      s.waitFor("five_page_icons_and_mode", GAME, 0.1F, 12.0F, mc -> {
         MoveBarPaint.Bar bar = BattleMode.bar();
         if (bar != null && bar.open() >= 6 && bar.mode() != null && "mimosa_princess_healing_flower_robe".equals(bar.mode().icon())) {
            List<String> pages = GrimoirePathRules.order("mimosa", CloverMimosaKit.PAGES);

            for (int i = 0; i < pages.size(); i++) {
               if (!pages.get(i).equals(bar.slots().get(i).icon()) || CloverUiIcons.get("moves", pages.get(i)) == null) {
                  return false;
               }
            }

            return true;
         } else {
            return false;
         }
      });
      s.capture("plant_grimoire_and_pages", GAME, 0.0F);
      s.action("hold_touch_page", GAME, 0.0F, (mc, a) -> {
         aim(mc, this.ground.add(-3.0, 1.0, 0.0));
         BattleMode.slotKey(HageQa.page(mc, "mimosa_healing_flower_touch")).setDown(true);
         HageQa.castPage(mc, "mimosa_healing_flower_touch");
      });
      s.waitFor(
         "touch_heals_and_sustains",
         GAME,
         0.0F,
         15.0F,
         mc -> sound(mc, "mimosa_healing_flower_touch", "held") && mc.player.getHealth() > this.beforeHeal && CloverMana.current(mc.player) < this.mana
      );
      s.capture("touch_held", GAME, 0.0F);
      s.action("release_touch_page", GAME, 0.0F, (mc, a) -> BattleMode.slotKey(HageQa.page(mc, "mimosa_healing_flower_touch")).setDown(false));
      s.waitFor(
         "touch_releases", GAME, 0.0F, 8.0F, mc -> !sound(mc, "mimosa_healing_flower_touch", "held") && status(mc).healingUntil() <= mc.level.getGameTime()
      );
      this.cast(s, "mimosa_flower_of_truth", "truth", true);
      s.waitFor("roots_bind", GAME, 0.0F, 12.0F, mc -> this.victimHere(mc) && CloverMimosaStatus.of(this.victim(mc)).boundUntil() > mc.level.getGameTime());
      s.capture("flower_of_truth", GAME, 0.0F);
      s.waitFor(
         "bloom_weakens_and_damages",
         GAME,
         0.0F,
         10.0F,
         mc -> this.victimHere(mc) && this.victim(mc).getHealth() < 100.0F && CloverMimosaStatus.of(this.victim(mc)).weakenUntil() > mc.level.getGameTime()
      );
      this.cast(s, "mimosa_magic_flower_guidepost", "guidepost", false);
      s.waitFor(
         "map_marks_and_outlines",
         GAME,
         0.0F,
         15.0F,
         mc -> this.victimHere(mc)
            && CloverMimosaStatus.of(this.victim(mc)).markUntil() > mc.level.getGameTime()
            && ClientMimosaEffects.outlineUntil(this.enemy) > mc.level.getGameTime()
            && !CombatStatusMarks.row(this.victim(mc)).cells().isEmpty()
      );
      s.capture("guidepost_and_mark", GAME, 0.0F);
      this.profile(s, "guidepost_marked_enemy", mc -> this.victim(mc).position());
      this.cast(s, "mimosa_dream_healing_flower_basket", "worn_basket", false);
      s.waitFor(
         "shelter_heals_and_sustains",
         GAME,
         0.0F,
         15.0F,
         mc -> status(mc).sheltered() && status(mc).shieldPercent() == 100 && sound(mc, "mimosa_dream_healing_flower_basket", "held")
      );
      s.action("strike_occupied_basket", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         float hp = p.getHealth();
         p.hurtServer(p.level(), p.damageSources().mobAttack((LivingEntity)p.level().getEntity(this.enemy)), 4.0F);
         HageQa.result(a, "shield_absorbs_blow", p.getHealth() >= hp, hp + " to " + p.getHealth());
         return null;
      }));
      s.waitFor("shield_changed", GAME, 0.0F, 8.0F, mc -> status(mc).sheltered() && status(mc).shieldPercent() < 100);
      s.capture("basket_with_patient", GAME, 0.0F);
      this.profile(s, "basket_profile", mc -> mc.player.position());
      this.leave(s, "normal");
      s.action("stage_two_injured_allies", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         for (int i = 0; i < this.patients.length; i++) {
            Husk ally = (Husk)EntityTypes.HUSK.create(p.level(), EntitySpawnReason.COMMAND);
            ally.setNoAi(true);
            ally.setPersistenceRequired();
            ally.addTag("clover_qa_mimosa_ally");
            if (i == 0) {
               ally.addTag("clover_qa_mimosa_rescuer");
            }

            ally.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100.0);
            ally.setHealth(20 + i * 10);
            ally.snapTo(p.getX() - 4.0, p.getY(), p.getZ() + 3 * i, 90.0F, 0.0F);
            p.level().addFreshEntity(ally);
            this.patients[i] = ally.getId();
         }

         return null;
      }));
      s.command("create_allied_team", GAME, 0.0F, "team add cloverQaPlant");
      s.command("caster_team", GAME, 0.0F, "team join cloverQaPlant @a[limit=1]");
      s.command("patients_team", GAME, 0.0F, "team join cloverQaPlant @e[tag=clover_qa_mimosa_ally]");
      s.action("start_robe", GAME, 0.0F, (mc, a) -> {
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         KeyMapping.click(ClientModes.SPIRIT_DIVE.getKey());
      });
      s.waitFor(
         "robe_held_and_audible",
         GAME,
         0.0F,
         18.0F,
         mc -> status(mc).worn() && status(mc).noSprint() && sound(mc, "mimosa_princess_healing_flower_robe", "held")
      );
      s.capture("robe_with_grimoire", GAME, 0.0F);
      this.profile(s, "robe_profile", mc -> mc.player.position());
      s.action("auto_heal_page", GAME, 0.0F, (mc, a) -> HageQa.castPage(mc, "mimosa_healing_flower_touch"));
      s.waitFor(
         "one_press_heals_both_allies_in_robe",
         GAME,
         0.0F,
         14.0F,
         mc -> {
            if (sound(mc, "mimosa_healing_flower_touch", "held") && status(mc).worn()) {
               for (int i = 0; i < this.patients.length; i++) {
                  if (!(mc.level.getEntity(this.patients[i]) instanceof LivingEntity t)
                     || CloverMimosaStatus.of(t).healingUntil() <= mc.level.getGameTime()
                     || t.getHealth() <= 20 + i * 10) {
                     return false;
                  }
               }

               return true;
            } else {
               return false;
            }
         }
      );
      s.action("remove_robe", GAME, 0.0F, (mc, a) -> KeyMapping.click(ClientModes.SPIRIT_DIVE.getKey()));
      s.waitFor("robe_releases", GAME, 0.0F, 10.0F, mc -> !status(mc).worn() && !sound(mc, "mimosa_princess_healing_flower_robe", "held"));
      s.waitFor("book_ready_after_robe_recovery", GAME, 0.0F, 8.0F, mc -> !mc.player.getCooldowns().isOnCooldown(mc.player.getMainHandItem()));
      s.waitFor("basket_page_ready_again", GAME, 0.0F, 50.0F, mc -> CloverMimosaKit.cooldownLeft(mc.player, "mimosa_dream_healing_flower_basket", 0.0F) <= 0.0F);
      s.action("aim_placed_variant", GAME, 0.0F, (mc, a) -> {
         aim(mc, this.ground.add(2.4, 0.0, 0.0));
         mc.options.keyShift.setDown(true);
      });
      s.waitFor("crouch_reaches_player", GAME, 0.0F, 5.0F, mc -> mc.player.isShiftKeyDown());
      int[] placed = new int[]{0};
      s.waitFor("placed_variant_aimed", GAME, 0.0F, 10.0F, mc -> ShoulderAimScenario.aimAt(mc, this.ground.add(2.4, 0.0, 0.0), placed));
      s.action(
         "place_basket",
         GAME,
         0.15F,
         (mc, a) -> {
            HageQa.onServer(
               mc,
               p -> {
                  Vec3 point = CloverCastService.aim(p, p.level());
                  boolean ready = p.isShiftKeyDown() && CloverMimosaCombat.allows(p, "mimosa_dream_healing_flower_basket", point);
                  HageQa.result(
                     a,
                     "can_plant_on_aimed_ground",
                     ready,
                     "crouching="
                        + p.isShiftKeyDown()
                        + " mana="
                        + CloverMana.current(p)
                        + " page cooldown="
                        + CloverMimosaKit.cooldownLeft(p, "mimosa_dream_healing_flower_basket", 0.0F)
                        + " book cooling="
                        + p.getCooldowns().isOnCooldown(p.getMainHandItem())
                        + " feet="
                        + p.position()
                        + " aim="
                        + point
                  );
                  return null;
               }
            );
            HageQa.castPage(mc, "mimosa_dream_healing_flower_basket");
         }
      );
      s.action(
         "server_started_placed_basket",
         GAME,
         0.4F,
         (mc, a) -> HageQa.onServer(
            mc,
            p -> {
               CloverCastService.Running cast = CloverCastService.casting(p);
               HageQa.result(
                  a,
                  "placed_cast_started",
                  cast != null && "mimosa_dream_healing_flower_basket".equals(cast.moveId()),
                  "cast=" + cast + " crouching=" + p.isShiftKeyDown() + " aim=" + CloverCastService.aim(p, p.level())
               );
               return null;
            }
         )
      );
      s.waitFor("placed_take", GAME, 0.0F, 9.0F, mc -> {
         CastStartPayload cast = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
         if (cast != null && "mimosa_dream_healing_flower_basket".equals(cast.moveId()) && ClientMimosaEffects.placed(mc.player.getId(), cast.startTick())) {
            this.castStart = cast.startTick();
            return true;
         } else {
            return false;
         }
      });
      s.action("release_placement_crouch", GAME, 0.0F, (mc, a) -> mc.options.keyShift.setDown(false));
      s.waitFor(
         "empty_bed_ready",
         GAME,
         0.0F,
         15.0F,
         mc -> {
            CloverMimosaEventPayload p = ClientMimosaEffects.events(mc.player.getId(), this.castStart, "mimosa_dream_healing_flower_basket").last("plant");
            return p != null
               && mc.level.getGameTime() >= p.tick() + CloverMimosaKit.placed().growTicks() + 2L
               && !sound(mc, "mimosa_dream_healing_flower_basket", "held")
               && !status(mc).sheltered();
         }
      );
      s.capture("placed_open_basket", GAME, 0.0F);
      this.profile(s, "placed_basket_profile", mc -> this.plantPoint(mc));
      s.action("enter_with_interact_key", GAME, 0.0F, (mc, a) -> {
         aim(mc, this.plantPoint(mc).add(0.0, 0.7, 0.0));
         KeyMapping.click(mc.options.keySwapOffhand.getKey());
      });
      s.waitFor("entry_starts_held_sound", GAME, 0.0F, 9.0F, mc -> status(mc).sheltered() && sound(mc, "mimosa_dream_healing_flower_basket", "held"));
      this.leave(s, "placed");
      s.command("form_rescue_team", GAME, 0.0F, "team add cloverQaRoots");
      s.command("victim_team", GAME, 0.0F, "team join cloverQaRoots @e[tag=clover_qa_mimosa]");
      s.command("rescuer_team", GAME, 0.0F, "team join cloverQaRoots @e[tag=clover_qa_mimosa_rescuer]");
      s.action(
         "rescuer_takes_firing_position",
         GAME,
         0.0F,
         (mc, a) -> HageQa.onServer(
            mc,
            p -> {
               LivingEntity foe = (LivingEntity)p.level().getEntity(this.enemy);
               LivingEntity helper = (LivingEntity)p.level().getEntity(this.patients[0]);
               helper.snapTo(foe.getX() + 5.0, foe.getY(), foe.getZ(), 90.0F, 0.0F);
               HageQa.result(
                  a,
                  "rescuer_allied_only_with_patient",
                  CloverLotusCombat.ally(helper, foe) && !CloverLotusCombat.ally(helper, p),
                  "rescuer=" + helper.getId() + " patient=" + foe.getId()
               );
               return null;
            }
         )
      );
      this.cast(s, "mimosa_flower_of_truth", "rescue_truth", true);
      s.waitFor(
         "roots_ready_for_rescue",
         GAME,
         0.0F,
         9.0F,
         mc -> {
            CastStartPayload current = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
            if (current != null
               && "mimosa_flower_of_truth".equals(current.moveId())
               && CloverMimosaStatus.of(this.victim(mc)).boundUntil() > mc.level.getGameTime()) {
               this.castStart = current.startTick();
               return true;
            } else {
               return false;
            }
         }
      );
      float[] healthAtShot = new float[]{0.0F};
      s.action(
         "teammate_shoots_roots",
         GAME,
         0.0F,
         (mc, a) -> HageQa.onServer(
            mc,
            p -> {
               LivingEntity foe = (LivingEntity)p.level().getEntity(this.enemy);
               LivingEntity helper = (LivingEntity)p.level().getEntity(this.patients[0]);
               AbstractArrow arrow = ((ArrowItem)Items.ARROW).createArrow(p.level(), new ItemStack(Items.ARROW), helper, new ItemStack(Items.BOW));
               Vec3 aim = foe.getBoundingBox().getCenter().subtract(arrow.position());
               arrow.shoot(aim.x, aim.y, aim.z, 2.6F, 0.0F);
               healthAtShot[0] = foe.getHealth();
               HageQa.result(
                  a,
                  "teammate_arrow_fired",
                  p.level().addFreshEntity(arrow) && arrow.getOwner() == helper,
                  "arrow=" + arrow.getId() + " eye=" + arrow.position() + " range=" + aim.length() + " patient hp=" + healthAtShot[0]
               );
               return null;
            }
         )
      );
      s.waitFor(
         "broken_roots_free_target_before_bloom",
         GAME,
         0.0F,
         6.0F,
         mc -> {
            ClientMimosaEffects.Events events = ClientMimosaEffects.events(mc.player.getId(), this.castStart, "mimosa_flower_of_truth");
            CloverMimosaStatus marks = CloverMimosaStatus.of(this.victim(mc));
            CloverMimosaEventPayload broken = events.last("sprout_break");
            CloverMimosaEventPayload hit = events.last("shield");
            return broken != null
               && broken.targetId() == this.enemy
               && hit != null
               && hit.targetId() == this.patients[0]
               && hit.value() == this.enemy
               && marks.boundUntil() <= mc.level.getGameTime()
               && marks.weakenUntil() <= mc.level.getGameTime();
         }
      );
      s.capture("flower_of_truth_broken", GAME, 0.15F);
      s.waitFor(
         "rescue_bloom_time_elapsed",
         GAME,
         0.0F,
         4.0F,
         mc -> mc.level.getGameTime()
            > this.castStart
               + CloverMimosaKit.page("mimosa_flower_of_truth").castAt()
               + CloverMimosaKit.page("mimosa_flower_of_truth").tellTicks()
               + CloverMimosaKit.page("mimosa_flower_of_truth").bloomTicks()
               + 2L
      );
      s.action(
         "rescue_result",
         GAME,
         0.0F,
         (mc, a) -> {
            ClientMimosaEffects.Events events = ClientMimosaEffects.events(mc.player.getId(), this.castStart, "mimosa_flower_of_truth");
            LivingEntity foe = this.victim(mc);
            HageQa.result(
               a,
               "broken_sprout_spared_its_patient",
               events.all("sprout_bloom").stream().noneMatch(hit -> hit.targetId() == this.enemy) && foe.getHealth() == healthAtShot[0],
               "patient="
                  + this.enemy
                  + " health="
                  + healthAtShot[0]
                  + " -> "
                  + foe.getHealth()
                  + " bind="
                  + events.last("sprout_bind")
                  + " arrow="
                  + events.last("shield")
                  + " break="
                  + events.last("sprout_break")
                  + " bloom="
                  + events.last("sprout_bloom")
            );
         }
      );
      s.command("remove_rescue_team", GAME, 0.0F, "team remove cloverQaRoots");
      s.command("remove_allied_team", GAME, 0.0F, "team remove cloverQaPlant");
      s.action("restore", GAME, 0.0F, (mc, a) -> {
         HageQa.result(a, "spell_renderer_survived", !CloverMoveVfxRenderer.suppressed(), "third person and an external observer");
         this.volumes.forEach((bus, value) -> mc.options.getSoundSourceOptionInstance(bus).set(value));
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         if (BattleMode.on()) {
            KeyMapping.click(BattleMode.KEY.getKey());
         }

         HageQa.onServer(mc, p -> {
            if (p.level().getEntity(this.enemy) instanceof LivingEntity foe) {
               foe.discard();
            }

            for (int patient : this.patients) {
               if (p.level().getEntity(patient) instanceof LivingEntity ally) {
                  ally.discard();
               }
            }

            if (this.difficulty == Difficulty.PEACEFUL) {
               p.level().getServer().setDifficulty(this.difficulty, true);
            }

            p.getInventory().clearContent();
            p.setGameMode(GameType.CREATIVE);
            p.getFoodData().setFoodLevel(20);
            p.setHealth(p.getMaxHealth());
            CloverMana.fill(p);
            return null;
         });
      });
      s.done(GAME, 0.2F);
   }

   private Vec3 plantPoint(Minecraft mc) {
      CloverMimosaEventPayload plant = ClientMimosaEffects.events(mc.player.getId(), this.castStart, "mimosa_dream_healing_flower_basket").last("plant");
      return plant != null ? plant.pos() : this.ground.add(2.4, 0.0, 0.0);
   }

   private void profile(ClientAudit.Script s, String name, Function<Minecraft, Vec3> subject) {
      s.action(name + "_camera", GAME, 0.0F, (mc, a) -> {
         Vec3 pos = subject.apply(mc).add(4.0, 0.25, 0.0);
         ArmorStand camera = new ArmorStand(mc.level, pos.x, pos.y, pos.z);
         camera.snapTo(pos.x, pos.y, pos.z, 90.0F, 8.0F);
         camera.setYHeadRot(90.0F);
         mc.setCameraEntity(camera);
      });
      s.capture(name, GAME, 0.15F);
      s.action(name + "_return", GAME, 0.0F, (mc, a) -> mc.setCameraEntity(mc.player));
   }

   private void cast(ClientAudit.Script s, String move, String label, boolean target) {
      s.action(label + "_aim", GAME, 0.3F, (mc, a) -> aim(mc, target ? this.victim(mc).position().add(0.0, 0.2, 0.0) : this.ground.add(0.0, 0.0, 3.0)));
      int[] steady = new int[]{0};
      s.waitFor(
         label + "_aimed",
         GAME,
         0.0F,
         10.0F,
         mc -> ShoulderAimScenario.aimAt(mc, target ? this.victim(mc).position().add(0.0, 0.2, 0.0) : this.ground.add(0.0, 0.0, 3.0), steady)
      );
      s.action(label + "_key", GAME, 0.25F, (mc, a) -> HageQa.castPage(mc, move));
      s.waitFor(label + "_accepted", GAME, 0.0F, 5.0F, mc -> {
         CastStartPayload cast = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
         return cast != null && move.equals(cast.moveId());
      });
   }

   private void leave(ClientAudit.Script s, String label) {
      s.action(label + "_step_out", GAME, 0.0F, (mc, a) -> mc.options.keyShift.setDown(true));
      s.waitFor(label + "_release", GAME, 0.0F, 8.0F, mc -> !status(mc).sheltered() && !sound(mc, "mimosa_dream_healing_flower_basket", "held"));
      s.action(label + "_stand", GAME, 0.0F, (mc, a) -> mc.options.keyShift.setDown(false));
   }

   private static void aim(Minecraft mc, Vec3 point) {
      float[] r = CloverAimMath.rotation(point.subtract(mc.player.getEyePosition()));
      mc.player.setYRot(r[0]);
      mc.player.setYHeadRot(r[0]);
      mc.player.setXRot(r[1]);
   }

   private boolean victimHere(Minecraft mc) {
      return mc.level.getEntity(this.enemy) instanceof LivingEntity;
   }

   private LivingEntity victim(Minecraft mc) {
      if (mc.level.getEntity(this.enemy) instanceof LivingEntity foe) {
         return foe;
      } else {
         throw new IllegalStateException("the QA enemy " + this.enemy + " is not on the client (dead, unloaded or never spawned)");
      }
   }

   private static CloverMimosaStatus status(Minecraft mc) {
      return CloverMimosaStatus.of(mc.player);
   }

   private static boolean sound(Minecraft mc, String move, String phase) {
      return ClientMimosaSound.playing(mc.player.getId(), move, phase);
   }
}
