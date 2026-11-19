package us.hebi.mobilefx.sampler;

import javafx.geometry.VPos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import us.hebi.mobilefx.controls.IconButton;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.TextRole;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;

import static us.hebi.mobilefx.sampler.SamplerPages.section;

/**
 * Text at MotionRef's sizes and weights, SF's face candidates, scripts and emoji
 *
 * @author Florian Enner
 * @since 19 Nov 2026
 */
final class TextRenderingPage {

    // MotionRef's Text page: "Hamburgefonstiv 0123" at 13, 17 and 34 and the l's at 34, each in regular, the theme's
    // semibold or medium and bold, black on white in light and white on black in dark. A 34 row runs past the S20's
    // screen. Below them, for a device check, the candidate names of SF's Medium and Semibold faces, scripts and emoji.
    static Region create() {
        var page = new Pane();
        page.getStyleClass().add("text-page");
        page.getStylesheets().add(TEXT_WEIGHTS);
        double y = 16;
        for (int size : new int[]{13, 17, 34}) {
            y = textRows(page, "Hamburgefonstiv 0123", size, y);
        }
        y = textRows(page, "llllllllll", 34, y);
        var below = new VBox(16, faceCandidates(), scripts(), emoji());
        below.setLayoutX(16);
        below.setLayoutY(y + 16);
        page.getChildren().add(below);
        return page;
    }

    // each candidate in its own family, named with the font JavaFX resolved for it
    private static Region faceCandidates() {
        var column = new VBox(4);
        for (String family : SF_CANDIDATES) {
            var label = new Label(family);
            label.setStyle("-fx-font-family: \"" + family + "\"; -fx-font-size: 15px;");
            label.fontProperty().addListener((obs, old, font) -> label.setText(family + ": " + font.getName()));
            column.getChildren().add(label);
        }
        return column;
    }

    // for the device check of the shaped text: emoji, flags, keycaps, CJK, Thai, Arabic and mixed directions in a label,
    // a bold label and a field, and a list of emoji rows that exercises the glyph cache on scrolling. The field ends in a
    // decomposed e and acute accent, which deletes in two steps as Android's BaseKeyListener
    private static Region scripts() {
        var label = new Label(SCRIPTS);
        var bold = new Label(SCRIPTS);
        bold.setStyle("-fx-font-weight: bold;");
        var mixed = new Label("abc العربية def");
        for (var line : new Label[]{label, bold, mixed}) {
            line.setWrapText(true);
            line.setPrefWidth(SCRIPTS_WIDTH);
        }
        var field = new TextField(SCRIPTS + " e\u0301");
        field.setPrefWidth(SCRIPTS_WIDTH);
        var list = new Button("Emoji list");
        list.setOnAction(e -> {
            var root = MobileRoot.of(list);
            var shell = new Shell();
            shell.addTab("Emoji", Icons.CHECK, emojiPage(() -> root.hideFullScreen(shell)));
            root.showFullScreen(shell);
        });
        var column = new VBox(8, section("Scripts"), label, bold, field, mixed, list);
        column.setPrefWidth(SCRIPTS_WIDTH);
        return column;
    }

    // common emoji, families of zero width joiner sequences and flags of regional indicator pairs, each as a caption,
    // as body text and as a large title
    private static Region emoji() {
        var common = new StringBuilder();
        for (int i = 0; i < EMOJI.length; i += 3) {
            common.appendCodePoint(EMOJI[i]).append(' ');
        }
        var column = new VBox(8, section("Common emoji"), textSizes(common.toString().strip()),
                section("Families, joined by zero width joiners"), textSizes("👨‍👩‍👧 👨‍👩‍👧‍👦"),
                section("Flags"), textSizes("🇺🇸 🇦🇹 🇩🇪 🇨🇭 🇯🇵 🇧🇷 🇺🇦"));
        column.setPrefWidth(SCRIPTS_WIDTH);
        return column;
    }

