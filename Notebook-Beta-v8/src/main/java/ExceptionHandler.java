import java.nio.charset.CharacterCodingException;
import java.nio.file.AccessDeniedException;
import java.nio.file.FileSystemException;
import java.nio.file.InvalidPathException;
import java.nio.file.NoSuchFileException;
import java.util.logging.Level;
import java.util.logging.Logger;

import javafx.application.Platform;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;
import javafx.scene.control.Alert;

/**
 * EXCEPTION HANDLING
 *
 * Every exception in Notebook ends up here:
 *
 *   - report(...)  shows a friendly error message and logs the details.
 *   - log(...)     for problems that are not worth interrupting the user.
 *   - install()    catches anything nobody else caught (on any thread), so
 *                  Notebook shows a message instead of failing silently.
 */
public final class ExceptionHandler {

    private static final Logger LOGGER = Logger.getLogger("Notebook");

    /** Stops a flood of dialogs if the same error keeps repeating. */
    private static boolean dialogOpen = false;

    private ExceptionHandler() { }

    /** Makes this class the last line of defence for every uncaught exception. */
    public static void install() {
        Thread.setDefaultUncaughtExceptionHandler((thread, error) ->
                report("Unexpected Error", "Something went wrong, but Notebook is still running.", error));
    }

    /** Logs the problem and tells the user about it. */
    public static void report(String title, String message, Throwable error) {
        log(message, error);

        // Always show the dialog later, so this is safe to call from any thread
        // and from inside event handlers or layout.
        Platform.runLater(() -> {
            if (dialogOpen) {
                return;
            }
            dialogOpen = true;
            try {
                String detail = describe(error);
                Alert alert = new Alert(Alert.AlertType.ERROR);
                alert.setTitle(title);
                alert.setHeaderText(null);
                alert.setContentText(detail.isEmpty() ? message : message + "\n\n" + detail);
                alert.showAndWait();
            } catch (RuntimeException dialogError) {
                log("Could not show the error dialog.", dialogError);
            } finally {
                dialogOpen = false;
            }
        });
    }

    /** Records a problem without showing anything. */
    public static void log(String message, Throwable error) {
        LOGGER.log(Level.WARNING, message, error);
    }

    public static void log(Throwable error) {
        log("Notebook problem", error);
    }

    /** Turns an exception into a sentence a person can understand. */
    public static String describe(Throwable error) {
        if (error == null) {
            return "";
        }
        if (error instanceof NoSuchFileException) {
            return "The file could not be found: " + shortName(error.getMessage());
        }
        if (error instanceof AccessDeniedException) {
            return "Notebook is not allowed to use this file: " + shortName(error.getMessage());
        }
        if (error instanceof InvalidPasswordException) {
            return "This PDF is password-protected, so Notebook cannot open it.";
        }
        if (error instanceof CharacterCodingException) {
            return "The file is not valid UTF-8 text, so it cannot be read as a book.";
        }
        if (error instanceof FileSystemException fileError && fileError.getReason() != null) {
            return fileError.getReason();
        }
        if (error instanceof InvalidPathException) {
            return "The file name is not valid.";
        }
        if (error instanceof OutOfMemoryError) {
            return "Notebook ran out of memory.";
        }
        String text = error.getMessage();
        if (text == null || text.isBlank()) {
            return error.getClass().getSimpleName();
        }
        return text;
    }

    private static String shortName(String path) {
        if (path == null) {
            return "";
        }
        int slash = Math.max(path.lastIndexOf('/'), path.lastIndexOf('\\'));
        return slash >= 0 ? path.substring(slash + 1) : path;
    }
}
