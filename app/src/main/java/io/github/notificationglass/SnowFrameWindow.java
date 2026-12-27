package io.github.notificationglass;

import java.util.Arrays;
import java.util.Objects;
import java.util.concurrent.Executor;

final class SnowFrameWindow<T> implements AutoCloseable {
    static final int FRAME_COUNT = 60;
    static final int CAPACITY = 6;

    @FunctionalInterface
    interface Decoder<T> {
        T decode(int frame) throws Exception;
    }

    private final Executor worker;
    private final Decoder<T> decoder;
    private final Object[] frames = new Object[FRAME_COUNT + 1];
    private int requested;
    private int generation;
    private boolean running;
    private boolean closed;
    private Exception failure;

    SnowFrameWindow(Executor worker, Decoder<T> decoder) {
        this.worker = Objects.requireNonNull(worker);
        this.decoder = Objects.requireNonNull(decoder);
    }

    // A miss leaves the caller free to use its existing rendering path.
    synchronized T request(int frame) {
        if (frame < 1 || frame > FRAME_COUNT) {
            throw new IllegalArgumentException("Snow frame out of range: " + frame);
        }
        if (closed || failure != null) {
            return null;
        }
        holding = false;
        if (requested != frame) {
            requested = frame;
            for (int index = 2; index <= FRAME_COUNT; index++) {
                if (!wanted(index)) {
                    frames[index] = null;
                }
            }
        }
        if (!running && nextMissing() != 0) {
            running = true;
            try {
                worker.execute(this::prefetch);
            } catch (RuntimeException error) {
                fail(error);
            }
        }
        @SuppressWarnings("unchecked")
        T result = (T) frames[frame];
        return result;
    }

    synchronized void startWith(int frame, T alreadyDecoded) {
        if (closed || failure != null || requested != 0) return;
        if (frame < 1 || frame > FRAME_COUNT) {
            throw new IllegalArgumentException("Snow frame out of range: " + frame);
        }
        frames[frame] = Objects.requireNonNull(alreadyDecoded);
        request(frame);
    }

    synchronized void remember(int frame, T decoded) {
        if (!closed && failure == null && wanted(frame) && frames[frame] == null) {
            frames[frame] = Objects.requireNonNull(decoded);
        }
    }

    private boolean holding;
    synchronized void hold() {
        holding = true;
        generation++;
    }
    synchronized void resume() {
        holding = false;
        request(requested == 0 ? 1 : requested);
    }
    synchronized void pause() {
        requested = 0;
        generation++;
        Arrays.fill(frames, 2, frames.length, null);
    }

    @Override
    public synchronized void close() {
        pause();
        closed = true;
        frames[1] = null;
    }

    synchronized int cachedCount() {
        int count = 0;
        for (Object frame : frames) {
            if (frame != null) {
                count++;
            }
        }
        return count;
    }

    synchronized Exception failure() {
        return failure;
    }

    private boolean wanted(int frame) {
        if (frame == 1 || requested == 0) {
            return frame == 1;
        }
        int distance = (frame - requested + FRAME_COUNT) % FRAME_COUNT;
        int ahead = requested == 1 || requested + CAPACITY - 2 > FRAME_COUNT
                ? CAPACITY - 1 : CAPACITY - 2;
        return distance <= ahead;
    }

    private int nextMissing() {
        if (holding || requested == 0 || closed || failure != null) {
            return 0;
        }
        if (frames[1] == null) {
            return 1;
        }
        for (int offset = 0; offset < CAPACITY; offset++) {
            int frame = (requested + offset - 1) % FRAME_COUNT + 1;
            if (wanted(frame) && frames[frame] == null) {
                return frame;
            }
        }
        return 0;
    }

    private void prefetch() {
        while (true) {
            int frame;
            int token;
            synchronized (this) {
                frame = nextMissing();
                if (frame == 0) {
                    running = false;
                    return;
                }
                token = generation;
            }
            T decoded;
            try {
                decoded = Objects.requireNonNull(decoder.decode(frame));
            } catch (Exception error) {
                synchronized (this) {
                    if (generation == token && wanted(frame)) {
                        fail(error);
                        return;
                    }
                }
                continue;
            }
            synchronized (this) {
                if (generation == token && wanted(frame) && frames[frame] == null) {
                    frames[frame] = decoded;
                }
            }
        }
    }

    private void fail(Exception error) {
        failure = error;
        running = false;
        Arrays.fill(frames, null);
    }
}
