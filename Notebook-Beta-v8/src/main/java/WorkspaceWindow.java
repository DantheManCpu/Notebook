import java.nio.file.Path;
import java.util.function.Consumer;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;

/**
 * Anything that can be opened in the workspace as a tile: an editable book
 * (BookWindow) or a read-only PDF (PdfWindow).
 *
 * This class supplies the title bar, the close button and the "active"
 * highlight. The subclass supplies the content.
 */
public abstract class WorkspaceWindow extends BorderPane {

    protected final Label titleLabel = new Label();
    private final HBox titleBar;

    // Callbacks set by the Controller.
    private Consumer<WorkspaceWindow> onFocus = w -> { };
    private Consumer<WorkspaceWindow> onClose = w -> { };
    private Consumer<WorkspaceWindow> onChanged = w -> { };

    protected WorkspaceWindow() {
        titleLabel.setStyle("-fx-text-fill: white; -fx-font-weight: bold;");

        Button closeButton = new Button("\u2715");
        closeButton.setFocusTraversable(false);
        closeButton.setStyle("-fx-background-color: transparent; -fx-text-fill: white;");
        closeButton.setOnAction(e -> onClose.accept(this));

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        titleBar = new HBox(6, titleLabel, spacer, closeButton);
        titleBar.setAlignment(Pos.CENTER_LEFT);
        titleBar.setPadding(new Insets(2, 4, 2, 10));

        setTop(titleBar);
        setStyle("-fx-background-color: white; -fx-border-color: #666666;");
        setActive(false);

        // Any click inside the tile makes it the active one.
        addEventFilter(MouseEvent.MOUSE_PRESSED, e -> onFocus.accept(this));
    }

    public void setHandlers(Consumer<WorkspaceWindow> onFocus,
                            Consumer<WorkspaceWindow> onClose,
                            Consumer<WorkspaceWindow> onChanged) {
        this.onFocus = onFocus;
        this.onClose = onClose;
        this.onChanged = onChanged;
    }

    protected void fireFocus()   { onFocus.accept(this); }
    protected void fireChanged() { onChanged.accept(this); }

    protected void setTitleText(String text) {
        titleLabel.setText(text);
    }

    public void setActive(boolean active) {
        titleBar.setStyle("-fx-background-color: " + (active ? "#2f6fb0" : "#8a8a8a") + ";");
    }

    /** Where the file lives (null for a new book that has not been saved). */
    public abstract Path getPath();

    /** The name shown to the user. */
    public abstract String getName();

    /** The line shown in the status bar. */
    public abstract String statusText();

    /** Puts the keyboard focus inside this tile. */
    public abstract void focusContent();

    /** True if there are unsaved changes. Read-only windows never have any. */
    public boolean isDirty() {
        return false;
    }

    /** Releases anything held by this window; called when it is closed. */
    public void dispose() { }
}
