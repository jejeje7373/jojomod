package com.blockclover.client.qa.scenario;

import com.blockclover.client.magic.ClientModes;
import com.blockclover.client.magic.vfx.CloverActiveCasts;
import com.blockclover.client.magic.vfx.CloverClashEffects;
import com.blockclover.client.magic.vfx.CloverMoveVfxRenderer;
import com.blockclover.client.magic.vfx.CloverVfxMove;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.combat.Binds;
import com.blockclover.combat.CloverMagnaStatus;
import com.blockclover.combat.CloverNoelleCombat;
import com.blockclover.combat.CloverTaskLock;
import com.blockclover.combat.Combat;
import com.blockclover.combat.CombatTable;
import com.blockclover.combat.FighterKits;
import com.blockclover.combat.HitStun;
import com.blockclover.combat.WardRules;
import com.blockclover.combat.ai.FighterDef;
import com.blockclover.combat.ai.FighterDefs;
import com.blockclover.combat.ai.McBrain;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverComboService;
import com.blockclover.magic.CloverGrimoireItem;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverModeService;
import com.blockclover.magic.CloverMoveSounds;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.CloverUnrealSword;
import com.blockclover.npc.CloverFighter;
import com.blockclover.quest.site.SiteGround;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.arguments.EntityAnchorArgument.Anchor;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.EntityTickEvent.Pre;

final class FinalKnightSpellsQa {
   private static final Class<?> GAME = ClientAudit.AnyScreen.class;
   private static final String KIT = "hage_trial_knight";
   private static final String STEP = "knight_flash_step";
   private static final String MANTLE = "knight_light_mantle";
   private final Consumer<Pre> swing = this::swing;
   private Mob caster;
   private ServerPlayer player;
   private UUID ownerId;
   private Vec3 origin;
   private Vec3 targetStart;
   private long started;
   private long soundBefore;
   private long cutCastStart;
   private float initialHp;
   private float lowestHp;
   private double burstCoreLoss;
   private double pulseDistanceAtHit;
   private long probeCastStart;
   private boolean dodgeProbe;
   private boolean retreatKey;
   private boolean stagedSword;
   private String drawRefusal = "";
   private final Map<BlockPos, BlockState> terrain = new LinkedHashMap<>();
   private int quads;
   private int swingAttempts;
   private int swingAge;
   private boolean cutCase;
   private boolean swung;
   private boolean severed;
   private boolean bound;
   private static final List<FinalKnightSpellsQa.Probe> PROBES = List.of(
      new FinalKnightSpellsQa.Probe("knight_judgment_swords_early", 7.0, 17, 38, true),
      new FinalKnightSpellsQa.Probe("knight_judgment_swords_late", 7.0, 31, 52, true),
      new FinalKnightSpellsQa.Probe("knight_judgment_whip", 3.0, 22, 28, true),
      new FinalKnightSpellsQa.Probe("knight_judgment_whip_reverse", 3.0, 41, 46, true),
      new FinalKnightSpellsQa.Probe("knight_piercing_ray", 10.0, 27, 38, true),
      new FinalKnightSpellsQa.Probe("knight_piercing_ray", 10.0, 27, 38, false, "outside", 2.5),
      new FinalKnightSpellsQa.Probe("knight_radiant_burst", 1.0, 20, 28, true),
      new FinalKnightSpellsQa.Probe("knight_radiant_burst", 2.8, 20, 28, true),
      new FinalKnightSpellsQa.Probe("knight_radiant_burst", 4.0, 20, 28, false),
      new FinalKnightSpellsQa.Probe("knight_flash_step", 11.0, 14, 22, false),
      new FinalKnightSpellsQa.Probe("knight_heaven_splitting_flash", 5.2, 36, 45, true),
      new FinalKnightSpellsQa.Probe("knight_heaven_splitting_flash", 1.0, 22, 34, false, "pulse", 0.0),
      new FinalKnightSpellsQa.Probe("knight_heaven_splitting_flash", 2.8, 20, 27, false, "retreat", 0.0),
      new FinalKnightSpellsQa.Probe("knight_heaven_splitting_flash", 3.0, 22, 34, false, "ledge", 0.0),
      new FinalKnightSpellsQa.Probe("knight_arrows_of_judgment", 7.0, 44, 68, true),
      new FinalKnightSpellsQa.Probe("knight_sentencing_ring", 5.0, 25, 56, true),
      new FinalKnightSpellsQa.Probe("knight_awakening", 3.0, 38, 62, false),
      new FinalKnightSpellsQa.Probe("knight_awakening", 3.0, 38, 62, false, "warded", 0.0),
      new FinalKnightSpellsQa.Probe("knight_awakening", 3.0, 38, 62, false, "wall", 0.0),
      new FinalKnightSpellsQa.Probe("knight_divine_punishment", 10.0, 47, 65, true),
      new FinalKnightSpellsQa.Probe("knight_divine_punishment", 10.0, 51, 68, true, "wave", 10.0),
      new FinalKnightSpellsQa.Probe("knight_divine_punishment", 10.0, 56, 68, false, "outside", 16.0),
      new FinalKnightSpellsQa.Probe("knight_light_mantle", 7.0, 24, 34, false)
   );
   private boolean observing;

