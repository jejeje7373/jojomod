package com.blockclover.client.qa.scenario;

import com.blockclover.appearance.AppearanceCatalog;
import com.blockclover.appearance.CloverAppearance;
import com.blockclover.appearance.CloverAppearanceRules;
import com.blockclover.appearance.PlayerPortraitKey;
import com.blockclover.client.appearance.ClientPlayerPortraits;
import com.blockclover.client.appearance.PlayerPortraitFaces;
import com.blockclover.client.farming.ClientFarming;
import com.blockclover.client.farming.KitchenInput;
import com.blockclover.client.party.ClientParties;
import com.blockclover.client.party.PartyFrames;
import com.blockclover.client.party.PartyFramesLayout;
import com.blockclover.client.party.PartyInviteCard;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestHud;
import com.blockclover.client.ui.CloverStatSheetScreen;
import com.blockclover.client.ui.CloverTexelFrame;
import com.blockclover.client.ui.CloverUiTexture;
import com.blockclover.client.ui.hud.CloverHudLayers;
import com.blockclover.client.ui.paint.StatSheetLayout;
import com.blockclover.client.worldevent.FieldDispatchHud;
import com.blockclover.farming.kitchen.KitchenParts;
import com.blockclover.network.FarmMotionPayload;
import com.blockclover.network.FarmStatePayload;
import com.blockclover.party.PartyPayloads;
import com.blockclover.quest.QuestNoticesPayload;
import com.blockclover.quest.QuestState;
import com.blockclover.squad.PlayerSquad;
import com.blockclover.worldevent.EventDispatch;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

public final class PartyUiScenario implements ClientQaScenario {
   private static final Class<?> WORLD = ClientAudit.InGame.class;
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final Class<?> SHEET = CloverStatSheetScreen.class;
   private static final String[] NAMES = new String[]{
      "Aldric",
      "Bramble_07",
      "Cinderfox",
      "Dovewing",
      "Elric_Vane",
      "Fennick",
      "Garnet",
      "Hollis",
      "Ironbark",
      "Juniper_K",
      "Kestrel",
      "Lark_and_Co",
      "Marrow",
      "Noelle_S",
      "Oakheart",
      "Pip",
      "Quillon",
      "Rook_22",
      "Sable",
      "Thistle",
      "Umber",
      "Vesper",
      "Wren",
      "xX_Wizard_King_X",
      "Yarrow",
      "Zephyr_9",
      "Ashgrove",
      "Briar",
      "Corvid",
      "Dunmere",
      "Embry",
      "Flint_Tor",
      "Gale",
      "Hawthorn",
      "Isolde",
      "Jasper",
      "Kite",
      "Lumen",
      "Moss",
      "Nettle"
   };
   private static final int SELF = -1;
   private static final int[][] VIEWS = new int[][]{
      {1920, 1080, 0}, {1280, 720, 0}, {854, 480, 0}, {1920, 1080, 1}, {1920, 1080, 2}, {1920, 1080, 3}, {1920, 1080, 4}
   };
   private static final int[][] STACK_VIEWS = new int[][]{{1920, 1080, 0}, {854, 480, 0}};
   private int[] window;
   private int uploads;
   private GameType mode;
   private Vec3 origin = Vec3.ZERO;
   private final Map<String, int[]> panelRects = new HashMap<>();

   @Override
   public String description() {
      return "PARTY tab, invite card (Y / Sneak+Y), real portraits, top-right party frames, and HUD stacking";
   }

