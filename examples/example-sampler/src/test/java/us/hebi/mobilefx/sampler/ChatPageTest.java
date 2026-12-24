package us.hebi.mobilefx.sampler;

import javafx.application.Application;
import javafx.application.ColorScheme;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ListCell;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.paint.Paint;
import javafx.util.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import us.hebi.mobilefx.controls.IconButton;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.Nodes;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.Scrolling;
import us.hebi.mobilefx.controls.SnapshotWriter;
import us.hebi.mobilefx.sampler.ChatPage.Delivery;
import us.hebi.mobilefx.sampler.ChatPage.Kind;
import us.hebi.mobilefx.sampler.ChatPage.Row;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The Chat demo opens at the newest message. A sent message is delivered and read, and Support answers after typing,
 * while the list stays at the end. A blank message is not sent. Older days load at the top without moving the visible
 * rows.
 *
 * @author Florian Enner
 * @since 13 Nov 2026
 */
@ExtendWith(SamplerTests.IosLightNoAnimations.class)
public class ChatPageTest {

    @Test
    public void opensAtTheNewestMessage() throws Exception {
        var page = show();
        FxTestToolkit.runAndWait(() -> {
            var items = page.getList().getItems();
            assertEquals(Kind.DAY, items.getFirst().kind());
            assertEquals("will do!", items.getLast().message().text());
            assertEquals(List.of("Yesterday", "Today"), items.stream().filter(row -> row.kind() == Kind.DAY).skip(1).map(Row::text).toList(), "a header for each of the three days");
            assertTrue(items.getLast().receipt(), "the receipt under the last own message");
            assertEquals(1, items.stream().filter(Row::receipt).count());
            assertTrue(Scrolling.isAtEnd(page.getList()));
        });
    }

