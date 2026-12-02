import java.nio.file.Path;

/**
 * MODEL
 *
 * One book in the Notebook: a file in the Notebook folder.
 * The Books table displays these.
 *
 * @param name the display name (file name without its extension)
 * @param path where the file is stored
 */
public record Book(String name, Path path) {

    /** True for the file types Notebook can open (.nbook, .txt and .pdf). */
    public static boolean isBookFile(Path path) {
        String name = path.getFileName().toString().toLowerCase();
        return name.endsWith(".nbook") || name.endsWith(".txt") || name.endsWith(".pdf");
    }

    public static boolean isPdf(Path path) {
        return path.getFileName().toString().toLowerCase().endsWith(".pdf");
    }

    public static Book fromPath(Path path) {
        String name = path.getFileName().toString();
        int dot = name.lastIndexOf('.');
        String shown = dot > 0 ? name.substring(0, dot) : name;
        return new Book(isPdf(path) ? shown + " (PDF)" : shown, path);
    }
}
