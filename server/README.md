# Frontline: Mobile Ops — Node.js Dedicated Server

Host your own **Frontline: Mobile Ops** multiplayer server with zero external npm dependencies.

## 1. Configure `config.json`
Edit `config.json` before starting the server:

```json
{
  "serverName": "Frontline Tactical Server #1",
  "host": "0.0.0.0",
  "port": 7777,
  "adminPass": "admin123",
  "maxPlayers": 12,
  "defaultMapId": "COASTAL_TOWN",
  "defaultMode": "TEAM_ELIMINATION",
  "matchDurationSec": 180,
  "targetScore": 25,
  "botCount": 4,
  "motd": "Welcome to Frontline Dedicated Server!"
}
```

> **Security Tip:** Change `adminPass` from `admin123` to a strong password before exposing the port publicly.

## 2. Run the Server
Requires **Node.js 16+**.

```bash
cd server
node server.js
```

You will see `FRONTLINE DEDICATED SERVER ONLINE` in the terminal.

## 3. Live Web Status Dashboard
Open `http://localhost:7777` (or `http://YOUR_SERVER_IP:7777`) in any browser to see:
- **SERVER ONLINE** badge, uptime, room phase & player count
- Waiting room roster & team assignments
- Live lobby chat & announcements
- Host/Admin control panel (sign in with your `adminPass`)

## 4. Connect from the Android Game
- **To Join as a Player:** Open **DEPLOY** (or **MULTIPLAYER → HOSTED SERVER**), enter your server **IP** and **Port** (default `7777`), and tap **JOIN SERVER**. You'll sit in the live waiting room until the host starts.
- **To Identify as Host / Admin:** Enter the server **IP**, **Port**, and your **`adminPass`** from `config.json`, then tap **JOIN AS HOST**. This unlocks Start Match, Map/Mode switching, Bot count, Balance Teams, Kick Player, and Broadcast announcements inside the waiting room.
