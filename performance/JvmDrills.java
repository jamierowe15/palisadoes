// SPDX-FileCopyrightText: 2026 Jamie Rowe
// SPDX-License-Identifier: MIT
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.StructuredTaskScope;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;
import java.util.concurrent.locks.ReentrantLock;
import jdk.jfr.Recording;
import jdk.jfr.consumer.RecordingFile;

/**
 * Plants a fault, measures it, fixes it, and measures again. Fails if the fix does not show.
 * Run: java --enable-preview --source 21 performance/JvmDrills.java report.md
 */
public class JvmDrills {

    record Result(String drill, String unit, double before, double after, double wanted, String cause) {
        boolean ok() {
            return after <= before * wanted;
        }
    }

    static final ScopedValue<String> CUSTOMER = ScopedValue.newInstance();
    static final ThreadLocal<byte[]> BUFFER = ThreadLocal.withInitial(() -> new byte[64 * 1024]);

    public static void main(String[] args) throws Exception {
        List<Result> results = new ArrayList<>();
        results.add(lockContention());
        results.add(allocation());
        results.add(pinning());
        results.add(threadLocals());
        results.add(garbageCollector());
        structuredConcurrency();

        var text = new StringBuilder("| Drill | Before | After | Cause |\n|---|---:|---:|---|\n");
        for (Result r : results) {
            text.append(String.format(Locale.ROOT, "| %s %s | %,.1f %s | %,.1f %s | %s |%n", r.ok() ? "✅" : "❌",
                    r.drill(), r.before(), r.unit(), r.after(), r.unit(), r.cause()));
        }
        System.out.print(text);
        if (args.length > 0) {
            Files.writeString(Path.of(args[0]), text);
        }
        if (!results.stream().allMatch(Result::ok)) {
            System.exit(1);
        }
    }

    /** Every thread queues for one lock held across slow work, versus holding it only for the update. */
    static Result lockContention() throws Exception {
        var lock = new ReentrantLock();
        long[] total = new long[1];
        double wide = time(16, 10, () -> {
            lock.lock();
            try {
                LockSupport.parkNanos(1_000_000); // validation, done while holding the lock
                total[0]++;
            } finally {
                lock.unlock();
            }
        });
        double narrow = time(16, 10, () -> {
            LockSupport.parkNanos(1_000_000);
            lock.lock();
            try {
                total[0]++;
            } finally {
                lock.unlock();
            }
        });
        return new Result("Lock contention", "ms", wide, narrow, 0.5, "Slow work was inside the lock");
    }

    /** Bytes allocated for each formatted amount. */
    static Result allocation() {
        double before = allocatedPerCall(() -> String.format("%d.%02d", cents / 100, cents % 100));
        double after = allocatedPerCall(() -> cents / 100 + (cents % 100 < 10 ? ".0" : ".") + cents % 100);
        return new Result("Allocation hotspot", "bytes/call", before, after, 0.5,
                "String.format parses its pattern and boxes numbers on every call");
    }

    /** Java 21: blocking inside synchronized pins the carrier thread. JFR records every case. */
    static Result pinning() throws Exception {
        Object monitor = new Object();
        var lock = new ReentrantLock();
        double pinned = countPinned(() -> {
            synchronized (monitor) {
                sleep(30);
            }
        });
        double free = countPinned(() -> {
            lock.lock();
            try {
                sleep(30);
            } finally {
                lock.unlock();
            }
        });
        return new Result("Virtual thread pinning", "JFR events", pinned, free, 0, "synchronized around a blocking call");
    }

    /** A cached buffer per thread is thrifty with 200 pooled threads and ruinous with 2,000 virtual ones. */
    static Result threadLocals() throws Exception {
        double before = heapHeldBy(2_000, () -> BUFFER.get()[0] = 1);
        double after = heapHeldBy(2_000, () -> ScopedValue.where(CUSTOMER, "nadia").run(CUSTOMER::get));
        return new Result("ThreadLocal on virtual threads", "MB held", before, after, 0.5,
                "Each virtual thread built its own 64 KB buffer");
    }

