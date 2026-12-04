# Launch Picotron cartridges from an Android frontend

Available in beta 5. Choose a local `.p64` or `.p64.png` file in a frontend. PicotronNest accepts an explicit `android.intent.action.VIEW` with the selected file's readable `content://` URI as data and `FLAG_GRANT_READ_URI_PERMISSION`. Extension matching in the app is case-insensitive. The product component is `art.picotronnest/art.picotronnest.executionlab.FrontendActivity`. For a desktop execution-lab APK use `art.picotronnest.executionlab/art.picotronnest.executionlab.FrontendActivity`. Both build types require their own runtime setup.

### Configure your frontend

| Frontend | Setup |
| --- | --- |
| Pegasus | Place [metadata.pegasus.txt](metadata.pegasus.txt) next to the cartridges. Add that folder in Settings → Set game directories. The filename expression also recognizes compound extensions. [Pegasus metadata](https://pegasus-frontend.org/docs/user-guide/meta-files/) |
| Daijishō | Use Settings → Library → Import platform with [Picotron.json](Picotron.json). Open Picotron → Paths, grant the cartridge directory, sync and choose the PicotronNest player. |
| ES-DE | In the data directory chosen during ES-DE setup, back up `custom_systems`. Merge the emulator element from [es_find_rules.xml](es_find_rules.xml) and the system element from [es_systems.xml](es_systems.xml) into the corresponding lists. If you already have a Picotron system, merge the command and extensions into it. Keep games in `ROMs/picotron`, restart ES-DE and select PicotronNest. ES-DE scans the final extension, so keep unrelated PNGs outside this system folder. [ES-DE Android systems](https://gitlab.com/es-de/emulationstation-de/-/blob/master/resources/systems/android/es_systems.xml) |
| Cocoon Shell beta 3.12 | Import the [Picotron platform file](Picotron.json) through Custom players. See the steps below. |
| Beacon | Settings → Platforms → Custom. Select PicotronNest as the player and grant your ROMs folder. In Advanced use Standard file handling, enable custom launch, enter the command below, save and sync. Keep only cartridges in the folder. On version 1.8.10 the custom scanner also indexed a JSON file and omitted the PNG cartridge. |
| Retroid Launcher | The stock Pocket Classic version listed below could index both formats but supplied no effective read grant. Use Pegasus or Daijishō on this firmware. |

### Cocoon Shell on Android

1. Open PicotronNest once, finish setup with your purchased Picotron runtime, then quit the workstation.
2. Download [Picotron.json](https://github.com/EriArk/PicotronNest/releases/download/v0.1.0-beta.6/Picotron.json) to the handheld. Keep it separate from your games.
3. Open **Settings → Library & data → Platforms → Custom players**. Check that the last word in the header is **Custom players**. At the **top right**, tap the small **box with an upward arrow**, immediately left of the green **+**. This opens Android’s file picker. On the parent **Platforms** screen the icon in the same spot refreshes the catalogue.
4. Select **Picotron.json**. If Downloads looks empty, open the picker's ☰ menu, choose the device’s **internal storage → Download**, and open the folder where you saved it. After import, the Custom players list shows **PicotronNest** with **Picotron** underneath.
5. Go back to **Platforms**, scroll to **Picotron**, check that **Default player** is **PicotronNest**, then tap **Add new ROMs folder**. Select the folder holding your cartridges, tap **Use this folder → Allow**, and save with the green **✓**.
6. Go back to **Library & data → Rescan games**, select Picotron and tap **▶**. Close the scan results, open your game tile, and press **A / ▶** on its info screen. Cocoon 3.12 may show **File access needed** before it starts the player. Choose **Grant access**, enable access for **Cocoon**, and go back. If Android then shows **Usage access**, press **Back** to continue to the game. We left usage access disabled on the test device.
7. To leave the game, press Android Back, choose **Quit Picotron**, and confirm. For an existing tile with a different player override, use **Y → Edit → Player** and choose the imported PicotronNest player.

[Cocoon 3.12 release notes](https://cocoon-shell.com/news/cocoon-3-12/) · [Platform and game player settings](https://cocoon-shell.com/wiki/emulator-setup/).

### Beacon custom launch

```text
am start -n art.picotronnest/art.picotronnest.executionlab.FrontendActivity -a android.intent.action.VIEW -d {file_path} --grant-read-uri-permission
```

Keep kill-before-launch disabled. If Picotron is missing, setup asks for your purchased ARM64 runtime ZIP. Complete normal setup and choose **Start Picotron** to play the pending cartridge. Back out of setup to cancel. If a session is already open, save and quit it before selecting another cartridge. Press Home and return via Recents to continue the same session. To exit, use Android Back → **Quit Picotron** and confirm. Android resumes the previous activity according to its task stack.

The app reads one self-contained cartridge through the provider. Its resources travel inside the bundle. A directory project, adjacent loose assets, a ZIP and a PICO-8 cart are outside this launch contract. Copies use a content hash plus the canonical extension, so identical files keep the same native path across repeated launches and frontend providers. Changed contents or a different representation get a different path. Saves written to the managed Picotron home survive ordinary session exit. Writes inside a temporary cartridge copy are discarded. **Your games**, Splore and queued project imports remain available through the workstation.

### Developer smoke test

Use a test document URI that the shell is actually authorized to share. An SD-card pathname in `-d` cannot supply a grant.

```sh
adb shell am start -W -a android.intent.action.VIEW \
  -n art.picotronnest/art.picotronnest.executionlab.FrontendActivity \
  --grant-read-uri-permission -d "$CART_CONTENT_URI"
```

### Local validation on 2026-12-04

- The earlier signed ARM64 development candidate keeps beta 4's package and version code (1004). SHA-256: `bb6e64bc5ba676e704f4f1923124e39b1d9f2fc5e4ce2e285d49cb2c07cb0310`. The published beta 4 predates this feature.
- On a disposable Android 11 / API 30 x86_64 emulator, a separate-UID test app sent an explicit VIEW to the signed candidate. A granted read-only pipe reached first-run setup twice. Missing grants and unreadable streams showed an error. Back returned to the caller. A second request in a different task was rejected while the first setup stayed open. The regular app icon still opened setup after cancellation. The packaged x86_64 lab PRoot also read a known value through the nested home, bridge and single-file binds in production order.
- An earlier local candidate (`20dd807af32d52733fde76b27a9444e4673ec777287a4d787741b4229de692d7`) also received real Downloads DocumentsProvider selections for `Luna probe.P64` and `Луна (тест).P64.PNG`. After Home, killing the background product process and opening Recents restored the pending setup in a new process. Back returned to the originating test activity.
- Official Picotron 0.2.2 for Windows under Wine ran the generated service and both cartridge representations in a private host home. The host mapped files at the same virtual paths. Three successive launches (text, PNG, text) each returned a positive PID. The owned fixture's first draw wrote its persistent start counter, which reached 3. An ordinary PNG renamed to `.p64.png` and a text cartridge lacking `main.lua` returned `FAILED`. These runs did not exercise Android input or ARM64 gameplay.
- The 51 execution-model host checks and 14 tooling checks passed. Coverage includes one-time consumption, stable names across providers, mixed-case names, bounds, cancellation, duplicate requests, error replies, startup preservation and configuration parsing.

To repeat the Android intent checks, install the local candidate and the separately built test APK from `experiments/execution-model/build_screenshot_tests.py` on a fresh emulator. Run:

```sh
python3 experiments/execution-model/check_frontend_intents.py --serial emulator-5554
```

To prepare a legal gameplay fixture, use [frontend-game.lua](../../experiments/execution-model/tests/frontend-game.lua) as `main.lua` in a Picotron directory cartridge named `source.p64`. At the Picotron terminal use `cp source.p64 check.p64` and `cp source.p64 check.p64.png`. The screen displays starts and saved moves. Press Left or Right, quit through the host menu, relaunch from the frontend and verify the previous move count before pressing again.

### Retroid Pocket Classic validation, 2026-12-04

The signed ARM64 development APK installed over the owner's existing setup on Android 14 (API 34) had SHA-256 `8b0a7f2ccd9f071bcb35c5c51f48bcf202e51492ed3f4ed7f73133ec1dc9771a`, verified on the device. The managed official runtime identified itself as Picotron 0.3.0d2 / `ba84788f`. The build retains beta 4's version code 1004.

| Frontend | Source and result |
| --- | --- |
| Pegasus alpha16-82-gc3462e68 (1945) | Its FileProvider shared the selected internal-storage .P64 and Unicode .P64.PNG with a read grant. The game rendered on both runs. Two touch D-pad moves on the first run reappeared on the second. Confirmed Quit returned to the collection. |
| Daijishō 1.5.0 (416) | The revision 2 platform imported and synced both files from a granted removable SD folder. Both formats ran after a cold app start. A warm PNG launch also preserved four moves. Confirmed Quit from uninterrupted play returned to the Daijishō game list. |
| Beacon 1.8.10 | The Standard custom command launched the .p64 from the same SD folder with a DocumentsProvider read grant. The game displayed five starts and four saved moves. Quit returned to the selected Beacon card. This custom scanner listed the JSON alongside the text cartridge and omitted the .p64.png. |
| Retroid Launcher β1.16-2025-0618-1139 (16) | A custom Picotron platform indexed both SD files with suffixes `p64` and `png`. Setting Package to `art.picotronnest`, Activity to `art.picotronnest.executionlab.FrontendActivity`, Action to `android.intent.action.VIEW` and DataFilePathType to `{file.uri}` reached the app with content URI and flags `0x10000003`. The receiver's URI permission check failed. Return reopened the Retroid game list. |
| Cocoon Shell 3.12 | The signed beta 6 imported the release profile from the touchscreen button on Retroid Pocket Classic. Rescan found both mixed-case cartridges in the granted folder. Cocoon sent explicit VIEW intents with read grants for both the text file and the Unicode PNG. Both rendered in Picotron 0.3.0d2. A touch D-pad move on the first launch persisted on the second. Confirmed Quit returned to the Cocoon grid both times. The game and PRoot processes ended. The full Cocoon run used a fresh Android user with Cocoon’s all-files access enabled and usage access disabled. |
| ES-DE / AYN Thor | ES-DE was absent on this device. Its XML is a configuration example. AYN Thor has no device result yet. |

The test game maintained a single start and move counter in the managed home. After Home, selecting the same Pegasus card resumed the game. Selecting a different card showed the running-session message and left the guest and PRoot PIDs intact. In a separate Daijishō run, Home → Recents restored the same sixth start with four saved moves. Quitting after that task switch returned to Android's current home. A regular app-icon launch opened the official desktop. Your games showed the same 33 cartridges during external play and from the workstation. After confirmed exit, the native Picotron and PRoot processes and the Android runtime service were gone. Game interaction used the handheld's touch D-pad through ADB. Physical button presses were not measured.

The existing home initially blocked the startup wrapper on a zero-byte unreadable startup.lua. The tested build leaves the original intact. Its session overlay also accommodates existing launcher mount directories. The previous interrupted session went through the app's normal recovery screen.

A temporary clean install with a separate application ID and identical game code, assets and native payloads exercised missing-runtime handling from Pegasus. Back from first-run setup returned to the selected card. Selecting it again, importing the purchased ARM64 ZIP and pressing Start Picotron produced one first draw (one start, zero moves). A plain PNG named `Broken.p64.png` produced a cartridge error and Return reopened Pegasus. A repeat from a fresh install returned directly to the selected Pegasus card after confirmed Quit. The separate test app was removed. Missing grants, unreadable streams and concurrent preparation also have the emulator coverage above.

## Design references reviewed for issue #8

The AbyssME implementation reviewed was [EriArk/JavaEmulator at 839a7f3](https://github.com/EriArk/JavaEmulator/tree/839a7f36f3845b4c610c9c5ca18e5031ac54bde7). Relevant paths at that revision:

- `app/src/main/AndroidManifest.xml`, `app/src/main/java/ru/playsoftware/j2meloader/MainActivity.java` and `catalog/AdditionalGames.java` under the same Java package. Fresh intents and `onNewIntent` take the URI from Intent data. The importer routes by supported type and carries the external origin through reuse, cancellation and exit.
- `app/src/androidTest/java/ru/playsoftware/j2meloader/catalog/{LibraryImporterTest,LauncherLinkTest}.java` and `app/src/androidTest/java/ru/playsoftware/j2meloader/input/ExternalInstallerExitTest.java` cover importer, launch link and exit behavior.
- `docs/LAUNCHER_INTEGRATION.md`, `docs/es-de/{es_find_rules,es_systems}.xml`, `docs/daijisho/AbyssME.json`, `docs/checks/2026-10-15-{import-launchers,beacon-launcher}.md` and [issue #7](https://github.com/EriArk/JavaEmulator/issues/7) distinguish real frontend runs from configuration examples. Pegasus uses `{file.uri}`. Beacon Standard uses `{file_path}`.
- PicotronNest independently implements the explicit VIEW/read-grant contract and returns through Android's task stack. Its existing managed runtime and Your games service handle execution. No AbyssME GPL code is incorporated.

The official manual describes cartridges as bundles with a `main.lua` entry point, conversion to the PNG representation, and the positive process ID returned by `create_process`. See [Creating a Cartridge, Uploading a Cartridge and create_process](https://www.lexaloffle.com/dl/docs/picotron_manual.html).
