package us.hebi.mobilefx.sampler;

import javafx.application.Application;
import javafx.application.ColorScheme;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.layout.Region;
import javafx.util.Duration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.controls.IconButton;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.MobileTheme.Animations;
import us.hebi.mobilefx.controls.MobileTheme.Appearance;
import us.hebi.mobilefx.controls.ScrollingListViewSkin;
import us.hebi.mobilefx.sampler.ChatPage.Delivery;
import us.hebi.mobilefx.sampler.ChatPage.Kind;
import us.hebi.mobilefx.sampler.ChatPage.Row;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTester;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The Chat demo: it opens at the newest message, a sent one is delivered and read and Support answers it after typing,
 * with the list at its end throughout, and a blank one sends nothing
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
        FxTester.runAndWait(() -> {
            MobileTheme.setAppearance(Appearance.SYSTEM);
            MobileTheme.animationsProperty().set(Animations.SYSTEM);
            MobileTheme.setPlatform(MobileOs.IOS);
            Application.setUserAgentStylesheet(null);
        });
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

    // the add button and the microphone on one line while the field is empty, on Android also with the field, whose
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
                String mic = os == MobileOs.IOS ? ".chat-field > .inside" : ".chat-composer > .send";
                FxTester.runAndWait(() -> {
                    double add = centerY(page.getComposer().lookup(".chat-composer > .add"));
                    assertEquals(add, centerY(page.getComposer().lookup(mic)), 0.5, os + " microphone");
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

    private static double centerY(Node node) {
        var bounds = node.localToScene(node.getBoundsInLocal());
        return bounds.getCenterY();
    }

    private static ChatPage show() throws Exception {
        var shell = FxTester.runAndWait(ChatPage::create);
        FxTester.showScene(() -> new Scene(new MobileRoot(shell)), 393, 852);
        FxTester.waitForEvents();
        return FxTester.runAndWait(() -> (ChatPage) shell.getCurrentPage());
    }

    private static void send(ChatPage page) {
        ((IconButton) page.getComposer().lookup(".chat-composer > .send")).fire();
    }

    private static ScrollingListViewSkin<?> skin(ChatPage page) {
        return (ScrollingListViewSkin<?>) page.getList().getSkin();
    }

}
