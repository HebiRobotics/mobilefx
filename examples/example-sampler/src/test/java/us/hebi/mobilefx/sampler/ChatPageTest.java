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
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.controls.IconButton;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.Nodes;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.MobileTheme.Animations;
import us.hebi.mobilefx.controls.ScrollingListViewSkin;
import us.hebi.mobilefx.controls.SnapshotWriter;
import us.hebi.mobilefx.sampler.ChatPage.Delivery;
import us.hebi.mobilefx.sampler.ChatPage.Kind;
import us.hebi.mobilefx.sampler.ChatPage.Row;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTester;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The Chat demo: it opens at the newest message, a sent one is delivered and read and Support answers it after typing,
 * with the list at its end throughout, and a blank one sends nothing. Older days load at the top, with the rows in view
 * where they are.
 *
 * @author Florian Enner
 * @since 13 Nov 2026
 */
public class ChatPageTest {

    @BeforeAll
    public static void install() throws Exception {
        FxTester.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        FxTester.runAndWait(() -> MobileTheme.animationsProperty().set(Animations.OFF));
    }

    @AfterAll
    public static void reset() {
        FxTester.resetTheme();
    }

    @Test
    public void opensAtTheNewestMessage() throws Exception {
        var page = show();
        FxTester.runAndWait(() -> {
            var items = page.getList().getItems();
            assertEquals(Kind.DAY, items.getFirst().kind());
            assertEquals("will do!", items.getLast().message().text());
            assertEquals(List.of("Yesterday", "Today"), items.stream().filter(row -> row.kind() == Kind.DAY).skip(1).map(Row::text).toList(), "a header for each of the three days");
            assertTrue(items.getLast().receipt(), "the receipt under the last own message");
            assertEquals(1, items.stream().filter(Row::receipt).count());
            assertTrue(skin(page).isAtEnd());
        });
    }

    @FxTest
    public void loadsOlderDaysAtTheTop() throws Exception {
        var page = show();
        var top = FxTester.runAndWait(() -> page.getList().getItems().getFirst());
        FxTester.runAndWait(() -> page.getList().scrollTo(0));
        FxTester.waitFor(2, TimeUnit.SECONDS, () -> FxTester.runAndWait(() -> page.getList().getItems().getFirst() != top));
        FxTester.settle(page.getList().getScene());
        FxTester.runAndWait(() -> {
            assertNotEquals(top, page.getList().getItems().getFirst(), "an older day above");
            double flowY = page.getList().lookup(".virtual-flow").localToScene(0, 0).getY();
            assertEquals(flowY, cell(page, top).localToScene(0, 0).getY(), 0.5, "the first row where the jump put it");
        });
        // a day each time the start shows
        FxTester.waitFor(2, TimeUnit.SECONDS, () -> FxTester.runAndWait(() -> {
            page.getList().scrollTo(0);
            return page.getList().getItems().stream().filter(row -> row.kind() == Kind.DAY).count() == 6;
        }));
        FxTester.runAndWait(() -> {
            var items = page.getList().getItems();
            assertEquals("hello! we're a university lab looking at the Rosie for a mobile manipulation course", items.get(1).message().text());
            assertEquals(1, items.stream().filter(Row::receipt).count(), "the receipt under the last own message only");
        });
    }

    @FxTest
    public void aSentMessageIsDeliveredReadAndAnswered() throws Exception {
        var page = show();
        FxTester.runAndWait(() -> {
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
            FxTester.advance(Duration.millis(600));
            assertEquals(Delivery.DELIVERED, items.getLast().message().delivery());
            assertTrue(items.getLast().receipt());
            FxTester.advance(Duration.millis(800));
            assertEquals(Kind.TYPING, items.getLast().kind());
            assertEquals(Delivery.READ, items.get(items.size() - 2).message().delivery());
            FxTester.advance(Duration.millis(1600));
            assertEquals(before + 2, items.size(), "the answer in place of the typing");
            assertFalse(items.getLast().message().own());
            assertEquals("Anything else I can help with?", items.getLast().message().text());
            FxTester.finishTransitions();
            assertTrue(skin(page).isAtEnd(), "the newest message in view");
        });
    }

    @Test
    public void aBlankMessageSendsNothing() throws Exception {
        var page = show();
        FxTester.runAndWait(() -> {
            List<Row> before = List.copyOf(page.getList().getItems());
            page.getComposer().getField().setText("   ");
            send(page);
            assertEquals(before, page.getList().getItems());
            assertEquals("   ", page.getComposer().getField().getText());
        });
    }

