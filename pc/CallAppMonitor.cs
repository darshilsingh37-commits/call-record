using System.Diagnostics;
using Microsoft.Win32;
using NAudio.CoreAudioApi;
using NAudio.CoreAudioApi.Interfaces;

namespace CallRecordPC;

public sealed record ActiveMicSession(string AppName, string RawIdentifier);

public static class CallAppMonitor
{
    private const string MicConsentBase = @"Software\Microsoft\Windows\CurrentVersion\CapabilityAccessManager\ConsentStore\microphone";

    private static readonly (string Token, string FriendlyName)[] KnownCallApps =
    [
        ("whatsapp", "WhatsApp"),
        ("discord", "Discord"),
        ("telegram", "Telegram"),
        ("zoom", "Zoom"),
        ("teams", "Microsoft Teams"),
        ("ms-teams", "Microsoft Teams"),
        ("skype", "Skype"),
        ("slack", "Slack"),
        ("chrome", "Browser Call"),
        ("msedge", "Browser Call"),
        ("firefox", "Browser Call"),
        ("brave", "Browser Call"),
        ("opera", "Browser Call"),
        ("vivaldi", "Browser Call"),
        ("comet", "Browser Call"),
        ("webex", "Webex"),
    ];

    public static ActiveMicSession? DetectActiveCallApp(bool allAppsEnabled)
    {
        var active = new List<ActiveMicSession>();

        // 1. Primary: Inspect live WASAPI capture sessions across all active input devices.
        ScanWasapiCaptureSessions(active);

        // 2. Fallback: Inspect Windows microphone ConsentStore registry.
        ScanConsentKey(Path.Combine(MicConsentBase, "NonPackaged"), active);
        ScanConsentKey(MicConsentBase, active);

        foreach (var session in active)
        {
            if (!allAppsEnabled)
            {
                if (session.AppName.Equals("WhatsApp", StringComparison.OrdinalIgnoreCase))
                {
                    return session;
                }
                continue;
            }

            if (IsKnownCallApp(session.RawIdentifier))
            {
                return session;
            }
        }

        if (allAppsEnabled)
        {
            return active.FirstOrDefault(s =>
                !s.RawIdentifier.Contains("CallRecord-PC", StringComparison.OrdinalIgnoreCase) &&
                !s.AppName.Equals("Idle", StringComparison.OrdinalIgnoreCase));
        }

        return null;
    }

    private static void ScanWasapiCaptureSessions(List<ActiveMicSession> results)
    {
        try
        {
            using var enumerator = new MMDeviceEnumerator();
            var devices = enumerator.EnumerateAudioEndPoints(DataFlow.Capture, DeviceState.Active);
            foreach (var device in devices)
            {
                try
                {
                    var sessions = device.AudioSessionManager.Sessions;
                    for (int i = 0; i < sessions.Count; i++)
                    {
                        var session = sessions[i];
                        if (session.State != AudioSessionState.AudioSessionStateActive) continue;

                        var pid = (int)session.GetProcessID;
                        if (pid <= 0 || pid == Environment.ProcessId) continue;

                        string rawName;
                        try
                        {
                            using var proc = Process.GetProcessById(pid);
                            rawName = proc.ProcessName;
                        }
                        catch
                        {
                            rawName = session.GetSessionIdentifier ?? string.Empty;
                        }

                        if (string.IsNullOrWhiteSpace(rawName)) continue;
                        if (rawName.Contains("CallRecord-PC", StringComparison.OrdinalIgnoreCase)) continue;

                        results.Add(new ActiveMicSession(ResolveFriendlyName(rawName), rawName));
                    }
                }
                catch
                {
                    // Ignore per-device session enumeration errors.
                }
                finally
                {
                    device.Dispose();
                }
            }
        }
        catch
        {
            // Ignore WASAPI enumeration failure.
        }
    }

    private static void ScanConsentKey(string subKeyPath, List<ActiveMicSession> results)
    {
        try
        {
            using var baseKey = Registry.CurrentUser.OpenSubKey(subKeyPath);
            if (baseKey == null) return;

            foreach (var name in baseKey.GetSubKeyNames())
            {
                if (name.Equals("NonPackaged", StringComparison.OrdinalIgnoreCase)) continue;
                if (name.Contains("CallRecord-PC", StringComparison.OrdinalIgnoreCase)) continue;

                using var appKey = baseKey.OpenSubKey(name);
                if (appKey == null) continue;

                var start = ConvertToInt64(appKey.GetValue("LastUsedTimeStart"));
                var stop = ConvertToInt64(appKey.GetValue("LastUsedTimeStop"));
                if (start > 0 && (stop == 0 || start > stop))
                {
                    results.Add(new ActiveMicSession(ResolveFriendlyName(name), name));
                }
            }
        }
        catch
        {
            // Ignore registry access exceptions.
        }
    }

    private static long ConvertToInt64(object? value) =>
        value switch
        {
            long l => l,
            int i => i,
            ulong ul => unchecked((long)ul),
            _ => 0L,
        };

    private static bool IsKnownCallApp(string raw)
    {
        var lower = raw.ToLowerInvariant();
        return KnownCallApps.Any(k => lower.Contains(k.Token));
    }

    public static string ResolveFriendlyName(string raw)
    {
        var lower = raw.ToLowerInvariant();
        foreach (var (token, friendly) in KnownCallApps)
        {
            if (lower.Contains(token))
            {
                return friendly;
            }
        }

        var exeName = raw.Split('#', '\\', '/').LastOrDefault() ?? raw;
        if (exeName.EndsWith(".exe", StringComparison.OrdinalIgnoreCase))
        {
            exeName = exeName[..^4];
        }
        return string.IsNullOrWhiteSpace(exeName) ? "App Call" : exeName;
    }
}