    private static Node textSizes(String text) {
        var sizes = new VBox(4);
        for (TextRole role : new TextRole[]{TextRole.CAPTION_1, TextRole.BODY, TextRole.LARGE_TITLE}) {
            var label = new Label(text);
            label.getStyleClass().add(role.getStyleClass());
            label.setWrapText(true);
            sizes.getChildren().add(label);
        }
        return sizes;
    }

    private static Page emojiPage(Runnable close) {
        var rows = new VBox();
        for (int i = 0; i < 40; i++) {
            var emoji = new StringBuilder();
            for (int step : new int[]{0, 7, 13}) {
                emoji.appendCodePoint(EMOJI[(i + step) % EMOJI.length]);
            }
            var row = new ListItem();
            row.setTitle("Row " + (i + 1) + " " + emoji);
            rows.getChildren().add(row);
        }
        var scroll = Page.scrollPane(rows);
        var page = new Page("Emoji list", scroll);
        page.getTopAppBar().setNavigation(new IconButton(Icons.CLOSE, close));
        return page;
    }

    // the three weights at x = 16 with a pitch of 2 x size + 8, each centered on its row as UILabel and TextView center their line
    private static double textRows(Pane page, String string, int size, double y) {
        for (String weight : new String[]{"regular", "medium", "bold"}) {
            double pitch = 2 * size + 8;
            var text = new Text(string);
            text.getStyleClass().add(weight);
            text.setStyle("-fx-font-size: " + size + "px;");
            text.setTextOrigin(VPos.CENTER);
            text.setLayoutX(16);
            text.setLayoutY(y + pitch / 2);
            page.getChildren().add(text);
            y += pitch;
        }
        return y;
    }

    private static final double SCRIPTS_WIDTH = 328;

    private static final String SCRIPTS = "Grüße 😀 👍🏽 👨‍👩‍👧 "
            + "🇩🇪 1️⃣ 中文 日本語 ไทย العربية";

    private static final int[] EMOJI = {0x1f600, 0x1f601, 0x1f602, 0x1f603, 0x1f604, 0x1f605, 0x1f606, 0x1f607, 0x1f608,
            0x1f609, 0x1f60a, 0x1f60b, 0x1f60c, 0x1f60d, 0x1f60e, 0x1f389, 0x1f38a, 0x1f381, 0x1f680, 0x1f681, 0x1f682,
            0x1f683, 0x1f34e, 0x1f34f, 0x1f350, 0x1f351, 0x1f352, 0x1f353, 0x1f436, 0x1f431};

    // names under which an iPhone might know SF Medium or Semibold, JavaFX's System has only regular and bold
    private static final List<String> SF_CANDIDATES = List.of("System", "System Medium", "System Semibold",
            ".SFUI-Medium", ".SFUI-Semibold", ".SFUIText-Medium", ".SFUIText-Semibold", "SF Pro Text Medium",
            "SF Pro Text Semibold", "SFProText-Medium", "SFProText-Semibold", "SF Pro Display Medium",
            ".AppleSystemUIFontMedium", ".AppleSystemUIFontDemi", "-apple-system", "-apple-system-headline");
    // iOS's SF Semibold is 600 (and bold), its SF Bold 800; Android's Medium is a family
    private static final String TEXT_WEIGHTS = "data:text/css;base64," + Base64.getEncoder().encodeToString((
            ".root:ios .text-page .medium { -fx-font-weight: 600; } .text-page .bold { -fx-font-weight: bold; }"
                    + " .root:ios .text-page .bold { -fx-font-weight: 800; }"
                    + " .root:android .text-page .medium { -fx-font-family: \"Roboto Medium\"; }"
                    + " .text-page { -fx-background-color: white; } .text-page > Text { -fx-fill: black; }"
                    + " .text-page .label { -fx-text-fill: black; }"
                    + " .root:dark .text-page { -fx-background-color: black; } .root:dark .text-page > Text { -fx-fill: white; }"
                    + " .root:dark .text-page .label { -fx-text-fill: white; }").getBytes(StandardCharsets.UTF_8));

    private TextRenderingPage() {
    }

}
