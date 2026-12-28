package com.tap.fps.ui;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import com.example.R;
import com.tap.fps.ai.BotController;
import com.tap.fps.ai.BotDifficulty;
import com.tap.fps.entities.CharacterDef;
import com.tap.fps.entities.OutfitSkin;
import com.tap.fps.game.GameHudSnapshot;
import com.tap.fps.game.GameMode;
import com.tap.fps.game.MissionCatalog;
import com.tap.fps.maps.LightingVariant;
import com.tap.fps.maps.MapId;
import com.tap.fps.network.DedicatedServerClient;
import com.tap.fps.network.GameHost;
import com.tap.fps.network.LanUtils;
import com.tap.fps.network.RoomInfo;
import com.tap.fps.performance.QualityPreset;
import com.tap.fps.save.GameSettings;
import com.tap.fps.save.SaveData;
import com.tap.fps.weapons.AttachmentDef;
import com.tap.fps.weapons.EquipmentDef;
import com.tap.fps.weapons.WeaponCatalog;
import com.tap.fps.weapons.WeaponDef;
import com.tap.fps.weapons.WeaponSkin;
import java.util.List;
import java.util.Locale;

public class MenuController {
    public interface HostActions {
        SaveData getSave();
        void onClickSound();
        void onStartOfflineMatch(MapId map, LightingVariant light, GameMode mode, int minutes, BotDifficulty diff, int teamSize, boolean tutorial);
        void onResumeMatch();
        void onLeaveMatch();
        void onSquadCommand(BotController.SquadCommand cmd);
        void onLoadoutChanged();
        void onSettingsChanged();
        void onSaveDataChanged();
        void onScanLanRooms();
        void onStopLanScan();
        void onCreateLanRoom(String roomName, String roomCode, MapId map, GameMode mode, int minutes, int botCount);
        void onJoinLanRoom(String ip, String code);
        void onToggleReady();
        void onSwapTeam();
        void onHostStartMatch();
        void onLeaveLobby();
        boolean isLobbyHost();
        boolean isLobbyReady();
        String getLobbyStatus();
        List<GameHost.LobbyPlayer> getLobbyPlayers();
        List<RoomInfo> getLanRooms();
        String getGpuSummary();
        int getMatchCash();
        boolean onBuyWeaponInMatch(String weaponId);
        boolean onBuyAttachmentInMatch(String attId);
        boolean onBuyEquipmentInMatch(String eqId);
        boolean onBuySupplyInMatch(String supplyType);
        void onApplySkinInMatch(String skinId);
        void onCheckDedicatedServer(String ip, int port, ServerCheckCallback cb);
        void onJoinDedicatedServer(String ip, int port, String adminPass);
        void onLeaveDedicatedServer();
        DedicatedServerClient getDedicatedClient();
    }

    public interface ServerCheckCallback {
        void onResult(boolean online, String message);
    }

    private final Context ctx;
    private final FrameLayout container;
    private final HostActions actions;

    // Selection state
    private MapId selMap = MapId.COASTAL_TOWN;
    private LightingVariant selLight = LightingVariant.DAYLIGHT;
    private GameMode selMode = GameMode.TEAM_ELIMINATION;
    private BotDifficulty selDiff = BotDifficulty.REGULAR;
    private int selMinutes = 3;
    private int selTeamSize = 3;
    private int votedMapOrdinal = -1;

    public MenuController(Context ctx, FrameLayout container, HostActions actions) {
        this.ctx = ctx;
        this.container = container;
        this.actions = actions;
    }

    private void show(View v) {
        container.removeAllViews();
        container.setVisibility(View.VISIBLE);
        container.addView(v, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    public void hide() {
        container.removeAllViews();
        container.setVisibility(View.GONE);
    }

    public void showSplash(String statusText) {
        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setBackgroundColor(0xEE0B0F14);
        TextView title = MenuUiHelper.label(ctx, "FRONTLINE: MOBILE OPS", R.color.accent_amber, 30, true);
        TextView sub = MenuUiHelper.label(ctx, statusText, R.color.accent_cyan, 13, true);
        sub.setPadding(0, MenuUiHelper.dp(ctx, 14), 0, 0);
        root.addView(title);
        root.addView(sub);
        show(root);
    }

    public void showMainMenu() {
        actions.onStopLanScan();
        SaveData d = actions.getSave();

        FrameLayout root = new FrameLayout(ctx);
        // Transparent over live 3D rotating showcase!

        // Top-left title & player badge
        LinearLayout topLeft = new LinearLayout(ctx);
        topLeft.setOrientation(LinearLayout.VERTICAL);
        topLeft.setPadding(MenuUiHelper.dp(ctx, 22), MenuUiHelper.dp(ctx, 16), 0, 0);
        topLeft.addView(MenuUiHelper.label(ctx, "FRONTLINE: MOBILE OPS", R.color.accent_amber, 24, true));
        topLeft.addView(MenuUiHelper.label(ctx,
                d.playerName + "  |  LVL " + d.getLevel() + "  |  " + d.credits + " CR",
                R.color.text_secondary, 12, true));
        root.addView(topLeft, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.START));

        // Left action column
        LinearLayout leftCol = new LinearLayout(ctx);
        leftCol.setOrientation(LinearLayout.VERTICAL);
        int bw = MenuUiHelper.dp(ctx, 195);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(bw, MenuUiHelper.dp(ctx, 48));
        lp.bottomMargin = MenuUiHelper.dp(ctx, 8);

        Button play = MenuUiHelper.primaryButton(ctx, "PLAY OFFLINE", () -> { actions.onClickSound(); showModeSelect(); });
        Button hosted = MenuUiHelper.secondaryButton(ctx, "HOSTED SERVER", () -> { actions.onClickSound(); showHostedServerScreen(); });
        Button mp = MenuUiHelper.secondaryButton(ctx, "LOCAL MULTIPLAYER", () -> { actions.onClickSound(); showMultiplayerBrowser(); });
        Button shop = MenuUiHelper.secondaryButton(ctx, "ARMORY SHOP", () -> { actions.onClickSound(); showArmoryShopScreen(); });
        Button load = MenuUiHelper.secondaryButton(ctx, "LOADOUT", () -> { actions.onClickSound(); showLoadoutScreen(); });
        Button ops = MenuUiHelper.secondaryButton(ctx, "OPERATORS", () -> { actions.onClickSound(); showOperatorScreen(); });
        Button train = MenuUiHelper.secondaryButton(ctx, "TRAINING & TUTORIAL", () -> {
            actions.onClickSound();
            actions.onStartOfflineMatch(MapId.COASTAL_TOWN, LightingVariant.DAYLIGHT, GameMode.TRAINING_RANGE, 10, BotDifficulty.RECRUIT, 1, true);
        });
        leftCol.addView(play, lp);
        leftCol.addView(hosted, lp);
        leftCol.addView(mp, lp);
        leftCol.addView(shop, lp);
        leftCol.addView(load, lp);
        leftCol.addView(ops, lp);
        leftCol.addView(train, lp);

        FrameLayout.LayoutParams leftLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.START);
        leftLp.leftMargin = MenuUiHelper.dp(ctx, 22);
        leftLp.bottomMargin = MenuUiHelper.dp(ctx, 18);
        root.addView(leftCol, leftLp);

        // Right quick nav bar
        LinearLayout topRight = new LinearLayout(ctx);
        topRight.setOrientation(LinearLayout.HORIZONTAL);
        topRight.setPadding(0, MenuUiHelper.dp(ctx, 14), MenuUiHelper.dp(ctx, 18), 0);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, MenuUiHelper.dp(ctx, 48));
        rlp.leftMargin = MenuUiHelper.dp(ctx, 8);

