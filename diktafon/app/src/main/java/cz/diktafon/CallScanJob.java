package cz.diktafon;

import android.app.job.JobParameters;
import android.app.job.JobService;

/** Úloha, kterou systém spustí, když přibude zvukový soubor (nová nahrávka hovoru). */
public class CallScanJob extends JobService {

    @Override
    public boolean onStartJob(JobParameters params) {
        new Thread(() -> {
            try {
                CallImport.scan(getApplicationContext(), false);
            } finally {
                jobFinished(params, false);
                // Úloha se spouští změnou obsahu jen jednou: znovu ji naplánuje pro další nahrávku.
                if (params.getJobId() == CallImport.JOB_TRIGGER) CallImport.schedule(getApplicationContext());
            }
        }, "hovory-hledani").start();
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        return true;
    }
}
