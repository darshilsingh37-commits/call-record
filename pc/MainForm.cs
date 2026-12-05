using System.Diagnostics;
using System.Drawing;
using System.Drawing.Drawing2D;
using NAudio.Wave;

namespace CallRecordPC;

public sealed record RecordingEntry(string FullPath, string Name, DateTime Created, long SizeBytes);

public sealed class MainForm : Form
{
    private readonly AppSettings _settings;
    private readonly DualCallRecorder _recorder;
    private NotifyIcon _trayIcon = null!;
    private readonly System.Windows.Forms.Timer _pollTimer;
    private readonly EventWaitHandle _showEvent;

    private readonly RoundedCard _heroCard;
    private readonly Label _statusDot;
    private readonly Label _statusTitle;
    private readonly Label _statusSub;
    private readonly LiveLevelBar _levelBar;
    private readonly PillButton _recordBtn;

    private readonly PillButton _tabRecordingsBtn;
    private readonly PillButton _tabSettingsBtn;
    private readonly Panel _recordingsPage;
    private readonly Panel _settingsPage;

    private readonly ListBox _recordingsList;
    private readonly Label _emptyLabel;
    private readonly Label _folderLabel;
    private readonly Label _deviceLabel;
    private Label _diagLabel = null!;

    private readonly ToggleSwitch _autoRecordToggle;
    private readonly ToggleSwitch _allAppsToggle;
    private readonly ToggleSwitch _autostartToggle;

