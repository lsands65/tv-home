# Releases and updates

| Branch | Each push that changes `home/` gives | Who gets it |
|---|---|---|
| `beta` | a new [beta](https://github.com/lsands65/tv-home/releases/tag/beta-latest), which replaces the one before | TVs set to Beta under Settings, Updates |
| `main` | a new [stable version](https://github.com/lsands65/tv-home/releases/latest) | every TV |

The list of paintings, [`art/list.txt`](../art/list.txt), is not part of the app: TVs on Beta read it from `beta` and the
others from `main`, about once a day. So a merge that changes only the list also reaches every TV.

Work goes into `beta` by pull request. Once it has proven itself on a TV, merge `beta` into `main`: that merge is the
release, and it reaches other people's TVs by itself. A push that fails a test releases nothing.

## On the TV

Home looks for an update every six hours, only while it is on screen, and downloads it. It installs the moment Home is
left, so nobody sees it happen, and the TV's settings stay. Android accepts only a file signed with the same key.
Settings, Updates shows how it is going, and can check or install right away.

- **Nothing goes back.** Android refuses an older version. A TV that goes from Beta to Stable keeps what it has until a
  newer stable version is out. To undo a bad release, revert it on `beta`, merge into `main`, and a new version goes out.
- **A version that crashes** twice in a minute shows a plain list of apps. That list looks for a fix too.
- **The TV has to allow it.** Without the permission to install apps, updates wait. Settings, Updates then shows Install
  by themselves. A TV that insists on a question even so needs Install now, on the same page, every time.
- Versions are named after the time of their commit (UTC).

## The tests

[`.github/workflows/build.yml`](../.github/workflows/build.yml) runs the unit tests, builds the app, and uses that same
file with the remote's buttons on emulated TVs with Android 12 and 14: [`tests/test_tv.py`](../tests/test_tv.py). They cover
Home, the dock, settings, the screensaver, Art mode, paintings from the internet, a restart, crashes, random buttons, updating by itself, refusing a broken or
foreign file, and updating from the current stable version.

An emulator has no HDMI inputs, no Steam Deck and no streaming apps, and is not anyone's real TV. Try those on a TV with
the beta before merging into `main`.

## The signing key

GitHub needs the key that signed the app on the TVs, as two secrets of this repo. They are written once, from the
computer that has the `.tv-home` folder, with the [GitHub CLI](https://cli.github.com) signed in. In PowerShell:

```
$k = "$HOME\.tv-home"
[Convert]::ToBase64String([IO.File]::ReadAllBytes("$k\signing.jks")) | gh secret set SIGNING_KEY -R lsands65/tv-home
(@(Get-Content "$k\signing.properties") -match '^password=') -replace '^password=' | gh secret set SIGNING_PASSWORD -R lsands65/tv-home
```

A release with any other key stops before it goes out: the workflow knows the fingerprint of the right one. Keep a backup
of the folder too: a secret cannot be read back. Anyone who can push to this repo can release to every TV.
