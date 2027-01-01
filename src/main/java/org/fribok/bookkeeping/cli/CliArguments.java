package org.fribok.bookkeeping.cli;

import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

/** Typed setters and conversion for the options and positionals of one command instance. */
final class CliArguments {
    enum Mode {
        OPTIONAL, REQUIRED, INHERITED, HIDDEN_INHERITED
    }

    record Value<T>(Function<String, T> parse, boolean flag, String choices) {
        Consumer<String> setter(Consumer<T> setter) {
            return text -> setter.accept(parse.apply(text));
        }
    }

    static final Value<String> STRING = new Value<>(Function.identity(), false, "");
    static final Value<Integer> INTEGER = new Value<>(Integer::valueOf, false, "");
    static final Value<Long> LONG = new Value<>(Long::valueOf, false, "");
    static final Value<Path> PATH = new Value<>(Path::of, false, "");
    static final Value<LocalDate> DATE = new Value<>(LocalDate::parse, false, "");
    static final Value<Boolean> FLAG = new Value<>(text -> {
        if (!"true".equalsIgnoreCase(text) && !"false".equalsIgnoreCase(text)) {
            throw new IllegalArgumentException("expected true or false");
        }
        return Boolean.valueOf(text);
    }, true, "");

    static <T extends Enum<T>> Value<T> choices(T[] values) {
        var names = Arrays.stream(values).map(Enum::name).toList();
        return new Value<>(text -> {
            for (T value : values) {
                if (value.name().equals(text)) {
                    return value;
                }
            }
            throw new IllegalArgumentException("expected one of " + names);
        }, false, String.join(", ", Arrays.stream(values).map(Object::toString).toList()));
    }

    record Option(String name, String argument, boolean flag, String description, Mode mode,
                  Consumer<String> setter) {
    }

    record Position(int index, String argument, String description, Consumer<String> setter) {
    }

    final List<Option> options = new ArrayList<>();
    final List<Position> positions = new ArrayList<>();

    <T> void option(String name, String argument, Value<T> type, Consumer<T> setter) {
        option(name, argument, type, setter, "", Mode.OPTIONAL);
    }

    <T> void option(String name, String argument, Value<T> type, Consumer<T> setter, String description) {
        option(name, argument, type, setter, description, Mode.OPTIONAL);
    }

    <T> void option(String name, String argument, Value<T> type, Consumer<T> setter, String description, Mode mode) {
        options.add(new Option(name, argument, type.flag(), description.replace("${COMPLETION-CANDIDATES}", type.choices()),
                mode, type.setter(setter)));
    }

    <T> void position(int index, String argument, Value<T> type, Consumer<T> setter, String description) {
        positions.add(new Position(index, argument, description, type.setter(setter)));
    }
}