   void cleanup(Minecraft mc) {
      if (this.observing) {
         NeoForge.EVENT_BUS.unregister(this.swing);
         this.observing = false;
      }

      if (this.retreatKey) {
         mc.options.keyDown.setDown(false);
      }

      this.retreatKey = false;
      if ((this.caster != null || !this.terrain.isEmpty() || this.stagedSword)
         && this.player != null
         && mc.getSingleplayerServer() == this.player.level().getServer()) {
         this.server(mc, p -> {
            this.restoreTerrain(p);
            if (this.caster != null) {
               this.caster.discard();
            }

            this.caster = null;
            if (this.stagedSword && CloverModeService.demonSlayerDrawn(p)) {
               CloverModeService.keyToggle(p);
            }

            this.stagedSword = false;
            return true;
         });
      }
   }

   void append(ClientAudit.Script s) {
      s.action("light_score_setup_after_verdict", GAME, 0.0F, (mc, audit) -> {
         this.ownerId = mc.player.getUUID();
         mc.setCameraEntity(mc.player);
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         RoadQuestScenario.closeChapterCards(mc);
         this.server(mc, p -> {
            this.player = p;
            ServerLevel flat = p.level().getServer().overworld();
            int lane = 3104;
            int y = flat.getChunk(lane >> 4, lane >> 4).getHeight(Types.MOTION_BLOCKING, lane, lane) + 1;
            this.origin = new Vec3(lane + 0.5, y, lane + 0.5);
            p.teleportTo(flat, this.origin.x, y, this.origin.z + 5.0, Set.of(), 180.0F, 0.0F, true);
            p.setDeltaMovement(Vec3.ZERO);
            audit.log("Post-verdict controlled spell lane in CloverQaFlat at " + this.origin + "; the quest bout ran at the Demon Skull.");
            p.setItemInHand(InteractionHand.MAIN_HAND, CloverPlayerGrimoire.stack(CloverGrimoires.book("yuno")));
            return true;
         });
         NeoForge.EVENT_BUS.addListener(Pre.class, this.swing);
         this.observing = true;
      });

      for (FinalKnightSpellsQa.Probe probe : PROBES) {
         this.probe(s, probe, false);
      }

      s.action("light_score_draw_asta", GAME, 0.0F, (mc, audit) -> this.server(mc, p -> {
         p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
         CloverPlayerGrimoire.bind(p, CloverGrimoires.book("asta"));
         audit.log("light_score_draw_asta before toggle: " + drawRefusal(p));
         CloverModeService.keyToggle(p);
         this.stagedSword = true;
         this.drawRefusal = "";
         return true;
      }));
      s.waitFor(
         "light_score_asta_held",
         GAME,
         0.0F,
         12.0F,
         mc -> mc.player != null
               && CloverUnrealSword.held(mc.player)
               && this.server(
                  mc, p -> CloverUnrealSword.held(p) && HitStun.canAct(p) && !CloverComboService.committed(p) && CloverCastService.casting(p) == null
               )
            || this.server(mc, p -> {
               if (CloverModeService.active(p.getUUID())) {
                  return false;
               } else {
                  String why = drawRefusal(p);
                  if (!why.equals(this.drawRefusal)) {
                     s.log("light_score_draw_asta refused: " + why);
                  }

                  this.drawRefusal = why;
                  if (p.level().getGameTime() % 10L == 0L) {
                     CloverModeService.keyToggle(p);
                  }

                  return false;
               }
            })
      );
      this.probe(s, PROBES.getFirst(), true);
      s.action("light_score_end", GAME, 0.0F, (mc, audit) -> this.cleanup(mc));
   }

