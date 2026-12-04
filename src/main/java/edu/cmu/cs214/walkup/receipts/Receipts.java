package edu.cmu.cs214.walkup.receipts;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;

/**
 * Receipt files for the kiosk printers. After a booking the service writes a
 * receipt named after the request id. The printer next to the kiosk fetches
 * it with {@code GET /api/receipts/<file>}.
 *
 * <p>The directory comes from the {@code RECEIPT_DIR} environment variable and
 * defaults to {@code receipts} under the working directory. It is created at
 * startup.
 */
public final class Receipts {

    /** Environment variable naming the receipt directory. */
    public static final String DIR_VARIABLE = "RECEIPT_DIR";

    private final Path dir;

    /** Receipts kept in {@code dir}, which is created if it does not exist. */
    public Receipts(String dir) throws IOException {
        this.dir = Path.of(dir).toAbsolutePath().normalize();
        Files.createDirectories(this.dir);
    }

    /** Receipts kept in {@code RECEIPT_DIR}, or in {@code receipts} if unset. */
    public static Receipts fromEnvironment() throws IOException {
        String configured = System.getenv(DIR_VARIABLE);
        return new Receipts(configured == null || configured.isBlank() ? "receipts" : configured);
    }

    /** Writes the receipt for one request and returns its file name. */
    public String write(String requestId, String text) throws IOException {
        String fileName = requestId + ".txt";
        Files.writeString(resolve(fileName), text, StandardCharsets.UTF_8);
        return fileName;
    }

    /**
     * Reads the receipt file the printer asks for. {@code fileName} comes from
     * the request URL, so a name that would resolve anywhere but directly
     * inside the receipt directory (for example {@code ../pom.xml} or an
     * absolute path) is treated as a receipt that does not exist.
     */
    public byte[] read(String fileName) throws IOException {
        return Files.readAllBytes(resolve(fileName));
    }

    /**
     * The path of {@code fileName} in the receipt directory, refusing any name
     * that would land outside it.
     */
    private Path resolve(String fileName) throws NoSuchFileException {
        Path file = dir.resolve(fileName).normalize();
        if (!dir.equals(file.getParent())) {
            throw new NoSuchFileException(fileName);
        }
        return file;
    }
}
