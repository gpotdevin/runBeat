# Debugging the RunBeat watch app in the Connect IQ simulator

Command-line only. This guide does not use simulator menus, dialogs or menu
clicks. Watch input is injected with scripted clicks at physical coordinates,
and all verification is done through ADB/logcat or the SDK command-line shell.

For the phone-side test plan and the backup/restore safety rules, see
[testing.md](testing.md).

## Tools and repository paths

| Item | Path |
|---|---|
| Repository | `C:\Users\guill\dev\runBeat-garmin-cadence-20s` |
| Watch project | `C:\Users\guill\dev\runBeat-garmin-cadence-20s\garmin-watch` |
| Connect IQ SDK | `C:\Users\guill\dev\tools\Garmin\ConnectIQ\Sdks\connectiq-sdk-win-9.3.0-2026-10-20-95888f262` |
| Java | `C:\Users\guill\.jdks\jbr-17.0.14\bin\java` |
| Android ADB | `C:\Users\guill\dev\tools\android-sdk\platform-tools\adb.exe` |
| Device overrides | `C:\Users\guill\dev\tools\garmin-build\devices-local` |
| Developer key | `C:\Users\guill\dev\tools\garmin-build\developer_key.der` |
| Window helper | `C:\Users\guill\dev\tools\garmin-build\test-venu2\sim-run-20261026\simctl2.ps1` |

Do not print the developer key, signing credentials, Garmin credentials, or
tokens. The key is only needed by the compiler command below.

The authoritative application manifest is `garmin-watch/manifest-controls.xml`.
It contains 24 product IDs. `garmin-watch/monkey.jungle` is stale: it names
`manifest.xml` and contains an old product list. Do not use it for a debug build.

## 1. Build a debug PRG and its debug XML

A debugger needs both files:

```text
<product>-controls.prg
<product>-controls.prg.debug.xml
```

Do not compile with `-r`/`--release`; release compilation strips debug
information. The following is the scratch-build form verified with SDK 9.3.0.
It writes generated files under `garmin-watch/build/debug/`, not source control.

```bash
SDK="C:/Users/guill/dev/tools/Garmin/ConnectIQ/Sdks/connectiq-sdk-win-9.3.0-2026-10-20-95888f262"
JAVA="C:/Users/guill/.jdks/jbr-17.0.14/bin/java"
PROJECT="C:/Users/guill/dev/runBeat-garmin-cadence-20s/garmin-watch"
GB="C:/Users/guill/dev/tools/garmin-build"
OUT="$PROJECT/build/debug"
mkdir -p "$OUT"

# This scratch jungle file is required by this SDK invocation. The manifest
# path is absolute so it resolves independently of the jungle file's location.
cat > "$OUT/debug.jungle" <<'EOF'
project.manifest = C:/Users/guill/dev/runBeat-garmin-cadence-20s/garmin-watch/manifest-controls.xml
product = venu2
minSdkVersion = 3.2.0
EOF

APPDATA=/c/Users/guill/dev/tools "$JAVA" -Xms1g -Dfile.encoding=UTF-8 \
  -cp "$SDK/bin/monkeybrains.jar" \
  com.garmin.monkeybrains.Monkeybrains \
  -f "$OUT/debug.jungle" \
  -y "$GB/developer_key.der" \
  --override-devices-json "$GB/devices-local" \
  -o "$OUT/venu2-controls.prg" \
  -d venu2
```

For another product, change both `product = ...` and `-d ...` to the same ID from
`manifest-controls.xml`, and use a matching output filename. Keep the debug XML
next to the PRG. Rebuild after source changes; an old PRG is not evidence that
the current source was debugged.

A direct `-m manifest-controls.xml` invocation is not a substitute for the
jungle-based command in this environment. The jungle file supplies the project
configuration expected by `Monkeybrains`.

## 2. Start the simulator and load the app from the command line

Start the simulator in the background, with the Android platform-tools on
`PATH` so it can use ADB:

```bash
env PATH="/c/Users/guill/dev/tools/android-sdk/platform-tools:$PATH" \
  "$SDK/bin/simulator.exe"
```

The first window can stay gray because the WebView2 start page does not render.
Do not wait for it and do not click through menus to select a device. Loading a
PRG with `monkeydo` also selects the device profile and resizes the window.

