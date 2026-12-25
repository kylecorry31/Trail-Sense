---
name: trail-sense-reactive-fragment-migration
description: Convert an existing Trail Sense Android fragment to the reactive fragment pattern in small, user-reviewed steps, then clean up and run final validation.
---

# Trail Sense Reactive Fragment Migration

Migrate an existing fragment to `TrailSenseReactiveFragment` without combining the work into one large, hard-to-review change. The user should be able to review each focused step before the next begins.

## Review-first workflow

1. Inspect the target fragment, its layout and directly called helpers, plus nearby reactive fragments and the hooks in `shared/extensions/` (`ScreenHooks.kt`, `Loaded.kt`, `FragmentActions.kt`, `Hooks.kt`). See the UI section of `AGENTS.md` for the target pattern and example screens. Identify current lifecycle overrides, binding access, listeners/subscriptions, member state and lazy properties, asynchronous work, and independently updated UI sections.
2. Briefly propose an ordered sequence of small steps. Start only the first requested step; do not silently perform the whole migration.
3. After each step, summarize the exact change and stop for user review. Continue only after the user approves or requests the next step. If they request a correction, keep that turn limited to the current step.
4. Do not run lint, tests, builds, or emulator checks after every incremental step unless requested. Save the cleanup and complete validation pass for the user's final-validation request or the explicitly agreed final step.

Keep each step surgical: preserve behavior, avoid unrelated cleanup, and do not stage or revert changes that are not part of the task.

## Calibrate step size

- Make each checkpoint a meaningful, reviewable slice of the migration. Do not combine independent axes such as lifecycle conversion, view-binding replacement, state migration, and asynchronous-flow redesign into one large change.
- Avoid steps that only extract or inline a tiny helper, rename a local, or move one isolated line when a closely related change would make the checkpoint coherent. Group directly dependent work, but keep unrelated changes for later checkpoints.
- Treat feedback about step size as a calibration instruction: if the user says a step is too large, pause and reduce the scope (rewinding only the work from that step if requested); if it is too small, combine adjacent planned work in the next checkpoint. Do not defend the previous sizing.
- When a user questions an implementation choice, explain the concrete behavior or constraint first. Make only the requested correction or the smallest direct improvement, then pause again rather than continuing the migration.

## Suggested migration sequence

Use only the steps relevant to the target fragment, and adapt their order when dependencies require it.

### 1. Move lifecycle work into reactive hooks

- Change the fragment to extend `TrailSenseReactiveFragment` and move view setup from `onViewCreated` into `update()`, initially retaining existing binding if that keeps the change focused.
- Replace resume/pause overrides with the matching reactive lifecycle hooks, such as `useResumeEffect` and `usePauseEffect`.
- Put one-time setup and listener registration in effects with appropriate dependencies and cleanup. Preserve the original timing, cleanup, and behavior.
- Keep hook calls unconditional and in a stable order on every `update()` call.

### 2. Replace view binding access

- Get the generated binding inside `update()` with `useBinding(XBinding::bind)`. It keeps the real view types and nullability. Use `useView<T>(id)` only for a view that isn't in the fragment's binding.
- Private sections of the fragment can take the binding. Helpers outside the fragment should accept the narrow view types they need.
- Keep view-dependent effects keyed to the view instances and other values they actually use.

### 3. Migrate event listeners and subscriptions

- Set clicks with `useClick(view) { ... }`, or `useClick(view, value) { ... }` to ignore clicks while a value is still loading. Neither needs a list of the values the callback reads.
- Set other listeners once in `useEffect`, and read changing values through `useLatest`.
- Search existing hooks before adding listener logic. Prefer `useToolEventListener` for tool broadcasts and the existing topic/subscription hooks when their types match.
- Use `useTrigger` when an event needs to invalidate or refresh reactive work.
- For an `ISubscription` or other flowable source not accepted by `useTopic`, inspect the local library API and use the existing `useSubscription` adapter when suitable. Add a reusable shared hook only when the abstraction has broader use.
- Confirm collection and cleanup behavior across pause/resume from the hook or library source; do not assume a subscription stays active while the fragment is stopped.

