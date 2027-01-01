# TV Home

A small Android TV launcher, written for one TV (Hisense 75U75N, Android 12). Kotlin and Android's own views, no
other libraries, no background service. Its permissions are reading the TV's watch list, the internet, for the pictures on it,
the paintings, the aerial films, adding photos and updates, and installing its own updates. It installs beside the current launcher and replaces nothing
until it is chosen as Home.

- **Two looks:** Scenic (the clock stands behind the mountains, glass dock) and Gallery (paintings).
- **The paintings** are 24 a week from [the list](../art/list.txt), up to half of them of the season. A TV fetches
  each from the museum when its turn is near, keeps it at screen size (about 25 MB for all of them) and
  removes it when the week is over. Six are in the app, for a TV without internet.
- **More apps** takes the dock's place and gives it back.
- **Hold OK on a tile** for a small menu: move it, add it to the dock, take it off, or hide it.
- **Keep watching** shows the selected app's cards above the dock, from the TV's own watch list.
- **Screensaver** shows paintings, Apple's aerial films, your own photos or all of them, after a wait or from its tile in More apps.
- **Art mode**, a tile in More apps, makes the TV a painting on the wall. One stays for an hour or a day, Left and Right
  browse, and OK saves a favorite, which the TV keeps when its week is over. Settings, Art mode has the mat border, dimming in the
  evening, and how long it keeps the TV on, which is four hours after the last button to begin with.
- **Your photos** come from a phone: Settings, Screensaver, Your photos shows a code to scan. The page it opens is
  on the TV itself, for the home network only, and is gone when that screen is left.
- **Steam Deck tile** switches the TV to the Deck's HDMI input. With the Deck's network address set in Settings, it
  also sends a Wake-on-LAN signal.

- **Updates** install by themselves when Home is left: [docs/releases.md](../docs/releases.md).

## Where things live

**Settings live on the TV. Code and behavior live here.** Dock apps, hidden apps, the look, how often the background
changes and the Deck's input are chosen with the remote, and an update leaves them alone. Everything else is changed
in this folder, committed, pushed and then released.

| In `app/src/main/java/dev/lsands/tvhome` | What it does |
|---|---|
| `HomeActivity.kt` | Owns the screen: starts and stops the parts, sends each key to the right one |
| `looks/` | Every color, size and timing |
| `art/` | Which paintings this week has, fetching, keeping and removing them, and Art mode |
| `scene/` | Background, clock, and when the background changes |
| `dock/` | The row of tiles, the More apps animation, and coming back from an app |
| `tiles/` | One tile, which tiles go where, and the menu that holding OK opens |
| `watch/` | The Keep watching cards |
| `saver/` | The screensaver |
| `photos/` | The page phones send photos to, its QR code, and fitting a photo to the screen |
| `settings/` | The settings panel, and what the TV remembers |
| `update/` | Finding, downloading and installing new versions |
| `data/` | Installed apps, HDMI inputs, the watch list and its pictures |
| `CrashGuard.kt`, `PlainHome.kt` | After two crashes in a minute, Home is a plain list of apps |

Keep it fast: nothing runs while another app is in front, the timers are the clock (once a minute, which Art mode uses too) and
the screensaver, pictures are decoded at
the size they are shown, glass is a picture blurred ahead of time, and animations only move, scale and fade.

## Install

A TV that has TV Home updates itself. For a first install without building, see
[the guide](../docs/install-on-another-tv.md). To put your own build on a TV:

Needs JDK 17, the Android SDK (platform 34), and network debugging on in the TV's developer options.

```
cd home
./gradlew installOnTv -Ptv=<tv ip>
```

On Windows, `gradlew.bat installOnTv -Ptv=<tv ip>`. It runs the tests, builds and installs. It refuses if anything is
not committed and pushed, so the TV only runs code that is in the repo. The commit shows at the bottom of Settings.

The first run makes a signing key in `.tv-home` in your home folder. Back it up and never commit it: without it, an
update cannot replace the app on the TV without losing its settings.

Try it first by opening **TV Home** from the current launcher. To make it Home:

```
adb -s <tv ip>:5555 shell cmd package set-home-activity dev.lsands.tvhome/.HomeActivity
```

Leave the old launcher installed and enabled until this one has survived a few days and a restart. This TV can restart
over and over if it has no working Home app.
