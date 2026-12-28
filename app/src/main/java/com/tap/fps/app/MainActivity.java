package com.tap.fps.app;

import android.app.Activity;
import android.content.Context;
import android.content.pm.ActivityInfo;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.hardware.display.DisplayManager;
import android.opengl.GLSurfaceView;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.view.Display;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.Surface;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import com.example.R;
import com.tap.fps.ai.BotController;
import com.tap.fps.ai.BotDifficulty;
import com.tap.fps.audio.SoundEngine;
import com.tap.fps.controls.FireJoystickView;
import com.tap.fps.controls.InputState;
import com.tap.fps.controls.VirtualJoystickView;
import com.tap.fps.engine.GameRenderer;
import com.tap.fps.game.GameHudSnapshot;
import com.tap.fps.game.GameMode;
import com.tap.fps.game.GameSimulation;
import com.tap.fps.maps.LightingVariant;
import com.tap.fps.maps.MapBuilder;
import com.tap.fps.maps.MapId;
import com.tap.fps.network.DedicatedServerClient;
import com.tap.fps.network.GameClient;
import com.tap.fps.network.GameHost;
import com.tap.fps.network.LanDiscovery;
import com.tap.fps.network.LanUtils;
import com.tap.fps.network.RoomInfo;
import com.tap.fps.performance.PerformanceMonitor;
import com.tap.fps.save.GameSettings;
import com.tap.fps.save.SaveData;
import com.tap.fps.save.SaveManager;
import com.tap.fps.ui.HudOverlayView;
import com.tap.fps.ui.MenuController;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity implements MenuController.HostActions, SensorEventListener {
    private GLSurfaceView glView;
    private HudOverlayView hudOverlay;
    private View lookDragZone;
    private View hudControls;
    private FrameLayout menuOverlay;
    private VirtualJoystickView joystick;
    private FireJoystickView fireJoystick;
    private FrameLayout actionCluster;

    private TextView txtAlphaScore, txtBravoScore, txtTimer, txtHpArmor, txtWeaponName, txtAmmo, txtRespawn, txtNetPing, txtMatchCash, txtEquipCd;
    private ProgressBar barHp, barArmor;
    private FrameLayout equipSlot;
    private ImageButton btnAim, btnReload, btnJump, btnCrouch, btnSprint, btnEquip, btnSwitch, btnShop, btnPause;

    private SaveManager saveManager;
    private SoundEngine soundEngine;
    private PerformanceMonitor perfMonitor;
    private GameSimulation sim;
    private GameRenderer renderer;
    private MenuController menuController;
    private final InputState inputState = new InputState();

    private final LanDiscovery lanDiscovery = new LanDiscovery();
    private final GameHost gameHost = new GameHost();
    private final GameClient gameClient = new GameClient();
    private final DedicatedServerClient dedicatedClient = new DedicatedServerClient();
    private String lastWaitingSig = "";
    private List<RoomInfo> cachedRooms = new ArrayList<>();
    private List<GameHost.LobbyPlayer> cachedLobbyPlayers = new ArrayList<>();
    private boolean isLobbyHost = false;
    private boolean isLobbyReady = false;
    private String lobbyStatus = "Ready";
    private boolean inMultiplayerMatch = false;

    private boolean paused = false;
    private boolean startupComplete = false;
    private int lastXpEarned = 0, lastCrEarned = 0;

    private SensorManager sensorManager;
    private Sensor gyroSensor;
    private DisplayManager displayManager;
    private Vibrator vibrator;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private long lastHudPostMs = 0L;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        saveManager = new SaveManager(this);
        soundEngine = new SoundEngine(this);
        soundEngine.applySettings(saveManager.getData().settings);
        perfMonitor = new PerformanceMonitor();
        sim = new GameSimulation();
        sim.startMenuShowcase(saveManager.getData());

        sensorManager = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
        if (sensorManager != null) gyroSensor = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE);
        displayManager = getSystemService(DisplayManager.class);
        vibrator = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);

        bindViews();
        applyOrientationLock();
        enableImmersiveFullscreen();

        // Use OpenGL ES 2.0 context for fastest, universal EGL startup (ShaderProgram supports both ES 3.0 & ES 2.0).
        glView.setEGLContextClientVersion(2);
        glView.setPreserveEGLContextOnPause(true);
        renderer = new GameRenderer(this, sim, perfMonitor, saveManager.getData().settings);
        glView.setRenderer(renderer);
        glView.setRenderMode(GLSurfaceView.RENDERMODE_CONTINUOUSLY);

        sim.setListener(new GameSimulation.EventListener() {
            @Override public void onPlaySound(SoundEngine.Sfx sfx, float x, float y, float z, boolean local) {
                if (local || sim.localPlayer == null) {
                    soundEngine.play(sfx);
                } else {
                    float maxDist = sfx.isGunShot() ? 85f : 48f;
                    soundEngine.playSpatial(sfx, x, y, z,
                            sim.localPlayer.x, sim.localPlayer.y, sim.localPlayer.z,
                            (float) Math.toRadians(sim.localPlayer.yawDeg), maxDist);
                }
            }
            @Override public void onHaptic(int strengthMs) { triggerHaptic(strengthMs); }
            @Override public void onCameraShake(float amount) { renderer.getCamera().addShake(amount); }
            @Override public void onMatchFinished(boolean won, int xp, int cr) {
                lastXpEarned = xp;
                lastCrEarned = cr;
                saveManager.saveAsync();
                mainHandler.postDelayed(() -> {
                    if (sim.matchEnded && sim.matchActive) {
                        setHudVisible(false);
                        GameHudSnapshot snap = sim.buildHudSnapshot(perfMonitor.getShortReport(), lobbyStatus, gameClient.getPingMs());
                        menuController.showResultsScreen(snap, lastXpEarned, lastCrEarned);
                    }
                }, 1400);
            }
            @Override public void onNetEvent(String eventType, String payload) {
                if (isLobbyHost && inMultiplayerMatch) {
                    gameHost.broadcastEvent(eventType, payload);
                }
            }
        });

        renderer.setFrameCallback(new GameRenderer.FrameCallback() {
            @Override public void onRenderFrame(float dt) {
                if (paused) return;
                InputState frameInput = inputState.consumeFrame();
                if (sim.isNetworkClient && gameClient.isConnected()) {
                    gameClient.sendInput(frameInput);
                    gameClient.applyInterpolation(dt);
                }
                sim.step(dt, frameInput, saveManager.getData().settings);

                long now = System.currentTimeMillis();
                if (sim.matchActive && now - lastHudPostMs >= 33L) {
                    lastHudPostMs = now;
                    String netText = inMultiplayerMatch
                            ? (dedicatedClient.isConnected()
                                ? (dedicatedClient.isAdmin() ? "HOST " : "SRV ") + dedicatedClient.getPingMs() + "ms"
                                : (isLobbyHost ? "HOST (" + LanUtils.getLocalIpv4() + ")" : "LAN " + gameClient.getPingMs() + "ms"))
                            : "";
                    int hudPing = dedicatedClient.isConnected() ? dedicatedClient.getPingMs() : gameClient.getPingMs();
                    GameHudSnapshot snap = sim.buildHudSnapshot(perfMonitor.getShortReport(), netText, hudPing);
                    mainHandler.post(() -> updateHudViews(snap));
                }
            }
            @Override public void onMarkersProjected(List<GameHudSnapshot.ScreenMarker> markers) {
                hudOverlay.setScreenMarkers(markers);
            }
        });

        setupControls();
        setupNetworkListeners();

        menuController = new MenuController(this, menuOverlay, this);
        menuController.showSplash("INITIALIZING 3D ENGINE & SHADERS...");
        if (saveManager.wasRecoveredFromCorruption()) {
            Toast.makeText(this, "Save data recovered from backup.", Toast.LENGTH_SHORT).show();
        }
        mainHandler.postDelayed(() -> {
            startupComplete = true;
            soundEngine.startMusic();
            menuController.showMainMenu();
        }, 1200);
    }

    private void bindViews() {
        glView = findViewById(R.id.gl_surface_view);
        hudOverlay = findViewById(R.id.hud_overlay);
        lookDragZone = findViewById(R.id.look_drag_zone);
        hudControls = findViewById(R.id.hud_controls);
        menuOverlay = findViewById(R.id.menu_overlay);
        joystick = findViewById(R.id.virtual_joystick);
        actionCluster = findViewById(R.id.action_cluster);

        txtAlphaScore = findViewById(R.id.txt_alpha_score);
        txtBravoScore = findViewById(R.id.txt_bravo_score);
        txtTimer = findViewById(R.id.txt_match_timer);
        txtHpArmor = findViewById(R.id.txt_hp_armor);
        txtWeaponName = findViewById(R.id.txt_weapon_name);
        txtAmmo = findViewById(R.id.txt_ammo);
        txtRespawn = findViewById(R.id.txt_respawn);
        txtNetPing = findViewById(R.id.txt_net_ping);
        txtMatchCash = findViewById(R.id.txt_match_cash);
        txtEquipCd = findViewById(R.id.txt_equip_cd);
        equipSlot = findViewById(R.id.equip_slot);
        barHp = findViewById(R.id.bar_hp);
        barArmor = findViewById(R.id.bar_armor);

        fireJoystick = findViewById(R.id.fire_joystick);
        btnAim = findViewById(R.id.btn_aim);
        btnReload = findViewById(R.id.btn_reload);
        btnJump = findViewById(R.id.btn_jump);
        btnCrouch = findViewById(R.id.btn_crouch);
        btnSprint = findViewById(R.id.btn_sprint);
        btnEquip = findViewById(R.id.btn_equip);
        btnSwitch = findViewById(R.id.btn_switch);
        btnShop = findViewById(R.id.btn_hud_shop);
        btnPause = findViewById(R.id.btn_hud_pause);
    }

    private void setupControls() {
        joystick.setListener((x, y) -> {
            synchronized (inputState) {
                inputState.moveX = x;
                inputState.moveY = y;
            }
        });

        // Camera drag look area (uses per-pointer coords + pointer ID so walking/firing never breaks swipe-look)
        lookDragZone.setOnTouchListener(new View.OnTouchListener() {
            private float lastX, lastY;
            private int ptrId = -1;
            @Override public boolean onTouch(View v, MotionEvent e) {
                int act = e.getActionMasked();
                if (act == MotionEvent.ACTION_DOWN || act == MotionEvent.ACTION_POINTER_DOWN) {
                    int idx = e.getActionIndex();
                    if (ptrId == -1) {
                        ptrId = e.getPointerId(idx);
                        lastX = e.getX(idx);
                        lastY = e.getY(idx);
                    }
                    return true;
                } else if (act == MotionEvent.ACTION_MOVE) {
                    if (ptrId == -1 && e.getPointerCount() > 0) {
                        ptrId = e.getPointerId(0);
                        lastX = e.getX(0);
                        lastY = e.getY(0);
                        return true;
                    }
                    int idx = e.findPointerIndex(ptrId);
                    if (idx >= 0) {
                        float nx = e.getX(idx);
                        float ny = e.getY(idx);
                        inputState.addLookDelta((nx - lastX) * 0.24f, (ny - lastY) * 0.20f);
                        lastX = nx;
                        lastY = ny;
                    }
                    return true;
                } else if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_POINTER_UP || act == MotionEvent.ACTION_CANCEL) {
                    int idx = e.getActionIndex();
                    if (act == MotionEvent.ACTION_CANCEL || act == MotionEvent.ACTION_UP || e.getPointerId(idx) == ptrId) {
                        ptrId = -1;
                    }
                    return true;
                }
                return false;
            }
        });

        // Click-and-swipe Fire button (sniper rifles open big scope on hold, fire on release!)
        fireJoystick.setTapToggleMode(!saveManager.getData().settings.holdToFire);
        fireJoystick.setListener(new FireJoystickView.Listener() {
            @Override public void onFireChanged(boolean fireHeld, boolean justPressed) {
                synchronized (inputState) {
                    inputState.fireHeld = fireHeld;
                    if (justPressed) inputState.fireJustPressed = true;
                }
            }
            @Override public void onAimDelta(float deltaYaw, float deltaPitch) {
                inputState.addLookDelta(deltaYaw, deltaPitch);
            }
            @Override public void onScopeHoldChanged(boolean scopeHeld) {
                synchronized (inputState) {
                    inputState.scopeHold = scopeHeld;
                }
            }
            @Override public void onReleaseShot() {
                synchronized (inputState) {
                    inputState.fireReleaseShot = true;
                }
            }
        });

        // Allow smooth aim-dragging while holding ADS
        btnAim.setOnTouchListener(new View.OnTouchListener() {
            private float lastX, lastY;
            private int ptrId = -1;
            @Override public boolean onTouch(View v, MotionEvent e) {
                int act = e.getActionMasked();
                int idx = e.getActionIndex();
                if (act == MotionEvent.ACTION_DOWN || act == MotionEvent.ACTION_POINTER_DOWN) {
                    if (ptrId == -1) {
                        ptrId = e.getPointerId(idx);
                        lastX = e.getX(idx);
                        lastY = e.getY(idx);
                    }
                    synchronized (inputState) { inputState.aimHeld = true; }
                    return true;
                } else if (act == MotionEvent.ACTION_MOVE && ptrId != -1) {
                    int pIdx = e.findPointerIndex(ptrId);
                    if (pIdx >= 0) {
                        float nx = e.getX(pIdx);
                        float ny = e.getY(pIdx);
                        inputState.addLookDelta((nx - lastX) * 0.22f, (ny - lastY) * 0.18f);
                        lastX = nx;
                        lastY = ny;
                    }
                    return true;
                } else if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_POINTER_UP || act == MotionEvent.ACTION_CANCEL) {
                    if (act == MotionEvent.ACTION_CANCEL || act == MotionEvent.ACTION_UP || e.getPointerId(idx) == ptrId) {
                        ptrId = -1;
                        synchronized (inputState) { inputState.aimHeld = false; }
                    }
                    return true;
                }
                return true;
            }
        });

        btnSprint.setOnTouchListener((v, e) -> {
            int act = e.getActionMasked();
            if (act == MotionEvent.ACTION_DOWN || act == MotionEvent.ACTION_POINTER_DOWN) {
                synchronized (inputState) { inputState.sprintHeld = true; }
            } else if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_POINTER_UP || act == MotionEvent.ACTION_CANCEL) {
                synchronized (inputState) { inputState.sprintHeld = false; }
            }
            return true;
        });

        btnJump.setOnClickListener(v -> { synchronized (inputState) { inputState.jumpReq = true; inputState.vaultReq = true; } });
        btnReload.setOnClickListener(v -> { synchronized (inputState) { inputState.reloadReq = true; } });
        btnCrouch.setOnClickListener(v -> { synchronized (inputState) { inputState.crouchToggleReq = true; } });
        btnEquip.setOnClickListener(v -> { synchronized (inputState) { inputState.equipReq = true; } });
        btnSwitch.setOnClickListener(v -> { synchronized (inputState) { inputState.switchWeaponReq = true; } });
        btnShop.setOnClickListener(v -> {
            onClickSound();
            if (!sim.isNetworkClient) {
                resetTouchInputs();
                paused = true;
                setHudVisible(false);
                menuController.showInMatchShopScreen();
            }
        });
        btnPause.setOnClickListener(v -> {
            onClickSound();
            resetTouchInputs();
            paused = true;
            setHudVisible(false);
            menuController.showPauseMenu();
        });

        applyControlLayoutSettings();
    }

    private void applyControlLayoutSettings() {
        GameSettings s = saveManager.getData().settings;
        float dp = getResources().getDisplayMetrics().density;
        actionCluster.setAlpha(s.buttonOpacity);
        joystick.setAlpha(s.buttonOpacity);
        actionCluster.setScaleX(s.buttonScale);
        actionCluster.setScaleY(s.buttonScale);

        FrameLayout.LayoutParams jlp = (FrameLayout.LayoutParams) joystick.getLayoutParams();
        FrameLayout.LayoutParams alp = (FrameLayout.LayoutParams) actionCluster.getLayoutParams();
        jlp.gravity = Gravity.BOTTOM | (s.leftHanded ? Gravity.END : Gravity.START);
        alp.gravity = Gravity.BOTTOM | (s.leftHanded ? Gravity.START : Gravity.END);
        joystick.setLayoutParams(jlp);
        actionCluster.setLayoutParams(alp);

        applyPerControl(joystick, "move", s, dp, s.joystickScale);
        applyPerControl(fireJoystick, "fire", s, dp, 1f);
        applyPerControl(btnAim, "aim", s, dp, 1f);
        applyPerControl(btnJump, "jump", s, dp, 1f);
        applyPerControl(btnReload, "reload", s, dp, 1f);
        applyPerControl(btnCrouch, "crouch", s, dp, 1f);
        applyPerControl(btnSprint, "sprint", s, dp, 1f);
        applyPerControl(equipSlot, "equip", s, dp, 1f);
        applyPerControl(btnSwitch, "switch", s, dp, 1f);

        applyPreferredRefreshRate(s.targetFps);
    }

    private void applyPerControl(View v, String key, GameSettings s, float dp, float baseScale) {
        if (v == null) return;
        float[] st = s.getControlLayout(key);
        v.setTranslationX(st[0] * dp);
        v.setTranslationY(st[1] * dp);
        float sc = baseScale * st[2];
        v.setScaleX(sc);
        v.setScaleY(sc);
    }

    private void applyPreferredRefreshRate(int targetFps) {
        try {
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            lp.preferredRefreshRate = targetFps;
            getWindow().setAttributes(lp);
        } catch (Exception ignored) {
        }
    }

    private void setupNetworkListeners() {
        lanDiscovery.setListener(rooms -> mainHandler.post(() -> {
            cachedRooms = rooms;
        }));

        gameHost.setListener(new GameHost.Listener() {
            @Override public void onLobbyUpdated(List<GameHost.LobbyPlayer> players) {
                mainHandler.post(() -> {
                    cachedLobbyPlayers = players;
                    if (isLobbyHost && !inMultiplayerMatch) menuController.showLobby();
                });
            }
            @Override public void onStatus(String message) {
                mainHandler.post(() -> { lobbyStatus = message; });
            }
        });

        gameClient.setListener(new GameClient.Listener() {
            @Override public void onConnected(int assignedId, int team, MapId mapId, GameMode mode, int minutes, int botCount) {
                mainHandler.post(() -> {
                    isLobbyHost = false;
                    lobbyStatus = "Connected to host | Team " + (team == 0 ? "ALPHA" : "BRAVO");
                    menuController.showLobby();
                });
            }
            @Override public void onLobbyUpdated(List<GameHost.LobbyPlayer> players) {
                mainHandler.post(() -> {
                    cachedLobbyPlayers = players;
                    if (!inMultiplayerMatch) menuController.showLobby();
                });
            }
            @Override public void onMatchStart(MapId mapId, GameMode mode, int minutes) {
                mainHandler.post(() -> {
                    inMultiplayerMatch = true;
                    sim.isMenuShowcase = false;
                    sim.isNetworkClient = true;
                    sim.matchActive = true;
                    sim.matchEnded = false;
                    sim.mode = mode;
                    sim.map = MapBuilder.build(mapId, mapId.defaultLighting);
                    sim.combatants.clear();
                    paused = false;
                    soundEngine.setCombatMusic(true);
                    menuController.hide();
                    setHudVisible(true);
                });
            }
            @Override public void onDisconnected(String reason) {
                mainHandler.post(() -> {
                    Toast.makeText(MainActivity.this, reason, Toast.LENGTH_SHORT).show();
                    inMultiplayerMatch = false;
                    onLeaveMatch();
                });
            }
            @Override public void onStatus(String msg) {
                mainHandler.post(() -> lobbyStatus = msg);
            }
        });

        dedicatedClient.setListener(new DedicatedServerClient.Listener() {
            @Override public void onJoined(DedicatedServerClient.ServerState state, boolean isAdmin) {
                mainHandler.post(() -> {
                    saveManager.getData().rememberServer(dedicatedClient.getHostIp(), dedicatedClient.getHostPort());
                    saveManager.saveAsync();
                    lastWaitingSig = buildWaitingSignature(state);
                    Toast.makeText(MainActivity.this,
                            isAdmin ? "Joined as SERVER HOST [ADMIN]" : "Joined Waiting Room!",
                            Toast.LENGTH_SHORT).show();
                    menuController.showDedicatedWaitingRoom();
                });
            }
            @Override public void onStateUpdated(DedicatedServerClient.ServerState state) {
                mainHandler.post(() -> {
                    if (!inMultiplayerMatch && dedicatedClient.isConnected() && menuOverlay.getVisibility() == View.VISIBLE) {
                        String sig = buildWaitingSignature(state);
                        if (!sig.equals(lastWaitingSig)) {
                            lastWaitingSig = sig;
                            menuController.showDedicatedWaitingRoom();
                        }
                    }
                });
            }
            @Override public void onMatchStart(DedicatedServerClient.ServerState state) {
                mainHandler.post(() -> {
                    inMultiplayerMatch = true;
                    paused = false;
                    resetTouchInputs();
                    sim.startMatch(state.mapId, state.mapId.defaultLighting, state.mode,
                            state.matchMinutes, BotDifficulty.REGULAR,
                            Math.max(1, state.botCount), saveManager.getData(), false);
                    soundEngine.setCombatMusic(true);
                    menuController.hide();
                    setHudVisible(true);
                    Toast.makeText(MainActivity.this, "Match started on " + state.serverName, Toast.LENGTH_SHORT).show();
                });
            }
            @Override public void onReturnToWaitingRoom(DedicatedServerClient.ServerState state) {
                mainHandler.post(() -> {
                    inMultiplayerMatch = false;
                    paused = false;
                    resetTouchInputs();
                    sim.startMenuShowcase(saveManager.getData());
                    soundEngine.setCombatMusic(false);
                    setHudVisible(false);
                    menuController.showDedicatedWaitingRoom();
                });
            }
            @Override public void onError(String message) {
                mainHandler.post(() -> Toast.makeText(MainActivity.this, message, Toast.LENGTH_LONG).show());
            }
            @Override public void onDisconnected(String reason) {
                mainHandler.post(() -> {
                    Toast.makeText(MainActivity.this, reason, Toast.LENGTH_SHORT).show();
                    inMultiplayerMatch = false;
                    setHudVisible(false);
                    menuController.showHostedServerScreen();
                });
            }
        });
    }

    private void updateHudViews(GameHudSnapshot snap) {
        GameSettings s = saveManager.getData().settings;
        hudOverlay.updateSnapshot(snap, s.hitIndicators, s.showPerfStats);

        txtAlphaScore.setText(String.valueOf(snap.alphaScore));
        txtBravoScore.setText(String.valueOf(snap.bravoScore));
        int secs = Math.max(0, (int) snap.timeRemainingSec);
        txtTimer.setText(String.format(Locale.US, "%02d:%02d", secs / 60, secs % 60));

        txtHpArmor.setText(String.format(Locale.US, "HP %d | AR %d", Math.round(snap.health), Math.round(snap.armor)));
        barHp.setMax(Math.max(1, Math.round(snap.maxHealth)));
        barHp.setProgress(Math.round(snap.health));
        barArmor.setMax(Math.max(1, Math.round(snap.maxArmor)));
        barArmor.setProgress(Math.round(snap.armor));

        txtWeaponName.setText(snap.weaponName.toUpperCase(Locale.US));
        txtAmmo.setText(snap.reloading ? "RELOADING" : (snap.mag + " / " + snap.reserve));
        txtMatchCash.setText("$" + snap.matchCash);

        if (sim.localPlayer != null) {
            boolean isSniper = sim.localPlayer.getActiveWeapon().weaponClass == com.tap.fps.weapons.WeaponDef.WeaponClass.RAIL;
            fireJoystick.setReleaseToFireMode(s.sniperReleaseFire && isSniper);
        }

        if (snap.equipCooldown > 0.1f) {
            txtEquipCd.setVisibility(View.VISIBLE);
            txtEquipCd.setText(String.valueOf((int) Math.ceil(snap.equipCooldown)));
            btnEquip.setAlpha(0.42f);
        } else {
            txtEquipCd.setVisibility(View.GONE);
            btnEquip.setAlpha(1.0f);
        }

        if (!snap.netStatus.isEmpty()) {
            txtNetPing.setVisibility(View.VISIBLE);
            txtNetPing.setText(snap.netStatus);
        } else {
            txtNetPing.setVisibility(View.GONE);
        }

        if (!snap.alive && !snap.matchEnded) {
            txtRespawn.setVisibility(View.VISIBLE);
            txtRespawn.setText("RESPAWNING IN " + Math.max(1, (int) Math.ceil(snap.respawnTimer)) + "...");
        } else {
            txtRespawn.setVisibility(View.GONE);
        }
    }

    private void resetTouchInputs() {
        if (fireJoystick != null) fireJoystick.reset();
        inputState.reset();
    }

    private void setHudVisible(boolean visible) {
        int vis = visible ? View.VISIBLE : View.GONE;
        hudOverlay.setVisibility(vis);
        lookDragZone.setVisibility(vis);
        hudControls.setVisibility(vis);
    }

    private void applyOrientationLock() {
        int mode = saveManager.getData().settings.orientationMode;
        if (mode == GameSettings.ORIENTATION_LANDSCAPE_LEFT) {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
        } else if (mode == GameSettings.ORIENTATION_LANDSCAPE_RIGHT) {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE);
        } else {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
        }
    }

    private void enableImmersiveFullscreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            WindowInsetsController ctrl = getWindow().getInsetsController();
            if (ctrl != null) {
                ctrl.hide(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
                ctrl.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        } else {
            getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                            | View.SYSTEM_UI_FLAG_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        }
    }

    private void triggerHaptic(int ms) {
        if (!saveManager.getData().settings.hapticFeedback || vibrator == null) return;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE));
            } else {
                vibrator.vibrate(ms);
            }
        } catch (Exception ignored) {
        }
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (paused || !sim.matchActive) return;
        GameSettings s = saveManager.getData().settings;
        if (!s.gyroEnabled || event.sensor.getType() != Sensor.TYPE_GYROSCOPE) return;

        int rotation = Surface.ROTATION_0;
        if (displayManager != null) {
            Display d = displayManager.getDisplay(Display.DEFAULT_DISPLAY);
            if (d != null) rotation = d.getRotation();
        }
        float gx = event.values[0];
        float gy = event.values[1];
        float yawDelta = (rotation == Surface.ROTATION_270 ? -gx : gx) * s.gyroSensitivity * 2.2f;
        float pitchDelta = (rotation == Surface.ROTATION_270 ? gy : -gy) * s.gyroSensitivity * 2.0f;
        inputState.addLookDelta(yawDelta, pitchDelta);
    }

    @Override public void onAccuracyChanged(Sensor sensor, int accuracy) {}

    // ---- MenuController.HostActions ----
    @Override public SaveData getSave() { return saveManager.getData(); }
    @Override public void onClickSound() { soundEngine.play(SoundEngine.Sfx.UI_CLICK); }

    @Override
    public void onStartOfflineMatch(MapId map, LightingVariant light, GameMode mode,
                                    int minutes, BotDifficulty diff, int teamSize, boolean tutorial) {
        inMultiplayerMatch = false;
        paused = false;
        resetTouchInputs();
        sim.startMatch(map, light, mode, minutes, diff, teamSize, saveManager.getData(), tutorial);
        soundEngine.setCombatMusic(true);
        menuController.hide();
        setHudVisible(true);
    }

    @Override public void onResumeMatch() {
        paused = false;
        menuController.hide();
        setHudVisible(true);
    }

    @Override public void onLeaveMatch() {
        paused = false;
        inMultiplayerMatch = false;
        resetTouchInputs();
        gameHost.stop();
        gameClient.disconnect();
        if (dedicatedClient.isConnected()) {
            dedicatedClient.markMatchExited();
            sim.startMenuShowcase(saveManager.getData());
            soundEngine.setCombatMusic(false);
            setHudVisible(false);
            menuController.showDedicatedWaitingRoom();
            return;
        }
        sim.startMenuShowcase(saveManager.getData());
        soundEngine.setCombatMusic(false);
        setHudVisible(false);
        menuController.showMainMenu();
    }

    @Override public void onSquadCommand(BotController.SquadCommand cmd) {
        sim.squadCommand = cmd;
        Toast.makeText(this, "Squad command: " + cmd.name(), Toast.LENGTH_SHORT).show();
    }

    @Override public void onLoadoutChanged() {
        sim.refreshShowcaseLoadout(saveManager.getData());
        saveManager.saveAsync();
    }

    private int lastAppliedTexSize = -1;
    private float lastAppliedRenderScale = -1f;

    @Override public void onSettingsChanged() {
        GameSettings s = saveManager.getData().settings;
        fireJoystick.setTapToggleMode(!s.holdToFire);
        soundEngine.applySettings(s);
        if (Math.abs(s.renderScaleOverride - lastAppliedRenderScale) > 0.005f) {
            lastAppliedRenderScale = s.renderScaleOverride;
            perfMonitor.syncRenderScale(s.renderScaleOverride);
        }
        applyOrientationLock();
        applyControlLayoutSettings();
        int desiredTexSize = s.getResolvedTextureSize();
        if (desiredTexSize != lastAppliedTexSize) {
            lastAppliedTexSize = desiredTexSize;
            glView.queueEvent(() -> renderer.rebuildTexturesIfNeeded());
        }
        saveManager.saveAsync();
    }

    @Override public void onSaveDataChanged() { saveManager.saveAsync(); }

    @Override public void onScanLanRooms() { lanDiscovery.startScanning(); }
    @Override public void onStopLanScan() { lanDiscovery.stopScanning(); }

    @Override public void onCreateLanRoom(String roomName, String roomCode, MapId map, GameMode mode, int minutes, int botCount) {
        SaveData d = saveManager.getData();
        int maxP = mode == GameMode.DUEL_1V1 ? 2 : (mode == GameMode.TEAM_2V2 ? 4 : 6);
        RoomInfo info = new RoomInfo(roomName.isEmpty() ? d.playerName + "'s Room" : roomName,
                d.playerName, LanUtils.getLocalIpv4(), roomCode, map, mode, 1, maxP, botCount, minutes, 1);
        isLobbyHost = true;
        isLobbyReady = true;
        gameHost.startHosting(info, d.selectedCharacterId, d.primaryWeaponId, sim);
        menuController.showLobby();
    }

    @Override public void onJoinLanRoom(String ip, String code) {
        if (!LanUtils.isValidIpv4(ip)) {
            Toast.makeText(this, "Enter a valid local IPv4 address.", Toast.LENGTH_SHORT).show();
            return;
        }
        SaveData d = saveManager.getData();
        isLobbyHost = false;
        isLobbyReady = false;
        lobbyStatus = "Connecting to " + ip + "...";
        gameClient.connect(ip, code, d.playerName, d.selectedCharacterId, d.primaryWeaponId, sim);
        menuController.showLobby();
    }

    @Override public void onToggleReady() {
        isLobbyReady = !isLobbyReady;
        gameClient.setReady(isLobbyReady);
        menuController.showLobby();
    }

    @Override public void onSwapTeam() {
        if (!isLobbyHost) gameClient.setTeam(1);
    }

    @Override public void onHostStartMatch() {
        if (!isLobbyHost || gameHost.getRoomInfo() == null) return;
        RoomInfo r = gameHost.getRoomInfo();
        inMultiplayerMatch = true;
        paused = false;
        resetTouchInputs();
        sim.startMatch(r.mapId, r.mapId.defaultLighting, r.mode, r.matchMinutes, BotDifficulty.REGULAR, Math.max(1, r.botCount), saveManager.getData(), false);
        gameHost.startMatchBroadcast(r.mapId, r.mode);
        soundEngine.setCombatMusic(true);
        menuController.hide();
        setHudVisible(true);
    }

    @Override public void onLeaveLobby() {
        gameHost.stop();
        gameClient.disconnect();
        isLobbyHost = false;
        inMultiplayerMatch = false;
    }

    @Override public boolean isLobbyHost() { return isLobbyHost; }
    @Override public boolean isLobbyReady() { return isLobbyReady; }
    @Override public String getLobbyStatus() { return lobbyStatus; }
    @Override public List<GameHost.LobbyPlayer> getLobbyPlayers() { return cachedLobbyPlayers; }
    @Override public List<RoomInfo> getLanRooms() { return cachedRooms; }
    @Override public String getGpuSummary() {
        return (perfMonitor.isEs3Supported() ? "OpenGL ES 3.0" : "OpenGL ES 2.0 Fallback")
                + " | " + perfMonitor.getGlRendererInfo();
    }
    @Override public int getMatchCash() { return sim.matchCash; }
    @Override public boolean onBuyWeaponInMatch(String weaponId) { return sim.buyWeaponInMatch(weaponId); }
    @Override public boolean onBuyAttachmentInMatch(String attId) { return sim.buyAttachmentInMatch(attId); }
    @Override public boolean onBuyEquipmentInMatch(String eqId) { return sim.buyEquipmentInMatch(eqId); }
    @Override public boolean onBuySupplyInMatch(String supplyType) { return sim.buySupplyInMatch(supplyType); }
    @Override public void onApplySkinInMatch(String skinId) { sim.applyWeaponSkinInMatch(skinId); }

    @Override
    public void onCheckDedicatedServer(String ip, int port, MenuController.ServerCheckCallback cb) {
        dedicatedClient.pingServer(ip, port, (online, summary, st, ping) ->
                mainHandler.post(() -> cb.onResult(online, summary)));
    }

    @Override
    public void onJoinDedicatedServer(String ip, int port, String adminPass) {
        SaveData d = saveManager.getData();
        inMultiplayerMatch = false;
        dedicatedClient.joinServer(ip, port, d.playerName, d.selectedCharacterId, d.primaryWeaponId, adminPass, sim);
    }

    @Override
    public void onLeaveDedicatedServer() {
        dedicatedClient.disconnect();
        inMultiplayerMatch = false;
    }

    @Override
    public DedicatedServerClient getDedicatedClient() {
        return dedicatedClient;
    }

    @Override
    protected void onResume() {
        super.onResume();
        enableImmersiveFullscreen();
        glView.onResume();
        if (startupComplete) {
            soundEngine.startMusic();
        }
        if (sensorManager != null && gyroSensor != null) {
            sensorManager.registerListener(this, gyroSensor, SensorManager.SENSOR_DELAY_GAME);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        resetTouchInputs();
        if (sensorManager != null) sensorManager.unregisterListener(this);
        glView.onPause();
        soundEngine.stopMusic();
        saveManager.saveAsync();
    }

    @SuppressWarnings("deprecation")
    @Override
    public void onBackPressed() {
        if (sim.matchActive && !paused && !sim.matchEnded) {
            resetTouchInputs();
            paused = true;
            setHudVisible(false);
            menuController.showPauseMenu();
        } else if (paused) {
            onResumeMatch();
        } else if (inMultiplayerMatch || isLobbyHost || gameClient.isConnected() || dedicatedClient.isConnected()) {
            onLeaveLobby();
            dedicatedClient.disconnect();
            menuController.showMainMenu();
        } else {
            super.onBackPressed();
        }
    }

    private static String buildWaitingSignature(DedicatedServerClient.ServerState st) {
        if (st == null) return "";
        StringBuilder sb = new StringBuilder();
        sb.append(st.serverName).append('|').append(st.phase).append('|').append(st.countdownSec)
                .append('|').append(st.mapId).append('|').append(st.mode).append('|').append(st.botCount)
                .append('|').append(st.chat.size()).append('|').append(st.announcement).append('|');
        for (DedicatedServerClient.RemotePlayer p : st.players) {
            sb.append(p.id).append(':').append(p.team).append(':').append(p.ready).append(':').append(p.isAdmin).append(',');
        }
        return sb.toString();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        lanDiscovery.stopScanning();
        gameHost.stop();
        gameClient.disconnect();
        dedicatedClient.release();
        soundEngine.release();
        saveManager.shutdown();
    }
}
