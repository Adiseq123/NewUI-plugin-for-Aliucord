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

1. Download `NewUI.zip` (from the *Releases* tab, or build it yourself – see below). The latest automatic build is also available straight from the `builds` branch: `https://raw.githubusercontent.com/Adiseq123/NewUI-plugin-for-Aliucord/builds/NewUI.zip`
2. Copy it to `/sdcard/Aliucord/plugins/`.
3. **Fully close** Aliucord and open it again.
4. Enable the plugin in *Settings → Plugins*.

---

## Building

The plugin is based on [Aliucord/plugins-template](https://github.com/Aliucord/plugins-template).

> This repository **is** the full plugins-template project with NewUI already in `plugins/NewUI/` (the source is `plugins/NewUI/src/main/kotlin/com/aliucord/plugins/NewUI.kt`). To build it, just clone this repository and run the build command from step 5 below. The steps below also describe how to add the plugin to a fresh copy of the template.

### Common steps

1. Clone the template:
   ```bash
   git clone https://github.com/Aliucord/plugins-template
   cd plugins-template
   ```
2. Create the plugin folder from the example (the example folder name may differ – check with `ls plugins`):
   ```bash
   cp -r plugins/MyFirstKotlinPlugin plugins/NewUI
   rm -rf plugins/NewUI/src/main/kotlin plugins/NewUI/src/main/java
   mkdir -p plugins/NewUI/src/main/kotlin/com/aliucord/plugins
   ```
3. Add the code:
   ```bash
   cp NewUI.kt plugins/NewUI/src/main/kotlin/com/aliucord/plugins/NewUI.kt
   ```
4. Fill in `description` and `version` in `plugins/NewUI/build.gradle.kts`, and the `// TODO` placeholders in `plugins/build.gradle.kts` (package name, author, repository URL) – by default they say `yournamehere`.
5. Build:
   ```bash
   ./gradlew :plugins:NewUI:make
   ```
   Output: `plugins/NewUI/build/outputs/NewUI.zip`.

You need **JDK 21** and the Android SDK (`platforms;android-36`, `build-tools;35.0.0`).

> Copy `NewUI.zip` only after the build ends with `BUILD SUCCESSFUL`. If the build fails, the old file stays in the output folder and it is easy to install an outdated version by mistake.

### Building on a computer (Windows / macOS / Linux)

This is the route the template officially supports. It asks for a computer with at least 8 GB of RAM (16 GB is recommended on Windows).

1. Install **Git**, **JDK 21 or newer** (e.g. [Temurin](https://adoptium.net/temurin)) and, if you want an IDE, **Android Studio** (the template recommends it over VS Code).
2. Clone the template and add the plugin – the same as in "Common steps" above. On Windows (PowerShell) the equivalent of steps 2–3 is:
   ```powershell
   Copy-Item -Recurse plugins\MyFirstKotlinPlugin plugins\NewUI
   Remove-Item -Recurse -Force plugins\NewUI\src\main\kotlin, plugins\NewUI\src\main\java -ErrorAction SilentlyContinue
   New-Item -ItemType Directory -Force plugins\NewUI\src\main\kotlin\com\aliucord\plugins
   Copy-Item NewUI.kt plugins\NewUI\src\main\kotlin\com\aliucord\plugins\NewUI.kt
   ```
3. Fill in the placeholders marked `// TODO` in `plugins/build.gradle.kts` (package name, your name and user ID, repository URL) in addition to `description` and `version` in `plugins/NewUI/build.gradle.kts`.
4. Make sure Gradle can find the Android SDK:
   - **With Android Studio:** open the cloned project and let it sync. It sets the SDK location and offers to install missing components.
   - **Without Android Studio:** install the Android command-line tools, run `sdkmanager --licenses`, and put `sdk.dir=/path/to/android-sdk` in `local.properties` (or set the `ANDROID_HOME` environment variable). Once the licenses are accepted, Gradle downloads `platforms;android-36` and `build-tools;35.0.0` on its own.
5. Build:
   ```bash
   # Linux / macOS
   ./gradlew :plugins:NewUI:make

   # Windows (PowerShell or cmd)
   .\gradlew.bat :plugins:NewUI:make
   ```
   Output: `plugins/NewUI/build/outputs/NewUI.zip`. (Android Studio hides the `build` folder in the project tree by default.)
6. Get it onto the phone, either by copying the file to `Aliucord/plugins/` over USB or with `adb`:
   ```bash
   adb push plugins/NewUI/build/outputs/NewUI.zip /sdcard/Aliucord/plugins/
   ```

#### Deploying straight to a connected device

The template can install the plugin for you:

1. Connect your phone with USB debugging enabled (or start an x86_64 Android emulator) and authorize the computer when the prompt appears.
2. Run:
   ```bash
   ./gradlew :plugins:NewUI:deployWithAdb
   ```
   In Android Studio you can instead enable *Settings → Experimental → "Configure all Gradle tasks during Gradle sync"*, sync the project, and start `deployWithAdb` for the plugin from the Gradle tool window.

> The template recommends testing on a **separate Discord account**, not your main one.

### Building in Termux (on the phone)

The template officially does not support building on a phone, but it works with a few workarounds.

1. Install Termux from **F-Droid**.
2. Packages:
   ```bash
   pkg update -y && pkg upgrade -y
   pkg install -y git openjdk-21 wget unzip aapt2
   termux-setup-storage
   export JAVA_HOME=$PREFIX/lib/jvm/java-21-openjdk
   ```
   You have to set `JAVA_HOME` again after every Termux restart.
3. Android SDK:
   ```bash
   mkdir -p ~/android-sdk/cmdline-tools && cd ~/android-sdk/cmdline-tools
   wget https://dl.google.com/android/repository/commandlinetools-linux-11076708_latest.zip
   unzip -q commandlinetools-linux-*.zip && mv cmdline-tools latest
   yes | ~/android-sdk/cmdline-tools/latest/bin/sdkmanager --licenses
   ~/android-sdk/cmdline-tools/latest/bin/sdkmanager "platforms;android-36" "build-tools;35.0.0"
   ```
4. Project configuration (in the project directory). `local.properties` is git-ignored, and the Termux-specific Gradle setting goes to your user-level `~/.gradle/gradle.properties`, so it never ends up in the repository:
   ```bash
   echo "sdk.dir=$HOME/android-sdk" > local.properties
   mkdir -p ~/.gradle
   echo "android.aapt2FromMavenOverride=$PREFIX/bin/aapt2" >> ~/.gradle/gradle.properties
   ```
5. The SDK tools are built for x86, while the phone is ARM. Zip alignment does not matter for a plugin, so `zipalign` can be replaced with a script that just copies the file:
   ```bash
   cd ~/android-sdk/build-tools/35.0.0
   mv zipalign zipalign.x86
   cat > zipalign << 'EOF2'
   #!/data/data/com.termux/files/usr/bin/bash
   in="${@: -2:1}"
   out="${@: -1}"
   cp "$in" "$out"
   EOF2
   chmod +x zipalign
   ```
6. Build with short output (compile errors and status only):
   ```bash
   cd ~/plugins-template
   ./gradlew :plugins:NewUI:make 2>&1 | grep -E "^e:|BUILD|FAIL"
   ```
7. After `BUILD SUCCESSFUL`:
   ```bash
   mkdir -p /sdcard/Aliucord/plugins
   cp plugins/NewUI/build/outputs/NewUI.zip /sdcard/Aliucord/plugins/
   ```

The first build takes several minutes (it downloads dependencies); later builds are faster.

### Building with GitHub Actions

The template ships with a ready-made workflow. After you push the plugin to a repository, Actions builds `NewUI.zip` and publishes it to the `builds` branch. This is the easiest route if you don't want to set up a local environment.

#### Setting it up

The workflows live in the template (`.github/workflows/`), so your repository has to be a plugins monorepo created from it – a repository that only contains `NewUI.kt` will not build anything. This repository is already set up this way, so every push to `main` publishes a fresh `NewUI.zip` to the `builds` branch.

1. Open [Aliucord/plugins-template](https://github.com/Aliucord/plugins-template) → **Use this template** → *Create a new repository*, and tick **Include all branches**. This brings along the `builds` branch that the deploy workflow needs. (If you forgot, create an empty `builds` branch yourself: `git checkout --orphan builds`, `git rm -rf .`, `git commit --allow-empty -m "init builds"`, `git push -u origin builds`.)
2. Clone the new repository and add the plugin as in "Common steps" (so it ends up in `plugins/NewUI/`). Delete the example plugins (`plugins/MyFirstKotlinPlugin`, `plugins/MyFirstJavaPlugin`) if you don't want them built.
3. Fill in the `// TODO` placeholders in `plugins/build.gradle.kts`. To have the zip published to the `builds` branch, set `deploy.set(true)` in `plugins/NewUI/build.gradle.kts`.
4. *Optional, faster builds:* generate a key with `openssl rand -base64 16` and add it as a repository secret named `GRADLE_CACHE_ENCRYPTION_KEY` (*Settings → Secrets and variables → Actions*).
5. Commit and push to `main`.

#### What runs when

| Workflow | Runs on | Result |
|---|---|---|
| **Build** | a push to any branch except `main`, pull requests, or a manual run | Builds all plugins and attaches them to the run as the `plugins` artifact. |
| **Deploy** | a push to `main`, or a manual run | Builds all plugins and pushes the zips plus `updater.json` to the `builds` branch. |
| **Validate Gradle Wrapper** | changes to the Gradle wrapper files | Security check of the wrapper. |

You can start any of them by hand: *Actions* tab → pick the workflow → **Run workflow**.

#### Getting the built file

- From a run: *Actions* tab → open the run → **Artifacts** → `plugins`. GitHub wraps it in one more zip, so unzip it to get `NewUI.zip`.
- After a Deploy run, straight from the `builds` branch:
  `https://raw.githubusercontent.com/<your-user>/<your-repo>/builds/NewUI.zip`

Then install it as described in "Installation (prebuilt file)".

#### Notes

- The Deploy workflow checks out the `builds` branch, so it fails if that branch doesn't exist.
- Both build workflows have a 10-minute timeout.
- Getting listed in Aliucord's global plugin repository is a separate review process (described in the template's README). You don't need it to build or use the plugin.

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
