# Bridge between the bluesskyblockclues mod and the Spotify app, using Windows' media controls.
# It prints what's playing as one line of JSON, takes commands on its input, and ends when the input closes.
$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = New-Object System.Text.UTF8Encoding $false

Add-Type -AssemblyName System.Runtime.WindowsRuntime
$asTask = ([System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object {
    $_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1' })[0]
function Await($operation, $type) {
    $task = $asTask.MakeGenericMethod($type).Invoke($null, @($operation))
    if (-not $task.Wait(3000)) { throw 'Windows media controls did not answer' }
    $task.Result
}
$null = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager, Windows.Media.Control, ContentType = WindowsRuntime]
$null = [Windows.Media.MediaPlaybackAutoRepeatMode, Windows.Media, ContentType = WindowsRuntime]
$manager = Await ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager]::RequestAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager])

# Spotify's own slider in the Windows volume mixer
Add-Type @"
using System;
using System.Collections.Generic;
using System.Diagnostics;
using System.Runtime.InteropServices;

[ComImport, Guid("BCDE0395-E52F-467C-8E3D-C4579291692E")] class DeviceEnumeratorClass { }
[Guid("A95664D2-9614-4F35-A746-DE8DB63617E6"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
interface IDeviceEnumerator { [PreserveSig] int EnumAudioEndpoints(int flow, int state, out IDeviceCollection devices); }
[Guid("0BD7A1BE-7A1A-44DB-8397-CC5392387B5E"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
interface IDeviceCollection { [PreserveSig] int GetCount(out int count); [PreserveSig] int Item(int index, out IDevice device); }
[Guid("D666063F-1587-4E43-81F1-B948E807363F"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
interface IDevice { [PreserveSig] int Activate(ref Guid id, int context, IntPtr options, [MarshalAs(UnmanagedType.IUnknown)] out object result); }
[Guid("77AA99A0-1BD6-484F-8BC7-2C654C9A9B6F"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
interface ISessionManager {
    [PreserveSig] int GetAudioSessionControl(IntPtr id, int flags, IntPtr result);
    [PreserveSig] int GetSimpleAudioVolume(IntPtr id, int flags, IntPtr result);
    [PreserveSig] int GetSessionEnumerator(out ISessionEnumerator sessions);
}
[Guid("E2F5BB11-0570-40CA-ACDD-3AA01277DEE8"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
interface ISessionEnumerator { [PreserveSig] int GetCount(out int count); [PreserveSig] int GetSession(int index, [MarshalAs(UnmanagedType.IUnknown)] out object session); }
[Guid("BFB7FF88-7239-4FC9-8FA2-07C950BE9C6D"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
interface ISessionControl {
    [PreserveSig] int GetState(out int state);
    [PreserveSig] int GetDisplayName(IntPtr name);
    [PreserveSig] int SetDisplayName(IntPtr name, IntPtr context);
    [PreserveSig] int GetIconPath(IntPtr path);
    [PreserveSig] int SetIconPath(IntPtr path, IntPtr context);
    [PreserveSig] int GetGroupingParam(IntPtr group);
    [PreserveSig] int SetGroupingParam(IntPtr group, IntPtr context);
    [PreserveSig] int RegisterAudioSessionNotification(IntPtr events);
    [PreserveSig] int UnregisterAudioSessionNotification(IntPtr events);
    [PreserveSig] int GetSessionIdentifier(IntPtr id);
    [PreserveSig] int GetSessionInstanceIdentifier(IntPtr id);
    [PreserveSig] int GetProcessId(out uint process);
}
[Guid("87CE5498-68D6-44E5-9215-6DA47EF883D8"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
interface IVolume {
    [PreserveSig] int SetMasterVolume(float level, ref Guid context);
    [PreserveSig] int GetMasterVolume(out float level);
}

public static class SpotifyVolume {
    static List<IVolume> Sliders() {
        var found = new List<IVolume>();
        var ids = new HashSet<uint>();
        foreach (var p in Process.GetProcessesByName("Spotify")) ids.Add((uint)p.Id);
        IDeviceCollection devices;
        ((IDeviceEnumerator)new DeviceEnumeratorClass()).EnumAudioEndpoints(0, 1, out devices);
        int count;
        devices.GetCount(out count);
        for (int d = 0; d < count; d++) {
            IDevice device;
            devices.Item(d, out device);
            var id = typeof(ISessionManager).GUID;
            object manager;
            if (device.Activate(ref id, 23, IntPtr.Zero, out manager) != 0) continue;
            ISessionEnumerator sessions;
            ((ISessionManager)manager).GetSessionEnumerator(out sessions);
            int number;
            sessions.GetCount(out number);
            for (int i = 0; i < number; i++) {
                object session;
                sessions.GetSession(i, out session);
                uint process;
                ((ISessionControl)session).GetProcessId(out process);
                if (ids.Contains(process)) found.Add((IVolume)session);
            }
        }
        return found;
    }

    // 0 to 100, or -1 if Spotify has no sound open
    public static int Get() {
        foreach (var slider in Sliders()) {
            float level;
            if (slider.GetMasterVolume(out level) == 0) return (int)Math.Round(level * 100);
        }
        return -1;
    }

    public static void Set(int percent) {
        var context = Guid.Empty;
        foreach (var slider in Sliders()) slider.SetMasterVolume(Math.Max(0, Math.Min(100, percent)) / 100f, ref context);
    }
}
"@

function Spotify {
    $manager.GetSessions() | Where-Object { $_.SourceAppUserModelId -match 'Spotify' } | Select-Object -First 1
}

function Report {
    $session = Spotify
    if (-not $session) { [Console]::WriteLine('{"found":false}'); return }
    $info = $session.GetPlaybackInfo()
    $line = $session.GetTimelineProperties()
    $song = Await ($session.TryGetMediaPropertiesAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties])
    $playing = "$($info.PlaybackStatus)" -eq 'Playing'
    $position = $line.Position.TotalMilliseconds
    # Spotify only updates the position now and then, so count on from there
    if ($playing) { $position += ([DateTimeOffset]::Now - $line.LastUpdatedTime).TotalMilliseconds }
    $repeat = 0
    if ($null -ne $info.AutoRepeatMode) { $repeat = [int]$info.AutoRepeatMode }
    $state = @{
        found = $true; playing = $playing; shuffle = [bool]$info.IsShuffleActive; repeat = $repeat
        position = [long][Math]::Max(0, [Math]::Min($position, $line.EndTime.TotalMilliseconds))
        duration = [long]$line.EndTime.TotalMilliseconds
        title = "$($song.Title)"; artist = "$($song.Artist)"; volume = [SpotifyVolume]::Get()
    }
    [Console]::WriteLine(($state | ConvertTo-Json -Compress))
}

function Run($command) {
    $session = Spotify
    if (-not $session) { return }
    $name, $value = $command.Split(' ', 2)
    if ($name -eq 'volume') { [SpotifyVolume]::Set([int]$value); return }
    $operation = switch ($name) {
        'playpause' { $session.TryTogglePlayPauseAsync() }
        'next' { $session.TrySkipNextAsync() }
        'previous' { $session.TrySkipPreviousAsync() }
        'shuffle' { $session.TryChangeShuffleActiveAsync($value -eq 'true') }
        'repeat' { $session.TryChangeAutoRepeatModeAsync([Windows.Media.MediaPlaybackAutoRepeatMode][int]$value) }
        'seek' { $session.TryChangePlaybackPositionAsync([long]$value * 10000) }
    }
    if ($operation) { $null = Await $operation ([bool]) }
}

# Console.In would block here, so read the input stream directly
$stdin = New-Object System.IO.StreamReader ([Console]::OpenStandardInput())
$read = $stdin.ReadLineAsync()
$next = [DateTime]::MinValue
while ($true) {
    if ($read.Wait(100)) {
        $command = $read.Result
        if ($null -eq $command) { break }
        try { Run $command } catch { [Console]::WriteLine("command failed: $_") }
        $read = $stdin.ReadLineAsync()
        # Give Spotify a moment, then show the change
        $next = [DateTime]::Now.AddMilliseconds(300)
    }
    if ([DateTime]::Now -ge $next) {
        try { Report } catch { [Console]::WriteLine("report failed: $_") }
        $next = [DateTime]::Now.AddSeconds(1)
    }
}
