package com.blockclover.client.qa.scenario;

import com.blockclover.client.camera.CloverShoulderAim;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.ui.customize.CustomizeScreen;
import com.blockclover.client.ui.raceroll.RaceRollScreen;
import com.blockclover.client.ui.raceroll.RaceRollView;
import com.blockclover.network.RaceRollActionPayload;
import com.blockclover.quest.QuestRules;
import com.blockclover.quest.QuestService;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverRaceRoll;
import com.blockclover.stats.CloverRollCompleteEvent;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.RaceRollProgress;
import com.blockclover.stats.StatRules;
import com.blockclover.worldgen.HageWorld;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.stream.Stream;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerData.Type;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

public final class RaceRollScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final Class<?> ROLL = RaceRollScreen.class;
   private static final String WORLD = System.getProperty("blockclover.clientAuditWorld", "CloverQaFlat");
   private static final String SERVER = System.getenv("CLOVER_QA_SERVER");
   private static final BlockPos BREAK = new BlockPos(16, -60, 18);
   private static final BlockPos PLACE = new BlockPos(18, -60, 17);
   private final AtomicInteger completions = new AtomicInteger();
   private final Consumer<CloverRollCompleteEvent> onComplete = e -> this.completions.incrementAndGet();
   private final List<SoundInstance> heard = new ArrayList<>();
   private final List<Long> tickNanos = new ArrayList<>();
   private final Consumer<PlaySoundEvent> onSound = e -> {
      if (e.getName().startsWith("race_roll_")) {
         this.heard.add(e.getOriginalSound());
         if (e.getName().equals("race_roll_tick") || e.getName().equals("race_roll_edge")) {
            this.tickNanos.add(Util.getNanos());
         }
      }
   };
   private int savedWidth;
   private int savedHeight;
   private int savedScale;
   private CameraType savedCamera;
   private Vec3 from = Vec3.ZERO;
   private float yaw;
   private float serverYawBeforeTurn;
   private float health;

   @Override
   public String description() {
      return SERVER != null
         ? "Race roll on a dedicated server: a fresh player joins " + SERVER + ", rolls and enters"
         : "Race roll: real first join, held, refusals, Devil and Human, relog, dimension change, no answer, deaths, enter";
   }

   @Override
   public long timeoutSeconds() {
      return 600L;
   }

   private static ServerPlayer server(Minecraft mc) {
      return mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
   }

   private static boolean atDoors(Minecraft mc) {
      return server(mc).level().dimension() == HageWorld.LEVEL && server(mc).position().distanceTo(new Vec3(196.5, 107.0, -200.5)) < 4.0;
   }

   private static RaceRollView view(Minecraft mc) {
      return ((RaceRollScreen)mc.gui.screen()).view();
   }

   private static boolean rolling(Minecraft mc) {
      return mc.player != null && mc.gui.screen() instanceof RaceRollScreen && (SERVER != null || mc.getSingleplayerServer() != null && server(mc) != null);
   }

   private static boolean atStage(Minecraft mc, int stage) {
      return CloverRaceRoll.stage(server(mc)) == stage;
   }

   private static boolean held(Minecraft mc) {
      return CloverRaceRoll.held(server(mc))
         && !CloverStats.rollDone(mc.player)
         && server(mc).getAttributeValue(Attributes.MOVEMENT_SPEED) == 0.0
         && mc.player.getAttributeValue(Attributes.MOVEMENT_SPEED) == 0.0
         && mc.player.getAttributeValue(Attributes.JUMP_STRENGTH) == 0.0;
   }

   private static boolean matches(Minecraft mc) {
      RaceRollProgress saved = (RaceRollProgress)server(mc).getData(CloverAttachments.ROLL_STAGE);
      RaceRollView.Result shown = view(mc).result;
      return shown != null && shown.race().equals(saved.race()) && saved.cls().equals(shown.cls() == null ? "" : shown.cls());
   }

   static boolean landed(Minecraft mc) {
      return view(mc).phase.equals("result");
   }

   private void walk(Minecraft mc) {
      this.from = mc.player.position();

      for (int i = 0; i < 10; i++) {
         mc.player.setSpeed((float)mc.player.getAttributeValue(Attributes.MOVEMENT_SPEED));
         mc.player.travel(new Vec3(0.0, 0.0, 1.0));
      }
   }

   private void sounds(ClientAudit.Script script, String name, Class<?> screen, float at, boolean ticks, String... wanted) {
      script.action(
         "sounds_" + name,
         screen,
         at,
         (mc, s) -> {
            List<String> played = this.heard
               .stream()
               .map(x -> x.getIdentifier().getPath().substring("race_roll_".length()))
               .filter(x -> !x.equals("tick") && !x.equals("edge"))
               .toList();
            int[] maths = RaceRollScreen.ticks();
            boolean whole = wanted.length == 2 && !name.equals("noble");
            long gap = Long.MAX_VALUE;

            for (int i = 1; i < this.tickNanos.size(); i++) {
               gap = Math.min(gap, this.tickNanos.get(i) - this.tickNanos.get(i - 1));
            }

            int n = this.tickNanos.size();
            boolean real = this.heard.stream().allMatch(x -> mc.getSoundManager().getSoundEvent(x.getIdentifier()) != null && x.getSource() == SoundSource.UI);
            String line = played
               + ", "
               + n
               + " ticks, "
               + maths[1]
               + " more inside long frames, "
               + maths[0]
               + " due on screen, "
               + maths[2]
               + " in the plan, closest "
               + (gap == Long.MAX_VALUE ? "-" : gap / 1000000L + " ms");
            HageQa.result(
               s,
               "sounds_" + name,
               real
                  && played.equals(List.of(wanted))
                  && (ticks ? n > 3 && n + maths[1] == maths[0] && maths[1] <= 3 && (!whole || maths[0] == maths[2]) : n == 0),
               line
            );
            this.heard.clear();
            this.tickNanos.clear();
         }
      );
   }

   private static void keyboard(Minecraft mc, int key, int action) throws ReflectiveOperationException {
      Method press = KeyboardHandler.class.getDeclaredMethod("keyPress", long.class, int.class, KeyEvent.class);
      press.setAccessible(true);
      press.invoke(mc.keyboardHandler, mc.getWindow().handle(), action, new KeyEvent(key, 0, 0));
   }

   private static void send(int action) {
      ClientPacketDistributor.sendToServer(new RaceRollActionPayload((byte)action), new CustomPacketPayload[0]);
   }

   private static void size(Minecraft mc, int width, int height) {
      GLFW.glfwSetWindowSize(mc.getWindow().handle(), width, height);
   }

   static void force(Minecraft mc, String race, String cls) {
      mc.getSingleplayerServer().execute(() -> {
         CloverRaceRoll.QA_ROLLS.clear();
         CloverRaceRoll.QA_ROLLS.add(find(r -> StatRules.rollRace(CloverStats.table(), r).equals(race)));
         CloverRaceRoll.QA_ROLLS.add(find(r -> StatRules.rollClass(CloverStats.table(), race, r).equals(cls)));
      });
   }

   private static double find(Predicate<Double> lands) {
      double r = 0.0;

      while (r < 1.0 && !lands.test(r)) {
         r += 1.0E-5;
      }

      return r;
   }

   private void unroll(Minecraft mc) {
      ServerPlayer player = server(mc);
      mc.getSingleplayerServer().execute(() -> {
         CloverStats.set(player, CloverStats.stats(player).withRoll("", ""));
         player.setData(CloverAttachments.ROLL_STAGE, new RaceRollProgress(0, "", ""));
         CloverRaceRoll.act(player, -1);
      });
   }

   private static LivingEntity pig(Minecraft mc) {
      return (LivingEntity)mc.level
         .getEntitiesOfClass(LivingEntity.class, mc.player.getBoundingBox().inflate(5.0), e -> e.isAlive() && e.getType().getDescriptionId().endsWith(".pig"))
         .getFirst();
   }

   private void props(ClientAudit.Script script, String name, Class<?> screen, float at) {
      script.command(name + "_clear", screen, at, "kill @e[tag=rollqa]");
      script.command(name + "_slime", screen, at, "execute in minecraft:overworld run setblock 16 -60 18 minecraft:slime_block");
      script.command(name + "_air", screen, at, "execute in minecraft:overworld run setblock 18 -60 17 minecraft:air");
      script.command(name + "_pig", screen, at, "execute in minecraft:overworld run summon minecraft:pig 14.5 -60 17 {NoAI:1b,Tags:[\"rollqa\"]}");
      script.command(name + "_hand", screen, at, "item replace entity CloverQa weapon.mainhand with minecraft:stone");
      script.command(name + "_no_diamond", screen, at, "clear CloverQa minecraft:diamond");
      script.command(
         name + "_diamond",
         screen,
         at,
         "execute in minecraft:overworld run summon minecraft:item 16.5 -59.5 16.5 {Item:{id:\"minecraft:diamond\",count:1},PickupDelay:0s,Tags:[\"rollqa\"]}"
      );
      script.action(name + "_try", screen, at + 1.0F, (mc, s) -> {
         mc.gameMode.startDestroyBlock(BREAK, Direction.NORTH);
         mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(PLACE.below()), Direction.UP, PLACE.below(), false));
      });
      script.action(name + "_attack", screen, at + 1.5F, (mc, s) -> {
         s.log(name + " attacks " + pig(mc));
         mc.gameMode.attack(mc.player, pig(mc));
      });
   }

   private static boolean acted(Minecraft mc, boolean want) {
      Level level = server(mc).level();
      LivingEntity pig = pig(mc);
      return level.getBlockState(BREAK).isAir() == want
         && level.getBlockState(PLACE).isAir() != want
         && pig.getHealth() < pig.getMaxHealth() == want
         && server(mc).getInventory().countItem(Items.DIAMOND) > 0 == want;
   }

   private static String acts(Minecraft mc) {
      Level level = server(mc).level();
      return "broke "
         + level.getBlockState(BREAK).isAir()
         + ", placed "
         + !level.getBlockState(PLACE).isAir()
         + ", target health "
         + pig(mc).getHealth()
         + " of "
         + pig(mc).getMaxHealth()
         + ", diamonds "
         + server(mc).getInventory().countItem(Items.DIAMOND);
   }

   private void worldShot(ClientAudit.Script script, String name, float at, CameraType type) {
      script.action(name + "_chat", ROLL, at, (mc, s) -> {
         s.log(name + " camera " + mc.options.getCameraType() + " -> " + type);
         mc.options.setCameraType(type);
         mc.gui.setScreen(new ChatScreen("", false));
      });
      script.capture(name, ChatScreen.class, 1.5F);
      script.action(name + "_close", ChatScreen.class, 1.6F, (mc, s) -> mc.gui.setScreen(null));
   }

   static void setPlayersAside(ClientAudit.Script script) {
      Path data = Minecraft.getInstance().gameDirectory.toPath().resolve("saves").resolve(WORLD).resolve("players/data");

      try {
         try (Stream<Path> files = Files.isDirectory(data) ? Files.list(data) : Stream.empty()) {
            for (Path file : files.toList()) {
               Files.move(file, script.output().resolve(file.getFileName() + ".aside"), StandardCopyOption.REPLACE_EXISTING);
               script.log("set aside " + file.getFileName());
            }
         }
      } catch (IOException var7) {
         throw new UncheckedIOException(var7);
      }
   }

   @Override
   public void build(ClientAudit.Script script) {
      if (SERVER != null) {
         this.joinServer(script);
      } else {
         setPlayersAside(script);
         confirmCharacter(script);
         script.waitFor("first_join_opens_the_screen", ANY, 0.0F, 120.0F, RaceRollScenario::rolling);
         script.action("listen", ROLL, 0.0F, (mc, s) -> {
            NeoForge.EVENT_BUS.addListener(CloverRollCompleteEvent.class, this.onComplete);
            NeoForge.EVENT_BUS.addListener(PlaySoundEvent.class, this.onSound);
            this.savedWidth = mc.getWindow().getScreenWidth();
            this.savedHeight = mc.getWindow().getScreenHeight();
            this.savedScale = (Integer)mc.options.guiScale().get();
            this.savedCamera = mc.options.getCameraType();
            size(mc, 1920, 1080);
         });
         script.waitFor(
            "placed_in_hage",
            ANY,
            0.0F,
            60.0F,
            mc -> rolling(mc) && mc.level.dimension() == HageWorld.LEVEL && (Boolean)server(mc).getData(CloverAttachments.HAGE_PLACED)
         );
         script.waitFor("held_in_hage", ANY, 0.0F, 10.0F, mc -> rolling(mc) && held(mc) && atStage(mc, 0));
         script.check("intro", ROLL, 1.5F, mc -> view(mc).phase.equals("intro") && this.completions.get() == 0);
         script.action(
            "story_waits",
            ROLL,
            1.5F,
            (mc, s) -> HageQa.result(s, "story_not_started", !HageQa.onServer(mc, p -> QuestService.state(p).started), "the prelude waits for the roll")
         );
         script.action(
            "at_the_tower",
            ROLL,
            1.5F,
            (mc, s) -> {
               float expectedServerYaw = CloverShoulderAim.moveRotation(mc.player)[0];
               boolean ok = atDoors(mc)
                  && Math.abs(Mth.wrapDegrees(mc.player.getYRot() + 90.0F)) < 1.0F
                  && Math.abs(Mth.wrapDegrees(server(mc).getYRot() - expectedServerYaw)) < 1.0F;
               HageQa.result(
                  s,
                  "stands_at_the_tower_doors",
                  ok,
                  server(mc).position()
                     + " clientYaw "
                     + mc.player.getYRot()
                     + " serverYaw "
                     + server(mc).getYRot()
                     + " expectedServerYaw "
                     + expectedServerYaw
               );
            }
         );
         script.command("peaceful", ROLL, 1.5F, "difficulty peaceful");
         script.command("survival", ROLL, 1.5F, "gamemode survival @a");
         script.command("noon", ROLL, 1.5F, "time set noon");
         script.capture("race_roll_intro", ROLL, 4.0F);
         this.worldShot(script, "first_person_rolling", 4.2F, CameraType.FIRST_PERSON);
         script.action("key_down_held", ROLL, 0.5F, (mc, s) -> {
            this.from = server(mc).position();
            keyboard(mc, 87, 1);
         });
         script.action("key_up", ROLL, 1.7F, (mc, s) -> keyboard(mc, 87, 0));
         script.check(
            "w_key_goes_nowhere", ROLL, 1.8F, mc -> server(mc).position().distanceTo(this.from) < 0.05 && mc.player.position().distanceTo(this.from) < 0.05
         );
         script.action("force_devil", ROLL, 2.0F, (mc, s) -> force(mc, "devil", "highest"));
         script.key("roll_race", ROLL, 2.4F, 257);
         script.capture("race_roller_mid_spin", ROLL, 3.5F);
         script.waitFor("race_landed", ROLL, 3.7F, 15.0F, RaceRollScenario::landed);
         script.check("race_saved", ROLL, 1.2F, mc -> atStage(mc, 1) && matches(mc) && held(mc) && view(mc).result.race().equals("devil"));
         this.sounds(script, "devil", ROLL, 1.25F, true, "start", "race_devil");
         script.capture("your_race", ROLL, 1.3F);
         script.action("relog_out", ROLL, 1.5F, (mc, s) -> mc.disconnectFromWorld(Component.empty()));
         script.waitFor("title", ANY, 0.0F, 60.0F, mc -> mc.level == null && mc.getSingleplayerServer() == null);
         script.action("relog_in", ANY, 2.0F, (mc, s) -> mc.createWorldOpenFlows().openWorld(WORLD, () -> {}));
         script.waitFor("relog_reopens", ANY, 0.0F, 120.0F, mc -> rolling(mc) && held(mc));
         script.check("relog_same_stage", ROLL, 1.0F, mc -> atStage(mc, 1) && matches(mc) && landed(mc) && mc.level.dimension() == HageWorld.LEVEL);
         this.sounds(script, "none_on_relog", ROLL, 1.1F, false);
         script.command("to_overworld", ROLL, 1.2F, "execute in minecraft:overworld run tp CloverQa 16.5 -60 16.5 0 0");
         script.waitFor("overworld_reopens", ANY, 1.3F, 30.0F, mc -> rolling(mc) && mc.level.dimension() == Level.OVERWORLD && held(mc));
         script.check("dimension_same_stage", ROLL, 1.5F, mc -> atStage(mc, 1) && matches(mc) && landed(mc));
         script.action("try_walk", ROLL, 2.2F, (mc, s) -> {
            this.serverYawBeforeTurn = server(mc).getYRot();
            this.yaw = mc.player.getYRot() + 40.0F;
            mc.player.setYRot(this.yaw);
            this.health = server(mc).getHealth();
            this.walk(mc);
         });
         script.command("hurt", ROLL, 2.3F, "damage @a 10 minecraft:generic");
         script.check("walk_goes_nowhere", ROLL, 2.4F, mc -> mc.player.position().distanceTo(this.from) < 0.01);
         script.check(
            "look_turns",
            ROLL,
            3.0F,
            mc -> Math.abs(mc.player.getYRot() - this.yaw) < 0.1
               && Math.abs(Mth.wrapDegrees(server(mc).getYRot() - CloverShoulderAim.moveRotation(mc.player)[0])) < 0.5
               && Math.abs(Mth.wrapDegrees(server(mc).getYRot() - this.serverYawBeforeTurn)) > 20.0F
         );
         script.check("not_hurt", ROLL, 3.0F, mc -> server(mc).getHealth() >= this.health);
         script.action("drag", ROLL, 3.1F, (mc, s) -> mc.player.setPos(this.from.add(3.0, 0.0, 0.0)));
         script.check(
            "snapped_back",
            ROLL,
            4.0F,
            mc -> mc.player.position().distanceTo(this.from) < 0.8
               && server(mc).position().distanceTo(this.from) < 0.8
               && Math.abs(mc.player.getYRot() - this.yaw) < 0.1
         );
         script.action("lift", ROLL, 4.1F, (mc, s) -> {
            mc.player.setNoGravity(true);
            mc.player.setPos(this.from.add(0.0, 3.0, 0.0));
         });
         script.check("lift_snapped_back", ROLL, 5.0F, mc -> mc.player.getY() - this.from.y < 0.8 && server(mc).getY() - this.from.y < 0.8);
         script.action("gravity", ROLL, 5.0F, (mc, s) -> mc.player.setNoGravity(false));
         script.action("enter_too_early", ROLL, 5.2F, (mc, s) -> send(2));
         script.action("race_again", ROLL, 5.8F, (mc, s) -> send(0));
         script.check("wrong_order_refused", ROLL, 6.4F, mc -> atStage(mc, 1) && held(mc) && this.completions.get() == 0 && matches(mc));
         this.worldShot(script, "shoulder_view_rolling", 6.5F, CameraType.THIRD_PERSON_BACK);
         this.props(script, "refused", ROLL, 6.5F);
         script.command("mount", ROLL, 7.6F, "ride CloverQa mount @e[tag=rollqa,type=minecraft:pig,limit=1]");
         script.action("refused_log", ROLL, 8.4F, (mc, s) -> s.log("held: " + acts(mc)));
         script.check("refused", ROLL, 8.4F, mc -> acted(mc, false) && !server(mc).isPassenger());
         script.command("freeze", ROLL, 8.6F, "tick freeze");
         script.action("use_up_the_tick", ROLL, 9.0F, (mc, s) -> {
            ServerPlayer player = server(mc);
            mc.getSingleplayerServer().execute(() -> CloverRaceRoll.act(player, -1));
         });
         script.key("press_dropped", ROLL, 9.4F, 257);
         script.check("waits_for_the_answer", ROLL, 10.9F, mc -> view(mc).waiting());
         script.waitFor("no_answer_notice", ROLL, 11.0F, 6.0F, mc -> view(mc).notice != null && landed(mc));
         script.check("nothing_rolled", ROLL, 0.1F, mc -> atStage(mc, 1) && held(mc));
         this.sounds(script, "no_answer", ROLL, 1.1F, true, "start");
         script.capture("no_answer", ROLL, 1.2F);
         script.command("unfreeze", ROLL, 1.3F, "tick unfreeze");
         script.key("escape", ROLL, 1.6F, 256);
         script.check("pause_menu_reachable", PauseScreen.class, 0.5F, mc -> held(mc));
         script.action("close_pause", PauseScreen.class, 0.6F, (mc, s) -> mc.gui.setScreen(null));
         script.check("back_after_pause", ROLL, 0.5F, mc -> landed(mc) && matches(mc));
         script.command("kill", ROLL, 0.6F, "kill @a");
         script.action("respawn", DeathScreen.class, 1.5F, (mc, s) -> mc.player.respawn());
         script.waitFor("back_after_kill", ANY, 1.5F, 60.0F, mc -> rolling(mc) && held(mc));
         script.check("race_kept", ROLL, 0.2F, mc -> atDoors(mc) && atStage(mc, 1) && matches(mc));
         this.sounds(script, "none_on_reopen", ROLL, 0.7F, false);
         script.key("roll_rank", ROLL, 0.8F, 257);
         script.capture("class_roller_mid_spin", ROLL, 1.9F);
         script.action("rank_ring_size_1280", ROLL, 2.0F, (mc, s) -> size(mc, 1280, 720));
         script.capture("rank_ring_1280", ROLL, 2.7F);
         script.action("rank_ring_size_back", ROLL, 2.8F, (mc, s) -> size(mc, 1920, 1080));
         script.waitFor("rank_landed", ROLL, 2.9F, 15.0F, mc -> landed(mc) && view(mc).stepNow() == 3);
         script.check("rank_saved", ROLL, 1.2F, mc -> atStage(mc, 2) && matches(mc) && held(mc) && view(mc).result.cls().equals("highest"));
         this.sounds(script, "devil_king", ROLL, 1.25F, true, "start", "class_highest");
         script.capture("result", ROLL, 1.3F);
         script.command("into_the_void", ROLL, 1.5F, "execute in minecraft:overworld run tp @a 16.5 -140 16.5");
         script.action("respawn_again", DeathScreen.class, 1.5F, (mc, s) -> mc.player.respawn());
         script.waitFor("back_after_void", ANY, 1.5F, 60.0F, mc -> rolling(mc) && held(mc));
         script.check("class_kept", ROLL, 0.2F, mc -> atStage(mc, 2) && matches(mc) && mc.player.getY() > -64.0);
         script.check("not_complete_yet", ROLL, 0.4F, mc -> this.completions.get() == 0);
         script.key("enter", ROLL, 1.5F, 257);
         script.check(
            "done_both_sides",
            GAME,
            1.0F,
            mc -> CloverStats.rollDone(mc.player)
               && CloverStats.rollDone(server(mc))
               && atStage(mc, 3)
               && CloverStats.stats(mc.player).equals(CloverStats.stats(server(mc)))
         );
         script.check("event_once", GAME, 1.0F, mc -> this.completions.get() == 1);
         script.check(
            "stats_applied",
            GAME,
            1.0F,
            mc -> Math.abs(mc.player.getMaxHealth() - CloverStats.derived(mc.player).health()) < 0.001
               && Math.abs(mc.player.getHealth() - mc.player.getMaxHealth()) < 0.001
         );
         script.check(
            "free",
            GAME,
            1.0F,
            mc -> mc.player.getAttributeValue(Attributes.MOVEMENT_SPEED) > 0.0
               && server(mc).getAttributeValue(Attributes.MOVEMENT_SPEED) > 0.0
               && mc.player.getAttributeValue(Attributes.JUMP_STRENGTH) > 0.0
         );
         script.action("enter_again", GAME, 1.5F, (mc, s) -> send(2));
         script.check("still_once", GAME, 2.5F, mc -> this.completions.get() == 1 && !(mc.gui.screen() instanceof RaceRollScreen));
         this.sounds(script, "enter_once", GAME, 2.5F, false, "enter");
         script.action(
            "story_starts",
            GAME,
            2.5F,
            (mc, s) -> HageQa.result(
               s,
               "story_starts_at_the_tower",
               atDoors(mc) && HageQa.onServer(mc, p -> QuestRules.isActive(QuestService.state(p), "prelude/m6")),
               server(mc).position() + ""
            )
         );
         script.capture("in_the_world", GAME, 2.6F);
         script.command("back_to_flat", GAME, 2.8F, "execute in minecraft:overworld run tp CloverQa 16.5 -60 16.5 0 0");
         script.waitFor("in_flat", ANY, 2.9F, 30.0F, mc -> mc.gui.screen() == null && mc.level.dimension() == Level.OVERWORLD);
         this.props(script, "free", GAME, 1.5F);
         script.action("free_log", GAME, 3.6F, (mc, s) -> s.log("free: " + acts(mc)));
         script.check("free_to_act", GAME, 3.6F, mc -> acted(mc, true));
         script.action("health", GAME, 3.7F, (mc, s) -> this.health = server(mc).getHealth());
         script.command("hurt_free", GAME, 3.8F, "damage CloverQa 5 minecraft:generic");
         script.check("hurt", GAME, 4.0F, mc -> server(mc).getHealth() < this.health);
         script.command("clear_pig", GAME, 4.1F, "kill @e[tag=rollqa]");
         script.action("key_down", GAME, 4.2F, (mc, s) -> {
            this.from = mc.player.position();
            keyboard(mc, 87, 1);
         });
         script.action("key_up_free", GAME, 5.4F, (mc, s) -> keyboard(mc, 87, 0));
         script.check("w_key_walks", GAME, 5.6F, mc -> mc.player.position().distanceTo(this.from) > 0.5 && server(mc).position().distanceTo(this.from) > 0.5);
         script.command("mount_pig", GAME, 5.7F, "execute in minecraft:overworld run summon minecraft:pig 14.5 -60 17 {NoAI:1b,Tags:[\"rollqa\"]}");
         script.command("mount_free", GAME, 6.0F, "ride CloverQa mount @e[tag=rollqa,type=minecraft:pig,limit=1]");
         script.check("rides", GAME, 6.6F, mc -> server(mc).isPassenger());
         script.action("unroll", GAME, 6.7F, (mc, s) -> {
            force(mc, "human", "noble");
            this.unroll(mc);
         });
         script.check("off_the_mount", ROLL, 1.0F, mc -> !server(mc).isPassenger() && !mc.player.isPassenger() && held(mc));
         script.action("small", ROLL, 1.1F, (mc, s) -> size(mc, 854, 480));
         script.capture("intro_854", ROLL, 2.5F);
         script.action("scale_4", ROLL, 2.7F, (mc, s) -> {
            size(mc, 1920, 1080);
            mc.options.guiScale().set(4);
         });
         script.capture("intro_gui_scale_4", ROLL, 4.2F);
         script.key("roll_human", ROLL, 4.4F, 257);
         script.capture("race_ring_gui_scale_4", ROLL, 5.2F);
         script.action("race_ring_size_1280", ROLL, 5.3F, (mc, s) -> size(mc, 1280, 720));
         script.capture("race_ring_1280", ROLL, 6.0F);
         script.action("race_ring_size_854", ROLL, 6.1F, (mc, s) -> size(mc, 854, 480));
         script.capture("race_ring_854", ROLL, 6.8F);
         script.action("race_ring_size_back", ROLL, 6.9F, (mc, s) -> size(mc, 1920, 1080));
         script.waitFor("human_landed", ROLL, 7.0F, 15.0F, RaceRollScenario::landed);
         script.capture("human_gui_scale_4", ROLL, 1.5F);
         script.action("small_again", ROLL, 1.7F, (mc, s) -> {
            mc.options.guiScale().set(this.savedScale);
            size(mc, 854, 480);
         });
         script.capture("human_854", ROLL, 3.0F);
         this.sounds(script, "human", ROLL, 3.1F, true, "start", "race_human");
         script.key("roll_class", ROLL, 3.2F, 257);
         script.capture("class_ring_854", ROLL, 3.9F);
         script.key("pause_mid_spin", ROLL, 4.2F, 256);
         script.check(
            "silent_while_away", PauseScreen.class, 0.3F, mc -> this.heard.size() > 3 && this.heard.stream().noneMatch(x -> mc.getSoundManager().isActive(x))
         );
         script.action("close_pause_mid_spin", PauseScreen.class, 0.6F, (mc, s) -> mc.gui.setScreen(null));
         script.waitFor("class_landed", ROLL, 0.1F, 15.0F, mc -> landed(mc) && view(mc).stepNow() == 3);
         this.sounds(script, "noble", ROLL, 0.9F, true, "start", "class_noble");
         script.check("human_noble", ROLL, 1.0F, mc -> matches(mc) && view(mc).result.race().equals("human") && view(mc).result.cls().equals("noble"));
         script.key("enter_human", ROLL, 1.2F, 257);
         script.check("human_done", GAME, 1.0F, mc -> CloverStats.stats(mc.player).race().equals("human") && this.completions.get() == 2);
         script.action("restore", GAME, 1.2F, (mc, s) -> {
            NeoForge.EVENT_BUS.unregister(this.onComplete);
            NeoForge.EVENT_BUS.unregister(this.onSound);
            mc.options.setCameraType(this.savedCamera);
            size(mc, this.savedWidth, this.savedHeight);
         });
         script.command("clear", GAME, 1.3F, "kill @e[tag=rollqa]");
         script.command("creative", GAME, 1.3F, "gamemode creative @a");
         script.command("normal", GAME, 1.3F, "difficulty normal");
         script.done(GAME, 2.0F);
      }
   }

   private static void confirmCharacter(ClientAudit.Script script) {
      script.waitFor("character_screen_first", ANY, 0.0F, 120.0F, CustomizeScenario::open);
      script.action("character_confirmed", CustomizeScreen.class, 1.0F, (mc, s) -> ((CustomizeScreen)mc.gui.screen()).confirm());
   }

   private void joinServer(ClientAudit.Script script) {
      script.action("leave_singleplayer", ANY, 1.0F, (mc, s) -> mc.disconnectFromWorld(Component.empty()));
      script.waitFor("title", ANY, 0.0F, 60.0F, mc -> mc.level == null && mc.getSingleplayerServer() == null);
      script.action(
         "join",
         ANY,
         2.0F,
         (mc, s) -> ConnectScreen.startConnecting(
            new TitleScreen(), mc, ServerAddress.parseString(SERVER), new ServerData("qa", SERVER, Type.OTHER), false, null
         )
      );
      confirmCharacter(script);
      script.waitFor("server_first_join_opens_the_screen", ANY, 0.0F, 120.0F, RaceRollScenario::rolling);
      script.waitFor("in_hage", ANY, 0.0F, 60.0F, mc -> rolling(mc) && mc.level.dimension() == HageWorld.LEVEL);
      script.check(
         "new_player",
         ROLL,
         2.0F,
         mc -> mc.getSingleplayerServer() == null
            && !CloverStats.rollDone(mc.player)
            && view(mc).phase.equals("intro")
            && mc.player.getAttributeValue(Attributes.MOVEMENT_SPEED) == 0.0
      );
      script.capture("server_intro", ROLL, 4.0F);
      script.key("roll_race", ROLL, 4.2F, 257);
      script.waitFor("race_landed", ROLL, 4.8F, 15.0F, RaceRollScenario::landed);
      script.key("roll_class", ROLL, 1.5F, 257);
      script.waitFor("class_landed", ROLL, 2.1F, 15.0F, mc -> landed(mc) && view(mc).stepNow() == 3);
      script.capture("server_result", ROLL, 1.2F);
      script.key("enter", ROLL, 1.5F, 257);
      script.check("done", GAME, 1.5F, mc -> CloverStats.rollDone(mc.player) && mc.player.getAttributeValue(Attributes.MOVEMENT_SPEED) > 0.0);
      script.action("walk", GAME, 1.6F, (mc, s) -> {
         s.log("rolled " + CloverStats.stats(mc.player));
         this.walk(mc);
      });
      script.check("walks", GAME, 2.6F, mc -> mc.player.position().distanceTo(this.from) > 0.5);
      script.capture("server_in_the_world", GAME, 2.8F);
      script.done(GAME, 3.5F);
   }
}
