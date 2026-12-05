using System.Diagnostics;
using System.Drawing;

namespace CallRecordPC;

public sealed class MainForm : Form
{
    private readonly AppSettings _settings;
    private readonly DualCallRecorder _recorder;
    private readonly NotifyIcon _trayIcon;
    private readonly System.Windows.Forms.Timer _pollTimer;

    private Label _statusLabel = null!;
    private Label _folderLabel = null!;
    private Button _recordButton = null!;
    private CheckBox _autoRecordCheck = null!;
    private CheckBox _allAppsCheck = null!;
    private CheckBox _autostartCheck = null!;
    private ListBox _recordingsList = null!;

    private bool _allowExit;
    private bool _manualSession;
    private int _micIdleTicks;

    public MainForm(bool startMinimized)
    {
        _settings = AppSettings.Load();
        StartupManager.Apply(_settings.AutostartEnabled);
        Directory.CreateDirectory(_settings.SaveFolder);

        _recorder = new DualCallRecorder();
        _recorder.RecordingSaved += path => BeginInvoke(() =>
        {
            RefreshRecordings();
            _trayIcon?.ShowBalloonTip(2500, "Call Record • made by darshil", $"Saved: {Path.GetFileName(path)}", ToolTipIcon.Info);
        });
        _recorder.RecordingError += err => BeginInvoke(() =>
        {
            _statusLabel.Text = err;
        });

        Text = "Call Record PC • made by darshil";
        Size = new Size(600, 640);
        MinimumSize = new Size(520, 540);
        StartPosition = FormStartPosition.CenterScreen;
        BackColor = Color.FromArgb(20, 22, 26);
        ForeColor = Color.FromArgb(240, 242, 246);
        Font = new Font("Segoe UI", 10F);

        var root = new TableLayoutPanel
        {
            Dock = DockStyle.Fill,
            Padding = new Padding(16),
            RowCount = 6,
            ColumnCount = 1,
        };
        root.RowStyles.Add(new RowStyle(SizeType.AutoSize));
        root.RowStyles.Add(new RowStyle(SizeType.AutoSize));
        root.RowStyles.Add(new RowStyle(SizeType.AutoSize));
        root.RowStyles.Add(new RowStyle(SizeType.AutoSize));
        root.RowStyles.Add(new RowStyle(SizeType.Percent, 100));
        root.RowStyles.Add(new RowStyle(SizeType.AutoSize));

        var headerLabel = new Label
        {
            Text = "Call Record PC (Discord, WhatsApp, Zoom, Meet, Telegram)",
            Font = new Font("Segoe UI Semibold", 13F),
            AutoSize = true,
            Margin = new Padding(0, 0, 0, 8),
        };

        var statusPanel = new Panel
        {
            BackColor = Color.FromArgb(30, 34, 42),
            Dock = DockStyle.Top,
            Height = 96,
            Padding = new Padding(12),
            Margin = new Padding(0, 0, 0, 10),
        };
        _statusLabel = new Label
        {
            Text = "Armed in background (System + Mic capture ready)",
            AutoSize = false,
            Dock = DockStyle.Top,
            Height = 36,
            Font = new Font("Segoe UI Semibold", 10.5F),
        };
        _recordButton = new Button
        {
            Text = "Start Manual Recording",
            Height = 34,
            Width = 200,
            Dock = DockStyle.Bottom,
            FlatStyle = FlatStyle.Flat,
            BackColor = Color.FromArgb(0, 120, 212),
            ForeColor = Color.White,
        };
        _recordButton.FlatAppearance.BorderSize = 0;
        _recordButton.Click += (_, _) => ToggleManualRecording();
        statusPanel.Controls.Add(_recordButton);
        statusPanel.Controls.Add(_statusLabel);

        var optionsPanel = new FlowLayoutPanel
        {
            Dock = DockStyle.Top,
            AutoSize = true,
            FlowDirection = FlowDirection.TopDown,
            WrapContents = false,
            Margin = new Padding(0, 0, 0, 8),
        };
        _autoRecordCheck = new CheckBox
        {
            Text = "Auto-record in background when any call app uses the microphone",
            Checked = _settings.AutoRecordEnabled,
            AutoSize = true,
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
        };
        _autostartCheck.CheckedChanged += (_, _) =>
        {
            _settings.AutostartEnabled = _autostartCheck.Checked;
            _settings.Save();
            StartupManager.Apply(_settings.AutostartEnabled);
        };

        optionsPanel.Controls.Add(_autoRecordCheck);
        optionsPanel.Controls.Add(_allAppsCheck);
        optionsPanel.Controls.Add(_autostartCheck);

        var folderPanel = new FlowLayoutPanel
        {
            Dock = DockStyle.Top,
            AutoSize = true,
            FlowDirection = FlowDirection.LeftToRight,
            Margin = new Padding(0, 0, 0, 10),
        };
        _folderLabel = new Label
        {
            Text = $"Save Folder: {_settings.SaveFolder}",
            AutoSize = true,
            MaximumSize = new Size(340, 0),
            Margin = new Padding(0, 6, 8, 0),
            ForeColor = Color.FromArgb(145, 200, 255),
        };
        var chooseFolderBtn = new Button
        {
            Text = "Choose Folder",
            AutoSize = true,
            FlatStyle = FlatStyle.Flat,
            BackColor = Color.FromArgb(45, 50, 60),
            ForeColor = Color.White,
        };
        chooseFolderBtn.Click += (_, _) => ChooseFolder();
        var openFolderBtn = new Button
        {
            Text = "Open Folder",
            AutoSize = true,
            FlatStyle = FlatStyle.Flat,
            BackColor = Color.FromArgb(45, 50, 60),
            ForeColor = Color.White,
        };
        openFolderBtn.Click += (_, _) => OpenSaveFolder();
        folderPanel.Controls.Add(_folderLabel);
        folderPanel.Controls.Add(chooseFolderBtn);
        folderPanel.Controls.Add(openFolderBtn);

        _recordingsList = new ListBox
        {
            Dock = DockStyle.Fill,
            BackColor = Color.FromArgb(26, 29, 36),
            ForeColor = Color.White,
            BorderStyle = BorderStyle.FixedSingle,
            IntegralHeight = false,
        };
        _recordingsList.DoubleClick += (_, _) => PlaySelectedRecording();

        var footerPanel = new FlowLayoutPanel
        {
            Dock = DockStyle.Fill,
            AutoSize = true,
            FlowDirection = FlowDirection.LeftToRight,
            Padding = new Padding(0, 8, 0, 0),
        };
        var playBtn = new Button
        {
            Text = "Play Selected",
            AutoSize = true,
            FlatStyle = FlatStyle.Flat,
            BackColor = Color.FromArgb(45, 50, 60),
            ForeColor = Color.White,
        };
        playBtn.Click += (_, _) => PlaySelectedRecording();
        var deleteBtn = new Button
        {
            Text = "Delete Selected",
            AutoSize = true,
            FlatStyle = FlatStyle.Flat,
            BackColor = Color.FromArgb(130, 40, 40),
            ForeColor = Color.White,
        };
        deleteBtn.Click += (_, _) => DeleteSelectedRecording();
        var watermarkLabel = new Label
        {
            Text = "made by darshil",
            AutoSize = true,
            ForeColor = Color.FromArgb(150, 156, 168),
            Margin = new Padding(16, 6, 0, 0),
        };
        footerPanel.Controls.Add(playBtn);
        footerPanel.Controls.Add(deleteBtn);
        footerPanel.Controls.Add(watermarkLabel);

        root.Controls.Add(headerLabel, 0, 0);
        root.Controls.Add(statusPanel, 0, 1);
        root.Controls.Add(optionsPanel, 0, 2);
        root.Controls.Add(folderPanel, 0, 3);
        root.Controls.Add(_recordingsList, 0, 4);
        root.Controls.Add(footerPanel, 0, 5);
        Controls.Add(root);

        var trayMenu = new ContextMenuStrip();
        trayMenu.Items.Add("Open Call Record", null, (_, _) => ShowFromTray());
        trayMenu.Items.Add("Start / Stop Recording", null, (_, _) => ToggleManualRecording());
        trayMenu.Items.Add("Open Recordings Folder", null, (_, _) => OpenSaveFolder());
        trayMenu.Items.Add(new ToolStripSeparator());
        var watermarkMenuItem = new ToolStripMenuItem("made by darshil") { Enabled = false };
        trayMenu.Items.Add(watermarkMenuItem);
        trayMenu.Items.Add("Exit", null, (_, _) =>
        {
            _allowExit = true;
            _recorder.Stop();
            _trayIcon.Visible = false;
            Application.Exit();
        });

        _trayIcon = new NotifyIcon
        {
            Icon = SystemIcons.Application,
            Text = "Call Record PC • made by darshil",
            ContextMenuStrip = trayMenu,
            Visible = true,
        };
        _trayIcon.DoubleClick += (_, _) => ShowFromTray();

        _pollTimer = new System.Windows.Forms.Timer { Interval = 1000 };
        _pollTimer.Tick += (_, _) => PollCallState();
        _pollTimer.Start();

        RefreshRecordings();

        if (startMinimized)
        {
            WindowState = FormWindowState.Minimized;
            ShowInTaskbar = false;
            Load += (_, _) => Hide();
        }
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
            _statusLabel.Text = $"RECORDING ({_recorder.ActiveAppLabel}) — {elapsed:mm\\:ss}";
            _recordButton.Text = "Stop Recording";
            _recordButton.BackColor = Color.FromArgb(185, 45, 45);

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

        _recordButton.Text = "Start Manual Recording";
        _recordButton.BackColor = Color.FromArgb(0, 120, 212);
        var modeText = _settings.AllAppsEnabled ? "All Apps" : "WhatsApp Only";
        _statusLabel.Text = _settings.AutoRecordEnabled
            ? $"Armed in background ({modeText}) — waiting for call"
            : "Auto-record paused (use Start Manual Recording)";

        if (_settings.AutoRecordEnabled)
        {
            var activeCall = CallAppMonitor.DetectActiveCallApp(_settings.AllAppsEnabled);
            if (activeCall != null)
            {
                _manualSession = false;
                _micIdleTicks = 0;
                _recorder.Start(activeCall.AppName, _settings.SaveFolder);
            }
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
            _folderLabel.Text = $"Save Folder: {_settings.SaveFolder}";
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
        _recordingsList.Items.Clear();
        if (!Directory.Exists(_settings.SaveFolder)) return;

        var files = Directory.EnumerateFiles(_settings.SaveFolder)
            .Where(f => f.EndsWith(".m4a", StringComparison.OrdinalIgnoreCase) ||
                        f.EndsWith(".wav", StringComparison.OrdinalIgnoreCase))
            .Select(f => new FileInfo(f))
            .OrderByDescending(fi => fi.LastWriteTimeUtc);

        foreach (var fi in files)
        {
            _recordingsList.Items.Add(fi.Name);
        }
    }

    private void PlaySelectedRecording()
    {
        if (_recordingsList.SelectedItem is not string name) return;
        var path = Path.Combine(_settings.SaveFolder, name);
        if (File.Exists(path))
        {
            Process.Start(new ProcessStartInfo(path) { UseShellExecute = true });
        }
    }

    private void DeleteSelectedRecording()
    {
        if (_recordingsList.SelectedItem is not string name) return;
        var path = Path.Combine(_settings.SaveFolder, name);
        if (!File.Exists(path)) return;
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
