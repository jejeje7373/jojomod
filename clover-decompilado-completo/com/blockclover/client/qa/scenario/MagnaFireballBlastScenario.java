package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverGrimoireItem;
import com.blockclover.magic.CloverMagnaKit;
import com.blockclover.network.CastStartPayload;
import com.blockclover.stats.CloverMana;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;

public final class MagnaFireballBlastScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final int SITE = 940;
   private static final float HEALTH = 180.0F;
   private final Mob[] mobs = new Mob[3];
   private Vec3 origin;
   private long start;

   @Override
   public String description() {
      return "Exploding Fireball: a husk just inside the blast radius is hit, one just outside is not";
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
      s.command("flat_world", GAME, 0.5F, "execute in minecraft:overworld run tp @a 940.5 -60 940.5");
      s.waitFor("arrive_on_flat", GAME, 0.5F, 12.0F, mc -> mc.level.dimension() == Level.OVERWORLD);
      s.command("daylight", GAME, 0.2F, "time set noon");
      s.command("resume_ticks", GAME, 0.0F, "tick unfreeze");
      s.command("easy", GAME, 0.0F, "difficulty easy");
      s.command("clear_old_targets", GAME, 0.0F, "kill @e[tag=clover_qa_blast]");
      s.action("equip_magna", GAME, 0.7F, (mc, audit) -> {
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         CloverGrimoireItem item = (CloverGrimoireItem)BuiltInRegistries.ITEM.getValue(BlockClover.id("magna_grimoire"));
         this.origin = HageQa.onServer(mc, p -> {
            p.setGameMode(GameType.SURVIVAL);
            p.getInventory().clearContent();
            p.getInventory().setSelectedSlot(0);
            p.getInventory().setItem(0, new ItemStack(item));
            p.setHealth(p.getMaxHealth());
            int y = p.level().getChunk(58, 58).getHeight(Types.MOTION_BLOCKING, 940, 940) + 1;
            p.teleportTo(p.level(), 940.5, y, 940.5, Set.of(), 0.0F, 0.0F, true);
            CloverMana.fill(p);
            return p.position();
         });
         mc.player.getInventory().setSelectedSlot(0);
      });
      HageQa.drawBook(s, "magna_book", "magna");
      s.action("place_husks", GAME, 0.2F, (mc, audit) -> HageQa.onServer(mc, p -> {
         double edge = CloverMagnaKit.page("magna_exploding_fireball").hit().radius() + EntityTypes.HUSK.getWidth() / 2.0F;
         double[] side = new double[]{0.0, edge - 0.15, -(edge + 0.25)};

         for (int i = 0; i < 3; i++) {
            Mob mob = (Mob)EntityTypes.HUSK.create(p.level(), EntitySpawnReason.COMMAND);
            mob.addTag("clover_qa_blast");
            mob.setNoAi(true);
            mob.setPersistenceRequired();
            mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(180.0);
            mob.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1.0);
            mob.setHealth(180.0F);
            mob.snapTo(this.origin.x + side[i], this.origin.y, this.origin.z + 7.0, 180.0F, 0.0F);
            p.level().addFreshEntity(mob);
            this.mobs[i] = mob;
         }

         audit.log("blast edge " + edge + ": inside at " + side[1] + ", outside at " + side[2]);
         return null;
      }));
      int[] steady = new int[]{0};
      s.waitFor(
         "aim",
         GAME,
         0.25F,
         12.0F,
         mc -> mc.level.getEntity(this.mobs[0].getId()) instanceof LivingEntity mob
            && CloverMagnaKit.cooldownLeft(mc.player, "magna_exploding_fireball", 0.0F) == 0.0F
            && MagnaGrimoireScenario.aimAt(mc, mob.getBoundingBox().getCenter(), steady)
      );
      s.action("cast", GAME, 0.0F, (mc, audit) -> {
         audit.log("crosshair at " + HageQa.onServer(mc, p -> CloverCastService.aim(p, p.level())) + ", target " + this.mobs[0].position());
         this.start = -1L;
         HageQa.castPage(mc, "magna_exploding_fireball");
      });
      s.waitFor("plays", GAME, 0.0F, 8.0F, mc -> {
         CastStartPayload cast = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
         if (cast != null && "magna_exploding_fireball".equals(cast.moveId())) {
            this.start = cast.startTick();
            return true;
         } else {
            return false;
         }
      });
      CloverMagnaKit.Page page = CloverMagnaKit.page("magna_exploding_fireball");
      s.waitFor("blast_over", GAME, 0.0F, 15.0F, mc -> mc.level.getGameTime() - this.start >= page.beat("impact") + page.hit().ticks() + 6);
      s.capture("blast", GAME, 0.0F);
      s.action("readback", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         float[] hp = new float[3];

         for (int i = 0; i < 3; i++) {
            hp[i] = p.level().getEntity(this.mobs[i].getId()) instanceof LivingEntity e ? e.getHealth() : -1.0F;
         }

         HageQa.result(audit, "target_hit", hp[0] > 0.0F && hp[0] < 180.0F, "target health " + hp[0]);
         HageQa.result(audit, "inside_edge_hit", hp[1] > 0.0F && hp[1] < 180.0F, "inside health " + hp[1]);
         HageQa.result(audit, "outside_edge_untouched", hp[2] == 180.0F, "outside health " + hp[2]);
         return null;
      }));
      s.action("clean_up", GAME, 0.2F, (mc, audit) -> HageQa.onServer(mc, p -> {
         for (Mob mob : this.mobs) {
            if (mob != null) {
               mob.discard();
            }
         }

         p.getInventory().clearContent();
         p.setGameMode(GameType.CREATIVE);
         CloverMana.fill(p);
         return null;
      }));
      s.done(GAME, 0.5F);
   }
}
