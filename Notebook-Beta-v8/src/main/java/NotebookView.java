import java.io.File;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.value.ObservableValue;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CustomMenuItem;
import javafx.scene.control.Label;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuBar;
import javafx.scene.control.MenuItem;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.SelectionMode;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCombination;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Font;
import javafx.scene.text.FontPosture;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import javafx.stage.FileChooser;

/**
 * VIEW
 *
 *  +--------------+---------------------------------------------------+
 *  | Books        | File Edit Arial 14 \u21B6 \u21B7     (align)         B I U S |
 *  |  (multi-     |---------------------------------------------------|
 *  |   select)    |   workspace: open books tile to fill it           |
 *  |              |   (1 = full, 2 = split, 3 = max)                  |
 *  +--------------+---------------------------------------------------+
 *  | status bar                                                       |
 *  +------------------------------------------------------------------+
 *
 * The View builds the screen and shows dialogs. It contains no
 * application logic: the Controller attaches that.
 */
public class NotebookView {

    public static final String[] FONT_FAMILIES = {
        "Arial", "Calibri", "Courier New", "Georgia",
        "Segoe UI", "Times New Roman", "Verdana"
    };
    public static final int[] FONT_SIZES = {8, 10, 12, 14, 16, 18, 20, 24, 28, 32, 36, 48, 72};
    private static final String DEFAULT_FAMILY = "Arial";
    private static final int DEFAULT_SIZE = 14;

    // ---- Books table (left) ----
    private final TableView<Book> table = new TableView<>();
    private final Button openSelectedButton = new Button("Open Selected");
    private final Button openAllButton = new Button("Open All");

    // ---- File menu ----
    private final MenuItem newItem = new MenuItem("New Book");
    private final MenuItem openItem = new MenuItem("Open Book or PDF...");
    private final MenuItem openAllItem = new MenuItem("Open All Books");
    private final MenuItem saveItem = new MenuItem("Save");
    private final MenuItem saveAsItem = new MenuItem("Save As...");
    private final MenuItem closeItem = new MenuItem("Close Book");
    private final MenuItem exitItem = new MenuItem("Exit");

    // ---- Edit menu ----
    private final MenuItem undoItem = new MenuItem("Undo");
    private final MenuItem redoItem = new MenuItem("Redo");
    private final MenuItem cutItem = new MenuItem("Cut");
    private final MenuItem copyItem = new MenuItem("Copy");
    private final MenuItem pasteItem = new MenuItem("Paste");
    private final MenuItem selectAllItem = new MenuItem("Select All");

    // ---- Style / Size menus ----
    // The menu buttons show only the current font and size ("Arial", "14");
    // opening one shows a "Style" / "Size" header above its choices.
    private final Menu styleMenu = new Menu(DEFAULT_FAMILY);
    private final Menu sizeMenu = new Menu(String.valueOf(DEFAULT_SIZE));
    private final List<RadioMenuItem> styleItems = new ArrayList<>();
    private final List<RadioMenuItem> sizeItems = new ArrayList<>();

    // ---- Toolbar buttons ----
    private final Button undoButton = new Button("\u21B6");   // arrow only, no label
    private final Button redoButton = new Button("\u21B7");
    private final Button boldButton = formatButton("B", FontWeight.BOLD, FontPosture.REGULAR,
            false, false, "Bold (Ctrl+B)");
    private final Button italicButton = formatButton("I", FontWeight.NORMAL, FontPosture.ITALIC,
            false, false, "Italic (Ctrl+I)");
    private final Button underlineButton = formatButton("U", FontWeight.NORMAL, FontPosture.REGULAR,
            false, true, "Underline (Ctrl+U)");
    private final Button strikeButton = formatButton("S", FontWeight.NORMAL, FontPosture.REGULAR,
            true, false, "Strike-through (Ctrl+Shift+X)");
    // One button that cycles the paragraph alignment: left, center, right.
    private final Button alignButton = new Button();

