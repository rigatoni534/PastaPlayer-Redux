# Installs the PC version on this Windows machine the way a person would, plays a song from the
# Pasta Collection and takes pictures of it (pc-*.png). Fails if it doesn't install, start or stay up.
param([string]$Msi)
$ErrorActionPreference = "Stop"

$setup = Start-Process msiexec -ArgumentList "/i `"$Msi`" /qn /l*v install.log" -Wait -PassThru
if ($setup.ExitCode -ne 0) { Get-Content install.log -Tail 40; throw "The installer returned $($setup.ExitCode)" }
$exe = Get-ChildItem "$env:LOCALAPPDATA", "$env:ProgramFiles" -Filter PastaPlayer.exe -Recurse -ErrorAction SilentlyContinue | Select-Object -First 1
if (-not $exe) { throw "PastaPlayer.exe isn't anywhere" }
Write-Host "Installed: $($exe.FullName)"

$env:JAVA_TOOL_OPTIONS = "-Dpastaplayer.home=$PWD\try-home -Dpastaplayer.music=$PWD\songs"
Start-Process $exe.FullName -RedirectStandardError app.log -RedirectStandardOutput app-out.log

Add-Type -AssemblyName System.Windows.Forms, System.Drawing
Add-Type @"
using System; using System.Runtime.InteropServices;
public class Win {
  [StructLayout(LayoutKind.Sequential)] public struct Rect { public int L, T, R, B; }
  [DllImport("user32.dll")] public static extern bool SetProcessDPIAware();
  [DllImport("user32.dll")] public static extern bool GetWindowRect(IntPtr w, out Rect r);
  [DllImport("user32.dll")] public static extern bool GetClientRect(IntPtr w, out Rect r);
  [DllImport("user32.dll")] public static extern bool SetForegroundWindow(IntPtr w);
  [DllImport("user32.dll")] public static extern bool SetCursorPos(int x, int y);
  [DllImport("user32.dll")] public static extern void mouse_event(uint f, int x, int y, uint d, IntPtr e);
}
"@
[Win]::SetProcessDPIAware() | Out-Null

function App { Get-Process PastaPlayer -ErrorAction SilentlyContinue | Where-Object { $_.MainWindowHandle -ne 0 } | Select-Object -First 1 }
$until = (Get-Date).AddSeconds(60)
while (-not (App)) {
  if ((Get-Date) -gt $until) { Get-Content app.log, app-out.log; throw "No window after a minute" }
  Start-Sleep 1
}
Start-Sleep 8

function Picture($name) {
  $s = [System.Windows.Forms.Screen]::PrimaryScreen.Bounds
  $b = New-Object System.Drawing.Bitmap $s.Width, $s.Height
  $g = [System.Drawing.Graphics]::FromImage($b)
  $g.CopyFromScreen($s.Location, [System.Drawing.Point]::Empty, $s.Size)
  $b.Save("$PWD\pc-$name.png")
}
# A click at a place in the window, as fractions of it.
function Click($x, $y) {
  $w = (App).MainWindowHandle
  [Win]::SetForegroundWindow($w) | Out-Null
  $r = New-Object Win+Rect
  [Win]::GetWindowRect($w, [ref]$r) | Out-Null
  [Win]::SetCursorPos([int]($r.L + ($r.R - $r.L) * $x), [int]($r.T + ($r.B - $r.T) * $y)) | Out-Null
  Start-Sleep -Milliseconds 300
  [Win]::mouse_event(2, 0, 0, 0, [IntPtr]::Zero)
  Start-Sleep -Milliseconds 80
  [Win]::mouse_event(4, 0, 0, 0, [IntPtr]::Zero)
}
Picture home
Click 0.3 0.38
Start-Sleep 4
Picture playing
Click 0.5 0.93
Start-Sleep 6
Picture player

$app = App
if (-not $app) { Get-Content app.log, app-out.log; throw "It closed by itself" }
Get-Content app.log, app-out.log | Where-Object { $_ -notmatch "^Picked up" }
if (Select-String -Path app.log, app-out.log -Pattern "Exception in thread" -Quiet) { throw "Something went wrong in the app" }
Stop-Process -Id $app.Id
