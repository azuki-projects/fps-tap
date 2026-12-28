package com.tap.fps.ui;

import android.content.Context;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.example.R;
import com.tap.fps.game.GameMode;
import com.tap.fps.maps.MapId;
import com.tap.fps.network.DedicatedServerClient;
import com.tap.fps.save.SaveData;
import java.util.List;

/**
 * UI builders for self-hosted Node.js dedicated server connection,
 * Host/Admin authentication, Deploy quick-join bar, and live Waiting Room.
 */
public final class ServerMenuScreens {
    private ServerMenuScreens() {}

    public static View buildDeployServerBar(Context ctx, SaveData d, MenuController.HostActions actions,
                                            Runnable openFullScreen) {
        LinearLayout card = MenuUiHelper.card(ctx, false, null);
        card.addView(MenuUiHelper.label(ctx, "JOIN HOSTED SERVER (NODE.JS IP & PORT)", R.color.accent_amber, 11, true));

        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, MenuUiHelper.dp(ctx, 6), 0, 0);

        EditText ipIn = styledInput(ctx, "Server IP (e.g. 192.168.1.50)", d.lastServerIp, false);
        row.addView(ipIn, new LinearLayout.LayoutParams(0, MenuUiHelper.dp(ctx, 48), 1.4f));

        EditText portIn = styledInput(ctx, "Port", String.valueOf(d.lastServerPort), false);
        portIn.setInputType(InputType.TYPE_CLASS_NUMBER);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(MenuUiHelper.dp(ctx, 84), MenuUiHelper.dp(ctx, 48));
        plp.leftMargin = MenuUiHelper.dp(ctx, 6);
        row.addView(portIn, plp);

