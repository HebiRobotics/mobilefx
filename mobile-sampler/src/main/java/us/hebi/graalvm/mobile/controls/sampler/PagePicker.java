package us.hebi.graalvm.mobile.controls.sampler;

import javafx.geometry.Insets;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.Label;
import javafx.scene.control.SeparatorMenuItem;
import us.hebi.graalvm.mobile.controls.sampler.SamplerPages.SamplerPage;

/**
 * The phone sampler's page picker: a choice box of the pages, each group below its title
 *
 * @author Florian Enner
 * @since 14 Oct 2026
 */
final class PagePicker {

    /**
     * @return a box whose items are the pages and, before each group, a separator that shows the group's name
     */
    static ChoiceBox<Object> create() {
        var picker = new ChoiceBox<>();
        String group = null;
        for (SamplerPage page : SamplerPages.all()) {
            if (!page.getGroup().equals(group)) {
                group = page.getGroup();
                picker.getItems().add(title(group));
            }
            picker.getItems().add(page);
        }
        return picker;
    }

    /**
     * @param index among the pages, without the titles
     */
    static SamplerPage page(ChoiceBox<Object> picker, int index) {
        return picker.getItems().stream().filter(SamplerPage.class::isInstance).map(SamplerPage.class::cast)
                .skip(index).findFirst().orElseThrow();
    }

    // TODO: a menu has no section title yet, a separator with a label in the place of its line stands in
    private static SeparatorMenuItem title(String group) {
        var label = new Label(group);
        label.getStyleClass().addAll("text-caption", "text-muted");
        label.setPadding(new Insets(12, 16, 4, 16));
        var title = new SeparatorMenuItem();
        title.setContent(label);
        return title;
    }

    private PagePicker() {
    }

}
