package com.researchengine.streaming;

import java.util.function.Consumer;

public class ProgressBus {

    private Consumer<ProgressEvent> listener;

    public void subscribe(Consumer<ProgressEvent> listener) {
        this.listener = listener;
    }

    public void emit(String step, String detail) {
        if (listener != null) {
            listener.accept(new ProgressEvent(step, detail));
        }
    }

    public record ProgressEvent(String step, String detail) {}
}
