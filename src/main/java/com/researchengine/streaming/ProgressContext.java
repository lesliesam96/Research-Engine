package com.researchengine.streaming;

public final class ProgressContext {

    private static final ThreadLocal<ProgressBus> CURRENT = new ThreadLocal<>();

    private ProgressContext() {}

    public static void set(ProgressBus bus) {
        CURRENT.set(bus);
    }

    public static void clear() {
        CURRENT.remove();
    }

    public static void emit(String step, String detail) {
        ProgressBus bus = CURRENT.get();
        if (bus != null) {
            bus.emit(step, detail);
        }
    }
}
