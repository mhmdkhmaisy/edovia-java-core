package com.edovia.core.internal;

import java.lang.reflect.Method;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * The library's log, named {@code com.edovia.core}. Uses Java's {@code System.Logger} on Java 9 and
 * newer, so SLF4J and Log4j bridges for it keep working, and {@code java.util.logging} on Java 8.
 */
public final class Log {

    private static final String NAME = "com.edovia.core";
    private static final Backend BACKEND = backend();

    private Log() {
    }

    /**
     * Logs a warning.
     *
     * @param message the message
     */
    public static void warn(String message) {
        BACKEND.log(true, () -> message);
    }

    /**
     * Logs a debug message, built only when debug logging is on.
     *
     * @param message builds the message
     */
    public static void debug(Supplier<String> message) {
        BACKEND.log(false, message);
    }

    private interface Backend {
        void log(boolean warning, Supplier<String> message);
    }

    private static Backend backend() {
        try {
            return systemLogger();
        } catch (ReflectiveOperationException | RuntimeException java8) {
            return JavaUtilLogging::log;
        }
    }

    /** {@code System.getLogger(NAME)}, through reflection because Java 8 doesn't have it. */
    private static Backend systemLogger() throws ReflectiveOperationException {
        Class<?> levels = Class.forName("java.lang.System$Logger$Level");
        Object logger = System.class.getMethod("getLogger", String.class).invoke(null, NAME);
        Method log = Class.forName("java.lang.System$Logger").getMethod("log", levels, Supplier.class);
        Object warning = levels.getField("WARNING").get(null);
        Object debug = levels.getField("DEBUG").get(null);
        return (isWarning, message) -> {
            try {
                log.invoke(logger, isWarning ? warning : debug, message);
            } catch (ReflectiveOperationException ignored) {
                // Logging must never break a call.
            }
        };
    }

    /** Apart, so a Java without the {@code java.logging} module never loads it. */
    private static final class JavaUtilLogging {
        private static final Logger LOGGER = Logger.getLogger(NAME);

        static void log(boolean warning, Supplier<String> message) {
            Level level = warning ? Level.WARNING : Level.FINE;
            if (LOGGER.isLoggable(level)) {
                LOGGER.logp(level, NAME, null, message.get());
            }
        }
    }
}