   private void probe(ClientAudit.Script s, FinalKnightSpellsQa.Probe probe, boolean cut) {
      String id = probe.move();
      boolean burst = id.equals("knight_radiant_burst");
      boolean rim = burst && probe.hit() && probe.distance() > 2.0;
      String name = id.substring(7)
         + (cut ? "_sword_cut" : (!probe.variant().isEmpty() ? "_" + probe.variant() : (rim ? "_rim" : (burst && !probe.hit() ? "_outside" : ""))));
      s.action(name + "_stage", GAME, 0.0F, (mc, audit) -> this.server(mc, p -> {
         this.player = p;
         this.prepareTerrain(p, probe.variant());
         this.dodgeProbe = false;
         this.cutCase = false;
         Vec3 target = SiteGround.near(p.level(), this.origin.add(probe.offset(), 0.0, probe.distance()), 2);
         if (target == null) {
            throw new IllegalStateException("No ground for " + name);
         } else {
            p.teleportTo(p.level(), target.x, target.y, target.z, Set.of(), 180.0F, 0.0F, true);
            p.setDeltaMovement(Vec3.ZERO);
            p.setHealth(p.getMaxHealth());
            p.setAbsorptionAmount(0.0F);
            p.invulnerableTime = 0;
            p.getFoodData().setFoodLevel(10);
            this.caster = FighterKits.spawn(p.level(), "hage_trial_knight", this.origin, 0.0F, p.getUUID(), "fighter_knight");
            if (this.caster != null && FighterKits.attach(this.caster, "hage_trial_knight", 9, p.getUUID())) {
               ((CloverFighter)this.caster).setBrain(null);
               this.caster.setNoAi(true);
               p.lookAt(Anchor.EYES, this.caster.getEyePosition());
               return true;
            } else {
               throw new IllegalStateException("Could not attach trial knight");
            }
         }
      }));
      s.waitFor(name + "_tracked", GAME, 0.0F, 8.0F, mc -> this.caster != null && mc.level != null && mc.level.getEntity(this.caster.getId()) != null);
      s.action(
         name + "_cast",
         GAME,
         0.0F,
         (mc, audit) -> this.server(
            mc,
            p -> {
               this.cutCase = false;
               this.swung = false;
               this.severed = false;
               this.bound = false;
               this.quads = 0;
               this.swingAge = -1;
               this.swingAttempts = 0;
               this.pulseDistanceAtHit = -1.0;
               this.dodgeProbe = probe.variant().equals("retreat");
               this.initialHp = p.getHealth();
               this.lowestHp = this.initialHp;
               this.targetStart = p.position();
               this.soundBefore = CloverMoveSounds.timedCueCount();
               this.started = p.level().getGameTime();
               if (probe.ward()) {
                  HitStun.ward(p, new WardRules.Ward(p.getUUID(), 1.0, 1, this.started + 80L, 0, ""));
               }

               boolean began;
               if (id.equals("knight_light_mantle")) {
                  began = CloverModeService.setNpcMode(this.caster, id, true);
               } else if (id.equals("knight_flash_step")) {
                  FighterDef source = FighterDefs.get().kit("hage_trial_knight");
                  List<FighterDef.Option> choices = source.options().stream().filter(o -> o.id().equals("flash_step")).toList();
                  FighterDef def = new FighterDef(
                     "hage_trial_knight",
                     source.clips(),
                     source.scale(),
                     source.mode(),
                     source.senses(),
                     source.home(),
                     source.group(),
                     source.speeds(),
                     source.patience(),
                     source.breakout(),
                     source.bands(),
                     choices,
                     List.of(),
                     List.of()
                  );
                  McBrain brain = McBrain.of(this.caster, def, CombatTable.get().kit("hage_trial_knight"), 9, p.getUUID());
                  ((CloverFighter)this.caster).setBrain(brain);
                  this.caster.setNoAi(false);
                  began = FighterKits.engage(this.caster, p);
                  this.started = -1L;
               } else {
                  began = CloverCastService.tryCastNpc(this.caster, id, () -> p.position().add(-probe.offset(), 1.2, 0.0));
               }

               if (this.dodgeProbe && began) {
                  this.probeCastStart = CloverCastService.casting(this.caster).startTick();
               }

               if (cut && began) {
                  CloverCastService.Running cast = CloverCastService.casting(this.caster);
                  if (cast == null || !id.equals(cast.moveId())) {
                     throw new IllegalStateException("Missing server sword volley");
                  }

                  this.cutCastStart = cast.startTick();
                  this.cutCase = true;
               }

               HageQa.result(s, name + "_accepted", began, "actor=" + this.caster.getId() + " target=" + p.getId() + " move=" + id);
               return true;
            }
         )
      );
      s.waitFor(name + "_real_draw", GAME, 0.0F, 20.0F, mc -> {
         if (mc.level != null && this.caster != null) {
            CloverVfxMove move = CloverMoveVfxRenderer.move(id);
            if (move == null) {
               return false;
            } else {
               if (id.equals("knight_light_mantle")) {
                  ClientModes.Mode mode = ClientModes.get(this.caster.getId(), mc.level.getGameTime());
                  if (mode == null || !mode.state().moveId().equals(id)) {
                     return false;
                  }
               } else {
                  CloverActiveCasts.Cast cast = CloverActiveCasts.get(this.caster.getId());
                  if (cast == null || !cast.move().id().equals(id)) {
                     return false;
                  }

                  this.started = cast.startTick();
                  if (this.dodgeProbe && !this.retreatKey && mc.level.getGameTime() - this.started >= 2L) {
                     mc.options.keyDown.setDown(true);
                     this.retreatKey = true;
                  }
               }

               this.quads = move.textures().stream().map(t -> t.sheet().getPath()).distinct().mapToInt(CloverMoveVfxRenderer::lastQuads).sum();
               return this.quads > 0 && mc.level.getGameTime() - this.started >= (cut ? 22 : probe.captureTick());
            }
         } else {
            return false;
         }
      });
      s.capture("light_" + name, GAME, 0.0F);
      s.waitFor(
         name + "_outcome",
         GAME,
         0.0F,
         10.0F,
         mc -> {
            if (mc.level != null && mc.player != null && mc.level.getGameTime() - this.started >= probe.until()) {
               Vec3 clientFeet = mc.player.position();
               if (this.retreatKey) {
                  mc.options.keyDown.setDown(false);
               }

               this.retreatKey = false;
               if (cut) {
                  this.severed = Double.isFinite(CloverClashEffects.stoppedAt(this.caster.getId(), id, this.started, 0));
               }

               return this.server(
                  mc,
                  p -> {
                     long sounds = CloverMoveSounds.timedCueCount() - this.soundBefore;
                     double travelled = this.caster.position().distanceTo(this.origin);
                     double targetTravel = p.position().subtract(this.targetStart).horizontalDistance();
                     double clientTravel = clientFeet.subtract(this.targetStart).horizontalDistance();
                     double lost = this.initialHp - this.lowestHp;
                     boolean correct = cut ? this.swung && this.severed && lost < 0.01 : (probe.hit() ? lost > 0.01 : lost < 0.01);
                     if (burst && probe.hit()) {
                        if (rim) {
                           correct &= Math.abs(lost / this.burstCoreLoss - 0.55) < 0.02;
                        } else {
                           this.burstCoreLoss = lost;
                        }
                     }

                     if (id.equals("knight_flash_step")) {
                        correct &= travelled > 4.0 && this.caster.distanceTo(p) < 5.0F;
                     }

                     if (id.equals("knight_sentencing_ring")) {
                        correct &= this.bound;
                     }

                     if (id.equals("knight_divine_punishment") && probe.hit()) {
                        double authored = probe.variant().equals("wave") ? 7.0 : 20.0;
                        correct &= Math.abs(lost - authored * Combat.moveScale(this.caster)) < 0.03;
                     }

                     if (probe.variant().equals("pulse")) {
                        correct &= p.position().subtract(this.origin).horizontalDistance() >= 5.5
                           && p.position().subtract(this.origin).horizontalDistance() <= 7.5
                           && clientTravel > 4.0;
                     }

                     if (this.dodgeProbe) {
                        correct &= this.pulseDistanceAtHit > 3.71;
                     }

                     boolean obstacle = probe.variant().equals("wall") || probe.variant().equals("ledge");
                     if (obstacle) {
                        correct &= targetTravel < 0.2 && clientTravel < 0.2 && p.getY() >= this.origin.y - 0.1;
                     }

                     if (id.equals("knight_awakening") && !obstacle) {
                        correct &= probe.ward() ? targetTravel < 0.02 && clientTravel < 0.02 && HitStun.warded(p) : targetTravel > 0.5 && clientTravel > 0.5;
                     }

                     HageQa.result(
                        s,
                        name + "_hp_and_render",
                        correct && this.quads > 0 && sounds > 0L,
                        "move="
                           + id
                           + " start="
                           + this.started
                           + " quads="
                           + this.quads
                           + " timed server cues="
                           + sounds
                           + " HP="
                           + this.initialHp
                           + " to "
                           + this.lowestHp
                           + " distance moved="
                           + travelled
                           + " target horizontal movement="
                           + targetTravel
                           + " captured bind="
                           + this.bound
                           + " swing accepted="
                           + this.swung
                           + " severed="
                           + this.severed
                           + " client horizontal movement="
                           + clientTravel
                           + " distance from caster="
                           + p.position().subtract(this.origin).horizontalDistance()
                           + (this.dodgeProbe ? " retreat distance at pulse=" + this.pulseDistanceAtHit : "")
                           + (probe.ward() ? " one-hit ward retained=" + HitStun.warded(p) : "")
                           + (
                              cut
                                 ? " M1 attempts="
                                    + this.swingAttempts
                                    + " last M1 cast tick="
                                    + this.swingAge
                                    + " server held="
                                    + CloverUnrealSword.held(p)
                                    + " can act="
                                    + HitStun.canAct(p)
                                    + " player cast="
                                    + CloverCastService.casting(p)
                                 : ""
                           )
                           + (burst ? " cast distance=" + probe.distance() + " core HP loss=" + this.burstCoreLoss : "")
                     );
                     if (id.equals("knight_light_mantle")) {
                        CloverModeService.dropNpcMode(this.caster, id);
                     }

                     this.restoreTerrain(p);
                     this.caster.discard();
                     this.caster = null;
                     return true;
                  }
               );
            } else {
               return false;
            }
         }
      );
   }

