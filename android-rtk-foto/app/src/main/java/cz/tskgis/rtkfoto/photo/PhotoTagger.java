package cz.tskgis.rtkfoto.photo;

import androidx.exifinterface.media.ExifInterface;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

import cz.tskgis.rtkfoto.core.PositionSample;
import cz.tskgis.rtkfoto.data.MeasuredPoint;

/** Writes precise RTK coordinates into a photo's EXIF GPS tags. */
public final class PhotoTagger {
    private PhotoTagger() {}

    /** Tags a captured frame with its position, heading and time. */
    public static void tagFrame(File jpg, PositionSample p, float yaw, long timeMs) {
        if (jpg == null || !jpg.exists() || p == null) return;
        try {
            ExifInterface exif = new ExifInterface(jpg.getAbsolutePath());
            exif.setLatLong(p.lat, p.lon);
            exif.setAltitude(p.altEllip);
            long t = timeMs > 0 ? timeMs : System.currentTimeMillis();
            SimpleDateFormat date = new SimpleDateFormat("yyyy:MM:dd", Locale.US);
            SimpleDateFormat time = new SimpleDateFormat("HH:mm:ss", Locale.US);
            date.setTimeZone(TimeZone.getTimeZone("UTC"));
            time.setTimeZone(TimeZone.getTimeZone("UTC"));
            exif.setAttribute(ExifInterface.TAG_GPS_DATESTAMP, date.format(new Date(t)));
            exif.setAttribute(ExifInterface.TAG_GPS_TIMESTAMP, time.format(new Date(t)));
            if (!Float.isNaN(p.hAccM)) {
                exif.setAttribute(ExifInterface.TAG_GPS_H_POSITIONING_ERROR,
                        String.format(Locale.US, "%.3f", p.hAccM));
            }
            float y = ((yaw % 360f) + 360f) % 360f;
            exif.setAttribute(ExifInterface.TAG_GPS_IMG_DIRECTION, ratio(y));
            exif.setAttribute(ExifInterface.TAG_GPS_IMG_DIRECTION_REF, "M");
            exif.saveAttributes();
        } catch (Exception ignore) {}
    }

    private static String ratio(float v) {
        int num = Math.max(0, Math.round(v * 100));
        return num + "/100";
    }

    public static void tag(File jpg, MeasuredPoint p) {
        if (jpg == null || !jpg.exists() || p == null) return;
        try {
            ExifInterface exif = new ExifInterface(jpg.getAbsolutePath());
            exif.setLatLong(p.lat, p.lon);
            exif.setAltitude(p.altEllip);

            long t = p.timeMs > 0 ? p.timeMs : System.currentTimeMillis();
            SimpleDateFormat date = new SimpleDateFormat("yyyy:MM:dd", Locale.US);
            SimpleDateFormat time = new SimpleDateFormat("HH:mm:ss", Locale.US);
            date.setTimeZone(TimeZone.getTimeZone("UTC"));
            time.setTimeZone(TimeZone.getTimeZone("UTC"));
            exif.setAttribute(ExifInterface.TAG_GPS_DATESTAMP, date.format(new Date(t)));
            exif.setAttribute(ExifInterface.TAG_GPS_TIMESTAMP, time.format(new Date(t)));

            // Horizontal accuracy (metres) — EXIF 2.32 tag, read by some tools.
            if (!Float.isNaN(p.hAccM)) {
                exif.setAttribute(ExifInterface.TAG_GPS_H_POSITIONING_ERROR,
                        String.format(Locale.US, "%.3f", p.hAccM));
            }
            exif.setAttribute(ExifInterface.TAG_USER_COMMENT,
                    "GeoFotoRTK fix=" + p.fix + " hAcc=" + String.format(Locale.US, "%.3f m", p.hAccM));
            exif.saveAttributes();
        } catch (Exception ignore) {}
    }
}
