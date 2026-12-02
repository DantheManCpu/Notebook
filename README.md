# Notebook

A desktop notebook and text editor built with **JavaFX**. Write rich text in several books at once, and read PDFs side by side in the same workspace.

> **Status: beta (0.8).** Features work, but expect rough edges.

<!-- Add a screenshot: save it as docs/screenshot.png and uncomment the next line -->
<!-- ![Notebook screenshot](docs/screenshot.png) -->

## Features

**Writing**
- Rich text: **bold**, *italic*, <u>underline</u> and ~~strike-through~~ on any selected text
- Font size per section: one part of a book can be 18 and the lines below it 14
- Font (Style) for the whole book; paragraph alignment cycles left, center, right
- Undo and redo (also in the Edit menu)
- Save as `.nbook` (keeps formatting) or plain `.txt`

**Workspace**
- Books open as tiles inside the main window: 1 fills the workspace, 2 sit side by side, 3 is the maximum
- Opening a 4th closes the oldest one (you are asked to save it first if needed)
- Drag the divider to change tile widths
- The Notebooks list can be collapsed to a slim side bar to widen the workspace
- Select several books and open them all at once
- Books and PDFs that were open when you closed Notebook reopen automatically

**PDF viewer**
- Opens any PDF as a read-only tile: page arrows, Left/Right keys, zoom 50-200%
- The PDF file is never modified

**Safety**
- Prompts before closing unsaved books
- All errors go through one `ExceptionHandler` that shows a plain-English message instead of crashing

## Requirements

- **JDK 21 or newer**
- **Maven 3.9 or newer** (or Eclipse / IntelliJ with Maven support)

JavaFX, RichTextFX and PDFBox are downloaded by Maven automatically. No separate JavaFX install is needed.

## Run it

```bash
git clone https://github.com/<your-username>/notebook.git
cd notebook
mvn clean javafx:run
```

**In Eclipse:** import as an existing Maven project, then Run As > Maven build... and set **Goals** to `clean javafx:run`.

### Optional: hide the JVM warnings

On Java 24+ you may see `System::load` / `sun.misc.Unsafe` warnings. They are harmless. To silence the first one, add this inside the `javafx-maven-plugin` `<configuration>` in `pom.xml`:

```xml
<options>
    <option>--enable-native-access=javafx.graphics</option>
</options>
```

## Keyboard shortcuts

On macOS use Cmd instead of Ctrl.

| Action | Shortcut |
|---|---|
| New book | Ctrl+N |
| Open book or PDF | Ctrl+O |
| Save / Save As | Ctrl+S / Ctrl+Shift+S |
| Close book | Ctrl+W |
| Undo / Redo | Ctrl+Z / Ctrl+R (Ctrl+Y also redoes) |
| Bold / Italic / Underline | Ctrl+B / Ctrl+I / Ctrl+U |
| Strike-through | Ctrl+Shift+X |
| Cycle alignment (left, center, right) | Ctrl+E |
| PDF previous / next page | Left / Right arrow |

## Where your files go

Books are stored in a `Notebook` folder in your home directory (`~/Notebook`). Any `.nbook`, `.txt` or `.pdf` you put there appears in the Notebooks list. A hidden `.session` file in the same folder remembers which files were open.

| Format | Keeps formatting | Editable |
|---|---|---|
| `.nbook` | Yes | Yes |
| `.txt` | No (plain text) | Yes |
| `.pdf` | n/a | No (read-only) |

## Project structure

The project follows MVC, with all source files in one flat folder.

```
notebook/
├── pom.xml
└── src/main/
    ├── java/
    │   ├── NotebookDriver.java      Driver: main(), starts the app
    │   ├── NotebookView.java        View: menus, toolbar, workspace, dialogs
    │   ├── NotebookController.java  Controller: open / save / close / formatting logic
    │   ├── Book.java                Model: one book file in the Notebooks list
    │   ├── WorkspaceWindow.java     Base class for a tile (title bar, close button)
    │   ├── BookWindow.java          An editable book (rich text, save format)
    │   ├── PdfWindow.java           A read-only PDF tile
    │   └── ExceptionHandler.java    One place that handles every exception
    └── resources/
        └── notebook.css             Styles for bold, italic, underline, sizes, alignment
```

## Built with

- [JavaFX 21](https://openjfx.io/)
- [RichTextFX 0.11.7](https://github.com/FXMisc/RichTextFX) - rich text area
- [Apache PDFBox 3.0.7](https://pdfbox.apache.org/) - PDF rendering

## Push this project to GitHub

1. On GitHub, create a new **empty** repository (no README, no .gitignore).
2. In the project folder:

```bash
git init
git add .
git commit -m "Notebook beta"
git branch -M main
git remote add origin https://github.com/<your-username>/notebook.git
git push -u origin main
```

The included `.gitignore` keeps build output (`target/`) and IDE files out of the repository.

## Known limitations

- With nothing selected, bold / italic / underline / strike-through do nothing (select text first)
- Password-protected PDFs cannot be opened
- The Style (font) setting applies to the whole book, not to a selection
- Calibri and Segoe UI fall back to another font on systems that don't have them

## License

Add a license of your choice (for example MIT) before sharing the repository publicly.
