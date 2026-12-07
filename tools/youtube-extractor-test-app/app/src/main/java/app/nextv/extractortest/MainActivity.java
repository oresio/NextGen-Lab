package app.nextv.extractortest;

import android.app.Activity;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import app.nextv.trailer.SidstugaCompatibleExtractor;
import app.nextv.trailer.TrailerPlaybackSourceV2;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MainActivity extends Activity {
    private static final String[] IDS = {
        "P3uI5sLosKU", "AyIZ9tiiN8I", "vfTiEyJTcjU", "84o1Q6fB20k", "YbBAb0FxDbU"
    };

    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private TextView output;
    private Button runButton;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(24, 24, 24, 24);

        TextView title = new TextView(this);
        title.setText("YouTube Extractor — teste no dispositivo");
        title.setTextSize(22);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        root.addView(title);

        TextView note = new TextView(this);
        note.setText("Teste isolado. Sem geolocalização, GPS ou permissões de localização. Não altera a NexTv.");
        note.setTextSize(14);
        note.setPadding(0, 12, 0, 16);
        root.addView(note);

        runButton = new Button(this);
        runButton.setText("Executar os 5 testes");
        root.addView(runButton);

        ScrollView scroll = new ScrollView(this);
        output = new TextView(this);
        output.setTextSize(14);
        output.setTypeface(Typeface.MONOSPACE);
        output.setPadding(0, 16, 0, 16);
        scroll.addView(output);
        root.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);

        runButton.setOnClickListener(v -> runTests());
    }

    private void runTests() {
        runButton.setEnabled(false);
        output.setText("A iniciar testes...\n");
        worker.execute(() -> {
            int passed = 0;
            for (String id : IDS) {
                final long start = System.currentTimeMillis();
                try {
                    TrailerPlaybackSourceV2 source =
                            SidstugaCompatibleExtractor.extract(id, 720, true);
                    final String line = "OK  " + id
                            + "\n  height=" + source.height
                            + " videoMime=" + source.videoMimeType
                            + " audioMime=" + source.audioMimeType
                            + " separateAudio=" + source.hasSeparateAudio()
                            + " hls=" + source.hls
                            + " elapsed=" + (System.currentTimeMillis() - start) + "ms\n\n";
                    passed++;
                    append(line);
                } catch (Throwable error) {
                    final String line = "FALHOU  " + id
                            + "\n  " + error.getClass().getSimpleName()
                            + ": " + String.valueOf(error.getMessage())
                            + "\n  elapsed=" + (System.currentTimeMillis() - start) + "ms\n\n";
                    append(line);
                }
            }
            final int totalPassed = passed;
            runOnUiThread(() -> {
                output.append("\nRESULTADO: " + totalPassed + "/" + IDS.length + " extraídos.\n");
                runButton.setEnabled(true);
            });
        });
    }

    private void append(String text) {
        runOnUiThread(() -> output.append(text));
    }

    @Override protected void onDestroy() {
        worker.shutdownNow();
        super.onDestroy();
    }
}
