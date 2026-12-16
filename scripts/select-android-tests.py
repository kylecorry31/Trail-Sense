#!/usr/bin/env python3
"""Select the Android instrumentation test packages affected by a set of changed files.

Usage:
  select-android-tests.py <base-ref>      diff <base-ref>...HEAD
  git diff --name-only main | select-android-tests.py --stdin

Writes mode, packages, shards and num_shards to $GITHUB_OUTPUT when it is set and a
human-readable explanation to stdout.

Modes:
  none      no changed file maps to an Android test
  packages  run only the listed test packages (comma separated)
  full      run the whole suite, sharded
"""

import json
import os
import subprocess
import sys
from pathlib import Path

REPO_ROOT = Path(__file__).resolve().parent.parent
BASE_PACKAGE = "com.kylecorry.trail_sense"
BASE_PATH = Path("com/kylecorry/trail_sense")
ANDROID_TEST_ROOT = REPO_ROOT / "app/src/androidTest/java" / BASE_PATH
FULL_SUITE_SHARDS = 4

NON_TEST_SOURCE_SETS = {"test"}
IGNORED_TEST_DIRS = {"screenshots", "scratch"}

FULL_SUITE_PATHS = (
    "app/src/androidTest/assets/",
    "app/src/androidTest/java/com/kylecorry/trail_sense/test_utils/",
    "app/build.gradle.kts",
    "app/proguard-rules.pro",
    "build.gradle.kts",
    "settings.gradle.kts",
    "gradle.properties",
    "gradle/",
    "scripts/run-emulator-android-test.sh",
    "scripts/run-emulator-integration-tests.sh",
    "scripts/select-android-tests.py",
    ".github/workflows/android-test-pr.yml",
)


def is_full_suite_trigger(path):
    if path.startswith(FULL_SUITE_PATHS):
        return True
    return path.startswith("app/src/") and path.endswith("/AndroidManifest.xml")


def tool_package_dir(relative_dir):
    parts = relative_dir.parts
    if len(parts) >= 2 and parts[0] == "tools":
        return Path(*parts[:2])
    return None


def deepest_test_dir(relative_dir):
    """Deepest test directory containing the file's directory, never a top-level one unless the file sits directly in it."""
    candidate = relative_dir
    while candidate != Path("."):
        is_top_level = len(candidate.parts) == 1
        if (ANDROID_TEST_ROOT / candidate).is_dir() and (not is_top_level or candidate == relative_dir):
            return candidate
        candidate = candidate.parent
    return None


def test_dir_for(path):
    parts = Path(path).parts
    if len(parts) < 7 or parts[:2] != ("app", "src") or parts[3] != "java":
        return None
    if parts[2] in NON_TEST_SOURCE_SETS:
        return None
    if Path(*parts[4:7]) != BASE_PATH:
        return None
    relative_dir = Path(*parts[7:]).parent
    if relative_dir == Path("."):
        return None

    candidate = tool_package_dir(relative_dir) or deepest_test_dir(relative_dir)
    if candidate is None or candidate.parts[0] in IGNORED_TEST_DIRS:
        return None
    if not (ANDROID_TEST_ROOT / candidate).is_dir():
        return None
    return candidate


def select(changed_files):
    full_suite_triggers = [f for f in changed_files if is_full_suite_trigger(f)]
    if full_suite_triggers:
        return "full", {}, full_suite_triggers

    sources_by_package = {}
    for path in changed_files:
        test_dir = test_dir_for(path)
        if test_dir is not None:
            package = ".".join((BASE_PACKAGE, *test_dir.parts))
            sources_by_package.setdefault(package, []).append(path)

    if not sources_by_package:
        return "none", {}, []
    return "packages", merge_into_parent_packages(sources_by_package), []


def merge_into_parent_packages(sources_by_package):
    merged = {}
    for package in sorted(sources_by_package, key=len):
        parent = next((p for p in merged if package.startswith(p + ".")), None)
        merged.setdefault(parent or package, []).extend(sources_by_package[package])
    return merged


def changed_files_from_git(base_ref):
    result = subprocess.run(
        ["git", "diff", "--name-only", "--no-renames", f"{base_ref}...HEAD"],
        cwd=REPO_ROOT,
        check=True,
        capture_output=True,
        text=True,
    )
    return [line for line in result.stdout.splitlines() if line]


def write_github_outputs(mode, packages):
    output_path = os.environ.get("GITHUB_OUTPUT")
    if not output_path:
        return
    shards = list(range(FULL_SUITE_SHARDS)) if mode == "full" else [0]
    num_shards = str(FULL_SUITE_SHARDS) if mode == "full" else ""
    with open(output_path, "a") as output:
        output.write(f"mode={mode}\n")
        output.write(f"packages={','.join(sorted(packages))}\n")
        output.write(f"shards={json.dumps(shards)}\n")
        output.write(f"num_shards={num_shards}\n")


def describe(mode, sources_by_package, full_suite_triggers):
    if mode == "full":
        lines = ["Running the full suite because of:"]
        lines += [f"  {path}" for path in full_suite_triggers]
    elif mode == "none":
        lines = ["No changed file maps to an Android test."]
    else:
        lines = ["Running these test packages:"]
        for package in sorted(sources_by_package):
            lines.append(f"  {package}")
            lines += [f"    <- {path}" for path in sources_by_package[package]]
    return "\n".join(lines)


def main():
    arguments = sys.argv[1:]
    if arguments == ["--stdin"]:
        changed_files = [line.strip() for line in sys.stdin if line.strip()]
    elif len(arguments) == 1 and not arguments[0].startswith("-"):
        changed_files = changed_files_from_git(arguments[0])
    else:
        print(__doc__, file=sys.stderr)
        return 2

    mode, sources_by_package, full_suite_triggers = select(changed_files)
    write_github_outputs(mode, sources_by_package)
    print(describe(mode, sources_by_package, full_suite_triggers))
    return 0


if __name__ == "__main__":
    sys.exit(main())
