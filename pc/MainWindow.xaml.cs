using System.ComponentModel;
using System.Diagnostics;
using System.Drawing;
using System.Drawing.Drawing2D;
using System.Runtime.InteropServices;
using System.Windows;
using System.Windows.Interop;
using System.Windows.Media;
using System.Windows.Media.Imaging;
using System.Windows.Threading;
using NAudio.Wave;
using Brushes = System.Windows.Media.Brushes;
using Color = System.Windows.Media.Color;
using WinForms = System.Windows.Forms;

namespace CallRecordPC;

public sealed record RecordingViewItem(
    string FullPath,
    string DisplayTitle,
    string Subtitle,
    string FormatTag
);

public partial class MainWindow : Window
{
    private readonly AppSettings _settings;
    private readonly DualCallRecorder _recorder;
    private readonly WinForms.NotifyIcon _trayIcon;
    private readonly DispatcherTimer _timer;
    private readonly EventWaitHandle _showEvent;

    private WaveOutEvent? _waveOut;
    private AudioFileReader? _audioReader;
    private string? _playingPath;
    private bool _isSeeking;
    private bool _allowExit;
    private bool _manualSession;
    private int _micIdleTicks;
    private int _pollCounter;
    private bool _settingsInitialized;

    public MainWindow(bool startMinimized, EventWaitHandle showEvent)
    {
        _showEvent = showEvent;
        _settings = AppSettings.Load();
        StartupManager.Apply(_settings.AutostartEnabled);
        Directory.CreateDirectory(_settings.SaveFolder);

        InitializeComponent();

        var micIcon = CreateMicIcon(System.Drawing.Color.FromArgb(56, 189, 248));
        Icon = Imaging.CreateBitmapSourceFromHIcon(
            micIcon.Handle,
            Int32Rect.Empty,
            BitmapSizeOptions.FromEmptyOptions()
        );
        SourceInitialized += (_, _) => EnableDarkTitleBar();

        _recorder = new DualCallRecorder();
        _recorder.RecordingSaved += path => Dispatcher.Invoke(() =>
        {
            RefreshRecordings();
            DiagText.Text = $"Saved {Path.GetFileName(path)}";
            _trayIcon?.ShowBalloonTip(2500, "Call Record • made by darshil", $"Saved: {Path.GetFileName(path)}", WinForms.ToolTipIcon.Info);
        });
        _recorder.RecordingError += err => Dispatcher.Invoke(() => DiagText.Text = err);

        AutoRecordToggle.IsChecked = _settings.AutoRecordEnabled;
        AllAppsToggle.IsChecked = _settings.AllAppsEnabled;
        AutostartToggle.IsChecked = _settings.AutostartEnabled;
        FolderPathText.Text = _settings.SaveFolder;
        DeviceSummaryText.Text = DualCallRecorder.GetActiveAudioSummary();
        _settingsInitialized = true;

        var trayMenu = new WinForms.ContextMenuStrip();
        trayMenu.Items.Add("Open Call Record", null, (_, _) => Dispatcher.Invoke(ShowFromTray));
        trayMenu.Items.Add("Start / Stop Recording", null, (_, _) => Dispatcher.Invoke(ToggleManualRecording));
        trayMenu.Items.Add("Open Recordings Folder", null, (_, _) => Dispatcher.Invoke(OpenSaveFolder));
        trayMenu.Items.Add(new WinForms.ToolStripSeparator());
        trayMenu.Items.Add(new WinForms.ToolStripMenuItem("made by darshil") { Enabled = false });
        trayMenu.Items.Add("Exit", null, (_, _) => Dispatcher.Invoke(ExitApplication));

        _trayIcon = new WinForms.NotifyIcon
        {
            Icon = micIcon,
            Text = "Call Record • made by darshil",
            ContextMenuStrip = trayMenu,
            Visible = true,
        };
        _trayIcon.DoubleClick += (_, _) => Dispatcher.Invoke(ShowFromTray);

        _timer = new DispatcherTimer { Interval = TimeSpan.FromMilliseconds(120) };
        _timer.Tick += (_, _) => OnTick();
        _timer.Start();

        Task.Run(() =>
        {
            while (!_allowExit)
            {
                if (_showEvent.WaitOne(400) && !_allowExit)
                {
                    try { Dispatcher.Invoke(ShowFromTray); } catch { break; }
                }
            }
        });

        RefreshRecordings();

        if (startMinimized)
        {
            _trayIcon.ShowBalloonTip(2000, "Call Record • made by darshil", "Running in background tray.", WinForms.ToolTipIcon.Info);
        }
    }

