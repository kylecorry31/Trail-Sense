import subprocess
import sys
import tempfile
import time
import unittest
from pathlib import Path
from unittest.mock import patch

from coordination import Coordinator
from core import Failed
import cli


class CoordinationTest(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.one = Coordinator(Path(tmp.name), "one")
        self.two = Coordinator(Path(tmp.name), "two")

    def test_concurrent_gradle_excluded_even_for_same_owner(self):
        with self.one.hold("gradle", "build", 0):
            for session in (self.one, self.two):
                with self.assertRaises(Failed), session.hold("gradle", "lint", 0):
                    self.fail()
            with self.two.hold("emulator", "open", 0):
                self.assertEqual(len(self.one.status()["requests"]), 2)
        self.assertEqual(self.one.status()["requests"], [])

    def test_memory_gate_stops_daemons_then_refuses(self):
        for readings, stops, refused in (([20000], 0, False), ([3000, 20000], 1, False), ([3000, 4000], 1, True)):
            stopped = []
            with patch("cli.available_mb", side_effect=readings), patch("cli.log"):
                if refused:
                    with self.assertRaises(Failed):
                        cli.require_memory("Gradle", lambda: stopped.append(True))
                else:
                    cli.require_memory("Gradle", lambda: stopped.append(True))
            self.assertEqual(len(stopped), stops)

    def test_daemons_left_alone_while_a_build_runs(self):
        with patch("cli.coordinator", return_value=self.two), patch("cli.log"), \
                patch("cli.stop_gradle_daemons") as stop:
            with self.one.hold("gradle", "build", 0):
                cli.stop_gradle_daemons_if_idle()
            stop.assert_not_called()
            cli.stop_gradle_daemons_if_idle()
            stop.assert_called_once()

    def test_reservation_survives_commands_and_expires(self):
        self.one.reserve(1)
        with self.assertRaises(Failed):
            self.two.release()
        with self.assertRaises(Failed), self.two.hold("emulator", "app install", 0):
            self.fail()
        with self.one.hold("emulator", "ui tap", 0):
            with patch("coordination.time.time", return_value=10**10):
                with self.assertRaises(Failed), self.two.hold("emulator", "emu stop", 0):
                    self.fail()
        with self.two.hold("emulator", "open", 0):
            self.assertIsNone(self.two.status()["reservation"])

    def test_killed_process_frees_queue(self):
        script = """
from coordination import Coordinator
from pathlib import Path
import sys, time
with Coordinator(Path(sys.argv[1]), "child").hold("gradle", "build", 0):
    print("ready", flush=True)
    time.sleep(30)
"""
        with subprocess.Popen([sys.executable, "-B", "-c", script, self.one.directory],
                              cwd=Path(__file__).parent, stdout=subprocess.PIPE) as child:
            try:
                self.assertEqual(child.stdout.readline(), b"ready\n")
                self.assertEqual(self.one.status()["requests"][0]["pid"], child.pid)
            finally:
                child.kill()
        with self.one.hold("gradle", "lint", 0):
            self.assertEqual(len(self.one.status()["requests"]), 1)

    def test_samples_and_warns_once(self):
        metrics = {}
        with patch("cli.subprocess.Popen") as popen, patch("cli.log") as log, \
                patch("cli.available_mb", side_effect=[3500, 2500]), \
                patch("cli.qemu_rss_mb", side_effect=[4600, 4800]):
            proc = popen.return_value.__enter__.return_value
            proc.wait.side_effect = [subprocess.TimeoutExpired("test", 10), 1]
            self.assertEqual(cli.run_gradle([], {}, 60, "Pixel", metrics, 3), 1)
            self.assertEqual(metrics, {"min_available_mb": 2500, "peak_emulator_mb": 4800})
            self.assertEqual(log.call_count, 2)

    def test_queue_advances_after_release(self):
        with self.one.hold("gradle", "build", 0) as (wait, _):
            self.assertGreaterEqual(wait, 0)
        self.one.reserve(1)

        def handoff(seconds):
            rows = self.one.status()["requests"]
            self.assertEqual([(r["owner"], r["active"]) for r in rows], [("two", False)])
            self.one.release()

        with patch("coordination.time.sleep", side_effect=handoff) as sleep:
            with self.two.hold("emulator", "open", 1):
                sleep.assert_called_once()
                self.assertTrue(self.one.status()["requests"][0]["active"])

    def test_gradle_timeout_kills_client(self):
        with patch("cli.subprocess.Popen") as popen, patch("cli.log"), \
                patch("cli.time.monotonic", side_effect=[0, 61]):
            proc = popen.return_value.__enter__.return_value
            proc.poll.return_value = None
            self.assertEqual(cli.run_gradle([], {}, 60, None, {}, 3), 124)
            proc.kill.assert_called_once()

    def test_gradle_clients_run_in_queue_order(self):
        self.check_handoff(interrupt=False)

    def test_orphaned_gradle_client_keeps_slot(self):
        self.check_handoff(interrupt=True)

    def check_handoff(self, interrupt):
        root = self.one.directory
        wrapper = root / "gradlew"
        wrapper.write_text("""#!/bin/sh
exec python3 -c '
import os, time
from pathlib import Path
name = os.environ["TSCTL_SESSION"]
with open("order", "a") as out:
    print(name, file=out)
deadline = time.monotonic() + 10
while not Path(name).exists() and time.monotonic() < deadline:
    time.sleep(0.02)
'
""")
        wrapper.chmod(0o700)
        launcher = """
import os, sys, cli
from pathlib import Path
cli.REPO = Path(sys.argv[1])
cli.STATE_DIR = cli.REPO / "cache"
os.environ["TSCTL_SESSION"] = sys.argv[2]
sys.exit(cli.main(["build", "--resource-timeout", "8"]))
"""
        queue = Coordinator(root / "cache/resources", "observer")
        order = root / "order"
        clients = []

        def wait_until(ready):
            deadline = time.monotonic() + 5
            while not ready():
                if time.monotonic() >= deadline:
                    self.fail(str(queue.status()))
                time.sleep(0.02)

        try:
            for index, name in enumerate(("first", "second", "third"), 1):
                clients.append(subprocess.Popen([sys.executable, "-B", "-c", launcher, root, name],
                                                cwd=Path(__file__).parent))
                wait_until(lambda: len(queue.status()["requests"]) == index)
            wait_until(lambda: order.exists() and order.read_text().splitlines() == ["first"])
            if interrupt:
                clients[0].kill()
                clients[0].wait(timeout=3)
                self.assertEqual(queue.status()["requests"][0]["pid"], clients[0].pid)
            for index, name in enumerate(("first", "second", "third")):
                wait_until(lambda: name in order.read_text().splitlines())
                self.assertEqual(order.read_text().splitlines(), ["first", "second", "third"][:index + 1])
                (root / name).touch()
                if index or not interrupt:
                    self.assertEqual(clients[index].wait(timeout=5), 0)
            self.assertEqual(queue.status()["requests"], [])
        finally:
            for name in ("first", "second", "third"):
                (root / name).touch()
            for client in clients:
                if client.poll() is None:
                    client.kill()
                client.wait()
