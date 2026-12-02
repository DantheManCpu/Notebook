import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import javafx.beans.value.ObservableValue;
import javafx.scene.control.IndexRange;

import org.fxmisc.flowless.VirtualizedScrollPane;
import org.fxmisc.richtext.StyleClassedTextArea;
import org.fxmisc.richtext.model.StyleSpan;
import org.fxmisc.richtext.model.StyleSpans;
import org.fxmisc.richtext.model.TwoDimensional.Bias;

/**
 * One open book: a tile inside the Notebook workspace. The workspace decides
 * its size and position; click it to make it the active book.
 *
 * Formatting inside a book:
 *   - bold / italic / underline / strike-through and a font SIZE can each be
 *     applied to any part of the text (so one section can be 18 and the
 *     lines below it 14);
 *   - a paragraph can be aligned left, center or right;
 *   - the font (Style) and the default size apply to the whole book.
 *
 * Books are saved as ".nbook" (keeps the formatting) or plain ".txt".
 */
public class BookWindow extends WorkspaceWindow {

    private static final String HEADER = "NBOOK1";
    private static final String LEFT = "left";
    private static final String CENTER = "center";
    private static final String RIGHT = "right";
    private static final String SIZE_PREFIX = "size-";

    private final StyleClassedTextArea area = new StyleClassedTextArea();
    private final String untitledName;

    private Path path;                 // null until the book is saved
    private String savedState = "";    // what the book looked like when last saved
    private boolean dirty = false;
    private String family = "Arial";   // font for the whole book
    private int size = 14;             // default size for text with no size of its own

    /** A stretch of text that has some formatting (used when loading). */
    private record Run(int start, int end, boolean bold, boolean italic,
                       boolean underline, boolean strike, int size) { }

    public BookWindow(Path path, String untitledName) {
        this.path = path;
        this.untitledName = untitledName;

        area.setWrapText(true);
        applyFont();

        setCenter(new VirtualizedScrollPane<StyleClassedTextArea>(area));

        area.focusedProperty().addListener((obs, was, now) -> {
            if (now) {
                fireFocus();
            }
        });

        // ---- change tracking ----
        area.textProperty().addListener((obs, oldText, newText) -> updateDirty());
        area.caretPositionProperty().addListener((obs, oldPos, newPos) -> fireChanged());

        updateDirty();
    }

    // ------------------------------------------------------------------
    // Appearance
    // ------------------------------------------------------------------

    private void applyFont() {
        area.setStyle("-fx-font-family: '" + family + "'; -fx-font-size: " + size + "px;");
    }

    /** Sets the font and default size for the whole book. */
    public void setFont(String family, int size) {
        this.family = family;
        this.size = size;
        applyFont();
        updateDirty();
    }

    // ------------------------------------------------------------------
    // Formatting of the selection
    // ------------------------------------------------------------------

    /**
     * Adds a style class ("bold", "italic", "underline", "strike") to the
     * selected text, or removes it if all of the selected text already has it.
     *
     * @return false if nothing is selected
     */
    public boolean toggleStyle(String styleClass) {
        IndexRange selection = area.getSelection();
        if (selection.getLength() == 0) {
            return false;
        }

        StyleSpans<Collection<String>> spans =
                area.getStyleSpans(selection.getStart(), selection.getEnd());

        boolean allHaveIt = true;
        for (StyleSpan<Collection<String>> span : spans) {
            if (!span.getStyle().contains(styleClass)) {
                allHaveIt = false;
                break;
            }
        }

        final boolean remove = allHaveIt;
        StyleSpans<Collection<String>> updated = spans.mapStyles(style -> {
            Set<String> copy = new HashSet<>(style);
            if (remove) {
                copy.remove(styleClass);
            } else {
                copy.add(styleClass);
            }
            return copy;
        });

        area.setStyleSpans(selection.getStart(), updated);
        updateDirty();
        return true;
    }

    /**
     * Gives the selected text its own font size, independent of the rest of
     * the book.
     *
     * @return false if nothing is selected
     */
    public boolean setSelectionSize(int newSize) {
        IndexRange selection = area.getSelection();
        if (selection.getLength() == 0) {
            return false;
        }

        StyleSpans<Collection<String>> spans =
                area.getStyleSpans(selection.getStart(), selection.getEnd());

        StyleSpans<Collection<String>> updated = spans.mapStyles(style -> {
            Set<String> copy = new HashSet<>(style);
            copy.removeIf(name -> name.startsWith(SIZE_PREFIX));
            copy.add(SIZE_PREFIX + newSize);
            return copy;
        });

        area.setStyleSpans(selection.getStart(), updated);
        updateDirty();
        return true;
    }

    /**
     * Moves the paragraph(s) touched by the selection to the next alignment:
     * left, then center, then right, then back to left.
     *
     * @return the new alignment ("left", "center" or "right")
     */
    public String cycleAlignment() {
        IndexRange selection = area.getSelection();
        int first = area.offsetToPosition(selection.getStart(), Bias.Forward).getMajor();
        int last = area.offsetToPosition(selection.getEnd(), Bias.Backward).getMajor();

        String next = switch (alignmentOf(first)) {
            case LEFT -> CENTER;
            case CENTER -> RIGHT;
            default -> LEFT;
        };
        for (int i = first; i <= last; i++) {
            area.setParagraphStyle(i, next.equals(LEFT) ? List.<String>of() : List.of(next));
        }
        updateDirty();
        return next;
    }

