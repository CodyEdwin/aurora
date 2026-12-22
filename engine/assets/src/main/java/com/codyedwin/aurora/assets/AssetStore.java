package com.codyedwin.aurora.assets;

import com.badlogic.gdx.utils.Disposable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** Typed, lazily populated asset cache with centralized disposal of GPU/OS resources. */
public final class AssetStore implements Disposable {
    private final Map<String, Object> assets = new HashMap<>();
    private final List<Disposable> disposables = new ArrayList<>();

    private static String key(Class<?> type, String name) {
        return type.getName() + ":" + name;
    }

    /** Returns the cached asset, loading it on first access. */
    @SuppressWarnings("unchecked")
    public <T> T get(Class<T> type, String name, Function<String, T> loader) {
        String k = key(type, name);
        Object existing = assets.get(k);
        if (existing != null) {
            return (T) existing;
        }
        T loaded = loader.apply(name);
        if (loaded == null) {
            throw new IllegalStateException("Asset loader returned null for " + type.getSimpleName() + " '" + name + "'");
        }
        assets.put(k, loaded);
        if (loaded instanceof Disposable d) {
            disposables.add(d);
        }
        return loaded;
    }

    public <T> void put(Class<T> type, String name, T value) {
        assets.put(key(type, name), value);
        if (value instanceof Disposable d) {
            disposables.add(d);
        }
    }

    public <T> T getIfPresent(Class<T> type, String name) {
        return type.cast(assets.get(key(type, name)));
    }

    /** Registers a resource for disposal that is not stored in the cache itself. */
    public <T extends Disposable> T manage(T disposable) {
        disposables.add(disposable);
        return disposable;
    }

    public int size() {
        return assets.size();
    }

    public void clear() {
        dispose();
        assets.clear();
    }

    @Override
    public void dispose() {
        for (int i = disposables.size() - 1; i >= 0; i--) {
            try {
                disposables.get(i).dispose();
            } catch (RuntimeException ignored) {
                // Keep disposing remaining resources.
            }
        }
        disposables.clear();
    }
}
