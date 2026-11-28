# Android performance: diagnosis and plan

Status: diagnosis from source reading. **Nothing here was measured on a device and nothing was compiled** — this sandbox
has no JDK, Gradle, Android SDK or emulator. Every claim below is either a code citation or arithmetic with its
assumptions stated. Treat the ranking as a hypothesis to confirm with the measurements in the last section.

Desktop and Android run **the same composables**: `androidApp/` is 373 lines of activity shell, and effectively the whole
UI lives in `shared/src/commonMain` (~57,600 lines of Kotlin). So "Android is slow, desktop is fine" is not two
implementations diverging — it is one implementation that fits in a desktop's headroom and does not fit in a phone's.
Desktop has a JIT-warmed JVM, a desktop GPU and no memory pressure; a mid-range phone has maybe a tenth of the CPU
budget, a shared mobile GPU and a hard per-app heap. The same waste is invisible on one and fatal on the other.

---

## 1. The separation

Forking the UI into `androidMain` / `desktopMain` copies would duplicate 57k lines and guarantee drift. Instead the
seam is a **policy object**: shared code asks a question, each platform answers for itself.

```
shared/src/commonMain/.../perf/PerfPolicy.kt          expect object — the questions
shared/src/desktopMain/.../perf/PerfPolicy.desktop.kt  today's behaviour, unchanged
shared/src/androidMain/.../perf/PerfPolicy.android.kt  tuned, by DeviceProfile.tier
```

Rules that keep desktop safe:

1. **The desktop actual is the reference.** Every dial answers with whatever the code did before the seam existed.
   Android tuning then cannot reach a desktop build. Do not "optimise" the desktop file.
2. **Tier-dependent dials are `get()`, not initialised `val`.** `DeviceProfile.tier` is set in
   `PearApplication.onCreate`, which can run *after* `PerfPolicy` is first loaded. An initialised `val` would freeze the
   default tier (`High`) for the whole process and silently disable the tuning on real phones.
3. **Every dial is read somewhere.** A dial nothing reads is dead weight.

Current dials, and where they bite:

| Dial | Desktop | Android | Read at |
|---|---|---|---|
| `posterHoverEffects` | `true` | `false` (all tiers) | `home/PosterCard.kt` |
| `posterNetworkBadge` | `true` | `High` only | `home/PosterCard.kt` |
| `imageProgressivePreview` | `true` | `High` only | `net/ImageLoader.kt` |
| `imageEdgeCap` | `MAX_VALUE` | Low 960 / Mid 1080 / High none | `perf/DeviceProfile.capEdge` |

To tune Android further: add a question, answer `true`/uncapped on desktop, answer by tier on Android, read it at the
one call site that matters. That is the whole workflow.

---

## 2. Findings, ranked

### F1 — The phone Home feed is not virtualized (highest impact)

`home/HomeScreen.kt:154-177` — the compact (phone) branch:

```kotlin
} else {
    val scroll = rememberScrollState()
    Column(Modifier.fillMaxSize().verticalScroll(scroll)...) {
        Column(...) {
            Crossfade(...) { HeroCarousel(...) }
            FeedRows(model, onSelectTitle, onSeeAll)   // every row, all at once
        }
    }
}
```

`Column` + `verticalScroll` composes, measures and lays out **every child eagerly**. The rows are `DragLazyRow`, so they
virtualize *horizontally*, but nothing virtualizes *vertically*. With the 12-add-on-row cap plus suggestions, themes,
Continue Watching, lists and Up Next, that is on the order of 15–20 rows alive simultaneously, each with its own
`LazyListState`, its own `snapshotFlow` collector (`shell/DragScroll.kt:53-62`) and its own set of composed posters.

Estimate, assumptions stated: a 360dp-wide phone shows ~3 posters at `posterWidth = 110.dp`, plus LazyRow's prefetch —
call it 5 composed per row. 20 rows × 5 = **~100 `PosterCard`s composed at once**. A TMDB `w500` poster is 500×750;
`maxEdge = 600` leaves `inSampleSize = 1` (750/2 = 375 < 600), so it decodes at full 500×750 = **1.5 MB** of ARGB_8888.
100 × 1.5 MB ≈ **150 MB of decoded pixels demanded at launch**, against a 96 MB budget on a Mid phone
(`PearApplication.kt`, `MID_IMAGE_BUDGET_BYTES`). The cache evicts and re-decodes continuously — thrashing, not caching.

