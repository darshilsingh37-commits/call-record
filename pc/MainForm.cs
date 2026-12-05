using System.Diagnostics;
using System.Drawing;
using System.Drawing.Drawing2D;

namespace CallRecordPC;

public sealed class MainForm : Form
{
    private readonly AppSettings _settings;
    private readonly DualCallRecorder _recorder;
    private readonly NotifyIcon _trayIcon;
    private readonly System.Windows.Forms.Timer _pollTimer;
    private readonly EventWaitHandle _showEvent;

    private Label _statusBadge = null!;
    private Label _statusDetail = null!;
    private Label _folderLabel = null!;
    private Label _diagLabel = null!;
    private Button _recordButton = null!;
    private CheckBox _autoRecordCheck = null!;
    private CheckBox _allAppsCheck = null!;
    private CheckBox _autostartCheck = null!;
    private ListView _recordingsView = null!;

    private bool _allowExit;
    private bool _manualSession;
    private int _micIdleTicks;

    public MainForm(bool startMinimized, EventWaitHandle showEvent)
    {
        _showEvent = showEvent;
        _settings = AppSettings.Load();
        StartupManager.Apply(_settings.AutostartEnabled);
        Directory.CreateDirectory(_settings.SaveFolder);

        _recorder = new DualCallRecorder();
        _recorder.RecordingSaved += path => BeginInvoke(() =>
        {
            RefreshRecordings();
            _diagLabel.Text = $"Saved: {Path.GetFileName(path)}";
            _trayIcon?.ShowBalloonTip(2500, "Call Record • made by darshil", $"Saved: {Path.GetFileName(path)}", ToolTipIcon.Info);
        });
        _recorder.RecordingError += err => BeginInvoke(() =>
        {
            _diagLabel.Text = err;
        });

        Text = "Call Record • made by darshil";
        Size = new Size(680, 680);
        MinimumSize = new Size(580, 560);
        StartPosition = FormStartPosition.CenterScreen;
        BackColor = Color.FromArgb(15, 17, 21);
        ForeColor = Color.FromArgb(241, 245, 249);
        Font = new Font("Segoe UI", 9.5F);
        Icon = CreateMicIcon(Color.FromArgb(56, 189, 248));

        var root = new TableLayoutPanel
        {
            Dock = DockStyle.Fill,
            Padding = new Padding(20),
            RowCount = 6,
            ColumnCount = 1,
        };
        root.RowStyles.Add(new RowStyle(SizeType.AutoSize));
        root.RowStyles.Add(new RowStyle(SizeType.AutoSize));
        root.RowStyles.Add(new RowStyle(SizeType.AutoSize));
        root.RowStyles.Add(new RowStyle(SizeType.AutoSize));
        root.RowStyles.Add(new RowStyle(SizeType.Percent, 100));
        root.RowStyles.Add(new RowStyle(SizeType.AutoSize));

        // 1. Header
        var headerPanel = new Panel { Dock = DockStyle.Top, Height = 52, Margin = new Padding(0, 0, 0, 12) };
        var titleLbl = new Label
        {
            Text = "Call Record",
            Font = new Font("Segoe UI Semibold", 17F),
            AutoSize = true,
            Location = new Point(0, 0),
        };
        var subTitleLbl = new Label
        {
            Text = "Windows Dual-Audio Call Recorder (Discord, WhatsApp, Zoom, Meet, Telegram)  •  made by darshil",
            Font = new Font("Segoe UI", 9F),
            ForeColor = Color.FromArgb(148, 163, 184),
            AutoSize = true,
            Location = new Point(2, 30),
        };
        headerPanel.Controls.Add(titleLbl);
        headerPanel.Controls.Add(subTitleLbl);

        // 2. Hero Status Card
        var statusCard = new Panel
        {
            Dock = DockStyle.Top,
            Height = 92,
            BackColor = Color.FromArgb(24, 28, 36),
            Padding = new Padding(16),
            Margin = new Padding(0, 0, 0, 12),
        };
        _statusBadge = new Label
        {
            Text = "ARMED IN BACKGROUND",
            Font = new Font("Segoe UI Semibold", 11F),
            ForeColor = Color.FromArgb(74, 222, 128),
            AutoSize = true,
            Location = new Point(16, 14),
        };
        _statusDetail = new Label
        {
            Text = "System + Mic capture ready. Waiting for active call...",
            Font = new Font("Segoe UI", 9.5F),
            ForeColor = Color.FromArgb(203, 213, 225),
            AutoSize = true,
            Location = new Point(16, 42),
        };
        _recordButton = new Button
        {
            Text = "Start Recording",
            Size = new Size(160, 40),
            Anchor = AnchorStyles.Top | AnchorStyles.Right,
            Location = new Point(statusCard.Width - 178, 25),
            FlatStyle = FlatStyle.Flat,
            BackColor = Color.FromArgb(37, 99, 235),
            ForeColor = Color.White,
            Font = new Font("Segoe UI Semibold", 9.5F),
            Cursor = Cursors.Hand,
        };
        _recordButton.FlatAppearance.BorderSize = 0;
        _recordButton.Click += (_, _) => ToggleManualRecording();
        statusCard.Controls.Add(_statusBadge);
        statusCard.Controls.Add(_statusDetail);
        statusCard.Controls.Add(_recordButton);

        // 3. Settings Card
        var settingsCard = new Panel
        {
            Dock = DockStyle.Top,
            Height = 148,
            BackColor = Color.FromArgb(24, 28, 36),
            Padding = new Padding(16),
            Margin = new Padding(0, 0, 0, 12),
        };
        _autoRecordCheck = new CheckBox
        {
            Text = "Auto-record when any call app uses the microphone",
            Checked = _settings.AutoRecordEnabled,
            AutoSize = true,
            Location = new Point(16, 12),
            ForeColor = Color.FromArgb(226, 232, 240),
        };
        _autoRecordCheck.CheckedChanged += (_, _) =>
        {
            _settings.AutoRecordEnabled = _autoRecordCheck.Checked;
            _settings.Save();
        };

        _allAppsCheck = new CheckBox
        {
            Text = "All Apps Mode (Discord, WhatsApp, Zoom, Meet, Telegram) — uncheck for WhatsApp only",
            Checked = _settings.AllAppsEnabled,
            AutoSize = true,
            Location = new Point(16, 38),
            ForeColor = Color.FromArgb(226, 232, 240),
        };
        _allAppsCheck.CheckedChanged += (_, _) =>
        {
            _settings.AllAppsEnabled = _allAppsCheck.Checked;
            _settings.Save();
        };

        _autostartCheck = new CheckBox
        {
            Text = "Start automatically in background when Windows boots",
            Checked = _settings.AutostartEnabled,
            AutoSize = true,
            Location = new Point(16, 64),
            ForeColor = Color.FromArgb(226, 232, 240),
        };
        _autostartCheck.CheckedChanged += (_, _) =>
        {
            _settings.AutostartEnabled = _autostartCheck.Checked;
            _settings.Save();
            StartupManager.Apply(_settings.AutostartEnabled);
        };

        _folderLabel = new Label
        {
            Text = $"Save folder: {_settings.SaveFolder}",
            AutoSize = true,
            MaximumSize = new Size(410, 22),
            AutoEllipsis = true,
            Location = new Point(16, 102),
            ForeColor = Color.FromArgb(96, 165, 250),
        };
        var chooseFolderBtn = CreateSecondaryButton("Choose Folder", 112);
        chooseFolderBtn.Anchor = AnchorStyles.Top | AnchorStyles.Right;
        chooseFolderBtn.Location = new Point(settingsCard.Width - 236, 96);
        chooseFolderBtn.Click += (_, _) => ChooseFolder();

        var openFolderBtn = CreateSecondaryButton("Open", 92);
        openFolderBtn.Anchor = AnchorStyles.Top | AnchorStyles.Right;
        openFolderBtn.Location = new Point(settingsCard.Width - 114, 96);
        openFolderBtn.Click += (_, _) => OpenSaveFolder();

        settingsCard.Controls.Add(_autoRecordCheck);
        settingsCard.Controls.Add(_allAppsCheck);
        settingsCard.Controls.Add(_autostartCheck);
        settingsCard.Controls.Add(_folderLabel);
        settingsCard.Controls.Add(chooseFolderBtn);
        settingsCard.Controls.Add(openFolderBtn);

        // 4. Section Header
        var listHeader = new Panel { Dock = DockStyle.Top, Height = 28, Margin = new Padding(0, 0, 0, 6) };
        listHeader.Controls.Add(new Label
        {
            Text = "Saved Recordings",
            Font = new Font("Segoe UI Semibold", 11F),
            AutoSize = true,
            Location = new Point(0, 3),
        });
        var refreshBtn = CreateSecondaryButton("Refresh", 84);
        refreshBtn.Height = 26;
        refreshBtn.Anchor = AnchorStyles.Top | AnchorStyles.Right;
        refreshBtn.Location = new Point(listHeader.Width - 86, 0);
        refreshBtn.Click += (_, _) => RefreshRecordings();
        listHeader.Controls.Add(refreshBtn);

        // 5. Recordings ListView
        _recordingsView = new ListView
        {
            Dock = DockStyle.Fill,
            View = View.Details,
            FullRowSelect = true,
            GridLines = false,
            BackColor = Color.FromArgb(20, 24, 31),
            ForeColor = Color.FromArgb(241, 245, 249),
            BorderStyle = BorderStyle.FixedSingle,
        };
        _recordingsView.Columns.Add("Recording", 340);
        _recordingsView.Columns.Add("Date", 140);
        _recordingsView.Columns.Add("Size", 90);
        _recordingsView.DoubleClick += (_, _) => PlaySelectedRecording();

        // 6. Footer + Actions + Watermark
        var footerPanel = new Panel { Dock = DockStyle.Fill, Height = 44, Padding = new Padding(0, 10, 0, 0) };
        var playBtn = CreateSecondaryButton("Play", 86);
        playBtn.Location = new Point(0, 10);
        playBtn.Click += (_, _) => PlaySelectedRecording();

        var deleteBtn = CreateSecondaryButton("Delete", 86);
        deleteBtn.BackColor = Color.FromArgb(127, 29, 29);
        deleteBtn.Location = new Point(96, 10);
        deleteBtn.Click += (_, _) => DeleteSelectedRecording();

        _diagLabel = new Label
        {
            Text = "Ready • made by darshil",
            AutoSize = true,
            ForeColor = Color.FromArgb(148, 163, 184),
            Location = new Point(196, 17),
        };
        footerPanel.Controls.Add(playBtn);
        footerPanel.Controls.Add(deleteBtn);
        footerPanel.Controls.Add(_diagLabel);

        root.Controls.Add(headerPanel, 0, 0);
        root.Controls.Add(statusCard, 0, 1);
        root.Controls.Add(settingsCard, 0, 2);
        root.Controls.Add(listHeader, 0, 3);
        root.Controls.Add(_recordingsView, 0, 4);
        root.Controls.Add(footerPanel, 0, 5);
        Controls.Add(root);

        var trayMenu = new ContextMenuStrip();
        trayMenu.Items.Add("Open Call Record", null, (_, _) => ShowFromTray());
        trayMenu.Items.Add("Start / Stop Recording", null, (_, _) => ToggleManualRecording());
        trayMenu.Items.Add("Open Recordings Folder", null, (_, _) => OpenSaveFolder());
        trayMenu.Items.Add(new ToolStripSeparator());
        trayMenu.Items.Add(new ToolStripMenuItem("made by darshil") { Enabled = false });
        trayMenu.Items.Add("Exit", null, (_, _) =>
        {
            _allowExit = true;
            _recorder.Stop();
            _trayIcon!.Visible = false;
            Application.Exit();
        });

        _trayIcon = new NotifyIcon
        {
            Icon = Icon,
            Text = "Call Record • made by darshil",
            ContextMenuStrip = trayMenu,
            Visible = true,
        };
        _trayIcon.DoubleClick += (_, _) => ShowFromTray();

        _pollTimer = new System.Windows.Forms.Timer { Interval = 1000 };
        _pollTimer.Tick += (_, _) => PollCallState();
        _pollTimer.Start();

        // Listen for second-instance launch signal so clicking the EXE brings it to front.
        Task.Run(() =>
        {
            while (!_allowExit)
            {
                if (_showEvent.WaitOne(500) && !_allowExit)
                {
                    try { BeginInvoke(ShowFromTray); } catch { break; }
                }
            }
        });

        RefreshRecordings();

        if (startMinimized)
        {
            WindowState = FormWindowState.Minimized;
            ShowInTaskbar = false;
            Load += (_, _) =>
            {
                Hide();
                _trayIcon.ShowBalloonTip(2000, "Call Record • made by darshil", "Running in background tray.", ToolTipIcon.Info);
            };
        }
    }

