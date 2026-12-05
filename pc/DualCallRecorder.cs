using System.Diagnostics;
using NAudio.CoreAudioApi;
using NAudio.Wave;
using NAudio.Wave.SampleProviders;

namespace CallRecordPC;

public sealed class DualCallRecorder : IDisposable
{
    private const int TargetSampleRate = 44100;
    private const int TargetChannels = 2;

    private WasapiLoopbackCapture? _loopbackCapture;
    private WasapiCapture? _micCapture;
    private WaveFileWriter? _tempWavWriter;
    private CancellationTokenSource? _mixCts;
    private Task? _mixTask;

    private string? _tempWavPath;
    private string? _finalOutputPath;
    private readonly object _lock = new();

    public bool IsRecording { get; private set; }
    public string ActiveAppLabel { get; private set; } = string.Empty;
    public DateTime StartedAtUtc { get; private set; }

    public event Action<string>? RecordingSaved;
    public event Action<string>? RecordingError;

    public void Start(string appLabel, string saveFolder)
    {
        lock (_lock)
        {
            if (IsRecording) return;

            Directory.CreateDirectory(saveFolder);
            var safeLabel = Sanitize(appLabel);
            var stamp = DateTime.Now.ToString("yyyyMMdd_HHmmss");
            var baseName = string.IsNullOrWhiteSpace(safeLabel)
                ? $"Call_{stamp}_made_by_darshil"
                : $"{safeLabel}_{stamp}_made_by_darshil";

            _tempWavPath = Path.Combine(Path.GetTempPath(), $"{baseName}_{Guid.NewGuid():N}.wav");
            _finalOutputPath = Path.Combine(saveFolder, $"{baseName}.m4a");

            try
            {
                var loopback = new WasapiLoopbackCapture();
                var loopbackBuffer = new BufferedWaveProvider(loopback.WaveFormat)
                {
                    DiscardOnBufferOverflow = true,
                    ReadFully = true,
                };
                loopback.DataAvailable += (_, e) =>
                {
                    if (e.BytesRecorded > 0)
                        loopbackBuffer.AddSamples(e.Buffer, 0, e.BytesRecorded);
                };

                WasapiCapture? mic = null;
                BufferedWaveProvider? micBuffer = null;
                try
                {
                    mic = new WasapiCapture();
                    micBuffer = new BufferedWaveProvider(mic.WaveFormat)
                    {
                        DiscardOnBufferOverflow = true,
                        ReadFully = true,
                    };
                    mic.DataAvailable += (_, e) =>
                    {
                        if (e.BytesRecorded > 0)
                            micBuffer.AddSamples(e.Buffer, 0, e.BytesRecorded);
                    };
                }
                catch
                {
                    mic?.Dispose();
                    mic = null;
                    micBuffer = null;
                }

                var inputs = new List<ISampleProvider>
                {
                    NormalizeToTarget(loopbackBuffer.ToSampleProvider())
                };
                if (micBuffer != null)
                {
                    inputs.Add(NormalizeToTarget(micBuffer.ToSampleProvider()));
                }

                var mixer = new MixingSampleProvider(inputs) { ReadFully = true };
                var targetFormat = WaveFormat.CreateIeeeFloatWaveFormat(TargetSampleRate, TargetChannels);
                _tempWavWriter = new WaveFileWriter(_tempWavPath, targetFormat);

                _loopbackCapture = loopback;
                _micCapture = mic;
                _mixCts = new CancellationTokenSource();

                ActiveAppLabel = string.IsNullOrWhiteSpace(appLabel) ? "Call" : appLabel;
                StartedAtUtc = DateTime.UtcNow;
                IsRecording = true;

                loopback.StartRecording();
                mic?.StartRecording();

                var token = _mixCts.Token;
                _mixTask = Task.Run(() => MixLoop(mixer, _tempWavWriter, token), token);
            }
            catch (Exception ex)
            {
                CleanupCaptureResources();
                IsRecording = false;
                RecordingError?.Invoke($"Failed to start audio capture: {ex.Message}");
            }
        }
    }

