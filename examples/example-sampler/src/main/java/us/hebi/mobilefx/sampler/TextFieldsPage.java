package us.hebi.mobilefx.sampler;

import javafx.scene.control.PasswordField;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.Region;
import us.hebi.mobilefx.controls.FormField;
import us.hebi.mobilefx.controls.IconButton;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.InputMasks;
import us.hebi.mobilefx.controls.InputTraits;
import us.hebi.mobilefx.controls.Nodes;
import us.hebi.mobilefx.controls.OneTimeCodeField;
import us.hebi.mobilefx.controls.SearchBar;
import us.hebi.mobilefx.controls.Snackbar;
import us.hebi.mobilefx.controls.Styles;

import java.util.List;
import java.util.stream.IntStream;

import static us.hebi.mobilefx.sampler.SampleLayouts.createColumn;
import static us.hebi.mobilefx.sampler.SampleLayouts.createGroupHeader;
import static us.hebi.mobilefx.sampler.SampleLayouts.createPage;
import static us.hebi.mobilefx.sampler.SampleLayouts.createSectionTitle;

/**
 * Text fields and forms, and the input masks of a payment
 *
 * @author Florian Enner
 * @since 19 Nov 2026
 */
final class TextFieldsPage {

    static Region create() {
        return createPage(createTextInput(), createGroupHeader("Forms"), createForms());
    }

    private static Region createTextInput() {
        var prompt = new TextField();
        prompt.setPromptText("Prompt text");
        // with text, so the floating label of Android is on the outline
        var labeled = new TextField("Labeled");
        labeled.setPromptText("Label");
        var disabled = new TextField("Disabled");
        disabled.setDisable(true);
        var password = new PasswordField();
        password.setText("secret");
        var area = new TextArea("Text area\nwith two lines");
        area.setPrefRowCount(3);
        var query = new SearchBar();
        query.setText("Query");
        // after the rows above, so those stay where the phone scripts find them
        var readOnly = new TextField("Read-only field");
        readOnly.setEditable(false);
        var readOnlyArea = new TextArea("Read-only text area\nwith three lines");
        readOnlyArea.setEditable(false);
        readOnlyArea.setPrefRowCount(3);
        // slots inside the outline like in Compose. All fields from here on are also below the rows that the phone
        // scripts use.
        var search = new FormField("Search", "");
        search.setLeadingIcon(Icons.SEARCH);
        var clearable = new FormField("Clearable", "Text");
        var clear = new IconButton(Icons.CLOSE, () -> clearable.setText(""));
        Nodes.bindShown(clear, clearable.textProperty().isNotEmpty());
        clearable.setTrailing(clear);
        var price = new FormField("Prefix", "12.50");
        price.setPrefix("$");
        var weight = new FormField("Suffix", "3.5");
        weight.setSuffix("kg");
        var description = new FormField("With supporting text", "Text");
        description.setSupportingText("Supporting text");
        description.setMaxLength(20);
        var secret = FormField.secure();
        secret.setLabel("Password");
        secret.setText("secret");
        var code = new OneTimeCodeField();
        code.setAccessibleText("Verification code");
        code.setOnComplete(event -> code.setInvalid(code.getCode().equals("000000")));
        var serial = new FormField("Pattern mask", "11870042");
        InputMasks.install(serial.getEditor(), InputMasks.pattern("####-####"));
        var phone = new FormField("Phone mask", "+41 79 123 45 67");
        InputMasks.install(phone.getEditor(), InputMasks.phone());
        // A form where the return key moves to the next field. The name capitalizes each word, and the system can fill
        // in the login.
        var formName = new FormField("Name", "");
        InputTraits.setContentType(formName.getEditor(), InputTraits.ContentType.NAME);
        InputTraits.setCapitalization(formName.getEditor(), InputTraits.Capitalization.WORDS);
        InputTraits.setAutocorrect(formName.getEditor(), false);
        InputTraits.setReturnKey(formName.getEditor(), InputTraits.ReturnKey.NEXT);
        var formEmail = new FormField("Email", "");
        InputTraits.setKeyboardType(formEmail.getEditor(), InputTraits.KeyboardType.EMAIL);
        InputTraits.setReturnKey(formEmail.getEditor(), InputTraits.ReturnKey.NEXT);
        InputTraits.setContentType(formEmail.getEditor(), InputTraits.ContentType.USERNAME);
        var formPassword = FormField.secure();
        formPassword.setLabel("Password");
        InputTraits.setReturnKey(formPassword.getEditor(), InputTraits.ReturnKey.DONE);
        // a text area that grows like the one in a chat
        var composer = new TextArea("Growing text area\nwith two lines");
        composer.setWrapText(true);
        composer.setPrefRowCount(1);
        InputTraits.setMaxRows(composer, 4);
        return createColumn(
                createSectionTitle("Fields", "TextField"), new TextField("Text"), prompt, labeled, disabled,
                createSectionTitle("Passwords", "PasswordField"), password,
                createSectionTitle("Text areas", "TextArea"), area,
                createSectionTitle("Search bars", "SearchBar"), new SearchBar(), query,
                createSectionTitle("Read only", "TextField · TextArea"), readOnly, readOnlyArea,
                createSectionTitle("Icons, prefix, and suffix", "FormField"), search, clearable, price, weight, description, secret,
                createSectionTitle("One-time code, 000000 is wrong", "OneTimeCodeField"), code,
                createSectionTitle("Input masks", "InputMasks"), serial, phone,
                createSectionTitle("Return keys: Next, Next, Done", "InputTraits"), formName, formEmail, formPassword,
                createSectionTitle("Growing text area", "TextArea"), composer);
    }

