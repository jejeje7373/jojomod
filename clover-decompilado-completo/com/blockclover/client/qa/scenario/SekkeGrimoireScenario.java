package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.ClientSekkeEffects;
import com.blockclover.client.magic.ClientSekkeSeat;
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
import com.blockclover.combat.CloverSekkeStatus;
import com.blockclover.magic.CloverGrimoireItem;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverSekkeKit;
import com.blockclover.magic.GrimoirePathRules;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.CloverSekkeEventPayload;
import com.blockclover.stats.CloverMana;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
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

public final class SekkeGrimoireScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final int SITE = 1120;
   private Vec3 origin;
   private int targetId;
   private long start = -1L;
   private double mana;

   @Override
   public String description() {
      return "Sekke's illustrated edition, four battle pages, two Venom stacks, shell volley and Whip cancel";
   }

   @Override
   public void build(ClientAudit.Script s) {
      HageQa.allPages(s);
      s.waitFor("enter_world", ClientAudit.AnyScreen.class, 0.2F, 18.0F, mc -> {
         if (mc.gui.screen() instanceof QuestMonthScreen month) {
            month.onClose();
         }

         return mc.level != null && mc.gui.screen() == null;
      });
      s.command("flat", GAME, 0.0F, "execute in minecraft:overworld run tp @a 1120.5 -60 1120.5");
      s.command("normal", GAME, 0.0F, "difficulty normal");
      s.command("resume", GAME, 0.0F, "tick unfreeze");
      s.command("light", GAME, 0.0F, "time set noon");
      s.command("remove_previous_target", GAME, 0.0F, "kill @e[tag=clover_qa_sekke]");
      s.waitFor("arrive", GAME, 0.2F, 15.0F, mc -> mc.level.dimension() == Level.OVERWORLD);
      s.action(
         "equip_edition",
         GAME,
         0.3F,
         (mc, audit) -> {
            CloverGrimoireItem item = (CloverGrimoireItem)BuiltInRegistries.ITEM.getValue(BlockClover.id("sekke_grimoire"));
            HageQa.result(
               audit,
               "ordered_battle_pages",
               item.book().moves().stream().map(page -> page.id()).toList().equals(GrimoirePathRules.order("sekke", CloverSekkeKit.PAGES))
                  && CloverSekkeKit.PAGES.size() == 4,
               item.book().moves().toString()
            );

            for (String asset : List.of(
               "textures/grimoire/sekke.png",
               "textures/grimoire/sekke_glow.png",
               "textures/item/sekke_grimoire.png",
               "geckolib/models/grimoire/sekke.geo.json",
               "geckolib/animations/grimoire/sekke.animation.json"
            )) {
               HageQa.result(audit, "edition_resource", mc.getResourceManager().getResource(BlockClover.id(asset)).isPresent(), asset);
            }

            this.origin = HageQa.onServer(mc, p -> {
               p.setGameMode(GameType.SURVIVAL);
               p.getInventory().clearContent();
               p.getInventory().setSelectedSlot(0);
               p.getInventory().setItem(0, new ItemStack(item));
               p.setHealth(p.getMaxHealth());
               p.getFoodData().setFoodLevel(20);
               int y = p.level().getChunk(70, 70).getHeight(Types.MOTION_BLOCKING, 1120, 1120) + 1;
               p.teleportTo(p.level(), 1120.5, y, 1120.5, Set.of(), 0.0F, 0.0F, true);
               Mob mob = (Mob)EntityTypes.HUSK.create(p.level(), EntitySpawnReason.COMMAND);
               mob.addTag("clover_qa_sekke");
               mob.setNoAi(true);
               mob.setPersistenceRequired();
               mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(180.0);
               mob.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1.0);
               mob.setHealth(180.0F);
               mob.snapTo(p.getX(), y, p.getZ() + 6.0, 180.0F, 0.0F);
               p.level().addFreshEntity(mob);
               this.targetId = mob.getId();
               CloverMana.fill(p);
               return p.position();
            });
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.player.getInventory().setSelectedSlot(0);
         }
      );
      HageQa.drawBook(s, "sekke_book", "sekke");
      s.waitFor(
         "four_distinct_page_icons",
         GAME,
         0.3F,
         10.0F,
         mc -> {
            MoveBarPaint.Bar bar = BattleMode.bar();
            if (bar != null && bar.open() >= 6 && bar.slots().stream().filter(MoveBarPaint.Slot::move).count() == 4L) {
               HashSet<String> icons = new HashSet<>();
               List<String> pages = GrimoirePathRules.order("sekke", CloverSekkeKit.PAGES);

               for (int i = 0; i < 4; i++) {
                  String id = pages.get(i);
                  String[] icon = CloverUiIcons.get("moves", id);
                  if (!id.equals(bar.slots().get(i).icon())
                     || icon == null
                     || icon.length != 16
                     || !Arrays.stream(icon).allMatch(row -> row.length() == 16)
                     || !icons.add(String.join("", icon))) {
                     return false;
                  }
               }

               return true;
            } else {
               return false;
            }
         }
      );
      s.capture("four_bronze_pages", GAME, 0.0F);
      HageQa.fifthPageOff(s, "sekke_shooting_star");
      this.cast(s, "blast", "sekke_mana_blast", CameraType.FIRST_PERSON, false);
      s.waitFor(
         "needles_fire_on_commit_tick",
         GAME,
         0.0F,
         4.0F,
         mc -> this.events(mc)
            .stream()
            .anyMatch(
               e -> e.event().equals("fire")
                  && e.tick() - e.start() == CloverSekkeKit.page("sekke_mana_blast").commit()
                  && CloverSekkeKit.page("sekke_mana_blast").commit() == CloverGrimoires.move("sekke_mana_blast").lockTick()
            )
      );
      s.waitFor("needles_hit_and_damage", GAME, 0.0F, 12.0F, mc -> this.hit(mc) && this.victim(mc).getHealth() < 180.0F);
      s.check(
         "independent_recharges",
         GAME,
         0.0F,
         mc -> CloverSekkeKit.PAGES.subList(1, 4).stream().allMatch(id -> CloverSekkeKit.cooldownLeft(mc.player, id, 0.0F) == 0.0F)
      );
      s.capture("blast_impact_first_person", GAME, 0.0F);
      this.bite(s, 1, false);
      this.cast(s, "whip", "sekke_mana_whip", CameraType.THIRD_PERSON_BACK, false);
      s.waitFor("whip_windup", GAME, 0.0F, 8.0F, mc -> this.events(mc).stream().anyMatch(e -> e.event().equals("lash")));
      s.capture("mana_whip_first_swing", GAME, 0.0F);
      s.waitFor("first_lash_hit", GAME, 0.0F, 12.0F, this::hit);
      s.action("sprint_edge", GAME, 0.0F, (mc, audit) -> mc.options.keySprint.setDown(true));
      s.waitFor("whip_stopped_between_lashes", GAME, 0.0F, 8.0F, mc -> this.events(mc).stream().anyMatch(e -> e.event().equals("cast_stop")));
      s.action("release_sprint", GAME, 0.0F, (mc, audit) -> mc.options.keySprint.setDown(false));
      s.check("only_one_lash", GAME, 0.0F, mc -> this.events(mc).stream().filter(e -> e.event().equals("lash")).count() == 1L);
      this.bite(s, 2, true);
      this.cast(s, "cannon", "sekke_magnum_cannonball", CameraType.THIRD_PERSON_BACK, false);
      s.waitFor("rooted_shell", GAME, 0.0F, 8.0F, mc -> CloverSekkeStatus.of(mc.player).castSpeed() == 0.0F);
      s.waitFor("twelve_point_ward", GAME, 0.0F, 8.0F, mc -> CloverSekkeStatus.of(mc.player).ward() == 12.0F);
      s.capture("formed_ward_third_person", GAME, 0.0F);
      s.waitFor(
         "eight_real_landings",
         GAME,
         0.0F,
         12.0F,
         mc -> this.events(mc)
               .stream()
               .filter(e -> e.event().equals("body") || e.event().equals("ground"))
               .map(CloverSekkeEventPayload::index)
               .distinct()
               .count()
            == 8L
      );
      s.check(
         "direct_and_ground_contacts",
         GAME,
         0.0F,
         mc -> this.events(mc).stream().anyMatch(e -> e.event().equals("body") && e.targetId() == this.targetId)
            && this.events(mc).stream().anyMatch(e -> e.event().equals("ground"))
            && this.events(mc).stream().filter(e -> e.event().equals("fire") && e.path().size() >= 2).map(CloverSekkeEventPayload::index).distinct().count()
               == 8L
      );
      s.action("side_camera", GAME, 0.0F, (mc, audit) -> {
         ArmorStand camera = new ArmorStand(mc.level, this.origin.x + 6.0, this.origin.y + 1.0, this.origin.z + 3.0);
         camera.snapTo(this.origin.x + 6.0, this.origin.y + 1.0, this.origin.z + 3.0, 90.0F, 5.0F);
         camera.setYHeadRot(90.0F);
         mc.setCameraEntity(camera);
      });
      s.capture("volley_landings_side", GAME, 0.1F);
      s.action("return_camera", GAME, 0.0F, (mc, audit) -> mc.setCameraEntity(mc.player));
      if (CloverSekkeKit.PAGES.contains("sekke_shooting_star")) {
         this.ride(s, false);
         this.ride(s, true);
      }

      s.action("clean_up", GAME, 0.1F, (mc, audit) -> {
         BattleMode.slotKey(4).setDown(false);
         mc.options.keySprint.setDown(false);
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         if (BattleMode.on()) {
            KeyMapping.click(BattleMode.KEY.getKey());
         }

         HageQa.onServer(mc, p -> {
            Entity target = p.level().getEntity(this.targetId);
            if (target != null) {
               target.discard();
            }

            p.getInventory().clearContent();
            p.setGameMode(GameType.CREATIVE);
            CloverMana.fill(p);
            return null;
         });
      });
      s.done(GAME, 0.3F);
   }

   private void cast(ClientAudit.Script s, String name, String id, CameraType camera, boolean hold) {
      int[] steady = new int[]{0};
      s.action(name + "_view", GAME, 0.0F, (mc, audit) -> {
         mc.options.setCameraType(camera);
         this.start = -1L;
      });
      s.waitFor(
         name + "_aim_and_ready",
         GAME,
         0.1F,
         30.0F,
         mc -> this.victim(mc) != null
            && CloverSekkeKit.cooldownLeft(mc.player, id, 0.0F) == 0.0F
            && !mc.player.getCooldowns().isOnCooldown(mc.player.getMainHandItem())
            && MagnaGrimoireScenario.aimAt(
               mc, id.equals("sekke_shooting_star") ? this.origin.add(-8.0, 1.0, 0.0) : this.victim(mc).getBoundingBox().getCenter(), steady
            )
      );
      s.action(name + "_battle_key", GAME, 0.0F, (mc, audit) -> {
         this.mana = CloverMana.current(mc.player);
         if (hold) {
            BattleMode.slotKey(HageQa.page(mc, id)).setDown(true);
         }

         HageQa.castPage(mc, id);
      });
      s.waitFor(
         name + "_casting_with_bronze_aura",
         GAME,
         0.0F,
         10.0F,
         mc -> {
            CastStartPayload row = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
            if (row != null && id.equals(row.moveId())) {
               this.start = row.startTick();
               CloverBookAuraPose aura = CloverBookAura.lastDrawn(mc.player.getId());
               return CloverSekkeKit.cooldownLeft(mc.player, id, 0.0F) > 0.0F
                  && CloverMana.current(mc.player) < this.mana
                  && aura != null
                  && aura.element().equals("bronze")
                  && aura.strength() > 0.1;
            } else {
               return false;
            }
         }
      );
      s.check(name + "_usable_caster_clip", GAME, 0.0F, mc -> CloverPlayerAnimations.rig(id) != null);
      s.waitFor(name + "_native_effects", GAME, 0.0F, 5.0F, mc -> CloverMoveVfxRenderer.lastQuads() > 0);
   }

   private void bite(ClientAudit.Script s, int stacks, boolean sidestep) {
      this.cast(s, "lizard_" + stacks, "sekke_poison_lizard", CameraType.FIRST_PERSON, false);
      if (sidestep) {
         s.waitFor("bite_" + stacks + "_released", GAME, 0.0F, 8.0F, mc -> this.events(mc).stream().anyMatch(e -> e.event().equals("release")));
         s.action("bite_" + stacks + "_target_sidesteps", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
            Entity target = p.level().getEntity(this.targetId);
            if (target != null) {
               target.snapTo(this.origin.x + 1.3, this.origin.y, this.origin.z + 6.0, 180.0F, 0.0F);
            }

            return null;
         }));
      }

      s.waitFor(
         "bite_" + stacks + "_venom",
         GAME,
         0.0F,
         10.0F,
         mc -> this.hit(mc)
            && CloverSekkeStatus.of(this.victim(mc))
               .venom()
               .stream()
               .anyMatch(v -> v.source() == mc.player.getId() && v.stacks() == stacks && v.perSecond() > 0.0F)
      );
      if (sidestep) {
         s.check("bite_" + stacks + "_steered_to_moving_target", GAME, 0.0F, mc -> this.events(mc).stream().anyMatch(e -> e.event().equals("steer")));
      }

      s.action(
         "bite_" + stacks + "_readback",
         GAME,
         0.0F,
         (mc, audit) -> audit.log(
            "target "
               + this.targetId
               + " at "
               + this.victim(mc).position()
               + ", Venom "
               + CloverSekkeStatus.of(this.victim(mc)).venom()
               + ", path "
               + this.events(mc)
                  .stream()
                  .map(
                     e -> e.event()
                        + "["
                        + e.index()
                        + "] t="
                        + (e.tick() - e.start())
                        + " id="
                        + e.targetId()
                        + " pos="
                        + e.pos()
                        + " path="
                        + e.path().size()
                  )
                  .toList()
         )
      );
      s.capture("venom_" + stacks + "_on_target", GAME, 0.0F);
      if (sidestep) {
         s.action("bite_" + stacks + "_restore_target", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
            Entity target = p.level().getEntity(this.targetId);
            if (target != null) {
               target.snapTo(this.origin.x, this.origin.y, this.origin.z + 6.0, 180.0F, 0.0F);
            }

            return null;
         }));
      }
   }

   private void ride(ClientAudit.Script s, boolean held) {
      String name = held ? "held_star" : "tap_star";
      s.action(
         name + "_open_lane",
         GAME,
         0.0F,
         (mc, audit) -> HageQa.onServer(mc, p -> p.teleportTo(p.level(), this.origin.x, this.origin.y, this.origin.z, Set.of(), 90.0F, 0.0F, true))
      );
      this.cast(s, name, "sekke_shooting_star", held ? CameraType.THIRD_PERSON_BACK : CameraType.FIRST_PERSON, held);
      s.waitFor(name + "_riding", GAME, 0.0F, 8.0F, mc -> CloverSekkeStatus.of(mc.player).castSpeed() == 0.0F);
      s.check(name + "_seated_eyes", GAME, 0.0F, mc -> {
         Vec3 eye = ClientSekkeSeat.eye(mc.player, 0.0F);
         return eye.y > 0.24 && eye.y < 0.41 && eye.horizontalDistance() < 0.5;
      });
      s.capture(name + "_mounted", GAME, 0.0F);
      CloverSekkeKit.Ride ride = CloverSekkeKit.page("sekke_shooting_star").ride();
      int extra = held ? ride.maxExtraCruise() : 0;
      s.waitFor(name + "_touchdown", GAME, 0.0F, 12.0F, mc -> this.events(mc).stream().anyMatch(e -> e.event().equals("land")));
      s.action(
         name + "_distance",
         GAME,
         0.0F,
         (mc, audit) -> {
            BattleMode.slotKey(4).setDown(false);
            CloverSekkeEventPayload actual = this.events(mc).stream().filter(e -> e.event().equals("land")).findFirst().orElseThrow();
            double distance = actual.pos().subtract(this.origin).horizontalDistance();
            double expected = ride.distance(ride.land() + extra, extra);
            HageQa.result(
               audit,
               name + "_authored_travel",
               actual.index() == extra
                  && Math.abs(expected - distance) < 0.13
                  && this.events(mc).stream().anyMatch(e -> e.event().equals("brake") && e.index() == extra),
               "cruise ticks=" + actual.index() + ", travel=" + distance + ", expected=" + expected
            );
         }
      );
   }

   private LivingEntity victim(Minecraft mc) {
      return mc.level.getEntity(this.targetId) instanceof LivingEntity e ? e : null;
   }

   private List<CloverSekkeEventPayload> events(Minecraft mc) {
      return ClientSekkeEffects.events(mc.player.getId(), this.start);
   }

   private boolean hit(Minecraft mc) {
      return this.victim(mc) != null && this.events(mc).stream().anyMatch(e -> e.event().equals("hit") && e.targetId() == this.targetId);
   }
}