    /** The alignment of the paragraph the cursor is in. */
    public String getCaretAlignment() {
        return alignmentOf(area.getCurrentParagraph());
    }

    private String alignmentOf(int paragraphIndex) {
        Collection<String> style = area.getParagraph(paragraphIndex).getParagraphStyle();
        if (style.contains(CENTER)) {
            return CENTER;
        }
        return style.contains(RIGHT) ? RIGHT : LEFT;
    }

    /** The font size of the text at the cursor (or the book's default size). */
    public int getCaretSize() {
        int length = area.getLength();
        if (length == 0) {
            return size;
        }
        int index = Math.max(0, Math.min(area.getCaretPosition(), length) - 1);
        return sizeOf(area.getStyleOfChar(index));
    }

    private int sizeOf(Collection<String> style) {
        for (String name : style) {
            if (name.startsWith(SIZE_PREFIX)) {
                try {
                    return Integer.parseInt(name.substring(SIZE_PREFIX.length()));
                } catch (NumberFormatException ignored) {
                    // fall through to the default size
                }
            }
        }
        return size;
    }

    // ------------------------------------------------------------------
    // Editing actions
    // ------------------------------------------------------------------

    public void undo()      { area.undo();  updateDirty(); }
    public void redo()      { area.redo();  updateDirty(); }
    public void cut()       { area.cut(); }
    public void copy()      { area.copy(); }
    public void paste()     { area.paste(); }
    public void selectAll() { area.selectAll(); }
    public void focusEditor() { area.requestFocus(); }

    @Override
    public void focusContent() { area.requestFocus(); }

    public ObservableValue<Boolean> undoAvailable() { return area.undoAvailableProperty(); }
    public ObservableValue<Boolean> redoAvailable() { return area.redoAvailableProperty(); }

    // ------------------------------------------------------------------
    // Saving and loading
    // ------------------------------------------------------------------

    public void readFrom(Path file) throws IOException {
        String content = Files.readString(file, StandardCharsets.UTF_8).replace("\r\n", "\n");
        String fileName = file.getFileName().toString().toLowerCase();

        try {
            if (fileName.endsWith(".nbook") && content.startsWith(HEADER + "\t")) {
                int newline = content.indexOf('\n');
                String headerLine = newline < 0 ? content : content.substring(0, newline);
                String[] parts = headerLine.split("\t");
                if (parts.length >= 3) {
                    family = parts[1];
                    try {
                        size = Integer.parseInt(parts[2]);
                    } catch (NumberFormatException ignored) {
                        // keep the current size
                    }
                }
                loadMarkup(newline < 0 ? "" : content.substring(newline + 1));
            } else {
                area.replaceText(0, area.getLength(), content);
            }
        } catch (RuntimeException damaged) {
            // A hand-edited or corrupt .nbook file: report it like any other read problem.
            throw new IOException("The book file is damaged and could not be read.", damaged);
        }

        applyFont();
        area.getUndoManager().forgetHistory();
        area.moveTo(0);

        path = file;
        savedState = stateString();
        updateDirty();
    }

    public void writeTo(Path file) throws IOException {
        String fileName = file.getFileName().toString().toLowerCase();
        String output = fileName.endsWith(".txt")
                ? area.getText()
                : HEADER + "\t" + family + "\t" + size + "\n" + serialize();

        Files.writeString(file, output, StandardCharsets.UTF_8);

        path = file;
        savedState = stateString();
        updateDirty();
    }

    /**
     * The book as text with tags:
     *   <b> <i> <u> <s>  bold, italic, underline, strike-through
     *   <z18> ... </z>   font size 18
     *   <c> or <r>       (at the start of a paragraph) centered / right-aligned paragraph
     * "&", "<" and ">" in the text are escaped.
     */
    private String serialize() {
        StringBuilder out = new StringBuilder();
        int count = area.getParagraphs().size();

        for (int i = 0; i < count; i++) {
            var paragraph = area.getParagraph(i);
            if (paragraph.getParagraphStyle().contains(CENTER)) {
                out.append("<c>");
            } else if (paragraph.getParagraphStyle().contains(RIGHT)) {
                out.append("<r>");
            }

            String text = paragraph.getText();
            if (!text.isEmpty()) {
                int position = 0;
                for (StyleSpan<Collection<String>> span : paragraph.getStyleSpans()) {
                    int end = position + span.getLength();
                    Collection<String> style = span.getStyle();

                    int spanSize = 0;
                    for (String name : style) {
                        if (name.startsWith(SIZE_PREFIX)) {
                            try {
                                spanSize = Integer.parseInt(name.substring(SIZE_PREFIX.length()));
                            } catch (NumberFormatException ignored) {
                                // ignore a size we cannot read
                            }
                        }
                    }
                    boolean bold = style.contains("bold");
                    boolean italic = style.contains("italic");
                    boolean underline = style.contains("underline");
                    boolean strike = style.contains("strike");

                    if (spanSize > 0) out.append("<z").append(spanSize).append('>');
                    if (bold)         out.append("<b>");
                    if (italic)       out.append("<i>");
                    if (underline)    out.append("<u>");
                    if (strike)       out.append("<s>");
                    out.append(escape(text.substring(position, end)));
                    if (strike)       out.append("</s>");
                    if (underline)    out.append("</u>");
                    if (italic)       out.append("</i>");
                    if (bold)         out.append("</b>");
                    if (spanSize > 0) out.append("</z>");

                    position = end;
                }
            }
            if (i < count - 1) {
                out.append('\n');
            }
        }
        return out.toString();
    }

