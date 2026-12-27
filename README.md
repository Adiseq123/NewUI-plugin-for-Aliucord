# NewUI – the new Discord look for Aliucord

![NewUI – before and after](preview.png)

A plugin for [Aliucord](https://github.com/Aliucord/Aliucord) that restyles the old Discord client (126.21) to look like the new mobile interface: an AMOLED black theme, a new messages header, active-friends tiles, and a floating user card instead of the tab bar.

> ⚠️ **Unofficial project.** It is not affiliated with Discord or the Aliucord team. Modifying the Discord client violates Discord's Terms of Service – use it at your own risk.

---

## What it does

| Feature | Description |
|---|---|
| **AMOLED across the whole UI** | Dark greys and navy blues (backgrounds, chats, servers, settings, submenus) are turned into black. Works at the app's resource level. |
| **DM header** | "Messages" + a search button, an "Add friends" pill and a blue "+". The buttons trigger Discord's native actions. |
| **Active-friends tiles** | A horizontally scrolling row under the header: avatar, name, status (online / idle / do not disturb) and activity (e.g. "Playing …"). Tapping a tile opens the conversation with that person. |
| **User card at the bottom** | A floating card with your avatar, status indicator, name, server tag and a bell, replacing the tab bar. |
| **Profile effects** | Your animated profile effect and profile theme colors on the bottom card. No other plugin is required. |
| **Settings page** | Toggle profile effects, toggle the AMOLED theme and adjust corner roundness. |
| **DM panel** | A black panel with a border only on the top and left, and only the top-left corner rounded. |
| **Server icons** | Rounded squares instead of circles (*experimental – see "Known limitations"*). |

### Controls

- **Tap the card or the avatar** → the "You" tab (settings, profile).
- **Tap the bell** → mentions.
- **Long-press "Add friends"** → friends list.
- **Tap the same tab again** → back to the home screen.
- **Tap an activity tile** → the conversation with that person.

The native tab bar stays in the app but is invisible – it is what actually switches screens, so all tabs keep working.

## Settings

Open *Settings → Plugins → NewUI → Settings*.

| Option | What it does |
|---|---|
| **Profile effects** | Shows or hides the profile effect and theme colors on the bottom card. |
| **AMOLED theme** | Pure black across the whole app. When off, dark grey is used. |
| **Corner roundness** | 0–100% for the card, DM panel, buttons, tiles and server icons. |

Aliucord asks for a restart after each change.

---

## Requirements

- **Aliucord on Discord 126.21** (version `126021`). View and class names are matched to this version. On other versions some features may not work.
- An Android device with Aliucord installed and plugin support enabled.

---

## Installation (prebuilt file)

1. Download [`NewUI.zip`](https://raw.githubusercontent.com/Adiseq123/NewUI-plugin-for-Aliucord/builds/NewUI.zip) from the `builds` branch.
2. Copy it to `/sdcard/Aliucord/plugins/`.
3. **Fully close** Aliucord and open it again.
4. Enable the plugin in *Settings → Plugins*.

---

## Building

This repository is a plugins monorepo based on [Aliucord/plugins-template](https://github.com/Aliucord/plugins-template). The source is in `plugins/NewUI/src/main/kotlin/com/aliucord/plugins/NewUI.kt`.

You need JDK 21 and the Android SDK.

```bash
git clone https://github.com/Adiseq123/NewUI-plugin-for-Aliucord
cd NewUI-plugin-for-Aliucord
./gradlew :plugins:NewUI:make          # Windows: .\gradlew.bat
```

Output: `plugins/NewUI/build/outputs/NewUI.zip`.

Every push to `main` is also built by GitHub Actions and published to the `builds` branch.

---

## Build-time flags

The AMOLED theme and profile effects are changed on the settings page. A few other switches are flags at the top of the `NewUI` class:

```kotlin
private val DEBUG = false         // true = error toasts + copy the log to the clipboard
private val USER_CARD = true      // bottom user card instead of the tab bar
private val ACTIVE_BOXES = true   // active-friends tiles
```

If something doesn't work or gets in your way, switch the relevant flag off and rebuild. In `NewUI.kt` the `DEBUG` flag is off.

---

## How it works (for the curious)

- **AMOLED:** hooks on the functions that return colors (`TypedArray`, `Resources`, `ColorCompat`, `TypedValue` values). Dark, low-saturation background colors are replaced with black.
- **Profile effects:** the plugin requests your profile and the effect data from Discord's API using the app's own request helper, downloads the APNG layers and plays them with its own small APNG renderer. Downloaded files are cached in the app's cache folder.
- **Header:** a custom view added to `app_bar_layout`. The native header stays in the view tree (invisible), and the new buttons call `performClick()` on its views.
- **Active-friends tiles:** data comes from the rows of the DM list (name, avatar, status-dot color, the "Playing …" caption). In this Discord version the friends' presence stores are empty, so presence can't be read directly. The plugin remembers people it has seen for up to 10 minutes.
- **User card:** added as an overlay on the screen. The name and avatar are read from the account data, and the tabs are switched by pressing the hidden bar's buttons (`tabs_host_bottom_nav_*_item`).
- **Obfuscated names:** Discord's libraries (Fresco, Material) have obfuscated method names, so in a few places elements are found by structure (return types, parameters) rather than by name.

---

## Known limitations

- **Active-friends tiles** show only friends who are online and have a conversation in the DM list. There is no game icon. If two people share an identical display name, tapping a tile may open the wrong conversation.
- **Server icons** may stay round – Discord can overwrite the rounding after loading data.
- **The bottom card** does not show a custom text status. It is small, so only the top strip of a profile effect is visible. Profile frames are not supported.
- **Profile effects** are shown only on the bottom card, not on profile screens.
- **The new Discord client** has elements that cannot be recreated with a plugin alone (e.g. the "Wave" button).
- It only works on the version it was built for. It has not been tested on others.

---

## Troubleshooting

| Symptom | What to do |
|---|---|
| The look didn't change | Fully close Aliucord (not just toggle the plugin) and start it again. Make sure the installed `NewUI.zip` is the fresh one. |
| `BUILD FAILED` | Paste the lines starting with `e:` – they point to the file and line of the error. |
| The bottom card is empty | Wait a few seconds after opening the DM screen. If it stays empty, set `DEBUG = true` in `NewUI.kt`, rebuild and reproduce it – the error is then copied to the clipboard; paste it into an issue. |
| The bottom card doesn't react to taps | Check the Discord version (it must be 126.21). With `DEBUG = true` the error with the `zakladki` key is copied to the clipboard. |
| The app feels slower | Turn off *AMOLED theme* and *Profile effects* on the settings page. |
| No profile effect on the card | Check that your account has an effect and that *Profile effects* is on. The first load takes a few seconds. |

### Reporting bugs

Set `DEBUG = true` in `NewUI.kt` and rebuild (it is off by default). From then on, every new error is appended to the log and **copied to the clipboard** (with a short message in a toast). Paste the clipboard contents into your issue together with a screenshot. (Some error keys are in Polish, e.g. `zakladki` = tabs, `ikony-serwerow` = server icons.)

---

## Privacy and security

- The plugin's code **does not read your token**. Requests to Discord's API are made through Aliucord's request helper, which authorizes them like the app does.
- Network traffic: your own profile and profile-effect data from Discord's API, and images from Discord's CDN (`cdn.discordapp.com`, `media.discordapp.net`): your avatar, server tag badge and effect files. Nothing is sent to third parties.
- Your name, avatar, tag and effect are read live from the account of whoever uses the plugin. There is no hardcoded personal data or identifiers in the code.
- The plugin stores your settings and caches downloaded effect files. With the default `DEBUG = false` it writes nothing to the clipboard. With `DEBUG = true` it copies an error log to the clipboard (class names and fragments of stack traces).
- **Keep in mind:** every Aliucord plugin has full access to the app, including your token. Only install plugins whose code you can review – ideally build this one from source.

---

## For contributors

- Don't call Kotlin standard-library functions that have default arguments without passing them explicitly (e.g. `Regex.find(s, 0)` instead of `find(s)`). Discord's bundled library shadows the standard one and drops the default values, which ends in a compile error.
- When reading data from Discord objects, look things up by type and structure, not by name – names are obfuscated.
- Every step that can fail should be wrapped in `try/catch` and report through `reportOnce(...)`, so a broken piece doesn't take the whole app down.
- To find the real view ids, you can temporarily call `describeView(view, 0, sb)` on a view and pass the result to `recordInfo("tag", sb.toString())` – with `DEBUG = true` it is copied to the clipboard – and inspect the ids it prints.

---

## License

GPL 3.0

## Credits

- [Aliucord](https://github.com/Aliucord/Aliucord) and [plugins-template](https://github.com/Aliucord/plugins-template) – the foundation and tooling.
- K4r0linqa (mental support XD)
- Sylvyrv (beta tester)