The wide/desktop branch (`HomeScreen.kt:128`) has the same `verticalScroll`, which is why this is a shared defect that
only *hurts* on Android.

**Fix:** make the compact feed a `LazyColumn` — one lazy item per row, hero as the first item. Spec in §4.

### F2 — Nothing in the codebase can skip recomposition

There were **zero `@Immutable` / `@Stable` annotations in 57,600 lines**. `MetaPreview` (`model/MetaPreview.kt:42,45`)
has `List<Int>?` and `List<String>?` fields; Compose's stability inference cannot prove a `List` immutable, so it marks
the whole class **unstable**. `CatalogRow` (`model/AddonModels.kt:269`) holds `List<MetaPreview>` and is unstable too.

Consequence: `PosterCard(item: MetaPreview, …)` and `CatalogRowView(row: CatalogRow, …)` are **never skippable**. Any
recomposition of an ancestor recomposes every visible row and every poster in it, regardless of whether the data changed.

Combined with F1 this is multiplicative: ~100 non-skippable posters, recomposed whenever anything above them changes.

**Fixed now (partly):** `MetaPreview` is annotated `@Immutable`. It is a data class, all fields `val`, structural
`equals`, and no call site mutates those lists in place (checked) — so the promise holds.

**`CatalogRow` must NOT be annotated**, and there is now a comment in the source saying why: its `equals` compares
**only `id`** (`AddonModels.kt:270`). Marking it stable would make Compose trust that `equals` and skip a row whose
`items` changed but whose `id` did not — stale posters on screen. It also reaches `Addon`, which has mutable fields.
This is the trap to avoid when continuing this work.

### F3 — Every poster carries desktop-only machinery and a network call

`home/PosterCard.kt`, per poster, before this change:

- `LaunchedEffect(item.id)` → `tmdb.network(id, type)` for **every series**. Uncached, that is a `/find` plus a
  `/tv/{id}` request (`meta/TmdbClient.kt:338-353`). With F1, ~100 posters compose at launch → a request burst that
  competes with the artwork for the radio and the decode pool.
- `collectIsHoveredAsState()` + `collectIsPressedAsState()` — two flow collections.
- `hoverable(source)` + `pointerHoverIcon(PointerIcon.Hand)` — **meaningless on a touch screen**, still paid for.
- `animateFloatAsState` for the press/hover scale — an animation object per poster even at rest.
- `graphicsLayer { scaleX; scaleY }` — a layer per poster.
- `menuAnchor(anchor)` + `MutableInteractionSource` + `MenuAnchor`.

**Fixed now:** hover collection, `hoverable` and the hand cursor are gone on Android; the badge is `High`-only. The press
scale stays — it is genuine touch feedback.

**Still to do:** the badge should be resolved for posters *actually on screen*, not merely composed. Once F1 lands,
"composed" and "visible" converge and the badge can be re-enabled on all tiers.

### F4 — Lazy rows have no keys

`home/CatalogRowView.kt:65` was `items(row.items) { … }`. Without keys, LazyRow identifies items **positionally**: when a
row's content is replaced (enrichment, re-filter, add-on refresh), every slot is a different item, so state is thrown
away and every `LaunchedEffect(item.id)` restarts — re-running the badge fetch and the image load.

**Fixed now:** `contentType = { "poster" }`, so poster slots recycle among themselves instead of mixing with the
trailing "See all" item. Zero risk.

**Still to do — keys, carefully.** `key = { it.id }` is the real win but **Compose throws on duplicate keys**, and a row
assembled from several sources can repeat an id. Dedupe first (`distinctBy { it.id }`) or key on a composite that is
guaranteed unique. Do not add keys blind.

### F5 — Shell-scope animations recompose the whole page tree

`shell/AdaptiveShell.kt:154-160`:

