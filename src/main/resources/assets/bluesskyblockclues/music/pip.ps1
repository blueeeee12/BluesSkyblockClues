# Picture in picture for the bluesskyblockclues mod: opens a site in a small window of your own browser and
# keeps it on top of the game. Commands come in on its input; it ends when the input closes.
$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = New-Object System.Text.UTF8Encoding $false

Add-Type -AssemblyName System.Windows.Forms
Add-Type -AssemblyName System.Runtime.WindowsRuntime
Add-Type @"
using System;
using System.Collections.Generic;
using System.Runtime.InteropServices;
using System.Text;
public static class PipWindows {
    delegate bool EnumProc(IntPtr window, IntPtr extra);
    [DllImport("user32.dll")] static extern bool EnumWindows(EnumProc each, IntPtr extra);
    [DllImport("user32.dll")] static extern bool IsWindowVisible(IntPtr window);
    [DllImport("user32.dll", CharSet = CharSet.Unicode)] static extern int GetClassName(IntPtr window, StringBuilder name, int max);
    [DllImport("user32.dll")] public static extern uint GetWindowThreadProcessId(IntPtr window, out uint process);
    [DllImport("user32.dll")] public static extern bool IsWindow(IntPtr window);
    [DllImport("user32.dll")] public static extern bool IsIconic(IntPtr window);
    [DllImport("user32.dll")] public static extern bool ShowWindow(IntPtr window, int how);
    [DllImport("user32.dll")] public static extern bool SetWindowPos(IntPtr window, IntPtr after, int x, int y, int width, int height, uint flags);
    [DllImport("user32.dll")] public static extern int GetWindowLong(IntPtr window, int index);
    [DllImport("user32.dll")] public static extern bool PostMessage(IntPtr window, uint message, IntPtr w, IntPtr l);
    [DllImport("user32.dll")] public static extern bool SetProcessDPIAware();

    // Every visible browser window
    public static IntPtr[] Browsers() {
        var found = new List<IntPtr>();
        EnumWindows((window, extra) => {
            var name = new StringBuilder(64);
            GetClassName(window, name, 64);
            string kind = name.ToString();
            if (IsWindowVisible(window) && (kind == "Chrome_WidgetWin_1" || kind == "MozillaWindowClass")) found.Add(window);
            return true;
        }, IntPtr.Zero);
        return found.ToArray();
    }
}
"@
$null = [PipWindows]::SetProcessDPIAware()

$TOPMOST = [IntPtr](-1)
$NOT_TOPMOST = [IntPtr](-2)
$window = [IntPtr]::Zero

function BrowserPath($choice) {
    # The mod sends your own browser first
    if ($script:own -and (Test-Path $script:own)) { return $script:own }
    $folders = @($env:ProgramFiles, ${env:ProgramFiles(x86)}, $env:LOCALAPPDATA)
    $find = { param($tail) $folders | ForEach-Object { "$_\$tail" } | Where-Object { Test-Path $_ } }
    $firefox = @(& $find 'Mozilla Firefox\firefox.exe')
    $brave = @(& $find 'BraveSoftware\Brave-Browser\Application\brave.exe')
    $chrome = @(& $find 'Google\Chrome\Application\chrome.exe')
    $edge = @(& $find 'Microsoft\Edge\Application\msedge.exe')
    $order = switch ($choice) { '1' { $firefox } '2' { $brave } '3' { $chrome } '4' { $edge }
        default { $firefox + $brave + $chrome + $edge } }
    $order | Select-Object -First 1
}

function Open-Windows($process) {
    [PipWindows]::Browsers() | Where-Object {
        $id = [uint32]0
        $null = [PipWindows]::GetWindowThreadProcessId($_, [ref]$id)
        (Get-Process -Id $id -ErrorAction SilentlyContinue).ProcessName -eq $process
    }
}