   @Override
   public void cleanup(Minecraft mc) {
      mc.options.keyShift.setDown(false);
      ClientFarming.observePanels(null);
      ClientPlayerPortraits.clear();
      ClientParties.clear();
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.action("survival_with_one_member_standing_near", WORLD, 0.4F, (mc, audit) -> {
         if (mc.player != null && !mc.player.isAlive()) {
            mc.player.respawn();
         }

         this.window = new int[]{mc.getWindow().getWidth(), mc.getWindow().getHeight(), (Integer)mc.options.guiScale().get()};
         HageQa.onServer(mc, p -> {
            this.mode = p.gameMode();
            this.origin = p.position();
            p.setGameMode(GameType.SURVIVAL);
            return null;
         });
         installPortraits();
         ClientAudit.Script.runCommand(mc, "execute at @p run summon minecraft:armor_stand ~3 ~ ~ {UUID:[I;0,0,0,3],Invisible:1b,NoGravity:1b}");
      });

      for (int[] v : VIEWS) {
         String tag = view(s, WORLD, "card", v);
         s.action(
            "card_with_toast_" + tag,
            WORLD,
            0.2F,
            (mc, audit) -> {
               ClientParties.stage(
                  state(mc, -1, List.of(), List.of(invite(3, true, 47), invite(23, true, 52), invite(0, false, 58)), List.of()), roster(12), List.of()
               );
               HageQa.onServer(
                  mc,
                  p -> {
                     PacketDistributor.sendToPlayer(
                        p,
                        new QuestNoticesPayload(List.of(new QuestState.Notice("gift", "item.minecraft.bread", null, null, null, null, 0L, 0))),
                        new CustomPacketPayload[0]
                     );
                     return null;
                  }
               );
            }
         );
         s.waitFor("toast_settles_under_the_card_" + tag, WORLD, 0.0F, 8.0F, mc -> PartyInviteCard.bottom() == 58 && QuestHud.topNoticeBottomTexels() >= 83);
         s.capture("hud_invite_toast_" + tag, WORLD, 0.5F);
      }

      for (int[] v : VIEWS) {
         String tag = view(s, WORLD, "frames", v);
         s.action(
            "frames_" + tag,
            WORLD,
            0.2F,
            (mc, audit) -> ClientParties.stage(
               state(mc, 3, List.of(3, 8, 23, -1), List.of(), List.of()),
               roster(40),
               List.of(
                  new PartyPayloads.Frame(id(3), 62.0F, 80.0F, 140.0F, 202.0F, 41, 0),
                  new PartyPayloads.Frame(id(8), 0.0F, 64.0F, 30.0F, 90.0F, 9, 1),
                  new PartyPayloads.Frame(id(23), 120.0F, 120.0F, 12.0F, 300.0F, 58, 0)
               )
            )
         );
         s.waitFor(
            "three_frames_" + tag,
            WORLD,
            0.0F,
            10.0F,
            mc -> topRightFramesOk(mc, 3)
               && PlayerPortraitFaces.ready(ClientPlayerPortraits.keyOf(id(3)))
               && PlayerPortraitFaces.ready(ClientPlayerPortraits.keyOf(id(8)))
               && PlayerPortraitFaces.ready(ClientPlayerPortraits.keyOf(id(23)))
         );
         s.capture("hud_frames_" + tag, WORLD, 0.5F);
      }

      s.waitFor("toasts_gone", WORLD, 1.0F, 40.0F, mc -> QuestHud.topNoticeBottomTexels() == 0);
      s.action("count_uploads", WORLD, 1.0F, (mc, audit) -> this.uploads = CloverUiTexture.totalUploads());
      s.check("idle_frames_upload_nothing", WORLD, 2.0F, mc -> CloverUiTexture.totalUploads() == this.uploads);
      s.action(
         "eight_members_one_offline",
         WORLD,
         2.0F,
         (mc, audit) -> {
            PartyPayloads.StatePayload party = state(mc, 8, List.of(3, 8, 23, 0, 2, 9, 11, -1), List.of(), List.of());
            List<PartyPayloads.Member> members = party.members()
               .stream()
               .map(m -> m.id().equals(id(8)) ? new PartyPayloads.Member(m.id(), m.name(), false) : m)
               .toList();
            ClientParties.stage(
               new PartyPayloads.StatePayload(party.leader(), members, party.invites(), party.blocked(), 8),
               roster(40),
               List.of(
                  new PartyPayloads.Frame(id(3), 62.0F, 80.0F, 140.0F, 202.0F, 41, 0),
                  new PartyPayloads.Frame(id(23), 120.0F, 120.0F, 12.0F, 300.0F, 58, 0),
                  new PartyPayloads.Frame(id(0), 70.0F, 80.0F, 110.0F, 150.0F, 27, 0),
                  new PartyPayloads.Frame(id(2), 55.0F, 70.0F, 90.0F, 120.0F, 34, 0),
                  new PartyPayloads.Frame(id(9), 64.0F, 64.0F, 140.0F, 180.0F, 22, 0),
                  new PartyPayloads.Frame(id(11), 50.0F, 60.0F, 80.0F, 100.0F, 19, 0)
               )
            );
         }
      );
      s.waitFor("eight_member_frames_ready", WORLD, 0.0F, 10.0F, mc -> topRightFramesOk(mc, 7));
      s.capture("hud_frames_offline_8party", WORLD, 2.6F);
      s.action(
         "stage_farm_and_event_with_frames",
         WORLD,
         2.7F,
         (mc, audit) -> {
            this.panelRects.clear();
            ClientFarming.observePanels((panel, x, y, w, h, t, alpha, ms) -> {
               if (alpha >= 0.99) {
                  this.panelRects.put(panel, new int[]{x, y, w, h, t});
               }
            });
            ClientParties.stage(
               state(mc, 3, List.of(3, 8, 23, -1), List.of(), List.of()),
               roster(40),
               List.of(
                  new PartyPayloads.Frame(id(3), 62.0F, 80.0F, 140.0F, 202.0F, 41, 0),
                  new PartyPayloads.Frame(id(8), 40.0F, 64.0F, 30.0F, 90.0F, 9, 0),
                  new PartyPayloads.Frame(id(23), 120.0F, 120.0F, 12.0F, 300.0F, 58, 0)
               )
            );
            HageQa.onServer(
               mc,
               p -> {
                  long now = p.level().getGameTime();
                  PacketDistributor.sendToPlayer(p, new FarmMotionPayload(p.getId(), "copperroot", "iron", "mine", 0, 3, now, 200), new CustomPacketPayload[0]);
                  PacketDistributor.sendToPlayer(
                     p,
                     new EventDispatch("witch_raid", "repel", "east_meadow", p.blockPosition().offset(20, 0, 0), now + 2400L, 3, 12, 1, 5, 1, 3, 0, "invite"),
                     new CustomPacketPayload[0]
                  );
                  return null;
               }
            );
         }
      );

      for (int[] v : STACK_VIEWS) {
         String tag = view(s, WORLD, "farm_event", v);
         s.waitFor("farm_and_event_clear_frames_" + tag, WORLD, 0.4F, 10.0F, mc -> this.farmAndEventClear(mc, "card"));
         s.capture("hud_frames_farm_event_" + tag, WORLD, 0.5F);
      }

      s.action("enter_hage_for_kitchen_with_frames", WORLD, 0.2F, (mc, audit) -> {
         this.panelRects.clear();
         HageQa.onServer(mc, p -> {
            PacketDistributor.sendToPlayer(p, new FarmMotionPayload(p.getId(), "", "", "", 0, 0, 0L, 0), new CustomPacketPayload[0]);
            return null;
         });
         HageQa.teleport(mc, KitchenParts.STAND.x, KitchenParts.STAND.y, KitchenParts.STAND.z, 180.0F, 12.0F, GameType.SURVIVAL);
      });
      s.waitFor("hage_kitchen_loaded", WORLD, 0.4F, 60.0F, HageQa.settled(KitchenParts.STAND.x, KitchenParts.STAND.z, 2));
      s.action(
         "open_kitchen_with_frames_and_event",
         WORLD,
         0.2F,
         (mc, audit) -> {
            this.panelRects.clear();
            ClientParties.stage(
               state(mc, 3, List.of(3, 8, 23, -1), List.of(), List.of()),
               roster(40),
               List.of(
                  new PartyPayloads.Frame(id(3), 62.0F, 80.0F, 140.0F, 202.0F, 41, 0),
                  new PartyPayloads.Frame(id(8), 40.0F, 64.0F, 30.0F, 90.0F, 9, 0),
                  new PartyPayloads.Frame(id(23), 120.0F, 120.0F, 12.0F, 300.0F, 58, 0)
               )
            );
            HageQa.onServer(
               mc,
               p -> {
                  long now = p.level().getGameTime();
                  PacketDistributor.sendToPlayer(p, new FarmStatePayload(List.of(), 0, "stove", "", 0, "", "", false, 1L, ""), new CustomPacketPayload[0]);
                  PacketDistributor.sendToPlayer(
                     p,
                     new EventDispatch("witch_raid", "repel", "east_meadow", p.blockPosition().offset(20, 0, 0), now + 2400L, 3, 12, 1, 5, 1, 3, 0, "invite"),
                     new CustomPacketPayload[0]
                  );
                  return null;
               }
            );
         }
      );

      for (int[] v : STACK_VIEWS) {
         String tag = view(s, WORLD, "kitchen_event", v);
         s.waitFor("kitchen_and_event_clear_frames_" + tag, WORLD, 0.4F, 10.0F, mc -> KitchenInput.list() && this.farmAndEventClear(mc, "board"));
         s.capture("hud_frames_kitchen_event_" + tag, WORLD, 0.5F);
      }

      s.action("leave_hage_and_clear_panels", WORLD, 0.2F, (mc, audit) -> {
         ClientFarming.observePanels(null);
         HageQa.onServer(mc, p -> {
            PacketDistributor.sendToPlayer(p, new FarmStatePayload(List.of(), 0, "closed", "", 0, "", "", false, 2L, ""), new CustomPacketPayload[0]);
            PacketDistributor.sendToPlayer(p, EventDispatch.CLEAR, new CustomPacketPayload[0]);
            p.teleportTo(p.level().getServer().overworld(), this.origin.x, this.origin.y, this.origin.z, Set.of(), 0.0F, 0.0F, true);
            return null;
         });
         installPortraits();
      });
      s.waitFor("back_in_overworld", WORLD, 0.3F, 40.0F, mc -> mc.level != null && mc.level.dimension() == Level.OVERWORLD);
      view(s, WORLD, "sheet_prep", new int[]{1920, 1080, 0});
      s.action("lead_a_party", WORLD, 0.2F, (mc, audit) -> lead(mc));
      s.action("press_e", WORLD, 0.3F, (mc, audit) -> ClientAudit.Script.tapKey(mc, 69));
      click(s, "open_party_tab", "tab.party");
      s.waitFor("party_tab_lists_14_rows", SHEET, 0.0F, 5.0F, mc -> rows(mc) == 14L && has(mc, "party.row." + id(0)) && !has(mc, "party.row." + id(39)));
      s.capture("sheet_list40", SHEET, 0.4F);
      s.action("wheel_three_rows", SHEET, 0.1F, (mc, audit) -> {
         QuestUiScenario.mouse(mc, at(mc, region(mc, "party.row." + id(1))), 0.0, false);

         for (int i = 0; i < 3; i++) {
            UiPortScenario.scroll(mc, -1.0);
         }
      });
      s.waitFor(
         "list_moved_three_rows",
         SHEET,
         0.0F,
         5.0F,
         mc -> rows(mc) == 14L && !has(mc, "party.row." + id(26)) && !has(mc, "party.row." + id(1)) && has(mc, "party.row." + id(2))
      );
      s.action("drag_the_rail_to_the_foot", SHEET, 0.1F, (mc, audit) -> {
         double[] thumb = gui(mc, 578, 130);
         double[] foot = gui(mc, 578, 440);
         MouseButtonInfo left = new MouseButtonInfo(0, 0);
         sheet(mc).mouseClicked(new MouseButtonEvent(thumb[0], thumb[1], left), false);
         sheet(mc).mouseDragged(new MouseButtonEvent(foot[0], foot[1], left), 0.0, foot[1] - thumb[1]);
         sheet(mc).mouseReleased(new MouseButtonEvent(foot[0], foot[1], left));
      });
      s.waitFor("last_name_in_view", SHEET, 0.0F, 5.0F, mc -> rows(mc) == 14L && has(mc, "party.row." + id(25)));
      s.capture("sheet_list40_end", SHEET, 0.4F);
      s.action("slash_then_type_e", SHEET, 0.1F, (mc, audit) -> {
         type(mc, 47, '/');
         type(mc, 69, 'e');
         type(mc, 50, '2');
         ClientAudit.Script.tapKey(mc, 259);
         type(mc, 76, 'l');
      });
      s.waitFor(
         "search_took_e_and_2", SHEET, 0.0F, 5.0F, mc -> sheet(mc).tab().equals("party") && sheet(mc).party().ui().query().equals("el") && rows(mc) == 3L
      );
      s.capture("sheet_search", SHEET, 0.4F);
      s.action("esc_clears_then_leaves_the_search", SHEET, 0.1F, (mc, audit) -> {
         ClientAudit.Script.tapKey(mc, 256);
         ClientAudit.Script.tapKey(mc, 256);
      });
      s.waitFor(
         "sheet_still_open_search_off",
         SHEET,
         0.0F,
         5.0F,
         mc -> !sheet(mc).party().ui().focused() && sheet(mc).party().ui().query().isEmpty() && rows(mc) == 14L
      );
      click(s, "kick_asks", "party.kick");
      s.waitFor("confirm_open", SHEET, 0.0F, 5.0F, mc -> has(mc, "party.yes"));

      for (int[] v : VIEWS) {
         String tag = view(s, SHEET, "confirm", v);
         s.action("restage_" + tag, SHEET, 0.1F, (mc, audit) -> lead(mc));
         s.action("hover_yes_" + tag, SHEET, 0.15F, (mc, audit) -> sheet(mc).mouseMoved(gui(mc, 775, 168)[0], gui(mc, 775, 168)[1]));
         s.capture("sheet_confirm_kick_" + tag, SHEET, 0.5F);
      }

      s.action("confirm_by_key", SHEET, 0.1F, (mc, audit) -> ClientAudit.Script.tapKey(mc, 257));
      s.waitFor("refusal_in_the_sheets_notice", SHEET, 0.0F, 5.0F, mc -> Boolean.FALSE.equals(sheet(mc).saved()) && QuestHud.topNoticeBottomTexels() == 0);
      s.capture("sheet_refused", SHEET, 0.4F);
      s.action(
         "stage_invites",
         SHEET,
         0.1F,
         (mc, audit) -> ClientParties.stage(
            state(mc, -1, List.of(), List.of(invite(3, true, 52), invite(9, true, 31), invite(6, true, 9), invite(0, false, 58)), List.of(1, 10)),
            roster(12),
            List.of()
         )
      );
      s.action("focus_the_invites_by_key", SHEET, 0.2F, (mc, audit) -> ClientAudit.Script.tapKey(mc, 262));
      s.waitFor("invite_rows_listed", SHEET, 0.0F, 5.0F, mc -> has(mc, "party.inv.accept.in." + id(6)) && has(mc, "party.unblock." + id(10)));
      s.capture("sheet_invites_blocked", SHEET, 3.4F);
      s.key("back_to_status", SHEET, 3.5F, 49);
      s.capture("sheet_status_with_party_badge", SHEET, 3.8F);
      s.key("close", SHEET, 3.9F, 69);
      s.action("stage_for_y_accept", WORLD, 0.2F, (mc, audit) -> {
         PartyInviteCard.clearLastKeyAction();
         ClientParties.stage(state(mc, -1, List.of(), List.of(invite(3, true, 45)), List.of()), roster(12), List.of());
      });
      s.waitFor("card_ready_for_y", WORLD, 0.0F, 5.0F, mc -> PartyInviteCard.bottom() == 58);
      s.action("press_y_to_accept", WORLD, 0.1F, (mc, audit) -> ClientAudit.Script.tapKey(mc, 89));
      s.waitFor(
         "y_sent_accept_to_server", WORLD, 0.0F, 5.0F, mc -> PartyInviteCard.lastKeyAction() == PartyPayloads.Action.ACCEPT && PartyInviteCard.bottom() == 0
      );
      s.action("stage_for_sneak_y_deny", WORLD, 0.2F, (mc, audit) -> {
         PartyInviteCard.clearLastKeyAction();
         ClientParties.stage(state(mc, -1, List.of(), List.of(invite(3, true, 45)), List.of()), roster(12), List.of());
         mc.options.keyShift.setDown(true);
      });
      s.waitFor("card_ready_for_sneak_y", WORLD, 0.0F, 5.0F, mc -> PartyInviteCard.bottom() == 58);
      s.action("press_sneak_y_to_deny", WORLD, 0.1F, (mc, audit) -> ClientAudit.Script.tapKey(mc, 89));
      s.waitFor(
         "sneak_y_sent_decline_to_server",
         WORLD,
         0.0F,
         5.0F,
         mc -> PartyInviteCard.lastKeyAction() == PartyPayloads.Action.DECLINE && PartyInviteCard.bottom() == 0
      );
      s.action("release_sneak_after_deny", WORLD, 0.0F, (mc, audit) -> mc.options.keyShift.setDown(false));
      s.action("restore", WORLD, 0.2F, (mc, audit) -> {
         mc.options.keyShift.setDown(false);
         ClientFarming.observePanels(null);
         ClientPlayerPortraits.clear();
         ClientParties.clear();
         ClientAudit.Script.runCommand(mc, "kill " + id(3));
         HageQa.onServer(mc, p -> {
            PacketDistributor.sendToPlayer(p, new FarmMotionPayload(p.getId(), "", "", "", 0, 0, 0L, 0), new CustomPacketPayload[0]);
            PacketDistributor.sendToPlayer(p, EventDispatch.CLEAR, new CustomPacketPayload[0]);
            p.setGameMode(this.mode);
            return null;
         });
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), this.window[0], this.window[1]);
         mc.options.guiScale().set(this.window[2]);
      });
      s.done(WORLD, 0.6F);
   }

   private static boolean topRightFramesOk(Minecraft mc, int expectedTeammates) {
      if (PartyFrames.bottom() != 0) {
         return false;
      } else {
         PartyFramesLayout.Rect r = PartyFrames.rect();
         if (r == null) {
            return false;
         } else if (PartyFrames.visibleCount() + PartyFrames.moreCount() == expectedTeammates && PartyFrames.visibleCount() >= 1) {
            CloverTexelFrame f = CloverTexelFrame.of(mc.getWindow());
            PartyFramesLayout.Rect quest = QuestHud.trackerRectTexels(f);
            int minTop = quest != null ? quest.bottom() + 4 : QuestHud.trackerEffectsTopTexels(f);
            CloverHudLayers.Rect vitals = CloverHudLayers.vitalsRect();
            boolean clearsVitals = r.x() >= vitals.x() + vitals.w();
            return r.right() == f.cols() - 6 && r.y() >= minTop && r.bottom() <= f.rows() - 10 && clearsVitals;
         } else {
            return false;
         }
      }
   }

   private boolean farmAndEventClear(Minecraft mc, String panel) {
      int[] p = this.panelRects.get(panel);
      int[] ev = FieldDispatchHud.drawn();
      PartyFramesLayout.Rect pr = PartyFrames.rect();
      if (p != null && pr != null && ev[2] > 0 && PartyFrames.bottom() == 0) {
         CloverTexelFrame f = CloverTexelFrame.of(mc.getWindow().getWidth(), mc.getWindow().getHeight(), mc.getWindow().getGuiScale());
         int t = f.t();
         if (p[4] == t && ev[2] == t) {
            CloverHudLayers.Rect vitals = CloverHudLayers.vitalsRect();
            int vitalsBottom = vitals.y() + vitals.h();
            int px0 = p[0] / t;
            int py0 = p[1] / t;
            int px1 = (p[0] + p[2]) / t;
            int py1 = (p[1] + p[3]) / t;
            int ex0 = ev[0] / t;
            int ey0 = ev[1] / t;
            int ex1 = ex0 + 242;
            int ey1 = ey0 + 84;
            boolean clearsVitals = py0 >= vitalsBottom + 2 && ey0 >= vitalsBottom + 2;
            boolean disjointLeft = px1 <= ex0 || ex1 <= px0 || py1 <= ey0 || ey1 <= py0;
            boolean disjointParty = (px1 <= pr.x() || pr.right() <= px0 || py1 <= pr.y() || pr.bottom() <= py0)
               && (ex1 <= pr.x() || pr.right() <= ex0 || ey1 <= pr.y() || pr.bottom() <= ey0);
            boolean onScreen = px0 >= 0
               && py0 >= 0
               && px1 <= f.cols()
               && py1 <= f.rows()
               && ex0 >= 0
               && ey0 >= 0
               && ex1 <= f.cols()
               && ey1 <= f.rows()
               && pr.x() >= 0
               && pr.y() >= 0
               && pr.right() <= f.cols()
               && pr.bottom() <= f.rows();
            return clearsVitals && disjointLeft && disjointParty && onScreen;
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   private static void installPortraits() {
      String[] races = new String[]{"human", "elf", "witch", "devil", "dwarf", "beastkin"};
      String[] squads = new String[]{"", "black_bulls", "golden_dawn", "silver_eagle", "crimson_lion", "blue_rose"};
      AppearanceCatalog catalog = AppearanceCatalog.get();
      List<String> skins = catalog.field("skinTone").optionIds();
      List<String> hairs = catalog.field("hairStyle").optionIds();
      List<String> hairColors = catalog.field("hairColor").optionIds();
      List<String> eyeColors = catalog.field("eyeColor").optionIds();
      List<String> outfits = catalog.field("outfit").optionIds();

      for (int i = 0; i < NAMES.length; i++) {
         CloverAppearance look = CloverAppearanceRules.defaults()
            .with("skinTone", skins.get(i % skins.size()))
            .with("hairStyle", hairs.get(i * 3 % hairs.size()))
            .with("hairColor", hairColors.get(i * 5 % hairColors.size()))
            .with("eyeColor", eyeColors.get(i * 7 % eyeColors.size()))
            .with("outfit", outfits.get(i % outfits.size()));
         String race = races[i % races.length];
         PlayerSquad squad = squads[i % squads.length].isEmpty() ? PlayerSquad.NONE : new PlayerSquad(squads[i % squads.length], true);
         if (i == 3) {
            race = "witch";
            look = look.with("hairColor", "silver").with("eyeColor", "violet");
            squad = PlayerSquad.NONE;
         } else if (i == 8) {
            race = "devil";
            look = look.with("hairColor", "black").with("eyeColor", "amber");
            squad = new PlayerSquad("black_bulls", true);
         } else if (i == 23) {
            race = "elf";
            look = look.with("hairColor", "blonde").with("eyeColor", "green");
            squad = new PlayerSquad("golden_dawn", true);
         }

         ClientPlayerPortraits.put(id(i), PlayerPortraitKey.of(look, race, id(i), squad));
      }
   }

   private static String view(ClientAudit.Script s, Class<?> screen, String step, int[] v) {
      String tag = v[0] + "x" + v[1] + (v[2] == 0 ? "_auto" : "_gui" + v[2]);
      s.action(step + "_window_" + tag, screen, 0.0F, (mc, audit) -> {
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), v[0], v[1]);
         mc.options.guiScale().set(v[2]);
      });
      s.waitFor(
         step + "_window_ready_" + tag,
         screen,
         0.0F,
         8.0F,
         mc -> mc.getWindow().getWidth() == v[0] && mc.getWindow().getHeight() == v[1] && (v[2] == 0 || mc.getWindow().getGuiScale() == v[2])
      );
      return tag;
   }

   private static UUID id(int i) {
      return new UUID(0L, i);
   }

   private static PartyPayloads.InviteView invite(int i, boolean incoming, int left) {
      return new PartyPayloads.InviteView(id(i), NAMES[i], incoming, left);
   }

   private static PartyPayloads.Member member(Minecraft mc, int i) {
      return i == -1 ? new PartyPayloads.Member(mc.player.getUUID(), mc.player.getPlainTextName(), true) : new PartyPayloads.Member(id(i), NAMES[i], true);
   }

   private static PartyPayloads.StatePayload state(
      Minecraft mc, int leader, List<Integer> members, List<PartyPayloads.InviteView> invites, List<Integer> blocked
   ) {
      return new PartyPayloads.StatePayload(
         members.isEmpty() ? new UUID(0L, 0L) : member(mc, leader).id(),
         members.stream().map(i -> member(mc, i)).toList(),
         invites,
         blocked.stream().map(i -> member(mc, i)).toList(),
         4
      );
   }

   private static void lead(Minecraft mc) {
      ClientParties.stage(state(mc, -1, List.of(-1, 3, 23), List.of(invite(0, false, 44), invite(9, false, 12)), List.of()), roster(40), List.of());
   }

   private static List<PartyPayloads.RosterRow> roster(int n) {
      int[] parties = new int[]{0, 0, 3, 0, 0, 2, 0, 4};
      return new ArrayList<>(IntStream.range(0, n).mapToObj(i -> new PartyPayloads.RosterRow(id(i), NAMES[i], 3 + i * 37 % 58, parties[i % 8])).toList());
   }

   private static CloverStatSheetScreen sheet(Minecraft mc) {
      return (CloverStatSheetScreen)mc.gui.screen();
   }

   private static boolean has(Minecraft mc, String id) {
      return sheet(mc).paintedRegions().stream().anyMatch(r -> r.id().equals(id));
   }

   private static long rows(Minecraft mc) {
      return sheet(mc).paintedRegions().stream().filter(r -> r.id().startsWith("party.row.")).count();
   }

   private static StatSheetLayout.Region region(Minecraft mc, String id) {
      return sheet(mc).paintedRegions().stream().filter(r -> r.id().equals(id)).findFirst().orElseThrow();
   }

   private static double[] at(Minecraft mc, StatSheetLayout.Region r) {
      int[] o = sheet(mc).drawn();
      return new double[]{o[0] + (r.x() + r.w() / 2.0) * o[2], o[1] + (r.y() + r.h() / 2.0) * o[2]};
   }

   private static double[] gui(Minecraft mc, int x, int y) {
      double[] px = at(mc, new StatSheetLayout.Region("", x, y, 1, 1));
      double scale = mc.getWindow().getGuiScale();
      return new double[]{px[0] / scale, px[1] / scale};
   }

   private static void click(ClientAudit.Script s, String step, String id) {
      s.action(step, SHEET, 0.3F, (mc, audit) -> QuestUiScenario.mouse(mc, at(mc, region(mc, id)), 0.0, true));
   }

   private static void type(Minecraft mc, int key, char c) throws ReflectiveOperationException {
      ClientAudit.Script.tapKey(mc, key);
      Method typed = KeyboardHandler.class.getDeclaredMethod("charTyped", long.class, CharacterEvent.class);
      typed.setAccessible(true);
      typed.invoke(mc.keyboardHandler, mc.getWindow().handle(), new CharacterEvent(c));
   }
}