```kotlin
val animatedAmbient by animateColorAsState(targetAmbient, tween(900, …))
val ambientStrength by animateFloatAsState(if (heroPage) 1f else 0f, tween(1800))
…
val fold by animateFloatAsState(if (homeShown) shell.feedCollapse.progress else 0f, tween(140))
```

These are read in `AdaptiveShell`'s **composition** scope, above `GlassScene` → `ShellPages` → every tab → `NavHost` →
`HomeScreen` → every row → every poster. So for the duration of a 900 ms / 1800 ms ambient fade, **every frame
recomposes the entire shell**, and with F2 nothing below it can skip. Opening or closing a detail page therefore costs
~1.8 s of full-tree recomposition.

`fold` is only read in the `Expanded` branch, so phones dodge that one — but `FeedCollapse.report` still writes into a
`mutableStateMapOf` on every horizontal drag frame (`shell/FeedCollapse.kt:17`), and every row runs a `snapshotFlow`
collector to feed it.

**Fix:** move these reads out of composition and into the draw phase. `AmbientWash` already takes plain values; pass a
lambda (`() -> Color`) or read the animated state inside `drawBehind`, the way `Modifier.attachedAmbient`
(`home/AmbientColor.kt:89-100`) already correctly does — its `glow` is read inside `drawBehind`, so it invalidates draw
only. Apply the same pattern to `AmbientWash` and the sidebar-width lerp. This is a contained change with a large payoff
and it helps desktop too.

### F6 — Every visited tab and every pushed page stays composed forever

