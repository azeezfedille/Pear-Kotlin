# Pear.

**Your whole watch life in one native desktop and Android app.**

> **Status: Windows only, for now.** The Windows desktop app is the only version you can download today. The Android app is built from the same code and runs, but it isn't published yet because it is still in a non-optimised state: the phone layout needs a performance pass first (see [Android](#android-not-published-yet)). The Linux packaging in the build scripts isn't a supported release.

> **Also on iOS.** Pear. has a native iOS app, built in Swift and SwiftUI with the same design language and feature set. Find it in the [Swift repository](REPLACE_WITH_SWIFT_REPO_URL). This repository is the Kotlin version, for desktop and Android.

Pear. brings your library, your watch history, your Stremio add-ons, your Jellyfin and Plex servers and an optional peer-to-peer engine into a single app. It plays everything in an mpv-based player, wrapped in a Liquid Glass interface that follows the iOS app's design and eases off on its own when the machine is struggling.

It's Kotlin and Compose Multiplatform: no web views, no Electron. Desktop and Android run the same screens from one shared codebase, and each profile gets its own history, library and content rules. It can also keep your devices in step with **Pear.pair** and play the same title together with friends in a **watch party**.

> Pear. doesn't host, provide or index any media. Sources come only from the add-ons, servers and links you add yourself. Everything is saved per profile and stays on your device unless you connect a service or sign in to Pear.pair.

## A note on AI assistance
The app was created with the assistance of AI tools. They helped throughout the development. However the ideas and directions and decisions behind the app were human made, and the app went through multiple tests to confirm that it is up to standards.

## Screenshots

<p align="center">
  <img src="docs/screenshots/01.webp" width="48%" alt="Home with the poster panel, Continue Watching and themed rows">
  <img src="docs/screenshots/02.webp" width="48%" alt="Explore with genre chips, sorting and themed rows">
</p>
<p align="center">
  <img src="docs/screenshots/03.webp" width="48%" alt="Title page with seasons, episode cards, trailers and More like this">
  <img src="docs/screenshots/04.webp" width="48%" alt="Source picker as a glass panel over the whole window">
</p>
<p align="center">
  <img src="docs/screenshots/05.webp" width="48%" alt="Player controls with subtitles and the controls pill">
  <img src="docs/screenshots/06.webp" width="48%" alt="Player info card for the current episode">
</p>
<p align="center">
  <img src="docs/screenshots/07.webp" width="48%" alt="Profile page with watch stats, integrations and library settings">
</p>

## At a glance