    // Inline player state
    private WaveOutEvent? _waveOut;
    private AudioFileReader? _audioReader;
    private string? _playingPath;
    private readonly PillButton _playerPlayBtn;
    private readonly Label _playerTitle;
    private readonly Label _playerTime;
    private readonly TrackBar _playerSeek;
    private bool _isSeeking;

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
            _diagLabel?.Text = $"Saved {Path.GetFileName(path)}";
            _trayIcon?.ShowBalloonTip(2500, "Call Record • made by darshil", $"Saved: {Path.GetFileName(path)}", ToolTipIcon.Info);
        });
        _recorder.RecordingError += err => BeginInvoke(() => { if (_diagLabel != null) _diagLabel.Text = err; });

        Text = "Call Record • made by darshil";
        Size = new Size(760, 740);
        MinimumSize = new Size(660, 620);
        StartPosition = FormStartPosition.CenterScreen;
        BackColor = Color.FromArgb(13, 16, 23);
        ForeColor = Color.FromArgb(241, 245, 249);
        Font = new Font("Segoe UI", 9.5F);
        DoubleBuffered = true;
        Icon = CreateMicIcon(Color.FromArgb(56, 189, 248));

        var root = new Panel { Dock = DockStyle.Fill, Padding = new Padding(24, 18, 24, 16) };
        Controls.Add(root);

        // 1. Header
        var header = new Panel { Dock = DockStyle.Top, Height = 56 };
        var titleLbl = new Label
        {
            Text = "Call Record",
            Font = new Font("Segoe UI Semibold", 18F),
            ForeColor = Color.White,
            AutoSize = true,
            Location = new Point(0, 0),
        };
        var watermarkBadge = new Label
        {
            Text = "made by darshil",
            Font = new Font("Segoe UI Semibold", 8.5F),
            ForeColor = Color.FromArgb(125, 211, 252),
            BackColor = Color.FromArgb(23, 37, 54),
            Padding = new Padding(8, 3, 8, 3),
            AutoSize = true,
            Location = new Point(150, 7),
        };
        var subLbl = new Label
        {
            Text = "Background Two-Way Recorder for Discord, WhatsApp, Zoom, Google Meet & Telegram",
            Font = new Font("Segoe UI", 9F),
            ForeColor = Color.FromArgb(148, 163, 184),
            AutoSize = true,
            Location = new Point(2, 34),
        };
        header.Controls.Add(titleLbl);
        header.Controls.Add(watermarkBadge);
        header.Controls.Add(subLbl);

        // 2. Hero Status Card
        _heroCard = new RoundedCard
        {
            Dock = DockStyle.Top,
            Height = 112,
            FillColor = Color.FromArgb(22, 27, 36),
            BorderColor = Color.FromArgb(46, 56, 74),
            Padding = new Padding(18),
        };
        _statusDot = new Label
        {
            Text = "●",
            Font = new Font("Segoe UI", 13F),
            ForeColor = Color.FromArgb(74, 222, 128),
            AutoSize = true,
            Location = new Point(16, 16),
        };
        _statusTitle = new Label
        {
            Text = "Armed in Background",
            Font = new Font("Segoe UI Semibold", 13F),
            ForeColor = Color.White,
            AutoSize = true,
            Location = new Point(40, 15),
        };
        _statusSub = new Label
        {
            Text = "Listening for active calls across PC apps...",
            Font = new Font("Segoe UI", 9.5F),
            ForeColor = Color.FromArgb(180, 192, 210),
            AutoSize = true,
            Location = new Point(40, 44),
        };
        _levelBar = new LiveLevelBar
        {
            Location = new Point(40, 76),
            Size = new Size(440, 8),
            Anchor = AnchorStyles.Left | AnchorStyles.Right | AnchorStyles.Top,
        };
        _recordBtn = new PillButton
        {
            Text = "Start Recording",
            Size = new Size(165, 42),
            Anchor = AnchorStyles.Top | AnchorStyles.Right,
            Location = new Point(_heroCard.Width - 185, 34),
            NormalColor = Color.FromArgb(37, 99, 235),
            HoverColor = Color.FromArgb(59, 130, 246),
        };
        _recordBtn.Click += (_, _) => ToggleManualRecording();
        _heroCard.Controls.Add(_statusDot);
        _heroCard.Controls.Add(_statusTitle);
        _heroCard.Controls.Add(_statusSub);
        _heroCard.Controls.Add(_levelBar);
        _heroCard.Controls.Add(_recordBtn);

        // 3. Segmented Tab Bar
        var tabBar = new Panel { Dock = DockStyle.Top, Height = 52, Padding = new Padding(0, 12, 0, 6) };
        _tabRecordingsBtn = new PillButton
        {
            Text = "Recordings",
            Size = new Size(130, 34),
            Location = new Point(0, 12),
            NormalColor = Color.FromArgb(37, 99, 235),
            HoverColor = Color.FromArgb(59, 130, 246),
        };
        _tabSettingsBtn = new PillButton
        {
            Text = "Settings",
            Size = new Size(130, 34),
            Location = new Point(140, 12),
            NormalColor = Color.FromArgb(30, 36, 48),
            HoverColor = Color.FromArgb(45, 54, 70),
        };
        _tabRecordingsBtn.Click += (_, _) => SwitchTab(0);
        _tabSettingsBtn.Click += (_, _) => SwitchTab(1);
        tabBar.Controls.Add(_tabRecordingsBtn);
        tabBar.Controls.Add(_tabSettingsBtn);

        // 4. Footer Status & Watermark
        var footer = new Panel { Dock = DockStyle.Bottom, Height = 26 };
        _diagLabel = new Label
        {
            Text = "Ready",
            ForeColor = Color.FromArgb(148, 163, 184),
            Font = new Font("Segoe UI", 8.5F),
            AutoSize = true,
            Location = new Point(0, 6),
        };
        var rightWatermark = new Label
        {
            Text = "Call Record PC • made by darshil",
            ForeColor = Color.FromArgb(100, 116, 139),
            Font = new Font("Segoe UI", 8.5F),
            AutoSize = true,
            Anchor = AnchorStyles.Top | AnchorStyles.Right,
            Location = new Point(footer.Width - 200, 6),
        };
        footer.Controls.Add(_diagLabel);
        footer.Controls.Add(rightWatermark);

        // 5. Pages Container
        var pagesHost = new Panel { Dock = DockStyle.Fill, Padding = new Padding(0, 4, 0, 6) };

        // --- Recordings Page ---
        _recordingsPage = new Panel { Dock = DockStyle.Fill };

        var playerCard = new RoundedCard
        {
            Dock = DockStyle.Bottom,
            Height = 76,
            FillColor = Color.FromArgb(20, 25, 34),
            BorderColor = Color.FromArgb(42, 49, 64),
        };
        _playerPlayBtn = new PillButton
        {
            Text = "▶",
            Size = new Size(42, 42),
            CornerRadius = 21,
            Location = new Point(14, 17),
            NormalColor = Color.FromArgb(37, 99, 235),
            HoverColor = Color.FromArgb(59, 130, 246),
        };
        _playerPlayBtn.Click += (_, _) => ToggleInlinePlaySelected();
        _playerTitle = new Label
        {
            Text = "Select a recording to play",
            Font = new Font("Segoe UI Semibold", 9.5F),
            ForeColor = Color.White,
            AutoSize = true,
            Location = new Point(68, 12),
        };
        _playerTime = new Label
        {
            Text = "00:00 / 00:00",
            Font = new Font("Segoe UI", 8.5F),
            ForeColor = Color.FromArgb(148, 163, 184),
            AutoSize = true,
            Anchor = AnchorStyles.Top | AnchorStyles.Right,
            Location = new Point(playerCard.Width - 105, 13),
        };
        _playerSeek = new TrackBar
        {
            Location = new Point(64, 34),
            Size = new Size(playerCard.Width - 84, 32),
            Anchor = AnchorStyles.Left | AnchorStyles.Right | AnchorStyles.Top,
            TickStyle = TickStyle.None,
            Minimum = 0,
            Maximum = 100,
        };
        _playerSeek.MouseDown += (_, _) => _isSeeking = true;
        _playerSeek.MouseUp += (_, _) =>
        {
            _isSeeking = false;
            SeekAudio(_playerSeek.Value);
        };
        playerCard.Controls.Add(_playerPlayBtn);
        playerCard.Controls.Add(_playerTitle);
        playerCard.Controls.Add(_playerTime);
        playerCard.Controls.Add(_playerSeek);

        var listActionsBar = new Panel { Dock = DockStyle.Top, Height = 40 };
        var openFolderQuick = new PillButton
        {
            Text = "Open Folder",
            Size = new Size(110, 30),
            Location = new Point(0, 4),
            NormalColor = Color.FromArgb(33, 40, 52),
            HoverColor = Color.FromArgb(49, 58, 76),
        };
        openFolderQuick.Click += (_, _) => OpenSaveFolder();
        var refreshBtn = new PillButton
        {
            Text = "Refresh",
            Size = new Size(90, 30),
            Location = new Point(118, 4),
            NormalColor = Color.FromArgb(33, 40, 52),
            HoverColor = Color.FromArgb(49, 58, 76),
        };
        refreshBtn.Click += (_, _) => RefreshRecordings();
        var deleteBtn = new PillButton
        {
            Text = "Delete Selected",
            Size = new Size(125, 30),
            Anchor = AnchorStyles.Top | AnchorStyles.Right,
            Location = new Point(listActionsBar.Width - 125, 4),
            NormalColor = Color.FromArgb(127, 29, 29),
            HoverColor = Color.FromArgb(153, 27, 27),
        };
        deleteBtn.Click += (_, _) => DeleteSelectedRecording();
        listActionsBar.Controls.Add(openFolderQuick);
        listActionsBar.Controls.Add(refreshBtn);
        listActionsBar.Controls.Add(deleteBtn);

        var listCard = new RoundedCard
        {
            Dock = DockStyle.Fill,
            FillColor = Color.FromArgb(18, 22, 30),
            BorderColor = Color.FromArgb(38, 45, 58),
            Padding = new Padding(8),
        };
        _recordingsList = new ListBox
        {
            Dock = DockStyle.Fill,
            BackColor = Color.FromArgb(18, 22, 30),
            ForeColor = Color.White,
            BorderStyle = BorderStyle.None,
            DrawMode = DrawMode.OwnerDrawFixed,
            ItemHeight = 56,
            IntegralHeight = false,
        };
        _recordingsList.DrawItem += DrawRecordingItem;
        _recordingsList.DoubleClick += (_, _) => PlaySelectedRecording();
        _recordingsList.SelectedIndexChanged += (_, _) => UpdatePlayerHeaderForSelection();
        _emptyLabel = new Label
        {
            Text = "No recordings yet.\nCalls from Discord, WhatsApp, Zoom, Meet, or manual tests will appear here.",
            ForeColor = Color.FromArgb(148, 163, 184),
            TextAlign = ContentAlignment.MiddleCenter,
            Dock = DockStyle.Fill,
            Visible = false,
        };
        listCard.Controls.Add(_recordingsList);
        listCard.Controls.Add(_emptyLabel);

        _recordingsPage.Controls.Add(listCard);
        _recordingsPage.Controls.Add(listActionsBar);
        _recordingsPage.Controls.Add(playerCard);

        // --- Settings Page ---
        _settingsPage = new Panel { Dock = DockStyle.Fill, Visible = false };
        var settingsCard = new RoundedCard
        {
            Dock = DockStyle.Top,
            Height = 360,
            FillColor = Color.FromArgb(22, 27, 36),
            BorderColor = Color.FromArgb(42, 49, 64),
            Padding = new Padding(20),
        };

        _autoRecordToggle = AddSettingRow(
            settingsCard,
            y: 18,
            title: "Auto-Record on Call",
            subtitle: "Automatically records when Discord, WhatsApp, Zoom, Meet, or Telegram opens the mic.",
            initial: _settings.AutoRecordEnabled,
            onChange: val =>
            {
                _settings.AutoRecordEnabled = val;
                _settings.Save();
            }
        );

        _allAppsToggle = AddSettingRow(
            settingsCard,
            y: 84,
            title: "All Apps Mode (vs WhatsApp Only)",
            subtitle: "ON = Discord, WhatsApp, Telegram, Zoom, Google Meet, Teams. OFF = WhatsApp Desktop only.",
            initial: _settings.AllAppsEnabled,
            onChange: val =>
            {
                _settings.AllAppsEnabled = val;
                _settings.Save();
            }
        );

        _autostartToggle = AddSettingRow(
            settingsCard,
            y: 150,
            title: "Autostart When Windows Boots",
            subtitle: "Runs silently in your system tray on startup so every call is captured automatically.",
            initial: _settings.AutostartEnabled,
            onChange: val =>
            {
                _settings.AutostartEnabled = val;
                _settings.Save();
                StartupManager.Apply(val);
            }
        );

        var folderTitle = new Label
        {
            Text = "Save Recordings Folder",
            Font = new Font("Segoe UI Semibold", 10F),
            ForeColor = Color.White,
            AutoSize = true,
            Location = new Point(20, 222),
        };
        _folderLabel = new Label
        {
            Text = _settings.SaveFolder,
            Font = new Font("Segoe UI", 9F),
            ForeColor = Color.FromArgb(96, 165, 250),
            AutoSize = true,
            MaximumSize = new Size(420, 20),
            AutoEllipsis = true,
            Location = new Point(20, 246),
        };
        var chooseFolderBtn = new PillButton
        {
            Text = "Choose Folder",
            Size = new Size(125, 32),
            Anchor = AnchorStyles.Top | AnchorStyles.Right,
            Location = new Point(settingsCard.Width - 245, 230),
            NormalColor = Color.FromArgb(37, 99, 235),
            HoverColor = Color.FromArgb(59, 130, 246),
        };
        chooseFolderBtn.Click += (_, _) => ChooseFolder();
        var openFolderBtn2 = new PillButton
        {
            Text = "Open",
            Size = new Size(92, 32),
            Anchor = AnchorStyles.Top | AnchorStyles.Right,
            Location = new Point(settingsCard.Width - 112, 230),
            NormalColor = Color.FromArgb(40, 48, 62),
            HoverColor = Color.FromArgb(55, 65, 84),
        };
        openFolderBtn2.Click += (_, _) => OpenSaveFolder();

        _deviceLabel = new Label
        {
            Text = DualCallRecorder.GetActiveAudioSummary(),
            Font = new Font("Segoe UI", 8.5F),
            ForeColor = Color.FromArgb(148, 163, 184),
            AutoSize = true,
            MaximumSize = new Size(640, 36),
            Location = new Point(20, 294),
        };

        settingsCard.Controls.Add(folderTitle);
        settingsCard.Controls.Add(_folderLabel);
        settingsCard.Controls.Add(chooseFolderBtn);
        settingsCard.Controls.Add(openFolderBtn2);
        settingsCard.Controls.Add(_deviceLabel);
        _settingsPage.Controls.Add(settingsCard);

        pagesHost.Controls.Add(_recordingsPage);
        pagesHost.Controls.Add(_settingsPage);

        root.Controls.Add(pagesHost);
        root.Controls.Add(tabBar);
        root.Controls.Add(_heroCard);
        root.Controls.Add(header);
        root.Controls.Add(footer);

        var trayMenu = new ContextMenuStrip();
        trayMenu.Items.Add("Open Call Record", null, (_, _) => ShowFromTray());
        trayMenu.Items.Add("Start / Stop Recording", null, (_, _) => ToggleManualRecording());
        trayMenu.Items.Add("Open Recordings Folder", null, (_, _) => OpenSaveFolder());
        trayMenu.Items.Add(new ToolStripSeparator());
        trayMenu.Items.Add(new ToolStripMenuItem("made by darshil") { Enabled = false });
        trayMenu.Items.Add("Exit", null, (_, _) =>
        {
            _allowExit = true;
            StopInlinePlayer();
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

        _pollTimer = new System.Windows.Forms.Timer { Interval = 150 };
        _pollTimer.Tick += (_, _) => OnTick();
        _pollTimer.Start();

        Task.Run(() =>
        {
            while (!_allowExit)
            {
                if (_showEvent.WaitOne(400) && !_allowExit)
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

    private static ToggleSwitch AddSettingRow(
        Panel card,
        int y,
        string title,
        string subtitle,
        bool initial,
        Action<bool> onChange
    )
    {
        var t = new Label
        {
            Text = title,
            Font = new Font("Segoe UI Semibold", 10F),
            ForeColor = Color.White,
            AutoSize = true,
            Location = new Point(20, y),
        };
        var s = new Label
        {
            Text = subtitle,
            Font = new Font("Segoe UI", 8.5F),
            ForeColor = Color.FromArgb(148, 163, 184),
            AutoSize = true,
            MaximumSize = new Size(540, 32),
            Location = new Point(20, y + 22),
        };
        var sw = new ToggleSwitch
        {
            Checked = initial,
            Anchor = AnchorStyles.Top | AnchorStyles.Right,
            Location = new Point(card.Width - 68, y + 8),
        };
        sw.CheckedChanged += (_, _) => onChange(sw.Checked);
        card.Controls.Add(t);
        card.Controls.Add(s);
        card.Controls.Add(sw);
        return sw;
    }

    private void SwitchTab(int index)
    {
        _recordingsPage.Visible = index == 0;
        _settingsPage.Visible = index == 1;
        _tabRecordingsBtn.NormalColor = index == 0 ? Color.FromArgb(37, 99, 235) : Color.FromArgb(30, 36, 48);
        _tabRecordingsBtn.HoverColor = index == 0 ? Color.FromArgb(59, 130, 246) : Color.FromArgb(45, 54, 70);
        _tabSettingsBtn.NormalColor = index == 1 ? Color.FromArgb(37, 99, 235) : Color.FromArgb(30, 36, 48);
        _tabSettingsBtn.HoverColor = index == 1 ? Color.FromArgb(59, 130, 246) : Color.FromArgb(45, 54, 70);
        _tabRecordingsBtn.Invalidate();
        _tabSettingsBtn.Invalidate();
        if (index == 1)
        {
            _deviceLabel.Text = DualCallRecorder.GetActiveAudioSummary();
        }
    }

    private void DrawRecordingItem(object? sender, DrawItemEventArgs e)
    {
        if (e.Index < 0 || e.Index >= _recordingsList.Items.Count) return;
        if (_recordingsList.Items[e.Index] is not RecordingEntry item) return;

        var g = e.Graphics;
        g.SmoothingMode = SmoothingMode.AntiAlias;

        var isSelected = (e.State & DrawItemState.Selected) == DrawItemState.Selected;
        var isPlayingThis = _playingPath == item.FullPath && _waveOut?.PlaybackState == PlaybackState.Playing;

        var bg = isSelected ? Color.FromArgb(30, 41, 59) : Color.FromArgb(24, 29, 39);
        var border = isSelected ? Color.FromArgb(59, 130, 246) : Color.FromArgb(38, 45, 58);
        var cardRect = new Rectangle(e.Bounds.X + 2, e.Bounds.Y + 3, e.Bounds.Width - 6, e.Bounds.Height - 6);

        using (var clearBrush = new SolidBrush(Color.FromArgb(18, 22, 30)))
        {
            g.FillRectangle(clearBrush, e.Bounds);
        }
        using (var path = RoundedCard.CreateRoundedPath(cardRect, 10))
        using (var fill = new SolidBrush(bg))
        using (var pen = new Pen(border, 1f))
        {
            g.FillPath(fill, path);
            g.DrawPath(pen, path);
        }

        var badgeRect = new Rectangle(cardRect.X + 12, cardRect.Y + 11, 28, 28);
        using (var badgeBrush = new SolidBrush(isPlayingThis ? Color.FromArgb(34, 197, 94) : Color.FromArgb(37, 99, 235)))
        {
            g.FillEllipse(badgeBrush, badgeRect);
        }
        TextRenderer.DrawText(
            g,
            isPlayingThis ? "❚❚" : "▶",
            new Font("Segoe UI", 8F),
            badgeRect,
            Color.White,
            TextFormatFlags.HorizontalCenter | TextFormatFlags.VerticalCenter
        );

        var displayName = item.Name.Replace("_made_by_darshil", "", StringComparison.OrdinalIgnoreCase);
        TextRenderer.DrawText(
            g,
            displayName,
            new Font("Segoe UI Semibold", 9.5F),
            new Rectangle(cardRect.X + 50, cardRect.Y + 7, cardRect.Width - 150, 20),
            Color.White,
            TextFormatFlags.Left | TextFormatFlags.EndEllipsis
        );

        var sub = $"{item.Created:MMM dd, HH:mm}  •  {FormatSize(item.SizeBytes)}";
        TextRenderer.DrawText(
            g,
            sub,
            new Font("Segoe UI", 8.5F),
            new Rectangle(cardRect.X + 50, cardRect.Y + 27, cardRect.Width - 150, 18),
            Color.FromArgb(148, 163, 184),
            TextFormatFlags.Left | TextFormatFlags.EndEllipsis
        );
    }

    private int _pollCounter;

    private void OnTick()
    {
        UpdatePlayerUiTick();

        if (_recorder.IsRecording)
        {
            var elapsed = DateTime.UtcNow - _recorder.StartedAtUtc;
            _statusDot.ForeColor = Color.FromArgb(248, 113, 113);
            _statusTitle.Text = $"Recording {_recorder.ActiveAppLabel}  •  {elapsed:mm\\:ss}";
            _statusSub.Text = $"Capturing System Audio + Mic → {Path.GetFileName(_settings.SaveFolder)}";
            _levelBar.Level = _recorder.CurrentPeakLevel;
            _recordBtn.Text = "Stop Recording";
            _recordBtn.NormalColor = Color.FromArgb(220, 38, 38);
            _recordBtn.HoverColor = Color.FromArgb(239, 68, 68);
        }
        else
        {
            _levelBar.Level = 0f;
            _recordBtn.Text = "Start Recording";
            _recordBtn.NormalColor = Color.FromArgb(37, 99, 235);
            _recordBtn.HoverColor = Color.FromArgb(59, 130, 246);

            if (_settings.AutoRecordEnabled)
            {
                var mode = _settings.AllAppsEnabled ? "All Apps" : "WhatsApp Only";
                _statusDot.ForeColor = Color.FromArgb(74, 222, 128);
                _statusTitle.Text = $"Armed ({mode})";
                _statusSub.Text = "Waiting for Discord, WhatsApp, Zoom, Google Meet, or Telegram calls...";
            }
            else
            {
                _statusDot.ForeColor = Color.FromArgb(250, 204, 21);
                _statusTitle.Text = "Auto-Record Paused";
                _statusSub.Text = "Enable Auto-Record in Settings or click Start Recording manually.";
            }
        }

        // Poll active call apps once per ~900ms (6 * 150ms ticks).
        _pollCounter++;
        if (_pollCounter % 6 != 0) return;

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
                _diagLabel.Text = $"Detected active call: {activeCall.AppName}";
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
            _folderLabel.Text = _settings.SaveFolder;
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
        if (Directory.Exists(_settings.SaveFolder))
        {
            var files = Directory.EnumerateFiles(_settings.SaveFolder)
                .Where(f => f.EndsWith(".m4a", StringComparison.OrdinalIgnoreCase) ||
                            f.EndsWith(".wav", StringComparison.OrdinalIgnoreCase))
                .Select(f => new FileInfo(f))
                .OrderByDescending(fi => fi.LastWriteTimeUtc);

            foreach (var fi in files)
            {
                _recordingsList.Items.Add(new RecordingEntry(fi.FullName, fi.Name, fi.LastWriteTime, fi.Length));
            }
        }
        _emptyLabel.Visible = _recordingsList.Items.Count == 0;
    }

    private void UpdatePlayerHeaderForSelection()
    {
        if (_playingPath != null) return;
        if (_recordingsList.SelectedItem is RecordingEntry entry)
        {
            _playerTitle.Text = entry.Name.Replace("_made_by_darshil", "", StringComparison.OrdinalIgnoreCase);
        }
    }

    private void ToggleInlinePlaySelected()
    {
        if (_playingPath != null && _waveOut != null)
        {
            if (_waveOut.PlaybackState == PlaybackState.Playing)
            {
                _waveOut.Pause();
                _playerPlayBtn.Text = "▶";
            }
            else
            {
                _waveOut.Play();
                _playerPlayBtn.Text = "❚❚";
            }
            _recordingsList.Invalidate();
            return;
        }
        PlaySelectedRecording();
    }

    private void PlaySelectedRecording()
    {
        var entry = _recordingsList.SelectedItem as RecordingEntry
            ?? (_recordingsList.Items.Count > 0 ? _recordingsList.Items[0] as RecordingEntry : null);
        if (entry == null || !File.Exists(entry.FullPath)) return;

        if (_playingPath == entry.FullPath && _waveOut != null)
        {
            ToggleInlinePlaySelected();
            return;
        }

        StopInlinePlayer();
        try
        {
            _audioReader = new AudioFileReader(entry.FullPath);
            _waveOut = new WaveOutEvent();
            _waveOut.Init(_audioReader);
            _waveOut.PlaybackStopped += (_, _) => BeginInvoke(() =>
            {
                _playerPlayBtn.Text = "▶";
                _recordingsList.Invalidate();
            });
            _playingPath = entry.FullPath;
            _playerTitle.Text = entry.Name.Replace("_made_by_darshil", "", StringComparison.OrdinalIgnoreCase);
            _playerSeek.Maximum = Math.Max(1, (int)_audioReader.TotalTime.TotalSeconds);
            _playerSeek.Value = 0;
            _waveOut.Play();
            _playerPlayBtn.Text = "❚❚";
            _recordingsList.Invalidate();
        }
        catch (Exception ex)
        {
            StopInlinePlayer();
            _diagLabel.Text = $"Playback error: {ex.Message}";
        }
    }

    private void SeekAudio(int seconds)
    {
        if (_audioReader == null) return;
        _audioReader.CurrentTime = TimeSpan.FromSeconds(Math.Clamp(seconds, 0, (int)_audioReader.TotalTime.TotalSeconds));
    }

    private void UpdatePlayerUiTick()
    {
        if (_audioReader == null || _waveOut == null) return;
        var cur = _audioReader.CurrentTime;
        var tot = _audioReader.TotalTime;
        _playerTime.Text = $"{cur:mm\\:ss} / {tot:mm\\:ss}";
        if (!_isSeeking)
        {
            int sec = Math.Clamp((int)cur.TotalSeconds, _playerSeek.Minimum, _playerSeek.Maximum);
            _playerSeek.Value = sec;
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
        _playerPlayBtn.Text = "▶";
        _playerTime.Text = "00:00 / 00:00";
        _playerSeek.Value = 0;
        _recordingsList.Invalidate();
    }

    private void DeleteSelectedRecording()
    {
        if (_recordingsList.SelectedItem is not RecordingEntry entry || !File.Exists(entry.FullPath)) return;
        if (MessageBox.Show(this, $"Delete {entry.Name}?", "Confirm Delete", MessageBoxButtons.YesNo) == DialogResult.Yes)
        {
            if (_playingPath == entry.FullPath) StopInlinePlayer();
            File.Delete(entry.FullPath);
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

    private static string FormatSize(long bytes)
    {
        double kb = bytes / 1024.0;
        return kb < 1024.0 ? $"{kb:0} KB" : $"{kb / 1024.0:0.0} MB";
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
        StopInlinePlayer();
        _recorder.Dispose();
        _trayIcon.Dispose();
        base.OnFormClosing(e);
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
        using var capsule = RoundedCard.CreateRoundedPath(new Rectangle(12, 6, 8, 12), 4);
        g.FillPath(fill, capsule);
        g.DrawArc(pen, 9, 10, 14, 11, 0, 180);
        g.DrawLine(pen, 16, 21, 16, 26);
        g.DrawLine(pen, 12, 26, 20, 26);
        return Icon.FromHandle(bmp.GetHicon());
    }
}
