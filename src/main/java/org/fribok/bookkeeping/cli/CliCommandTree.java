package org.fribok.bookkeeping.cli;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/** Explicit command catalogue. A handler and its argument bindings are created only on the selected path. */
final class CliCommandTree {
    @FunctionalInterface
    interface Binder<T> {
        void bind(T command, CliArguments args, Object parent, CliContext context);
    }

    record Definition<T>(String name, String description, Supplier<T> factory, Binder<T> binder,
                         List<Supplier<Definition<?>>> children) {
        CliArguments arguments(Object instance, Object parent, CliContext context) {
            CliArguments args = new CliArguments();
            // The root instance is supplied by the caller; all others come from this definition's factory.
            @SuppressWarnings("unchecked")
            T command = (T) instance;
            binder.bind(command, args, parent, context);
            return args;
        }
    }

    @SafeVarargs
    static <T> Definition<T> command(String name, String description, Supplier<T> factory, Binder<T> binder,
                                     Supplier<Definition<?>>... children) {
        return new Definition<>(name, description, factory, binder, List.of(children.clone()));
    }

    static <T> Definition<T> command(String name, String description, Supplier<T> factory) {
        return new Definition<>(name, description, factory, (instance, args, parent, context) -> {}, List.of());
    }

    private final Definition<?> definition;
    private final String qualifiedName;
    private Map<String, CliCommandTree> children;

    private CliCommandTree(Definition<?> definition, String prefix) {
        this.definition = definition;
        qualifiedName = prefix.isEmpty() ? name() : prefix + " " + name();
    }

    static CliCommandTree root() {
        return of(BokfriCli.definition());
    }

    static CliCommandTree of(Definition<?> definition) {
        return new CliCommandTree(definition, "");
    }

    Map<String, CliCommandTree> getSubcommands() {
        if (children == null) {
            Map<String, CliCommandTree> result = new LinkedHashMap<>();
            for (var entry : definition.children()) {
                CliCommandTree child = new CliCommandTree(entry.get(), qualifiedName);
                if (result.put(child.name(), child) != null) {
                    throw new IllegalArgumentException("Duplicate command: " + child.qualifiedName());
                }
            }
            children = Collections.unmodifiableMap(result);
        }
        return children;
    }

    Object newInstance() {
        return definition.factory().get();
    }

    CliArguments arguments(Object instance, Object parent, CliContext context) {
        return definition.arguments(instance, parent, context);
    }

    String name() {
        return definition.name();
    }

    String qualifiedName() {
        return qualifiedName;
    }

    String description() {
        return definition.description();
    }

    boolean hasChildren() {
        return !definition.children().isEmpty();
    }
}