Load the app with the SDK loader (this is the command `monkeydo.bat` wraps):

```bash
"$JAVA" -classpath "$SDK/bin/monkeybrains.jar" \
  com.garmin.monkeybrains.monkeydodeux.MonkeyDoDeux \
  -f "C:/Users/guill/dev/runBeat-garmin-cadence-20s/garmin-watch/build/debug/venu2-controls.prg" \
  -d venu2 \
  -s "$SDK/bin/shell"
```

Or use `monkeydo.bat "<prg>" venu2` with the JBR `bin` directory on `PATH`.

`MonkeyDoDeux` is an interactive shell client. It normally stays alive after a
successful load, even when it prints nothing. Do not wait for it to exit and do
not treat `timeout 60 ...` exit code 124 as a watch failure. For a command-line
smoke test, start it in the background, wait for the simulator title to change
and for no `Error` dialog, capture the watch screen, then kill only that Java
loader. The loaded app remains in the simulator.

The equivalent background-load pattern is:

```bash
export LC_ALL=C
"$JAVA" -classpath "$SDK/bin/monkeybrains.jar" \
  com.garmin.monkeybrains.monkeydodeux.MonkeyDoDeux \
  -f "C:/Users/guill/dev/runBeat-garmin-cadence-20s/garmin-watch/build/debug/venu2-controls.prg" \
  -d venu2 -s "$SDK/bin/shell" > /tmp/load.log 2>&1 &
loader=$!
sleep 10
# Check the simulator title, logcat and watch screen, then stop only the loader.
kill "$loader"
wait "$loader" 2>/dev/null
```

When parsing simulator window titles with Git Bash `grep`/`sed`, use
`export LC_ALL=C` first. Device titles can contain non-UTF-8 bytes; otherwise
the title extraction silently returns an empty string even though the load
succeeded.

If the simulator shows an `Error` dialog saying `There is no data connection`,
the usual cause is that the simulator was started without Android
platform-tools on `PATH`, or that section 3 has not started the ADB connection.
The modal dialog blocks simulator input and can make the simulator appear hung.
Restart the simulator with the `PATH` prefix above, start the ADB connection,
and only then load the PRG. Dismissing the dialog without fixing the tether
does not make the test valid.

Always reload the PRG with this loader after an `mdd` session; the debugger can
leave the app paused or killed.

## 3. Start the phone tether from the command line

On the phone (debug build only, simulator ADB mode already enabled):

```bash
adb -s ae6e36e1 forward tcp:7381 tcp:7381
```

Start the simulator's ADB connection without opening the menu. The existing
helper can post the menu command to the simulator main window. Menu command
`6033` is `adb Connection > Start` (Ctrl+F1); `6034` is Release (Ctrl+F2):

```bash
powershell -NoProfile -ExecutionPolicy Bypass -File \
  /c/Users/guill/dev/tools/garmin-build/test-venu2/sim-run-20261026/simctl2.ps1 \
  -Action Post -WParam 6033
```

Verify that a socket is established on port 7381, then verify the tether in
logcat:

```bash
netstat -ano | grep ':7381'
adb -s ae6e36e1 logcat -d | grep -E 'ConnectIQ|GarminCompanion'
# TCP 127.0.0.1:7381 ... ESTABLISHED
# ConnectIQ-AdbConnection: Simulator connected
# GarminCompanionManager: Garmin watch connected
```

Ordering matters. Start the ADB connection first, then load or reload the PRG.
If the app was loaded before the tether existed, it shows `Nothing playing` and
the phone sends no state messages. Reloading the PRG with the loader in section
2 fixes this; the phone then writes state about every 5 seconds while playing.
Wait 5-10 seconds after a load before capturing the watch screen: an early
screenshot can still show `Nothing playing` even though the first phone update
arrives shortly afterwards.

## 4. Drive activity data and cadence from the command line

`bin/shell.exe` is a console client for the simulator. It prints the available
commands on `help`:

```text
CACHE_report  ciq  fit_parse  help  NFM_*  pull  push
show_shell_sections  uptime
```

Keep stdin open while you wait for asynchronous output. If you pipe a command
and close stdin immediately, the client disconnects and you see only the prompt:

