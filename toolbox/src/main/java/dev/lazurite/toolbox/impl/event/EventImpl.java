package dev.lazurite.toolbox.impl.event;

import dev.lazurite.toolbox.api.event.Event;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Map;

/**
 * The implementation of {@link Event}.
 * @param <T> the functional interface
 */
public class EventImpl<T> implements Event<T> {
    private static final Map<Class<?>, Class<?>> BOXED = Map.of(
            boolean.class, Boolean.class,
            byte.class, Byte.class,
            char.class, Character.class,
            short.class, Short.class,
            int.class, Integer.class,
            long.class, Long.class,
            float.class, Float.class,
            double.class, Double.class
    );

    private final ArrayList<T> events = new ArrayList<>();
    private final Map<Object, Method> methods = new IdentityHashMap<>();

    @Override
    public void register(T t) {
        events.add(t);
    }

    @Override
    public void invoke(Object... params) {
        for (T event : events) {
            var method = methods.get(event);

            if (method == null || !accepts(method, params)) {
                method = resolve(event, params);
                method.setAccessible(true);
                methods.put(event, method);
            }

            try {
                method.invoke(event, params);
            } catch (IllegalArgumentException e) {
                e.printStackTrace();
                throw new RuntimeException(String.format("Event %s requires %d parameters but %d parameters were given.", event.getClass().getName(), method.getParameterCount(), params.length));
            } catch (Exception e) {
                e.printStackTrace();
                throw new RuntimeException(String.format("Failed to invoke %s in %s.", method.getName(), event.getClass().getName()));
            }
        }
    }

    /**
     * A primitive parameter takes the boxed argument; {@code Class#isInstance} alone rejects it.
     */
    private static boolean matches(Class<?> type, Object value) {
        if (value == null) {
            return true;
        }

        if (type.isPrimitive()) {
            return BOXED.getOrDefault(type, Void.class).isInstance(value);
        }

        return type.isInstance(value);
    }

    private static boolean accepts(Method method, Object[] params) {
        final var types = method.getParameterTypes();

        if (types.length != params.length) {
            return false;
        }

        for (int i = 0; i < types.length; i++) {
            if (!matches(types[i], params[i])) {
                return false;
            }
        }

        return true;
    }

    /**
     * Pick the method that is not Object's and whose parameter types accept the arguments, preferring
     * one the listener's own interfaces declare so the choice does not depend on {@code getMethods()}
     * order; only when no interface qualifies does the scan order decide.
     */
    private static Method resolve(Object event, Object[] params) {
        final var interfaces = event.getClass().getInterfaces();
        Method fallback = null;

        for (var method : event.getClass().getMethods()) {
            if (method.getDeclaringClass() == Object.class || !accepts(method, params)) {
                continue;
            }

            if (fallback == null) {
                fallback = method;
            }

            if (declaredBy(interfaces, method)) {
                return method;
            }
        }

        return fallback != null ? fallback : event.getClass().getMethods()[0];
    }

    private static boolean declaredBy(Class<?>[] interfaces, Method method) {
        for (var type : interfaces) {
            try {
                type.getMethod(method.getName(), method.getParameterTypes());
                return true;
            } catch (NoSuchMethodException ignored) {
                // not declared here, try the next interface
            }
        }

        return false;
    }
}