    private void loadMarkup(String markup) {
        StringBuilder plain = new StringBuilder();
        List<Run> runs = new ArrayList<>();
        List<Integer> centered = new ArrayList<>();
        List<Integer> rightAligned = new ArrayList<>();

        boolean bold = false, italic = false, underline = false, strike = false;
        int runSize = 0;
        int paragraph = 0;
        int runStart = 0;
        int i = 0;

        while (i < markup.length()) {
            char c = markup.charAt(i);

            if (c == '<') {
                int close = markup.indexOf('>', i);
                String tag = close < 0 ? "" : markup.substring(i + 1, close);

                if (tag.equals("c") || tag.equals("r")) {
                    (tag.equals("c") ? centered : rightAligned).add(paragraph);
                    i = close + 1;
                    continue;
                }

                boolean styleTag = tag.equals("b") || tag.equals("/b")
                        || tag.equals("i") || tag.equals("/i")
                        || tag.equals("u") || tag.equals("/u")
                        || tag.equals("s") || tag.equals("/s")
                        || tag.equals("/z") || tag.matches("z\\d+");

                if (styleTag) {
                    addRun(runs, runStart, plain.length(), bold, italic, underline, strike, runSize);
                    runStart = plain.length();

                    switch (tag) {
                        case "b" -> bold = true;
                        case "/b" -> bold = false;
                        case "i" -> italic = true;
                        case "/i" -> italic = false;
                        case "u" -> underline = true;
                        case "/u" -> underline = false;
                        case "s" -> strike = true;
                        case "/s" -> strike = false;
                        case "/z" -> runSize = 0;
                        default -> runSize = Integer.parseInt(tag.substring(1));   // "z18"
                    }
                    i = close + 1;
                    continue;
                }
            } else if (c == '&') {
                if (markup.startsWith("&amp;", i)) { plain.append('&'); i += 5; continue; }
                if (markup.startsWith("&lt;", i))  { plain.append('<'); i += 4; continue; }
                if (markup.startsWith("&gt;", i))  { plain.append('>'); i += 4; continue; }
            }

            plain.append(c);
            if (c == '\n') {
                paragraph++;
            }
            i++;
        }
        addRun(runs, runStart, plain.length(), bold, italic, underline, strike, runSize);

        area.replaceText(0, area.getLength(), plain.toString());

        for (Run run : runs) {
            List<String> style = new ArrayList<>();
            if (run.bold())      style.add("bold");
            if (run.italic())    style.add("italic");
            if (run.underline()) style.add("underline");
            if (run.strike())    style.add("strike");
            if (run.size() > 0)  style.add(SIZE_PREFIX + run.size());
            area.setStyle(run.start(), run.end(), style);
        }
        for (int index : centered) {
            if (index < area.getParagraphs().size()) {
                area.setParagraphStyle(index, List.of(CENTER));
            }
        }
        for (int index : rightAligned) {
            if (index < area.getParagraphs().size()) {
                area.setParagraphStyle(index, List.of(RIGHT));
            }
        }
    }

    private static void addRun(List<Run> runs, int start, int end, boolean bold, boolean italic,
                               boolean underline, boolean strike, int size) {
        if (end > start && (bold || italic || underline || strike || size > 0)) {
            runs.add(new Run(start, end, bold, italic, underline, strike, size));
        }
    }

    private static String escape(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    // ------------------------------------------------------------------
    // State
    // ------------------------------------------------------------------

    private String stateString() {
        return family + "|" + size + "|" + serialize();
    }

    private void updateDirty() {
        dirty = !stateString().equals(savedState);
        setTitleText(getName() + (dirty ? " *" : ""));
        fireChanged();
    }

    @Override
    public boolean isDirty()      { return dirty; }
    @Override
    public Path getPath()         { return path; }
    public String getFamily()     { return family; }
    public int getSize()          { return size; }

    @Override
    public String getName() {
        if (path == null) {
            return untitledName;
        }
        String name = path.getFileName().toString();
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }

    @Override
    public String statusText() {
        return "Ln " + (area.getCurrentParagraph() + 1)
                + ", Col " + (area.getCaretColumn() + 1)
                + "   |   " + area.getLength() + " chars"
                + "   |   " + getName() + (dirty ? " *" : "");
    }
}