    protected override void OnClosing(CancelEventArgs e)
    {
        if (!_allowExit)
        {
            e.Cancel = true;
            Hide();
            return;
        }
        _timer.Stop();
        StopInlinePlayer();
        _recorder.Dispose();
        _trayIcon.Visible = false;
        _trayIcon.Dispose();
        base.OnClosing(e);
    }

    private void ExitApplication()
    {
        _allowExit = true;
        Close();
        System.Windows.Application.Current.Shutdown();
    }

    private void ShowFromTray()
    {
        Show();
        if (WindowState == WindowState.Minimized)
        {
            WindowState = WindowState.Normal;
        }
        Activate();
    }

    private void OnTabRecordingsClick(object sender, RoutedEventArgs e) => SwitchTab(0);
    private void OnTabSettingsClick(object sender, RoutedEventArgs e) => SwitchTab(1);

    private void SwitchTab(int index)
    {
        RecordingsPage.Visibility = index == 0 ? Visibility.Visible : Visibility.Collapsed;
        SettingsPage.Visibility = index == 1 ? Visibility.Visible : Visibility.Collapsed;
        TabRecordingsBtn.Background = index == 0
            ? new SolidColorBrush(Color.FromRgb(37, 99, 235))
            : Brushes.Transparent;
        TabSettingsBtn.Background = index == 1
            ? new SolidColorBrush(Color.FromRgb(37, 99, 235))
            : Brushes.Transparent;

        if (index == 1)
        {
            DeviceSummaryText.Text = DualCallRecorder.GetActiveAudioSummary();
        }
    }

    private void OnRecordBtnClick(object sender, RoutedEventArgs e) => ToggleManualRecording();

    private void ToggleManualRecording()
    {
        if (_recorder.IsRecording)
        {
            _manualSession = false;
            _recorder.Stop();
        }
        else
        {
            _manualSession = true;
            _recorder.Start("Manual", _settings.SaveFolder);
        }
    }

    private void OnTick()
    {
        UpdatePlayerUiTick();

        if (_recorder.IsRecording)
        {
            var elapsed = DateTime.UtcNow - _recorder.StartedAtUtc;
            StatusDot.Fill = new SolidColorBrush(Color.FromRgb(248, 113, 113));
            StatusTitle.Text = $"Recording {_recorder.ActiveAppLabel}  •  {elapsed:mm\\:ss}";
            StatusSub.Text = $"Capturing System Audio + Mic → {_settings.SaveFolder}";
            RecordBtn.Content = "Stop Recording";
            RecordBtn.Background = new SolidColorBrush(Color.FromRgb(220, 38, 38));

            var parentWidth = (LevelFill.Parent as FrameworkElement)?.ActualWidth ?? 400;
            LevelFill.Width = Math.Max(0, parentWidth * _recorder.CurrentPeakLevel);
        }
        else
        {
            LevelFill.Width = 0;
            RecordBtn.Content = "Start Recording";
            RecordBtn.Background = new SolidColorBrush(Color.FromRgb(37, 99, 235));

            if (_settings.AutoRecordEnabled)
            {
                var mode = _settings.AllAppsEnabled ? "All Apps" : "WhatsApp Only";
                StatusDot.Fill = new SolidColorBrush(Color.FromRgb(74, 222, 128));
                StatusTitle.Text = $"Armed ({mode})";
                StatusSub.Text = "Waiting for Discord, WhatsApp, Zoom, Google Meet, or Telegram calls...";
            }
            else
            {
                StatusDot.Fill = new SolidColorBrush(Color.FromRgb(250, 204, 21));
                StatusTitle.Text = "Auto-Record Paused";
                StatusSub.Text = "Enable Auto-Record in Settings or click Start Recording manually.";
            }
        }

        _pollCounter++;
        if (_pollCounter % 8 != 0) return;

        if (_recorder.IsRecording)
        {
            if (!_manualSession)
            {
                var active = CallAppMonitor.DetectActiveCallApp(_settings.AllAppsEnabled);
                if (active == null)
                {
                    _micIdleTicks++;
                    if (_micIdleTicks >= 3)
                    {
                        _recorder.Stop();
                    }
                }
                else
                {
                    _micIdleTicks = 0;
                }
            }
        }
        else if (_settings.AutoRecordEnabled)
        {
            var activeCall = CallAppMonitor.DetectActiveCallApp(_settings.AllAppsEnabled);
            if (activeCall != null)
            {
                _manualSession = false;
                _micIdleTicks = 0;
                DiagText.Text = $"Detected active call: {activeCall.AppName}";
                _recorder.Start(activeCall.AppName, _settings.SaveFolder);
            }
        }
    }

