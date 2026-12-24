# Install TV Home on someone else's TV

For the assistant (or person) doing the installing. The owner needs the TV, its remote and a few minutes. They do not
need this repo.

TV Home was written for one TV, a Hisense 75U75N with Android 12, and **has not been installed on any other**. Nothing
in it should stop it from working elsewhere, but treat the first install on a new model as a test. Everything below can
be undone, as long as the TV's own launcher stays installed and enabled.

## Will it run?

| Needs | Why |
|---|---|
| Android TV or Google TV, version 12 or newer (SDK 31) | `minSdk` in `home/app/build.gradle`. Older versions refuse the app. Lowering it means testing on that version. |
| Not a Fire TV, Roku, Samsung or LG | Fire TV is not supported or tested here, and the others are not Android. |
| Debugging over the network | The app is installed with `adb`. |
| A computer on the same network with git, JDK 17 and the Android SDK (platform 34) | There is no ready-made APK. Gradle 8.9 does not run on JDK 25. |

## Rules

- **Never disable, uninstall or clear the TV's own launcher**, or any other package, unless the owner agrees to that
  exact step. Some TVs restart over and over without a working Home app.
- Ask before restarting the TV or changing its settings, and note the old value of a setting first.
- Someone may be watching. Look at what is on screen before you install or send a key.
- Work only with the TV address the owner gives you. Do not scan their network.
- This repo is public. Do not commit the TV's address, Wi-Fi name, account names or the signing key.

## 1. Ask the owner

