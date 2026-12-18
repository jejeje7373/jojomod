package com.blockclover.client.qa.scenario;

import com.blockclover.ceremony.CeremonyProgress;
import com.blockclover.ceremony.CloverCeremony;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.ClientMimosaEffects;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.combat.MimosaPlantTarget;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverMimosaKit;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.CloverMimosaEventPayload;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.ServerScoreboard;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class MimosaTruthArrowScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final String TRUTH = "mimosa_flower_of_truth";
   private static final String TEAM = "qaTruthArchers";
   private static final String TAG = "clover_qa_truth_arrow";
   private static final int SITE = 1590;
   private Vec3 center;
   private long start = -1L;
   private int first;
   private int second;
   private int ally;
   private int arrowId;
   private Difficulty difficulty;
   private double firstClientX = Double.NaN;
   private double lastClientX = Double.NaN;
   private double minClientSpeed = Double.POSITIVE_INFINITY;
   private boolean sawInside;

   @Override
   public String description() {
      return "Flower of Truth sprout arrow order, piercing and client pass-through";
   }

   @Override
   public long timeoutSeconds() {
      return 130L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("enter_world", ClientAudit.AnyScreen.class, 0.0F, 90.0F, mc -> {
         if (mc.gui.screen() instanceof DeathScreen && mc.player != null) {
            mc.player.respawn();
         }

         if (mc.gui.screen() instanceof QuestMonthScreen month) {
            month.onClose();
         }

         return mc.player != null && mc.player.isAlive() && mc.gui.screen() == null;
      });
      s.action("stage_earned_mimosa", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         HageQa.pastChurch(p, 3);
         CloverCeremony.qaRestore(p, new CeremonyProgress(2, true, 3, true, false, "mimosa"));
         CloverStats.setLevel(p, 3);
         CloverPlayerGrimoire.bind(p, CloverGrimoires.book("mimosa"));
         p.setGameMode(GameType.SURVIVAL);
         ServerLevel level = p.level().getServer().overworld();
         int y = level.getChunk(99, 99).getHeight(Types.MOTION_BLOCKING, 1590, 1590) + 1;
         p.teleportTo(level, 1590.5, y, 1590.5, Set.of(), 0.0F, 10.0F, true);
         this.center = p.position().add(0.0, 0.0, 6.0);
         this.difficulty = level.getDifficulty();
         if (this.difficulty == Difficulty.PEACEFUL) {
            level.getServer().setDifficulty(Difficulty.NORMAL, true);
         }

         ServerScoreboard board = level.getScoreboard();
         if (board.getPlayerTeam("qaTruthArchers") == null) {
            board.addPlayerTeam("qaTruthArchers");
         }

         CloverMana.fill(p);
         return null;
      }));
      HageQa.putAwayReveal(s, "arrows");
      s.waitFor("close_month", ClientAudit.AnyScreen.class, 0.0F, 12.0F, mc -> {
         if (mc.gui.screen() instanceof QuestMonthScreen month) {
            month.onClose();
         }

         return mc.gui.screen() == null;
      });
      HageQa.drawBook(s, "archery_book", "mimosa");
      s.check("earned_truth_on_two", GAME, 0.0F, mc -> HageQa.page(mc, "mimosa_flower_of_truth") == 1);
      this.stageAndCast(s, true);
      s.action(
         "two_intersections_in_one_arrow_step",
         GAME,
         0.0F,
         (mc, a) -> HageQa.onServer(
            mc,
            p -> {
               List<MimosaPlantTarget> plants = p.level().getEntitiesOfClass(MimosaPlantTarget.class, new AABB(this.center, this.center).inflate(3.0));
               plants.sort(Comparator.comparingDouble(plant -> plant.getX()));
               if (plants.size() != 2) {
                  throw new IllegalStateException("Expected two arrow-contact surfaces: " + plants);
               } else {
                  MimosaPlantTarget left = plants.get(0);
                  MimosaPlantTarget right = plants.get(1);
                  Vec3 from = this.center.add(-5.0, 0.95, 0.0);
                  Vec3 to = from.add(6.3, 0.0, 0.0);
                  double entryLeft = ((Vec3)left.getBoundingBox().clip(from, to).orElseThrow()).distanceTo(from);
                  double entryRight = ((Vec3)right.getBoundingBox().clip(from, to).orElseThrow()).distanceTo(from);
                  double originLeft = left.position().distanceTo(from);
                  double originRight = right.position().distanceTo(from);
                  HageQa.result(
                     a,
                     "origin_order_opposes_actual_entry",
                     entryLeft < entryRight && originRight < originLeft,
                     "first="
                        + this.first
                        + " second="
                        + this.second
                        + " entries="
                        + entryLeft
                        + ","
                        + entryRight
                        + " origins="
                        + originLeft
                        + ","
                        + originRight
                  );
                  Arrow arrow = fire(p, mob(p, this.ally), from, 6.3, false);
                  HageQa.result(a, "ordinary_arrow", arrow.getPierceLevel() == 0, "arrow=" + arrow.getId());
                  return null;
               }
            }
         )
      );
      s.waitFor("ordinary_arrow_break", GAME, 0.0F, 4.0F, mc -> !this.events(mc).all("sprout_break").isEmpty());
      s.action(
         "front_coil_absorbed_ordinary_arrow_then_shoot_crossbow",
         GAME,
         0.0F,
         (mc, a) -> HageQa.onServer(
            mc,
            p -> {
               List<CloverMimosaEventPayload> breaks = this.events(mc).all("sprout_break");
               HageQa.result(
                  a,
                  "first_actual_surface_only",
                  breaks.size() == 1
                     && breaks.getFirst().targetId() == this.first
                     && mob(p, this.first).getHealth() == 100.0F
                     && mob(p, this.second).getHealth() == 100.0F,
                  "breaks=" + breaks + " hp=" + mob(p, this.first).getHealth() + "," + mob(p, this.second).getHealth()
               );
               Arrow arrow = fire(p, mob(p, this.ally), this.center.add(-5.0, 0.95, 0.0), 6.3, true);
               HageQa.result(
                  a, "crossbow_enchantment_granted_piercing", arrow.getPierceLevel() == 1, "arrow=" + arrow.getId() + " piercing=" + arrow.getPierceLevel()
               );
               return null;
            }
         )
      );
      s.waitFor("piercing_arrow_break", GAME, 0.0F, 4.0F, mc -> this.events(mc).all("sprout_break").size() >= 2);
      s.action(
         "piercing_reaches_enclosed_body",
         GAME,
         0.0F,
         (mc, a) -> HageQa.onServer(
            mc,
            p -> {
               List<CloverMimosaEventPayload> breaks = this.events(mc).all("sprout_break");
               LivingEntity hit = mob(p, this.second);
               HageQa.result(
                  a,
                  "pierced_second_coil_and_its_patient",
                  breaks.size() == 2
                     && breaks.get(1).targetId() == this.second
                     && hit.getHealth() < 100.0F
                     && mob(p, this.first).getHealth() == 100.0F
                     && p.level().getGameTime() - this.start < 60L,
                  "breaks=" + breaks + " hp=" + mob(p, this.first).getHealth() + "," + hit.getHealth() + " age=" + (p.level().getGameTime() - this.start)
               );
               return null;
            }
         )
      );
      this.stageAndCast(s, false);
      s.action(
         "caster_arrow_approaches_ineligible_coil",
         GAME,
         0.0F,
         (mc, a) -> HageQa.onServer(
            mc,
            p -> {
               Vec3 from = this.center.add(-4.0, 0.95, 0.0);
               Vec3 to = from.add(6.0, 0.0, 0.0);
               List<MimosaPlantTarget> plants = p.level().getEntitiesOfClass(MimosaPlantTarget.class, new AABB(this.center, this.center).inflate(3.0));
               LivingEntity patient = mob(p, this.first);
               HageQa.result(
                  a,
                  "pass_lane_crosses_coil_and_clears_body",
                  plants.size() == 1
                     && plants.getFirst().getBoundingBox().clip(from, to).isPresent()
                     && patient.getBoundingBox().inflate(0.3).clip(from, to).isEmpty(),
                  "from=" + from + " end=" + to + " body=" + patient.getBoundingBox()
               );
               this.arrowId = fire(p, p, from, 0.43, false).getId();
               return null;
            }
         )
      );
      s.waitFor("observe_native_client_arrow_cross_coil", GAME, 0.0F, 4.0F, mc -> {
         if (mc.level.getEntity(this.arrowId) instanceof Arrow arrow) {
            double var5 = arrow.getX() - this.center.x;
            if (Double.isNaN(this.firstClientX)) {
               this.firstClientX = var5;
            }

            this.lastClientX = var5;
            this.minClientSpeed = Math.min(this.minClientSpeed, arrow.getDeltaMovement().x);
            if (Math.abs(var5) < 0.85) {
               this.sawInside = true;
            }

            return var5 > 1.25;
         } else {
            return false;
         }
      });
      s.action(
         "server_and_client_flew_through_live_coil",
         GAME,
         0.0F,
         (mc, a) -> HageQa.onServer(
            mc,
            p -> {
               Entity arrow = p.level().getEntity(this.arrowId);
               List<MimosaPlantTarget> remaining = p.level().getEntitiesOfClass(MimosaPlantTarget.class, new AABB(this.center, this.center).inflate(3.0));
               HageQa.result(
                  a,
                  "predicted_arrow_never_reversed",
                  this.firstClientX < -0.85 && this.sawInside && this.lastClientX > 1.25 && this.minClientSpeed > 0.0,
                  "firstX=" + this.firstClientX + " lastX=" + this.lastClientX + " inside=" + this.sawInside + " minClientVx=" + this.minClientSpeed
               );
               HageQa.result(
                  a,
                  "authoritative_arrow_passed_live_coil",
                  arrow != null
                     && arrow.getX() > this.center.x + 1.0
                     && arrow.getDeltaMovement().x > 0.0
                     && remaining.size() == 1
                     && this.events(mc).all("sprout_break").isEmpty()
                     && mob(p, this.first).getHealth() == 100.0F,
                  "arrow=" + (arrow == null ? "absent" : arrow.position()) + " plants=" + remaining.size() + " age=" + (p.level().getGameTime() - this.start)
               );
               return null;
            }
         )
      );
      s.action("clean_archery_fixtures", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         this.clean(p);
         ServerScoreboard board = p.level().getScoreboard();
         if (board.getPlayerTeam("qaTruthArchers") != null) {
            board.removePlayerTeam(board.getPlayerTeam("qaTruthArchers"));
         }

         if (this.difficulty == Difficulty.PEACEFUL) {
            p.level().getServer().setDifficulty(this.difficulty, true);
         }

         return null;
      }));
      s.done(GAME, 0.2F);
   }

   private void stageAndCast(ClientAudit.Script s, boolean pair) {
      String name = pair ? "paired" : "ineligible";
      s.action(name + "_place_patients", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         this.clean(p);
         this.first = this.create(p, 0.0, 0.78);
         if (pair) {
            this.second = this.create(p, 0.04, 0.0);
            this.ally = this.create(p, -5.0, 0.0);
         }

         return null;
      }));
      int[] steady = new int[]{0};
      s.waitFor(
         name + "_aim_visible_floor",
         GAME,
         0.0F,
         25.0F,
         mc -> CloverMimosaKit.cooldownLeft(mc.player, "mimosa_flower_of_truth", 0.0F) == 0.0F
            && ShoulderAimScenario.aimAt(mc, this.center.add(1.5, 0.0, 0.0), steady)
      );
      s.action(name + "_cast_key_two", GAME, 0.0F, (mc, a) -> HageQa.castPage(mc, 1));
      s.waitFor(name + "_new_server_cast", GAME, 0.0F, 6.0F, mc -> {
         CastStartPayload cast = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
         if (cast != null && "mimosa_flower_of_truth".equals(cast.moveId()) && cast.startTick() > this.start) {
            this.start = cast.startTick();
            return true;
         } else {
            return false;
         }
      });
      s.waitFor(name + "_server_roots", GAME, 0.0F, 6.0F, mc -> {
         Set<Integer> bound = this.events(mc).all("sprout_bind").stream().map(event -> event.targetId()).collect(Collectors.toSet());
         return bound.equals(pair ? Set.of(this.first, this.second) : Set.of(this.first));
      });
   }

   private ClientMimosaEffects.Events events(Minecraft mc) {
      return ClientMimosaEffects.events(mc.player.getId(), this.start, "mimosa_flower_of_truth");
   }

   private static LivingEntity mob(ServerPlayer p, int id) {
      return (LivingEntity)p.level().getEntity(id);
   }

   private void clean(ServerPlayer p) {
      for (Entity e : p.level().getEntities(p, new AABB(this.center, this.center).inflate(25.0), ex -> ex.entityTags().contains("clover_qa_truth_arrow"))) {
         e.discard();
      }
   }

   private int create(ServerPlayer p, double x, double z) {
      Husk mob = (Husk)EntityTypes.HUSK.create(p.level(), EntitySpawnReason.COMMAND);
      mob.setNoAi(true);
      mob.setPersistenceRequired();
      mob.addTag("clover_qa_truth_arrow");
      mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100.0);
      mob.setHealth(100.0F);
      mob.snapTo(this.center.x + x, this.center.y, this.center.z + z, 90.0F, 0.0F);
      p.level().addFreshEntity(mob);
      ServerScoreboard board = p.level().getScoreboard();
      board.addPlayerToTeam(mob.getScoreboardName(), board.getPlayerTeam("qaTruthArchers"));
      return mob.getId();
   }

   private static Arrow fire(ServerPlayer p, LivingEntity shooter, Vec3 from, double speed, boolean piercing) {
      ItemStack weapon = new ItemStack(piercing ? Items.CROSSBOW : Items.BOW);
      if (piercing) {
         weapon.enchant(p.level().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.PIERCING), 1);
      }

      Arrow arrow = new Arrow(p.level(), shooter, new ItemStack(Items.ARROW), weapon);
      arrow.setPos(from);
      arrow.setNoGravity(true);
      arrow.setDeltaMovement(speed, 0.0, 0.0);
      arrow.addTag("clover_qa_truth_arrow");
      p.level().addFreshEntity(arrow);
      return arrow;
   }
}