   private void prepareTerrain(ServerPlayer p, String variant) {
      if (variant.equals("ledge") || variant.equals("wall")) {
         boolean ledge = variant.equals("ledge");

         for (int x = -1; x <= 1; x++) {
            for (int z = 4; z <= (ledge ? 6 : 4); z++) {
               for (int y = ledge ? -3 : 0; y <= (ledge ? -1 : 2); y++) {
                  BlockPos pos = BlockPos.containing(this.origin.add(x, y, z));
                  this.terrain.put(pos, p.level().getBlockState(pos));
                  p.level().setBlockAndUpdate(pos, (ledge ? Blocks.AIR : Blocks.STONE).defaultBlockState());
               }
            }
         }
      }
   }

   private void restoreTerrain(ServerPlayer p) {
      this.terrain.forEach((at, state) -> p.level().setBlockAndUpdate(at, state));
      this.terrain.clear();
   }

   private void swing(Pre event) {
      if (event.getEntity() == this.player && this.caster != null) {
         this.lowestHp = Math.min(this.lowestHp, this.player.getHealth());
         this.bound = this.bound | Binds.isBound(this.player);
         if (this.dodgeProbe && this.player.level().getGameTime() - this.probeCastStart == 22L) {
            this.pulseDistanceAtHit = this.player.position().subtract(this.origin).horizontalDistance();
         }

         if (this.cutCase && !this.swung) {
            int age = (int)(this.player.level().getGameTime() - this.cutCastStart);
            if (age >= 16 && age <= 18) {
               this.swingAttempts++;
               this.swingAge = age;
               this.swung = CloverUnrealSword.swing(this.player, this.player.getYRot(), 0);
            }
         }
      }
   }