    /** Same workload in two child JVMs, comparing the longest pause. */
    static Result garbageCollector() throws Exception {
        double parallel = longestPause("-XX:+UseParallelGC");
        double zgc = longestPause("-XX:+UseZGC", "-XX:+ZGenerational");
        return new Result("Longest GC pause, Parallel vs ZGC", "ms", parallel, zgc, 0.8,
                "Parallel stops the program to collect; ZGC works beside it");
    }

    /** Two lookups run together. When one fails the other is cancelled, not left running. */
    static void structuredConcurrency() throws Exception {
        var cancelled = new CountDownLatch(1);
        try (var scope = new StructuredTaskScope.ShutdownOnFailure()) {
            scope.fork(() -> {
                try {
                    Thread.sleep(10_000);
                } catch (InterruptedException e) {
                    cancelled.countDown();
                }
                return "balance";
            });
            scope.fork((Callable<String>) () -> {
                Thread.sleep(50);
                throw new IllegalStateException("sanctions service down");
            });
            scope.join();
            if (scope.exception().isEmpty()) {
                throw new AssertionError("The failure was lost");
            }
        }
        if (!cancelled.await(1, TimeUnit.SECONDS)) {
            throw new AssertionError("The sibling task kept running");
        }
    }

    // ---- measuring ----

    static double time(int threads, int rounds, Runnable work) throws Exception {
        long start = System.nanoTime();
        try (var executor = Executors.newFixedThreadPool(threads)) {
            for (int i = 0; i < threads * rounds; i++) {
                executor.submit(work);
            }
        }
        return (System.nanoTime() - start) / 1e6;
    }

    static volatile Object sink;
    static volatile long cents = 1_234_567; // volatile, so the compiler cannot precompute the answer

    static double allocatedPerCall(Callable<String> work) {
        var threads = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
        try {
            for (int i = 0; i < 50_000; i++) {
                sink = work.call();
            }
            long before = threads.getCurrentThreadAllocatedBytes();
            for (int i = 0; i < 10_000; i++) {
                sink = work.call();
            }
            return (threads.getCurrentThreadAllocatedBytes() - before) / 10_000.0;
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    static double countPinned(Runnable work) throws Exception {
        Path file = Files.createTempFile("pinning", ".jfr");
        try (var recording = new Recording()) {
            recording.enable("jdk.VirtualThreadPinned").withoutThreshold();
            recording.start();
            try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
                for (int i = 0; i < 5; i++) {
                    executor.submit(work);
                }
            }
            recording.stop();
            recording.dump(file);
        }
        return RecordingFile.readAllEvents(file).stream()
                .filter(e -> e.getEventType().getName().equals("jdk.VirtualThreadPinned")).count();
    }

    static double heapHeldBy(int threads, Runnable work) throws Exception {
        var ready = new CountDownLatch(threads);
        var release = new CountDownLatch(1);
        long before = usedHeap();
        double held;
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int i = 0; i < threads; i++) {
                executor.submit(() -> {
                    work.run();
                    ready.countDown();
                    release.await();
                    return null;
                });
            }
            ready.await();
            held = (usedHeap() - before) / 1e6;
            release.countDown();
        }
        return Math.max(held, 0.1);
    }

    static long usedHeap() {
        System.gc();
        return ManagementFactory.getMemoryMXBean().getHeapMemoryUsage().getUsed();
    }

    static double longestPause(String... collector) throws Exception {
        Path log = Files.createTempFile("gc", ".log");
        List<String> command = new ArrayList<>(List.of(ProcessHandle.current().info().command().orElse("java"),
                "-Xmx512m", "-Xlog:gc,safepoint:file=" + log));
        command.addAll(List.of(collector));
        command.addAll(List.of("--enable-preview", "--source", "21", Path.of("performance", "GcLoad.java").toString()));
        if (new ProcessBuilder(command).inheritIO().start().waitFor() != 0) {
            throw new IllegalStateException("GC workload failed");
        }
        double longest = 0;
        for (String line : Files.readAllLines(log)) {
            int at = line.indexOf("At safepoint: ");
            if (at >= 0) {
                longest = Math.max(longest, Double.parseDouble(line.substring(at + 14).split(" ")[0]) / 1e6);
            }
        }
        return longest;
    }

    static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