    private static Button CreateSecondaryButton(string text, int width)
    {
        var btn = new Button
        {
            Text = text,
            Size = new Size(width, 32),
            FlatStyle = FlatStyle.Flat,
            BackColor = Color.FromArgb(41, 48, 61),
            ForeColor = Color.White,
            Cursor = Cursors.Hand,
        };
        btn.FlatAppearance.BorderSize = 0;
        return btn;
    }

    private static Icon CreateMicIcon(Color accent)
    {
        using var bmp = new Bitmap(32, 32);
        using var g = Graphics.FromImage(bmp);
        g.SmoothingMode = SmoothingMode.AntiAlias;
        g.Clear(Color.Transparent);
        using var bgBrush = new SolidBrush(Color.FromArgb(24, 28, 36));
        g.FillEllipse(bgBrush, 1, 1, 30, 30);
        using var pen = new Pen(accent, 2.5f);
        using var fill = new SolidBrush(accent);
        g.FillRoundedRectangle(fill, 12, 6, 8, 12, 4);
        g.DrawArc(pen, 9, 10, 14, 11, 0, 180);
        g.DrawLine(pen, 16, 21, 16, 26);
        g.DrawLine(pen, 12, 26, 20, 26);
        return Icon.FromHandle(bmp.GetHicon());
    }

