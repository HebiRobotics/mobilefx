package us.hebi.mobilefx.sampler;

import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.Label;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextField;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import us.hebi.mobilefx.controls.BottomSheet;
import us.hebi.mobilefx.controls.InputTraits.Keys;
import us.hebi.mobilefx.controls.InputTraits.ReturnKey;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.SceneDialog;
import us.hebi.mobilefx.controls.Shell;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static us.hebi.mobilefx.sampler.SamplerPages.closeWithPage;
import static us.hebi.mobilefx.sampler.SamplerPages.column;
import static us.hebi.mobilefx.sampler.SamplerPages.nameField;
import static us.hebi.mobilefx.sampler.SamplerPages.reading;
import static us.hebi.mobilefx.sampler.SamplerPages.section;
import static us.hebi.mobilefx.sampler.SamplerPages.titleShell;

/**
 * The interactive on-screen keyboard with its Done strip, globe, and held key. Also the checks of a fixed page that
 * pans for the keyboard, and of the focus and keyboard kept through a dialog and tabs.
 *
 * @author Florian Enner
 * @since 19 Nov 2026
 */
final class KeyboardPage {

    static Region create() {
        var keys = new ChoiceBox<>(FXCollections.observableArrayList(
                Arrays.stream(Keys.values()).filter(value -> value != Keys.NONE).toList()));
        keys.setValue(Keys.TEXT);
        var returnKey = new ChoiceBox<>(FXCollections.observableArrayList(ReturnKey.values()));
        returnKey.setValue(ReturnKey.DEFAULT);
        var typed = reading("Typed", "");
        var text = new StringBuilder();
        var live = OnScreenKeyboardLooksPage.keyboard(Keys.TEXT);
        live.keysProperty().bind(keys.valueProperty());
        live.returnKeyProperty().bind(returnKey.valueProperty());
        live.setOnType(key -> typed.setValue(text.append(key).toString()));
        live.setOnDelete(() -> typed.setValue(text.delete(Math.max(0, text.length() - 1), text.length()).toString()));
        live.setOnReturn(() -> typed.setValue(text.delete(0, text.length()).toString()));

        var nodes = new ArrayList<Node>(List.of(
                section("Layout and return key", "OnScreenKeyboard"),
                ListItem.control("Keys", keys),
                ListItem.control("Return key", returnKey),
                typed,
                live));
        nodes.addAll(OnScreenKeyboardLooksPage.looks());
        return column(nodes.toArray(Node[]::new));
    }

    // a field above a dialog's button and a tab pane, which keep the focus and the keyboard through a tap on the
    // button, on a tab, or on a tab's blank
    static Region focusAndKeyboard() {
        var field = new TextField();
        field.setPromptText("Focus, then open the dialog");
        var dialog = new Button("Open a dialog");
        dialog.setOnAction(event -> closeWithPage(dialog, SceneDialog.confirm(dialog, "A dialog", "Over a focused field.",
                () -> Sampler.log("sampler: confirmed"))));
        var tabsField = new TextField();
        tabsField.setPromptText("Focus, then tap a tab");
        var tabs = new TabPane(new Tab("First", new Label("The first tab")), new Tab("Second", new Label("The second tab")),
                new Tab("Third"));
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        tabs.setPrefHeight(120);
        return column(section("Dialog over the keyboard"), field, dialog, section("Tabs beside a focused field"), tabsField, tabs);
    }

    // A page that cannot scroll. For a field covered by the keyboard, Android moves the page up, bars and all, and
    // UIKit leaves it in place. The first field stays above the keyboard on both phones. The margin above Name puts
    // Note under the iPhone's keyboard, and the space above Note puts it under the S20's. There Note's bottom lies
    // above the tab bar, and the pan by that overlap leaves Name below the status bar. So Name to Note is 434 dp at
    // most, the S20's 458 less its status bar. The rows open a sheet and a dialog over the focused field. The field
    // gets the focus back when they close, on Android with the keyboard left down.
    static Shell keyboardPan() {
        var name = nameField();
        VBox.setMargin(name, new Insets(32, 16, 16, 16));
        var note = new TextField();
        note.setPromptText("Note");
        VBox.setMargin(note, new Insets(16));
        var sheet = new ListItem("Sheet", "Over the focused field");
        var dialog = new ListItem("Dialog", "Over the focused field");
        var space = new Region();
        space.setMinHeight(125);
        var rows = new VBox(name, sheet, dialog, space, note);
        var shell = titleShell(new Page("Keyboard pan", rows));
        sheet.setOnAction(event -> new BottomSheet("Sheet").message("The field has the focus back when it closes.").show(shell));
        dialog.setOnAction(event -> SceneDialog.alert(shell, "Dialog", "The field has the focus back when it closes."));
        return shell;
    }

    private KeyboardPage() {
    }

}
