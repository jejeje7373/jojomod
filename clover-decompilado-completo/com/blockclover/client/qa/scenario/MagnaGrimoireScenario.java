package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.aim.CloverAimMath;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.anim.CloverPlayerAnimations;
import com.blockclover.client.magic.book.CloverBookAura;
import com.blockclover.client.magic.book.CloverBookAuraPose;
import com.blockclover.client.magic.vfx.CloverMoveVfxRenderer;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.client.ui.battle.MoveBarPaint;
import com.blockclover.client.ui.paint.CloverUiIcons;
import com.blockclover.combat.CloverMagnaStatus;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverGrimoireItem;
import com.blockclover.magic.CloverMagnaKit;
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
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;

public final class MagnaGrimoireScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final int SITE = 920;
   private volatile Mob target;
   private Vec3 origin;
   private long start;
   private double mana;

   @Override
   public String description() {
      return "Magna's illustrated grimoire, five distinct battle icons, five aimed casts, independent cooldowns and on-hit effects";
   }

   @Override
   public void build(ClientAudit.Script s) {
      HageQa.allPages(s);
      s.waitFor("enter_world", ClientAudit.AnyScreen.class, 0.5F, 15.0F, mc -> {
         if (mc.gui.screen() instanceof QuestMonthScreen month) {
            month.onClose();
         }

         return mc.level != null && mc.gui.screen() == null;
      });
      s.command("flat_world", GAME, 0.5F, "execute in minecraft:overworld run tp @a 920.5 -60 920.5");
      s.waitFor("arrive_on_flat", GAME, 0.5F, 12.0F, mc -> mc.level.dimension() == Level.OVERWORLD);
      s.command("daylight", GAME, 0.2F, "time set noon");
      s.command("resume_ticks", GAME, 0.0F, "tick unfreeze");
      s.command("clear_old_targets", GAME, 0.0F, "kill @e[tag=clover_qa_magna]");
      s.action(
         "equip_magna",
         GAME,
         0.7F,
         (mc, audit) -> {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            CloverGrimoireItem item = (CloverGrimoireItem)BuiltInRegistries.ITEM.getValue(BlockClover.id("magna_grimoire"));
            HageQa.result(
               audit,
               "five_pages",
               item.book().moves().stream().map(p -> p.id()).toList().equals(GrimoirePathRules.order("magna", CloverMagnaKit.PAGES)),
               item.book().moves().toString()
            );
            this.origin = HageQa.onServer(mc, p -> {
               p.setGameMode(GameType.SURVIVAL);
               p.getInventory().clearContent();
               p.getInventory().setSelectedSlot(0);
               p.getInventory().setItem(0, new ItemStack(item));
               p.setHealth(p.getMaxHealth());
               p.getFoodData().setFoodLevel(20);
               int y = p.level().getChunk(57, 57).getHeight(Types.MOTION_BLOCKING, 920, 920) + 1;
               p.teleportTo(p.level(), 920.5, y, 920.5, Set.of(), 0.0F, 0.0F, true);
               CloverMana.fill(p);
               return p.position();
            });
            mc.player.getInventory().setSelectedSlot(0);
         }
      );
      HageQa.drawBook(s, "magna_book", "magna");
      s.waitFor("five_unique_hotbar_icons", GAME, 0.4F, 12.0F, mc -> this.hotbarReady());
      s.capture("five_page_hotbar", GAME, 0.0F);

      for (int slot = 0; slot < CloverMagnaKit.PAGES.size(); slot++) {
         CameraType camera = slot != 0 && slot != 2 ? CameraType.THIRD_PERSON_BACK : CameraType.FIRST_PERSON;
         this.testPage(s, slot, camera, CloverMagnaKit.PAGES.get(slot));
      }

      this.testPage(s, 2, CameraType.THIRD_PERSON_BACK, "flame_rope_shoulder");
      s.action("clean_up", GAME, 0.2F, (mc, audit) -> {
         if (BattleMode.on()) {
            KeyMapping.click(BattleMode.KEY.getKey());
         }

         mc.options.setCameraType(CameraType.FIRST_PERSON);
         HageQa.onServer(mc, p -> {
            if (this.target != null) {
               this.target.discard();
            }

            p.getInventory().clearContent();
            p.setGameMode(GameType.CREATIVE);
            CloverMana.fill(p);
            return null;
         });
      });
      s.done(GAME, 0.5F);
   }

   private boolean hotbarReady() {
      MoveBarPaint.Bar bar = BattleMode.bar();
      if (bar != null && bar.open() >= 6 && bar.slots().stream().filter(MoveBarPaint.Slot::move).count() == 5L) {
         HashSet<String> icons = new HashSet<>();
         List<String> pages = GrimoirePathRules.order("magna", CloverMagnaKit.PAGES);

         for (int i = 0; i < pages.size(); i++) {
            String id = pages.get(i);
            String[] art = CloverUiIcons.get("moves", id);
            MoveBarPaint.Slot slot = bar.slots().get(i);
            if (!id.equals(slot.icon())
               || slot.tint() == MoveBarPaint.Tint.LOCKED
               || art == null
               || art.length != 16
               || !Arrays.stream(art).allMatch(row -> row.length() == 16)
               || !icons.add(String.join("", art))) {
               return false;
            }
         }

         return true;
      } else {
         return false;
      }
   }

   private void testPage(ClientAudit.Script s, int slot, CameraType cameraType, String name) {
      String id = CloverMagnaKit.PAGES.get(slot);
      int[] steady = new int[]{0};
      s.action(name + "_target", GAME, 0.15F, (mc, audit) -> {
         mc.options.setCameraType(cameraType);
         this.start = -1L;
         this.mana = HageQa.onServer(mc, p -> {
            if (this.target != null) {
               this.target.discard();
            }

            Mob mob = (Mob)EntityTypes.HUSK.create(p.level(), EntitySpawnReason.COMMAND);
            mob.addTag("clover_qa_magna");
            mob.setNoAi(true);
            mob.setPersistenceRequired();
            mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(180.0);
            mob.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1.0);
            mob.setHealth(180.0F);
            mob.snapTo(this.origin.x, this.origin.y, this.origin.z + 7.0, 180.0F, 0.0F);
            p.level().addFreshEntity(mob);
            this.target = mob;
            CloverMana.fill(p);
            return CloverMana.current(p);
         });
      });
      s.waitFor(
         name + "_aim",
         GAME,
         0.25F,
         12.0F,
         mc -> mc.level.getEntity(this.target.getId()) instanceof LivingEntity mob
            && CloverMagnaKit.cooldownLeft(mc.player, id, 0.0F) == 0.0F
            && !mc.player.getCooldowns().isOnCooldown(mc.player.getMainHandItem())
            && aimAt(mc, mob.getBoundingBox().getCenter(), steady)
      );
      s.action(name + "_press", GAME, 0.0F, (mc, audit) -> {
         Vec3 aim = HageQa.onServer(mc, player -> CloverCastService.aim(player, player.level()));
         audit.log(name + " crosshair at " + aim + ", target " + this.target.position());
         HageQa.castPage(mc, id);
      });
      s.waitFor(
         name + "_plays",
         GAME,
         0.0F,
         8.0F,
         mc -> {
            CastStartPayload cast = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
            if (cast != null && id.equals(cast.moveId())) {
               this.start = cast.startTick();
               CloverBookAuraPose aura = CloverBookAura.lastDrawn(mc.player.getId());
               return aura != null
                  && "fire".equals(aura.element())
                  && aura.strength() > 0.1F
                  && CloverPlayerAnimations.rig(id) != null
                  && CloverMagnaKit.cooldownLeft(mc.player, id, 0.0F) > 0.0F
                  && CloverMana.current(mc.player) < this.mana
                  && CloverMoveVfxRenderer.lastQuads() > 0;
            } else {
               return false;
            }
         }
      );
      if (slot == 0) {
         s.check(
            "other_pages_ready_during_fireball_recharge",
            GAME,
            0.0F,
            mc -> CloverMagnaKit.PAGES.subList(1, 5).stream().allMatch(page -> CloverMagnaKit.cooldownLeft(mc.player, page, 0.0F) == 0.0F)
         );
      }

      if ("magna_grand_slam".equals(id)) {
         s.waitFor("bat_windup", GAME, 0.0F, 4.0F, mc -> mc.level.getGameTime() - this.start >= 24L);
         s.capture("grand_slam_swing", GAME, 0.0F);
      }

      s.waitFor(name + "_contact", GAME, 0.0F, 12.0F, mc -> {
         if (mc.level.getEntity(this.target.getId()) instanceof LivingEntity mob && !(mob.getHealth() >= 180.0F)) {
            CloverMagnaStatus effects = CloverMagnaStatus.of(mob);

            return switch (id) {
               case "magna_prison_kill_buckshot" -> effects.caged() && effects.burnStacks() > 0;
               case "magna_flame_rope_binding" -> effects.slowed() && effects.burnStacks() > 0;
               case "magna_grand_slam" -> true;
               default -> effects.burnStacks() > 0;
            };
         } else {
            return false;
         }
      });
      s.action(
         name + "_readback",
         GAME,
         0.0F,
         (mc, audit) -> {
            if (mc.level.getEntity(this.target.getId()) instanceof LivingEntity mob) {
               CloverMagnaStatus var7 = CloverMagnaStatus.of(mob);
               CastStartPayload cast = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
               audit.log(
                  name
                     + " age="
                     + (mc.level.getGameTime() - this.start)
                     + " seed="
                     + (cast == null ? 0 : cast.seed())
                     + " health="
                     + mob.getHealth()
                     + " stacks="
                     + var7.burnStacks()
                     + " slow="
                     + var7.slowed()
                     + " cage="
                     + var7.caged()
               );
            }
         }
      );
      s.capture(name, GAME, 0.0F);
      if ("magna_prison_kill_buckshot".equals(id)) {
         s.action("side_camera", GAME, 0.0F, (mc, audit) -> {
            ArmorStand camera = new ArmorStand(mc.level, this.origin.x + 3.0, this.origin.y + 1.0, this.origin.z + 3.5);
            camera.snapTo(this.origin.x + 3.0, this.origin.y + 0.8, this.origin.z + 3.5, 90.0F, 7.0F);
            camera.setYHeadRot(90.0F);
            mc.setCameraEntity(camera);
         });
         s.capture("prison_kill_side", GAME, 0.12F);
         s.action("return_camera", GAME, 0.0F, (mc, audit) -> mc.setCameraEntity(mc.player));
      }

      s.waitFor(name + "_finished", GAME, 0.0F, 15.0F, mc -> mc.level.getGameTime() - this.start >= CloverMagnaKit.page(id).beat("end"));
   }

   static boolean aimAt(Minecraft mc, Vec3 target, int[] steady) {
      if (mc.options.getCameraType() == CameraType.THIRD_PERSON_BACK) {
         return ShoulderAimScenario.aimAt(mc, target, steady);
      } else {
         LocalPlayer player = mc.player;
         float[] look = CloverAimMath.rotation(target.subtract(player.getEyePosition()));
         float error = Math.abs(player.getYRot() - look[0]) + Math.abs(player.getXRot() - look[1]);
         player.setYRot(look[0]);
         player.setXRot(look[1]);
         player.setYHeadRot(look[0]);
         steady[0] = error < 0.02F ? steady[0] + 1 : 0;
         return steady[0] >= 10;
      }
   }
}
