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

import android.graphics.Bitmap;
import android.media.MediaPlayer;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.graphics.Rect;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.VideoView;

import com.simplytools.simplyphotos.Global;
import com.simplytools.simplyphotos.R;
import com.simplytools.simplyphotos.android.util.VideoFrames;
import com.simplytools.simplyphotos.lib.media.MediaDetailFormat;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;

/** Plays the video of one page of the image pager: a poster frame, a play button and a VideoView. */
public class VideoPageController {
    private static final String LOG_TAG = Global.LOG_CONTEXT + "-VideoPage";
    private static final int POSTER_SIZE = 1024;
    private static final int SKIP_MILLISECS = 10000;
    private static final ExecutorService sPosterPool = Executors.newSingleThreadExecutor();
    private static final Handler sUiHandler = new Handler(Looper.getMainLooper());

    /** Called on the main thread when the video played to its end or can not be played. */
    public interface Listener {
        void onVideoEnded(VideoPageController video);
    }

    private final String mPath;
    private final VideoView mVideoView;
    private final ImageView mPoster;
    private final View mPlayButton;
    private final Listener mListener;
    private final View mControls;
    private final SeekBar mSeekBar;
    private final TextView mTime;
    private boolean mReleased = false;
    /** true from play() until stop or the end, also while paused */
    private boolean mPlaying = false;
    private boolean mPaused = false;

    public VideoPageController(View root, String path, Listener listener) {
        if (path == null) throw new IllegalArgumentException("path must not be null");
        mPath = path;
        mListener = listener;
        mVideoView = (VideoView) root.findViewById(R.id.video);
        mPoster = (ImageView) root.findViewById(R.id.poster);
        mPlayButton = root.findViewById(R.id.play);
        mControls = root.findViewById(R.id.controls);
        mSeekBar = (SeekBar) root.findViewById(R.id.seek);
        mTime = (TextView) root.findViewById(R.id.time);

        mPlayButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                play();
            }
        });
        // the whole page, not only the picture: in landscape black bars stand beside the video
        root.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                togglePause();
            }
        });
        // a tap between the control buttons must not resume the video
        mControls.setClickable(true);
        root.findViewById(R.id.resume).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                resume();
            }
        });
        root.findViewById(R.id.back).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                seekBy(-SKIP_MILLISECS);
            }
        });
        root.findViewById(R.id.forward).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                seekBy(SKIP_MILLISECS);
            }
        });
        root.findViewById(R.id.exit).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                stop();
            }
        });
        mSeekBar.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                // a horizontal drag on the bar must not swipe the pager to the next photo
                v.getParent().requestDisallowInterceptTouchEvent(true);
                return false;
            }
        });
        mSeekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser) {
                    mVideoView.seekTo(progress);
                    showTime(progress);
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
                // nothing to prepare: onProgressChanged jumps while the finger moves
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                // the last onProgressChanged already jumped to the final position
            }
        });
        mVideoView.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
            @Override
            public void onCompletion(MediaPlayer mp) {
                showPoster();
                if (mListener != null) mListener.onVideoEnded(VideoPageController.this);
            }
        });
        mVideoView.setOnErrorListener(new MediaPlayer.OnErrorListener() {
            @Override
            public boolean onError(MediaPlayer mp, int what, int extra) {
                Log.w(LOG_TAG, "can not play " + mPath + " what=" + what + " extra=" + extra);
                showPoster();
                // returning true: no system dialog. The listener moves a slideshow on.
                if (mListener != null) mListener.onVideoEnded(VideoPageController.this);
                return true;
            }
        });
        loadPoster();
    }

    private void loadPoster() {
        try {
            sPosterPool.execute(new Runnable() {
                @Override
                public void run() {
                    final Bitmap frame = VideoFrames.loadFrame(mPath, POSTER_SIZE);
                    if (frame == null) return;
                    sUiHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            if (!mReleased) mPoster.setImageBitmap(frame);
                        }
                    });
                }
            });
        } catch (RejectedExecutionException ex) {
            Log.w(LOG_TAG, "no poster for " + mPath, ex);
        }
    }

    private void showPoster() {
        mPlaying = false;
        mPaused = false;
        mControls.setVisibility(View.GONE);
        mPoster.setVisibility(View.VISIBLE);
        mPlayButton.setVisibility(View.VISIBLE);
    }

    /** a click on the video: playing becomes paused (with the control bar), paused plays on */
    private void togglePause() {
        if (!mPlaying) return;
        if (mPaused) {
            resume();
        } else {
            mVideoView.pause();
            mPaused = true;
            int duration = Math.max(0, mVideoView.getDuration());
            mSeekBar.setMax(duration);
            showPosition(mVideoView.getCurrentPosition());
            mControls.setVisibility(View.VISIBLE);
        }
    }

    private void resume() {
        if (!mPlaying || mReleased) return;
        mPaused = false;
        mControls.setVisibility(View.GONE);
        mVideoView.start();
    }

    private void seekBy(int deltaMillisecs) {
        int duration = Math.max(0, mVideoView.getDuration());
        int target = Math.max(0, Math.min(duration, mVideoView.getCurrentPosition() + deltaMillisecs));
        mVideoView.seekTo(target);
        showPosition(target);
    }

    private void showPosition(int millisecs) {
        mSeekBar.setProgress(millisecs);
        showTime(millisecs);
    }

    private void showTime(int millisecs) {
        mTime.setText(MediaDetailFormat.duration(millisecs) + " / "
                + MediaDetailFormat.duration(Math.max(0, mVideoView.getDuration())) + " ");
    }

    /** keeps the control bar above the photo toolbar, which covers the bottom in portrait */
    public void setControlsBottomMargin(int px) {
        ViewGroup.MarginLayoutParams params = (ViewGroup.MarginLayoutParams) mControls.getLayoutParams();
        if (params.bottomMargin != px) {
            params.bottomMargin = px;
            mControls.setLayoutParams(params);
        }
    }

    /** true if the touch is on the visible control bar of a paused video */
    public boolean isOnControls(float rawX, float rawY) {
        if (mControls.getVisibility() != View.VISIBLE) return false;
        Rect bounds = new Rect();
        return mControls.getGlobalVisibleRect(bounds) && bounds.contains((int) rawX, (int) rawY);
    }

    /** starts the video from the beginning */
    public void play() {
        if (mReleased) return;
        mPlaying = true;
        mPaused = false;
        mControls.setVisibility(View.GONE);
        mPlayButton.setVisibility(View.GONE);
        mPoster.setVisibility(View.GONE);
        mVideoView.setVideoPath(mPath);
        mVideoView.start();
    }

    /** stops the video and shows the poster again */
    public void stop() {
        if (mReleased) return;
        mVideoView.stopPlayback();
        showPoster();
    }

    public void release() {
        mReleased = true;
        mVideoView.stopPlayback();
    }
}