    private void OnSettingChanged(object sender, RoutedEventArgs e)
    {
        if (!_settingsInitialized) return;
        _settings.AutoRecordEnabled = AutoRecordToggle.IsChecked == true;
        _settings.AllAppsEnabled = AllAppsToggle.IsChecked == true;
        _settings.AutostartEnabled = AutostartToggle.IsChecked == true;
        _settings.Save();
        StartupManager.Apply(_settings.AutostartEnabled);
    }

    private void OnChooseFolderClick(object sender, RoutedEventArgs e)
    {
        using var dialog = new WinForms.FolderBrowserDialog
        {
            Description = "Choose where to save call recordings",
            SelectedPath = _settings.SaveFolder,
        };
        if (dialog.ShowDialog() == WinForms.DialogResult.OK && !string.IsNullOrWhiteSpace(dialog.SelectedPath))
        {
            _settings.SaveFolder = dialog.SelectedPath;
            _settings.Save();
            FolderPathText.Text = _settings.SaveFolder;
            RefreshRecordings();
        }
    }

    private void OnOpenFolderClick(object sender, RoutedEventArgs e) => OpenSaveFolder();

    private void OpenSaveFolder()
    {
        Directory.CreateDirectory(_settings.SaveFolder);
        Process.Start(new ProcessStartInfo("explorer.exe", _settings.SaveFolder) { UseShellExecute = true });
    }

    private void OnRefreshClick(object sender, RoutedEventArgs e) => RefreshRecordings();

    private void RefreshRecordings()
    {
        var items = new List<RecordingViewItem>();
        if (Directory.Exists(_settings.SaveFolder))
        {
            var files = Directory.EnumerateFiles(_settings.SaveFolder)
                .Where(f => f.EndsWith(".m4a", StringComparison.OrdinalIgnoreCase) ||
                            f.EndsWith(".wav", StringComparison.OrdinalIgnoreCase))
                .Select(f => new FileInfo(f))
                .OrderByDescending(fi => fi.LastWriteTimeUtc);

            foreach (var fi in files)
            {
                var title = Path.GetFileNameWithoutExtension(fi.Name)
                    .Replace("_made_by_darshil", "", StringComparison.OrdinalIgnoreCase)
                    .Replace('_', ' ')
                    .Trim();
                var ext = fi.Extension.TrimStart('.').ToUpperInvariant();
                var sub = $"{fi.LastWriteTime:MMM dd, HH:mm}  •  {FormatSize(fi.Length)}";
                items.Add(new RecordingViewItem(fi.FullName, title, sub, ext));
            }
        }

        RecordingsListBox.ItemsSource = items;
        RecordingsHeader.Text = $"Saved Recordings ({items.Count})";
        EmptyText.Visibility = items.Count == 0 ? Visibility.Visible : Visibility.Collapsed;
    }

    private void OnRecordingSelectionChanged(object sender, System.Windows.Controls.SelectionChangedEventArgs e)
    {
        if (_playingPath == null && RecordingsListBox.SelectedItem is RecordingViewItem item)
        {
            PlayerTitle.Text = item.DisplayTitle;
        }
    }

    private void OnRecordingDoubleClick(object sender, System.Windows.Input.MouseButtonEventArgs e)
    {
        if (RecordingsListBox.SelectedItem is RecordingViewItem item)
        {
            PlayFile(item);
        }
    }

    private void OnItemPlayClick(object sender, RoutedEventArgs e)
    {
        if (sender is FrameworkElement { Tag: string path } &&
            RecordingsListBox.ItemsSource is IEnumerable<RecordingViewItem> items)
        {
            var match = items.FirstOrDefault(i => i.FullPath == path);
            if (match != null) PlayFile(match);
        }
    }

    private void OnItemDeleteClick(object sender, RoutedEventArgs e)
    {
        if (sender is not FrameworkElement { Tag: string path } || !File.Exists(path)) return;
        var name = Path.GetFileName(path);
        var res = System.Windows.MessageBox.Show(
            this,
            $"Delete {name}?",
            "Confirm Delete",
            MessageBoxButton.YesNo,
            MessageBoxImage.Warning
        );
        if (res == MessageBoxResult.Yes)
        {
            if (_playingPath == path) StopInlinePlayer();
            File.Delete(path);
            RefreshRecordings();
        }
    }

    private void OnPlayerToggleClick(object sender, RoutedEventArgs e)
    {
        if (_playingPath != null && _waveOut != null)
        {
            if (_waveOut.PlaybackState == PlaybackState.Playing)
            {
                _waveOut.Pause();
                PlayerPlayGlyph.Text = "▶";
            }
            else
            {
                _waveOut.Play();
                PlayerPlayGlyph.Text = "❚❚";
            }
            return;
        }

        var item = RecordingsListBox.SelectedItem as RecordingViewItem
            ?? (RecordingsListBox.ItemsSource as IEnumerable<RecordingViewItem>)?.FirstOrDefault();
        if (item != null) PlayFile(item);
    }

