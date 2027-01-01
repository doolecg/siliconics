package dev.siliconics.core.quantum;

import dev.siliconics.core.Maths;

/**
 * A QPU's condition, saved as plain data. {@code faulted} remembers that the last step already had a fault,
 * so that one fault costs qubits once however long it lasts.
 */
public record Qpu(int rated, int qubits, boolean faulted) {

    public static Qpu fresh(int rated) { return new Qpu(rated, rated, false); }

    /**
     * {@code working} is whether it was running a job or link; {@code held} is whether seal, power and
     * cooling were all good. A fault that starts during work takes a tenth of the remaining qubits,
     * rounded up.
     */
    public Qpu step(boolean working, boolean held) {
        if (held) return faulted ? new Qpu(rated, qubits, false) : this;
        if (faulted) return this;
        int lost = working ? Maths.ceilDiv(qubits, 10) : 0;
        return new Qpu(rated, qubits - lost, true);
    }

    public boolean damaged() { return qubits < rated; }

    public Qpu repaired() { return new Qpu(rated, rated, faulted); }

    public static long linkMbps(int qubits, QuantumSettings settings) { return qubits * settings.mbpsPerQubit(); }
}
