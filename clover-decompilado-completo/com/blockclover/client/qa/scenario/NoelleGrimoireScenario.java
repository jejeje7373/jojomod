package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.aim.CloverAimMath;
import com.blockclover.client.camera.CloverTaskCamera;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.anim.CloverPlayerAnimations;
import com.blockclover.client.magic.book.CloverBookAura;
import com.blockclover.client.magic.book.CloverBookAuraPose;
import com.blockclover.client.magic.unlock.UnlockMoment;
import com.blockclover.client.magic.vfx.CloverMoveVfxRenderer;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.client.ui.battle.MoveBarPaint;
import com.blockclover.client.ui.hud.CombatStatusMarks;
import com.blockclover.client.ui.paint.CloverUiIcons;
import com.blockclover.combat.CloverNoelleStatus;
import com.blockclover.combat.HitStun;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverGrimoireItem;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverNoelleKit;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.GrimoirePathRules;
import com.blockclover.network.CastStartPayload;
import com.blockclover.stats.CloverMana;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;

public final class NoelleGrimoireScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final int SITE = 1430;
   private static final String TEAM = "cloverQaWater";
   private Vec3 ground;
   private int targetId;
   private int arrowId;
   private double mana;
   private double fullShield;
   private float allyHealth;

   @Override
   public String description() {
      return "Noelle’s three water pages, alternate Shield targeting, synchronized status marks and Nest interception";
   }

   @Override
   public void build(ClientAudit.Script s) {
      HageQa.allPages(s);
      s.waitFor("world", ClientAudit.AnyScreen.class, 0.25F, 20.0F, mc -> {
         if (mc.gui.screen() instanceof QuestMonthScreen screen) {
            screen.onClose();
         }

         return mc.level != null && mc.gui.screen() == null;
      });
      s.command("load_site", GAME, 0.0F, "execute in minecraft:overworld run tp @a 1430.5 -59 1430.5");
      s.waitFor("overworld", GAME, 0.4F, 12.0F, mc -> mc.level.dimension() == Level.OVERWORLD);
      s.command("daylight", GAME, 0.0F, "time set noon");
      s.command("resume", GAME, 0.0F, "tick unfreeze");
      s.command("clear_old_targets", GAME, 0.0F, "kill @e[tag=clover_qa_water]");
      s.action(
         "equip_book",
         GAME,
         0.25F,
         (mc, audit) -> {
            CloverGrimoireItem book = (CloverGrimoireItem)BuiltInRegistries.ITEM.getValue(BlockClover.id("noelle_grimoire"));
            HageQa.result(
               audit,
               "three_pages_in_order",
               book.book().moves().stream().map(m -> m.id()).toList().equals(GrimoirePathRules.order("noelle", CloverNoelleKit.PAGES)),
               book.book().moves().toString()
            );
            this.ground = HageQa.onServer(mc, p -> {
               p.setGameMode(GameType.SURVIVAL);
               int y = p.level().getChunk(89, 89).getHeight(Types.MOTION_BLOCKING, 1430, 1430) + 1;
               p.teleportTo(p.level(), 1430.5, y, 1430.5, Set.of(), 0.0F, 0.0F, true);
               p.getInventory().clearContent();
               p.getInventory().setSelectedSlot(0);
               p.getInventory().setItem(0, new ItemStack(book));
               p.setHealth(p.getMaxHealth());
               p.getFoodData().setFoodLevel(20);
               CloverMana.fill(p);
               Husk mob = (Husk)EntityTypes.HUSK.create(p.level(), EntitySpawnReason.COMMAND);
               mob.setNoAi(true);
               mob.setPersistenceRequired();
               mob.addTag("clover_qa_water");
               mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(120.0);
               mob.setHealth(120.0F);
               mob.snapTo(p.getX(), y, p.getZ() + 6.0, 180.0F, 0.0F);
               p.level().addFreshEntity(mob);
               this.targetId = mob.getId();
               return p.position();
            });
            mc.player.getInventory().setSelectedSlot(0);
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         }
      );
      s.waitFor("noelle_no_unlock_moment", ClientAudit.AnyScreen.class, 0.1F, 20.0F, mc -> {
         if (!UnlockMoment.active() && !CloverTaskCamera.blocksCombat()) {
            return true;
         } else {
            if (UnlockMoment.active()) {
               try {
                  ClientAudit.Script.tapKey(mc, 257);
               } catch (ReflectiveOperationException var2) {
                  throw new IllegalStateException(var2);
               }
            }

            return false;
         }
      });
      HageQa.drawBook(s, "noelle_book", "noelle");
      s.waitFor("three_distinct_battle_icons", GAME, 0.1F, 12.0F, mc -> iconsReady());
      s.capture("water_book_and_pages", GAME, 0.0F);
      this.cast(s, 0, "waterball", CameraType.FIRST_PERSON);
      s.waitFor(
         "waterball_contact_and_soak",
         GAME,
         0.0F,
         12.0F,
         mc -> this.target(mc) != null
            && this.target(mc).getHealth() < 120.0F
            && CloverNoelleStatus.of(this.target(mc)).soaked()
            && CombatStatusMarks.row(this.target(mc)).width() > 0
      );
      s.capture("waterball_contact", GAME, 0.0F);
      s.check(
         "shield_and_nest_ready",
         GAME,
         0.0F,
         mc -> CloverNoelleKit.cooldownLeft(mc.player, "noelle_water_shield", 0.0F) == 0.0F
            && CloverNoelleKit.cooldownLeft(mc.player, "noelle_sea_dragons_nest", 0.0F) == 0.0F
      );
      this.cast(s, 1, "enemy_shield", CameraType.THIRD_PERSON_BACK);
      s.waitFor(
         "hostile_drowning",
         GAME,
         0.0F,
         12.0F,
         mc -> this.target(mc) != null
            && CloverNoelleStatus.of(this.target(mc)).drownUntil() > mc.level.getGameTime()
            && CloverNoelleStatus.of(this.target(mc)).shieldPool() == 0.0F
      );
      s.capture("drowning_bubble", GAME, 0.0F);
      this.cast(s, 2, "nest", CameraType.THIRD_PERSON_BACK);
      s.waitFor(
         "twelve_point_nest", GAME, 0.0F, 12.0F, mc -> CloverNoelleStatus.of(mc.player).nestHp() == 12 && CombatStatusMarks.row(mc.player).nestHp() == 12
      );
      s.capture("nest_held", GAME, 0.0F);
      s.action("shoot_arrow_from_outside", GAME, 0.0F, (mc, audit) -> this.arrowId = HageQa.onServer(mc, p -> {
         Arrow arrow = (Arrow)EntityTypes.ARROW.create(p.level(), EntitySpawnReason.COMMAND);
         arrow.setOwner(p.level().getEntity(this.targetId));
         Vec3 centre = CloverNoelleStatus.of(p).nestCentre();
         arrow.setPos(centre.add(8.0, 1.0, 0.0));
         arrow.setNoGravity(true);
         arrow.setDeltaMovement(-1.25, 0.0, 0.0);
         p.level().addFreshEntity(arrow);
         return arrow.getId();
      }));
      s.waitFor(
         "arrow_stopped_and_point_spent", GAME, 0.0F, 8.0F, mc -> CloverNoelleStatus.of(mc.player).nestHp() == 11 && mc.level.getEntity(this.arrowId) == null
      );
      s.action("drop_nest", GAME, 0.0F, (mc, audit) -> mc.options.keyShift.setDown(true));
      s.waitFor("nest_released", GAME, 0.0F, 6.0F, mc -> CloverNoelleStatus.of(mc.player).nestHp() == 0);
      s.action("release_sneak", GAME, 0.0F, (mc, audit) -> mc.options.keyShift.setDown(false));
      s.command("create_test_team", GAME, 0.0F, "team add cloverQaWater");
      s.command("ally_on_team", GAME, 0.0F, "team join cloverQaWater @e[tag=clover_qa_water]");
      s.command("caster_on_team", GAME, 0.0F, "team join cloverQaWater @a[limit=1]");
      s.action(
         "same_team_before_friendly_cast",
         GAME,
         0.0F,
         (mc, audit) -> {
            boolean allied = HageQa.onServer(
               mc, p -> p.getTeam() != null && p.level().getEntity(this.targetId) instanceof LivingEntity ally && p.isAlliedTo(ally)
            );
            HageQa.result(audit, "caster_and_target_are_allies", allied, "cloverQaWater");
         }
      );
      this.cast(s, 1, "friendly_shield", CameraType.FIRST_PERSON);
      s.waitFor(
         "ally_protected_and_mobile",
         GAME,
         0.0F,
         12.0F,
         mc -> this.target(mc) != null
            && CloverNoelleStatus.of(this.target(mc)).shieldPool() > 0.0F
            && CloverNoelleStatus.of(this.target(mc)).castSpeed() == 1.0F
            && !CloverNoelleStatus.of(this.target(mc)).slowed()
      );
      s.action("damage_shield", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         LivingEntity ally = (LivingEntity)p.level().getEntity(this.targetId);
         this.fullShield = CloverNoelleStatus.of(ally).shieldPool();
         this.allyHealth = ally.getHealth();
         HageQa.result(audit, "pool_is_twenty_percent", Math.abs(this.fullShield - ally.getMaxHealth() * 0.2) < 0.01, "pool " + this.fullShield);
         ally.hurtServer(p.level(), p.damageSources().generic(), 4.0F);
         return null;
      }));
      s.waitFor(
         "pool_absorbs_damage_before_health",
         GAME,
         0.0F,
         5.0F,
         mc -> this.target(mc) != null
            && this.target(mc).getHealth() == this.allyHealth
            && CloverNoelleStatus.of(this.target(mc)).shieldPool() > 0.0F
            && CloverNoelleStatus.of(this.target(mc)).shieldPool() < this.fullShield
      );
      s.capture("ally_shield", GAME, 0.0F);
      s.command("remove_test_team", GAME, 0.0F, "team remove cloverQaWater");
      s.action("restore", GAME, 0.0F, (mc, audit) -> {
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         if (BattleMode.on()) {
            KeyMapping.click(BattleMode.KEY.getKey());
         }

         HageQa.onServer(mc, p -> {
            if (p.level().getEntity(this.targetId) instanceof LivingEntity mob) {
               mob.discard();
            }

            p.getInventory().clearContent();
            p.setGameMode(GameType.CREATIVE);
            CloverMana.fill(p);
            return null;
         });
      });
      s.done(GAME, 0.25F);
   }

   private LivingEntity target(Minecraft mc) {
      return mc.level.getEntity(this.targetId) instanceof LivingEntity mob ? mob : null;
   }

   private static boolean iconsReady() {
      MoveBarPaint.Bar bar = BattleMode.bar();
      if (bar != null && bar.open() >= 6 && bar.slots().stream().filter(MoveBarPaint.Slot::move).count() == 3L) {
         HashSet<String> icons = new HashSet<>();
         List<String> pages = GrimoirePathRules.order("noelle", CloverNoelleKit.PAGES);

         for (int i = 0; i < 3; i++) {
            String id = pages.get(i);
            String[] art = CloverUiIcons.get("moves", id);
            if (!id.equals(bar.slots().get(i).icon())
               || bar.slots().get(i).tint() == MoveBarPaint.Tint.LOCKED
               || art == null
               || art.length != 16
               || !Arrays.stream(art).allMatch(line -> line.length() == 16)
               || !icons.add(String.join("", art))) {
               return false;
            }
         }

         return true;
      } else {
         return false;
      }
   }

   private void cast(ClientAudit.Script s, int slot, String step, CameraType camera) {
      String id = CloverNoelleKit.PAGES.get(slot);
      int[] steady = new int[]{0};
      s.action(step + "_prepare", GAME, 0.0F, (mc, audit) -> {
         mc.options.setCameraType(camera);
         this.mana = HageQa.onServer(mc, p -> {
            LivingEntity mob = (LivingEntity)p.level().getEntity(this.targetId);
            mob.snapTo(this.ground.x, this.ground.y, this.ground.z + 6.0, 180.0F, 0.0F);
            mob.setDeltaMovement(Vec3.ZERO);
            CloverMana.fill(p);
            return CloverMana.current(p);
         });
      });
      s.waitFor(
         step + "_ready_and_aimed",
         GAME,
         0.0F,
         25.0F,
         mc -> {
            if (this.target(mc) != null
               && !(CloverNoelleKit.cooldownLeft(mc.player, id, 0.0F) > 0.0F)
               && !mc.player.getCooldowns().isOnCooldown(mc.player.getMainHandItem())) {
               Vec3 point = this.target(mc).getBoundingBox().getCenter();
               if (!mc.options.getCameraType().isFirstPerson()) {
                  return ShoulderAimScenario.aimAt(mc, point, steady);
               } else {
                  float[] angle = CloverAimMath.rotation(point.subtract(mc.player.getEyePosition()));
                  mc.player.setYRot(angle[0]);
                  mc.player.setYHeadRot(angle[0]);
                  mc.player.setXRot(angle[1]);
                  return ++steady[0] >= 8;
               }
            } else {
               return false;
            }
         }
      );
      s.action(step + "_page_key", GAME, 0.0F, (mc, audit) -> HageQa.castPage(mc, id));
      s.action(
         step + "_server_readback",
         GAME,
         0.3F,
         (mc, audit) -> {
            String server = HageQa.onServer(
               mc,
               p -> {
                  CloverGrimoires.Book book = ((CloverGrimoireItem)p.getMainHandItem().getItem()).book();
                  return "page="
                     + CloverPages.page(p, book)
                     + " cast="
                     + CloverCastService.casting(p)
                     + " mana="
                     + CloverMana.current(p)
                     + " recharge="
                     + CloverNoelleKit.cooldownLeft(p, id, 0.0F)
                     + " canAct="
                     + HitStun.canAct(p)
                     + " state="
                     + CloverNoelleStatus.of(p);
               }
            );
            CastStartPayload c = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
            audit.log(
               step
                  + " "
                  + server
                  + " client cast="
                  + (c == null ? "none" : c.moveId())
                  + " battle="
                  + BattleMode.on()
                  + " key="
                  + mc.options.keyHotbarSlots[HageQa.page(mc, id)].getKey()
            );
         }
      );
      s.waitFor(
         step + "_cast_and_cooldown",
         GAME,
         0.0F,
         1.5F,
         mc -> {
            CastStartPayload cast = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
            return cast != null
               && id.equals(cast.moveId())
               && CloverNoelleKit.cooldownLeft(mc.player, id, 0.0F) > 0.0F
               && CloverMana.current(mc.player) < this.mana;
         }
      );
      s.waitFor(
         step + "_rendered_cast",
         GAME,
         0.0F,
         1.5F,
         mc -> {
            CloverBookAuraPose aura = CloverBookAura.lastDrawn(mc.player.getId());
            return CloverPlayerAnimations.rig(id) != null
               && aura != null
               && "water".equals(aura.element())
               && aura.foilOnly() == !"noelle_sea_dragons_waterball".equals(id)
               && aura.strength() > 0.1F;
         }
      );
      s.waitFor(step + "_spell_visible", GAME, 0.0F, 1.5F, mc -> CloverMoveVfxRenderer.lastQuads() > 0);
   }
}
