package dev.lazurite.toolbox.impl.event;

import dev.lazurite.toolbox.api.event.Event;

import java.lang.reflect.Method;
import java.util.ArrayList;

/**
 * The implementation of {@link Event}.
 * @param <T> the functional interface
 */
public class EventImpl<T> implements Event<T> {
    private final ArrayList<T> events = new ArrayList<>();

    @Override
    public void register(T t) {
        events.add(t);
    }

    @Override
    public void invoke(Object... params) {
        for (T event : events) {
            final var method = resolve(event, params);

            try {
                method.setAccessible(true);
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
     * {@code getMethods()[0]} is arbitrary for a lambda: the class also inherits Object's methods.
     * Pick the one method that is not Object's and whose parameter types accept the arguments.
     */
    private static Method resolve(Object event, Object[] params) {
        for (var method : event.getClass().getMethods()) {
            if (method.getDeclaringClass() == Object.class) {
                continue;
            }

            final var types = method.getParameterTypes();

            if (types.length != params.length) {
                continue;
            }

            boolean assignable = true;

            for (int i = 0; i < types.length; i++) {
                if (params[i] != null && !types[i].isInstance(params[i])) {
                    assignable = false;
                    break;
                }
            }

            if (assignable) {
                return method;
            }
        }

        return event.getClass().getMethods()[0];
    }
}