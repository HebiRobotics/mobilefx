package us.hebi.mobilefx.controls;

import javafx.scene.Node;
import javafx.scene.layout.Region;
import javafx.scene.shape.SVGPath;

import java.util.Objects;
import java.util.regex.Pattern;

/**
 * An icon from an SVG path in the 24x24 box of {@link Icons}. The stylesheet sets the stroke (.icon).
 *
 * @author Florian Enner
 * @since 18 Oct 2026
 */
final class PathIcon implements Icon {

    PathIcon(String name, String text, String path) {
        this.name = Objects.requireNonNull(name, "name");
        this.text = Objects.requireNonNull(text, "text");
        this.path = Objects.requireNonNull(path, "path");
    }

    @Override
    public String getText() {
        return text;
    }

    @Override
    public Node create() {
        return create(name, path);
    }

    // Creates a node with the path drawn at the size set by the stylesheet. The default size is 24x24.
    static Node create(String name, String path) {
        var shape = new SVGPath();
        var icon = new Region();
        icon.setShape(shape);
        // a shape that the region scales gets an inner stroke, which leaves nothing of an open line (JDK-8088335)
        icon.setScaleShape(false);
        icon.setCenterShape(false);
        // Prism rasterizes a stroked shape on every frame, which takes 2 to 3 ms per icon on the Mali GPU of a Galaxy
        // S20. A cached icon only draws a texture.
        icon.setCache(true);
        icon.widthProperty().addListener(observable -> shape.setContent(scalePath(path, icon.getWidth() / VIEW_BOX)));
        icon.getStyleClass().addAll("icon", "icon-" + name);
        return icon;
    }

    // Multiplies the lengths of the path by the factor. The rotation and the flags of an arc stay as they are.
    private static String scalePath(String path, double factor) {
        var scaled = new StringBuilder();
        var tokens = TOKEN.matcher(path);
        char command = 0;
        int argument = 0;
        while (tokens.find()) {
            String token = tokens.group();
            if (Character.isLetter(token.charAt(0))) {
                command = Character.toLowerCase(token.charAt(0));
                argument = 0;
                scaled.append(token);
                continue;
            }
            boolean length = command != 'a' || argument % 7 < 2 || argument % 7 > 4;
            scaled.append(length ? String.valueOf(Double.parseDouble(token) * factor) : token).append(' ');
            argument++;
        }
        return scaled.toString();
    }

    private static final double VIEW_BOX = 24;
    private static final Pattern TOKEN = Pattern.compile("[a-zA-Z]|-?\\d*\\.?\\d+");

    private final String name;
    private final String text;
    private final String path;

}