    protected override void OnFormClosing(FormClosingEventArgs e)
    {
        if (!_allowExit && e.CloseReason == CloseReason.UserClosing)
        {
            e.Cancel = true;
            Hide();
            ShowInTaskbar = false;
            return;
        }
        _allowExit = true;
        _pollTimer.Stop();
        _recorder.Dispose();
        _trayIcon.Dispose();
        base.OnFormClosing(e);
    }

    private void PollCallState()
    {
        if (_recorder.IsRecording)
        {
            var elapsed = DateTime.UtcNow - _recorder.StartedAtUtc;
            _statusBadge.Text = $"RECORDING  •  {elapsed:mm\\:ss}";
            _statusBadge.ForeColor = Color.FromArgb(248, 113, 113);
            _statusDetail.Text = $"Capturing {_recorder.ActiveAppLabel} (Speaker + Mic) → {Path.GetFileName(_settings.SaveFolder)}";
            _recordButton.Text = "Stop Recording";
            _recordButton.BackColor = Color.FromArgb(220, 38, 38);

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
            return;
        }

        _recordButton.Text = "Start Recording";
        _recordButton.BackColor = Color.FromArgb(37, 99, 235);
        var modeText = _settings.AllAppsEnabled ? "All Apps" : "WhatsApp Only";
        if (_settings.AutoRecordEnabled)
        {
            _statusBadge.Text = $"ARMED ({modeText.ToUpperInvariant()})";
            _statusBadge.ForeColor = Color.FromArgb(74, 222, 128);
            _statusDetail.Text = "Listening for Discord, WhatsApp, Zoom, Meet, or Telegram calls...";

            var activeCall = CallAppMonitor.DetectActiveCallApp(_settings.AllAppsEnabled);
            if (activeCall != null)
            {
                _manualSession = false;
                _micIdleTicks = 0;
                _diagLabel.Text = $"Detected: {activeCall.AppName}";
                _recorder.Start(activeCall.AppName, _settings.SaveFolder);
            }
        }
        else
        {
            _statusBadge.Text = "AUTO-RECORD PAUSED";
            _statusBadge.ForeColor = Color.FromArgb(250, 204, 21);
            _statusDetail.Text = "Enable Auto-Record or click Start Recording to capture manually.";
        }
    }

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

