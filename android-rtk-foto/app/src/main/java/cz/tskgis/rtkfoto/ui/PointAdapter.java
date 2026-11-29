package cz.tskgis.rtkfoto.ui;

import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import cz.tskgis.rtkfoto.R;
import cz.tskgis.rtkfoto.core.AccuracyFormat;
import cz.tskgis.rtkfoto.core.FixType;
import cz.tskgis.rtkfoto.data.MeasuredPoint;

public class PointAdapter extends RecyclerView.Adapter<PointAdapter.VH> {

    private final List<MeasuredPoint> items = new ArrayList<>();
    private File projectDir;

    public void setData(List<MeasuredPoint> data, File dir) {
        items.clear();
        if (data != null) items.addAll(data);
        this.projectDir = dir;
        notifyDataSetChanged();
    }

    @NonNull @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_point, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int position) {
        MeasuredPoint p = items.get(position);
        h.name.setText(p.name);
        h.coords.setText(String.format(Locale.US, "%.7f, %.7f  ·  %.2f m", p.lat, p.lon, p.altMsl));

        AccuracyFormat.Display d = AccuracyFormat.of(stateFor(p));
        h.badge.setText("±" + AccuracyFormat.distance(p.hAccM));
        h.badge.setBackgroundTintList(ColorStateList.valueOf(
                ContextCompat.getColor(h.itemView.getContext(), d.colorRes)));

        if (p.photo != null && projectDir != null) {
            File f = new File(projectDir, p.photo);
            Bitmap bmp = thumb(f);
            if (bmp != null) { h.thumb.setImageBitmap(bmp); h.thumb.setImageTintList(null); return; }
        }
        h.thumb.setImageResource(R.drawable.ic_pin);
    }

    private static cz.tskgis.rtkfoto.core.GnssState stateFor(MeasuredPoint p) {
        return new cz.tskgis.rtkfoto.core.GnssState(true, true, true,
                p.fix == null ? FixType.NONE : p.fix, p.lat, p.lon, p.altMsl, p.hAccM, p.sats, 0, 0, null);
    }

    private static Bitmap thumb(File f) {
        if (f == null || !f.exists()) return null;
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inSampleSize = 8;
            return BitmapFactory.decodeFile(f.getAbsolutePath(), o);
        } catch (Exception e) { return null; }
    }

    @Override public int getItemCount() { return items.size(); }

    static class VH extends RecyclerView.ViewHolder {
        final TextView name, coords, badge;
        final ImageView thumb;
        VH(@NonNull View v) {
            super(v);
            name = v.findViewById(R.id.name);
            coords = v.findViewById(R.id.coords);
            badge = v.findViewById(R.id.acc_badge);
            thumb = v.findViewById(R.id.thumb);
        }
    }
}
