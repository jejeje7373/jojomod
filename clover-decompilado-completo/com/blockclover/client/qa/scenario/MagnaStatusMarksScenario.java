package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.client.combat.EnemyBars;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.client.ui.hud.CombatStatusMarks;
import com.blockclover.combat.CloverMagnaStatus;
import com.blockclover.combat.FighterKits;
import com.blockclover.magic.CloverGrimoireItem;
import com.blockclover.magic.CloverMagnaKit;
import com.blockclover.network.CastStartPayload;
import com.blockclover.npc.CloverBeast;
import com.blockclover.npc.CloverFighter;
import com.blockclover.npc.CloverNpcs;
import com.blockclover.npc.FighterBrain;
import com.blockclover.stats.CloverMana;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;

public final class MagnaStatusMarksScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final int SITE = 940;
   private volatile Mob target;
   private Vec3 origin;
   private Difficulty difficulty;
   private boolean spawnMobs;

   @Override
   public String description() {
      return "Magna's burn stacks, scorched ground, slow, cage and bind immunity marks on an enemy's health bar";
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
      s.action("respawn_if_dead", ClientAudit.AnyScreen.class, 0.0F, (mc, audit) -> {
         if (mc.gui.screen() instanceof DeathScreen) {
            mc.player.respawn();
         }
      });
      s.command("flat_world", GAME, 0.5F, "execute in minecraft:overworld run tp @a 940.5 -60 940.5");
      s.waitFor("arrive_on_flat", GAME, 0.5F, 12.0F, mc -> mc.level.dimension() == Level.OVERWORLD);
      s.command("daylight", GAME, 0.2F, "time set noon");
      s.command("clear_weather", GAME, 0.0F, "weather clear");
      s.command("resume_ticks", GAME, 0.0F, "tick unfreeze");
      s.command("clear_old_targets", GAME, 0.0F, "kill @e[tag=clover_qa_magna_marks]");
      s.action(
         "equip_magna_and_husk",
         GAME,
         0.7F,
         (mc, audit) -> {
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            CloverGrimoireItem item = (CloverGrimoireItem)BuiltInRegistries.ITEM.getValue(BlockClover.id("magna_grimoire"));
            this.origin = HageQa.onServer(
               mc,
               p -> {
                  MinecraftServer server = p.level().getServer();
                  this.difficulty = server.getWorldData().getDifficulty();
                  server.setDifficulty(Difficulty.NORMAL, true);
                  this.spawnMobs = (Boolean)server.overworld().getGameRules().get(GameRules.SPAWN_MOBS);
                  server.overworld().getGameRules().set(GameRules.SPAWN_MOBS, false, server);
                  p.setGameMode(GameType.SURVIVAL);
                  p.getInventory().clearContent();
                  p.getInventory().setSelectedSlot(0);
                  p.getInventory().setItem(0, new ItemStack(item));
                  p.setHealth(p.getMaxHealth());
                  p.getFoodData().setFoodLevel(20);
                  int y = p.level().getChunk(58, 58).getHeight(Types.MOTION_BLOCKING, 940, 940) + 1;
                  p.teleportTo(p.level(), 940.5, y, 940.5, Set.of(), 0.0F, 0.0F, true);
                  CloverMana.fill(p);
                  Mob mob = CloverNpcs.spawnBeast(
                     p.level(), (EntityType<CloverBeast>)CloverNpcs.BOAR.get(), new Vec3(p.getX(), p.getY(), p.getZ() + 7.0), 180.0F, true
                  );
                  FighterKits.attach(mob, "boar", 3, p.getUUID());
                  ((CloverFighter)mob).setBrain(new MagnaStatusMarksScenario.Still());
                  mob.addTag("clover_qa_magna_marks");
                  mob.setPersistenceRequired();
                  mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(400.0);
                  mob.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1.0);
                  mob.setHealth(400.0F);
                  this.target = mob;
                  return p.position();
               }
            );
            mc.player.getInventory().setSelectedSlot(0);
         }
      );
      HageQa.drawBook(s, "magna_book", "magna");
      this.cast(s, "fireball_1", "magna_exploding_fireball");
      this.marks(s, "burn_1", 4.0F, st -> st.burnStacks() >= 1, rows -> rows.contains(0) || rows.contains(4) || rows.contains(5));
      this.marks(s, "scorched", 4.0F, CloverMagnaStatus::scorched, rows -> rows.contains(1));
      this.cast(s, "fireball_2", "magna_exploding_fireball");
      this.marks(s, "burn_2", 4.0F, st -> st.burnStacks() >= 2, rows -> rows.contains(4) || rows.contains(5));
      this.cast(s, "flame_rope", "magna_flame_rope_binding");
      this.marks(s, "slow", 4.0F, st -> st.slowUntil() > 0L && st.slowStacks() == 2, rows -> rows.contains(6));
      s.capture("bar_slow_burn", GAME, 0.1F);
      this.cast(s, "prison_kill", "magna_prison_kill_buckshot");
      this.marks(s, "caged", 6.0F, CloverMagnaStatus::caged, rows -> rows.contains(3));
      s.capture("bar_caged_burn", GAME, 0.1F);
      this.marks(s, "bind_immune", 8.0F, st -> !st.caged() && st.bindImmuneUntil() > 0L, rows -> rows.contains(8) && !rows.contains(3));
      s.capture("bar_bind_immune", GAME, 0.0F);
      s.action("clean_up", GAME, 0.2F, (mc, audit) -> {
         if (BattleMode.on()) {
            KeyMapping.click(BattleMode.KEY.getKey());
         }

         HageQa.onServer(mc, p -> {
            if (this.target != null) {
               this.target.discard();
            }

            MinecraftServer server = p.level().getServer();
            if (this.difficulty != null) {
               server.setDifficulty(this.difficulty, true);
            }

            server.overworld().getGameRules().set(GameRules.SPAWN_MOBS, this.spawnMobs, server);
            p.getInventory().clearContent();
            p.setGameMode(GameType.CREATIVE);
            CloverMana.fill(p);
            return null;
         });
      });
      s.done(GAME, 0.5F);
   }

   private void cast(ClientAudit.Script s, String name, String id) {
      int[] steady = new int[]{0};
      s.waitFor(
         name + "_aim",
         GAME,
         0.1F,
         14.0F,
         mc -> {
            if (mc.level.getEntity(this.target.getId()) instanceof LivingEntity mob) {
               return ClientCasts.active(mc.player.getId(), mc.level.getGameTime()) != null
                  ? false
                  : CloverMagnaKit.cooldownLeft(mc.player, id, 0.0F) == 0.0F && MagnaGrimoireScenario.aimAt(mc, mob.getBoundingBox().getCenter(), steady);
            } else {
               return false;
            }
         }
      );
      s.action(name + "_press", GAME, 0.0F, (mc, audit) -> {
         HageQa.onServer(mc, p -> {
            CloverMana.fill(p);
            return null;
         });
         HageQa.castPage(mc, id);
      });
      s.waitFor(name + "_plays", GAME, 0.0F, 6.0F, mc -> {
         CastStartPayload c = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
         return c != null && id.equals(c.moveId());
      });
   }

   private void marks(ClientAudit.Script s, String name, float seconds, Predicate<CloverMagnaStatus> state, Predicate<List<Integer>> rows) {
      s.waitFor(name + "_mark", GAME, 0.0F, seconds, mc -> {
         LivingEntity mob = this.mob(mc);
         if (mob == null) {
            return false;
         } else {
            CloverMagnaStatus st = CloverMagnaStatus.of(mob);
            List<Integer> shown = CombatStatusMarks.magnaRows(CombatStatusMarks.row(mob));
            boolean bar = EnemyBars.shown().stream().anyMatch(b -> b.entity() == mob.getId());
            return state.test(st) && rows.test(shown) && bar && stacksAgree(st, shown);
         }
      });
      s.action(name + "_readback", GAME, 0.0F, (mc, audit) -> {
         LivingEntity mob = this.mob(mc);
         if (mob != null) {
            CloverMagnaStatus st = CloverMagnaStatus.of(mob);
            audit.log(name + " t=" + mc.level.getGameTime() + " rows=" + CombatStatusMarks.magnaRows(CombatStatusMarks.row(mob)) + " " + st);
         }
      });
   }

   private static boolean stacksAgree(CloverMagnaStatus st, List<Integer> rows) {
      if (st.burnStacks() != 0) {
         int want = st.burnStacks() == 1 ? 0 : (st.burnStacks() == 2 ? 4 : 5);
         return rows.contains(want);
      } else {
         return !rows.contains(0) && !rows.contains(4) && !rows.contains(5);
      }
   }

   private LivingEntity mob(Minecraft mc) {
      return this.target != null && mc.level.getEntity(this.target.getId()) instanceof LivingEntity mob ? mob : null;
   }

   private static final class Still implements FighterBrain {
      @Override
      public void tick() {
      }

      @Override
      public boolean onHurt(DamageSource source, float amount) {
         return true;
      }

      @Override
      public void stop() {
      }
   }
}
