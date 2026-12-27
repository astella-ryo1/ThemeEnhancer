package io.github.notificationglass;

import android.content.res.Resources;
import android.view.View;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

final class ResourceIds {
    private static final ConcurrentHashMap<String, Integer> CACHE = new ConcurrentHashMap<>();

    interface Lookup {
        int getIdentifier(String name, String defType, String defPackage);
    }

    private ResourceIds() {
    }

    static int resolve(Resources resources, String packageName, String type, String name) {
        if (resources == null) {
            return 0;
        }
        return resolve(CACHE, resources::getIdentifier, packageName, type, name);
    }

    static int resolve(Map<String, Integer> cache, Lookup lookup,
            String packageName, String type, String name) {
        if (cache == null || lookup == null || packageName == null || type == null || name == null
                || packageName.isEmpty() || type.isEmpty() || name.isEmpty()) {
            return 0;
        }
        String key = packageName + ":" + type + "/" + name;
        Integer cached = cache.get(key);
        if (cached != null && cached != 0) {
            return cached;
        }
        int id;
        try {
            id = Math.max(0, lookup.getIdentifier(name, type, packageName));
        } catch (RuntimeException ignored) {
            return 0;
        }
        if (id != 0) {
            cache.put(key, id);
        }
        return id;
    }

    static View findByName(View root, String packageName, String name) {
        if (root == null) {
            return null;
        }
        int id = resolve(root.getResources(), packageName, "id", name);
        return id != 0 ? root.findViewById(id) : null;
    }

    static boolean matchesId(View view, String packageName, String name) {
        if (view == null) {
            return false;
        }
        int viewId = view.getId();
        if (viewId == View.NO_ID || viewId == 0) {
            return false;
        }
        int targetId = resolve(view.getResources(), packageName, "id", name);
        return targetId != 0 && viewId == targetId;
    }

    static int dimensionPixelSize(Resources resources, String packageName, String name, int fallbackPx) {
        int id = resolve(resources, packageName, "dimen", name);
        if (id == 0) {
            return fallbackPx;
        }
        try {
            return resources.getDimensionPixelSize(id);
        } catch (RuntimeException ignored) {
            return fallbackPx;
        }
    }
}