   private static String drawRefusal(ServerPlayer p) {
      ItemStack stack = CloverPlayerGrimoire.stack(p);
      String book = stack.getItem() instanceof CloverGrimoireItem item ? item.book().id() : "none";
      StringBuilder books = new StringBuilder();

      for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
         if (p.getInventory().getItem(i).getItem() instanceof CloverGrimoireItem itemx) {
            books.append(i).append(':').append(itemx.book().id()).append(' ');
         }
      }

      return "book="
         + book
         + " slot="
         + p.getInventory().getSelectedSlot()
         + " hand="
         + p.getMainHandItem()
         + " owned="
         + CloverPlayerGrimoire.of(p).books()
         + " invBooks=["
         + books.toString().trim()
         + "] taskLock="
         + CloverTaskLock.active(p)
         + " canAct="
         + HitStun.canAct(p)
         + " caged="
         + CloverMagnaStatus.of(p).caged()
         + " cooldown="
         + p.getCooldowns().isOnCooldown(stack)
         + " noelleCannotCast="
         + CloverNoelleCombat.cannotCast(p)
         + " unlocked="
         + CloverPages.unlocked(p, "asta_demon_slayer_sword")
         + " canBegin="
         + CloverModeService.canBeginMode(p, InteractionHand.MAIN_HAND)
         + " drawing="
         + CloverCastService.drawing(p.getUUID(), p.level().getGameTime());
   }

   private <T> T server(Minecraft mc, Function<ServerPlayer, T> fn) {
      return SeasonSparYieldScenario.onOwner(mc, this.ownerId, fn);
   }

   private record Probe(String move, double distance, int captureTick, int until, boolean hit, String variant, double offset) {
      Probe(String move, double distance, int captureTick, int until, boolean hit) {
         this(move, distance, captureTick, until, hit, "", 0.0);
      }

      boolean ward() {
         return this.variant.equals("warded");
      }
   }
}
