# Elpis Client : fait le lien entre Spotify (application Windows) et le widget en jeu.
# Lit ce que Windows sait deja du lecteur (titre, artiste, pochette, position) : aucun compte, aucun mot de passe.
# Sortie : une ligne JSON deux fois par seconde. Entree : toggle, next, prev, vol 0-100, seek ms, quit.
# Uniquement de l'ASCII ici : Windows PowerShell lit mal les accents d'un fichier sans BOM.
$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'

$out = New-Object System.IO.StreamWriter([Console]::OpenStandardOutput(), (New-Object System.Text.UTF8Encoding($false)))
$out.AutoFlush = $true
$in = New-Object System.IO.StreamReader([Console]::OpenStandardInput())
$script:lastError = ''

function Write-Problem($where, $e) {
    $text = "$where : $($e.Exception.Message)"
    if ($text -ne $script:lastError) {
        $script:lastError = $text
        [Console]::Error.WriteLine($text)
    }
}

# ---------- Volume de Spotify dans le melangeur de Windows ----------

Add-Type -IgnoreWarnings -TypeDefinition @'
using System;
using System.Diagnostics;
using System.Runtime.InteropServices;

namespace Elpis {
    [ComImport, Guid("BCDE0395-E52F-467C-8E3D-C4579291692E")]
    class DeviceEnumerator { }

