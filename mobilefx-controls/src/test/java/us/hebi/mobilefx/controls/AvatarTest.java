package us.hebi.mobilefx.controls;

import javafx.css.PseudoClass;
import javafx.scene.AccessibleAttribute;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.paint.ImagePattern;
import javafx.scene.paint.Paint;
import javafx.scene.text.Text;
import javafx.scene.text.TextBoundsType;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.lang.ref.WeakReference;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Initials from a name or a short text of the app's own that fits the circle, a picture cut to a circle in their
 * place, the theme's sizes, a tone by the name when asked
 * for, the name for a screen reader, and a group that overlaps its avatars and counts the rest
 *
 * @author Florian Enner
 * @since 16 Oct 2026
 */
public class AvatarTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void initialsOfTheFirstAndLastWord() {
        assertEquals("AL", Avatar.getInitials("Ada Lovelace"));
        assertEquals("AL", Avatar.getInitials("  ada  King   lovelace "));
        assertEquals("A", Avatar.getInitials("Ada"));
        assertEquals("ÉZ", Avatar.getInitials("Émile Zola"));
        assertEquals("GH", Avatar.getInitials("Grace (Navy) Hopper"), "a word without a letter in front is left out");
        assertEquals("", Avatar.getInitials(""));
        assertEquals("", Avatar.getInitials(null));
    }

    @FxTest
    public void sizesFromTheTheme() throws Exception {
        for (var platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
            var small = FxTestToolkit.runAndWait(() -> new Avatar("Ada Lovelace"));
            var medium = FxTestToolkit.runAndWait(() -> new Avatar("Ada Lovelace"));
            var large = FxTestToolkit.runAndWait(() -> new Avatar("Ada Lovelace"));
            FxTestToolkit.runAndWait(() -> {
                small.setSize(Avatar.Size.SMALL);
                large.setSize(Avatar.Size.LARGE);
            });
            show(platform, new VBox(small, medium, large));
            FxTestToolkit.runAndWait(() -> {
                assertEquals(24, small.getWidth(), platform.toString());
                assertEquals(24, small.getHeight(), platform.toString());
                assertEquals(40, medium.getWidth(), platform.toString());
                assertEquals(platform.isIos() ? 64 : 56, large.getWidth(), platform.toString());
                assertTrue(large.getStyleClass().contains("large"));
                assertFalse(large.getStyleClass().contains("medium"), "one size at a time");
                assertTrue(initials(small).getFont().getSize() < initials(medium).getFont().getSize());
                assertTrue(initials(medium).getFont().getSize() < initials(large).getFont().getSize());
                assertEquals("AL", initials(medium).getText());
                assertEquals(medium.getWidth(), initials(medium).getWidth(), "centered in the circle");
            });
        }
    }

    // an app's model of a device ("X8", "T25") under the module's name
    @FxTest
    public void appTextFitsTheCircle() throws Exception {
        for (var platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
            for (String text : List.of("T25", "MMM", "+12")) {
                var avatars = FxTestToolkit.runAndWait(() -> List.of(new Avatar("Shoulder Joint"), new Avatar("Shoulder Joint"), new Avatar("Shoulder Joint")));
                FxTestToolkit.runAndWait(() -> {
                    avatars.get(0).setSize(Avatar.Size.SMALL);
                    avatars.get(2).setSize(Avatar.Size.LARGE);
                    avatars.forEach(avatar -> avatar.setInitials(text));
                });
                show(platform, new VBox(avatars.toArray(Node[]::new)));
                FxTestToolkit.runAndWait(() -> {
                    for (Avatar avatar : avatars) {
                        String on = platform + " " + avatar.getSize() + " " + text;
                        var label = initials(avatar);
                        assertEquals(text, label.getText(), on);
                        assertEquals(text, ((Text) label.lookup(".text")).getText(), on + " without an ellipsis");
                        assertTrue(avatar.getPseudoClassStates().contains(PseudoClass.getPseudoClass("long")), on);
                        var glyphs = new Text(text);
                        glyphs.setFont(label.getFont());
                        glyphs.setBoundsType(TextBoundsType.VISUAL);
                        double radius = avatar.getWidth() / 2;
                        double halfHeight = glyphs.getLayoutBounds().getHeight() / 2;
                        double chord = 2 * Math.sqrt(radius * radius - halfHeight * halfHeight);
                        assertTrue(glyphs.getLayoutBounds().getWidth() <= chord,
                                on + ": " + glyphs.getLayoutBounds().getWidth() + " px within the circle's " + chord + " px");
                        assertEquals("Shoulder Joint", avatar.queryAccessibleAttribute(AccessibleAttribute.TEXT), on);
                    }
                    var avatar = avatars.get(1);
                    avatar.setInitials(null);
                    avatar.applyCss();
                    assertEquals("SJ", initials(avatar).getText(), "the name's without one");
                    assertFalse(avatar.getPseudoClassStates().contains(PseudoClass.getPseudoClass("long")));
                });
            }
        }
    }

    @FxTest
    public void toneByNameOnlyWhenAsked() throws Exception {
        for (var platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
            var avatars = FxTestToolkit.runAndWait(() -> List.of(new Avatar("Ada Lovelace"), new Avatar("Grace Hopper"),
                    byName("Ada Lovelace"), byName("Ada Lovelace"), byName("Grace Hopper"), byName("Ada Lovelace"),
                    new Avatar("Grace Hopper")));
            FxTestToolkit.runAndWait(() -> {
                avatars.get(5).setStyle("-color-avatar-bg: #123456;");
                avatars.get(6).setStyle("-mobile-color-by-name: true;");
            });
            show(platform, new VBox(avatars.toArray(Node[]::new)));
            FxTestToolkit.runAndWait(() -> {
                String on = platform.toString();
                assertEquals(fill(avatars.get(0)), fill(avatars.get(1)), on + " one tint without colorByName");
                assertEquals(fill(avatars.get(2)), fill(avatars.get(3)), on + " the same name, the same tone");
                assertNotEquals(fill(avatars.get(2)), fill(avatars.get(4)), on);
                assertNotEquals(fill(avatars.get(0)), fill(avatars.get(2)), on);
                assertEquals(Color.web("#123456"), fill(avatars.get(5)), on + " the app's color first");
                assertTrue(avatars.get(6).isColorByName(), on + " from the stylesheet");
                assertEquals(fill(avatars.get(4)), fill(avatars.get(6)), on + " from the stylesheet");

                avatars.get(2).setName("Grace Hopper");
                avatars.get(2).applyCss();
                assertEquals(fill(avatars.get(4)), fill(avatars.get(2)), on + " with the name");

                avatars.get(2).setColorByName(false);
                avatars.get(2).applyCss();
                assertEquals(fill(avatars.get(0)), fill(avatars.get(2)), on + " back to the tint");
            });
        }
        assertEquals(2, Avatar.getTone("Ada Lovelace"));
        assertEquals(6, Avatar.getTone("Grace Hopper"));
        assertEquals(1, Avatar.getTone(null));
    }

    @FxTest
    public void pictureInsteadOfTheInitials() throws Exception {
        var avatar = FxTestToolkit.runAndWait(() -> new Avatar("Ada Lovelace", new WritableImage(80, 40)));
        show(MobileOs.IOS, new StackPane(avatar));
        FxTestToolkit.runAndWait(() -> {
            var view = (ImageRegion) avatar.lookup(".image");
            assertTrue(view.isVisible());
            assertFalse(initials(avatar).isVisible());
            var fill = view.getFillRectangle();
            assertEquals(40, fill.getWidth());
            assertEquals(40, fill.getArcWidth(), "a circle");
            var pattern = (ImagePattern) fill.getFill();
            assertEquals(40, pattern.getHeight(), "the shorter side across");
            assertEquals(-20, pattern.getX(), "from the middle");
            assertNull(view.getClip());

            avatar.setImage(null);
            assertFalse(view.isVisible());
            assertTrue(initials(avatar).isVisible(), "back without one");
        });
    }

    // a picture that outlives its pages, e.g. a static placeholder
    @FxTest
    public void sharedPictureDoesNotKeepTheAvatarAlive() throws Exception {
        var shared = new WritableImage(80, 40);
        FxTestToolkit.runAndWait(() -> {
            var avatar = new WeakReference<>(new Avatar("Ada Lovelace", shared));
            for (int i = 0; i < 20 && avatar.get() != null; i++) {
                System.gc();
            }
            assertNull(avatar.get(), "the picture keeps no avatar");
        });
        assertEquals(80, shared.getWidth());
    }

    @FxTest
    public void accessibleTextIsTheName() {
        FxTestToolkit.runAndWait(() -> {
            var avatar = new Avatar("Ada Lovelace");
            assertEquals("Ada Lovelace", avatar.queryAccessibleAttribute(AccessibleAttribute.TEXT));
            avatar.setAccessibleText("Ada, online");
            assertEquals("Ada, online", avatar.queryAccessibleAttribute(AccessibleAttribute.TEXT), "the app's own words first");
        });
    }

    @FxTest
    public void groupOverlapsAndCountsTheRest() throws Exception {
        var group = FxTestToolkit.runAndWait(() -> new AvatarGroup(new Avatar("Ada Lovelace"), new Avatar("Grace Hopper"),
                new Avatar("Alan Turing"), new Avatar("Edsger Dijkstra"), new Avatar("Barbara Liskov"), new Avatar("Donald Knuth")));
        show(MobileOs.ANDROID, new StackPane(group));
        FxTestToolkit.runAndWait(() -> {
            var shown = group.getChildren();
            assertEquals(4, shown.size(), "three and the count");
            assertSame(group.getAvatars().get(2), shown.get(2));
            var overflow = (Avatar) shown.get(3);
            assertTrue(overflow.getStyleClass().contains("overflow"));
            assertEquals("+3", initials(overflow).getText());
            assertEquals("+3", overflow.queryAccessibleAttribute(AccessibleAttribute.TEXT));
            Node first = shown.get(0);
            assertTrue(shown.get(1).getBoundsInParent().getMinX() < first.getBoundsInParent().getMaxX() - 1, "over the one before");

            group.setMaxShown(0);
            assertEquals(6, group.getChildren().size(), "all");
            group.getAvatars().remove(3, 6);
            group.setMaxShown(4);
            assertEquals(3, group.getChildren().size(), "no count while all fit");
        });
    }

    private static Avatar byName(String name) {
        var avatar = new Avatar(name);
        avatar.setColorByName(true);
        return avatar;
    }

    private static Paint fill(Avatar avatar) {
        return avatar.getBackground().getFills().get(0).getFill();
    }

    private static Label initials(Avatar avatar) {
        return (Label) avatar.lookup(".initials");
    }

    private static void show(MobileOs platform, Parent content) throws Exception {
        FxTestToolkit.showScene(() -> {
            var themed = new Scene(new MobileRoot(content));
            themed.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
            return themed;
        }, 393, 600);
        FxTestToolkit.waitForEvents();
    }

}