    // one line while empty as in Google Messages, the pill as tall as the send button beside it, and growing with text
    @Test
    public void theEmptyFieldIsOneLine() throws Exception {
        MobileOs before = FxTester.runAndWait(MobileTheme::getPlatform);
        try {
            FxTester.runAndWait(() -> {
                MobileTheme.setPlatform(MobileOs.ANDROID);
                Application.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            });
            var page = show();
            var field = FxTester.runAndWait(() -> (Region) page.getComposer().lookup(".chat-field"));
            var send = FxTester.runAndWait(() -> (Region) page.getComposer().lookup(".chat-composer > .send"));
            FxTester.runAndWait(() -> assertEquals(send.getHeight(), field.getHeight(), 0.5));
            FxTester.runAndWait(() -> page.getComposer().getField().setText("The wrist\nand the elbow"));
            FxTester.waitForEvents();
            FxTester.runAndWait(() -> assertTrue(field.getHeight() > send.getHeight() + 10, "a second line at " + field.getHeight()));
        } finally {
            FxTester.runAndWait(() -> {
                MobileTheme.setPlatform(before);
                Application.setUserAgentStylesheet(MobileTheme.getStylesheet(before));
            });
        }
    }

    // the add button and the send button on one line while the field is empty, on Android also with the field, whose
    // height on iOS follows the system font's line
    @Test
    public void theComposerIsCentered() throws Exception {
        MobileOs before = FxTester.runAndWait(MobileTheme::getPlatform);
        try {
            for (MobileOs os : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                FxTester.runAndWait(() -> {
                    MobileTheme.setPlatform(os);
                    Application.setUserAgentStylesheet(MobileTheme.getStylesheet(os));
                });
                var page = show();
                String send = os == MobileOs.IOS ? ".chat-field > .inside" : ".chat-composer > .send";
                String plus = os == MobileOs.IOS ? ".chat-composer > .add" : ".chat-field > .add";
                FxTester.runAndWait(() -> {
                    double add = centerY(page.getComposer().lookup(plus));
                    assertEquals(add, centerY(page.getComposer().lookup(send)), 0.5, os + " send");
                    if (os == MobileOs.ANDROID) {
                        assertEquals(add, centerY(page.getComposer().lookup(".chat-field")), 0.5, os + " field");
                    }
                });
            }
        } finally {
            FxTester.runAndWait(() -> {
                MobileTheme.setPlatform(before);
                Application.setUserAgentStylesheet(MobileTheme.getStylesheet(before));
            });
        }
    }

    // as iOS 27 Messages: the field 16 pt from the edge and 15 pt above the bottom, a gray waveform 6 pt inside its
    // border while empty, and with text a 38 x 28 capsule 6 pt inside its corner
    @Test
    public void theIosComposerIsMessages() throws Exception {
        var page = show();
        var composer = page.getComposer();
        var inside = FxTester.runAndWait(() -> (Region) composer.lookup(".chat-field > .inside"));
        double glyphY = FxTester.runAndWait(() -> {
            var box = Nodes.sceneBounds(composer);
            var field = Nodes.sceneBounds(composer.lookup(".chat-field"));
            assertEquals(16, box.getMaxX() - field.getMaxX(), 0.5, "the field from the edge");
            assertEquals(15, box.getMaxY() - field.getMaxY(), 0.5, "the field above the bottom");
            assertNull(inside.lookup(".icon-microphone"), "no microphone");
            var glyph = (Region) inside.lookup(".icon-waveform");
            assertNotNull(glyph, "the waveform");
            var bars = Nodes.sceneBounds(glyph);
            assertEquals(6, field.getMaxX() - (bars.getCenterX() + 9), 0.5, "the bars' right edge inside the border");
            assertEquals(field.getMaxY() - 6 - 14, bars.getCenterY(), 0.5, "the bars level with the capsule");
            assertEquals(token(composer, "-color-text-field-placeholder"), glyph.getBorder().getStrokes().getFirst().getRightStroke(), "in the placeholder's gray");
            return bars.getCenterY();
        });
        FxTester.runAndWait(() -> composer.getField().setText("The wrist\nand the elbow"));
        FxTester.waitForEvents();
        FxTester.runAndWait(() -> {
            var field = Nodes.sceneBounds(composer.lookup(".chat-field"));
            var send = Nodes.sceneBounds(inside);
            assertNotNull(inside.lookup(".icon-arrow_up"));
            assertEquals(38, inside.getWidth(), 0.01);
            assertEquals(28, inside.getHeight(), 0.01);
            assertEquals(6, field.getMaxX() - send.getMaxX(), 0.5, "right of the capsule");
            assertEquals(6, field.getMaxY() - send.getMaxY(), 0.5, "under the capsule");
            assertEquals(glyphY, send.getCenterY(), 0.5, "on the last line");
        });
    }

