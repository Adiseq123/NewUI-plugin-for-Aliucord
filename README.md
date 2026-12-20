# NewUI – the new Discord look for Aliucord

🇵🇱 [Wersja polska](README.pl.md)

![NewUI – before and after](screenshots/preview.png)

A plugin for [Aliucord](https://github.com/Aliucord/Aliucord) that restyles the old Discord client (126.21) to look like the new mobile interface: an AMOLED black theme, a new messages header, active-friends tiles, and a floating user card instead of the tab bar.

> ⚠️ **Unofficial project.** It is not affiliated with Discord or the Aliucord team. Modifying the Discord client violates Discord's Terms of Service – use it at your own risk.

---

## What it does

| Feature | Description |
|---|---|
| **AMOLED across the whole UI** | Dark greys and navy blues (backgrounds, chats, servers, settings, submenus) are turned into black. Works at the app's resource level. |
| **DM header** | "Messages" + a search button, an "Add friends" pill and a blue "+". The buttons trigger Discord's native actions. |
| **Active-friends tiles** | A horizontally scrolling row under the header: avatar, name, status (online / idle / do not disturb) and activity (e.g. "Playing …"). Tapping a tile opens the conversation with that person. |
| **User card at the bottom** | A floating card with your avatar, name and a bell, replacing the tab bar. |
| **DM panel** | A black panel with a border only on the top and left, and only the top-left corner rounded. |
| **Server icons** | Rounded squares instead of circles (*experimental – see "Known limitations"*). |

### Controls

- **Tap the card or the avatar** → the "You" tab (settings, profile).
- **Tap the bell** → mentions.
- **Long-press "Add friends"** → friends list.
- **Tap the same tab again** → back to the home screen.
- **Tap an activity tile** → the conversation with that person.

The native tab bar stays in the app but is invisible – it is what actually switches screens, so all tabs keep working.

---

## Requirements

- **Aliucord on Discord 126.21** (version `126021`). View and class names are matched to this version. On other versions some features may not work.
- An Android device with Aliucord installed and plugin support enabled.

---

## Installation (prebuilt file)

1. Download `NewUI.zip` (from the *Releases* tab, or build it yourself – see below).
2. Copy it to `/sdcard/Aliucord/plugins/`.
3. **Fully close** Aliucord and open it again.
4. Enable the plugin in *Settings → Plugins*.

---

## Building

The plugin is based on [Aliucord/plugins-template](https://github.com/Aliucord/plugins-template).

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
4. Fill in `plugins/NewUI/build.gradle.kts`: `description`, `version` and the author (by default it says `yournamehere` – change it).
5. Build:
   ```bash
   ./gradlew :plugins:NewUI:make
   ```
   Output: `plugins/NewUI/builds/outputs/NewUI.zip`.

You need **JDK 21** and the Android SDK (`platforms;android-36`, `build-tools;35.0.0`).

> Copy `NewUI.zip` only after the build ends with `BUILD SUCCESSFUL`. If the build fails, the old file stays in the output folder and it is easy to install an outdated version by mistake.

### Which file to use

- **`NewUI.kt`** – development version: toasts with errors and the error log copied to the clipboard.
- **`NewUI_release.kt`** – version for sharing: no toasts, no clipboard, no file writing. Save it as `NewUI.kt` in the plugin folder.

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
4. Project configuration (in the `plugins-template` directory):
   ```bash
   echo "sdk.dir=$HOME/android-sdk" > local.properties
   echo "android.aapt2FromMavenOverride=$PREFIX/bin/aapt2" >> gradle.properties
   echo "org.gradle.jvmargs=-Xmx2g" >> gradle.properties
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
   cp plugins/NewUI/builds/outputs/NewUI.zip /sdcard/Aliucord/plugins/
   ```

The first build takes several minutes (it downloads dependencies); later builds are faster.

### Building with GitHub Actions

The template ships with a ready-made workflow. After you push the plugin to a repository, Actions builds `NewUI.zip` and publishes it to the `builds` branch. This is the easiest route if you don't want to set up a local environment.

---

## Configuration

At the top of the `NewUI` class there are flags:

```kotlin
private val DEBUG = true          // error toasts + copy the log to the clipboard
private val AMOLED = true         // black theme across the whole UI
private val USER_CARD = true      // bottom user card instead of the tab bar
private val ACTIVE_BOXES = true   // active-friends tiles
```

If something doesn't work or gets in your way, switch the relevant flag off and rebuild. In `NewUI_release.kt` the `DEBUG` flag is off.

---

## How it works (for the curious)

- **AMOLED:** hooks on the functions that return colors (`TypedArray`, `Resources`, `ColorCompat`, `TypedValue` values). Dark, low-saturation background colors are replaced with black.
- **Header:** a custom view added to `app_bar_layout`. The native header stays in the view tree (invisible), and the new buttons call `performClick()` on its views.
- **Active-friends tiles:** data comes from the rows of the DM list (name, avatar, status-dot color, the "Playing …" caption). In this Discord version the friends' presence stores are empty, so presence can't be read directly. The plugin remembers people it has seen for up to 10 minutes.
- **User card:** added as an overlay on the screen. The name and avatar are read from the account data, and the tabs are switched by pressing the hidden bar's buttons (`tabs_host_bottom_nav_*_item`).
- **Obfuscated names:** Discord's libraries (Fresco, Material) have obfuscated method names, so in a few places elements are found by structure (return types, parameters) rather than by name.

---

## Known limitations

- **Active-friends tiles** show only friends who are online and have a conversation in the DM list. There is no game icon. If two people share an identical display name, tapping a tile may open the wrong conversation.
- **Server icons** may stay round – Discord can overwrite the rounding after loading data.
- **The bottom card** does not show a text status or a server tag badge.
- **The new Discord client** has elements that cannot be recreated with a plugin alone (e.g. the "Wave" button).
- It only works on the version it was built for. It has not been tested on others.

---

## Troubleshooting

| Symptom | What to do |
|---|---|
| The look didn't change | Fully close Aliucord (not just toggle the plugin) and start it again. Make sure the installed `NewUI.zip` is the fresh one. |
| `BUILD FAILED` | Paste the lines starting with `e:` – they point to the file and line of the error. |
| The bottom card is empty | Wait a few seconds after opening the DM screen. With `DEBUG = true` the error is copied to the clipboard – paste it into an issue. |
| The bottom card doesn't react to taps | Check the Discord version (it must be 126.21). In debug mode the error with the `zakladki` key is copied to the clipboard. |
| The app feels slower | Set `AMOLED = false` – this is the most invasive feature. |

### Reporting bugs

With `DEBUG = true`, every new error is appended to the log and **copied to the clipboard** (with a short message in a toast). Paste the clipboard contents into your issue together with a screenshot. (Some error keys are in Polish, e.g. `zakladki` = tabs, `ikony-serwerow` = server icons.)

---

## Privacy and security

- The plugin **does not read your token** and does not send any data anywhere.
- The only network address in the code is `cdn.discordapp.com` – the avatar of your own account is loaded from there (the same host the app itself uses).
- Your name and avatar are read live from the account of whoever uses the plugin. There is no hardcoded personal data or identifiers in the code.
- The release version writes nothing to the clipboard or to files. The debug version copies an error log to the clipboard (class names and fragments of stack traces).
- **Keep in mind:** every Aliucord plugin has full access to the app, including your token. Only install plugins whose code you can review – ideally build this one from source.

---

## For contributors

- Don't call Kotlin standard-library functions that have default arguments without passing them explicitly (e.g. `Regex.find(s, 0)` instead of `find(s)`). Discord's bundled library shadows the standard one and drops the default values, which ends in a compile error.
- When reading data from Discord objects, look things up by type and structure, not by name – names are obfuscated.
- Every step that can fail should be wrapped in `try/catch` and report through `reportOnce(...)`, so a broken piece doesn't take the whole app down.
- To find the real view ids, you can temporarily dump the view tree (the `describeView` function in the debug code) and inspect the ids it prints.

---

## License

Add a `LICENSE` file of your choice (e.g. MIT or GPLv3). Without one, copyright applies by default and nobody else has the right to use the code.

## Credits

- [Aliucord](https://github.com/Aliucord/Aliucord) and [plugins-template](https://github.com/Aliucord/plugins-template) – the foundation and tooling.
