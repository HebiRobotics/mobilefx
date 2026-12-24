package us.hebi.mobilefx.sampler;

import javafx.css.PseudoClass;
import javafx.scene.AccessibleAction;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.ComboBoxBase;
import javafx.scene.control.Control;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.stage.PopupWindow;
import javafx.stage.Window;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.OnScreenKeyboard;
import us.hebi.mobilefx.controls.RichTooltip;
import us.hebi.mobilefx.controls.SceneDialog;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.testing.Find;
import us.hebi.mobilefx.testing.FxTestToolkit;
import us.hebi.mobilefx.testing.SlowPaths;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The nodes that the sampler's pages draw by a per-frame Prism slow path of docs/performance.md, after CSS and layout,
 * against the accepted ones in slow-paths.txt, rewritten with -DupdateReference=true. Each page also pressed, selected,
 * focused and disabled, and with the dialogs, sheets and menus that it opens, by the lines that these add. The rules
 * follow the phones' pipeline, so the native substitutions count (RegionEdgeRadii).
 *
 * @author Florian Enner
 * @since 14 Nov 2026
 */
@ExtendWith(SamplerTests.IosLightNoAnimations.class)
public class SlowPathsTest {

    @Test
    public void noNewSlowPaths() throws Exception {
        var findings = new TreeSet<String>();
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> MobileTheme.setPlatform(platform));
            var root = CatalogPageTest.startSampler(Samples.PHONE_WIDTH, 852);
            String os = platform.name().toLowerCase();
            // the tab bar and the catalog once, a page's bar once, then each page's content
            findings.addAll(walkInStates(os, "Showcase", root));
            var split = CatalogPageTest.components(root);
            // after the tab switch ended, since the edge fade over the list only shows then
            waitForTabSwitch();
            findings.addAll(walkInStates(os, "Components", root));
            var pages = Samples.getAll();
            for (var page : pages) {
                var detail = FxTestToolkit.runAndWait(() -> {
                    var shown = Sampler.createDetailPage(page);
                    split.showDetail(shown);
                    return shown;
                });
                waitForTabSwitch();
                if (page == pages.getFirst()) {
                    findings.addAll(walkInStates(os, "Page bar", detail.getTopAppBar()));
                }
                var content = detail.getContent();
                findings.addAll(walkInStates(os, page.getName(), content));
                findings.addAll(overlays(os, page.getName(), root, content));
                if (!page.isDemo()) {
                    continue;
                }
                var demo = FxTestToolkit.runAndWait(() -> page.openDemo(detail.getScroller()));
                FxTestToolkit.runAndWait(() -> CatalogPageTest.stopRunning(demo));
                waitForTabSwitch();
                findings.addAll(walkInStates(os, page.getName() + " - demo", demo));
                findings.addAll(overlays(os, page.getName() + " - demo", root, demo));
                for (Node tab : FxTestToolkit.runAndWait(() -> furtherTabs(demo))) {
                    String name = page.getName() + " - " + FxTestToolkit.runAndWait(() -> ((Label) tab.lookup(".label")).getText());
                    FxTestToolkit.runAndWait(() -> tab.executeAccessibleAction(AccessibleAction.FIRE));
                    waitForTabSwitch();
                    findings.addAll(walkInStates(os, name, demo));
                }
                FxTestToolkit.runAndWait(() -> MobileRoot.of(demo).hideFullScreen(demo));
                waitForTabSwitch();
            }
            FxTestToolkit.runAndWait(() -> root.lookup("#tab-settings").executeAccessibleAction(AccessibleAction.FIRE));
            waitForTabSwitch();
            findings.addAll(walkInStates(os, "Settings", FxTestToolkit.runAndWait(() -> ((Shell) root.getContent()).getCurrentPage().getContent())));
        }

        Path file = Path.of("src", "test", "resources", "us", "hebi", "mobilefx", "sampler", "slow-paths.txt");
        if (Boolean.getBoolean("updateReference")) {
            Files.createDirectories(file.getParent());
            Files.writeString(file, String.join(System.lineSeparator(), findings) + System.lineSeparator(), StandardCharsets.UTF_8);
            return;
        }
        var accepted = new TreeSet<>(Files.readAllLines(file, StandardCharsets.UTF_8));
        accepted.remove("");
        var added = new TreeSet<>(findings);
        added.removeAll(accepted);
        var gone = new TreeSet<>(accepted);
        gone.removeAll(findings);
        if (!added.isEmpty() || !gone.isEmpty()) {
            fail("slow paths differ from slow-paths.txt, see docs/performance.md, rewrite with -DupdateReference=true once accepted"
                    + added.stream().map(line -> "\n+ " + line + "  (" + SlowPaths.getRules().getOrDefault(line.split(" \\| ")[2], "an overlay the gate opens") + ")").collect(Collectors.joining())
                    + gone.stream().map(line -> "\n- " + line).collect(Collectors.joining()));
        }
    }

    // The node in its normal look, then in each state by the nodes that this adds, once for all pages as their
    // styles are the same on each
    private static List<String> walkInStates(String platform, String page, Node from) {
        var normal = FxTestToolkit.runAndWait(() -> hits(from));
        var lines = lines(platform, page, normal);
        for (State state : State.values()) {
            var shown = FxTestToolkit.runAndWait(() -> {
                var undo = state.apply(from);
                FxTestToolkit.runLayoutPulse(from.getScene());
                var hits = hits(from);
                undo.run();
                return hits;
            });
            added(normal, shown).keySet().forEach(hit -> lines.add(platform + " | [" + state.name().toLowerCase() + "] | " + hit));
        }
        waitForTabSwitch();
        return lines;
    }

    // As pseudo-classes for every node of the page at once, which is what the styles see; disabled as itself on the
    // innermost controls but labels, as an app disables a button or a field and not its text or the scroll pane
    private enum State {
        PRESSED("armed", "pressed"),
        SELECTED("selected", "checked"),
        FOCUSED("focused", "focus-visible"),
        DISABLED;

        State(String... pseudoClasses) {
            this.pseudoClasses = Stream.of(pseudoClasses).map(PseudoClass::getPseudoClass).toList();
        }

        Runnable apply(Node from) {
            var undo = new ArrayList<Runnable>();
            apply(from, undo);
            return () -> undo.forEach(Runnable::run);
        }

        // whether the node is or holds a control other than a label
        private boolean apply(Node node, List<Runnable> undo) {
            for (PseudoClass pseudoClass : pseudoClasses) {
                if (!node.getPseudoClassStates().contains(pseudoClass)) {
                    node.pseudoClassStateChanged(pseudoClass, true);
                    undo.add(() -> node.pseudoClassStateChanged(pseudoClass, false));
                }
            }
            boolean holds = false;
            if (node instanceof Parent parent) {
                for (Node child : parent.getChildrenUnmodifiable()) {
                    holds |= apply(child, undo);
                }
            }
            boolean control = node instanceof Control && !(node instanceof Label);
            if (this == DISABLED && control && !holds && !node.isDisable() && !node.disableProperty().isBound()) {
                node.setDisable(true);
                undo.add(() -> node.setDisable(false));
            }
            return holds || control;
        }

        private final List<PseudoClass> pseudoClasses;

    }

    // The overlays that a page opens by its buttons or that the library shows from it, a line each that the gate
    // opened them, so a renamed page or button shows as a missing line
    private static List<String> overlays(String platform, String page, MobileRoot root, Node content) {
        var lines = new ArrayList<String>();
        switch (page) {
            case "Dialogs and snackbars" -> {
                lines.addAll(overlay(platform, page + " + alert", root, () -> fire(content, "Open an alert")));
                lines.addAll(overlay(platform, page + " + prompt", root, () -> fire(content, "Rename")));
                lines.addAll(overlay(platform, page + " + choice dialog", root, () -> SceneDialog.choose(content, "Choose",
                        List.of("One", "Two", "Three"), choice -> {
                        })));
                lines.addAll(overlay(platform, page + " + sheet", root, () -> fire(content, "Chips in a sheet")));
                lines.addAll(overlay(platform, page + " + sheet with detents", root, () -> fire(content, "Sheet with detents")));
                lines.addAll(overlay(platform, page + " + page in a sheet", root, () -> fire(content, "Page in a sheet")));
                lines.addAll(overlay(platform, page + " + menu", root, () -> ((MenuButton) content.lookup(".list-item .menu-button")).show()));
                lines.addAll(overlay(platform, page + " + context menu", root, () -> fire(content, "Show the menu")));
            }
            case "Shell navigation - demo" -> {
                lines.addAll(overlay(platform, page + " + action sheet", root, () -> fire(content, "Action sheet without a source")));
                lines.addAll(overlay(platform, page + " + bar actions", root, () -> fire(content, "Actions")));
            }
            case "Stacked overlays - demo" -> {
                lines.addAll(overlay(platform, page + " + popover", root, () -> fire(content, "Popover")));
                lines.addAll(overlay(platform, page + " + side sheet", root, () -> fire(content, "Side sheet")));
                lines.addAll(overlay(platform, page + " + dialog with field", root, () -> fire(content, "Dialog with field")));
            }
            default -> {
            }
        }
        var opens = FxTestToolkit.runAndWait(() -> content.lookup("#" + Samples.OPEN));
        // a held key of the keyboard is no overlay
        if (opens != null && !(opens instanceof OnScreenKeyboard)) {
            lines.addAll(overlay(platform, page + " + popup", root, () -> open(opens)));
        }
        return lines;
    }

    // the whole window with the overlay, by what it adds to the window without it, then closed
    private static List<String> overlay(String platform, String scene, MobileRoot root, Runnable show) {
        var without = FxTestToolkit.runAndWait(() -> hits(root));
        long nodes = FxTestToolkit.runAndWait(() -> count(root));
        FxTestToolkit.runAndWait(show);
        waitForTabSwitch();
        var with = FxTestToolkit.runAndWait(() -> {
            assertTrue(!popups().isEmpty() || count(root) > nodes, scene + " shows");
            var all = hits(root);
            for (PopupWindow popup : popups()) {
                hits(popup.getScene().getRoot()).forEach((hit, count) -> all.merge(hit, count, Integer::sum));
            }
            return all;
        });
        FxTestToolkit.runAndWait(() -> {
            var popups = popups();
            if (popups.isEmpty()) {
                root.back();
            }
            popups.forEach(PopupWindow::hide);
        });
        waitForTabSwitch();
        var lines = lines(platform, scene, added(without, with));
        lines.add(platform + " | " + scene + " | opened");
        return lines;
    }

    private static List<PopupWindow> popups() {
        return Window.getWindows().stream()
                .filter(window -> window instanceof PopupWindow && window.isShowing())
                .map(PopupWindow.class::cast)
                .toList();
    }

    private static long count(Node node) {
        return 1 + (node instanceof Parent parent ? parent.getChildrenUnmodifiable().stream().mapToLong(SlowPathsTest::count).sum() : 0);
    }

    // the button or row with the text, as a tap or a screen reader fires it
    private static void fire(Node scope, String text) {
        Node node = Find.byText(scope, text);
        while (!(node instanceof ButtonBase || node instanceof ListItem)) {
            node = node.getParent();
        }
        node.executeAccessibleAction(AccessibleAction.FIRE);
    }

    private static void open(Node node) {
        if (node instanceof ComboBoxBase<?> box) {
            box.show();
        } else if (node instanceof ChoiceBox<?> box) {
            box.show();
        } else if (node instanceof MenuButton button) {
            button.show();
        } else if (node instanceof Control control && control.getTooltip() instanceof RichTooltip tooltip) {
            tooltip.showInScene(control);
        } else {
            throw new IllegalArgumentException("cannot open " + node);
        }
    }

    private static Map<String, Integer> added(Map<String, Integer> before, Map<String, Integer> after) {
        var added = new TreeMap<String, Integer>();
        after.forEach((hit, count) -> {
            if (count > before.getOrDefault(hit, 0)) {
                added.put(hit, count);
            }
        });
        return added;
    }

    private static List<String> lines(String platform, String page, Map<String, Integer> hits) {
        var lines = new ArrayList<String>();
        hits.forEach((hit, count) -> lines.add(platform + " | " + page + " | " + hit + (count > 1 ? " x " + count : "")));
        return lines;
    }

    private static Map<String, Integer> hits(Node from) {
        var hits = new TreeMap<String, Integer>();
        SlowPaths.find(from).forEach(hit -> hits.merge(hit.toString(), 1, Integer::sum));
        return hits;
    }

    private static List<Node> furtherTabs(Shell shell) {
        return Stream.of(".tab-bar .tab", ".rail .tab")
                .flatMap(selector -> shell.lookupAll(selector).stream())
                .skip(1)
                .toList();
    }

    private static void waitForTabSwitch() {
        FxTestToolkit.runAndWait(() -> FxTestToolkit.waitForIdle());
        FxTestToolkit.waitForEvents();
    }

}
