# Launch Picotron cartridges from an Android frontend

Available in development builds after beta 4. Choose a local `.p64` or `.p64.png` file in a frontend. PicotronNest accepts an explicit `android.intent.action.VIEW` with the selected file's readable `content://` URI as data and `FLAG_GRANT_READ_URI_PERMISSION`. Extension matching in the app is case-insensitive. The product component is `art.picotronnest/art.picotronnest.executionlab.FrontendActivity`. For a desktop execution-lab APK use `art.picotronnest.executionlab/art.picotronnest.executionlab.FrontendActivity`. Both build types require their own runtime setup.

### Configure your frontend

| Frontend | Setup |
| --- | --- |
| Pegasus | Place [metadata.pegasus.txt](metadata.pegasus.txt) next to the cartridges. Add that folder in Settings → Set game directories. The filename expression also recognizes compound extensions. [Pegasus metadata](https://pegasus-frontend.org/docs/user-guide/meta-files/) |
| Daijishō | Use Settings → Library → Import platform with [Picotron.json](Picotron.json). Open Picotron → Paths, grant the cartridge directory, sync and choose the PicotronNest player. |
| ES-DE | In the data directory chosen during ES-DE setup, back up `custom_systems`. Merge the emulator element from [es_find_rules.xml](es_find_rules.xml) and the system element from [es_systems.xml](es_systems.xml) into the corresponding lists. If you already have a Picotron system, merge the command and extensions into it. Keep games in `ROMs/picotron`, restart ES-DE and select PicotronNest. ES-DE scans the final extension, so keep unrelated PNGs outside this system folder. [ES-DE Android systems](https://gitlab.com/es-de/emulationstation-de/-/blob/master/resources/systems/android/es_systems.xml) |
| Beacon | Settings → Platforms → Custom. Select PicotronNest as the player and grant your ROMs folder. In Advanced use Standard file handling, enable custom launch, enter the command below, save and sync. |
| Retroid Launcher | Compatibility depends on whether the installed version can send an explicit component, URI data and read grant. A working preset has yet to be verified. |

Beacon custom launch:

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

- The signed ARM64 development candidate keeps beta 4's package and version code (1004). SHA-256: `bb6e64bc5ba676e704f4f1923124e39b1d9f2fc5e4ce2e285d49cb2c07cb0310`. The published beta 4 predates this feature.
- On a disposable Android 11 / API 30 x86_64 emulator, a separate-UID test app sent an explicit VIEW to the signed candidate. A granted read-only pipe reached first-run setup twice. Missing grants and unreadable streams showed an error. Back returned to the caller. A second request in a different task was rejected while the first setup stayed open. The regular app icon still opened setup after cancellation. The packaged x86_64 lab PRoot also read a known value through the nested home, bridge and single-file binds in production order.
- An earlier local candidate (`20dd807af32d52733fde76b27a9444e4673ec777287a4d787741b4229de692d7`) also received real Downloads DocumentsProvider selections for `Luna probe.P64` and `Луна (тест).P64.PNG`. After Home, killing the background product process and opening Recents restored the pending setup in a new process. Back returned to the originating test activity.
- Official Picotron 0.2.2 for Windows under Wine ran the generated service and both cartridge representations in a private host home. The host mapped files at the same virtual paths. Three successive launches (text, PNG, text) each returned a positive PID. The owned fixture's first draw wrote its persistent start counter, which reached 3. An ordinary PNG renamed to `.p64.png` and a text cartridge lacking `main.lua` returned `FAILED`. These runs did not exercise Android input or ARM64 gameplay.
- The 51 execution-model host checks and 14 tooling checks passed. Coverage includes one-time consumption, stable names across providers, mixed-case names, bounds, cancellation, duplicate requests, error replies, startup preservation and configuration parsing.

To repeat the Android intent checks, install the local candidate and the separately built test APK from `experiments/execution-model/build_screenshot_tests.py` on a fresh emulator. Run:

```sh
python3 experiments/execution-model/check_frontend_intents.py --serial emulator-5554
```

To prepare a legal gameplay fixture, use [frontend-game.lua](../../experiments/execution-model/tests/frontend-game.lua) as `main.lua` in a Picotron directory cartridge named `source.p64`. At the Picotron terminal use `cp source.p64 check.p64` and `cp source.p64 check.p64.png`. The screen displays starts and saved moves. Press Left or Right, quit through the host menu, relaunch from the frontend and verify the previous move count before pressing again.

### ARM64 acceptance still to record

Use Pegasus and Daijishō first. Record APK SHA-256, device/OS, runtime and frontend versions, provider/storage and observed results. Test both cart formats cold, then quit and relaunch warm. Verify game-specific interaction, a saved change after relaunch, return to the originating frontend, and no extra Your games entry. Cover a read-only SD/SAF source, Unicode/spaces, missing setup then success, cancelled setup, revoked grant, a renamed non-cart PNG, duplicate selection during preparation, a second game during play, Home/Recents, interrupted-session recovery and regular workstation launch. Use an isolated install for missing-runtime checks to preserve the owner's projects. Pegasus, Daijishō, Beacon, ES-DE, Retroid Launcher and AYN Thor all await PicotronNest device evidence.

## Design references reviewed for issue #8

The AbyssME implementation reviewed was [EriArk/JavaEmulator at 839a7f3](https://github.com/EriArk/JavaEmulator/tree/839a7f36f3845b4c610c9c5ca18e5031ac54bde7). Relevant paths at that revision:

- `app/src/main/AndroidManifest.xml`, `app/src/main/java/ru/playsoftware/j2meloader/MainActivity.java` and `catalog/AdditionalGames.java` under the same Java package. Fresh intents and `onNewIntent` take the URI from Intent data. The importer routes by supported type and carries the external origin through reuse, cancellation and exit.
- `app/src/androidTest/java/ru/playsoftware/j2meloader/catalog/{LibraryImporterTest,LauncherLinkTest}.java` and `app/src/androidTest/java/ru/playsoftware/j2meloader/input/ExternalInstallerExitTest.java` cover importer, launch link and exit behavior.
- `docs/LAUNCHER_INTEGRATION.md`, `docs/es-de/{es_find_rules,es_systems}.xml`, `docs/daijisho/AbyssME.json`, `docs/checks/2026-10-15-{import-launchers,beacon-launcher}.md` and [issue #7](https://github.com/EriArk/JavaEmulator/issues/7) distinguish real frontend runs from configuration examples. Pegasus uses `{file.uri}`. Beacon Standard uses `{file_path}`.
- PicotronNest independently implements the explicit VIEW/read-grant contract and returns through Android's task stack. Its existing managed runtime and Your games service handle execution. No AbyssME GPL code is incorporated.

The official manual describes cartridges as bundles with a `main.lua` entry point, conversion to the PNG representation, and the positive process ID returned by `create_process`. See [Creating a Cartridge, Uploading a Cartridge and create_process](https://www.lexaloffle.com/dl/docs/picotron_manual.html).
