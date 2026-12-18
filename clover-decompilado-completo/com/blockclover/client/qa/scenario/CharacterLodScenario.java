package com.blockclover.client.qa.scenario;

import com.blockclover.appearance.AppearanceCatalog;
import com.blockclover.appearance.CharacterLodRules;
import com.blockclover.appearance.CloverAppearance;
import com.blockclover.appearance.CloverAppearanceRules;
import com.blockclover.appearance.CloverAppearances;
import com.blockclover.client.appearance.ClientAppearances;
import com.blockclover.client.character.CharacterRenderMode;
import com.blockclover.client.character.CharacterRenderPath;
import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.decoration.Mannequin;
import org.jspecify.annotations.Nullable;

public final class CharacterLodScenario implements ClientQaScenario {
   private static final String FIGURE_TAG = "clover_qa_lod";
   private static final double DROP = 0.7200000000000001;
   private static final double SETTLE = 1.4;
   private CharacterRenderMode savedMode = CharacterRenderMode.DEFAULT;
   private int expectedTier = -1;
   private long changesBefore;

   @Override
   public String description() {
      return "Character LOD: a mannequin at 3, 6, 15, 25 blocks and both sides of each switch; selected and drawn tiers, no flicker";
   }

   @Override
   public long timeoutSeconds() {
      return 150L;
   }

   private static CloverAppearance asta() {
      return CloverAppearanceRules.defaults()
         .with("skinTone", "light")
         .with("hairStyle", "spiky")
         .with("hairColor", "ash")
         .with("eyeShape", "round")
         .with("eyeColor", "jade")
         .with("outfit", "asta_black_bulls");
   }

   @Override
   public void build(ClientAudit.Script script) {
      Class<?> game = ClientAudit.InGame.class;
      script.command("noon", game, 1.0F, "time set noon");
      script.command("clear_weather", game, 1.0F, "weather clear");
      script.command("clear_hand", game, 1.0F, "clear @a");
      script.command("face_south", game, 1.1F, "execute as @p at @s run tp @s ~ ~ ~ 0 0");
      script.action("lod_mode", game, 1.2F, (mc, s) -> {
         this.savedMode = CharacterRenderMode.get();
         CharacterRenderMode.set(CharacterRenderMode.LOD);
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         if (!mc.gui.hud.isHidden()) {
            mc.gui.hud.toggle();
         }
      });
      script.command(
         "figure",
         game,
         1.5F,
         "execute as @p at @s run summon minecraft:mannequin ~ ~ ~3 {immovable:1b,hide_description:1b,Invulnerable:1b,Silent:1b,Rotation:[180f,0f],Tags:[\"clover_qa_lod\"]}"
      );
      script.action("figure_look", game, 2.0F, (mc, s) -> giveFigureLook(mc, s));
      script.check("figure_look_synced", game, 3.0F, mc -> {
         Mannequin figure = figure(mc);
         return figure != null && asta().equals(ClientAppearances.effective(figure.getUUID()));
      });
      script.action(
         "log_switches",
         game,
         3.0F,
         (mc, s) -> s.log(
            String.format(
               Locale.ROOT,
               "window %dx%d, FOV %.1f, switches %s, scale %.3f",
               mc.getWindow().getWidth(),
               mc.getWindow().getHeight(),
               mc.gameRenderer.mainCamera().getFov(),
               Arrays.toString(CharacterRenderer.switchDistances()),
               CharacterLodRules.scale(mc.getWindow().getHeight(), mc.gameRenderer.mainCamera().getFov())
            )
         )
      );
      float t = 3.2F;

      for (double distance : new double[]{3.0, 6.0, 15.0, 25.0}) {
         t = this.spot(script, game, t, "d" + (int)distance, mc -> distance, true);
      }

      script.check(
         "far_tier_128_packed",
         game,
         t,
         mc -> {
            Mannequin figure = figure(mc);
            return figure != null
               && CharacterRenderer.drawnTier(figure.getId()) == 2
               && (!CharacterRenderPath.get().packed || Boolean.TRUE.equals(CharacterRenderer.isPacked(asta(), 2)));
         }
      );
      script.action(
         "log_far_tier",
         game,
         t,
         (mc, s) -> s.log(
            "far tier: variant "
               + AppearanceCatalog.get().variants().get(2)
               + ", path "
               + CharacterRenderPath.get().id()
               + ", packed "
               + CharacterRenderer.isPacked(asta(), 2)
         )
      );
      t += 0.1F;

      for (int index = 0; index < 2; index++) {
         int i = index;
         String name = "switch" + (i + 1);
         t = this.spot(script, game, t, name + "_in_below", mc -> switchAt(i) - 0.75, true);
         t = this.spot(script, game, t, name + "_band_out", mc -> switchAt(i) + 0.25, false);
         t = this.hold(script, game, t, name + "_band_out_hold");
         t = this.spot(script, game, t, name + "_outside", mc -> switchAt(i) + 0.75, true);
         t = this.spot(script, game, t, name + "_band_in", mc -> switchAt(i) - 0.25, false);
         t = this.hold(script, game, t, name + "_band_in_hold");
         t = this.spot(script, game, t, name + "_inside", mc -> switchAt(i) - 0.75, false);
      }

      script.check("nothing_failed_open", game, t, mc -> CharacterRenderer.stats().failures() == 0);
      script.action("log_end", game, t + 0.1F, (mc, s) -> s.log("end: " + CharacterRenderer.stats() + ", tier changes " + CharacterRenderer.tierChanges()));
      script.action("restore", game, t + 0.2F, (mc, s) -> {
         CharacterRenderMode.set(this.savedMode);
         if (mc.gui.hud.isHidden()) {
            mc.gui.hud.toggle();
         }
      });
      script.command("remove_figure", game, t + 0.3F, "kill @e[tag=clover_qa_lod]");
      script.done(game, t + 1.0F);
   }

