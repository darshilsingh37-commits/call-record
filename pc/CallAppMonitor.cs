using Microsoft.Win32;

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
        ("webex", "Webex"),
    ];

    public static ActiveMicSession? DetectActiveCallApp(bool allAppsEnabled)
    {
        var active = new List<ActiveMicSession>();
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

        // If All Apps is enabled and another unlisted app is actively using the mic, still allow detection
        // except self-process.
        if (allAppsEnabled)
        {
            return active.FirstOrDefault(s =>
                !s.RawIdentifier.Contains("CallRecord-PC", StringComparison.OrdinalIgnoreCase));
        }

        return null;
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

                var startObj = appKey.GetValue("LastUsedTimeStart");
                var stopObj = appKey.GetValue("LastUsedTimeStop");
                if (startObj is long start && start > 0 && stopObj is long stop && stop == 0)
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
