package pl.rozmowa.cenymodeli;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Set;

/** Wspólny odczyt/zapis cache i scalanie danych z ostatnimi dobrymi. */
final class PriceRepository {
    private static final String CACHE_FILE = "prices.json";

    private PriceRepository() {
    }

    static JSONObject read(Context context) {
        File file = new File(context.getFilesDir(), CACHE_FILE);
        if (!file.exists()) {
            return null;
        }
        try (FileInputStream input = new FileInputStream(file)) {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int read;
            while ((read = input.read(buffer)) != -1) {
                output.write(buffer, 0, read);
            }
            return new JSONObject(output.toString(StandardCharsets.UTF_8.name()));
        } catch (Exception ignored) {
            return null;
        }
    }

    static void write(Context context, JSONObject data) throws Exception {
        File file = new File(context.getFilesDir(), CACHE_FILE);
        try (FileOutputStream output = new FileOutputStream(file)) {
            output.write(data.toString().getBytes(StandardCharsets.UTF_8));
        }
    }

    static JSONObject refresh(Context context) throws Exception {
        JSONObject fresh = Updater.fetchAll(SecureKeyStore.load(context));
        JSONObject merged = merge(fresh, read(context));
        write(context, merged);
        return merged;
    }

    static JSONObject merge(JSONObject fresh, JSONObject old) throws Exception {
        JSONObject errors = fresh.optJSONObject("errors");
        if (errors == null || errors.length() == 0 || old == null) {
            return fresh;
        }
        JSONArray oldRows = old.optJSONArray("rows");
        JSONArray freshRows = fresh.optJSONArray("rows");
        if (oldRows == null || freshRows == null) {
            return fresh;
        }

        Set<String> failed = new HashSet<>();
        Iterator<String> keys = errors.keys();
        while (keys.hasNext()) {
            failed.add(keys.next());
        }

        // Wszystkie zrodla zawiodly: dane pochodza w calosci ze starego cache,
        // wiec znacznik czasu zostaje stary i maybeAutoRefresh() ponowi probe.
        if (freshRows.length() == 0) {
            String oldGenerated = old.optString("generated", "");
            if (!oldGenerated.isEmpty()) {
                fresh.put("generated", oldGenerated);
            }
        }
        JSONArray merged = new JSONArray();
        for (int i = 0; i < freshRows.length(); i++) {
            JSONObject row = freshRows.optJSONObject(i);
            if (row != null) {
                merged.put(row);
            }
        }
        for (int i = 0; i < oldRows.length(); i++) {
            JSONObject row = oldRows.optJSONObject(i);
            if (row != null && failed.contains(row.optString("provider"))) {
                merged.put(row);
            }
        }

        fresh.put("rows", merged);
        fresh.put("counts", countRows(merged));
        return fresh;
    }

    private static JSONObject countRows(JSONArray rows) throws Exception {
        JSONObject counts = new JSONObject();
        String[] providers = {"Venice", "OpenRouter", "Unlid", "DeepInfra", "nanoGPT"};
        for (String provider : providers) {
            int count = 0;
            for (int i = 0; i < rows.length(); i++) {
                JSONObject row = rows.optJSONObject(i);
                if (row != null && provider.equals(row.optString("provider"))) {
                    count++;
                }
            }
            counts.put(provider, count);
        }
        return counts;
    }
}