    @FxTest
    public void loadsOlderDaysAtTheTop() throws Exception {
        var page = show();
        var top = FxTestToolkit.runAndWait(() -> page.getList().getItems().getFirst());
        FxTestToolkit.runAndWait(() -> page.getList().scrollTo(0));
        FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> page.getList().getItems().getFirst() != top));
        FxTestToolkit.waitForIdle(page.getList().getScene());
        FxTestToolkit.runAndWait(() -> {
            assertNotEquals(top, page.getList().getItems().getFirst(), "an older day above");
            double flowY = page.getList().lookup(".virtual-flow").localToScene(0, 0).getY();
            assertEquals(flowY, cell(page, top).localToScene(0, 0).getY(), 0.5, "the first row where the jump put it");
        });
        // one more day loads each time the start of the list shows
        FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> {
            page.getList().scrollTo(0);
            return page.getList().getItems().stream().filter(row -> row.kind() == Kind.DAY).count() == 6;
        }));
        FxTestToolkit.runAndWait(() -> {
            var items = page.getList().getItems();
            assertEquals("hello! we're a university lab looking at the Rosie for a mobile manipulation course", items.get(1).message().text());
            assertEquals(1, items.stream().filter(Row::receipt).count(), "the receipt under the last own message only");
        });
    }

    @FxTest
    public void aSentMessageIsDeliveredReadAndAnswered() throws Exception {
        var page = show();
        FxTestToolkit.runAndWait(() -> {
            var items = page.getList().getItems();
            int before = items.size();
            page.getComposer().getField().setText("  The wrist is fine too. ");
            send(page);
            assertEquals("", page.getComposer().getField().getText(), "the field empty again");
            assertEquals(before + 1, items.size());
            assertEquals("The wrist is fine too.", items.getLast().message().text());
            assertEquals(Delivery.PENDING, items.getLast().message().delivery());
            assertFalse(items.getLast().receipt(), "no receipt while it is sent");
            assertFalse(items.get(before - 1).last(), "in the run of the message a minute before");
            assertFalse(items.getLast().first());
            FxTestToolkit.advance(Duration.millis(600));
            assertEquals(Delivery.DELIVERED, items.getLast().message().delivery());
            assertTrue(items.getLast().receipt());
            FxTestToolkit.advance(Duration.millis(800));
            assertEquals(Kind.TYPING, items.getLast().kind());
            assertEquals(Delivery.READ, items.get(items.size() - 2).message().delivery());
            FxTestToolkit.advance(Duration.millis(1600));
            assertEquals(before + 2, items.size(), "the answer in place of the typing");
            assertFalse(items.getLast().message().own());
            assertEquals("Anything else I can help with?", items.getLast().message().text());
            FxTestToolkit.waitForIdle();
            assertTrue(Scrolling.isAtEnd(page.getList()), "the newest message in view");
        });
    }

    @Test
    public void aBlankMessageSendsNothing() throws Exception {
        var page = show();
        FxTestToolkit.runAndWait(() -> {
            List<Row> before = List.copyOf(page.getList().getItems());
            page.getComposer().getField().setText("   ");
            send(page);
            assertEquals(before, page.getList().getItems());
            assertEquals("   ", page.getComposer().getField().getText());
        });
    }

    // The empty field has one line as in Google Messages, so the pill is as tall as the send button beside it. It grows
    // with the text.
    @Test
    public void theEmptyFieldIsOneLine() throws Exception {
        MobileOs before = FxTestToolkit.runAndWait(MobileTheme::getPlatform);
        try {
            FxTestToolkit.runAndWait(() -> {
                MobileTheme.setPlatform(MobileOs.ANDROID);
                Application.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            });
            var page = show();
            var field = FxTestToolkit.runAndWait(() -> (Region) page.getComposer().lookup(".chat-field"));
            var send = FxTestToolkit.runAndWait(() -> (Region) page.getComposer().lookup(".chat-composer > .send"));
            FxTestToolkit.runAndWait(() -> assertEquals(send.getHeight(), field.getHeight(), 0.5));
            FxTestToolkit.runAndWait(() -> page.getComposer().getField().setText("The wrist\nand the elbow"));
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> assertTrue(field.getHeight() > send.getHeight() + 10, "a second line at " + field.getHeight()));
        } finally {
            FxTestToolkit.runAndWait(() -> {
                MobileTheme.setPlatform(before);
                Application.setUserAgentStylesheet(MobileTheme.getStylesheet(before));
            });
        }
    }

    // While the field is empty, the add and send buttons are centered on the same line. On Android the field is
    // centered on it as well. On iOS the height of the field follows the line height of the system font.
    @Test
    public void theComposerIsCentered() throws Exception {
        MobileOs before = FxTestToolkit.runAndWait(MobileTheme::getPlatform);
        try {
            for (MobileOs os : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                FxTestToolkit.runAndWait(() -> {
                    MobileTheme.setPlatform(os);
                    Application.setUserAgentStylesheet(MobileTheme.getStylesheet(os));
                });
                var page = show();
                String send = os.isIos() ? ".chat-field > .inside" : ".chat-composer > .send";
                String plus = os.isIos() ? ".chat-composer > .add" : ".chat-field > .add";
                FxTestToolkit.runAndWait(() -> {
                    double add = centerY(page.getComposer().lookup(plus));
                    assertEquals(add, centerY(page.getComposer().lookup(send)), 0.5, os + " send");
                    if (os.isAndroid()) {
                        assertEquals(add, centerY(page.getComposer().lookup(".chat-field")), 0.5, os + " field");
                    }
                });
            }
        } finally {
            FxTestToolkit.runAndWait(() -> {
                MobileTheme.setPlatform(before);
                Application.setUserAgentStylesheet(MobileTheme.getStylesheet(before));
            });
        }
    }

    // As in Messages on iOS 27. The field is 16 pt from the edge and 15 pt above the bottom. While it is empty, it has
    // a gray waveform 6 pt inside the border. With text it has a 38 x 28 capsule 6 pt inside the corner.
    @Test
    public void theIosComposerIsMessages() throws Exception {
        var page = show();
        var composer = page.getComposer();
        var inside = FxTestToolkit.runAndWait(() -> (Region) composer.lookup(".chat-field > .inside"));
        double glyphY = FxTestToolkit.runAndWait(() -> {
            var box = Nodes.getSceneBounds(composer);
            var field = Nodes.getSceneBounds(composer.lookup(".chat-field"));
            assertEquals(16, box.getMaxX() - field.getMaxX(), 0.5, "the field from the edge");
            assertEquals(15, box.getMaxY() - field.getMaxY(), 0.5, "the field above the bottom");
            assertNull(inside.lookup(".icon-microphone"), "no microphone");
            var glyph = (Region) inside.lookup(".icon-waveform");
            assertNotNull(glyph, "the waveform");
            var bars = Nodes.getSceneBounds(glyph);
            assertEquals(6, field.getMaxX() - (bars.getCenterX() + 9), 0.5, "the bars' right edge inside the border");
            assertEquals(field.getMaxY() - 6 - 14, bars.getCenterY(), 0.5, "the bars level with the capsule");
            assertEquals(token(composer, "-color-text-field-placeholder"), glyph.getBorder().getStrokes().getFirst().getRightStroke(), "in the placeholder's gray");
            return bars.getCenterY();
        });
        FxTestToolkit.runAndWait(() -> composer.getField().setText("The wrist\nand the elbow"));
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            var field = Nodes.getSceneBounds(composer.lookup(".chat-field"));
            var send = Nodes.getSceneBounds(inside);
            assertNotNull(inside.lookup(".icon-arrow_up"));
            assertEquals(38, inside.getWidth(), 0.01);
            assertEquals(28, inside.getHeight(), 0.01);
            assertEquals(6, field.getMaxX() - send.getMaxX(), 0.5, "right of the capsule");
            assertEquals(6, field.getMaxY() - send.getMaxY(), 0.5, "under the capsule");
            assertEquals(glyphY, send.getCenterY(), 0.5, "on the last line");
        });
    }

    // As in Google Messages. The "+" is at the start of the pill. The pill and the round button are 56 dp tall, with
    // 8 dp between them and to the edges. The button is tonal with a waveform while the field is empty, and filled with
    // a send arrow with text. The text also hides the gallery button.
    @Test
    public void theAndroidComposerIsGoogleMessages() throws Exception {
        try {
            FxTestToolkit.useTheme(MobileOs.ANDROID, ColorScheme.LIGHT);
            var composer = show().getComposer();
            var send = FxTestToolkit.runAndWait(() -> (Region) composer.lookup(".chat-composer > .send"));
            var plus = FxTestToolkit.runAndWait(() -> composer.lookup(".chat-field > .add"));
            var emoji = FxTestToolkit.runAndWait(() -> composer.lookup(".chat-field > .emoji"));
            var camera = FxTestToolkit.runAndWait(() -> composer.lookup(".chat-field > .camera"));
            FxTestToolkit.runAndWait(() -> {
                var box = Nodes.getSceneBounds(composer);
                var field = Nodes.getSceneBounds(composer.lookup(".chat-field"));
                var button = Nodes.getSceneBounds(send);
                assertFalse(composer.lookup(".chat-composer > .add").isVisible(), "no add beside the pill");
                assertTrue(plus.isVisible());
                assertTrue(field.contains(Nodes.getSceneBounds(plus)), "add in the pill");
                assertTrue(Nodes.getSceneBounds(plus).getMaxX() <= Nodes.getSceneBounds(composer.getField()).getMinX(), "add before the text");
                assertTrue(Nodes.getSceneBounds(composer.getField()).getMaxX() <= Nodes.getSceneBounds(emoji).getMinX(), "emoji after the text");
                assertEquals(56, send.getWidth(), 0.01);
                assertEquals(56, send.getHeight(), 0.01);
                assertEquals(56, field.getHeight(), 0.01);
                assertEquals(8, field.getMinX() - box.getMinX(), 0.5);
                assertEquals(8, button.getMinX() - field.getMaxX(), 0.5);
                assertEquals(8, box.getMaxX() - button.getMaxX(), 0.5);
                assertEquals(8, box.getMaxY() - button.getMaxY(), 0.5);
                assertEquals(8, box.getMaxY() - field.getMaxY(), 0.5);
                assertTrue(camera.isVisible() && emoji.isVisible());
                assertNull(composer.lookup(".icon-microphone"), "no microphone");
                assertNotNull(send.lookup(".icon-graphic_eq"), "the waveform");
                var tonal = send.getBackground().getFills().getFirst().getFill();
                assertEquals(token(composer, "-color-tertiary-container"), tonal);
                assertTrue(((Color) tonal).getBrightness() > 0.8, "the light scheme's container " + tonal);
                assertEquals(token(composer, "-color-on-tertiary-container"), stroke(send.lookup(".icon")));
            });
            FxTestToolkit.runAndWait(() -> composer.getField().setText("The wrist\nand the elbow"));
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                assertTrue(Nodes.getSceneBounds(composer.lookup(".chat-field")).getHeight() > 66, "the pill grown");
                assertFalse(camera.isVisible(), "no gallery with text");
                assertTrue(emoji.isVisible());
                assertNotNull(send.lookup(".icon-send"));
                assertEquals(token(composer, "-color-primary"), send.getBackground().getFills().getFirst().getFill());
                assertEquals(token(composer, "-color-on-primary"), stroke(send.lookup(".icon")));
                double line = Nodes.getSceneBounds(send).getCenterY();
                assertEquals(line, Nodes.getSceneBounds(plus).getCenterY(), 0.5, "add on the last line");
                assertEquals(line, Nodes.getSceneBounds(emoji).getCenterY(), 0.5, "emoji on the last line");
            });
        } finally {
            FxTestToolkit.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        }
    }

    @Test
    public void writesTheComposerInTheFourThemes() throws Exception {
        try (var snapshots = SnapshotWriter.toDirectory(Path.of("target", "snapshots", "chat"))) {
            snapshots.setScale(3);
            for (MobileOs platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
                for (ColorScheme scheme : List.of(ColorScheme.LIGHT, ColorScheme.DARK)) {
                    FxTestToolkit.useTheme(platform, scheme);
                    var composer = show().getComposer();
                    String name = "composer-" + platform.name().toLowerCase() + "-" + scheme.name().toLowerCase();
                    FxTestToolkit.runAndWait(() -> snapshots.write(name + "-empty", composer));
                    FxTestToolkit.runAndWait(() -> composer.getField().setText("The wrist\nand the elbow"));
                    FxTestToolkit.waitForEvents();
                    FxTestToolkit.runAndWait(() -> snapshots.write(name + "-two-lines", composer));
                }
            }
        } finally {
            FxTestToolkit.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        }
    }

    // the color a token resolves to under the parent
    private static Paint token(Pane parent, String name) {
        var probe = new Region();
        probe.setManaged(false);
        probe.setStyle("-fx-background-color: " + name + ";");
        parent.getChildren().add(probe);
        probe.applyCss();
        parent.getChildren().remove(probe);
        return probe.getBackground().getFills().getFirst().getFill();
    }

    private static Paint stroke(Node icon) {
        return ((Region) icon).getBorder().getStrokes().getFirst().getRightStroke();
    }


    private static double centerY(Node node) {
        var bounds = node.localToScene(node.getBoundsInLocal());
        return bounds.getCenterY();
    }

    private static ChatPage show() throws Exception {
        var shell = FxTestToolkit.runAndWait(() -> new Shell(new ChatPage()));
        FxTestToolkit.showScene(() -> new Scene(new MobileRoot(shell)), 393, 852);
        FxTestToolkit.waitForEvents();
        return FxTestToolkit.runAndWait(() -> (ChatPage) shell.getCurrentPage());
    }

    private static void send(ChatPage page) {
        ((IconButton) page.getComposer().lookup(".chat-composer > .send")).fire();
    }

    private static ListCell<?> cell(ChatPage page, Row row) {
        return page.getList().lookupAll(".list-cell").stream()
                .map(ListCell.class::cast)
                .filter(cell -> cell.isVisible() && cell.getItem() == row)
                .findFirst()
                .orElseThrow();
    }

}
