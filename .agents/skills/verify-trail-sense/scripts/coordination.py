"""Coordinate tsctl processes across worktrees sharing a user cache."""

import fcntl
import json
import os
import sys
import time
from contextlib import contextmanager
from pathlib import Path

from core import Failed


def available_mb():
    try:
        for line in Path("/proc/meminfo").read_text().splitlines():
            if line.startswith("MemAvailable:"):
                return int(line.split()[1]) // 1024
    except OSError:
        pass
    return None


def cpu_ticks():
    try:
        with Path("/proc/stat").open() as stats:
            user, nice, system, idle, wait, irq, softirq, steal = map(int, stats.readline().split()[1:9])
        busy = user + nice + system + irq + softirq + steal
        return busy, busy + idle + wait
    except (OSError, ValueError):
        return None


class Coordinator:
    def __init__(self, directory, owner):
        self.directory = directory
        self.owner = owner
        self.lease = directory / "reservation.json"

    @contextmanager
    def transaction(self):
        self.directory.mkdir(mode=0o700, parents=True, exist_ok=True)
        with (self.directory / "guard").open("a") as guard:
            fcntl.flock(guard, fcntl.LOCK_EX)
            yield

    def reservation(self):
        if self.lease.exists():
            data = json.loads(self.lease.read_text())
            if data["expires"] > time.time():
                return data
            self.lease.unlink()
        return None

    def reserve(self, minutes):
        with self.transaction():
            data = {"owner": self.owner, "expires": time.time() + minutes * 60}
            tmp = self.lease.with_suffix(".tmp")
            tmp.write_text(json.dumps(data))
            tmp.replace(self.lease)
            return data

    def release(self):
        with self.transaction():
            current = self.reservation()
            if current and current["owner"] != self.owner:
                raise Failed(f"Emulator reserved by {current['owner']}")
            self.lease.unlink(missing_ok=True)

    def requests(self):
        rows = []
        for path in sorted(self.directory.glob("*.request")):
            with path.open() as ticket:
                try:
                    fcntl.flock(ticket, fcntl.LOCK_EX | fcntl.LOCK_NB)
                except BlockingIOError:
                    rows.append(json.load(ticket))
                else:
                    path.unlink()
        return rows

    def status(self):
        with self.transaction():
            return {"reservation": self.reservation(), "requests": self.requests(),
                    "available_mb": available_mb()}

    @contextmanager
    def hold(self, resource, command, timeout):
        start = time.monotonic()
        row = {"resource": resource, "owner": self.owner, "pid": os.getpid(),
               "command": command, "active": False}
        with self.transaction():
            path = self.directory / f"{time.monotonic_ns():020}-{os.getpid()}.request"
            ticket = path.open("x")
            fcntl.flock(ticket, fcntl.LOCK_EX)
            json.dump(row, ticket)
            ticket.flush()
        try:
            warned = False
            while True:
                with self.transaction():
                    lease = self.reservation() if resource == "emulator" else None
                    queue = [r for r in self.requests() if r["resource"] == resource]
                    active = next((r for r in queue if r["active"]), None)
                    first = next((r for r in queue if not lease or r["owner"] == lease["owner"]), None)
                    if not active and first == row:
                        row["active"] = True
                        ticket.seek(0)
                        ticket.truncate()
                        json.dump(row, ticket)
                        ticket.flush()
                        break
                blocker = active or lease or first
                if time.monotonic() - start >= timeout:
                    raise Failed(f"Timed out waiting for {resource} (owner {blocker['owner']})")
                if not warned:
                    print(f"Waiting for {resource} ({blocker['owner']})", file=sys.stderr)
                    warned = True
                time.sleep(0.5)
            yield round(time.monotonic() - start, 2), ticket.fileno()
        finally:
            ticket.close()
            with self.transaction():
                path.unlink(missing_ok=True)
