---
name: trail-sense-reactive-fragment-migration
description: Convert an existing Trail Sense Android fragment to the reactive fragment pattern in small, user-reviewed steps, then clean up and run final validation.
---

# Trail Sense Reactive Fragment Migration

Migrate an existing fragment to `TrailSenseReactiveFragment` without combining the work into one large, hard-to-review change. The user should be able to review each focused step before the next begins.

## Review-first workflow

1. Inspect the target fragment, its layout and directly called helpers, plus nearby reactive fragments and hooks in `shared/extensions/Hooks.kt`. Identify current lifecycle overrides, binding access, listeners/subscriptions, member state and lazy properties, asynchronous work, and independently updated UI sections.
2. Briefly propose an ordered sequence of small steps. Start only the first requested step; do not silently perform the whole migration.
3. After each step, summarize the exact change and stop for user review. Continue only after the user approves or requests the next step. If they request a correction, keep that turn limited to the current step.
4. Do not run lint, tests, builds, or emulator checks after every incremental step unless requested. Save the cleanup and complete validation pass for the user's final-validation request or the explicitly agreed final step.

Keep each step surgical: preserve behavior, avoid unrelated cleanup, and do not stage or revert changes that are not part of the task.

## Suggested migration sequence

Use only the steps relevant to the target fragment, and adapt their order when dependencies require it.

### 1. Move lifecycle work into reactive hooks

- Change the fragment to extend `TrailSenseReactiveFragment` and move view setup from `onViewCreated` into `update()`, initially retaining existing binding if that keeps the change focused.
- Replace resume/pause overrides with the matching reactive lifecycle hooks, such as `useResumeEffect` and `usePauseEffect`.
- Put one-time setup and listener registration in effects with appropriate dependencies and cleanup. Preserve the original timing, cleanup, and behavior.
- Keep hook calls unconditional and in a stable order on every `update()` call.

### 2. Replace view binding access

- Retrieve views inside `update()` with `useView<T>(id)`.
- Update directly dependent helpers or binders to accept the narrow view types they need instead of an activity binding.
- Keep view-dependent effects keyed to the view instances and other values they actually use.

### 3. Migrate event listeners and subscriptions

- Search existing hooks before adding listener logic. Prefer `useToolEventListener` for tool broadcasts and the existing topic/subscription hooks when their types match.
- Use `useTrigger` when an event needs to invalidate or refresh reactive work.
- For an `ISubscription` or other flowable source not accepted by `useTopic`, inspect the local library API and use the existing `useSubscription` adapter when suitable. Add a reusable shared hook only when the abstraction has broader use.
- Confirm collection and cleanup behavior across pause/resume from the hook or library source; do not assume a subscription stays active while the fragment is stopped.

### 4. Move fragment fields into `update()`

- Replace fragment-level `lazy` values with `useMemo`, service lookups with `useService` or `useMemo` as appropriate, and mutable UI state with `useState`.
- Preserve initialization behavior and keep setters out of effect dependencies when the hook guarantees they are stable.
- Derive dependency values from existing lifecycle state when needed. For example, `lifecycleHookTrigger.onResume()` provides the current resume count; a local value may be reused across effects and background memos without adding duplicate state.

### 5. Separate asynchronous data and UI effects

- Use `useBackgroundMemo` for expensive or blocking data work instead of doing it in lifecycle callbacks or storing derived results as unrelated state.
- Give independent data loads independent memos and explicit refresh/lifecycle dependencies. Use cancellation when reruns should supersede ongoing work.
- Split a broad card or view updater into one effect/helper per independently rendered section when that reduces unnecessary work. Give each effect only the dependencies its helper reads.
- Keep shared derived values (for example charts or formatters) memoized only when their inputs and lifetime make that useful.

### 6. Cleanup and final validation

- Review the complete migration for leftover overrides, bindings, member state, redundant imports, stale helpers, unnecessary dependencies, and duplicated state.
- Check that hook order is stable, callbacks capture current values safely, and subscriptions/listeners clean up according to their lifecycle.
- Run the repository lint and the smallest relevant unit-test target. Build/install through `.agents/skills/verify-trail-sense/scripts/tsctl`; follow that skill for emulator readiness, user-path interaction, and cleanup.
- Verify the real UI path affected by the migration, exercise relevant event and pause/resume behavior, check `tsctl logs --crash` is empty, then stop the app and any emulator started for validation.
- Report the exact commands and outcomes, plus any behavior or path that could not be verified.

## Working principles

- Treat each approval boundary as a review checkpoint, not a prompt to continue autonomously.
- Prefer existing hooks and nearby reactive-fragment patterns; inspect library source when hook semantics or accepted types are unclear.
- Keep behavior-preserving conversion separate from optional simplification. Make a cleanup only when it directly improves the migrated code and does not widen the scope.
- If an implementation choice changes UX, lifecycle timing, persistence, or cancellation behavior, ask the user before choosing.