    // Controls that only make sense while a book is open.
    private final List<MenuItem> needsBookItems = new ArrayList<>();
    private final List<Button> needsBookButtons = new ArrayList<>();

    // ---- Desktop and status bar ----
    // The workspace: open books are tiled to fill it (see tileBooks()).
    private final Pane desktop = new Pane() {
        @Override
        protected void layoutChildren() {
            tileBooks();
        }
    };
    private final Label status = new Label("Ready");

    // Open windows in the order they were opened, and the draggable divider
    // between the left tile and the tile(s) on the right.
    private final List<WorkspaceWindow> tiles = new ArrayList<>();
    private final Region divider = new Region();
    private static final double DIVIDER_WIDTH = 6;
    private double splitRatio = 0.5;     // share of the width given to the left tile

    // The window layout, and the two forms of the Notebooks section.
    private final BorderPane root = new BorderPane();
    private final VBox notebooksPanel;
    private final VBox notebooksStrip;

    private final FileChooser.ExtensionFilter nbookFilter =
            new FileChooser.ExtensionFilter("Notebook files (*.nbook)", "*.nbook");
    private final FileChooser.ExtensionFilter txtFilter =
            new FileChooser.ExtensionFilter("Text files (*.txt)", "*.txt");
    private final FileChooser.ExtensionFilter pdfFilter =
            new FileChooser.ExtensionFilter("PDF files (*.pdf)", "*.pdf");

    private final Scene scene;

