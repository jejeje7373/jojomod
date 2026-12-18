package com.blockclover.client.qa.scenario;

import com.blockclover.client.combat.ComboOneTrailRenderer;
import com.blockclover.client.magic.vfx.CloverActiveCasts;
import com.blockclover.client.magic.vfx.CloverMoveVfxRenderer;
import com.blockclover.client.magic.vfx.CloverSlamLandings;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverGrimoireItem;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverModeService;
import com.blockclover.magic.CloverMovePickRules;
import com.blockclover.magic.CloverPages;
import com.blockclover.registry.CloverItems;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;

public final class AstaBladeTrailsScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final String SWORD = "asta_demon_slayer_sword";
   private static final String SLAM = "asta_demon_slayer_leap_slam";
   private static final int SPOT = 776;
   private final List<ComboOneTrailRenderer.Draw> draws = new CopyOnWriteArrayList<>();
   private ClientAudit.Script script;
   private Vec3 arena;
   private BlockPos ledge;
   private final BlockState[] ledgeBlocks = new BlockState[6];
   private Mob dummy;
   private CameraType oldCamera;
   private UnrealSwordPaintPixels thirdPersonPixels;
   private UnrealSwordPaintPixels firstPersonPixels;
   private volatile long start;

   @Override
   public String description() {
      return "Demon-Slayer draw and Leap Slam blade trails, flecks, impact burst and eruption, third and first person";
   }

   @Override
   public void build(ClientAudit.Script steps) {
      HageQa.allPages(steps);
      this.script = steps;
      steps.waitFor("world", ClientAudit.AnyScreen.class, 0.0F, 90.0F, mc -> mc.player != null && mc.level != null);
      steps.action(
         "observe_trails",
         GAME,
         0.0F,
         (mc, s) -> {
            this.oldCamera = mc.options.getCameraType();
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            ComboOneTrailRenderer.observe(d -> {
               if (!d.move().isEmpty()) {
                  this.draws.add(d);
               }
            });
            int caster = mc.player.getId();
            Predicate<ComboOneTrailRenderer.Draw> cut = d -> d.entityId() == caster
               && "asta_demon_slayer_leap_slam".equals(d.move())
               && d.sourceSeconds() * 20.0 >= 21.0
               && d.sourceSeconds() * 20.0 < 23.0
               && d.ribbonVertices() > 2000;
            this.thirdPersonPixels = new UnrealSwordPaintPixels(s, "slam_third_person_pass", 0.7F, cut);
            this.firstPersonPixels = new UnrealSwordPaintPixels(s, "slam_first_person_pass", 0.36F, cut);
            ComboOneTrailRenderer.observePass(this.thirdPersonPixels);
         }
      );
      this.server("stage", p -> {
         ServerLevel level = p.level().getServer().overworld();
         int y = level.getChunk(48, 48).getHeight(Types.MOTION_BLOCKING, 776, 776) + 1;
         this.arena = new Vec3(776.5, y, 776.5);
         p.setGameMode(GameType.CREATIVE);
         p.getAbilities().flying = false;
         p.onUpdateAbilities();
         p.teleportTo(level, this.arena.x, this.arena.y, this.arena.z, Set.of(), 0.0F, 10.0F, true);
      });
      steps.waitFor("arena_loaded", GAME, 0.0F, 15.0F, mc -> this.arena != null && mc.player.position().distanceToSqr(this.arena) < 2.0 && mc.player.onGround());
      steps.command("slow_time", GAME, 0.0F, "tick rate 4");
      this.server("draw_sword", p -> {
         hold(p, "asta_demon_slayer_sword");
         CloverModeService.keyToggle(p);
         this.start = p.level().getGameTime();
      });
      this.at("draw_throw", 45.0);
      steps.waitFor("draw_held", GAME, 0.0F, 30.0F, mc -> mc.level.getGameTime() >= this.start + 60L);
      this.slam("");
      this.at("slam_cut", 20.8);
      this.at("eruption_plus1", 23.0);
      this.at("eruption_plus4", 26.0);
      this.at("eruption_plus10", 32.0);
      this.at("flecks_after_end", 44.0);
      steps.waitFor("slam_over", GAME, 0.0F, 30.0F, mc -> mc.level.getGameTime() >= this.start + 72L);
      steps.action("first_person", GAME, 0.0F, (mc, s) -> {
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         ComboOneTrailRenderer.observePass(this.firstPersonPixels);
      });
      this.slam("_fp");
      this.at("slam_cut_first_person", 20.8);
      this.at("eruption_first_person", 24.0);
      steps.waitFor("slam_fp_over", GAME, 0.0F, 30.0F, mc -> mc.level.getGameTime() >= this.start + 72L);
      steps.waitFor("slam_glow_readbacks", GAME, 0.0F, 5.0F, mc -> this.thirdPersonPixels.ready() && this.firstPersonPixels.ready());
      steps.action(
         "results",
         GAME,
         0.0F,
         (mc, s) -> {
            this.thirdPersonPixels.verify();
            this.firstPersonPixels.verify();
            HageQa.result(
               s,
               "draw throw paints its trail",
               this.any(
                  d -> d.move().equals("asta_demon_slayer_sword")
                     && d.ribbonVertices() > 2000
                     && d.sourceSeconds() * 20.0 > 38.6
                     && d.sourceSeconds() * 20.0 < 49.6
               ),
               this.summary("asta_demon_slayer_sword")
            );
            HageQa.result(
               s,
               "leap slam cut paints its trail",
               this.any(d -> d.move().equals("asta_demon_slayer_leap_slam") && d.ribbonVertices() > 2000),
               this.summary("asta_demon_slayer_leap_slam")
            );
            HageQa.result(
               s,
               "leap slam throws its burst",
               this.any(d -> d.move().equals("asta_demon_slayer_leap_slam") && d.sourceSeconds() * 20.0 >= 22.0 && d.flecks() >= 40),
               this.summary("asta_demon_slayer_leap_slam")
            );
            HageQa.result(
               s,
               "pieces outlive the move",
               this.any(d -> d.move().equals("asta_demon_slayer_leap_slam") && d.sourceSeconds() * 20.0 > 40.0 && d.flecks() > 0),
               this.summary("asta_demon_slayer_leap_slam")
            );
            double error = this.draws.stream().filter(d -> d.ribbonVertices() > 0).mapToDouble(ComboOneTrailRenderer.Draw::attachmentError).max().orElse(-1.0);
            HageQa.result(s, "ribbon head rides the drawn steel", error >= 0.0 && error < 0.02, "max attachment error " + error);
         }
      );
      this.ledgeSlam();
      steps.command("normal_time", GAME, 0.0F, "tick rate 20");
      steps.action("restore", GAME, 0.0F, (mc, s) -> {
         ComboOneTrailRenderer.observe(null);
         ComboOneTrailRenderer.observePass(null);
         if (this.oldCamera != null) {
            mc.options.setCameraType(this.oldCamera);
         }
      });
      this.server("restore_server", p -> {
         for (int i = 0; i < this.ledgeBlocks.length; i++) {
            if (this.ledgeBlocks[i] != null) {
               p.level().setBlockAndUpdate(this.ledge.below(i), this.ledgeBlocks[i]);
            }
         }

         if (this.dummy != null) {
            this.dummy.discard();
         }

         if (CloverModeService.in(p, "asta_demon_slayer_sword")) {
            CloverModeService.keyToggle(p);
         }
      });
      steps.done(GAME, 1.0F);
   }

   private void slam(String suffix) {
      boolean raised = suffix.equals("_ledge");
      this.server(
         "slam_cast" + suffix,
         p -> {
            if (this.dummy != null) {
               this.dummy.discard();
            }

            if (!raised) {
               p.teleportTo(p.level(), this.arena.x, this.arena.y, this.arena.z, Set.of(), 0.0F, 10.0F, true);
            }

            p.setDeltaMovement(Vec3.ZERO);
            this.dummy = (Mob)EntityTypes.HUSK.create(p.level(), EntitySpawnReason.COMMAND);
            this.dummy.setNoAi(true);
            this.dummy.setPersistenceRequired();
            this.dummy.snapTo(this.arena.x - (raised ? 0.61 : 0.0), this.arena.y, this.arena.z + (raised ? 3.53 : 4.4), 180.0F, 0.0F);
            p.level().addFreshEntity(this.dummy);
            CloverGrimoires.Book book = hold(p, "asta_demon_slayer_leap_slam");
            CloverGrimoires.Move move = book.page("asta_demon_slayer_leap_slam");
            if (CloverPages.pick(p, book.moves().indexOf(move)) != CloverMovePickRules.Refusal.NONE
               || !CloverCastService.tryCast(p, p.level(), InteractionHand.MAIN_HAND, book)) {
               throw new IllegalStateException("slam refused");
            }
         }
      );
      this.script.waitFor("slam_seen" + suffix, GAME, 0.0F, 5.0F, mc -> {
         CloverActiveCasts.Cast cast = CloverActiveCasts.get(mc.player.getId());
         if (cast != null && cast.move().id().equals("asta_demon_slayer_leap_slam") && cast.startTick() > this.start) {
            this.start = cast.startTick();
            return true;
         } else {
            return false;
         }
      });
   }

   private void ledgeSlam() {
      this.server("stage_ledge", p -> {
         this.ledge = BlockPos.containing(this.arena).above(5);

         for (int i = this.ledgeBlocks.length - 1; i >= 0; i--) {
            BlockPos block = this.ledge.below(i);
            this.ledgeBlocks[i] = p.level().getBlockState(block);
            p.level().setBlockAndUpdate(block, Blocks.STONE.defaultBlockState());
         }

         p.teleportTo(p.level(), this.arena.x, this.ledge.getY() + 1, this.arena.z, Set.of(), 0.0F, 10.0F, true);
      });
      this.script.waitFor("stand_on_ledge", GAME, 0.0F, 8.0F, mc -> mc.player.onGround() && Math.abs(mc.player.getY() - this.arena.y - 6.0) < 0.05);
      this.script.action("watch_ledge", GAME, 0.0F, (mc, s) -> {
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         this.draws.clear();
      });
      this.slam("_ledge");
      this.script.waitFor("ledge_authored_impact", GAME, 0.0F, 15.0F, mc -> mc.level.getGameTime() >= this.start + 23L);
      this.script
         .action(
            "no_airborne_impact",
            GAME,
            0.0F,
            (mc, s) -> {
               int aura = CloverMoveVfxRenderer.lastQuads("aura.png");
               int cracks = CloverMoveVfxRenderer.lastQuads("ink_ground.png");
               HageQa.result(
                  s,
                  "impact waits above lower ground",
                  mc.player.getY() > this.arena.y + 1.0
                     && aura == 0
                     && cracks == 0
                     && CloverSlamLandings.active().isEmpty()
                     && !this.any(d -> d.move().equals("asta_demon_slayer_leap_slam") && d.ribbonVertices() == 0 && d.flecks() >= 40),
                  "feet " + mc.player.getY() + ", floor " + this.arena.y + ", aura " + aura + ", cracks " + cracks
               );
            }
         );
      this.server(
         "no_damage_in_air",
         p -> HageQa.result(
            this.script, "ground target still healthy before contact", this.dummy.getHealth() == this.dummy.getMaxHealth(), "health " + this.dummy.getHealth()
         )
      );
      this.script
         .waitFor(
            "ledge_lands",
            GAME,
            0.0F,
            18.0F,
            mc -> CloverSlamLandings.active().stream().anyMatch(l -> l.event().cast().startTick() == this.start)
               && CloverMoveVfxRenderer.lastQuads("ink_ground.png") > 0
               && this.any(d -> d.move().equals("asta_demon_slayer_leap_slam") && d.ribbonVertices() == 0 && d.flecks() >= 40)
         );
      this.script
         .action(
            "ledge_ground_contact",
            GAME,
            0.0F,
            (mc, s) -> {
               CloverSlamLandings.Landing l = CloverSlamLandings.active()
                  .stream()
                  .filter(x -> x.event().cast().startTick() == this.start)
                  .findFirst()
                  .orElseThrow();
               HageQa.result(
                  s,
                  "delayed eruption and burst share the landing floor",
                  l.event().tick() > this.start + l.arrival()
                     && Math.abs(l.cast().groundY() - this.arena.y) < 0.02
                     && CloverMoveVfxRenderer.lastQuads("aura.png") > 0,
                  "impact at tick " + (l.event().tick() - this.start) + ", ground " + l.cast().groundY() + ", expected " + this.arena.y
               );
            }
         );
      this.script.capture("ledge_impact", GAME, 0.0F);
      this.server(
         "ledge_damage",
         p -> HageQa.result(
            this.script,
            "slam damages the target at the lower landing",
            this.dummy.getHealth() < this.dummy.getMaxHealth(),
            "health " + this.dummy.getHealth() + "/" + this.dummy.getMaxHealth()
         )
      );
   }

   private void at(String name, double tick) {
      this.script
         .waitFor(
            name + "_tick",
            GAME,
            0.0F,
            20.0F,
            mc -> (double)mc.level.getGameTime() + mc.getDeltaTracker().getGameTimeDeltaPartialTick(false) >= this.start + tick - 0.4
         );
      this.script.capture(name, GAME, 0.0F);
      this.script
         .action(
            name + "_sheets",
            GAME,
            0.0F,
            (mc, s) -> s.log(
               name
                  + " @"
                  + (mc.level.getGameTime() - this.start)
                  + ": aura "
                  + CloverMoveVfxRenderer.lastQuads("aura.png")
                  + ", seam "
                  + CloverMoveVfxRenderer.lastQuads("aura_seam.png")
                  + ", cracks "
                  + CloverMoveVfxRenderer.lastQuads("ink_ground.png")
                  + ", chunks "
                  + CloverMoveVfxRenderer.lastQuads("debris.png")
                  + ", all quads "
                  + CloverMoveVfxRenderer.lastQuads()
                  + ", trail "
                  + (this.draws.isEmpty() ? "none" : this.draws.getLast())
            )
         );
   }

   private boolean any(Predicate<ComboOneTrailRenderer.Draw> test) {
      return this.draws.stream().anyMatch(test);
   }

   private String summary(String move) {
      List<ComboOneTrailRenderer.Draw> mine = this.draws.stream().filter(d -> d.move().equals(move)).toList();
      return move
         + ": "
         + mine.size()
         + " draws, ticks "
         + mine.stream().mapToDouble(d -> d.sourceSeconds() * 20.0).min().orElse(-1.0)
         + "-"
         + mine.stream().mapToDouble(d -> d.sourceSeconds() * 20.0).max().orElse(-1.0)
         + ", max ribbon "
         + mine.stream().mapToInt(ComboOneTrailRenderer.Draw::ribbonVertices).max().orElse(0)
         + ", max pieces "
         + mine.stream().mapToInt(ComboOneTrailRenderer.Draw::flecks).max().orElse(0);
   }

   private static CloverGrimoires.Book hold(ServerPlayer player, String move) {
      CloverGrimoireItem item = CloverItems.GRIMOIRES
         .stream()
         .map(entry -> (CloverGrimoireItem)entry.get())
         .filter(i -> move.equals(i.book().mode()) || i.book().page(move) != null)
         .findFirst()
         .orElseThrow();
      if (!(player.getMainHandItem().getItem() instanceof CloverGrimoireItem held && held == item)) {
         player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item));
      }

      return item.book();
   }

   private void server(String name, Consumer<ServerPlayer> run) {
      this.script.action(name, GAME, 0.0F, (mc, s) -> {
         try {
            HageQa.onServer(mc, p -> {
               run.accept(p);
               return true;
            });
         } catch (Exception var5) {
            s.fail(name + ": " + var5);
         }
      });
   }
}
