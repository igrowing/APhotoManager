/*
 * Copyright (c) 2015 by k3b.
 *
 * This file is part of AndroFotoFinder.
 *
 * This program is free software: you can redistribute it and/or modify it
 * under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful, but WITHOUT
 * ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS
 * FOR A PARTICULAR PURPOSE. See the GNU General Public License
 * for more details.
 *
 * You should have received a copy of the GNU General Public License along with
 * this program. If not, see <http://www.gnu.org/licenses/>
 */
 
package com.simplytools.simplyphotos.android.osmdroid;

import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.drawable.BitmapDrawable;
import android.util.DisplayMetrics;

/**
 * Creates the photo pin of the map: an upside-down drop whose tip marks the position, with the
 * number of photos in its round head.
 *
 * Created by k3b on 16.07.2015.
 */
public class IconFactory {
    private static final float WIDTH_DP = 40;
    private static final float HEIGHT_DP = 50;
    private static final float BORDER_DP = 2;
    /** the same for every pin: the longest label must fit into the head */
    private static final float TEXT_SIZE_DP = 14;
    private static final int PIN_COLOR = 0xffe65100;

    private final Resources mResources;
    private final Bitmap mBackground;
    private final Paint mTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    /** must be called from the gui-Thread */
    public IconFactory(Resources resources) {
        mResources = resources;
        DisplayMetrics metrics = resources.getDisplayMetrics();
        mBackground = createPin(metrics);

        mTextPaint.setColor(Color.WHITE);
        mTextPaint.setTextSize(TEXT_SIZE_DP * metrics.density);
        mTextPaint.setFakeBoldText(true);
        mTextPaint.setTextAlign(Paint.Align.CENTER);
    }

    private static Bitmap createPin(DisplayMetrics metrics) {
        float density = metrics.density;
        int width = Math.round(WIDTH_DP * density);
        int height = Math.round(HEIGHT_DP * density);
        float border = BORDER_DP * density;
        float center = width / 2f;
        float radius = center - border;
        float tip = height - border;

        // the head is a circle; its two tangents through the tip make the drop
        double tangentAngle = Math.toDegrees(Math.acos(radius / (tip - center)));
        Path drop = new Path();
        drop.moveTo(center, tip);
        drop.arcTo(new RectF(center - radius, center - radius, center + radius, center + radius),
                (float) (90 + tangentAngle), (float) (360 - 2 * tangentAngle));
        drop.close();

        Bitmap pin = Bitmap.createBitmap(metrics, width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(pin);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(PIN_COLOR);
        canvas.drawPath(drop, paint);
        paint.setColor(Color.WHITE);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(border);
        canvas.drawPath(drop, paint);
        return pin;
    }

    public BitmapDrawable createIcon(String text) {
        Bitmap finalIcon = mBackground.copy(Bitmap.Config.ARGB_8888, true);
        if ((text != null) && (text.length() > 0)) {
            // the middle of the round head, which is as high as the pin is wide
            float centerY = finalIcon.getWidth() / 2f - (mTextPaint.descent() + mTextPaint.ascent()) / 2;
            new Canvas(finalIcon).drawText(text, finalIcon.getWidth() / 2f, centerY, mTextPaint);
        }
        return new BitmapDrawable(mResources, finalIcon);
    }
}