    public NotebookView(ObservableList<Book> books) {

        // ---- menus ----
        undoItem.setAccelerator(KeyCombination.keyCombination("Shortcut+Z"));
        redoItem.setAccelerator(KeyCombination.keyCombination("Shortcut+R"));
        newItem.setAccelerator(KeyCombination.keyCombination("Shortcut+N"));
        openItem.setAccelerator(KeyCombination.keyCombination("Shortcut+O"));
        saveItem.setAccelerator(KeyCombination.keyCombination("Shortcut+S"));
        saveAsItem.setAccelerator(KeyCombination.keyCombination("Shortcut+Shift+S"));
        closeItem.setAccelerator(KeyCombination.keyCombination("Shortcut+W"));

        Menu fileMenu = new Menu("File");
        fileMenu.getItems().addAll(newItem, openItem, openAllItem, new SeparatorMenuItem(),
                saveItem, saveAsItem, new SeparatorMenuItem(), closeItem, exitItem);

        Menu editMenu = new Menu("Edit");
        editMenu.getItems().addAll(undoItem, redoItem, new SeparatorMenuItem(),
                cutItem, copyItem, pasteItem, new SeparatorMenuItem(), selectAllItem);

        styleMenu.getItems().addAll(menuHeader("Style"), new SeparatorMenuItem());
        ToggleGroup styleGroup = new ToggleGroup();
        for (String family : FONT_FAMILIES) {
            RadioMenuItem item = new RadioMenuItem(family);
            item.setToggleGroup(styleGroup);
            styleItems.add(item);
            styleMenu.getItems().add(item);
        }
        sizeMenu.getItems().addAll(menuHeader("Size"), new SeparatorMenuItem());
        ToggleGroup sizeGroup = new ToggleGroup();
        for (int size : FONT_SIZES) {
            RadioMenuItem item = new RadioMenuItem(String.valueOf(size));
            item.setToggleGroup(sizeGroup);
            sizeItems.add(item);
            sizeMenu.getItems().add(item);
        }

        MenuBar menuBar = new MenuBar(fileMenu, editMenu, styleMenu, sizeMenu);

        needsBookItems.addAll(List.of(saveItem, saveAsItem, cutItem, copyItem,
                pasteItem, selectAllItem, styleMenu, sizeMenu));
        needsBookButtons.addAll(List.of(boldButton, italicButton, underlineButton,
                strikeButton, alignButton));

        // ---- toolbar ----
        alignButton.setTooltip(new Tooltip("Alignment: click to switch Left / Center / Right (Ctrl+E)"));
        alignButton.setFocusTraversable(false);
        undoButton.setTooltip(new Tooltip("Undo (Ctrl+Z)"));
        redoButton.setTooltip(new Tooltip("Redo (Ctrl+Y)"));
        undoButton.setFocusTraversable(false);
        redoButton.setFocusTraversable(false);

        // Left: menus with the undo / redo arrows beside them.
        // Middle: alignment.  Right: bold, italic, underline, strike-through.
        HBox leftBox = new HBox(6, menuBar, undoButton, redoButton);
        leftBox.setAlignment(Pos.CENTER_LEFT);
        HBox formatBox = new HBox(6, boldButton, italicButton, underlineButton, strikeButton);
        formatBox.setAlignment(Pos.CENTER_RIGHT);

        leftBox.setMaxWidth(Region.USE_PREF_SIZE);
        formatBox.setMaxWidth(Region.USE_PREF_SIZE);
        alignButton.setMaxWidth(Region.USE_PREF_SIZE);

        StackPane topBar = new StackPane(leftBox, alignButton, formatBox);
        StackPane.setAlignment(leftBox, Pos.CENTER_LEFT);
        StackPane.setAlignment(alignButton, Pos.CENTER);
        StackPane.setAlignment(formatBox, Pos.CENTER_RIGHT);
        topBar.setPadding(new Insets(0, 8, 0, 0));
        topBar.setStyle("-fx-border-color: transparent transparent #999999 transparent;");

        // ---- desktop ----
        desktop.setStyle("-fx-background-color: #e4e4e4;");
        Rectangle clip = new Rectangle();
        clip.widthProperty().bind(desktop.widthProperty());
        clip.heightProperty().bind(desktop.heightProperty());
        desktop.setClip(clip);

        // Drag the divider sideways to change how wide the tiles are.
        divider.setStyle("-fx-background-color: #9a9a9a;");
        divider.setCursor(Cursor.H_RESIZE);
        divider.setVisible(false);
        divider.setOnMouseDragged(e -> {
            double width = desktop.getWidth();
            if (width > DIVIDER_WIDTH) {
                double x = desktop.sceneToLocal(e.getSceneX(), e.getSceneY()).getX();
                splitRatio = Math.max(0.2, Math.min(0.8,
                        (x - DIVIDER_WIDTH / 2) / (width - DIVIDER_WIDTH)));
                desktop.requestLayout();
            }
        });
        desktop.getChildren().add(divider);

        BorderPane rightSide = new BorderPane();
        rightSide.setTop(topBar);
        rightSide.setCenter(desktop);

        // ---- books table ----
        createTable(books);

        // Header with a button that hides the section.
        Label notebooksTitle = new Label("Notebooks");
        notebooksTitle.setStyle("-fx-font-weight: bold;");
        Button collapseButton = new Button("\u25C0");
        collapseButton.setTooltip(new Tooltip("Hide Notebooks"));
        collapseButton.setFocusTraversable(false);
        Region headerSpacer = new Region();
        HBox.setHgrow(headerSpacer, Priority.ALWAYS);
        HBox notebooksHeader = new HBox(8, notebooksTitle, headerSpacer, collapseButton);
        notebooksHeader.setAlignment(Pos.CENTER_LEFT);

        notebooksPanel = new VBox(8, notebooksHeader, table,
                new HBox(8, openSelectedButton, openAllButton));
        notebooksPanel.setPadding(new Insets(10));
        notebooksPanel.setPrefWidth(240);
        VBox.setVgrow(table, Priority.ALWAYS);
        notebooksPanel.setStyle("-fx-border-color: transparent #999999 transparent transparent;");

        // The slim bar that remains when the section is hidden: click it to show Notebooks again.
        Label stripArrow = new Label("\u25B6");
        Label stripText = new Label("Notebooks");
        stripText.setStyle("-fx-font-weight: bold;");
        stripText.setRotate(-90);
        notebooksStrip = new VBox(14, stripArrow, new Group(stripText));
        notebooksStrip.setAlignment(Pos.TOP_CENTER);
        notebooksStrip.setPadding(new Insets(10, 5, 10, 5));
        notebooksStrip.setStyle("-fx-background-color: #f0f0f0;"
                + "-fx-border-color: transparent #999999 transparent transparent;");
        notebooksStrip.setCursor(Cursor.HAND);
        Tooltip.install(notebooksStrip, new Tooltip("Show Notebooks"));

        collapseButton.setOnAction(e -> setNotebooksCollapsed(true));
        notebooksStrip.setOnMouseClicked(e -> setNotebooksCollapsed(false));

        // ---- status bar ----
        HBox statusBar = new HBox(status);
        statusBar.setPadding(new Insets(5, 10, 5, 10));
        statusBar.setStyle("-fx-border-color: #999999 transparent transparent transparent;");

        root.setLeft(notebooksPanel);
        root.setCenter(rightSide);
        root.setBottom(statusBar);

        scene = new Scene(root, 1100, 680);
        var css = NotebookView.class.getResource("/notebook.css");
        if (css != null) {
            scene.getStylesheets().add(css.toExternalForm());
        }

        showActiveBook(null);
        setHasWindow(false);
    }