    private void ChooseFolder()
    {
        using var dialog = new FolderBrowserDialog
        {
            Description = "Choose where to save call recordings",
            SelectedPath = _settings.SaveFolder,
        };
        if (dialog.ShowDialog(this) == DialogResult.OK && !string.IsNullOrWhiteSpace(dialog.SelectedPath))
        {
            _settings.SaveFolder = dialog.SelectedPath;
            _settings.Save();
            _folderLabel.Text = $"Save folder: {_settings.SaveFolder}";
            RefreshRecordings();
        }
    }

    private void OpenSaveFolder()
    {
        Directory.CreateDirectory(_settings.SaveFolder);
        Process.Start(new ProcessStartInfo("explorer.exe", _settings.SaveFolder) { UseShellExecute = true });
    }

    private void RefreshRecordings()
    {
        _recordingsView.Items.Clear();
        if (!Directory.Exists(_settings.SaveFolder)) return;

        var files = Directory.EnumerateFiles(_settings.SaveFolder)
            .Where(f => f.EndsWith(".m4a", StringComparison.OrdinalIgnoreCase) ||
                        f.EndsWith(".wav", StringComparison.OrdinalIgnoreCase))
            .Select(f => new FileInfo(f))
            .OrderByDescending(fi => fi.LastWriteTimeUtc);

        foreach (var fi in files)
        {
            var item = new ListViewItem(fi.Name) { Tag = fi.FullName };
            item.SubItems.Add(fi.LastWriteTime.ToString("MMM dd, HH:mm"));
            item.SubItems.Add($"{Math.Max(1, fi.Length / 1024)} KB");
            _recordingsView.Items.Add(item);
        }
    }