    [ComImport, Guid("A95664D2-9614-4F35-A746-DE8DB63617E6"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
    interface IMMDeviceEnumerator {
        [PreserveSig] int EnumAudioEndpoints(int flow, int mask, out IMMDeviceCollection devices);
    }

    [ComImport, Guid("0BD7A1BE-7A1A-44DB-8397-CC5392387B5E"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
    interface IMMDeviceCollection {
        [PreserveSig] int GetCount(out uint count);
        [PreserveSig] int Item(uint index, out IMMDevice device);
    }

    [ComImport, Guid("D666063F-1587-4E43-81F1-B948E807363F"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
    interface IMMDevice {
        [PreserveSig] int Activate(ref Guid iid, int context, IntPtr options, [MarshalAs(UnmanagedType.IUnknown)] out object result);
    }

    [ComImport, Guid("77AA99A0-1BD6-484F-8BC7-2C654C9A9B6F"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
    interface IAudioSessionManager2 {
        [PreserveSig] int GetAudioSessionControl(IntPtr id, int flags, IntPtr result);
        [PreserveSig] int GetSimpleAudioVolume(IntPtr id, int flags, IntPtr result);
        [PreserveSig] int GetSessionEnumerator(out IAudioSessionEnumerator sessions);
    }

    [ComImport, Guid("E2F5BB11-0570-40CA-ACDD-3AA01277DEE8"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
    interface IAudioSessionEnumerator {
        [PreserveSig] int GetCount(out int count);
        [PreserveSig] int GetSession(int index, out IAudioSessionControl2 session);
    }

    [ComImport, Guid("BFB7FF88-7239-4FC9-8FA2-07C950BE9C6D"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
    interface IAudioSessionControl2 {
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
        [PreserveSig] int GetProcessId(out uint pid);
    }

    [ComImport, Guid("87CE5498-68D6-44E5-9215-6DA47EF883D8"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
    interface ISimpleAudioVolume {
        [PreserveSig] int SetMasterVolume(float level, ref Guid context);
        [PreserveSig] int GetMasterVolume(out float level);
        [PreserveSig] int SetMute([MarshalAs(UnmanagedType.Bool)] bool mute, ref Guid context);
        [PreserveSig] int GetMute([MarshalAs(UnmanagedType.Bool)] out bool mute);
    }

    public static class Mixer {
        // Regle le volume si level >= 0. Renvoie le volume actuel (0 a 100), ou -1 si Spotify n'emet aucun son.
        public static int Volume(int level) {
            int found = -1;
            Guid none = Guid.Empty;
            IMMDeviceCollection devices;
            uint devicesCount;
            IMMDeviceEnumerator all = (IMMDeviceEnumerator) new DeviceEnumerator();
            if (all.EnumAudioEndpoints(0, 1, out devices) != 0 || devices.GetCount(out devicesCount) != 0) return found;
            for (uint d = 0; d < devicesCount; d++) {
                IMMDevice device;
                object raw;
                IAudioSessionEnumerator sessions;
                int count;
                Guid iid = typeof(IAudioSessionManager2).GUID;
                if (devices.Item(d, out device) != 0 || device.Activate(ref iid, 23, IntPtr.Zero, out raw) != 0) continue;
                if (((IAudioSessionManager2) raw).GetSessionEnumerator(out sessions) != 0 || sessions.GetCount(out count) != 0) continue;
                for (int i = 0; i < count; i++) {
                    IAudioSessionControl2 session;
                    uint pid;
                    if (sessions.GetSession(i, out session) != 0 || session.GetProcessId(out pid) != 0 || !IsSpotify(pid)) continue;
                    ISimpleAudioVolume volume = (ISimpleAudioVolume) session;
                    if (level >= 0) {
                        volume.SetMasterVolume(Math.Min(100, level) / 100f, ref none);
                        if (level > 0) volume.SetMute(false, ref none);
                    }
                    float now;
                    bool mute;
                    if (volume.GetMasterVolume(out now) != 0) continue;
                    volume.GetMute(out mute);
                    found = Math.Max(found, mute ? 0 : (int) Math.Round(now * 100));
                }
            }
            return found;
        }

        static bool IsSpotify(uint pid) {
            if (pid == 0) return false;
            try {
                using (Process p = Process.GetProcessById((int) pid)) {
                    return p.ProcessName.Equals("Spotify", StringComparison.OrdinalIgnoreCase);
                }
            } catch (Exception) {
                return false; // le programme vient de se fermer
            }
        }
    }
}
'@

# ---------- Lecteur multimedia de Windows ----------

#region windows
Add-Type -AssemblyName System.Runtime.WindowsRuntime
$managerType = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager, Windows.Media.Control, ContentType = WindowsRuntime]
$propsType = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties, Windows.Media.Control, ContentType = WindowsRuntime]
$streamType = [Windows.Storage.Streams.IRandomAccessStreamWithContentType, Windows.Storage.Streams, ContentType = WindowsRuntime]
$openRead = [Windows.Storage.Streams.IRandomAccessStreamReference, Windows.Storage.Streams, ContentType = WindowsRuntime].GetMethod('OpenReadAsync')
$asStream = [System.IO.WindowsRuntimeStreamExtensions].GetMethod('AsStreamForRead', [Type[]] @([Windows.Storage.Streams.IInputStream, Windows.Storage.Streams, ContentType = WindowsRuntime]))
$asTask = @([System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object {
        $_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1'
    })[0]

function Wait-Result($operation, $type) {
    $t = $asTask.MakeGenericMethod($type).Invoke($null, @($operation))
    if (-not $t.Wait(4000)) { throw 'Windows ne repond pas' }
    return $t.Result
}

function Get-Manager {
    return Wait-Result ($managerType::RequestAsync()) $managerType
}

function Get-Cover($props) {
    if ($null -eq $props.Thumbnail) { return '' }
    $source = Wait-Result ($openRead.Invoke($props.Thumbnail, $null)) $streamType
    $stream = $asStream.Invoke($null, @($source))
    $memory = New-Object System.IO.MemoryStream
    try {
        $stream.CopyTo($memory)
        return [Convert]::ToBase64String($memory.ToArray())
    } finally {
        $stream.Dispose()
        $memory.Dispose()
    }
}
#endregion

function Find-Spotify {
    if ($null -eq $script:manager) { $script:manager = Get-Manager }
    foreach ($s in $script:manager.GetSessions()) {
        if ($s.SourceAppUserModelId -match 'spotify') { return $s }
    }
    return $null
}

function Send($data) {
    $out.WriteLine((ConvertTo-Json -InputObject $data -Compress))
}

function Invoke-Order($line) {
    $name, $value = $line.Trim() -split ' ', 2
    if ($name -eq 'vol') {
        $script:volume = [Elpis.Mixer]::Volume([int] $value)
        return
    }
    $s = Find-Spotify
    if ($null -eq $s) { return }
    switch ($name) {
        'toggle' { $null = Wait-Result ($s.TryTogglePlayPauseAsync()) ([bool]) }
        'next' { $null = Wait-Result ($s.TrySkipNextAsync()) ([bool]) }
        'prev' { $null = Wait-Result ($s.TrySkipPreviousAsync()) ([bool]) }
        'seek' { $null = Wait-Result ($s.TryChangePlaybackPositionAsync([long] $value * 10000)) ([bool]) }
    }
}

function Send-State {
    $s = Find-Spotify
    if ($null -eq $s) {
        Send @{ on = $false }
        return
    }
    $props = Wait-Result ($s.TryGetMediaPropertiesAsync()) $propsType
    $playing = [int] $s.GetPlaybackInfo().PlaybackStatus -eq 4
    $time = $s.GetTimelineProperties()
    $length = $time.EndTime.TotalMilliseconds
    $position = $time.Position.TotalMilliseconds
    if ($playing -and $time.LastUpdatedTime.Year -gt 2000) {
        # Spotify ne donne sa position que de temps en temps : on ajoute le temps passe depuis
        $position += [Math]::Max(0, ([DateTimeOffset]::UtcNow - $time.LastUpdatedTime).TotalMilliseconds)
    }
    Send ([ordered]@{
            on = $true; title = [string] $props.Title; artist = [string] $props.Artist; playing = $playing
            pos = [long] [Math]::Min($position, $length); dur = [long] $length; vol = $script:volume
        })

    # La pochette arrive parfois un peu apres le titre : on regarde plusieurs fois
    $track = "$($props.Title)|$($props.Artist)|$($props.AlbumTitle)"
    if ($track -ne $script:track) {
        $script:track = $track
        $script:tries = 6
    }
    if ($script:tries -gt 0) {
        $script:tries--
        $data = ''
        try { $data = Get-Cover $props } catch { Write-Problem 'Pochette' $_ }
        if ($data -ne $script:cover -and ($data -ne '' -or $script:tries -eq 0)) {
            $script:cover = $data
            Send @{ cover = $data }
        }
    }
}

$script:manager = $null
$script:track = $null
$script:cover = ''
$script:tries = 0
$script:volume = -1
$turn = 0
$read = $in.ReadLineAsync()

while ($true) {
    $wait = 500
    while ($read.Wait($wait)) {
        $line = $read.Result
        if ($null -eq $line -or $line -eq 'quit') { exit 0 } # le jeu est ferme
        try { Invoke-Order $line } catch { Write-Problem "Commande $line" $_ }
        $read = $in.ReadLineAsync()
        $wait = 0
    }
    try {
        if ($turn++ % 3 -eq 0) { $script:volume = [Elpis.Mixer]::Volume(-1) }
    } catch {
        Write-Problem 'Volume' $_
    }
    try {
        Send-State
    } catch {
        Write-Problem 'Lecteur' $_
        $script:manager = $null
        Send @{ on = $false }
    }
}
