package pl.rozmowa.cenymodeli;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/** Historia cen i alerty cenowe, przechowywane lokalnie. */
final class PriceStateStore {
    private static final String FILE = "price_state.json";
    private static final int MAX_POINTS = 60;
    private static final long SNAPSHOT_INTERVAL_MS = 7L * 24L * 60L * 60L * 1000L;
    private static final long ALERT_COOLDOWN_MS = 24L * 60L * 60L * 1000L;

    private PriceStateStore() {
    }

    static JSONObject load(Context context) {
        File file = new File(context.getFilesDir(), FILE);
        if (file.exists()) {
            try (FileInputStream input = new FileInputStream(file)) {
                ByteArrayOutputStream output = new ByteArrayOutputStream();
                byte[] buffer = new byte[8192];
                int read;
                while ((read = input.read(buffer)) != -1) {
                    output.write(buffer, 0, read);
                }
                return new JSONObject(output.toString(StandardCharsets.UTF_8.name()));
            } catch (Exception ignored) {
                // Uszkodzony stan: zaczynamy od pustego.
            }
        }
        return empty();
    }

    static void save(Context context, JSONObject state) throws Exception {
        try (FileOutputStream output = new FileOutputStream(new File(context.getFilesDir(), FILE))) {
            output.write(state.toString().getBytes(StandardCharsets.UTF_8));
        }
    }

    static JSONObject record(Context context, JSONObject payload) throws Exception {
        JSONObject state = load(context);
        JSONObject history = state.optJSONObject("history");
        if (history == null) {
            history = new JSONObject();
        }
        long now = System.currentTimeMillis();
        JSONArray rows = payload.optJSONArray("rows");
        if (rows != null) {
            for (int i = 0; i < rows.length(); i++) {
                JSONObject row = rows.optJSONObject(i);
                if (row == null) {
                    continue;
                }
                String key = key(row.optString("provider"), row.optString("id"));
                JSONArray points = history.optJSONArray(key);
                if (points == null) {
                    points = new JSONArray();
                }
                Double input = number(row, "input");
                Double output = number(row, "output");
                boolean append = points.length() == 0;
                if (!append) {
                    JSONObject last = points.optJSONObject(points.length() - 1);
                    long lastTime = last == null ? 0 : parseTime(last.optString("t"));
                    boolean changed = last == null
                            || !same(last.optDouble("input", Double.NaN), input)
                            || !same(last.optDouble("output", Double.NaN), output);
                    append = changed || now - lastTime > SNAPSHOT_INTERVAL_MS;
                }
                if (append) {
                    JSONObject point = new JSONObject();
                    point.put("t", isoTime(now));
                    point.put("input", input == null ? JSONObject.NULL : input);
                    point.put("output", output == null ? JSONObject.NULL : output);
                    points.put(point);
                    while (points.length() > MAX_POINTS) {
                        points.remove(0);
                    }
                    history.put(key, points);
                }
            }
        }
        state.put("history", history);
        evaluateAlerts(state, payload, now);
        save(context, state);
        return state;
    }

    static JSONObject saveAlert(Context context, JSONObject alert) throws Exception {
        JSONObject state = load(context);
        JSONArray alerts = state.optJSONArray("alerts");
        if (alerts == null) {
            alerts = new JSONArray();
        }
        removeAlert(alerts, alert.optString("provider"), alert.optString("id"), alert.optString("metric"));
        if (!alert.has("created")) {
            alert.put("created", isoTime(System.currentTimeMillis()));
        }
        alerts.put(alert);
        state.put("alerts", alerts);
        save(context, state);
        return state;
    }

    static JSONObject deleteAlert(Context context, String provider, String id, String metric) throws Exception {
        JSONObject state = load(context);
        JSONArray alerts = state.optJSONArray("alerts");
        if (alerts == null) {
            alerts = new JSONArray();
        }
        removeAlert(alerts, provider, id, metric);
        state.put("alerts", alerts);
        save(context, state);
        return state;
    }

    static JSONObject clearTriggered(Context context) throws Exception {
        JSONObject state = load(context);
        state.put("triggered", new JSONArray());
        save(context, state);
        return state;
    }