```bash
# Wrong: the command is issued but output/results are lost on disconnect.
printf 'fit_parse --simulate\n' | "$SDK/bin/shell.exe"

# Right: keep the shell session open while the simulator works.
(printf 'fit_parse --simulate\n'; sleep 10) | timeout 20 "$SDK/bin/shell.exe"
```

Useful commands:

```bash
# Generate simulated activity data. The watch field can sample cadence from it.
(printf 'fit_parse --simulate\n'; sleep 10) | timeout 20 "$SDK/bin/shell.exe"

# Parse a FIT file for playback. In this environment this alone did not start
# the Activity Data timer or produce watch cadence; --simulate did.
(printf 'fit_parse C:/Users/guill/dev/runBeat/input_ignore/25501383920_ACTIVITY.fit --debug\n'; sleep 10) \
  | timeout 20 "$SDK/bin/shell.exe"

# Stop parsing or simulation.
(printf 'fit_parse --stop\n'; sleep 2) | timeout 15 "$SDK/bin/shell.exe"

# Confirm the shell is alive and talking to the device.
(printf 'uptime\n'; sleep 2) | timeout 15 "$SDK/bin/shell.exe"
```

`fit_parse` usage from the shell:

```text
<file> [--debug] - Starts parsing <file>. Prints record data with --debug.
--simulate       - Starts generating simulated data.
--stop           - Stops parsing a file, or simulating data.
```

## 5. Inject watch input without GUI menus

The `mdd` debugger cannot invoke watch functions (section 7), so watch commands
are triggered with scripted mouse input at physical screen coordinates. The
coordinates must come from a DPI-aware window enumeration (section 8 and
Appendix A); coordinates from non-DPI-aware tools land on other windows.

`simctl2.ps1 -Action ClickScreen -X <physical-x> -Y <physical-y>` performs a
DPI-aware click. Before clicking, verify which window is actually under the
point with the `WindowFromPoint` probe in Appendix A; overlapping applications
(Firefox, FreeCommander, Outlook WebView2, Command Palette) otherwise steal the
click.

Watch zones come from `RunBeatFields.mc` (`activateZone`, `zoneAt`). The middle
row is split into left quarter / center half / right quarter, and the bottom has
two full-width horizontal bands:

| Zone | Action | Where to tap |
|---|---|---|
| 0 | favorite toggle | title/artist top band |
| 1 | cadence -1 | `-` at the left of the middle row |
| 2 | speed-correction toggle | music icon + target BPM in the center |
| 3 | cadence +1 | `+` at the right of the middle row |
| 4 | FIX BPM (`cadence_avg`) | measured-cadence band: tap the blue cadence number or shoe icon |
| 5 | mark not-for-running | `Not for run` band below the cadence |

The `Not for run` text is the zone-5 button label, not a playback status flag.
On the watch, `isRunBeatActive()` is simply `source == "RunBeat"`; on the phone,
all commands except `playlist_play` are no-ops unless RunBeat is playing,
buffering, or paused within the resume grace.

Verify every injected command in phone logcat:

```bash
adb -s ae6e36e1 logcat -d | grep 'Watch command from Simulator'
# {"apiVersion":1,"type":"cadence_delta","delta":1}
# {"apiVersion":1,"type":"cadence_avg","cadence":99.4}
```

## 6. Verify phone state and the database from the command line

Playback state, speed and track:

```bash
adb -s ae6e36e1 shell dumpsys media_session | grep -A 12 'package=com.RunBeat.run.audio'
```

Read the phone UI (header and queue tiles) without screenshots. On Git Bash,
disable path conversion for the remote `/sdcard` path and use a Windows path for
the local destination:

```bash
export MSYS_NO_PATHCONV=1
adb -s ae6e36e1 shell uiautomator dump /sdcard/window.xml
adb -s ae6e36e1 pull /sdcard/window.xml \
  C:/Users/guill/dev/runBeat-garmin-cadence-20s/garmin-watch/build/test-results/window.xml
```

Parse `text=` and `bounds=` from the XML to find queue rows, then select a track
with `adb -s ae6e36e1 shell input tap <x> <y>` or `input swipe`. Queue taps work;
SeekBar taps/swipes restarted the track in testing because the player reported
`0:00` duration, so do not rely on synthetic seeking to restore position.

Back up preferences and the Room database before state-changing tests:

