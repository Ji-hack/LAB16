package com.example.stopwatchservice;

import android.Manifest;
import android.animation.ValueAnimator;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.os.IBinder;
import android.view.View;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.widget.Button;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

public class MainActivity extends AppCompatActivity {

    // UI elements
    private TextView timeDisplay;
    private TextView statusLabel;
    private Button   primaryBtn;
    private Button   resetBtn;
    private View     pulseRing;

    // Service state
    private StopwatchService stopwatchService;
    private boolean          isServiceBound  = false;
    private boolean          isPaused        = false;

    private ValueAnimator ringAnimator;

    /** Handles service connection lifecycle */
    private final ServiceConnection serviceConn = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder binder) {
            StopwatchService.TimerBinder tb = (StopwatchService.TimerBinder) binder;
            stopwatchService = tb.getService();
            isServiceBound   = true;
            refreshUiFromService();
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            isServiceBound = false;
        }
    };

    /** Receives periodic time updates from the service */
    private final BroadcastReceiver timeReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            long elapsed = intent.getLongExtra(StopwatchService.EXTRA_ELAPSED, 0);
            timeDisplay.setText(StopwatchService.formatMillis(elapsed));
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        applySystemBarColors();
        bindViews();
        requestNotificationPermission();
        initRingAnimation();

        primaryBtn.setOnClickListener(v -> onPrimaryButtonClick());
        resetBtn.setOnClickListener(v -> onResetButtonClick());
    }

    private void applySystemBarColors() {
        getWindow().setStatusBarColor(Color.parseColor("#0A0A0F"));
        getWindow().setNavigationBarColor(Color.parseColor("#0A0A0F"));
    }

    private void bindViews() {
        timeDisplay = findViewById(R.id.tvDisplay);
        statusLabel = findViewById(R.id.tvStatus);
        primaryBtn  = findViewById(R.id.btnAction);
        resetBtn    = findViewById(R.id.btnReset);
        pulseRing   = findViewById(R.id.ringPulse);
    }

    private void onPrimaryButtonClick() {
        if (!isServiceBound) {
            startAndBindService();
            isPaused = false;
            setRunningState();
        } else if (stopwatchService.isRunning()) {
            dispatchServiceCommand(StopwatchService.ACTION_PAUSE);
            isPaused = true;
            setPausedState();
        } else {
            dispatchServiceCommand(StopwatchService.ACTION_RESUME);
            isPaused = false;
            setRunningState();
        }
    }

    private void onResetButtonClick() {
        if (isServiceBound) {
            unbindService(serviceConn);
            isServiceBound = false;
        }
        dispatchServiceCommand(StopwatchService.ACTION_STOP);
        isPaused = false;
        timeDisplay.setText("00:00.00");
        setIdleState();
    }

    private void startAndBindService() {
        Intent intent = new Intent(this, StopwatchService.class);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent);
        } else {
            startService(intent);
        }
        bindService(intent, serviceConn, Context.BIND_AUTO_CREATE);
    }

    private void dispatchServiceCommand(String command) {
        Intent intent = new Intent(this, StopwatchService.class);
        intent.setAction(command);
        startService(intent);
    }

    private void refreshUiFromService() {
        if (stopwatchService.isRunning()) {
            setRunningState();
        } else {
            timeDisplay.setText(StopwatchService.formatMillis(stopwatchService.getElapsedMs()));
            setPausedState();
        }
    }

    private void setRunningState() {
        primaryBtn.setText("PAUSE");
        statusLabel.setText("EN COURS");
        statusLabel.setTextColor(Color.parseColor("#00FFD4"));
        beginRingPulse();
        resetBtn.setVisibility(View.VISIBLE);
    }

    private void setPausedState() {
        primaryBtn.setText("REPRENDRE");
        statusLabel.setText("PAUSE");
        statusLabel.setTextColor(Color.parseColor("#FFB830"));
        stopRingPulse();
        resetBtn.setVisibility(View.VISIBLE);
    }

    private void setIdleState() {
        primaryBtn.setText("DÉMARRER");
        statusLabel.setText("PRÊT");
        statusLabel.setTextColor(Color.parseColor("#555577"));
        stopRingPulse();
        resetBtn.setVisibility(View.GONE);
    }

    private void initRingAnimation() {
        ringAnimator = ValueAnimator.ofFloat(1f, 1.18f, 1f);
        ringAnimator.setDuration(1000);
        ringAnimator.setRepeatCount(ValueAnimator.INFINITE);
        ringAnimator.setInterpolator(new AccelerateDecelerateInterpolator());
        ringAnimator.addUpdateListener(anim -> {
            float scale = (float) anim.getAnimatedValue();
            pulseRing.setScaleX(scale);
            pulseRing.setScaleY(scale);
            pulseRing.setAlpha(2f - scale);
        });
    }

    private void beginRingPulse() {
        if (!ringAnimator.isRunning()) ringAnimator.start();
    }

    private void stopRingPulse() {
        ringAnimator.cancel();
        pulseRing.setScaleX(1f);
        pulseRing.setScaleY(1f);
        pulseRing.setAlpha(0.4f);
    }

    @Override
    protected void onResume() {
        super.onResume();
        IntentFilter filter = new IntentFilter(StopwatchService.BROADCAST_TICK);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(timeReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(timeReceiver, filter);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        unregisterReceiver(timeReceiver);
    }

    @Override
    protected void onDestroy() {
        ringAnimator.cancel();
        if (isServiceBound) unbindService(serviceConn);
        super.onDestroy();
    }

    private void requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(
                        this,
                        new String[]{Manifest.permission.POST_NOTIFICATIONS},
                        99);
            }
        }
    }
}
