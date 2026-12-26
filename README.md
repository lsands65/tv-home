# tv-home

A small, fast Android TV launcher, written for one TV: a Hisense 75U75N with Android 12.

| Folder | What it is |
|---|---|
| [`home/`](home/README.md) | The launcher, **TV Home**. How it is built, changed and installed. |
| [`docs/install-on-another-tv.md`](docs/install-on-another-tv.md) | **Putting TV Home on someone else's TV**, written for the assistant that does it |
| [`docs/releases.md`](docs/releases.md) | Stable and beta versions, how TVs update themselves, and the tests |
| `tests/` | The tests that use the app on an emulated TV |
| `examples/hisense-u75-hengshan/` | [Notes on this TV](examples/hisense-u75-hengshan/README.md), and the list of its apps that were switched off |
| [`art/`](art/README.md) | The list of paintings and seasons that TVs read. A change to it reaches them within a day, without a new version |
| `tools/` | What it takes to switch those apps on again |

## Undo the TV cleanup

The TV's unwanted apps were disabled, not removed. This enables them again:

```
python -m venv tools/venv
tools/venv/Scripts/pip install -r tools/requirements.txt
tools/restore.ps1 -TvHost <tv ip> examples/hisense-u75-hengshan/debloat.txt -Stock com.google.android.apps.tv.launcherx
```

On a Mac or Linux, `TV_HOST=<tv ip> tools/restore.sh` with the same list. The stock launcher takes the Home button back.

Better, if it still exists: run it in the `cleanyourtv` folder the cleanup was done from. The record of what was already
off before the cleanup belongs to that folder's copy of the list. Without it, everything on the list is enabled.

## Where this came from

This repo began as a copy of [CleanYourTV](https://github.com/Gathin23/cleanyourtv) (MIT). TV Home is new code, and the
files in `tools/` are CleanYourTV's. The previous launcher, with its sports row, aerials and
phone photos, is in this repo's history: `git show cf2e3fa:docs/scenic-home.md` describes it.

MIT licensed, see [LICENSE](LICENSE). Picture and font credits are in
[`home/app/src/main/assets/CREDITS.md`](home/app/src/main/assets/CREDITS.md).