    private static void evaluateAlerts(JSONObject state, JSONObject payload, long now) throws Exception {
        JSONArray alerts = state.optJSONArray("alerts");
        JSONArray triggered = state.optJSONArray("triggered");
        if (alerts == null || triggered == null) {
            return;
        }
        JSONArray rows = payload.optJSONArray("rows");
        if (rows == null) {
            return;
        }
        for (int i = 0; i < alerts.length(); i++) {
            JSONObject alert = alerts.optJSONObject(i);
            if (alert == null || !alert.optBoolean("enabled", true)) {
                continue;
            }
            String provider = alert.optString("provider");
            String id = alert.optString("id");
            String metric = alert.optString("metric", "input");
            double below = alert.optDouble("below", Double.NaN);
            if (Double.isNaN(below)) {
                continue;
            }
            JSONObject row = findRow(rows, provider, id);
            if (row == null) {
                continue;
            }
            Double value = number(row, metric);
            if (value == null || value >= below) {
                continue;
            }
            if (recentlyTriggered(triggered, provider, id, metric, now)) {
                continue;
            }
            JSONObject hit = new JSONObject();
            hit.put("provider", provider);
            hit.put("id", id);
            hit.put("name", row.optString("name", alert.optString("name", id)));
            hit.put("metric", metric);
            hit.put("below", below);
            hit.put("price", value);
            hit.put("t", isoTime(now));
            triggered.put(hit);
        }
        while (triggered.length() > 20) {
            triggered.remove(0);
        }
        state.put("triggered", triggered);
    }

    private static JSONObject findRow(JSONArray rows, String provider, String id) {
        for (int i = 0; i < rows.length(); i++) {
            JSONObject row = rows.optJSONObject(i);
            if (row != null && provider.equals(row.optString("provider")) && id.equals(row.optString("id"))) {
                return row;
            }
        }
        return null;
    }

    private static boolean recentlyTriggered(JSONArray triggered, String provider, String id,
                                             String metric, long now) {
        for (int i = 0; i < triggered.length(); i++) {
            JSONObject item = triggered.optJSONObject(i);
            if (item == null) {
                continue;
            }
            if (provider.equals(item.optString("provider"))
                    && id.equals(item.optString("id"))
                    && metric.equals(item.optString("metric"))
                    && now - parseTime(item.optString("t")) < ALERT_COOLDOWN_MS) {
                return true;
            }
        }
        return false;
    }

    private static void removeAlert(JSONArray alerts, String provider, String id, String metric) {
        for (int i = alerts.length() - 1; i >= 0; i--) {
            JSONObject item = alerts.optJSONObject(i);
            if (item != null
                    && provider.equals(item.optString("provider"))
                    && id.equals(item.optString("id"))
                    && metric.equals(item.optString("metric"))) {
                alerts.remove(i);
            }
        }
    }

    private static Double number(JSONObject row, String key) {
        if (!row.has(key) || row.isNull(key)) {
            return null;
        }
        double value = row.optDouble(key, Double.NaN);
        return Double.isNaN(value) ? null : value;
    }

    private static boolean same(double a, Double b) {
        if (Double.isNaN(a) || b == null) {
            return Double.isNaN(a) && b == null;
        }
        return Math.abs(a - b) < 0.0000001;
    }

    private static String key(String provider, String id) {
        return provider + "|" + id;
    }

    private static JSONObject empty() {
        JSONObject state = new JSONObject();
        try {
            state.put("history", new JSONObject());
            state.put("alerts", new JSONArray());
            state.put("triggered", new JSONArray());
        } catch (Exception ignored) {
            // JSONObject.put nie powinien rzucic.
        }
        return state;
    }

    private static String isoTime(long millis) {
        SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US);
        format.setTimeZone(TimeZone.getTimeZone("UTC"));
        return format.format(new Date(millis));
    }

    private static long parseTime(String value) {
        if (value == null || value.isEmpty()) {
            return 0;
        }
        try {
            SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US);
            format.setTimeZone(TimeZone.getTimeZone("UTC"));
            Date date = format.parse(value);
            return date == null ? 0 : date.getTime();
        } catch (Exception ignored) {
            return 0;
        }
    }
}
