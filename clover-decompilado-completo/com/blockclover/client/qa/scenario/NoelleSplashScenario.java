package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.aim.CloverAimMath;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.combat.CloverNoelleStatus;
import com.blockclover.magic.CloverGrimoireItem;
import com.blockclover.magic.CloverNoelleKit;
import com.blockclover.network.CastStartPayload;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;

public final class NoelleSplashScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final int SITE = 1430;
   private static final float HP = 120.0F;
   private static final double[] SIDE = new double[]{1.0, -2.8, 3.6};
   private final int[] ids = new int[4];
   private Vec3 ground;
   private final int[] steady = new int[]{0};

   @Override
   public String description() {
      return "Waterball splash: full damage near the burst, less at the edge, none outside";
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
      s.command("clear_old_targets", GAME, 0.0F, "kill @e[type=!minecraft:player]");
      s.action("equip_and_place", GAME, 0.25F, (mc, audit) -> {
         CloverGrimoireItem book = (CloverGrimoireItem)BuiltInRegistries.ITEM.getValue(BlockClover.id("noelle_grimoire"));
         this.ground = HageQa.onServer(mc, p -> {
            p.setGameMode(GameType.SURVIVAL);
            int y = p.level().getChunk(89, 89).getHeight(Types.MOTION_BLOCKING, 1430, 1430) + 1;
            p.teleportTo(p.level(), 1430.5, y, 1430.5, Set.of(), 0.0F, 0.0F, true);
            p.getInventory().clearContent();
            p.getInventory().setSelectedSlot(0);
            p.getInventory().setItem(0, new ItemStack(book));
            p.setHealth(p.getMaxHealth());
            CloverMana.fill(p);

            for (int i = 0; i < 4; i++) {
               Husk mob = (Husk)EntityTypes.HUSK.create(p.level(), EntitySpawnReason.COMMAND);
               mob.setNoAi(true);
               mob.setPersistenceRequired();
               mob.addTag("clover_qa_splash");
               mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(120.0);
               mob.getAttribute(Attributes.ARMOR).setBaseValue(0.0);
               mob.setHealth(120.0F);
               mob.snapTo(p.getX() + (i == 0 ? 0.0 : SIDE[i - 1]), y, p.getZ() + 6.0, 180.0F, 0.0F);
               p.level().addFreshEntity(mob);
               this.ids[i] = mob.getId();
            }

            return p.position();
         });
         mc.player.getInventory().setSelectedSlot(0);
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
      });
      s.command("flat_floor", GAME, 0.0F, "fill ~-6 ~-1 ~-2 ~6 ~-1 ~12 minecraft:stone");
      s.command("clear_air", GAME, 0.0F, "fill ~-6 ~ ~-2 ~6 ~4 ~12 minecraft:air");
      HageQa.drawBook(s, "noelle_book", "noelle");
      s.waitFor("aimed_at_target", GAME, 0.0F, 25.0F, mc -> {
         LivingEntity t = this.mob(mc, 0);
         if (t != null && !(CloverNoelleKit.cooldownLeft(mc.player, "noelle_sea_dragons_waterball", 0.0F) > 0.0F)) {
            Vec3 point = t.getBoundingBox().getCenter();
            if (!mc.options.getCameraType().isFirstPerson()) {
               return ShoulderAimScenario.aimAt(mc, point, this.steady);
            } else {
               float[] angle = CloverAimMath.rotation(point.subtract(mc.player.getEyePosition()));
               mc.player.setYRot(angle[0]);
               mc.player.setYHeadRot(angle[0]);
               mc.player.setXRot(angle[1]);
               return ++this.steady[0] >= 8;
            }
         } else {
            return false;
         }
      });
      s.action("waterball_key", GAME, 0.0F, (mc, audit) -> HageQa.castPage(mc, "noelle_sea_dragons_waterball"));
      s.waitFor("cast_started", GAME, 0.0F, 1.5F, mc -> {
         CastStartPayload c = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
         return c != null && "noelle_sea_dragons_waterball".equals(c.moveId());
      });
      s.waitFor(
         "struck_and_splashed",
         GAME,
         0.0F,
         6.0F,
         mc -> this.mob(mc, 0) != null && this.mob(mc, 0).getHealth() < 120.0F && this.mob(mc, 1) != null && this.mob(mc, 1).getHealth() < 120.0F
      );
      s.capture("splash", GAME, 0.5F);
      s.action(
         "read_damage",
         GAME,
         0.2F,
         (mc, audit) -> HageQa.onServer(
            mc,
            p -> {
               CloverNoelleKit.Page page = CloverNoelleKit.page("noelle_sea_dragons_waterball");
               float[] lost = new float[4];
               boolean[] wet = new boolean[4];

               for (int i = 0; i < 4; i++) {
                  LivingEntity e = (LivingEntity)p.level().getEntity(this.ids[i]);
                  lost[i] = 120.0F - e.getHealth();
                  wet[i] = CloverNoelleStatus.of(e).soaked();
               }

               double power = CloverStats.derived(p).spellDamage();
               double inner = page.splash().at(Math.abs(SIDE[0]) - 0.3) * power;
               double edge = page.splash().at(Math.abs(SIDE[1]) - 0.3) * power;
               StringBuilder at = new StringBuilder(" at");

               for (int id : this.ids) {
                  Entity e = p.level().getEntity(id);
                  at.append(String.format(" (%.2f %.2f %.2f)", e.getX(), e.getY(), e.getZ()));
               }

               String log = String.format(
                     "power %.3f lost: struck %.2f inside %.2f (want %.2f) edge %.2f (want %.2f) outside %.2f; soaked %s %s %s %s",
                     power,
                     lost[0],
                     lost[1],
                     inner,
                     lost[2],
                     edge,
                     lost[3],
                     wet[0],
                     wet[1],
                     wet[2],
                     wet[3]
                  )
                  + at;
               HageQa.result(audit, "struck_target_takes_the_hit", Math.abs(lost[0] - page.hit().damage() * power) < 0.6 && wet[0], log);
               HageQa.result(audit, "inside_takes_full_splash", Math.abs(lost[1] - inner) < 0.6 && wet[1], log);
               HageQa.result(audit, "edge_takes_reduced_splash", Math.abs(lost[2] - edge) < 0.6 && lost[2] < lost[1] - 0.5 && wet[2], log);
               HageQa.result(audit, "outside_untouched", lost[3] == 0.0F && !wet[3], log);
               return null;
            }
         )
      );
      s.action("restore", GAME, 0.0F, (mc, audit) -> {
         if (BattleMode.on()) {
            KeyMapping.click(BattleMode.KEY.getKey());
         }

         HageQa.onServer(mc, p -> {
            for (int id : this.ids) {
               if (p.level().getEntity(id) instanceof LivingEntity mob) {
                  mob.discard();
               }
            }

            p.getInventory().clearContent();
            p.setGameMode(GameType.CREATIVE);
            CloverMana.fill(p);
            return null;
         });
      });
      s.done(GAME, 0.25F);
   }

   private LivingEntity mob(Minecraft mc, int i) {
      return mc.level.getEntity(this.ids[i]) instanceof LivingEntity mob ? mob : null;
   }
}
