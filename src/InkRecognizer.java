import java.awt.Point;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

final class InkRecognizer {
    private static final String SCRIPT_RESOURCE = "/ink-recognize.ps1";

    private InkRecognizer() {
    }

    static String recognize(List<List<Point>> strokes) throws IOException, InterruptedException {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        if (!os.contains("win")) {
            throw new IOException("当前系统不支持此手写识别方式");
        }
        if (strokes == null || strokes.isEmpty()) {
            return "";
        }

        Path scriptFile = null;
        Path inputFile = null;
        Path outputFile = null;
        try {
            scriptFile = Files.createTempFile("speech-reader-ink-", ".ps1");
            inputFile = Files.createTempFile("speech-reader-ink-", ".txt");
            outputFile = Files.createTempFile("speech-reader-ink-", ".txt");

            writeScript(scriptFile);
            Files.writeString(inputFile, encodeStrokes(strokes), StandardCharsets.UTF_8);

            ProcessBuilder builder = new ProcessBuilder(
                    "powershell.exe", "-NoProfile", "-NonInteractive",
                    "-ExecutionPolicy", "Bypass", "-File", scriptFile.toAbsolutePath().toString()
            );
            builder.environment().put("INK_INPUT_FILE", inputFile.toAbsolutePath().toString());
            builder.environment().put("INK_OUTPUT_FILE", outputFile.toAbsolutePath().toString());
            builder.redirectErrorStream(true);
            builder.redirectOutput(ProcessBuilder.Redirect.DISCARD);

            Process process = builder.start();
            int exitCode;
            try {
                exitCode = process.waitFor();
            } catch (InterruptedException e) {
                process.destroyForcibly();
                throw e;
            }

            String output = Files.readString(outputFile, StandardCharsets.UTF_8).strip();
            if (exitCode != 0) {
                throw new IOException(translateError(output, exitCode));
            }
            return output;
        } finally {
            deleteQuietly(scriptFile);
            deleteQuietly(inputFile);
            deleteQuietly(outputFile);
        }
    }

    private static void writeScript(Path target) throws IOException {
        String script;
        try (InputStream in = InkRecognizer.class.getResourceAsStream(SCRIPT_RESOURCE)) {
            if (in == null) {
                throw new IOException("缺少手写识别脚本：" + SCRIPT_RESOURCE);
            }
            script = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        byte[] body = script.getBytes(StandardCharsets.UTF_8);
        byte[] withBom = new byte[body.length + 3];
        withBom[0] = (byte) 0xEF;
        withBom[1] = (byte) 0xBB;
        withBom[2] = (byte) 0xBF;
        System.arraycopy(body, 0, withBom, 3, body.length);
        Files.write(target, withBom);
    }

    private static String encodeStrokes(List<List<Point>> strokes) {
        StringBuilder result = new StringBuilder();
        for (List<Point> stroke : strokes) {
            if (stroke == null || stroke.isEmpty()) {
                continue;
            }
            StringBuilder line = new StringBuilder();
            for (Point p : stroke) {
                if (line.length() > 0) {
                    line.append(' ');
                }
                line.append(p.x).append(',').append(p.y);
            }
            result.append(line).append('\n');
        }
        return result.toString();
    }

    private static String translateError(String output, int exitCode) {
        if (output == null || output.isBlank()) {
            return "系统手写识别失败（退出码 " + exitCode + "）";
        }
        if (output.contains("No system handwriting recognizer")) {
            return "系统未安装手写识别器";
        }
        if (output.contains("Windows handwriting runtime")) {
            return "当前系统缺少手写识别组件";
        }
        return output;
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
}