    // as Google Messages: "+" in the pill at its start, a 56 dp pill and round button 8 dp apart and from the edges,
    // the button tonal with a waveform while empty and filled with the send arrow with text, which hides the gallery
    @Test
    public void theAndroidComposerIsGoogleMessages() throws Exception {
        try {
            FxTester.useTheme(MobileOs.ANDROID, ColorScheme.LIGHT);
            var composer = show().getComposer();
            var send = FxTester.runAndWait(() -> (Region) composer.lookup(".chat-composer > .send"));
            var plus = FxTester.runAndWait(() -> composer.lookup(".chat-field > .add"));
            var emoji = FxTester.runAndWait(() -> composer.lookup(".chat-field > .emoji"));
            var camera = FxTester.runAndWait(() -> composer.lookup(".chat-field > .camera"));
            FxTester.runAndWait(() -> {
                var box = Nodes.sceneBounds(composer);
                var field = Nodes.sceneBounds(composer.lookup(".chat-field"));
                var button = Nodes.sceneBounds(send);
                assertFalse(composer.lookup(".chat-composer > .add").isVisible(), "no add beside the pill");
                assertTrue(plus.isVisible());
                assertTrue(field.contains(Nodes.sceneBounds(plus)), "add in the pill");
                assertTrue(Nodes.sceneBounds(plus).getMaxX() <= Nodes.sceneBounds(composer.getField()).getMinX(), "add before the text");
                assertTrue(Nodes.sceneBounds(composer.getField()).getMaxX() <= Nodes.sceneBounds(emoji).getMinX(), "emoji after the text");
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
            FxTester.runAndWait(() -> composer.getField().setText("The wrist\nand the elbow"));
            FxTester.waitForEvents();
            FxTester.runAndWait(() -> {
                assertTrue(Nodes.sceneBounds(composer.lookup(".chat-field")).getHeight() > 66, "the pill grown");
                assertFalse(camera.isVisible(), "no gallery with text");
                assertTrue(emoji.isVisible());
                assertNotNull(send.lookup(".icon-send"));
                assertEquals(token(composer, "-color-primary"), send.getBackground().getFills().getFirst().getFill());
                assertEquals(token(composer, "-color-on-primary"), stroke(send.lookup(".icon")));
                double line = Nodes.sceneBounds(send).getCenterY();
                assertEquals(line, Nodes.sceneBounds(plus).getCenterY(), 0.5, "add on the last line");
                assertEquals(line, Nodes.sceneBounds(emoji).getCenterY(), 0.5, "emoji on the last line");
            });
        } finally {
            FxTester.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        }
    }

    @Test
    public void writesTheComposerInTheFourThemes() throws Exception {
        try (var snapshots = SnapshotWriter.toDirectory(Path.of("target", "snapshots", "chat"))) {
            snapshots.setScale(3);
            for (MobileOs platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
                for (ColorScheme scheme : List.of(ColorScheme.LIGHT, ColorScheme.DARK)) {
                    FxTester.useTheme(platform, scheme);
                    var composer = show().getComposer();
                    String name = "composer-" + platform.name().toLowerCase() + "-" + scheme.name().toLowerCase();
                    FxTester.runAndWait(() -> snapshots.write(name + "-empty", composer));
                    FxTester.runAndWait(() -> composer.getField().setText("The wrist\nand the elbow"));
                    FxTester.waitForEvents();
                    FxTester.runAndWait(() -> snapshots.write(name + "-two-lines", composer));
                }
            }
        } finally {
            FxTester.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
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
        var shell = FxTester.runAndWait(() -> new Shell(new ChatPage()));
        FxTester.showScene(() -> new Scene(new MobileRoot(shell)), 393, 852);
        FxTester.waitForEvents();
        return FxTester.runAndWait(() -> (ChatPage) shell.getCurrentPage());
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

    private static ScrollingListViewSkin<?> skin(ChatPage page) {
        return (ScrollingListViewSkin<?>) page.getList().getSkin();
    }

}