```bash
adb -s ae6e36e1 exec-out run-as com.RunBeat.run.audio cat shared_prefs/AppSettings.xml > AppSettings.xml
adb -s ae6e36e1 exec-out run-as com.RunBeat.run.audio cat databases/bpm_app_database > bpm_app_database
adb -s ae6e36e1 exec-out run-as com.RunBeat.run.audio cat databases/bpm_app_database-wal > bpm_app_database-wal
adb -s ae6e36e1 exec-out run-as com.RunBeat.run.audio cat databases/bpm_app_database-shm > bpm_app_database-shm
```

To restore a database backup after testing, force-stop the app, push the backup
files to `/data/local/tmp` using Windows `C:/...` local paths, make them
readable, and copy them back through `run-as`:

```bash
adb -s ae6e36e1 shell am force-stop com.RunBeat.run.audio --user 0
adb -s ae6e36e1 push C:/.../bpm_app_database /data/local/tmp/db.restore
adb -s ae6e36e1 shell chmod 644 /data/local/tmp/db.restore
adb -s ae6e36e1 shell run-as com.RunBeat.run.audio cp \
  /data/local/tmp/db.restore \
  /data/data/com.RunBeat.run.audio/databases/bpm_app_database
adb -s ae6e36e1 shell rm /data/local/tmp/db.restore
```

Repeat for `-wal` and `-shm`. `/data/local/tmp` is `drwxrwx--x`, so the app can
read a known file there once it is `chmod 644`. `run-as` cannot write arbitrary
files itself, shared-storage copies are permission-denied, and ADB root is
unavailable on this production build; this `/data/local/tmp` + `run-as cp` path
is the verified restore method.

`run-as cat` works on this debuggable build. To inspect a copy, copy the database
and its `-wal`/`-shm` files into one query directory and open it with Python
`sqlite3`; this recovers committed WAL data without touching the phone. Diff the
`tracks` table before/after to separate automatic BPM evaluations from actual
watch-command writes.

## 7. Using the mdd debugger from the command line

`mdd.bat` is an interactive console debugger. Run it as a background process and
send each command as text followed by an Enter key event. Sending only `\n` does
not execute the command, and Ctrl-C on a `.bat` wrapper asks
`Terminate batch job (Y/N)?` instead of cancelling the line.

Useful commands:

```text
file <prg> <debug.xml> <device>   Load target (also lists the inferior)
break <file>:<line>               Set a source breakpoint (basename works)
run / continue / next / step      Execution control
info inferiors / info frame / info locals / info breakpoints
print <variable>                  Print a simple variable in the current frame
quit                              Kill the app and exit
```

Example breakpoint locations for the current source (recheck line numbers after
edits):

| Location | What to inspect |
|---|---|
| `MessageHandler.mc:89` (`sendCadenceAvg`) | `cadence`, the 20 s mean for `cadence_avg` |
| `MessageHandler.mc:368` (`sendJson`) | exact outgoing JSON |
| `MessageHandler.mc:177` (`applyState`) | incoming phone state dictionary |
| `MessageHandler.mc:335` (`applyAck`) | `cmd`, `ok` acknowledgement |
| `RunBeatFields.mc:117` (`sampleCadence`) | `now`, cadence sampling |
| `RunBeatFields.mc:410` (`activateZone`) | zone dispatch |
| `CadenceRingBuffer.mc:27` (`mean`) | rolling 20-second mean |

Limitations found in this environment:

- `print` only accepts simple variables in the current frame. `print 1+1`,
  `print activateZone(3)` and `print self._state` all fail with
  `Invalid print expression`. You cannot invoke watch functions or read fields
  through `self`.
- `set` only changes debugger environment settings; it is not a general
  assignment or expression evaluator.
- `quit` can fail with `Failed to terminate app: Timeout` while the app is
  paused at a breakpoint. Delete the breakpoint and `continue` first, or stop
  the debugger process and reload the app with the section 2 loader.

A breakpoint only produces evidence when its code executes; a missing breakpoint
hit is not a pass or a failure by itself.

### Headless limitations found in SDK 9.3.0

There is no true headless simulator mode or command-line touch/key injection
interface in this SDK. `shell.exe help` lists `CACHE_report`, `ciq`, `fit_parse`,
`NFM_*`, `pull`, `push`, `show_shell_sections`, and `uptime`, but no input
injection command. The `mdd` debugger can send files to the simulator, but its
expression evaluator cannot invoke `activateZone` or other watch functions.

