namespace CallRecordPC;

internal static class Program
{
    [STAThread]
    private static void Main(string[] args)
    {
        using var showEvent = new EventWaitHandle(false, EventResetMode.AutoReset, "CallRecordPC_Darshil_ShowEvent");
        using var mutex = new Mutex(true, "CallRecordPC_Darshil_SingleInstance", out var createdNew);
        if (!createdNew)
        {
            // Signal the already-running instance to show its window.
            showEvent.Set();
            return;
        }

        ApplicationConfiguration.Initialize();
        var startMinimized = args.Any(a => a.Equals("--minimized", StringComparison.OrdinalIgnoreCase));
        Application.Run(new MainForm(startMinimized, showEvent));
    }
}
