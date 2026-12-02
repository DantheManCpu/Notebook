import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Stream;

import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCombination;
import javafx.stage.Window;
import javafx.stage.WindowEvent;

/**
 * CONTROLLER
 *
 * Responds to user actions and coordinates the Model (Book files), the open
 * windows (editable books and read-only PDFs), and the View.
 */
public class NotebookController {

    /** The workspace holds at most this many windows; opening another closes the oldest. */
    private static final int MAX_BOOKS = 3;

    // Where the books live, and the list of files that were open last time.
    private final Path folder = Path.of(System.getProperty("user.home"), "Notebook");
    private final Path sessionFile = folder.resolve(".session");

    private final ObservableList<Book> books = FXCollections.observableArrayList();
    private final List<WorkspaceWindow> windows = new ArrayList<>();

    private NotebookView view;
    private WorkspaceWindow active;     // the window that menus and buttons act on
    private int untitledCount = 1;

    /** The list shown in the Books table. */
    public ObservableList<Book> getBooks() {
        return books;
    }

    /** Connects the Controller to the View and registers every event handler. */
    public void setView(NotebookView view) {
        this.view = view;

        // File menu
        view.getNewItem().setOnAction(e -> newBook());
        view.getOpenItem().setOnAction(e -> openFromDialog());
        view.getOpenAllItem().setOnAction(e -> openAll());
        view.getSaveItem().setOnAction(e -> withBook(this::save));
        view.getSaveAsItem().setOnAction(e -> withBook(this::saveAs));
        view.getCloseItem().setOnAction(e -> {
            if (active != null) {
                closeWindow(active);
            }
        });
        view.getExitItem().setOnAction(e -> {
            Window window = view.getScene().getWindow();
            window.fireEvent(new WindowEvent(window, WindowEvent.WINDOW_CLOSE_REQUEST));
        });

        // Edit menu (these only apply to books, never to PDFs)
        view.getUndoItem().setOnAction(e -> withBook(BookWindow::undo));
        view.getRedoItem().setOnAction(e -> withBook(BookWindow::redo));
        view.getCutItem().setOnAction(e -> withBook(BookWindow::cut));
        view.getCopyItem().setOnAction(e -> withBook(BookWindow::copy));
        view.getPasteItem().setOnAction(e -> withBook(BookWindow::paste));
        view.getSelectAllItem().setOnAction(e -> withBook(BookWindow::selectAll));

        // Style and Size menus
        for (RadioMenuItem item : view.getStyleItems()) {
            item.setOnAction(e -> {
                withBook(w -> w.setFont(item.getText(), w.getSize()));
                view.showActiveBook(activeBook());
            });
        }
        for (RadioMenuItem item : view.getSizeItems()) {
            item.setOnAction(e -> {
                int newSize = Integer.parseInt(item.getText());
                withBook(w -> {
                    // Selected text gets its own size; with nothing selected the
                    // size becomes the default for the whole book.
                    if (!w.setSelectionSize(newSize)) {
                        w.setFont(w.getFamily(), newSize);
                    }
                    w.focusEditor();
                });
                view.showActiveBook(activeBook());
            });
        }

        // Toolbar: Undo / Redo, alignment, and  B  I  U  S
        view.getUndoButton().setOnAction(e -> withBook(w -> { w.undo(); w.focusEditor(); }));
        view.getRedoButton().setOnAction(e -> withBook(w -> { w.redo(); w.focusEditor(); }));
        view.getBoldButton().setOnAction(e -> format("bold"));
        view.getItalicButton().setOnAction(e -> format("italic"));
        view.getUnderlineButton().setOnAction(e -> format("underline"));
        view.getStrikeButton().setOnAction(e -> format("strike"));
        view.getAlignButton().setOnAction(e -> alignText());

        view.getScene().getAccelerators().put(
                KeyCombination.keyCombination("Shortcut+B"), () -> format("bold"));
        view.getScene().getAccelerators().put(
                KeyCombination.keyCombination("Shortcut+I"), () -> format("italic"));
        view.getScene().getAccelerators().put(
                KeyCombination.keyCombination("Shortcut+U"), () -> format("underline"));
        view.getScene().getAccelerators().put(
                KeyCombination.keyCombination("Shortcut+Shift+X"), () -> format("strike"));
        view.getScene().getAccelerators().put(
                KeyCombination.keyCombination("Shortcut+E"), this::alignText);

        // Books table: open everything selected
        view.getOpenSelectedButton().setOnAction(e -> openSelected());
        view.getOpenAllButton().setOnAction(e -> openAll());
        view.getTable().setOnMouseClicked(e -> {
            if (e.getClickCount() == 2) {
                openSelected();
            }
        });
        view.getTable().setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER) {
                openSelected();
            }
        });
    }

    /** Called once the window is showing: lists the books and reopens last session's. */
    public void start() {
        refreshBooks();
        restoreSession();
        if (windows.isEmpty()) {
            newBook();
        }
        refreshStatus();
    }

    // ------------------------------------------------------------------
    // Active window
    // ------------------------------------------------------------------

    /** The active window if it is an editable book, otherwise null. */
    private BookWindow activeBook() {
        return active instanceof BookWindow book ? book : null;
    }

    /** Runs an editing action on the active book (does nothing if a PDF is active). */
    private void withBook(Consumer<BookWindow> action) {
        BookWindow book = activeBook();
        if (book != null) {
            action.accept(book);
        }
    }

    private void activate(WorkspaceWindow window) {
        if (!windows.contains(window)) {
            return;
        }
        for (WorkspaceWindow other : windows) {
            other.setActive(other == window);
        }
        if (active != window) {
            active = window;
            refreshView();
        }
    }

    /** Updates menus, buttons and the status bar for the active window. */
    private void refreshView() {
        view.showActiveBook(activeBook());
        view.setHasWindow(active != null);
        refreshStatus();
    }

    private void windowChanged(WorkspaceWindow changed) {
        if (changed == active) {
            refreshStatus();
            if (changed instanceof BookWindow book) {
                view.showSize(book.getCaretSize());
                view.showAlignment(book.getCaretAlignment());
            }
        }
    }

    private void format(String styleClass) {
        BookWindow book = activeBook();
        if (book == null) {
            return;
        }
        if (!book.toggleStyle(styleClass)) {
            view.setStatus("Select some text first.");
        }
        book.focusEditor();
    }

    /** Cycles the paragraph alignment: left, center, right. */
    private void alignText() {
        BookWindow book = activeBook();
        if (book != null) {
            book.cycleAlignment();
            view.showAlignment(book.getCaretAlignment());
            book.focusEditor();
        }
    }

    private void refreshStatus() {
        view.setStatus(active == null ? "No book open" : active.statusText());
    }

    // ------------------------------------------------------------------
    // Opening books and PDFs
    // ------------------------------------------------------------------

    /**
     * Adds a window to the workspace. If it is already full, the oldest open
     * window is closed first (asking to save it if needed).
     *
     * @return false if the user cancelled closing the oldest window
     */
    private boolean addWindow(WorkspaceWindow window) {
        while (windows.size() >= MAX_BOOKS) {
            if (!closeWindow(windows.get(0))) {
                return false;
            }
        }

        window.setHandlers(this::activate, this::closeWindow, this::windowChanged);
        view.addWindow(window);
        windows.add(window);
        activate(window);
        window.focusContent();
        return true;
    }

    private void newBook() {
        addWindow(new BookWindow(null, "Untitled " + untitledCount++));
    }

    /** Opens a book (.nbook / .txt) or a read-only PDF, or brings it forward if already open. */
    private void openFile(Path file) {
        for (WorkspaceWindow window : windows) {
            if (file.equals(window.getPath())) {
                activate(window);
                window.focusContent();
                return;
            }
        }

        WorkspaceWindow window;
        try {
            if (Book.isPdf(file)) {
                PdfWindow pdf = new PdfWindow(file);
                pdf.load();
                window = pdf;
            } else {
                BookWindow book = new BookWindow(file, "");
                book.readFrom(file);
                window = book;
            }
        } catch (IOException exception) {
            ExceptionHandler.report("Open Failed",
                    "Could not open " + file.getFileName() + ".", exception);
            return;
        }

        if (!addWindow(window)) {
            window.dispose();
        }
    }

    /** Opens every selected book at once, each in its own window. */
    private void openSelected() {
        for (Book book : new ArrayList<>(view.getTable().getSelectionModel().getSelectedItems())) {
            openFile(book.path());
        }
    }

    private void openAll() {
        for (Book book : new ArrayList<>(books)) {
            openFile(book.path());
        }
    }

    private void openFromDialog() {
        for (Path file : view.chooseFilesToOpen(folder)) {
            openFile(file);
        }
    }

    // ------------------------------------------------------------------
    // Saving and closing
    // ------------------------------------------------------------------

    private boolean save(BookWindow book) {
        if (book.getPath() == null) {
            return saveAs(book);
        }
        return write(book, book.getPath());
    }

    private boolean saveAs(BookWindow book) {
        ensureFolder();
        Path file = view.chooseFileToSave(folder, book.getName());
        return file != null && write(book, file);
    }

    private boolean write(BookWindow book, Path file) {
        try {
            ensureFolder();
            book.writeTo(file);
            refreshBooks();
            view.setStatus("Saved " + file.getFileName()
                    + (file.toString().toLowerCase().endsWith(".txt")
                        ? "  (plain text: formatting not kept)" : ""));
            return true;
        } catch (IOException exception) {
            ExceptionHandler.report("Save Failed",
                    "Could not save " + file.getFileName() + ".", exception);
            return false;
        }
    }

    /** @return false if the user cancelled. */
    private boolean closeWindow(WorkspaceWindow window) {
        if (window.isDirty() && window instanceof BookWindow book) {
            activate(window);
            ButtonType answer = view.askSaveChanges(window.getName());
            if (answer.getButtonData() == ButtonBar.ButtonData.YES) {
                if (!save(book)) {
                    return false;
                }
            } else if (answer.getButtonData() != ButtonBar.ButtonData.NO) {
                return false;
            }
        }

        view.removeWindow(window);
        windows.remove(window);
        window.dispose();

        if (active == window) {
            active = null;
            refreshView();
            if (!windows.isEmpty()) {
                activate(windows.get(windows.size() - 1));
            }
        }
        return true;
    }

    /**
     * Closes every window (asking about unsaved books) and remembers which
     * files were open. Called when the main window is closed.
     *
     * @return false if the user cancelled
     */
    public boolean closeAll() {
        List<String> openFiles = new ArrayList<>();
        for (WorkspaceWindow window : windows) {
            if (window.getPath() != null) {
                openFiles.add(window.getPath().toString());
            }
        }
        for (WorkspaceWindow window : new ArrayList<>(windows)) {
            if (!closeWindow(window)) {
                return false;
            }
        }
        try {
            ensureFolder();
            Files.write(sessionFile, openFiles);
        } catch (IOException exception) {
            // Not being able to remember the open files is not worth interrupting the user.
            ExceptionHandler.log("Could not save the list of open books.", exception);
        }
        return true;
    }

    /** Re-opens the files that were open when Notebook was last closed. */
    private void restoreSession() {
        try {
            if (!Files.exists(sessionFile)) {
                return;
            }
            for (String line : Files.readAllLines(sessionFile)) {
                if (line.isBlank()) {
                    continue;
                }
                Path file = Path.of(line);
                if (Files.isRegularFile(file)) {
                    openFile(file);
                }
            }
        } catch (IOException | InvalidPathException exception) {
            // Start with an empty workspace instead.
            ExceptionHandler.log("Could not restore the open books.", exception);
        }
    }

    // ------------------------------------------------------------------
    // Notebook folder
    // ------------------------------------------------------------------

    private void ensureFolder() {
        try {
            Files.createDirectories(folder);
        } catch (IOException exception) {
            // Later file operations will report the problem to the user.
            ExceptionHandler.log("Could not create the Notebook folder.", exception);
        }
    }

    private void refreshBooks() {
        ensureFolder();
        try (Stream<Path> files = Files.list(folder)) {
            books.setAll(files
                    .filter(Book::isBookFile)
                    .sorted()
                    .map(Book::fromPath)
                    .toList());
        } catch (IOException exception) {
            view.setStatus("Could not read the Notebook folder.");
            ExceptionHandler.log("Could not list the Notebook folder.", exception);
        }
    }
}