function Place($size, $corner) {
    $area = [System.Windows.Forms.Screen]::PrimaryScreen.WorkingArea
    # 16:9 with room for the title bar, scaled to the screen
    $share = @(0.22, 0.30, 0.42)[[int]$size]
    $width = [int]($area.Width * $share)
    $height = [int]($width * 9 / 16) + 32
    $x = if ([int]$corner % 2 -eq 1) { $area.Right - $width - 12 } else { $area.Left + 12 }
    $y = if ([int]$corner -ge 2) { $area.Bottom - $height - 12 } else { $area.Top + 12 }
    $null = [PipWindows]::ShowWindow($window, 9)
    # Without taking the focus away from the game
    $null = [PipWindows]::SetWindowPos($window, $TOPMOST, $x, $y, $width, $height, 0x0050)
}

function Alive { $script:window -ne [IntPtr]::Zero -and [PipWindows]::IsWindow($script:window) }

function Close-Video {
    if (Alive) { $null = [PipWindows]::PostMessage($window, 0x0010, [IntPtr]::Zero, [IntPtr]::Zero) }
    $script:window = [IntPtr]::Zero
}

function Open-Video($choice, $size, $corner, $url) {
    $path = BrowserPath $choice
    if (-not $path) { [Console]::WriteLine('failed that browser is not installed'); return }
    Close-Video
    $process = [IO.Path]::GetFileNameWithoutExtension($path)
    $before = @(Open-Windows $process)
    # Firefox has no window without toolbars, the others do
    $arguments = if ($process -eq 'firefox') { '-new-window', $url } else { "--app=$url", '--new-window' }
    Start-Process -FilePath $path -ArgumentList $arguments
    for ($i = 0; $i -lt 100; $i++) {
        Start-Sleep -Milliseconds 100
        $new = @(Open-Windows $process | Where-Object { $before -notcontains $_ })
        if ($new.Count -gt 0) {
            $script:window = $new[0]
            # The browser places its own window just after making it, so go after that
            Start-Sleep -Milliseconds 700
            Place $size $corner
            $pinned = ([PipWindows]::GetWindowLong($window, -20) -band 8) -ne 0
            [Console]::WriteLine("opened $process pinned=$pinned")
            return
        }
    }
    [Console]::WriteLine('failed the browser window did not appear')
}

function PlayPause {
    $asTask = ([System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object {
        $_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1' })[0]
    function Await($operation, $type) {
        $task = $asTask.MakeGenericMethod($type).Invoke($null, @($operation))
        $null = $task.Wait(3000)
        $task.Result
    }
    $null = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager, Windows.Media.Control, ContentType = WindowsRuntime]
    $manager = Await ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager]::RequestAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager])
    $session = $manager.GetSessions() | Where-Object { $_.SourceAppUserModelId -notmatch 'Spotify' } | Select-Object -First 1
    if ($session) { $null = Await ($session.TryTogglePlayPauseAsync()) ([bool]) }
}

function Run($line) {
    $name, $rest = $line.Split(' ', 2)
    switch ($name) {
        'browser' { $script:own = $rest }
        'open' { $choice, $size, $corner, $url = $rest.Split(' ', 4); Open-Video $choice $size $corner $url }
        'place' { if (Alive) { $size, $corner = $rest.Split(' '); Place $size $corner } }
        'toggle' {
            if (Alive) {
                if ([PipWindows]::IsIconic($window)) {
                    $null = [PipWindows]::ShowWindow($window, 4)
                    $null = [PipWindows]::SetWindowPos($window, $TOPMOST, 0, 0, 0, 0, 0x0013)
                } else { $null = [PipWindows]::ShowWindow($window, 7) }
            }
        }
        'playpause' { PlayPause }
        'close' { Close-Video; [Console]::WriteLine('closed') }
    }
}

# Console.In would block here, so read the input stream directly
$stdin = New-Object System.IO.StreamReader ([Console]::OpenStandardInput())
$read = $stdin.ReadLineAsync()
while ($true) {
    if ($read.Wait(500)) {
        if ($null -eq $read.Result) { break }
        try { Run $read.Result } catch { [Console]::WriteLine("failed $_") }
        $read = $stdin.ReadLineAsync()
    }
    if ($window -ne [IntPtr]::Zero -and -not (Alive)) {
        $window = [IntPtr]::Zero
        [Console]::WriteLine('closed')
    }
}
# The game is closing: leave the video open, but stop holding it on top
if (Alive) { $null = [PipWindows]::SetWindowPos($window, $NOT_TOPMOST, 0, 0, 0, 0, 0x0013) }
