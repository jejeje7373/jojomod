package com.blockclover.client.qa.scenario;

import com.blockclover.ceremony.CeremonyProgress;
import com.blockclover.ceremony.CloverCeremony;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.ClientMimosaEffects;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverMimosaKit;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.CloverMimosaEventPayload;
import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.site.DrillProp;
import com.blockclover.quest.site.Drills;
import com.blockclover.quest.site.SiteGround;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

public final class MimosaFlowerfieldYardScenario implements ClientQaScenario {
   private static final String FIELD = "mimosa_flowerbud_shot";
   private static final String QUEST = "prelude/m4";
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private long start;
   private int propId;
   private final boolean directFace;

   public MimosaFlowerfieldYardScenario() {
      this(false);
   }

   public MimosaFlowerfieldYardScenario(boolean directFace) {
      this.directFace = directFace;
   }

   @Override
   public String description() {
      return this.directFace ? "Flowerfield shoulder aim and the foreground training post" : "Flowerfield on the Hage fixed and swinging practice targets";
   }

   @Override
   public long timeoutSeconds() {
      return 420L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.action(
         "enter_first_spell_lesson",
         GAME,
         0.2F,
         (mc, audit) -> HageQa.onServer(
            mc,
            p -> {
               HageQa.pastChurch(p, 3);
               CloverCeremony.qaRestore(p, new CeremonyProgress(2, true, 3, true, false, "mimosa"));
               CloverStats.setLevel(p, 3);
               CloverPlayerGrimoire.bind(p, CloverGrimoires.book("mimosa"));
               p.setGameMode(GameType.SURVIVAL);
               Vec3 sill = SiteGround.anchor("yard", "cast_stand");
               p.teleportTo(HageQa.hage(p), sill.x, sill.y, sill.z, Set.of(), -90.0F, 0.0F, true);
               CloverMana.fill(p);
               QuestQa.start(p, "prelude/m4");

               for (String prior : List.of("s1", "s2", "s2b")) {
                  if (!prior.equals(QuestService.currentStep(p, "prelude/m4").id)) {
                     throw new IllegalStateException("Expected " + prior);
                  }

                  QuestQa.step(p, "prelude/m4");
               }

               HageQa.result(
                  audit,
                  "start_before_first_face",
                  "cast_targets".equals(QuestService.currentStep(p, "prelude/m4").drill),
                  QuestService.currentStep(p, "prelude/m4").id
               );
               return null;
            }
         )
      );
      HageQa.putAwayReveal(s, "first_spell_lesson");
      s.waitFor("acknowledge_quest_history", ClientAudit.AnyScreen.class, 0.3F, 15.0F, mc -> {
         if (mc.gui.screen() instanceof QuestMonthScreen month) {
            month.onClose();
         }

         return mc.gui.screen() == null;
      });
      HageQa.drawBook(s, "draw_plant_book", "mimosa");
      s.waitFor("mounted_targets_exist", GAME, 0.0F, 40.0F, mc -> {
         for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof DrillProp prop && prop.kind() == DrillProp.Kind.TARGET && prop.spot() == 4) {
               return true;
            }
         }

         return false;
      });
      if (this.directFace) {
         new MimosaFlowerfieldDirectFace().build(s);
         s.done(GAME, 0.2F);
      } else {
         for (int i : List.of(4, 2, 0, 1, 3)) {
            this.cast(s, DrillProp.Kind.TARGET, i);
         }

         s.action(
            "five_distinct_faces_advance_the_drill",
            GAME,
            0.0F,
            (mc, a) -> HageQa.onServer(
               mc,
               p -> {
                  HageQa.result(
                     a,
                     "reached_swinging_target_bank",
                     "moving_target".equals(QuestService.currentStep(p, "prelude/m4").drill),
                     QuestService.currentStep(p, "prelude/m4").id
                  );
                  return null;
               }
            )
         );

         for (int i = 0; i < 3; i++) {
            this.cast(s, DrillProp.Kind.SWING, i);
         }

         s.action("three_swinging_faces_advance_the_drill", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
            QuestData.Step step = QuestService.currentStep(p, "prelude/m4");
            HageQa.result(a, "completed_both_target_banks", step == null || !"moving_target".equals(step.drill), step == null ? "complete" : step.id);
            return null;
         }));
         new MimosaFlowerfieldAimCases().build(s);
         s.done(GAME, 0.2F);
      }
   }

   private void cast(ClientAudit.Script s, DrillProp.Kind kind, int spot) {
      String name = kind.name().toLowerCase(Locale.ROOT) + "_" + spot;
      s.waitFor(name + "_previous_cast_finished", GAME, 0.0F, 12.0F, mc -> this.start == 0L || mc.level.getGameTime() - this.start >= 76L);
      s.action(name + "_stand_in_range", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         DrillProp prop = Drills.props(p, kind).stream().filter(e -> e.spot() == spot).findFirst().orElseThrow();
         this.propId = prop.getId();
         Vec3 face = prop.hittableFace(p.level().getGameTime());
         Vec3 sill = SiteGround.anchor("yard", kind == DrillProp.Kind.TARGET ? "cast_stand" : "swing_stand");
         boolean rightWall = kind == DrillProp.Kind.TARGET && spot == 4;
         p.teleportTo(p.level(), face.x - (rightWall ? 4.4 : 5.5), sill.y, face.z - (rightWall ? 1.8 : 0.0), Set.of(), -90.0F, 0.0F, true);
         a.log(name + " aiming from " + p.position() + " at " + this.propId + " face " + face);
         return null;
      }));
      int[] steady = new int[]{0};
      s.waitFor(name + "_crosshair", GAME, 0.25F, 18.0F, mc -> {
         if (mc.level.getEntity(this.propId) instanceof DrillProp prop && !(CloverMimosaKit.cooldownLeft(mc.player, "mimosa_flowerbud_shot", 0.0F) > 0.0F)) {
            boolean settled = ShoulderAimScenario.aimAt(mc, prop.hittableFace(mc.level.getGameTime()), steady);
            return kind == DrillProp.Kind.SWING || settled;
         } else {
            return false;
         }
      });
      s.action(name + "_first_battle_key", GAME, 0.0F, (mc, a) -> HageQa.castPage(mc, 0));
      s.waitFor(name + "_accepted", GAME, 0.0F, 5.0F, mc -> {
         CastStartPayload cast = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
         if (cast != null && "mimosa_flowerbud_shot".equals(cast.moveId()) && cast.startTick() > this.start) {
            this.start = cast.startTick();
            return true;
         } else {
            return false;
         }
      });
      s.waitFor(
         name + "_moving_field_contacts_face",
         GAME,
         0.0F,
         10.0F,
         mc -> {
            Optional<CloverMimosaEventPayload> impact = ClientMimosaEffects.events(mc.player.getId(), this.start, "mimosa_flowerbud_shot")
               .all("field_hit")
               .stream()
               .filter(e -> e.targetId() == this.propId)
               .findFirst();
            if (impact.isEmpty()) {
               return false;
            } else {
               s.log(name + " actual contact at age " + (impact.get().tick() - this.start) + " on " + impact.get().pos());
               return true;
            }
         }
      );
      s.action(name + "_contact_trace", GAME, 0.0F, (mc, a) -> {
         ClientMimosaEffects.Events history = ClientMimosaEffects.events(mc.player.getId(), this.start, "mimosa_flowerbud_shot");
         a.log("field at " + name + ": release=" + history.last("field_open") + " contacts=" + history.all("field_hit") + " end=" + history.ended());
      });
      if (spot == 2 || kind == DrillProp.Kind.SWING) {
         s.capture(name + "_contact", GAME, 0.0F);
      }
   }
}