    private void createTable(ObservableList<Book> books) {
        table.setItems(books);
        table.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        table.setPlaceholder(new Label("No books yet.\nSave a book to add it."));

        // Narrow numbering column (the thin column in the wireframe).
        TableColumn<Book, Void> numberColumn = new TableColumn<>("#");
        numberColumn.setSortable(false);
        numberColumn.setMinWidth(34);
        numberColumn.setMaxWidth(34);
        numberColumn.setCellFactory(column -> new TableCell<>() {
            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty ? null : String.valueOf(getIndex() + 1));
            }
        });

        TableColumn<Book, String> nameColumn = new TableColumn<>("Books");
        nameColumn.setCellValueFactory(row -> new SimpleStringProperty(row.getValue().name()));

        table.getColumns().add(numberColumn);
        table.getColumns().add(nameColumn);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
    }

    private static Button formatButton(String label, FontWeight weight, FontPosture posture,
                                       boolean strike, boolean underline, String tip) {
        Text text = new Text(label);
        text.setFont(Font.font("Arial", weight, posture, 14));
        text.setStrikethrough(strike);
        text.setUnderline(underline);

        Button button = new Button();
        button.setGraphic(text);
        button.setTooltip(new Tooltip(tip));
        button.setFocusTraversable(false);
        return button;
    }

    // ------------------------------------------------------------------
    // Things the Controller asks the View to do
    // ------------------------------------------------------------------

    /** Adds a book or PDF to the workspace; the workspace re-tiles itself. */
    public void addWindow(WorkspaceWindow window) {
        tiles.add(window);
        desktop.getChildren().add(window);
    }

    /** Shows or hides the Notebooks section; hiding it gives the workspace the extra width. */
    public void setNotebooksCollapsed(boolean collapsed) {
        root.setLeft(collapsed ? notebooksStrip : notebooksPanel);
    }

    /**
     * Fills the workspace with the open windows, in the order they were opened:
     *   1 window  : the whole workspace
     *   2 windows : side by side
     *   3 windows : first on the left, the other two stacked on the right
     * With 2 or more, drag the divider to change the width of the left and right sides.
     */
    private void tileBooks() {
        double w = desktop.getWidth();
        double h = desktop.getHeight();
        double gap = 4;
        int count = tiles.size();

        divider.setVisible(count >= 2);

        if (count == 1) {
            tiles.get(0).resizeRelocate(0, 0, w, h);
            return;
        }
        if (count < 2) {
            return;
        }

        double usable = w - DIVIDER_WIDTH;
        double left = usable * splitRatio;
        double right = usable - left;
        double rightX = left + DIVIDER_WIDTH;

        divider.resizeRelocate(left, 0, DIVIDER_WIDTH, h);
        tiles.get(0).resizeRelocate(0, 0, left, h);

        if (count == 2) {
            tiles.get(1).resizeRelocate(rightX, 0, right, h);
        } else {
            double tile = (h - gap) / 2;
            tiles.get(1).resizeRelocate(rightX, 0, right, tile);
            tiles.get(2).resizeRelocate(rightX, tile + gap, right, tile);
            // More than 3 never happens (the Controller closes the oldest first).
            for (int i = 3; i < count; i++) {
                tiles.get(i).resizeRelocate(rightX, 0, right, h);
            }
        }
    }

    public void removeWindow(WorkspaceWindow window) {
        tiles.remove(window);
        desktop.getChildren().remove(window);
    }

    /** Close Book works on any open window (a book or a PDF). */
    public void setHasWindow(boolean hasWindow) {
        closeItem.setDisable(!hasWindow);
    }

    /**
     * Updates the menus and buttons for the active book
     * (or for "no book" when window is null).
     */
    public void showActiveBook(BookWindow window) {
        boolean none = window == null;
        for (MenuItem item : needsBookItems) {
            item.setDisable(none);
        }
        for (Button button : needsBookButtons) {
            button.setDisable(none);
        }

        undoButton.disableProperty().unbind();
        redoButton.disableProperty().unbind();
        undoItem.disableProperty().unbind();
        redoItem.disableProperty().unbind();

        if (none) {
            undoButton.setDisable(true);
            redoButton.setDisable(true);
            undoItem.setDisable(true);
            redoItem.setDisable(true);
            styleMenu.setText(DEFAULT_FAMILY);
            showSize(DEFAULT_SIZE);
            showAlignment("left");
            return;
        }

        // Undo / Redo are only enabled when there is something to undo / redo.
        undoButton.disableProperty().bind(not(window.undoAvailable()));
        undoItem.disableProperty().bind(not(window.undoAvailable()));
        redoButton.disableProperty().bind(not(window.redoAvailable()));
        redoItem.disableProperty().bind(not(window.redoAvailable()));

        styleMenu.setText(window.getFamily());
        for (RadioMenuItem item : styleItems) {
            item.setSelected(item.getText().equals(window.getFamily()));
        }
        showSize(window.getCaretSize());
        showAlignment(window.getCaretAlignment());
    }

    /** Shows the font size of the text at the cursor in the Size menu. */
    public void showSize(int size) {
        sizeMenu.setText(String.valueOf(size));
        for (RadioMenuItem item : sizeItems) {
            item.setSelected(item.getText().equals(String.valueOf(size)));
        }
    }

    /** Shows the alignment of the paragraph at the cursor on the alignment button. */
    public void showAlignment(String mode) {
        double[] widths = {16, 10, 16, 10};
        VBox lines = new VBox(2);
        lines.setAlignment(switch (mode) {
            case "center" -> Pos.TOP_CENTER;
            case "right" -> Pos.TOP_RIGHT;
            default -> Pos.TOP_LEFT;
        });
        for (double width : widths) {
            Rectangle bar = new Rectangle(width, 2);
            bar.setFill(Color.web("#333333"));
            lines.getChildren().add(bar);
        }
        Node icon = lines;
        alignButton.setGraphic(icon);
    }

    private static MenuItem menuHeader(String text) {
        Label label = new Label(text);
        label.setStyle("-fx-font-weight: bold; -fx-text-fill: #555555;");
        return new CustomMenuItem(label, false);   // false: clicking it does not close the menu
    }

    private static BooleanBinding not(ObservableValue<Boolean> value) {
        return Bindings.createBooleanBinding(() -> !Boolean.TRUE.equals(value.getValue()), value);
    }

    public void setStatus(String message) {
        status.setText(message);
    }

    /** Asks Save / Don't Save / Cancel. */
    public ButtonType askSaveChanges(String name) {
        ButtonType save = new ButtonType("Save", ButtonBar.ButtonData.YES);
        ButtonType discard = new ButtonType("Don't Save", ButtonBar.ButtonData.NO);
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION,
                "Do you want to save changes to " + name + "?",
                save, discard, ButtonType.CANCEL);
        alert.setTitle("Unsaved Changes");
        alert.setHeaderText(null);
        return alert.showAndWait().orElse(ButtonType.CANCEL);
    }

    /** @return the chosen files, or an empty list if cancelled */
    public List<Path> chooseFilesToOpen(Path folder) {
        FileChooser chooser = createChooser("Open Books or PDFs", folder, true);
        List<File> chosen = chooser.showOpenMultipleDialog(scene.getWindow());
        List<Path> paths = new ArrayList<>();
        if (chosen != null) {
            for (File file : chosen) {
                paths.add(file.toPath());
            }
        }
        return paths;
    }

    /** @return where to save, or null if cancelled (".nbook" is added when no extension is typed) */
    public Path chooseFileToSave(Path folder, String initialName) {
        FileChooser chooser = createChooser("Save Book", folder, false);
        chooser.setInitialFileName(initialName + ".nbook");

        File chosen = chooser.showSaveDialog(scene.getWindow());
        if (chosen == null) {
            return null;
        }
        Path file = chosen.toPath();
        String name = file.getFileName().toString().toLowerCase();
        if (!name.endsWith(".nbook") && !name.endsWith(".txt")) {
            String extension = chooser.getSelectedExtensionFilter() == txtFilter ? ".txt" : ".nbook";
            file = file.resolveSibling(file.getFileName() + extension);
        }
        return file;
    }

    private FileChooser createChooser(String title, Path folder, boolean forOpening) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(title);
        if (forOpening) {
            chooser.getExtensionFilters().addAll(
                    new FileChooser.ExtensionFilter("Books and PDFs", "*.nbook", "*.txt", "*.pdf"),
                    nbookFilter, txtFilter, pdfFilter);
        } else {
            chooser.getExtensionFilters().addAll(nbookFilter, txtFilter);
        }
        if (folder != null && folder.toFile().isDirectory()) {
            chooser.setInitialDirectory(folder.toFile());
        }
        return chooser;
    }

    // ------------------------------------------------------------------
    // Getters used by the Controller
    // ------------------------------------------------------------------

    public Scene getScene() { return scene; }
    public TableView<Book> getTable() { return table; }
    public Button getOpenSelectedButton() { return openSelectedButton; }
    public Button getOpenAllButton() { return openAllButton; }

    public MenuItem getNewItem() { return newItem; }
    public MenuItem getOpenItem() { return openItem; }
    public MenuItem getOpenAllItem() { return openAllItem; }
    public MenuItem getSaveItem() { return saveItem; }
    public MenuItem getSaveAsItem() { return saveAsItem; }
    public MenuItem getCloseItem() { return closeItem; }
    public MenuItem getExitItem() { return exitItem; }

    public MenuItem getUndoItem() { return undoItem; }
    public MenuItem getRedoItem() { return redoItem; }
    public MenuItem getCutItem() { return cutItem; }
    public MenuItem getCopyItem() { return copyItem; }
    public MenuItem getPasteItem() { return pasteItem; }
    public MenuItem getSelectAllItem() { return selectAllItem; }

    public List<RadioMenuItem> getStyleItems() { return styleItems; }
    public List<RadioMenuItem> getSizeItems() { return sizeItems; }

    public Button getUndoButton() { return undoButton; }
    public Button getRedoButton() { return redoButton; }
    public Button getBoldButton() { return boldButton; }
    public Button getUnderlineButton() { return underlineButton; }
    public Button getAlignButton() { return alignButton; }
    public Button getItalicButton() { return italicButton; }
    public Button getStrikeButton() { return strikeButton; }
}
