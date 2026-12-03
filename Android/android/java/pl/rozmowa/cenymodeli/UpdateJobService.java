package pl.rozmowa.cenymodeli;

import android.app.job.JobParameters;
import android.app.job.JobService;
import android.util.Log;

/** Cotygodniowa aktualizacja cache w tle. */
public class UpdateJobService extends JobService {
    private static final String TAG = "CenyModeliAI";

    @Override
    public boolean onStartJob(JobParameters params) {
        new Thread(() -> {
            boolean retry = false;
            try {
                PriceStateStore.record(
                        getApplicationContext(),
                        PriceRepository.refresh(getApplicationContext()));
            } catch (Throwable exc) {
                retry = true;
                Log.w(TAG, "Cotygodniowa aktualizacja nie powiodła się", exc);
            }
            jobFinished(params, retry);
        }, "prices-weekly-update").start();
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        return true;
    }
}
