package io.github.kio7po.familiarsongs.platform;

import java.util.ServiceLoader;

/**
 * Loader-specific implementations that common code needs at runtime. Each loader module provides them
 * through a {@code META-INF/services} file.
 */
public final class Services {
    public static final NetworkHelper NETWORK = load(NetworkHelper.class);

    private Services() {
    }

    private static <T> T load(Class<T> type) {
        return ServiceLoader.load(type, Services.class.getClassLoader()).findFirst()
                .orElseThrow(() -> new IllegalStateException("No implementation of " + type.getName() + " for this loader"));
    }
}
