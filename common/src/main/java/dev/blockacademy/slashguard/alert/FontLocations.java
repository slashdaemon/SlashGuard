package dev.blockacademy.slashguard.alert;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Optional;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceProvider;

/**
 * Resolves a resource id string to the {@link Resource} the game would open, without naming the location
 * type, which is {@code ResourceLocation} through 1.21.10 and {@code Identifier} from 1.21.11.
 *
 * <p><b>Nothing here is looked up by name.</b> At runtime on Fabric the game's classes and methods carry
 * intermediary names ({@code class_2960}, {@code method_12829}), and string literals are not remapped, so
 * {@code Class.forName} or {@code getMethod("parse", ...)} fail on every version. Instead:
 * <ul>
 *   <li>the location type is the parameter type of {@code ResourceProvider.getResource}, the one
 *       single-argument method on that interface returning {@code Optional};</li>
 *   <li>the factory is a <em>static</em> {@code (String) -> location} method whose result prints back as
 *       its input. Instance methods with the same shape ({@code withPath}, {@code withPrefix},
 *       {@code withSuffix}) and {@code withDefaultNamespace} fail that test; {@code parse} and
 *       {@code tryParse} pass and are equivalent for a well-formed id.</li>
 * </ul>
 *
 * <p>Every path is best-effort and returns empty on failure: attribution must never break font loading.
 */
public final class FontLocations {
    /** A well-formed id used to pick the factory. */
    private static final String PROBE = "minecraft:font/slashguard_probe.ttf";

    private static volatile Method getResource;
    private static volatile Method factory;

    /** The resource the manager resolves {@code id} to (the top pack's), if any. */
    static Optional<Resource> resource(ResourceManager manager, String id) throws ReflectiveOperationException {
        Method lookup = getResource();
        Object location = location(lookup.getParameterTypes()[0], id);
        if (location == null) {
            return Optional.empty();
        }
        Object found = lookup.invoke(manager, location);
        if (found instanceof Optional<?> optional && optional.isPresent()
                && optional.get() instanceof Resource resource) {
            return Optional.of(resource);
        }
        return Optional.empty();
    }

    private static Object location(Class<?> type, String id) throws ReflectiveOperationException {
        Method m = factory;
        if (m == null) {
            m = findFactory(type);
            factory = m;
        }
        Object location = m.invoke(null, id);
        // Guard each use, not just the probe: a location that doesn't print back is not the one asked for
        return location != null && id.equals(location.toString()) ? location : null;
    }

    private static Method findFactory(Class<?> type) throws NoSuchMethodException {
        for (Method candidate : type.getMethods()) {
            if (!Modifier.isStatic(candidate.getModifiers()) || candidate.getParameterCount() != 1
                    || candidate.getParameterTypes()[0] != String.class || candidate.getReturnType() != type) {
                continue;
            }
            try {
                Object probe = candidate.invoke(null, PROBE);
                if (probe != null && PROBE.equals(probe.toString())) {
                    return candidate;
                }
            } catch (ReflectiveOperationException | RuntimeException e) {
                // not this one
            }
        }
        throw new NoSuchMethodException(type.getName() + ": no static String factory that round-trips");
    }

    private static Method getResource() throws NoSuchMethodException {
        Method m = getResource;
        if (m == null) {
            for (Method candidate : ResourceProvider.class.getMethods()) {
                if (candidate.getParameterCount() == 1 && candidate.getReturnType() == Optional.class) {
                    m = candidate;
                    break;
                }
            }
            if (m == null) {
                throw new NoSuchMethodException("ResourceProvider.getResource(location)");
            }
            getResource = m;
        }
        return m;
    }

    private FontLocations() {
    }
}