| | |
|---|---|
| **Windows desktop** | Available now. A per-user installer (no administrator rights), a resizable window that remembers where you left it, and a dark native title bar |
| **Android** | Built from the same code, **not published yet**. See [Android](#android-not-published-yet) |
| **One codebase** | Kotlin and Compose Multiplatform. Desktop and Android share the whole interface, so a fix or feature lands on both |
| **Native mpv player** | libmpv with hardware decoding, MKV and nearly every audio and subtitle format, with HDR tone mapping |
| **Liquid Glass interface** | Real blur and refraction on the sidebar, panels and player controls, with Frosted and Flat looks when you want something lighter |
| **Wide and compact layouts** | A glass sidebar and a poster-panel Home on a desktop window, a tab bar on a narrow window or a phone |
| **Battery-aware** | Glass falls back to flat on low battery, hidden pages stop animating, and images are downsampled to the size they're shown at |
| **Integrations** | TMDB, TheTVDB, MDBList, Simkl, TheIntroDB and OpenSubtitles, with TMDB built in |
| **Stremio add-ons** | Install any add-on, reorder them, pin sources. AIOMetadata gets its own catalogue picker |
| **Peer-to-peer** | An embedded Rust torrent engine for streams, off by default, and it only runs while a stream is open |
| **Jellyfin and Plex** | Your own libraries are offered first, ahead of every add-on |
| **Pear.pair (experimental)** | Keep profiles, history, library and progress in step across your devices, with no email or password |
| **Watch party** | Play the same title together. Every guest streams it from their own add-ons, and no stream link is ever shared |
| **Keyboard and mouse** | Shortcuts in the app and the player, click-drag scrolling, right-click menus, and media keys that work while another window has focus |
| **In-app updates** | A card offers new releases, downloads the installer, checks its SHA-256 and installs it |
| **Downloads** | Save movies and episodes to watch offline |
| **Profiles** | Up to eight, each with its own history, library, content filters and stats |
| **Same backup format as iOS** | Settings backups use Apple's property-list format, so a backup made on iOS restores here |

## Get it

**Windows 10 or 11 (64-bit).** Download `PearSetup.exe` from the [Releases page](https://github.com/azizfedhil/media-beta/releases) and run it. It installs for your user only, so it needs no administrator rights and shows no UAC prompt.

The player needs libmpv, which isn't bundled because of its size and licence. The installer downloads it, checks it against a pinned SHA-256 and puts it in `%LOCALAPPDATA%\Pear\native`. If the file is ever missing or doesn't match, the app fetches it again at launch. It lives outside the app folder, so updates keep it. You need an internet connection the first time.

Pear. updates itself from then on (see [Updates](#updates)).

## Features

### Native player

Pear.'s player is built on [mpv](https://mpv.io), loaded as libmpv. mpv demuxes and decodes, and each frame is drawn straight into the interface, so the video sits inside the same glass scene as the rest of the app and the controls can blur it. MKV, a wide range of audio codecs and embedded subtitles all play.

- **Hardware decoding** is on by default. HDR is tone mapped to SDR on the way, so it doesn't come out washed out
- **Fast 4K mode** in the Display panel caps the picture at 1080p and scales it up, for machines that struggle with 4K
- A resumed video opens straight at your saved position rather than loading from 0:00 and then seeking
- Speed control, ±10 second skips, and a seek bar that shows how far ahead is buffered
- Audio track switching and an audio delay setting
- A favourite audio language (Settings -> Playback -> Subtitles) that is picked automatically when a file's tracks load. Choosing a track by hand only changes that video
- Video aspect, Fast 4K mode and full screen behind the Display button
- Autoplay for the next episode
- A controls pill you arrange yourself: pin and reorder Speed, Episodes, Sources, Volume, Display, Subtitles, Audio track and Next episode
- A source switcher inside the player, and an info card for the current episode (see the screenshots)
- The screen stays awake while a video plays, on Windows and Linux
- The loader shows what a torrent is doing while it connects

The player's keys:

| Key | Does |
|---|---|
| Space | Play and pause |
| ← and → | Skip 10 seconds (hold Shift for 30) |
| ↑ and ↓ | Volume |
| M | Mute |
| F | Full screen |
| Mouse wheel | Volume |
| Click | Show or hide the controls |
| Double-click | Full screen |

Media keys (play/pause, next, previous and stop) work from anywhere on Windows, even while another window has focus. If another app such as a browser or Spotify has claimed the same keys, Windows keeps them for that app.

### Skip intro, recap and credits

Skip buttons appear for intros, recaps, credits and previews, using community-verified timestamps from [TheIntroDB](https://theintrodb.org). There's no account or key. For shows it doesn't know, an optional manual skip button jumps ahead by a time you choose. A Next Episode button shows near the end of a file.

### Subtitles

Subtitles come from the file or from OpenSubtitles, with no account or API key. Your preferred language is listed first. The style editor controls size (12 to 72), colour, font (System, Rounded, Serif, Mono), weight, edge (none, shadow, outline), background opacity and distance from the bottom. Change it inside the player and it becomes your default.

### Liquid Glass interface

The interface follows the iOS app's Liquid Glass design, built on [Haze](https://github.com/chrisbanes/haze). The sidebar, panels, source picker and player controls blur and refract whatever is behind them, including the video itself. Title pages have a full-bleed hero, and the title shows as a clear logo when one exists. Episode cards are tinted from the colour of their own still. Pick an accent colour and the whole app follows it live.

**Settings -> Appearance** picks the look:

- **Liquid Glass** (the default): blur plus edge refraction and highlights
- **Frosted blur**: a blur with a tint, lighter than glass
- **Flat**: no blur at all, for the slowest machines

The sidebar can follow the app's look or be set on its own to Liquid, Frosted or Flat.

Glass never sits inside other glass: a surface drawn inside another one falls back to flat, so panels stay readable and cheap. On low battery everything falls back to flat on its own (see **Battery-aware**).

The app's typeface is Archivo, bundled with the app, with a fallback to the system font if a file is ever missing.

### Layouts

The layout follows the window, not the device.

- **Wide** (a window 640 dp or wider): a glass sidebar with your profile and the time at the top, then Search, Home, Explore, Settings and Library as rows (the selected one is a white pill), then Continue Watching, your pinned titles and your add-on catalogues in one scrolling list. It shows in full from 1000 dp, narrows from 780 dp, and shrinks to an icon-only strip below that. Home puts the day's featured titles in a tall poster panel on the left and the rows on the right, with a soft colour wash from the current poster behind the whole page.
- **Compact**: a tab bar with Home, Explore, Library and Settings, and Search as a round button beside it. This is the phone layout, and it's what a narrow desktop window falls back to.

Right-click a poster and choose **Pin to Sidebar** to keep a title there. Pins are kept per profile. Settings pages, the source picker and the episode and trailer rows all use the extra room on a wide window: the source picker opens as a large glass panel over the whole window, with the title's art and episode on the left and the list of sources on the right, and episodes can show in one row or two.

On Android, phones always use the compact layout. Tablets (a smallest width of 600 dp or more) can use the wide one.

### Battery-aware and fast

A lot of the app is built around staying light.

- **Glass falls back to flat on low battery.** On a laptop at 20% or less and not charging, glass surfaces draw flat until you plug in. On Android, a hot phone does the same
- Pages that aren't on screen stop animating. That covers pages behind another page, behind a panel, and the Home hero's auto-advance
- Images are downsampled to the size they're shown at, and cached
- Permanent facts like ids, genres and networks are cached on disk, so the network isn't asked again
- The Windows app starts from an AppCDS archive, written on the first run and read after that, which cuts class-loading pauses at launch and at the player's first open
- The glass shaders are compiled while the launch intro plays, so the first glass frame in the player doesn't stutter. The player's classes are also preloaded in the background after the intro, so the first time you open a video it doesn't stall
- On AC power, or a battery above 50%, P2P runs without its power saving
- The P2P engine only exists while a stream is open

### Jellyfin and Plex

Sign in to **Jellyfin** (password or Quick Connect) and **Plex** (through Plex's own login page, so your password never touches the app, and every server on the account is offered). Your libraries are treated like add-ons, so a title that's on your own server shows up as a source alongside everything else, and pins, filters and the player work with it unchanged.

### Stremio add-ons and peer-to-peer

Paste a manifest link and the add-on is in. Drag to reorder, switch off without removing, reload, open the add-on's setup page, or remove it. The order you set controls Home rows, search and sources. Add-on URLs are never shown in full, because debrid links carry API keys. A failed source lookup is retried once on a timeout, a network error or a server error.

Pin a source to the top for a show and Pear. remembers it and prefers the same source for the next episode.

**AIOMetadata** support is built in. These add-ons can serve dozens of catalogues, so none are shown until you pick them on a dedicated screen. They then get Home rows, and their genres and title logos enrich Pear.'s themed rows.

For torrent sources, Pear. has its own engine: a Rust core built on [librqbit](https://github.com/ikatson/rqbit), the same one the iOS app uses, shipped as `p2p_core.dll`. It's off by default, and when it's off torrent sources are listed but can't be played and nothing P2P runs. The engine exists only while a P2P stream is open, and it's released when you leave the stream.

> Torrent streams connect directly to other peers, so they can see your IP address. Use a VPN. Nothing runs until you play a P2P stream.
>
> **Wi-Fi only** works on Android. On a computer Pear. can't tell Wi-Fi from a hotspot or a metered link, so the switch doesn't limit P2P there.
>
> In a watch party a torrent is shared only as the same release, never as a link, and a guest can play it only when peer-to-peer is on for them.

### Keyboard, mouse and trackpad

- **Go to a page:** Ctrl+1 to Ctrl+4 open Home, Explore, Library and Settings, and Ctrl+F opens Search
- **Back:** Escape or Alt+← goes back from any page. In full screen, Escape leaves full screen first
- **Full screen:** F11 toggles it for the window, and F toggles it inside the player
- **Player keys and mouse:** see the table under **Native player**
- **Click-drag scrolling:** click and drag any row or page to scroll it, like a finger
- **Right-click:** posters and sources have context menus: mark watched, add to library, pin to sidebar, download, start or suggest a watch party

### Pear.pair (experimental)

Pear.pair keeps your devices in step. There is no email and no password: an account is a recovery key that you keep safe.

- **Make an account** from Settings -> Pear.pair. You get an account ID and a recovery key, and the key is shown only once
- **Add another device** with a pair code from a device that's already signed in, or with the account ID and recovery key
- **First sign-in on a device that already has data:** choose to merge (the newer record wins) or to replace this device's data with the account's
- **What syncs:** the profile list, watch history, libraries, playback position and watch time. Turn on **Sync settings** to also share add-ons, API keys, subtitle and audio choices, appearance, playback settings and each profile's content filters. That switch is off by default
- **Devices:** the list shows every device on the account, and you can remove one. Signing out keeps the data on this device
- **Free-plan limits:** if the service's daily quota runs out, sync pauses until 00:00 UTC and picks up again by itself

Choose where each profile's library lives in Settings -> Library: **On this device**, **Pear.pair** or **Simkl**. A Pear.pair library is the local library kept in step across your devices. Simkl can be imported into it one way, and nothing is ever sent to Simkl from it.

> With Sync settings on, add-on addresses and API keys are stored on the Pear.pair server and are not end-to-end encrypted. Pear.pair is experimental: keep a backup of anything you can't lose.

#### Currently watching

When another device on your account is playing something, Home shows a card for it at the front of Continue Watching, with the position moving along while it plays. Presence is sent only while a device is playing.

### Watch party

Watch party plays one title together. The host picks what plays, and each guest plays it on their own device with their own add-ons. The party shares a description of the title, never a stream link, so debrid links stay yours.

- **Start or join** from the **Start Watch Party** action in a poster's right-click menu, or from the party button in the player. The host shares a code, and guests enter it with a name. No account is needed
- **Finding the stream:** each guest's device picks the same add-on and release as the host's if it has it, then the same torrent (only with P2P on), then the guest's pinned source for the show, then the first playable stream from any add-on
- **Staying in sync:** the room keeps one clock. A guest within 0.4 seconds is left alone, a small gap is closed by nudging the speed, and a large gap jumps to the room's position. Seeks and speed changes from the host reach everyone
- **Host controls:** lock the party so nobody new can join, approve guests' play and pause requests automatically or one by one, see who is in the room, and remove a guest
- **Guests** can ask the host to play or pause and can suggest a title with **Suggest to Watch Party**
- **Connection:** a dropped connection is retried, and a party ends when the host ends it or leaves it idle for a long time

### Updates

On Windows, Pear. checks the GitHub releases a few seconds after launch and every six hours while it runs. A card appears when a release has a higher version number. It downloads `PearSetup.exe` in the background with a progress bar and checks its SHA-256 before it runs it. The installer closes the old version, replaces it and starts Pear. again. Nothing shows when you're up to date or offline.

### Profiles

Up to eight profiles, each with its own watch history, local library, content filters and statistics. Give a profile a colour and icon, or let it use your Simkl name and picture.

Content filters are per profile, so a kids' profile can hide what yours doesn't. There are fourteen categories to switch off: Anime, Cartoons & animation, Kids & family, Documentaries, Reality TV, Talk shows & news, Soap operas, Horror, Romance, Asian film & TV, Indian & South Asian, Other foreign-language, Music & musicals and TV movies. Hidden titles disappear from Home, Explore, recommendations, themed rows and "See all" pages. Continue Watching and your library are never filtered. Most titles are classified from data they already carry, and the rest cost one cached TMDB lookup, ever.

### Profile stats

Each profile page turns your history, library and real playback time into stats:

- Titles watching, saved and completed, and episodes seen
- Total watch time, split into shows and movies, with a daily average
- Your genre mix, weighted by time spent, so a long series counts more than a short film
- When you watch: morning, afternoon, evening or night
- How recent your watching is, and the median year of what you watch

### Downloads

Pear. can save videos to your computer so you can watch without a connection.

- **What you can download:** a movie or a single episode. Right-click a source in the sources panel and choose Download, or use the small download button on the source row
- **Control:** pause, resume, retry or delete each item. The speed readout updates live
- **Storage:** the Downloads page lists everything by show and episode and shows how much space it uses. It's reachable from your profile
- **Playback:** a finished download opens in the same player. If its file has gone missing, the list says so

Downloads need a plain HTTPS file link. Torrent (P2P) streams can't be downloaded, and neither can HLS playlists, since they aren't a single file.

### Integrations

TMDB is built in, so trending, Explore, recommendations, episode thumbnails and logos work from the first launch, and you can add your own key if you want to. Simkl sign-in is a PIN: tap Connect and enter the code at simkl.com/pin, with no app registration. MDBList adds ratings and your lists, and TheTVDB fills in missing episode art and logos. Simkl progress is sent as you watch, and progress made in another app is read back every few minutes.

| Service | What it does | Key |
|---|---|---|
| TMDB | Metadata, posters, trending, recommendations, trailers, logos, skip-intro matching | Built in, or your own |
| TheTVDB | Extra episode art and title logos | Optional |
| MDBList | IMDb, Rotten Tomatoes, Metacritic, Letterboxd and Trakt ratings, plus your lists on Home | Optional |
| Simkl | Sign-in, library, history, sync | PIN login |
| TheIntroDB | Skip intro, recap, credits | None |
| OpenSubtitles | Online subtitles | None |
| Jellyfin and Plex | Your own libraries | Your account |

### Discovery

Home shows themed collections like "Small-Town Secrets" and "K-Drama Fever". There are about 65 themes. Each day brings a fresh slate of ten: five on Home, three on Explore and spares in case a theme comes up empty. Nothing repeats until every theme has had a turn, consecutive days never overlap, and Home and Explore never share one.

The Home hero is a carousel of trending movies and shows that changes daily. Explore has a Movies/Shows switch, genre chips, a year picker and sorting by Popular, Top rated or Newest.

### Library: this device, Pear.pair or Simkl

Each profile chooses where its library lives. **On this device**, it keeps its own history and watch time and never contacts Simkl. With **Pear.pair**, that same library is kept in step across your devices, and Simkl can be imported into it one way. With **Simkl**, your Simkl lists are the library and playback is scrobbled. Sync merges the two and never deletes anything on either side.

## Android (not published yet)

The Android app lives in `androidApp/` and is the same interface as the desktop app. It isn't available to download, for one reason: it's in a non-optimised state, and a phone has far less headroom than a desktop. The same code that is smooth on a desktop GPU wastes frames and memory on a mid-range phone, so releasing it now would give you a worse app than the one this project is aiming for.

What's there today:

- **Player:** mpv with MediaCodec hardware decoding, **Picture in Picture** that opens when you leave the app mid-video and keeps the film's shape, and a player that opens full screen
- **Touch first:** a tap shows or hides the controls, with the compact tab bar on phones and the wide layout on tablets
- **Glass that backs off:** a Frosted or Liquid Glass choice for the player controls, and an option to lower effects automatically when frames get slow, stepping Liquid Glass down to Frosted and then Flat. A hot phone also drops to flat glass
- **Device tiers:** phones are sorted into Low, Mid and High by RAM, and the decoded-image cache and image size caps are smaller on the lower tiers
- **Wi-Fi only for P2P** is enforced, because Android can tell Wi-Fi from a metered link
- Android 8.0 (API 26) or newer, built against API 36

What has to happen before it ships, from [`docs/android/performance.md`](docs/android/performance.md):

1. A release build with R8 and a baseline profile. The release build isn't minified yet, and there's no baseline profile
2. A virtualised phone Home feed. Today every row is composed at once
3. Moving the shell's colour animations out of composition, so a page change doesn't recompose the whole tree
4. Keys on lazy rows, visible-only poster badges, a single-readback ambient colour, and a cap on how many pages stay composed

None of that has been measured on a device yet, so the order may change once it is.

## Parity with the iOS app

The two apps share a design, a data format and a cloud service. Most of the iOS feature list is here.

| | iOS | Windows and Android |
|---|---|---|
| Liquid Glass interface | Yes | Yes (Haze, with Frosted and Flat looks) |
| Stremio add-ons, AIOMetadata, pinned sources | Yes | Yes |
| Jellyfin and Plex | Yes | Yes |
| Peer-to-peer (librqbit) | Yes | Yes (Wi-Fi only on Android) |
| Skip intro, subtitles, favourite audio language | Yes | Yes |
| Simkl, MDBList, TheTVDB, TMDB | Yes | Yes |
| Pear.pair, currently watching, watch party | Yes | Yes, against the same cloud service |
| Profiles, content filters, stats | Yes | Yes |
| Themed rows and discovery | Yes | Yes |
| Settings backup | Yes | Yes, in the same property-list format, so an iOS backup restores here |
| Sidebar and poster-panel Home | iPad | Wide layout on desktop and tablets |
| Picture in Picture | Yes | Android only |
| In-app updates | IPA to your installer | Windows installer, downloaded and run for you |
| Player engine | AetherEngine (FFmpeg, VideoToolbox) | libmpv |
| Live TV and sports page | Yes | Not yet |
| Customisable navigation bar | Yes | Not yet (fixed to Home, Explore, Library, Settings and Search) |
| Downloads | Movies, episodes, whole seasons, background transfers | Movies and episodes, while the app is open |
| Player keys | Space, J K L, arrows, M, C, Shift+N | Space, arrows, M, F |
| Shortcuts | ⌘ | Ctrl and Alt |

The desktop app also has things iOS doesn't: remembered window size and position, a native dark title bar, global media keys, Fast 4K mode, an in-app diagnostics page and trace recorder.

## Everything else

**Home**
- Continue Watching reopens the show on the episode you were on, and UP NEXT cards offer the next episode once it has aired
- "Because you watched…" recommendations, trending movies and shows, and your MDBList lists
- Add-on catalogues in your order (a 12-row cap, with hidden catalogues skipped before it counts)
- "See all" pages for every row
- If a refresh fails, the page keeps what it was showing instead of blanking

**Search**
- Add-ons are asked first, then TMDB fills the gaps, and your media servers are searched too
- Optionally apply your content filters to search results

**Title pages**
- Ratings from IMDb, Rotten Tomatoes, Metacritic, Letterboxd, Trakt and TMDB
- Year, genres, cast and an expandable synopsis
- A season and episode browser, with the episode row in one or two rows, and First and Last buttons to jump to the ends. The page opens on the episode you're up to, or the last one you watched when nothing newer has aired
- Trailers & Extras, and a "More like this" row that respects your filters
- Sources stream into the panel as each add-on answers, with chips to narrow to one add-on
- Mark a title or a whole season as watched or unwatched

**Settings and backup**
- One Integrations screen for every service
- Export and import as a file (Apple `.plist` and `.pearbackup` files and Pear.'s own JSON are all read), or copy and paste through the clipboard. It covers keys, add-ons, appearance, playback, audio and subtitle settings, profiles, pinned sources and content settings, with watch history and libraries optional. The Simkl and Pear.pair logins are not included
- Secrets such as keys and tokens are stored encrypted for your user on your machine
- About shows the version and the licences

**Diagnostics**
- Pear. writes a log file, and the Settings -> Diagnostics card opens the logs folder or saves a diagnostics zip
- A crash briefing offers to show what happened after an unclean exit
- Record a trace before you press Play to capture playback problems: F8 marks a moment, and Ctrl+Shift+F9 toggles recording anywhere
- Developer tools in Settings have checks for backup, storage, metadata, add-ons, history and the player, plus a glass gallery and theme preview

**Little touches**
- The launch animation, where the P turns into a face, winks and settles into the "pear." wordmark, with a playful line under it that changes every launch
- Optional network icons on posters and logos in place of title text

## First launch

A short setup that you can skip: welcome, profile, look, player, content filters, Home rows and an add-on link, and a page of keyboard shortcuts. All of it can be changed later in Settings.

## Build it

You'll need JDK 21 and a recent Rust toolchain from [rustup](https://rustup.rs). The build compiles the P2P engine (`p2p-core`) and generates its Kotlin bindings, so Rust has to be on your `PATH` even if you never turn P2P on. CI builds with Gradle 9.5.1, and the project uses Kotlin 2.4.20 and Compose Multiplatform 1.12.1. The `:shared` module always configures its Android target, so an **Android SDK is needed even for a desktop-only build**.

```bash
# run the desktop app
gradle :desktopApp:run

# build the app image the installer wraps
gradle :shared:build :desktopApp:createDistributable

# smoke test: opens the window for three seconds, then quits
gradle :desktopApp:run --args="--smoke"
```

On Windows the build downloads libmpv from `libmpvUrl` in `gradle.properties`, checks that it's a 64-bit DLL and records its SHA-256. The app and the installer then accept only a file with that hash. Pass `-PlibmpvSkip=true` for an offline build: nothing is downloaded, and the app never fetches libmpv.

To run from source on another setup, the loader looks for libmpv in this order: `PEAR_LIBMPV` (the full path of the file), `PEAR_LIBMPV_DIR` (a folder that holds it), the installed app's folder, `%LOCALAPPDATA%\Pear\native`, `desktopApp/native/windows-x64/`, and then the system search path. See [`desktopApp/native/README.md`](desktopApp/native/README.md). When it fails, the player shows the folders it searched and the last error. The usual causes are a 32-bit DLL (the JVM is 64-bit, so the DLL has to be too) or a missing DLL next to `libmpv-2.dll`.

**The Windows installer** is built by CI with [Inno Setup](https://jrsoftware.org/isinfo.php) from the app image (`desktopApp/installer/pear.iss`). Run the **Desktop CI** workflow from the Actions tab for a build, or push a `desktop-v*` tag to publish a release.

**Android** (not published, but it builds): `gradle :androidApp:assembleDebug`. You need the Android SDK and NDK and [cargo-ndk](https://github.com/bbqsrc/cargo-ndk), which builds the P2P engine for three ABIs. Pass `-PskipP2pAndroid` to skip it. The **Android CI** workflow builds a debug APK from the Actions tab, and a release APK on an `android-v*` tag.

| | |
|---|---|
| Display name | Pear. |
| Version | 0.0.5-Alpha (`pearVersion` in `gradle.properties`) |
| Package | `com.mediahub.pear` |
| Desktop | Windows 10 and 11, 64-bit |
| Android | 8.0 (API 26) or newer, target API 36 |
| Tests | Run with `gradle :shared:build` (shared and desktop tests, and they run in CI) |

### Releasing an update

The in-app update card reads the releases of the repo set as `updateRepo` in `gradle.properties` (currently `azizfedhil/media-beta`). To ship one:

1. Push a tag named `desktop-v` followed by the version, such as `desktop-v0.0.6-Alpha`. CI builds that version, so there's no need to edit anything for it
2. CI publishes a GitHub release, marked as Latest, with `PearSetup.exe` and a `latest.json` manifest that carries the file's SHA-256
3. The app reads `latest.json`, and offers the update to anyone on a lower version

A release is newer than the pre-release of the same numbers (`0.0.6` is newer than `0.0.6-Alpha`). The installer itself carries only the numeric part, `MAJOR.MINOR.PATCH`, because Windows' version resource only takes numbers. The "-Alpha" part stays in the app.

## Code layout

```
shared/                  Kotlin Multiplatform module: the whole interface and logic
  src/commonMain/          Screens, stores, API clients, the player UI, glass, themes
    glass/                 Haze glass, glass modes, frame watch, power status
    shell/                 Adaptive shell, sidebar, tab bar, player screen, window rules
    player/                Engine interface, player UI, skip rules, subtitle style
    home/ explore/ detail/ Home, Explore and title pages
    addons/ servers/       Stremio add-ons, Jellyfin and Plex
    pair/ party/ cloud/    Pear.pair, watch party, the cloud client
    p2p/                   Kotlin side of the torrent engine
    meta/ simkl/           TMDB, TheTVDB, MDBList, TheIntroDB, Simkl
    data/ history/         Stores, profiles, content rules, backup, watch history
    settings/ onboarding/  Settings pages and first-launch setup
    perf/                  PerfPolicy: where platforms answer for themselves
  src/desktopMain/         libmpv engine, Windows media keys, keep-awake, updater, title bar
  src/androidMain/         mpv for Android, PiP, Android storage and network
  src/jvmCommonMain/       What desktop and Android share on the JVM: logs, downloads, caches
desktopApp/              Desktop entry point, Windows installer (Inno Setup), packaging
androidApp/              Android entry point: application class, the one activity, window control
p2p-core/                Rust crate (librqbit + UniFFI)
cloud/                   The Cloudflare Worker behind Pear.pair and watch party
docs/                    Screenshots and the Android performance notes
tools/                   Icon generation, update manifest, signing and RPM scripts
.github/workflows/       Desktop CI, Android CI, cloud deploy
```

Desktop and Android run the same composables, and `androidApp/` is a thin shell. Where the two need to differ, the shared code asks a question and each platform answers for itself. `PerfPolicy` is the seam for tuning, `PlatformCaps` says what each platform can do, and the desktop answers are the reference, so tuning Android can't change the desktop. Jellyfin and Plex plug in as synthetic add-ons, so pins, filters, the player and Home need no special cases for them. A new content category is a case in `ContentCategory` plus its TMDB genre ids, and a new themed row is an entry in `ThemeCatalog.all`.

### The cloud service

Pear.pair and watch party both talk to one small service, and its source is in [`cloud/`](cloud/): a Cloudflare Worker with a D1 database for accounts and sync records, and one Durable Object per watch party room. The API contract the apps follow is in [`cloud/CLOUD_API.md`](cloud/CLOUD_API.md). The iOS app uses the same service. It runs on the Workers Free plan, which is why Pear.pair has daily limits.

## Not done yet

- **Android isn't published.** It needs the performance work above first
- Only Windows is a supported desktop release. Linux packaging exists in the build scripts but isn't released
- No Live TV and sports page, and no customisable navigation bar. Both are in the iOS app
- Downloads are per movie or episode, with no whole-season queue, and they run while the app is open
- Wi-Fi only for P2P can't be enforced on a computer
- Progress isn't reported back to Jellyfin or Plex
- No transcoding, and no external subtitle tracks from Jellyfin or Plex
- Downloads need a plain HTTPS file link. Torrents and HLS playlists can't be downloaded
- Jellyfin and Plex titles are matched by IMDb id, so a title without one won't be found
- The Windows media overlay (the title and play state in Windows' own media controls) isn't there yet. Only the media keys work
- Pear.pair is experimental. Sync can be incomplete or change between versions, and it depends on a hosted service with daily free-plan limits
- Watch party and Pear.pair need a connection to that service, and a party's guests need a playable source for the title in their own add-ons

## Credits and licences

- [mpv](https://mpv.io) and libmpv, the player engine. Pear. doesn't bundle it: the Windows installer fetches a pinned build. mpv is LGPL-2.1-or-later or GPL-2.0-or-later depending on how the build you use was made
- [librqbit](https://github.com/ikatson/rqbit), the BitTorrent engine behind optional P2P. Apache-2.0. It's bridged with UniFFI (MPL-2.0) and uses Tokio and Hyper (MIT)
- [Compose Multiplatform](https://github.com/JetBrains/compose-multiplatform) (Apache-2.0), [Kotlin](https://kotlinlang.org) (Apache-2.0), [Ktor](https://ktor.io) (Apache-2.0) and kotlinx.serialization and coroutines (Apache-2.0)
- [Haze](https://github.com/chrisbanes/haze), the glass and blur effects. Apache-2.0
- [JNA](https://github.com/java-native-access/jna), for the native calls to libmpv and Windows. Apache-2.0 or LGPL-2.1
- [dd-plist](https://github.com/3breadt/dd-plist), to read Apple backup files. MIT
- The `dev.jdtech.mpv:libmpv` package, the Android build of libmpv
- [Archivo](https://github.com/Omnibus-Type/Archivo), the bundled typeface, under the SIL Open Font License 1.1

The services above are used through their public APIs under their own terms and aren't open source. This product uses the TMDB API but is not endorsed or certified by TMDB. Metadata is provided by TheTVDB. Pear. isn't affiliated with TheTVDB, MDBList or Simkl, and Simkl hasn't endorsed it. Service names and logos belong to their owners.
