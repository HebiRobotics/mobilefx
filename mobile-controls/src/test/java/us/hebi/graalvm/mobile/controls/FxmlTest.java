package us.hebi.graalvm.mobile.controls;

import javafx.event.ActionEvent;
import javafx.fxml.FXMLLoader;
import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleAttribute;
import javafx.scene.control.Label;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The controls declared in fxml as an app's layout would, with the attributes and the children they take there
 *
 * @author Florian Enner
 * @since 14 Oct 2026
 */
public class FxmlTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxPlatform.startOrAttach();
    }

    @Test
    public void loadsEachControl() throws Exception {
        var controller = FxPlatform.runAndWait(FxmlTest::load);
        for (Field field : Controller.class.getFields()) {
            assertNotNull(field.get(controller), field.getName());
        }
        FxPlatform.runAndWait(() -> {
            assertInstanceOf(Label.class, controller.mobileRoot.getContent(), "the default property");
            assertSame(controller.mobileRoot, controller.mobileRoot.getContent().getParent());
            assertEquals(2, controller.carousel.getItems().size());
            assertEquals(Carousel.Layout.HERO, controller.carousel.getLayout());
            assertEquals(ListRow.Accessory.DISCLOSURE, controller.listRow.getAccessory());
            assertEquals(10, controller.rangeSlider.getLow());
            assertEquals(20, controller.rangeSlider.getHigh());
            assertEquals("Search", controller.searchField.getPromptText());
            assertEquals(3, controller.segmentedControl.getSegments().size());
            assertSame(controller.segmentedControl.getToggleGroup(), controller.segmentedControl.getSegments().get(2).getToggleGroup());
            assertTrue(controller.switchButton.isSelected());
            assertTrue(controller.timePicker.isUse24Hour());
            assertEquals(5, controller.timePicker.getMinuteStep());
            assertEquals(List.of("Small", "Medium", "Large"), controller.wheelPicker.getItems());
        });
    }

    @Test
    public void buttonsCallTheController() {
        var controller = FxPlatform.runAndWait(FxmlTest::load);
        FxPlatform.runAndWait(() -> {
            assertEquals(Icons.REFRESH, controller.iconButton.getIcon());
            assertEquals("Refresh", controller.iconButton.queryAccessibleAttribute(AccessibleAttribute.TEXT));
            assertTrue(controller.textButton.getStyleClass().containsAll(List.of("text-button", "primary")));
            assertTrue(controller.floatingActionButton.getStyleClass().contains("extended"), "with a text");
            assertNotNull(controller.assistChip.getGraphic());

            var events = new ArrayList<String>();
            controller.iconButton.addEventHandler(ActionEvent.ACTION, event -> events.add("icon"));
            controller.textButton.addEventHandler(ActionEvent.ACTION, event -> events.add("text"));

            controller.iconButton.executeAccessibleAction(AccessibleAction.FIRE);
            controller.textButton.executeAccessibleAction(AccessibleAction.FIRE);
            controller.floatingActionButton.fire();
            controller.assistChip.fire();
            // the close, a child of the chip only once it has a skin
            controller.inputChip.getGraphic().executeAccessibleAction(AccessibleAction.FIRE);
            assertEquals(List.of("refresh", "save", "record", "assist", "close"), controller.actions);
            assertEquals(List.of("icon", "text"), events, "an ActionEvent for a listener besides onAction");
        });
    }

    private static Controller load() throws IOException {
        var loader = new FXMLLoader(FxmlTest.class.getResource("controls.fxml"));
        var controller = new Controller();
        loader.setController(controller);
        loader.load();
        return controller;
    }

    public static class Controller {
        public MobileRoot mobileRoot;
        public Shell shell;
        public CalendarView calendarView;
        public Carousel carousel;
        public ColorGrid colorGrid;
        public ListRow listRow;
        public NavigationDrawer navigationDrawer;
        public RangeSlider rangeSlider;
        public SearchField searchField;
        public SegmentedControl segmentedControl;
        public Switch switchButton;
        public TimePicker timePicker;
        public WheelDatePicker wheelDatePicker;
        public WheelPicker<String> wheelPicker;
        public IconButton iconButton;
        public TextButton textButton;
        public FloatingActionButton floatingActionButton;
        public AssistChip assistChip;
        public InputChip inputChip;

        final List<String> actions = new ArrayList<>();

        public void refresh() {
            actions.add("refresh");
        }

        public void save() {
            actions.add("save");
        }

        public void record() {
            actions.add("record");
        }

        public void assist() {
            actions.add("assist");
        }

        public void close() {
            actions.add("close");
        }
    }

}
