package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.magic.CloverGrimoireItem;
import com.blockclover.magic.CloverMagnaKit;
import com.blockclover.network.CastStartPayload;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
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
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post;

public final class MagnaBalanceScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final int SITE = 960;
   private static final int EARLY = 8;
   private static final float HEALTH = 300.0F;
   private static final Map<String, double[]> NEW = Map.of(
      "magna_exploding_fireball",
      new double[]{11.0, 90.0},
      "magna_exploding_buckshot",
      new double[]{1.5, 220.0},
      "magna_flame_rope_binding",
      new double[]{4.0, 300.0},
      "magna_grand_slam",
      new double[]{10.0, 320.0},
      "magna_prison_kill_buckshot",
      new double[]{2.0, 720.0}
   );
   private final List<MagnaBalanceScenario.Hit> hits = new CopyOnWriteArrayList<>();
   private volatile Mob target;
   private Vec3 origin;
   private long start;
   private long again;
   private long pressed;
   private int cooldown;
   private final Consumer<Post> hurt = event -> {
      if (this.target != null
         && event.getEntity() == this.target
         && event.getSource().getEntity() instanceof ServerPlayer
         && !event.getSource().getMsgId().endsWith("magna_burn")) {
         this.hits.add(new MagnaBalanceScenario.Hit(this.target.level().getGameTime(), event.getHealthDamage()));
      }
   };

   @Override
   public String description() {
      return "Magna balance: each page's first hit deals its new damage; its key is refused before the new cooldown ends and accepted after";
   }

   @Override
   public void build(ClientAudit.Script s) {
      HageQa.allPages(s);
      s.waitFor("enter_world", ClientAudit.AnyScreen.class, 0.5F, 15.0F, mc -> {
         if (mc.gui.screen() instanceof QuestMonthScreen month) {
            month.onClose();
         }

         if (mc.gui.screen() instanceof DeathScreen && mc.player != null) {
            mc.player.respawn();
         }

         return mc.level != null && mc.gui.screen() == null;
      });
      s.command("flat_world", GAME, 0.5F, "execute in minecraft:overworld run tp @a 960.5 -60 960.5");
      s.waitFor("arrive_on_flat", GAME, 0.5F, 12.0F, mc -> mc.level.dimension() == Level.OVERWORLD);
      s.command("daylight", GAME, 0.2F, "time set noon");
      s.command("resume_ticks", GAME, 0.0F, "tick unfreeze");
      s.command("easy", GAME, 0.0F, "difficulty easy");
      s.command("no_spawns", GAME, 0.0F, "gamerule spawn_mobs false");
      s.command("clear_old_targets", GAME, 0.0F, "kill @e[tag=clover_qa_balance]");
      s.command("clear_slimes", GAME, 0.0F, "kill @e[type=minecraft:slime]");
      s.action("equip_magna", GAME, 0.7F, (mc, audit) -> {
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         CloverGrimoireItem item = (CloverGrimoireItem)BuiltInRegistries.ITEM.getValue(BlockClover.id("magna_grimoire"));
         this.origin = HageQa.onServer(mc, p -> {
            p.setGameMode(GameType.SURVIVAL);
            p.getInventory().clearContent();
            p.getInventory().setSelectedSlot(0);
            p.getInventory().setItem(0, new ItemStack(item));
            p.setHealth(p.getMaxHealth());
            int y = p.level().getChunk(60, 60).getHeight(Types.MOTION_BLOCKING, 960, 960) + 1;
            p.teleportTo(p.level(), 960.5, y, 960.5, Set.of(), 0.0F, 0.0F, true);
            CloverMana.fill(p);
            return p.position();
         });
         mc.player.getInventory().setSelectedSlot(0);
         NeoForge.EVENT_BUS.addListener(Post.class, this.hurt);
      });
      HageQa.drawBook(s, "magna_book", "magna");

      for (String id : CloverMagnaKit.PAGES) {
         this.page(s, id);
      }

      s.command("spawns_back", GAME, 0.0F, "gamerule spawn_mobs true");
      s.action("clean_up", GAME, 0.2F, (mc, audit) -> {
         NeoForge.EVENT_BUS.unregister(this.hurt);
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

   private void page(ClientAudit.Script s, String id) {
      String name = id.replace("magna_", "");
      CloverMagnaKit.Page page = CloverMagnaKit.page(id);
      int[] steady = new int[]{0};
      s.action(name + "_target", GAME, 0.1F, (mc, audit) -> {
         this.start = -1L;
         this.again = -1L;
         HageQa.onServer(mc, p -> {
            if (this.target != null) {
               this.target.discard();
            }

            this.hits.clear();
            p.setHealth(p.getMaxHealth());
            Mob mob = (Mob)EntityTypes.HUSK.create(p.level(), EntitySpawnReason.COMMAND);
            mob.addTag("clover_qa_balance");
            mob.setNoAi(true);
            mob.setPersistenceRequired();
            mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(300.0);
            mob.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1.0);
            mob.getAttribute(Attributes.ARMOR).setBaseValue(0.0);
            mob.setHealth(300.0F);
            mob.snapTo(this.origin.x, this.origin.y, this.origin.z + 7.0, 180.0F, 0.0F);
            p.level().addFreshEntity(mob);
            this.target = mob;
            CloverMana.fill(p);
            return null;
         });
      });
      s.waitFor(
         name + "_aim",
         GAME,
         0.2F,
         12.0F,
         mc -> mc.level.getEntity(this.target.getId()) instanceof LivingEntity mob
            && CloverMagnaKit.cooldownLeft(mc.player, id, 0.0F) == 0.0F
            && ClientCasts.active(mc.player.getId(), mc.level.getGameTime()) == null
            && MagnaGrimoireScenario.aimAt(mc, mob.getBoundingBox().getCenter(), steady)
      );
      s.action(name + "_press", GAME, 0.0F, (mc, audit) -> HageQa.castPage(mc, id));
      s.waitFor(name + "_plays", GAME, 0.0F, 8.0F, mc -> {
         CastStartPayload cast = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
         if (cast != null && id.equals(cast.moveId())) {
            this.start = cast.startTick();
            return true;
         } else {
            return false;
         }
      });
      s.waitFor(name + "_hit", GAME, 0.0F, 10.0F, mc -> !this.hits.isEmpty());
      s.action(
         name + "_damage",
         GAME,
         0.0F,
         (mc, audit) -> HageQa.onServer(
            mc,
            p -> {
               double power = CloverStats.derived(p).spellDamage();
               double want = NEW.get(id)[0] * power;
               this.cooldown = CloverMagnaKit.cooldown(p, id);
               MagnaBalanceScenario.Hit first = this.hits.getFirst();
               HageQa.result(
                  audit,
                  name + "_data",
                  page.hit().damage() == NEW.get(id)[0] && page.cooldown() == NEW.get(id)[1],
                  "kit damage " + page.hit().damage() + ", cooldown " + page.cooldown()
               );
               HageQa.result(
                  audit,
                  name + "_first_hit",
                  Math.abs(first.amount() - want) < 0.001,
                  "first hit "
                     + first.amount()
                     + " at age "
                     + (first.tick() - this.start)
                     + ", want "
                     + NEW.get(id)[0]
                     + " x spell damage "
                     + power
                     + " = "
                     + want
                     + "; hits "
                     + this.hits.stream().map(h -> h.tick() - this.start + ":" + h.amount()).toList()
               );
               return null;
            }
         )
      );
      s.waitFor(
         name + "_early",
         GAME,
         0.0F,
         (float)NEW.get(id)[1] / 20.0F + 10.0F,
         mc -> this.start >= 0L && mc.level.getGameTime() > this.start + 20L && serverLeft(mc, id) * this.cooldown <= 8.0F
      );
      s.action(
         name + "_early_press",
         GAME,
         0.0F,
         (mc, audit) -> {
            HageQa.onServer(mc, p -> {
               CloverMana.fill(p);
               return null;
            });
            this.pressed = mc.level.getGameTime();
            audit.log(
               name
                  + " early press at age "
                  + (this.pressed - this.start)
                  + ", server ticks left "
                  + serverLeft(mc, id) * this.cooldown
                  + " of "
                  + this.cooldown
            );
            HageQa.castPage(mc, id);
         }
      );
      s.waitFor(name + "_early_settles", GAME, 0.0F, 5.0F, mc -> mc.level.getGameTime() >= this.pressed + 3L);
      s.action(
         name + "_refused",
         GAME,
         0.0F,
         (mc, audit) -> {
            CastStartPayload cast = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
            float left = serverLeft(mc, id);
            HageQa.result(
               audit,
               name + "_refused_before_cooldown",
               (cast == null || cast.startTick() == this.start) && left > 0.0F,
               "active " + (cast == null ? "none" : cast.moveId() + "@" + (cast.startTick() - this.start)) + ", server cooldown left " + left
            );
         }
      );
      s.waitFor(
         name + "_ready",
         GAME,
         0.0F,
         5.0F,
         mc -> mc.level.getGameTime() >= this.start + this.cooldown + 1L && CloverMagnaKit.cooldownLeft(mc.player, id, 0.0F) == 0.0F
      );
      s.action(name + "_ready_press", GAME, 0.0F, (mc, audit) -> {
         audit.log(name + " press at age " + (mc.level.getGameTime() - this.start));
         HageQa.castPage(mc, id);
      });
      s.waitFor(name + "_accepted_after_cooldown", GAME, 0.0F, 4.0F, mc -> {
         CastStartPayload cast = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
         if (cast != null && id.equals(cast.moveId()) && cast.startTick() > this.start) {
            this.again = cast.startTick();
            return true;
         } else {
            return false;
         }
      });
      s.action(
         name + "_cooldown",
         GAME,
         0.0F,
         (mc, audit) -> HageQa.result(
            audit,
            name + "_cooldown_length",
            this.again - this.start >= this.cooldown && this.again - this.start <= this.cooldown + 20,
            "recast at age " + (this.again - this.start) + ", cooldown " + this.cooldown
         )
      );
      s.waitFor(name + "_finished", GAME, 0.0F, 15.0F, mc -> mc.level.getGameTime() - this.again >= page.beat("end") + 70);
   }

   private static float serverLeft(Minecraft mc, String id) {
      try {
         return HageQa.onServer(mc, p -> CloverMagnaKit.cooldownLeft(p, id, 0.0F));
      } catch (Exception var3) {
         throw new IllegalStateException(var3);
      }
   }

   private record Hit(long tick, float amount) {
   }
}