- Which apps should be on the dock, in what order (up to eight)?
- Is a Steam Deck, console or PC connected, and to which HDMI input?
- May TV Home become the Home button's app, once they have tried it?
- Which computer will install updates? See [the signing key](#updates-and-the-signing-key).

## 2. Connect

On the TV: Settings, System, About, then press OK on the build number seven times. In Developer options, turn on USB
debugging, and network or wireless debugging if it is listed. Names differ between brands. The address is under Network.

```
adb connect <tv ip>:5555
adb devices
```

The TV shows a question that the owner must allow. If the TV offers **Wireless debugging** with a pairing code instead,
use `adb pair <ip>:<pairing port>` first, then connect to the other port it shows, and use that `<ip>:<port>` wherever
this guide says `<tv>`. Otherwise `<tv>` is `<tv ip>:5555`.

Then find out what you are working with, and **keep the answers**. The last one is the way back:

```
adb -s <tv> shell getprop ro.product.manufacturer
adb -s <tv> shell getprop ro.product.model
adb -s <tv> shell getprop ro.product.device
adb -s <tv> shell getprop ro.build.version.sdk
adb -s <tv> shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME
```

Stop here if the SDK is below 31. If the device is `hengshan`, read
[the notes on that TV](../examples/hisense-u75-hengshan/README.md) and the warnings in [AGENTS.md](../AGENTS.md).

## 3. Install

Use a full clone, not a shallow one: the app's version number is the number of commits. Set `JAVA_HOME` to JDK 17 and
`ANDROID_HOME` to the SDK.

```
cd home
./gradlew installOnTv -Ptv=<tv>
```

On Windows, `gradlew.bat`. It tests, builds and installs, and refuses code that is not committed and pushed. An
unchanged clone passes. For changes of your own, use a fork and push there.

## 4. Try it before it is Home

Open **TV Home** from the TV's own launcher, or:

```
adb -s <tv> shell am start -n dev.lsands.tvhome/.HomeActivity
```

Set it up with the remote, under the Settings tile. These choices stay on the TV, so there is no file to edit:

- **Dock apps:** OK adds or removes, Left and Right move. The dock starts with one household's apps, and leaves out those
  that are not installed.
- **Hidden apps:** starts with a few system apps of the Hisense TV, which does nothing elsewhere.
- **Look**, **Change background** and **Screensaver**.
- **Steam Deck input:** the HDMI input that the Steam Deck tile opens. Any HDMI device works, but the tile keeps its
  name. Without one, leave the tile off the dock and hide it.
- **Steam Deck wake address:** optional. The MAC address of the computer's wired network port. The tile then sends a
  Wake-on-LAN signal before it switches. The computer must have Wake-on-LAN turned on and be on the same home network.
- **Keep watching: Allow** is there only if the TV has not yet let TV Home read its watch list.

Check with the owner watching:

- The clock, dock and app icons look right and fill the screen.
- More apps opens and closes, and an app opens. The Home button still goes to the old launcher for now.
- The Deck tile, if used, shows the right input. Screenshots of an HDMI input are often black, so ask what they see.
- Keep watching shows cards for an app that offers them. Many apps offer none, and then there is no row.
- More apps, Screensaver starts, and any button ends it. Aerial films need the internet.
- `adb -s <tv> logcat -d -b crash` has nothing from `dev.lsands.tvhome`.

## 5. Make it Home

Only after the owner says yes:

```
adb -s <tv> shell cmd package set-home-activity dev.lsands.tvhome/.HomeActivity
```

`Success` does not prove it, and neither does `resolve-activity`. Have the owner open an app and press Home on the real
remote, then see what is in front:

```
adb -s <tv> shell dumpsys activity activities | grep -E "mFocusedApp|ResumedActivity"
```

It should name `dev.lsands.tvhome/.HomeActivity`. Then ask them to restart the TV when it suits them, and check again.

**If something else comes up**, put the old Home back with the command under [Undo](#undo) before anything else. Some
firmware does not let another app be Home. TV Home still works as an app the owner opens.

- If `com.google.android.tungsten.setupwraith/.RecoveryActivity` is in front, **do not restart the TV**. On one model
  that erased it. Make sure the old launcher is enabled and is Home first.
- The usual way around the firmware is to disable the old launcher, and sometimes the setup app too. It can end in a
  recovery screen, a restart loop or a TV without Wi-Fi, which `adb` then cannot reach. Never do it on your own.
  Read what is known about that model, tell the owner the risk, and have the undo command ready:
  `adb -s <tv> shell pm enable <package>`.
- The CleanYourTV project's notes on many models are in this repo's history. Start with
  `git show cf2e3fa:docs/TROUBLESHOOTING.md`, and list the rest with
  `git ls-tree -r --name-only cf2e3fa docs/devices examples`. They were written for another launcher, so take the facts
  about the TV from them and not the steps.

**If the TV's own screensaver starts first**, TV Home's never gets its turn. Set the TV's to start later or turn it off
in the TV's settings, if the owner agrees.

## 6. Leave it tidy

- Tell the owner how to go back (below), and where to set things: the Settings tile.
- Ask whether to leave debugging on. Updates and the way back need it, but anyone allowed on that network can then ask
  to connect. Turning it off is safer, and it can be turned on again.
- Learned something about a model? Add `examples/<brand and model>/README.md` with what worked and what did not, and
  no private details.

## Undo

Put back the Home app you noted in step 2, check it with the Home button, and only then uninstall TV Home:

```
adb -s <tv> shell cmd package set-home-activity <old package>/<old activity>
adb -s <tv> uninstall dev.lsands.tvhome
```

If TV Home crashes twice within a minute, it shows a plain list of apps instead, so the TV can still be used.

## Updates and the signing key

Update with `git pull` and the same `installOnTv` command. The choices made on the TV stay.

The first build makes a signing key in `.tv-home` in that computer's home folder. Android accepts updates only with the
same key, so back that folder up and never commit or share it. A build from another computer fails with
`INSTALL_FAILED_UPDATE_INCOMPATIBLE`. The only way on is then to undo, install again and set it up again.

## What is specific to the first TV

**The first TV is not a model for the rules above.** Its stock launcher (`com.google.android.apps.tv.launcherx`) and
setup app were disabled earlier, during a separate cleanup its owner asked for. Another launcher was installed before
that and still is, so that TV has a second Home app to fall back on. Do not repeat the cleanup on another TV as part of this install.

For anyone adapting the code. The Kotlin files are in `home/app/src/main/java/dev/lsands/tvhome/`:

| Where | What |
|---|---|
| `settings/HomeSettings.kt` | `STARTING_DOCK` and `STARTING_HIDDEN`, which apps a new install starts with |
| `data/TvInputs.kt` | `TV_APP`, the Hisense app that shows HDMI inputs. It is tried first, and then whatever the TV offers |
| `tiles/Tile.kt` | The Steam Deck tile's name |
| `home/app/build.gradle` | `minSdk 31` |
