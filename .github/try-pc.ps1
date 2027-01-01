# Installs the PC version on this Windows machine the way a person would, plays a song from the
# Pasta Collection, uses its title bar with a real mouse and takes pictures of it (pc-*.png). All of it
# twice: with the frame Windows 11 gives the window, and with the one it makes itself on Windows 10.
# Fails if it doesn't install, start or stay up, or if the title bar doesn't do its job.
param([string]$Msi)
$ErrorActionPreference = "Stop"

$setup = Start-Process msiexec -ArgumentList "/i `"$Msi`" /qn /l*v install.log" -Wait -PassThru
if ($setup.ExitCode -ne 0) { Get-Content install.log -Tail 40; throw "The installer returned $($setup.ExitCode)" }
$exe = Get-ChildItem "$env:LOCALAPPDATA", "$env:ProgramFiles" -Filter PastaPlayer.exe -Recurse -ErrorAction SilentlyContinue | Select-Object -First 1
if (-not $exe) { throw "PastaPlayer.exe isn't anywhere" }
Write-Host "Installed: $($exe.FullName)"

Add-Type -AssemblyName System.Windows.Forms, System.Drawing
Add-Type @"
using System; using System.Runtime.InteropServices;
public class Win {
  [StructLayout(LayoutKind.Sequential)] public struct Rect { public int L, T, R, B; }
  [DllImport("user32.dll")] public static extern bool SetProcessDPIAware();
  [DllImport("user32.dll")] public static extern bool GetWindowRect(IntPtr w, out Rect r);
  [DllImport("user32.dll")] public static extern bool SetForegroundWindow(IntPtr w);
  [DllImport("user32.dll")] public static extern bool SetCursorPos(int x, int y);
  [DllImport("user32.dll")] public static extern void mouse_event(uint f, int x, int y, uint d, IntPtr e);
  [DllImport("user32.dll")] public static extern void keybd_event(byte k, byte s, uint f, IntPtr e);
  [DllImport("user32.dll")] public static extern bool IsZoomed(IntPtr w);
  [DllImport("user32.dll")] public static extern bool IsWindowVisible(IntPtr w);
  [DllImport("user32.dll")] public static extern bool IsIconic(IntPtr w);
  [DllImport("user32.dll")] public static extern IntPtr GetForegroundWindow();
}
"@
[Win]::SetProcessDPIAware() | Out-Null

function App { Get-Process PastaPlayer -ErrorAction SilentlyContinue | Where-Object { $_.MainWindowHandle -ne 0 } | Select-Object -First 1 }
# Everything that's wrong is worth knowing at once, so it goes on after each.
$problems = @()
function Problem($what) { Write-Host "PROBLEM ${mode}: $what"; $script:problems += "${mode}: $what" }
function Wait-Until($what, $seconds, $check) {
  $until = (Get-Date).AddSeconds($seconds)
  while (-not (& $check)) {
    if ((Get-Date) -gt $until) {
      Problem $what
      Picture "failed-$($problems.Count)"
      return
    }
    Start-Sleep -Milliseconds 300
  }
}
function Picture($name) {
  $s = [System.Windows.Forms.Screen]::PrimaryScreen.Bounds
  $b = New-Object System.Drawing.Bitmap $s.Width, $s.Height
  $g = [System.Drawing.Graphics]::FromImage($b)
  $g.CopyFromScreen($s.Location, [System.Drawing.Point]::Empty, $s.Size)
  $b.Save("$PWD\pc-$mode-$name.png")
}
function Place { $r = New-Object Win+Rect; [Win]::GetWindowRect($window, [ref]$r) | Out-Null; $r }
function Show-Place($what) { $r = Place; Write-Host "${mode}: $what $($r.L),$($r.T) $($r.R - $r.L)x$($r.B - $r.T)" }
function Press { [Win]::mouse_event(2, 0, 0, 0, [IntPtr]::Zero); Start-Sleep -Milliseconds 60 }
function Release { [Win]::mouse_event(4, 0, 0, 0, [IntPtr]::Zero); Start-Sleep -Milliseconds 60 }
function Move-To([double]$x, [double]$y) { [Win]::SetCursorPos([int]$x, [int]$y) | Out-Null; Start-Sleep -Milliseconds 60 }
# A click at a place in the window, as fractions of it.
function Click([double]$x, [double]$y) {
  $r = Place
  Move-To ($r.L + ($r.R - $r.L) * $x) ($r.T + ($r.B - $r.T) * $y)
  Start-Sleep -Milliseconds 300
  Press; Release
}
# Drags from one place on the screen to another, like a hand does.
function Drag([double]$x, [double]$y, [double]$dx, [double]$dy) {
  Move-To $x $y
  Start-Sleep -Milliseconds 300
  Press
  foreach ($i in 1..12) { Move-To ($x + $dx * $i / 12) ($y + $dy * $i / 12) }
  Start-Sleep -Milliseconds 200
  Release
  Start-Sleep 1
}

foreach ($mode in "framed", "round") {
  $options = @("-Dpastaplayer.home=$PWD\try-home-$mode", "-Dpastaplayer.music=$PWD\songs")
  if ($mode -eq "round") { $options += "-Dpastaplayer.titlebar=round" }
  Start-Process $exe.FullName -ArgumentList $options -RedirectStandardError app.log -RedirectStandardOutput app-out.log
  Wait-Until "no window after a minute" 60 { App }
  if (-not (App)) { Get-Content app.log, app-out.log; throw "No window" }
  $id = (App).Id
  $window = (App).MainWindowHandle
  Start-Sleep 8
  [Win]::SetForegroundWindow($window) | Out-Null
  # Windows leaves room around its own frame to grab it by.
  $edge = if ($mode -eq "round") { 0 } else { 8 }
  Show-Place "opened"

  # The setup, which a new install opens with: all of it the first time, and skipped the second. Its
  # button is at the bottom right, and Skip setup at the bottom left.
  $r = Place
  Picture setup-0
  if ($mode -eq "framed") {
    foreach ($i in 1..6) {
      Move-To ($r.R - $edge - 131) ($r.B - $edge - 44)
      Start-Sleep -Milliseconds 300
      Press; Release
      Start-Sleep 4
      Picture "setup-$i"
    }
  } else {
    Move-To ($r.L + $edge + 90) ($r.B - $edge - 44)
    Start-Sleep -Milliseconds 300
    Press; Release
  }
  # The last page leaves by itself.
  Start-Sleep 9
  Picture home

  # Title bar.
  $a = Place
  Drag (($a.L + $a.R) / 2) ($a.T + 22) 40 30
  $b = Place
  Show-Place "dragged by 40,30:"
  if ([math]::Abs($b.L - $a.L - 40) -gt 12 -or [math]::Abs($b.T - $a.T - 30) -gt 12) { Problem "dragging the title bar doesn't move the window" }
  if (($b.R - $b.L) -ne ($a.R - $a.L)) { Problem "it changed size when it was moved" }
  Drag ($b.R - $(if ($edge) { 3 } else { 2 })) (($b.T + $b.B) / 2) -60 0
  $c = Place
  Show-Place "right edge pulled in by 60:"
  if ([math]::Abs($b.R - $c.R - 60) -gt 12) { Problem "pulling the edge doesn't resize the window" }
  foreach ($want in $true, $false) {
    $r = Place
    Move-To (($r.L + $r.R) / 2) ($r.T + 28)
    Press; Release; Press; Release
    Wait-Until "double-clicking the title bar: maximized should be $want" 5 { [Win]::IsZoomed($window) -eq $want }
    Start-Sleep 2
    Show-Place "maximized ${want}:"
    if ($want) { Picture maximized }
  }

  # A song, and the player.
  # Pulled in, the window has the narrow layout: Shuffle all is further down, and the tabs are at the bottom.
  Picture narrow
  Click 0.2 0.5
  Start-Sleep 4
  Picture playing
  Click 0.4 0.82
  Start-Sleep 5
  Picture player

  # The lyrics, with the whole screen, and back again.
  $r = Place
  Move-To ($r.R - $edge - 234) ($r.T + 26)
  Start-Sleep -Milliseconds 300
  Press; Release
  Start-Sleep 3
  Picture lyrics
  Move-To ($r.R - $edge - 308) ($r.T + 26)
  Start-Sleep -Milliseconds 300
  Press; Release
  Start-Sleep 6
  Picture full
  Show-Place "full screen lyrics"
  $f = Place
  if (($f.R - $f.L) -le ($r.R - $r.L)) { Problem "the lyrics don't fill the screen" }
  # Another app being used is no reason to go anywhere.
  $other = Start-Process notepad -PassThru
  Wait-Until "Notepad should get the focus" 15 { [Win]::GetForegroundWindow() -ne $window }
  Start-Sleep 3
  Picture unfocused
  Show-Place "full screen, with Notepad in front"
  if ([Win]::IsIconic($window)) { Problem "it minimizes itself when it loses focus" }
  Stop-Process -Id $other.Id -Force -ErrorAction SilentlyContinue
  Start-Sleep 1
  [Win]::SetForegroundWindow($window) | Out-Null
  Start-Sleep 1
  [Win]::keybd_event(0x1B, 0, 0, [IntPtr]::Zero)
  [Win]::keybd_event(0x1B, 0, 2, [IntPtr]::Zero)
  Start-Sleep 4
  Show-Place "back from full screen"
  Picture after
  $f = Place
  if ([math]::Abs(($f.R - $f.L) - ($r.R - $r.L)) -gt 4) { Problem "it doesn't go back to its size after full screen" }

  # Shift and the close button: to the tray.
  $r = Place
  Move-To ($r.R - $edge - 30) ($r.T + 26)
  [Win]::keybd_event(0x10, 0, 0, [IntPtr]::Zero)
  Start-Sleep -Milliseconds 500
  Picture shift
  Press; Release
  [Win]::keybd_event(0x10, 0, 2, [IntPtr]::Zero)
  Wait-Until "Shift and close should hide the window" 5 { -not [Win]::IsWindowVisible($window) }
  Start-Sleep 2
  Picture tray
  if (-not (Get-Process -Id $id -ErrorAction SilentlyContinue)) { Problem "Shift and close closed it" }
  # Opened again, the same one comes back.
  Start-Process $exe.FullName -ArgumentList $options -RedirectStandardError again.log -RedirectStandardOutput again-out.log
  Wait-Until "opening it again should bring the window back" 20 { [Win]::IsWindowVisible($window) }
  Start-Sleep 3
  if (@(Get-Process PastaPlayer -ErrorAction SilentlyContinue).Id | Where-Object { (Get-Process -Id $_).MainWindowHandle -ne 0 -and $_ -ne $id }) { Problem "there are two of them" }
  Picture back

  Get-Content app.log, app-out.log
  if (Select-String -Path app.log, app-out.log -Pattern "Exception in thread|keeps its title bar|JNA: Callback" -Quiet) { Problem "something went wrong in the app" }
  $r = Place
  Move-To ($r.R - $edge - 30) ($r.T + 26)
  Start-Sleep -Milliseconds 400
  Press; Release
  Wait-Until "the close button should close it" 10 { -not (Get-Process -Id $id -ErrorAction SilentlyContinue) }
  # Out of the way of the next, however this went.
  Stop-Process -Id $id -Force -ErrorAction SilentlyContinue
  Start-Sleep 2
}
if ($problems) { throw ($problems -join "; ") }
Write-Host "All fine"
