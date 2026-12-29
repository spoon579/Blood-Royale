# Blood Royale companion

Keeps track of a game of Blood Royale (Games Workshop, 1987) for three to five
players. A tablet in the middle shows the whole of Europe, and everyone runs
their own country and family from their phone. You still need the board game:
the pieces move on the real board.

Personal project, not connected with Games Workshop. It runs entirely on the
local Wi-Fi, with no internet or accounts.

## Playing

1. Open Blood Royale on the tablet.
2. Each player scans the QR code, picks a country and types a name. Nothing to install.
3. Choose the length of the game on the tablet and tap Start.
4. In the first game, tap provinces on the tablet to mark each resource area and
   capital shown on the board. The rulebook doesn't list them all. The tablet
   remembers them for next time.

Each step moves on when everyone taps **I'm done**. In the movement rounds
players go one at a time, in the order drawn.

| On the tablet, for everyone | Only on your own phone |
| --- | --- |
| Year, step and who is being waited for | Your Crowns |
| Who holds each province, famine, rebellion | Terms of your contracts, unless you share them |
| Rulers, heirs, armies and fleets | Marriage offers to and from you |
| Events, battles, births, deaths, weddings | Your tax choice, until all are revealed |

If a phone locks or loses the Wi-Fi, come back to the page. If someone changes
phones, free their seat in the tablet's Menu and scan again. Closing the app on
the tablet doesn't lose the game. **Undo**, **Fix** and tapping a province on the
tablet put mistakes right.

A TV or second screen on the same Wi-Fi can show the table at `/watch`, after the
address under the QR code.

### What it covers

The basic game, plus three optional rules: the four-character start, rolled
monarchs and the third movement round. The three-player aristocratic family is
included. Event cards, neutral provinces, governors and moving the capitals are
not. It doesn't know where pieces stand on the board, so players enter
their own units for a battle.

## Getting the APK

Every push to `main` is tested and built by GitHub Actions. The newest build is
always `blood-royale.apk` on the **Latest build** release. Open that release on the
tablet, download the file and allow the install. Needs Android 9 or later.

## How it works

- `assets/engine.js` is the whole game: rules, state, and what each screen shows.
  It runs in the table page on the tablet. Phones send taps and draw the HTML
  they are sent, so secrets never reach the wrong phone.
- `Server` and `Hub` are a small web server that passes messages between them and
  saves the game. They know no rules. Only the tablet itself can open `/table`.
- An action that needs an answer (or a real dice roll) stops, asks that player, and
  is run again from the start with the answer and the same dice. That lets
  everyone act at once.

## Trying it on a computer

Needs a JDK (17 or later). From the repo folder:

```
mkdir -p out
javac -d out app/src/main/java/com/spoon579/bloodroyale/Hub.java \
  app/src/main/java/com/spoon579/bloodroyale/Server.java \
  app/src/test/java/com/spoon579/bloodroyale/DevServer.java
java -cp out com.spoon579.bloodroyale.DevServer
```

Open `http://localhost:8110/table`, and `http://localhost:8110` in separate private
windows for the players. To use real phones, pass the port and the computer's
address: `DevServer 8110 192.168.1.20`.

`node tests/rules.js` checks the rulebook's worked examples and plays whole games at random.
