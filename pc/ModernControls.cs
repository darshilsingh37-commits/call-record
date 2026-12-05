using System.ComponentModel;
using System.Drawing;
using System.Drawing.Drawing2D;

namespace CallRecordPC;

public sealed class RoundedCard : Panel
{
    [DesignerSerializationVisibility(DesignerSerializationVisibility.Hidden)]
    public int CornerRadius { get; set; } = 14;

    [DesignerSerializationVisibility(DesignerSerializationVisibility.Hidden)]
    public Color FillColor { get; set; } = Color.FromArgb(24, 28, 36);

    [DesignerSerializationVisibility(DesignerSerializationVisibility.Hidden)]
    public Color BorderColor { get; set; } = Color.FromArgb(42, 49, 64);

    public RoundedCard()
    {
        DoubleBuffered = true;
        BackColor = Color.Transparent;
    }

    protected override void OnPaint(PaintEventArgs e)
    {
        base.OnPaint(e);
        e.Graphics.SmoothingMode = SmoothingMode.AntiAlias;
        var rect = new Rectangle(0, 0, Width - 1, Height - 1);
        using var path = CreateRoundedPath(rect, CornerRadius);
        using var fill = new SolidBrush(FillColor);
        using var border = new Pen(BorderColor, 1f);
        e.Graphics.FillPath(fill, path);
        e.Graphics.DrawPath(border, path);
    }

    internal static GraphicsPath CreateRoundedPath(Rectangle rect, int radius)
    {
        var path = new GraphicsPath();
        int d = Math.Max(2, radius * 2);
        path.AddArc(rect.X, rect.Y, d, d, 180, 90);
        path.AddArc(rect.Right - d, rect.Y, d, d, 270, 90);
        path.AddArc(rect.Right - d, rect.Bottom - d, d, d, 0, 90);
        path.AddArc(rect.X, rect.Bottom - d, d, d, 90, 90);
        path.CloseFigure();
        return path;
    }
}

public sealed class PillButton : Button
{
    private bool _hovered;

    [DesignerSerializationVisibility(DesignerSerializationVisibility.Hidden)]
    public int CornerRadius { get; set; } = 10;

    [DesignerSerializationVisibility(DesignerSerializationVisibility.Hidden)]
    public Color NormalColor { get; set; } = Color.FromArgb(37, 99, 235);

    [DesignerSerializationVisibility(DesignerSerializationVisibility.Hidden)]
    public Color HoverColor { get; set; } = Color.FromArgb(59, 130, 246);

    public PillButton()
    {
        FlatStyle = FlatStyle.Flat;
        FlatAppearance.BorderSize = 0;
        Cursor = Cursors.Hand;
        ForeColor = Color.White;
        Font = new Font("Segoe UI Semibold", 9.5F);
        DoubleBuffered = true;
    }

    protected override void OnMouseEnter(EventArgs e)
    {
        _hovered = true;
        Invalidate();
        base.OnMouseEnter(e);
    }

    protected override void OnMouseLeave(EventArgs e)
    {
        _hovered = false;
        Invalidate();
        base.OnMouseLeave(e);
    }

    protected override void OnPaint(PaintEventArgs e)
    {
        e.Graphics.SmoothingMode = SmoothingMode.AntiAlias;
        e.Graphics.Clear(Parent?.BackColor ?? Color.FromArgb(24, 28, 36));
        var rect = new Rectangle(0, 0, Width - 1, Height - 1);
        using var path = RoundedCard.CreateRoundedPath(rect, CornerRadius);
        using var brush = new SolidBrush(Enabled ? (_hovered ? HoverColor : NormalColor) : Color.FromArgb(51, 65, 85));
        e.Graphics.FillPath(brush, path);

        TextRenderer.DrawText(
            e.Graphics,
            Text,
            Font,
            rect,
            Enabled ? ForeColor : Color.FromArgb(148, 163, 184),
            TextFormatFlags.HorizontalCenter | TextFormatFlags.VerticalCenter | TextFormatFlags.EndEllipsis
        );
    }
}

public sealed class ToggleSwitch : Control
{
    private bool _checked;

    [DesignerSerializationVisibility(DesignerSerializationVisibility.Hidden)]
    public bool Checked
    {
        get => _checked;
        set
        {
            if (_checked == value) return;
            _checked = value;
            Invalidate();
            CheckedChanged?.Invoke(this, EventArgs.Empty);
        }
    }

    [DesignerSerializationVisibility(DesignerSerializationVisibility.Hidden)]
    public Color OnColor { get; set; } = Color.FromArgb(34, 197, 94);

    [DesignerSerializationVisibility(DesignerSerializationVisibility.Hidden)]
    public Color OffColor { get; set; } = Color.FromArgb(55, 65, 81);

    public event EventHandler? CheckedChanged;

    public ToggleSwitch()
    {
        Size = new Size(46, 24);
        Cursor = Cursors.Hand;
        DoubleBuffered = true;
    }

    protected override void OnClick(EventArgs e)
    {
        Checked = !Checked;
        base.OnClick(e);
    }

    protected override void OnPaint(PaintEventArgs e)
    {
        e.Graphics.SmoothingMode = SmoothingMode.AntiAlias;
        e.Graphics.Clear(Parent?.BackColor ?? Color.FromArgb(24, 28, 36));
        var trackRect = new Rectangle(0, 0, Width - 1, Height - 1);
        using var trackPath = RoundedCard.CreateRoundedPath(trackRect, (Height - 1) / 2);
        using var trackBrush = new SolidBrush(Checked ? OnColor : OffColor);
        e.Graphics.FillPath(trackBrush, trackPath);

        int knobSize = Height - 6;
        int knobX = Checked ? Width - knobSize - 3 : 3;
        using var knobBrush = new SolidBrush(Color.White);
        e.Graphics.FillEllipse(knobBrush, knobX, 3, knobSize, knobSize);
    }
}

public sealed class LiveLevelBar : Control
{
    private float _level;

    [DesignerSerializationVisibility(DesignerSerializationVisibility.Hidden)]
    public float Level
    {
        get => _level;
        set
        {
            _level = Math.Clamp(value, 0f, 1f);
            Invalidate();
        }
    }

    [DesignerSerializationVisibility(DesignerSerializationVisibility.Hidden)]
    public Color ActiveColor { get; set; } = Color.FromArgb(248, 113, 113);

    public LiveLevelBar()
    {
        Height = 8;
        DoubleBuffered = true;
    }

    protected override void OnPaint(PaintEventArgs e)
    {
        e.Graphics.SmoothingMode = SmoothingMode.AntiAlias;
        e.Graphics.Clear(Parent?.BackColor ?? Color.FromArgb(24, 28, 36));
        var bg = new Rectangle(0, 0, Width - 1, Height - 1);
        using var bgPath = RoundedCard.CreateRoundedPath(bg, 4);
        using var bgBrush = new SolidBrush(Color.FromArgb(38, 45, 58));
        e.Graphics.FillPath(bgBrush, bgPath);

        int fillW = (int)(Width * _level);
        if (fillW > 4)
        {
            var fg = new Rectangle(0, 0, fillW - 1, Height - 1);
            using var fgPath = RoundedCard.CreateRoundedPath(fg, 4);
            using var fgBrush = new SolidBrush(ActiveColor);
            e.Graphics.FillPath(fgBrush, fgPath);
        }
    }
}