    // the input masks for a payment: a card number that also supports the groups of American Express, an IBAN, and a
    // phone number
    static Region createInputMasks() {
        var card = new FormField("Card number", "");
        InputMasks.install(card.getEditor(), InputMasks.card());
        var iban = new FormField("IBAN", "DE89370400440532013000");
        InputMasks.install(iban.getEditor(), InputMasks.iban());
        var phone = new FormField("Phone", "+41 79 123 45 67");
        InputMasks.install(phone.getEditor(), InputMasks.phone());
        return createColumn(createSectionTitle("Card, IBAN, and phone", "InputMasks"), card, iban, phone);
    }

    // A tall text area in a scrolling page. The edit menu has no room above the field at the top of the page. After
    // Select All in the area of 600 pt, the menu has no room above or below while the keyboard is open.
    static Region createEditMenuFields() {
        var area = new TextArea(String.join("\n", IntStream.rangeClosed(1, 60).mapToObj(i -> "Text line " + i).toList()));
        area.setMinHeight(600);
        area.setMaxHeight(600);
        return createColumn(new TextField("Text field"), area);
    }

    private static Region createForms() {
        var field = new FormField("Address", "10.0.0.");
        field.setProblem("Not an IP address");
        // the filled TextField of Compose on Android, while iOS only has one style. Below the form fields, so those
        // stay in place.
        var filledName = new TextField("Text");
        filledName.setPromptText("Label");
        var filledEmail = new TextField();
        filledEmail.setPromptText("Email");
        var filledPassword = new PasswordField();
        filledPassword.setPromptText("Password");
        for (TextField filled : List.of(filledName, filledEmail, filledPassword)) {
            filled.getStyleClass().add(Styles.FILLED);
        }
        // an example text in the empty field, like the placeholder in Compose
        var address = new FormField("Address", "");
        address.setPromptText("10.0.0.1");
        var name = new FormField("Name", "");
        name.setPromptText("Example text");
        var notes = FormField.multiline();
        notes.setLabel("Notes");
        notes.setText("A note\nover two lines");
        notes.setSupportingText("Grows up to four lines");
        notes.setMaxLength(200);
        notes.setMaxRows(4);
        // the prefix is on the first line, and the icon is in the middle
        var steps = FormField.multiline();
        steps.setLabel("Steps");
        steps.setLeadingIcon(Icons.EDIT);
        steps.setPrefix("1.");
        steps.setText("Home the arm\nPick the part\nPlace it");
        steps.setMaxRows(3);
        // three rows when empty, and it grows without a limit
        var comment = FormField.multiline();
        comment.setLabel("Comment");
        comment.setMinRows(3);
        // the Send key of the keyboard posts the comment instead of adding a new line
        InputTraits.setReturnKey(comment.getEditor(), InputTraits.ReturnKey.SEND);
        comment.setOnAction(event -> {
            if (comment.getText().isBlank()) {
                return;
            }
            Sampler.log("sampler: comment sent " + comment.getText().length() + " chars");
            Snackbar.show(comment, "Comment sent");
            comment.setText("");
        });
        return createColumn(createSectionTitle("Form fields", "FormField"), new FormField("Name", "Alex"), field,
                createSectionTitle("Filled fields", "TextField"), filledName, filledEmail, filledPassword,
                createSectionTitle("Placeholders", "FormField"), address, name,
                createSectionTitle("Multiline", "FormField"), notes, steps, comment);
    }

    private TextFieldsPage() {
    }

}
