/*
 * Copyright (c) 2026 by SimplyTools
 *
 * This file is part of SimplyPhoto.
 *
 * SimplyPhoto is free software: you can redistribute it and/or modify it under the terms of
 * the GNU General Public License as published by the Free Software Foundation, either
 * version 3 of the License, or (at your option) any later version.
 */
package com.simplytools.simplyphotos.imagedetail;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.media.ExifInterface;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMetadataRetriever;
import android.os.Build;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.simplytools.simplyphotos.Global;
import com.simplytools.simplyphotos.R;
import com.simplytools.simplyphotos.autotag.AutoTagDb;
import com.simplytools.simplyphotos.gallery.cursor.FastScrollLabel;
import com.simplytools.simplyphotos.lib.io.DateUtil;
import com.simplytools.simplyphotos.lib.media.MediaDetailFormat;
import com.simplytools.simplyphotos.lib.media.PhotoPropertiesUtil;
import com.simplytools.simplyphotos.queries.DatabaseHelper;
import com.simplytools.simplyphotos.tagDB.Favorites;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The "Details" overlay of the viewer: file, camera/exposure or video data, EXIF and the
 * location (coordinates and place name). Every line has a small copy button.
 */
public class PhotoDetailsDialog {
    private static final String LOG_TAG = Global.LOG_CONTEXT + "-Details";
    private static final ExecutorService sWorker = Executors.newSingleThreadExecutor();

    /** one line of the dialog */
    static class Row {
        final String label;
        final String value;

        Row(String label, String value) {
            this.label = label;
            this.value = value;
        }
    }

    private final Activity mActivity;
    private final String mPath;
    private final LinearLayout mRows;
    private final AlertDialog mDialog;

    private PhotoDetailsDialog(Activity activity, String path) {
        mActivity = activity;
        mPath = path;

        mRows = new LinearLayout(activity);
        mRows.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(12);
        mRows.setPadding(pad, pad, pad, pad);
        ScrollView scroll = new ScrollView(activity);
        scroll.addView(mRows);

        mDialog = new AlertDialog.Builder(activity)
                .setTitle(R.string.details_menu_title)
                .setView(scroll)
                .setPositiveButton(android.R.string.ok, null)
                .create();
    }

    /** shows the details of the photo or video at path */
    public static void show(Activity activity, String path) {
        if (path == null) throw new IllegalArgumentException("path must not be null");
        PhotoDetailsDialog details = new PhotoDetailsDialog(activity, path);
        details.mDialog.show();
        details.load();
    }

    private void load() {
        sWorker.execute(new Runnable() {
            @Override
            public void run() {
                final List<Row> rows = new ArrayList<>();
                double[] latLon = null;
                try {
                    latLon = PhotoPropertiesUtil.isVideo(mPath) ? collectVideo(rows) : collectPhoto(rows);
                } catch (RuntimeException ex) {
                    Log.w(LOG_TAG, "can not read the details of " + mPath, ex);
                    rows.add(new Row(mActivity.getString(R.string.details_menu_title), String.valueOf(ex)));
                }
                rows.add(new Row(mActivity.getString(R.string.details_favorite),
                        getFavoriteText(mActivity, Favorites.loadTags(mPath))));
                rows.add(new Row(mActivity.getString(R.string.details_auto_tags),
                        AutoTagDb.getLabels(DatabaseHelper.getWritableDatabase(mActivity), mPath)));
                post(rows);

                if (latLon != null) {
                    String place = FastScrollLabel.resolvePlaceName(mActivity, latLon[0], latLon[1]);
                    if (place != null) {
                        List<Row> placeRow = new ArrayList<>();
                        placeRow.add(new Row(mActivity.getString(R.string.details_place), place));
                        post(placeRow);
                    }
                }
            }
        });
    }

    /** @return null, which hides the row, if the tags are not known */
    static String getFavoriteText(Context context, List<String> tags) {
        if (tags == null) return null;
        return context.getString(Favorites.isFavorite(tags)
                ? R.string.details_favorite_yes : R.string.details_favorite_no);
    }

