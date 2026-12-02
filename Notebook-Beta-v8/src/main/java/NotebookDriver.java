import javafx.application.Application;
import javafx.stage.Stage;

/**
 * DRIVER
 *
 * Starts Notebook: creates the Controller, gives its list of books to the
 * View, and connects the two.
 */
public class NotebookDriver extends Application {

    @Override
    public void start(Stage stage) {

        // The Controller owns the list of books.
        NotebookController controller = new NotebookController();

        // The View displays that list.
        NotebookView view = new NotebookView(controller.getBooks());

        // Connect the Controller to the View.
        controller.setView(view);

        stage.setTitle("Notebook");
        stage.setScene(view.getScene());

        // Ask about unsaved books when the main window is closed.
        stage.setOnCloseRequest(event -> {
            if (!controller.closeAll()) {
                event.consume();
            }
        });

        stage.show();
        controller.start();
    }

    public static void main(String[] args) {
        // Any exception nobody catches is reported by the ExceptionHandler.
        ExceptionHandler.install();

        // PDF pages are drawn with Java2D; run it without its own window system.
        System.setProperty("java.awt.headless", "true");
        launch(args);
    }
}
