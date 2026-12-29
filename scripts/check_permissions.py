import os
import re
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
APK = ROOT / "app/build/outputs/apk/debug/app-debug.apk"
ALLOWED_PERMISSIONS = ROOT / "config/permissions.txt"
# WHY: androidx.fragment:fragment-testing-manifest adds this to debug builds only
DEBUG_ONLY_PERMISSIONS = {"android.permission.REORDER_TASKS"}


def find_aapt2():
    sdk = os.environ.get("ANDROID_HOME") or Path.home() / "Android/Sdk"
    versions = sorted(
        Path(sdk).glob("build-tools/*/aapt2"),
        key=lambda path: [int(part) for part in re.findall(r"\d+", path.parent.name)],
    )
    if not versions:
        sys.exit(f"aapt2 not found in {sdk}/build-tools")
    return versions[-1]


def requested_permissions(apk):
    output = subprocess.run(
        [find_aapt2(), "dump", "permissions", apk],
        check=True,
        capture_output=True,
        text=True,
    ).stdout
    package = re.search(r"^package: (\S+)", output, re.MULTILINE).group(1)
    permissions = re.findall(r"^uses-permission: name='([^']+)'", output, re.MULTILINE)
    return {name for name in permissions if not name.startswith(f"{package}.")}


def main():
    if not APK.exists():
        sys.exit(f"Build the debug APK first: {APK} not found")

    allowed = set(ALLOWED_PERMISSIONS.read_text().split())
    requested = requested_permissions(APK) - DEBUG_ONLY_PERMISSIONS

    problems = []
    for name in sorted(requested - allowed):
        problems.append(f"New permission {name}. It needs maintainer approval.")
    for name in sorted(allowed - requested):
        problems.append(f"Unused permission {name}. Remove it from {ALLOWED_PERMISSIONS.name}.")

    if problems:
        sys.exit("\n".join(problems))

    print(f"{len(requested)} permissions, all allowed")


if __name__ == "__main__":
    main()