        topRight.addView(MenuUiHelper.secondaryButton(ctx, "MISSIONS", () -> { actions.onClickSound(); showMissionsScreen(); }), rlp);
        topRight.addView(MenuUiHelper.secondaryButton(ctx, "PROFILE", () -> { actions.onClickSound(); showProfileScreen(); }), rlp);
        topRight.addView(MenuUiHelper.secondaryButton(ctx, "SETTINGS", () -> { actions.onClickSound(); showSettingsScreen(false); }), rlp);
        topRight.addView(MenuUiHelper.secondaryButton(ctx, "CREDITS", () -> { actions.onClickSound(); showCredits(); }), rlp);
        root.addView(topRight, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.END));

        // Bottom-right quick deploy card
        LinearLayout deployCard = MenuUiHelper.card(ctx, true, null);
        deployCard.addView(MenuUiHelper.label(ctx, "CURRENT OPERATION", R.color.accent_cyan, 10, true));
        deployCard.addView(MenuUiHelper.label(ctx, selMap.displayName + " • " + selMode.title, R.color.text_primary, 13, true));
        Button quick = MenuUiHelper.primaryButton(ctx, "QUICK DEPLOY", () -> {
            actions.onClickSound();
            actions.onStartOfflineMatch(selMap, selLight, selMode, selMinutes, selDiff, selTeamSize, false);
        });
        LinearLayout.LayoutParams qlp = new LinearLayout.LayoutParams(MenuUiHelper.dp(ctx, 180), MenuUiHelper.dp(ctx, 48));
        qlp.topMargin = MenuUiHelper.dp(ctx, 8);
        deployCard.addView(quick, qlp);

        FrameLayout.LayoutParams brLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.END);
        brLp.rightMargin = MenuUiHelper.dp(ctx, 20);
        brLp.bottomMargin = MenuUiHelper.dp(ctx, 18);
        root.addView(deployCard, brLp);

        show(root);
    }

    public void showModeSelect() {
        LinearLayout panel = MenuUiHelper.createPanelContainer(ctx, "PLAY MODE & MAP SETUP", this::showMainMenu);
        LinearLayout content = new LinearLayout(ctx);
        content.setOrientation(LinearLayout.VERTICAL);

        // Quick-join hosted Node.js server right from Deploy screen
        content.addView(ServerMenuScreens.buildDeployServerBar(ctx, actions.getSave(), actions, this::showHostedServerScreen));

        content.addView(MenuUiHelper.label(ctx, "GAME MODE", R.color.accent_cyan, 12, true));
        LinearLayout modesRow = new LinearLayout(ctx);
        modesRow.setOrientation(LinearLayout.HORIZONTAL);
        GameMode[] offlineModes = {GameMode.TEAM_ELIMINATION, GameMode.CAPTURE_POINTS, GameMode.HOLD_ZONE, GameMode.ESCORT, GameMode.SURVIVAL, GameMode.FREE_FOR_ALL};
        for (GameMode gm : offlineModes) {
            LinearLayout c = MenuUiHelper.card(ctx, gm == selMode, () -> {
                actions.onClickSound(); selMode = gm; selMinutes = gm.defaultMinutes; showModeSelect();
            });
            c.addView(MenuUiHelper.label(ctx, gm.title, R.color.text_primary, 11, true));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.rightMargin = MenuUiHelper.dp(ctx, 6);
            modesRow.addView(c, lp);
        }
        MenuUiHelper.addMarginBottom(ctx, modesRow, 10);
        content.addView(modesRow);

        content.addView(MenuUiHelper.label(ctx, "MAP LOCATION", R.color.accent_cyan, 12, true));
        LinearLayout mapsRow = new LinearLayout(ctx);
        mapsRow.setOrientation(LinearLayout.HORIZONTAL);
        for (MapId mid : MapId.values()) {
            LinearLayout c = MenuUiHelper.card(ctx, mid == selMap, () -> {
                actions.onClickSound(); selMap = mid; selLight = mid.defaultLighting; showModeSelect();
            });
            c.addView(MenuUiHelper.label(ctx, mid.displayName, R.color.text_primary, 11, true));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.rightMargin = MenuUiHelper.dp(ctx, 6);
            mapsRow.addView(c, lp);
        }
        MenuUiHelper.addMarginBottom(ctx, mapsRow, 10);
        content.addView(mapsRow);

        content.addView(MenuUiHelper.label(ctx, "LIGHTING & WEATHER", R.color.accent_cyan, 12, true));
        LinearLayout lightRow = new LinearLayout(ctx);
        lightRow.setOrientation(LinearLayout.HORIZONTAL);
        for (LightingVariant lv : LightingVariant.values()) {
            Button b = selLight == lv
                    ? MenuUiHelper.primaryButton(ctx, lv.label, () -> {})
                    : MenuUiHelper.secondaryButton(ctx, lv.label, () -> { actions.onClickSound(); selLight = lv; showModeSelect(); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, MenuUiHelper.dp(ctx, 48), 1f);
            lp.rightMargin = MenuUiHelper.dp(ctx, 6);
            lightRow.addView(b, lp);
        }
        MenuUiHelper.addMarginBottom(ctx, lightRow, 10);
        content.addView(lightRow);

        content.addView(MenuUiHelper.label(ctx, "BOT DIFFICULTY", R.color.accent_cyan, 12, true));
        LinearLayout diffRow = new LinearLayout(ctx);
        diffRow.setOrientation(LinearLayout.HORIZONTAL);
        for (BotDifficulty bd : BotDifficulty.values()) {
            Button b = selDiff == bd
                    ? MenuUiHelper.primaryButton(ctx, bd.label, () -> {})
                    : MenuUiHelper.secondaryButton(ctx, bd.label, () -> { actions.onClickSound(); selDiff = bd; showModeSelect(); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, MenuUiHelper.dp(ctx, 48), 1f);
            lp.rightMargin = MenuUiHelper.dp(ctx, 6);
            diffRow.addView(b, lp);
        }
        MenuUiHelper.addMarginBottom(ctx, diffRow, 10);
        content.addView(diffRow);

        content.addView(MenuUiHelper.addSliderRow(ctx, "Match Length (min)", 8, selMinutes, "m", v -> selMinutes = Math.max(1, v)));
        content.addView(MenuUiHelper.addSliderRow(ctx, "Team Size", 4, selTeamSize, "v" + selTeamSize, v -> selTeamSize = Math.max(1, v)));

        panel.addView(MenuUiHelper.wrapScroll(ctx, content), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        Button deploy = MenuUiHelper.primaryButton(ctx, "DEPLOY TO " + selMap.displayName.toUpperCase(Locale.US), () -> {
            actions.onClickSound();
            actions.onStartOfflineMatch(selMap, selLight, selMode, Math.max(1, selMinutes), selDiff, Math.max(1, selTeamSize), false);
        });
        panel.addView(deploy, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, MenuUiHelper.dp(ctx, 50)));
        show(panel);
    }

    public void showMultiplayerBrowser() {
        actions.onScanLanRooms();
        LinearLayout panel = MenuUiHelper.createPanelContainer(ctx, "LOCAL MULTIPLAYER (LAN / HOTSPOT)", this::showMainMenu);

        LinearLayout topActions = new LinearLayout(ctx);
        topActions.setOrientation(LinearLayout.HORIZONTAL);
        topActions.addView(MenuUiHelper.label(ctx, "My LAN IP: " + LanUtils.getLocalIpv4() + "  ", R.color.accent_cyan, 12, true));
        Button refresh = MenuUiHelper.secondaryButton(ctx, "SCAN LAN", () -> { actions.onClickSound(); actions.onScanLanRooms(); showMultiplayerBrowser(); });
        Button hostedBtn = MenuUiHelper.secondaryButton(ctx, "HOSTED IP", () -> { actions.onClickSound(); showHostedServerScreen(); });
        Button create = MenuUiHelper.primaryButton(ctx, "CREATE ROOM", () -> { actions.onClickSound(); showCreateRoomScreen(); });
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, MenuUiHelper.dp(ctx, 48));
        rlp.leftMargin = MenuUiHelper.dp(ctx, 8);
        topActions.addView(refresh, rlp);
        topActions.addView(hostedBtn, rlp);
        topActions.addView(create, rlp);
        panel.addView(topActions);

        // Manual IP fallback row
        LinearLayout ipRow = new LinearLayout(ctx);
        ipRow.setOrientation(LinearLayout.HORIZONTAL);
        ipRow.setPadding(0, MenuUiHelper.dp(ctx, 8), 0, MenuUiHelper.dp(ctx, 8));
        EditText ipInput = new EditText(ctx);
        ipInput.setHint("Host IP (e.g. 192.168.43.1)");
        ipInput.setTextColor(ctx.getColor(R.color.text_primary));
        ipInput.setHintTextColor(ctx.getColor(R.color.text_muted));
        ipInput.setBackgroundResource(R.drawable.bg_card);
        ipInput.setPadding(MenuUiHelper.dp(ctx, 10), MenuUiHelper.dp(ctx, 8), MenuUiHelper.dp(ctx, 10), MenuUiHelper.dp(ctx, 8));
        ipRow.addView(ipInput, new LinearLayout.LayoutParams(0, MenuUiHelper.dp(ctx, 48), 1f));

        EditText codeInput = new EditText(ctx);
        codeInput.setHint("Code");
        codeInput.setTextColor(ctx.getColor(R.color.text_primary));
        codeInput.setHintTextColor(ctx.getColor(R.color.text_muted));
        codeInput.setBackgroundResource(R.drawable.bg_card);
        codeInput.setPadding(MenuUiHelper.dp(ctx, 10), MenuUiHelper.dp(ctx, 8), MenuUiHelper.dp(ctx, 10), MenuUiHelper.dp(ctx, 8));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(MenuUiHelper.dp(ctx, 90), MenuUiHelper.dp(ctx, 48));
        clp.leftMargin = MenuUiHelper.dp(ctx, 8);
        ipRow.addView(codeInput, clp);

        Button joinIp = MenuUiHelper.secondaryButton(ctx, "JOIN IP", () -> {
            actions.onClickSound();
            actions.onJoinLanRoom(ipInput.getText().toString().trim(), codeInput.getText().toString().trim());
        });
        LinearLayout.LayoutParams jlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, MenuUiHelper.dp(ctx, 48));
        jlp.leftMargin = MenuUiHelper.dp(ctx, 8);
        ipRow.addView(joinIp, jlp);
        panel.addView(ipRow);

        // Discovered rooms list
        LinearLayout list = new LinearLayout(ctx);
        list.setOrientation(LinearLayout.VERTICAL);
        List<RoomInfo> rooms = actions.getLanRooms();
        if (rooms.isEmpty()) {
            TextView empty = MenuUiHelper.label(ctx, ctx.getString(R.string.empty_rooms), R.color.text_secondary, 13, false);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(0, MenuUiHelper.dp(ctx, 30), 0, 0);
            list.addView(empty);
        } else {
            for (RoomInfo r : rooms) {
                LinearLayout row = MenuUiHelper.card(ctx, false, () -> {
                    actions.onClickSound();
                    actions.onJoinLanRoom(r.hostIp, r.roomCode);
                });
                row.addView(MenuUiHelper.label(ctx,
                        r.roomName + "  [" + r.mode.title + " • " + r.mapId.displayName + "]",
                        R.color.text_primary, 14, true));
                row.addView(MenuUiHelper.label(ctx,
                        "Host: " + r.hostName + " (" + r.hostIp + ")  |  Players: " + r.playerCount + "/" + r.maxPlayers + "  |  " + r.pingMs + " ms",
                        R.color.accent_cyan, 11, false));
                MenuUiHelper.addMarginBottom(ctx, row, 8);
                list.addView(row);
            }
        }
        panel.addView(MenuUiHelper.wrapScroll(ctx, list), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        show(panel);
    }

    public void showCreateRoomScreen() {
        LinearLayout panel = MenuUiHelper.createPanelContainer(ctx, "CREATE LOCAL LAN ROOM", this::showMultiplayerBrowser);
        LinearLayout content = new LinearLayout(ctx);
        content.setOrientation(LinearLayout.VERTICAL);

        EditText roomName = new EditText(ctx);
        roomName.setText(actions.getSave().playerName + "'s Squad");
        roomName.setTextColor(ctx.getColor(R.color.text_primary));
        roomName.setBackgroundResource(R.drawable.bg_card);
        roomName.setPadding(MenuUiHelper.dp(ctx, 12), MenuUiHelper.dp(ctx, 10), MenuUiHelper.dp(ctx, 12), MenuUiHelper.dp(ctx, 10));
        MenuUiHelper.addMarginBottom(ctx, roomName, 8);
        content.addView(roomName);

        EditText roomCode = new EditText(ctx);
        roomCode.setHint("Optional room code (blank = open)");
        roomCode.setTextColor(ctx.getColor(R.color.text_primary));
        roomCode.setHintTextColor(ctx.getColor(R.color.text_muted));
        roomCode.setBackgroundResource(R.drawable.bg_card);
        roomCode.setPadding(MenuUiHelper.dp(ctx, 12), MenuUiHelper.dp(ctx, 10), MenuUiHelper.dp(ctx, 12), MenuUiHelper.dp(ctx, 10));
        MenuUiHelper.addMarginBottom(ctx, roomCode, 10);
        content.addView(roomCode);

        content.addView(MenuUiHelper.label(ctx, "MULTIPLAYER MODE", R.color.accent_cyan, 12, true));
        LinearLayout mRow = new LinearLayout(ctx);
        mRow.setOrientation(LinearLayout.HORIZONTAL);
        GameMode[] mpModes = {GameMode.DUEL_1V1, GameMode.TEAM_2V2, GameMode.TEAM_3V3, GameMode.FREE_FOR_ALL, GameMode.COOP_SURVIVAL};
        for (GameMode gm : mpModes) {
            Button b = selMode == gm
                    ? MenuUiHelper.primaryButton(ctx, gm.title, () -> {})
                    : MenuUiHelper.secondaryButton(ctx, gm.title, () -> { actions.onClickSound(); selMode = gm; showCreateRoomScreen(); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, MenuUiHelper.dp(ctx, 48), 1f);
            lp.rightMargin = MenuUiHelper.dp(ctx, 6);
            mRow.addView(b, lp);
        }
        MenuUiHelper.addMarginBottom(ctx, mRow, 10);
        content.addView(mRow);

        content.addView(MenuUiHelper.addSliderRow(ctx, "Bot Backfill", 6, 2, " bots", v -> selTeamSize = v));
        content.addView(MenuUiHelper.addSliderRow(ctx, "Match Minutes", 8, selMinutes, "m", v -> selMinutes = Math.max(1, v)));

        panel.addView(MenuUiHelper.wrapScroll(ctx, content), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        panel.addView(MenuUiHelper.primaryButton(ctx, "START HOSTING", () -> {
            actions.onClickSound();
            actions.onCreateLanRoom(roomName.getText().toString().trim(), roomCode.getText().toString().trim(),
                    selMap, selMode, Math.max(1, selMinutes), selTeamSize);
        }));
        show(panel);
    }

    public void showLobby() {
        LinearLayout panel = MenuUiHelper.createPanelContainer(ctx, "LAN LOBBY", () -> {
            actions.onLeaveLobby(); showMultiplayerBrowser();
        });
        panel.addView(MenuUiHelper.label(ctx, actions.getLobbyStatus(), R.color.accent_cyan, 12, true));

        LinearLayout list = new LinearLayout(ctx);
        list.setOrientation(LinearLayout.VERTICAL);
        for (GameHost.LobbyPlayer lp : actions.getLobbyPlayers()) {
            LinearLayout row = MenuUiHelper.card(ctx, lp.ready, null);
            String teamTxt = lp.team == 0 ? "ALPHA" : "BRAVO";
            String roleTxt = lp.isHost ? " [HOST]" : (lp.ready ? " [READY]" : " [WAITING]");
            row.addView(MenuUiHelper.label(ctx, lp.name + "  •  " + teamTxt + roleTxt,
                    lp.team == 0 ? R.color.team_alpha : R.color.team_bravo, 14, true));
            MenuUiHelper.addMarginBottom(ctx, row, 6);
            list.addView(row);
        }
        panel.addView(MenuUiHelper.wrapScroll(ctx, list), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout btns = new LinearLayout(ctx);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0, MenuUiHelper.dp(ctx, 48), 1f);
        blp.rightMargin = MenuUiHelper.dp(ctx, 8);
        btns.addView(MenuUiHelper.secondaryButton(ctx, "SWAP TEAM", () -> { actions.onClickSound(); actions.onSwapTeam(); }), blp);
        if (actions.isLobbyHost()) {
            btns.addView(MenuUiHelper.primaryButton(ctx, "START MATCH", () -> { actions.onClickSound(); actions.onHostStartMatch(); }),
                    new LinearLayout.LayoutParams(0, MenuUiHelper.dp(ctx, 48), 1f));
        } else {
            btns.addView(MenuUiHelper.primaryButton(ctx, actions.isLobbyReady() ? "UNREADY" : "READY UP",
                    () -> { actions.onClickSound(); actions.onToggleReady(); }),
                    new LinearLayout.LayoutParams(0, MenuUiHelper.dp(ctx, 48), 1f));
        }
        panel.addView(btns);
        show(panel);
    }

    public void showHostedServerScreen() {
        show(ServerMenuScreens.buildHostedServerScreen(ctx, actions, this::showMainMenu));
    }

    public void showDedicatedWaitingRoom() {
        DedicatedServerClient dc = actions.getDedicatedClient();
        if (dc == null || !dc.isConnected()) {
            showHostedServerScreen();
            return;
        }
        show(ServerMenuScreens.buildWaitingRoomScreen(ctx, dc, actions, () -> {
            actions.onClickSound();
            actions.onLeaveDedicatedServer();
            showHostedServerScreen();
        }));
    }

    public void showOperatorScreen() {
        SaveData d = actions.getSave();
        LinearLayout panel = MenuUiHelper.createPanelContainer(ctx, "OPERATORS & OUTFITS", this::showMainMenu);
        LinearLayout content = new LinearLayout(ctx);
        content.setOrientation(LinearLayout.VERTICAL);

        content.addView(MenuUiHelper.label(ctx, "SELECT OPERATIVE", R.color.accent_cyan, 12, true));
        for (CharacterDef c : CharacterDef.getAll()) {
            LinearLayout card = MenuUiHelper.card(ctx, c.id.equals(d.selectedCharacterId), () -> {
                actions.onClickSound();
                d.selectedCharacterId = c.id;
                actions.onLoadoutChanged();
                showOperatorScreen();
            });
            card.addView(MenuUiHelper.label(ctx, c.callsign + " — " + c.fullName, R.color.text_primary, 14, true));
            card.addView(MenuUiHelper.label(ctx, c.role, R.color.text_secondary, 11, false));
            MenuUiHelper.addMarginBottom(ctx, card, 6);
            content.addView(card);
        }

        content.addView(MenuUiHelper.label(ctx, "COSMETIC OUTFIT (" + d.credits + " CR)", R.color.accent_cyan, 12, true));
        LinearLayout skinRow = new LinearLayout(ctx);
        skinRow.setOrientation(LinearLayout.HORIZONTAL);
        for (OutfitSkin s : OutfitSkin.getAll()) {
            boolean unlocked = d.unlockedCosmetics.contains(s.id) || s.unlockCost == 0;
            String lbl = unlocked ? s.name : (s.name + " (" + s.unlockCost + ")");
            LinearLayout card = MenuUiHelper.card(ctx, s.id.equals(d.selectedOutfitSkinId), () -> {
                actions.onClickSound();
                if (unlocked) {
                    d.selectedOutfitSkinId = s.id;
                    actions.onLoadoutChanged();
                } else if (d.credits >= s.unlockCost) {
                    d.credits -= s.unlockCost;
                    d.unlockedCosmetics.add(s.id);
                    d.selectedOutfitSkinId = s.id;
                    actions.onLoadoutChanged();
                }
                showOperatorScreen();
            });
            card.addView(MenuUiHelper.label(ctx, lbl, unlocked ? R.color.text_primary : R.color.accent_amber, 10, true));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.rightMargin = MenuUiHelper.dp(ctx, 4);
            skinRow.addView(card, lp);
        }
        content.addView(skinRow);

        panel.addView(MenuUiHelper.wrapScroll(ctx, content), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        show(panel);
    }

    public void showLoadoutScreen() {
        SaveData d = actions.getSave();
        LinearLayout panel = MenuUiHelper.createPanelContainer(ctx, "EQUIPMENT & LOADOUT", this::showMainMenu);
        LinearLayout content = new LinearLayout(ctx);
        content.setOrientation(LinearLayout.VERTICAL);

        content.addView(MenuUiHelper.label(ctx, "PRIMARY WEAPON  (" + d.credits + " CR)", R.color.accent_cyan, 12, true));
        for (WeaponDef w : WeaponCatalog.getPrimaries()) {
            int price = WeaponCatalog.getArmoryPrice(w.id);
            boolean owned = price == 0 || d.unlockedWeapons.contains(w.id);
            boolean sel = w.id.equals(d.primaryWeaponId);
            LinearLayout card = MenuUiHelper.card(ctx, sel, () -> {
                actions.onClickSound();
                if (owned) {
                    d.primaryWeaponId = w.id;
                    actions.onLoadoutChanged();
                } else if (d.credits >= price) {
                    d.credits -= price;
                    d.unlockedWeapons.add(w.id);
                    d.primaryWeaponId = w.id;
                    actions.onLoadoutChanged();
                }
                showLoadoutScreen();
            });
            int lvl = d.getWeaponMasteryLevel(w.id);
            String badge = sel ? "EQUIPPED" : (owned ? "OWNED • LVL " + lvl : "BUY " + price + " CR");
            card.addView(MenuUiHelper.label(ctx, w.name + "  [" + w.weaponClass + " • " + badge + "]",
                    sel ? R.color.accent_amber : (owned ? R.color.text_primary : R.color.accent_cyan), 13, true));
            card.addView(MenuUiHelper.label(ctx, w.role + " | DMG " + (int) w.damage + " | MAG " + w.magSize + " | RLD " + w.reloadTimeSec + "s",
                    R.color.text_secondary, 11, false));
            card.addView(MenuUiHelper.statBar(ctx, (int) Math.min(100, w.damage * 1.15f), owned ? 0xFFFFB300 : 0xFF00D4FF));
            MenuUiHelper.addMarginBottom(ctx, card, 6);
            content.addView(card);
        }

        content.addView(MenuUiHelper.label(ctx, "ATTACHMENT", R.color.accent_cyan, 12, true));
        LinearLayout aRow = new LinearLayout(ctx);
        aRow.setOrientation(LinearLayout.HORIZONTAL);
        for (AttachmentDef a : WeaponCatalog.getAttachments()) {
            Button b = a.id.equals(d.selectedAttachmentId)
                    ? MenuUiHelper.primaryButton(ctx, a.name, () -> {})
                    : MenuUiHelper.secondaryButton(ctx, a.name, () -> {
                        actions.onClickSound(); d.selectedAttachmentId = a.id; actions.onLoadoutChanged(); showLoadoutScreen();
                    });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, MenuUiHelper.dp(ctx, 48), 1f);
            lp.rightMargin = MenuUiHelper.dp(ctx, 4);
            aRow.addView(b, lp);
        }
        MenuUiHelper.addMarginBottom(ctx, aRow, 8);
        content.addView(aRow);

        content.addView(MenuUiHelper.label(ctx, "TACTICAL EQUIPMENT", R.color.accent_cyan, 12, true));
        LinearLayout eRow = new LinearLayout(ctx);
        eRow.setOrientation(LinearLayout.HORIZONTAL);
        for (EquipmentDef eq : WeaponCatalog.getEquipments()) {
            Button b = eq.id.equals(d.selectedEquipmentId)
                    ? MenuUiHelper.primaryButton(ctx, eq.name, () -> {})
                    : MenuUiHelper.secondaryButton(ctx, eq.name, () -> {
                        actions.onClickSound(); d.selectedEquipmentId = eq.id; actions.onLoadoutChanged(); showLoadoutScreen();
                    });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, MenuUiHelper.dp(ctx, 48), 1f);
            lp.rightMargin = MenuUiHelper.dp(ctx, 4);
            eRow.addView(b, lp);
        }
        MenuUiHelper.addMarginBottom(ctx, eRow, 8);
        content.addView(eRow);

        content.addView(MenuUiHelper.label(ctx, "WEAPON SKIN (" + d.credits + " CR)", R.color.accent_cyan, 12, true));
        LinearLayout sRow = new LinearLayout(ctx);
        sRow.setOrientation(LinearLayout.HORIZONTAL);
        for (WeaponSkin ws : WeaponCatalog.getSkins()) {
            boolean unlocked = d.unlockedCosmetics.contains(ws.id) || ws.unlockCost == 0;
            Button b = ws.id.equals(d.selectedWeaponSkinId)
                    ? MenuUiHelper.primaryButton(ctx, ws.name, () -> {})
                    : MenuUiHelper.secondaryButton(ctx, unlocked ? ws.name : ws.name + " " + ws.unlockCost, () -> {
                        actions.onClickSound();
                        if (unlocked) {
                            d.selectedWeaponSkinId = ws.id; actions.onLoadoutChanged();
                        } else if (d.credits >= ws.unlockCost) {
                            d.credits -= ws.unlockCost; d.unlockedCosmetics.add(ws.id); d.selectedWeaponSkinId = ws.id; actions.onLoadoutChanged();
                        }
                        showLoadoutScreen();
                    });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, MenuUiHelper.dp(ctx, 48), 1f);
            lp.rightMargin = MenuUiHelper.dp(ctx, 4);
            sRow.addView(b, lp);
        }
        content.addView(sRow);

        panel.addView(MenuUiHelper.wrapScroll(ctx, content), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        show(panel);
    }

    public void showPauseMenu() {
        LinearLayout panel = MenuUiHelper.createPanelContainer(ctx, "MATCH PAUSED", actions::onResumeMatch);
        panel.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MenuUiHelper.dp(ctx, 280), MenuUiHelper.dp(ctx, 48));
        lp.bottomMargin = MenuUiHelper.dp(ctx, 8);

        col.addView(MenuUiHelper.primaryButton(ctx, "RESUME MATCH", () -> { actions.onClickSound(); actions.onResumeMatch(); }), lp);
        col.addView(MenuUiHelper.secondaryButton(ctx, "TACTICAL SHOP ($" + actions.getMatchCash() + ")", () -> { actions.onClickSound(); showInMatchShopScreen(); }), lp);
        col.addView(MenuUiHelper.secondaryButton(ctx, "SETTINGS", () -> { actions.onClickSound(); showSettingsScreen(true); }), lp);

        col.addView(MenuUiHelper.label(ctx, "SQUAD BOT COMMANDS", R.color.accent_cyan, 11, true));
        LinearLayout sq = new LinearLayout(ctx);
        sq.setOrientation(LinearLayout.HORIZONTAL);
        for (BotController.SquadCommand sc : BotController.SquadCommand.values()) {
            Button b = MenuUiHelper.secondaryButton(ctx, sc.name(), () -> {
                actions.onClickSound(); actions.onSquadCommand(sc); actions.onResumeMatch();
            });
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0, MenuUiHelper.dp(ctx, 48), 1f);
            slp.rightMargin = MenuUiHelper.dp(ctx, 4);
            sq.addView(b, slp);
        }
        MenuUiHelper.addMarginBottom(ctx, sq, 10);
        col.addView(sq);

        DedicatedServerClient dc = actions.getDedicatedClient();
        if (dc != null && dc.isConnected() && dc.isAdmin()) {
            col.addView(MenuUiHelper.secondaryButton(ctx, "RETURN ALL TO WAITING ROOM", () -> {
                actions.onClickSound();
                dc.adminReturnLobby();
            }), lp);
        }
        col.addView(MenuUiHelper.dangerButton(ctx, "LEAVE MATCH", () -> { actions.onClickSound(); actions.onLeaveMatch(); }), lp);
        panel.addView(col);
        show(panel);
    }

    public void showResultsScreen(GameHudSnapshot snap, int xpEarned, int crEarned) {
        LinearLayout panel = MenuUiHelper.createPanelContainer(ctx,
                snap.playerWon ? "VICTORY — OPERATION COMPLETE" : "DEFEAT — REGROUP", null);
        panel.addView(MenuUiHelper.label(ctx,
                "SCORE " + snap.alphaScore + " - " + snap.bravoScore + "   |   +" + xpEarned + " XP   |   +" + crEarned + " CR",
                snap.playerWon ? R.color.accent_green : R.color.accent_red, 14, true));

        LinearLayout board = new LinearLayout(ctx);
        board.setOrientation(LinearLayout.VERTICAL);
        for (GameHudSnapshot.ScoreboardRow r : snap.scoreboard) {
            LinearLayout row = MenuUiHelper.card(ctx, r.isLocal, null);
            row.addView(MenuUiHelper.label(ctx,
                    String.format(Locale.US, "%-16s  |  K %d  D %d  OBJ %d  |  %d PTS",
                            r.name, r.kills, r.deaths, r.objectives, r.score),
                    r.team == 0 ? R.color.team_alpha : R.color.team_bravo, 12, r.isLocal));
            MenuUiHelper.addMarginBottom(ctx, row, 4);
            board.addView(row);
        }
        panel.addView(MenuUiHelper.wrapScroll(ctx, board), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout btns = new LinearLayout(ctx);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0, MenuUiHelper.dp(ctx, 48), 1f);
        blp.rightMargin = MenuUiHelper.dp(ctx, 8);
        btns.addView(MenuUiHelper.secondaryButton(ctx, "MAIN MENU", () -> { actions.onClickSound(); actions.onLeaveMatch(); }), blp);
        btns.addView(MenuUiHelper.secondaryButton(ctx, "MAP VOTE", () -> { actions.onClickSound(); showMapVote(); }), blp);
        btns.addView(MenuUiHelper.primaryButton(ctx, "REMATCH", () -> {
            actions.onClickSound();
            actions.onStartOfflineMatch(selMap, selLight, selMode, selMinutes, selDiff, selTeamSize, false);
        }), new LinearLayout.LayoutParams(0, MenuUiHelper.dp(ctx, 48), 1f));
        panel.addView(btns);
        show(panel);
    }

    public void showMapVote() {
        LinearLayout panel = MenuUiHelper.createPanelContainer(ctx, "VOTE NEXT MAP", this::showMainMenu);
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        MapId[] options = {MapId.COASTAL_TOWN, MapId.INDUSTRIAL, MapId.URBAN_DISTRICT};
        for (MapId m : options) {
            boolean picked = votedMapOrdinal == m.ordinal();
            LinearLayout card = MenuUiHelper.card(ctx, picked, () -> {
                actions.onClickSound();
                votedMapOrdinal = m.ordinal();
                selMap = m;
                selLight = m.defaultLighting;
                showMapVote();
            });
            card.addView(MenuUiHelper.label(ctx, m.displayName, R.color.accent_amber, 14, true));
            card.addView(MenuUiHelper.label(ctx, m.description, R.color.text_secondary, 11, false));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.rightMargin = MenuUiHelper.dp(ctx, 8);
            row.addView(card, lp);
        }
        panel.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        panel.addView(MenuUiHelper.primaryButton(ctx, "DEPLOY TO " + selMap.displayName.toUpperCase(Locale.US), () -> {
            actions.onClickSound();
            actions.onStartOfflineMatch(selMap, selLight, selMode, selMinutes, selDiff, selTeamSize, false);
        }));
        show(panel);
    }

    public void showMissionsScreen() {
        SaveData d = actions.getSave();
        LinearLayout panel = MenuUiHelper.createPanelContainer(ctx, "MISSIONS & ACHIEVEMENTS", this::showMainMenu);
        LinearLayout content = new LinearLayout(ctx);
        content.setOrientation(LinearLayout.VERTICAL);

        for (MissionCatalog.MissionDef m : MissionCatalog.getMissions()) {
            int prog = Math.min(m.goal, d.getMissionProgress(m.id));
            boolean done = prog >= m.goal;
            boolean claimed = d.claimedMissions.contains(m.id);
            LinearLayout card = MenuUiHelper.card(ctx, done && !claimed, null);
            card.addView(MenuUiHelper.label(ctx, (m.weekly ? "[WEEKLY] " : "[DAILY] ") + m.title + " (" + prog + "/" + m.goal + ")",
                    R.color.text_primary, 13, true));
            card.addView(MenuUiHelper.label(ctx, "Reward: " + m.rewardXp + " XP, " + m.rewardCredits + " CR",
                    R.color.text_secondary, 11, false));
            if (done && !claimed) {
                Button claim = MenuUiHelper.primaryButton(ctx, "CLAIM REWARD", () -> {
                    actions.onClickSound();
                    d.claimedMissions.add(m.id);
                    d.xp += m.rewardXp;
                    d.credits += m.rewardCredits;
                    actions.onSaveDataChanged();
                    showMissionsScreen();
                });
                card.addView(claim);
            }
            MenuUiHelper.addMarginBottom(ctx, card, 6);
            content.addView(card);
        }

        content.addView(MenuUiHelper.label(ctx, "ACHIEVEMENTS", R.color.accent_cyan, 12, true));
        for (MissionCatalog.AchievementDef a : MissionCatalog.getAchievements()) {
            boolean unlocked = d.unlockedAchievements.contains(a.id);
            LinearLayout card = MenuUiHelper.card(ctx, unlocked, null);
            card.addView(MenuUiHelper.label(ctx, (unlocked ? "[UNLOCKED] " : "[LOCKED] ") + a.title,
                    unlocked ? R.color.accent_green : R.color.text_muted, 12, true));
            card.addView(MenuUiHelper.label(ctx, a.description, R.color.text_secondary, 11, false));
            MenuUiHelper.addMarginBottom(ctx, card, 4);
            content.addView(card);
        }

        panel.addView(MenuUiHelper.wrapScroll(ctx, content), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        show(panel);
    }

    public void showProfileScreen() {
        SaveData d = actions.getSave();
        LinearLayout panel = MenuUiHelper.createPanelContainer(ctx, "PLAYER PROFILE & STATS", this::showMainMenu);
        LinearLayout content = new LinearLayout(ctx);
        content.setOrientation(LinearLayout.VERTICAL);

        LinearLayout nameRow = new LinearLayout(ctx);
        nameRow.setOrientation(LinearLayout.HORIZONTAL);
        EditText nameEt = new EditText(ctx);
        nameEt.setText(d.playerName);
        nameEt.setTextColor(ctx.getColor(R.color.text_primary));
        nameEt.setBackgroundResource(R.drawable.bg_card);
        nameEt.setPadding(MenuUiHelper.dp(ctx, 10), MenuUiHelper.dp(ctx, 8), MenuUiHelper.dp(ctx, 10), MenuUiHelper.dp(ctx, 8));
        nameRow.addView(nameEt, new LinearLayout.LayoutParams(0, MenuUiHelper.dp(ctx, 48), 1f));
        Button saveName = MenuUiHelper.primaryButton(ctx, "SAVE CALLSIGN", () -> {
            actions.onClickSound();
            String nm = nameEt.getText().toString().trim();
            if (!nm.isEmpty()) {
                d.playerName = nm.substring(0, Math.min(18, nm.length()));
                actions.onSaveDataChanged();
                showProfileScreen();
            }
        });
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, MenuUiHelper.dp(ctx, 48));
        slp.leftMargin = MenuUiHelper.dp(ctx, 8);
        nameRow.addView(saveName, slp);
        MenuUiHelper.addMarginBottom(ctx, nameRow, 10);
        content.addView(nameRow);

        String stats = String.format(Locale.US,
                "Level: %d (%d XP)\nCredits: %d CR\nMatches Played: %d  |  Wins: %d\nKills: %d  |  Deaths: %d  |  K/D: %.2f\nAccuracy: %.1f%%\nObjectives Secured: %d\nBest Survival Wave: %d",
                d.getLevel(), d.xp, d.credits, d.matchesPlayed, d.matchesWon,
                d.totalKills, d.totalDeaths, d.getKdRatio(), d.getAccuracyPct(),
                d.totalObjectives, d.bestSurvivalWave);
        LinearLayout card = MenuUiHelper.card(ctx, true, null);
        card.addView(MenuUiHelper.label(ctx, stats, R.color.text_primary, 13, false));
        content.addView(card);

        panel.addView(MenuUiHelper.wrapScroll(ctx, content), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        show(panel);
    }

    public void showHudEditorScreen(boolean returnToPause) {
        GameSettings s = actions.getSave().settings;
        HudLayoutEditorOverlay editor = new HudLayoutEditorOverlay(ctx, container, s, new HudLayoutEditorOverlay.Callbacks() {
            @Override public void onLayoutSaved() {
                actions.onClickSound();
                actions.onSettingsChanged();
            }
            @Override public void onClosed() {
                showSettingsScreen(returnToPause);
            }
        });
        editor.show();
    }

    public void showSettingsScreen(boolean returnToPause) {
        GameSettings s = actions.getSave().settings;
        Runnable back = returnToPause ? this::showPauseMenu : this::showMainMenu;
        LinearLayout panel = MenuUiHelper.createPanelContainer(ctx, "SETTINGS • CONTROLS, FPS & GRAPHICS", back);
        LinearLayout c = new LinearLayout(ctx);
        c.setOrientation(LinearLayout.VERTICAL);

        c.addView(MenuUiHelper.label(ctx, "GPU: " + actions.getGpuSummary(), R.color.accent_green, 11, true));

        // ---- 1. BUTTONS & CONTROLS ----
        c.addView(MenuUiHelper.label(ctx, "CONTROLS & BUTTON LAYOUT", R.color.accent_amber, 13, true));
        Button editHudBtn = MenuUiHelper.primaryButton(ctx, "CUSTOMIZE BUTTON POSITIONS & SIZES", () -> {
            actions.onClickSound();
            showHudEditorScreen(returnToPause);
        });
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, MenuUiHelper.dp(ctx, 48));
        elp.topMargin = MenuUiHelper.dp(ctx, 6);
        elp.bottomMargin = MenuUiHelper.dp(ctx, 6);
        c.addView(editHudBtn, elp);

        c.addView(MenuUiHelper.addSwitchRow(ctx, "Sniper Release-to-Fire (Hold = Scope, Off = Shoot)", s.sniperReleaseFire, v -> { s.sniperReleaseFire = v; actions.onSettingsChanged(); }));
        c.addView(MenuUiHelper.addSwitchRow(ctx, "Hold to Fire (off = Tap Toggle)", s.holdToFire, v -> { s.holdToFire = v; actions.onSettingsChanged(); }));
        c.addView(MenuUiHelper.addSwitchRow(ctx, "Left-Handed Controls Layout", s.leftHanded, v -> { s.leftHanded = v; actions.onSettingsChanged(); }));
        c.addView(MenuUiHelper.addSliderRow(ctx, "Button Opacity", 100, Math.round(s.buttonOpacity * 100), "%", v -> { s.buttonOpacity = Math.max(0.35f, v / 100f); actions.onSettingsChanged(); }));
        c.addView(MenuUiHelper.addSliderRow(ctx, "Global Button Scale", 150, Math.round(s.buttonScale * 100), "%", v -> { s.buttonScale = Math.max(0.7f, v / 100f); actions.onSettingsChanged(); }));
        c.addView(MenuUiHelper.addSliderRow(ctx, "Move Joystick Scale", 150, Math.round(s.joystickScale * 100), "%", v -> { s.joystickScale = Math.max(0.7f, v / 100f); actions.onSettingsChanged(); }));
        c.addView(MenuUiHelper.addSliderRow(ctx, "Look Sensitivity", 250, Math.round(s.lookSensitivity * 100), "%", v -> { s.lookSensitivity = Math.max(0.25f, v / 100f); actions.onSettingsChanged(); }));
        c.addView(MenuUiHelper.addSliderRow(ctx, "ADS / Scope Sensitivity", 160, Math.round(s.adsSensitivity * 100), "%", v -> { s.adsSensitivity = Math.max(0.2f, v / 100f); actions.onSettingsChanged(); }));
        c.addView(MenuUiHelper.addSliderRow(ctx, "Slow Auto-Aim Assist", 100, Math.round(s.aimAssist * 100), "%", v -> { s.aimAssist = v / 100f; actions.onSettingsChanged(); }));
        c.addView(MenuUiHelper.addSwitchRow(ctx, "Gyroscope Aiming", s.gyroEnabled, v -> { s.gyroEnabled = v; actions.onSettingsChanged(); }));
        c.addView(MenuUiHelper.addSliderRow(ctx, "Gyro Sensitivity", 200, Math.round(s.gyroSensitivity * 100), "%", v -> { s.gyroSensitivity = Math.max(0.1f, v / 100f); actions.onSettingsChanged(); }));

        // ---- 2. FPS & GRAPHICS ----
        c.addView(MenuUiHelper.label(ctx, "TARGET FPS", R.color.accent_cyan, 13, true));
        LinearLayout fpsRow = new LinearLayout(ctx);
        fpsRow.setOrientation(LinearLayout.HORIZONTAL);
        int[] fpsOptions = {30, 60, 90, 120};
        for (int fps : fpsOptions) {
            final int chosen = fps;
            Button b = s.targetFps == chosen
                    ? MenuUiHelper.primaryButton(ctx, chosen + " FPS", () -> {})
                    : MenuUiHelper.secondaryButton(ctx, chosen + " FPS", () -> {
                        actions.onClickSound();
                        s.targetFps = chosen;
                        actions.onSettingsChanged();
                        showSettingsScreen(returnToPause);
                    });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, MenuUiHelper.dp(ctx, 48), 1f);
            lp.rightMargin = MenuUiHelper.dp(ctx, 6);
            fpsRow.addView(b, lp);
        }
        MenuUiHelper.addMarginBottom(ctx, fpsRow, 6);
        c.addView(fpsRow);

        c.addView(MenuUiHelper.label(ctx, "GRAPHICS PRESET", R.color.accent_cyan, 13, true));
        LinearLayout gRow = new LinearLayout(ctx);
        gRow.setOrientation(LinearLayout.HORIZONTAL);
        for (QualityPreset qp : QualityPreset.values()) {
            Button b = s.graphicsPreset == qp
                    ? MenuUiHelper.primaryButton(ctx, qp.label, () -> {})
                    : MenuUiHelper.secondaryButton(ctx, qp.label, () -> {
                        actions.onClickSound();
                        s.applyPresetDefaults(qp);
                        actions.onSettingsChanged();
                        showSettingsScreen(returnToPause);
                    });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, MenuUiHelper.dp(ctx, 48), 1f);
            lp.rightMargin = MenuUiHelper.dp(ctx, 6);
            gRow.addView(b, lp);
        }
        MenuUiHelper.addMarginBottom(ctx, gRow, 6);
        c.addView(gRow);

        c.addView(MenuUiHelper.label(ctx, "TEXTURE QUALITY", R.color.accent_cyan, 12, true));
        LinearLayout texRow = new LinearLayout(ctx);
        texRow.setOrientation(LinearLayout.HORIZONTAL);
        String[] texLabels = {"LOW 64", "MED 128", "HIGH 256"};
        for (int i = 0; i < texLabels.length; i++) {
            final int texIdx = i;
            Button b = s.textureQuality == i
                    ? MenuUiHelper.primaryButton(ctx, texLabels[i], () -> {})
                    : MenuUiHelper.secondaryButton(ctx, texLabels[i], () -> {
                        actions.onClickSound();
                        s.textureQuality = texIdx;
                        actions.onSettingsChanged();
                        showSettingsScreen(returnToPause);
                    });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, MenuUiHelper.dp(ctx, 48), 1f);
            lp.rightMargin = MenuUiHelper.dp(ctx, 6);
            texRow.addView(b, lp);
        }
        MenuUiHelper.addMarginBottom(ctx, texRow, 6);
        c.addView(texRow);

        c.addView(MenuUiHelper.label(ctx, "EFFECTS QUALITY", R.color.accent_cyan, 12, true));
        LinearLayout fxRow = new LinearLayout(ctx);
        fxRow.setOrientation(LinearLayout.HORIZONTAL);
        String[] fxLabels = {"LOW", "MED", "HIGH"};
        for (int i = 0; i < fxLabels.length; i++) {
            final int fxIdx = i;
            Button b = s.effectsQuality == i
                    ? MenuUiHelper.primaryButton(ctx, fxLabels[i], () -> {})
                    : MenuUiHelper.secondaryButton(ctx, fxLabels[i], () -> {
                        actions.onClickSound();
                        s.effectsQuality = fxIdx;
                        actions.onSettingsChanged();
                        showSettingsScreen(returnToPause);
                    });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, MenuUiHelper.dp(ctx, 48), 1f);
            lp.rightMargin = MenuUiHelper.dp(ctx, 6);
            fxRow.addView(b, lp);
        }
        MenuUiHelper.addMarginBottom(ctx, fxRow, 6);
        c.addView(fxRow);

        c.addView(MenuUiHelper.addSwitchRow(ctx, "Show Live FPS / Performance Stats", s.showPerfStats, v -> { s.showPerfStats = v; actions.onSettingsChanged(); }));
        c.addView(MenuUiHelper.addSwitchRow(ctx, "Dynamic Resolution Scaling", s.dynamicResolution, v -> { s.dynamicResolution = v; actions.onSettingsChanged(); }));
        c.addView(MenuUiHelper.addSliderRow(ctx, "Render Scale", 50, 100, Math.round(s.renderScaleOverride * 100), "%", v -> { s.renderScaleOverride = v / 100f; actions.onSettingsChanged(); }));
        c.addView(MenuUiHelper.addSliderRow(ctx, "Draw Distance", 60, 150, Math.round(s.drawDistanceScale * 100), "%", v -> { s.drawDistanceScale = v / 100f; actions.onSettingsChanged(); }));

        // ---- 2B. RENDERING & SHADERS ----
        c.addView(MenuUiHelper.label(ctx, "RENDERING & SHADERS", R.color.accent_cyan, 13, true));
        c.addView(MenuUiHelper.addSwitchRow(ctx, "High-Poly Beveled Meshes", s.highPolyMeshes, v -> { s.highPolyMeshes = v; actions.onSettingsChanged(); }));
        c.addView(MenuUiHelper.addSwitchRow(ctx, "Procedural Micro-Noise", s.proceduralNoise, v -> { s.proceduralNoise = v; actions.onSettingsChanged(); }));
        c.addView(MenuUiHelper.addSwitchRow(ctx, "Normal Mapping", s.normalMapping, v -> { s.normalMapping = v; actions.onSettingsChanged(); }));
        c.addView(MenuUiHelper.addSliderRow(ctx, "Normal Strength", 0, 200, Math.round(s.normalStrength * 100), "%", v -> { s.normalStrength = v / 100f; actions.onSettingsChanged(); }));
        c.addView(MenuUiHelper.addSliderRow(ctx, "Ambient Occlusion Strength", 0, 200, Math.round(s.aoStrength * 100), "%", v -> { s.aoStrength = v / 100f; actions.onSettingsChanged(); }));
        c.addView(MenuUiHelper.addSwitchRow(ctx, "Clearcoat Reflections", s.clearcoatEnabled, v -> { s.clearcoatEnabled = v; actions.onSettingsChanged(); }));
        c.addView(MenuUiHelper.addSliderRow(ctx, "Clearcoat Strength", 0, 150, Math.round(s.clearcoatStrength * 100), "%", v -> { s.clearcoatStrength = v / 100f; actions.onSettingsChanged(); }));

        // ---- 2C. LIGHTING, FOG & POST-PROCESSING ----
        c.addView(MenuUiHelper.label(ctx, "LIGHTING, FOG & POST-PROCESSING", R.color.accent_cyan, 13, true));
        c.addView(MenuUiHelper.addSwitchRow(ctx, "Grounded Shadows", s.shadowsEnabled, v -> { s.shadowsEnabled = v; actions.onSettingsChanged(); }));
        c.addView(MenuUiHelper.addSwitchRow(ctx, "Soft Directional Shadows", s.softShadows, v -> { s.softShadows = v; actions.onSettingsChanged(); }));
        c.addView(MenuUiHelper.addSliderRow(ctx, "Shadow Softness", 50, 250, Math.round(s.shadowSoftness * 100), "%", v -> { s.shadowSoftness = v / 100f; actions.onSettingsChanged(); }));
        c.addView(MenuUiHelper.addSwitchRow(ctx, "Planar Reflections", s.planarReflections, v -> { s.planarReflections = v; actions.onSettingsChanged(); }));
        c.addView(MenuUiHelper.addSliderRow(ctx, "Reflection Strength", 0, 150, Math.round(s.reflectionStrength * 100), "%", v -> { s.reflectionStrength = v / 100f; actions.onSettingsChanged(); }));
        c.addView(MenuUiHelper.addSwitchRow(ctx, "Volumetric Fog", s.volumetricFog, v -> { s.volumetricFog = v; actions.onSettingsChanged(); }));
        c.addView(MenuUiHelper.addSliderRow(ctx, "Fog Density", 0, 200, Math.round(s.fogDensityScale * 100), "%", v -> { s.fogDensityScale = v / 100f; actions.onSettingsChanged(); }));
        c.addView(MenuUiHelper.addSwitchRow(ctx, "Emissive Bloom", s.bloomEnabled, v -> { s.bloomEnabled = v; actions.onSettingsChanged(); }));
        c.addView(MenuUiHelper.addSliderRow(ctx, "Bloom Strength", 0, 150, Math.round(s.bloomStrength * 100), "%", v -> { s.bloomStrength = v / 100f; actions.onSettingsChanged(); }));
        c.addView(MenuUiHelper.addSwitchRow(ctx, "Motion Blur", s.motionBlurEnabled, v -> { s.motionBlurEnabled = v; actions.onSettingsChanged(); }));
        c.addView(MenuUiHelper.addSliderRow(ctx, "Motion Blur Strength", 0, 200, Math.round(s.motionBlurStrength * 100), "%", v -> { s.motionBlurStrength = v / 100f; actions.onSettingsChanged(); }));
        c.addView(MenuUiHelper.addSwitchRow(ctx, "ACES Filmic Tone Mapping", s.acesToneMapping, v -> { s.acesToneMapping = v; actions.onSettingsChanged(); }));
        c.addView(MenuUiHelper.addSliderRow(ctx, "Exposure", 60, 180, Math.round(s.exposure * 100), "%", v -> { s.exposure = v / 100f; actions.onSettingsChanged(); }));
        c.addView(MenuUiHelper.addSwitchRow(ctx, "Cinematic Vignette", s.vignetteEnabled, v -> { s.vignetteEnabled = v; actions.onSettingsChanged(); }));
        c.addView(MenuUiHelper.addSwitchRow(ctx, "Weather Effects (Rain / Dust / Snow)", s.weatherEnabled, v -> { s.weatherEnabled = v; actions.onSettingsChanged(); }));

        // ---- 3. CAMERA, DISPLAY & GAMEPLAY ----
        c.addView(MenuUiHelper.label(ctx, "CAMERA & DISPLAY", R.color.accent_cyan, 13, true));
        c.addView(MenuUiHelper.addSwitchRow(ctx, "First-Person Mode (off = 3rd Person)", s.firstPersonMode, v -> { s.firstPersonMode = v; actions.onSettingsChanged(); }));
        c.addView(MenuUiHelper.addSliderRow(ctx, "Base Field of View", 55, 95, Math.round(s.baseFov), "°", v -> { s.baseFov = v; actions.onSettingsChanged(); }));
        c.addView(MenuUiHelper.addSwitchRow(ctx, "Weapon & Camera View Bob", s.viewBobEnabled, v -> { s.viewBobEnabled = v; actions.onSettingsChanged(); }));
        c.addView(MenuUiHelper.addSwitchRow(ctx, "Hit & Damage Indicators", s.hitIndicators, v -> { s.hitIndicators = v; actions.onSettingsChanged(); }));
        c.addView(MenuUiHelper.addSwitchRow(ctx, "Haptic Feedback", s.hapticFeedback, v -> { s.hapticFeedback = v; actions.onSettingsChanged(); }));
        c.addView(MenuUiHelper.addSliderRow(ctx, "Screen Shake", 100, Math.round(s.screenShake * 100), "%", v -> { s.screenShake = v / 100f; actions.onSettingsChanged(); }));

        c.addView(MenuUiHelper.label(ctx, "ORIENTATION LOCK", R.color.accent_cyan, 12, true));
        LinearLayout oRow = new LinearLayout(ctx);
        oRow.setOrientation(LinearLayout.HORIZONTAL);
        String[] oLabels = {"Auto Rotate", "Lock Left", "Lock Right"};
        for (int i = 0; i < 3; i++) {
            final int modeIdx = i;
            Button b = s.orientationMode == i
                    ? MenuUiHelper.primaryButton(ctx, oLabels[i], () -> {})
                    : MenuUiHelper.secondaryButton(ctx, oLabels[i], () -> {
                        actions.onClickSound(); s.orientationMode = modeIdx; actions.onSettingsChanged(); showSettingsScreen(returnToPause);
                    });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, MenuUiHelper.dp(ctx, 48), 1f);
            lp.rightMargin = MenuUiHelper.dp(ctx, 6);
            oRow.addView(b, lp);
        }
        MenuUiHelper.addMarginBottom(ctx, oRow, 6);
        c.addView(oRow);

        // ---- 4. AUDIO ----
        c.addView(MenuUiHelper.label(ctx, "AUDIO", R.color.accent_cyan, 13, true));
        c.addView(MenuUiHelper.addSliderRow(ctx, "Master Volume", 100, Math.round(s.masterVolume * 100), "%", v -> { s.masterVolume = v / 100f; actions.onSettingsChanged(); }));
        c.addView(MenuUiHelper.addSliderRow(ctx, "Music Volume", 100, Math.round(s.musicVolume * 100), "%", v -> { s.musicVolume = v / 100f; actions.onSettingsChanged(); }));
        c.addView(MenuUiHelper.addSliderRow(ctx, "Effects Volume", 100, Math.round(s.sfxVolume * 100), "%", v -> { s.sfxVolume = v / 100f; actions.onSettingsChanged(); }));

        Button resetAll = MenuUiHelper.dangerButton(ctx, "RESET BUTTON LAYOUT TO DEFAULT", () -> {
            actions.onClickSound();
            s.resetHudLayout();
            actions.onSettingsChanged();
            showSettingsScreen(returnToPause);
        });
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, MenuUiHelper.dp(ctx, 48));
        rlp.topMargin = MenuUiHelper.dp(ctx, 10);
        c.addView(resetAll, rlp);

        panel.addView(MenuUiHelper.wrapScroll(ctx, c), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        show(panel);
    }

    public void showArmoryShopScreen() {
        SaveData d = actions.getSave();
        LinearLayout panel = MenuUiHelper.createPanelContainer(ctx, "ARMORY SHOP  •  " + d.credits + " CR", this::showMainMenu);
        LinearLayout content = new LinearLayout(ctx);
        content.setOrientation(LinearLayout.VERTICAL);

        content.addView(MenuUiHelper.label(ctx, "WEAPONS & FIREARMS", R.color.accent_amber, 13, true));
        for (WeaponDef w : WeaponCatalog.getPrimaries()) {
            int price = WeaponCatalog.getArmoryPrice(w.id);
            boolean owned = price == 0 || d.unlockedWeapons.contains(w.id);
            boolean equipped = w.id.equals(d.primaryWeaponId);
            LinearLayout card = MenuUiHelper.card(ctx, equipped, null);
            LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout info = new LinearLayout(ctx);
            info.setOrientation(LinearLayout.VERTICAL);
            info.addView(MenuUiHelper.label(ctx, w.name + "  [" + w.weaponClass + "]", R.color.text_primary, 13, true));
            info.addView(MenuUiHelper.label(ctx, w.role + " | DMG " + (int) w.damage + " | ROF " + String.format(Locale.US, "%.1f", w.fireRatePerSec) + "/s | MAG " + w.magSize,
                    R.color.text_secondary, 11, false));
            row.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            Button btn;
            if (equipped) {
                btn = MenuUiHelper.secondaryButton(ctx, "EQUIPPED", () -> {});
            } else if (owned) {
                btn = MenuUiHelper.primaryButton(ctx, "EQUIP", () -> {
                    actions.onClickSound(); d.primaryWeaponId = w.id; actions.onLoadoutChanged(); showArmoryShopScreen();
                });
            } else {
                boolean canBuy = d.credits >= price;
                btn = canBuy
                        ? MenuUiHelper.primaryButton(ctx, "BUY " + price + " CR", () -> {
                            actions.onClickSound();
                            d.credits -= price;
                            d.unlockedWeapons.add(w.id);
                            d.primaryWeaponId = w.id;
                            actions.onLoadoutChanged();
                            showArmoryShopScreen();
                        })
                        : MenuUiHelper.secondaryButton(ctx, price + " CR", () -> {});
                btn.setAlpha(canBuy ? 1f : 0.55f);
            }
            row.addView(btn, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, MenuUiHelper.dp(ctx, 48)));
            card.addView(row);
            card.addView(MenuUiHelper.statBar(ctx, (int) Math.min(100, w.damage * 1.15f), 0xFFFFB300));
            MenuUiHelper.addMarginBottom(ctx, card, 6);
            content.addView(card);
        }

        content.addView(MenuUiHelper.label(ctx, "SECONDARY SIDEARMS", R.color.accent_amber, 13, true));
        for (WeaponDef w : WeaponCatalog.getSecondaries()) {
            int price = WeaponCatalog.getArmoryPrice(w.id);
            boolean owned = price == 0 || d.unlockedWeapons.contains(w.id);
            boolean equipped = w.id.equals(d.secondaryWeaponId);
            LinearLayout card = MenuUiHelper.card(ctx, equipped, null);
            LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout info = new LinearLayout(ctx);
            info.setOrientation(LinearLayout.VERTICAL);
            info.addView(MenuUiHelper.label(ctx, w.name + "  [" + w.weaponClass + "]", R.color.text_primary, 13, true));
            info.addView(MenuUiHelper.label(ctx, w.role + " | DMG " + (int) w.damage + " | ROF " + String.format(Locale.US, "%.1f", w.fireRatePerSec) + "/s | MAG " + w.magSize,
                    R.color.text_secondary, 11, false));
            row.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            Button btn;
            if (equipped) {
                btn = MenuUiHelper.secondaryButton(ctx, "EQUIPPED", () -> {});
            } else if (owned) {
                btn = MenuUiHelper.primaryButton(ctx, "EQUIP", () -> {
                    actions.onClickSound(); d.secondaryWeaponId = w.id; actions.onLoadoutChanged(); showArmoryShopScreen();
                });
            } else {
                boolean canBuy = d.credits >= price;
                btn = canBuy
                        ? MenuUiHelper.primaryButton(ctx, "BUY " + price + " CR", () -> {
                            actions.onClickSound();
                            d.credits -= price;
                            d.unlockedWeapons.add(w.id);
                            d.secondaryWeaponId = w.id;
                            actions.onLoadoutChanged();
                            showArmoryShopScreen();
                        })
                        : MenuUiHelper.secondaryButton(ctx, price + " CR", () -> {});
                btn.setAlpha(canBuy ? 1f : 0.55f);
            }
            row.addView(btn, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, MenuUiHelper.dp(ctx, 48)));
            card.addView(row);
            card.addView(MenuUiHelper.statBar(ctx, (int) Math.min(100, w.damage * 1.15f), 0xFF29B6F6));
            MenuUiHelper.addMarginBottom(ctx, card, 6);
            content.addView(card);
        }

        content.addView(MenuUiHelper.label(ctx, "WEAPON SKINS", R.color.accent_amber, 13, true));
        for (WeaponSkin ws : WeaponCatalog.getSkins()) {
            boolean unlocked = d.unlockedCosmetics.contains(ws.id) || ws.unlockCost == 0;
            boolean equipped = ws.id.equals(d.selectedWeaponSkinId);
            LinearLayout card = MenuUiHelper.card(ctx, equipped, null);
            LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.addView(MenuUiHelper.label(ctx, ws.name, R.color.text_primary, 13, true),
                    new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            Button btn;
            if (equipped) {
                btn = MenuUiHelper.secondaryButton(ctx, "ACTIVE", () -> {});
            } else if (unlocked) {
                btn = MenuUiHelper.primaryButton(ctx, "EQUIP", () -> {
                    actions.onClickSound(); d.selectedWeaponSkinId = ws.id; actions.onLoadoutChanged(); showArmoryShopScreen();
                });
            } else {
                boolean canBuy = d.credits >= ws.unlockCost;
                btn = MenuUiHelper.primaryButton(ctx, "BUY " + ws.unlockCost + " CR", () -> {
                    if (d.credits >= ws.unlockCost) {
                        actions.onClickSound(); d.credits -= ws.unlockCost; d.unlockedCosmetics.add(ws.id);
                        d.selectedWeaponSkinId = ws.id; actions.onLoadoutChanged(); showArmoryShopScreen();
                    }
                });
                btn.setAlpha(canBuy ? 1f : 0.5f);
            }
            row.addView(btn, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, MenuUiHelper.dp(ctx, 48)));
            card.addView(row);
            MenuUiHelper.addMarginBottom(ctx, card, 5);
            content.addView(card);
        }

        content.addView(MenuUiHelper.label(ctx, "OPERATOR OUTFITS", R.color.accent_amber, 13, true));
        for (OutfitSkin os : OutfitSkin.getAll()) {
            boolean unlocked = d.unlockedCosmetics.contains(os.id) || os.unlockCost == 0;
            boolean equipped = os.id.equals(d.selectedOutfitSkinId);
            LinearLayout card = MenuUiHelper.card(ctx, equipped, null);
            LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.addView(MenuUiHelper.label(ctx, os.name, R.color.text_primary, 13, true),
                    new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            Button btn;
            if (equipped) {
                btn = MenuUiHelper.secondaryButton(ctx, "ACTIVE", () -> {});
            } else if (unlocked) {
                btn = MenuUiHelper.primaryButton(ctx, "EQUIP", () -> {
                    actions.onClickSound(); d.selectedOutfitSkinId = os.id; actions.onLoadoutChanged(); showArmoryShopScreen();
                });
            } else {
                boolean canBuy = d.credits >= os.unlockCost;
                btn = MenuUiHelper.primaryButton(ctx, "BUY " + os.unlockCost + " CR", () -> {
                    if (d.credits >= os.unlockCost) {
                        actions.onClickSound(); d.credits -= os.unlockCost; d.unlockedCosmetics.add(os.id);
                        d.selectedOutfitSkinId = os.id; actions.onLoadoutChanged(); showArmoryShopScreen();
                    }
                });
                btn.setAlpha(canBuy ? 1f : 0.5f);
            }
            row.addView(btn, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, MenuUiHelper.dp(ctx, 48)));
            card.addView(row);
            MenuUiHelper.addMarginBottom(ctx, card, 5);
            content.addView(card);
        }

        panel.addView(MenuUiHelper.wrapScroll(ctx, content), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        show(panel);
    }

    public void showInMatchShopScreen() {
        int cash = actions.getMatchCash();
        SaveData d = actions.getSave();
        LinearLayout panel = MenuUiHelper.createPanelContainer(ctx, "TACTICAL BUY SHOP  •  $" + cash, actions::onResumeMatch);
        LinearLayout content = new LinearLayout(ctx);
        content.setOrientation(LinearLayout.VERTICAL);

        content.addView(MenuUiHelper.label(ctx, "FIELD SUPPLIES (INSTANT)", R.color.accent_cyan, 12, true));
        LinearLayout supRow = new LinearLayout(ctx);
        supRow.setOrientation(LinearLayout.HORIZONTAL);
        String[][] supplies = {
                {"AMMO", "AMMO $80", "80"},
                {"MEDKIT", "HEAL $120", "120"},
                {"ARMOR", "ARMOR $150", "150"},
                {"OVERCHARGE", "SHIELD+ $250", "250"}
        };
        for (String[] sp : supplies) {
            int cost = Integer.parseInt(sp[2]);
            boolean can = cash >= cost;
            Button b = can
                    ? MenuUiHelper.primaryButton(ctx, sp[1], () -> { actions.onClickSound(); if (actions.onBuySupplyInMatch(sp[0])) showInMatchShopScreen(); })
                    : MenuUiHelper.secondaryButton(ctx, sp[1], () -> {});
            b.setAlpha(can ? 1f : 0.5f);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, MenuUiHelper.dp(ctx, 48), 1f);
            lp.rightMargin = MenuUiHelper.dp(ctx, 5);
            supRow.addView(b, lp);
        }
        MenuUiHelper.addMarginBottom(ctx, supRow, 10);
        content.addView(supRow);

        content.addView(MenuUiHelper.label(ctx, "BUY & EQUIP WEAPONS", R.color.accent_amber, 12, true));
        for (WeaponDef w : WeaponCatalog.getPrimaries()) {
            int cost = WeaponCatalog.getMatchPrice(w.id);
            boolean can = cash >= cost;
            LinearLayout card = MenuUiHelper.card(ctx, can, null);
            LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout info = new LinearLayout(ctx);
            info.setOrientation(LinearLayout.VERTICAL);
            info.addView(MenuUiHelper.label(ctx, w.name + "  [" + w.weaponClass + "]", R.color.text_primary, 13, true));
            info.addView(MenuUiHelper.label(ctx, "DMG " + (int) w.damage + " | MAG " + w.magSize + " | RLD " + w.reloadTimeSec + "s",
                    R.color.text_secondary, 11, false));
            row.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            Button b = can
                    ? MenuUiHelper.primaryButton(ctx, "BUY $" + cost, () -> { actions.onClickSound(); if (actions.onBuyWeaponInMatch(w.id)) actions.onResumeMatch(); })
                    : MenuUiHelper.secondaryButton(ctx, "$" + cost, () -> {});
            b.setAlpha(can ? 1f : 0.5f);
            row.addView(b, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, MenuUiHelper.dp(ctx, 48)));
            card.addView(row);
            MenuUiHelper.addMarginBottom(ctx, card, 5);
            content.addView(card);
        }

        content.addView(MenuUiHelper.label(ctx, "SECONDARY SIDEARMS", R.color.accent_amber, 12, true));
        for (WeaponDef w : WeaponCatalog.getSecondaries()) {
            int cost = WeaponCatalog.getMatchPrice(w.id);
            boolean can = cash >= cost;
            LinearLayout card = MenuUiHelper.card(ctx, can, null);
            LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout info = new LinearLayout(ctx);
            info.setOrientation(LinearLayout.VERTICAL);
            info.addView(MenuUiHelper.label(ctx, w.name + "  [" + w.weaponClass + "]", R.color.text_primary, 13, true));
            info.addView(MenuUiHelper.label(ctx, "DMG " + (int) w.damage + " | MAG " + w.magSize + " | RLD " + w.reloadTimeSec + "s",
                    R.color.text_secondary, 11, false));
            row.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            Button b = can
                    ? MenuUiHelper.primaryButton(ctx, "BUY $" + cost, () -> { actions.onClickSound(); if (actions.onBuyWeaponInMatch(w.id)) actions.onResumeMatch(); })
                    : MenuUiHelper.secondaryButton(ctx, "$" + cost, () -> {});
            b.setAlpha(can ? 1f : 0.5f);
            row.addView(b, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, MenuUiHelper.dp(ctx, 48)));
            card.addView(row);
            MenuUiHelper.addMarginBottom(ctx, card, 5);
            content.addView(card);
        }

        content.addView(MenuUiHelper.label(ctx, "ATTACHMENTS", R.color.accent_cyan, 12, true));
        LinearLayout attRow = new LinearLayout(ctx);
        attRow.setOrientation(LinearLayout.HORIZONTAL);
        for (AttachmentDef a : WeaponCatalog.getAttachments()) {
            int cost = WeaponCatalog.getAttachmentMatchPrice(a.id);
            boolean can = cash >= cost;
            Button b = can
                    ? MenuUiHelper.secondaryButton(ctx, a.name + "\n$" + cost, () -> { actions.onClickSound(); if (actions.onBuyAttachmentInMatch(a.id)) showInMatchShopScreen(); })
                    : MenuUiHelper.secondaryButton(ctx, a.name + "\n$" + cost, () -> {});
            b.setTextSize(10);
            b.setAlpha(can ? 1f : 0.5f);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, MenuUiHelper.dp(ctx, 52), 1f);
            lp.rightMargin = MenuUiHelper.dp(ctx, 4);
            attRow.addView(b, lp);
        }
        MenuUiHelper.addMarginBottom(ctx, attRow, 8);
        content.addView(attRow);

        content.addView(MenuUiHelper.label(ctx, "TACTICAL GEAR", R.color.accent_cyan, 12, true));
        LinearLayout eqRow = new LinearLayout(ctx);
        eqRow.setOrientation(LinearLayout.HORIZONTAL);
        for (EquipmentDef eq : WeaponCatalog.getEquipments()) {
            int cost = WeaponCatalog.getEquipmentMatchPrice(eq.id);
            boolean can = cash >= cost;
            Button b = MenuUiHelper.secondaryButton(ctx, eq.name + "\n$" + cost, () -> {
                if (can) { actions.onClickSound(); if (actions.onBuyEquipmentInMatch(eq.id)) showInMatchShopScreen(); }
            });
            b.setTextSize(10);
            b.setAlpha(can ? 1f : 0.5f);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, MenuUiHelper.dp(ctx, 52), 1f);
            lp.rightMargin = MenuUiHelper.dp(ctx, 4);
            eqRow.addView(b, lp);
        }
        MenuUiHelper.addMarginBottom(ctx, eqRow, 8);
        content.addView(eqRow);

        content.addView(MenuUiHelper.label(ctx, "APPLY UNLOCKED SKIN", R.color.accent_cyan, 12, true));
        LinearLayout skinRow = new LinearLayout(ctx);
        skinRow.setOrientation(LinearLayout.HORIZONTAL);
        for (WeaponSkin ws : WeaponCatalog.getSkins()) {
            if (!d.unlockedCosmetics.contains(ws.id) && ws.unlockCost > 0) continue;
            Button b = MenuUiHelper.secondaryButton(ctx, ws.name, () -> {
                actions.onClickSound();
                actions.onApplySkinInMatch(ws.id);
                actions.onResumeMatch();
            });
            b.setTextSize(10);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, MenuUiHelper.dp(ctx, 48), 1f);
            lp.rightMargin = MenuUiHelper.dp(ctx, 4);
            skinRow.addView(b, lp);
        }
        content.addView(skinRow);

        panel.addView(MenuUiHelper.wrapScroll(ctx, content), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        show(panel);
    }

    public void showCredits() {
        LinearLayout panel = MenuUiHelper.createPanelContainer(ctx, "CREDITS & LEGAL NOTICES", this::showMainMenu);
        LinearLayout card = MenuUiHelper.card(ctx, false, null);
        card.addView(MenuUiHelper.label(ctx, ctx.getString(R.string.credits_text), R.color.text_primary, 13, false));
        ScrollView sv = MenuUiHelper.wrapScroll(ctx, card);
        panel.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        show(panel);
    }
}