    public void Stop()
    {
        string? wavPath;
        string? m4aPath;

        lock (_lock)
        {
            if (!IsRecording) return;
            IsRecording = false;

            _mixCts?.Cancel();
            try { _mixTask?.Wait(1500); } catch { /* ignore */ }

            CleanupCaptureResources();
            wavPath = _tempWavPath;
            m4aPath = _finalOutputPath;
            _tempWavPath = null;
            _finalOutputPath = null;
            ActiveAppLabel = string.Empty;
        }

        if (!string.IsNullOrEmpty(wavPath) && !string.IsNullOrEmpty(m4aPath) && File.Exists(wavPath))
        {
            Task.Run(() => FinalizeAudioFile(wavPath, m4aPath));
        }
    }

    private void FinalizeAudioFile(string wavPath, string m4aPath)
    {
        try
        {
            var info = new FileInfo(wavPath);
            if (info.Length < 4096)
            {
                File.Delete(wavPath);
                return;
            }

            try
            {
                using var reader = new AudioFileReader(wavPath);
                MediaFoundationEncoder.EncodeToAac(reader, m4aPath, 128000);
                File.Delete(wavPath);
                RecordingSaved?.Invoke(m4aPath);
            }
            catch
            {
                // Fallback to WAV if Windows Media Foundation AAC codec is unavailable.
                var fallbackWav = Path.ChangeExtension(m4aPath, ".wav");
                File.Move(wavPath, fallbackWav, overwrite: true);
                RecordingSaved?.Invoke(fallbackWav);
            }
        }
        catch (Exception ex)
        {
            RecordingError?.Invoke($"Failed saving recording: {ex.Message}");
            try { if (File.Exists(wavPath)) File.Delete(wavPath); } catch { /* ignore */ }
        }
    }

    private static void MixLoop(ISampleProvider mixer, WaveFileWriter writer, CancellationToken token)
    {
        var sw = Stopwatch.StartNew();
        long samplesWrittenPerChannel = 0;
        var floatBuffer = new float[TargetSampleRate * TargetChannels / 10]; // 100ms chunks

        while (!token.IsCancellationRequested)
        {
            var targetTotalSamples = (long)(sw.Elapsed.TotalSeconds * TargetSampleRate);
            var delta = targetTotalSamples - samplesWrittenPerChannel;
            if (delta > 0)
            {
                var framesToRead = (int)Math.Min(delta, floatBuffer.Length / TargetChannels);
                var samplesToRead = framesToRead * TargetChannels;
                var read = mixer.Read(floatBuffer, 0, samplesToRead);
                if (read > 0)
                {
                    writer.WriteSamples(floatBuffer, 0, read);
                    samplesWrittenPerChannel += read / TargetChannels;
                }
            }
            Thread.Sleep(20);
        }
    }

    private static ISampleProvider NormalizeToTarget(ISampleProvider source)
    {
        ISampleProvider stereo = source.WaveFormat.Channels switch
        {
            1 => new MonoToStereoSampleProvider(source),
            2 => source,
            _ => new MultiplexingSampleProvider([source], TargetChannels)
        };

        if (stereo.WaveFormat.SampleRate != TargetSampleRate)
        {
            stereo = new WdlResamplingSampleProvider(stereo, TargetSampleRate);
        }
        return stereo;
    }

    private void CleanupCaptureResources()
    {
        try { _loopbackCapture?.StopRecording(); } catch { /* ignore */ }
        try { _micCapture?.StopRecording(); } catch { /* ignore */ }
        _loopbackCapture?.Dispose();
        _micCapture?.Dispose();
        _loopbackCapture = null;
        _micCapture = null;

        try { _tempWavWriter?.Flush(); } catch { /* ignore */ }
        _tempWavWriter?.Dispose();
        _tempWavWriter = null;

        _mixCts?.Dispose();
        _mixCts = null;
        _mixTask = null;
    }

    private static string Sanitize(string raw)
    {
        var invalid = Path.GetInvalidFileNameChars();
        var cleaned = new string(raw.Trim().Select(c => invalid.Contains(c) ? '_' : c).ToArray());
        return cleaned.Replace(' ', '_');
    }

    public void Dispose()
    {
        Stop();
    }
}
