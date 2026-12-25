import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.UIManager;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Point;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class SpeechReaderApp {
    private static final Font UI_FONT = new Font("Microsoft YaHei UI", Font.PLAIN, 16);
    private static final String CARD_TYPING = "typing";
    private static final String CARD_HANDWRITING = "handwriting";
    private static final int RECOGNITION_DELAY_MS = 900;

    private final PlaceholderTextArea textArea = new PlaceholderTextArea("在此输入文本");
    private final JButton speakButton = new JButton("朗读");
    private final JButton stopButton = new JButton("停止");
    private final ModeSwitch modeSwitch = new ModeSwitch(this::switchMode);
    private final JLabel statusLabel = new JLabel("请输入文字");
    private final JPanel contentPanel = new JPanel();
    private final CardLayout contentLayout = new CardLayout();
    private final HandwritingPanel handwritingPanel;
    private final Timer recognitionTimer;
    private final ExecutorService inkExecutor = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "ink-recognizer");
        thread.setDaemon(true);
        return thread;
    });

    private final Object speechLock = new Object();
    private ReadingSession currentSpeech;

    private boolean handwritingMode;
    private String handwritingBaseText = "";
    private String recognizedHandwriting = "";
    private long inkRevision;
    private long recognizedRevision = -1;
    private boolean recognitionInFlight;
    private boolean speakAfterRecognition;

    public SpeechReaderApp() {
        handwritingPanel = new HandwritingPanel(this::onStrokeStarted, this::onStrokeFinished, this::onHandwritingCleared);
        recognitionTimer = new Timer(RECOGNITION_DELAY_MS, e -> requestRecognition(false));
        recognitionTimer.setRepeats(false);
    }

    public static void main(String[] args) {
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception ignored) {
        }
        SwingUtilities.invokeLater(() -> new SpeechReaderApp().showWindow());
    }

    private void showWindow() {
        JFrame frame = new JFrame("语言朗读 by:wweerr2233");
        frame.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);

        textArea.setFont(UI_FONT);

        speakButton.setFont(UI_FONT);
        stopButton.setFont(UI_FONT);
        stopButton.setEnabled(false);

        statusLabel.setFont(UI_FONT);
        statusLabel.setPreferredSize(new Dimension(160, 30));
        statusLabel.setMinimumSize(new Dimension(60, 28));
        statusLabel.setToolTipText("请输入文字");

        modeSwitch.setFont(UI_FONT);
        modeSwitch.setToolTipText("点击切换 打字 / 手写");

        JPanel togglePanel = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 0));
        togglePanel.setOpaque(false);
        togglePanel.add(modeSwitch);

        JPanel buttonPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        buttonPanel.add(speakButton);
        buttonPanel.add(stopButton);

        JPanel bottomPanel = new JPanel(new BorderLayout(8, 0));
        bottomPanel.setBorder(BorderFactory.createEmptyBorder(8, 10, 10, 10));
        bottomPanel.add(statusLabel, BorderLayout.WEST);
        bottomPanel.add(togglePanel, BorderLayout.CENTER);
        bottomPanel.add(buttonPanel, BorderLayout.EAST);

        contentPanel.setLayout(contentLayout);
        JScrollPane scrollPane = new JScrollPane(textArea);
        scrollPane.setBorder(BorderFactory.createEmptyBorder());
        contentPanel.add(scrollPane, CARD_TYPING);
        contentPanel.add(handwritingPanel, CARD_HANDWRITING);
        contentLayout.show(contentPanel, CARD_TYPING);

        frame.setLayout(new BorderLayout());
        frame.add(contentPanel, BorderLayout.CENTER);
        frame.add(bottomPanel, BorderLayout.SOUTH);

        speakButton.addActionListener(e -> onSpeakClicked());
        stopButton.addActionListener(e -> stopByUser());
        frame.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                shutdownAndDispose(frame);
            }
        });

        frame.setMinimumSize(new Dimension(560, 320));
        frame.pack();
        frame.setLocationRelativeTo(null);
        frame.setVisible(true);
        SwingUtilities.invokeLater(frame::requestFocus);
    }

    private void switchMode(boolean toHandwriting) {
        if (handwritingMode == toHandwriting) {
            return;
        }
        handwritingMode = toHandwriting;
        recognitionTimer.stop();
        inkRevision++;
        recognizedRevision = -1;
        speakAfterRecognition = false;

        if (toHandwriting) {
            handwritingBaseText = textArea.getText();
            recognizedHandwriting = "";
            handwritingPanel.clearStrokes();
            contentLayout.show(contentPanel, CARD_HANDWRITING);
            modeSwitch.setHandwritingMode(true);
            setStatus("手写模式");
            SwingUtilities.invokeLater(() -> {
                contentPanel.revalidate();
                contentPanel.repaint();
                handwritingPanel.requestFocusInWindow();
            });
        } else {
            contentLayout.show(contentPanel, CARD_TYPING);
            modeSwitch.setHandwritingMode(false);
            handwritingPanel.clearStrokes();
            recognizedHandwriting = "";
            setStatus("打字模式");
            SwingUtilities.invokeLater(() -> {
                textArea.setCaretPosition(textArea.getDocument().getLength());
                textArea.requestFocusInWindow();
            });
        }
    }

    private void onStrokeStarted() {
        if (!handwritingMode) {
            return;
        }
        recognitionTimer.stop();
        inkRevision++;
        recognizedRevision = -1;
        setStatus("正在手写…");
    }

    private void onStrokeFinished() {
        if (!handwritingMode) {
            return;
        }
        inkRevision++;
        recognizedRevision = -1;
        setStatus("正在手写…");
        recognitionTimer.restart();
    }

    private void onHandwritingCleared() {
        if (!handwritingMode) {
            return;
        }
        recognitionTimer.stop();
        inkRevision++;
        recognizedRevision = -1;
        speakAfterRecognition = false;
        recognizedHandwriting = "";
        textArea.setText(handwritingBaseText);
        setStatus("已清空手写区域");
    }

    private void onSpeakClicked() {
        if (!handwritingMode) {
            startSpeaking();
            return;
        }
        if (handwritingPanel.hasStrokes()) {
            stopCurrent();
            requestRecognition(true);
        } else {
            speakTypingTextOrPrompt();
        }
    }

    private void requestRecognition(boolean speakWhenDone) {
        if (speakWhenDone) {
            speakAfterRecognition = true;
        }
        if (!handwritingMode) {
            return;
        }
        if (!handwritingPanel.hasStrokes()) {
            recognitionTimer.stop();
            if (speakAfterRecognition) {
                speakAfterRecognition = false;
                speakTypingTextOrPrompt();
            }
            return;
        }
        if (recognizedRevision == inkRevision && !recognitionInFlight) {
            if (speakAfterRecognition) {
                speakAfterRecognition = false;
                if (recognizedHandwriting.isEmpty()) {
                    setStatus("未识别出文字");
                } else {
                    startSpeaking();
                }
            }
            return;
        }
        if (recognitionInFlight) {
            return;
        }
        startRecognitionTask();
    }

    private void startRecognitionTask() {
        if (!handwritingMode || !handwritingPanel.hasStrokes()) {
            return;
        }
        long revision = inkRevision;
        List<List<Point>> snapshot = handwritingPanel.copyStrokes();
        if (snapshot.isEmpty()) {
            return;
        }

        recognitionInFlight = true;
        setStatus("正在识别手写内容…");
        inkExecutor.submit(() -> {
            String result = null;
            String error = null;
            try {
                result = InkRecognizer.recognize(snapshot);
            } catch (Exception ex) {
                error = ex.getMessage();
                if (error == null || error.isBlank()) {
                    error = ex.getClass().getSimpleName();
                }
            }
            final String finalResult = result;
            final String finalError = error;
            SwingUtilities.invokeLater(() -> handleRecognitionFinished(revision, finalResult, finalError));
        });
    }

    private void handleRecognitionFinished(long revision, String result, String error) {
        recognitionInFlight = false;
        if (!handwritingMode) {
            speakAfterRecognition = false;
            return;
        }

        boolean latest = (revision == inkRevision);
        if (!latest) {
            if (handwritingPanel.hasStrokes() && !handwritingPanel.isDrawing() && !recognitionTimer.isRunning()) {
                startRecognitionTask();
            }
            return;
        }

        if (error == null) {
            recognizedRevision = revision;
            recognizedHandwriting = result == null ? "" : result;
            textArea.setText(handwritingBaseText + recognizedHandwriting);
            if (!speakAfterRecognition) {
                setStatus(recognizedHandwriting.isEmpty() ? "未识别出文字" : "识别结果：" + recognizedHandwriting);
            }
        } else {
            recognizedRevision = -1;
            if (!speakAfterRecognition) {
                setStatus("手写识别失败：" + error);
            }
        }

        if (speakAfterRecognition) {
            speakAfterRecognition = false;
            if (error != null) {
                setStatus("手写识别失败：" + error);
            } else if (!recognizedHandwriting.isEmpty()) {
                startSpeaking();
            } else {
                setStatus("未识别出文字");
            }
        }
    }

    private void speakTypingTextOrPrompt() {
        if (textArea.getText().strip().isEmpty()) {
            setStatus("请输入文字或先手写");
            return;
        }
        startSpeaking();
    }

    private void startSpeaking() {
        String text = textArea.getText().strip();
        if (text.isEmpty()) {
            setStatus("请先输入要朗读的文字。");
            if (!handwritingMode) {
                textArea.requestFocusInWindow();
            }
            return;
        }

        stopCurrent();

        Path textFile = null;
        Process process;
        try {
            textFile = Files.createTempFile("speech-reader-", ".txt");
            Files.writeString(textFile, text, StandardCharsets.UTF_8);
            process = createSpeechProcess(textFile).start();
        } catch (IOException e) {
            deleteQuietly(textFile);
            setStatus("调用系统朗读失败：" + e.getMessage());
            return;
        }

        ReadingSession session = new ReadingSession(process, textFile);
        synchronized (speechLock) {
            currentSpeech = session;
        }
        setStatus("正在朗读…");
        stopButton.setEnabled(true);

        Thread waiter = new Thread(() -> waitForSpeech(session), "speech-waiter");
        waiter.setDaemon(true);
        waiter.start();
    }

    private void stopByUser() {
        speakAfterRecognition = false;
        ReadingSession session;
        synchronized (speechLock) {
            session = currentSpeech;
            currentSpeech = null;
        }
        if (session == null) {
            setStatus("当前没有正在朗读的内容。");
            stopButton.setEnabled(false);
            return;
        }
        session.cancel();
        setStatus("已停止朗读。");
        stopButton.setEnabled(false);
    }

    private void stopCurrent() {
        ReadingSession session;
        synchronized (speechLock) {
            session = currentSpeech;
            currentSpeech = null;
        }
        if (session != null) {
            session.cancel();
        }
        stopButton.setEnabled(false);
    }

    private void waitForSpeech(ReadingSession session) {
        int exitCode = -1;
        try {
            exitCode = session.process.waitFor();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            session.cancel();
        } finally {
            deleteQuietly(session.textFile);
        }

        boolean wasCurrent;
        synchronized (speechLock) {
            wasCurrent = (currentSpeech == session);
            if (wasCurrent) {
                currentSpeech = null;
            }
        }
        if (!wasCurrent) {
            return;
        }

        final int code = exitCode;
        SwingUtilities.invokeLater(() -> {
            stopButton.setEnabled(false);
            if (code == 0) {
                setStatus("朗读完成。");
            } else {
                setStatus("朗读失败（退出码 " + code + "）。");
            }
        });
    }

    private static ProcessBuilder createSpeechProcess(Path textFile) {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        ProcessBuilder builder;

        if (os.contains("win")) {
            String script = ""
                    + "$ErrorActionPreference='Stop';"
                    + "Add-Type -AssemblyName System.Speech;"
                    + "$text=[System.IO.File]::ReadAllText($env:SPEECH_READER_TEXT,[System.Text.Encoding]::UTF8);"
                    + "if([string]::IsNullOrWhiteSpace($text)){exit 0};"
                    + "$synth=New-Object System.Speech.Synthesis.SpeechSynthesizer;"
                    + "try{"
                    + "$zh=$synth.GetInstalledVoices()|Where-Object{$_.Enabled -and $_.VoiceInfo.Culture.Name -like 'zh-*'}|Select-Object -First 1;"
                    + "if($null -ne $zh){$synth.SelectVoice($zh.VoiceInfo.Name)};"
                    + "$synth.Speak($text)"
                    + "}finally{$synth.Dispose()}";
            builder = new ProcessBuilder(
                    "powershell.exe", "-NoProfile", "-NonInteractive",
                    "-ExecutionPolicy", "Bypass", "-Command", script
            );
            builder.environment().put("SPEECH_READER_TEXT", textFile.toAbsolutePath().toString());
        } else if (os.contains("mac")) {
            builder = new ProcessBuilder("say", "-f", textFile.toAbsolutePath().toString());
        } else {
            builder = new ProcessBuilder("espeak-ng", "-f", textFile.toAbsolutePath().toString());
        }

        builder.redirectErrorStream(true);
        builder.redirectOutput(ProcessBuilder.Redirect.DISCARD);
        return builder;
    }

    private void setStatus(String text) {
        statusLabel.setText(text);
        statusLabel.setToolTipText(text);
    }

    private void shutdownAndDispose(JFrame frame) {
        recognitionTimer.stop();
        inkRevision++;
        speakAfterRecognition = false;
        stopCurrent();
        inkExecutor.shutdownNow();
        frame.dispose();
    }

    private static void deleteQuietly(Path file) {
        if (file == null) {
            return;
        }
        try {
            Files.deleteIfExists(file);
        } catch (IOException ignored) {
        }
    }

    private static final class ReadingSession {
        final Process process;
        final Path textFile;

        ReadingSession(Process process, Path textFile) {
            this.process = process;
            this.textFile = textFile;
        }

        void cancel() {
            process.destroy();
            if (process.isAlive()) {
                process.destroyForcibly();
            }
        }
    }
}