        Button joinBtn = MenuUiHelper.primaryButton(ctx, "JOIN SERVER", () -> {
            actions.onClickSound();
            int port = parsePort(portIn.getText().toString(), d.lastServerPort);
            actions.onJoinDedicatedServer(ipIn.getText().toString().trim(), port, "");
        });
        LinearLayout.LayoutParams jlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, MenuUiHelper.dp(ctx, 48));
        jlp.leftMargin = MenuUiHelper.dp(ctx, 6);
        row.addView(joinBtn, jlp);

        Button hostBtn = MenuUiHelper.secondaryButton(ctx, "HOST / ADMIN", () -> {
            actions.onClickSound();
            openFullScreen.run();
        });
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, MenuUiHelper.dp(ctx, 48));
        hlp.leftMargin = MenuUiHelper.dp(ctx, 6);
        row.addView(hostBtn, hlp);

        card.addView(row);
        MenuUiHelper.addMarginBottom(ctx, card, 10);
        return card;
    }

    public static LinearLayout buildHostedServerScreen(Context ctx, MenuController.HostActions actions,
                                                       Runnable onBack) {
        SaveData d = actions.getSave();
        LinearLayout panel = MenuUiHelper.createPanelContainer(ctx, "HOSTED DEDICATED SERVER (NODE.JS)", onBack);
        LinearLayout content = new LinearLayout(ctx);
        content.setOrientation(LinearLayout.VERTICAL);

        // Connection card
        LinearLayout form = MenuUiHelper.card(ctx, true, null);
        form.addView(MenuUiHelper.label(ctx, "CONNECT TO CREATED SERVER", R.color.accent_amber, 13, true));
        form.addView(MenuUiHelper.label(ctx, "Enter the IP & Port from your Node.js config.json. Add adminPass to identify as Server Host.",
                R.color.text_secondary, 11, false));

        LinearLayout ipRow = new LinearLayout(ctx);
        ipRow.setOrientation(LinearLayout.HORIZONTAL);
        ipRow.setPadding(0, MenuUiHelper.dp(ctx, 8), 0, MenuUiHelper.dp(ctx, 6));

        EditText ipIn = styledInput(ctx, "Server IP / Host (e.g. 192.168.1.50)", d.lastServerIp, false);
        ipRow.addView(ipIn, new LinearLayout.LayoutParams(0, MenuUiHelper.dp(ctx, 48), 1.7f));

        EditText portIn = styledInput(ctx, "Port", String.valueOf(d.lastServerPort), false);
        portIn.setInputType(InputType.TYPE_CLASS_NUMBER);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(MenuUiHelper.dp(ctx, 100), MenuUiHelper.dp(ctx, 48));
        plp.leftMargin = MenuUiHelper.dp(ctx, 8);
        ipRow.addView(portIn, plp);
        form.addView(ipRow);

        EditText passIn = styledInput(ctx, "Admin Pass (leave blank to join as player)", "", true);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, MenuUiHelper.dp(ctx, 48));
        alp.bottomMargin = MenuUiHelper.dp(ctx, 8);
        form.addView(passIn, alp);

        TextView statusTxt = MenuUiHelper.label(ctx, "Status: Tap CHECK STATUS to verify server is online.", R.color.accent_cyan, 12, true);
        statusTxt.setPadding(0, 0, 0, MenuUiHelper.dp(ctx, 8));
        form.addView(statusTxt);

        LinearLayout btnRow = new LinearLayout(ctx);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        Button checkBtn = MenuUiHelper.secondaryButton(ctx, "CHECK STATUS", () -> {
            actions.onClickSound();
            int port = parsePort(portIn.getText().toString(), 7777);
            statusTxt.setTextColor(ctx.getColor(R.color.accent_cyan));
            statusTxt.setText("Checking " + ipIn.getText().toString().trim() + ":" + port + "...");
            actions.onCheckDedicatedServer(ipIn.getText().toString().trim(), port, (online, msg) -> {
                statusTxt.setTextColor(ctx.getColor(online ? R.color.accent_green : R.color.accent_red));
                statusTxt.setText(msg);
            });
        });
        Button joinBtn = MenuUiHelper.primaryButton(ctx, "JOIN SERVER", () -> {
            actions.onClickSound();
            int port = parsePort(portIn.getText().toString(), 7777);
            actions.onJoinDedicatedServer(ipIn.getText().toString().trim(), port, "");
        });
        Button hostBtn = MenuUiHelper.primaryButton(ctx, "JOIN AS HOST", () -> {
            actions.onClickSound();
            int port = parsePort(portIn.getText().toString(), 7777);
            String pass = passIn.getText().toString().trim();
            if (pass.isEmpty()) {
                statusTxt.setTextColor(ctx.getColor(R.color.accent_red));
                statusTxt.setText("Enter your adminPass from config.json to join as Host.");
                return;
            }
            actions.onJoinDedicatedServer(ipIn.getText().toString().trim(), port, pass);
        });
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0, MenuUiHelper.dp(ctx, 48), 1f);
        blp.rightMargin = MenuUiHelper.dp(ctx, 6);
        btnRow.addView(checkBtn, blp);
        btnRow.addView(joinBtn, blp);
        btnRow.addView(hostBtn, new LinearLayout.LayoutParams(0, MenuUiHelper.dp(ctx, 48), 1f));
        form.addView(btnRow);
        MenuUiHelper.addMarginBottom(ctx, form, 10);
        content.addView(form);

        // Saved / Recent servers
        if (!d.savedServers.isEmpty()) {
            content.addView(MenuUiHelper.label(ctx, "RECENT SERVERS", R.color.accent_cyan, 12, true));
            for (String entry : d.savedServers) {
                int colon = entry.lastIndexOf(':');
                String eIp = colon > 0 ? entry.substring(0, colon) : entry;
                int ePort = colon > 0 ? parsePort(entry.substring(colon + 1), 7777) : 7777;
                LinearLayout row = MenuUiHelper.card(ctx, false, () -> {
                    actions.onClickSound();
                    ipIn.setText(eIp);
                    portIn.setText(String.valueOf(ePort));
                });
                LinearLayout r = new LinearLayout(ctx);
                r.setOrientation(LinearLayout.HORIZONTAL);
                r.setGravity(Gravity.CENTER_VERTICAL);
                r.addView(MenuUiHelper.label(ctx, entry, R.color.text_primary, 13, true),
                        new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                Button quickJoin = MenuUiHelper.secondaryButton(ctx, "JOIN", () -> {
                    actions.onClickSound();
                    actions.onJoinDedicatedServer(eIp, ePort, passIn.getText().toString().trim());
                });
                r.addView(quickJoin, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, MenuUiHelper.dp(ctx, 48)));
                row.addView(r);
                MenuUiHelper.addMarginBottom(ctx, row, 5);
                content.addView(row);
            }
        }

        // Hosting info card
        LinearLayout guide = MenuUiHelper.card(ctx, false, null);
        guide.addView(MenuUiHelper.label(ctx, "HOW TO HOST YOUR OWN NODE.JS SERVER", R.color.accent_cyan, 12, true));
        guide.addView(MenuUiHelper.label(ctx,
                "1. Open the /server folder included in this project.\n"
                        + "2. Edit config.json to set serverName, port (default 7777), and adminPass.\n"
                        + "3. Run:  node server.js\n"
                        + "4. Open http://YOUR_IP:PORT in any browser to see SERVER ONLINE status & live dashboard.\n"
                        + "5. Enter your server IP & port above to join the waiting room (add adminPass for Host controls).",
                R.color.text_secondary, 11, false));
        content.addView(guide);

        panel.addView(MenuUiHelper.wrapScroll(ctx, content), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        return panel;
    }

    public static LinearLayout buildWaitingRoomScreen(Context ctx, DedicatedServerClient client,
                                                      MenuController.HostActions actions, Runnable onLeave) {
        DedicatedServerClient.ServerState st = client.getLastState();
        boolean isAdmin = client.isAdmin();
        String title = (st != null ? st.serverName : "WAITING ROOM") + (isAdmin ? "  [HOST]" : "");
        LinearLayout panel = MenuUiHelper.createPanelContainer(ctx, title, onLeave);

        if (st == null) {
            panel.addView(MenuUiHelper.label(ctx, "Syncing waiting room...", R.color.accent_cyan, 13, true));
            return panel;
        }

        // Online Status Banner
        String phaseTxt = "COUNTDOWN".equals(st.phase) ? ("STARTING IN " + st.countdownSec + "s") : st.phase;
        LinearLayout banner = MenuUiHelper.card(ctx, true, null);
        banner.addView(MenuUiHelper.label(ctx,
                "● SERVER ONLINE  •  " + client.getHostIp() + ":" + client.getHostPort()
                        + "  •  " + client.getPingMs() + "ms  •  " + phaseTxt,
                R.color.accent_green, 12, true));
        banner.addView(MenuUiHelper.label(ctx,
                st.mapId.displayName + "  |  " + st.mode.title + "  |  " + st.matchMinutes + "m  |  "
                        + st.playerCount + "/" + st.maxPlayers + " Players (+" + st.botCount + " Bots)",
                R.color.text_primary, 12, true));
        if (!st.motd.isEmpty()) {
            banner.addView(MenuUiHelper.label(ctx, st.motd, R.color.text_secondary, 11, false));
        }
        if (!st.announcement.isEmpty()) {
            banner.addView(MenuUiHelper.label(ctx, "ANNOUNCE: " + st.announcement, R.color.accent_amber, 11, true));
        }
        MenuUiHelper.addMarginBottom(ctx, banner, 8);
        panel.addView(banner);

        LinearLayout scrollBody = new LinearLayout(ctx);
        scrollBody.setOrientation(LinearLayout.VERTICAL);

        // Players Roster
        scrollBody.addView(MenuUiHelper.label(ctx, "WAITING ROOM PLAYERS (" + st.players.size() + ")", R.color.accent_cyan, 12, true));
        String myId = client.getPlayerId();
        for (DedicatedServerClient.RemotePlayer p : st.players) {
            LinearLayout card = MenuUiHelper.card(ctx, p.ready, null);
            LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            String teamTxt = p.team == 0 ? "ALPHA" : "BRAVO";
            String badges = (p.isAdmin ? " [HOST]" : "") + (p.ready ? " [READY]" : " [WAITING]");
            row.addView(MenuUiHelper.label(ctx, p.name + "  •  " + teamTxt + badges,
                    p.team == 0 ? R.color.team_alpha : R.color.team_bravo, 13, p.id.equals(myId)),
                    new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            if (isAdmin && !p.id.equals(myId)) {
                Button kick = MenuUiHelper.dangerButton(ctx, "KICK", () -> {
                    actions.onClickSound();
                    client.adminKick(p.id);
                });
                row.addView(kick, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, MenuUiHelper.dp(ctx, 48)));
            }
            card.addView(row);
            MenuUiHelper.addMarginBottom(ctx, card, 5);
            scrollBody.addView(card);
        }

        // Chat box
        scrollBody.addView(MenuUiHelper.label(ctx, "LOBBY CHAT & LIVE FEED", R.color.accent_cyan, 12, true));
        LinearLayout chatCard = MenuUiHelper.card(ctx, false, null);
        List<DedicatedServerClient.ChatLine> lines = st.chat;
        int startIdx = Math.max(0, lines.size() - 6);
        for (int i = startIdx; i < lines.size(); i++) {
            DedicatedServerClient.ChatLine c = lines.get(i);
            int colorRes = "ADMIN".equals(c.role) ? R.color.accent_amber
                    : ("SYSTEM".equals(c.role) ? R.color.accent_cyan : R.color.text_primary);
            chatCard.addView(MenuUiHelper.label(ctx, "[" + c.time + "] " + c.sender + ": " + c.text, colorRes, 11, false));
        }
        LinearLayout chatRow = new LinearLayout(ctx);
        chatRow.setOrientation(LinearLayout.HORIZONTAL);
        chatRow.setPadding(0, MenuUiHelper.dp(ctx, 6), 0, 0);
        EditText chatIn = styledInput(ctx, "Message lobby...", "", false);
        chatRow.addView(chatIn, new LinearLayout.LayoutParams(0, MenuUiHelper.dp(ctx, 48), 1f));
        Button sendBtn = MenuUiHelper.secondaryButton(ctx, "SEND", () -> {
            String msg = chatIn.getText().toString().trim();
            if (!msg.isEmpty()) {
                actions.onClickSound();
                client.sendChat(msg);
                chatIn.setText("");
            }
        });
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, MenuUiHelper.dp(ctx, 48));
        slp.leftMargin = MenuUiHelper.dp(ctx, 6);
        chatRow.addView(sendBtn, slp);
        chatCard.addView(chatRow);
        MenuUiHelper.addMarginBottom(ctx, chatCard, 8);
        scrollBody.addView(chatCard);

        // Host / Admin Controls (only visible when authenticated with adminPass)
        if (isAdmin) {
            LinearLayout adminCard = MenuUiHelper.card(ctx, true, null);
            adminCard.addView(MenuUiHelper.label(ctx, "HOST / ADMIN CONTROLS", R.color.accent_amber, 13, true));

            LinearLayout mapRow = new LinearLayout(ctx);
            mapRow.setOrientation(LinearLayout.HORIZONTAL);
            for (MapId mid : MapId.values()) {
                Button b = mid == st.mapId
                        ? MenuUiHelper.primaryButton(ctx, shortName(mid.displayName), () -> {})
                        : MenuUiHelper.secondaryButton(ctx, shortName(mid.displayName), () -> {
                            actions.onClickSound();
                            client.adminUpdateConfig(st.serverName, mid, st.mode, st.matchMinutes, st.botCount, st.targetScore);
                        });
                b.setTextSize(9);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, MenuUiHelper.dp(ctx, 48), 1f);
                lp.rightMargin = MenuUiHelper.dp(ctx, 3);
                mapRow.addView(b, lp);
            }
            MenuUiHelper.addMarginBottom(ctx, mapRow, 6);
            adminCard.addView(mapRow);

            LinearLayout modeRow = new LinearLayout(ctx);
            modeRow.setOrientation(LinearLayout.HORIZONTAL);
            GameMode[] quickModes = {GameMode.TEAM_ELIMINATION, GameMode.CAPTURE_POINTS, GameMode.HOLD_ZONE, GameMode.FREE_FOR_ALL, GameMode.DUEL_1V1};
            for (GameMode gm : quickModes) {
                Button b = gm == st.mode
                        ? MenuUiHelper.primaryButton(ctx, shortName(gm.title), () -> {})
                        : MenuUiHelper.secondaryButton(ctx, shortName(gm.title), () -> {
                            actions.onClickSound();
                            client.adminUpdateConfig(st.serverName, st.mapId, gm, st.matchMinutes, st.botCount, st.targetScore);
                        });
                b.setTextSize(9);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, MenuUiHelper.dp(ctx, 48), 1f);
                lp.rightMargin = MenuUiHelper.dp(ctx, 3);
                modeRow.addView(b, lp);
            }
            MenuUiHelper.addMarginBottom(ctx, modeRow, 6);
            adminCard.addView(modeRow);

            LinearLayout botRow = new LinearLayout(ctx);
            botRow.setOrientation(LinearLayout.HORIZONTAL);
            botRow.setGravity(Gravity.CENTER_VERTICAL);
            botRow.addView(MenuUiHelper.label(ctx, "Bots: " + st.botCount + "  ", R.color.text_primary, 12, true));
            Button minusBot = MenuUiHelper.secondaryButton(ctx, "- BOT", () -> {
                actions.onClickSound();
                client.adminUpdateConfig(st.serverName, st.mapId, st.mode, st.matchMinutes, Math.max(0, st.botCount - 1), st.targetScore);
            });
            Button plusBot = MenuUiHelper.secondaryButton(ctx, "+ BOT", () -> {
                actions.onClickSound();
                client.adminUpdateConfig(st.serverName, st.mapId, st.mode, st.matchMinutes, Math.min(10, st.botCount + 1), st.targetScore);
            });
            Button balBtn = MenuUiHelper.secondaryButton(ctx, "BALANCE", () -> {
                actions.onClickSound();
                client.adminBalance();
            });
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(0, MenuUiHelper.dp(ctx, 48), 1f);
            rlp.rightMargin = MenuUiHelper.dp(ctx, 4);
            botRow.addView(minusBot, rlp);
            botRow.addView(plusBot, rlp);
            botRow.addView(balBtn, new LinearLayout.LayoutParams(0, MenuUiHelper.dp(ctx, 48), 1f));
            MenuUiHelper.addMarginBottom(ctx, botRow, 6);
            adminCard.addView(botRow);

            LinearLayout annRow = new LinearLayout(ctx);
            annRow.setOrientation(LinearLayout.HORIZONTAL);
            EditText annIn = styledInput(ctx, "Broadcast announcement...", "", false);
            annRow.addView(annIn, new LinearLayout.LayoutParams(0, MenuUiHelper.dp(ctx, 48), 1f));
            Button annBtn = MenuUiHelper.secondaryButton(ctx, "ANNOUNCE", () -> {
                String m = annIn.getText().toString().trim();
                if (!m.isEmpty()) {
                    actions.onClickSound();
                    client.adminBroadcast(m);
                    annIn.setText("");
                }
            });
            LinearLayout.LayoutParams anlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, MenuUiHelper.dp(ctx, 48));
            anlp.leftMargin = MenuUiHelper.dp(ctx, 6);
            annRow.addView(annBtn, anlp);
            adminCard.addView(annRow);

            scrollBody.addView(adminCard);
        }

        panel.addView(MenuUiHelper.wrapScroll(ctx, scrollBody), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // Bottom action bar
        LinearLayout bottom = new LinearLayout(ctx);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        bottom.setPadding(0, MenuUiHelper.dp(ctx, 8), 0, 0);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0, MenuUiHelper.dp(ctx, 48), 1f);
        blp.rightMargin = MenuUiHelper.dp(ctx, 6);

        bottom.addView(MenuUiHelper.secondaryButton(ctx, "SWAP TEAM", () -> {
            actions.onClickSound();
            client.swapTeam();
        }), blp);

        if (isAdmin) {
            bottom.addView(MenuUiHelper.secondaryButton(ctx, "START (5s)", () -> {
                actions.onClickSound();
                client.adminStart(false);
            }), blp);
            bottom.addView(MenuUiHelper.primaryButton(ctx, "FORCE START", () -> {
                actions.onClickSound();
                client.adminStart(true);
            }), new LinearLayout.LayoutParams(0, MenuUiHelper.dp(ctx, 48), 1f));
        } else {
            boolean ready = client.isLocalReady();
            bottom.addView(MenuUiHelper.primaryButton(ctx, ready ? "UNREADY" : "READY UP", () -> {
                actions.onClickSound();
                client.setReady(!ready);
            }), new LinearLayout.LayoutParams(0, MenuUiHelper.dp(ctx, 48), 1f));
        }
        panel.addView(bottom);
        return panel;
    }

    private static EditText styledInput(Context ctx, String hint, String value, boolean password) {
        EditText et = new EditText(ctx);
        et.setHint(hint);
        if (value != null && !value.isEmpty()) et.setText(value);
        if (password) {
            et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        } else {
            et.setSingleLine(true);
        }
        et.setTextColor(ctx.getColor(R.color.text_primary));
        et.setHintTextColor(ctx.getColor(R.color.text_muted));
        et.setBackgroundResource(R.drawable.bg_card);
        et.setPadding(MenuUiHelper.dp(ctx, 10), MenuUiHelper.dp(ctx, 8), MenuUiHelper.dp(ctx, 10), MenuUiHelper.dp(ctx, 8));
        return et;
    }

    private static int parsePort(String raw, int fallback) {
        try {
            int p = Integer.parseInt(raw.trim());
            return (p >= 1 && p <= 65535) ? p : fallback;
        } catch (Exception ignored) {
            return fallback;
        }
    }

    private static String shortName(String s) {
        if (s == null) return "";
        int sp = s.indexOf(' ');
        String first = sp > 0 ? s.substring(0, sp) : s;
        return first.length() > 9 ? first.substring(0, 9) : first;
    }
}
