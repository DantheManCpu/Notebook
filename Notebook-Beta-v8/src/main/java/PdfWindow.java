import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;

/**
 * A READ-ONLY PDF viewer that lives in the workspace like a book.
 *
 * One page is shown at a time (so large PDFs stay light on memory):
 *   - the arrows (or the Left / Right keys) change page;
 *   - the - and + buttons zoom;
 *   - scroll to see the rest of a page.
 * The PDF file itself is never changed.
 */
public class PdfWindow extends WorkspaceWindow {

    private static final float BASE_DPI = 144f;
    private static final double MIN_ZOOM = 0.5;
    private static final double MAX_ZOOM = 2.0;

    private final Path path;

    // All PDFBox work happens on this one background thread.
    private final ExecutorService worker = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "pdf-renderer");
        thread.setDaemon(true);
        return thread;
    });

    private PDDocument document;
    private PDFRenderer renderer;
    private int pageCount = 0;
    private int currentPage = 0;
    private double zoom = 1.0;
    private int renderId = 0;          // lets us ignore out-of-date renders

    private final ImageView pageView = new ImageView();
    private final ScrollPane scroll = new ScrollPane();
    private final Label pageLabel = new Label("-");
    private final Label zoomLabel = new Label("100%");
    private final Button previousButton = new Button("\u25C0");
    private final Button nextButton = new Button("\u25B6");
    private final Button zoomOutButton = new Button("\u2212");
    private final Button zoomInButton = new Button("+");

    public PdfWindow(Path path) {
        this.path = path;
        setTitleText(getName() + "  (PDF, read-only)");

        // ---- navigation bar ----
        for (Button button : new Button[] {previousButton, nextButton, zoomOutButton, zoomInButton}) {
            button.setFocusTraversable(false);
        }
        previousButton.setOnAction(e -> showPage(currentPage - 1));
        nextButton.setOnAction(e -> showPage(currentPage + 1));
        zoomOutButton.setOnAction(e -> setZoom(zoom - 0.25));
        zoomInButton.setOnAction(e -> setZoom(zoom + 0.25));

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox navBar = new HBox(8, previousButton, pageLabel, nextButton, spacer,
                zoomOutButton, zoomLabel, zoomInButton);
        navBar.setAlignment(Pos.CENTER_LEFT);
        navBar.setPadding(new Insets(4, 8, 4, 8));
        navBar.setStyle("-fx-background-color: #f4f4f4;"
                + "-fx-border-color: transparent transparent #cccccc transparent;");

        // ---- page area ----
        pageView.setPreserveRatio(true);
        pageView.setSmooth(true);
        StackPane holder = new StackPane(pageView);
        holder.setAlignment(Pos.TOP_CENTER);
        holder.setPadding(new Insets(8));
        holder.setStyle("-fx-background-color: #707070;");

        scroll.setContent(holder);
        scroll.setFitToWidth(true);
        scroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.ALWAYS);   // keeps the width stable
        scroll.setStyle("-fx-background: #707070; -fx-background-color: #707070;");
        scroll.viewportBoundsProperty().addListener((obs, oldBounds, newBounds) -> updateFit());

        BorderPane content = new BorderPane();
        content.setTop(navBar);
        content.setCenter(scroll);
        setCenter(content);

        // ---- keyboard: Left / Right change page ----
        addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.LEFT) {
                showPage(currentPage - 1);
                e.consume();
            } else if (e.getCode() == KeyCode.RIGHT) {
                showPage(currentPage + 1);
                e.consume();
            }
        });
        addEventFilter(MouseEvent.MOUSE_PRESSED, e -> scroll.requestFocus());
        scroll.focusedProperty().addListener((obs, was, now) -> {
            if (now) {
                fireFocus();
            }
        });
    }

    /** Opens the PDF and shows its first page. */
    public void load() throws IOException {
        document = Loader.loadPDF(path.toFile());
        renderer = new PDFRenderer(document);
        pageCount = document.getNumberOfPages();
        if (pageCount == 0) {
            document.close();
            document = null;
            throw new IOException("This PDF has no pages.");
        }
        showPage(0);
    }

    // ------------------------------------------------------------------
    // Showing pages
    // ------------------------------------------------------------------

    private void showPage(int index) {
        if (document == null) {
            return;
        }
        currentPage = Math.max(0, Math.min(index, pageCount - 1));
        updateControls();

        final int id = ++renderId;
        final int page = currentPage;
        final float dpi = (float) (BASE_DPI * zoom);

        Task<Image> task = new Task<>() {
            @Override
            protected Image call() throws Exception {
                BufferedImage image = renderer.renderImageWithDPI(page, dpi, ImageType.RGB);
                return toFxImage(image);
            }
        };
        task.setOnSucceeded(e -> {
            if (id == renderId) {
                pageView.setImage(task.getValue());
                updateFit();
                scroll.setVvalue(0);
                fireChanged();
            }
        });
        task.setOnFailed(e -> ExceptionHandler.report("PDF Error",
                "Could not display page " + (page + 1) + " of " + getName() + ".",
                task.getException()));
        worker.execute(task);
    }

    private void setZoom(double newZoom) {
        double clamped = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, newZoom));
        if (clamped != zoom) {
            zoom = clamped;
            showPage(currentPage);   // re-render at the new sharpness
        }
    }

    /** Sizes the page to the width of the tile, times the zoom. */
    private void updateFit() {
        if (pageView.getImage() == null) {
            return;
        }
        double available = Math.max(100, scroll.getViewportBounds().getWidth() - 20);
        pageView.setFitWidth(available * zoom);
    }

    private void updateControls() {
        pageLabel.setText((currentPage + 1) + " / " + pageCount);
        zoomLabel.setText(Math.round(zoom * 100) + "%");
        previousButton.setDisable(currentPage <= 0);
        nextButton.setDisable(currentPage >= pageCount - 1);
        zoomOutButton.setDisable(zoom <= MIN_ZOOM);
        zoomInButton.setDisable(zoom >= MAX_ZOOM);
    }

    /** Converts a Java2D image to a JavaFX image without needing the javafx-swing module. */
    private static Image toFxImage(BufferedImage image) {
        int width = image.getWidth();
        int height = image.getHeight();
        int[] pixels = image.getRGB(0, 0, width, height, null, 0, width);

        WritableImage fxImage = new WritableImage(width, height);
        fxImage.getPixelWriter().setPixels(0, 0, width, height,
                PixelFormat.getIntArgbInstance(), pixels, 0, width);
        return fxImage;
    }

    // ------------------------------------------------------------------
    // WorkspaceWindow
    // ------------------------------------------------------------------

    @Override
    public Path getPath() {
        return path;
    }

    @Override
    public String getName() {
        String name = path.getFileName().toString();
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }

    @Override
    public String statusText() {
        return "Page " + (currentPage + 1) + " of " + Math.max(pageCount, 1)
                + "   |   " + getName() + " (PDF, read-only)"
                + "   |   " + Math.round(zoom * 100) + "%";
    }

    @Override
    public void focusContent() {
        scroll.requestFocus();
    }

    /** Closes the PDF after any page that is still being drawn. */
    @Override
    public void dispose() {
        worker.execute(() -> {
            try {
                if (document != null) {
                    document.close();
                }
            } catch (IOException exception) {
                ExceptionHandler.log("Could not close " + path.getFileName(), exception);
            }
        });
        worker.shutdown();
    }
}