Therefore:

- Current-cadence display can be tested command-line-only with
  `fit_parse --simulate`, followed by a DPI-aware screen capture.
- FIX BPM requires a synthetic touch or key event (for example, scripted input
  to the simulator window), or a modified test harness. This was verified on
  Venu 2 with a scripted tap at physical `(1308,540)`: it sent `cadence_avg
  99.2` and updated Room BPM and playback speed. That is command-line
  automation, but it is not true headless operation because the simulator GUI
  event system is still required.

## 8. DPI and overlapping-window pitfalls

These caused most of the lost time; apply all of them:

- Call `SetProcessDPIAware()` before `GetWindowRect`, `CopyFromScreen`,
  `SetCursorPos`, `WindowFromPoint` or `GetClientRect`. Otherwise coordinates
  are virtualized and clicks and screenshots land on different content.
- In this environment `simctl2.ps1 -Action State` and `-Action Shot` reported
  rectangles that did not match the real window. Treat a DPI-aware enumeration
  (Appendix A) as the source of truth for coordinates.
- Other applications overlap the simulator and steal synthetic clicks. Probe
  the window under each target point before clicking. Either raise the simulator
  with `SetForegroundWindow`, or minimize the overlapping windows and restore
  them afterwards with `ShowWindow(hwnd, SW_RESTORE)`; record which windows you
  minimized.
- Capture the full screen with a DPI-aware `CopyFromScreen`, then crop the
  simulator rectangle with Python PIL to inspect the watch. Capturing only the
  simulator rectangle with a non-DPI-aware tool can capture the desktop or
  another application instead.

## Appendix A: DPI-aware helper scripts

Save these as PowerShell scripts and call them with parameters; they are the
command-line equivalents of clicking through menus.

`enum_windows.ps1` — list visible top-level windows with true rectangles:

```powershell
#requires -Version 5.1
$src = @'
using System; using System.Runtime.InteropServices; using System.Text;
public struct RECT { public int Left, Top, Right, Bottom; }
public class E {
 [DllImport("user32.dll")] public static extern bool SetProcessDPIAware();
 [DllImport("user32.dll")] public static extern bool EnumWindows(EnumWindowsProc cb, IntPtr l);
 [DllImport("user32.dll")] public static extern bool IsWindowVisible(IntPtr h);
 [DllImport("user32.dll")] public static extern bool GetWindowRect(IntPtr h, out RECT r);
 [DllImport("user32.dll")] public static extern uint GetWindowThreadProcessId(IntPtr h, out uint pid);
 [DllImport("user32.dll", CharSet=CharSet.Unicode)] public static extern int GetWindowText(IntPtr h, StringBuilder s, int n);
 [DllImport("user32.dll", CharSet=CharSet.Unicode)] public static extern int GetClassName(IntPtr h, StringBuilder s, int n);
 public delegate bool EnumWindowsProc(IntPtr h, IntPtr l);
}
'@
Add-Type -TypeDefinition $src
[E]::SetProcessDPIAware() | Out-Null
$cb = {
  param($h, $l)
  if ([E]::IsWindowVisible($h)) {
    $pid2 = 0
    [E]::GetWindowThreadProcessId($h, [ref]$pid2) | Out-Null
    $title = New-Object System.Text.StringBuilder 256
    [E]::GetWindowText($h, $title, 256) | Out-Null
    $cls = New-Object System.Text.StringBuilder 128
    [E]::GetClassName($h, $cls, 128) | Out-Null
    $r = New-Object RECT
    [E]::GetWindowRect($h, [ref]$r) | Out-Null
    $pn = (Get-Process -Id $pid2 -ErrorAction SilentlyContinue).ProcessName
    Write-Output "pid=$pid2 proc=$pn hwnd=$h class=$($cls.ToString()) title=$($title.ToString()) rect=$($r.Left),$($r.Top),$($r.Right),$($r.Bottom)"
  }
  return $true
}
[E]::EnumWindows($cb, [IntPtr]::Zero) | Out-Null
```

`capture_screen.ps1` — DPI-aware full-screen capture (`-Name <file.png>`):

