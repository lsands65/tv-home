# Working on TV Home

This folder is a separate app from the launcher in `launcher/`. The network, size and theme rules in the root
`AGENTS.md` are about that one. Read `README.md` here first.

- A change to how Home looks or behaves is a change to this code: edit, test, commit, push, then `installOnTv`. Never
  change the TV directly with `adb` instead, and never work around the check in `install.gradle`.
- A preference (which apps, which look, which input) is set on the TV with the remote. Do not add a file for it.
- Do not disable or uninstall the old launcher, or any package on the TV, unless asked for that step.
- Nothing may run while Home is not on screen. No new timer, service, library or permission without asking.
- `dock/DockState.kt`, `dock/Pose.kt`, `tiles/Tile.kt` and `scene/SceneSchedule.kt` hold the logic, without Android views. Keep them that way
  and test changes to them: `./gradlew testReleaseUnitTest`.
- The repo is public: no signing keys, IP addresses, Wi-Fi names or account names.
