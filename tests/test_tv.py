"""
TV Home on an emulated TV, used with the remote: python3 -m unittest -v tests/test_tv.py, from the repo's folder.

    NEW_APK     the app as it will be released
    OLD_APK     the same code as version 1, built with -PtestUpdatesFrom=http://10.0.2.2:8787
    STABLE_APK  the stable version people have now. Leave it out if there is none.
"""

import os
import subprocess
import sys
import tempfile
import time
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
import tv
from tv import PACKAGE, key, until

NEW = Path(os.environ["NEW_APK"])
OLD = Path(os.environ["OLD_APK"])
STABLE = os.environ.get("STABLE_APK")
PROOF = Path("test-proof")
PICTURES = Path("test-pictures")


def setUpModule():
    tv.prepare()


class OnTv(unittest.TestCase):
    def run(self, result=None):
        before = len(result.failures) + len(result.errors) if result else 0
        super().run(result)
        if result and len(result.failures) + len(result.errors) > before:
            tv.keep_proof(PROOF, self._testMethodName)

    def assertNoCrash(self):
        self.assertEqual([], tv.crashes())


class Using(OnTv):
    """The version that is about to be released, from a first install."""

    def setUp(self):
        tv.fresh(NEW)

    def tearDown(self):
        self.assertNoCrash()

    def test_home_button_comes_back_to_tv_home(self):
        tv.leave()
        tv.go_home()
        self.assertTrue(tv.shows("Settings"))

    def test_more_apps_opens_and_closes(self):
        tv.dock_to("More apps")
        key("DPAD_CENTER")
        until("the other apps", lambda: tv.shows("Screensaver"))
        key("BACK")
        until("the dock", lambda: tv.shows("Steam Deck") and not tv.shows("Screensaver"))

    def open_an_app(self):
        """Opens one from More apps, the way a person does."""
        tv.dock_to("More apps")
        key("DPAD_CENTER")
        until("the other apps", lambda: tv.shows("Screensaver"))
        own = ("Art mode", "Screensaver", "Steam Deck", "More apps", "Settings")
        for _ in range(12):
            if tv.selected() not in own:
                break
            key("DPAD_LEFT")
        else:
            self.skipTest("This TV has no other apps")
        key("DPAD_CENTER")
        until("the app", lambda: not tv.in_front().startswith(PACKAGE + "/"))

    def test_an_app_opens_from_more_apps(self):
        self.open_an_app()
        tv.go_home()

    def test_nothing_of_the_app_stays_over_home_after_coming_back(self):
        until("the dock", lambda: tv.shows("More apps"))
        time.sleep(3)
        # Places with only background, away from the clock and the dock.
        background = lambda: [tv.pixels(8, 5)[at] for at in (0, 1, 6, 7, 8, 15)]
        before = background()
        self.open_an_app()
        tv.go_home()
        time.sleep(2)
        for old, new in zip(before, background()):
            self.assertLess(max(abs(a - b) for a, b in zip(old, new)), 12, f"{old} became {new}")
        # Buttons in the middle of the animation.
        self.open_an_app()
        key("HOME", "DPAD_RIGHT", "DPAD_LEFT", "HOME", pause=0)
        until("the dock", lambda: tv.shows("More apps") and not tv.shows("Screensaver"))

    def test_every_settings_page_opens_and_goes_back(self):
        tv.open_settings()
        for name, inside in (("Dock apps", "OK adds or removes"), ("Hidden apps", "OK hides"),
                             ("Screensaver", "Your photos"), ("Art mode", "Mat border"), ("Updates", "Versions")):
            with self.subTest(name):
                tv.row(name)
                key("DPAD_CENTER")
                until(f"the page {name}", lambda: tv.shows(inside))
                key("BACK")
                until("the first page", lambda: tv.shows("Change background"))
        key("BACK")
        until("the panel to close", lambda: not tv.shows("Change background"))

    def test_the_photo_page_opens_and_goes_back(self):
        tv.open_settings()
        tv.row("Screensaver")
        key("DPAD_CENTER")
        until("the screensaver page", lambda: tv.shows("Your photos"))
        tv.row("Your photos")
        key("DPAD_CENTER")
        until("the photo page", lambda: tv.shows("No photos on this TV yet"))
        key("BACK")
        until("the screensaver page", lambda: tv.shows("Show"))

    def test_choices_stay_after_a_restart_of_the_app(self):
        tv.open_settings()
        self.assertIn("Scenic", tv.row("Look"))
        key("DPAD_CENTER")
        until("the other look", lambda: tv.shows("Look Gallery"))
        change = tv.row("Change background")
        key("DPAD_RIGHT")
        until("another pace", lambda: tv.shows("Change background") != change)
        change = tv.shows("Change background")
        tv.leave()
        tv.shell(f"am force-stop {PACKAGE}")
        tv.open_settings()
        self.assertIn("Gallery", tv.row("Look"))
        self.assertEqual(change, tv.row("Change background"))

    def test_the_dock_can_be_changed(self):
        tv.open_settings()
        tv.row("Dock apps")
        key("DPAD_CENTER")
        until("the dock page", lambda: tv.shows("OK adds or removes"))
        tv.row("Screensaver")
        key("DPAD_CENTER")
        time.sleep(1)
        key("BACK", "BACK")
        tv.dock_to("Screensaver")

    def menu_of(self, name):
        """Holds OK on the selected tile, which is [name], and waits for its menu."""
        self.assertEqual(name, tv.selected())
        tv.hold_ok()
        until("the menu", lambda: tv.shows("Hide") or tv.shows("Add to dock") or tv.shows("Take off the dock"))

    def choose(self, line):
        for _ in range(4):
            if (line, True) in tv.screen():
                key("DPAD_CENTER")
                time.sleep(1)
                return
            key("DPAD_DOWN")
        self.fail(f"The menu has no {line}: {tv.labels()}")

    def test_holding_ok_adds_moves_and_takes_off(self):
        tv.dock_to("More apps")
        key("DPAD_CENTER")
        until("the other apps", lambda: tv.shows("Screensaver"))
        for _ in range(12):
            if tv.selected() == "Screensaver":
                break
            key("DPAD_LEFT")
        self.menu_of("Screensaver")
        self.choose("Add to dock")
        until("the dock with the new tile", lambda: tv.shows("Steam Deck") and tv.selected() == "Screensaver")
        # It is the last one, so the button is right beside it. Two places to the left, it is not.
        self.menu_of("Screensaver")
        tv.picture(PICTURES, "menu")
        # Above the tile and its ring, with its middle over the tile's.
        name, tile = sorted(tv.places("Screensaver"), key=lambda place: place[1])
        line = tv.places("Hide")[0]
        print("Menu:", name, line, "tile:", tile, flush=True)
        self.assertLess(name[3], line[1])
        self.assertLessEqual(line[3], tile[1] + 56)
        self.assertAlmostEqual((line[0] + line[2]) / 2, (tile[0] + tile[2]) / 2, delta=8)
        self.choose("Move")
        until("how to move it", lambda: tv.shows("Left or Right, then OK"))
        key("DPAD_LEFT", "DPAD_LEFT")
        time.sleep(1)
        tv.picture(PICTURES, "moving")
        key("DPAD_CENTER")
        until("the menu to close", lambda: not tv.shows("Left or Right, then OK"))
        self.assertEqual("Screensaver", tv.selected())
        # It stays there after a restart of the app.
        tv.leave()
        tv.shell(f"am force-stop {PACKAGE}")
        tv.go_home()
        tv.dock_to("Screensaver")
        key("DPAD_RIGHT")
        self.assertNotEqual("More apps", tv.selected())
        key("DPAD_LEFT")
        self.menu_of("Screensaver")
        self.choose("Take off the dock")
        until("the tile to go", lambda: not tv.shows("Screensaver"))

    def test_holding_ok_hides_and_settings_bring_it_back(self):
        tv.dock_to("Steam Deck")
        self.menu_of("Steam Deck")
        self.choose("Hide")
        until("the tile to go", lambda: not tv.shows("Steam Deck"))
        tv.open_settings()
        tv.row("Hidden apps")
        key("DPAD_CENTER")
        until("the page", lambda: tv.shows("OK hides"))
        self.assertIn("Hidden", tv.row("Steam Deck"))
        key("DPAD_CENTER", "BACK", "BACK")
        # Back on the first tile, because it returns to its old place, left of Settings.
        tv.go_home()
        tv.dock_to("Steam Deck")

    def test_back_and_home_close_the_menu_and_change_nothing(self):
        tv.dock_to("Settings")
        for button in ("BACK", "HOME"):
            with self.subTest(button):
                tv.dock_to("Settings")
                self.menu_of("Settings")
                self.assertFalse(tv.shows("Hide"), "Settings must stay reachable")
                key(button)
                until("the menu to close", lambda: not tv.shows("Take off the dock"))
                self.assertTrue(tv.shows("Settings"))

    def test_the_screensaver_starts_by_itself_and_ends(self):
        until("the dock", lambda: tv.shows("More apps"))
        time.sleep(75)
        self.assertFalse(tv.shows("More apps"), "The screensaver did not start")
        key("DPAD_LEFT")
        until("the dock", lambda: tv.shows("More apps"))

    def test_a_restart_of_the_tv_ends_in_tv_home(self):
        # Android takes ten seconds to write down which apps are switched off and which is Home.
        time.sleep(15)
        tv.shell("sync")
        tv.adb("reboot")
        time.sleep(10)
        tv.adb("wait-for-device", timeout=300)
        until("the TV to start", lambda: tv.shell("getprop sys.boot_completed", check=False) == "1", 300, 3)
        until("TV Home in front", lambda: tv.in_front().startswith(PACKAGE + "/"), 90)
        until("the dock", lambda: tv.shows("More apps"), 60)

    def test_thousands_of_random_buttons_break_nothing(self):
        # Seeded, so a failure happens again.
        tv.shell(f"monkey -p {PACKAGE} -s 65 --throttle 40 --pct-nav 60 --pct-majornav 40 "
                 "--ignore-security-exceptions 3000", check=False, timeout=600)
        self.assertNoCrash()
        tv.go_home()
        until("the dock", lambda: tv.shows("More apps"))

    def test_checking_for_updates_never_breaks_home(self):
        # This one asks GitHub itself, and any answer will do.
        tv.open_updates()
        tv.row("Check now")
        key("DPAD_CENTER")
        until("an answer", lambda: tv.shows("Up to date") or tv.shows("Ready") or tv.shows("Could not check"), 90)