    private void post(final List<Row> rows) {
        mActivity.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (mActivity.isFinishing() || !mDialog.isShowing()) return;
                for (Row row : rows) {
                    if ((row.value != null) && (row.value.length() > 0)) addRow(row);
                }
            }
        });
    }

    // ------------------------------------------------------------------ data

    private void addFileRows(List<Row> rows, File file) {
        rows.add(new Row(mActivity.getString(R.string.details_name), file.getName()));
        rows.add(new Row(mActivity.getString(R.string.details_path), file.getAbsolutePath()));
        if (file.exists()) {
            rows.add(new Row(mActivity.getString(R.string.details_size), MediaDetailFormat.fileSize(file.length())));
            rows.add(new Row(mActivity.getString(R.string.details_modified),
                    DateUtil.toIsoDateTimeString(new Date(file.lastModified()))));
        }
    }

    /** @return {latitude, longitude} or null */
    private double[] collectPhoto(List<Row> rows) {
        File file = new File(mPath);
        addFileRows(rows, file);

        ExifInterface exif;
        try {
            exif = new ExifInterface(mPath);
        } catch (IOException ex) {
            Log.w(LOG_TAG, "no exif in " + mPath, ex);
            return null;
        }
        String taken = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL);
        if (taken == null) taken = exif.getAttribute(ExifInterface.TAG_DATETIME);
        rows.add(new Row(mActivity.getString(R.string.details_taken), taken));

        String width = exif.getAttribute(ExifInterface.TAG_IMAGE_WIDTH);
        String height = exif.getAttribute(ExifInterface.TAG_IMAGE_LENGTH);
        if ((width != null) && (height != null)) {
            rows.add(new Row(mActivity.getString(R.string.details_dimensions), width + " x " + height));
        }

        String make = exif.getAttribute(ExifInterface.TAG_MAKE);
        String model = exif.getAttribute(ExifInterface.TAG_MODEL);
        rows.add(new Row(mActivity.getString(R.string.details_camera),
                ((make == null) ? "" : make + " ") + ((model == null) ? "" : model)));

        double exposure = exif.getAttributeDouble(ExifInterface.TAG_EXPOSURE_TIME, 0);
        if (exposure > 0) {
            rows.add(new Row(mActivity.getString(R.string.details_exposure), MediaDetailFormat.exposureTime(exposure)));
        }
        double fNumber = exif.getAttributeDouble(ExifInterface.TAG_F_NUMBER, 0);
        if (fNumber > 0) {
            rows.add(new Row(mActivity.getString(R.string.details_aperture),
                    String.format(Locale.US, "f/%.1f", fNumber)));
        }
        // "ISOSpeedRatings" is the name of the tag before API 24 renamed the constant
        rows.add(new Row(mActivity.getString(R.string.details_iso), exif.getAttribute("ISOSpeedRatings")));
        double focal = exif.getAttributeDouble(ExifInterface.TAG_FOCAL_LENGTH, 0);
        if (focal > 0) {
            rows.add(new Row(mActivity.getString(R.string.details_focal_length),
                    String.format(Locale.US, "%.0f mm", focal)));
        }

        float[] latLon = new float[2];
        if (exif.getLatLong(latLon)) {
            rows.add(new Row(mActivity.getString(R.string.details_location),
                    String.format(Locale.US, "%.6f, %.6f", latLon[0], latLon[1])));
            return new double[]{latLon[0], latLon[1]};
        }
        return null;
    }

    /** @return {latitude, longitude} or null */
    private double[] collectVideo(List<Row> rows) {
        File file = new File(mPath);
        addFileRows(rows, file);

        double[] latLon = null;
        MediaMetadataRetriever retriever = new MediaMetadataRetriever();
        try {
            retriever.setDataSource(mPath);
            String duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            if (duration != null) {
                rows.add(new Row(mActivity.getString(R.string.details_duration),
                        MediaDetailFormat.duration(Long.parseLong(duration))));
            }
            String width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH);
            String height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT);
            if ((width != null) && (height != null)) {
                rows.add(new Row(mActivity.getString(R.string.details_dimensions), width + " x " + height));
            }
            String bitrate = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE);
            if (bitrate != null) {
                rows.add(new Row(mActivity.getString(R.string.details_bitrate),
                        MediaDetailFormat.bitrate(Long.parseLong(bitrate))));
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                String fps = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE);
                if (fps != null) {
                    rows.add(new Row(mActivity.getString(R.string.details_frame_rate),
                            String.format(Locale.US, "%.1f fps", Double.parseDouble(fps))));
                }
            }
            rows.add(new Row(mActivity.getString(R.string.details_container),
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE)));
            rows.add(new Row(mActivity.getString(R.string.details_taken),
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DATE)));

            String location = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_LOCATION);
            latLon = MediaDetailFormat.parseIso6709(location);
            if (latLon != null) {
                rows.add(new Row(mActivity.getString(R.string.details_location),
                        String.format(Locale.US, "%.6f, %.6f", latLon[0], latLon[1])));
            }
        } catch (RuntimeException ex) {
            Log.w(LOG_TAG, "no video metadata in " + mPath, ex);
        } finally {
            try {
                retriever.release();
            } catch (IOException | RuntimeException ex) {
                Log.w(LOG_TAG, "can not release the retriever for " + mPath, ex);
            }
        }
        addCodecRows(rows);
        return latLon;
    }

    /** the compression: codec of every track */
    private void addCodecRows(List<Row> rows) {
        MediaExtractor extractor = new MediaExtractor();
        try {
            extractor.setDataSource(mPath);
            for (int i = 0; i < extractor.getTrackCount(); i++) {
                MediaFormat format = extractor.getTrackFormat(i);
                String mime = format.getString(MediaFormat.KEY_MIME);
                if (mime == null) continue;
                if (mime.startsWith("video/")) {
                    rows.add(new Row(mActivity.getString(R.string.details_video_codec), mime));
                } else if (mime.startsWith("audio/")) {
                    String audio = mime;
                    if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                        audio += ", " + format.getInteger(MediaFormat.KEY_SAMPLE_RATE) + " Hz";
                    }
                    rows.add(new Row(mActivity.getString(R.string.details_audio_codec), audio));
                }
            }
        } catch (IOException | RuntimeException ex) {
            Log.w(LOG_TAG, "no codec info in " + mPath, ex);
        } finally {
            extractor.release();
        }
    }

    // ------------------------------------------------------------------ views

    private int dp(int value) {
        return Math.round(value * mActivity.getResources().getDisplayMetrics().density);
    }

    private void addRow(final Row row) {
        LinearLayout line = new LinearLayout(mActivity);
        line.setOrientation(LinearLayout.HORIZONTAL);
        line.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout texts = new LinearLayout(mActivity);
        texts.setOrientation(LinearLayout.VERTICAL);
        line.addView(texts, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView label = new TextView(mActivity);
        label.setText(row.label);
        label.setTextSize(12);
        label.setAlpha(0.7f);
        texts.addView(label);

        TextView value = new TextView(mActivity);
        value.setText(row.value);
        value.setTextSize(15);
        value.setTextIsSelectable(true);
        texts.addView(value);

        ImageButton copy = new ImageButton(mActivity);
        copy.setImageResource(R.drawable.ic_copy);
        copy.setBackgroundColor(0);
        copy.setContentDescription(mActivity.getString(R.string.details_copy));
        copy.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
        copy.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                copyToClipboard(row);
            }
        });
        line.addView(copy, new LinearLayout.LayoutParams(dp(32), dp(32)));

        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.bottomMargin = dp(8);
        mRows.addView(line, params);
    }

    private void copyToClipboard(Row row) {
        ClipboardManager clipboard = (ClipboardManager) mActivity.getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard == null) {
            Log.w(LOG_TAG, "no clipboard service");
            return;
        }
        clipboard.setPrimaryClip(ClipData.newPlainText(row.label, row.value));
        Toast.makeText(mActivity, mActivity.getString(R.string.details_copied, row.label), Toast.LENGTH_SHORT).show();
    }
}
