# Working on this repo

TV Home is a launcher for one TV. Read [README.md](README.md) and [home/README.md](home/README.md) first. To install it on
another TV, follow [docs/install-on-another-tv.md](docs/install-on-another-tv.md).

- A change to how Home looks or behaves is a change to the code in `home/`: edit, test, commit, push, and open a pull
  request into `beta`. Read [docs/releases.md](docs/releases.md).
- **A merge into `main` updates other people's TVs by itself.** Only the owner decides on that. Never push to `main`, and
  never weaken or skip a test to get a release out. New behavior gets a test in `tests/test_tv.py` if a remote can reach it.
- `installOnTv` is for trying something on the owner's TV before it is a beta. Never change the TV directly with `adb` instead, and never work around the check in
  `home/install.gradle`.
- A preference (which apps, which look, which input) is set on the TV with the remote. Do not add a file for it.
- Do not disable or uninstall any package on the TV, the old launcher included, unless asked for that step. This TV can
  restart over and over without a working Home app, or with the `com.vt.tv.smartsense` or `com.vt.tv.ai_sense`
  packages disabled.
- Other people and tools use this TV. Check what is on screen before sending it any key.
- Nothing may run while Home is not on screen. No new timer, service, library or permission without asking.
- `dock/DockState.kt`, `dock/Pose.kt`, `tiles/Tile.kt`, `tiles/TileChoice.kt`, `watch/WatchCards.kt`, `update/Release.kt`, `art/Exhibition.kt`, `art/ArtMode.kt`, `art/Fit.kt` and `scene/SceneSchedule.kt` hold the
  logic, without Android views. Keep them that way and test changes to them: `./gradlew testReleaseUnitTest`.
- A painting on `art/list.txt` must be free to use (CC0 or public domain). Run `python3 art/check.py --page` after a change.
- Keep `docs/install-on-another-tv.md` true. A change to setup, settings, permissions, `minSdk`, the installer or anything
  specific to one TV changes that guide in the same commit.
- The repo is public: no signing keys, IP addresses, Wi-Fi names or account names.
