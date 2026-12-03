package com.hms.security;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 401 means "you are not logged in", and the frontend answers it by ending the session. A record
 * of another facility, a wrong kind of user id or a bad form value is not a login problem: it is
 * 404 (never confirm another tenant's record exists) or 400. Throwing UnauthorizedException for
 * them logged staff out in the middle of their work.
 */
class NoLogoutOnForbiddenTest {

    private static final Pattern MISUSE = Pattern.compile(
            "new UnauthorizedException\\(\"[^\"]*(another hospital|belong to this hospital|Target user is not"
                    + "|Access denied|Unauthorized access|is invalid for this hospital)");

    @Test
    void tenantAndInputRefusalsAreNotLoginFailures() throws IOException {
        List<String> offenders;
        try (Stream<Path> files = Files.walk(Path.of("src/main/java/com/hms"))) {
            offenders = files.filter(p -> p.toString().endsWith(".java"))
                    .filter(p -> {
                        try {
                            return MISUSE.matcher(Files.readString(p)).find();
                        } catch (IOException e) {
                            throw new UncheckedIOException(e);
                        }
                    })
                    .map(p -> p.getFileName().toString())
                    .toList();
        }
        assertThat(offenders)
                .as("use ResourceNotFoundException (another facility's record) or IllegalArgumentException (bad input)")
                .isEmpty();
    }
}