    private void PlaySelectedRecording()
    {
        if (_recordingsView.SelectedItems.Count == 0) return;
        if (_recordingsView.SelectedItems[0].Tag is string path && File.Exists(path))
        {
            Process.Start(new ProcessStartInfo(path) { UseShellExecute = true });
        }
    }

    private void DeleteSelectedRecording()
    {
        if (_recordingsView.SelectedItems.Count == 0) return;
        if (_recordingsView.SelectedItems[0].Tag is not string path || !File.Exists(path)) return;
        var name = Path.GetFileName(path);
        if (MessageBox.Show(this, $"Delete {name}?", "Confirm Delete", MessageBoxButtons.YesNo) == DialogResult.Yes)
        {
            File.Delete(path);
            RefreshRecordings();
        }
    }

    private void ShowFromTray()
    {
        Show();
        ShowInTaskbar = true;
        WindowState = FormWindowState.Normal;
        Activate();
    }
}

internal static class GraphicsExtensions
{
    public static void FillRoundedRectangle(this Graphics g, Brush brush, int x, int y, int w, int h, int r)
    {
        using var path = new GraphicsPath();
        int d = r * 2;
        path.AddArc(x, y, d, d, 180, 90);
        path.AddArc(x + w - d, y, d, d, 270, 90);
        path.AddArc(x + w - d, y + h - d, d, d, 0, 90);
        path.AddArc(x, y + h - d, d, d, 90, 90);
        path.CloseFigure();
        g.FillPath(brush, path);
    }
}
