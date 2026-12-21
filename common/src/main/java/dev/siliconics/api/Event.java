package dev.siliconics.api;

import dev.siliconics.Siliconics;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * Listeners for one kind of event. Listeners may be added and removed from any thread, best while mods load. They are
 * called on the server thread, in the order they were added. A listener that throws is logged, once, and the others are
 * still called; the mod goes on as if nobody listened. Stable.
 */
public final class Event<T> {
    private final String name;
    private final List<Consumer<? super T>> listeners = new CopyOnWriteArrayList<>();
    private final Set<Consumer<? super T>> logged = ConcurrentHashMap.newKeySet();

    Event(String name) { this.name = name; }

    /** Adds a listener. Adding the same one twice calls it twice. */
    public void listen(Consumer<? super T> listener) { listeners.add(listener); }

    /** Removes a listener, once. */
    public void stopListening(Consumer<? super T> listener) { listeners.remove(listener); }

    /** Whether anyone listens, so that the mod can skip the work of making an event that nobody would read. */
    public boolean listened() { return !listeners.isEmpty(); }

    void fire(T event) {
        for (Consumer<? super T> l : listeners) {
            try {
                l.accept(event);
            } catch (RuntimeException e) {
                if (logged.add(l)) Siliconics.LOG.error("A listener of the Siliconics event {} failed, and will not be logged again", name, e);
            }
        }
    }
}
