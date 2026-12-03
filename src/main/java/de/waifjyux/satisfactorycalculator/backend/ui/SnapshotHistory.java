package de.waifjyux.satisfactorycalculator.backend.ui;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * One undo or redo stack of json snapshots, stored gzip compressed (json shrinks ~10-20x: a logistics world with
 * 1000 machines is ~0.7 MB of json). At most maxSteps snapshots and roughly maxBytes compressed; the newest one always
 * stays (before, a single snapshot bigger than the limit was dropped right away and there was no undo at all).
 * Not thread safe (the owners synchronize).
 */
public final class SnapshotHistory {

    private final Deque<byte[]> steps = new ArrayDeque<>();
    private final int maxSteps;
    private final int maxBytes;

    public SnapshotHistory(int maxSteps, int maxBytes) {
        this.maxSteps = maxSteps;
        this.maxBytes = maxBytes;
    }

    public void push(String json) {
        steps.push(gzip(json));
        int bytes = 0;
        int count = 0;
        for (var it = steps.iterator(); it.hasNext(); ) {
            byte[] step = it.next();
            bytes += step.length;
            count++;
            if (count > 1 && (count > maxSteps || bytes > maxBytes)) {
                it.remove();
            }
        }
    }

    public String pop() {
        return gunzip(steps.pop());
    }

    public boolean isEmpty() {
        return steps.isEmpty();
    }

    public void clear() {
        steps.clear();
    }

    public int size() {
        return steps.size();
    }

    private static byte[] gzip(String text) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream(Math.max(64, text.length() / 8));
        try (GZIPOutputStream out = new GZIPOutputStream(bytes)) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return bytes.toByteArray();
    }

    private static String gunzip(byte[] data) {
        try (GZIPInputStream in = new GZIPInputStream(new ByteArrayInputStream(data))) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