    private void PlayFile(RecordingViewItem item)
    {
        if (_playingPath == item.FullPath && _waveOut != null)
        {
            OnPlayerToggleClick(this, new RoutedEventArgs());
            return;
        }

        StopInlinePlayer();
        try
        {
            _audioReader = new AudioFileReader(item.FullPath);
            _waveOut = new WaveOutEvent();
            _waveOut.Init(_audioReader);
            _waveOut.PlaybackStopped += (_, _) => Dispatcher.Invoke(() => PlayerPlayGlyph.Text = "▶");
            _playingPath = item.FullPath;
            PlayerTitle.Text = item.DisplayTitle;
            PlayerSlider.Maximum = Math.Max(1, _audioReader.TotalTime.TotalSeconds);
            PlayerSlider.Value = 0;
            _waveOut.Play();
            PlayerPlayGlyph.Text = "❚❚";
        }
        catch (Exception ex)
        {
            StopInlinePlayer();
            DiagText.Text = $"Playback error: {ex.Message}";
        }
    }

    private void OnSliderMouseDown(object sender, System.Windows.Input.MouseButtonEventArgs e) => _isSeeking = true;

    private void OnSliderMouseUp(object sender, System.Windows.Input.MouseButtonEventArgs e)
    {
        _isSeeking = false;
        if (_audioReader != null)
        {
            _audioReader.CurrentTime = TimeSpan.FromSeconds(
                Math.Clamp(PlayerSlider.Value, 0, _audioReader.TotalTime.TotalSeconds)
            );
        }
    }

    private void UpdatePlayerUiTick()
    {
        if (_audioReader == null || _waveOut == null) return;
        var cur = _audioReader.CurrentTime;
        var tot = _audioReader.TotalTime;
        PlayerTimeText.Text = $"{cur:mm\\:ss} / {tot:mm\\:ss}";
        if (!_isSeeking)
        {
            PlayerSlider.Value = Math.Clamp(cur.TotalSeconds, PlayerSlider.Minimum, PlayerSlider.Maximum);
        }
    }

    private void StopInlinePlayer()
    {
        _playingPath = null;
        try { _waveOut?.Stop(); } catch { /* ignore */ }
        _waveOut?.Dispose();
        _audioReader?.Dispose();
        _waveOut = null;
        _audioReader = null;
        PlayerPlayGlyph.Text = "▶";
        PlayerTimeText.Text = "00:00 / 00:00";
        PlayerSlider.Value = 0;
    }

    private void EnableDarkTitleBar()
    {
        try
        {
            var hwnd = new WindowInteropHelper(this).Handle;
            if (hwnd == IntPtr.Zero) return;
            int dark = 1;
            DwmSetWindowAttribute(hwnd, 20, ref dark, sizeof(int));
            int captionColor = 0x00170F0B; // BGR for #0B0F17
            DwmSetWindowAttribute(hwnd, 35, ref captionColor, sizeof(int));
        }
        catch
        {
            // Ignore on older Windows builds.
        }
    }

    [DllImport("dwmapi.dll")]
    private static extern int DwmSetWindowAttribute(IntPtr hwnd, int attr, ref int attrValue, int attrSize);

    private static string FormatSize(long bytes)
    {
        double kb = bytes / 1024.0;
        return kb < 1024.0 ? $"{kb:0} KB" : $"{kb / 1024.0:0.0} MB";
    }

    private static Icon CreateMicIcon(System.Drawing.Color accent)
    {
        using var bmp = new Bitmap(32, 32);
        using var g = Graphics.FromImage(bmp);
        g.SmoothingMode = SmoothingMode.AntiAlias;
        g.Clear(System.Drawing.Color.Transparent);
        using var bgBrush = new SolidBrush(System.Drawing.Color.FromArgb(24, 28, 36));
        g.FillEllipse(bgBrush, 1, 1, 30, 30);
        using var pen = new System.Drawing.Pen(accent, 2.5f);
        using var fill = new SolidBrush(accent);
        using var path = new GraphicsPath();
        path.AddArc(12, 6, 8, 8, 180, 180);
        path.AddArc(12, 10, 8, 8, 0, 180);
        path.CloseFigure();
        g.FillPath(fill, path);
        g.DrawArc(pen, 9, 10, 14, 11, 0, 180);
        g.DrawLine(pen, 16, 21, 16, 26);
        g.DrawLine(pen, 12, 26, 20, 26);
        return System.Drawing.Icon.FromHandle(bmp.GetHicon());
    }
}