```powershell
#requires -Version 5.1
param([string]$Name)
Add-Type -AssemblyName System.Drawing
Add-Type -AssemblyName System.Windows.Forms
$src = @'
using System; using System.Runtime.InteropServices;
public class DPI { [DllImport("user32.dll")] public static extern bool SetProcessDPIAware(); }
'@
Add-Type -TypeDefinition $src
[DPI]::SetProcessDPIAware() | Out-Null
$vb = [System.Windows.Forms.SystemInformation]::VirtualScreen
$b = New-Object System.Drawing.Bitmap $vb.Width, $vb.Height
$g = [System.Drawing.Graphics]::FromImage($b)
$g.CopyFromScreen($vb.X, $vb.Y, 0, 0, $b.Size)
$b.Save($Name, [System.Drawing.Imaging.ImageFormat]::Png)
$g.Dispose(); $b.Dispose()
Write-Output "saved $Name"
```

`click_probe.ps1` — show which window receives a point (`-X <x> -Y <y>`):

```powershell
#requires -Version 5.1
param([int]$X, [int]$Y)
$src = @'
using System; using System.Runtime.InteropServices; using System.Text;
public struct POINT { public int X, Y; }
public class P {
 [DllImport("user32.dll")] public static extern bool SetProcessDPIAware();
 [DllImport("user32.dll")] public static extern bool SetCursorPos(int X, int Y);
 [DllImport("user32.dll")] public static extern IntPtr WindowFromPoint(POINT p);
 [DllImport("user32.dll", CharSet=CharSet.Unicode)] public static extern int GetWindowText(IntPtr h, StringBuilder s, int n);
 [DllImport("user32.dll", CharSet=CharSet.Unicode)] public static extern int GetClassName(IntPtr h, StringBuilder s, int n);
 [DllImport("user32.dll")] public static extern uint GetWindowThreadProcessId(IntPtr h, out uint pid);
}
'@
Add-Type -TypeDefinition $src
[P]::SetProcessDPIAware() | Out-Null
[P]::SetCursorPos($X,$Y) | Out-Null
Start-Sleep -Milliseconds 300
$pt = New-Object POINT; $pt.X = $X; $pt.Y = $Y
$hw = [P]::WindowFromPoint($pt)
$pid2 = 0
[P]::GetWindowThreadProcessId($hw, [ref]$pid2) | Out-Null
$t = New-Object System.Text.StringBuilder 256
[P]::GetWindowText($hw, $t, 256) | Out-Null
$c = New-Object System.Text.StringBuilder 128
[P]::GetClassName($hw, $c, 128) | Out-Null
Write-Output "point=$X,$Y hwnd=$hw pid=$pid2 proc=$((Get-Process -Id $pid2 -ErrorAction SilentlyContinue).ProcessName) class=$($c.ToString()) title=$($t.ToString())"
```

`foreground.ps1` — restore and raise a window (`-Hwnd <handle>`):

```powershell
#requires -Version 5.1
param([int]$Hwnd)
$src = @'
using System; using System.Runtime.InteropServices;
public class W {
 [DllImport("user32.dll")] public static extern bool SetForegroundWindow(IntPtr h);
 [DllImport("user32.dll")] public static extern bool ShowWindow(IntPtr h, int n);
}
'@
Add-Type -TypeDefinition $src
[W]::ShowWindow([IntPtr]$Hwnd, 9) | Out-Null
$ok = [W]::SetForegroundWindow([IntPtr]$Hwnd)
Write-Output "foreground hwnd=$Hwnd result=$ok"
```

To minimize or restore a window from the command line, use
`[W]::ShowWindow([IntPtr]$Hwnd, 6)` for minimize and `9` for restore, and record
the handles so they can be restored afterwards.

## 9. Verification and limitations

- Simulator debugging and scripted input do not test a physical watch or its
  firmware. Products without hardware or simulator support remain `BLOCKED` or
  `SKIP` in the test report.
- Simulated cadence may be outside the typical 150-195 spm running range. A
  successful `cadence_avg` command proves the command and correction path, not a
  realistic running-cadence sample.
- A green build is not a functional test pass. Record build, simulator and
  hardware results separately in `garmin-watch/build/test-results/`.
- Restore phone preferences and playback state after the session, stop simulated
  data with `fit_parse --stop`, and remove the ADB forward with
  `adb -s <device> forward --remove tcp:7381`.
