using System.Diagnostics;
using NAudio.CoreAudioApi;
using NAudio.Wave;
using NAudio.Wave.SampleProviders;

namespace CallRecordPC;

public sealed class DualCallRecorder : IDisposable
{
    private const int TargetSampleRate = 44100;
    private const int TargetChannels = 2;

    private readonly List<IWaveIn> _activeCaptures = [];
    private WaveFileWriter? _tempWavWriter;
    private CancellationTokenSource? _mixCts;
    private Task? _mixTask;

    private string? _tempWavPath;
    private string? _finalOutputPath;
    private readonly object _lock = new();

    public bool IsRecording { get; private set; }
    public string ActiveAppLabel { get; private set; } = string.Empty;
    public DateTime StartedAtUtc { get; private set; }
    public float CurrentPeakLevel { get; private set; }

    public static string GetActiveAudioSummary()
    {
        try
        {
            using var en = new MMDeviceEnumerator();
            var render = en.GetDefaultAudioEndpoint(DataFlow.Render, Role.Communications).FriendlyName;
            var capture = en.GetDefaultAudioEndpoint(DataFlow.Capture, Role.Communications).FriendlyName;
            return $"Output: {render}  •  Mic: {capture}";
        }
        catch
        {
            return "Audio devices ready";
        }
    }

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
                var sampleInputs = new List<ISampleProvider>();
                using var enumerator = new MMDeviceEnumerator();

                // Capture BOTH Communications and Multimedia render endpoints (handles Bluetooth HFP + speakers).
                var renderIds = new HashSet<string>(StringComparer.OrdinalIgnoreCase);
                foreach (var role in new[] { Role.Communications, Role.Multimedia })
                {
                    try
                    {
                        var renderDevice = enumerator.GetDefaultAudioEndpoint(DataFlow.Render, role);
                        if (renderIds.Add(renderDevice.ID))
                        {
                            var loopback = new WasapiLoopbackCapture(renderDevice);
                            var buffer = AttachCapture(loopback);
                            sampleInputs.Add(NormalizeToTarget(buffer.ToSampleProvider()));
                        }
                        else
                        {
                            renderDevice.Dispose();
                        }
                    }
                    catch
                    {
                        // Endpoint may not exist on all systems.
                    }
                }

                // Capture Communications microphone (fallback Console).
                foreach (var role in new[] { Role.Communications, Role.Console })
                {
                    try
                    {
                        var micDevice = enumerator.GetDefaultAudioEndpoint(DataFlow.Capture, role);
                        var mic = new WasapiCapture(micDevice);
                        var buffer = AttachCapture(mic);
                        sampleInputs.Add(NormalizeToTarget(buffer.ToSampleProvider()));
                        break;
                    }
                    catch
                    {
                        // Try next role if unavailable.
                    }
                }

                if (sampleInputs.Count == 0)
                {
                    throw new InvalidOperationException("No active audio render or capture device found.");
                }

                var mixer = new MixingSampleProvider(sampleInputs) { ReadFully = true };
                // Use 16-bit PCM WAV so MediaFoundation AAC conversion succeeds cleanly on every Windows build.
                _tempWavWriter = new WaveFileWriter(_tempWavPath, new WaveFormat(TargetSampleRate, 16, TargetChannels));

                _mixCts = new CancellationTokenSource();
                ActiveAppLabel = string.IsNullOrWhiteSpace(appLabel) ? "Call" : appLabel;
                StartedAtUtc = DateTime.UtcNow;
                IsRecording = true;

                foreach (var cap in _activeCaptures)
                {
                    cap.StartRecording();
                }

                var token = _mixCts.Token;
                var pcmProvider = new SampleToWaveProvider16(mixer);
                _mixTask = Task.Run(() => MixLoop(pcmProvider, _tempWavWriter, token), token);
            }
            catch (Exception ex)
            {
                CleanupCaptureResources();
                IsRecording = false;
                RecordingError?.Invoke($"Audio capture error: {ex.Message}");
            }
        }
    }

    private BufferedWaveProvider AttachCapture(IWaveIn capture)
    {
        var buffer = new BufferedWaveProvider(capture.WaveFormat)
        {
            DiscardOnBufferOverflow = true,
            ReadFully = true,
            BufferDuration = TimeSpan.FromSeconds(2),
        };
        capture.DataAvailable += (_, e) =>
        {
            if (e.BytesRecorded > 0)
            {
                buffer.AddSamples(e.Buffer, 0, e.BytesRecorded);
            }
        };
        _activeCaptures.Add(capture);
        return buffer;
    }

    public void Stop()
    {
        string? wavPath;
        string? m4aPath;

        lock (_lock)
        {
            if (!IsRecording) return;
            IsRecording = false;
            CurrentPeakLevel = 0f;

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

    private void MixLoop(IWaveProvider pcmProvider, WaveFileWriter writer, CancellationToken token)
    {
        var sw = Stopwatch.StartNew();
        long bytesWritten = 0;
        const int bytesPerFrame = TargetChannels * 2; // 16-bit stereo = 4 bytes/frame
        const int bytesPerSecond = TargetSampleRate * bytesPerFrame;
        var byteBuffer = new byte[bytesPerSecond / 10]; // 100ms chunk

        while (!token.IsCancellationRequested)
        {
            var targetBytes = ((long)(sw.Elapsed.TotalSeconds * TargetSampleRate)) * bytesPerFrame;
            var delta = targetBytes - bytesWritten;
            if (delta > 0)
            {
                var toRead = (int)Math.Min(delta, byteBuffer.Length);
                toRead -= toRead % bytesPerFrame;
                if (toRead > 0)
                {
                    var read = pcmProvider.Read(byteBuffer, 0, toRead);
                    if (read > 0)
                    {
                        writer.Write(byteBuffer, 0, read);
                        bytesWritten += read;
                        CurrentPeakLevel = ComputePeak(byteBuffer, read);
                    }
                }
            }
            Thread.Sleep(20);
        }
    }

    private static float ComputePeak(byte[] pcm16, int count)
    {
        short maxSample = 0;
        for (int i = 0; i + 1 < count; i += 4)
        {
            short sample = (short)(pcm16[i] | (pcm16[i + 1] << 8));
            short abs = sample == short.MinValue ? short.MaxValue : Math.Abs(sample);
            if (abs > maxSample) maxSample = abs;
        }
        return Math.Clamp((maxSample / 32767f) * 2.5f, 0f, 1f);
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
        foreach (var cap in _activeCaptures)
        {
            try { cap.StopRecording(); } catch { /* ignore */ }
            cap.Dispose();
        }
        _activeCaptures.Clear();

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
