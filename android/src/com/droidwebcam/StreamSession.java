package com.droidwebcam;

import android.hardware.camera2.CameraManager;
import android.os.Handler;
import android.os.Looper;
import java.io.IOException;
import java.net.Socket;
import java.util.Arrays;
import java.util.Locale;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import javax.net.ssl.SSLHandshakeException;

final class StreamSession {
    enum Phase { CAMERA_SETUP, PAIRING, OPENING_CAMERA, STREAMING, STOPPING, IDLE, ERROR }

    interface Listener {
        void onState(StreamSession session, Phase phase, String detail);
    }

    private final Handler main = new Handler(Looper.getMainLooper());
    private final Connection.Invite invite;
    private final CaptureSettings settings;
    private final Socket socket = new Socket();
    private final AtomicBoolean stopping = new AtomicBoolean();
    private final AtomicReference<String> cameraError = new AtomicReference<>();
    private final ArrayBlockingQueue<byte[]> frames = new ArrayBlockingQueue<>(1);
    private final PhoneCamera camera;
    private final Listener listener;

    StreamSession(CameraManager manager, Connection.Invite invite, CameraOptions.Camera selectedCamera,
            CameraOptions.Mode mode, CaptureSettings settings, Listener listener) {
        this.invite = invite;
        this.settings = settings;
        this.listener = listener;
        camera = new PhoneCamera(manager, selectedCamera, mode, settings, frame -> {
            if (stopping.get()) return;
            frames.poll();
            frames.offer(frame);
        }, reason -> {
            cameraError.set(reason);
            requestStop();
        });
    }

    void start() {
        new Thread(this::send, "Droid Webcam network").start();
    }

    void requestStop() {
        if (!stopping.compareAndSet(false, true)) return;
        camera.stop();
        frames.clear();
        frames.offer(new byte[0]);
        // Give the worker a brief chance to send the protocol's stop record.
        main.postDelayed(this::closeSocket, 300);
    }

    private void send() {
        String failure = null;
        boolean paired = false;
        try (Connection connection = Connection.open(socket, invite, settings)) {
            paired = true;
            Arrays.fill(invite.secret, (byte) 0);
            if (!stopping.get()) {
                emit(Phase.OPENING_CAMERA, "Waiting for the selected camera.");
                camera.start();
            }
            sendFrames(connection);
            connection.stop();
        } catch (SSLHandshakeException error) {
            if (!stopping.get()) failure = "Could not verify the computer. Copy a new invitation and try again.";
        } catch (Exception error) {
            if (!stopping.get()) {
                failure = (paired ? "Disconnected. " : "Pairing failed. ")
                        + "Check Wi-Fi and the desktop host, then use a new invitation.";
            }
        } finally {
            stopping.set(true);
            Arrays.fill(invite.secret, (byte) 0);
            camera.stop();
            closeSocket();
            String reason = cameraError.get();
            if (reason != null) failure = reason;
            Phase phase = failure == null ? Phase.IDLE : Phase.ERROR;
            String detail = failure == null ? "Use a fresh invitation to connect again." : failure;
            main.post(() -> listener.onState(this, phase, detail));
        }
    }

    private void sendFrames(Connection connection) throws IOException, InterruptedException {
        boolean first = true;
        long intervalStart = 0;
        int sent = 0;
        while (!stopping.get()) {
            byte[] frame = frames.poll(first ? 10 : 3, TimeUnit.SECONDS);
            if (frame == null) throw new IOException("Camera timed out.");
            if (stopping.get()) break;
            if (first) intervalStart = System.nanoTime();
            connection.send(frame);
            sent++;
            long completed = System.nanoTime();
            if (first || completed - intervalStart >= 1_000_000_000L) {
                String measured = first ? settings.fps + " fps target"
                        : String.format(Locale.US, "%.1f / %d fps",
                                sent * 1_000_000_000.0 / (completed - intervalStart), settings.fps);
                emit(Phase.STREAMING, (settings.front ? "Front" : "Rear") + " camera  ·  "
                        + settings.width + " × " + settings.height + "  ·  " + measured);
                first = false;
                sent = 0;
                intervalStart = completed;
            }
        }
    }

    private void emit(Phase phase, String detail) {
        main.post(() -> {
            if (!stopping.get()) listener.onState(this, phase, detail);
        });
    }

    private void closeSocket() {
        try { socket.close(); } catch (IOException ignored) {}
    }
}
