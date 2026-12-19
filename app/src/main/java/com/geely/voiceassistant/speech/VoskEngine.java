package com.geely.voiceassistant.speech;

import android.content.Context;
import android.content.res.AssetManager;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.vosk.Model;
import org.vosk.Recognizer;

/** Fallback engine. The model is unpacked from the official zip bundled in assets. */
final class VoskEngine implements SpeechEngine {
    private final Context context;
    private Model model;
    private Recognizer recognizer;
    private final VoskPhrase phrase = new VoskPhrase();
    private byte[] bytes = new byte[0];
    private String lastError = "Движок Vosk ещё не запущен";
    private List<String> vocabulary;

    VoskEngine(Context context) {
        this.context = context.getApplicationContext();
    }

    @Override
    public String id() {
        return "vosk";
    }

    @Override
    public boolean start() {
        stop();
        try {
            File unpacked = unpack();
            model = new Model(unpacked.getAbsolutePath());
            recognizer = newRecognizer();
            lastError = "Vosk готов";
            return true;
        } catch (Throwable error) {
            lastError = "Vosk не запустился: " + error.getMessage();
            stop();
            return false;
        }
    }

    @Override
    public void setVocabulary(List<String> phrases) {
        vocabulary = phrases;
        if (model == null) {
            return;
        }
        try {
            if (recognizer != null) {
                recognizer.close();
            }
            recognizer = newRecognizer();
            phrase.reset(null);
        } catch (Exception error) {
            lastError = "Словарь Vosk не обновился: " + error.getMessage();
        }
    }

    @Override
    public void accept(short[] pcm, int count) {
        if (recognizer == null || pcm == null || count <= 0) {
            return;
        }
        int length = count * 2;
        if (bytes.length < length) {
            bytes = new byte[length];
        }
        for (int i = 0; i < count; i++) {
            bytes[i * 2] = (byte) (pcm[i] & 0xff);
            bytes[i * 2 + 1] = (byte) ((pcm[i] >> 8) & 0xff);
        }
        phrase.accept(source(), bytes, length);
    }

    @Override
    public String partial() {
        return phrase.partial();
    }

    @Override
    public String finishUtterance() {
        if (recognizer == null) {
            return "";
        }
        return phrase.finish(source());
    }

    @Override
    public boolean endpoint() {
        return phrase.endpoint();
    }

    @Override
    public void resetUtterance() {
        phrase.reset(recognizer == null ? null : source());
    }

    @Override
    public void stop() {
        phrase.reset(null);
        if (recognizer != null) {
            recognizer.close();
            recognizer = null;
        }
        if (model != null) {
            model.close();
            model = null;
        }
    }

    @Override
    public boolean ready() {
        return recognizer != null;
    }

    @Override
    public String status() {
        return lastError;
    }

    private VoskPhrase.Source source() {
        return new VoskPhrase.Source() {
            @Override
            public boolean acceptWaveForm(byte[] pcm, int length) {
                return recognizer.acceptWaveForm(pcm, length);
            }

            @Override
            public String resultJson() {
                return recognizer.getResult();
            }

            @Override
            public String partialJson() {
                return recognizer.getPartialResult();
            }

            @Override
            public String finalJson() {
                return recognizer.getFinalResult();
            }

            @Override
            public void reset() {
                recognizer.reset();
            }
        };
    }

    private Recognizer newRecognizer() throws Exception {
        if (vocabulary != null && !vocabulary.isEmpty()) {
            StringBuilder grammar = new StringBuilder("[");
            for (int i = 0; i < vocabulary.size(); i++) {
                if (i > 0) {
                    grammar.append(',');
                }
                grammar.append('"').append(vocabulary.get(i).replace("\"", "")).append('"');
            }
            grammar.append(", \"[unk]\"]");
            return new Recognizer(model, 16000.0f, grammar.toString());
        }
        return new Recognizer(model, 16000.0f);
    }

    private File unpack() throws Exception {
        File root = new File(context.getFilesDir(), "vosk-model-small-ru-0.22");
        File marker = new File(root, "am/final.mdl");
        if (marker.isFile()) {
            return root;
        }
        deleteTree(root);
        AssetManager assets = context.getAssets();
        try (InputStream raw = assets.open("vosk-model-small-ru-0.22.zip");
                ZipInputStream zip = new ZipInputStream(raw)) {
            ZipEntry entry;
            byte[] buffer = new byte[8192];
            while ((entry = zip.getNextEntry()) != null) {
                String name = entry.getName();
                if (name.startsWith("vosk-model-small-ru-0.22/")) {
                    name = name.substring("vosk-model-small-ru-0.22/".length());
                }
                if (name.isEmpty()) {
                    continue;
                }
                File out = new File(root, name);
                if (entry.isDirectory()) {
                    out.mkdirs();
                    continue;
                }
                File parent = out.getParentFile();
                if (parent != null) {
                    parent.mkdirs();
                }
                try (FileOutputStream output = new FileOutputStream(out)) {
                    int read;
                    while ((read = zip.read(buffer)) != -1) {
                        output.write(buffer, 0, read);
                    }
                }
            }
        }
        if (!root.isDirectory()) {
            throw new IllegalStateException("модель Vosk не распакована");
        }
        return root;
    }

    private static void deleteTree(File file) {
        if (file == null || !file.exists()) {
            return;
        }
        File[] children = file.listFiles();
        if (children != null) {
            for (File child : children) {
                deleteTree(child);
            }
        }
        file.delete();
    }
}
