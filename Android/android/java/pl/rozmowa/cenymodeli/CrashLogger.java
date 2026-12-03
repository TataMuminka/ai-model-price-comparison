package pl.rozmowa.cenymodeli;

import android.content.Context;
import android.os.Process;
import android.util.Log;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;

/** Zapisuje ostatni nieobsłużony wyjątek, żeby dało się go pokazać przy następnym starcie. */
public final class CrashLogger {
    private static final String TAG = "CenyModeliAI";
    private static final String FILE = "last_crash.txt";

    private CrashLogger() {
    }

    public static void install(Context context) {
        final Context app = context.getApplicationContext();
        final Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, throwable) -> {
            try (FileOutputStream output = new FileOutputStream(new File(app.getFilesDir(), FILE))) {
                output.write(Log.getStackTraceString(throwable).getBytes(StandardCharsets.UTF_8));
            } catch (Exception ignored) {
                // Nie przeszkadzamy w oryginalnym crashu.
            }
            if (previous != null) {
                previous.uncaughtException(thread, throwable);
            } else {
                Process.killProcess(Process.myPid());
                System.exit(10);
            }
        });
    }

    public static String take(Context context) {
        File file = new File(context.getFilesDir(), FILE);
        if (!file.exists()) {
            return "";
        }
        try (FileInputStream input = new FileInputStream(file)) {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int read;
            while ((read = input.read(buffer)) != -1) {
                output.write(buffer, 0, read);
            }
            file.delete();
            return output.toString(StandardCharsets.UTF_8.name());
        } catch (Exception ignored) {
            return "";
        }
    }
}
