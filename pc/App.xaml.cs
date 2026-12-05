using System.Windows;

namespace CallRecordPC;

public partial class App : System.Windows.Application
{
    private Mutex? _mutex;
    private EventWaitHandle? _showEvent;

    protected override void OnStartup(StartupEventArgs e)
    {
        _showEvent = new EventWaitHandle(false, EventResetMode.AutoReset, "CallRecordPC_Darshil_ShowEvent");
        _mutex = new Mutex(true, "CallRecordPC_Darshil_SingleInstance", out var createdNew);
        if (!createdNew)
        {
            _showEvent.Set();
            Shutdown();
            return;
        }

        base.OnStartup(e);
        var startMinimized = e.Args.Any(a => a.Equals("--minimized", StringComparison.OrdinalIgnoreCase));
        var win = new MainWindow(startMinimized, _showEvent);
        MainWindow = win;
        if (!startMinimized)
        {
            win.Show();
        }
    }

    protected override void OnExit(ExitEventArgs e)
    {
        _mutex?.Dispose();
        _showEvent?.Dispose();
        base.OnExit(e);
    }
}