class CrashLoop(OnTv):
    def crash_twice(self):
        for _ in range(2):
            tv.shell(f"am crash {PACKAGE}")
            time.sleep(3)
            key("HOME")
            time.sleep(3)
        until("the plain list of apps", lambda: tv.shows("Home stopped working"), 30)

    def test_after_two_crashes_there_is_a_plain_list_that_can_go_back(self):
        tv.fresh(NEW)
        until("the dock", lambda: tv.shows("More apps"))
        self.crash_twice()
        key("DPAD_UP", "DPAD_CENTER")
        until("the real Home", lambda: tv.shows("More apps"))


class Updating(OnTv):
    """An old version that updates itself, with nobody touching anything but the apps they use."""

    @classmethod
    def setUpClass(cls):
        cls.releases = tv.Releases()
        cls.new = NEW.read_bytes()
        cls.code = tv.version_of(NEW)

    @classmethod
    def tearDownClass(cls):
        cls.releases.server.shutdown()
        cls.releases.server.server_close()

    def setUp(self):
        self.releases.clear()

    def wait_until_ready(self):
        tv.open_updates()
        until("the update to be ready", lambda: tv.shows("Install now Ready"), 90)

    def assertUpdated(self):
        until("the new version", lambda: tv.version() == self.code, 90)
        # Android ignores the Home button for the moment in which it swaps the app. After that, one press has to do.
        time.sleep(3)
        tv.go_home()

    def test_it_installs_by_itself_when_home_is_left(self):
        self.releases.put("stable", self.new, self.code)
        tv.fresh(OLD)
        self.assertEqual(1, tv.version())
        # A choice made on the TV, which has to survive.
        tv.open_settings()
        tv.row("Look")
        key("DPAD_CENTER")
        until("the other look", lambda: tv.shows("Look Gallery"))
        self.wait_until_ready()
        self.assertEqual(1, tv.version(), "It installed while Home was on screen")
        tv.leave()
        until("the new version", lambda: tv.version() == self.code, 90)
        time.sleep(3)
        self.assertFalse(tv.in_front().startswith(PACKAGE + "/"), "The update got in the way of the open app")
        tv.go_home()
        tv.open_settings()
        self.assertIn("Gallery", tv.row("Look"))
        self.assertNoCrash()

    def test_without_permission_it_waits_for_a_person(self):
        self.releases.put("stable", self.new, self.code)
        tv.fresh(OLD)
        tv.allow_updates(False)
        self.wait_until_ready()
        tv.leave()
        time.sleep(15)
        self.assertEqual(1, tv.version())
        tv.open_updates()
        self.assertIn("Allow", tv.row("Install by themselves"))
        key("DPAD_CENTER")
        until("the TV's own page", lambda: not tv.in_front().startswith(PACKAGE + "/"))
        # What the switch on that page does.
        tv.allow_updates(True)
        tv.go_home()
        tv.leave()
        self.assertUpdated()
        self.assertNoCrash()

    def test_beta_goes_only_to_a_tv_that_chose_it(self):
        self.releases.put("beta", self.new, self.code)
        tv.fresh(OLD)
        tv.open_updates()
        until("an answer", lambda: tv.shows("Up to date"), 60)
        self.assertFalse(self.releases.fetched())
        self.assertIn("Stable", tv.row("Versions"))
        key("DPAD_CENTER")
        until("the update to be ready", lambda: tv.shows("Install now Ready"), 90)
        tv.leave()
        self.assertUpdated()
        tv.open_updates()
        self.assertIn("Beta", tv.row("Versions"))
        self.assertNoCrash()

    def test_a_file_from_someone_else_is_refused(self):
        with tempfile.TemporaryDirectory() as folder:
            store, fake = Path(folder) / "other.jks", Path(folder) / "fake.apk"
            subprocess.run(["keytool", "-genkeypair", "-keystore", str(store), "-storepass", "someone", "-alias", "a", "-keyalg",
                            "RSA", "-dname", "CN=Someone else"], check=True, capture_output=True)
            signer = sorted((tv.ANDROID / "build-tools").glob("*/apksigner"))[-1]
            subprocess.run([str(signer), "sign", "--ks", str(store), "--ks-pass", "pass:someone", "--out", str(fake), str(NEW)],
                           check=True, capture_output=True)
            self.releases.put("stable", fake.read_bytes(), self.code)
        self.refuses()

    def test_a_broken_file_is_refused(self):
        self.releases.put("stable", self.new[: len(self.new) // 2], self.code)
        self.refuses()

    def refuses(self):
        tv.fresh(OLD)
        self.wait_until_ready()
        tv.leave()
        time.sleep(15)
        self.assertEqual(1, tv.version())
        tv.open_updates()
        until("the refusal", lambda: tv.shows("Did not install"))
        self.assertNoCrash()

    def test_no_network_and_nonsense_answers_change_nothing(self):
        self.releases.files["/latest/download/latest.properties"] = b"<html>Sign in to this Wi-Fi</html>"
        tv.fresh(OLD)
        tv.open_updates()
        until("an answer", lambda: tv.shows("Up to date"), 60)
        self.releases.put("stable", self.new, self.code)
        del self.releases.files[f"/download/v{self.code}/home.apk"]
        tv.row("Check now")
        key("DPAD_CENTER")
        until("an answer", lambda: tv.shows("Could not check"), 60)
        tv.leave()
        tv.go_home()
        self.assertEqual(1, tv.version())
        self.assertNoCrash()

    def test_a_version_that_keeps_crashing_is_replaced(self):
        tv.fresh(OLD)
        until("the dock", lambda: tv.shows("More apps"))
        CrashLoop.crash_twice(self)
        self.releases.put("stable", self.new, self.code)
        tv.leave()
        tv.go_home()
        until("the download", self.releases.fetched, 60)
        time.sleep(10)
        tv.leave()
        self.assertUpdated()


class Art(OnTv):
    """Paintings that come from the internet. The old version looks for them here instead of at a museum."""

    SEASONS = "season always 01-01 12-31\n"

    @classmethod
    def setUpClass(cls):
        cls.server = tv.Releases()

    @classmethod
    def tearDownClass(cls):
        cls.server.server.shutdown()
        cls.server.server.server_close()

    def setUp(self):
        self.server.clear()
        self.server.files["/pink.jpg"] = tv.PINK
        self.server.files["/green.jpg"] = tv.GREEN

    def tearDown(self):
        self.assertNoCrash()

    def publish(self, *lines):
        text = self.SEASONS + "".join(f"http://10.0.2.2:{tv.PORT}/{line}\n" for line in lines)
        self.server.files["/main/art/list.txt"] = text.encode()

    def gallery(self):
        tv.fresh(OLD)
        tv.open_settings()
        tv.row("Look")
        key("DPAD_CENTER")
        until("the other look", lambda: tv.shows("Look Gallery"))
        key("BACK")
        until("the panel to close", lambda: not tv.shows("Change background"))

    def times(self, path):
        return self.server.asked.count(path)

    def test_a_painting_is_fetched_once_and_stays_without_internet(self):
        self.publish("pink.jpg | Pink | Nobody, 2026")
        self.gallery()
        until("the painting", lambda: tv.middle() == "pink", 60)
        self.server.files.clear()
        tv.leave()
        tv.shell(f"am force-stop {PACKAGE}")
        tv.go_home()
        until("the painting again", lambda: tv.middle() == "pink", 60)
        self.assertEqual(1, self.times("/pink.jpg"))

    def test_only_paintings_of_the_season_are_fetched(self):
        # A season of one day, half a year from now.
        away = time.strftime("%m-15", time.gmtime(time.time() + 182 * 86400))
        self.SEASONS = f"season always 01-01 12-31\nseason away {away} {away}\n"
        self.publish("pink.jpg | Pink | Nobody, 2026 | always", "green.jpg | Green | Nobody, 2026 | away")
        self.gallery()
        until("the painting", lambda: tv.middle() == "pink", 60)
        time.sleep(5)
        self.assertEqual(0, self.times("/green.jpg"))

    def test_the_screensaver_shows_and_names_it(self):
        self.publish("green.jpg | Green | Nobody, 2026")
        tv.fresh(OLD)
        tv.dock_to("More apps")
        key("DPAD_CENTER")
        until("the other apps", lambda: tv.shows("Screensaver"))
        for _ in range(12):
            if tv.selected() == "Screensaver":
                break
            # More apps opens on its last tile.
            key("DPAD_LEFT")
        self.assertEqual("Screensaver", tv.selected())
        key("DPAD_CENTER")
        until("the painting", lambda: tv.middle() == "green", 60)
        until("its name", lambda: tv.shows("Nobody, 2026"), 60)
        key("DPAD_LEFT")
        until("Home", lambda: tv.shows("Settings"))

    def test_without_a_list_or_with_a_broken_picture_there_are_the_built_in_ones(self):
        self.server.files["/pink.jpg"] = b"<html>Sign in to this Wi-Fi</html>"
        self.publish("pink.jpg | Pink | Nobody, 2026", "gone.jpg | Gone | Nobody, 2026")
        self.gallery()
        until("both to be asked for", lambda: self.times("/pink.jpg") and self.times("/gone.jpg"), 60)
        time.sleep(3)
        self.assertEqual("other", tv.middle())
        self.assertTrue(tv.shows("More apps"))


class ArtMode(OnTv):
    """The TV as a painting on the wall, with the same stand-in for the museum."""

    @classmethod
    def setUpClass(cls):
        cls.server = tv.Releases()

    @classmethod
    def tearDownClass(cls):
        cls.server.server.shutdown()
        cls.server.server.server_close()

    def setUp(self):
        self.server.clear()
        self.server.files["/pink.jpg"] = tv.PINK
        self.server.files["/green.jpg"] = tv.GREEN
        lines = (f"http://10.0.2.2:{tv.PORT}/{name}.jpg | {name.capitalize()} | Nobody, 2026\n" for name in ("pink", "green"))
        self.server.files["/main/art/list.txt"] = "".join(lines).encode()

    def tearDown(self):
        self.assertNoCrash()

    def choose(self, *choices):
        """Presses OK on lines of the Art mode page until they say what they should. Always without dimming, whatever the time."""
        tv.open_settings()
        tv.row("Art mode")
        key("DPAD_CENTER")
        until("the Art mode page", lambda: tv.shows("Mat border"))
        for name, value in (("Dim in the evening", "Never"), *choices):
            for _ in range(6):
                if value in tv.row(name):
                    break
                key("DPAD_CENTER")
            self.assertIn(value, tv.row(name))
        key("BACK", "BACK")
        until("the panel to close", lambda: not tv.shows("Change background"))

    def open(self):
        tv.go_home()
        tv.dock_to("More apps")
        key("DPAD_CENTER")
        until("the other apps", lambda: tv.shows("Art mode"))
        for _ in range(12):
            if tv.selected() == "Art mode":
                break
            key("DPAD_LEFT")
        self.assertEqual("Art mode", tv.selected())
        key("DPAD_CENTER")

    def start(self):
        self.open()
        until("a painting", lambda: tv.middle() != "other", 60)

    def test_left_and_right_browse_and_back_leaves(self):
        tv.fresh(OLD)
        self.choose()
        self.assertFalse(tv.kept_on())
        self.start()
        self.assertTrue(tv.kept_on(), "The TV may go to sleep")
        first = tv.middle()
        key("DPAD_RIGHT")
        until("the other painting", lambda: tv.middle() not in (first, "other"), 60)
        until("its name", lambda: tv.shows("Nobody, 2026"))
        key("DPAD_LEFT")
        until("the first painting", lambda: tv.middle() == first, 60)
        self.assertFalse(tv.shows("More apps"), "Home shows through")
        key("BACK")
        until("Home", lambda: tv.shows("Art mode"))
        until("the TV to be free to sleep", lambda: not tv.kept_on())

    def test_it_stays_when_the_screensaver_would_start_and_home_leaves(self):
        tv.fresh(OLD)
        self.choose()
        self.start()
        first = tv.middle()
        time.sleep(75)
        self.assertEqual(first, tv.middle())
        self.assertTrue(tv.kept_on())
        tv.go_home()
        until("the dock", lambda: tv.shows("More apps"))
        until("the TV to be free to sleep", lambda: not tv.kept_on())

    def test_favorites_stay_and_show_alone(self):
        tv.fresh(OLD)
        self.choose()
        self.start()
        saved = tv.middle()
        key("DPAD_CENTER")
        until("it to be saved", lambda: tv.shows("Saved in favorites"))
        tv.leave()
        tv.shell(f"am force-stop {PACKAGE}")
        self.choose(("Paintings", "Favorites"))
        self.start()
        for _ in range(2):
            self.assertEqual(saved, tv.middle())
            key("DPAD_RIGHT")
            time.sleep(4)
        key("DPAD_CENTER")
        until("it to be removed", lambda: tv.shows("Removed from favorites"))

    def test_a_mat_goes_around_the_whole_painting(self):
        tv.fresh(OLD)
        self.choose(("Mat border", "White"))
        self.start()
        time.sleep(3)
        # Of 24 by 14 places: the middle of the top, the left and the right.
        colors = tv.pixels(24, 14)
        for place in (12, 7 * 24, 7 * 24 + 23):
            self.assertGreater(min(colors[place]), 200, f"There is no mat at {place}")

    def test_pictures_for_people_to_look_at(self):
        # The paintings of the app itself, because the museum's are not to be relied on.
        self.server.clear()
        tv.fresh(OLD)
        for mat in ("None", "White", "Cream", "Dark"):
            self.choose(("Mat border", mat))
            self.open()
            until("a painting", lambda: tv.shows("OK saves a favorite"))
            time.sleep(2)
            tv.picture(PROOF, f"art-{mat.lower()}")
            key("BACK")
        tv.open_settings()
        tv.row("Art mode")
        key("DPAD_CENTER")
        until("the Art mode page", lambda: tv.shows("Mat border"))
        tv.picture(PROOF, "art-settings")
        key("BACK", "BACK")
        tv.dock_to("More apps")
        key("DPAD_CENTER")
        until("the other apps", lambda: tv.shows("Art mode"))
        time.sleep(1)
        tv.picture(PROOF, "art-tile")


class FromStable(OnTv):
    """What happens on the TVs of people who have the stable version now."""

    @unittest.skipUnless(STABLE, "There is no stable version yet")
    def test_the_stable_version_takes_this_one_and_keeps_its_choices(self):
        tv.fresh(STABLE)
        tv.open_settings()
        tv.row("Look")
        key("DPAD_CENTER")
        until("the other look", lambda: tv.shows("Look Gallery"))
        tv.leave()
        # Fails if this version is older, or signed with another key.
        tv.install(NEW, "-r")
        tv.open_settings()
        self.assertIn("Gallery", tv.row("Look"))
        self.assertNoCrash()


if __name__ == "__main__":
    unittest.main()