### 4. Move fragment fields into `update()`

- Replace fragment-level `lazy` values with `useMemo`, service lookups with `useService` or `useMemo` as appropriate, and mutable UI state with `useState`. A repo or service that the fragment's action functions use can stay a `lazy` field.
- Read preferences with `useSettings { ... }`, so the screen updates when a setting changes.
- Preserve initialization behavior and keep setters out of effect dependencies when the hook guarantees they are stable.
- Derive dependency values from existing lifecycle state when needed. For example, `lifecycleHookTrigger.onResume()` provides the current resume count; a local value may be reused across effects and background memos without adding duplicate state.

### 5. Separate asynchronous data and UI effects

- Use `useBackgroundMemo` for expensive or blocking data work instead of doing it in lifecycle callbacks or storing derived results as unrelated state.
- Use `useLoaded` when the screen must tell loading from a finished result, including a `null` one.
- Derive one immutable screen state from the data in a plain function (`XScreen.from(...)`) and unit test it. Use a sealed type when the screen has distinct modes such as loading and ready.
- Change views in `useRender(state) { ... }`. Use `useRenderTopic` for a fast sensor, so each reading doesn't run all of `update()`.
- When `update()` gets long, split it into private hooks, one per section of the screen, each with its own clicks and rendering.
- Give independent data loads independent memos and explicit refresh/lifecycle dependencies. Use cancellation when reruns should supersede ongoing work.
- Split a broad card or view updater into one effect/helper per independently rendered section when that reduces unnecessary work. Give each effect only the dependencies its helper reads.
- Keep shared derived values (for example charts or formatters) memoized only when their inputs and lifetime make that useful.
- Do not carry forward a legacy loading state machine, request IDs, or stale-view guards by default. First identify the distinct user-visible states and whether overlapping requests or stale results are actually possible; add only the state and guards needed to preserve that behavior.
- For a one-shot action initiated by a user callback (especially after consent), use `launchAction` in a fragment function. It keeps going if the user leaves the app, so wrap navigation in `withResumed`. Use `useBackgroundCallback` when the action should follow the hook's lifecycle instead. Use `useBackgroundMemo` for derived data, not as a substitute for an explicit side-effect callback. Keep loading/result state only where the UI needs to distinguish those states (for example, when `null` is a valid completed result).
- Move view mutations into effects keyed to the current view and relevant state where practical, rather than capturing a root view in an async callback and comparing it later. Retain an identity guard only when the callback can outlive its view and that guard cannot be replaced safely; explain the lifecycle constraint.
- Check whether a dialog API is synchronous or suspending before calling it from an effect. In a `launchAction`, use the suspending `confirm` and `askForText`. From a synchronous reactive effect, prefer the callback-based `Alerts.dialog`.

### 6. Cleanup and final validation

- Review the complete migration for leftover overrides, bindings, member state, redundant imports, stale helpers, unnecessary dependencies, and duplicated state.
- Check that hook order is stable, callbacks capture current values safely, and subscriptions/listeners clean up according to their lifecycle.
- Run the repository lint and the smallest relevant unit-test target. Build/install through `.agents/skills/verify-trail-sense/scripts/tsctl`; follow that skill for emulator readiness, user-path interaction, and cleanup.
- Verify the real UI path affected by the migration, exercise relevant event and pause/resume behavior, check `tsctl logs --crash` is empty, then stop the app and any emulator started for validation.
- Report the exact commands and outcomes, plus any behavior or path that could not be verified.

## Working principles

- Treat each approval boundary as a review checkpoint, not a prompt to continue autonomously.
- Prefer existing hooks and nearby reactive-fragment patterns; inspect library source when hook semantics or accepted types are unclear.
- Keep mutable UI state in `useState`; do not replace it with a plain fragment field plus manual trigger/invalidation when a state setter can be passed to the existing callback or command.
- Keep behavior-preserving conversion separate from optional simplification. Make a cleanup only when it directly improves the migrated code and does not widen the scope.
- If an implementation choice changes UX, lifecycle timing, persistence, or cancellation behavior, ask the user before choosing.
