**Always use the `verify-trail-sense` skill and its `tsctl` script for every device or emulator interaction.** Load the skill before touching a device. Never call `adb`, `am`, `dumpsys`, the `android` CLI, or `gradlew` directly for building, installing, driving, or inspecting the app. `tsctl` enforces the emulator-versus-physical-device safety gates that raw commands skip. If `tsctl` can't do what you need, add a subcommand to it (and its docs) instead of working around it with raw commands. Behavior changes to the app are not verified until you have driven the real user path with `tsctl` on the emulator and checked `tsctl logs --crash` is empty.

Use `.agents/skills/verify-trail-sense/scripts/tsctl` to build, test, lint, and run the app (see the `verify-trail-sense` skill and `tsctl --help`):
- `tsctl build [variant...]`: build APKs (default `debug`)
- `tsctl test unit [test-filter ...]`: run unit tests. Each filter is forwarded to Gradle with `--tests`.
- `tsctl test android [test-class-or-method-filter ...] [--timeout seconds]`: run connected Android tests on the emulator, with a timeout defaulting to 1800 seconds including compilation. Most individual integration tests should finish in 60 to 180 seconds; use the timeout for focused runs when practical.
- `tsctl lint`: run Detekt linting
- `tsctl emu start`, `tsctl app install`, `tsctl app seed`, `tsctl open <tool>`, `tsctl ui ...`: start the emulator and drive the app to verify changes

Batch related test filters in one invocation whenever possible. For long commands, use completion notifications or wait on the running process instead of sleeping before checking its output. Do independent work while it runs.

On the emulator, batch known sequences like `tsctl ui batch 'tap desc=Tools' 'tap desc=Navigation'` when no intermediate inspection is needed. Check the screen after a failure because earlier steps remain applied.

For UI verification, use `tsctl ui find "first" "second"` to search one layout for multiple terms. Use `ui tap --wait 5000` or `ui type --wait 5000` for a target that may take time to appear, and `ui wait` for a visible result.

Gradle runs queue automatically across worktrees. For multi-command emulator verification, prepare the build first, reserve the emulator with `tsctl resources acquire emulator --minutes 10`, and always run `tsctl resources release emulator` when finished. Renew before expiry if needed. Agents sharing one checkout must each set a distinct, stable `TSCTL_SESSION` for all commands. Use `tsctl resources status` to inspect ownership, the queue and recent Gradle measurements.

tsctl defaults to the emulator. It needs explicit user approval for any action on a physical device, unless the user gave full control of that package on that device.

If performing a code review, ignore the non en-US translations (strings, guides, and changelogs), the guide files outside of guides/en-US (site and app guides are copied from that on demand and do not need review), and the agent skills.

The `guides/en-US/*.txt` files are the source of truth for the user guides. All other guides (other locales, and the copies in the site and app) are only updated by the translation or weekly update process (`scripts/weekly-update.sh`, run manually by the user), so never edit them.

Always use the android CLI and associated skills when applicable.

## Property tests

Property tests use lynx, live beside the unit tests in `app/src/test`, and are named `*PropertyTest`. `gradle.properties` sets the seed to 1, so do not pass one in a test. Use a modest number of iterations so the unit suite stays fast.

Only write one where generated inputs can find something examples can't: a large space of inputs or operation sequences, such as round trips, parsers, geometry, and stateful structures. Do not write one for behavior the unit tests already cover, for simple field mappings, or for guards and state tables that a few examples can list in full.

Keep generators and checks deterministic and repeatable: lynx runs them again to simplify a failure.

Do not stub a mock in each iteration: a stubbed mock is never freed, so the nightly run runs out of memory. Use a fake, or create each stubbed mock once and reuse it. Create mocks with `stubOnly = true`.

The reader must be able to confirm the check is correct, so keep them very clean:
- The test name is the invariant: a backtick string stating what must always be true. Test one invariant per test
- Make the generated states and the invariant easy to see, using named generators and checks instead of long chains of conditions
- The test name states the invariant, so do not repeat it in a comment. Only comment a test for what the name cannot say, such as a tolerance, an unchecked case or a known bug
- Comment them well. The comment rules below do not apply to `*PropertyTest.kt` or `test_utils/PropertyGenerators.kt`. Say on the class what is under test and what is generated, and on generators and checks what they produce, including any bias, tolerance, or excluded input and the reason for it.

When one fails, decide whether the app or the test is wrong before changing either.

## UI

New and migrated screens extend `TrailSenseReactiveFragment`. In `update()`, read the data, turn it into one screen state, then draw it:
- `useBinding`, `useSettings`, `useLoaded`: get the views, settings, and data that takes time to load
- `useConflatedLoaded`: data that takes time to load and must keep updating while its inputs change quickly, such as while dragging
- `XScreen.from(...)`: a plain function that builds the screen state, with unit tests
- `useRender(state)`: the only place that changes views, apart from `useRenderTopic` for a fast sensor
- `useClick`: button clicks. For other listeners, use `useEffect` with `useLatest`.
- `launchAction`: user actions that suspend, with `confirm` and `askForText` for dialogs

The hooks are in `shared/extensions/` (`ScreenHooks.kt`, `Loaded.kt`, `FragmentActions.kt`). Examples to copy, from small to large:
- `WaterPurificationFragment`: a screen with loading, ready, and running states
- `PackItemListFragment` and `CreateItemFragment`: a list and a form
- `PathOverviewFragment`: a large screen split into one hook per section

In settings screens, use `setupSetting` for a preference and `setOptions` for its list of choices. `PathsSettingsFragment` shows both.

To convert an existing fragment, use the `trail-sense-reactive-fragment-migration` skill.

## Comments

Do not write comments that say what code does. Make the code say it with names, types, and structure. The only allowed comment explains why some confusing or unclear code is needed, usually because of a behavior of Android, a device, a library, or a file format that we can't change. A rename or refactor can make a surprise in our own code obvious, so prefer that over a comment. Do not leave commented-out code, TODOs, or section banners.

Start every allowed comment with `WHY:`, for example `// WHY: Some Samsung devices report X as Y`. Keep it short. It may end with a link to the issue that explains the constraint. The Orion `WhyComment` detekt rule rejects any `//` or `/* */` comment that doesn't start with `WHY:`.

KDoc (`/** */`) is allowed, but only when a parameter, return value, or thrown exception is unclear from its name and type, for example its units, range, coordinate system, what null or a sentinel value means, a precondition, or which exceptions it throws. Do not write KDoc that restates the name of the function or its parameters.
