package us.hebi.mobilefx.sampler;

import javafx.application.Application;
import javafx.scene.Scene;
import javafx.scene.layout.Region;
import javafx.util.Duration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.controls.FxPlatform;
import us.hebi.mobilefx.controls.IconButton;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.MobileTheme.Animations;
import us.hebi.mobilefx.controls.ScrollingListViewSkin;
import us.hebi.mobilefx.controls.TestFx;
import us.hebi.mobilefx.sampler.ChatPage.Delivery;
import us.hebi.mobilefx.sampler.ChatPage.Kind;
import us.hebi.mobilefx.sampler.ChatPage.Row;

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
        FxPlatform.startOrAttach();
        FxPlatform.runAndWait(() -> {
            MobileTheme.install();
            // again after a test class before this one reset it, install runs once per JVM
            Application.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileTheme.getPlatform()));
            MobileTheme.animationsProperty().set(Animations.OFF);
        });
    }

    @AfterAll
    public static void reset() {
        FxPlatform.runAndWait(() -> {
            MobileTheme.animationsProperty().set(Animations.SYSTEM);
            MobileTheme.setPlatform(MobileOs.IOS);
            Application.setUserAgentStylesheet(null);
        });
    }

    @Test
    public void opensAtTheNewestMessage() throws Exception {
        var page = show();
        FxPlatform.runAndWait(() -> {
            var items = page.getList().getItems();
            assertEquals(Kind.DAY, items.getFirst().kind());
            assertEquals("will do!", items.getLast().message().text());
            assertEquals(List.of("Yesterday", "Today"), items.stream().filter(row -> row.kind() == Kind.DAY).skip(1).map(Row::text).toList(), "a header for each of the three days");
            assertTrue(items.getLast().receipt(), "the receipt under the last own message");
            assertEquals(1, items.stream().filter(Row::receipt).count());
            assertTrue(skin(page).isAtEnd());
        });
    }

    @TestFx
    public void aSentMessageIsDeliveredReadAndAnswered() throws Exception {
        var page = show();
        FxPlatform.runAndWait(() -> {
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
            FxPlatform.advance(Duration.millis(600));
            assertEquals(Delivery.DELIVERED, items.getLast().message().delivery());
            assertTrue(items.getLast().receipt());
            FxPlatform.advance(Duration.millis(800));
            assertEquals(Kind.TYPING, items.getLast().kind());
            assertEquals(Delivery.READ, items.get(items.size() - 2).message().delivery());
            FxPlatform.advance(Duration.millis(1600));
            assertEquals(before + 2, items.size(), "the answer in place of the typing");
            assertFalse(items.getLast().message().own());
            assertEquals("Anything else I can help with?", items.getLast().message().text());
            FxPlatform.finishTransitions();
            assertTrue(skin(page).isAtEnd(), "the newest message in view");
        });
    }

    @Test
    public void aBlankMessageSendsNothing() throws Exception {
        var page = show();
        FxPlatform.runAndWait(() -> {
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
        MobileOs before = FxPlatform.runAndWait(MobileTheme::getPlatform);
        try {
            FxPlatform.runAndWait(() -> {
                MobileTheme.setPlatform(MobileOs.ANDROID);
                Application.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            });
            var page = show();
            var field = FxPlatform.runAndWait(() -> (Region) page.getComposer().lookup(".chat-field"));
            var send = FxPlatform.runAndWait(() -> (Region) page.getComposer().lookup(".chat-composer > .send"));
            FxPlatform.runAndWait(() -> assertEquals(send.getHeight(), field.getHeight(), 0.5));
            FxPlatform.runAndWait(() -> page.getComposer().getField().setText("The wrist\nand the elbow"));
            FxPlatform.waitForEvents();
            FxPlatform.runAndWait(() -> assertTrue(field.getHeight() > send.getHeight() + 10, "a second line at " + field.getHeight()));
        } finally {
            FxPlatform.runAndWait(() -> {
                MobileTheme.setPlatform(before);
                Application.setUserAgentStylesheet(MobileTheme.getStylesheet(before));
            });
        }
    }

    private static ChatPage show() throws Exception {
        var shell = FxPlatform.runAndWait(ChatPage::create);
        FxPlatform.showScene(() -> new Scene(new MobileRoot(shell)), 393, 852);
        FxPlatform.waitForEvents();
        return FxPlatform.runAndWait(() -> (ChatPage) shell.getCurrentPage());
    }

    private static void send(ChatPage page) {
        ((IconButton) page.getComposer().lookup(".chat-composer > .send")).fire();
    }

    private static ScrollingListViewSkin<?> skin(ChatPage page) {
        return (ScrollingListViewSkin<?>) page.getList().getSkin();
    }

}
