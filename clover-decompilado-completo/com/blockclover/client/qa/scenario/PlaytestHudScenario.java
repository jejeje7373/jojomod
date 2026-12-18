package com.blockclover.client.qa.scenario;

import com.blockclover.ceremony.CeremonyProgress;
import com.blockclover.ceremony.CloverCeremony;
import com.blockclover.client.ceremony.ClientCeremony;
import com.blockclover.client.farming.ClientFarming;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.client.quest.QuestUiQa;
import com.blockclover.farming.FarmBasket;
import com.blockclover.farming.FarmSites;
import com.blockclover.quest.QuestView;
import com.blockclover.quest.QuestWaypointPayload;
import com.blockclover.registry.CloverAttachments;
import java.util.List;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class PlaytestHudScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final String Q = "blockclover.prelude.";
   private final FarmSites.Row row = FarmSites.row("f_s1", "tato");
   private ResourceKey<Level> dimension;
   private Vec3 home;
   private GameType mode;
   private float yaw;
   private float pitch;
   private CeremonyProgress ceremony;
   @Nullable
   private CeremonyProgress award;
   private FarmBasket basket;
   private CameraType camera;
   private boolean hudHidden;
   private QuestView view;
   private QuestWaypointPayload waypoint;

   @Override
   public String description() {
      return "Playtest HUD: one guide per story state, farm Use prompt and visit steps";
   }

   @Override
   public void build(ClientAudit.Script script) {
      Vec3 work = this.row.work().get(1);
      Vec3 standing = work.add(0.0, 0.08, -2.45);
      script.action("stage", GAME, 0.25F, (mc, s) -> {
         this.camera = mc.options.getCameraType();
         this.hudHidden = mc.gui.hud.isHidden();
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         if (this.hudHidden) {
            mc.gui.hud.toggle();
         }

         this.view = QuestClientModel.view();
         this.waypoint = QuestClientModel.waypoint();
         QuestUiQa.hold(true);
         HageQa.onServer(mc, p -> {
            this.dimension = p.level().dimension();
            this.home = p.position();
            this.mode = p.gameMode();
            this.yaw = p.getYRot();
            this.pitch = p.getXRot();
            this.ceremony = CloverCeremony.progress(p);
            this.award = CloverCeremony.extraAward(p);
            this.basket = (FarmBasket)p.getData(CloverAttachments.FARM_BASKET);
            CloverCeremony.qaRestore(p, new CeremonyProgress(1, false, 0, false));
            p.setData(CloverAttachments.FARM_BASKET, FarmBasket.EMPTY);
            return null;
         });
         HageQa.teleport(mc, standing.x, standing.y, standing.z, 0.0F, 0.0F, GameType.ADVENTURE);
      });
      script.command("noon", GAME, 0.0F, "time set noon");
      script.waitFor("field_loaded", GAME, 0.2F, 85.0F, HageQa.settled(standing.x, standing.z, 2));
      story(script, "no_story", QuestView.EMPTY, QuestWaypointPayload.NONE, 3, false);
      story(
         script,
         "story_offer",
         new QuestView(
            false,
            "prelude/m1",
            "blockclover.prelude.q.m1.title",
            false,
            null,
            List.of(),
            "blockclover.prelude.month.march",
            0,
            1,
            "morning",
            "blockclover.prelude.period.morning",
            null,
            List.of(),
            false,
            List.of()
         ),
         QuestWaypointPayload.NONE,
         0,
         true
      );
      story(script, "story_talk_step", tracked("m1", "s1", "church"), null, 0, true);
      story(script, "story_tower_step", tracked("m6", "s2", "tower"), null, 0, true);
      script.check("quest_guide_leads_to_tower", GAME, 0.1F, mc -> QuestUiQa.guideShown());
      script.action("look_at_row", GAME, 0.3F, (mc, s) -> HageFarmingScenario.face(mc, work.add(0.0, 0.15, 0.0)));
      script.waitFor("prompt_before_visit", GAME, 0.2F, 5.0F, mc -> ClientFarming.prompted().equals("hoe"));
      script.capture("playtest_farm_prompt", GAME, 0.3F);
      script.action("use_row", GAME, 0.5F, (mc, s) -> HageFarmingScenario.use(mc, work.add(0.0, 0.15, 0.0), "work"));
      script.waitFor(
         "hoeing_without_prompt",
         GAME,
         0.2F,
         10.0F,
         mc -> ClientFarming.motion(mc.player.getId()) != null
            && ClientFarming.motion(mc.player.getId()).startTick() >= 0L
            && ClientFarming.prompted().isEmpty()
      );
      script.capture("playtest_farm_chore", GAME, 0.6F);
      script.waitFor("prompt_for_water", GAME, 0.2F, 30.0F, mc -> HageFarmingScenario.waiting(mc, "water") && ClientFarming.prompted().equals("water"));
      script.capture("playtest_farm_next_step", GAME, 0.3F);
      script.action("look_away", GAME, 0.5F, (mc, s) -> mc.player.setXRot(-40.0F));
      script.waitFor("no_prompt_off_the_row", GAME, 0.2F, 5.0F, mc -> ClientFarming.prompted().isEmpty());
      script.action(
         "to_stove", GAME, 0.1F, (mc, s) -> HageQa.teleport(mc, FarmSites.STAND.x, FarmSites.STAND.y, FarmSites.STAND.z, 0.0F, 0.0F, GameType.ADVENTURE)
      );
      script.waitFor("stove_loaded", GAME, 0.2F, 85.0F, HageQa.settled(FarmSites.STAND.x, FarmSites.STAND.z, 2));
      script.action("look_at_stove", GAME, 0.2F, (mc, s) -> HageFarmingScenario.face(mc, Vec3.atCenterOf(FarmSites.STOVE).add(0.0, 0.3, 0.0)));
      script.waitFor("prompt_at_stove", GAME, 0.2F, 5.0F, mc -> ClientFarming.prompted().equals("cook"));
      script.capture("playtest_stove_prompt", GAME, 0.3F);
      script.action("restore", GAME, 0.5F, (mc, s) -> {
         HageQa.onServer(mc, p -> {
            CloverCeremony.qaRestore(p, this.ceremony, this.award);
            p.setData(CloverAttachments.FARM_BASKET, this.basket);
            p.setGameMode(this.mode);
            return p.teleportTo(p.level().getServer().getLevel(this.dimension), this.home.x, this.home.y, this.home.z, Set.of(), this.yaw, this.pitch, true);
         });
         QuestUiQa.view(this.view);
         QuestUiQa.waypoint(this.waypoint);
         QuestUiQa.hold(false);
         mc.options.setCameraType(this.camera);
         if (mc.gui.hud.isHidden() != this.hudHidden) {
            mc.gui.hud.toggle();
         }
      });
      script.done(GAME, 1.2F);
   }

   private static void story(
      ClientAudit.Script script, String name, QuestView view, @Nullable QuestWaypointPayload waypoint, int ceremonyGuide, boolean tracker
   ) {
      script.action(
         name,
         GAME,
         0.3F,
         (mc, s) -> {
            QuestUiQa.view(view);
            QuestUiQa.waypoint(
               waypoint != null
                  ? waypoint
                  : new QuestWaypointPayload(
                     true, false, mc.level.dimension().identifier().toString(), view.tracker().place(), "", 222.0, Double.NaN, -200.0, 6.0F
                  )
            );
         }
      );
      script.waitFor(
         name + "_guides",
         GAME,
         0.3F,
         5.0F,
         mc -> ClientCeremony.state() != null
            && !ClientCeremony.state().received()
            && ClientCeremony.guideShown() == ceremonyGuide
            && QuestUiQa.trackerShown() == tracker
      );
      script.capture("playtest_guides_" + name, GAME, 0.3F);
   }

   private static QuestView tracked(String quest, String step, String place) {
      QuestView.TrackerView tracker = new QuestView.TrackerView(
         "prelude/" + quest,
         "blockclover.prelude.q." + quest + ".title",
         "main",
         step,
         "blockclover.prelude.q." + quest + "." + step,
         0,
         0,
         "blockclover.prelude.place." + place,
         null,
         0,
         null,
         false,
         0,
         false,
         null,
         null,
         null
      );
      return new QuestView(
         true,
         null,
         null,
         false,
         tracker,
         List.of(),
         "blockclover.prelude.month.march",
         0,
         1,
         "morning",
         "blockclover.prelude.period.morning",
         null,
         List.of(),
         false,
         List.of()
      );
   }
}
