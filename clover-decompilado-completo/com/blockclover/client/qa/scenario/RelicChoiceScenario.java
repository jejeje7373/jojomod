package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.relic.RelicChoiceRules;
import com.blockclover.client.relic.RelicClientState;
import com.blockclover.client.relic.TomeLecterns;
import com.blockclover.client.ui.relic.RelicChoiceScreens;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.relic.RelicRun;
import com.blockclover.relic.RelicRunData;
import com.blockclover.relic.RelicRuns;
import com.blockclover.relic.RelicService;
import com.blockclover.relic.RelicState;
import com.blockclover.relic.RelicSwitch;
import com.blockclover.relic.net.RelicPartyPayload;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

public final class RelicChoiceScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final String VAULT = "vault_three_vows";
   private static final String KILN = "hideout_cinder_kiln";
   private static final String TOME = "tome_reversal";
   private static final String ASH = "scroll_ember_ash_storm";
   private static final List<String> TOMES = List.of("tome_reversal", "tome_confinement", "tome_binding");
   private static final List<BlockPos> LECTERNS = List.of(new BlockPos(-26, 78, -376), new BlockPos(-20, 78, -375), new BlockPos(-14, 78, -376));
   private static final BlockPos KILN_CACHE = new BlockPos(168, 84, 329);
   private static final BlockPos ROTUNDA_FLOOR = new BlockPos(-20, 75, -371);
   private static final double[] AWAY = new double[]{-20.5, 111.0, -252.0};
   private static final double[] AT_DOOR = new double[]{-20.5, 99.0, -269.5};
   private int width;
   private int height;
   private double standY = 77.0;
   private double walkStartX;
   private final int[] aimStreak = new int[]{0};

   @Override
   public String description() {
      return "Relic choice via openers: sculpted lectern prop right-click over air + free walking + glide to centre after server take, hideout cache scroll choice, vault entrance locked, refused (OTHER_RUN), open, party rows, and real ENTER";
   }

   @Override
   public long timeoutSeconds() {
      return 240L;
   }

   private static boolean choiceOpened() {
      RelicChoiceRules.Choice c = RelicChoiceScreens.qaChoice();
      return c != null && c.opened();
   }

   private static void offer(Minecraft mc, String pickId, String place, List<String> ids) throws Exception {
      HageQa.onServer(mc, p -> {
         RelicService.set(p, RelicService.get(p).addPick(new RelicState.PendingPick(pickId, place, ids)));
         return null;
      });
   }

   private static void moveTo(Minecraft mc, double[] at) throws Exception {
      moveTo(mc, at, 180.0F, 0.0F, GameType.CREATIVE, true);
   }

   private static void moveTo(Minecraft mc, double[] at, float yaw, float pitch, GameType mode, boolean flying) throws Exception {
      HageQa.teleport(mc, at[0], at[1], at[2], yaw, pitch, mode);
      HageQa.onServer(mc, p -> {
         p.getAbilities().flying = flying;
         p.onUpdateAbilities();
         return null;
      });
   }

   private static void look(Minecraft mc, float yaw, float pitch) {
      if (mc.player != null) {
         mc.player.setYRot(yaw);
         mc.player.yRotO = yaw;
         mc.player.setYHeadRot(yaw);
         mc.player.setXRot(pitch);
         mc.player.xRotO = pitch;
      }
   }

   private static void aimAtCenterLectern(Minecraft mc) {
      if (mc.player != null) {
         Vec3 anchor = TomeLecterns.anchor("tome_confinement");
         if (anchor == null) {
            look(mc, 180.0F, -10.0F);
         } else {
            Vec3 d = anchor.subtract(mc.player.getEyePosition(1.0F));
            float yaw = (float)Math.toDegrees(Math.atan2(-d.x, d.z));
            float pitch = (float)Math.toDegrees(-Math.atan2(d.y, Math.hypot(d.x, d.z)));
            look(mc, yaw, pitch);
         }
      }
   }

   private static void useBlock(Minecraft mc, BlockPos pos) {
      NeoForge.EVENT_BUS
         .post(new RightClickBlock(mc.player, InteractionHand.MAIN_HAND, pos, new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false)));
   }

   private static void pressUse(Minecraft mc) {
      KeyMapping.click(mc.options.keyUse.getKey());
   }

   private static void close(ClientAudit.Script s, String name) {
      s.action(name, ANY, 0.1F, (mc, audit) -> mc.gui.setScreen(null));
      s.waitFor(name + "_done", ANY, 0.0F, 5.0F, mc -> mc.gui.screen() == null);
   }

   private static void size(ClientAudit.Script s, String name, int w, int h) {
      s.action(name + "_viewport", ANY, 0.0F, (mc, audit) -> GLFW.glfwSetWindowSize(mc.getWindow().handle(), w, h));
      s.waitFor(name + "_viewport_ready", ANY, 0.0F, 8.0F, mc -> mc.getWindow().getWidth() == w && mc.getWindow().getHeight() == h);
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("in_world", ANY, 0.0F, 60.0F, mc -> mc.player != null && mc.gui.screen() == null && mc.player.tickCount >= 20);
      s.check("switch_on", GAME, 0.0F, mc -> RelicSwitch.onHere());
      s.action("fresh_player", GAME, 0.0F, (mc, audit) -> {
         this.width = mc.getWindow().getScreenWidth();
         this.height = mc.getWindow().getScreenHeight();
         HageQa.onServer(mc, p -> {
            p.getInventory().clearContent();
            CloverPlayerGrimoire.bind(p, CloverGrimoires.book("magna"));
            RelicService.set(p, RelicState.EMPTY);
            RelicRunData.of(p.level().getServer()).set(RelicRuns.EMPTY);
            return null;
         });
         moveTo(mc, new double[]{-19.5, 78.0, -371.5}, 180.0F, -10.0F, GameType.CREATIVE, true);
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), 2560, 1369);
      });
      s.waitFor("in_rotunda", GAME, 1.0F, 20.0F, mc -> mc.player.distanceToSqr(-19.5, 78.0, -371.5) < 9.0);
      s.waitFor("rotunda_loaded", GAME, 0.0F, 30.0F, mc -> {
         try {
            return HageQa.onServer(mc, p -> {
               ServerLevel lvl = HageQa.hage(p);
               return !lvl.getBlockState(ROTUNDA_FLOOR).getCollisionShape(lvl, ROTUNDA_FLOOR).isEmpty();
            });
         } catch (Exception var2) {
            return false;
         }
      });
      s.action(
         "window",
         GAME,
         0.3F,
         (mc, audit) -> HageQa.result(audit, "window", true, mc.getWindow().getWidth() + "x" + mc.getWindow().getHeight() + " (2560x1369 asked)")
      );
      s.action("lectern_blocks_air", GAME, 0.0F, (mc, audit) -> {
         String diag = HageQa.onServer(mc, p -> {
            ServerLevel lvl = HageQa.hage(p);
            int topY = 75;

            for (int y = 79; y >= 74; y--) {
               BlockPos floorPos = new BlockPos(-20, y, -372);
               if (!lvl.getBlockState(floorPos).getCollisionShape(lvl, floorPos).isEmpty()) {
                  topY = y;
                  break;
               }
            }

            this.standY = topY + 1.0;
            StringBuilder sb = new StringBuilder("standY=").append(this.standY).append(" ");

            for (BlockPos lp : LECTERNS) {
               boolean wasAir = lvl.getBlockState(lp).isAir();
               if (!wasAir) {
                  lvl.setBlockAndUpdate(lp, Blocks.AIR.defaultBlockState());
               }

               sb.append(lp.toShortString()).append(":wasAir=").append(wasAir).append("; ");
            }

            boolean allAir = LECTERNS.stream().allMatch(lp -> lvl.getBlockState(lp).isAir() && lvl.getBlockState(lp).getCollisionShape(lvl, lp).isEmpty());
            boolean freeAtMid = lvl.noCollision(p, new AABB(-19.8, 78.0, -375.3, -19.2, 79.8, -374.7));
            return (allAir && freeAtMid ? "OK " : "FAIL ") + "freeAtMid=" + freeAtMid + " " + sb;
         });
         HageQa.result(audit, "lectern_blocks_air", diag.startsWith("OK "), diag);
      });
      s.action("walk_around_lecterns_start", GAME, 0.1F, (mc, audit) -> {
         moveTo(mc, new double[]{-19.5, this.standY, -371.5}, 180.0F, 0.0F, GameType.SURVIVAL, false);
         look(mc, 180.0F, 0.0F);
         this.walkStartX = -19.5;
         mc.options.keyRight.setDown(true);
      });
      s.waitFor("walk_around_lecterns", GAME, 0.5F, 4.0F, mc -> Math.abs(mc.player.getX() - this.walkStartX) >= 1.5);
      s.action("walk_around_lecterns_stop", GAME, 0.0F, (mc, audit) -> {
         mc.options.keyRight.setDown(false);
         moveTo(mc, new double[]{-19.5, this.standY, -371.5}, 180.0F, -10.0F, GameType.SURVIVAL, false);
         aimAtCenterLectern(mc);
      });
      s.action("offer_tomes", GAME, 0.2F, (mc, audit) -> offer(mc, "qa:1", "vault_three_vows", TOMES));
      s.waitFor("offer_opens_tome", ANY, 0.0F, 10.0F, mc -> choiceOpened());
      close(s, "close_tome");
      s.action("give_held_item_and_face_away", GAME, 0.1F, (mc, audit) -> {
         HageQa.onServer(mc, p -> {
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
            return null;
         });
         look(mc, 0.0F, 0.0F);
      });
      s.action("use_facing_away", GAME, 0.2F, (mc, audit) -> pressUse(mc));
      s.check("away_did_not_open", GAME, 0.25F, mc -> mc.gui.screen() == null);
      s.action("reset_aim_streak", GAME, 0.0F, (mc, audit) -> this.aimStreak[0] = 0);
      s.waitFor("aim_at_lectern_prop", GAME, 0.0F, 5.0F, mc -> {
         Vec3 anchor = TomeLecterns.anchor("tome_confinement");
         return anchor != null && StoveCameraScenario.aimAt(mc, anchor, this.aimStreak);
      });
      s.action("use_lectern_prop", GAME, 0.1F, (mc, audit) -> pressUse(mc));
      s.waitFor("lectern_opens_tome", ANY, 0.0F, 8.0F, mc -> choiceOpened());
      s.capture("tome_choice", ANY, 0.6F);
      size(s, "tome_1080", 1920, 1080);
      s.capture("tome_choice_1080", ANY, 0.25F);
      size(s, "tome_480", 854, 480);
      s.capture("tome_choice_480", ANY, 0.25F);
      size(s, "tome_2560", 2560, 1369);
      s.check("click_card", ANY, 0.1F, mc -> RelicChoiceScreens.qaClick("card.tome_reversal"));
      s.check("click_take", ANY, 0.3F, mc -> RelicChoiceScreens.qaClick("take") && RelicChoiceScreens.qaChoice().asking());
      s.waitFor("ask_ready", ANY, 0.0F, 3.0F, mc -> RelicChoiceScreens.qaChoice() != null && RelicChoiceScreens.qaChoice().askReady());
      s.capture("tome_confirm", ANY, 0.2F);
      s.check("click_yes", ANY, 0.1F, mc -> RelicChoiceScreens.qaClick("ask.yes") && RelicChoiceScreens.qaChoice().stage == RelicChoiceRules.Stage.TAKEN);
      s.waitFor(
         "client_took_and_glided",
         ANY,
         0.0F,
         5.0F,
         mc -> RelicClientState.ownedTomes().containsKey("tome_reversal")
            && RelicClientState.state().pick("qa:1").isEmpty()
            && RelicChoiceScreens.qaChoice() != null
            && RelicChoiceScreens.qaChoice().stage == RelicChoiceRules.Stage.TAKEN
            && RelicChoiceScreens.qaChoice().clock - RelicChoiceScreens.qaChoice().takenAt >= 1.1
      );
      s.capture("tome_taken", ANY, 0.1F);
      s.action("server_took", ANY, 0.0F, (mc, audit) -> HageQa.result(audit, "server_took", HageQa.onServer(mc, p -> {
         RelicState st = RelicService.get(p);
         return st.owns("tome_reversal") && st.pick("qa:1").isEmpty() && st.ownedTomes().size() == 1;
      }), "server owns tome_reversal and qa:1 is gone"));
      s.waitFor("taken_closes", ANY, 0.0F, 6.0F, mc -> mc.gui.screen() == null);
      s.action("reset_reaim_streak", GAME, 0.0F, (mc, audit) -> this.aimStreak[0] = 0);
      s.waitFor("reaim_at_lectern_prop", GAME, 0.0F, 5.0F, mc -> {
         Vec3 anchor = TomeLecterns.anchor("tome_confinement");
         return anchor != null && StoveCameraScenario.aimAt(mc, anchor, this.aimStreak);
      });
      s.action("lectern_again", GAME, 0.1F, (mc, audit) -> pressUse(mc));
      s.action(
         "reopen",
         GAME,
         0.5F,
         (mc, audit) -> HageQa.result(
            audit, "reopen_refused", mc.gui.screen() == null && !RelicChoiceScreens.openAt("vault_three_vows"), "lectern prop and openAt(vault) after taking"
         )
      );
      s.action("offer_scrolls", GAME, 0.1F, (mc, audit) -> {
         HageQa.onServer(mc, p -> {
            p.getInventory().clearContent();

            for (int i = 0; i < 36; i++) {
               p.getInventory().setItem(i, new ItemStack(Items.STICK));
            }

            RelicService.set(p, RelicService.get(p).grant("scroll_ember_ash_storm", 8));
            return null;
         });
         offer(mc, "qa:2", "hideout_cinder_kiln", RelicChoiceRules.place("hideout_cinder_kiln").offers());
      });
      s.waitFor("offer_opens_scroll", ANY, 0.0F, 10.0F, mc -> choiceOpened() && RelicClientState.scrollCount("scroll_ember_ash_storm") == 8);
      s.check("stack_limit_removed", ANY, 0.1F, mc -> RelicChoiceScreens.qaClick("card.scroll_ember_ash_storm"));
      s.capture("scroll_choice", ANY, 0.4F);
      size(s, "scroll_1080", 1920, 1080);
      s.capture("scroll_choice_1080", ANY, 0.25F);
      size(s, "scroll_480", 854, 480);
      s.capture("scroll_choice_480", ANY, 0.25F);
      size(s, "scroll_2560", 2560, 1369);
      s.check("scroll_click_card", ANY, 0.1F, mc -> RelicChoiceScreens.qaClick("card.scroll_crimson_meteor"));
      s.check("scroll_click_take", ANY, 0.2F, mc -> RelicChoiceScreens.qaClick("take") && RelicChoiceScreens.qaChoice().asking());
      s.waitFor("scroll_ask_ready", ANY, 0.0F, 3.0F, mc -> RelicChoiceScreens.qaChoice() != null && RelicChoiceScreens.qaChoice().askReady());
      s.capture("scroll_confirm", ANY, 0.2F);
      close(s, "close_scroll");
      s.action("use_kiln_cache", GAME, 0.2F, (mc, audit) -> useBlock(mc, KILN_CACHE));
      s.waitFor("cache_opens_scroll", ANY, 0.0F, 8.0F, mc -> choiceOpened());
      s.check("ninth_copy_card", ANY, 0.1F, mc -> RelicChoiceScreens.qaClick("card.scroll_ember_ash_storm"));
      s.check("ninth_copy_take", ANY, 0.2F, mc -> RelicChoiceScreens.qaClick("take") && RelicChoiceScreens.qaChoice().asking());
      s.waitFor("ninth_copy_ready", ANY, 0.0F, 3.0F, mc -> RelicChoiceScreens.qaChoice() != null && RelicChoiceScreens.qaChoice().askReady());
      s.check("ninth_copy_yes", ANY, 0.1F, mc -> RelicChoiceScreens.qaClick("ask.yes"));
      s.waitFor(
         "ninth_copy_synced",
         ANY,
         0.0F,
         8.0F,
         mc -> RelicClientState.scrollCount("scroll_ember_ash_storm") == 9 && RelicClientState.state().pick("qa:2").isEmpty() && mc.gui.screen() == null
      );
      s.action(
         "server_ninth_copy",
         GAME,
         0.0F,
         (mc, audit) -> HageQa.result(
            audit,
            "ninth_copy_in_store_only",
            HageQa.onServer(
               mc,
               p -> {
                  boolean ok = RelicService.get(p).count("scroll_ember_ash_storm") == 9
                     && RelicService.get(p).pick("qa:2").isEmpty()
                     && p.getInventory().countItem(Items.STICK) == 36;
                  p.getInventory().clearContent();
                  return ok;
               }
            ),
            "server credited one copy of scroll_ember_ash_storm without moving the sticks"
         )
      );
      s.action("lock_death", GAME, 0.1F, (mc, audit) -> HageQa.onServer(mc, p -> {
         RelicService.set(p, RelicService.get(p).lockout("vault_three_vows", System.currentTimeMillis() + 1200000L, RelicState.Reason.DEATH));
         return null;
      }));
      s.waitFor("client_locked", GAME, 0.0F, 5.0F, mc -> RelicClientState.state().lockouts().containsKey("vault_three_vows"));
      s.action("to_door_locked", GAME, 0.1F, (mc, audit) -> moveTo(mc, AT_DOOR));
      s.waitFor(
         "door_opens_gate_locked", ANY, 0.0F, 8.0F, mc -> mc.gui.screen() != null && mc.gui.screen().getClass().getSimpleName().equals("RelicChoiceScreen")
      );
      s.check("locked_enter_off", ANY, 0.3F, mc -> !RelicChoiceScreens.qaClick("enter"));
      s.capture("entrance_died", ANY, 0.5F);
      close(s, "close_gate_locked");
      s.action(
         "stage_other_run",
         GAME,
         0.1F,
         (mc, audit) -> {
            moveTo(mc, AWAY);
            HageQa.onServer(
               mc,
               p -> {
                  RelicService.set(p, RelicService.get(p).expireLockouts(Long.MAX_VALUE));
                  RelicRun other = new RelicRun(
                     "qa-other",
                     "hideout_cinder_kiln",
                     RelicRun.Kind.HIDEOUT,
                     Set.of(p.getUUID()),
                     Set.of(p.getUUID()),
                     Map.of(),
                     Set.of(),
                     System.currentTimeMillis(),
                     RelicRun.State.RUNNING
                  );
                  RelicRunData.of(p.level().getServer()).set(RelicRuns.EMPTY.put(other));
                  return null;
               }
            );
         }
      );
      s.waitFor(
         "client_unlocked_other",
         GAME,
         0.5F,
         5.0F,
         mc -> RelicClientState.state().lockouts().isEmpty() && mc.player.distanceToSqr(AWAY[0], AWAY[1], AWAY[2]) < 4.0
      );
      s.action("to_door_refused", GAME, 0.5F, (mc, audit) -> moveTo(mc, AT_DOOR));
      s.waitFor(
         "door_opens_gate_refused",
         ANY,
         0.0F,
         8.0F,
         mc -> mc.gui.screen() != null
            && mc.gui.screen().getClass().getSimpleName().equals("RelicChoiceScreen")
            && RelicClientState.gateRefusal("vault_three_vows") != null
      );
      s.check("refused_enter_off", ANY, 0.2F, mc -> !RelicChoiceScreens.qaClick("enter"));
      s.capture("entrance_refused", ANY, 0.2F);
      close(s, "close_gate_refused");
      s.action("step_away_open", GAME, 0.1F, (mc, audit) -> {
         moveTo(mc, AWAY);
         HageQa.onServer(mc, p -> {
            RelicRunData.of(p.level().getServer()).set(RelicRuns.EMPTY);
            return null;
         });
      });
      s.waitFor("away_for_open", GAME, 0.5F, 5.0F, mc -> mc.player.distanceToSqr(AWAY[0], AWAY[1], AWAY[2]) < 4.0);
      s.action("to_door_open", GAME, 0.5F, (mc, audit) -> moveTo(mc, AT_DOOR));
      s.waitFor(
         "door_opens_gate_open",
         ANY,
         0.0F,
         8.0F,
         mc -> mc.gui.screen() != null
            && mc.gui.screen().getClass().getSimpleName().equals("RelicChoiceScreen")
            && RelicClientState.gateRefusal("vault_three_vows") == null
      );
      s.capture("entrance_open", ANY, 0.2F);
      s.action(
         "send_party_rows",
         ANY,
         0.1F,
         (mc, audit) -> HageQa.onServer(
            mc,
            p -> {
               long now = System.currentTimeMillis();
               PacketDistributor.sendToPlayer(
                  p,
                  RelicPartyPayload.gate(
                     "vault_three_vows",
                     List.of(
                        new RelicPartyPayload.GateMember("Noelle_S", "noelle", now + 82800000L + 720000L, false),
                        new RelicPartyPayload.GateMember("Yuno_W", "yuno", 0L, false)
                     )
                  ),
                  new CustomPacketPayload[0]
               );
               return null;
            }
         )
      );
      s.waitFor("party_rows_synced", ANY, 0.0F, 5.0F, mc -> RelicClientState.gateParty("vault_three_vows").size() == 2);
      s.capture("entrance_party", ANY, 0.15F);
      size(s, "gate_1080", 1920, 1080);
      s.capture("entrance_party_1080", ANY, 0.2F);
      size(s, "gate_480", 854, 480);
      s.capture("entrance_party_480", ANY, 0.2F);
      size(s, "gate_2560", 2560, 1369);
      s.check("click_enter", ANY, 0.1F, mc -> RelicChoiceScreens.qaClick("enter"));
      s.waitFor("enter_closes_gate", ANY, 0.0F, 5.0F, mc -> mc.gui.screen() == null);
      s.action(
         "enter_started",
         GAME,
         0.1F,
         (mc, audit) -> HageQa.result(
            audit,
            "enter_started",
            HageQa.onServer(
               mc, p -> RelicRunData.of(p.level().getServer()).runs().of(p.getUUID()).filter(r -> r.dungeonId().equals("vault_three_vows")).isPresent()
            ),
            "ENTER started a Vault run on the server"
         )
      );
      s.action("restore", ANY, 0.1F, (mc, audit) -> {
         mc.options.keyRight.setDown(false);
         mc.gui.setScreen(null);
         HageQa.onServer(mc, p -> {
            RelicRunData.of(p.level().getServer()).set(RelicRuns.EMPTY);
            return null;
         });
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), this.width, this.height);
      });
      s.done(ANY, 0.5F);
   }
}