   private static double switchAt(int index) {
      double[] switches = CharacterRenderer.switchDistances();
      return switches.length > index ? switches[index] : Double.NaN;
   }

   private float spot(ClientAudit.Script script, Class<?> game, float at, String name, CharacterLodScenario.Distance distance, boolean capture) {
      script.action("move_" + name, game, at, (mc, s) -> {
         double target = distance.of(mc);
         double ahead = Math.sqrt(Math.max(0.0, target * target - 0.5184000000000001));
         ClientAudit.Script.runCommand(mc, String.format(Locale.ROOT, "execute as @p at @s run tp @e[tag=%s] ~ ~ ~%.3f 180 0", "clover_qa_lod", ahead));
         this.expectedTier = CharacterLodRules.select(this.expectedTier, target, CharacterRenderer.switchDistances(), 0.5);
         s.log(String.format(Locale.ROOT, "%s: %.2f blocks, expected tier %d", name, target, this.expectedTier));
      });
      float checkAt = at + 1.4F;
      script.check(
         "tier_" + name,
         game,
         checkAt,
         mc -> {
            Mannequin figure = figure(mc);
            return figure != null
               && CharacterRenderer.selectedTier(figure.getId()) == this.expectedTier
               && CharacterRenderer.drawnTier(figure.getId()) == this.expectedTier;
         }
      );
      script.action(
         "log_" + name,
         game,
         checkAt + 0.05F,
         (mc, s) -> {
            Mannequin figure = figure(mc);
            s.log(
               name
                  + ": selected "
                  + (figure == null ? "?" : CharacterRenderer.selectedTier(figure.getId()))
                  + ", drawn "
                  + (figure == null ? "?" : CharacterRenderer.drawnTier(figure.getId()))
            );
         }
      );
      if (capture) {
         script.capture("lod_" + name, game, checkAt + 0.1F);
      }

      return checkAt + 0.3F;
   }

   private float hold(ClientAudit.Script script, Class<?> game, float at, String name) {
      script.action("start_" + name, game, at, (mc, s) -> this.changesBefore = CharacterRenderer.tierChanges());
      script.check(name + "_no_flicker", game, at + 1.5F, mc -> CharacterRenderer.tierChanges() == this.changesBefore);
      return at + 1.6F;
   }

   @Nullable
   private static Mannequin figure(Minecraft mc) {
      if (mc.level != null && mc.player != null) {
         List<Mannequin> figures = mc.level.getEntitiesOfClass(Mannequin.class, mc.player.getBoundingBox().inflate(64.0));
         return figures.isEmpty() ? null : figures.get(0);
      } else {
         return null;
      }
   }

   private static void giveFigureLook(Minecraft mc, ClientAudit.Script s) {
      IntegratedServer server = mc.getSingleplayerServer();
      if (server == null) {
         s.fail("no integrated server");
      } else {
         UUID player = mc.player.getUUID();
         server.execute(
            () -> {
               ServerPlayer owner = server.getPlayerList().getPlayer(player);
               if (owner == null) {
                  s.fail("figure_look: no server player");
               } else {
                  List<Mannequin> figures = owner.level()
                     .getEntitiesOfClass(Mannequin.class, owner.getBoundingBox().inflate(16.0), figure -> figure.entityTags().contains("clover_qa_lod"));
                  if (figures.size() != 1) {
                     s.fail("figure_look: expected one figure, found " + figures.size());
                  } else {
                     CloverAppearances.setLook((Avatar)figures.get(0), asta());
                  }
               }
            }
         );
      }
   }

   private interface Distance {
      double of(Minecraft var1);
   }
}
