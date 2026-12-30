// SPDX-FileCopyrightText: 2026 Jamie Rowe
// SPDX-License-Identifier: MIT
package ca.palisadoes.benchmarks;

import ca.palisadoes.core.Money;
import ca.palisadoes.core.NonceManager;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.Threads;
import org.openjdk.jmh.annotations.Warmup;

/** When is a parallel stream worth it? Rarely for small lists: splitting the work costs more than doing it. */
@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MICROSECONDS)
@Fork(1)
@Warmup(iterations = 3, time = 1)
@Measurement(iterations = 3, time = 1)
public class CoreBenchmarks {

    private final List<Money> small = amounts(100);
    private final List<Money> large = amounts(1_000_000);
    private final NonceManager nonces = new NonceManager(() -> 0);

    private static List<Money> amounts(int count) {
        return IntStream.range(0, count).mapToObj(Money::cad).toList();
    }

    @Benchmark
    public long smallSequential() {
        return small.stream().mapToLong(Money::minor).sum();
    }

    @Benchmark
    public long smallParallel() {
        return small.parallelStream().mapToLong(Money::minor).sum();
    }

    @Benchmark
    public long smallLoop() {
        long sum = 0;
        for (Money money : small) {
            sum += money.minor();
        }
        return sum;
    }

    @Benchmark
    public long largeSequential() {
        return large.stream().mapToLong(Money::minor).sum();
    }

    @Benchmark
    public long largeParallel() {
        return large.parallelStream().mapToLong(Money::minor).sum();
    }

    @Benchmark
    @Threads(8)
    public long contendedNonce() {
        return nonces.take();
    }
}