`shell/AdaptiveShell.kt:246` composes each tab in `shell.visited` and keeps it under `KeepAlive` (line 267).
`nav/NavStack.kt:124` composes every entry in the back stack. Buried pages are correctly **not measured or drawn**
(`NavStack.kt:149-159`, `KeepAlive`'s `layout`), which is good — but they remain **composed**, holding their state,
their `LaunchedEffect`s and their bitmaps, and they still recompose when their state changes.

On a phone, visiting all five tabs and drilling into a few titles accumulates a large live composition. This is a
memory problem that becomes a frame-time problem through GC pressure.

**Fix (needs care):** cap retained tabs on Android by tier, or drop the *composition* of long-buried pages while
persisting scroll position and list state to a `rememberSaveable`-backed holder. Do not simply delete keep-alive — it
would lose scroll position, which is a deliberate feature.

### F7 — Ambient colour does 24 separate pixel readbacks

`home/AmbientColor.kt:59` and `net/DominantColor.kt:32` call `readPixels(row, 0, y, w, 1)` inside a 24-iteration loop.
On Android each call is a JNI round-trip into the bitmap, and `heroAmbientFor` may hand it a bitmap decoded at the
1600 default (`ImageMemoryCache.get(url)` with no edge argument). It runs on `Dispatchers.Default`, so it does not block
the UI thread directly, but it competes for CPU and memory bandwidth during scroll.

**Fix:** one `readPixels` of the whole (already tiny, 96px) bitmap into a single `IntArray`, then sample it in memory.
24 JNI calls → 1.

### F8 — The Android release build is unoptimised

`androidApp/build.gradle.kts`:

```kotlin
release { isMinifyEnabled = false }
```

No R8, no resource shrinking, and **no baseline profile anywhere in the repo** (no `profileinstaller` dependency, no
`baseline-prof.txt`, no `baselineProfile` plugin). For a Compose app this is the single largest *non-code* loss: without
a baseline profile the Compose runtime and the app's hot paths are interpreted and JIT-compiled at startup, which is
exactly the "app feels heavy" symptom. Published Compose apps typically see **20–40 % faster startup and first scroll**
from a baseline profile alone.

Also note: if the user is testing a **debug** build, that alone explains a large part of the gap. Debug Compose on
Android is dramatically slower than release, while `:desktopApp:run` is a normal optimised JVM. **Confirm which build
is being judged before optimising anything else.**

---

## 3. What changed in this pass

All behaviour changes are Android-only. Desktop answers are byte-for-byte the old behaviour.

| File | Change |
|---|---|
| `perf/PerfPolicy.kt` *(new)* | The expect seam, with the rules above |
| `perf/PerfPolicy.desktop.kt` *(new)* | Reference answers — old behaviour |
| `perf/PerfPolicy.android.kt` *(new)* | Tier-based answers |
| `perf/DeviceProfile.kt` | `capEdge` consults `imageEdgeCap`; Low-tier rules unchanged |
| `home/PosterCard.kt` | Hover machinery and badge behind dials |
| `net/ImageLoader.kt` | Progressive preview behind a dial |
| `home/CatalogRowView.kt` | `contentType` on poster slots |
| `model/MetaPreview.kt` | `@Immutable` — makes `PosterCard` skippable |
| `model/AddonModels.kt` | Comment: why `CatalogRow` must not be annotated |

Expected effect: fewer launches-time requests, roughly half the image requests on Low/Mid, less decoded memory per
picture, and — the important one — posters that can finally skip recomposition. **Unverified: this needs a build.**

---

## 4. Next, in order

1. **Confirm release vs debug, and add a baseline profile + R8.** Cheapest, biggest, no UI risk. See F8.
2. **Virtualize the compact feed (F1).** The headline fix. Sketch:
   - Replace the compact `Column.verticalScroll` with `LazyColumn`, `state = rememberLazyListState()`.
   - `item(contentType = "hero") { Crossfade(...) { HeroCarousel(...) } }`, then
     `items(rows, key = { it.id }, contentType = { "row" }) { CatalogRowView(...) }`.
   - `FeedRows` currently emits rows as plain composables into a `ColumnScope`; it needs to become a `LazyListScope`
     extension so each row is its own lazy item. That is the bulk of the work.
   - `attachedAmbient()` sits on the inner `Column` — move it to a `drawBehind` on the `LazyColumn` so the wash does not
     scroll with the content.
   - `HeroCarousel` takes `scroll: ScrollState`; it will need the `LazyListState` equivalent (first visible item +
     offset) for its parallax.
   - Keep the wide branch exactly as it is. This is a compact-branch-only change.
3. **Move shell animations to the draw phase (F5).** Contained, helps both platforms.
4. **Keys on lazy rows (F4)** — after deduping ids.
5. **Badge only for visible posters (F3)**, then re-enable on all tiers.
6. **Single-readback ambient colour (F7).**
7. **Bound retained compositions (F6)** — last, because it risks scroll-state regressions.

Optional, separate from performance: `:shared` always configures its Android target, so **a desktop-only build still
needs an Android SDK** (noted in `shared/build.gradle.kts`). Splitting that means gating the
`com.android.kotlin.multiplatform.library` plugin and the `androidMain` source set behind a Gradle property, and
conditionally including `:androidApp` in `settings.gradle.kts`. Worth doing for desktop CI, but it is a build-graph
change, not a frame-time one — and it should not be attempted without being able to run Gradle.

---

## 5. How to verify (this sandbox cannot)

The app already has the instrumentation; use it rather than guessing.

- **`FramePacing` / `FrameWatch`** (`glass/FramePacing.kt`) is already fed by `Window.OnFrameMetricsAvailableListener`
  in `MainActivity.onStart`. It currently only triggers the glass step-down. Log `FrameWatch`'s computed fps to see
  real numbers per screen.
- **`PearTrace`** — `App.kt:184-197` already samples `ui.frameGapMs` and events on gaps > 40 ms. Turn tracing on and
  scroll Home; the gap distribution is the answer.
- **Compose recomposition counts** — Android Studio's Layout Inspector "recomposition counts" on `PosterCard` while
  scrolling. Before F2 it should be high and unrelated to data changes; after, near zero when idle. This is the
  cleanest proof that the `@Immutable` change worked.
- **Macrobenchmark** with `FrameTimingMetric` on a Home scroll, release build, same device, before/after. This is the
  only number worth quoting.
- **`adb shell dumpsys gfxinfo com.mediahub.pear`** for janky-frame percentage, and Android Studio's memory profiler
  for the decoded-bitmap total (compare against the tier budget in `PearApplication`).

A/B any dial by flipping the Android actual — that is what the seam is for.
