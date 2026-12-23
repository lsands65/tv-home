# TV Home

A small Android TV launcher, written for one TV (Hisense 75U75N, Android 12). Kotlin and Android's own views, no
other libraries, no permissions, no background service. It installs beside the current launcher and replaces nothing
until it is chosen as Home.

- **Two looks:** Scenic (the clock stands behind the mountains, glass dock) and Gallery (paintings).
- **More apps** takes the dock's place and gives it back.
- **Steam Deck tile** switches the TV to the Deck's HDMI input.

## Where things live

**Settings live on the TV. Code and behavior live here.** Dock apps, hidden apps, the look, how often the background
changes and the Deck's input are chosen with the remote, and an update leaves them alone. Everything else is changed
in this folder, committed, pushed and then installed.

| In `app/src/main/java/dev/lsands/tvhome` | What it does |
|---|---|
| `HomeActivity.kt` | Owns the screen: starts and stops the parts, sends each key to the right one |
| `looks/` | Every color, size and timing |
| `scene/` | Background, clock, and when the background changes |
| `dock/` | The row of tiles and the More apps animation |
| `tiles/` | One tile, and which tiles go where |
| `settings/` | The settings panel, and what the TV remembers |
| `data/` | Installed apps, HDMI inputs |
| `CrashGuard.kt`, `PlainHome.kt` | After two crashes in a minute, Home is a plain list of apps |

Keep it fast: nothing runs while another app is in front, there is one timer (once a minute), pictures are decoded at
the size they are shown, glass is a picture blurred ahead of time, and animations only move, scale and fade.

## Install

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
